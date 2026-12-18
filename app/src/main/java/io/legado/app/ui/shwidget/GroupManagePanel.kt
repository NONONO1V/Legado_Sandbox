package io.legado.app.ui.shwidget
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size

import androidx.compose.material3.MaterialTheme

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.legado.app.R
import io.legado.app.ui.widget.components.M3Input
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import androidx.compose.material3.Switch
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Surface

/**
 * 分组管理面板的一行。
 *
 * 必须是普通 data class（所有字段参与 equals）：数据库 flow 重发列表时，
 * Compose 才能看出开关等字段变了并重组。
 *
 * @param key 稳定且唯一的键，同时作为拖拽排序后回传给宿主的名字依据
 * @param label 显示名（书籍分组带「(全部)」这类后缀，由宿主拼好）
 * @param visible 显示开关状态；只有 [GroupManagePanel.onVisibleChange] 非 null 时才渲染开关
 */
data class GroupManageRow(
    val key: String,
    val label: String,
    val visible: Boolean = false,
)

/**
 * 通用「分组管理」弹窗内容：标题行（含添加）+ 可拖拽/普通列表 + 底部关闭。
 *
 * 这里是**纯 UI 组装**，不碰 DAO / ViewModel：四个业务弹窗（书籍分组、书源分组、
 * 替换规则分组、RSS 源分组）各自把数据映射成 [GroupManageRow]，再把增删改回调接回
 * 自己的 ViewModel。旧版四份 `BaseDialogFragment + RecyclerView + ItemTouchHelper`
 * 复制粘贴的差别只有「能不能拖」「有没有显示开关」「有没有删除」，全用参数收口。
 *
 * 面板本身不套 `Dialog`：宿主是 [io.legado.app.base.BaseComposeDialogFragment]，
 * Fragment 窗口已经是弹窗，再开一层会叠遮罩。添加/改名也走 [editor] 内联输入槽
 * （见 [GroupNameEditor]），同样不另开窗口。
 *
 * @param draggable 是否显示拖拽手柄并允许长按排序；为 true 必须同时给 [onReorder]
 * @param onDelete null 时整列都不显示删除按钮（书籍分组是内置分组，不能删）
 * @param onVisibleChange null 时不显示显示开关
 * @param editor 标题下方的内联输入槽，由宿主按「当前在新增还是改名」决定是否给
 */
@Composable
fun GroupManagePanel(
    title: String,
    rows: List<GroupManageRow>,
    onAdd: () -> Unit,
    onEdit: (GroupManageRow) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onDelete: ((GroupManageRow) -> Unit)? = null,
    onVisibleChange: ((GroupManageRow, Boolean) -> Unit)? = null,
    draggable: Boolean = false,
    onReorder: ((List<GroupManageRow>) -> Unit)? = null,
    editor: (@Composable () -> Unit)? = null,
) {
        Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.small,
        border = if (1.dp > 0.dp) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
    ) {
        Column(modifier = Modifier.padding(PaddingValues(AppSpacing.lg))) {

                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleLarge.copy(color = MaterialTheme.colorScheme.primary),
                                maxLines = 2,
                            )
                        }
                                        IconButton(onClick = onAdd) {
                                            Icon(imageVector = Icons.Outlined.Add, contentDescription = stringResource(R.string.add), tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(AppIcons.md))
                                        }

                    }
                    Spacer(modifier = Modifier.height(AppSpacing.md))
                    if (editor != null) {
                        editor()
                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        if (rows.isEmpty()) {
                            run {
                                val emptyModifier: Modifier = Modifier.fillMaxSize()
                                val emptyIcon: (@Composable () -> Unit)? = null
                                val emptyTitle: String? = stringResource(R.string.empty)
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
                        } else if (draggable && onReorder != null) {
                            ReorderableGroupList(
                                rows = rows,
                                onEdit = onEdit,
                                onDelete = onDelete,
                                onVisibleChange = onVisibleChange,
                                onReorder = onReorder,
                            )
                        } else {
                            GroupList(
                                rows = rows,
                                onEdit = onEdit,
                                onDelete = onDelete,
                                onVisibleChange = onVisibleChange,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(AppSpacing.md))
                    // 按钮行走弹窗统一口径；这里没有「取消/确定」语义（改动即时写库），只留一个关闭
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                                    Button(onClick = onClose) {
                            Text(text = stringResource(R.string.close))
                        }
                    }

        }
    }
}

/**
 * 新增/改名共用的内联输入行。
 *
 * 旧版是在 `alert { customView = DialogEditTextBinding }` 里输入；这里改成本窗口内
 * 的一行，避免 Fragment 弹窗里再叠一层 Dialog。空白名不提交（旧版新增会校验
 * `isNotBlank()`，改名没有校验，这里统一收敛为不提交）。
 */
