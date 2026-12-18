package io.legado.app.ui.main.bookshelf.style1

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.legado.app.constant.EventBus
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.main.MainActivity
import io.legado.app.ui.main.LocalMainHost
import io.legado.app.ui.main.MainHost
import io.legado.app.ui.main.MainNavState
import io.legado.app.ui.main.bookshelf.observeBookshelfTagSourceOnHost
import io.legado.app.ui.widget.number.InputNumberDialog
import io.legado.app.utils.observeEvent
import io.legado.app.utils.postEvent

/**
 * 书架页状态（由 [MainActivity] 持久持有）。
 *
 * 5 个 Tab 已直接挂在 `MainScreen` 的 `HorizontalPager` 上，页面滑出时 composable
 * 会销毁，但页内状态要留着：三个弹窗开关、编辑中的布局配置、两个刷新计数都放在这个普通
 * 状态类里，由宿主 `by lazy` 持有，不随页面重组重建。渲染部分见 [BookshelfPage]。
 *
 * 界面本体在 [BookshelfScreen]：顶栏 + 分组 Tab / 二级标签 chip + 分组分页。
 * 这里只留**页内**该做的事——把 [BookshelfScreen] 的交互接口接到宿主操作上、
 * 三个弹窗的开关状态（布局配置 / URL 加书 / 导入书单）、以及配置改动后的刷新信号。
 *
 * 宿主级能力（跳转、共享 View 弹窗、两个文件选择器、`WaitDialog`、`BookshelfViewModel`）
 * 已随阶段 1 迁到 [MainActivity] 的 `mainActions.bookshelf`；本类只经
 * `hostActions` 转接，宿主那部分不需要再动。
 *
 * 逻辑层（`BookshelfViewModel` / `MainViewModel` / DAO / 标签计算）原样复用，未改动。
 *
 * 分组切换两种模式（口径与 View 版一致，由 `AppConfig.dropdownSelectGroup` 决定）：
 * 1. Tab 模式（未勾选）：顶栏下方一行分组 Tab，可滑动点击切换，长按编辑分组
 * 2. 下拉模式（勾选）：顶栏标题换成「分组名 + ▾」，点击弹出分组列表
 */
@Stable
class BookshelfPageState(private val host: MainActivity) {

    /** 分组页 → 宿主的回抛桥（当前分组的书籍 / 分组 id），普通对象，不参与重组 */
    internal val bridge = BookshelfPageBridge()

    /** `BOOKSHELF_REFRESH` 计数：布局 / 边距 / 条目开关等非 Compose 配置变了以后重读 */
    var refreshTick by mutableIntStateOf(0)

    /** 标签源（`books` 表标签列）修订号：变了就要重算二级标签栏 */
    var tagSourceTick by mutableIntStateOf(0)

    /** 书架布局配置弹窗是否展开 */
    var showLayoutConfig by mutableStateOf(false)

    /** 布局配置弹窗里正在编辑的值；打开时从 `AppConfig` 读一次，确定时才写回 */
    var layoutConfig by mutableStateOf(readLayoutConfig())

    /** 「通过 URL 添加书籍」弹窗是否展开 */
    var showAddByUrlDialog by mutableStateOf(false)

    /** 「导入书单」弹窗是否展开 */
    var showImportDialog by mutableStateOf(false)

    /** 宿主侧操作（跳转 / 共享弹窗 / 文件选择器 / 加书任务），调用点原样保留 */
    private val hostActions get() = host.mainActions.bookshelf

    internal val actions: BookshelfActions by lazy {
        createActions()
    }

    init {
        // 加书进度与等待框已随 ViewModel 上提到宿主，这里不再需要观察
        host.observeEvent<String>(EventBus.BOOKSHELF_REFRESH) { refreshTick++ }
        // 智能标签数量随阅读进度等字段变化，写入方多且分散，靠事件必然漏发（见该函数说明）
        host.observeBookshelfTagSourceOnHost { tagSourceTick++ }
    }

    /** 数值选择器仍是平台对话框，由宿主拉起后把结果写回编辑中的配置 */
    fun pickNumber(
        title: String,
        min: Int,
        max: Int,
        current: Int,
        onResult: (Int) -> Unit,
    ) {
        InputNumberDialog(host)
            .setTitle(title)
            .setMinValue(min)
            .setMaxValue(max)
            .setValue(current)
            .show(onResult)
    }

    /** 打开布局配置弹窗：每次都从 `AppConfig` 重新读，避免残留上次未保存的编辑 */
    private fun openLayoutConfig() {
        layoutConfig = readLayoutConfig()
        showLayoutConfig = true
    }

