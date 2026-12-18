@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package io.legado.app.ui.book.storage

import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import io.legado.app.R
import io.legado.app.ui.book.storage.components.BatchActionButton
import io.legado.app.ui.book.storage.components.CacheBatchBar
import io.legado.app.ui.book.storage.components.CacheChapterDialog
import io.legado.app.ui.book.storage.components.CacheItemCard
import io.legado.app.ui.book.storage.components.CacheManageBookCard
import io.legado.app.ui.book.storage.components.CacheSummaryCard
import io.legado.app.ui.book.storage.components.ClearAllConfirmDialog
import io.legado.app.ui.book.storage.components.ClearConfirmDialog
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.widget.components.AppSearchBar
import io.legado.app.ui.widget.components.VerticalScrollbar
import io.legado.app.ui.widget.components.navigationBarBottomInset
import io.legado.app.ui.shwidget.ConfirmDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.TopAppBarDefaults

/**
 * 缓存管理页
 *
 * 结构对齐参考分支的"缓存管理"：顶部五个分类（书籍/音频/视频/漫画/统计），
 * 前四类按书列出缓存并可对单章/整本做缓存、删除、上传、"使用缓存"，
 * 统计页沿用本项目原有的按缓存类型清点能力（[StorageManageViewModel]）。
 */
