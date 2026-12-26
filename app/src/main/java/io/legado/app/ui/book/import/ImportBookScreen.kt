@file:OptIn(ExperimentalMaterial3Api::class)

package io.legado.app.ui.book.import
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.material3.Scaffold
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import io.legado.app.ui.theme.appRadius
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Badge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.widget.components.M3RadioGroup
import io.legado.app.ui.widget.components.ScrollArea
import androidx.compose.material3.ripple
import io.legado.app.ui.shwidget.SelectActionBar
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.widget.components.AppSearchBar
import io.legado.app.ui.widget.components.navigationBarBottomInset
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import io.legado.app.ui.widget.components.M3Input
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.MenuDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults

/**
 * 本地导入 / 远程书籍两页共用的一整屏 UI。
 *
 * 旧版是 `activity_import_book.xml`（TitleBar 内嵌 SearchView + 路径行 +
 * RefreshProgressBar + RecyclerView + View 版 SelectActionBar）+ 两个 Adapter +
 * 三份菜单 XML + 命令式 alert/selector。这里合并为一份声明式骨架：
 *
 * - 顶栏 + [AppSearchBar] + 路径行 + `LazyColumn` + [SelectActionBar]；
 * - 菜单按 [ImportBookUiState.origin] 分支渲染，取消三份菜单 XML；
 * - 六类弹窗挂在 [ImportBookUiState.dialog] 上，取消 `lib.dialogs.alert/selector`；
 * - 返回键先回上一级目录（[BackHandler]），到根再交给系统退出。
 *
 * 两页的差异只剩 [ImportBookActions] 的实现，宿主不再碰任何布局细节。
 */
@Composable
fun ImportBookScreen(
    state: ImportBookUiState,
    actions: ImportBookActions,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()

    BackHandler(enabled = state.canGoBack, onBack = actions.onGoBackDir)
    LaunchedEffect(state.path) {
        listState.scrollToItem(0)
    }

    ImportBookDialogs(state = state, actions = actions)

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = modifier,
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    title = { Text(text = stringResource(state.titleRes), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                    navigationIcon = {
                        IconButton(onClick = actions.onBack) {
                            Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                        }
                    },
                    actions = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            when (state.origin) {
                                ImportBookOrigin.Local -> LocalTopBarActions(state, actions)
                                ImportBookOrigin.Remote -> RemoteTopBarActions(state, actions)
                            }
                        }
                    },
                )
                AppSearchBar(
                    query = state.query,
                    onQueryChange = actions.onQueryChange,
                    hint = stringResource(R.string.screen) + " • " + stringResource(state.scopeRes),
                )
                PathRow(state = state, actions = actions)
            }
        },
        bottomBar = {
            // 显式声明类型：if/else 里直接写 lambda 收不到 ColumnScope 的期望类型
            val selectionMenu: (@Composable ColumnScope.() -> Unit)? =
                if (state.origin == ImportBookOrigin.Local) {
                    {
                        DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, onClick = actions.onDeleteSelection, colors = MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.error, leadingIconColor = MaterialTheme.colorScheme.error, trailingIconColor = MaterialTheme.colorScheme.error))
                    }
                } else {
                    null
                }
            SelectActionBar(
                selectedCount = state.selectedCount,
                totalCount = state.checkableCount,
                onSelectAll = actions.onSelectAll,
                onRevertSelection = actions.onRevertSelection,
                mainActionText = stringResource(R.string.add_to_bookshelf),
                onMainAction = actions.onAddToBookshelf,
                menu = selectionMenu,
            )
        },
    ) { paddingValues ->
        Box(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = navigationBarBottomInset),
            ) {
                items(state.rows, key = { it.key }) { row ->
                    ImportBookRowItem(
                        row = row,
                        selected = row.key in state.selectedKeys,
                        onClick = { actions.onRowClick(row) },
                        onLongClick = { actions.onRowLongClick(row) },
                    )
                }
            }
            if (state.rows.isEmpty() && !state.loading) {
                run {
                    val emptyModifier: Modifier = Modifier.align(Alignment.Center)
                    val emptyIcon: (@Composable () -> Unit)? = null
                    val emptyTitle: String? = stringResource(state.emptyRes)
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
        }
    }
}

