@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package io.legado.app.ui.main.homepage

import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.legado.app.R
import io.legado.app.data.appDb
import io.legado.app.data.entities.RssStar
import io.legado.app.data.entities.SearchBook
import io.legado.app.domain.model.BookShelfState
import io.legado.app.domain.model.HomepageModuleType
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.ui.main.compose.mainTopBarNavIcon
import io.legado.app.ui.main.compose.rememberShowSnackbar
import io.legado.app.ui.main.homepage.manage.HomepageModuleManageSheet
import io.legado.app.ui.main.homepage.modules.BannerModule
import io.legado.app.ui.main.homepage.modules.ButtonGroupModule
import io.legado.app.ui.main.homepage.modules.CardModule
import io.legado.app.ui.main.homepage.modules.GridModule
import io.legado.app.ui.main.homepage.modules.GridRankingModule
import io.legado.app.ui.main.homepage.modules.HomepageModuleSkeleton
import io.legado.app.ui.main.homepage.modules.RankingModule
import io.legado.app.ui.main.homepage.modules.WaterfallItem
import io.legado.app.ui.rss.read.ReadRssActivity

import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.ripple
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.shwidget.BookBottomSheet
import io.legado.app.ui.widget.components.card.GlassCard
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.showHelp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.legado.app.ui.main.LocalBottomBarPadding
import androidx.compose.ui.unit.Dp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SpaceDashboard
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import io.legado.app.ui.theme.pageTopBarColors

/**
 * 首页主屏幕 Composable
 *
 * 负责展示首页模块列表，包括：
 * - 顶部栏（标题 + 模块管理入口）
 * - 空状态提示
 * - 各类型模块的内容渲染（Banner、卡片、网格、排行、瀑布流等）
 * - 模块管理底部弹窗
 *
 * @param viewModel 首页 ViewModel，提供 UI 状态和操作方法
 * @param onBookClick 书籍点击回调，传递书籍信息用于跳转详情页
 * @param onModuleHeaderClick 模块标题点击回调，用于跳转发现页
 */
