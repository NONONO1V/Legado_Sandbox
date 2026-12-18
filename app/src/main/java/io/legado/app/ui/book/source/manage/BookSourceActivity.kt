package io.legado.app.ui.book.source.manage

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.material.snackbar.Snackbar
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.constant.AppLog
import io.legado.app.constant.EventBus
import io.legado.app.data.appDb
import io.legado.app.data.entities.BookSourcePart
import io.legado.app.databinding.DialogEditTextBinding
import io.legado.app.help.ExportResultHandler
import io.legado.app.help.config.LocalConfig
import io.legado.app.lib.dialogs.alert
import io.legado.app.model.CheckSource
import io.legado.app.model.Debug
import io.legado.app.ui.association.ImportBookSourceDialog
import io.legado.app.ui.association.ImportUrlDialogHelper
import io.legado.app.ui.book.search.SearchActivity
import io.legado.app.ui.book.source.debug.BookSourceDebugActivity
import io.legado.app.ui.book.source.edit.BookSourceEditActivity
import io.legado.app.ui.book.source.edit.BookSourceEditLauncher
import io.legado.app.ui.browser.WebViewActivity
import io.legado.app.ui.config.CheckSourceConfig
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.login.SourceLoginActivity
import io.legado.app.ui.qrcode.QrCodeResult
import io.legado.app.utils.ACache
import io.legado.app.utils.NetworkUtils
import io.legado.app.utils.cnCompare
import io.legado.app.utils.dpToPx
import io.legado.app.utils.isAbsUrl
import io.legado.app.utils.launch
import io.legado.app.utils.observeEvent
import io.legado.app.utils.sendToClip
import io.legado.app.utils.share
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.showHelp
import io.legado.app.utils.splitNotBlank
import io.legado.app.utils.toGroupText
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.StringUtils
import io.legado.app.model.jsSource.JsSourceTemplate
import io.legado.app.model.jsSource.JsSourceUpsert
import io.legado.app.ui.code.CodeEditLauncher
import io.legado.app.ui.code.CodeEditActivity
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton

/**
 * 书源管理
 *
 * 已迁到 Compose：列表、拖拽排序、框选、排序与分组菜单全在 [BookSourceScreen] 里，这里只剩
 * 数据来源（DAO flow + 排序）、域名提取、校验任务的调度和必须 Activity 出面的事
 * （导入导出到文件、扫码、各种对话框）。
 *
 * 旧的 RecyclerView 实现被替换掉的部分：
 * - 原来写在 Adapter 里的选中集合、拖拽交换与域名标题 → Screen 里的 `Set<String>`、
 *   reorderable 和按组首显示的一行文本
 * - `DragSelectTouchHelper` 的滑动框选 → 自研的 `dragSelect`
 * - 顶栏的 AppCompat 菜单与动态 SubMenu → Screen 里的 DropdownMenu
 * - 校验消息的 300ms 重绘（`notifyItemRangeChanged` 带 payload）→ [checkTick] 自增触发重组
 *
 * 排序三项只在页面内保留（旧版也是内存变量，不落盘），与订阅源页落到 prefs 的做法不同。
 */
class BookSourceActivity : BaseComposeActivity() {

    private val viewModel by viewModels<BookSourceViewModel>()
    private val importRecordKey = "bookSourceRecordKey"

    /**
     * 跳进来时要定位到的书源，定位完就置空（旧版 tryLocateSource）。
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
     * url → 最新的实体。列表传进 Screen 的是 [BookSourceRow]（只带显示字段），
     * 改数据库要的是实体本身，所以这里留一份映射。
     */
    private val partMap = hashMapOf<String, BookSourcePart>()

    /** 校验消息的刷新计数，Screen 靠它重组（旧版是 300ms 一次 notifyItemRangeChanged） */
    private var checkTick by mutableIntStateOf(0)

    private var checkMessageRefreshJob: Job? = null
    private var snackBar: Snackbar? = null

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
        var sort by rememberSaveable { mutableStateOf(BookSourceSort.Default) }
        var sortAscending by rememberSaveable { mutableStateOf(true) }
        var groupByDomain by rememberSaveable { mutableStateOf(false) }

