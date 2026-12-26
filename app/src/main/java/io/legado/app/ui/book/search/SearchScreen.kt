@file:OptIn(ExperimentalMaterial3Api::class)

package io.legado.app.ui.book.search
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.material3.FilterChip
import io.legado.app.ui.theme.appRadius
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.ui.book.explore.compose.ExploreShowListItem
import io.legado.app.ui.widget.components.M3Chip
import io.legado.app.ui.widget.components.M3Input
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ripple
import io.legado.app.ui.shwidget.BookBottomSheet
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.roundToInt
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.Slider
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Checkbox
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults

/** 搜索进度字号区间（旧版 SeekBar `max = 20 - 8`） */
private const val FontSizeMin = 8
private const val FontSizeMax = 20
private const val FontSizeDefault = 10

/** 菜单里最多列出的书源名 / 分组名，超过折叠成「...+n」（旧版 `maxShow = 5`） */
private const val MenuScopeNameLimit = 5

/**
 * 搜索页。
 *
 * 结构对齐旧版 `activity_book_search.xml`：
 * ```
 * 顶栏（返回 + 搜索框 + 溢出菜单）
 * 搜索中细进度条
 * 进度芯片（点开书源状态面板）
 * 结果列表 / 输入帮助（书架同名 + 搜索历史）
 * 右下角停止 / 继续
 * ```
 *
 * 结果行直接复用发现页的 [ExploreShowListItem]——它本来就是照 `item_search` 做的，
 * 同一份 `SearchBook` 入参，这里只多补一个「N 个源」角标。
 */
@Composable
fun SearchScreen(
    state: SearchUiState,
    actions: SearchActions,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    var inputFocused by remember { mutableStateOf(false) }

    // 旧版 receiptIntent：没带关键词进来时直接把焦点给搜索框
    LaunchedEffect(Unit) {
        if (state.keyword.isEmpty()) {
            focusRequester.requestFocus()
        }
    }

    BackHandler {
        when {
            state.dialog != SearchDialog.None -> actions.onDismissDialog()
            state.sheetBook != null -> actions.onDismissSheet()
            state.menuOpen -> actions.onDismissMenu()
            inputFocused -> focusManager.clearFocus()
            else -> actions.onBack()
        }
    }

    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            SearchTopBar(
                state = state,
                actions = actions,
                focusRequester = focusRequester,
                onFocusChanged = {
                    inputFocused = it
                    actions.onQueryFocusChanged(it)
                },
            )
            if (state.searching) {
                SearchLoadingBar()
            }
            if (state.chipVisible) {
                SearchProgressChip(state = state, actions = actions)
            }
            Box(Modifier.weight(1f)) {
                if (state.inputHelpVisible) {
                    SearchInputHelp(state = state, actions = actions)
                } else {
                    SearchResultList(state = state, actions = actions)
                }
            }
        }
        SearchFab(state = state, actions = actions)
    }

    SearchDialogs(state = state, actions = actions)

    val sheetBook = state.sheetBook
    if (sheetBook != null) {
        BookBottomSheet(
            show = true,
            book = sheetBook,
            shelfState = state.shelfStateOf(sheetBook),
            onDismiss = actions.onDismissSheet,
            onAddToShelf = actions.onAddToShelf,
            onShowInfo = actions.onShowBookInfo,
        )
    }
}

// ---------- 顶栏 ----------

@Composable
private fun SearchTopBar(
    state: SearchUiState,
    actions: SearchActions,
    focusRequester: FocusRequester,
    onFocusChanged: (Boolean) -> Unit,
) {
    val fonts = LocalAppFonts.current
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                M3Input(
                    value = state.query,
                    onValueChange = actions.onQueryChange,
                    modifier = Modifier
                        .weight(1f)
                        .onFocusChanged { onFocusChanged(it.isFocused) },
                    placeholder = stringResource(R.string.search_book_key),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = fonts.body),
                    leadingIcon = {
                        Icon(imageVector = Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(AppIcons.sm), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    },
                    trailingIcon = if (state.query.isNotEmpty()) {
                        {
                            IconButton(onClick = actions.onClearQuery, modifier = Modifier.size(AppIcons.lg)) {
                                Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.clear), modifier = Modifier.size(AppIcons.sm))
                            }
                        }
                    } else {
                        null
                    },
                    keyboardOptions = KeyboardOptions(
                        imeAction = ImeAction.Search,
                    ),
                    keyboardActions = KeyboardActions(
                        onSearch = { actions.onSubmit(state.query) },
                    ),
                    focusRequester = focusRequester,
                )
            }
        },
        navigationIcon = {
            IconButton(onClick = actions.onBack) {
                Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
            }
        },
        actions = {
            SearchOverflowMenu(state = state, actions = actions)
        },
    )
}