@Composable
fun HomepageScreen(
    viewModel: HomepageViewModel = viewModel(),
    bottomBarPadding: Dp = LocalBottomBarPadding.current,
    onBookClick: (name: String?, author: String?, bookUrl: String, origin: String?, coverPath: String?) -> Unit,
    onModuleHeaderClick: (title: String?, sourceUrl: String, exploreUrl: String?) -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val showSnackbar = rememberShowSnackbar()
    var showManageSheet by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showLayoutMenu by remember { mutableStateOf(false) }
    val layoutMode by viewModel.layoutMode.collectAsStateWithLifecycle()
    val preloadMode by viewModel.preloadMode.collectAsStateWithLifecycle()

    // 书籍底部弹窗状态
    var showBookSheet by remember { mutableStateOf(false) }
    var selectedBook by remember { mutableStateOf<SearchBook?>(null) }
    var selectedBookShelfState by remember { mutableStateOf(BookShelfState.NOT_IN_SHELF) }

    LaunchedEffect(viewModel) {
        viewModel.effects.collectLatest { effect ->
            when (effect) {
                is HomepageEffect.NavigateToBookInfo ->
                    onBookClick(effect.name, effect.author, effect.bookUrl, effect.origin, effect.coverPath)

                is HomepageEffect.NavigateToExploreShow ->
                    onModuleHeaderClick(effect.title, effect.sourceUrl, effect.exploreUrl)

                is HomepageEffect.ShowSnackbar -> showSnackbar(effect.message)
            }
        }
    }

    // 构建管理操作回调
    val manageActions = remember(viewModel) {
        HomepageManageActions(
            onToggleSet = viewModel::toggleSet,
            onGetSourceModules = viewModel::getSourceModules,
            onSyncSourceModules = viewModel::syncSourceModules,
            onToggleModule = viewModel::toggleModule,
            onJoinModule = viewModel::joinModule,
            onAddCustomModule = viewModel::addCustomModule,
            onAddButtonGroupFromKinds = viewModel::addButtonGroupFromKinds,
            onGetExploreKinds = viewModel::getExploreKinds,
            onGetRssKinds = viewModel::getRssKinds,
            onAddRssCustomModule = viewModel::addRssCustomModule,
            onAddRssButtonGroupFromKinds = viewModel::addRssButtonGroupFromKinds,
            onAddRankingGroupFromKinds = viewModel::addRankingGroupFromKinds,
            onAddRssRankingGroupFromKinds = viewModel::addRssRankingGroupFromKinds,
            onUpdateModule = viewModel::updateModule,
            onDeleteModule = viewModel::deleteModule,
            onReorderModules = viewModel::reorderModules,
            onReorderSets = viewModel::reorderCustomSets,
            onSetCustomSetTitle = viewModel::setCustomSetTitle,
            onCreateCustomSet = viewModel::createCustomSet,
            onRenameCustomSet = viewModel::renameCustomSet,
            onDeleteCustomSet = viewModel::deleteCustomSet,
            onAssignModuleToCustomSet = viewModel::assignModuleToCustomSet,
        )
    }

    // 统一走原生 Scaffold（透明容器 + 不消费系统栏 inset），与其它页面同源；
    // 顶栏的状态栏 inset 由顶栏组件自己补（applyStatusBarInset）。
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier,
        topBar = {
            // 与书架 / 我的页同一口径：壁纸/沉浸下顶栏透明，不挡壁纸
    val topBarColors = pageTopBarColors(transparentWhenWallpaper = true, elevated = true)
            TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = topBarColors.containerColor,
                        scrolledContainerColor = topBarColors.containerColor,
                        navigationIconContentColor = topBarColors.contentColor,
                        titleContentColor = topBarColors.contentColor,
                        actionIconContentColor = topBarColors.contentColor,
                    ),
                    title = { Text(text = stringResource(R.string.homepage_title), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), maxLines = 1) },
                    navigationIcon = mainTopBarNavIcon(),
                    actions = {
                                // 模块管理
                                IconButton(onClick = { showManageSheet = true }) {
                                    Icon(imageVector = Icons.Outlined.Settings, contentDescription = stringResource(R.string.homepage_module_manage), modifier = Modifier.size(AppIcons.lg))
                                }
                                // 三点菜单（切换布局、帮助等）
                                Box {
                                    IconButton(onClick = { showOverflowMenu = true }) {
                                        Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.homepage_more), modifier = Modifier.size(AppIcons.lg))
                                    }
                                    DropdownMenu(expanded = showOverflowMenu, onDismissRequest = { showOverflowMenu = false }) {
                                        DropdownMenuItem(onClick = {
                                                showOverflowMenu = false
                                                showLayoutMenu = true
                                            }, text = { Text(text = stringResource(R.string.homepage_switch_layout)) })
                                        // 预加载开关（仅在分源Tab模式下显示）
                                        if (layoutMode == 1) {
                                            DropdownMenuItem(text = { Text(stringResource(R.string.homepage_preload)) }, leadingIcon = { Checkbox(checked = preloadMode == 1, onCheckedChange = null) }, onClick = {
                                                    viewModel.setPreloadMode(if (preloadMode == 0) 1 else 0)
                                                    showOverflowMenu = false
                                                })
                                        }
                                        DropdownMenuItem(onClick = {
                                                showOverflowMenu = false
                                                (context as? AppCompatActivity)?.showDialogFragment<AppLogDialog>()
                                            }, text = { Text(text = stringResource(R.string.log)) })
                                        DropdownMenuItem(onClick = {
                                                showOverflowMenu = false
                                                (context as? AppCompatActivity)?.showHelp("homepageHelp")
                                            }, text = { Text(text = stringResource(R.string.homepage_help)) })
                                    }
                                    // 布局选择子菜单
                                    DropdownMenu(expanded = showLayoutMenu, onDismissRequest = { showLayoutMenu = false }) {
                                        DropdownMenuItem(text = { Text(stringResource(R.string.homepage_layout_mixed)) }, leadingIcon = {
                                                if (layoutMode == 0) {
                                                    Icon(imageVector = Icons.Outlined.SpaceDashboard, contentDescription = null)
                                                }
                                            }, onClick = {
                                                viewModel.setLayoutMode(0)
                                                showLayoutMenu = false
                                            })
                                        DropdownMenuItem(text = { Text(stringResource(R.string.homepage_layout_source_tab)) }, leadingIcon = {
                                                if (layoutMode == 1) {
                                                    Icon(imageVector = Icons.Outlined.GridView, contentDescription = null)
                                                }
                                            }, onClick = {
                                                viewModel.setLayoutMode(1)
                                                showLayoutMenu = false
                                            })
                                    }
                                }
                            },
                )
        },
    ) { paddingValues ->
        if (uiState.modules.isEmpty() && !uiState.isRefreshing) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.Center,
            ) {
                // 空态与书架同规格（图标 + CTA）：原为两行纯文字，
                // 用户看到空首页没有任何出路。刷新走 viewModel，添加模块开管理弹窗
                // （顶栏齿轮的同款动作）。empty_desc 文案本就指向「配置首页模块」，
                // 与「添加模块」按钮语义一致，无需另写
                run {
                    val emptyModifier: Modifier = Modifier
                    val emptyIcon: (@Composable () -> Unit)? = {
                        Icon(imageVector = Icons.Outlined.SpaceDashboard, contentDescription = null, modifier = Modifier.size(AppDimens.emptyStateIconSize), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    val emptyTitle: String? = stringResource(R.string.homepage_empty_title)
                    val emptyDescription: String? = stringResource(R.string.homepage_empty_desc)
                    val emptyTitleColor: Color? = null
                    val emptyActions: (@Composable () -> Unit)? = {
                        Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                            OutlinedButton(onClick = { viewModel.onRefresh() }, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.refresh)) }
                            Button(onClick = { showManageSheet = true }, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.homepage_module_manage)) }
                        }
                    }
                    Column(
                        modifier = emptyModifier.padding(horizontal = AppSpacing.xxl, vertical = AppSpacing.xxl),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        if (emptyIcon != null) {
                            Box(modifier = Modifier.padding(bottom = AppSpacing.lg)) {
                                emptyIcon()
                            }
                        }
                        if (emptyTitle != null) {
                            Text(
                                text = emptyTitle,
                                style = MaterialTheme.typography.titleMedium.copy(textAlign = TextAlign.Center),
                                color = emptyTitleColor ?: MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        if (emptyTitle != null && emptyDescription != null) {
                            Spacer(modifier = Modifier.height(AppSpacing.sm))
                        }
                        if (emptyDescription != null) {
                            Text(
                                text = emptyDescription,
                                style = MaterialTheme.typography.bodyMedium.copy(textAlign = TextAlign.Center),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (emptyActions != null) {
                            Spacer(modifier = Modifier.height(AppSpacing.lg))
                            emptyActions()
                        }
                    }
                }
            }
        } else if (layoutMode == 1) {
            // 分源Tab 模式：按集分组，Tab 切换展示
            SourceTabLayout(
                modules = uiState.modules,
                sets = uiState.manageState.sets,
                paddingValues = paddingValues,
                bottomBarPadding = bottomBarPadding,
                viewModel = viewModel,
                context = context,
                isRefreshing = uiState.isRefreshing,
                onRefresh = viewModel::onRefresh,
                onBookLongClick = { book ->
                    selectedBook = book
                    selectedBookShelfState = viewModel.getCurrentBookShelfState(book)
                    showBookSheet = true
                },
            )
        } else {
            // 混合列表 模式：所有模块在一个列表中展示，无限类型模块排在底部
            val sortedModules = uiState.modules.sortedBy { module ->
                if (HomepageViewModel.isInfinite(module.type.key, null)) 1 else 0
            }
            // 使用 rememberLazyListState 保存滚动位置，避免 Fragment 重建时丢失
            val listState = rememberLazyListState()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
            ) {
                PullToRefreshBox(
                    isRefreshing = uiState.isRefreshing,
                    onRefresh = { viewModel.onRefresh() },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    // 关掉列表自身 overscroll：平台拉伸效果会先吃掉下拉位移，
                    // PullToRefreshBox 的 nested scroll 连接就收不到 available
                    CompositionLocalProvider(LocalOverscrollFactory provides null) {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(
                                top = 8.dp,
                                bottom = 8.dp + bottomBarPadding,
                            ),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            items(sortedModules, key = { it.globalId }) { module ->
                                HomepageModuleItem(
                                    module = module,
                                    viewModel = viewModel,
                                    onBookClick = { book ->
                                        viewModel.onBookClick(book)
                                    },
                                    onBookLongClick = { book ->
                                        selectedBook = book
                                        selectedBookShelfState = viewModel.getCurrentBookShelfState(book)
                                        showBookSheet = true
                                    },
                                    onModuleHeaderClick = { title, sourceUrl, exploreUrl ->
                                        viewModel.onModuleHeaderClick(sourceUrl, exploreUrl, title)
                                    },
                                )
                            }
                        }
                    }
                }
                // 悬浮回到顶部按钮
                ScrollToTopFab(
                    listState = listState,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(
                            end = 16.dp,
                            bottom = 16.dp + bottomBarPadding,
                        ),
                )
            }
        }
    }

    // 模块管理弹窗
    HomepageModuleManageSheet(
        show = showManageSheet,
        onDismiss = { showManageSheet = false },
        state = uiState.manageState,
        actions = manageActions,
    )

    // 书籍底部弹窗
    val isRssArticle = remember(selectedBook) {
        selectedBook?.let { book ->
            appDb.rssSourceDao.has(book.origin)
        } ?: false
    }
    BookBottomSheet(
        show = showBookSheet,
        book = selectedBook,
        shelfState = selectedBookShelfState,
        onDismiss = { showBookSheet = false },
        onAddToShelf = { book -> viewModel.onAddToShelf(book) },
        onShowInfo = { book ->
            viewModel.onBookClick(book)
        },
        isRssArticle = isRssArticle,
        onAddToFavorites = if (isRssArticle) {
            { book ->
                coroutineScope.launch {
                    withContext(kotlinx.coroutines.Dispatchers.IO) {
                        appDb.rssStarDao.insert(
                            RssStar(
                                origin = book.origin,
                                title = book.name,
                                link = book.bookUrl,
                                description = book.intro,
                                image = book.coverUrl,
                                pubDate = book.latestChapterTitle,
                            ),
                        )
                    }
                    showSnackbar(context.getString(R.string.added_to_favorites))
                }
            }
        } else {
            null
        },
        onViewContent = if (isRssArticle) {
            { book ->
                ReadRssActivity.start(
                    context,
                    false,
                    book.origin,
                    book.name,
                    book.bookUrl,
                )
            }
        } else {
            null
        },
    )
}

