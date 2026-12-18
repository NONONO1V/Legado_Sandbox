@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.book.readRecord
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import io.legado.app.ui.theme.appRadius
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.legado.app.R
import io.legado.app.data.entities.readRecord.ReadRecord
import io.legado.app.data.entities.readRecord.ReadRecordDetail
import io.legado.app.data.entities.readRecord.ReadRecordSession
import io.legado.app.help.config.AppConfig
import io.legado.app.help.glide.ImageLoader
import io.legado.app.ui.book.readRecord.components.HeatmapCalendarBottomSheet
import io.legado.app.ui.book.readRecord.components.HeatmapMode
import io.legado.app.ui.book.readRecord.components.SummaryCard
import io.legado.app.ui.widget.components.BookCoverPlaceholder
import androidx.compose.material3.ripple
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.widget.components.AppSearchBar
import io.legado.app.ui.widget.components.navigationBarBottomInset
import io.legado.app.ui.widget.components.swipe.SwipeActionContainer
import io.legado.app.ui.widget.components.swipe.rememberSwipeDeleteAction
import io.legado.app.utils.formatReadDuration
import com.bumptech.glide.request.target.CustomTarget
import com.bumptech.glide.request.transition.Transition
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.List
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.MergeType
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.TopAppBarDefaults

@Composable
fun ReadRecordScreen(
    viewModel: ReadRecordViewModel = viewModel(),
    onBackClick: () -> Unit,
    onBookClick: (String, String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val displayMode by viewModel.displayMode.collectAsStateWithLifecycle()
    val enableReadRecord by viewModel.enableReadRecord.collectAsStateWithLifecycle()
    var showSearch by remember { mutableStateOf(false) }
    var showCalendar by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var heatmapMode by remember { mutableStateOf(HeatmapMode.TIME) }
    val listState = rememberLazyListState()

    var showDeleteConfirm by remember { mutableStateOf(false) }
    var pendingDeleteAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var skipDeleteConfirm by remember { mutableStateOf(false) }

    var showMergeDialog by remember { mutableStateOf(false) }
    var selectedRecord by remember { mutableStateOf<ReadRecord?>(null) }
    var showMergeAllDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current

    if (showDeleteConfirm && pendingDeleteAction != null) {
        AlertDialog(
    onDismissRequest = {
                showDeleteConfirm = false
                pendingDeleteAction = null
            },
    title = {
        Text(text = stringResource(R.string.rr_confirm_delete), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {

                    Text(
                        text = stringResource(R.string.rr_confirm_delete_msg),
                        style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                    )
                    Row(
                        modifier = Modifier.padding(top = AppSpacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = skipDeleteConfirm, onCheckedChange = { skipDeleteConfirm = it })
                        Spacer(modifier = Modifier.width(AppSpacing.sm))
                        Text(
                            text = stringResource(R.string.rr_dont_show_again),
                            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                        )
                    }
    },
    dismissButton = {
        TextButton(onClick = {
                                showDeleteConfirm = false
                                pendingDeleteAction = null
                            }) { Text(text = stringResource(R.string.cancel)) }
    },
    confirmButton = {
        Button(onClick = {
                                pendingDeleteAction?.invoke()
                                showDeleteConfirm = false
                                pendingDeleteAction = null
                            }) { Text(text = stringResource(R.string.delete)) }
    },
)
    }

    if (showMergeDialog && selectedRecord != null) {
        val candidates = produceState(initialValue = emptyList<ReadRecord>()) {
            value = viewModel.getMergeCandidates(selectedRecord!!)
        }.value

        AlertDialog(
    onDismissRequest = { showMergeDialog = false },
    title = {
        Text(text = stringResource(R.string.rr_merge_same_name), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {

                    if (candidates.isEmpty()) {
                        Text(
                            text = stringResource(R.string.rr_no_merge_candidates),
                            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.rr_select_merge_target, selectedRecord!!.bookName),
                            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                        )
                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                        // 同名书可能很多，候选列表自身限高滚动，避免撑破弹窗高度
                        Column(
                            modifier = Modifier
                                .heightIn(max = AppDimens.readRecordMergeCandidatesMaxHeight)
                                .verticalScroll(rememberScrollState()),
                        ) {
                            candidates.forEach { record ->
                                Text(
                                    text = "· ${record.bookName} - ${record.bookAuthor.ifBlank { stringResource(R.string.rr_unknown_author) }}",
                                    style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                                    modifier = Modifier.padding(vertical = AppSpacing.xxs),
                                )
                            }
                        }
                    }
    },
    dismissButton = {
        TextButton(onClick = { showMergeDialog = false }) { Text(text = stringResource(R.string.cancel)) }
    },
    confirmButton = {
        Button(onClick = {
                                viewModel.mergeReadRecords(selectedRecord!!, candidates)
                                showMergeDialog = false
                            }, enabled = candidates.isNotEmpty()) { Text(text = stringResource(R.string.rr_merge)) }
    },
)
    }

    if (showMergeAllDialog) {
                AlertDialog(
            onDismissRequest = { showMergeAllDialog = false },
            title = { Text(text = stringResource(R.string.rr_merge_all_same_name)) },
            text = { Text(text = stringResource(R.string.rr_merge_all_confirm)) },
            confirmButton = {
                TextButton(
                    onClick = {
                            viewModel.mergeAllSameNameRecords { mergedCount ->
                            android.widget.Toast.makeText(
                            context,
                            if (mergedCount > 0) {
                            context.getString(R.string.rr_merge_all_done, mergedCount)
                            } else {
                            context.getString(R.string.rr_merge_all_none)
                            },
                            android.widget.Toast.LENGTH_SHORT,
                            ).show()
                            }
                            showMergeAllDialog = false
                            },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Text(text = stringResource(R.string.rr_merge))
                }
            },
            dismissButton = {
                TextButton(onClick = { showMergeAllDialog = false }) {
                    Text(text = stringResource(R.string.cancel))
                }
            },
        )
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            if (state.isSelectionMode) {
                // 选择态与详情页统一走原生顶栏：返回图标换成关闭，
                // 标题显示已选条数，操作区在顶栏内（与回收站等页同一口径）
                TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        ),
                        title = { Text(text = stringResource(R.string.rr_selected_items, state.selectedRecords.size), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                        navigationIcon = {
                            IconButton(onClick = { viewModel.exitSelectionMode() }) {
                                Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.rr_cancel_selection))
                            }
                        },
                        actions = {
                                        IconButton(onClick = { viewModel.selectAllRecords(displayMode) }) {
                                            Icon(imageVector = Icons.Outlined.Checklist, contentDescription = stringResource(R.string.select_all))
                                        }
                                        IconButton(onClick = {
                                            if (state.selectedRecords.isNotEmpty()) {
                                                pendingDeleteAction = { viewModel.deleteSelectedRecords() }
                                                showDeleteConfirm = true
                                            }
                                        }) {
                                            Icon(imageVector = Icons.Outlined.Delete, contentDescription = stringResource(R.string.rr_delete_selected))
                                        }
                                    },
                    )
            } else {
                TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        ),
                        title = { Column {
                                    Text(text = stringResource(R.string.read_record), style = MaterialTheme.typography.titleLarge, maxLines = 1)
                                    Text(text = when (displayMode) {
                                        DisplayMode.AGGREGATE -> stringResource(R.string.rr_aggregate_view)
                                        DisplayMode.TIMELINE -> stringResource(R.string.rr_timeline_view)
                                        DisplayMode.LATEST -> stringResource(R.string.rr_latest_read)
                                        DisplayMode.READ_TIME -> stringResource(R.string.rr_read_duration)
                                    }, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                } },
                        navigationIcon = {
                            IconButton(onClick = onBackClick) {
                                Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                            }
                        },
                        actions = {
                                        IconButton(onClick = { showSearch = !showSearch }) {
                                            Icon(imageVector = Icons.Outlined.Search, contentDescription = stringResource(R.string.search))
                                        }
                                        IconButton(onClick = { showCalendar = true }) {
                                            Icon(imageVector = Icons.Outlined.CalendarMonth, contentDescription = stringResource(R.string.rr_calendar))
                                        }
                                        IconButton(onClick = {
                                            viewModel.setDisplayMode(
                                                when (displayMode) {
                                                    DisplayMode.AGGREGATE -> DisplayMode.TIMELINE
                                                    DisplayMode.TIMELINE -> DisplayMode.LATEST
                                                    DisplayMode.LATEST -> DisplayMode.READ_TIME
                                                    DisplayMode.READ_TIME -> DisplayMode.AGGREGATE
                                                },
                                            )
                                        }) {
                                            Icon(imageVector = when (displayMode) {
                                                    DisplayMode.AGGREGATE -> Icons.Outlined.Timeline
                                                    DisplayMode.TIMELINE -> Icons.Outlined.List
                                                    DisplayMode.LATEST -> Icons.Outlined.AutoAwesome
                                                    DisplayMode.READ_TIME -> Icons.Outlined.Schedule
                                                },
                                                contentDescription = stringResource(R.string.rr_switch_view),)
                                        }
                                        Box {
                                            IconButton(onClick = { showOverflowMenu = true }) {
                                                Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more_menu))
                                            }
                                            DropdownMenu(expanded = showOverflowMenu, onDismissRequest = { showOverflowMenu = false }) {
                                                DropdownMenuItem(text = { Text(if (enableReadRecord) {
                                                        stringResource(R.string.rr_close_record)
                                                    } else {
                                                        stringResource(R.string.rr_open_record)
                                                    }) }, leadingIcon = {
                                                        Icon(imageVector = if (enableReadRecord) {
                                                                Icons.Outlined.VisibilityOff
                                                            } else {
                                                                Icons.Outlined.Visibility
                                                            }, contentDescription = null)
                                                    }, onClick = {
                                                        viewModel.setEnableReadRecord(!enableReadRecord)
                                                        showOverflowMenu = false
                                                    })
                                                HorizontalDivider()
                                                DropdownMenuItem(text = { Text(stringResource(R.string.rr_merge_all_same_name)) }, leadingIcon = {
                                                        Icon(imageVector = Icons.Outlined.MergeType, contentDescription = null)
                                                    }, onClick = {
                                                        showOverflowMenu = false
                                                        showMergeAllDialog = true
                                                    })
                                            }
                                        }
                                    },
                    )
            }
        },
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
        ) {
            AnimatedVisibility(visible = showSearch) {
                // 搜索框外边距由 AppSearchBar 自己承担，这里不要再补 padding
                AppSearchBar(
                    query = state.searchKey.orEmpty(),
                    onQueryChange = { viewModel.setSearchKey(it) },
                    hint = stringResource(R.string.rr_search_books),
                )
            }

            if (state.isLoading) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            } else if (
                (displayMode == DisplayMode.AGGREGATE && state.groupedRecords.isEmpty()) ||
                (displayMode == DisplayMode.TIMELINE && state.timelineRecords.isEmpty()) ||
                (displayMode == DisplayMode.LATEST && state.latestRecords.isEmpty()) ||
                (displayMode == DisplayMode.READ_TIME && state.readTimeRecords.isEmpty())
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    run {
                        val emptyModifier: Modifier = Modifier
                        val emptyIcon: (@Composable () -> Unit)? = {
                            Icon(imageVector = Icons.Outlined.MenuBook, contentDescription = null, modifier = Modifier.size(AppDimens.emptyStateIconSize), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        val emptyTitle: String? = stringResource(R.string.rr_no_records)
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
                    state = listState,
                    // 底部留白与书源/替换/字典/txt/书签五个管理页同口径：只加导航栏 inset，
                    // 行间距由各行自己的 vertical padding 承担，不再叠 8dp
                    contentPadding = PaddingValues(bottom = navigationBarBottomInset),
                ) {
                    item {
                        SummaryCard(
                            totalReadTime = state.totalReadTime,
                            todayReadTime = state.todayReadTime,
                            monthReadTime = state.monthReadTime,
                            activeDays = state.activeDays,
                            currentStreak = state.currentStreak,
                            longestStreak = state.longestStreak,
                            bookCount = state.latestRecords.size,
                        )
                    }

                    RecordListContent(
                        displayMode = displayMode,
                        state = state,
                        viewModel = viewModel,
                        onBookClick = onBookClick,
                        onConfirmDelete = { action ->
                            if (skipDeleteConfirm) {
                                action()
                            } else {
                                pendingDeleteAction = action
                                showDeleteConfirm = true
                            }
                        },
                        onMergeClick = { record ->
                            selectedRecord = record
                            showMergeDialog = true
                        },
                    )
                }
            }

            // Timeline 模式：滚动接近底部时自动加载更多
            val shouldLoadMore = remember {
                derivedStateOf {
                    displayMode == DisplayMode.TIMELINE &&
                        state.timelineHasMore &&
                        !state.timelineLoadingMore &&
                        listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index != null &&
                        listState.layoutInfo.visibleItemsInfo.lastOrNull()!!.index >=
                        listState.layoutInfo.totalItemsCount - 5
                }
            }
            LaunchedEffect(shouldLoadMore.value) {
                if (shouldLoadMore.value) {
                    viewModel.loadMoreTimelineSessions()
                }
            }
        }
    }

    if (showCalendar) {
        HeatmapCalendarBottomSheet(
            dailyReadCounts = state.dailyReadCounts,
            dailyReadTimes = state.dailyReadTimes,
            currentMode = heatmapMode,
            selectedDate = state.selectedDate,
            onDateSelected = { viewModel.setSelectedDate(it) },
            onModeChanged = { heatmapMode = it },
            onDismiss = { showCalendar = false },
        )
    }
}

