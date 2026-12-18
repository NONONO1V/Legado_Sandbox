@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.book.manage
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.material3.Scaffold
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import io.legado.app.ui.theme.appRadius
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.zIndex
import io.legado.app.R
import io.legado.app.help.config.LocalConfig
import io.legado.app.lib.theme.eInkGrayscale
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import io.legado.app.ui.shwidget.SelectActionBar
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.widget.components.AppBookCover
import io.legado.app.ui.widget.components.AppSearchBar
import io.legado.app.ui.widget.components.dragSelect
import io.legado.app.ui.widget.components.navigationBarBottomInset
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.MenuDefaults
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults

/**
 * 书架管理页。
 *
 * 旧布局 `activity_arrange_book.xml` 是「TitleBar（内嵌 `view_search.xml` 的 SearchView）+
 * FastScrollRecyclerView + View 版 SelectActionBar」；Adapter 里另外藏着选中集合、
 * `ItemTouchCallback` 拖拽交换、`DragSelectTouchHelper` 滑动框选与动态分组 SubMenu。
 * Compose 侧换成：
 *
 * - `AppSearchBar` 常驻顶栏下方，hint 仍是「筛选 • 分组名」；
 * - `LazyColumn` + `sh.calvin.reorderable` 的 `ReorderableItem` 做手动排序，
 *   `ui/widget/components/DragSelect.kt` 的 `dragSelect(16f, 50f)` 复刻旧 `setSlideArea(16, 50)`；
 * - 底部批量操作栏走 `ui/shwidget/SelectActionBar`（纯 Compose），菜单改 M3 原生 `DropdownMenuItem`；
 * - 顶栏分组 / 溢出菜单改下拉菜单，动态分组项用 `Modifier.eInkGrayscale()`
 *   取代旧 `CharSequence.eInkGrayscale()` 的 span（Compose 文本拿不到 Android Spannable）；
 * - 三个确认 / 进度弹窗声明式挂在 `uiState.dialog` 上，不再用 `WaitDialog` 与
 *   `alert { customView { ... } }` 手搓 CheckBox。
 *
 * 与旧版的有意差别：
 * - 旧版「长按整行激活全区域框选」退成只有左侧 16~50dp 起手的滑动框选，
 *   与书源 / 替换规则 / 字典规则等五个已迁管理页同一口径；
 * - 快速滚动块（`showBookshelfFastScroller`）与 `setEdgeEffectColor` 没有 Compose 等价物，
 *   本页不再提供（书架主页面的快速滚动偏好仍由 Compose 书架自己消费）；
 * - 拖拽松手后按当前可见顺序整体重排 `order`，旧版是交换两条的 order（相等时才整体重排）。
 */
