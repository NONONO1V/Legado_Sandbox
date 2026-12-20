@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.main.rss.compose
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import io.legado.app.R
import io.legado.app.data.entities.RssArticle
import io.legado.app.data.entities.RssSource
import io.legado.app.ui.main.LocalBottomBarPadding
import io.legado.app.ui.main.compose.mainTopBarNavIcon
import io.legado.app.ui.rss.article.compose.RssArticleCompactGrid
import io.legado.app.ui.rss.article.compose.RssArticleController
import io.legado.app.ui.rss.article.compose.RssArticleGrid
import io.legado.app.ui.rss.article.compose.RssArticleLargeCardList
import io.legado.app.ui.rss.article.compose.RssArticleList
import io.legado.app.ui.rss.article.compose.RssArticleStaggered
import io.legado.app.ui.shwidget.BlockProgressChip
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.shwidget.SearchableChoiceDialog
import io.legado.app.ui.shwidget.TagGridDialog
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.widget.components.ModernTagBar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBarDefaults
import io.legado.app.ui.theme.pageTopBarColors

/** 新版订阅头部三点菜单的一项（id 与 Fragment 的处理逻辑对应） */
data class RssMoreMenuItem(
    val id: Int,
    val title: String,
    val visible: Boolean = true,
    /** 该项上方插入分割线（如「切换旧版」与前一组功能项分隔） */
    val dividerBefore: Boolean = false,
)

/** 分类/分组展开弹窗的数量阈值（对齐参考分支与发现页的 EXPAND_THRESHOLD） */
private const val TAG_EXPAND_THRESHOLD = 12

/**
 * 新版订阅：在订阅主 Tab 内直接显示"源切换 + 分类标签栏 + 文章列表"，
 * 省掉"订阅源网格 → 点进源"的两级跳转（对齐 Legado_R 新版订阅的结构）。
 *
 * 头部行在 TitleBar 正下方左上角：源名（20sp 粗体）+ ▾ 下拉切换源，
 * 右侧功能菜单（三点）承担分类页的全部菜单项；列表布局支持
 * articleStyle 0-4 五态（列表 / 单列大图 / 双列网格 / 瀑布流 / 三列网格，
 * 对齐 View 版 switchLayout 循环）。
 *
 * @param controller 页面状态（与分类页共用 [RssArticleController]）
 * @param sources 启用的订阅源列表（Flow 实时数据）
 * @param showBlockProgress 是否显示屏蔽进度芯片
 * @param onReadArticle 点击文章
 * @param onSelectSource 选中源回调（宿主负责持久化与触发重新加载）
 * @param onOpenInWeb 网页打开态下点击"打开源"（单 URL / 无文章规则的源）
 * @param onShowBlockRule 点击屏蔽进度芯片
 * @param moreMenuItems 三点菜单项（按需返回，`visible = false` 的不渲染）
 * @param onMenuItem 三点菜单点击（id 由 [RssMoreMenuItem.id] 给出）
 */
