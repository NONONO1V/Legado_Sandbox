package io.legado.app.ui.dict.rule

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
import io.legado.app.data.entities.DictRule
import io.legado.app.help.ExportResultHandler
import io.legado.app.lib.dialogs.alert
import io.legado.app.ui.association.ImportDictRuleDialog
import io.legado.app.ui.association.ImportUrlDialogHelper
import io.legado.app.ui.browser.WebViewActivity
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.qrcode.QrCodeResult
import io.legado.app.utils.ACache
import io.legado.app.utils.GSON
import io.legado.app.utils.StringUtils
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
 * 字典规则
 *
 * 已迁到 Compose：列表、拖拽排序、多选状态全在 [DictRuleScreen] 里，这里只剩
 * 数据来源（DAO flow）和必须 Activity 出面的事（导入导出到文件、扫码、各种对话框）。
 *
 * 旧的 RecyclerView 实现被替换掉的部分：
 * - 原来写在 Adapter 里的选中集合与拖拽交换 → Screen 里的 `Set<String>` 与 reorderable
 * - 原来 `DragSelectTouchHelper` 的**滑动框选**在 Compose 侧没有对应物，暂未迁移
 */
class DictRuleActivity : BaseComposeActivity() {

    private val viewModel by viewModels<DictRuleViewModel>()
    private val importRecordKey = "dictRuleUrls"

    /**
     * 按 name 留一份实体，供 DAO / 数据库操作用。
     *
     * 列表本身不直接装 [DictRule]：它覆写了 `equals` 只比 name，直接当列表元素
     * 会让开关点击后不重组（见 `DictRuleRow` 的注释）。
     */
    private val ruleMap = hashMapOf<String, DictRule>()

    /** 按 name 取回实体并通过 [block] 处理，列表里已经没有的直接丢弃 */
    private inline fun DictRuleRow.use(block: (DictRule) -> Unit) {
        ruleMap[name]?.let(block)
    }

    /** 删除二次确认：旧版是 View `alert { }` + `yesButton/noButton`，现改声明式。 */
    private var deleteConfirm by mutableStateOf<Pair<String, () -> Unit>?>(null)

    @Composable
    override fun ComposeContent() {
        var query by rememberSaveable { mutableStateOf("") }
        // 选中的规则名。Set 不是 Bundle 能装的类型，必须自带 Saver
        var selectedNames by rememberSaveable(
            stateSaver = listSaver<Set<String>, String>(
                save = { it.toList() },
                restore = { it.toSet() },
            ),
        ) { mutableStateOf(emptySet<String>()) }

        val rules by remember(query) {
            val flow = when {
                query.isBlank() -> appDb.dictRuleDao.flowAll()
                query == getString(R.string.enabled) -> appDb.dictRuleDao.flowEnabled()
                query == getString(R.string.disabled) -> appDb.dictRuleDao.flowDisabled()
                else -> appDb.dictRuleDao.flowSearch("%$query%")
            }
            flow.flowOn(IO).catch {
                AppLog.put("字典规则获取数据失败\n${it.localizedMessage}", it)
                // 不 import emit：显式 import 反而解析不到（扩展函数走隐式接收者），
                // 与 AllBookmarkActivity 同一套写法
                emit(emptyList())
            }.map { data ->
                ruleMap.clear()
                data.forEach { ruleMap[it.name] = it }
                data.map { it.toRow() }
            }
        }.collectAsStateWithLifecycle(emptyList())

        DictRuleScreen(
            rules = rules,
            query = query,
            onQueryChange = { query = it },
            selectedNames = selectedNames,
            onSelectionChange = { selectedNames = it },
            onEnabledChange = { rule, enabled ->
                // 必须 copy：DictRule.equals 只比 name，原地改的话无论改哪个字段，
                // DB 重发的新列表都跟当前列表 equals 相等，collectAsState 不触发重组
                rule.use { viewModel.update(it.copy(enabled = enabled)) }
            },
            onEdit = { rule -> rule.use { showDialogFragment(DictRuleEditDialog(it.name)) } },
            onDelete = { rule -> rule.use { confirmDelete(it) } },
            onReorder = { updateOrder(it) },
            onAddClick = { showDialogFragment<DictRuleEditDialog>() },
            onImportLocalClick = { importDoc() },
            onImportOnlineClick = { showImportDialog() },
            onImportQrClick = { qrCodeResult() },
            onImportDefaultClick = { viewModel.importDefault() },
            onContentQueryClick = {
                showDialogFragment(DictRuleContentSearchDialog())
            },
            onHelpClick = { showHelp("dictRuleHelp") },
            onDeleteSelection = {
                val selection = rules.toSelection(selectedNames)
                viewModel.delete(*selection.toTypedArray())
                selectedNames = emptySet()
            },
            onEnableSelection = {
                viewModel.enableSelection(*rules.toSelection(selectedNames).toTypedArray())
            },
            onDisableSelection = {
                viewModel.disableSelection(*rules.toSelection(selectedNames).toTypedArray())
            },
            onExportSelection = { exportSelection(selectedNames) },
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

    /** 按名字取回实体：选中集合只存 name，动数据库要的是实体本身 */
    private fun List<DictRuleRow>.toSelection(names: Set<String>): List<DictRule> = mapNotNull { ruleMap[it.name] }.filter { it.name in names }

    private fun updateOrder(rows: List<DictRuleRow>) {
        val array = rows.mapNotNull { ruleMap[it.name] }
            .mapIndexed { index, rule -> rule.copy(sortNumber = index + 1) }
            .toTypedArray()
        viewModel.update(*array)
    }

    private fun confirmDelete(rule: DictRule) {
        deleteConfirm = Pair(
            getString(R.string.sure_del) + "\n" + rule.name,
            { viewModel.delete(rule) },
        )
    }

    /** 导出：选中集合只存 name，导出要的是实体，这里按名字从库里取回 */
    private fun exportSelection(selectedNames: Set<String>) {
        // 这里是从 DAO 直取的实体列表，不是 Screen 里的行模型，
        // 所以不能用 List<DictRuleRow>.toSelection
        val selection = appDb.dictRuleDao.all.filter { it.name in selectedNames }
        exportResult(selection)
    }

    private fun exportResult(selection: List<DictRule>) {
        exportLauncher.launch {
            mode = HandleFileContract.EXPORT
            fileData = HandleFileContract.FileData(
                "exportDictRule.json",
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
            StringUtils.DICT_RULE,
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
            showDialogFragment(ImportDictRuleDialog(uri.toString()))
        }
    }

    private fun qrCodeResult() {
        qrCodeLauncher.launch()
    }

    private val qrCodeLauncher = registerForActivityResult(QrCodeResult()) {
        it ?: return@registerForActivityResult
        showDialogFragment(ImportDictRuleDialog(it))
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
                context = this@DictRuleActivity,
                lifecycleOwner = this@DictRuleActivity,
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
                    showDialogFragment(
                        ImportDictRuleDialog(it),
                    )
                }
            }
            cancelButton()
        }
    }
}