@Composable
private fun BookCoverImage(
    bookName: String,
    bookAuthor: String,
    viewModel: ReadRecordViewModel,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val contextProvider = rememberUpdatedState(context)
    val viewModelProvider = rememberUpdatedState(viewModel)
    var coverBitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(bookName, bookAuthor) {
        val vm = viewModelProvider.value
        val ctx = contextProvider.value
        val coverPath = vm.getBookCover(bookName, bookAuthor)
        coverBitmap = loadReadRecordCoverBitmap(ctx, coverPath)
            ?: loadReadRecordCoverBitmap(ctx, vm.getConfiguredDefaultCover())
    }

    // 封面圆角走书籍封面专用槽位（对齐 View 版 CoverImageView），不跟卡片圆角
    val shape = RoundedCornerShape(AppDimens.bookCoverCornerRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            // 封面阴影：独立开关 bookCoverShadow 控制，强度固定 4dp（M3 常规 elevation）
            .then(
                if (AppConfig.bookCoverShadow) {
                    Modifier.shadow(4.dp, shape)
                } else {
                    Modifier
                },
            ),
    ) {
        if (coverBitmap != null) {
            androidx.compose.foundation.Image(
                bitmap = coverBitmap!!.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            BookCoverPlaceholder(
                name = bookName,
                author = bookAuthor,
                modifier = Modifier.fillMaxSize(),
                cornerRadius = AppDimens.bookCoverCornerRadius,
            )
        }
    }
}

private suspend fun loadReadRecordCoverBitmap(context: android.content.Context, coverPath: String?): Bitmap? {
    if (coverPath.isNullOrBlank()) return null
    // 在协程仍存活时（页面未销毁）先取得 RequestManager，取消时复用；
    // 若在 invokeOnCancellation 里调用 Glide.with(context)，页面可能已 destroy，
    // Glide 会抛 "You cannot start a load for a destroyed activity" 导致整个应用崩溃
    val requestManager = com.bumptech.glide.Glide.with(context)
    return suspendCancellableCoroutine<Bitmap?> { cont ->
        // Glide 不保证回调顺序，onResourceReady 和 onLoadFailed 可能被先后调用
        // （Activity 从后台恢复时 Glide 会重新调度资源），
        // 用 AtomicBoolean 保证 resume 只执行一次，避免 "Already resumed" 崩溃
        val resumed = java.util.concurrent.atomic.AtomicBoolean(false)
        val target = object : CustomTarget<Bitmap>() {
            override fun onResourceReady(resource: Bitmap, transition: Transition<in Bitmap>?) {
                if (resumed.compareAndSet(false, true) && cont.isActive) {
                    cont.resume(resource)
                }
            }

            override fun onLoadCleared(placeholder: Drawable?) {
                // 无需清理，Bitmap 由 UI 持有
            }

            override fun onLoadFailed(errorDrawable: Drawable?) {
                if (resumed.compareAndSet(false, true) && cont.isActive) {
                    cont.resume(null)
                }
            }
        }
        cont.invokeOnCancellation {
            // 取消回调可能发生在 Activity 销毁流程中，必须吞掉一切异常，
            // 否则会以 CompletionHandlerException 的形式击杀进程
            runCatching { requestManager.clear(target) }
        }
        ImageLoader.loadBitmap(context, coverPath)
            .into(target)
    }
}

@Suppress("UNUSED_PARAMETER")
private fun LazyListScope.RecordListContent(
    displayMode: DisplayMode,
    state: ReadRecordUiState,
    viewModel: ReadRecordViewModel,
    onBookClick: (String, String) -> Unit,
    onConfirmDelete: (() -> Unit) -> Unit,
    onMergeClick: (ReadRecord) -> Unit,
) {
    when (displayMode) {
        DisplayMode.AGGREGATE -> {
            // groupedRecords 已在 ViewModel 中按日期降序、组内按 readTime 降序排好
            state.groupedRecords.forEach { (date, details) ->
                item(key = "header_$date") {
                    DateHeader(date = date, totalDuration = details.sumOf { it.readTime })
                }
                items(items = details, key = { detailRecordKey(date, it) }) { detail ->
                    RecordDetailItem(
                        detail = detail,
                        viewModel = viewModel,
                        isSelectionMode = state.isSelectionMode,
                        isSelected = viewModel.isSelected(detail),
                        onClick = {
                            if (state.isSelectionMode) {
                                viewModel.toggleRecordSelection(detail)
                            } else {
                                onBookClick(detail.bookName, detail.bookAuthor)
                            }
                        },
                        onLongClick = {
                            if (!state.isSelectionMode) {
                                viewModel.enterSelectionMode(detail)
                            }
                        },
                        onDelete = { onConfirmDelete { viewModel.deleteDetail(detail) } },
                    )
                }
            }
        }
        DisplayMode.TIMELINE -> {
            state.timelineRecords.forEach { (date, sessions) ->
                item(key = "timeline_header_$date") {
                    TimelineDateHeader(
                        date = date,
                        totalDuration = state.dailyReadTimes[
                            LocalDate.parse(date, DateTimeFormatter.ISO_LOCAL_DATE),
                        ] ?: 0L,
                    )
                }
                sessions.forEachIndexed { index, session ->
                    item(key = "timeline_item_$date|${session.id}") {
                        TimelineSessionView(
                            session = session,
                            isLast = index == sessions.size - 1,
                            viewModel = viewModel,
                            isSelectionMode = state.isSelectionMode,
                            isSelected = viewModel.isSelected(session),
                            onClick = {
                                if (state.isSelectionMode) {
                                    viewModel.toggleRecordSelection(session)
                                } else {
                                    onBookClick(session.bookName, session.bookAuthor)
                                }
                            },
                            onLongClick = {
                                if (!state.isSelectionMode) {
                                    viewModel.enterSelectionMode(session)
                                }
                            },
                            onDelete = { onConfirmDelete { viewModel.deleteSession(session) } },
                        )
                    }
                }
            }
            // 分页加载指示器
            if (state.timelineLoadingMore) {
                item(key = "timeline_loading_more") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppSpacing.lg),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(AppIcons.lg))
                    }
                }
            }
        }
        DisplayMode.LATEST -> {
            items(items = state.latestRecords, key = { latestRecordKey(it) }) { record ->
                LatestRecordItem(
                    record = record,
                    viewModel = viewModel,
                    isSelectionMode = state.isSelectionMode,
                    isSelected = viewModel.isSelected(record),
                    onClick = {
                        if (state.isSelectionMode) {
                            viewModel.toggleRecordSelection(record)
                        } else {
                            onBookClick(record.bookName, record.bookAuthor)
                        }
                    },
                    onLongClick = {
                        if (!state.isSelectionMode) {
                            viewModel.enterSelectionMode(record)
                        }
                    },
                    onDelete = { onConfirmDelete { viewModel.deleteReadRecord(record) } },
                    onMerge = { onMergeClick(record) },
                )
            }
        }
        DisplayMode.READ_TIME -> {
            items(items = state.readTimeRecords, key = { readTimeRecordKey(it) }) { record ->
                ReadTimeRecordItem(
                    record = record,
                    viewModel = viewModel,
                    isSelectionMode = state.isSelectionMode,
                    isSelected = viewModel.isSelected(record),
                    onClick = {
                        if (state.isSelectionMode) {
                            viewModel.toggleRecordSelection(record)
                        } else {
                            onBookClick(record.bookName, record.bookAuthor)
                        }
                    },
                    onLongClick = {
                        if (!state.isSelectionMode) {
                            viewModel.enterSelectionMode(record)
                        }
                    },
                    onDelete = { onConfirmDelete { viewModel.deleteReadRecord(record) } },
                )
            }
        }
    }
}