@Composable
fun ModernRssContent(
    controller: RssArticleController,
    sources: List<RssSource>,
    showBlockProgress: Boolean,
    onReadArticle: (RssArticle) -> Unit,
    onSelectSource: (RssSource) -> Unit,
    onOpenInWeb: (RssSource) -> Unit,
    onShowBlockRule: () -> Unit,
    moreMenuItems: () -> List<RssMoreMenuItem>,
    onMenuItem: (Int) -> Unit,
    modifier: Modifier = Modifier,
    /** 内容要给底栏让出的高度，默认从 `LocalBottomBarPadding` 读，补进列表底部内边距 */
    bottomBarPadding: Dp = LocalBottomBarPadding.current,
) {
    val extraBottomPadding = bottomBarPadding
    var showSourcePicker by remember { mutableStateOf(false) }
    var showSortPicker by remember { mutableStateOf(false) }
    // 分类条里的展开按钮阈值：与发现页同款（≥12 项时出现 ▾）
    val sortTitles = controller.sorts.map { it.first }

    Column(modifier.fillMaxSize()) {
        ModernRssSourceRow(
            sources = sources,
            selectedSourceUrl = controller.source?.sourceUrl,
            onPickSource = { showSourcePicker = true },
            moreMenuItems = moreMenuItems,
            onMenuItem = onMenuItem,
            modifier = Modifier.fillMaxWidth(),
        )
        val webOpenSource = controller.openInWebSource
        if (webOpenSource == null && sortTitles.size > 1) {
            // 顶栏与标签条之间的行间距（与发现页 exploreShowTabRowSpacing 同口径）
            Spacer(Modifier.height(AppDimens.exploreShowTabRowSpacing))
            // 与新版发现同款的横滚胶囊标签条（选中描边，多分类时 ▾ 展开）
            ModernTagBar(
                items = sortTitles,
                selectedIndex = controller.selectedSortIndex,
                onSelect = { controller.selectSort(it) },
                showExpand = sortTitles.size >= TAG_EXPAND_THRESHOLD,
                onExpand = { showSortPicker = true },
            )
            // 分类标签条与内容列表之间留白，沿用本页标签条之间的行间距口径
            Spacer(Modifier.height(AppDimens.exploreShowTabRowSpacing))
        }
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            if (webOpenSource != null) {
                ModernRssWebOpenPanel(webOpenSource, onOpenInWeb)
            } else if (
                controller.articles.isEmpty() &&
                !controller.footer.isLoading &&
                !controller.footer.isError
            ) {
                // 加载已结束、一篇文章都没有（空分类、全被屏蔽规则滤掉等）：列表里只剩一个
                // footer 节点，什么都画不出来，内容区只剩背景。给居中空态兜底。
                // 订阅列表没有左右滑动手势，空态直接替代列表即可。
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
                    1 -> RssArticleLargeCardList(controller, onReadArticle, extraBottomPadding)
                    2 -> RssArticleGrid(controller, onReadArticle, extraBottomPadding)
                    3 -> RssArticleStaggered(controller, onReadArticle, extraBottomPadding)
                    4 -> RssArticleCompactGrid(controller, onReadArticle, extraBottomPadding)
                    else -> RssArticleList(controller, onReadArticle, extraBottomPadding)
                }
            }
            if (showBlockProgress && controller.blockedCount > 0) {
                BlockProgressChip(
                    blockedCount = controller.blockedCount,
                    onClick = onShowBlockRule,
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

    if (showSourcePicker) {
        SearchableChoiceDialog(
            title = stringResource(R.string.rss),
            options = sources.map { it.sourceName },
            selectedIndex = sources.indexOfFirst { it.sourceUrl == controller.source?.sourceUrl },
            onSelect = { index ->
                showSourcePicker = false
                sources.getOrNull(index)?.let(onSelectSource)
            },
            onDismissRequest = { showSourcePicker = false },
        )
    }

    if (showSortPicker) {
        TagGridDialog(
            title = stringResource(R.string.select),
            options = sortTitles,
            selectedIndex = controller.selectedSortIndex,
            onSelect = { index ->
                showSortPicker = false
                controller.selectSort(index)
            },
            onDismissRequest = { showSortPicker = false },
        )
    }
}

/**
 * 网页打开态面板。
 *
 * 单 URL 源（`singleUrl`）或没有文章列表规则（`ruleArticles`）的源解析不出分类与文章，
 * 此时不给分类条也不发解析请求，只留一个"打开 X"按钮：点击由宿主按旧版流程打开
 * （singleUrl 走网页，其余走 startHtml 或分类页），对齐参考分支 renderModernRssWebOpen。
 */
@Composable
private fun ModernRssWebOpenPanel(
    source: RssSource,
    onOpenInWeb: (RssSource) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Button(onClick = { onOpenInWeb(source) }, modifier = Modifier.padding(horizontal = AppDimens.rssGridItemPadding)) { Text(text = stringResource(R.string.open_rss_source, source.sourceName)) }
    }
}

/**
 * 头部行：走原生顶栏——标题是当前订阅源名，点整块（文字 + 下拉箭头）切换源，
 * 右侧是三点功能菜单。
 *
 * 和书架 / 我的 / 首页 / 发现用同一套配色口径：顶栏由调用方传入
 * `pageTopBarColors(transparentWhenWallpaper = true, elevated = true)`，壁纸/沉浸下透明；
 * 状态栏 inset 由顶栏组件自己补，调用方只负责外层布局 modifier。
 */
@Composable
private fun ModernRssSourceRow(
    sources: List<RssSource>,
    selectedSourceUrl: String?,
    onPickSource: () -> Unit,
    moreMenuItems: () -> List<RssMoreMenuItem>,
    onMenuItem: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentName = sources
        .firstOrNull { it.sourceUrl == selectedSourceUrl }
        ?.sourceName
        ?: sources.firstOrNull()?.sourceName
        ?: stringResource(R.string.rss)
    var showMoreMenu by remember { mutableStateOf(false) }
    // 与书架 / 我的 / 首页 / 发现同一套原生顶栏：壁纸/沉浸下透明，状态栏 inset 由组件内部补
    val topBarColors = pageTopBarColors(transparentWhenWallpaper = true, elevated = true)
    TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = topBarColors.containerColor,
                scrolledContainerColor = topBarColors.containerColor,
                navigationIconContentColor = topBarColors.contentColor,
                titleContentColor = topBarColors.contentColor,
                actionIconContentColor = topBarColors.contentColor,
            ),
            title = { Text(text = currentName, style = MaterialTheme.typography.titleLarge, maxLines = 1) },
            modifier = modifier,
            navigationIcon = mainTopBarNavIcon(),
            actions = {
                Box {
                    IconButton(onClick = { showMoreMenu = true }) {
                        Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more), modifier = Modifier.size(AppIcons.lg))
                    }
                    DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
                        moreMenuItems().filter { it.visible }.forEach { item ->
                            if (item.dividerBefore) {
                                HorizontalDivider()
                            }
                            DropdownMenuItem(onClick = {
                                    showMoreMenu = false
                                    onMenuItem(item.id)
                                }, text = { Text(text = item.title) })
                        }
                    }
                }
            },
        )
}