/** 本地页顶栏：选目录 + 三项排序 + 溢出（扫描文件夹 / 导入文件名）。 */
@Composable
private fun LocalTopBarActions(
    state: ImportBookUiState,
    actions: ImportBookActions,
) {
    var sortExpanded by remember { mutableStateOf(false) }
    var overflowExpanded by remember { mutableStateOf(false) }
    val sortLabels = listOf(
        stringResource(R.string.sort_by_name),
        stringResource(R.string.sort_by_size),
        stringResource(R.string.sort_by_time),
    )
    IconButton(onClick = actions.onSelectFolder) {
        Icon(imageVector = Icons.Outlined.FolderOpen, contentDescription = stringResource(R.string.select_folder))
    }
    Box {
        IconButton(onClick = { sortExpanded = true }) {
            Icon(imageVector = Icons.Outlined.SwapVert, contentDescription = stringResource(R.string.sort))
        }
        DropdownMenu(expanded = sortExpanded, onDismissRequest = { sortExpanded = false }) {
            Column {
                for (index in sortLabels.indices) {
                    DropdownMenuItem(text = { Text(sortLabels[index]) }, leadingIcon = { RadioButton(selected = state.sortIndex == index, onClick = {}) }, onClick = { actions.onSortChange(index) })
                }
            }
        }
    }
    Box {
        IconButton(onClick = { overflowExpanded = true }) {
            Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more_menu))
        }
        DropdownMenu(expanded = overflowExpanded, onDismissRequest = { overflowExpanded = false }) {
            DropdownMenuItem(onClick = actions.onScanFolder, text = { Text(text = stringResource(R.string.scan_folder)) })
            DropdownMenuItem(onClick = actions.onImportFileName, text = { Text(text = stringResource(R.string.import_file_name)) })
        }
    }
}

/** 远程页顶栏：刷新 + 两项排序（含升降序） + 溢出（服务器 / 帮助 / 日志）。 */
@Composable
private fun RemoteTopBarActions(
    state: ImportBookUiState,
    actions: ImportBookActions,
) {
    var sortExpanded by remember { mutableStateOf(false) }
    var overflowExpanded by remember { mutableStateOf(false) }
    IconButton(onClick = actions.onRefresh) {
        Icon(imageVector = Icons.Outlined.Refresh, contentDescription = stringResource(R.string.refresh))
    }
    Box {
        IconButton(onClick = { sortExpanded = true }) {
            Icon(imageVector = Icons.Outlined.SwapVert, contentDescription = stringResource(R.string.sort))
        }
        DropdownMenu(expanded = sortExpanded, onDismissRequest = { sortExpanded = false }) {
            Column {
                DropdownMenuItem(text = { Text(stringResource(R.string.sort_by_name)) }, leadingIcon = { RadioButton(selected = state.sortIndex == 0, onClick = {}) }, onClick = { actions.onSortChange(0) })
                DropdownMenuItem(text = { Text(stringResource(R.string.sort_by_lastUpdateTime)) }, leadingIcon = { RadioButton(selected = state.sortIndex == 1, onClick = {}) }, onClick = { actions.onSortChange(1) })
            }
            DropdownMenuItem(text = { Text(stringResource(R.string.sort_ascending)) }, leadingIcon = { Checkbox(checked = state.sortAscending, onCheckedChange = null) }, onClick = { actions.onSortAscendingChange(!state.sortAscending) })
        }
    }
    Box {
        IconButton(onClick = { overflowExpanded = true }) {
            Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more_menu))
        }
        DropdownMenu(expanded = overflowExpanded, onDismissRequest = { overflowExpanded = false }) {
            DropdownMenuItem(onClick = actions.onServerConfig, text = { Text(text = stringResource(R.string.server_config)) })
            DropdownMenuItem(onClick = actions.onHelp, text = { Text(text = stringResource(R.string.help)) })
            DropdownMenuItem(onClick = actions.onLog, text = { Text(text = stringResource(R.string.log)) })
        }
    }
}

/** 路径行：单行省略 + 加载圈 + 「返回上一级」。 */
@Composable
private fun PathRow(
    state: ImportBookUiState,
    actions: ImportBookActions,
) {
    val fonts = LocalAppFonts.current
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = state.path,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = fonts.body,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (state.loading) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(AppSpacing.sm))
            }
            TextButton(onClick = actions.onGoBackDir, modifier = Modifier.height(32.dp), enabled = state.canGoBack) { Text(text = stringResource(R.string.go_back)) }
        }
        HorizontalDivider()
    }
}

/** 一行书 / 目录：左侧 48dp 图标或勾选框，右侧名称 + 扩展名、大小、时间。 */
@Composable
private fun ImportBookRowItem(
    row: ImportBookRow,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fonts = LocalAppFonts.current
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .clip(RoundedCornerShape(appRadius()))
                .combinedClickable(
                    interactionSource = null,
                    indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                    onClick = onClick,
                    onLongClick = onLongClick,
                )
                .padding(horizontal = AppSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                when {
                    row.isDir -> Icon(imageVector = Icons.Outlined.Folder, contentDescription = null, modifier = Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurface)

                    row.isOnBookShelf -> Icon(imageVector = Icons.Outlined.MenuBook, contentDescription = null, modifier = Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurface)

                    else -> Checkbox(checked = selected, onCheckedChange = { onClick() })
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.name,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontFamily = fonts.body,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!row.isDir) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Badge(
                            modifier = Modifier.widthIn(max = 60.dp),
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ) {
                            Text(text = row.tag, maxLines = 1)
                        }
                        Spacer(modifier = Modifier.width(AppSpacing.md))
                        Text(
                            text = row.sizeText,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontFamily = fonts.body,
                            ),
                            maxLines = 1,
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.md))
                        Text(
                            text = row.dateText,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontFamily = fonts.body,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        HorizontalDivider()
    }
}