@Composable
fun CacheManageScreen(
    cacheViewModel: CacheManageViewModel,
    storageViewModel: StorageManageViewModel,
    onBackClick: () -> Unit,
    onOpenPath: (String) -> Unit,
    onEvent: (CacheManageEvent) -> Unit,
) {
    val state by cacheViewModel.uiState.collectAsStateWithLifecycle()
    val storageItems by storageViewModel.cacheItems.collectAsStateWithLifecycle()
    val storageTotalSize by storageViewModel.totalSize.collectAsStateWithLifecycle()
    val storageState by storageViewModel.uiState.collectAsStateWithLifecycle()
    val storageDialog by storageViewModel.dialog.collectAsStateWithLifecycle()

    var showStats by rememberSaveable { mutableStateOf(false) }
    val bookListState = rememberLazyListState()
    val statsListState = rememberLazyListState()
    val tabs = listOf(
        CacheManageMode.BOOK,
        CacheManageMode.AUDIO,
        CacheManageMode.VIDEO,
        CacheManageMode.MANGA,
        null,
    )

    // 一次性事件（提示、"用缓存打开章节"）交给 Activity 执行平台操作
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, cacheViewModel) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            cacheViewModel.events.collect(onEvent)
        }
    }

    val hasDialog = state.chapterDialog != null || state.confirm != null || storageDialog != null
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    DisposableEffect(hasDialog, backDispatcher) {
        val callback = object : OnBackPressedCallback(hasDialog) {
            override fun handleOnBackPressed() {
                when {
                    state.chapterDialog != null -> cacheViewModel.dismissChapterDialog()
                    state.confirm != null -> cacheViewModel.dismissConfirm()
                    else -> storageViewModel.dismissDialog()
                }
            }
        }
        backDispatcher?.addCallback(callback)
        onDispose { callback.remove() }
    }

    LaunchedEffect(showStats) {
        if (showStats) storageViewModel.loadCacheInfo()
    }

    // 统计页清了缓存就作废按书列表里算好的概况（否则切回分类还是删除前的数字）。
    // 等清理状态落地再作废：清理是异步的，抢在删除完成前作废会立刻又算到删除前的值
    LaunchedEffect(storageState) {
        if (storageState !is StorageUiState.Clearing) cacheViewModel.invalidateCacheInfo()
    }

    state.chapterDialog?.let { dialog ->
        CacheChapterDialog(
            state = dialog,
            onDismiss = cacheViewModel::dismissChapterDialog,
            onSearch = cacheViewModel::searchChapters,
            onFilterChange = cacheViewModel::switchChapterFilter,
            onChapterClick = { item ->
                if (dialog.selectionMode) {
                    cacheViewModel.toggleChapterSelection(item.chapter)
                } else {
                    cacheViewModel.openCachedChapter(dialog.book, item.chapter)
                }
            },
            onChapterLongClick = { item ->
                cacheViewModel.toggleChapterSelection(item.chapter)
            },
            onSelectAll = cacheViewModel::selectAllVisibleChapters,
            onClearSelection = cacheViewModel::clearChapterSelection,
            onCacheSelected = cacheViewModel::cacheSelectedChapters,
            onDeleteSelected = cacheViewModel::deleteSelectedChapters,
        )
    }

    when (val confirm = state.confirm) {
        is CacheManageConfirm.DeleteChapters -> ConfirmDialog(
            title = stringResource(R.string.delete),
            text = stringResource(
                R.string.cache_manage_delete_selected_confirm,
                confirm.chapters.size,
            ),
            confirmText = stringResource(R.string.confirm),
            destructive = true,
            onConfirm = cacheViewModel::confirmAction,
            onDismissRequest = cacheViewModel::dismissConfirm,
        )
        is CacheManageConfirm.DeleteBook -> ConfirmDialog(
            title = stringResource(R.string.delete),
            text = stringResource(
                R.string.cache_manage_delete_book_confirm,
                confirm.book.name,
            ),
            confirmText = stringResource(R.string.confirm),
            destructive = true,
            onConfirm = cacheViewModel::confirmAction,
            onDismissRequest = cacheViewModel::dismissConfirm,
        )
        is CacheManageConfirm.DeleteAll -> ConfirmDialog(
            title = stringResource(R.string.delete),
            text = stringResource(
                R.string.cache_manage_delete_all_confirm,
                confirm.books.size,
            ),
            confirmText = stringResource(R.string.confirm),
            destructive = true,
            onConfirm = cacheViewModel::confirmAction,
            onDismissRequest = cacheViewModel::dismissConfirm,
        )
        null -> Unit
    }

    when (val dialog = storageDialog) {
        is StorageDialogState.ClearConfirm -> ClearConfirmDialog(
            targetName = dialog.detailId ?: storageViewModel.getCacheName(dialog.cacheType),
            onConfirm = {
                storageViewModel.clearCache(dialog.cacheType, dialog.detailId)
                storageViewModel.dismissDialog()
            },
            onDismiss = { storageViewModel.dismissDialog() },
        )
        is StorageDialogState.ClearAll -> ClearAllConfirmDialog(
            onConfirm = {
                storageViewModel.clearAllCache()
                storageViewModel.dismissDialog()
            },
            onDismiss = { storageViewModel.dismissDialog() },
        )
        null -> Unit
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    title = { Text(text = stringResource(R.string.cache_manage_title), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                    navigationIcon = {
                        IconButton(onClick = onBackClick) {
                            Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                        }
                    },
                    actions = {
                                if (state.working) {
                                    CircularProgressIndicator(modifier = Modifier.padding(end = AppDimens.manageRowSpacing).size(AppIcons.md))
                                }
                                if (!showStats) {
                                    // 搜索当前分类的书籍：命中条件是书名/作者/书源
                                    IconButton(onClick = { cacheViewModel.switchSearching(!state.searching) }) {
                                        Icon(imageVector = if (state.searching) {
                                                Icons.Outlined.Close
                                            } else {
                                                Icons.Outlined.Search
                                            }, contentDescription = stringResource(R.string.action_search))
                                    }
                                }
                                IconButton(onClick = {
                                        if (showStats) {
                                            storageViewModel.loadCacheInfo()
                                        } else {
                                            cacheViewModel.load()
                                        }
                                    }) {
                                    Icon(imageVector = Icons.Outlined.Refresh, contentDescription = stringResource(R.string.refresh))
                                }
                                if (!showStats) {
                                    // 与底部批量栏同门槛：明细还没算完时 cachedCount 还是 0，点了只会提示"没有可删的"
                                    IconButton(onClick = cacheViewModel::requestDeleteAll, enabled = state.items.any { it.cachedCount > 0 } && !state.working,) {
                                        Icon(imageVector = Icons.Outlined.Delete, contentDescription = stringResource(R.string.cache_manage_delete_all))
                                    }
                                }
                            },
                )
        },
        bottomBar = {
            if (!showStats) {
                CacheBatchBar(
                    enabled = state.items.any { it.cachedCount > 0 } && !state.working,
                    onUploadAll = cacheViewModel::uploadAllCaches,
                    onDeleteAll = cacheViewModel::requestDeleteAll,
                )
            }
        },
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
        ) {
            // 五个分类走的等权分段控件；null 表示末尾的「统计」页
            val tabLabels = tabs.map { tab ->
                if (tab == null) {
                    stringResource(R.string.cache_manage_stats)
                } else {
                    stringResource(tab.titleRes)
                }
            }
            PrimaryScrollableTabRow(
                selectedTabIndex = if (showStats) tabs.lastIndex else state.mode.ordinal,
                // 上下各 10dp（与下载管理 / 编辑配色页同口径）；水平仍跟本页卡片走 16dp。
                // Tab 的 bottom 已承担与下方内容的区段间隔，两个列表的 contentPadding(top)
                // 就归 0，否则同一条缝会叠成 10+12dp。
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = AppDimens.screenPadding,
                        vertical = AppDimens.manageTabTopPadding,
                    ),
                edgePadding = 0.dp,
            ) {
                tabLabels.forEachIndexed { index, label ->
                    Tab(
                        selected = index == (if (showStats) tabs.lastIndex else state.mode.ordinal),
                        onClick = {
                            val tab = tabs[index]
                            if (tab == null) {
                                showStats = true
                            } else {
                                showStats = false
                                cacheViewModel.switchMode(tab)
                            }
                        },
                        text = { Text(text = label, maxLines = 1) },
                    )
                }
            }
            if (state.searching && !showStats) {
                AppSearchBar(
                    query = state.searchKey,
                    onQueryChange = cacheViewModel::setSearchKey,
                    hint = stringResource(R.string.action_search),
                )
            }
            if (showStats) {
                StorageStatsTab(
                    items = storageItems,
                    totalSize = storageTotalSize,
                    state = storageState,
                    listState = statsListState,
                    onExpand = { storageViewModel.toggleExpand(CacheType.valueOf(it.id)) },
                    onClear = { storageViewModel.requestClear(CacheType.valueOf(it.id)) },
                    onDetailClear = { id, detailId ->
                        storageViewModel.requestClear(CacheType.valueOf(id), detailId)
                    },
                    onOpenPath = onOpenPath,
                    onRetry = { storageViewModel.loadCacheInfo() },
                    onClearAll = { storageViewModel.requestClearAll() },
                )
            } else {
                CacheBookList(
                    state = state,
                    listState = bookListState,
                    onOpenChapters = cacheViewModel::openChapterDialog,
                    onUpload = cacheViewModel::uploadBookCache,
                    onUseCache = cacheViewModel::requestRestoreToBookshelf,
                    onDelete = cacheViewModel::requestDeleteBookCache,
                    onRetry = { cacheViewModel.load() },
                )
            }
        }
    }
}

