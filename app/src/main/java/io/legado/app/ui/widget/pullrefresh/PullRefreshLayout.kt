package io.legado.app.ui.widget.pullrefresh

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

/**
 * Layout for pull to refresh
 *
 * 注意：`content` 里的滚动容器必须关掉自身的 overscroll（拉伸/glow），否则下拉位移
 * 会被它先吃掉，指示器收不到位移、屏幕上只剩平台那条横跨整屏的拉伸弧。
 *
 * 关掉的方式是**在外面包一层** `CompositionLocalProvider(LocalOverscrollFactory provides null)`；
 * **不要**给 `LazyColumn` / `LazyVerticalGrid` / `Pager` 传 `overscrollEffect = null` ——
 * foundation 1.12 里那是「改用 `LocalOverscrollFactory`」的语义，照样会拉伸出圆弧。
 * 详见 [pullRefresh] 的 KDoc 与 `BookshelfScreen` 的整页 provide。
 *
 * @param state [PullRefreshState]
 * @param modifier [Modifier] for the layout
 * @param flipped If true reveals the indicator on the bottom instead of the top
 * @param indicator [PullRefreshIndicator]
 * @param content The content of the box
 */
@Composable
fun PullRefreshLayout(
    state: PullRefreshState,
    modifier: Modifier = Modifier,
    flipped: Boolean = false,
    enabled: Boolean = true,
    indicator: @Composable () -> Unit = {
        PullRefreshIndicator(
            state = state,
            flipped = flipped,
        )
    },
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .pullRefresh(
                state = state,
                inverse = flipped,
                enabled = enabled,
            )
            .then(modifier),
    ) {
        content()

        val indicatorAlignment = if (flipped) Alignment.BottomCenter else Alignment.TopCenter
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(indicatorAlignment),
            contentAlignment = Alignment.Center,
        ) {
            indicator()
        }
    }
}
