@file:OptIn(ExperimentalMaterial3Api::class)

package io.legado.app.ui.autoTask

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.zIndex
import io.legado.app.R
import io.legado.app.model.AutoTaskRule
import io.legado.app.ui.shwidget.SelectActionBar
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.widget.components.AppSearchBar
import io.legado.app.ui.widget.components.dragSelect
import io.legado.app.ui.widget.components.navigationBarBottomInset
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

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
            Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                Column {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            titleContentColor = MaterialTheme.colorScheme.onSurface,
                            navigationIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                        title = {
                            Text(
                                text = stringResource(R.string.auto_task_manage),
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                            )
                        },
                        navigationIcon = {
                            IconButton(onClick = onBack) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                    contentDescription = stringResource(R.string.back),
                                )
                            }
                        },
                        actions = {
                            Box {
                                IconButton(onClick = { menuExpanded = true }) {
                                    Icon(
                                        imageVector = Icons.Outlined.MoreVert,
                                        contentDescription = stringResource(R.string.more_menu),
                                    )
                                }
                                DropdownMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false },
                                ) {
                                    Text(
                                        text = stringResource(R.string.auto_task_menu_service),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(
                                            horizontal = AppSpacing.lg,
                                            vertical = AppSpacing.xs,
                                        ),
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(
                                                    if (serviceEnabled) {
                                                        R.string.auto_task_service_pause
                                                    } else {
                                                        R.string.auto_task_service_start
                                                    },
                                                ),
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (serviceEnabled) {
                                                    Icons.Outlined.Pause
                                                } else {
                                                    Icons.Outlined.PlayArrow
                                                },
                                                contentDescription = null,
                                            )
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            onToggleService()
                                        },
                                    )
                                    HorizontalDivider()
                                    Text(
                                        text = stringResource(R.string.auto_task_menu_import),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(
                                            horizontal = AppSpacing.lg,
                                            vertical = AppSpacing.xs,
                                        ),
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.auto_task_import_file)) },
                                        leadingIcon = {
                                            Icon(imageVector = Icons.Outlined.FolderOpen, contentDescription = null)
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            onImportLocal()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.auto_task_import_url)) },
                                        leadingIcon = {
                                            Icon(imageVector = Icons.Outlined.Link, contentDescription = null)
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            onImportOnline()
                                        },
                                    )
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.auto_task_view_app_log)) },
                                        leadingIcon = {
                                            Icon(imageVector = Icons.Outlined.Article, contentDescription = null)
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            onShowLog()
                                        },
                                    )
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
            }
        },
        floatingActionButton = {
            if (selectedIds.isEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = onAdd,
                    modifier = Modifier.navigationBarsPadding(),
                    icon = {
                        Icon(imageVector = Icons.Outlined.Add, contentDescription = null)
                    },
                    text = { Text(stringResource(R.string.auto_task_add)) },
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
                    menuWithDismiss = { dismissMenu ->
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.auto_task_batch_cron)) },
                            leadingIcon = {
                                Icon(imageVector = Icons.Outlined.Schedule, contentDescription = null)
                            },
                            onClick = {
                                dismissMenu()
                                onBatchCron()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.auto_task_enable_selection)) },
                            leadingIcon = {
                                Icon(imageVector = Icons.Outlined.PlayArrow, contentDescription = null)
                            },
                            onClick = {
                                dismissMenu()
                                onEnableSelection()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.auto_task_disable_selection)) },
                            leadingIcon = {
                                Icon(imageVector = Icons.Outlined.Pause, contentDescription = null)
                            },
                            onClick = {
                                dismissMenu()
                                onDisableSelection()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.auto_task_export_selection)) },
                            leadingIcon = {
                                Icon(imageVector = Icons.Outlined.Upload, contentDescription = null)
                            },
                            onClick = {
                                dismissMenu()
                                onExportSelection()
                            },
                        )
                    },
                )
            }
        },
    ) { paddingValues ->
        if (tasks.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .navigationBarsPadding(),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier.padding(AppSpacing.xxl),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
                ) {
                    Icon(
                        imageVector = if (query.isBlank()) {
                            Icons.Outlined.Schedule
                        } else {
                            Icons.Outlined.Search
                        },
                        contentDescription = null,
                        modifier = Modifier.size(AppDimens.emptyStateIconSize),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(
                            if (query.isBlank()) {
                                R.string.auto_task_no_task
                            } else {
                                R.string.auto_task_no_results
                            },
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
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
                                if (select) selectedIds + task.id else selectedIds - task.id,
                            )
                        },
                        slideAreaStartDp = 16f,
                        slideAreaEndDp = 50f,
                        enabled = { !reordering },
                        onDragStateChange = { dragSelecting = it },
                    ),
                contentPadding = PaddingValues(
                    start = AppDimens.screenPadding,
                    top = AppSpacing.sm,
                    end = AppDimens.screenPadding,
                    bottom = navigationBarBottomInset,
                ),
                verticalArrangement = Arrangement.spacedBy(AppDimens.cardSpacing),
            ) {
                items(tasks, key = { it.id }) { task ->
                    ReorderableItem(reorderableState, key = task.id) { isDragging ->
                        AutoTaskItem(
                            task = task,
                            selected = task.id in selectedIds,
                            selectEnabled = !dragSelecting,
                            onSelectToggle = {
                                onSelectionChange(
                                    if (task.id in selectedIds) {
                                        selectedIds - task.id
                                    } else {
                                        selectedIds + task.id
                                    },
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
    val colors = MaterialTheme.colorScheme
    val taskName = task.name.ifBlank { task.id }
    val dragLabel = stringResource(R.string.homepage_drag_sort)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { isTraversalGroup = true },
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (selected) colors.secondaryContainer else colors.surfaceContainerLow,
            contentColor = if (selected) colors.onSecondaryContainer else colors.onSurface,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        ) {
            Box(
                modifier = Modifier
                    .size(AppSpacing.listItemMinHeight)
                    .then(dragModifier)
                    .semantics { contentDescription = dragLabel },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.DragIndicator,
                    contentDescription = null,
                    modifier = Modifier.size(AppIcons.sm),
                    tint = colors.onSurfaceVariant,
                )
            }
            Checkbox(
                checked = selected,
                onCheckedChange = { onSelectToggle() },
                enabled = selectEnabled,
                modifier = Modifier.semantics { contentDescription = taskName },
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = AppSpacing.listItemMinHeight)
                    .toggleable(
                        value = selected,
                        role = Role.Checkbox,
                        enabled = selectEnabled,
                        onValueChange = { onSelectToggle() },
                    ),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            ) {
                Text(
                    text = taskName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = colors.surfaceContainerHigh,
                    contentColor = colors.onSurfaceVariant,
                ) {
                    Text(
                        text = task.cron.orEmpty(),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = fonts.mono),
                        modifier = Modifier.padding(
                            horizontal = AppSpacing.sm,
                            vertical = AppSpacing.xxs,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Switch(
                checked = task.enable,
                onCheckedChange = onEnabledChange,
                modifier = Modifier.semantics { contentDescription = taskName },
            )
            Box {
                IconButton(onClick = { itemMenuExpanded = true }) {
                    Icon(
                        imageVector = Icons.Outlined.MoreVert,
                        contentDescription = stringResource(R.string.auto_task_actions),
                    )
                }
                DropdownMenu(
                    expanded = itemMenuExpanded,
                    onDismissRequest = { itemMenuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.auto_task_view_log)) },
                        leadingIcon = {
                            Icon(imageVector = Icons.Outlined.Article, contentDescription = null)
                        },
                        onClick = {
                            itemMenuExpanded = false
                            onShowLog()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.auto_task_edit)) },
                        leadingIcon = {
                            Icon(imageVector = Icons.Outlined.Edit, contentDescription = null)
                        },
                        onClick = {
                            itemMenuExpanded = false
                            onEdit()
                        },
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.auto_task_delete)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = null,
                                tint = colors.error,
                            )
                        },
                        onClick = {
                            itemMenuExpanded = false
                            onDelete()
                        },
                        colors = MenuDefaults.itemColors(
                            textColor = colors.error,
                            leadingIconColor = colors.error,
                        ),
                    )
                }
            }
        }
    }
}
