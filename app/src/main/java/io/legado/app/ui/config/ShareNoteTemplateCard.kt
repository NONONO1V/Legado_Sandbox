package io.legado.app.ui.config

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.help.config.ShareNoteTemplateManager
import io.legado.app.ui.book.read.ShareNoteTemplatePreview
import io.legado.app.ui.theme.AppSpacing
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults

private val noteTemplateDateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())

/** 模板更多操作项 */
data class ShareNoteMenuAction(
    val label: String,
    val danger: Boolean = false,
    val onClick: () -> Unit,
)

/**
 * 摘录分享模板卡片。
 *
 * 展示模板头部预览图、名称、画布/尺寸/来源/更新时间，
 * 操作区为 应用 / 编辑（仅本地） / 更多（下拉菜单）。
 */
@Composable
internal fun ShareNoteTemplateItemCard(
    entry: ShareNoteTemplateManager.Entry,
    isActive: Boolean,
    previewFile: File?,
    onApply: () -> Unit,
    onEdit: () -> Unit,
    moreActions: List<ShareNoteMenuAction>,
) {
    val canEdit = entry.source == ShareNoteTemplateManager.Source.LOCAL
    var moreMenuExpanded by remember { mutableStateOf(false) }
    // 卡片内边距统一 16dp：只保留外层 Column 的 AppSpacing.lg，去掉内层额外 padding，
    // 与「气泡管理」「主题设置」的内容缩进对齐
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(AppSpacing.lg)) {

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ShareNoteTemplatePreview(
                                modifier = Modifier
                                    .width(60.dp)
                                    .height(84.dp),
                                previewFile = previewFile,
                            )
                            Spacer(modifier = Modifier.width(AppSpacing.md))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = entry.meta.name,
                                        style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface).copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (isActive) {
                                        Spacer(modifier = Modifier.width(AppSpacing.sm))
                                        Text(
                                            text = stringResource(R.string.share_note_applied),
                                            style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant).copy(
                                                color = MaterialTheme.colorScheme.primary,
                                            ),
                                            maxLines = 1,
                                        )
                                    }
                                }
                                Text(
                                    text = buildInfoText(
                                        entry = entry,
                                        builtinLabel = stringResource(R.string.share_note_source_builtin),
                                        localLabel = stringResource(R.string.share_note_source_local),
                                    ),
                                    style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = AppSpacing.xs),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(
                                onClick = onApply,
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            ) {
                                Text(
                                    text = if (isActive) {
                                        stringResource(R.string.share_note_applied)
                                    } else {
                                        stringResource(R.string.apply)
                                    },
                                )
                            }
                            TextButton(
                                onClick = onEdit,
                                enabled = canEdit,
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                                ),
                            ) {
                                Text(text = stringResource(R.string.edit))
                            }
                            Box {
                                TextButton(
                                    onClick = { moreMenuExpanded = true },
                                    colors = ButtonDefaults.textButtonColors(
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                ) {
                                    Text(text = stringResource(R.string.more))
                                }
                                DropdownMenu(expanded = moreMenuExpanded, onDismissRequest = { moreMenuExpanded = false }) {
                                    moreActions.forEach { action ->
                                        DropdownMenuItem(
                                            text = { Text(action.label) },
                                            colors = if (action.danger) {
                                                MenuDefaults.itemColors(
                                                    textColor = MaterialTheme.colorScheme.error,
                                                    leadingIconColor = MaterialTheme.colorScheme.error,
                                                    trailingIconColor = MaterialTheme.colorScheme.error,
                                                )
                                            } else {
                                                MenuDefaults.itemColors()
                                            },
                                            onClick = { action.onClick() },
                                        )
                                    }
                                }
                            }
                        }
                    }

        }
    }
}

/**
 * 分享样式快捷卡片。
 *
 * 快速切换摘录分享图片的配色和字体，预览与分享图片同步更新。
 */
@Composable
internal fun ShareNoteStyleQuickCard(
    shareStyle: ShareNoteTemplateManager.ShareStyle,
    onStyleChange: (ShareNoteTemplateManager.ShareStyle) -> Unit,
) {
    // 同上：卡片内边距统一 16dp，内层不再叠加 padding
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(AppSpacing.lg)) {

                    Column {
                        Text(
                            text = stringResource(R.string.share_note_style),
                            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface).copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(R.string.share_note_style_summary),
                            style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant).copy(lineHeight = 17.sp),
                            modifier = Modifier.padding(top = AppSpacing.xs),
                        )
                        Spacer(modifier = Modifier.size(10.dp))
                        Text(
                            text = stringResource(R.string.share_note_palette),
                            style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant).copy(fontWeight = FontWeight.Medium),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        // 数量多的分类走横向滚动标签片行（同调试日志分类标签），不自己搓胶囊
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                        ) {
                            ShareNoteTemplateManager.stylePalettes.forEach { stylePalette ->
                                FilterChip(
                                    selected = stylePalette.id == shareStyle.paletteId,
                                    onClick = { onStyleChange(shareStyle.copy(paletteId = stylePalette.id)) },
                                    border = null,
                                    label = { Text(text = stylePalette.name, style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                                )
                            }
                        }
                        Spacer(modifier = Modifier.size(AppSpacing.sm))
                        Text(
                            text = stringResource(R.string.share_note_font),
                            style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant).copy(fontWeight = FontWeight.Medium),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                        ) {
                            ShareNoteTemplateManager.fontFamilies.forEach { font ->
                                FilterChip(
                                    selected = font == shareStyle.fontFamily,
                                    onClick = { onStyleChange(shareStyle.copy(fontFamily = font)) },
                                    border = null,
                                    label = { Text(text = ShareNoteTemplateManager.fontLabel(font), style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                                )
                            }
                        }
                    }

        }
    }
}

private fun buildInfoText(
    entry: ShareNoteTemplateManager.Entry,
    builtinLabel: String,
    localLabel: String,
): String {
    val source = when (entry.source) {
        ShareNoteTemplateManager.Source.BUILTIN -> builtinLabel
        ShareNoteTemplateManager.Source.LOCAL -> localLabel
    }
    val time = entry.meta.updatedAt.takeIf { it > 0L }?.let {
        noteTemplateDateFormat.format(Date(it))
    }
    return listOfNotNull(
        entry.meta.canvasLabel(),
        entry.meta.sizeLabel(),
        source,
        time,
    ).joinToString(" · ")
}