@Composable
fun BookshelfManageScreen(
    state: BookshelfManageUiState,
    onBackClick: () -> Unit,
    onQueryChange: (String) -> Unit,
    onGroupChange: (Long) -> Unit,
    onSelectionChange: (Set<String>) -> Unit,
    onSelectAll: (Boolean) -> Unit,
    onRevertSelection: () -> Unit,
    onCheckSelectedInterval: () -> Unit,
    onToggleOpenBookInfoByClickTitle: () -> Unit,
    onReorder: (List<BookManageRow>) -> Unit,
    onGroupManageClick: () -> Unit,
    onSelectGroup: (Int, Long) -> Unit,
    onChangeSourceClick: () -> Unit,
    onExportAllUseBookSourceClick: () -> Unit,
    onDeleteSelectionClick: () -> Unit,
    onDeleteBookClick: (BookManageRow) -> Unit,
    onUpCanUpdate: (Boolean) -> Unit,
    onClearCache: () -> Unit,
    onRowGroupClick: (String) -> Unit,
    onOpenBook: (BookManageRow) -> Unit,
    onDismissDialog: () -> Unit,
    onConfirmDeleteSelection: (Boolean) -> Unit,
    onConfirmDeleteBook: (String, Boolean) -> Unit,
    onCancelBatchChangeSource: () -> Unit,
    modifier: Modifier = Modifier,
) {

    var groupMenuExpanded by remember { mutableStateOf(false) }
    var overflowExpanded by remember { mutableStateOf(false) }
    var dragSelecting by remember { mutableStateOf(false) }

    // 拖拽期间只动本地副本，松手才写库（与五个已迁管理页同款）
    var localRows by remember(state.books) { mutableStateOf(state.books) }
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
        if (!reorderableState.isAnyItemDragging && localRows != state.books) {
            onReorder(localRows)
        }
    }

    when (val dialog = state.dialog) {
        is BookshelfManageDialog.DeleteSelection,
        is BookshelfManageDialog.DeleteBook,
        -> {
            val bookUrl = (dialog as? BookshelfManageDialog.DeleteBook)?.bookUrl
            val showDeleteFile = dialog !is BookshelfManageDialog.DeleteBook || dialog.isLocal
            var deleteFile by remember(dialog) { mutableStateOf(LocalConfig.deleteBookOriginal) }
            AlertDialog(
    onDismissRequest = onDismissDialog,
    title = {
        Text(text = stringResource(R.string.draw), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {

                        Text(
                            text = stringResource(R.string.sure_del),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontFamily = LocalAppFonts.current.body,
                            ),
                        )
                        if (showDeleteFile) {
                            Spacer(modifier = Modifier.height(AppSpacing.md))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = deleteFile, onCheckedChange = { deleteFile = it })
                                Spacer(modifier = Modifier.width(AppSpacing.sm))
                                Text(
                                    text = stringResource(R.string.delete_book_file),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontFamily = LocalAppFonts.current.body,
                                    ),
                                )
                            }
                        }
    },
    dismissButton = {
        TextButton(onClick = onDismissDialog) {
                Text(text = stringResource(R.string.cancel))
            }
    },
    confirmButton = {
        Button(
                onClick = {
                                    if (bookUrl == null) {
                                        onConfirmDeleteSelection(deleteFile)
                                    } else {
                                        onConfirmDeleteBook(bookUrl, deleteFile)
                                    }
                                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) {
                Text(text = stringResource(R.string.delete))
            }
    },
)
        }

        is BookshelfManageDialog.BatchChangeSource -> {
            // 先在外层取文案：String.ifEmpty 的 lambda 不是 composable 上下文，
            // 在里面直接调 stringResource 会报 @Composable invocations 错误
            val loadingLabel = stringResource(R.string.loading)
            AlertDialog(
    onDismissRequest = onCancelBatchChangeSource,
    title = {
        Text(text = stringResource(R.string.change_source_batch), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(AppSpacing.md))
                            Text(
                                text = state.batchProcess.ifEmpty { loadingLabel },
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontFamily = LocalAppFonts.current.body,
                                ),
                            )
                        }
    },
    confirmButton = {
        TextButton(onClick = onCancelBatchChangeSource) { Text(text = stringResource(R.string.confirm)) }
    },
)
        }

        null -> Unit
    }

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
                        title = { Text(text = stringResource(R.string.bookshelf_management), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                        navigationIcon = {
                                        IconButton(onClick = onBackClick) {
                                            Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                                        }
                                    },
                        actions = {
                                        Box {
                                            IconButton(onClick = { groupMenuExpanded = true }) {
                                                Icon(imageVector = Icons.Outlined.FilterList, contentDescription = stringResource(R.string.group))
                                            }
                                            GroupMenu(
                                                expanded = groupMenuExpanded,
                                                groups = state.groups,
                                                onDismissRequest = { groupMenuExpanded = false },
                                                onGroupManageClick = onGroupManageClick,
                                                onGroupClick = onGroupChange,
                                            )
                                        }
                                        Box {
                                            IconButton(onClick = { overflowExpanded = true }) {
                                                Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more_menu))
                                            }
                                            OverflowMenu(
                                                expanded = overflowExpanded,
                                                openBookInfoByClickTitle = state.openBookInfoByClickTitle,
                                                onDismissRequest = { overflowExpanded = false },
                                                onExportAllUseBookSourceClick = onExportAllUseBookSourceClick,
                                                onToggleOpenBookInfoByClickTitle = onToggleOpenBookInfoByClickTitle,
                                            )
                                        }
                                    },
                    )
                AppSearchBar(
                    query = state.query,
                    onQueryChange = onQueryChange,
                    hint = stringResource(R.string.screen) + " • " + state.groupName,
                )
            }
        },
        bottomBar = {
            SelectActionBar(
                selectedCount = state.selectedCount,
                totalCount = state.books.size,
                onSelectAll = onSelectAll,
                onRevertSelection = onRevertSelection,
                mainActionText = stringResource(R.string.move_to_group),
                onMainAction = {
                    onSelectGroup(BookshelfManageRequest.MoveToGroup, 0)
                },
                menu = {
                    DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, onClick = onDeleteSelectionClick, colors = MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.error, leadingIconColor = MaterialTheme.colorScheme.error, trailingIconColor = MaterialTheme.colorScheme.error))
                    DropdownMenuItem(onClick = { onUpCanUpdate(true) }, text = { Text(text = stringResource(R.string.allow_update)) })
                    DropdownMenuItem(onClick = { onUpCanUpdate(false) }, text = { Text(text = stringResource(R.string.disable_update)) })
                    DropdownMenuItem(onClick = {
                            onSelectGroup(BookshelfManageRequest.AddToGroup, 0)
                        }, text = { Text(text = stringResource(R.string.add_to_group)) })
                    DropdownMenuItem(onClick = {
                            onSelectGroup(BookshelfManageRequest.RemoveFromGroup, 0)
                        }, text = { Text(text = stringResource(R.string.remove_group)) })
                    DropdownMenuItem(onClick = onChangeSourceClick, text = { Text(text = stringResource(R.string.change_source_batch)) })
                    DropdownMenuItem(onClick = onClearCache, text = { Text(text = stringResource(R.string.clear_cache)) })
                    DropdownMenuItem(onClick = onCheckSelectedInterval, text = { Text(text = stringResource(R.string.check_selected_interval)) })
                },
            )
        },
    ) { paddingValues ->
        Box(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
            LazyColumn(
                state = lazyListState,
                modifier = Modifier
                    .fillMaxSize()
                    // 起手区限定在行左侧 16~50dp，与旧版 setSlideArea(16, 50) 一致
                    .dragSelect(
                        state = lazyListState,
                        itemCount = { localRows.size },
                        isSelected = { index ->
                            val row = localRows.getOrNull(index)
                            row != null && row.bookUrl in state.selectedUrls
                        },
                        onSelectChange = { index, select ->
                            val row = localRows.getOrNull(index)
                            if (row != null) {
                                onSelectionChange(
                                    if (select) {
                                        state.selectedUrls + row.bookUrl
                                    } else {
                                        state.selectedUrls - row.bookUrl
                                    },
                                )
                            }
                        },
                        slideAreaStartDp = 16f,
                        slideAreaEndDp = 50f,
                        enabled = { !reorderableState.isAnyItemDragging },
                        onDragStateChange = { dragSelecting = it },
                    ),
                contentPadding = PaddingValues(bottom = navigationBarBottomInset),
            ) {
                items(localRows, key = { it.bookUrl }) { row ->
                    ReorderableItem(reorderableState, key = row.bookUrl) { isDragging ->
                        val dragModifier = Modifier
                            .zIndex(if (isDragging) 1f else 0f)
                            .then(
                                if (state.canDrag) {
                                    Modifier.longPressDraggableHandle()
                                } else {
                                    Modifier
                                },
                            )
                        BookManageRowItem(
                            row = row,
                            selected = row.bookUrl in state.selectedUrls,
                            selectEnabled = !dragSelecting,
                            openBookInfoByClickTitle = state.openBookInfoByClickTitle,
                            modifier = dragModifier,
                            onSelectToggle = {
                                onSelectionChange(
                                    if (row.bookUrl in state.selectedUrls) {
                                        state.selectedUrls - row.bookUrl
                                    } else {
                                        state.selectedUrls + row.bookUrl
                                    },
                                )
                            },
                            onOpenBook = { onOpenBook(row) },
                            onGroupClick = {
                                onRowGroupClick(row.bookUrl)
                                onSelectGroup(BookshelfManageRequest.ItemGroup, row.group)
                            },
                            onDeleteClick = { onDeleteBookClick(row) },
                        )
                    }
                }
            }
            if (localRows.isEmpty()) {
                run {
                    val emptyModifier: Modifier = Modifier.align(Alignment.Center)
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
            }
        }
    }
}