/**
 * 分源Tab 布局
 *
 * 使用管理状态中的集列表作为Tab来源，确保Tab顺序与集排序同步更新。
 * 通过 Tab 切换展示不同集的模块，适用于书源较多、希望分源浏览的场景。
 */
@Composable
private fun SourceTabLayout(
    modules: List<HomepageModuleUi>,
    sets: List<HomepageSourceManageUi>,
    paddingValues: PaddingValues,
    bottomBarPadding: Dp = LocalBottomBarPadding.current,
    viewModel: HomepageViewModel,
    context: android.content.Context,
    isRefreshing: Boolean,
    onRefresh: (String?) -> Unit,
    onBookLongClick: (SearchBook) -> Unit,
) {
    // 使用管理状态中的集列表作为Tab来源，确保顺序与排序同步
    // 只显示已选中且有模块的集
    val selectedSets = remember(sets) {
        sets.filter { it.isSelected && it.moduleCount > 0 }
    }
    val pagerState = rememberPagerState(pageCount = { selectedSets.size.coerceAtLeast(1) })
    var selectedTabIndex by remember { mutableStateOf(0) }
    val coroutineScope = rememberCoroutineScope()

    // 同步 pagerState.settledPage 和 selectedTabIndex
    // 使用 settledPage 而不是 currentPage，确保只有页面稳定后才触发加载
    LaunchedEffect(pagerState.settledPage) {
        selectedTabIndex = pagerState.settledPage
    }

    // 更新 ViewModel 中的当前Tab索引和集列表（用于预加载控制）
    // 使用 settledPage 确保只有页面稳定后才触发加载
    LaunchedEffect(pagerState.settledPage, selectedSets) {
        viewModel.updateCurrentTab(pagerState.settledPage, selectedSets)
    }

    // 确保 selectedTabIndex 不越界
    LaunchedEffect(selectedSets.size) {
        if (selectedTabIndex >= selectedSets.size) {
            selectedTabIndex = 0
            pagerState.scrollToPage(0)
        }
    }

    // 确保 selectedTabIndex 不越界（组合期间立即生效，防止隐藏集后索引越界崩溃）
    val safeTabIndex = if (selectedSets.isEmpty()) 0 else selectedTabIndex.coerceIn(0, selectedSets.lastIndex)

    val layoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
    // 跟踪当前页面的滚动状态，用于悬浮回到顶部按钮
    val currentPageListState = remember { mutableStateOf<LazyListState?>(null) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                top = paddingValues.calculateTopPadding(),
                bottom = paddingValues.calculateBottomPadding(),
                start = paddingValues.calculateLeftPadding(layoutDirection),
                end = paddingValues.calculateRightPadding(layoutDirection),
            ),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (selectedSets.isEmpty()) return@Column
            // Tab 栏：分段型原生标签栏（2026-10-26 由下划线标签栏统一换入，
            // 书架分组栏除外）。原为手写 Row + BasicText + 2dp 下划线、36dp 高——低于
            // 无障碍触摸目标下限，故旧迁移特意设了 44dp 项高，换组件后用标签栏的
            // height 槽位保住这个值（标签栏默认内容高约 36dp）。
            // M3 PrimaryScrollableTabRow：集多时可横向滚动，原生 indicator 动画。
            // 左内边距 16dp 与模块卡片的水平边距对齐
            val tabNames = remember(selectedSets) { selectedSets.map { it.sourceName } }
            PrimaryScrollableTabRow(
                selectedTabIndex = safeTabIndex,
                modifier = Modifier.padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = AppSpacing.xs,
                ),
                edgePadding = 0.dp,
            ) {
                tabNames.forEachIndexed { index, label ->
                    Tab(
                        selected = index == safeTabIndex,
                        onClick = {
                            selectedTabIndex = index
                            coroutineScope.launch {
                                pagerState.animateScrollToPage(index)
                            }
                        },
                        text = { Text(text = label, maxLines = 1) },
                    )
                }
            }
            // 使用 HorizontalPager 实现左右滑动切换书源集
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                key = { index -> selectedSets.getOrNull(index)?.sourceUrl ?: index },
            ) { pageIndex ->
                // 当前选中 Tab 对应的集
                val currentSet = selectedSets.getOrNull(pageIndex)
                // 根据集过滤模块：自定义集使用 customSetId 匹配，书源集使用 sourceUrl 匹配
                val currentModules = remember(modules, currentSet) {
                    val filtered = modules.filter { module ->
                        if (currentSet?.isCustomSet == true) {
                            val setId = HomepageViewModel.customSetIdFromUrl(currentSet.sourceUrl)
                            module.customSetId == setId
                        } else {
                            // 书源集：集 URL 格式为 src_<书源URL>，模块的 customSetId 也是 src_<书源URL>
                            module.customSetId == currentSet?.sourceUrl
                        }
                    }
                    // 无限类型模块排在底部
                    filtered.sortedBy { module ->
                        if (HomepageViewModel.isInfinite(module.type.key, null)) 1 else 0
                    }
                }
                val currentSetName = currentSet?.sourceName
                // 使用 rememberSaveable 保存每个页面的滚动位置
                val listStateKey = "homepage_tab_${currentSet?.sourceUrl ?: pageIndex}"
                val listState = rememberSaveable(saver = LazyListState.Saver) {
                    LazyListState()
                }
                // 更新当前页面的滚动状态引用，用于悬浮回到顶部按钮
                // 直接在组合期间赋值，确保页面重组时引用始终同步
                if (pagerState.settledPage == pageIndex) {
                    currentPageListState.value = listState
                }
                // 直接从 ViewModel 观察刷新状态，确保每页独立接收状态变更
                // 绕过 HorizontalPager 页面缓存导致的状态传播延迟
                val pageIsRefreshing by viewModel.uiState.map { it.isRefreshing }.collectAsStateWithLifecycle(false)
                PullToRefreshBox(
                    isRefreshing = pageIsRefreshing,
                    onRefresh = { onRefresh(currentSetName) },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    // 关掉列表自身 overscroll：平台拉伸效果会先吃掉下拉位移，
                    // PullToRefreshBox 的 nested scroll 连接就收不到 available
                    CompositionLocalProvider(LocalOverscrollFactory provides null) {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(
                                top = 8.dp,
                                bottom = 8.dp + bottomBarPadding,
                            ),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            items(currentModules, key = { it.globalId }) { module ->
                                HomepageModuleItem(
                                    module = module,
                                    viewModel = viewModel,
                                    onBookClick = { book ->
                                        viewModel.onBookClick(book)
                                    },
                                    onBookLongClick = onBookLongClick,
                                    onModuleHeaderClick = { title, sourceUrl, exploreUrl ->
                                        viewModel.onModuleHeaderClick(sourceUrl, exploreUrl, title)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
        // 悬浮回到顶部按钮
        currentPageListState.value?.let { state ->
            ScrollToTopFab(
                listState = state,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(
                        end = 16.dp,
                        bottom = 16.dp + bottomBarPadding,
                    ),
            )
        }
    }
}

@Composable
private fun HomepageModuleItem(
    module: HomepageModuleUi,
    viewModel: HomepageViewModel,
    onBookClick: (SearchBook) -> Unit,
    onBookLongClick: (SearchBook) -> Unit,
    onModuleHeaderClick: (title: String?, sourceUrl: String, exploreUrl: String?) -> Unit,
) {

    Column(modifier = Modifier.fillMaxWidth()) {
        // 排行榜多 Tab 模式下，获取当前选中 Tab 的 exploreUrl
        val rankingTabState = module.state as? ModuleLoadState.RankingTabs
        val isRankingTabs = rankingTabState != null
        val rankingCurrentExploreUrl = rankingTabState
            ?.tabs?.getOrNull(rankingTabState.selectedIndex)?.exploreUrl
        // 箭头显示逻辑：多 Tab 时在 Tab 栏 → 标题行不显示；单 Tab 或无 Tab 时在标题行显示
        val hasArrow = (
            (module.exploreUrl != null || rankingCurrentExploreUrl != null) &&
                module.type != HomepageModuleType.ButtonGroup &&
                (!isRankingTabs || (rankingTabState?.tabs?.size ?: 0) <= 1)
            )

        // 模块标题。vertical 从 2dp 提到 xs(4dp)：整行可点击跳发现页，
        // 2dp 时行高约 22dp，触摸目标偏矮
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = AppSpacing.xs)
                .then(
                    if (module.type != HomepageModuleType.ButtonGroup) {
                        Modifier.clickable {
                            onModuleHeaderClick(
                                module.title,
                                module.sourceUrl,
                                rankingCurrentExploreUrl ?: module.exploreUrl,
                            )
                        }
                    } else {
                        Modifier
                    },
                ),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = module.title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (hasArrow) {
                Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = stringResource(R.string.homepage_more), modifier = Modifier.padding(start = 8.dp).size(AppIcons.md), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        // Module content
        Box(
            modifier = Modifier.padding(horizontal = 16.dp),
        ) {
            when (val state = module.state) {
                is ModuleLoadState.Loading -> {
                    HomepageModuleSkeleton(type = module.type)
                }

                is ModuleLoadState.Error -> {
                    // 圆角走 GlassCard 默认 16dp（原显式 12dp）：同页外卡统一一档
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = stringResource(R.string.homepage_load_failed),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.error,
                                ),
                            )
                            Text(
                                text = stringResource(R.string.homepage_click_retry),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.primary,
                                ),
                                modifier = Modifier
                                    .padding(top = 4.dp)
                                    .clickable { viewModel.retryModule(module.globalId) },
                            )
                        }
                    }
                }

                is ModuleLoadState.Loaded -> {
                    when (module.type) {
                        HomepageModuleType.Banner -> BannerModule(
                            books = state.books,
                            onClick = { book, _ -> onBookClick(book) },
                            onLongClick = { book, _ -> onBookLongClick(book) },
                        )

                        HomepageModuleType.Card -> CardModule(
                            books = state.books,
                            onClick = { book, _ -> onBookClick(book) },
                            onLongClick = { book, _ -> onBookLongClick(book) },
                        )

                        HomepageModuleType.Grid, HomepageModuleType.InfiniteGrid -> Column(modifier = Modifier.fillMaxWidth()) {
                            GridModule(
                                books = state.books,
                                onClick = { book, _ -> onBookClick(book) },
                                onLongClick = { book, _ -> onBookLongClick(book) },
                                maxRows = if (module.type == HomepageModuleType.InfiniteGrid) null else 2,
                            )
                            // 无限网格显示加载更多
                            if (module.type == HomepageModuleType.InfiniteGrid && state.hasMore) {
                                LoadMoreFooter(
                                    isLoading = state.isLoadingMore,
                                    onClick = { viewModel.loadMoreModule(module.globalId) },
                                )
                            }
                        }

                        HomepageModuleType.Ranking -> AutoLoadMoreContainer(
                            enabled = state.hasMore,
                            isLoading = state.isLoadingMore,
                            onLoadMore = { viewModel.loadMoreModule(module.globalId) },
                        ) {
                            RankingModule(
                                books = state.books,
                                onClick = { book, _ -> onBookClick(book) },
                                onLongClick = { book, _ -> onBookLongClick(book) },
                            )
                        }

                        HomepageModuleType.GridRanking -> GridRankingModule(
                            books = state.books,
                            onClick = { item -> onBookClick(item.book) },
                            onLongClick = { item -> onBookLongClick(item.book) },
                            onLoadMore = if (state.hasMore && !state.isLoadingMore) {
                                { viewModel.loadMoreModule(module.globalId) }
                            } else {
                                null
                            },
                        )

                        HomepageModuleType.Waterfall -> {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                // 瀑布流布局 - 使用 Column+Row 实现两列，避免 LazyGrid 嵌套需要固定高度
                                val displayBooks = state.books
                                val leftColumn = displayBooks.filterIndexed { index, _ -> index % 2 == 0 }
                                val rightColumn = displayBooks.filterIndexed { index, _ -> index % 2 == 1 }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        leftColumn.forEach { item ->
                                            WaterfallItem(
                                                book = item,
                                                onClick = { onBookClick(item.book) },
                                                onLongClick = { onBookLongClick(item.book) },
                                            )
                                        }
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        rightColumn.forEach { item ->
                                            WaterfallItem(
                                                book = item,
                                                onClick = { onBookClick(item.book) },
                                                onLongClick = { onBookLongClick(item.book) },
                                            )
                                        }
                                    }
                                }
                                // 加载更多
                                if (state.hasMore) {
                                    LoadMoreFooter(
                                        isLoading = state.isLoadingMore,
                                        onClick = { viewModel.loadMoreModule(module.globalId) },
                                    )
                                }
                            }
                        }

                        HomepageModuleType.ButtonGroup -> {}
                        HomepageModuleType.Unknown -> {}
                    }
                }

                is ModuleLoadState.Buttons -> {
                    ButtonGroupModule(
                        kinds = state.kinds,
                        sourceUrl = module.sourceUrl,
                        onKindClick = { sourceUrl, url, kindTitle ->
                            viewModel.onKindUrlClick(sourceUrl, url, kindTitle)
                        },
                    )
                }

                is ModuleLoadState.RankingTabs -> {
                    RankingTabsModule(
                        tabs = state.tabs,
                        selectedIndex = state.selectedIndex,
                        moduleType = module.type,
                        globalId = module.globalId,
                        onTabSelected = { index ->
                            viewModel.selectRankingTab(module.globalId, index)
                        },
                        onBookClick = onBookClick,
                        onBookLongClick = onBookLongClick,
                        onArrowClick = { tab ->
                            onModuleHeaderClick(tab.title, module.sourceUrl, tab.exploreUrl)
                        },
                        onLoadMore = { tabIndex ->
                            viewModel.loadMoreRankingTab(module.globalId, tabIndex)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun LoadMoreFooter(
    isLoading: Boolean,
    onClick: () -> Unit,
) {
    if (isLoading) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 转圈放大到 14dp：6dp 时 loading 指示几乎不可见
            CircularProgressIndicator(modifier = Modifier.size(14.dp).size(14.dp), color = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(AppSpacing.xs))
            Text(
                text = stringResource(R.string.homepage_loading),
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    } else {
        val footShape = RoundedCornerShape(6.dp)
        // defaultMinSize 兜底触摸目标：原行高约 18dp，可点区域偏矮
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = AppSpacing.xxs)
                .defaultMinSize(minHeight = 32.dp)
                .clip(footShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
                .border(0.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.15f), footShape)
                .clickable(
                    interactionSource = null,
                    indication = ripple(color = MaterialTheme.colorScheme.primary),
                    onClick = onClick,
                ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = AppSpacing.xs),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.homepage_load_more),
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.primary,
                    ),
                )
                Spacer(modifier = Modifier.width(AppSpacing.xs))
                Icon(imageVector = Icons.Outlined.ExpandMore, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun RankingTabsModule(
    tabs: List<RankingTabData>,
    selectedIndex: Int,
    moduleType: HomepageModuleType,
    globalId: String,
    onTabSelected: (Int) -> Unit,
    onBookClick: (SearchBook) -> Unit,
    onBookLongClick: (SearchBook) -> Unit,
    onArrowClick: (RankingTabData) -> Unit,
    onLoadMore: (Int) -> Unit,
) {

    val currentTab = tabs.getOrNull(selectedIndex) ?: return

    // 为每个 Tab 保存当前页码（用于记忆翻页位置）
    val pageStates = remember { mutableStateMapOf<String, Int>() }
    val currentPage = pageStates.getOrPut(currentTab.title) { 0 }

    Column(modifier = Modifier.fillMaxWidth()) {
        // 多个 Tab 时显示 Tab 栏 + 固定箭头
        if (tabs.size > 1) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Tab chip：与书架标签行同一组件。原为手写 BasicText + accent 12% 底
                // + 1dp 描边，是标签片的仿制品；项间距 2dp 也过挤，改 AppSpacing.xs
                val scrollState = rememberScrollState()
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(scrollState),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                ) {
                    tabs.forEachIndexed { index, tab ->
                        FilterChip(
                            selected = selectedIndex == index,
                            onClick = { onTabSelected(index) },
                            border = null,
                            label = { Text(text = tab.title, style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                        )
                    }
                }
                // 固定位置箭头
                if (currentTab.exploreUrl != null) {
                    Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = stringResource(R.string.homepage_more), modifier = Modifier
                            .padding(start = AppSpacing.xs, end = AppSpacing.sm)
                            .clickable { onArrowClick(currentTab) }.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // 内容区域（按 selectedIndex 做 key，切换 Tab 时重置分页/滚动状态）
        // 注意：外层 HomepageModuleItem 已应用 padding(horizontal = 16.dp)，此处不再重复
        Box {
            androidx.compose.runtime.key(selectedIndex) {
                when {
                    currentTab.books != null -> {
                        val books = currentTab.books!!
                        when (moduleType) {
                            HomepageModuleType.Ranking -> {
                                RankingModule(
                                    books = books,
                                    onClick = { book, _ -> onBookClick(book) },
                                    onLongClick = { book, _ -> onBookLongClick(book) },
                                )
                            }
                            HomepageModuleType.GridRanking -> {
                                GridRankingModule(
                                    books = books,
                                    onClick = { item -> onBookClick(item.book) },
                                    onLongClick = { item -> onBookLongClick(item.book) },
                                    onLoadMore = if (currentTab.hasMore && !currentTab.isLoadingMore) {
                                        { onLoadMore(selectedIndex) }
                                    } else {
                                        null
                                    },
                                    initialPage = currentPage,
                                    onPageChanged = { newPage ->
                                        pageStates[currentTab.title] = newPage
                                    },
                                )
                            }
                            else -> {
                                RankingModule(
                                    books = books,
                                    onClick = { book, _ -> onBookClick(book) },
                                    onLongClick = { book, _ -> onBookLongClick(book) },
                                )
                            }
                        }
                    }
                    currentTab.errorMessage != null -> {
                        // 圆角走 GlassCard 默认 16dp（原显式 12dp）：同页外卡统一一档
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = stringResource(R.string.homepage_load_failed),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.error,
                                    ),
                                )
                            }
                        }
                    }
                    else -> {
                        // 加载中
                        Box(
                            modifier = Modifier.fillMaxWidth().height(100.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(32.dp).size(32.dp))
                        }
                    }
                }
            } // key(selectedIndex)
        }
    }
}

