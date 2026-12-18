package io.legado.app.ui.book.toc.rule

import android.annotation.SuppressLint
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
import io.legado.app.data.entities.TxtTocRule
import io.legado.app.help.ExportResultHandler
import io.legado.app.lib.dialogs.alert
import io.legado.app.ui.association.ImportTxtTocRuleDialog
import io.legado.app.ui.association.ImportUrlDialogHelper
import io.legado.app.ui.browser.WebViewActivity
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.qrcode.QrCodeResult
import io.legado.app.utils.ACache
import io.legado.app.utils.GSON
import io.legado.app.utils.launch
import io.legado.app.utils.StringUtils
import io.legado.app.utils.isAbsUrl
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
 * TXT 目录规则管理
 *
 * 已迁到 Compose：列表、拖拽排序、框选、菜单全在 [TxtTocRuleScreen] 里，这里只剩
 * 数据来源（DAO flow）和必须 Activity 出面的事（导入导出到文件、扫码、
 * 各种对话框、删除确认）。
 *
 * 旧的 RecyclerView 实现被替换掉的部分：
 * - 原来写在 Adapter 里的选中集合与拖拽交换 → Screen 里的 `Set<Long>` 与 reorderable
 * - `DragSelectTouchHelper` 的滑动框选 → 自研的 `dragSelect`
 * - 顶栏的 AppCompat 菜单与动态 SubMenu → Screen 里的 DropdownMenu
 */
class TxtTocRuleActivity : BaseComposeActivity(), TxtTocRuleEditDialog.Callback {

    private val viewModel by viewModels<TxtTocRuleViewModel>()

    /** 编辑弹窗从管理页直接挂在 Activity 上时，由这里接住保存回调 */
    override fun saveTxtTocRule(txtTocRule: TxtTocRule) {
        viewModel.save(txtTocRule)
    }
    private val importTocRuleKey = "tocRuleUrl"

    /**
     * 按 id 留一份实体，供 DAO / 数据库操作用。
     *
     * 列表本身不直接装 [TxtTocRule]：它覆写了 `equals` 只比 id，直接当列表元素
     * 会让开关点击后不重组（见 [TxtTocRuleRow] 的注释）。
     */
    private val ruleMap = hashMapOf<Long, TxtTocRule>()

    /** 按 id 取回实体并通过 [block] 处理，列表里已经没有的直接丢弃 */
    private inline fun TxtTocRuleRow.use(block: (TxtTocRule) -> Unit) {
        ruleMap[id]?.let(block)
    }

    private val qrLauncher = registerForActivityResult(QrCodeResult()) {
        it ?: return@registerForActivityResult
        showDialogFragment(ImportTxtTocRuleDialog(it))
    }