/** 六类声明式弹窗。 */
@Composable
private fun ImportBookDialogs(
    state: ImportBookUiState,
    actions: ImportBookActions,
) {
    val fonts = LocalAppFonts.current
    when (val dialog = state.dialog) {
        null -> Unit

        is ImportBookDialog.StorageHelp -> {
            AlertDialog(
                onDismissRequest = actions.onStorageCancel,
                title = {
                    Text(text = stringResource(R.string.select_book_folder), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
                },
                text = {
                    ScrollArea(
                        modifier = Modifier.heightIn(max = 320.dp),
                        // 面板内边距 16dp：滚动条顶到面板边缘，不再压正文右端
                        scrollbarOutset = AppSpacing.lg,
                    ) {
                        Text(
                            text = state.storageHelp,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontFamily = fonts.body,
                            ),
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = actions.onStorageCancel) {
                        Text(text = stringResource(R.string.cancel))
                    }
                },
                confirmButton = {
                    Button(
                        onClick = actions.onStorageConfirm,
                    ) {
                        Text(text = stringResource(R.string.confirm))
                    }
                },
            )
        }

        is ImportBookDialog.ArchiveImport -> {
            AlertDialog(
                onDismissRequest = actions.onDismissDialog,
                title = {
                    Text(text = stringResource(R.string.draw), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
                },
                text = {
                    Text(
                        text = stringResource(R.string.no_book_found_bookshelf),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontFamily = fonts.body,
                        ),
                    )
                },
                dismissButton = {
                    TextButton(onClick = actions.onDismissDialog) {
                        Text(text = stringResource(R.string.no))
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { actions.onArchiveImportConfirm(dialog) },
                    ) {
                        Text(text = stringResource(R.string.yes))
                    }
                },
            )
        }

        is ImportBookDialog.ArchiveFileSelect -> {
            // 不用选择对话框：它内部是普通 Column，压缩包里书目多时会被面板高度裁掉。
            // 这里套 ScrollArea 保持旧 selector 的可滚口径。
            AlertDialog(
                onDismissRequest = actions.onDismissDialog,
                title = {
                    Text(text = stringResource(R.string.start_read), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
                },
                text = {
                    ScrollArea(
                        modifier = Modifier.heightIn(max = 320.dp),
                        // 面板内边距 16dp：滚动条顶到面板边缘，不再压正文右端
                        scrollbarOutset = AppSpacing.lg,
                    ) {
                        M3RadioGroup(
                            options = dialog.names,
                            selectedIndex = -1,
                            onSelect = { index ->
                                actions.onDismissDialog()
                                actions.onArchiveFileSelect(dialog, index)
                            },
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = actions.onDismissDialog) { Text(text = stringResource(R.string.cancel)) }
                },
            )
        }

        is ImportBookDialog.ImportFileName -> {
            var jsText by remember(dialog) { mutableStateOf(dialog.js) }
            AlertDialog(
                onDismissRequest = actions.onDismissDialog,
                title = {
                    Text(text = stringResource(R.string.import_file_name), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
                },
                text = {
                    Column {
                        Text(
                            text = stringResource(R.string.import_file_name_tip),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontFamily = fonts.body,
                            ),
                        )
                        Spacer(modifier = Modifier.height(AppSpacing.md))
                        M3Input(value = jsText, onValueChange = { jsText = it }, placeholder = "js")
                    }
                },
                dismissButton = {
                    TextButton(onClick = actions.onDismissDialog) {
                        Text(text = stringResource(R.string.cancel))
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            actions.onImportFileNameConfirm(jsText)
                            actions.onDismissDialog()
                        },
                    ) {
                        Text(text = stringResource(R.string.confirm))
                    }
                },
            )
        }

        is ImportBookDialog.RemoteDownload -> {
            AlertDialog(
                onDismissRequest = actions.onDismissDialog,
                title = {
                    Text(text = stringResource(R.string.draw), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
                },
                text = {
                    Text(
                        text = stringResource(R.string.archive_not_found),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontFamily = fonts.body,
                        ),
                    )
                },
                dismissButton = {
                    TextButton(onClick = actions.onDismissDialog) {
                        Text(text = stringResource(R.string.no))
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { actions.onRemoteDownloadConfirm(dialog) },
                    ) {
                        Text(text = stringResource(R.string.yes))
                    }
                },
            )
        }

        is ImportBookDialog.AddAgain -> {
            AlertDialog(
                onDismissRequest = actions.onDismissDialog,
                title = {
                    Text(text = stringResource(R.string.sure), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
                },
                text = {
                    Text(
                        text = stringResource(R.string.add_to_bookshelf_again),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontFamily = fonts.body,
                        ),
                    )
                },
                dismissButton = {
                    TextButton(onClick = actions.onDismissDialog) {
                        Text(text = stringResource(R.string.no))
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { actions.onAddAgainConfirm(dialog) },
                    ) {
                        Text(text = stringResource(R.string.yes))
                    }
                },
            )
        }
    }
}
