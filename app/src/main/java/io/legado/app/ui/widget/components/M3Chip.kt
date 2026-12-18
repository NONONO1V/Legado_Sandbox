package io.legado.app.ui.widget.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.ui.theme.AppSpacing

/**
 * 标签 chip：M3 FilterChip 观感——32dp 高、[MaterialTheme.shapes.small] 圆角、无描边；
 * 选中 `secondaryContainer` 底、未选中 `surfaceContainerLow` 浅底，靠色阶而非描边区分。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun M3Chip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /**
     * 文字**左侧**的图标槽。「图标 + 文案」的分类标签用（如调试日志分类标签）。
     * 图标颜色不受本组件的 content 色接管，由调用方按选中态自己给
     * （通常选中 `primary`、未选中 `mutedForeground`）。
     */
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    /**
     * true 时高度撑满外层容器，替代固定的 32dp。
     *
     * 阅读菜单的书源胶囊用这个：旧版 `tv_source_action` 是 `0dp` 高、上下分别约束到
     * 章节名与章节链接，于是它和左侧两行文字同高；不撑满就会出现「文字两行、胶囊一行」
     * 的错高。
     *
     * 注意：调用方那一行的外层容器必须把高度收窄（比如 `Modifier.height(IntrinsicSize.Min)`），
     * 否则 fillMaxHeight 会拿外层 Column 的可用高度当目标，把胶囊撑到满屏。
     */
    fillHeight: Boolean = false,
    /**
     * 圆角。默认用 M3 `shapes.small`，与按钮/卡片同一口径；
     * 个别场景想要别的圆角（如全圆角胶囊）时再显式传值。
     */
    shape: Shape = MaterialTheme.shapes.small,
    /**
     * 长按回调，默认 null 表示无长按交互（走普通 [clickable]，与旧行为一致）。
     * 书籍详情页的分类标签用这个：点击跳搜索、长按只发 js 回调不跳转——
     * 与旧版 `setLabels(click, longClick)` 的两种手势对齐。
     */
    onLongClick: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val container = if (selected) colors.secondaryContainer else colors.surfaceContainerLow
    val content = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant
    val interaction = if (onLongClick != null) {
        Modifier.combinedClickable(
            interactionSource = null,
            // 与按钮同口径：按下色取 chip 自己的前景色
            indication = m3PressIndication(content),
            onClick = onClick,
            onLongClick = onLongClick,
        )
    } else {
        Modifier.clickable(
            interactionSource = null,
            indication = m3PressIndication(content),
            onClick = onClick,
        )
    }
    Box(
        modifier = modifier
            .then(
                if (fillHeight) {
                    Modifier.fillMaxHeight()
                } else {
                    Modifier.height(32.dp)
                },
            )
            .clip(shape)
            .background(container)
            .then(interaction)
            .padding(horizontal = AppSpacing.md),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (leadingIcon != null) {
                Box(modifier = Modifier.padding(end = 4.dp)) { leadingIcon() }
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = content,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
                // 宽度被调用方限死时（如阅读菜单书源胶囊 96dp），不配 ellipsis 会硬切半个字
                overflow = TextOverflow.Ellipsis,
            )
            if (trailingIcon != null) {
                Box(modifier = Modifier.padding(start = 4.dp)) { trailingIcon() }
            }
        }
    }
}