private fun detailRecordKey(date: String, detail: ReadRecordDetail): String = "agg_item_$date|${detail.deviceId}|${detail.bookName}|${detail.bookAuthor}"

private fun latestRecordKey(record: ReadRecord): String = "latest_${record.deviceId}|${record.bookName}|${record.bookAuthor}"

private fun readTimeRecordKey(record: ReadRecord): String = "readtime_${record.deviceId}|${record.bookName}|${record.bookAuthor}"

@Composable
private fun DateHeader(date: String, totalDuration: Long) {
    val context = LocalContext.current

    val todayStr = stringResource(R.string.rr_today)
    val yesterdayStr = stringResource(R.string.rr_yesterday)
    val dayBeforeYesterdayStr = stringResource(R.string.rr_day_before_yesterday)
    val dateFormat = stringResource(R.string.rr_date_format_md_weekday)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // 日期条：muted 底 + 主色日期，与下面的卡片列表拉开层次
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = formatFriendlyDate(date, todayStr, yesterdayStr, dayBeforeYesterdayStr, dateFormat),
            style = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.primary,
                fontFamily = LocalAppFonts.current.body,
                fontWeight = FontWeight.SemiBold,
            ),
        )
        Text(
            text = formatReadDuration(context, totalDuration),
            style = MaterialTheme.typography.bodySmall.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = LocalAppFonts.current.mono,
            ),
        )
    }
}

