package io.legado.app.ui.config

import io.legado.app.ui.theme.appRadius
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.help.config.BubblePackageManager
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import io.legado.app.ui.widget.components.M3Input
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.Help
import androidx.compose.material3.ripple

/** 编辑表单里四个颜色槽的目标标识，回传给宿主去弹对应的取色器 */
enum class BubbleColorTarget(val dialogId: Int) {
    DAY_NORMAL(0x6811),
    DAY_EMPHASIS(0x6812),
    NIGHT_NORMAL(0x6813),
    NIGHT_EMPHASIS(0x6814),
}

/**
 * 页面状态。平台操作（导入/导出/分享/删除/弹选择器）一律由宿主 Activity 执行，
 * 这里只承载展示所需的数据与多选态。
 */
data class BubbleManageUiState(
    val entries: List<BubblePackageManager.Entry> = emptyList(),
    val activeDirName: String = BubblePackageManager.BUILTIN_DIR_NAME,
    val multiSelect: Boolean = false,
    val selectedDirNames: Set<String> = emptySet(),
    val forceSoftwareBubble: Boolean = false,
    // 编辑弹窗
    val editing: Boolean = false,
    val editIsNew: Boolean = false,
    val editConfig: BubblePackageManager.Config? = null,
    // 删除确认弹窗（Compose）
    val confirmDeleteEntry: BubblePackageManager.Entry? = null,
    val confirmDeleteSelected: Boolean = false,
)

/** Screen 向上抛的动作 */
sealed interface BubbleManageAction {
    data object Back : BubbleManageAction
    data object Help : BubbleManageAction
    data class SetForceSoftware(val enabled: Boolean) : BubbleManageAction
    data object Add : BubbleManageAction
    data class OpenEntryActions(val entry: BubblePackageManager.Entry) : BubbleManageAction
    data class Apply(val entry: BubblePackageManager.Entry) : BubbleManageAction
    data class Edit(val entry: BubblePackageManager.Entry) : BubbleManageAction
    data class Export(val entry: BubblePackageManager.Entry) : BubbleManageAction
    data class Share(val entry: BubblePackageManager.Entry) : BubbleManageAction
    data class RequestDelete(val entry: BubblePackageManager.Entry) : BubbleManageAction
    data class DeleteEntryConfirmed(val entry: BubblePackageManager.Entry) : BubbleManageAction
    data object DeleteSelectedConfirmed : BubbleManageAction
    data object CancelDelete : BubbleManageAction
    data class LongPress(val entry: BubblePackageManager.Entry) : BubbleManageAction
    data class ToggleSelect(val dirName: String) : BubbleManageAction
    data object SelectAllOrClear : BubbleManageAction
    data object ToTopSelected : BubbleManageAction
    data object ExportSelected : BubbleManageAction
    data object RequestDeleteSelected : BubbleManageAction
    data object ExitMultiSelect : BubbleManageAction

    // 编辑弹窗
    data class EditName(val name: String) : BubbleManageAction
    data class PickColor(val target: BubbleColorTarget) : BubbleManageAction
    data object OpenSizePicker : BubbleManageAction
    data object OpenSvgEditor : BubbleManageAction
    data object SaveEdit : BubbleManageAction
    data object CancelEdit : BubbleManageAction
}