@Composable
fun GroupNameEditor(
    initialValue: String,
    onSubmit: (String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var value by remember(initialValue) { mutableStateOf(initialValue) }
    val canSubmit = value.isNotBlank()
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        M3Input(
            value = value,
            onValueChange = { value = it },
            placeholder = stringResource(R.string.group_name),
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(AppSpacing.sm))
        // 与弹窗按钮行同口径：取消 Ghost 在左 → sm → 确认 Primary 在右
        TextButton(
            onClick = onCancel,
        ) {
            Text(text = stringResource(R.string.cancel))
        }
        Spacer(modifier = Modifier.width(AppSpacing.sm))
        Button(
            onClick = { onSubmit(value.trim()) },
            enabled = canSubmit,
        ) {
            Text(text = stringResource(R.string.confirm))
        }
    }
}

/** 不可拖拽的普通列表 */
@Composable
private fun GroupList(
    rows: List<GroupManageRow>,
    onEdit: (GroupManageRow) -> Unit,
    onDelete: ((GroupManageRow) -> Unit)?,
    onVisibleChange: ((GroupManageRow, Boolean) -> Unit)?,
) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(rows, key = { it.key }) { row ->
            GroupRow(
                row = row,
                showDragHandle = false,
                onEdit = { onEdit(row) },
                onDelete = onDelete?.let { delete -> { delete(row) } },
                onVisibleChange = onVisibleChange?.let { change ->
                    { checked: Boolean -> change(row, checked) }
                },
            )
        }
    }
}

/**
 * 可长按拖拽的列表。
 *
 * 口径与 `TxtTocRuleDialog` / `BottomNavItemsDialog` 一致：拖拽时只改本地顺序副本，
 * 松手后顺序确实变了才整体回传 [onReorder] 由宿主写库，不在拖拽过程中逐帧落盘。
 */
@Composable
private fun ReorderableGroupList(
    rows: List<GroupManageRow>,
    onEdit: (GroupManageRow) -> Unit,
    onDelete: ((GroupManageRow) -> Unit)?,
    onVisibleChange: ((GroupManageRow, Boolean) -> Unit)?,
    onReorder: (List<GroupManageRow>) -> Unit,
) {
    var localRows by remember(rows) { mutableStateOf(rows) }
    val lazyListState = rememberLazyListState()
    val reorderableState = rememberReorderableLazyListState(lazyListState) { from, to ->
        localRows = localRows.toMutableList().apply {
            if (isEmpty()) return@apply
            val fromIndex = from.index.coerceIn(0, lastIndex)
            val toIndex = to.index.coerceIn(0, lastIndex)
            if (fromIndex in indices && toIndex in indices) {
                add(toIndex, removeAt(fromIndex))
            }
        }
    }
    LaunchedEffect(reorderableState.isAnyItemDragging) {
        if (!reorderableState.isAnyItemDragging &&
            localRows.map { it.key } != rows.map { it.key }
        ) {
            onReorder(localRows)
        }
    }

    LazyColumn(
        state = lazyListState,
        modifier = Modifier.fillMaxSize(),
    ) {
        items(localRows, key = { it.key }) { row ->
            ReorderableItem(reorderableState, key = row.key) { isDragging ->
                GroupRow(
                    row = row,
                    showDragHandle = true,
                    dragModifier = Modifier
                        .zIndex(if (isDragging) 1f else 0f)
                        .longPressDraggableHandle(),
                    onEdit = { onEdit(row) },
                    onDelete = onDelete?.let { delete -> { delete(row) } },
                    onVisibleChange = onVisibleChange?.let { change ->
                        { checked: Boolean -> change(row, checked) }
                    },
                )
            }
        }
    }
}

/** 一行分组：拖拽手柄 + 名称 + 显示开关 + 编辑 + 删除 */
@Composable
private fun GroupRow(
    row: GroupManageRow,
    showDragHandle: Boolean,
    onEdit: () -> Unit,
    onDelete: (() -> Unit)?,
    onVisibleChange: ((Boolean) -> Unit)?,
    dragModifier: Modifier = Modifier,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 0.dp, vertical = AppSpacing.xs)
        .clip(MaterialTheme.shapes.small)
        .background(MaterialTheme.colorScheme.surfaceContainerLow)
        .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showDragHandle) {
            Icon(imageVector = Icons.Outlined.DragIndicator, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = dragModifier.size(AppIcons.sm))
            Spacer(modifier = Modifier.width(AppSpacing.sm))
        }
        Text(
            text = row.label,
            style = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onBackground,
                fontFamily = LocalAppFonts.current.body,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (onVisibleChange != null) {
            Spacer(modifier = Modifier.width(AppSpacing.sm))
            Switch(checked = row.visible, onCheckedChange = onVisibleChange)
        }
        IconButton(onClick = onEdit) {
            Icon(imageVector = Icons.Outlined.Edit, contentDescription = stringResource(R.string.edit), tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(AppIcons.md))
        }
        if (onDelete != null) {
            IconButton(onClick = onDelete) {
                Icon(imageVector = Icons.Outlined.Delete, contentDescription = stringResource(R.string.delete), tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(AppIcons.md))
            }
        }
    }
}