@Composable
private fun CacheBookList(
    state: CacheManageUiState,
    listState: LazyListState,
    onOpenChapters: (CacheBookItem) -> Unit,
    onUpload: (CacheBookItem) -> Unit,
    onUseCache: (CacheBookItem) -> Unit,
    onDelete: (CacheBookItem) -> Unit,
    onRetry: () -> Unit,
) {

    when {
        state.error != null -> Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            run {
                val emptyModifier: Modifier = Modifier
                val emptyIcon: (@Composable () -> Unit)? = {
                    Icon(imageVector = Icons.Outlined.ErrorOutline, contentDescription = null, modifier = Modifier.size(AppDimens.emptyStateIconSize), tint = MaterialTheme.colorScheme.error)
                }
                val emptyTitle: String? = state.error
                val emptyDescription: String? = null
                val emptyTitleColor: Color? = MaterialTheme.colorScheme.error
                val emptyActions: (@Composable () -> Unit)? = {
                    OutlinedButton(onClick = onRetry, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.retry)) }
                }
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
        state.loading && state.items.isEmpty() -> Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(modifier = Modifier.size(AppIcons.lg))
        }
        state.items.isEmpty() -> Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            run {
                val emptyModifier: Modifier = Modifier
                val emptyIcon: (@Composable () -> Unit)? = null
                val emptyTitle: String? = if (state.searchKey.isNotBlank()) {
                    stringResource(R.string.cache_manage_search_empty)
                } else {
                    stringResource(
                        R.string.cache_manage_empty,
                        stringResource(state.mode.titleRes),
                    )
                }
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
        else -> Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    // Tab 的 bottom(10dp) 已承担与首卡的区段间隔，列表 top 归 0，
                    // 否则同一条缝会叠成 10+12dp；底部只加导航栏 inset。
                    bottom = navigationBarBottomInset,
                    start = AppDimens.screenPadding,
                    end = AppDimens.screenPadding,
                ),
                verticalArrangement = Arrangement.spacedBy(AppDimens.cardSpacing),
            ) {
                items(state.items, key = { it.book.bookUrl }) { item ->
                    CacheManageBookCard(
                        item = item,
                        onOpenChapters = { onOpenChapters(item) },
                        onUpload = { onUpload(item) },
                        onUseCache = { onUseCache(item) },
                        onDelete = { onDelete(item) },
                    )
                }
            }
            VerticalScrollbar(
                state = listState,
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
    }
}

