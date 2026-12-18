@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.book.searchContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.foundation.layout.Column

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.lib.theme.EInkRender
import androidx.compose.material3.ripple
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.widget.components.AppSearchBar
import kotlinx.coroutines.launch
import androidx.compose.material3.MaterialTheme
import io.legado.app.ui.theme.appRadius
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults

/** 页面级动作。滚动与聚焦依赖界面内部状态，留在 Screen 里自己处理，不从这里出去。 */
data class SearchContentActions(
    val onBack: () -> Unit,
    val onQueryChange: (String) -> Unit,
    val onSearch: () -> Unit,
    val onOpenResult: (Int) -> Unit,
    val onCancelSearch: () -> Unit,
    val onToggleReplace: () -> Unit,
    val onToggleRegex: () -> Unit,
)

/**
 * 全文搜索页。
 *
 * 旧布局 `activity_search_content.xml` 是「TitleBar（内嵌 `view_search.xml` 的 SearchView）
 * + 2dp `RefreshProgressBar` + RecyclerView + 底部信息条 + 停止 FAB」，条目
 * `item_search_list.xml` 只有一行 `TextView`，高亮由 `SearchResult.getHtmlCompat` 生成 Spannable。
 * Compose 侧换成：
 *
 * - 原生顶栏 + `AppSearchBar`（键盘「搜索」动作经 `onSearch` 出去，`focusRequester`
 *   由本页在无预填结果时主动请求）；
 * - 搜索结果用 `AnnotatedString` 现算高亮（普通模式关键词取 primary 色，墨水屏模式改用下划线，
 *   与旧 `getHtmlCompat` 的两套分支一致），不再生成 Spanned；
 * - 顶部不确定动画条换成进度条的**确定进度**（已扫描章节 / 总章节），
 *   旧版只能看到「在转」，看不出还要多久；
 * - 底部信息条保留「搜索结果: N + 上/下箭头」，停止按钮从右下角 FAB 收进这一栏、仅搜索中显示；
 * - 无结果时用统一空态布局，不再往列表里塞一条假数据（旧版塞的那条点不动，纯占位）。
 *
 * 与旧版的有意差别：`UpLinearLayoutManager` 只是自定义 snap 的普通 LinearLayoutManager，
 * 不含 `reverseLayout`，所以这里就是常规 `LazyColumn`，进页定位靠
 * `rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)`。
 */
