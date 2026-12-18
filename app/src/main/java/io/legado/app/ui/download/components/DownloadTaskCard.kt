package io.legado.app.ui.download.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.theme.iconTintForeground
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import io.legado.app.R
import io.legado.app.service.DownloadStatus
import io.legado.app.service.DownloadTask
import io.legado.app.utils.ConvertUtils
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults

/**
 * 下载任务卡片
 * 显示单个下载任务的信息和操作按钮
 */
@Composable
fun DownloadTaskCard(
    task: DownloadTask,
    onCancelClick: () -> Unit,
    onRetryClick: () -> Unit,
    onOpenFileClick: () -> Unit = {},
    onOpenFolderClick: () -> Unit = {},
    onCopyPathClick: () -> Unit = {},
) {
    var showMenu by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            // 无障碍：合并卡片内文本节点（accessibility.md §15.2）
            .semantics(mergeDescendants = true) {}
            .then(
                if (task.status == DownloadStatus.SUCCESSFUL) {
                    Modifier.clickable { showMenu = true }
                } else {
                    Modifier
                },
            ),
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Column(modifier = Modifier.padding(AppSpacing.lg)) {

                            Column(
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    // 状态图标
                                    StatusIcon(task.status, modifier = Modifier.size(AppIcons.lg))

                                    Spacer(modifier = Modifier.width(AppSpacing.md))

                                    // 文件名和状态信息
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = task.fileName,
                                            style = MaterialTheme.typography.bodyLarge.copy(
                                                fontFamily = LocalAppFonts.current.body,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                fontWeight = FontWeight.Medium,
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Spacer(modifier = Modifier.height(AppSpacing.xs))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            // 状态文本
                                            Text(
                                                text = getStatusText(task.status),
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontFamily = LocalAppFonts.current.body,
                                                    color = getStatusColor(task.status),
                                                ),
                                            )
                                            // 下载中显示进度百分比
                                            if (task.status == DownloadStatus.RUNNING) {
                                                Spacer(modifier = Modifier.width(AppSpacing.sm))
                                                Text(
                                                    text = "${task.progress}%",
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        fontFamily = LocalAppFonts.current.mono,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        fontWeight = FontWeight.Medium,
                                                    ),
                                                )
                                            }
                                            // 显示文件总大小
                                            if (task.totalSize > 0) {
                                                Spacer(modifier = Modifier.width(AppSpacing.sm))
                                                Text(
                                                    text = ConvertUtils.formatFileSize(task.totalSize.toLong()),
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        fontFamily = LocalAppFonts.current.body,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    ),
                                                )
                                            }
                                        }
                                    }

                                    // 操作按钮
                                    when (task.status) {
                                        DownloadStatus.RUNNING, DownloadStatus.PENDING -> {
                                            // 取消按钮
                                            IconButton(onClick = onCancelClick) {
                                                Icon(imageVector = Icons.Outlined.Pause, contentDescription = stringResource(R.string.cancel), tint = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                        DownloadStatus.PAUSED -> {
                                            // 继续按钮
                                            IconButton(onClick = onRetryClick) {
                                                Icon(imageVector = Icons.Outlined.PlayArrow, contentDescription = stringResource(R.string.download_resume), tint = MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                        DownloadStatus.FAILED -> {
                                            // 重试按钮
                                            IconButton(onClick = onRetryClick) {
                                                Icon(imageVector = Icons.Outlined.Refresh, contentDescription = stringResource(R.string.retry), tint = MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                        DownloadStatus.SUCCESSFUL -> {
                                            // 删除按钮移至 PopupMenu
                                        }
                                    }
                                }

                                // 下载中或等待中显示进度条
                                if (task.status == DownloadStatus.RUNNING || task.status == DownloadStatus.PENDING) {
                                    Spacer(modifier = Modifier.height(AppSpacing.md))
                                    LinearProgressIndicator(
                                        progress = { task.progress / 100f },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }

                                // 下载中显示速度 + 已下载/总大小
                                if (task.status == DownloadStatus.RUNNING && task.downloadedSize > 0 && task.totalSize > 0) {
                                    Spacer(modifier = Modifier.height(AppSpacing.sm))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = "${ConvertUtils.formatFileSize(task.downloadedSize.toLong())} / ${ConvertUtils.formatFileSize(task.totalSize.toLong())}",
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = LocalAppFonts.current.body,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            ),
                                        )
                                        if (task.speed > 0) {
                                            Text(
                                                text = "${formatSpeed(task.speed)}/s",
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontFamily = LocalAppFonts.current.body,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontWeight = FontWeight.Medium,
                                                ),
                                            )
                                        }
                                    }
                                }

                                // 来源信息
                                if (task.sourceUrl.isNotEmpty() || task.downloadUrl.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(AppSpacing.sm))
                                    if (task.sourceUrl.isNotEmpty()) {
                                        Text(
                                            text = stringResource(R.string.download_source_label, task.sourceUrl),
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = LocalAppFonts.current.body,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                    if (task.downloadUrl.isNotEmpty()) {
                                        Text(
                                            text = stringResource(R.string.download_link_label, task.downloadUrl),
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = LocalAppFonts.current.body,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }

                                // 操作菜单（仅已完成状态）
                                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                    DropdownMenuItem(text = { Text(stringResource(R.string.download_open_file)) }, leadingIcon = { Icon(imageVector = Icons.Outlined.OpenInNew, contentDescription = null, tint = iconTintForeground()) }, onClick = { onOpenFileClick() })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.download_open_folder)) }, leadingIcon = { Icon(imageVector = Icons.Outlined.Folder, contentDescription = null, tint = iconTintForeground()) }, onClick = { onOpenFolderClick() })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.download_copy_path)) }, leadingIcon = { Icon(imageVector = Icons.Outlined.ContentCopy, contentDescription = null, tint = iconTintForeground()) }, onClick = { onCopyPathClick() })
                                    HorizontalDivider()
                                    DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, leadingIcon = { Icon(imageVector = Icons.Outlined.Delete, contentDescription = null, tint = iconTintForeground()) }, onClick = { onCancelClick() })
                                }
                            }

            }
        }
    }
}