        val sources by remember(query, sort, sortAscending, groupByDomain) {
            val flow = when {
                query.isBlank() -> appDb.bookSourceDao.flowAll()
                query == getString(R.string.enabled) -> appDb.bookSourceDao.flowEnabled()
                query == getString(R.string.disabled) -> appDb.bookSourceDao.flowDisabled()
                query == getString(R.string.need_login) -> appDb.bookSourceDao.flowLogin()
                query == getString(R.string.no_group) -> appDb.bookSourceDao.flowNoGroup()
                query == getString(R.string.enabled_explore) -> appDb.bookSourceDao.flowEnabledExplore()
                query == getString(R.string.disabled_explore) -> appDb.bookSourceDao.flowDisabledExplore()
                query.startsWith("group:") -> {
                    appDb.bookSourceDao.flowGroupSearch(query.substringAfter("group:"))
                }

                else -> appDb.bookSourceDao.flowSearch(query)
            }
            // 不 import emit：显式 import 反而解析不到（扩展函数走隐式接收者）
            flow.flowOn(IO).catch {
                AppLog.put("书源界面更新书源出错", it)
                emit(emptyList())
            }.map { data ->
                val sorted = sortSources(data, sort, sortAscending, groupByDomain)
                partMap.clear()
                sorted.forEach { partMap[it.bookSourceUrl] = it }
                sorted.map { it.toRow() }
            }
        }.collectAsStateWithLifecycle(emptyList())

        val groups by remember {
            appDb.bookSourceDao.flowGroups()
        }.collectAsStateWithLifecycle(emptyList())

        /** 选中的实体，按当前列表顺序排好（校验要用首尾位置） */
        fun selection(): List<BookSourcePart> = sources.mapNotNull { partMap[it.url] }
            .filter { it.bookSourceUrl in selectedUrls }

        // 导出与「校验完成自动筛选」都在 Compose 之外触发（对话框回调、事件总线），
        // 拿不到 composition 里的状态，这里每次重组同步一份出来
        SideEffect {
            currentQuery = query
            currentSortAscending = sortAscending
            currentSort = sort
            currentGroups = groups
        }