@Composable
private fun SearchOverflowMenu(
    state: SearchUiState,
    actions: SearchActions,
) {
    Box {
        IconButton(onClick = actions.onOpenMenu) {
            Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more))
        }
        DropdownMenu(expanded = state.menuOpen, onDismissRequest = actions.onDismissMenu) {
            DropdownMenuItem(text = { Text(stringResource(R.string.precision_search)) }, leadingIcon = { Checkbox(checked = state.precision, onCheckedChange = null) }, onClick = { actions.onSetPrecision(!state.precision) })
            DropdownMenuItem(text = { Text(stringResource(R.string.show_search_progress)) }, leadingIcon = { Checkbox(checked = state.showProgress, onCheckedChange = null) }, onClick = { actions.onSetShowProgress(!state.showProgress) })
            DropdownMenuItem(onClick = actions.onOpenFontSize, enabled = state.showProgress, text = { Text(text = stringResource(R.string.search_progress_font_size)) })
            HorizontalDivider()
            DropdownMenuItem(onClick = actions.onOpenBlockRule, text = { Text(text = stringResource(R.string.explore_block_rule)) })
            DropdownMenuItem(onClick = actions.onOpenScope, text = { Text(text = stringResource(R.string.groups_or_source)) })
            DropdownMenuItem(onClick = actions.onOpenSourceManage, text = { Text(text = stringResource(R.string.book_source_manage)) })
            DropdownMenuItem(onClick = actions.onOpenLog, text = { Text(text = stringResource(R.string.log)) })
            HorizontalDivider()
            DropdownMenuItem(text = { Text(stringResource(R.string.search_scope)) }, enabled = false, onClick = {})
            // 已选范围里的分组 / 书源：点一下去掉（旧版 group1）
            state.scopeNames.take(MenuScopeNameLimit).forEach { name ->
                DropdownMenuItem(text = { Text(name) }, leadingIcon = { Checkbox(checked = true, onCheckedChange = null) }, onClick = { actions.onRemoveScope(name) })
            }
            if (state.scopeNames.size > MenuScopeNameLimit) {
                DropdownMenuItem(onClick = {}, enabled = false, text = { Text(text = "...+${state.scopeNames.size - MenuScopeNameLimit}") })
            }
            // 「全部书源」+ 未选中的分组：点一下切到那一项（旧版 group2，单选语义）
            DropdownMenuItem(text = { Text(stringResource(R.string.all_source)) }, leadingIcon = { Checkbox(checked = state.scopeIsAll, onCheckedChange = null) }, onClick = { actions.onClearScope() })
            // 分组模式与书源模式下都列出未选中的分组：点一项就把范围换成它（旧版 group2）
            state.groups.forEach { group ->
                if (!state.scopeNames.contains(group)) {
                    DropdownMenuItem(text = { Text(group) }, leadingIcon = { Checkbox(checked = false, onCheckedChange = null) }, onClick = { actions.onSelectScope(group) })
                }
            }
        }
    }
}

