@file:OptIn(ExperimentalHazeApi::class)

package io.legado.app.ui.main.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur

/**
 * 底栏玻璃 / 磨砂的材质层（Haze 2.1.0）。
 *
 * 模糊、tint、噪点与低版本降级 scrim 都收在同一个 `HazeBlurStyle` 里；source 与
 * surface 共享 [HazeState]，不需要跨 View 采样，也不会出现多层不透明互相盖住。
 *
 * ## 平台边界（官方 `platforms` 文档，Haze 2.1.0）
 *
 * - API 33+：`RenderEffect` 真模糊，最佳；
 * - API 31/32：`RenderEffect` 真模糊，Haze 1.6+ 用 pre-draw 手动失效保证刷新；
 * - API 30 及以下：`blurEnabled` 默认 false，走 [BottomBarHazeSpec.fallbackTint] 的半透明
 *   scrim，**不是真模糊**。本项目 minSdk 29，这两档设备必须靠 fallback 保证不发灰、不透明，
 *   所以 fallback 显式给了主题色实底，不能留 null（留 null 就是旧版「玻璃不显示」的观感）。
 *
 * ## 使用约束
 *
 * `HazeInput.Sources` 只能消费挂在 [BottomBarHazeSource] 里、**画在 Compose graphics layer 中**
 * 的像素；普通 Android View 的 `background` 不在捕获范围内。`MainRoot` 把壁纸与 5 个 Tab
 * 一起画进 source 层，底栏材质层作为后绘制的同级节点，两者共用同一个 [HazeState] 且
 * 同属一个 ComposeView。
 */

/** 一套材质参数。按 `effectMode` 给三档，颜色由调用方按当前主题传入。 */
@Immutable
data class BottomBarHazeSpec(
    /** false = 实色档，不挂 hazeBlur（避免无谓的每帧捕获） */
    val enabled: Boolean,
    val blurRadius: Dp,
    /** 模糊结果之上叠的色调；给很淡的一层，保证图标/文字对比度 */
    val tint: Color,
    /** API <= 30 或模糊不可用时的 scrim：必须是**有明确色相的半透明实底** */
    val fallbackTint: Color,
    val noiseFactor: Float,
)

/**
 * 形态预设 → 材质档位。
 *
 * 只按 [BottomBarEffect] 分三档（磨砂 26dp 最糊、通透玻璃 12dp 最透、玻璃质感 18dp 居中），
 * `BottomBarLayout` 决定的圆角 / 边距 / 阴影不在这里管。实色档直接关掉效果。
 *
 * 「无底色」预设只影响底色，材质照画；两者在 [BottomBarHazeSpec] 里是独立字段。
 */
fun bottomBarHazeSpec(
    effectMode: BottomBarEffect,
    surfaceColor: Color,
    isLight: Boolean,
): BottomBarHazeSpec {
    // 浅色用白、深色用近黑，避免与主题页面底色混出灰浊的中间色
    val neutral = if (isLight) Color.White else Color(0xFF16181C)
    return when (effectMode) {
        BottomBarEffect.Frosted -> BottomBarHazeSpec(
            enabled = true,
            blurRadius = 26.dp,
            tint = neutral.copy(alpha = 0.20f),
            fallbackTint = surfaceColor.copy(alpha = 0.92f),
            noiseFactor = 0.14f,
        )

        BottomBarEffect.Glass -> BottomBarHazeSpec(
            enabled = true,
            blurRadius = 12.dp,
            tint = neutral.copy(alpha = 0.10f),
            fallbackTint = surfaceColor.copy(alpha = 0.88f),
            noiseFactor = 0.06f,
        )

        BottomBarEffect.GlassTexture -> BottomBarHazeSpec(
            enabled = true,
            blurRadius = 18.dp,
            tint = neutral.copy(alpha = 0.15f),
            fallbackTint = surfaceColor.copy(alpha = 0.90f),
            noiseFactor = 0.10f,
        )

        BottomBarEffect.Solid -> BottomBarHazeSpec(
            enabled = false,
            blurRadius = 0.dp,
            tint = Color.Transparent,
            fallbackTint = Color.Transparent,
            noiseFactor = 0f,
        )
    }
}

/** 底栏 source 与 surface 必须共用同一个实例；由宿主在 composition 顶层创建。 */
@Composable
fun rememberBottomBarHazeState(): HazeState = rememberHazeState()

/**
 * 标记采样源：壁纸（或纯色底）+ 5 个 Tab 的内容都放进这里。
 *
 * 与 [BottomBarHazeSurface] 同属 `MainRoot` 的一棵 composition，共享同一个 ComposeView，
 * 不需要跨 composition 的坐标换算。
 */
@Composable
fun BottomBarHazeSource(
    state: HazeState,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier = modifier.hazeSource(state), content = content)
}

/**
 * 底栏材质层。圆角与材质在同一层由 [shape] 的 clip 完成，
 * 不需要外层容器再裁一次，也不会裁掉边缘的模糊结果。
 */
@Composable
fun BottomBarHazeSurface(
    state: HazeState,
    spec: BottomBarHazeSpec,
    shape: Shape,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    // Style 按身份比较，必须 remember / 提升；每次重组新建会让节点反复重解析
    val style = remember(spec) {
        HazeBlurStyle {
            blurRadius(spec.blurRadius)
            backgroundColor(Color.Transparent)
            colorEffects(listOf(HazeColorEffect.tint(spec.tint)))
            fallbackColorEffect(HazeColorEffect.tint(spec.fallbackTint))
            noiseFactor(spec.noiseFactor)
            alpha(1f)
        }
    }
    Box(
        modifier = modifier
            .clip(shape)
            .then(
                if (spec.enabled) {
                    Modifier.hazeBlur(input = HazeInput.Sources(state), style = style)
                } else {
                    Modifier
                },
            ),
        content = content,
    )
}