        BookSourceScreen(
            sources = sources,
            groups = groups,
            query = query,
            onQueryChange = { query = it },
            selectedUrls = selectedUrls,
            onSelectionChange = { selectedUrls = it },
            sort = sort,
            sortAscending = sortAscending,
            groupByDomain = groupByDomain,
            onSortChange = { sort = it },
            onSortAscendingChange = { sortAscending = it },
            onGroupByDomainChange = { groupByDomain = it },
            hostOf = ::getSourceHost,
            checkTick = checkTick,
            onEnabledChange = { row, enabled ->
                partMap[row.url]?.let { viewModel.enable(enabled, listOf(it)) }
            },
            onEdit = { row ->
                lifecycleScope.launch {
                    BookSourceEditLauncher.open(this@BookSourceActivity, row.url)
                }
            },
            onDelete = { row -> partMap[row.url]?.let { confirmDelete(it) } },
            onToTop = { row ->
                // 旧版：升序时置顶就是置顶，降序时视觉上列表反过来了，要置底
                partMap[row.url]?.let {
                    if (sortAscending) viewModel.topSource(it) else viewModel.bottomSource(it)
                }
            },
            onToBottom = { row ->
                partMap[row.url]?.let {
                    if (sortAscending) viewModel.bottomSource(it) else viewModel.topSource(it)
                }
            },
            onReorder = { rows ->
                viewModel.upOrder(
                    rows.mapIndexedNotNull { index, row ->
                        partMap[row.url]?.copy(
                            customOrder = if (sortAscending) index else -index,
                        )
                    },
                )
            },
            onSearchBook = { row ->
                partMap[row.url]?.let { SearchActivity.start(this, it) }
            },
            onDebug = { row ->
                startActivity<BookSourceDebugActivity> {
                    putExtra("key", row.url)
                }
            },
            onLogin = { row ->
                startActivity<SourceLoginActivity> {
                    putExtra("type", "bookSource")
                    putExtra("key", row.url)
                }
            },
            onEnableExplore = { row, enable ->
                partMap[row.url]?.let { viewModel.enableExplore(enable, listOf(it)) }
            },
            onAddClick = { startActivity<BookSourceEditActivity>() },
            onAddJsSourceClick = {
                jsSourceEditor.launch(
                    Intent(this, CodeEditActivity::class.java).apply {
                        CodeEditLauncher.putText(this, JsSourceTemplate.NEW_SOURCE)
                        putExtra("title", getString(R.string.js_source_new))
                        putExtra("languageName", "source.js")
                        putExtra("cursorPosition", 0)
                    },
                )
            },
            onGroupManageClick = { showDialogFragment<GroupManageDialog>() },
            onImportLocalClick = { importDoc() },
            onImportOnlineClick = { showImportDialog() },
            onImportQrClick = { qrResult.launch() },
            onContentQueryClick = { showDialogFragment(SourceContentSearchDialog()) },
            onHelpClick = { showHelp("SourceMBookHelp") },
            onDeleteSelection = {
                confirmDeleteSelection { selection() }
            },
            onEnableSelection = { viewModel.enableSelection(selection()) },
            onDisableSelection = { viewModel.disableSelection(selection()) },
            onEnableExploreSelection = { viewModel.enableSelectExplore(selection()) },
            onDisableExploreSelection = { viewModel.disableSelectExplore(selection()) },
            onAddToGroupClick = { showAddToGroupDialog(selection()) },
            onRemoveFromGroupClick = { showRemoveFromGroupDialog(selection()) },
            onTopSelection = { viewModel.topSource(*selection().toTypedArray()) },
            onBottomSelection = { viewModel.bottomSource(*selection().toTypedArray()) },
            // 第二个参数是列表总数：ViewModel 拿「选中数 / 总数」决定导出选中项还是
            // 按当前筛选条件重取一次，传错会导出全部
            onExportSelection = { exportSelection(selection(), sources.size) },
            onShareSelection = {
                viewModel.saveToFile(selection(), sources.size, query, sortAscending, sort) { file, _ ->
                    share(file)
                }
            },
            onCheckSourceClick = { checkSource(selection(), sources) },
            onCheckSourceComposeClick = {
                startActivity<io.legado.app.ui.book.source.check.CheckSourceActivity>()
            },
            locateUrl = locateUrl,
            locateName = locateName,
            onLocated = {
                locateUrl = null
                locateName = null
            },
            // 旧版 finish() 里：搜索框非空时先清空搜索，再按一次才退出
            onBackClick = {
                if (query.isBlank()) {
                    finish()
                } else {
                    query = ""
                }
            },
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
        AppLog.put("BookSourceActivity启动: locateSourceUrl=$locateUrl, name=$locateName")
        resumeCheckSource()
        if (!LocalConfig.bookSourcesHelpVersionIsLast) {
            showHelp("SourceMBookHelp")
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        locateUrl = intent.getStringExtra("locateSourceUrl")
        locateName = intent.getStringExtra("locateSourceName")
        AppLog.put("BookSourceActivity onNewIntent: locateSourceUrl=$locateUrl, name=$locateName")
    }

    override fun onDestroy() {
        super.onDestroy()
        if (!Debug.isChecking) {
            Debug.debugMessageMap.clear()
        }
    }

    /**
     * 列表元素：只带界面需要的字段，全字段参与 equals，避免「改了状态界面不刷新」。
     *
     * 名称与分组分开存：分组在条目里单独占一行小字（上游 `f8f9b5ca5` 的样式），
     * 不再拼成「名称 (分组)」。顺带修好一处定位：`locateSourceName` 传进来的是纯名称，
     * 与拼接后的展示名比永远不等。
     */
    private fun BookSourcePart.toRow() = BookSourceRow(
        url = bookSourceUrl,
        name = bookSourceName,
        group = bookSourceGroup.toGroupText(),
        enabled = enabled,
        enabledExplore = enabledExplore,
        hasExploreUrl = hasExploreUrl,
        hasLoginUrl = hasLoginUrl,
    )

    /** 排序规则照旧版 upBookSource 里的那一段，域名分组优先于排序方式 */
    private fun sortSources(
        data: List<BookSourcePart>,
        sort: BookSourceSort,
        ascending: Boolean,
        groupByDomain: Boolean,
    ): List<BookSourcePart> {
        if (groupByDomain) {
            return data.sortedWith(
                compareBy<BookSourcePart> { getSourceHost(it.bookSourceUrl) == "#" }
                    .thenBy { getSourceHost(it.bookSourceUrl) }
                    .thenByDescending { it.lastUpdateTime },
            )
        }
        return when (sort) {
            BookSourceSort.Name -> if (ascending) {
                data.sortedWith { o1, o2 -> o1.bookSourceName.cnCompare(o2.bookSourceName) }
            } else {
                data.sortedWith { o1, o2 -> o2.bookSourceName.cnCompare(o1.bookSourceName) }
            }

            BookSourceSort.Url -> if (ascending) {
                data.sortedBy { it.bookSourceUrl }
            } else {
                data.sortedByDescending { it.bookSourceUrl }
            }

            BookSourceSort.Update -> if (ascending) {
                data.sortedByDescending { it.lastUpdateTime }
            } else {
                data.sortedBy { it.lastUpdateTime }
            }

            BookSourceSort.Respond -> if (ascending) {
                data.sortedBy { it.respondTime }
            } else {
                data.sortedByDescending { it.respondTime }
            }

            BookSourceSort.Weight -> if (ascending) {
                data.sortedBy { it.weight }
            } else {
                data.sortedByDescending { it.weight }
            }

            BookSourceSort.Enable -> data.sortedWith { o1, o2 ->
                var sortNum = if (ascending) {
                    -o1.enabled.compareTo(o2.enabled)
                } else {
                    o1.enabled.compareTo(o2.enabled)
                }
                if (sortNum == 0) {
                    sortNum = o1.bookSourceName.cnCompare(o2.bookSourceName)
                }
                sortNum
            }

            else -> if (ascending) data else data.reversed()
        }
    }

    private fun getSourceHost(origin: String): String = hostMap.getOrPut(origin) {
        NetworkUtils.getSubDomainOrNull(origin) ?: "#"
    }

    private fun confirmDelete(source: BookSourcePart) {
        deleteConfirm = Pair(
            getString(R.string.sure_del) + "\n" + source.bookSourceName,
            { viewModel.del(listOf(source)) },
        )
    }

    private fun confirmDeleteSelection(selection: () -> List<BookSourcePart>) {
        deleteConfirm = Pair(
            getString(R.string.sure_del),
            { viewModel.del(selection()) },
        )
    }

    private fun showAddToGroupDialog(selection: List<BookSourcePart>) = showGroupDialog(R.string.add_group) { group ->
        viewModel.selectionAddToGroups(selection, group)
    }

    private fun showRemoveFromGroupDialog(selection: List<BookSourcePart>) = showGroupDialog(R.string.remove_group) { group ->
        viewModel.selectionRemoveFromGroups(selection, group)
    }

    /** 加组/删组共用的输入框对话框：下拉候选是现有全部分组 */
    @SuppressLint("InflateParams")
    private fun showGroupDialog(title: Int, onOk: (String) -> Unit) {
        val allGroups = appDb.bookSourceDao.allGroups()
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

    private fun exportSelection(selection: List<BookSourcePart>, itemCount: Int) {
        viewModel.saveToFile(
            selection,
            itemCount,
            currentQuery,
            currentSortAscending,
            currentSort,
        ) { file, name ->
            exportDir.launch {
                mode = HandleFileContract.EXPORT
                fileData = HandleFileContract.FileData(
                    name,
                    file,
                    "application/json",
                )
            }
        }
    }

    /**
     * Compose 之外的回调（导出、事件总线）拿不到 composition 里的状态，
     * 这几个字段由 [ComposeContent] 里的 `SideEffect` 每次重组同步一次。
     */
    private var currentQuery: String = ""
    private var currentSortAscending: Boolean = true
    private var currentSort: BookSourceSort = BookSourceSort.Default
    private var currentGroups: List<String> = emptyList()

    /**
     * 校验：先要一个搜索关键字，再交给 [CheckSource]，之后 300ms 一次刷新消息。
     *
     * @param all 当前列表（按顺序），用来算校验区间在列表里的首尾位置
     */
    @SuppressLint("InflateParams")
    private fun checkSource(selection: List<BookSourcePart>, all: List<BookSourceRow>) {
        val dialog = alert(titleResource = R.string.search_book_key) {
            val alertBinding = DialogEditTextBinding.inflate(layoutInflater).apply {
                editView.hint = "search word"
                editView.setText(CheckSource.keyword)
            }
            customView { alertBinding.root }
            okButton {
                keepScreenOn(true)
                alertBinding.editView.text?.toString()?.let {
                    if (it.isNotEmpty()) {
                        CheckSource.keyword = it
                    }
                }
                CheckSource.start(this@BookSourceActivity, selection)
                val selectedUrlSet = selection.map { it.bookSourceUrl }.toHashSet()
                val positions = all.mapIndexedNotNull { index, row ->
                    index.takeIf { row.url in selectedUrlSet }
                }
                val firstItem = positions.minOrNull() ?: -1
                val lastItem = positions.maxOrNull() ?: -1
                Debug.isChecking = firstItem >= 0 && lastItem >= 0
                startCheckMessageRefreshJob()
            }
            neutralButton(R.string.check_source_config)
            cancelButton()
        }
        // 手动设置监听 避免点击打开校验设置后对话框关闭
        dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEUTRAL)?.setOnClickListener {
            showDialogFragment<CheckSourceConfig>()
        }
    }

    private fun resumeCheckSource() {
        if (!Debug.isChecking) {
            return
        }
        keepScreenOn(true)
        CheckSource.resume(this)
        startCheckMessageRefreshJob()
    }

    /**
     * 校验消息刷新：300ms 自增一次 [checkTick] 让列表重组。
     *
     * 旧版是 `notifyItemRangeChanged(firstItem, lastItem)` 只刷选中区间，这里刷整屏——
     * 消息存在 [Debug.debugMessageMap] 里，逐行判断区间反而要做一次额外的映射。
     * 顺带做了旧版 upCheckSourceMessage 里的兜底：校验结束后没结论的标成「校验失败」。
     */
    private fun startCheckMessageRefreshJob() {
        checkMessageRefreshJob?.cancel()
        checkMessageRefreshJob = lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (isActive) {
                    if (!Debug.isChecking) {
                        partMap.keys.forEach { url ->
                            val msg = Debug.debugMessageMap[url]
                            if (!msg.isNullOrEmpty() && !msg.contains(FINAL_MESSAGE_REGEX)) {
                                Debug.updateFinalMessage(url, "校验失败")
                            }
                        }
                    }
                    checkTick++
                    if (!Debug.isChecking) {
                        checkMessageRefreshJob?.cancel()
                    }
                    delay(300L)
                }
            }
        }
    }

    /** 与 Screen 里的终态判定保持同一条正则 */
    private val FINAL_MESSAGE_REGEX = Regex("成功|失败")

    override fun observeLiveBus() {
        observeEvent<String>(EventBus.CHECK_SOURCE) { msg ->
            snackBar?.setText(msg) ?: let {
                snackBar = Snackbar
                    .make(
                        findViewById(android.R.id.content),
                        msg,
                        Snackbar.LENGTH_INDEFINITE,
                    )
                    .setAction(R.string.cancel) {
                        CheckSource.stop(this)
                        Debug.finishChecking()
                    }.apply { show() }
            }
        }
        observeEvent<Int>(EventBus.CHECK_SOURCE_DONE) {
            keepScreenOn(false)
            snackBar?.dismiss()
            snackBar = null
            checkTick++
            if (currentGroups.any { it.contains("失效") } && currentQuery.isEmpty()) {
                toastOnUi("发现有失效书源，可搜索「失效」筛选！")
            }
        }
    }

    /**
     * 保持亮屏
     */
    private fun keepScreenOn(on: Boolean) {
        val isScreenOn =
            (window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0
        if (on == isScreenOn) return
        if (on) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private val jsSourceEditor = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@registerForActivityResult
        val script = CodeEditLauncher.readText(result.data) ?: return@registerForActivityResult
        lifecycleScope.launch {
            runCatching { JsSourceUpsert.save(script) }
                .onSuccess { source ->
                    toastOnUi(R.string.success)
                    // 新建完成直接进代码编辑页，用户可以接着调整脚本
                    startActivity<CodeEditActivity> {
                        putExtra(CodeEditActivity.EXTRA_JS_SOURCE_URL, source.bookSourceUrl)
                    }
                }
                .onFailure { error ->
                    toastOnUi(
                        getString(R.string.js_source_save_failed)
                            .format(error.localizedMessage.orEmpty()),
                    )
                    AppLog.put("新建JS书源失败:${error.localizedMessage}", error)
                }
        }
    }

    private val exportDir = registerForActivityResult(HandleFileContract()) {
        ExportResultHandler.handleExportResult(
            this,
            it,
            { text -> sendToClip(text) },
            StringUtils.BOOK_SOURCE,
        )
    }

    private fun importDoc() {
        importDoc.launch {
            mode = HandleFileContract.FILE
            allowExtensions = arrayOf("txt", "json", "js")
        }
    }

    private val importDoc = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            showDialogFragment(ImportBookSourceDialog(uri.toString()))
        }
    }

    private val qrResult = registerForActivityResult(QrCodeResult()) {
        it ?: return@registerForActivityResult
        showDialogFragment(ImportBookSourceDialog(it))
    }

    /**
     * 网络导入对话框
     */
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
                context = this@BookSourceActivity,
                lifecycleOwner = this@BookSourceActivity,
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
                    showDialogFragment(ImportBookSourceDialog(it))
                }
            }
            cancelButton()
        }
    }
}