    private fun readLayoutConfig(): BookshelfLayoutConfig {
        // 与旧版一致：越界的排序/书名显示下标直接归零，顺便把修正写回偏好
        val sort = AppConfig.bookshelfSort.takeIf { it in 0..5 } ?: run {
            AppConfig.bookshelfSort = 0
            0
        }
        val showBookname = AppConfig.showBookname.takeIf { it in 0..2 } ?: run {
            AppConfig.showBookname = 0
            0
        }
        return BookshelfLayoutConfig(
            bookLayout = AppConfig.bookLayout,
            showBookname = showBookname,
            bookshelfSort = sort,
            bookshelfMargin = AppConfig.bookshelfMargin,
            dropdownSelectGroup = AppConfig.dropdownSelectGroup,
            showBookBorder = AppConfig.showBookBorder,
            showMoreInfoInList = AppConfig.showMoreInfoInList,
            showCategoryInfoInList = AppConfig.showCategoryInfoInList,
            showIntroInList = AppConfig.showIntroInList,
            introLinesInList = AppConfig.introLinesInList,
            showBookshelfReadProgress = AppConfig.showBookshelfReadProgress,
            showUnread = AppConfig.showUnread,
            showLastUpdateTime = AppConfig.showLastUpdateTime,
            showWaitUpCount = AppConfig.showWaitUpCount,
            showBookshelfFastScroller = AppConfig.showBookshelfFastScroller,
            showBookshelfTagBar = AppConfig.showBookshelfTagBar,
        )
    }

    /**
     * 落库布局配置：逐项与 `AppConfig` 现值比对，只写变化项。
     *
     * 口径与旧版 `configBookshelf` 的 okButton 完全一致——哪些改动要整页重建、
     * 哪些只要刷新书架，都由这里决定。
     */
    fun applyLayoutConfig(config: BookshelfLayoutConfig) {
        var recreate = false
        var refreshBookshelf = false
        if (AppConfig.bookLayout != config.bookLayout) {
            AppConfig.bookLayout = config.bookLayout
            refreshBookshelf = true
        }
        if (AppConfig.showBookname != config.showBookname) {
            AppConfig.showBookname = config.showBookname
            refreshBookshelf = true
        }
        if (AppConfig.bookshelfMargin != config.bookshelfMargin) {
            AppConfig.bookshelfMargin = config.bookshelfMargin
            refreshBookshelf = true
        }
        if (AppConfig.showUnread != config.showUnread) {
            AppConfig.showUnread = config.showUnread
            postEvent(EventBus.BOOKSHELF_REFRESH, "")
        }
        if (AppConfig.showLastUpdateTime != config.showLastUpdateTime) {
            AppConfig.showLastUpdateTime = config.showLastUpdateTime
            postEvent(EventBus.BOOKSHELF_REFRESH, "")
        }
        if (AppConfig.showWaitUpCount != config.showWaitUpCount) {
            AppConfig.showWaitUpCount = config.showWaitUpCount
            host.mainViewModel.postUpBooksLiveData(true)
        }
        if (AppConfig.showBookshelfFastScroller != config.showBookshelfFastScroller) {
            AppConfig.showBookshelfFastScroller = config.showBookshelfFastScroller
            postEvent(EventBus.BOOKSHELF_REFRESH, "")
        }
        if (AppConfig.showBookshelfTagBar != config.showBookshelfTagBar) {
            AppConfig.showBookshelfTagBar = config.showBookshelfTagBar
            postEvent(EventBus.BOOKSHELF_REFRESH, "")
        }
        if (AppConfig.showMoreInfoInList != config.showMoreInfoInList) {
            AppConfig.showMoreInfoInList = config.showMoreInfoInList
            refreshBookshelf = true
        }
        if (AppConfig.showIntroInList != config.showIntroInList) {
            AppConfig.showIntroInList = config.showIntroInList
            refreshBookshelf = true
        }
        if (AppConfig.showCategoryInfoInList != config.showCategoryInfoInList) {
            AppConfig.showCategoryInfoInList = config.showCategoryInfoInList
            refreshBookshelf = true
        }
        if (AppConfig.showBookshelfReadProgress != config.showBookshelfReadProgress) {
            AppConfig.showBookshelfReadProgress = config.showBookshelfReadProgress
            refreshBookshelf = true
        }
        if (AppConfig.showBookBorder != config.showBookBorder) {
            AppConfig.showBookBorder = config.showBookBorder
            refreshBookshelf = true
        }
        if (AppConfig.introLinesInList != config.introLinesInList) {
            AppConfig.introLinesInList = config.introLinesInList
            refreshBookshelf = true
        }
        if (AppConfig.dropdownSelectGroup != config.dropdownSelectGroup) {
            AppConfig.dropdownSelectGroup = config.dropdownSelectGroup
            // 分组切换模式变了要重建 Activity 才能更新顶栏行为
            recreate = true
        }
        if (AppConfig.bookshelfSort != config.bookshelfSort) {
            AppConfig.bookshelfSort = config.bookshelfSort
            postEvent(EventBus.BOOKSHELF_REFRESH, "")
        }
        if (recreate) {
            postEvent(EventBus.RECREATE, "")
        } else if (refreshBookshelf) {
            postEvent(EventBus.BOOKSHELF_REFRESH, "")
        }
    }

