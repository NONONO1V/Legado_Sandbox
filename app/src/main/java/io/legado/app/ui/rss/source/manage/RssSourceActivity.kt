package io.legado.app.ui.rss.source.manage

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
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
import io.legado.app.constant.PreferKey
import io.legado.app.data.appDb
import io.legado.app.data.entities.RssSource
import io.legado.app.databinding.DialogEditTextBinding
import io.legado.app.help.ExportResultHandler
import io.legado.app.lib.dialogs.alert
import io.legado.app.ui.association.ImportRssSourceDialog
import io.legado.app.ui.association.ImportUrlDialogHelper
import io.legado.app.ui.browser.WebViewActivity
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.qrcode.QrCodeResult
import io.legado.app.ui.rss.source.edit.RssSourceEditActivity
import io.legado.app.utils.ACache
import io.legado.app.utils.cnCompare
import io.legado.app.utils.NetworkUtils
import io.legado.app.utils.StringUtils
import io.legado.app.utils.dpToPx
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.getPrefInt
import io.legado.app.utils.isAbsUrl
import io.legado.app.utils.launch
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.putPrefInt
import io.legado.app.utils.sendToClip
import io.legado.app.utils.share
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.showHelp
import io.legado.app.utils.splitNotBlank
import io.legado.app.utils.startActivity
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import splitties.init.appCtx
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton

/**
 * 订阅源管理
 *
 * 已迁到 Compose：列表、拖拽排序、框选、排序与分组菜单全在 [RssSourceScreen] 里，这里只剩
 * 数据来源（DAO flow + 排序）、域名提取和必须 Activity 出面的事（导入导出到文件、扫码、
 * 各种对话框）。
 *
 * 旧的 RecyclerView 实现被替换掉的部分：
 * - 原来写在 Adapter 里的选中集合、拖拽交换与域名标题 → Screen 里的 `Set<String>`、
 *   reorderable 和按组首显示的一行文本
 * - `DragSelectTouchHelper` 的滑动框选 → 自研的 `dragSelect`
 * - 顶栏的 AppCompat 菜单与动态 SubMenu → Screen 里的 DropdownMenu
 */
class RssSourceActivity : BaseComposeActivity() {

    private val viewModel by viewModels<RssSourceViewModel>()
    private val importRecordKey = "rssSourceRecordKey"

    /**
     * 跳进来时要定位到的订阅源，定位完就置空（旧版 tryLocateSource）。
     *
     * 注意：不能写成 `by mutableStateOf(intent.getStringExtra(...))` —— 字段初始化跑在
     * 构造函数里，那时 `mIntent` 还是 null（要等 attach() 才赋值），会直接 NPE，
     * 系统报成「Unable to instantiate activity」。所以值只能在 [onActivityCreated] 里取。
     */
    private var locateUrl by mutableStateOf<String?>(null)
    private var locateName by mutableStateOf<String?>(null)

    /** 域名缓存，避免重复提取（旧版 hostMap） */
    private val hostMap = hashMapOf<String, String>()

    /**
     * 按 url 留一份实体，供 DAO / 数据库操作用。
     *
     * 列表本身不直接装 [RssSource]：它覆写了 `equals` 只比 `sourceUrl`，
     * 直接当列表元素会让开关点击后不重组（见 `RssSourceRow` 的注释）。
     */
    private val sourceMap = hashMapOf<String, RssSource>()

    /** 按 url 取回实体并通过 [block] 处理，列表里已经没有的直接丢弃 */
    private inline fun RssSourceRow.use(block: (RssSource) -> Unit) {
        sourceMap[sourceUrl]?.let(block)
    }

    /** 删除二次确认：旧版是 View `alert { }` + `yesButton/noButton`，现改声明式。 */
    private var deleteConfirm by mutableStateOf<Pair<String, () -> Unit>?>(null)