/**
 * 列表触底自动加载更多。
 *
 * 判断依据：模块内容的底边进入「视口底部 − `threshold`」以内即触发一次。
 *
 * **坐标系必须同系**。`positionInWindow()` 给的是**窗口坐标**（原点在窗口左上角，
 * 覆盖状态栏区域），所以视口底边也要按窗口坐标求：
 * `view.getLocationInWindow()[1] + view.height` —— 宿主 ComposeView 底边在窗口里的位置。
 *
 * 原来直接拿 `view.height`（ComposeView 自身高度）当视口底边，两者不同系、差一个
 * ComposeView 顶部偏移：edge-to-edge 时提前约一个状态栏高度就开始加载，底部有
 * 导航栏/输入法顶起时反而滞后甚至永不触发。窗口化、分屏下偏移量还会变。
 *
 * 状态变化后补判一次：`onGloballyPositioned` 只在**布局**变化时回调，
 * 而末页去重后列表长度可能不变——加载结束、`hasMore` 出现时布局没动就不会回调，
 * 于是停在「已触发」状态再也加载不了下一页。用缓存的模块底边 `lastBottom` 重跑一次。
 */
@Composable
private fun AutoLoadMoreContainer(
    enabled: Boolean,
    isLoading: Boolean,
    onLoadMore: () -> Unit,
    content: @Composable () -> Unit,
) {
    val view = LocalView.current
    val threshold = with(androidx.compose.ui.platform.LocalDensity.current) { 120.dp.toPx() }
    val location = remember { IntArray(2) }
    // 最近一次布局得到的模块底边（窗口坐标）；null = 还没量过
    var lastBottom by remember { mutableStateOf<Float?>(null) }
    var triggered by remember { mutableStateOf(false) }

    fun evaluate() {
        if (!enabled || isLoading) return
        val bottom = lastBottom ?: return
        // 未 attach 时 getLocationInWindow 和 height 都是 0，会把「底边 >= -threshold」判成真
        if (!view.isAttachedToWindow) return
        view.getLocationInWindow(location)
        val viewportBottom = location[1] + view.height
        if (bottom >= viewportBottom - threshold) {
            if (!triggered) {
                triggered = true
                onLoadMore()
            }
        } else {
            triggered = false
        }
    }

    LaunchedEffect(enabled, isLoading) {
        // 加载中 evaluate 自己会拦；加载结束那一下补判，避免布局没变卡在「已触发」
        evaluate()
    }

    Box(
        modifier = Modifier.onGloballyPositioned { coords ->
            lastBottom = coords.positionInWindow().y + coords.size.height
            evaluate()
        },
    ) {
        content()
    }
}

/**
 * 悬浮回到顶部按钮
 *
 * 当列表向下滚动超过一定距离时显示，点击后平滑滚动到列表顶部。
 * 背景和图标颜色均通过项目主题系统自适应。
 *
 * @param listState 关联的 LazyListState
 * @param modifier 额外的修饰符
 */
@Composable
private fun ScrollToTopFab(
    listState: LazyListState,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val visible by remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 200
        }
    }
    AnimatedVisibility(
        visible = visible,
        enter = scaleIn(),
        exit = scaleOut(),
        modifier = modifier,
    ) {
        val fabShape = RoundedCornerShape(22.dp)
        Box(
            modifier = Modifier
                .size(44.dp)
                .shadow(4.dp, fabShape)
                .clip(fabShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable {
                    scope.launch {
                        listState.animateScrollToItem(0)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(imageVector = Icons.Outlined.ExpandLess, contentDescription = null, modifier = Modifier.size(AppIcons.lg), tint = MaterialTheme.colorScheme.primary)
        }
    }
}