    private val importDocLauncher = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            showDialogFragment(ImportTxtTocRuleDialog(uri.toString()))
        }
    }

    private val exportLauncher = registerForActivityResult(HandleFileContract()) {
        ExportResultHandler.handleExportResult(
            this,
            it,
            { text -> sendToClip(text) },
            StringUtils.TOC_RULE,
        )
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
                query.isBlank() -> appDb.txtTocRuleDao.observeAll()
                query == getString(R.string.enabled) -> appDb.txtTocRuleDao.observeEnabled()
                query == getString(R.string.disabled) -> appDb.txtTocRuleDao.observeDisabled()
                else -> appDb.txtTocRuleDao.observeSearch("%$query%")
            }
            // 不 import emit：显式 import 反而解析不到（扩展函数走隐式接收者）
            flow.flowOn(IO).catch {
                AppLog.put("TXT目录规则界面获取数据失败\n${it.localizedMessage}", it)
                emit(emptyList())
            }.map { data ->
                ruleMap.clear()
                data.forEach { ruleMap[it.id] = it }
                data.map { it.toRow() }
            }
        }.collectAsStateWithLifecycle(emptyList())

        TxtTocRuleScreen(
            rules = rules,
            query = query,
            onQueryChange = { query = it },
            selectedIds = selectedIds,
            onSelectionChange = { selectedIds = it },
            onEnabledChange = { rule, enabled ->
                // 必须 copy：原地改会让当前列表内容跟 DB 重发出来的新列表 equals 相等，
                // collectAsState 认为值没变就不触发重组，开关点了不动
                rule.use { viewModel.update(it.copy(enable = enabled)) }
            },
            onEdit = { rule -> rule.use { showDialogFragment(TxtTocRuleEditDialog(it.id)) } },
            onDelete = { rule -> rule.use { confirmDelete(it) } },
            onToTop = { rule -> rule.use { viewModel.toTop(it) } },
            onToBottom = { rule -> rule.use { viewModel.toBottom(it) } },
            onReorder = { rows ->
                viewModel.update(
                    *rows.mapNotNull { ruleMap[it.id] }
                        .mapIndexed { index, rule -> rule.copy(serialNumber = index + 1) }
                        .toTypedArray(),
                )
            },
            onAddClick = { showDialogFragment(TxtTocRuleEditDialog()) },
            onImportLocalClick = { importDoc() },
            onImportOnlineClick = { showImportDialog() },
            onImportQrClick = { qrLauncher.launch(Unit) },
            onImportDefaultClick = { viewModel.importDefault() },
            onContentQueryClick = { showDialogFragment(TxtTocRuleContentSearchDialog()) },
            onHelpClick = { showHelp("txtTocRuleHelp") },
            onDeleteSelection = {
                confirmDeleteSelection({ selectionFrom(selectedIds) }) { selectedIds = emptySet() }
            },
            onEnableSelection = {
                viewModel.enableSelection(*selectionFrom(selectedIds).toTypedArray())
            },
            onDisableSelection = {
                viewModel.disableSelection(*selectionFrom(selectedIds).toTypedArray())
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

    /** 选中集合里“还存在于列表”的实体，避免把已删除项的 id 也算进去 */
    private fun selectionFrom(ids: Set<Long>): List<TxtTocRule> = rulesSnapshot.filter { it.id in ids }.mapNotNull { ruleMap[it.id] }

    private val rulesSnapshot: List<TxtTocRuleRow>
        get() = ruleMap.values.map { it.toRow() }

    private fun confirmDelete(rule: TxtTocRule) {
        deleteConfirm = Pair(
            getString(R.string.sure_del) + "\n" + rule.name,
            { viewModel.del(rule) },
        )
    }

    private fun confirmDeleteSelection(
        selectionProvider: () -> List<TxtTocRule>,
        onDeleted: () -> Unit,
    ) {
        deleteConfirm = Pair(
            getString(R.string.sure_del),
            {
                val selection = selectionProvider()
                if (selection.isNotEmpty()) {
                    viewModel.del(*selection.toTypedArray())
                }
                onDeleted()
            },
        )
    }

    private fun exportSelection(selectedIds: Set<Long>) {
        // 这里是从 DAO 直取的实体列表，不是 Screen 里的行模型，
        // 所以不能用 selectionFrom
        val selection = appDb.txtTocRuleDao.all.filter { it.id in selectedIds }
        exportLauncher.launch {
            mode = HandleFileContract.EXPORT
            fileData = HandleFileContract.FileData(
                "exportTxtTocRule.json",
                GSON.toJson(selection).toByteArray(),
                "application/json",
            )
        }
    }

    private fun importDoc() {
        importDocLauncher.launch {
            mode = HandleFileContract.FILE
            allowExtensions = arrayOf("txt", "json")
        }
    }

    @SuppressLint("InflateParams")
    private fun showImportDialog() {
        val aCache = ACache.get(cacheDir = false)
        val defaultUrl = "https://gitee.com/fisher52/YueDuJson/raw/master/myTxtChapterRule.json"
        val cacheUrls: MutableList<String> = aCache
            .getAsString(importTocRuleKey)
            ?.splitNotBlank(",")
            ?.toMutableList()
            ?: mutableListOf()
        if (!cacheUrls.contains(defaultUrl)) {
            cacheUrls.add(0, defaultUrl)
        }
        alert(titleResource = R.string.import_on_line) {
            val alertBinding = ImportUrlDialogHelper.createBinding(
                layoutInflater = layoutInflater,
                context = this@TxtTocRuleActivity,
                lifecycleOwner = this@TxtTocRuleActivity,
                cacheUrls = cacheUrls,
                onUrlsChanged = {
                    aCache.put(importTocRuleKey, it.joinToString(","))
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
                        aCache.put(importTocRuleKey, cacheUrls.joinToString(","))
                    }
                    showDialogFragment(ImportTxtTocRuleDialog(it))
                }
            }
            cancelButton()
        }
    }
}