@Composable
private fun TimelineDateHeader(date: String, totalDuration: Long) {
    DateHeader(date = date, totalDuration = totalDuration)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TimelineSessionView(
    session: ReadRecordSession,
    isLast: Boolean,
    viewModel: ReadRecordViewModel,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDelete: () -> Unit,
) {

    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val startTime = timeFormat.format(Date(session.startTime))
    val deleteAction = rememberSwipeDeleteAction(onDelete)
    var chapterTitle by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(session.bookName, session.bookAuthor) {
        chapterTitle = viewModel.getBookDurChapterTitle(session.bookName, session.bookAuthor)
    }

    val rowModifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(appRadius()))
        .combinedClickable(
            interactionSource = null,
            indication = ripple(color = MaterialTheme.colorScheme.onSurface),
            onClick = onClick,
            onLongClick = onLongClick,
        )

    if (isSelectionMode) {
        TimelineSessionRow(
            modifier = rowModifier,
            startTime = startTime,
            bookName = session.bookName,
            bookAuthor = session.bookAuthor,
            chapterTitle = chapterTitle,
            isLast = isLast,
            isSelectionMode = true,
            isSelected = isSelected,
            viewModel = viewModel,
            onToggleSelected = onClick,
        )
    } else {
        SwipeActionContainer(
            modifier = Modifier.fillMaxWidth(),
            startActions = listOf(deleteAction),
        ) {
            TimelineSessionRow(
                modifier = rowModifier,
                startTime = startTime,
                bookName = session.bookName,
                bookAuthor = session.bookAuthor,
                chapterTitle = chapterTitle,
                isLast = isLast,
                isSelectionMode = false,
                isSelected = false,
                viewModel = viewModel,
                onToggleSelected = onClick,
            )
        }
    }
}

