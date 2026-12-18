package io.legado.app.ui.rss.article.compose

import io.legado.app.ui.theme.appRadius
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.data.entities.RssArticle
import io.legado.app.ui.main.rss.compose.RssStaggeredCover
import androidx.compose.material3.ripple
import io.legado.app.ui.shwidget.LoadMoreFooter
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.widget.components.AppImage
import io.legado.app.ui.widget.components.VerticalScrollbar
import io.legado.app.ui.widget.components.navigationBarBottomInset
import kotlinx.coroutines.flow.first
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider

/**
 * 订阅文章列表的五种样式（`articleStyle` 0-4）。
 *
 * 订阅主页与分类页共用：数据与分页状态都在 [RssArticleController] 里，这里只负责画。
 * 五种样式的视觉沿用旧版分类页的五份 item 布局（列表 / 单列大图 / 双列网格 /
 * 瀑布流 / 三列网格），差异是列数与图文排布，命中逻辑一致。
 *
 * 每条都自带触底加载（[RssArticlePagingEffect]）+ 滑出换分类后的滚动复位
 * （[RssArticleScrollResetEffect]），调用方只管传 controller 与点击回调。
 */

/** 列表条目 key：同源同链接同分类的三元组，库里有重复批次时也不撞 key */
private fun RssArticle.itemKey(): String = "${origin}_${link}_${sort}"

/** articleStyle 0：单列文字列表（对齐旧版 `item_rss_article`） */
@Composable
fun RssArticleList(
    controller: RssArticleController,
    onReadArticle: (RssArticle) -> Unit,
    extraBottomPadding: Dp = 0.dp,
) {
    val listState = rememberLazyListState()
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            // 主界面内嵌时底栏浮在内容之上：取底栏高度与系统导航栏 inset 的较大者
            contentPadding = PaddingValues(
                bottom = maxOf(navigationBarBottomInset, extraBottomPadding),
            ),
        ) {
            items(controller.articles, key = { it.itemKey() }) { article ->
                Column {
                    RssArticleListItem(
                        article = article,
                        onReadArticle = { onReadArticle(article) },
                    )
                    HorizontalDivider()
                }
            }
            item(key = "footer") {
                RssArticleFooter(controller)
            }
        }
        VerticalScrollbar(
            state = listState,
            bottomInset = maxOf(navigationBarBottomInset, extraBottomPadding),
            modifier = Modifier.align(Alignment.CenterEnd),
        )
    }
    RssArticleScrollResetEffect(controller) { listState.scrollToItem(0) }
    RssArticlePagingEffect(controller) {
        RssArticleViewport(
            firstIndex = listState.firstVisibleItemIndex,
            lastIndex = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0,
            totalCount = listState.layoutInfo.totalItemsCount,
        )
    }
}

/** articleStyle 1：单列大图（对齐旧版 `item_rss_article_1`） */
@Composable
fun RssArticleLargeCardList(
    controller: RssArticleController,
    onReadArticle: (RssArticle) -> Unit,
    extraBottomPadding: Dp = 0.dp,
) {
    val listState = rememberLazyListState()
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                bottom = maxOf(navigationBarBottomInset, extraBottomPadding),
            ),
        ) {
            items(controller.articles, key = { it.itemKey() }) { article ->
                RssArticleLargeCardItem(
                    article = article,
                    onReadArticle = { onReadArticle(article) },
                )
            }
            item(key = "footer") {
                RssArticleFooter(controller)
            }
        }
        VerticalScrollbar(
            state = listState,
            bottomInset = maxOf(navigationBarBottomInset, extraBottomPadding),
            modifier = Modifier.align(Alignment.CenterEnd),
        )
    }
    RssArticleScrollResetEffect(controller) { listState.scrollToItem(0) }
    RssArticlePagingEffect(controller) {
        RssArticleViewport(
            firstIndex = listState.firstVisibleItemIndex,
            lastIndex = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0,
            totalCount = listState.layoutInfo.totalItemsCount,
        )
    }
}

/** articleStyle 2：双列网格（对齐旧版 `item_rss_article_2`） */
@Composable
fun RssArticleGrid(
    controller: RssArticleController,
    onReadArticle: (RssArticle) -> Unit,
    extraBottomPadding: Dp = 0.dp,
) {
    val gridState = rememberLazyGridState()
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = AppDimens.rssGridItemPadding / 2,
                end = AppDimens.rssGridItemPadding / 2,
                bottom = maxOf(navigationBarBottomInset, extraBottomPadding),
            ),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.rssGridItemPadding / 2),
            verticalArrangement = Arrangement.spacedBy(AppDimens.rssGridItemPadding / 2),
        ) {
            items(controller.articles, key = { it.itemKey() }) { article ->
                RssArticleGridItem(
                    article = article,
                    onReadArticle = { onReadArticle(article) },
                )
            }
            item(key = "footer", span = { GridItemSpan(2) }) {
                RssArticleFooter(controller)
            }
        }
        VerticalScrollbar(
            state = gridState,
            bottomInset = maxOf(navigationBarBottomInset, extraBottomPadding),
            modifier = Modifier.align(Alignment.CenterEnd),
        )
    }
    RssArticleScrollResetEffect(controller) { gridState.scrollToItem(0) }
    RssArticlePagingEffect(controller) {
        RssArticleViewport(
            firstIndex = gridState.firstVisibleItemIndex,
            lastIndex = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0,
            totalCount = gridState.layoutInfo.totalItemsCount,
        )
    }
}