@Composable
fun SearchContentScreen(
    state: SearchContentUiState,
    actions: SearchContentActions,
    modifier: Modifier = Modifier,
) {
    val fonts = LocalAppFonts.current
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = state.initialIndex)
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }
    var menuExpanded by remember { mutableStateOf(false) }
    var focusRequested by remember { mutableStateOf(false) }

    // 旧版 initSearchView(noSearchResult)：没有带回来的结果时进页就展开搜索框
    LaunchedEffect(state.requestFocus, state.loaded) {
        if (state.requestFocus && state.loaded && !focusRequested) {
            focusRequested = true
            focusRequester.requestFocus()
        }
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
                        title = { Text(text = stringResource(R.string.search), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                        navigationIcon = {
                                        IconButton(onClick = actions.onBack) {
                                            Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                                        }
                                    },
                        actions = {
                                        Box {
                                            IconButton(onClick = { menuExpanded = true }) {
                                                Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more_menu))
                                            }
                                            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                                DropdownMenuItem(text = { Text(stringResource(R.string.replace)) }, leadingIcon = { Checkbox(checked = state.replaceEnabled, onCheckedChange = null) }, onClick = {  actions.onToggleReplace() })
                                                DropdownMenuItem(text = { Text(stringResource(R.string.regex)) }, leadingIcon = { Checkbox(checked = state.regexReplace, onCheckedChange = null) }, onClick = {  actions.onToggleRegex() })
                                            }
                                        }
                                    },
                    )
                AppSearchBar(
                    query = state.query,
                    onQueryChange = actions.onQueryChange,
                    hint = stringResource(R.string.search),
                    onSearch = actions.onSearch,
                    focusRequester = focusRequester,
                )
                if (state.searching) {
                    val fraction = if (state.totalChapters > 0) {
                        state.scannedChapters.toFloat() / state.totalChapters
                    } else {
                        0f
                    }
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.lg),
                    )
                }
            }
        },
        bottomBar = {
            Column {
                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background)
                        .navigationBarsPadding()
                        .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.search_content_size) +
                            ": " + state.resultCounts,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontFamily = fonts.body,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(appRadius()))
                            .clickable(
                                interactionSource = null,
                                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                                onClick = { focusRequester.requestFocus() },
                            )
                            .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.sm),
                    )
                    if (state.searching) {
                        IconButton(onClick = actions.onCancelSearch) {
                            Icon(imageVector = Icons.Outlined.CheckBoxOutlineBlank, contentDescription = stringResource(R.string.stop), modifier = Modifier.size(18.dp))
                        }
                    }
                    IconButton(onClick = { scope.launch { listState.scrollToItem(0) } }) {
                        Icon(imageVector = Icons.Outlined.ExpandLess, contentDescription = stringResource(R.string.go_to_top), modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = {
                            scope.launch {
                                if (state.results.isNotEmpty()) {
                                    listState.scrollToItem(state.results.lastIndex)
                                }
                            }
                        }) {
                        Icon(imageVector = Icons.Outlined.ExpandMore, contentDescription = stringResource(R.string.go_to_bottom), modifier = Modifier.size(20.dp))
                    }
                }
            }
        },
    ) { paddingValues ->
        Box(modifier = Modifier.fillMaxSize().padding(paddingValues), contentAlignment = Alignment.Center) {
            if (state.results.isNotEmpty()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    itemsIndexed(
                        items = state.results,
                        key = { _, row -> "${row.chapterIndex}_${row.resultCountWithinChapter}" },
                    ) { index, row ->
                        SearchResultRow(
                            row = row,
                            active = row.chapterIndex == state.durChapterIndex,
                            onClick = { actions.onOpenResult(index) },
                        )
                        HorizontalDivider()
                    }
                }
            }
            if (!state.loaded && state.results.isEmpty()) {
                CircularProgressIndicator()
            } else if (state.searched && !state.searching && state.results.isEmpty()) {
                run {
                    val emptyModifier: Modifier = Modifier
                    val emptyIcon: (@Composable () -> Unit)? = null
                    val emptyTitle: String? = null
                    val emptyDescription: String? = stringResource(R.string.search_content_empty)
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

@Composable
private fun SearchResultRow(
    row: SearchResult,
    active: Boolean,
    onClick: () -> Unit,
) {
    val fonts = LocalAppFonts.current
    val text = rememberResultText(row)
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium.copy(
            color = MaterialTheme.colorScheme.onSurface,
            fontFamily = fonts.body,
            // 当前阅读章加粗；其余不写字重，交给语义档位默认值
            fontWeight = if (active) FontWeight.Bold else null,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(appRadius()))
            .clickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                enabled = row.query.isNotBlank(),
                onClick = onClick,
            )
            .padding(AppSpacing.md),
    )
}

/**
 * 章节标题 + 关键词周边正文，关键词高亮。
 *
 * 取色与旧 `SearchResult.getHtmlCompat` 对齐：普通模式标题与关键词都用 accent（这里取
 * `primary`），墨水屏模式两者都改用下划线（旧版就是 `<u>`，因为灰阶下颜色无区分度）。
 */
@Composable
private fun rememberResultText(row: SearchResult): AnnotatedString {
    val fonts = LocalAppFonts.current
    val eInk = EInkRender.enabled
    val accentColor = MaterialTheme.colorScheme.primary
    return remember(row, fonts, eInk, accentColor) {
        buildAnnotatedString {
            val titleStyle = if (eInk) {
                SpanStyle(textDecoration = TextDecoration.Underline, fontFamily = fonts.body)
            } else {
                SpanStyle(color = accentColor, fontFamily = fonts.body)
            }
            withStyle(titleStyle) { append(row.chapterTitle) }
            append("\n")
            val range = highlightRange(row)
            if (range == null) {
                append(row.resultText)
            } else {
                append(row.resultText.substring(0, range.first))
                val keywordStyle = if (eInk) {
                    SpanStyle(textDecoration = TextDecoration.Underline)
                } else {
                    SpanStyle(color = accentColor)
                }
                withStyle(keywordStyle) {
                    append(row.resultText.substring(range.first, range.second))
                }
                append(row.resultText.substring(range.second))
            }
        }
    }
}

/**
 * 关键词在正文里的区间（左闭右开）。
 *
 * 与旧 `getHtmlCompat` 同样的查找顺序：先在 20 字符之后找（正文本来就从关键词前 20 字截取，
 * 从头找容易命中标题里的同名词），找不到再退回从头找。正则非法或没命中返回 null。
 */
private fun highlightRange(row: SearchResult): Pair<Int, Int>? {
    if (row.query.isBlank()) return null
    if (row.isRegex) {
        val match = runCatching {
            Regex(row.query).find(row.resultText, 20)
                ?: Regex(row.query).find(row.resultText)
        }.getOrNull() ?: return null
        return match.range.first to (match.range.last + 1)
    }
    var index = row.resultText.indexOf(row.query, 20)
    if (index < 0) index = row.resultText.indexOf(row.query)
    if (index < 0) return null
    return index to (index + row.query.length)
}

// ── 预览（§10.1 强制）────────────────────────────────────────

@Preview(showBackground = true)
@Composable
private fun SearchContentScreenPreview() {
    LegadoTheme {
        SearchContentScreen(
            state = SearchContentUiState(
                loaded = true,
                query = "关键词",
                results = listOf(
                    SearchResult(
                        chapterTitle = "第一章 开端",
                        resultText = "这是命中关键词的一小段正文，用来确认高亮与换行排布。",
                        query = "关键词",
                        chapterIndex = 0,
                    ),
                    SearchResult(
                        chapterTitle = "第二章 继续",
                        resultText = "第二章里同样出现了关键词，用于确认第二行的行距。",
                        query = "关键词",
                        chapterIndex = 1,
                    ),
                ),
                resultCounts = 2,
                searched = true,
                scannedChapters = 10,
                totalChapters = 10,
            ),
            actions = SearchContentActions(
                onBack = {},
                onQueryChange = {},
                onSearch = {},
                onOpenResult = {},
                onCancelSearch = {},
                onToggleReplace = {},
                onToggleRegex = {},
            ),
        )
    }
}
