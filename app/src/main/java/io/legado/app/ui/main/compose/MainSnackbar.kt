package io.legado.app.ui.main.compose

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.launch

/**
 * 全局 Snackbar 状态，由 `MainRoot` 在 composition 根创建并 provide。
 *
 * 主壳是单一 composition 根 + [androidx.compose.foundation.pager.HorizontalPager]，五个 tab
 * 共用一条 Snackbar 队列：用 `compositionLocalOf` 下发，各页只管发消息，宿主只在根画一个
 * [SnackbarHost]，避免每个 tab 各挂一个宿主导致消息排队互不可见、切换 tab 时被一起销毁。
 */
val LocalSnackbarHostState = compositionLocalOf<SnackbarHostState> {
    error("LocalSnackbarHostState 未提供：主界面 Snackbar 必须挂在 MainRoot 子树里")
}

/**
 * 主壳 Snackbar 宿主：原生 M3 [SnackbarHost]（默认 [androidx.compose.material3.Snackbar]）。
 *
 * 不自定义配色——M3 Snackbar 默认容器/前景走 `colorScheme.inverseSurface/inverseOnSurface`，
 * 天然随主题（含夜间）联动，符合「用 M3 原生」的口径。[bottomPadding] 为底栏让位高度，
 * 由调用方传入（宽屏 Rail 档为 0），使 Snackbar 浮在底栏之上而非被盖住。
 */
@Composable
fun MainSnackbarHost(
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
) {
    val hostState = LocalSnackbarHostState.current
    SnackbarHost(
        hostState = hostState,
        modifier = modifier.padding(bottom = bottomPadding),
    )
}

/**
 * 记住一个发送消息的函数：[hostState.showSnackbar] 是挂起调用，这里固定用 `rememberCoroutineScope`
 * 起协程，调用方在 effect / 回调里只传文案即可，不必各自持有 scope 与 state。
 *
 * 用 `remember` 包住 lambda 保证引用稳定，避免每次重组产生新函数导致子 composable 失效。
 */
@Composable
fun rememberShowSnackbar(): (String) -> Unit {
    val hostState = LocalSnackbarHostState.current
    val scope = rememberCoroutineScope()
    return remember(hostState, scope) {
        { message: String ->
            scope.launch { hostState.showSnackbar(message) }
        }
    }
}
