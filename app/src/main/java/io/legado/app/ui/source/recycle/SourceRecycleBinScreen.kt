@file:OptIn(ExperimentalMaterial3Api::class)

package io.legado.app.ui.source.recycle

import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FormatClear
import androidx.compose.material.icons.outlined.Help
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.legado.app.R
import io.legado.app.ui.source.recycle.components.SourceRecycleBinItem
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.widget.components.AppSearchBar
import io.legado.app.ui.widget.components.navigationBarBottomInset
import io.legado.app.utils.showHelp
import kotlinx.coroutines.launch

@Composable
fun SourceRecycleBinScreen(
    viewModel: SourceRecycleBinViewModel,
    onBackClick: () -> Unit,
) {
    val items by viewModel.items.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val enabled by viewModel.enabled.collectAsStateWithLifecycle()
    val dialog by viewModel.dialog.collectAsStateWithLifecycle()
    val selectedIds by viewModel.selectedIds.collectAsStateWithLifecycle()
    val coroutineScope = rememberCoroutineScope()

    // 瞬态状态（§4.2 上限 3 个）：菜单展开态保留本地；
    // searchQuery 为可空（null = 关闭，"" = 展开且为空），用 rememberSaveable 支持进程重建恢复（§4.2）
    var actionMenuExpanded by remember { mutableStateOf(false) }
    var itemMenuExpanded by remember { mutableStateOf<Long?>(null) }
    var searchQuery by rememberSaveable { mutableStateOf<String?>(null) }
    val showSearch = searchQuery != null
    val filterLabel = stringResource(filter.labelRes)
    val displayedItems = remember(items, searchQuery) {
        val query = searchQuery?.trim().orEmpty()
        if (query.isEmpty()) {
            items
        } else {
            items.filter { item ->
                item.name.contains(query, ignoreCase = true) ||
                    item.key.contains(query, ignoreCase = true) ||
                    item.groupName.orEmpty().contains(query, ignoreCase = true) ||
                    item.payload.contains(query, ignoreCase = true)
            }
        }
    }
    val selectedItems = remember(displayedItems, selectedIds) {
        displayedItems.filter { it.id in selectedIds }
    }
    val allDisplayedItemsSelected = displayedItems.isNotEmpty() &&
        displayedItems.all { it.id in selectedIds }
    val isSelectionMode = selectedIds.isNotEmpty()

    LaunchedEffect(items) {
        viewModel.pruneInvalidSelection(items)
    }

    // 帮助按钮需要 AppCompatActivity 才能调用 showHelp 扩展（与首页/阅读菜单一致）
    val activity = LocalActivity.current as? AppCompatActivity

    // 返回键拦截：有 Dialog 时先关闭 Dialog，无则正常返回（state-events.md §4.5）
    val hasDialog = dialog != null
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    DisposableEffect(hasDialog, backDispatcher) {
        val callback = object : OnBackPressedCallback(hasDialog) {
            override fun handleOnBackPressed() = viewModel.dismissDialog()
        }
        backDispatcher?.addCallback(callback)
        onDispose { callback.remove() }
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            // 统一顶栏（theme-styles.md §14.2）；选择态切换标题/返回图标
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                    navigationIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                title = {
                    Column {
                        Text(
                            text = if (isSelectionMode) {
                                stringResource(R.string.selected, selectedItems.size)
                            } else {
                                stringResource(R.string.source_recycle_bin)
                            },
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                        )
                        Text(
                            text = if (isSelectionMode) {
                                stringResource(R.string.select_count, selectedItems.size, items.size)
                            } else {
                                stringResource(R.string.source_recycle_bin_count, filterLabel, items.size)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (isSelectionMode) {
                            viewModel.clearSelection()
                        } else {
                            onBackClick()
                        }
                    }) {
                        Icon(
                            imageVector = if (isSelectionMode) Icons.Outlined.Close else Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(
                                if (isSelectionMode) R.string.cancel else R.string.back,
                            ),
                        )
                    }
                },
                actions = {
                    Box {
                        IconButton(onClick = { actionMenuExpanded = true }) {
                            Icon(
                                imageVector = Icons.Outlined.MoreVert,
                                contentDescription = stringResource(R.string.more),
                            )
                        }
                        DropdownMenu(
                            expanded = actionMenuExpanded,
                            onDismissRequest = { actionMenuExpanded = false },
                        ) {
                            if (isSelectionMode) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.restore)) },
                                    leadingIcon = {
                                        Icon(imageVector = Icons.Outlined.Restore, contentDescription = null)
                                    },
                                    enabled = selectedItems.isNotEmpty(),
                                    onClick = {
                                        actionMenuExpanded = false
                                        val targets = selectedItems
                                        coroutineScope.launch {
                                            viewModel.showDialog(
                                                if (viewModel.hasConflict(targets)) {
                                                    RecycleBinDialogState.ConflictConfirm(targets)
                                                } else {
                                                    RecycleBinDialogState.RestoreConfirm(targets)
                                                },
                                            )
                                        }
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.delete_forever)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Delete,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    },
                                    enabled = selectedItems.isNotEmpty(),
                                    onClick = {
                                        actionMenuExpanded = false
                                        viewModel.showDialog(
                                            RecycleBinDialogState.DeleteConfirm(selectedItems),
                                        )
                                    },
                                    colors = MenuDefaults.itemColors(
                                        textColor = MaterialTheme.colorScheme.error,
                                        leadingIconColor = MaterialTheme.colorScheme.error,
                                    ),
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(
                                                if (allDisplayedItemsSelected) {
                                                    R.string.un_select_all
                                                } else {
                                                    R.string.select_all
                                                },
                                            ),
                                        )
                                    },
                                    enabled = displayedItems.isNotEmpty(),
                                    onClick = {
                                        val visibleIds = displayedItems.mapTo(linkedSetOf()) { it.id }
                                        val nextSelection = if (allDisplayedItemsSelected) {
                                            selectedIds - visibleIds
                                        } else {
                                            selectedIds + visibleIds
                                        }
                                        viewModel.setSelected(nextSelection)
                                        actionMenuExpanded = false
                                    },
                                )
                            } else {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(
                                                if (showSearch) R.string.cancel else R.string.search,
                                            ),
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (showSearch) {
                                                Icons.Outlined.Close
                                            } else {
                                                Icons.Outlined.Search
                                            },
                                            contentDescription = null,
                                        )
                                    },
                                    onClick = {
                                        searchQuery = if (showSearch) null else ""
                                        actionMenuExpanded = false
                                    },
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(
                                                if (enabled) {
                                                    R.string.disable_source_recycle_bin
                                                } else {
                                                    R.string.enable_source_recycle_bin
                                                },
                                            ),
                                        )
                                    },
                                    onClick = {
                                        viewModel.setEnabled(!enabled)
                                        actionMenuExpanded = false
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.select_all)) },
                                    enabled = displayedItems.isNotEmpty(),
                                    onClick = {
                                        viewModel.setSelected(displayedItems.mapTo(linkedSetOf()) { it.id })
                                        actionMenuExpanded = false
                                    },
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(stringResource(R.string.source_recycle_bin_clear_title))
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.FormatClear,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    },
                                    enabled = items.isNotEmpty(),
                                    onClick = {
                                        actionMenuExpanded = false
                                        viewModel.showDialog(RecycleBinDialogState.ClearAll)
                                    },
                                    colors = MenuDefaults.itemColors(
                                        textColor = MaterialTheme.colorScheme.error,
                                        leadingIconColor = MaterialTheme.colorScheme.error,
                                    ),
                                )
                                if (activity != null) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.help)) },
                                        leadingIcon = {
                                            Icon(imageVector = Icons.Outlined.Help, contentDescription = null)
                                        },
                                        onClick = {
                                            actionMenuExpanded = false
                                            activity.showHelp("sourceRecycleBinHelp")
                                        },
                                    )
                                }
                            }
                        }
                    }
                },
            )
        },
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
        ) {
            AnimatedVisibility(visible = showSearch && !isSelectionMode) {
                // 搜索框统一走 AppSearchBar：底色/描边跟随主题的搜索框槽位
                AppSearchBar(
                    query = searchQuery.orEmpty(),
                    onQueryChange = { searchQuery = it },
                    hint = stringResource(R.string.search),
                )
            }

            if (!isSelectionMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppDimens.screenPadding)
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = AppSpacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                ) {
                    SourceRecycleBinFilter.entries.forEach { option ->
                        FilterChip(
                            selected = option == filter,
                            onClick = { viewModel.setFilter(option) },
                            label = { Text(stringResource(option.labelRes)) },
                        )
                    }
                }
            }

            if (!enabled) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppDimens.screenPadding, vertical = AppSpacing.xs),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppSpacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    ) {
                        Icon(imageVector = Icons.Outlined.Info, contentDescription = null)
                        Text(
                            text = stringResource(R.string.source_recycle_bin_disabled_hint),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        TextButton(
                            onClick = { viewModel.setEnabled(true) },
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            ),
                        ) {
                            Text(stringResource(R.string.enable_source_recycle_bin))
                        }
                    }
                }
            }

            if (displayedItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    val hasNoResults = filter != SourceRecycleBinFilter.ALL ||
                        !searchQuery.isNullOrBlank()
                    Column(
                        modifier = Modifier.padding(AppSpacing.xxl),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    ) {
                        Icon(
                            imageVector = if (hasNoResults) {
                                Icons.Outlined.Search
                            } else {
                                Icons.Outlined.Delete
                            },
                            contentDescription = null,
                            modifier = Modifier.size(AppDimens.emptyStateIconSize),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stringResource(
                                if (hasNoResults) {
                                    R.string.source_recycle_bin_no_results
                                } else {
                                    R.string.source_recycle_bin_empty
                                },
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    // 富卡片列表容器（theme-styles.md §7.12.1）：左右边距与卡间距由列表统一给，
                    // 底部只加导航栏 inset，不再叠 top / 双份 bottom 留白
                    contentPadding = PaddingValues(
                        start = AppDimens.screenPadding,
                        top = AppSpacing.xs,
                        end = AppDimens.screenPadding,
                        bottom = navigationBarBottomInset,
                    ),
                    verticalArrangement = Arrangement.spacedBy(AppDimens.cardSpacing),
                ) {
                    items(displayedItems, key = { it.id }) { item ->
                        val selected = item.id in selectedIds
                        SourceRecycleBinItem(
                            item = item,
                            selected = selected,
                            menuExpanded = itemMenuExpanded == item.id,
                            onToggleSelected = {
                                itemMenuExpanded = null
                                viewModel.toggleSelected(item.id)
                            },
                            onMenuOpen = { itemMenuExpanded = item.id },
                            onMenuDismiss = { itemMenuExpanded = null },
                            onRestoreClick = {
                                itemMenuExpanded = null
                                coroutineScope.launch {
                                    // R3：suspend 获取冲突结果后设置 Dialog 状态（§4.5）
                                    viewModel.showDialog(
                                        if (viewModel.hasConflict(item)) {
                                            RecycleBinDialogState.ConflictConfirm(listOf(item))
                                        } else {
                                            RecycleBinDialogState.RestoreConfirm(listOf(item))
                                        },
                                    )
                                }
                            },
                            onDeleteClick = {
                                itemMenuExpanded = null
                                viewModel.showDialog(
                                    RecycleBinDialogState.DeleteConfirm(listOf(item)),
                                )
                            },
                        )
                    }
                }
            }
        }
    }

    // 确认对话框统一由 ViewModel Dialog 状态条件渲染（§4.5）；
    // 单个/批量操作复用同一状态（items.size == 1 时显示单条文案）
    when (val state = dialog) {
        is RecycleBinDialogState.RestoreConfirm -> AlertDialog(
            onDismissRequest = { viewModel.dismissDialog() },
            title = { Text(text = stringResource(R.string.restore)) },
            text = {
                Text(
                    text = if (state.items.size == 1) {
                        stringResource(R.string.source_recycle_bin_restore_msg, state.items.first().name)
                    } else {
                        stringResource(R.string.source_recycle_bin_batch_restore_msg, state.items.size)
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.restore(state.items, overwrite = false)
                    viewModel.dismissDialog()
                }) {
                    Text(text = stringResource(R.string.restore))
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissDialog() }) {
                    Text(text = stringResource(R.string.cancel))
                }
            },
        )
        is RecycleBinDialogState.ConflictConfirm -> AlertDialog(
            onDismissRequest = { viewModel.dismissDialog() },
            title = { Text(text = stringResource(R.string.source_recycle_bin_conflict_title)) },
            text = {
                Text(
                    text = if (state.items.size == 1) {
                        stringResource(R.string.source_recycle_bin_conflict_msg, state.items.first().name)
                    } else {
                        stringResource(R.string.source_recycle_bin_batch_conflict_msg, state.items.size)
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.restore(state.items, overwrite = true)
                    viewModel.dismissDialog()
                }) {
                    Text(text = stringResource(R.string.overwrite))
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissDialog() }) {
                    Text(text = stringResource(R.string.cancel))
                }
            },
        )
        is RecycleBinDialogState.DeleteConfirm -> AlertDialog(
            onDismissRequest = { viewModel.dismissDialog() },
            title = { Text(text = stringResource(R.string.delete_forever)) },
            text = {
                Text(
                    text = if (state.items.size == 1) {
                        stringResource(R.string.source_recycle_bin_delete_msg, state.items.first().name)
                    } else {
                        stringResource(R.string.source_recycle_bin_batch_delete_msg, state.items.size)
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.delete(state.items)
                        viewModel.dismissDialog()
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Text(text = stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissDialog() }) {
                    Text(text = stringResource(R.string.cancel))
                }
            },
        )
        is RecycleBinDialogState.ClearAll -> AlertDialog(
            onDismissRequest = { viewModel.dismissDialog() },
            title = { Text(text = stringResource(R.string.source_recycle_bin_clear_title)) },
            text = { Text(text = stringResource(R.string.source_recycle_bin_clear_msg)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.clearAll()
                        viewModel.dismissDialog()
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Text(text = stringResource(R.string.clear))
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissDialog() }) {
                    Text(text = stringResource(R.string.cancel))
                }
            },
        )
        null -> Unit
    }
}
