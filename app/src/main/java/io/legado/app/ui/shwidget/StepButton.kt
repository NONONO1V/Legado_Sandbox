package io.legado.app.ui.shwidget
import io.legado.app.ui.theme.appRadius
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.material3.ripple
import io.legado.app.ui.theme.AppIcons
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove

/** 步进按钮的默认边长：与输入框的 40dp 行高配对，不抢数字本身的视觉重心 */
private val DefaultStepButtonSize = 32.dp

/**
 * 数值步进按钮（`−` / `＋`）。
 *
 * 四个页面原先各写一份（数值弹窗、输入数字弹窗、主题 token 行、详情滑杆），
 * 口径分三套：有的用大号按钮装 16sp 的 `−`/`＋` 字形（40dp 高、48dp 宽，
 * 符号明显比旁边的数字还重），有的用 14sp 字形配 28dp 方块，还有的把全角 `＋`
 * 和半角 `−` 混用——全角加号天生比减号宽一圈。统一到这里：
 *
 * - **用 Lucide 图标（`Icons.Outlined.Remove` / `Icons.Outlined.Add`）而不是文本字形**，
 *   与 [DetailSlider] 的滑杆步进、以及全局图标口径一致（线宽 2、不填充），
 *   不会再出现全角/半角不对齐；
 * - 边长默认 32dp、图标 16dp（[AppIcons.sm]），比原弹窗里的 40×48 按钮小一档；
 * - 禁用态只换图标色（onSurfaceVariant），不做整体 alpha 叠色。
 *
 * @param icon 图标，一般传 `Icons.Outlined.Remove` / `Icons.Outlined.Add`
 * @param onClick 点击回调
 * @param enabled 是否可用；false 时置灰且不响应点击
 * @param size 点击区边长，默认 32dp；行密度高的表格（如主题 token 行）可传更小值
 * @param iconSize 图标边长，默认 16dp
 * @param bordered 是否画 1dp 描边；滑杆旁那种贴边场景传 false
 * @param contentDescription 无障碍描述，纯装饰场景可留 null
 */
@Composable
fun StepButton(
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = DefaultStepButtonSize,
    iconSize: Dp = AppIcons.sm,
    bordered: Boolean = true,
    contentDescription: String? = null,
) {

    val shape = RoundedCornerShape(appRadius())
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .then(if (bordered) Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape) else Modifier)
            .clickable(
                interactionSource = null,
                indication = ripple(color = if (enabled) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant),
                enabled = enabled,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = icon, contentDescription = contentDescription, tint = if (enabled) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(iconSize))
    }
}