/**
 * 段评气泡管理页（Compose）。
 *
 * UI 从零用 Compose 写，逻辑层复用 [BubblePackageManager] 与宿主里的平台选择器
 * （导入/导出/分享、取色器、数值选择、SVG 编辑器）。列表项展示气泡预览图与来源信息，
 * 支持长按进入多选（批量导出/置顶/删除），内置包只读、仅可应用。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BubbleManageScreen(
    state: BubbleManageUiState,
    onAction: (BubbleManageAction) -> Unit,
) {
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (state.multiSelect) {
                            stringResource(R.string.selected, state.selectedDirNames.size)
                        } else {
                            stringResource(R.string.bubble_manage)
                        },
                    )
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (state.multiSelect) {
                            onAction(BubbleManageAction.ExitMultiSelect)
                        } else {
                            onAction(BubbleManageAction.Back)
                        }
                    }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
                actions = {
                    if (state.multiSelect) {
                        IconButton(onClick = { onAction(BubbleManageAction.SelectAllOrClear) }) {
                            Icon(imageVector = Icons.Outlined.CheckBox, contentDescription = stringResource(R.string.select_all))
                        }
                        IconButton(onClick = { onAction(BubbleManageAction.ToTopSelected) }) {
                            Icon(imageVector = Icons.Outlined.ExpandLess, contentDescription = stringResource(R.string.to_top))
                        }
                        IconButton(onClick = { onAction(BubbleManageAction.ExportSelected) }) {
                            Icon(imageVector = Icons.Outlined.Download, contentDescription = stringResource(R.string.export_str))
                        }
                        IconButton(onClick = { onAction(BubbleManageAction.RequestDeleteSelected) }) {
                            Icon(imageVector = Icons.Outlined.Delete, contentDescription = stringResource(R.string.delete))
                        }
                    } else {
                        IconButton(onClick = { onAction(BubbleManageAction.Help) }) {
                            Icon(imageVector = Icons.Outlined.Help, contentDescription = stringResource(R.string.help))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                    navigationIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        },
        bottomBar = {
            Button(
                onClick = { onAction(BubbleManageAction.Add) },
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.sm),
            ) {
                Text(text = stringResource(R.string.add))
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(
                start = AppSpacing.md,
                end = AppSpacing.md,
                top = AppSpacing.sm,
                bottom = AppSpacing.lg,
            ),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            item {
                ForceSoftwareCard(
                    summary = stringResource(R.string.bubble_manage_summary),
                    checked = state.forceSoftwareBubble,
                    onCheckedChange = { onAction(BubbleManageAction.SetForceSoftware(it)) },
                )
            }
            items(state.entries, key = { it.dirName }) { entry ->
                BubbleItem(
                    entry = entry,
                    active = state.activeDirName == entry.dirName,
                    multiSelect = state.multiSelect,
                    selected = entry.dirName in state.selectedDirNames,
                    onApply = { onAction(BubbleManageAction.Apply(entry)) },
                    onEdit = { onAction(BubbleManageAction.Edit(entry)) },
                    onMore = { onAction(BubbleManageAction.OpenEntryActions(entry)) },
                    onLongPress = { onAction(BubbleManageAction.LongPress(entry)) },
                    onToggleSelect = { onAction(BubbleManageAction.ToggleSelect(entry.dirName)) },
                )
            }
        }
    }

    val config = state.editConfig
    if (state.editing && config != null) {
        BubbleEditDialog(
            isNew = state.editIsNew,
            config = config,
            onNameChange = { onAction(BubbleManageAction.EditName(it)) },
            onPickColor = { onAction(BubbleManageAction.PickColor(it)) },
            onSizeScale = { onAction(BubbleManageAction.OpenSizePicker) },
            onSvgEdit = { onAction(BubbleManageAction.OpenSvgEditor) },
            onSave = { onAction(BubbleManageAction.SaveEdit) },
            onCancel = { onAction(BubbleManageAction.CancelEdit) },
        )
    }

    val deleteEntry = state.confirmDeleteEntry
    if (deleteEntry != null) {
        AlertDialog(
            onDismissRequest = { onAction(BubbleManageAction.CancelDelete) },
            title = { Text(text = stringResource(R.string.delete)) },
            text = { Text(text = stringResource(R.string.sure_del)) },
            confirmButton = {
                TextButton(
                    onClick = { onAction(BubbleManageAction.DeleteEntryConfirmed(deleteEntry)) },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Text(text = stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { onAction(BubbleManageAction.CancelDelete) }) {
                    Text(text = stringResource(R.string.cancel))
                }
            },
        )
    }
    if (state.confirmDeleteSelected) {
        AlertDialog(
            onDismissRequest = { onAction(BubbleManageAction.CancelDelete) },
            title = { Text(text = stringResource(R.string.delete)) },
            text = { Text(text = stringResource(R.string.sure_del)) },
            confirmButton = {
                TextButton(
                    onClick = { onAction(BubbleManageAction.DeleteSelectedConfirmed) },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Text(text = stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { onAction(BubbleManageAction.CancelDelete) }) {
                    Text(text = stringResource(R.string.cancel))
                }
            },
        )
    }
}

/** 顶部「强制软件气泡」卡片：一行摘要 + 一个开关 */
@Composable
private fun ForceSoftwareCard(
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.lg),
        ) {
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
            Spacer(modifier = Modifier.height(AppSpacing.sm))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.bubble_force_software),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.xxs))
                    Text(
                        text = stringResource(R.string.bubble_force_software_summary),
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                }
                Spacer(modifier = Modifier.width(AppSpacing.sm))
                Switch(checked = checked, onCheckedChange = onCheckedChange)
            }
        }
    }
}

