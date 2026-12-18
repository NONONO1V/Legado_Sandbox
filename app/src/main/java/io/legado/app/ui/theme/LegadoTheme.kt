package io.legado.app.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import io.legado.app.help.config.AppConfig
import io.legado.app.lib.theme.eInkGrayscale

/**
 * Legado 的 Compose 主题层。
 *
 * ## 配色：应用内编辑配色（M3 角色色）
 *
 * `MaterialTheme.colorScheme` 由当前生效的主题角色色生成——主题编辑器里改的
 * Primary / Secondary / Tertiary / Surface / Error 等 M3 角色色驱动全部 Compose 页，
 * View 页经 `appThemeColors` 桥读同一份真源，两侧同源。
 *
 * 配色不再沿用旧体系的语义槽位（foreground/card/muted…），也不取系统动态色；
 * 详见 `docs/project-rules/compose/theme-styles.md` 的主题章节。深浅模式由 Surface 亮度判定。
 *
 * ## 字体与渲染
 *
 * 自定义字体仍由 [LocalAppFonts] 注入，并经 [rememberAppTypography] 进入 M3 的排版档位。
 * 墨水屏灰度合成留在主题层最外侧，所有子窗口（页面、弹窗、面板、菜单）都覆盖得到。
 *
 * ## 页面级配色覆盖
 *
 * [colorScheme] 仅供阅读菜单 / 朗读面板等**沉浸式自定义背景**场景传入快照——那些页面
 * 的底色是阅读背景而不是主题色；普通页面不传，走主题角色色。
 *
 * @param colorScheme 页面级色板覆盖；为 null 时用当前主题的 M3 角色色
 * @param content 子组件内容
 */
@Composable
fun LegadoTheme(
    colorScheme: ColorScheme? = null,
    content: @Composable () -> Unit,
) {
    val roles = rememberAppRoles()
    val isDark = M3ThemeRoles.isDark(roles, fallback = AppConfig.isNightTheme)
    // 普通页：色板来自主题的 M3 角色色（唯一真源）。
    // 页面覆盖（阅读沉浸快照）：调用方直接传构造好的 ColorScheme。
    val scheme = colorScheme ?: remember(roles, isDark) { roles.resolveColorScheme(isDark) }

    // 字体必须在 MaterialTheme 外层提供：Typography 是 MaterialTheme 的参数，
    // 而 rememberAppTypography() 要读 LocalAppFonts.current，同一作用域里得先可见。
    val fonts = rememberAppFonts()

    CompositionLocalProvider(LocalAppFonts provides fonts) {
        MaterialTheme(
            colorScheme = scheme,
            typography = rememberAppTypography(),
            // M3 形状标度：small/medium/large 统一用当前主题圆角档位派生，
            // 方形 0dp / 圆角 12dp / 全圆 20dp（见 ComposeShapes.appRadius）。
            shapes = rememberAppShapes(),
        ) {
            // 墨水屏渲染的 Compose 侧入口：在这一层的范围内把内容按灰阶合成。
            // propagateMinConstraints 打开：这一层只做合成，不改变子内容的测量约束。
            Box(
                modifier = Modifier.eInkGrayscale(),
                propagateMinConstraints = true,
            ) {
                content()
            }
        }
    }
}
