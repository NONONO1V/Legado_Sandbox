@file:OptIn(ExperimentalMaterial3Api::class)

package io.legado.app.ui.widget.dialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api

import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.help.config.LocalConfig
import io.legado.app.help.storage.BackupInfoHelper
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.utils.setLayout
import kotlinx.coroutines.Dispatchers
import splitties.init.appCtx
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow

/**
 * 备份 / 恢复内容概览。
 *
 * 数据由 [BackupInfoHelper] 现算（要扫备份目录），放在 IO 上读；展示层是一个
 * [LazyColumn]，按「统计头 → 分类 → 文件」三段铺开，未选中的恢复项标出忽略。
 */
class BackupInfoDialog : BaseComposeDialogFragment() {

    enum class Mode {
        Backup,
        Restore,
    }

    private val mode: Mode
        get() = arguments?.getString(ARG_MODE)
            ?.let { runCatching { Mode.valueOf(it) }.getOrNull() }
            ?: Mode.Backup

    override fun onStart() {
        super.onStart()
        setLayout(0.9f, 0.85f)
    }

    @Composable
    override fun ComposeDialogContent() {
        val currentMode = mode
        val rows by produceState<List<BackupInfoRow>>(initialValue = emptyList(), currentMode) {
            value = withContext(Dispatchers.IO) { buildRows(currentMode) }
        }
        val lastTime = if (currentMode == Mode.Restore) {
            LocalConfig.lastRestore
        } else {
            LocalConfig.lastBackup
        }
        val subtitle = if (lastTime > 0) {
            val time = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                .format(Date(lastTime))
            if (currentMode == Mode.Restore) {
                stringResource(R.string.backup_last_restore, time)
            } else {
                stringResource(R.string.backup_last_backup, time)
            }
        } else {
            null
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background),
        ) {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(
                                if (currentMode == Mode.Restore) {
                                    R.string.view_restore_info
                                } else {
                                    R.string.view_backup_info
                                },
                            ),
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                        )
                        Text(text = subtitle.orEmpty(), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { dismissAllowingStateLoss() }) {
                        Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.close))
                    }
                },
            )
            if (rows.isEmpty()) {
                run {
                    val emptyModifier: Modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                    val emptyIcon: (@Composable () -> Unit)? = null
                    val emptyTitle: String? = stringResource(
                        if (currentMode == Mode.Restore) {
                            R.string.no_restore_data
                        } else {
                            R.string.no_backup_data
                        },
                    )
                    val emptyDescription: String? = null
                    val emptyTitleColor: Color? = null
                    val emptyActions: (@Composable () -> Unit)? = null
                    Column(
                        modifier = emptyModifier.padding(horizontal = AppSpacing.xxl, vertical = AppSpacing.xxl),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        if (emptyIcon != null) {
                            Box(modifier = Modifier.padding(bottom = AppSpacing.lg)) {
                                emptyIcon()
                            }
                        }
                        if (emptyTitle != null) {
                            Text(
                                text = emptyTitle,
                                style = MaterialTheme.typography.titleMedium.copy(textAlign = TextAlign.Center),
                                color = emptyTitleColor ?: MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        if (emptyTitle != null && emptyDescription != null) {
                            Spacer(modifier = Modifier.height(AppSpacing.sm))
                        }
                        if (emptyDescription != null) {
                            Text(
                                text = emptyDescription,
                                style = MaterialTheme.typography.bodyMedium.copy(textAlign = TextAlign.Center),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (emptyActions != null) {
                            Spacer(modifier = Modifier.height(AppSpacing.lg))
                            emptyActions()
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    items(rows, key = { it.key }) { row ->
                        BackupInfoRowItem(row)
                    }
                }
            }
        }
    }

    companion object {
        private const val ARG_MODE = "mode"

        fun newInstance(mode: Mode = Mode.Backup): BackupInfoDialog = BackupInfoDialog().apply {
            arguments = Bundle().apply {
                putString(ARG_MODE, mode.name)
            }
        }
    }
}

private sealed interface BackupInfoRow {
    val key: String

    data class Header(
        val title: String,
        val subtitle: String,
        val totalSize: String,
    ) : BackupInfoRow {
        override val key: String get() = "header"
    }

    data class Category(
        val name: String,
        val icon: String,
        val count: Int,
        val totalSize: String,
    ) : BackupInfoRow {
        override val key: String get() = "category:$name"
    }

    data class File(
        val fileName: String,
        val displayName: String,
        val size: String,
        val ignored: Boolean,
    ) : BackupInfoRow {
        override val key: String get() = "file:$fileName"
    }
}

@Composable
private fun BackupInfoRowItem(row: BackupInfoRow) {
    when (row) {
        is BackupInfoRow.Header -> ListItem(
            headlineContent = {
                Text(
                    text = row.title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            supportingContent = (row.subtitle)?.takeIf { it.isNotBlank() }?.let { sub ->
                {
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
            leadingContent = { Text(text = "📦", style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface)) },
            trailingContent = { Text(text = row.totalSize, style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier,
        )

        is BackupInfoRow.Category -> ListItem(
            headlineContent = {
                Text(
                    text = row.name,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            leadingContent = { Text(text = row.icon, style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface)) },
            trailingContent = {
                Text(
                    text = stringResource(
                        R.string.backup_info_category_summary,
                        row.count,
                        row.totalSize,
                    ),
                    style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                )
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier,
        )

        is BackupInfoRow.File -> ListItem(
            headlineContent = {
                Text(
                    text = row.displayName,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            supportingContent = (row.fileName)?.takeIf { it.isNotBlank() }?.let { sub ->
                {
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
            leadingContent = {
                Text(
                    text = if (row.ignored) "-" else "✓",
                    style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                )
            },
            trailingContent = {
                Text(
                    text = if (row.ignored) {
                        stringResource(R.string.backup_info_ignored, row.size)
                    } else {
                        row.size
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                )
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier,
        )
    }
}

private fun buildRows(mode: BackupInfoDialog.Mode): List<BackupInfoRow> {
    val overview = if (mode == BackupInfoDialog.Mode.Restore) {
        BackupInfoHelper.getRestoreOverview()
    } else {
        BackupInfoHelper.getBackupOverview()
    }
    if (overview.items.isEmpty()) return emptyList()

    val restoring = mode == BackupInfoDialog.Mode.Restore
    val selectedCount = overview.items.count { it.selected }
    val rows = mutableListOf<BackupInfoRow>()
    rows.add(
        BackupInfoRow.Header(
            title = if (restoring) {
                appCtx.getString(R.string.backup_info_stats_restore)
            } else {
                appCtx.getString(R.string.backup_info_stats_backup)
            },
            subtitle = if (restoring) {
                appCtx.getString(
                    R.string.backup_info_restore_count,
                    selectedCount,
                    overview.items.size,
                )
            } else {
                appCtx.getString(
                    R.string.backup_info_selected_count,
                    selectedCount,
                    overview.items.size,
                )
            },
            totalSize = BackupInfoHelper.formatSize(overview.selectedSize),
        ),
    )
    BackupInfoHelper.categorizeItems(overview.items, onlySelected = false).forEach { category ->
        rows.add(
            BackupInfoRow.Category(
                name = category.name,
                icon = category.icon,
                count = category.items.size,
                totalSize = BackupInfoHelper.formatSize(category.totalSize),
            ),
        )
        category.items.forEach { item ->
            rows.add(
                BackupInfoRow.File(
                    fileName = item.fileName,
                    displayName = item.displayName,
                    size = BackupInfoHelper.formatSize(item.size),
                    ignored = restoring && !item.selected,
                ),
            )
        }
    }
    return rows
}