    /**
     * 把 [BookshelfScreen] 的交互接口接到宿主操作上。
     *
     * 这里保留一层转接而不是把 [BookshelfActions] 整个搬进宿主：其中一半动作要带
     * 「当前可见分组」的数据（[bridge] 的字段），而 bridge 是页内状态——宿主拿到了也得
     * 反向问页面要。页面挂在 `MainScreen` 的 `HorizontalPager` 书架分支，这段转接原样保留。
     *
     * 三处仍是页内处理：`onAddUrl` / `onImport` 只负责开弹窗（弹窗内容与确认后的提交
     * 都走宿主动作）；`onLayoutConfig` 是纯配置读写，在 Compose 里用 `LocalContext` 就够。
     */
    private fun createActions(): BookshelfActions {
        val host = hostActions
        return BookshelfActions(
            onSearch = host.onSearch,
            onUpdateToc = {
                host.onUpdateToc(bridge.currentDisplays.toMinimalBooks(), bridge.onlyUpdateRead)
            },
            onAddLocal = host.onAddLocal,
            onAddRemote = host.onAddRemote,
            onAddUrl = { showAddByUrlDialog = true },
            onBookshelfManage = { host.onBookshelfManage(bridge.currentGroupId) },
            onCacheExport = { host.onCacheExport(bridge.currentGroupId) },
            onGroupManage = host.onGroupManage,
            onTagManage = { host.onTagManage(bridge.currentGroupId) },
            onLayoutConfig = ::openLayoutConfig,
            onExport = { host.onExport(bridge.currentDisplays.toMinimalBooks()) },
            onImport = { showImportDialog = true },
            onLog = host.onLog,
            onEditGroup = host.onEditGroup,
        )
    }
}

/**
 * 书架页渲染。
 *
 * 挂在 `MainScreen` 的 `HorizontalPager` 书架分支；主题与导航状态已由 `MainScreen`
 * 统一提供，这里只取参数 [navState] 读底栏内边距与回顶信号。
 * 状态与业务方法都在 [state]（[BookshelfPageState]）里。
 */
@Composable
fun BookshelfPage(
    state: BookshelfPageState,
    navState: MainNavState,
) {
    val host: MainHost = LocalMainHost.current
    val hostActions = host.mainActions.bookshelf
    BookshelfScreen(
        actions = state.actions,
        bridge = state.bridge,
        activityViewModel = host.mainViewModel,
        gotoTopTick = navState.bookshelfGotoTopTick,
        refreshTick = state.refreshTick,
        tagSourceTick = state.tagSourceTick,
    )
    if (state.showLayoutConfig) {
        BookshelfLayoutConfigDialog(
            config = state.layoutConfig,
            onChange = { state.layoutConfig = it },
            onDismiss = { state.showLayoutConfig = false },
            onConfirm = {
                state.applyLayoutConfig(state.layoutConfig)
                state.showLayoutConfig = false
            },
            onPickNumber = state::pickNumber,
        )
    }
    if (state.showAddByUrlDialog) {
        AddBookByUrlDialog(
            onDismiss = { state.showAddByUrlDialog = false },
            onConfirm = { url ->
                state.showAddByUrlDialog = false
                // 提交后由宿主亮等待框并逐条解析
                hostActions.onAddByUrl(url)
            },
        )
    }
    if (state.showImportDialog) {
        ImportBookshelfDialog(
            onDismiss = { state.showImportDialog = false },
            onPickFile = {
                state.showImportDialog = false
                // 分组 id 在这里取：点击时就该定下落点，选文件期间可能已经切组
                hostActions.onPickImportFile(state.bridge.currentGroupId)
            },
            onConfirm = { text ->
                state.showImportDialog = false
                hostActions.onImportText(text, state.bridge.currentGroupId)
            },
        )
    }
}
