@file:OptIn(ExperimentalMaterial3Api::class)

package io.legado.app.ui.main.bookshelf.style1

import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.legado.app.R
import io.legado.app.constant.AppLog
import io.legado.app.data.AppDatabase
import io.legado.app.data.appDb
import io.legado.app.data.dao.BookShelfDisplay
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookGroup
import io.legado.app.help.book.BookTagManagement
import io.legado.app.help.book.BookTagMatcher
import io.legado.app.help.book.toSmartTagSnapshot
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.book.info.BookInfoActivity
import io.legado.app.ui.main.MainViewModel
import io.legado.app.ui.main.bookshelf.BookshelfTagSelection
import io.legado.app.ui.main.bookshelf.compose.BookshelfBookItem
import io.legado.app.ui.main.bookshelf.compose.BookshelfDisplayConfig
import io.legado.app.ui.main.bookshelf.compose.buildBookshelfBookItems
import io.legado.app.ui.main.bookshelf.loadBookshelfTagBarData
import io.legado.app.ui.main.bookshelf.restoreTagSelection
import io.legado.app.ui.main.bookshelf.style1.books.BookshelfShelfContent
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.pageTopBarColors
import io.legado.app.utils.cnCompare
import io.legado.app.utils.flowWithLifecycleAndDatabaseChangeFirst
import io.legado.app.utils.startActivity
import io.legado.app.utils.startActivityForBook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import io.legado.app.ui.main.LocalBottomBarPadding
import io.legado.app.ui.main.compose.mainTopBarNavIcon
import io.legado.app.ui.widget.components.M3Select
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Input
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Output
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings

/**
 * 分组页回抛的展示列表 → 书籍列表。树形/树状字段不参与，只需要书本身，
 * 供宿主执行「更新目录」（[MainViewModel.upToc]）与「导出书单」。
 */
internal fun List<BookShelfDisplay>.toMinimalBooks(): List<Book> = map { it.toMinimalBook() }

/**
 * 书架页需要「页面之上」出面做的事。
 *
 * 这些动作都要用到 Android 侧能力（弹对话框、跳页面、选文件、拉起系统 UI），
 * 放进 Composable 里会让 Compose 层耦合一堆平台细节，所以统一以回调下传。
 *
 * 组装方是页面容器而不是宿主：一半动作要带「当前可见分组」的数据（见 [BookshelfPageBridge]），
 * 宿主拿到了也得反过来问页面要。宿主级能力收敛在 `BookshelfMainActions`，由容器转接。
 */
internal class BookshelfActions(
    /** 顶栏搜索：跳搜索页 */
    val onSearch: () -> Unit,
    /** 更新目录：作用在当前可见分组的书籍上 */
    val onUpdateToc: () -> Unit,
    val onAddLocal: () -> Unit,
    val onAddRemote: () -> Unit,
    val onAddUrl: () -> Unit,
    val onBookshelfManage: () -> Unit,
    val onCacheExport: () -> Unit,
    val onGroupManage: () -> Unit,
    val onTagManage: () -> Unit,
    /** 书架布局配置对话框 */
    val onLayoutConfig: () -> Unit,
    val onExport: () -> Unit,
    val onImport: () -> Unit,
    val onLog: () -> Unit,
    /** 长按分组 Tab / 下拉项：编辑该分组 */
    val onEditGroup: (BookGroup) -> Unit,
)

/**
 * 分组页 → 宿主的回抛桥。
 *
 * 菜单里的「更新目录 / 导出书单」要拿到当前分组的书籍，而列表数据只存在于当前可见的分组页里；
 * 用普通对象（非 Compose 状态）承接，赋值不会引发重组。
 */
internal class BookshelfPageBridge {

    /** 当前可见分组页的书籍（含筛选后的顺序） */
    var currentDisplays: List<BookShelfDisplay> = emptyList()

    /** 当前可见分组的 id（「书架管理 / 缓存导出 / 标签管理 / 导入书单」要带过去） */
    var currentGroupId: Long = 0

    /** 当前可见分组是否「只更新已读」 */
    var onlyUpdateRead: Boolean = false

