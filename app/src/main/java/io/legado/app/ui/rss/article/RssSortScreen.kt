@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package io.legado.app.ui.rss.article

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import io.legado.app.R
import io.legado.app.ui.rss.article.compose.RssArticleCompactGrid
import io.legado.app.ui.rss.article.compose.RssArticleController
import io.legado.app.ui.rss.article.compose.RssArticleGrid
import io.legado.app.ui.rss.article.compose.RssArticleLargeCardList
import io.legado.app.ui.rss.article.compose.RssArticleList
import io.legado.app.ui.rss.article.compose.RssArticleStaggered
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import io.legado.app.ui.shwidget.BlockProgressChip
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.shwidget.TagGridDialog
import io.legado.app.ui.shwidget.TextInputDialog
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.widget.components.ModernTagBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.MenuDefaults
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.TopAppBar

/** 分类条折叠阈值：与主页订阅、发现页同款（≥12 项时出现 ▾ 展开） */
private const val SortExpandThreshold = 12

/**
 * 订阅分类页（`RssSortActivity`）。
 *
 * 结构：顶栏（返回 + 标题 + 三点菜单）→ 分类标签条（多分类才有）→ 文章列表
 * （五态布局复用 [io.legado.app.ui.rss.article.compose.RssArticleLists]）。
 *
 * 与旧版的差别：ViewPager 的多分类并存改成"标签条 + 单分类内容"，切换分类重新加载；
 * 旧版手写的多行标签（最多 3 行、每行横滚）换成与主页订阅一致的横滚胶囊条。
 * 列表的滚动位置、分页、屏蔽计数都在 [RssArticleController] 里，屏本身无状态。
 */