/** articleStyle 4：三列网格（对齐旧版 `item_rss_article_4`） */
@Composable
fun RssArticleCompactGrid(
    controller: RssArticleController,
    onReadArticle: (RssArticle) -> Unit,
    extraBottomPadding: Dp = 0.dp,
) {
    val gridState = rememberLazyGridState()
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = AppDimens.rssGridItemPadding / 2,
                end = AppDimens.rssGridItemPadding / 2,
                bottom = maxOf(navigationBarBottomInset, extraBottomPadding),
            ),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.rssGridItemPadding / 2),
            verticalArrangement = Arrangement.spacedBy(AppDimens.rssGridItemPadding / 2),
        ) {
            items(controller.articles, key = { it.itemKey() }) { article ->
                RssArticleCompactItem(
                    article = article,
                    onReadArticle = { onReadArticle(article) },
                )
            }
            item(key = "footer", span = { GridItemSpan(3) }) {
                RssArticleFooter(controller)
            }
        }
        VerticalScrollbar(
            state = gridState,
            bottomInset = maxOf(navigationBarBottomInset, extraBottomPadding),
            modifier = Modifier.align(Alignment.CenterEnd),
        )
    }
    RssArticleScrollResetEffect(controller) { gridState.scrollToItem(0) }
    RssArticlePagingEffect(controller) {
        RssArticleViewport(
            firstIndex = gridState.firstVisibleItemIndex,
            lastIndex = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0,
            totalCount = gridState.layoutInfo.totalItemsCount,
        )
    }
}

/** articleStyle 3：瀑布流（对齐旧版 `item_rss_article_3`，两列自由比例图） */
@Composable
fun RssArticleStaggered(
    controller: RssArticleController,
    onReadArticle: (RssArticle) -> Unit,
    extraBottomPadding: Dp = 0.dp,
) {
    val staggeredState = rememberLazyStaggeredGridState()
    Box(Modifier.fillMaxSize()) {
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(2),
            state = staggeredState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = AppDimens.rssGridItemPadding / 2,
                end = AppDimens.rssGridItemPadding / 2,
                bottom = maxOf(navigationBarBottomInset, extraBottomPadding),
            ),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.rssGridItemPadding / 2),
            verticalItemSpacing = AppDimens.rssGridItemPadding / 2,
        ) {
            items(controller.articles, key = { it.itemKey() }) { article ->
                RssArticleStaggeredItem(
                    article = article,
                    onReadArticle = { onReadArticle(article) },
                )
            }
            item(key = "footer", span = StaggeredGridItemSpan.FullLine) {
                RssArticleFooter(controller)
            }
        }
        VerticalScrollbar(
            state = staggeredState,
            bottomInset = maxOf(navigationBarBottomInset, extraBottomPadding),
            modifier = Modifier.align(Alignment.CenterEnd),
        )
    }
    RssArticleScrollResetEffect(controller) {
        staggeredState.scrollToItem(0)
    }
    RssArticlePagingEffect(controller) {
        RssArticleViewport(
            firstIndex = staggeredState.firstVisibleItemIndex,
            lastIndex = staggeredState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0,
            totalCount = staggeredState.layoutInfo.totalItemsCount,
        )
    }
}

/** 五种样式共用的 footer（加载中 / 到底 / 出错重试） */
@Composable
private fun RssArticleFooter(controller: RssArticleController) {
    LoadMoreFooter(
        isLoading = controller.footer.isLoading,
        hasMore = controller.footer.hasMore,
        message = controller.footer.message,
        isError = controller.footer.isError,
        onClick = { controller.requestLoadMore(forceLoad = true) },
    )
}

/** 一次视口快照（底部触达即加载下一页，对齐旧版 onScrolled） */
private data class RssArticleViewport(val firstIndex: Int, val lastIndex: Int, val totalCount: Int)

@Composable
private fun RssArticlePagingEffect(
    controller: RssArticleController,
    viewport: () -> RssArticleViewport,
) {
    LaunchedEffect(controller) {
        snapshotFlow(viewport).collect { value ->
            if (value.totalCount > 0 && value.lastIndex >= value.totalCount - 1) {
                controller.requestLoadMore()
            }
        }
    }
}

/**
 * 跳页/换分类后的滚动复位。
 *
 * 必须等新文章到达（列表不再只有 footer）再滚回顶部：
 * 复位信号与 `articles` 清空是同一帧发生的，此刻列表里只剩底部 footer 这一项，
 * 对它执行 `scrollToItem(0)` 会把「首个可见项」锚定在 footer 的 key 上；新数据到达后
 * footer 移到列表末尾，LazyList 按 key 维持可见项，于是视口被拖到**页末**——
 * 表现为"加载分类直接到第一页的末端"。跳页不清空 `articles`，仍按原时序立即复位。
 */