/** 顶栏分组菜单：分组管理 + 用户自定义分组列表（旧版是动态 SubMenu）。 */
@Composable
private fun GroupMenu(
    expanded: Boolean,
    groups: List<BookGroupRow>,
    onDismissRequest: () -> Unit,
    onGroupManageClick: () -> Unit,
    onGroupClick: (Long) -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismissRequest) {
        DropdownMenuItem(onClick = onGroupManageClick, text = { Text(text = stringResource(R.string.group_manage)) })
        val customGroups = groups.filter { it.groupId > 0 }
        if (customGroups.isNotEmpty()) {
            HorizontalDivider()
        }
        for (group in customGroups) {
            DropdownMenuItem(
                onClick = { onGroupClick(group.groupId) },
                // 分组名可能带 emoji；旧版给菜单项标题挂 CharSequence 灰阶 span，
                // Compose 侧改成把灰阶滤镜挂在这一行的 Modifier 上
                text = { Text(text = group.groupName, modifier = Modifier.eInkGrayscale()) },
            )
        }
    }
}

/** 顶栏溢出菜单：导出在用书源 + 「点书名进详情」开关。 */
@Composable
private fun OverflowMenu(
    expanded: Boolean,
    openBookInfoByClickTitle: Boolean,
    onDismissRequest: () -> Unit,
    onExportAllUseBookSourceClick: () -> Unit,
    onToggleOpenBookInfoByClickTitle: () -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismissRequest) {
        DropdownMenuItem(onClick = onExportAllUseBookSourceClick, text = { Text(text = stringResource(R.string.export_all_use_book_source)) })
        DropdownMenuItem(text = { Text(stringResource(R.string.open_book_info_by_click_title)) }, leadingIcon = { Checkbox(checked = openBookInfoByClickTitle, onCheckedChange = null) }, onClick = {  onToggleOpenBookInfoByClickTitle() })
    }
}