/**
 * 时间轴的一行：竖线 + 圆点 + 时间 + 封面与书目信息。
 *
 * 选中态与非选中态只差行首复选框，其余排版一致，抽出来避免两份几乎相同的实现
 * 在改样式时漏掉其中一份。
 */
@Composable
private fun TimelineSessionRow(
    modifier: Modifier,
    startTime: String,
    bookName: String,
    bookAuthor: String,
    chapterTitle: String?,
    isLast: Boolean,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    viewModel: ReadRecordViewModel,
    onToggleSelected: () -> Unit,
) {
    Row(
        modifier = modifier.padding(horizontal = AppSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isSelectionMode) {
            Checkbox(checked = isSelected, onCheckedChange = { onToggleSelected() }, modifier = Modifier.padding(end = AppSpacing.sm))
        }
        Box(
            modifier = Modifier.width(AppDimens.readRecordTimelineRailWidth),
            contentAlignment = Alignment.Center,
        ) {
            if (!isLast) {
                Box(
                    modifier = Modifier
                        .width(AppDimens.readRecordTimelineLineWidth)
                        .height(AppDimens.readRecordTimelineLineHeight)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)),
                )
            }
            Box(
                modifier = Modifier
                    .size(AppDimens.readRecordTimelineDotSize)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }

        Spacer(modifier = Modifier.width(AppSpacing.sm))

        Box(
            modifier = Modifier.width(AppDimens.readRecordTimelineTimeWidth),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = startTime,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = LocalAppFonts.current.body,
                ),
            )
        }

        Spacer(modifier = Modifier.width(AppSpacing.sm))
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BookCoverImage(
                bookName = bookName,
                bookAuthor = bookAuthor,
                viewModel = viewModel,
                modifier = Modifier
                    .width(AppDimens.readRecordCoverTimelineWidth)
                    .height(AppDimens.readRecordCoverTimelineHeight),
            )

            Spacer(modifier = Modifier.width(AppSpacing.md))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = bookName,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontFamily = LocalAppFonts.current.body,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = bookAuthor.ifBlank { stringResource(R.string.rr_unknown_author) },
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = LocalAppFonts.current.body,
                    ),
                )
                chapterTitle?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = LocalAppFonts.current.body,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * 记录卡片的外观：圆角 / 卡片底 / 可选描边，一律取当前主题槽位。
 *
 * 只负责画卡片本身，外边距由调用方决定——选中态与滑动删除态的留白落点不同。
 */
