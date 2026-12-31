package io.legado.app.ui.rss.article.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.widget.components.AppSkeleton
import io.legado.app.ui.widget.components.SkeletonBox
import io.legado.app.ui.widget.components.navigationBarBottomInset

/**
 * RSS 文章列表首屏骨架（贴合 [RssArticleLists] 的五种条目样式，视觉外形与实际条目一致，
 * 数据到达后不跳高度）。
 *
 * 样式编号与 `articleStyle` 同口径：0 单列文字 / 1 单列大图 / 2 双列网格 /
 * 3 瀑布流 / 4 三列网格。仅用于「首屏尚未有文章且 footer 正在加载」的时段；
 * 翻页加载更多仍由底部 [io.legado.app.ui.shwidget.LoadMoreFooter] 的 LoadingIndicator 承担。
 */
@Composable
fun RssArticleSkeleton(
    articleStyle: Int,
    modifier: Modifier = Modifier,
    extraBottomPadding: Dp = 0.dp,
) {
    val bottomPadding = maxOf(navigationBarBottomInset, extraBottomPadding)
    AppSkeleton {
        when (articleStyle) {
            1 -> LazyColumn(
                modifier = modifier.fillMaxWidth(),
                contentPadding = PaddingValues(bottom = bottomPadding),
                userScrollEnabled = false,
            ) {
                items(4) { RssLargeCardSkeleton() }
            }

            2 -> LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = modifier.fillMaxWidth(),
                contentPadding = PaddingValues(
                    start = AppDimens.rssGridItemPadding / 2,
                    end = AppDimens.rssGridItemPadding / 2,
                    bottom = bottomPadding,
                ),
                horizontalArrangement = Arrangement.spacedBy(AppDimens.rssGridItemPadding / 2),
                verticalArrangement = Arrangement.spacedBy(AppDimens.rssGridItemPadding / 2),
                userScrollEnabled = false,
            ) {
                items(6) { RssGridCardSkeleton() }
            }

            3 -> LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(2),
                modifier = modifier.fillMaxWidth(),
                contentPadding = PaddingValues(
                    start = AppDimens.rssGridItemPadding / 2,
                    end = AppDimens.rssGridItemPadding / 2,
                    bottom = bottomPadding,
                ),
                horizontalArrangement = Arrangement.spacedBy(AppDimens.rssGridItemPadding / 2),
                verticalItemSpacing = AppDimens.rssGridItemPadding / 2,
                userScrollEnabled = false,
            ) {
                items(6) { index ->
                    RssStaggeredCardSkeleton(imageHeight = if (index % 2 == 0) 160.dp else 220.dp)
                }
            }

            4 -> LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = modifier.fillMaxWidth(),
                contentPadding = PaddingValues(
                    start = AppDimens.rssGridItemPadding / 2,
                    end = AppDimens.rssGridItemPadding / 2,
                    bottom = bottomPadding,
                ),
                horizontalArrangement = Arrangement.spacedBy(AppDimens.rssGridItemPadding / 2),
                verticalArrangement = Arrangement.spacedBy(AppDimens.rssGridItemPadding / 2),
                userScrollEnabled = false,
            ) {
                items(9) { RssCompactCardSkeleton() }
            }

            else -> LazyColumn(
                modifier = modifier.fillMaxWidth(),
                contentPadding = PaddingValues(bottom = bottomPadding),
                userScrollEnabled = false,
            ) {
                items(8) {
                    RssListRowSkeleton()
                    HorizontalDivider()
                }
            }
        }
    }
}

/** 样式 0 单列文字条目：左标题两行 + 时间，右侧 110×68 封面 */
@Composable
private fun RssListRowSkeleton() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppDimens.rssGridItemPadding, vertical = 16.dp)
            .height(68.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            SkeletonBox(
                modifier = Modifier
                    .fillMaxWidth(0.82f)
                    .height(18.dp),
            )
            Spacer(Modifier.height(8.dp))
            SkeletonBox(
                modifier = Modifier
                    .width(64.dp)
                    .height(12.dp),
            )
        }
        SkeletonBox(
            modifier = Modifier
                .padding(start = 16.dp)
                .width(110.dp)
                .height(68.dp),
            shape = RoundedCornerShape(AppDimens.bookCoverCornerRadius),
        )
    }
}

/** 样式 1 单列大图：220dp 封面 + 两行标题 + 时间 */
@Composable
private fun RssLargeCardSkeleton() {
    Column(modifier = Modifier.fillMaxWidth()) {
        SkeletonBox(
            modifier = Modifier
                .fillMaxWidth()
                .height(AppDimens.rssModernCardImageHeight),
        )
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            SkeletonBox(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .height(18.dp),
            )
            Spacer(Modifier.height(6.dp))
            SkeletonBox(
                modifier = Modifier
                    .fillMaxWidth(0.55f)
                    .height(18.dp),
            )
        }
        SkeletonBox(
            modifier = Modifier
                .padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
                .width(72.dp)
                .height(12.dp),
        )
    }
}

/** 样式 2 双列网格条目：16:9 封面 + 两行标题 + 时间 */
@Composable
private fun RssGridCardSkeleton() {
    Column(modifier = Modifier.fillMaxWidth()) {
        SkeletonBox(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f),
        )
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
        ) {
            SkeletonBox(
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .height(16.dp),
            )
            Spacer(Modifier.height(6.dp))
            SkeletonBox(
                modifier = Modifier
                    .fillMaxWidth(0.6f)
                    .height(16.dp),
            )
        }
        SkeletonBox(
            modifier = Modifier
                .padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
                .width(60.dp)
                .height(12.dp),
        )
    }
}

/** 样式 4 三列网格条目：固定高图 + 两行小标题 + 时间 */
@Composable
private fun RssCompactCardSkeleton() {
    Column(modifier = Modifier.fillMaxWidth()) {
        SkeletonBox(
            modifier = Modifier
                .fillMaxWidth()
                .height(AppDimens.rssModernCompactImageHeight),
        )
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            SkeletonBox(
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .height(14.dp),
            )
            Spacer(Modifier.height(4.dp))
            SkeletonBox(
                modifier = Modifier
                    .fillMaxWidth(0.62f)
                    .height(14.dp),
            )
        }
        SkeletonBox(
            modifier = Modifier
                .padding(start = 8.dp, end = 8.dp, bottom = 6.dp)
                .width(48.dp)
                .height(10.dp),
        )
    }
}

/** 样式 3 瀑布流条目：自由比例图（骨架用高低交替近似）+ 三行小标题 + 时间 */
@Composable
private fun RssStaggeredCardSkeleton(imageHeight: Dp) {
    Column(modifier = Modifier.fillMaxWidth()) {
        SkeletonBox(
            modifier = Modifier
                .fillMaxWidth()
                .height(imageHeight),
        )
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            SkeletonBox(
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .height(14.dp),
            )
            Spacer(Modifier.height(4.dp))
            SkeletonBox(
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .height(14.dp),
            )
            Spacer(Modifier.height(4.dp))
            SkeletonBox(
                modifier = Modifier
                    .fillMaxWidth(0.5f)
                    .height(14.dp),
            )
        }
        SkeletonBox(
            modifier = Modifier
                .padding(start = 8.dp, end = 8.dp, bottom = 6.dp)
                .width(48.dp)
                .height(10.dp),
        )
    }
}

