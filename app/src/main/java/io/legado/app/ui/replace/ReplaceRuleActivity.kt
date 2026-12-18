package io.legado.app.ui.replace

import android.annotation.SuppressLint
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.ReplaceRule
import io.legado.app.databinding.DialogEditTextBinding
import io.legado.app.help.ExportResultHandler
import io.legado.app.help.book.ContentProcessor
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.lib.dialogs.alert
import io.legado.app.ui.association.ImportReplaceRuleDialog
import io.legado.app.ui.association.ImportUrlDialogHelper
import io.legado.app.ui.browser.WebViewActivity
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.qrcode.QrCodeResult
import io.legado.app.ui.replace.edit.ReplaceEditActivity
import io.legado.app.utils.ACache
import io.legado.app.utils.GSON
import io.legado.app.utils.StringUtils
import io.legado.app.utils.dpToPx
import io.legado.app.utils.isAbsUrl
import io.legado.app.utils.launch
import io.legado.app.utils.sendToClip
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.showHelp
import io.legado.app.utils.splitNotBlank
import io.legado.app.utils.startActivity
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton

/**
 * 替换规则管理
 *
 * 已迁到 Compose：列表、拖拽排序、框选、分组菜单全在 [ReplaceRuleScreen] 里，这里只剩
 * 数据来源（DAO flow）和必须 Activity 出面的事（导入导出到文件、扫码、
 * 各种对话框、离开时刷新替换规则缓存）。
 *
 * 旧的 RecyclerView 实现被替换掉的部分：
 * - 原来写在 Adapter 里的选中集合与拖拽交换 → Screen 里的 `Set<Long>` 与 reorderable
 * - `DragSelectTouchHelper` 的滑动框选 → 自研的 `dragSelect`
 * - 顶栏的 AppCompat 菜单与动态 SubMenu → Screen 里的 DropdownMenu
 */
class ReplaceRuleActivity : BaseComposeActivity() {

    private val viewModel by viewModels<ReplaceRuleViewModel>()
    private val importRecordKey = "replaceRuleRecordKey"

    /**
     * 按 id 留一份实体，供 DAO / 数据库操作用。
     *
     * 列表本身不直接装 [ReplaceRule]：它覆写了 `equals` 只比 id，直接当列表元素
     * 会让开关点击后不重组（见 `ReplaceRuleRow` 的注释）。
     */
    private val ruleMap = hashMapOf<Long, ReplaceRule>()

    /** 按 id 取回实体并通过 [block] 处理，列表里已经没有的直接丢弃 */
    private inline fun ReplaceRuleRow.use(block: (ReplaceRule) -> Unit) {
        ruleMap[id]?.let(block)
    }

    /** 删除二次确认：旧版是 View `alert { }` + `yesButton/noButton`，现改声明式。 */
    private var deleteConfirm by mutableStateOf<Pair<String, () -> Unit>?>(null)

