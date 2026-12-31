package io.legado.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 图标标度。
 *
 * 图标统一用 Material Symbols Rounded（`MsIcons`，24dp 网格、wght 400、FILL 0 描边态）。
 * 先把尺寸和着色统一到这里的档位：
 *
 * - 尺寸只有 16 / 20 / 24 三档，IconThemeProperties 的四小档（x4Small…xLarge）同理；
 * - 着色只有三档：主文字、次要文字、强调色，不用 alpha 叠色的写法。
 *
 * 新代码不再引入其它图标库，也不再出现散落的 `size = 18.dp`。
 * 例外：底栏语义图标（首页 / 书架 / 发现 / RSS / 我的）需要选中态描边↔填充动画，
 * 由 `res/drawable/ic_nav_*.xml` 动画矢量提供，统一在
 * `ui/config/navbar/appearance/NavItemIcons.kt` 映射，不在此列，底栏也不要改回 `MsIcons` 静态图标。
 */
object AppIcons {

    /** 16dp——行内小图标、输入框前后缀 */
    val sm: Dp = 16.dp

    /** 20dp——列表项前后缀、**顶栏图标**（与 20sp 标题同档，见 theme-styles.md §7.7.1） */
    val md: Dp = 20.dp

    /** 24dp——底栏、独立操作、卡片内大图标（顶栏不用这一档） */
    val lg: Dp = 24.dp

    /** 参考线宽档位：2dp */
    val strokeWidth: Dp = 2.dp
}

/**
 * 图标着色三档。取 M3 主题角色色，不写死颜色。
 */
@Composable
fun iconTintPrimary(): Color = MaterialTheme.colorScheme.primary

@Composable
fun iconTintForeground(): Color = MaterialTheme.colorScheme.onBackground

@Composable
fun iconTintMuted(): Color = MaterialTheme.colorScheme.onSurfaceVariant