/** 列表项：预览图 + 名称/来源 + 操作按钮；多选态换成勾选框 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BubbleItem(
    entry: BubblePackageManager.Entry,
    active: Boolean,
    multiSelect: Boolean,
    selected: Boolean,
    onApply: () -> Unit,
    onEdit: () -> Unit,
    onMore: () -> Unit,
    onLongPress: () -> Unit,
    onToggleSelect: () -> Unit,
) {
    val isBuiltin = entry.source == BubblePackageManager.Source.BUILTIN
    val preview = rememberBubblePreview(entry.config)
    // 原生 M3 Card：选中态用 primary 描边，普通态无描边靠 surfaceContainerLow 分层。
    // combinedClickable 承载整卡点击/长按（多选切换 / 进动作菜单 / 长按多选）。
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(appRadius()))
            .combinedClickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = { if (multiSelect) onToggleSelect() else onMore() },
                onLongClick = { if (!isBuiltin) onLongPress() },
            ),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.lg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 预览框：辅助背景托底，SVG 渲染出的气泡图居中
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(appRadius()))
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                val image = preview
                if (image != null) {
                    Image(bitmap = image, contentDescription = null, contentScale = ContentScale.Fit)
                }
            }
            Spacer(modifier = Modifier.width(AppSpacing.sm))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.config.name,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(AppSpacing.xxs))
                Text(
                    text = rememberItemInfo(entry, active),
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!multiSelect) {
                    Spacer(modifier = Modifier.height(AppSpacing.xs))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (active) {
                            FilledTonalButton(onClick = onApply) {
                                Text(text = stringResource(R.string.applied))
                            }
                        } else {
                            OutlinedButton(onClick = onApply) {
                                Text(text = stringResource(R.string.apply))
                            }
                        }
                        Spacer(modifier = Modifier.width(AppSpacing.xs))
                        if (!isBuiltin) {
                            TextButton(onClick = onEdit, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.edit)) }
                            Spacer(modifier = Modifier.width(AppSpacing.xs))
                        }
                        TextButton(onClick = onMore, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.more)) }
                    }
                }
            }
            if (multiSelect) {
                Spacer(modifier = Modifier.width(AppSpacing.xs))
                Checkbox(checked = selected, onCheckedChange = { onToggleSelect() })
            }
        }
    }
}

/** 编辑表单弹窗：名称 / 缩放 / 四个颜色 / SVG 模板 */
@Composable
private fun BubbleEditDialog(
    isNew: Boolean,
    config: BubblePackageManager.Config,
    onNameChange: (String) -> Unit,
    onPickColor: (BubbleColorTarget) -> Unit,
    onSizeScale: () -> Unit,
    onSvgEdit: () -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(text = stringResource(if (isNew) R.string.add else R.string.edit)) },
        confirmButton = {
            TextButton(onClick = onSave) { Text(text = stringResource(R.string.confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text(text = stringResource(R.string.cancel)) }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                M3Input(
                    value = config.name,
                    onValueChange = onNameChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.bubble_name)) },
                )
                Spacer(modifier = Modifier.height(AppSpacing.sm))
                BubbleEditItem(
                    title = stringResource(R.string.bubble_size_scale),
                    subtitle = "%.1f".format(Locale.ROOT, config.sizeScale),
                    onClick = onSizeScale,
                )
                HorizontalDivider()
                BubbleEditItem(
                    title = stringResource(R.string.bubble_day_normal),
                    trailing = { ColorValue(hex = colorOrDefault(config.dayNormalColor, false)) },
                    onClick = { onPickColor(BubbleColorTarget.DAY_NORMAL) },
                )
                HorizontalDivider()
                BubbleEditItem(
                    title = stringResource(R.string.bubble_day_emphasis),
                    trailing = { ColorValue(hex = colorOrDefault(config.dayEmphasisColor, true)) },
                    onClick = { onPickColor(BubbleColorTarget.DAY_EMPHASIS) },
                )
                HorizontalDivider()
                BubbleEditItem(
                    title = stringResource(R.string.bubble_night_normal),
                    trailing = { ColorValue(hex = colorOrDefault(config.nightNormalColor, false)) },
                    onClick = { onPickColor(BubbleColorTarget.NIGHT_NORMAL) },
                )
                HorizontalDivider()
                BubbleEditItem(
                    title = stringResource(R.string.bubble_night_emphasis),
                    trailing = { ColorValue(hex = colorOrDefault(config.nightEmphasisColor, true)) },
                    onClick = { onPickColor(BubbleColorTarget.NIGHT_EMPHASIS) },
                )
                HorizontalDivider()
                BubbleEditItem(
                    title = stringResource(R.string.bubble_svg_edit_title),
                    subtitle = stringResource(R.string.bubble_svg_edit_hint),
                    trailing = {
                        Icon(imageVector = Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(AppIcons.sm), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    },
                    onClick = onSvgEdit,
                )
            }
        },
    )
}