/**
 * 统计页：沿用原有按缓存类型清点的实现，含明细与"打开路径"
 */
@Composable
private fun StorageStatsTab(
    items: List<CacheItem>,
    totalSize: Long,
    state: StorageUiState,
    listState: LazyListState,
    onExpand: (CacheItem) -> Unit,
    onClear: (CacheItem) -> Unit,
    onDetailClear: (String, String) -> Unit,
    onOpenPath: (String) -> Unit,
    onRetry: () -> Unit,
    onClearAll: () -> Unit,
) {

    when (state) {
        is StorageUiState.Clearing -> Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            run {
                val emptyModifier: Modifier = Modifier
                val emptyIcon: (@Composable () -> Unit)? = { CircularProgressIndicator(modifier = Modifier.size(AppIcons.lg)) }
                val emptyTitle: String? = stringResource(R.string.storage_clearing, state.target)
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
        is StorageUiState.Error -> Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            run {
                val emptyModifier: Modifier = Modifier
                val emptyIcon: (@Composable () -> Unit)? = {
                    Icon(imageVector = Icons.Outlined.ErrorOutline, contentDescription = null, modifier = Modifier.size(AppDimens.emptyStateIconSize), tint = MaterialTheme.colorScheme.error)
                }
                val emptyTitle: String? = state.message
                val emptyDescription: String? = null
                val emptyTitleColor: Color? = MaterialTheme.colorScheme.error
                val emptyActions: (@Composable () -> Unit)? = {
                    OutlinedButton(onClick = onRetry, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.retry)) }
                }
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
        else -> Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    // Tab 的 bottom(10dp) 已承担与首卡的区段间隔，列表 top 归 0，
                    // 否则同一条缝会叠成 10+12dp；底部只加导航栏 inset。
                    bottom = navigationBarBottomInset,
                    start = AppDimens.screenPadding,
                    end = AppDimens.screenPadding,
                ),
                verticalArrangement = Arrangement.spacedBy(AppDimens.cardSpacing),
            ) {
                item {
                    CacheSummaryCard(
                        totalSize = totalSize,
                        itemCount = items.size,
                    )
                }
                items(items, key = { it.id }) { item ->
                    CacheItemCard(
                        item = item,
                        onExpandClick = { onExpand(item) },
                        onClearClick = { onClear(item) },
                        onDetailClearClick = { detailId -> onDetailClear(item.id, detailId) },
                        onOpenPathClick = onOpenPath,
                    )
                }
                item {
                    BatchActionButton(
                        text = stringResource(R.string.storage_clear_all),
                        onClick = onClearAll,
                    )
                }
            }
            VerticalScrollbar(
                state = listState,
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
    }
}