@Composable
fun RssSortScreen(
    controller: RssArticleController,
    showBlockProgress: Boolean,
    dialog: RssSortDialog,
    actions: RssSortActions,
    modifier: Modifier = Modifier,
) {
    var showSortPicker by remember { mutableStateOf(false) }
    val sortTitles = controller.sorts.map { it.first }
    val title = when {
        // 搜索态的标题是关键词（旧版 `searchKey ?: 分类名` 同口径）
        controller.searchKey != null -> controller.searchKey.orEmpty()
        sortTitles.size == 1 && sortTitles.first().isNotEmpty() -> sortTitles.first()
        else -> controller.source?.sourceName.orEmpty()
    }

    BackHandler {
        when {
            dialog is RssSortDialog.Search -> actions.onDismissDialog()
            controller.searchKey != null -> actions.onExitSearch()
            else -> actions.onBack()
        }
    }

    Column(modifier.fillMaxSize()) {
        RssSortTopBar(
            controller = controller,
            title = title,
            actions = actions,
        )
        if (sortTitles.size > 1) {
            // 顶栏与标签条之间的行间距（与发现页/订阅主页 exploreShowTabRowSpacing 同口径）
            Spacer(Modifier.height(AppDimens.exploreShowTabRowSpacing))
            ModernTagBar(
                items = sortTitles,
                selectedIndex = controller.selectedSortIndex,
                onSelect = actions.onSelectSort,
                showExpand = sortTitles.size >= SortExpandThreshold,
                onExpand = { showSortPicker = true },
            )
            // 分类标签条与文章列表之间的行间距（与发现页/订阅主页同口径）
            Spacer(Modifier.height(AppDimens.exploreShowTabRowSpacing))
        }
        // 下拉刷新要吃掉平台 overscroll：不置空 LocalOverscrollFactory，位移会被
        // 平台的拉伸弧先消费，onPostScroll 收到的 available 恒为 0，指示器不动
        CompositionLocalProvider(LocalOverscrollFactory provides null) {
            PullToRefreshBox(
                isRefreshing = controller.refreshing,
                onRefresh = actions.onRefresh,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                Box(Modifier.fillMaxSize()) {
                    if (
                        controller.articles.isEmpty() &&
                        !controller.footer.isLoading &&
                        !controller.footer.isError
                    ) {
                        run {
                            val emptyModifier: Modifier = Modifier.fillMaxSize()
                            val emptyIcon: (@Composable () -> Unit)? = null
                            val emptyTitle: String? = stringResource(R.string.empty)
                            val emptyDescription: String? = null
                            val emptyTitleColor: Color? = null
                            val emptyActions: (@Composable () -> Unit)? = null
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
                    } else {
                        when (controller.articleStyle) {
                            1 -> RssArticleLargeCardList(controller, actions.onReadArticle)
                            2 -> RssArticleGrid(controller, actions.onReadArticle)
                            3 -> RssArticleStaggered(controller, actions.onReadArticle)
                            4 -> RssArticleCompactGrid(controller, actions.onReadArticle)
                            else -> RssArticleList(controller, actions.onReadArticle)
                        }
                    }
                    if (showBlockProgress && controller.blockedCount > 0) {
                        BlockProgressChip(
                            blockedCount = controller.blockedCount,
                            onClick = actions.onBlockRule,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(
                                    start = AppDimens.exploreShowBlockChipOuterHorizontal,
                                    top = AppDimens.exploreShowBlockChipOuterTop,
                                    end = AppDimens.exploreShowBlockChipOuterHorizontal,
                                ),
                        )
                    }
                }
            }
        }
    }

    if (showSortPicker) {
        TagGridDialog(
            title = stringResource(R.string.select),
            options = sortTitles,
            selectedIndex = controller.selectedSortIndex,
            onSelect = { index ->
                showSortPicker = false
                actions.onSelectSort(index)
            },
            onDismissRequest = { showSortPicker = false },
        )
    }

    if (dialog is RssSortDialog.Search) {
        TextInputDialog(
            title = stringResource(R.string.search),
            initialValue = controller.searchKey.orEmpty(),
            onConfirm = actions.onSubmitSearch,
            onDismissRequest = actions.onDismissDialog,
            placeholder = stringResource(R.string.search),
        )
    }
}

/**
 * 顶栏 + 三点菜单。
 *
 * 菜单项与旧版 `menu/rss_articles.xml` 一一对应，可见性按源规则动态判断：
 * 只有写了搜索地址的源才有「搜索」，只有配了 `loginUrl` 的源才有「登录」，
 * 只有配了 `ruleNextPage` 的源才有「第 N 页」（标题里带当前页码）。
 */
@Composable
private fun RssSortTopBar(
    controller: RssArticleController,
    title: String,
    actions: RssSortActions,
) {
    val source = controller.source
    val showPage = !source?.ruleNextPage.isNullOrEmpty()
    val showLogin = !source?.loginUrl.isNullOrBlank()
    val showSearch = !source?.searchUrl.isNullOrBlank()
    var menuOpen by remember { mutableStateOf(false) }

    TopAppBar(
            title = { Text(text = title, style = MaterialTheme.typography.titleLarge, maxLines = 1) },
            navigationIcon = {
                IconButton(onClick = actions.onBack) {
                    Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back), modifier = Modifier.size(AppIcons.lg))
                }
            },
            actions = {
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more), modifier = Modifier.size(AppIcons.lg))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        if (showSearch) {
                            DropdownMenuItem(onClick = {
                                    menuOpen = false
                                    actions.onSearch()
                                }, text = { Text(text = stringResource(R.string.search)) })
                        }
                        if (showPage) {
                            DropdownMenuItem(onClick = {
                                    menuOpen = false
                                    actions.onPagePicker()
                                }, text = { Text(text = stringResource(R.string.menu_page, controller.currentPage)) })
                        }
                        if (showLogin) {
                            DropdownMenuItem(onClick = {
                                    menuOpen = false
                                    actions.onLogin()
                                }, text = { Text(text = stringResource(R.string.login)) })
                        }
                        DropdownMenuItem(onClick = {
                                menuOpen = false
                                actions.onRefreshSort()
                            }, text = { Text(text = stringResource(R.string.refresh_sort)) })
                        DropdownMenuItem(onClick = {
                                menuOpen = false
                                actions.onSourceVariable()
                            }, text = { Text(text = stringResource(R.string.set_source_variable)) })
                        DropdownMenuItem(onClick = {
                                menuOpen = false
                                actions.onEditSource()
                            }, text = { Text(text = stringResource(R.string.edit_source)) })
                        DropdownMenuItem(onClick = {
                                menuOpen = false
                                actions.onSwitchLayout()
                            }, text = { Text(text = stringResource(R.string.switchLayout)) })
                        DropdownMenuItem(onClick = {
                                menuOpen = false
                                actions.onBlockRule()
                            }, text = { Text(text = stringResource(R.string.explore_block_rule)) })
                        DropdownMenuItem(onClick = {
                                menuOpen = false
                                actions.onReadRecord()
                            }, text = { Text(text = stringResource(R.string.read_record)) })
                        HorizontalDivider()
                        DropdownMenuItem(text = { Text(stringResource(R.string.clear)) }, onClick = {
                                menuOpen = false
                                actions.onClearArticles()
                            }, colors = MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.error, leadingIconColor = MaterialTheme.colorScheme.error, trailingIconColor = MaterialTheme.colorScheme.error))
                    }
                }
            },
        )
}
