package io.legado.app.ui.main.bookshelf.style1.books

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.main.bookshelf.compose.BookshelfBookItem
import io.legado.app.ui.main.bookshelf.compose.BookshelfDisplayConfig
import io.legado.app.ui.main.bookshelf.compose.BookshelfGridItem
import io.legado.app.ui.main.bookshelf.compose.BookshelfListItem
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.widget.components.VerticalScrollbar
import io.legado.app.ui.main.LocalBottomBarPadding

/**
 * 书架（style1 单个分组）的 Compose 列表内容。
 *
 * 只负责渲染与滚动：数据、配置与"回到顶部"信号都由宿主持有的 `BookshelfPageState` 下发。
 *
 * 这里的滚动容器不传 `overscrollEffect`，平台拉伸由外层
 * `CompositionLocalProvider(LocalOverscrollFactory provides null)` 统一关掉
 * （见 [BookshelfScreen]，那里有完整说明）。**不要再**在这里写
 * `overscrollEffect = null` 来试图关掉拉伸——在 foundation 1.12 里那是反效果，
 * 见 `ScrollableAreaNode.useLocalOverscrollFactory`。
 *
 * ## 两种布局的详情入口不同
 *
 * - 列表：[onBookCoverClick]（点封面）。整行点击是继续阅读，封面是列表里唯一能区分出
 *   "指代这本书本身"的可点区域。
 * - 网格：[onBookLongClick]。一格就是一张封面，点封面等于点整格，无法与"继续阅读"区分，
 *   所以网格保留长按进详情。
 */
