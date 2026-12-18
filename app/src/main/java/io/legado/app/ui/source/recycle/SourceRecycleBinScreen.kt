@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.source.recycle
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.Modifier
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.res.stringResource
import io.legado.app.R
import io.legado.app.ui.source.recycle.components.SourceRecycleBinItem
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.pageSecondaryTextColor
import io.legado.app.ui.widget.components.AppSearchBar
import io.legado.app.ui.widget.components.navigationBarBottomInset
import io.legado.app.utils.showHelp
import kotlinx.coroutines.launch
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.RadioButton
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.FormatClear
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Help
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults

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
    var filterMenuExpanded by remember { mutableStateOf(false) }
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
    val isSelectionMode = selectedIds.isNotEmpty()

    LaunchedEffect(items) {
        viewModel.pruneInvalidSelection(items)
    }

    val secondaryTextColor = pageSecondaryTextColor()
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
                    ),
                    title = { Column {
                                Text(text = if (isSelectionMode) {
                                stringResource(R.string.selected, selectedItems.size)
                            } else {
                                stringResource(R.string.source_recycle_bin)
                            }, style = MaterialTheme.typography.titleLarge, maxLines = 1)
                                Text(text = if (isSelectionMode) {
                                stringResource(R.string.select_count, selectedItems.size, items.size)
                            } else {
                                stringResource(R.string.source_recycle_bin_count, filterLabel, items.size)
                            }, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            } },
                    navigationIcon = {
                        IconButton(onClick = {
                                if (isSelectionMode) {
                                    viewModel.clearSelection()
                                } else {
                                    onBackClick()
                                }
                            }) {
                            Icon(imageVector = if (isSelectionMode) Icons.Outlined.Close else Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(
                                if (isSelectionMode) R.string.cancel else R.string.back,
                            ))
                        }
                    },
                    actions = {
                                if (isSelectionMode) {
                                    IconButton(onClick = {
                                            val targets = selectedItems
                                            coroutineScope.launch {
                                                // R3：suspend 获取冲突结果后设置 Dialog 状态（§4.5）
                                                viewModel.showDialog(
                                                    if (viewModel.hasConflict(targets)) {
                                                        RecycleBinDialogState.ConflictConfirm(targets)
                                                    } else {
                                                        RecycleBinDialogState.RestoreConfirm(targets)
                                                    },
                                                )
                                            }
                                        }, enabled = selectedItems.isNotEmpty()) {
                                        Icon(imageVector = Icons.Outlined.Restore, contentDescription = stringResource(R.string.restore))
                                    }
                                    IconButton(onClick = {
                                            viewModel.showDialog(
                                                RecycleBinDialogState.DeleteConfirm(selectedItems),
                                            )
                                        }, enabled = selectedItems.isNotEmpty()) {
                                        Icon(imageVector = Icons.Outlined.Delete, contentDescription = stringResource(R.string.delete_forever))
                                    }
                                    Box {
                                        IconButton(onClick = { actionMenuExpanded = true }) {
                                            Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more))
                                        }
                                        DropdownMenu(expanded = actionMenuExpanded, onDismissRequest = { actionMenuExpanded = false }) {
                                            DropdownMenuItem(onClick = {
                                                    if (selectedIds.size == displayedItems.size) {
                                                        viewModel.clearSelection()
                                                    } else {
                                                        viewModel.setSelected(
                                                            displayedItems.mapTo(linkedSetOf()) { it.id },
                                                        )
                                                    }
                                                    actionMenuExpanded = false
                                                }, text = { Text(text = stringResource(
                                                    if (selectedIds.size == displayedItems.size) {
                                                        R.string.un_select_all
                                                    } else {
                                                        R.string.select_all
                                                    },
                                                )) })
                                        }
                                    }
                                } else {
                                    if (activity != null) {
                                        IconButton(onClick = { activity.showHelp("sourceRecycleBinHelp") }) {
                                            Icon(imageVector = Icons.Outlined.Help, contentDescription = stringResource(R.string.help))
                                        }
                                    }
                                    IconButton(onClick = {
                                            searchQuery = if (searchQuery == null) "" else null
                                        }) {
                                        Icon(imageVector = Icons.Outlined.Search, contentDescription = stringResource(R.string.search))
                                    }
                                    Box {
                                        IconButton(onClick = { filterMenuExpanded = true }) {
                                            Icon(imageVector = Icons.Outlined.FilterList, contentDescription = stringResource(R.string.filter))
                                        }
                                        DropdownMenu(expanded = filterMenuExpanded, onDismissRequest = { filterMenuExpanded = false }) {
                                            SourceRecycleBinFilter.entries.forEach {
                                                DropdownMenuItem(text = { Text(stringResource(it.labelRes)) }, leadingIcon = { RadioButton(selected = it == filter, onClick = {}) }, onClick = {
                                                        viewModel.setFilter(it)
                                                        filterMenuExpanded = false
                                                    })
                                            }
                                        }
                                    }
                                    Box {
                                        IconButton(onClick = { actionMenuExpanded = true }) {
                                            Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more))
                                        }
                                        DropdownMenu(expanded = actionMenuExpanded, onDismissRequest = { actionMenuExpanded = false }) {
                                            DropdownMenuItem(onClick = {
                                                    viewModel.setEnabled(!enabled)
                                                    actionMenuExpanded = false
                                                }, text = { Text(text = stringResource(
                                                    if (enabled) {
                                                        R.string.disable_source_recycle_bin
                                                    } else {
                                                        R.string.enable_source_recycle_bin
                                                    },
                                                )) })
                                            DropdownMenuItem(onClick = {
                                                    viewModel.setSelected(
                                                        displayedItems.mapTo(linkedSetOf()) { it.id },
                                                    )
                                                    actionMenuExpanded = false
                                                }, enabled = displayedItems.isNotEmpty(), text = { Text(text = stringResource(R.string.select_all)) })
                                            DropdownMenuItem(text = { Text(stringResource(R.string.clear)) }, leadingIcon = {
                                                    Icon(imageVector = Icons.Outlined.FormatClear, contentDescription = null)
                                                }, enabled = items.isNotEmpty(), onClick = {
                                                    actionMenuExpanded = false
                                                    viewModel.showDialog(RecycleBinDialogState.ClearAll)
                                                })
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

            if (displayedItems.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    // 空态只保留图标 + 标题 + 描述 + 操作区（theme-styles.md §7.12.2）：图标 48dp、错误态才用 destructive
                    run {
                        val emptyModifier: Modifier = Modifier
                        val emptyIcon: (@Composable () -> Unit)? = {
                            Icon(imageVector = Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(AppDimens.emptyStateIconSize), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        val emptyTitle: String? = stringResource(R.string.source_recycle_bin_empty)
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
                }
            } else {
                LazyColumn(
                    // 富卡片列表容器（theme-styles.md §7.12.1）：左右边距与卡间距由列表统一给，
                    // 底部只加导航栏 inset，不再叠 top / 双份 bottom 留白
                    contentPadding = PaddingValues(
                        start = AppDimens.screenPadding,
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
                            secondaryTextColor = secondaryTextColor,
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
            text = { Text(text = if (state.items.size == 1) {
                            stringResource(R.string.source_recycle_bin_restore_msg, state.items.first().name)
                            } else {
                            stringResource(R.string.source_recycle_bin_batch_restore_msg, state.items.size)
                            }) },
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
            text = { Text(text = if (state.items.size == 1) {
                            stringResource(R.string.source_recycle_bin_conflict_msg, state.items.first().name)
                            } else {
                            stringResource(R.string.source_recycle_bin_batch_conflict_msg, state.items.size)
                            }) },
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
            text = { Text(text = if (state.items.size == 1) {
                            stringResource(R.string.source_recycle_bin_delete_msg, state.items.first().name)
                            } else {
                            stringResource(R.string.source_recycle_bin_batch_delete_msg, state.items.size)
                            }) },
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