/**
 * 一行书：勾选框 + 封面 + 书名/作者 + 来源/分组 + 「分组」「删除」两个文字按钮。
 * 布局对应旧 `item_arrange_book.xml`，分隔线取代 `VerticalDivider`。
 */
@Composable
private fun BookManageRowItem(
    row: BookManageRow,
    selected: Boolean,
    selectEnabled: Boolean,
    openBookInfoByClickTitle: Boolean,
    onSelectToggle: () -> Unit,
    onOpenBook: () -> Unit,
    onGroupClick: () -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier,
) {

    val fonts = LocalAppFonts.current
    // 同上：文案先取好，别塞进 ifEmpty 的内联 lambda
    val noGroupLabel = stringResource(R.string.no_group)
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .clip(RoundedCornerShape(appRadius()))
                .clickable(
                    interactionSource = null,
                    indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                    enabled = selectEnabled,
                    onClick = onSelectToggle,
                )
                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = selected, onCheckedChange = { onSelectToggle() })
            Spacer(modifier = Modifier.width(AppSpacing.sm))
            AppBookCover(
                name = row.coverName,
                author = row.coverAuthor,
                coverPath = row.coverPath,
                galleryIdentity = row.bookUrl,
                contentDescription = stringResource(R.string.img_cover),
                sourceOrigin = row.coverOrigin,
                modifier = Modifier.width(44.dp).height(60.dp),
            )
            Spacer(modifier = Modifier.width(AppSpacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.name,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontFamily = fonts.body,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (openBookInfoByClickTitle) {
                        Modifier
                            .clip(RoundedCornerShape(appRadius()))
                            .clickable(
                                interactionSource = null,
                                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                                onClick = onOpenBook,
                            )
                    } else {
                        Modifier
                    },
                )
                if (row.author.isNotEmpty()) {
                    Text(
                        text = row.author,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = fonts.body,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = row.originLabel,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = fonts.body,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(modifier = Modifier.width(AppSpacing.sm))
                    Text(
                        text = row.groupLabel.ifEmpty { noGroupLabel },
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = fonts.body,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    RowTextAction(
                        text = stringResource(R.string.group),
                        onClick = onGroupClick,
                    )
                    RowTextAction(
                        text = stringResource(R.string.delete),
                        color = MaterialTheme.colorScheme.error,
                        onClick = onDeleteClick,
                    )
                }
            }
        }
        HorizontalDivider()
    }
}

/** 行尾文字按钮：旧版是带 selectableItemBackground 的 StrokeTextView，位置保持一致。 */
@Composable
private fun RowTextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: androidx.compose.ui.graphics.Color? = null,
) {

    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall.copy(
            color = color ?: MaterialTheme.colorScheme.onSurfaceVariant,
            fontFamily = LocalAppFonts.current.body,
        ),
        maxLines = 1,
        modifier = modifier
            .clip(RoundedCornerShape(appRadius()))
            .clickable(
                interactionSource = null,
                indication = ripple(color = color ?: MaterialTheme.colorScheme.onSurfaceVariant),
                onClick = onClick,
            )
            .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.sm),
    )
}
