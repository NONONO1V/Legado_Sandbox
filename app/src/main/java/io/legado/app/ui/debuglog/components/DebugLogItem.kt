package io.legado.app.ui.debuglog.components
import io.legado.app.ui.theme.appRadius
import androidx.compose.material3.Badge
import androidx.compose.material3.Text
import androidx.compose.material3.ripple

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.model.debug.DebugEvent
import io.legado.app.model.debug.DebugLevel
import io.legado.app.ui.theme.LocalAppFonts
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Warning

/**
 * 调试日志列表项组件
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DebugLogItem(
    log: DebugEvent,
    onClick: (DebugEvent) -> Unit,
    onLongClick: (DebugEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 底色按日志级别走语义色（错误 destructive / 警告 accent），属「用语义色表达状态」，
    // 按规范保持原样，只把 M3 Surface 换成 Box 自绘
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(appRadius()))
            .background(getBackgroundColorByLevel(log.level))
            .combinedClickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = { onClick(log) },
                onLongClick = { onLongClick(log) },
            ),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(imageVector = getIconByLevel(log.level), contentDescription = log.level.displayName, modifier = Modifier.size(24.dp), tint = getTintColorByLevel(log.level))

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = log.message,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = LocalAppFonts.current.body,
                        fontWeight = FontWeight.Medium,
                        color = getContentColorByLevel(log.level),
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = formatRelativeTime(log.time),
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = LocalAppFonts.current.body,
                        ),
                    )

                    if (log.category != io.legado.app.model.debug.DebugCategory.APP) {
                        Badge(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ) {
                            Text(
                                text = log.category.name,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = LocalAppFonts.current.body,
                                ),
                            )
                        }
                    }
                }
            }

            if (log.duration != null && log.duration > 0) {
                Spacer(Modifier.width(8.dp))

                Text(
                    text = "${log.duration}ms",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = getDurationColor(log.duration!!),
                        fontFamily = LocalAppFonts.current.body,
                        fontWeight = FontWeight.Bold,
                    ),
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
        }
    }
}

// ==================== 辅助函数 ====================

@Composable
private fun getBackgroundColorByLevel(level: DebugLevel) = when (level) {
    DebugLevel.ERROR -> MaterialTheme.colorScheme.error
    DebugLevel.WARN -> MaterialTheme.colorScheme.tertiaryContainer
    else -> MaterialTheme.colorScheme.surfaceVariant
}

@Composable
private fun getIconByLevel(level: DebugLevel): ImageVector = when (level) {
    DebugLevel.ERROR -> Icons.Outlined.ErrorOutline
    DebugLevel.WARN -> Icons.Outlined.Warning
    else -> Icons.Outlined.Info
}

@Composable
private fun getTintColorByLevel(level: DebugLevel) = when (level) {
    DebugLevel.ERROR -> MaterialTheme.colorScheme.error
    DebugLevel.WARN -> MaterialTheme.colorScheme.tertiaryContainer
    else -> MaterialTheme.colorScheme.primary
}

@Composable
private fun getContentColorByLevel(level: DebugLevel) = when (level) {
    DebugLevel.ERROR -> MaterialTheme.colorScheme.onError
    DebugLevel.WARN -> MaterialTheme.colorScheme.onTertiaryContainer
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
private fun getDurationColor(durationMs: Long) = when {
    durationMs > 1000 -> MaterialTheme.colorScheme.error
    durationMs > 500 -> MaterialTheme.colorScheme.tertiaryContainer
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

private fun formatRelativeTime(timestamp: Long): String {
    val now = System.currentTimeMillis()
    val diff = now - timestamp

    return when {
        diff < 1000 -> "刚刚"
        diff < 60_000 -> "${diff / 1000}秒前"
        diff < 3600_000 -> "${diff / 60_000}分钟前"
        diff < 86400_000 -> "${diff / 3600_000}小时前"
        else -> SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(timestamp))
    }
}