@Composable
private fun Modifier.recordCardDecoration(): Modifier {

    val shape = RoundedCornerShape(appRadius())
    return this
        .clip(shape)
        .background(MaterialTheme.colorScheme.surfaceContainerLow)
        .border(AppDimens.dividerThickness, MaterialTheme.colorScheme.outlineVariant, shape)
}

/**
 * 记录卡片的行内容：封面 + 书名/作者/章节 + 可选行尾。
 *
 * 三种视图（按日聚合 / 最近阅读 / 阅读时长）只有行尾与副信息不同，共用这一份排版。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecordCard(
    modifier: Modifier,
    bookName: String,
    bookAuthor: String,
    chapterTitle: String?,
    viewModel: ReadRecordViewModel,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onToggleSelected: () -> Unit,
    footer: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.padding(AppSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isSelectionMode) {
            Checkbox(checked = isSelected, onCheckedChange = { onToggleSelected() }, modifier = Modifier.padding(end = AppSpacing.sm))
        }
        BookCoverImage(
            bookName = bookName,
            bookAuthor = bookAuthor,
            viewModel = viewModel,
            modifier = Modifier
                .width(AppDimens.readRecordCoverCardWidth)
                .height(AppDimens.readRecordCoverCardHeight),
        )

        Spacer(modifier = Modifier.width(AppSpacing.md))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = bookName,
                style = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontFamily = LocalAppFonts.current.body,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = bookAuthor.ifBlank { stringResource(R.string.rr_unknown_author) },
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = LocalAppFonts.current.body,
                ),
            )
            chapterTitle?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = LocalAppFonts.current.body,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            footer?.invoke()
        }

        trailing?.invoke()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecordDetailItem(
    detail: ReadRecordDetail,
    viewModel: ReadRecordViewModel,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current

    val deleteAction = rememberSwipeDeleteAction(onDelete)
    var chapterTitle by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(detail.bookName, detail.bookAuthor) {
        chapterTitle = viewModel.getBookDurChapterTitle(detail.bookName, detail.bookAuthor)
    }

    val durationText = formatReadDuration(context, detail.readTime)

    if (isSelectionMode) {
        RecordCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs)
                .recordCardDecoration()
                .combinedClickable(
                    interactionSource = null,
                    indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                    onClick = onClick,
                    onLongClick = onLongClick,
                ),
            bookName = detail.bookName,
            bookAuthor = detail.bookAuthor,
            chapterTitle = chapterTitle,
            viewModel = viewModel,
            isSelectionMode = true,
            isSelected = isSelected,
            onToggleSelected = onClick,
            trailing = { DurationLabel(text = durationText) },
        )
    } else {
        SwipeActionContainer(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs),
            startActions = listOf(deleteAction),
        ) {
            RecordCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .recordCardDecoration()
                    .combinedClickable(
                        interactionSource = null,
                        indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                        onClick = onClick,
                        onLongClick = onLongClick,
                    ),
                bookName = detail.bookName,
                bookAuthor = detail.bookAuthor,
                chapterTitle = chapterTitle,
                viewModel = viewModel,
                isSelectionMode = false,
                isSelected = false,
                onToggleSelected = onClick,
                trailing = { DurationLabel(text = durationText) },
            )
        }
    }
}

/** 行尾的时长小字 */
@Composable
private fun DurationLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall.copy(
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontFamily = LocalAppFonts.current.mono,
        ),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LatestRecordItem(
    record: ReadRecord,
    viewModel: ReadRecordViewModel,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDelete: () -> Unit,
    onMerge: () -> Unit,
) {
    val context = LocalContext.current

    var showMenu by remember { mutableStateOf(false) }
    var chapterTitle by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(record.bookName, record.bookAuthor) {
        chapterTitle = viewModel.getBookDurChapterTitle(record.bookName, record.bookAuthor)
    }

    RecordCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs)
            .recordCardDecoration()
            .combinedClickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        bookName = record.bookName,
        bookAuthor = record.bookAuthor,
        chapterTitle = chapterTitle,
        viewModel = viewModel,
        isSelectionMode = isSelectionMode,
        isSelected = isSelected,
        onToggleSelected = onClick,
        footer = {
            Row(
                modifier = Modifier.padding(top = AppSpacing.xxs),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DurationLabel(text = formatReadDuration(context, record.readTime))
                DurationLabel(text = "·")
                DurationLabel(text = formatDateTime(record.lastRead))
            }
        },
        trailing = {
            if (!isSelectionMode) {
                Box {
                    IconButton(onClick = { showMenu = true }) {
                        Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.rr_more))
                    }
                    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.rr_merge_same_name)) }, leadingIcon = {
                                Icon(imageVector = Icons.Outlined.MergeType, contentDescription = null)
                            }, onClick = {
                                onMerge()
                                showMenu = false
                            })
                        HorizontalDivider()
                        DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, leadingIcon = {
                                Icon(imageVector = Icons.Outlined.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            }, onClick = {
                                onDelete()
                                showMenu = false
                            })
                    }
                }
            }
        },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReadTimeRecordItem(
    record: ReadRecord,
    viewModel: ReadRecordViewModel,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current

    var chapterTitle by remember { mutableStateOf<String?>(null) }
    val deleteAction = rememberSwipeDeleteAction(onDelete)

    LaunchedEffect(record.bookName, record.bookAuthor) {
        chapterTitle = viewModel.getBookDurChapterTitle(record.bookName, record.bookAuthor)
    }

    val trailing: @Composable () -> Unit = {
        Text(
            text = formatReadDuration(context, record.readTime),
            style = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = LocalAppFonts.current.mono,
                fontWeight = FontWeight.SemiBold,
            ),
        )
    }

    if (isSelectionMode) {
        RecordCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs)
                .recordCardDecoration()
                .combinedClickable(
                    interactionSource = null,
                    indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                    onClick = onClick,
                    onLongClick = onLongClick,
                ),
            bookName = record.bookName,
            bookAuthor = record.bookAuthor,
            chapterTitle = chapterTitle,
            viewModel = viewModel,
            isSelectionMode = true,
            isSelected = isSelected,
            onToggleSelected = onClick,
            trailing = trailing,
        )
    } else {
        SwipeActionContainer(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs),
            startActions = listOf(deleteAction),
        ) {
            RecordCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .recordCardDecoration()
                    .combinedClickable(
                        interactionSource = null,
                        indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                        onClick = onClick,
                        onLongClick = onLongClick,
                    ),
                bookName = record.bookName,
                bookAuthor = record.bookAuthor,
                chapterTitle = chapterTitle,
                viewModel = viewModel,
                isSelectionMode = false,
                isSelected = false,
                onToggleSelected = onClick,
                trailing = trailing,
            )
        }
    }
}

