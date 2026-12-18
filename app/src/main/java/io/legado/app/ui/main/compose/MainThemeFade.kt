package io.legado.app.ui.main.compose

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import io.legado.app.help.config.ThemeConfig
import io.legado.app.lib.theme.ThemeTransition
import io.legado.app.ui.theme.AppMotion

/**
 * 日夜切换的 Compose 侧过渡。
 *
 * 主题切换会清任务重新拉起 `MainActivity`，新窗口里所有 state 一开始就是新主题的，
 * 所以 `animateXxxAsState` 这类「从当前值变到目标值」的写法在这里不会动——没有旧值。
 * 旧值由 [ThemeTransition] 从切换前的窗口递过来，这里用一个 [Animatable] 驱动
 * **单一的 progress**，页面背景与底栏共用它，节奏天然一致。
 *
 * 过渡形式是标准的交叉淡化：新页面完整画在底下，起点层（旧壁纸或旧纯色）盖在
 * 上面按 `1 - progress` 淡出。起点层放在 `BottomBarHazeSource` 内，因此底栏玻璃
 * 在过渡期间采到的也是这份混合结果，不会出现「玻璃后面先变、页面后变」。
 *
 * 时长与曲线走项目现行的 [AppMotion]。
 */
data class MainThemeFadeState(
    val progress: Float,
    val startWallpaper: MainWallpaper?,
    val startSolidColor: Color,
    val startBarColor: Color?,
)

/**
 * 观察一次待播的过渡并推进 progress；普通启动（[ThemeTransition.pending] 为 null）
 * 返回 null，直接跳变不画起点层。
 *
 * 起点由 StateFlow 发布而不是手动跨窗口传参：`collectAsState` 让新窗口的 composition
 * 自己订阅，动画播完后 [ThemeTransition.consume] 把标记取走，配置变更导致的重组
 * 不会重复播放。页面背景与底栏共用同一个 [Animatable] 的进度，节奏天然一致。
 */
@Composable
fun rememberMainThemeFade(): MainThemeFadeState? {
    val pending by ThemeTransition.pending.collectAsStateWithLifecycle()
    val start = pending ?: return null
    // 起点图从进程级缓存取一份独立 Drawable 副本；缓存被淘汰时退回起点纯色，不让过渡整个消失
    val startWallpaper = remember(start) {
        start.wallpaperSignature?.let { signature ->
            ThemeConfig.getCachedBgImage(signature)?.asMainWallpaper(signature)
        }
    }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(start) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(AppMotion.SLOW, easing = AppMotion.standardEasing),
        )
        ThemeTransition.consume()
    }
    return MainThemeFadeState(
        progress = progress.value,
        startWallpaper = startWallpaper,
        startSolidColor = Color(start.solidColor ?: 0),
        startBarColor = start.bottomBarColor?.let { Color(it) },
    )
}

/**
 * 起点层：盖在页面内容之上淡出。进度到 1 后不再组合，避免长期持有起点壁纸。
 */
@Composable
fun MainThemeFadeOverlay(
    state: MainThemeFadeState,
    modifier: Modifier = Modifier,
) {
    if (state.progress >= 1f) return
    Box(modifier.fillMaxSize().alpha(1f - state.progress)) {
        val wallpaper = state.startWallpaper
        if (wallpaper != null) {
            Image(
                painter = wallpaper.rememberPainter(),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(Modifier.fillMaxSize().background(state.startSolidColor))
        }
    }
}
