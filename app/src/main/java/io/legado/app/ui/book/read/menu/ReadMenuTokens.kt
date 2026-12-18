package io.legado.app.ui.book.read.menu

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * 阅读页「贴着正文」的那一层 UI（菜单、朗读面板）的配色。
 *
 * 这些界面不用主题色板：底色是阅读页自己的背景（菜单用阅读背景、
 * 朗读面板用 `bottomBackground`），文字色是与它对比的那一支，描边与弱化文字
 * 按文字色降透明度推导。只在 `LegadoTheme(colorScheme = ...)` 这一层换色板，
 * 组件本身不需要知道「自己在阅读页」。
 *
 * 菜单与朗读面板共用这一份口径——两处分别推导会漂成两种灰。
 *
 * 直接构造 M3 [ColorScheme]，容器 / 文字 / 描边都按阅读页口径显式赋值，
 * 不依赖主题 token 快照。
 */

/** 压在 [background] 之上的可读文字色：亮底近黑、暗底纯白 */
private fun onColorFor(background: Color): Color =
    if (background.luminance() > 0.5f) Color(0xFF171717) else Color(0xFFFFFFFF)

/**
 * 由阅读背景色与文字色构造一份完整 M3 色板。
 *
 * 映射口径沿用旧链路：
 * - background / surface / 三级容器 ← [bgColor]（阅读背景，贴正文的一层同色）；
 * - onBackground / onSurface / 配套 on 色 ← [textColor]（与背景对比的那一支）；
 * - 弱化文字 ← 文字色 72% alpha；描边 ← 文字色 18% alpha；
 * - 主色 / 容器等强调角色保留 M3 基线，仅按底色明暗选 light / dark 基线——
 *   旧链路这些角色也来自内置默认，不跟随阅读背景。
 *
 * @param bgColor 底色，`Context.bottomBackground` 或 `ReadMenuUiState.backgroundColor`
 * @param textColor 文字色，`Context.getPrimaryTextColor(isColorLight(bgColor))`
 */
internal fun readMenuColorScheme(bgColor: Int, textColor: Int): ColorScheme {
    val background = Color(bgColor)
    val foreground = Color(textColor)
    val isLight = background.luminance() > 0.5f
    val base = if (isLight) lightColorScheme() else darkColorScheme()
    return base.copy(
        primary = foreground,
        onPrimary = background,
        primaryContainer = foreground.copy(alpha = 0.12f),
        onPrimaryContainer = foreground,
        secondary = foreground,
        onSecondary = background,
        secondaryContainer = foreground.copy(alpha = 0.12f),
        onSecondaryContainer = foreground,
        tertiary = foreground,
        onTertiary = background,
        background = background,
        onBackground = foreground,
        surface = background,
        onSurface = foreground,
        surfaceVariant = foreground.copy(alpha = 0.08f),
        onSurfaceVariant = foreground.copy(alpha = 0.72f),
        surfaceContainerLowest = background,
        surfaceContainerLow = background,
        surfaceContainer = background,
        surfaceContainerHigh = background,
        surfaceContainerHighest = background,
        outline = foreground.copy(alpha = 0.18f),
        outlineVariant = foreground.copy(alpha = 0.18f),
        scrim = background.copy(alpha = 0.75f),
    )
}

/**
 * 阅读浮层（音频播放 / 朗读独立窗）用的深色色板。
 *
 * 旧实现取内置深色槽位再反推色板；这里直接用 M3 官方深色基线，
 * 上下文是独立的 `LegadoTheme`，不影响外层主题。
 */
internal fun readMenuDarkColorScheme(): ColorScheme = darkColorScheme()