@Composable
private fun RssArticleScrollResetEffect(
    controller: RssArticleController,
    reset: suspend () -> Unit,
) {
    LaunchedEffect(controller.scrollToTopTick) {
        if (controller.scrollToTopTick <= 0) return@LaunchedEffect
        snapshotFlow { controller.articles.isNotEmpty() }.first { it }
        reset()
    }
}

/** 列表条目：对齐 `item_rss_article`（标题 16sp + 时间 12sp + 右侧 110x68 图） */
@Composable
private fun RssArticleListItem(
    article: RssArticle,
    onReadArticle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(appRadius()))
            .clickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = onReadArticle,
            )
            .padding(horizontal = AppDimens.rssGridItemPadding, vertical = 16.dp)
            .height(68.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = article.title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontFamily = LocalAppFonts.current.body,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = formatRssDate(article.pubDate),
                modifier = Modifier.padding(top = AppDimens.exploreShowRowSpacing),
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = LocalAppFonts.current.body,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!article.image.isNullOrBlank()) {
            AppImage(
                model = article.image,
                contentDescription = null,
                sourceOrigin = article.origin,
                modifier = Modifier
                    .padding(start = 16.dp)
                    .height(68.dp)
                    .aspectRatio(110f / 68f)
                    .clip(RoundedCornerShape(AppDimens.bookCoverCornerRadius)),
            )
        }
    }
}

/** 单列大图条目（对齐 `item_rss_article_1`：图高 220dp + 标题 15sp 两行 + 时间 11sp） */
@Composable
private fun RssArticleLargeCardItem(
    article: RssArticle,
    onReadArticle: () -> Unit,
) {

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(appRadius()))
            .clickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = onReadArticle,
            ),
    ) {
        if (!article.image.isNullOrBlank()) {
            AppImage(
                model = article.image,
                contentDescription = article.title,
                sourceOrigin = article.origin,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(AppDimens.rssModernCardImageHeight),
            )
        }
        Text(
            text = article.title,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = LocalAppFonts.current.body,
                fontWeight = FontWeight.Bold,
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = formatRssDate(article.pubDate),
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
            style = MaterialTheme.typography.bodySmall.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = LocalAppFonts.current.body,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 双列网格条目（对齐 `item_rss_article_2`：16:9 图 + 标题 15sp + 时间 11sp） */
@Composable
private fun RssArticleGridItem(
    article: RssArticle,
    onReadArticle: () -> Unit,
) {

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(appRadius()))
            .clickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = onReadArticle,
            ),
    ) {
        if (!article.image.isNullOrBlank()) {
            AppImage(
                model = article.image,
                contentDescription = article.title,
                sourceOrigin = article.origin,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f),
            )
        }
        Text(
            text = article.title,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            style = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = LocalAppFonts.current.body,
                fontWeight = FontWeight.Bold,
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = formatRssDate(article.pubDate),
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
            style = MaterialTheme.typography.bodySmall.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = LocalAppFonts.current.body,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 三列网格条目（对齐 `item_rss_article_4`：图高 182dp + 标题 13sp 两行 + 时间 11sp） */
@Composable
private fun RssArticleCompactItem(
    article: RssArticle,
    onReadArticle: () -> Unit,
) {

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(appRadius()))
            .clickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = onReadArticle,
            ),
    ) {
        if (!article.image.isNullOrBlank()) {
            AppImage(
                model = article.image,
                contentDescription = article.title,
                sourceOrigin = article.origin,
                placeholderRes = R.drawable.image_rss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(AppDimens.rssModernCompactImageHeight),
            )
        } else {
            AppImage(
                model = null,
                contentDescription = null,
                placeholderRes = R.drawable.image_rss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(AppDimens.rssModernCompactImageHeight),
            )
        }
        Text(
            text = article.title,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            style = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = LocalAppFonts.current.body,
                fontWeight = FontWeight.Bold,
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = formatRssDate(article.pubDate),
            modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 6.dp),
            style = MaterialTheme.typography.bodySmall.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = LocalAppFonts.current.body,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 瀑布流条目（对齐 `item_rss_article_3`：自由比例图 + 标题 13sp + 时间 11sp） */
@Composable
private fun RssArticleStaggeredItem(
    article: RssArticle,
    onReadArticle: () -> Unit,
) {

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(appRadius()))
            .clickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = onReadArticle,
            ),
    ) {
        RssStaggeredCover(article = article)
        Text(
            text = article.title,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            style = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = LocalAppFonts.current.body,
                fontWeight = FontWeight.Bold,
            ),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = formatRssDate(article.pubDate),
            modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 6.dp),
            style = MaterialTheme.typography.bodySmall.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = LocalAppFonts.current.body,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** RSS 源里的 pubDate 是源规则抓到的原始字符串，直接展示（与旧版一致） */
private fun formatRssDate(pubDate: String?): String = pubDate.orEmpty()