/** 搜索中的细进度条：M3 不确定态 LinearProgressIndicator，保留 2dp 细条视觉 */
@Composable
private fun SearchLoadingBar() {
    LinearProgressIndicator(
        modifier = Modifier
            .fillMaxWidth()
            .height(2.dp),
        color = MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}

// ---------- 进度芯片 ----------

@Composable
private fun SearchProgressChip(
    state: SearchUiState,
    actions: SearchActions,
) {
    val fonts = LocalAppFonts.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = AppSpacing.sm),
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(
            text = progressChipText(state),
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable(
                    interactionSource = null,
                    indication = ripple(color = MaterialTheme.colorScheme.primary),
                    onClick = actions.onOpenSourceStatus,
                )
                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
            style = MaterialTheme.typography.bodySmall.copy(
                color = MaterialTheme.colorScheme.primary,
                fontFamily = fonts.body,
                fontSize = state.progressFontSize.sp,
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun progressChipText(state: SearchUiState): String {
    val parts = ArrayList<String>(4)
    parts += stringResource(R.string.search_chip_result, state.totalCount)
    parts += stringResource(
        R.string.search_chip_progress,
        state.progressCompleted,
        state.progressTotal,
    )
    if (state.chipSearching) {
        val slow = state.slowSourceNames
        if (slow.isNotEmpty()) {
            parts += stringResource(R.string.search_chip_slow, chipSourceNames(slow))
        }
    } else {
        val failed = state.failedSourceNames
        if (failed.isNotEmpty()) {
            parts += stringResource(
                R.string.search_chip_failed,
                failed.size,
                chipSourceNames(failed),
            )
        }
    }
    if (state.blockedCount > 0) {
        parts += stringResource(R.string.search_chip_blocked, state.blockedCount)
    }
    return parts.joinToString("~")
}

/** 旧版 `take(2)` + `+n` 折叠 */
private fun chipSourceNames(names: List<String>): String {
    val head = names.take(SearchChipNameLimit).joinToString(",")
    return if (names.size > SearchChipNameLimit) {
        "$head+${names.size - SearchChipNameLimit}"
    } else {
        head
    }
}

// ---------- 输入帮助 ----------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchInputHelp(
    state: SearchUiState,
    actions: SearchActions,
) {
    val fonts = LocalAppFonts.current
    val sectionStyle = MaterialTheme.typography.bodyMedium.copy(
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontFamily = fonts.body,
        fontWeight = FontWeight.Medium,
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .navigationBarsPadding()
            .padding(horizontal = AppSpacing.lg),
    ) {
        if (state.shelfBooks.isNotEmpty()) {
            Text(
                text = stringResource(R.string.bookshelf),
                style = sectionStyle,
                modifier = Modifier.padding(vertical = AppSpacing.sm),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                state.shelfBooks.forEach { book ->
                    FilterChip(
                        selected = false,
                        onClick = { actions.onSearchHistoryKey(book.name) },
                        border = null,
                        label = { Text(text = book.name, style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = AppSpacing.md, bottom = AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.searchHistory),
                style = sectionStyle,
                modifier = Modifier.weight(1f),
            )
            if (state.history.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.clear),
                    modifier = Modifier
                        .clip(RoundedCornerShape(appRadius()))
                        .clickable(
                            interactionSource = null,
                            indication = ripple(color = MaterialTheme.colorScheme.primary),
                            onClick = actions.onClearHistory,
                        )
                        .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.primary,
                        fontFamily = fonts.body,
                    ),
                )
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            state.history.forEach { keyword ->
                M3Chip(
                    text = keyword.word,
                    selected = false,
                    onClick = { actions.onSearchHistoryKey(keyword.word) },
                    onLongClick = { actions.onDeleteHistory(keyword) },
                )
            }
        }
    }
}

// ---------- 结果列表 ----------

@Composable
private fun SearchResultList(
    state: SearchUiState,
    actions: SearchActions,
) {
    val listState = rememberLazyListState()
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentPadding = PaddingValues(bottom = 96.dp),
    ) {
        items(items = state.books, key = { it.identity() }) { book ->
            ExploreShowListItem(
                book = book,
                shelfState = state.shelfStateOf(book),
                onBookClick = { actions.onBookClick(book) },
                onBookLongClick = { actions.onBookLongClick(book) },
                originCount = book.origins.size,
            )
        }
    }
    // 触底续搜：旧版是 RecyclerView 滚到底回调，要求真的滚动过（短列表交给右下角按钮）
    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: -1) to info.totalItemsCount
        }.distinctUntilChanged().collect { (lastVisible, total) ->
            if (total > 0 &&
                lastVisible >= total - 2 &&
                listState.canScrollBackward &&
                !listState.canScrollForward
            ) {
                actions.onLoadMore()
            }
        }
    }
}

// ---------- 右下角按钮 ----------