/** 编辑弹窗表单行：原生 M3 [ListItem]，整行可点 */
@Composable
private fun BubbleEditItem(
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    ListItem(
        headlineContent = {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = subtitle?.takeIf { it.isNotBlank() }?.let {
            {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        trailingContent = trailing,
        colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
        modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(interactionSource = null, indication = ripple(color = MaterialTheme.colorScheme.onSurface), onClick = onClick),
    )
}

/** 颜色行的行尾槽：色点 + hex 值 */
@Composable
private fun ColorValue(hex: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(hexToColor(hex))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(9.dp)),
        )
        Spacer(modifier = Modifier.width(AppSpacing.xs))
        Text(
            text = hex.uppercase(Locale.ROOT),
            style = MaterialTheme.typography.bodySmall.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
        )
    }
}

/** 列表项副标题：`已应用 · 来源 · 时间` */
@Composable
private fun rememberItemInfo(entry: BubblePackageManager.Entry, active: Boolean): String {
    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }
    val builtin = stringResource(R.string.bubble_source_builtin)
    val local = stringResource(R.string.bubble_source_local)
    val applied = stringResource(R.string.applied)
    val source = when (entry.source) {
        BubblePackageManager.Source.BUILTIN -> builtin
        BubblePackageManager.Source.LOCAL -> local
    }
    // 内置包没有更新时间：旧代码把「时间」也兜底成 builtin（"内置"），
    // 副标题就成了「已应用 · 内置 · 内置」。无时间时只显示来源，不再重复追加。
    val time = if (entry.config.updatedAt > 0L) {
        dateFormat.format(Date(entry.config.updatedAt))
    } else {
        null
    }
    return buildString {
        if (active) append("$applied · ")
        append(source)
        if (time != null) {
            append(" · ")
            append(time)
        }
    }
}

/** 异步把气泡配置渲染成预览图（强调色 + 数字 12），复用 SvgUtils */
@Composable
private fun rememberBubblePreview(config: BubblePackageManager.Config): ImageBitmap? {
    val key = listOf(config.svgTemplate.hashCode(), config.dayEmphasisColor, config.updatedAt)
    val bitmap by produceState<ImageBitmap?>(initialValue = null, key) {
        value = withContext(Dispatchers.IO) {
            renderBubblePreview(config)?.asImageBitmap()
        }
    }
    return bitmap
}

private fun renderBubblePreview(config: BubblePackageManager.Config): android.graphics.Bitmap? {
    val color = colorOrDefault(config.dayEmphasisColor, true)
    val svg = config.svgTemplate
        .replace("\${color}", color)
        .replace("\${num}", "12")
    return io.legado.app.utils.SvgUtils.createBitmap(ByteArrayInputStream(svg.toByteArray()), 128, 128)
}

/** hex → Compose Color，非法值退透明 */
private fun hexToColor(hex: String): Color = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color.Transparent)

/** 颜色取值与旧版一致：空/非法回落到默认常规/强调色 */
private fun colorOrDefault(value: String?, emphasis: Boolean): String {
    val fallback = if (emphasis) {
        BubblePackageManager.DEFAULT_EMPHASIS_COLOR
    } else {
        BubblePackageManager.DEFAULT_NORMAL_COLOR
    }
    val normalized = value?.trim()
        ?.takeIf { it.isNotBlank() }
        ?.let { if (it.startsWith("#")) it else "#$it" }
        ?: fallback
    return runCatching {
        android.graphics.Color.parseColor(normalized)
        normalized
    }.getOrDefault(fallback)
}
