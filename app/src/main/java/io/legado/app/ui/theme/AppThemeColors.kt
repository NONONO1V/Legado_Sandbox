package io.legado.app.ui.theme

import androidx.compose.ui.graphics.toArgb
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ApplicationThemeManager
import io.legado.app.utils.ColorUtils

/**
 * View 侧取色桥：把 M3 色板折算成 View 侧要的 `@ColorInt`。
 *
 * ## 为什么需要这一层
 *
 * 唯一颜色真源是应用主题的 M3 角色色；[ApplicationThemeManager.appColorScheme] 生成 M3 色板。
 * `TitleBar`、底栏、页面底、各种自定义 View 与 `lib/theme` 那批取色扩展要的是 `Int`，
 * 没有这一层两侧就会各取各的——历史上曾出现顶栏/页面底走原生深色、标题文字与分隔线
 * 走浅色槽位，同一个顶栏里深浅两套色直接打架。
 *
 * 这一层就是那 500 多处 `context.primaryColor / backgroundColor / accentColor / bottomBackground`
 * 的新来源：改桥不改调用点，存量 View 代码自动跟随主题槽位。
 *
 * ## 取值顺序
 *
 * 1. [ApplicationThemeManager.appColorScheme] —— 与 Compose 侧同一份 M3 色板；
 * 2. 两项应用级偏好覆盖：[accent] / [bottomBackground] 有覆盖值就用，没设过就跟色板走；
 *    [transparentNavBar] 是布尔开关，直接取偏好。
 *
 * @property isLightBackground 背景是浅色（**文字该用深色**）。名字刻意说清方向：
 *   存量代码里的 `Context.isDarkTheme` 就是这个含义，只是在原生口径下叫"暗色主题"容易读反。
 */
data class AppThemeColors(
    val primary: Int,
    val primaryDark: Int,
    /**
     * 强调色。用户没设应用级覆盖时取主题主色 primary（底栏选中项等依此显示）。
     */
    val accent: Int,
    val background: Int,
    /**
     * 顶栏底色。
     *
     * 没有独立的"顶栏颜色"槽位——顶栏与页面底是同一个颜色（见官方截图：整页一色，
     * 顶栏只靠标题字号与可选的分割线与内容区分）。所以这里直接取 [background]，
     * 顶栏配置（`pageTopBarColors`）显式配了色时才由它覆盖。
     */
    val topBar: Int,
    val bottomBackground: Int,
    val foreground: Int,
    val mutedForeground: Int,
    val card: Int,
    val border: Int,
    val divider: Int,
    val transparentNavBar: Boolean,
    val isLightBackground: Boolean,
) {

    /** 按背景深浅取主要文字色：浅底用深色字，深底用浅色字 */
    val primaryTextColor: Int
        get() = if (isLightBackground) {
            AppThemeColors.darkText
        } else {
            AppThemeColors.lightText
        }

    private companion object {
        // 与 res/values/colors_material_design.xml 的 md_light_primary_text / md_dark_primary_text 对齐
        const val darkText = 0xDE000000.toInt()
        const val lightText = 0xFFFFFFFF.toInt()
    }
}

/**
 * 当前的 View 侧取色桥。
 *
 * @param isNight 取日间还是夜间那套槽位，默认跟 [AppConfig.isNightTheme]
 */
fun appThemeColors(isNight: Boolean = AppConfig.isNightTheme): AppThemeColors {
    // View 侧与 Compose 侧同源：都从 M3 色板派生，主题编辑器改色后两侧一起变。
    val scheme = ApplicationThemeManager.appColorScheme(isNight)
    val primary = scheme.primary.toArgb()
    val background = scheme.background.toArgb()
    val overrideAccent = AppConfig.appAccentColor
    val overrideBottom = AppConfig.appBottomBackground
    return AppThemeColors(
        primary = primary,
        // 原生口径里 primaryDark 是状态栏色：没配过就由 primary 加深一档
        primaryDark = ColorUtils.darkenColor(primary),
        // 用户没设应用级强调色时，兜底落回主题主色 primary（底栏选中项等强调色依此显示）。
        accent = overrideAccent
            .takeIf { it != AppConfig.noColorOverride }
            ?: primary,
        background = background,
        topBar = background,
        // 用户显式设过底栏覆盖值时用覆盖值，否则跟页面底
        bottomBackground = overrideBottom
            .takeIf { it != AppConfig.noColorOverride }
            ?: background,
        foreground = scheme.onBackground.toArgb(),
        mutedForeground = scheme.onSurfaceVariant.toArgb(),
        card = scheme.surfaceContainerLow.toArgb(),
        border = scheme.outlineVariant.toArgb(),
        divider = scheme.outlineVariant.toArgb(),
        transparentNavBar = AppConfig.appTransparentNavBar,
        isLightBackground = ColorUtils.isColorLight(background),
    )
}