@Composable
internal fun BookshelfShelfContent(
    shelfItems: List<BookshelfBookItem>,
    displayConfig: BookshelfDisplayConfig,
    bottomBarPadding: Dp = LocalBottomBarPadding.current,
    scrollToTopTick: Int,
    immediateScrollToTopTick: Int,
    onBookClick: (BookshelfBookItem) -> Unit,
    onBookCoverClick: (BookshelfBookItem) -> Unit,
    onBookLongClick: (BookshelfBookItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (displayConfig.isGrid) {
        BookshelfGridContent(
            modifier = modifier,
            shelfItems = shelfItems,
            displayConfig = displayConfig,
            bottomBarPadding = bottomBarPadding,
            scrollToTopTick = scrollToTopTick,
            immediateScrollToTopTick = immediateScrollToTopTick,
            onBookClick = onBookClick,
            onBookLongClick = onBookLongClick,
        )
    } else {
        BookshelfListContent(
            modifier = modifier,
            shelfItems = shelfItems,
            displayConfig = displayConfig,
            bottomBarPadding = bottomBarPadding,
            scrollToTopTick = scrollToTopTick,
            immediateScrollToTopTick = immediateScrollToTopTick,
            onBookClick = onBookClick,
            onBookCoverClick = onBookCoverClick,
        )
    }
}

@Composable
private fun BookshelfListContent(
    modifier: Modifier,
    shelfItems: List<BookshelfBookItem>,
    displayConfig: BookshelfDisplayConfig,
    bottomBarPadding: Dp = LocalBottomBarPadding.current,
    scrollToTopTick: Int,
    immediateScrollToTopTick: Int,
    onBookClick: (BookshelfBookItem) -> Unit,
    onBookCoverClick: (BookshelfBookItem) -> Unit,
) {
    val listState = rememberLazyListState()
    val spacing = rememberShelfSpacing(displayConfig.marginPx, bottomBarPadding)
    // 底栏浮在内容之上，滚动条轨道要一起收在底栏之上，滚到底部时拖柄才不会被盖住
    val scrollbarBottomInset = bottomBarPadding
    LaunchedEffect(immediateScrollToTopTick) {
        if (immediateScrollToTopTick > 0) listState.scrollToItem(0)
    }
    LaunchedEffect(scrollToTopTick) {
        if (scrollToTopTick > 0) {
            if (AppConfig.isEInkMode) {
                listState.scrollToItem(0)
            } else {
                listState.animateScrollToItem(0)
            }
        }
    }
    // 页面底不在这里铺：MainRoot 的壁纸层已统一铺顶栏同色底，
    // 这里再画一层会在半透明顶栏（alpha<100）时与容器底叠加成 C×(2α−α²)，比单层深
    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = AppDimens.shelfContentHorizontalPadding,
                top = spacing.topPadding,
                end = AppDimens.shelfContentHorizontalPadding,
                bottom = spacing.bottomPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(spacing.itemSpacing),
        ) {
            items(items = shelfItems, key = { it.key }) { bookItem ->
                BookshelfListItem(
                    bookItem = bookItem,
                    displayConfig = displayConfig,
                    onClick = onBookClick,
                    onCoverClick = onBookCoverClick,
                )
            }
        }
        if (displayConfig.fastScrollerEnabled) {
            VerticalScrollbar(
                state = listState,
                bottomInset = scrollbarBottomInset,
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
    }
}

@Composable
private fun BookshelfGridContent(
    modifier: Modifier,
    shelfItems: List<BookshelfBookItem>,
    displayConfig: BookshelfDisplayConfig,
    bottomBarPadding: Dp = LocalBottomBarPadding.current,
    scrollToTopTick: Int,
    immediateScrollToTopTick: Int,
    onBookClick: (BookshelfBookItem) -> Unit,
    onBookLongClick: (BookshelfBookItem) -> Unit,
) {
    val gridState = rememberLazyGridState()
    val spacing = rememberShelfSpacing(displayConfig.marginPx, bottomBarPadding)
    val scrollbarBottomInset = bottomBarPadding
    LaunchedEffect(immediateScrollToTopTick) {
        if (immediateScrollToTopTick > 0) gridState.scrollToItem(0)
    }
    LaunchedEffect(scrollToTopTick) {
        if (scrollToTopTick > 0) {
            if (AppConfig.isEInkMode) {
                gridState.scrollToItem(0)
            } else {
                gridState.animateScrollToItem(0)
            }
        }
    }
    // 同列表模式：页面底由 MainRoot 壁纸层统一铺，这里不重复画（见上方注释）
    Box(modifier = modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(displayConfig.bookLayout.coerceAtLeast(2)),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = AppDimens.shelfContentHorizontalPadding + spacing.itemMargin,
                top = spacing.topPadding,
                end = AppDimens.shelfContentHorizontalPadding + spacing.itemMargin,
                bottom = spacing.bottomPadding,
            ),
            horizontalArrangement = Arrangement.spacedBy(spacing.itemSpacing),
            verticalArrangement = Arrangement.spacedBy(spacing.itemSpacing),
        ) {
            items(items = shelfItems, key = { it.key }) { bookItem ->
                BookshelfGridItem(
                    bookItem = bookItem,
                    displayConfig = displayConfig,
                    onClick = onBookClick,
                    onLongClick = onBookLongClick,
                )
            }
        }
        if (displayConfig.fastScrollerEnabled) {
            VerticalScrollbar(
                state = gridState,
                bottomInset = scrollbarBottomInset,
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
    }
}

/**
 * 列表 / 网格共用的间距。
 *
 * 对齐原 ItemDecoration 的口径：条目四周各留一个 margin（相邻条目之间即两个 margin），
 * 首个条目顶部即自身 margin（不另加补偿），底部再叠加主导航栏高度以让内容能滚到底栏之上。
 */
@Composable
private fun rememberShelfSpacing(marginPx: Int, bottomBarPadding: Dp): ShelfSpacing {
    val density = LocalDensity.current
    return remember(marginPx, bottomBarPadding, density) {
        with(density) {
            ShelfSpacing(
                itemMargin = marginPx.toDp(),
                itemSpacing = (marginPx * 2).toDp(),
                // 首个条目顶部就是自身 margin，不再另加固定补偿——否则「书架布局」间距调 0
                // 仍离分组/标签栏老远，顶部间隙交给 marginPx 统一掌控
                topPadding = marginPx.toDp(),
                bottomPadding = marginPx.toDp() + bottomBarPadding,
            )
        }
    }
}

/** 由显示配置换算出的间距 */
private data class ShelfSpacing(
    val itemMargin: Dp,
    val itemSpacing: Dp,
    val topPadding: Dp,
    val bottomPadding: Dp,
)
