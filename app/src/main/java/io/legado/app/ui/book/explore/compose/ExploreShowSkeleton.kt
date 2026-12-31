package io.legado.app.ui.book.explore.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.widget.components.AppSkeleton
import io.legado.app.ui.widget.components.BookListItemSkeleton
import io.legado.app.ui.widget.components.SkeletonBox

/**
 * 发现（书源发现页）首屏骨架：按当前布局模式（列表 / 网格 / 瀑布流）铺与真实条目
 * 同量级的占位，配合 [AppSkeleton] 的 600ms 呼吸淡入淡出。
 *
 * 仅在「books 为空且 footer 正在加载」时替代「空列表 + 底部小转圈」；数据到达后切回
 * 真实列表，封面宽高比、名称行数保持一致，不出现明显跳版。
 */
@Composable
fun ExploreShowSkeleton(
    layoutMode: Int,
    columnCount: Int,
    bottomInset: Dp,
    modifier: Modifier = Modifier,
) {
    AppSkeleton {
        when (layoutMode) {
            EXPLORE_LAYOUT_GRID -> {
                val columns = columnCount.coerceAtLeast(1)
                val spacing = 12.dp
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    modifier = modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(
                        start = spacing / 2,
                        end = spacing / 2,
                        top = spacing / 2,
                        bottom = bottomInset,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(spacing),
                    verticalArrangement = Arrangement.spacedBy(spacing),
                    userScrollEnabled = false,
                ) {
                    items(columns * 3) { ExploreGridSkeletonItem() }
                }
            }

            EXPLORE_LAYOUT_WATERFALL -> {
                val columns = columnCount.coerceAtLeast(1)
                val spacing = 12.dp
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Fixed(columns),
                    modifier = modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(
                        start = spacing / 2,
                        end = spacing / 2,
                        top = spacing / 2,
                        bottom = bottomInset,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(spacing),
                    verticalItemSpacing = spacing,
                    userScrollEnabled = false,
                ) {
                    items(columns * 2) { index ->
                        ExploreWaterfallSkeletonItem(tall = index % 2 == 0)
                    }
                }
            }

            else -> LazyColumn(
                modifier = modifier.fillMaxWidth(),
                contentPadding = PaddingValues(bottom = bottomInset),
                userScrollEnabled = false,
            ) {
                items(6) {
                    BookListItemSkeleton()
                    HorizontalDivider()
                }
            }
        }
    }
}

/** 网格条目骨架：3:4 封面 + 两行名称 */
@Composable
private fun ExploreGridSkeletonItem() {
    Column(modifier = Modifier.fillMaxWidth()) {
        SkeletonBox(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f / AppDimens.BOOK_COVER_ASPECT),
        )
        Spacer(Modifier.height(AppDimens.exploreShowGridNameSpacing))
        Row {
            SkeletonBox(
                modifier = Modifier
                    .fillMaxWidth(0.84f)
                    .height(12.dp),
            )
        }
        Spacer(Modifier.height(4.dp))
        SkeletonBox(
            modifier = Modifier
                .fillMaxWidth(0.52f)
                .height(12.dp),
        )
    }
}

/** 瀑布流条目骨架：自由比例封面（高低交替近似）+ 名称 / 作者 / 简介三行 */
@Composable
private fun ExploreWaterfallSkeletonItem(tall: Boolean) {
    Column(modifier = Modifier.fillMaxWidth()) {
        SkeletonBox(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(if (tall) 5f / 7f else 1f),
        )
        Spacer(Modifier.height(8.dp))
        SkeletonBox(
            modifier = Modifier
                .fillMaxWidth(0.8f)
                .height(14.dp),
        )
        Spacer(Modifier.height(6.dp))
        SkeletonBox(
            modifier = Modifier
                .fillMaxWidth(0.45f)
                .height(10.dp),
        )
        Spacer(Modifier.height(6.dp))
        SkeletonBox(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp),
        )
        Spacer(Modifier.height(4.dp))
        SkeletonBox(
            modifier = Modifier
                .fillMaxWidth(0.7f)
                .height(10.dp),
        )
    }
}