/**
 * 状态图标
 * 根据下载状态显示不同图标和颜色
 */
@Composable
fun StatusIcon(status: DownloadStatus, modifier: Modifier = Modifier) {
    val (icon, color) = when (status) {
        DownloadStatus.RUNNING -> Icons.Outlined.Refresh to MaterialTheme.colorScheme.primary
        DownloadStatus.PENDING -> Icons.Outlined.Schedule to MaterialTheme.colorScheme.onSurfaceVariant
        DownloadStatus.PAUSED -> Icons.Outlined.Pause to MaterialTheme.colorScheme.onSurfaceVariant
        DownloadStatus.SUCCESSFUL -> Icons.Outlined.CheckCircle to MaterialTheme.colorScheme.tertiaryContainer
        DownloadStatus.FAILED -> Icons.Outlined.ErrorOutline to MaterialTheme.colorScheme.error
    }
    Icon(imageVector = icon, contentDescription = null, modifier = modifier, tint = color)
}

/**
 * 获取状态文本
 */
@Composable
fun getStatusText(status: DownloadStatus): String = when (status) {
    DownloadStatus.RUNNING -> stringResource(R.string.download_status_running)
    DownloadStatus.PENDING -> stringResource(R.string.download_status_pending)
    DownloadStatus.PAUSED -> stringResource(R.string.download_status_paused)
    DownloadStatus.SUCCESSFUL -> stringResource(R.string.download_status_completed)
    DownloadStatus.FAILED -> stringResource(R.string.download_status_failed)
}

/**
 * 获取状态颜色
 */
@Composable
fun getStatusColor(status: DownloadStatus): Color = when (status) {
    DownloadStatus.RUNNING -> MaterialTheme.colorScheme.primary
    DownloadStatus.PENDING -> MaterialTheme.colorScheme.onSurfaceVariant
    DownloadStatus.PAUSED -> MaterialTheme.colorScheme.onSurfaceVariant
    DownloadStatus.SUCCESSFUL -> MaterialTheme.colorScheme.tertiaryContainer
    DownloadStatus.FAILED -> MaterialTheme.colorScheme.error
}

/**
 * 格式化下载速度
 */
private fun formatSpeed(bytesPerSec: Long): String = when {
    bytesPerSec >= 1_048_576 -> String.format("%.1f MB", bytesPerSec / 1_048_576.0)
    bytesPerSec >= 1024 -> String.format("%.1f KB", bytesPerSec / 1024.0)
    else -> "$bytesPerSec B"
}