    /**
     * 当前可见分组是否可下拉刷新（分组开了刷新且书架非空）。
     *
     * 唯一的响应式字段：下拉刷新容器上提到了宿主层（指示器要落在顶栏下缘、浮在分组/标签栏
     * 上方），要靠它门控 enabled，所以必须是 Compose 状态才能在切分组/增删书时更新；
     * 其余字段仍保持非状态——赋值不引发重组，仅供菜单回调同步读取。
     */
    var refreshEnabled: Boolean by mutableStateOf(false)
}

/**
 * 书架页（整页 Compose）。
 *
 * 布局自上而下：顶栏（M3 [TopAppBar]，下拉选分组模式下标题换成当前分组名 + 展开菜单）
 * → 分组 Tab 行 / 二级标签 chip 行（[BookshelfBar]）→ 分组分页（[HorizontalPager]，
 * 每页一个 [BookshelfGroupPage]，自带下拉刷新）。
 *
 * UI 直用 Material 3：顶栏 [TopAppBar]、菜单 [DropdownMenu]、下拉刷新 [PullToRefreshBox]、
 * 空态按钮 [Button]/[OutlinedButton]，配色与排版全部取 `MaterialTheme`。为与主壳其它 tab
 * 观感一致，顶栏保留「壁纸透色 + 主页面小标题」语义。
 *
 * 逻辑层（DAO / 标签计算 / 显示配置 / 条目建模）全部沿用原实现，这里只重写界面外壳：
 * 原先的 `TitleBar` + options menu + `ViewPager` + `SwipeRefreshLayout` + `ListPopupWindow`
 * 都换成了 Compose 组件，行为口径（切分组、标签筛选、下拉刷新、空态、回到顶部）保持不变。
 *
 * @param refreshTick `BOOKSHELF_REFRESH` 的计数：布局/边距/条目开关等非 Compose 配置变了以后，
 *   用它当 key 重新读一遍 [AppConfig]，避免把一堆开关都做成 Compose 状态
 * @param tagSourceTick 书籍标签源（`books` 表标签列）的修订号，用于重算二级标签栏
 */
