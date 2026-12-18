@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.autoTask
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.material3.Scaffold
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import io.legado.app.ui.theme.appRadius
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.zIndex
import io.legado.app.R
import io.legado.app.model.AutoTaskRule
import androidx.compose.material3.ripple
import io.legado.app.ui.shwidget.SelectActionBar
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.widget.components.AppSearchBar
import io.legado.app.ui.widget.components.dragSelect
import io.legado.app.ui.widget.components.navigationBarBottomInset
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Switch
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults

/**
 * 定时任务列表页 UI。
 *
 * 全部 Compose：顶栏菜单、常驻搜索、拖拽排序、滑动框选、多选底栏都在这里。
 * 数据来源与必须 Activity 出面的事（导入导出到文件、各种对话框）由 [AutoTaskActivity]
 * 通过回调传入，本文件不碰 Activity / Context。
 *
 * 列表直接以实体 [AutoTaskRule] 作元素；改名等操作一律 `copy` 出新实例再交给 ViewModel
 * 写库，避免 Room 重发的新列表逐元素 equals 相等导致不重组。
 */
@Composable
fun AutoTaskScreen(
    tasks: List<AutoTaskRule>,
    query: String,
    onQueryChange: (String) -> Unit,
    selectedIds: Set<String>,
    onSelectionChange: (Set<String>) -> Unit,
    serviceEnabled: Boolean,
    onToggleService: () -> Unit,
    onAdd: () -> Unit,
    onImportLocal: () -> Unit,
    onImportOnline: () -> Unit,
    onShowLog: () -> Unit,
    onEdit: (AutoTaskRule) -> Unit,
    onDelete: (AutoTaskRule) -> Unit,
    onToggleEnable: (AutoTaskRule, Boolean) -> Unit,
    onShowTaskLog: (AutoTaskRule) -> Unit,
    onReorder: (List<AutoTaskRule>) -> Unit,
    onDeleteSelection: () -> Unit,
    onEnableSelection: () -> Unit,
    onDisableSelection: () -> Unit,
    onExportSelection: () -> Unit,
    onBatchCron: () -> Unit,
    onBack: () -> Unit,
) {

    var menuExpanded by remember { mutableStateOf(false) }
    var dragSelecting by remember { mutableStateOf(false) }
    val lazyListState = rememberLazyListState()
    val reorderableState = rememberReorderableLazyListState(lazyListState) { from, to ->
        if (from.index in tasks.indices && to.index in tasks.indices) {
            val mutated = tasks.toMutableList()
            val item = mutated.removeAt(from.index)
            mutated.add(to.index, item)
            onReorder(mutated)
        }
    }
    val reordering = reorderableState.isAnyItemDragging

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column(modifier = Modifier.background(MaterialTheme.colorScheme.background)) {
                TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        ),
                        title = { Text(text = stringResource(R.string.auto_task_manage), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                        navigationIcon = {
                                        IconButton(onClick = onBack) {
                                            Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                                        }
                                    },
                        actions = {
                                        IconButton(onClick = onAdd) {
                                            Icon(imageVector = Icons.Outlined.Add, contentDescription = stringResource(R.string.auto_task_add))
                                        }
                                        Box {
                                            IconButton(onClick = { menuExpanded = true }) {
                                                Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more_menu))
                                            }
                                            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                                DropdownMenuItem(text = { Text(stringResource(R.string.auto_task_service)) }, leadingIcon = { Checkbox(checked = serviceEnabled, onCheckedChange = null) }, onClick = {
                                                        menuExpanded = false
                                                        onToggleService()
                                                    })
                                                HorizontalDivider()
                                                DropdownMenuItem(onClick = { menuExpanded = false; onImportLocal() }, text = { Text(text = stringResource(R.string.import_local)) })
                                                DropdownMenuItem(onClick = { menuExpanded = false; onImportOnline() }, text = { Text(text = stringResource(R.string.import_on_line)) })
                                                DropdownMenuItem(onClick = { menuExpanded = false; onShowLog() }, text = { Text(text = stringResource(R.string.log)) })
                                            }
                                        }
                                    },
                    )
                AppSearchBar(
                    query = query,
                    onQueryChange = onQueryChange,
                    hint = stringResource(R.string.search),
                )
            }
        },
        bottomBar = {
            AnimatedVisibility(visible = selectedIds.isNotEmpty()) {
                SelectActionBar(
                    selectedCount = selectedIds.size,
                    totalCount = tasks.size,
                    onSelectAll = { selectAll ->
                        onSelectionChange(if (selectAll) tasks.map { it.id }.toSet() else emptySet())
                    },
                    onRevertSelection = {
                        onSelectionChange(tasks.map { it.id }.toSet() - selectedIds)
                    },
                    mainActionText = stringResource(R.string.delete),
                    onMainAction = onDeleteSelection,
                    destructiveMainAction = true,
                    menu = {
                        DropdownMenuItem(onClick = onBatchCron, text = { Text(text = stringResource(R.string.auto_task_batch_cron)) })
                        DropdownMenuItem(onClick = onEnableSelection, text = { Text(text = stringResource(R.string.enable_selection)) })
                        DropdownMenuItem(onClick = onDisableSelection, text = { Text(text = stringResource(R.string.disable_selection)) })
                        DropdownMenuItem(onClick = onExportSelection, text = { Text(text = stringResource(R.string.export_selection)) })
                    },
                )
            }
        },
    ) { paddingValues ->
        if (tasks.isEmpty()) {
            run {
                val emptyModifier: Modifier = Modifier.fillMaxSize().padding(paddingValues)
                val emptyIcon: (@Composable () -> Unit)? = null
                val emptyTitle: String? = stringResource(R.string.auto_task_no_task)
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
                state = lazyListState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .dragSelect(
                        state = lazyListState,
                        itemCount = { tasks.size },
                        isSelected = { index ->
                            val id = tasks.getOrNull(index)?.id
                            id != null && id in selectedIds
                        },
                        onSelectChange = { index, select ->
                            val task = tasks.getOrNull(index) ?: return@dragSelect
                            onSelectionChange(
                                if (select) selectedIds + task.id else selectedIds - task.id
                            )
                        },
                        slideAreaStartDp = 16f,
                        slideAreaEndDp = 50f,
                        enabled = { !reordering },
                        onDragStateChange = { dragSelecting = it },
                    ),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    bottom = navigationBarBottomInset,
                ),
            ) {
                items(tasks, key = { it.id }) { task ->
                    ReorderableItem(reorderableState, key = task.id) { isDragging ->
                        AutoTaskItem(
                            task = task,
                            selected = task.id in selectedIds,
                            selectEnabled = !dragSelecting,
                            onSelectToggle = {
                                onSelectionChange(
                                    if (task.id in selectedIds) selectedIds - task.id
                                    else selectedIds + task.id
                                )
                            },
                            onEnabledChange = { onToggleEnable(task, it) },
                            onEdit = { onEdit(task) },
                            onShowLog = { onShowTaskLog(task) },
                            onDelete = { onDelete(task) },
                            dragModifier = Modifier
                                .zIndex(if (isDragging) 1f else 0f)
                                .longPressDraggableHandle(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AutoTaskItem(
    task: AutoTaskRule,
    selected: Boolean,
    selectEnabled: Boolean,
    onSelectToggle: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onShowLog: () -> Unit,
    onDelete: () -> Unit,
    dragModifier: Modifier,
) {

    val fonts = LocalAppFonts.current
    var itemMenuExpanded by remember { mutableStateOf(false) }
    Row(
        // 外边距由列表卡片自己给（左右 16dp、上下 4dp）；这里再补一层会把卡片
        // 内缩翻倍——左右变成 32dp、条目间距变成 16dp，与书源/RSS/字典各列表页不一致
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs)
        .clip(MaterialTheme.shapes.small)
        .background(MaterialTheme.colorScheme.surfaceContainerLow)
        .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = Icons.Outlined.DragIndicator, contentDescription = null, modifier = dragModifier.size(AppIcons.sm), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.width(AppSpacing.sm))
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(appRadius()))
                .clickable(
                    interactionSource = null,
                    indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                    enabled = selectEnabled,
                    onClick = onSelectToggle,
                )
                .padding(vertical = AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(imageVector = if (selected) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank, contentDescription = null, tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.width(AppSpacing.sm))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.name.ifBlank { task.id },
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontFamily = fonts.body,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = task.cron.orEmpty(),
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = fonts.mono,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Switch(checked = task.enable, onCheckedChange = onEnabledChange)
        Spacer(modifier = Modifier.width(AppSpacing.xs))
        IconButton(onClick = onShowLog) {
            Icon(imageVector = Icons.Outlined.Article, contentDescription = stringResource(R.string.log))
        }
        IconButton(onClick = onEdit) {
            Icon(imageVector = Icons.Outlined.Edit, contentDescription = stringResource(R.string.edit))
        }
        Box {
            IconButton(onClick = { itemMenuExpanded = true }) {
                Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more_menu))
            }
            DropdownMenu(expanded = itemMenuExpanded, onDismissRequest = { itemMenuExpanded = false }) {
                DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, leadingIcon = { Icon(imageVector = Icons.Outlined.Delete, contentDescription = null) }, onClick = {
                        itemMenuExpanded = false
                        onDelete()
                    })
            }
        }
    }
}