@Composable
private fun SearchFab(
    state: SearchUiState,
    actions: SearchActions,
) {
    val mode = state.fabMode
    if (mode == SearchFabMode.None) return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(AppSpacing.lg),
        contentAlignment = Alignment.BottomEnd,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
                .clickable(
                    interactionSource = null,
                    indication = ripple(color = MaterialTheme.colorScheme.onPrimary),
                    onClick = actions.onToggleSearch,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (mode == SearchFabMode.Stop) {
                    Icons.Outlined.CheckBoxOutlineBlank
                } else {
                    Icons.Outlined.PlayArrow
                },
                contentDescription = stringResource(
                    if (mode == SearchFabMode.Stop) R.string.stop else R.string.search,
                ),
                tint = MaterialTheme.colorScheme.onPrimary,
            )
        }
    }
}

// ---------- 弹窗 ----------

@Composable
private fun SearchDialogs(
    state: SearchUiState,
    actions: SearchActions,
) {
    when (state.dialog) {
        SearchDialog.None -> Unit
        SearchDialog.FontSize -> FontSizeDialog(state = state, actions = actions)
        SearchDialog.ClearHistory -> ClearHistoryDialog(actions = actions)
        SearchDialog.EmptyResult -> EmptyResultDialog(state = state, actions = actions)
    }
}

@Composable
private fun FontSizeDialog(
    state: SearchUiState,
    actions: SearchActions,
) {
    var value by remember { mutableFloatStateOf(state.progressFontSize.toFloat()) }
    AlertDialog(
        onDismissRequest = actions.onDismissDialog,
        title = {
            Text(text = stringResource(R.string.search_progress_font_size), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
        },
        text = {
            // AlertDialog 的 text 是独立槽位（内部 Box 承载），多个直接子元素会重叠，需显式 Column
            Column {
                Text(
                    text = stringResource(R.string.current_value, value.roundToInt()),
                    modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontFamily = LocalAppFonts.current.body,
                        textAlign = TextAlign.Center,
                    ),
                )
                Slider(
                    value = value,
                    onValueChange = { value = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = AppSpacing.sm),
                    valueRange = FontSizeMin.toFloat()..FontSizeMax.toFloat(),
                    steps = FontSizeMax - FontSizeMin - 1,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        onClick = {
                            value = FontSizeDefault.toFloat()
                            actions.onResetFontSize()
                        },
                    ) {
                        Text(text = stringResource(R.string.reset_default))
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = actions.onDismissDialog) {
                Text(text = stringResource(R.string.cancel))
            }
        },
        confirmButton = {
            Button(
                onClick = { actions.onCommitFontSize(value.roundToInt()) },
            ) {
                Text(text = stringResource(R.string.confirm))
            }
        },
    )
}

@Composable
private fun ClearHistoryDialog(actions: SearchActions) {
    AlertDialog(
        onDismissRequest = actions.onDismissDialog,
        title = {
            Text(text = stringResource(R.string.clear), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
        },
        text = {
            Text(
                text = stringResource(R.string.sure_clear_search_history),
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontFamily = LocalAppFonts.current.body,
                ),
            )
        },
        dismissButton = {
            TextButton(onClick = actions.onDismissDialog) {
                Text(text = stringResource(R.string.cancel))
            }
        },
        confirmButton = {
            Button(
                onClick = actions.onConfirmClearHistory,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) {
                Text(text = stringResource(R.string.confirm))
            }
        },
    )
}

@Composable
private fun EmptyResultDialog(
    state: SearchUiState,
    actions: SearchActions,
) {
    val message = if (state.precision) {
        stringResource(R.string.search_empty_precision_message, state.scopeDisplay)
    } else {
        stringResource(R.string.search_empty_all_message, state.scopeDisplay)
    }
    AlertDialog(
        onDismissRequest = actions.onDismissDialog,
        title = {
            Text(text = stringResource(R.string.search_empty_result_title), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
        },
        text = {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontFamily = LocalAppFonts.current.body,
                ),
            )
        },
        dismissButton = {
            TextButton(onClick = actions.onDismissDialog) {
                Text(text = stringResource(R.string.cancel))
            }
        },
        confirmButton = {
            Button(
                onClick = actions.onFixEmptyResult,
            ) {
                Text(text = stringResource(R.string.confirm))
            }
        },
    )
}
