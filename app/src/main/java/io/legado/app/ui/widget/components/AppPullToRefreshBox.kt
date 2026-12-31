package io.legado.app.ui.widget.components

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import io.legado.app.ui.theme.LegadoTheme

/**
 * 统一的下拉刷新容器：M3 Expressive 波浪指示器（[PullToRefreshDefaults.LoadingIndicator]）。
 *
 * 替代各页直接调用 [PullToRefreshBox]：后者的默认指示器是圆形箭头（`Indicator`），
 * 与全局的 [AppLoadingIndicator] 形变波浪观感不一致；这里把 state 提出来同时交给
 * 容器与指示器，并固定用 Expressive 的波浪加载指示器，OptIn 在本文件内部吸收，
 * 调用方无需逐文件声明 `ExperimentalMaterial3ExpressiveApi`。
 *
 * 用法与 [PullToRefreshBox] 一致（只保留实际用到的参数），内容区需自行关掉平台
 * overscroll（`LocalOverscrollFactory provides null`），否则下拉位移会被平台拉伸弧
 * 先吃掉，指示器收不到进度。
 *
 * @param isRefreshing 是否正在刷新；驱动指示器进 / 出刷新态
 * @param onRefresh 下拉超过阈值并松手时的回调
 * @param modifier 容器修饰符（通常 `Modifier.fillMaxSize()` 等）
 * @param contentAlignment 内容区对齐方式，默认与 [PullToRefreshBox] 一致为左上
 * @param content 可滚动的内容
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppPullToRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit,
) {
    val state = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier,
        state = state,
        contentAlignment = contentAlignment,
        indicator = {
            PullToRefreshDefaults.LoadingIndicator(
                state = state,
                isRefreshing = isRefreshing,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        },
        content = content,
    )
}

// ── 预览（§10.1 强制）────────────────────────────────────────

@Preview(showBackground = true)
@Composable
private fun AppPullToRefreshBoxPreview() {
    LegadoTheme {
        AppPullToRefreshBox(
            isRefreshing = true,
            onRefresh = {},
        ) {}
    }
}