    @Composable
    override fun ComposeContent() {
        var query by rememberSaveable { mutableStateOf("") }
        var selectedIds by rememberSaveable(
            stateSaver = listSaver<Set<Long>, Long>(
                save = { it.toList() },
                restore = { it.toSet() },
            ),
        ) { mutableStateOf(emptySet<Long>()) }

        val rules by remember(query) {
            val flow = when {
                query.isBlank() -> appDb.replaceRuleDao.flowAll()
                query == getString(R.string.enabled) -> appDb.replaceRuleDao.flowEnabled()
                query == getString(R.string.disabled) -> appDb.replaceRuleDao.flowDisabled()
                query == getString(R.string.no_group) -> appDb.replaceRuleDao.flowNoGroup()
                query.startsWith("group:") -> {
                    val key = query.substringAfter("group:")
                    appDb.replaceRuleDao.flowGroupSearch("%$key%")
                }

                else -> appDb.replaceRuleDao.flowSearch("%$query%")
            }
            // 不 import emit：显式 import 反而解析不到（扩展函数走隐式接收者）
            flow.flowOn(IO).catch {
                AppLog.put("替换规则管理界面更新数据出错", it)
                emit(emptyList())
            }.map { data ->
                ruleMap.clear()
                data.forEach { ruleMap[it.id] = it }
                data.map { it.toRow() }
            }
        }.collectAsStateWithLifecycle(emptyList())

        val groups by remember {
            appDb.replaceRuleDao.flowGroups()
        }.collectAsStateWithLifecycle(emptyList())

        ReplaceRuleScreen(
            rules = rules,
            groups = groups,
            query = query,
            onQueryChange = { query = it },
            selectedIds = selectedIds,
            onSelectionChange = { selectedIds = it },
            onEnabledChange = { rule, enabled ->
                setResult(RESULT_OK)
                // 必须 copy：原地改会让当前列表内容跟 DB 重发出来的新列表 equals 相等，
                // collectAsState 认为值没变就不触发重组，开关点了不动
                // （见 ReplaceRuleViewModel 头上的注释）
                rule.use { viewModel.update(it.copy(isEnabled = enabled)) }
            },
            onEdit = {
                setResult(RESULT_OK)
                editLauncher.launch(ReplaceEditActivity.startIntent(this, it.id))
            },
            onDelete = { row -> row.use { confirmDelete(it) } },
            onToTop = { row ->
                setResult(RESULT_OK)
                row.use { viewModel.toTop(it) }
            },
            onToBottom = { row ->
                setResult(RESULT_OK)
                row.use { viewModel.toBottom(it) }
            },
            onReorder = { rows ->
                setResult(RESULT_OK)
                viewModel.update(
                    *rows.mapNotNull { ruleMap[it.id] }
                        .mapIndexed { index, rule -> rule.copy(order = index + 1) }
                        .toTypedArray(),
                )
            },
            onAddClick = {
                editLauncher.launch(ReplaceEditActivity.startIntent(this))
            },
            onGroupManageClick = { showDialogFragment<GroupManageDialog>() },
            onImportLocalClick = { importDoc() },
            onImportOnlineClick = { showImportDialog() },
            onImportQrClick = { qrLauncher.launch() },
            onContentQueryClick = {
                showDialogFragment(ReplaceRuleContentSearchDialog())
            },
            onHelpClick = { showHelp("replaceRuleHelp") },
            onDeleteSelection = {
                confirmDeleteSelection({ rules.toSelection(selectedIds) }) {
                    selectedIds = emptySet()
                }
            },
            onEnableSelection = {
                val selection = rules.toSelection(selectedIds)
                viewModel.enableSelection(selection)
            },
            onDisableSelection = {
                val selection = rules.toSelection(selectedIds)
                viewModel.disableSelection(selection)
            },
            onAddToGroupClick = { showAddToGroupDialog { rules.toSelection(selectedIds) } },
            onRemoveFromGroupClick = {
                showRemoveFromGroupDialog { rules.toSelection(selectedIds) }
            },
            onTopSelection = {
                setResult(RESULT_OK)
                viewModel.topSelect(rules.toSelection(selectedIds))
            },
            onBottomSelection = {
                setResult(RESULT_OK)
                viewModel.bottomSelect(rules.toSelection(selectedIds))
            },
            onExportSelection = { exportSelection(selectedIds) },
            onBackClick = { finish() },
        )
        val confirm = deleteConfirm
        if (confirm != null) {
                        AlertDialog(
                onDismissRequest = { deleteConfirm = null },
                title = { Text(text = getString(R.string.draw)) },
                text = { Text(text = confirm.first) },
                confirmButton = {
                    TextButton(
                        onClick = {
                                confirm.second()
                                deleteConfirm = null
                                },
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                    ) {
                        Text(text = getString(R.string.yes))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { deleteConfirm = null }) {
                        Text(text = getString(R.string.no))
                    }
                },
            )
        }
    }

    /** 按 id 取回实体：选中集合只存 id，动数据库要的是实体本身 */
    private fun List<ReplaceRuleRow>.toSelection(ids: Set<Long>): List<ReplaceRule> = mapNotNull { ruleMap[it.id] }.filter { it.id in ids }

    private fun confirmDelete(rule: ReplaceRule) {
        deleteConfirm = Pair(
            getString(R.string.sure_del) + "\n" + rule.name,
            {
                setResult(RESULT_OK)
                viewModel.delete(rule)
            },
        )
    }

    private fun confirmDeleteSelection(
        selection: () -> List<ReplaceRule>,
        onDeleted: () -> Unit,
    ) {
        deleteConfirm = Pair(
            getString(R.string.sure_del),
            {
                setResult(RESULT_OK)
                viewModel.delSelection(selection())
                onDeleted()
            },
        )
    }

