@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.sourcedebug
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.widget.components.M3ChoiceDialog
import io.legado.app.ui.widget.components.M3Chip
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.widget.components.navigationBarBottomInset
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Checkbox
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults

/** 帮助面板拿得到的操作，避免把整个 [SourceDebugModel] 漏进 UI 槽。 */
data class SourceDebugHelpScope(
    val state: SourceDebugUiState,
    /** 直接以某个词发起调试。 */
    val submit: (String) -> Unit,
    /** 目录 / 正文页的 `++` / `--` 前缀补全，含旧版「词太短只回填不提交」的规则。 */
    val prefix: (String) -> Unit,
    /** 长按发现 / 分类 chip 后弹单选列表。 */
    val openKindSelector: () -> Unit,
)

/**
 * 帮助面板里的一行：说明文字 + 若干示例 chip。
 *
 * 注意 [onClick] **不是最后一个形参**（后面还有可选的 [onLongClick]），因此调用点
 * 不能写 `SourceDebugHelpChip("x") { … }` ——尾随 lambda 会绑到 [onLongClick]，
 * 报 `No value passed for parameter 'onClick'`。一律用具名参数传 [onClick]。
 */
data class SourceDebugHelpChip(
    val text: String,
    val onClick: () -> Unit,
    val onLongClick: (() -> Unit)? = null,
)

/**
 * 书源 / 订阅源调试页的共享界面。两页旧布局 `activity_source_debug.xml` 与
 * `activity_rss_source_debug.xml` 除帮助面板内容外逐块相同，这里收敛成一份。
 *
 * 与旧版的有意差别：
 * - **提示面板**从「`SearchView` 焦点驱动显隐」改成信息按钮显式开关 + 提交后收起；
 *   焦点驱动在 Compose 里要隔层 `onFocusChanged` 并处理初始态（第 33 批同样处理）。
 * - **停止按钮**从右下角 `FloatingActionButton` 改成顶栏图标，只在转圈时出现。
 *   项目没有 FAB 的 `Sh*` 原语，自绘浮层又违背「不新造浮层宿主」的口径。
 * - **查找定位**从 `StaticLayout` 测出「匹配在长条目内第几行」再 `scrollToPositionWithOffset`
 *   退成 `scrollToItem(item)`：Compose 的 `Text` 不对外暴露行盒，只能滚到整条日志。
 * - 新日志自动滚到底（查找栏打开时不抢焦点）。
 * - 高亮从 `BackgroundColorSpan` 换成 [AnnotatedString] 的 [SpanStyle]，颜色走 token。
 *
 * 查找栏的返回键用 [BackHandler] 接管，替代旧版 `OnBackPressedCallback`；
 * 旧版 `LogFindBar` 里那个 `isSaveEnabled = false` 的状态恢复补丁也随之消失——
 * 查找态现在跟着 [SourceDebugUiState] 走。
 */