    @Composable
    override fun ComposeContent() {
        var query by rememberSaveable { mutableStateOf("") }
        var selectedUrls by rememberSaveable(
            stateSaver = listSaver<Set<String>, String>(
                save = { it.toList() },
                restore = { it.toSet() },
            ),
        ) { mutableStateOf(emptySet<String>()) }

        // 排序三项都跟着配置走，改动即落盘（旧版是 var + private set 里写 prefs）
        var sort by rememberSaveable {
            mutableStateOf(RssSourceSort.entries[appCtx.getPrefInt(PreferKey.rssSourceSort, 0)])
        }
        var sortAscending by rememberSaveable {
            mutableStateOf(appCtx.getPrefBoolean(PreferKey.rssSourceSortAscending, true))
        }
        var groupByDomain by rememberSaveable {
            mutableStateOf(appCtx.getPrefBoolean(PreferKey.rssSourceGroupByDomain, false))
        }

        val sources by remember(query, sort, sortAscending, groupByDomain) {
            val flow = when {
                query.isBlank() -> appDb.rssSourceDao.flowAll()
                query == getString(R.string.enabled) -> appDb.rssSourceDao.flowEnabled()
                query == getString(R.string.disabled) -> appDb.rssSourceDao.flowDisabled()
                query == getString(R.string.need_login) -> appDb.rssSourceDao.flowLogin()
                query == getString(R.string.no_group) -> appDb.rssSourceDao.flowNoGroup()
                query.startsWith("group:") -> {
                    appDb.rssSourceDao.flowGroupSearch(query.substringAfter("group:"))
                }

                else -> appDb.rssSourceDao.flowSearch(query)
            }
            // 不 import emit：显式 import 反而解析不到（扩展函数走隐式接收者）
            flow.flowOn(IO).catch {
                AppLog.put("订阅源管理界面更新数据出错", it)
                emit(emptyList())
            }.map { data ->
                val sorted = sortSources(data, sort, sortAscending, groupByDomain)
                sourceMap.clear()
                sorted.forEach { sourceMap[it.sourceUrl] = it }
                sorted.map { it.toRow() }
            }
        }.collectAsStateWithLifecycle(emptyList())

        val groups by remember {
            appDb.rssSourceDao.flowGroups()
        }.collectAsStateWithLifecycle(emptyList())

        RssSourceScreen(
            sources = sources,
            groups = groups,
            query = query,
            onQueryChange = { query = it },
            selectedUrls = selectedUrls,
            onSelectionChange = { selectedUrls = it },
            sort = sort,
            sortAscending = sortAscending,
            groupByDomain = groupByDomain,
            onSortChange = {
                sort = it
                appCtx.putPrefInt(PreferKey.rssSourceSort, it.ordinal)
            },
            onSortAscendingChange = {
                sortAscending = it
                appCtx.putPrefBoolean(PreferKey.rssSourceSortAscending, it)
            },
            onGroupByDomainChange = {
                groupByDomain = it
                appCtx.putPrefBoolean(PreferKey.rssSourceGroupByDomain, it)
            },
            hostOf = ::getSourceHost,
            onEnabledChange = { row, enabled ->
                // 必须 copy：原地改会让当前列表跟 DB 重发的新列表 equals 相等，
                // collectAsState 认为值没变就不触发重组，开关点了不动
                row.use { viewModel.update(it.copy(enabled = enabled)) }
            },
            onEdit = {
                startActivity<RssSourceEditActivity> {
                    putExtra("sourceUrl", it.sourceUrl)
                }
            },
            onDelete = { row -> row.use { confirmDelete(it) } },
            onToTop = { row ->
                // 旧版：升序时置顶就是置顶，降序时视觉上列表反过来了，要置底
                row.use { if (sortAscending) viewModel.topSource(it) else viewModel.bottomSource(it) }
            },
            onToBottom = { row ->
                row.use { if (sortAscending) viewModel.bottomSource(it) else viewModel.topSource(it) }
            },
            onReorder = { rows ->
                viewModel.update(
                    *rows.mapNotNull { sourceMap[it.sourceUrl] }
                        .mapIndexed { index, source -> source.copy(customOrder = index + 1) }
                        .toTypedArray(),
                )
            },
            onAddClick = { startActivity<RssSourceEditActivity>() },
            onGroupManageClick = { showDialogFragment<GroupManageDialog>() },
            onImportLocalClick = { importDoc() },
            onImportOnlineClick = { showImportDialog() },
            onImportQrClick = { qrCodeResult.launch() },
            onContentQueryClick = { showDialogFragment(RssSourceContentSearchDialog()) },
            onHelpClick = { showHelp("SourceMRssHelp") },
            onDeleteSelection = {
                confirmDeleteSelection { sources.toSelection(selectedUrls) }
            },
            onEnableSelection = {
                viewModel.enableSelection(sources.toSelection(selectedUrls))
            },
            onDisableSelection = {
                viewModel.disableSelection(sources.toSelection(selectedUrls))
            },
            onAddToGroupClick = {
                showAddToGroupDialog(sources.toSelection(selectedUrls))
            },
            onRemoveFromGroupClick = {
                showRemoveFromGroupDialog(sources.toSelection(selectedUrls))
            },
            onTopSelection = {
                val selection = sources.toSelection(selectedUrls)
                viewModel.topSource(*selection.toTypedArray())
            },
            onBottomSelection = {
                val selection = sources.toSelection(selectedUrls)
                viewModel.bottomSource(*selection.toTypedArray())
            },
            onExportSelection = { exportSelection(sources.toSelection(selectedUrls)) },
            onShareSelection = {
                viewModel.saveToFile(sources.toSelection(selectedUrls)) { file, _ ->
                    share(file)
                }
            },
            locateUrl = locateUrl,
            locateName = locateName,
            onLocated = {
                locateUrl = null
                locateName = null
            },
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

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        // intent 只有到这儿才拿得到（见 locateUrl 的注释）
        locateUrl = intent.getStringExtra("locateSourceUrl")
        locateName = intent.getStringExtra("locateSourceName")
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        locateUrl = intent.getStringExtra("locateSourceUrl")
        locateName = intent.getStringExtra("locateSourceName")
    }

    /** 按 url 取回实体：选中集合只存主键，动数据库要的是实体本身 */
    private fun List<RssSourceRow>.toSelection(urls: Set<String>): List<RssSource> = mapNotNull { sourceMap[it.sourceUrl] }.filter { it.sourceUrl in urls }

    /** 排序规则照旧版 upSourceFlow 里的那一段，域名分组优先于排序方式 */
    private fun sortSources(
        data: List<RssSource>,
        sort: RssSourceSort,
        ascending: Boolean,
        groupByDomain: Boolean,
    ): List<RssSource> {
        if (groupByDomain) {
            return data.sortedWith(
                compareBy<RssSource> { getSourceHost(it.sourceUrl) == "#" }
                    .thenBy { getSourceHost(it.sourceUrl) }
                    .thenByDescending { it.lastUpdateTime },
            )
        }
        return when (sort) {
            RssSourceSort.Name -> if (ascending) {
                data.sortedWith { o1, o2 -> o1.sourceName.cnCompare(o2.sourceName) }
            } else {
                data.sortedWith { o1, o2 -> o2.sourceName.cnCompare(o1.sourceName) }
            }

            RssSourceSort.Url -> if (ascending) {
                data.sortedBy { it.sourceUrl }
            } else {
                data.sortedByDescending { it.sourceUrl }
            }

            RssSourceSort.Update -> if (ascending) {
                data.sortedByDescending { it.lastUpdateTime }
            } else {
                data.sortedBy { it.lastUpdateTime }
            }

            RssSourceSort.Enable -> data.sortedWith { o1, o2 ->
                var sortNum = if (ascending) {
                    -o1.enabled.compareTo(o2.enabled)
                } else {
                    o1.enabled.compareTo(o2.enabled)
                }
                if (sortNum == 0) {
                    sortNum = o1.sourceName.cnCompare(o2.sourceName)
                }
                sortNum
            }

            else -> if (ascending) data else data.reversed()
        }
    }

    private fun getSourceHost(origin: String): String = hostMap.getOrPut(origin) {
        NetworkUtils.getSubDomainOrNull(origin) ?: "#"
    }

    private fun confirmDelete(source: RssSource) {
        deleteConfirm = Pair(
            getString(R.string.sure_del) + "\n" + source.sourceName,
            { viewModel.del(source) },
        )
    }

    private fun confirmDeleteSelection(selection: () -> List<RssSource>) {
        deleteConfirm = Pair(
            getString(R.string.sure_del),
            { viewModel.del(*selection().toTypedArray()) },
        )
    }

    private fun showAddToGroupDialog(selection: List<RssSource>) = showGroupDialog(R.string.add_group) { group ->
        viewModel.selectionAddToGroups(selection, group)
    }

    private fun showRemoveFromGroupDialog(selection: List<RssSource>) = showGroupDialog(R.string.remove_group) { group ->
        viewModel.selectionRemoveFromGroups(selection, group)
    }

    /** 加组/删组共用的输入框对话框：下拉候选是现有全部分组 */
    @SuppressLint("InflateParams")
    private fun showGroupDialog(title: Int, onOk: (String) -> Unit) {
        val allGroups = appDb.rssSourceDao.allGroups()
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

    private fun exportSelection(selection: List<RssSource>) {
        viewModel.saveToFile(selection) { file, name ->
            exportResult.launch {
                mode = HandleFileContract.EXPORT
                fileData = HandleFileContract.FileData(
                    name,
                    file,
                    "application/json",
                )
            }
        }
    }

    private val exportResult = registerForActivityResult(HandleFileContract()) {
        ExportResultHandler.handleExportResult(
            this,
            it,
            { text -> sendToClip(text) },
            StringUtils.RSS_SOURCE,
        )
    }

    private fun importDoc() {
        importDoc.launch {
            mode = HandleFileContract.FILE
            allowExtensions = arrayOf("txt", "json")
        }
    }

    private val importDoc = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            showDialogFragment(ImportRssSourceDialog(uri.toString()))
        }
    }

    private val qrCodeResult = registerForActivityResult(QrCodeResult()) {
        it ?: return@registerForActivityResult
        showDialogFragment(ImportRssSourceDialog(it))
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
                context = this@RssSourceActivity,
                lifecycleOwner = this@RssSourceActivity,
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
                    showDialogFragment(ImportRssSourceDialog(it))
                }
            }
            cancelButton()
        }
    }
}