    @SuppressLint("InflateParams")
    private fun showAddToGroupDialog(selection: () -> List<ReplaceRule>) {
        showGroupDialog(R.string.add_group) { group ->
            setResult(RESULT_OK)
            viewModel.selectionAddToGroups(selection(), group)
        }
    }

    @SuppressLint("InflateParams")
    private fun showRemoveFromGroupDialog(selection: () -> List<ReplaceRule>) {
        showGroupDialog(R.string.remove_group) { group ->
            setResult(RESULT_OK)
            viewModel.selectionRemoveFromGroups(selection(), group)
        }
    }

    /** 加组/删组共用的输入框对话框：下拉候选是现有全部分组 */
    @SuppressLint("InflateParams")
    private fun showGroupDialog(title: Int, onOk: (String) -> Unit) {
        val allGroups = appDb.replaceRuleDao.allGroups()
        alert(titleResource = title) {
            val alertBinding = DialogEditTextBinding.inflate(layoutInflater).apply {
                editView.setHint(R.string.group_name)
                editView.setFilterValues(allGroups)
                editView.dropDownHeight = 180.dpToPx()
            }
            customView { alertBinding.root }
            okButton {
                val text = alertBinding.editView.text?.toString()
                if (!text.isNullOrEmpty()) {
                    onOk(text)
                }
            }
            cancelButton()
        }
    }

    private fun exportSelection(selectedIds: Set<Long>) {
        // 这里是从 DAO 直取的实体列表，不是 Screen 里的行模型，
        // 所以不能用 List<ReplaceRuleRow>.toSelection
        val selection = appDb.replaceRuleDao.all.filter { it.id in selectedIds }
        exportLauncher.launch {
            mode = HandleFileContract.EXPORT
            fileData = HandleFileContract.FileData(
                "exportReplaceRule.json",
                GSON.toJson(selection).toByteArray(),
                "application/json",
            )
        }
    }

    private val exportLauncher = registerForActivityResult(HandleFileContract()) {
        ExportResultHandler.handleExportResult(
            this,
            it,
            { text -> sendToClip(text) },
            StringUtils.REPLACE_RULE,
        )
    }

    private fun importDoc() {
        importDocLauncher.launch {
            mode = HandleFileContract.FILE
            allowExtensions = arrayOf("txt", "json")
        }
    }

    private val importDocLauncher = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            showDialogFragment(ImportReplaceRuleDialog(uri.toString()))
        }
    }

    private val qrLauncher = registerForActivityResult(QrCodeResult()) {
        it ?: return@registerForActivityResult
        showDialogFragment(ImportReplaceRuleDialog(it))
    }

    /**
     * 编辑页：返回 OK 说明规则有变动，要往上抛。
     * 旧的 `editActivity` 是 `ActivityResultContracts.StartActivityForResult()`
     */
    private val editLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        if (it.resultCode == RESULT_OK) {
            setResult(RESULT_OK)
        }
    }

    @SuppressLint("InflateParams")
    private fun showImportDialog() {
        val aCache = ACache.get(cacheDir = false)
        val cacheUrls: MutableList<String> = aCache
            .getAsString(importRecordKey)
            ?.splitNotBlank(",")
            ?.toMutableList() ?: mutableListOf()
        alert(titleResource = R.string.import_on_line) {
            val alertBinding = ImportUrlDialogHelper.createBinding(
                layoutInflater = layoutInflater,
                context = this@ReplaceRuleActivity,
                lifecycleOwner = this@ReplaceRuleActivity,
                cacheUrls = cacheUrls,
                onUrlsChanged = {
                    aCache.put(importRecordKey, it.joinToString(","))
                },
                openBrowser = { url ->
                    startActivity<WebViewActivity> {
                        putExtra("url", url)
                    }
                },
            )
            customView { alertBinding.root }
            okButton {
                val text = alertBinding.editView.text?.toString()?.trim()
                text?.let {
                    if (it.isAbsUrl() && !cacheUrls.contains(it)) {
                        cacheUrls.add(0, it)
                        aCache.put(importRecordKey, cacheUrls.joinToString(","))
                    }
                    showDialogFragment(ImportReplaceRuleDialog(it))
                }
            }
            cancelButton()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        Coroutine.async { ContentProcessor.upReplaceRules() }
    }
}