@Composable
fun SourceDebugScreen(
    model: SourceDebugModel,
    title: String,
    searchHint: String,
    actions: List<SourceDebugAction>,
    onBackClick: () -> Unit,
    onSubmit: (String) -> Unit,
    helpContent: @Composable (SourceDebugHelpScope) -> Unit,
    modifier: Modifier = Modifier,
    onHelpClick: (() -> Unit)? = null,
    kindSelectorTitle: String = "",
) {
    val state by model.uiState.collectAsStateWithLifecycle()

    val fonts = LocalAppFonts.current
    var menuExpanded by remember { mutableStateOf(false) }
    var kindSelectorVisible by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    BackHandler(enabled = state.findVisible) {
        model.closeFindBar()
    }

    LaunchedEffect(state.logs.size, state.findVisible) {
        if (!state.findVisible && state.logs.isNotEmpty()) {
            listState.scrollToItem(state.logs.lastIndex)
        }
    }
    LaunchedEffect(state.findIndex, state.findVisible) {
        if (state.findVisible) {
            state.currentOccurrence?.let { listState.scrollToItem(it.item) }
        }
    }

    val helpScope = SourceDebugHelpScope(
        state = state,
        submit = onSubmit,
        prefix = { prefix ->
            val query = state.query
            when {
                query.isBlank() || query.length <= 2 -> model.setQuery(prefix)
                query.startsWith(prefix) -> onSubmit(query)
                else -> onSubmit("$prefix$query")
            }
        },
        openKindSelector = { kindSelectorVisible = true },
    )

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
                        title = { Text(text = title, style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                        navigationIcon = {
                                        IconButton(onClick = onBackClick) {
                                            Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                                        }
                                    },
                        actions = {
                                        IconButton(onClick = { model.toggleFindBar() }) {
                                            Icon(imageVector = Icons.Outlined.Search, contentDescription = stringResource(R.string.find_text))
                                        }
                                        if (state.loading) {
                                            IconButton(onClick = { model.stopDebug() }) {
                                                Icon(imageVector = Icons.Outlined.CheckBoxOutlineBlank, contentDescription = stringResource(R.string.stop_debug))
                                            }
                                        }
                                        Box {
                                            IconButton(onClick = { menuExpanded = true }) {
                                                Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more))
                                            }
                                            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                                // 用 for 而不是 forEach：仓内踩过下拉菜单内容里
                                                // forEachIndexed 的 lambda 被判成非 composable 上下文
                                                for (action in actions) {
                                                    DropdownMenuItem(onClick = action.onClick, text = { Text(text = action.label) })
                                                }
                                                DropdownMenuItem(text = { Text(stringResource(R.string.local_debug)) }, leadingIcon = { Checkbox(checked = state.localDebug, onCheckedChange = null) }, onClick = {  model.toggleLocalDebug() })
                                                val helpCallback = onHelpClick
                                                if (helpCallback != null) {
                                                    DropdownMenuItem(onClick = helpCallback, text = { Text(text = stringResource(R.string.help)) })
                                                }
                                            }
                                        }
                                    },
                    )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(value = state.query, onValueChange = { model.setQuery(it) }, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { onSubmit(state.query) }), trailingIcon = {
                            IconButton(onClick = { onSubmit(state.query) }) {
                                Icon(imageVector = Icons.Outlined.Search, contentDescription = stringResource(R.string.search))
                            }
                        }, placeholder = { Text(text = searchHint) })
                    IconButton(onClick = { model.toggleHelp() }) {
                        Icon(imageVector = Icons.Outlined.Info, contentDescription = stringResource(R.string.source_debug_tips))
                    }
                }
                if (state.findVisible) {
                    SourceDebugFindBar(state = state, model = model)
                }
                if (state.helpVisible) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.background)
                            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    ) {
                        helpContent(helpScope)
                    }
                }
            }
        },
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
        ) {
            if (state.logs.isEmpty()) {
                run {
                    val emptyModifier: Modifier = Modifier.align(Alignment.Center)
                    val emptyIcon: (@Composable () -> Unit)? = null
                    val emptyTitle: String? = stringResource(R.string.source_debug_empty)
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
                val weak = MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
                val strong = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                SelectionContainer {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = AppSpacing.lg,
                            top = AppSpacing.sm,
                            end = AppSpacing.lg,
                            bottom = AppSpacing.sm + navigationBarBottomInset,
                        ),
                    ) {
                        itemsIndexed(state.logs) { index, line ->
                            val currentStart = state.currentOccurrence
                                ?.takeIf { it.item == index && state.findQuery.isNotBlank() }
                                ?.start
                            Text(
                                text = highlightLogLine(
                                    text = line.text,
                                    query = state.findQuery,
                                    currentStart = currentStart,
                                    weak = weak,
                                    strong = strong,
                                ),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = if (line.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                    fontFamily = fonts.mono,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = AppSpacing.xs),
                            )
                        }
                    }
                }
            }
            if (state.loading) {
                CircularProgressIndicator(modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(AppSpacing.sm).size(36.dp))
            }
        }
    }

    if (kindSelectorVisible) {
        M3ChoiceDialog(
            title = kindSelectorTitle,
            options = state.kinds.map { it.title },
            selectedIndex = -1,
            onSelect = { index ->
                kindSelectorVisible = false
                model.selectKind(index)
                Unit
            },
            onDismissRequest = { kindSelectorVisible = false },
        )
    }
}

/** 顶栏下方的查找栏，对应旧 `LogFindBar`：输入框 + 计数 + 上/下/关闭。 */
@Composable
private fun SourceDebugFindBar(
    state: SourceDebugUiState,
    model: SourceDebugModel,
) {

    val fonts = LocalAppFonts.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(value = state.findQuery, onValueChange = { model.onFindQueryChange(it) }, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { model.findNext() }), placeholder = { Text(text = stringResource(R.string.source_debug_find_hint)) })
        Text(
            text = state.findCountText,
            style = MaterialTheme.typography.bodySmall.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = fonts.mono,
            ),
            modifier = Modifier.padding(horizontal = AppSpacing.xs),
        )
        IconButton(onClick = { model.findPrev() }) {
            Icon(imageVector = Icons.Outlined.ExpandLess, contentDescription = stringResource(R.string.find_prev_match))
        }
        IconButton(onClick = { model.findNext() }) {
            Icon(imageVector = Icons.Outlined.ExpandMore, contentDescription = stringResource(R.string.find_next_match))
        }
        IconButton(onClick = { model.closeFindBar() }) {
            Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.close))
        }
    }
}

/** 帮助面板通用的「说明 + 一排 chip」小节。 */
@Composable
fun SourceDebugHelpSection(
    label: String,
    chips: List<SourceDebugHelpChip>,
) {

    val fonts = LocalAppFonts.current
    Text(
        text = label,
        style = MaterialTheme.typography.bodySmall.copy(
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontFamily = fonts.body,
        ),
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
        for (chip in chips) {
            M3Chip(
                text = chip.text,
                selected = false,
                onClick = chip.onClick,
                onLongClick = chip.onLongClick,
            )
        }
    }
}

/**
 * 按出现次数给每个匹配子串加背景色；当前定位的那处用更深的底色。
 * [weak] / [strong] 由调用方从 token 派生，避免在 Composable 体内写死 `Color(0xFF…)`。
 */
private fun highlightLogLine(
    text: String,
    query: String,
    currentStart: Int?,
    weak: androidx.compose.ui.graphics.Color,
    strong: androidx.compose.ui.graphics.Color,
): AnnotatedString = buildAnnotatedString {
    append(text)
    if (query.isBlank()) return@buildAnnotatedString
    var index = text.indexOf(query, ignoreCase = true)
    while (index >= 0) {
        addStyle(
            SpanStyle(background = if (index == currentStart) strong else weak),
            index,
            index + query.length,
        )
        index = text.indexOf(query, index + query.length, ignoreCase = true)
    }
}
