package io.legado.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 图标标度。
 *
 * 图标是 **Lucide**：24dp 网格、线宽 2、端点圆角、无填充。
 * 与 Material Icons 的差别不在大小而在画法——Material 有填充面，Lucide 只有线，
 * 所以同样的 24dp 看起来 Lucide 更轻。换成 Lucide 之前，先把尺寸和着色统一到这里的档位：
 *
 * - 尺寸只有 16 / 20 / 24 三档，IconThemeProperties 的四小档（x4Small…xLarge）同理；
 * - 着色只有三档：主文字、次要文字、强调色，不用 alpha 叠色的写法。
 *
 * 图标资源本身仍在替换中（Lucide 的 Compose 矢量图按页引入），
 * 但尺寸与着色从现在起就不该再出现散落的 `size = 18.dp`。
 */
object AppIcons {

    /** 16dp——行内小图标、输入框前后缀 */
    val sm: Dp = 16.dp

    /** 20dp——列表项前后缀、**顶栏图标**（与 20sp 标题同档，见 theme-styles.md §7.7.1） */
    val md: Dp = 20.dp

    /** 24dp——底栏、独立操作、卡片内大图标（顶栏不用这一档） */
    val lg: Dp = 24.dp

    /** 线宽：Lucide 统一 2dp */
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