private fun formatFriendlyDate(
    dateStr: String,
    todayStr: String,
    yesterdayStr: String,
    dayBeforeYesterdayStr: String,
    dateFormat: String,
): String {
    return try {
        val inputFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val date = inputFormat.parse(dateStr) ?: return dateStr

        val today = LocalDate.now()
        val localDate = date.toInstant().atZone(java.time.ZoneId.systemDefault()).toLocalDate()

        when {
            localDate == today -> todayStr
            localDate == today.minusDays(1) -> yesterdayStr
            localDate == today.minusDays(2) -> dayBeforeYesterdayStr
            else -> {
                val outputFormat = SimpleDateFormat(dateFormat, Locale.getDefault())
                outputFormat.format(date)
            }
        }
    } catch (e: Exception) {
        dateStr
    }
}

private fun formatFriendlyDateTime(
    timestamp: Long,
    todayStr: String,
    yesterdayStr: String,
    dayBeforeYesterdayStr: String,
    dateFormat: String,
): String {
    val date = Date(timestamp)
    val today = LocalDate.now()
    val localDate = date.toInstant().atZone(java.time.ZoneId.systemDefault()).toLocalDate()

    val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
    val timeStr = timeFormat.format(date)

    return when {
        localDate == today -> "$todayStr $timeStr"
        localDate == today.minusDays(1) -> "$yesterdayStr $timeStr"
        localDate == today.minusDays(2) -> "$dayBeforeYesterdayStr $timeStr"
        else -> {
            val df = SimpleDateFormat(dateFormat, Locale.getDefault())
            "${df.format(date)} $timeStr"
        }
    }
}

private fun formatDateTime(timestamp: Long): String {
    val date = Date(timestamp)
    val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
    return dateFormat.format(date)
}
