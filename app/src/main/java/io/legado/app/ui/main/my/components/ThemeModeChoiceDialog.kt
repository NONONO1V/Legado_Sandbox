package io.legado.app.ui.main.my.components

import io.legado.app.ui.theme.appRadius
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.legado.app.R

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ripple
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.LightMode

/**
 * 选中卡片的描边 2dp **主色**，未选中 1dp 边框色。
 *
 * 原来未选中也是 `border` 且只差 1dp 粗细——1dp 的粗细差在真机上几乎看不出来，
 * 选中态实际只剩文字色差（`foreground` vs `mutedForeground`）。改成主色描边后
 * 粗细与色相两个维度同时变，扫视一眼就能定位当前项。
 */
private val SelectedBorderWidth = 2.dp
private val IdleBorderWidth = 1.dp

/**
 * 主题模式选择弹窗：三段等宽卡片，取代旧版的一列单选按钮。
 *
 * 每段是「图标 + 名称」的竖排小卡片，选中态是**主色描边 + 主色内容**。
 * 卡片顺序就是传入 [labels] 的顺序，即 `R.array.theme_mode` 的声明顺序
 * （跟随系统 / 亮色 / 暗色），与旧的单选列表一致。
 *
 * 选中即生效并关闭：本组件不持有选中态，落库与关窗由调用点负责，
 * 避免弹窗内部状态与偏好里的真实值不一致。
 *
 * @param labels 选项名称，按 `R.array.theme_mode` 的声明顺序传入（0=跟随系统、1=亮色、2=暗色）
 * @param selectedIndex 当前选中项的下标，越界时视作无选中项
 * @param onSelect 选中回调，参数为下标，可直接交给旧版的落库逻辑
 * @param onDismissRequest 取消、点弹窗外部或返回键时的回调
 */
@Composable
internal fun ThemeModeChoiceDialog(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onDismissRequest: () -> Unit,
) {
    AlertDialog(
    onDismissRequest = onDismissRequest,
    title = {
        Text(text = stringResource(R.string.theme_mode), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        // 三张卡片等高。标签长短差很多（中文"跟随系统"、英文"Follow system"），
                        // 英文那份在 1/3 宽度里必然折行；不做内在高度约束的话三张卡片底边会参差
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                ) {
                    labels.indices.forEach { index ->
                        ThemeModeCard(
                            icon = themeModeIcon(index),
                            label = labels[index],
                            selected = index == selectedIndex,
                            onClick = { onSelect(index) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                    }
                }
    },
    confirmButton = {
        TextButton(onClick = onDismissRequest) { Text(text = stringResource(R.string.cancel)) }
    },
)
}

/**
 * 单张主题模式卡片。
 *
 * 底色取 `dialog` 槽位，与弹窗面板同色——卡片只用描边区分，不额外铺一层对比色，
 * 这样换主题（含 .red 主题包）时不会出现"卡片比弹窗亮一块"的割裂感。
 *
 * 选中态双重冗余：**主色描边 + 主色内容**。原第三重「顶部勾选标记」已删——
 * 它恒占一格把卡片上部撑高，观感差；描边与内容色两重变化已足够扫视定位。
 * 未选中项的文字用 `cardForeground` 而不是 `mutedForeground`——12sp 小字配次要色在
 * 亮色下只有约 4.8:1，刚好踩在 AA 线上，余量太小。
 */
@Composable
private fun ThemeModeCard(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {

    val shape = RoundedCornerShape(appRadius())
    val contentColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    Column(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(
                width = if (selected) SelectedBorderWidth else IdleBorderWidth,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                shape = shape,
            )
            .clickable(
                interactionSource = null,
                indication = ripple(color = contentColor),
                onClick = onClick,
            )
            .padding(vertical = AppSpacing.md, horizontal = AppSpacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
        Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(AppIcons.lg), tint = contentColor)
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                color = contentColor,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                // BasicText 没有 textAlign 参数，对齐写进 TextStyle
                textAlign = TextAlign.Center,
            ),
            // 英文标签（"Follow system"）在 1/3 宽度下要折行，给两行；再多就是字体缩放的极端情况了
            maxLines = 2,
        )
    }
}

/**
 * 下标 → 图标：0 跟随系统（设备轮廓）、1 亮色（太阳）、2 暗色（带星月亮）。
 */
private fun themeModeIcon(index: Int): ImageVector = when (index) {
    0 -> Icons.Outlined.DesktopWindows
    1 -> Icons.Outlined.LightMode
    else -> Icons.Outlined.DarkMode
}