@Composable
internal fun BookshelfScreen(
    actions: BookshelfActions,
    bridge: BookshelfPageBridge,
    activityViewModel: MainViewModel,
    bottomBarPadding: Dp = LocalBottomBarPadding.current,
    gotoTopTick: Int,
    refreshTick: Int,
    tagSourceTick: Int,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    // 顶栏取比内容深一档的表面色，与下方分组/内容拉开层次（设计稿口径）。
    // 壁纸 / 沉浸下 pageTopBarColors 仍返回透明，不会挡住壁纸。
    val topBarColors = pageTopBarColors(transparentWhenWallpaper = true, elevated = true)

    // 下拉刷新中：提到宿主层，供整页的 PullToRefreshBox 驱动指示器
    var isRefreshing by remember { mutableStateOf(false) }

    // ── 分组 ──────────────────────────────────────────────────────────────
    // 直接观察 DAO 的 show（SQL 里带「分组内有书才显示」的 exists 过滤），
    // 与原实现同一数据来源，不必在 Compose 侧重写一遍这套过滤规则
    var groups by remember { mutableStateOf<List<BookGroup>>(emptyList()) }
    // 是否已收到 DAO 的首个真实结果。初值 emptyList 只是占位，不能当成「分组全被隐藏」，
    // 否则每次进入书架都会误触发下面的防呆，把【全部】重新打开（表现为重进后自动恢复）。
    var groupsLoaded by remember { mutableStateOf(false) }
    DisposableEffect(lifecycleOwner) {
        val observer = Observer<List<BookGroup>> {
            groups = it
            groupsLoaded = true
        }
        appDb.bookGroupDao.show.observe(lifecycleOwner, observer)
        onDispose { appDb.bookGroupDao.show.removeObserver(observer) }
    }

    // 开关不是 Compose 状态：配置变化由 BOOKSHELF_REFRESH 触发重读
    val dropdownSelectGroup = remember(refreshTick) { AppConfig.dropdownSelectGroup }
    val showTagBarEnabled = remember(refreshTick) { AppConfig.showBookshelfTagBar }
    val displayConfig = remember(refreshTick) { BookshelfDisplayConfig.fromAppConfig() }

    val pagerState = rememberPagerState(pageCount = { groups.size })

    // 分组列表变化（增删/排序/重建）后回到上次停留的分组；
    // 用户手动翻页不改 groups，因此不会触发这里
    LaunchedEffect(groups, groupsLoaded) {
        if (!groupsLoaded) return@LaunchedEffect
        if (groups.isEmpty()) {
            // 防呆：所有分组都被隐藏时至少让「全部」可见（与原 upGroup 一致）
            appDb.bookGroupDao.enableGroup(BookGroup.IdAll)
            return@LaunchedEffect
        }
        val target = AppConfig.saveTabPosition.coerceIn(0, groups.size - 1)
        if (pagerState.currentPage != target) pagerState.scrollToPage(target)
    }
    LaunchedEffect(pagerState.settledPage, groups.size) {
        if (groups.isNotEmpty()) {
            AppConfig.saveTabPosition = pagerState.settledPage.coerceIn(0, groups.size - 1)
        }
    }

    val currentIndex = pagerState.currentPage.coerceIn(0, (groups.size - 1).coerceAtLeast(0))
    val currentGroup = groups.getOrNull(currentIndex)
    val currentGroupId = currentGroup?.groupId ?: 0L
    val groupNames = remember(groups) { groups.map { it.groupName } }

    // 当前分组 id 回抛给宿主（菜单里的书架管理 / 缓存导出 / 标签管理 / 导入书单都要它）
    LaunchedEffect(currentGroupId) { bridge.currentGroupId = currentGroupId }

    // ── 二级标签栏 ────────────────────────────────────────────────────────
    var tagLabels by remember { mutableStateOf<List<String>>(emptyList()) }

    /** 显示文本对应的原始标签值（[tagLabels] 是「全部 + tags 带计数」的展示版） */
    var rawTags by remember { mutableStateOf<List<String>>(emptyList()) }
    var selectedTagIndex by remember { mutableIntStateOf(0) }
    var tagBarGroupId by remember { mutableStateOf(0L) }
    var tagBarReady by remember { mutableStateOf(false) }
    val allTagText = stringResource(R.string.bookshelf_tag_all)

    LaunchedEffect(currentGroupId, showTagBarEnabled, tagSourceTick, refreshTick) {
        if (!showTagBarEnabled || currentGroup == null) {
            tagLabels = emptyList()
            rawTags = emptyList()
            selectedTagIndex = 0
            tagBarGroupId = 0L
            tagBarReady = false
            return@LaunchedEffect
        }
        // 同一分组内重载（详情页改标签、切主题都会触发）保留用户选中的标签；
        // 真的换了分组则回到「全部」，除非是主界面重建后要恢复的那一个
        val previous = if (tagBarGroupId == currentGroupId) {
            rawTags.getOrNull(selectedTagIndex - 1)
        } else {
            BookshelfTagSelection.consume(currentGroupId)
        }
        val (tags, tagCounts) = loadBookshelfTagBarData(context, currentGroupId)
        val newTagList = listOf("") + tags
        rawTags = tags
        tagLabels = newTagList.map { tag ->
            BookTagManagement.tagBarLabel(tag, allTagText, tagCounts[tag] ?: 0)
        }
        selectedTagIndex = newTagList.restoreTagSelection(previous)
        tagBarGroupId = currentGroupId
        tagBarReady = true
        BookshelfTagSelection.remember(currentGroupId, tags.getOrNull(selectedTagIndex - 1))
    }

    /** 当前生效的标签筛选值，null / 空串表示不筛 */
    val currentTagFilter = if (tagBarReady && selectedTagIndex > 0) {
        rawTags.getOrNull(selectedTagIndex - 1)
    } else {
        null
    }

    // ── 顶栏与菜单 ────────────────────────────────────────────────────────
    var showGroupMenu by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    val dropdownMode = dropdownSelectGroup && groups.isNotEmpty()

    /**
     * 切换分组：一律走 pager 动画。
     *
     * 不要加「点已选中的 Tab 就 return」的分支——`pagerState.currentPage` 随手势实时变化，
     * 页面默认停靠第 0 页，第一个分组 Tab 必然命中该分支而无法跳转（已踩坑）。
     * 已在该页时 animateScrollToPage 是无操作，无需特判。
     */
    fun selectGroup(index: Int) {
        if (index !in groups.indices) return
        scope.launch { pagerState.animateScrollToPage(index) }
    }

    // 整页关掉平台 overscroll（拉伸 / glow）。
    // 本页所有滚动容器（LazyColumn / LazyVerticalGrid / HorizontalPager /
    // BookshelfBar 的两个 horizontalScroll）都不再吃掉下拉位移，位移完整交给
    // PullRefreshLayout，屏幕上只剩 40dp 的圆形指示器。
    //
    // 为什么必须在最外层 provide，而不是给滚动容器传 `overscrollEffect = null`：
    // foundation 1.12 的 `ScrollableAreaNode.update` 里语义是
    // `useLocalOverscrollFactory = (overscrollEffect == null)` —— 传 null 不是「关掉」，
    // 而是「改用 `LocalOverscrollFactory`」，照样拿到平台拉伸效果（那条半径≈屏宽的
    // 圆弧）。真正关掉只有一条路：把 `LocalOverscrollFactory` 本身置空。
    CompositionLocalProvider(LocalOverscrollFactory provides null) {
        Scaffold(
            modifier = modifier,
            // 壁纸透色：容器透明，让 MainRoot 的壁纸层透上来，与主壳其它 tab 观感一致
            containerColor = Color.Transparent,
            // 与原生 Scaffold 的零 inset 配置一致：内容不叠加 systemBars inset，沉浸铺满；
            // TopAppBar 自身仍按 M3 默认处理 statusBars，顶栏不受影响。
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                TopAppBar(
                    navigationIcon = mainTopBarNavIcon(),
                    title = {
                        // 主壳统一大标题，与截图里的 M3 SmallTopAppBar 口径一致；
                        // 粗体对齐设计稿（仅覆盖字重，保留注入的自定义字体族）
                        val titleStyle = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        if (dropdownMode) {
                            // 标准 M3 外露下拉框：只读 TextField 作 anchor，触发器与菜单一体；
                            // 视觉代价是顶栏由大标题变为输入框样式（bodyLarge + 容器边框）
                            M3Select(
                                value = currentGroup?.groupName.orEmpty(),
                                expanded = showGroupMenu,
                                onExpandedChange = { showGroupMenu = it },
                            ) { dismiss ->
                                groups.forEachIndexed { index, group ->
                                    DropdownMenuItem(
                                        text = { Text(group.groupName) },
                                        leadingIcon = {
                                            RadioButton(
                                                selected = index == currentIndex,
                                                onClick = {},
                                            )
                                        },
                                        onClick = {
                                            dismiss()
                                            selectGroup(index)
                                        },
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = stringResource(R.string.bookshelf),
                                style = titleStyle,
                                maxLines = 1,
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = topBarColors.containerColor,
                    ),
                    actions = {
                        IconButton(onClick = actions.onSearch) {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = stringResource(R.string.search),
                                modifier = Modifier.size(AppIcons.lg),
                            )
                        }
                        Box {
                            IconButton(onClick = { showOverflowMenu = true }) {
                                Icon(
                                    imageVector = Icons.Outlined.MoreVert,
                                    contentDescription = stringResource(R.string.more),
                                    modifier = Modifier.size(AppIcons.lg),
                                )
                            }
                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false },
                            ) {
                                // M3 的 DropdownMenuItem 点击后不自动收起，故每个 onClick
                                // 里显式关窗（见 material3.md §6）。图标走 M3 的
                                // LocalContentColor 自动着色，无需像 Sh* 那样手动传 tint。
                                //
                                // 12 项按「加书 → 更新与数据 → 管理 → 其他」分四组，组间用
                                // HorizontalDivider 断开。
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.book_local)) },
                                    leadingIcon = { Icon(Icons.Outlined.FolderOpen, null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        actions.onAddLocal()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.add_remote_book)) },
                                    leadingIcon = { Icon(Icons.Outlined.Public, null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        actions.onAddRemote()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.add_url)) },
                                    leadingIcon = { Icon(Icons.Outlined.Link, null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        actions.onAddUrl()
                                    },
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.update_toc)) },
                                    leadingIcon = { Icon(Icons.Outlined.Refresh, null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        actions.onUpdateToc()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.cache_export)) },
                                    leadingIcon = { Icon(Icons.Outlined.Download, null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        actions.onCacheExport()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.import_bookshelf)) },
                                    leadingIcon = { Icon(Icons.Outlined.Input, null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        actions.onImport()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.export_bookshelf)) },
                                    leadingIcon = { Icon(Icons.Outlined.Output, null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        actions.onExport()
                                    },
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.bookshelf_management)) },
                                    leadingIcon = { Icon(Icons.Outlined.Settings, null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        actions.onBookshelfManage()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.group_manage)) },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Sort, null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        actions.onGroupManage()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.bookshelf_tag_manage)) },
                                    leadingIcon = { Icon(Icons.Outlined.Bookmark, null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        actions.onTagManage()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.bookshelf_layout)) },
                                    leadingIcon = { Icon(Icons.Outlined.GridView, null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        actions.onLayoutConfig()
                                    },
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.log)) },
                                    leadingIcon = { Icon(Icons.Outlined.Info, null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        actions.onLog()
                                    },
                                )
                            }
                        }
                    },
                )
            },
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
            ) {
                // 下拉刷新容器提到宿主层：指示器落在顶栏下缘（浮在分组/标签栏上方），
                // 手势经分页向上冒泡到这里的 nestedScroll 连接触发；刷新数据取当前可见分组
                // （经 bridge 回抛），启停由 onRefresh 内的 bridge.refreshEnabled 门控。
                // 不用 PullToRefreshBox 的 enabled 参数：门控放在这里跨版本都成立。
                PullToRefreshBox(
                    isRefreshing = isRefreshing,
                    onRefresh = {
                        val displays = bridge.currentDisplays
                        if (bridge.refreshEnabled && displays.isNotEmpty()) {
                            // 目录更新在后台跑（无完成回调），指示器转一小会儿再收起
                            isRefreshing = true
                            activityViewModel.upToc(displays.map { it.toMinimalBook() }, bridge.onlyUpdateRead)
                            scope.launch {
                                delay(RefreshSpinnerMs)
                                isRefreshing = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        BookshelfBar(
                            groupNames = groupNames,
                            selectedGroupIndex = currentIndex,
                            showGroupTabs = !dropdownSelectGroup,
                            onGroupClick = ::selectGroup,
                            onGroupLongClick = { index -> groups.getOrNull(index)?.let(actions.onEditGroup) },
                            tagLabels = tagLabels,
                            selectedTagIndex = selectedTagIndex,
                            showTagBar = tagBarReady,
                            onTagClick = { index ->
                                selectedTagIndex = index
                                BookshelfTagSelection.remember(currentGroupId, rawTags.getOrNull(index - 1))
                            },
                        )
                        // pager 的 overscroll 已由最外层 `LocalOverscrollFactory provides null`
                        // 统一关掉，这里不再需要单独传参数（传了反而是「改用局部」的语义）。
                        //
                        // 只有一组时关掉手势：本层是主界面 `HorizontalPager` 的嵌套子页，
                        // Compose 的 Pager 会把子页横向位移全部收走（外层 `onPostScroll`
                        // 固定返回 Zero，边界溢出的部分也传不出去）。没有第二组可翻时，
                        // 位移被这里吃掉、松手 snap 回原页，表现就是「往发现页划一下又弹回来」。
                        // 旧版 ViewPager 在 pageCount <= 1 时 onInterceptTouchEvent 返回 false，
                        // 手势本来就穿透到外层；这里补回同一语义。
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxSize(),
                            key = { index -> groups.getOrNull(index)?.groupId ?: index },
                            userScrollEnabled = groups.size > 1,
                        ) { pageIndex ->
                            val group = groups.getOrNull(pageIndex) ?: return@HorizontalPager
                            BookshelfGroupPage(
                                group = group,
                                isCurrentPage = pageIndex == currentIndex,
                                displayConfig = displayConfig,
                                tagFilter = currentTagFilter,
                                bottomBarPadding = bottomBarPadding,
                                gotoTopTick = gotoTopTick,
                                bridge = bridge,
                                activityViewModel = activityViewModel,
                                onAddLocal = actions.onAddLocal,
                                onAddUrl = actions.onAddUrl,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 单个分组页：书籍列表 + 下拉刷新 + 空态。
 *
 * 数据源、排序口径、标签筛选、条目建模与原 `BooksFragment` 一致；
 * 「更新中」角标跟随 [MainViewModel.onUpBooksLiveData]（每本书的更新状态都在里面），
 * 列表布局下「最后更新时间」每 30 秒重算一次相对时间。
 *
 * 空态要给出路：[onAddLocal] / [onAddUrl] 直接复用顶栏三点菜单里的两个加书入口，
 * 否则用户看到空白的书架只能自己去翻菜单。
 */
@Composable
private fun BookshelfGroupPage(
    group: BookGroup,
    isCurrentPage: Boolean,
    displayConfig: BookshelfDisplayConfig,
    tagFilter: String?,
    bottomBarPadding: Dp = LocalBottomBarPadding.current,
    gotoTopTick: Int,
    bridge: BookshelfPageBridge,
    activityViewModel: MainViewModel,
    onAddLocal: () -> Unit,
    onAddUrl: () -> Unit,
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val lifecycleOwner = LocalLifecycleOwner.current
    val lifecycle = lifecycleOwner.lifecycle

    var shelfDisplays by remember { mutableStateOf<List<BookShelfDisplay>>(emptyList()) }
    var shelfItems by remember { mutableStateOf<List<BookshelfBookItem>>(emptyList()) }

    val groupId = group.groupId
    val bookSort = group.getRealBookSort()
    val onlyUpdateRead = group.onlyUpdateRead
    val enableRefresh = group.enableRefresh

    // 标签筛选与条目建模都是 O(书籍数) 的逐本计算，留在 Default 线程的上游执行
    val shelfFlow = remember(groupId, bookSort, tagFilter, displayConfig) {
        appDb.bookDao.flowShelfByGroup(groupId).map { list ->
            val sorted = when (bookSort) {
                1 -> list.sortedByDescending { it.latestChapterTime }
                2 -> list.sortedWith { o1, o2 -> o1.name.cnCompare(o2.name) }
                3 -> list.sortedBy { it.order }
                // 综合排序 issue #3192
                4 -> list.sortedByDescending { max(it.latestChapterTime, it.durChapterTime) }
                5 -> list.sortedWith { o1, o2 -> o1.author.cnCompare(o2.author) }
                // SQL 已按 durChapterTime DESC 排序，无需再排
                else -> list
            }
            val filtered = if (tagFilter.isNullOrEmpty()) {
                sorted
            } else {
                val smartRules = BookTagMatcher.enabledRules(appContext)
                sorted.filter {
                    BookTagMatcher.matches(tagFilter, it.customTag, it.toSmartTagSnapshot(), smartRules)
                }
            }
            val items = buildBookshelfBookItems(
                context = appContext,
                displays = filtered,
                displayConfig = displayConfig,
                isUpdating = { activityViewModel.isUpdate(it) },
            )
            filtered to items
        }
    }

    LaunchedEffect(shelfFlow, lifecycle) {
        shelfFlow
            .flowWithLifecycleAndDatabaseChangeFirst(
                lifecycle,
                Lifecycle.State.STARTED,
                AppDatabase.BOOK_TABLE_NAME,
            )
            .catch { AppLog.put("书架更新出错", it) }
            .conflate()
            .flowOn(Dispatchers.Default)
            .collect { (displays, items) ->
                shelfDisplays = displays
                shelfItems = items
            }
    }

    // 「更新中」角标：更新状态都在 onUpBooksLiveData 里广播，变化时重建条目
    var upBooksState by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = Observer<Int> { upBooksState = it ?: 0 }
        activityViewModel.onUpBooksLiveData.observe(lifecycleOwner, observer)
        onDispose { activityViewModel.onUpBooksLiveData.removeObserver(observer) }
    }
    LaunchedEffect(upBooksState) {
        if (shelfDisplays.isEmpty()) return@LaunchedEffect
        val displays = shelfDisplays
        val config = displayConfig
        shelfItems = withContext(Dispatchers.Default) {
            buildBookshelfBookItems(appContext, displays, config) { activityViewModel.isUpdate(it) }
        }
    }

    // 列表布局下「最后更新时间」是相对时间，每 30 秒重算一次
    LaunchedEffect(displayConfig, lifecycleOwner, upBooksState) {
        if (!displayConfig.showLastUpdateTime || displayConfig.isGrid) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(30 * 1000)
                val displays = shelfDisplays
                if (displays.isNotEmpty()) {
                    val config = displayConfig
                    shelfItems = withContext(Dispatchers.Default) {
                        buildBookshelfBookItems(appContext, displays, config) {
                            activityViewModel.isUpdate(it)
                        }
                    }
                }
            }
        }
    }

    // 把当前可见分组的数据回抛给宿主：供「更新目录 / 导出书单」取当前分组书籍，
    // 并由宿主的整页下拉刷新容器据此门控 enabled（refreshEnabled）
    LaunchedEffect(isCurrentPage, shelfDisplays, onlyUpdateRead) {
        if (isCurrentPage) {
            bridge.currentDisplays = shelfDisplays
            bridge.onlyUpdateRead = onlyUpdateRead
            bridge.refreshEnabled = enableRefresh && shelfDisplays.isNotEmpty()
        }
    }

    val emptyText = stringResource(R.string.bookshelf_empty)

    /** 进书籍详情页：列表项由「点封面」触发，网格项仍由长按触发（见 [BookshelfShelfContent] 的说明） */
    fun openBookInfo(item: BookshelfBookItem) {
        val book = item.display.toMinimalBook()
        context.startActivity<BookInfoActivity> {
            putExtra("name", book.name)
            putExtra("author", book.author)
        }
    }

    // 下拉刷新容器与指示器已提到宿主层（落在顶栏下缘、浮在分组/标签栏上方）；
    // 这里只渲染列表内容。列表 overscroll 由 [BookshelfScreen] 最外层
    // `CompositionLocalProvider(LocalOverscrollFactory provides null)` 关掉。
    Box(modifier = Modifier.fillMaxSize()) {
        BookshelfShelfContent(
            shelfItems = shelfItems,
            displayConfig = displayConfig,
            bottomBarPadding = bottomBarPadding,
            // 回到顶部由宿主下发的 tick 驱动（Compose 侧按墨水屏模式自行选择动画或直跳），
            // 因此只需要一个 tick，不必像 View 版那样拆成「立即 / 动画」两个
            scrollToTopTick = gotoTopTick,
            immediateScrollToTopTick = 0,
            onBookClick = { item ->
                context.startActivityForBook(item.display.toMinimalBook())
            },
            onBookCoverClick = ::openBookInfo,
            onBookLongClick = ::openBookInfo,
        )
        if (shelfItems.isEmpty()) {
            // M3 无 Empty 组件：图标 + 文案 + 两个加书入口竖排，取色排版走 MaterialTheme
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
            ) {
                Icon(
                    imageVector = Icons.Outlined.LibraryBooks,
                    contentDescription = null,
                    modifier = Modifier.size(AppDimens.emptyStateIconSize),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = emptyText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    Button(onClick = onAddLocal) {
                        Text(stringResource(R.string.book_local))
                    }
                    OutlinedButton(onClick = onAddUrl) {
                        Text(stringResource(R.string.add_url))
                    }
                }
            }
        }
    }
}

/** 下拉刷新指示器最短停留时长：目录更新没有完成回调，用一个下限保证能看清转圈动画 */
private const val RefreshSpinnerMs = 600L
