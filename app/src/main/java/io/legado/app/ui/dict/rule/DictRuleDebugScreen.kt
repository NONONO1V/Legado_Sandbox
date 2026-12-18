@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.dict.rule
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.legado.app.R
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
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults

/**
 * 三个测试词是**查询词本身**，不是 UI 文案：翻成别的语言会真的改变字典查询结果，
 * 所以留字面量。旧 `activity_dict_rule_debug.xml` 里也是硬编码，别搬去 strings.xml。
 */
private val TestWords = listOf("测试", "字典", "词语")

/**
 * 字典规则调试页（纯 UI，宿主是 [DictRuleDebugActivity]）。
 *
 * 旧版结构：TitleBar 内嵌 `view_search` 的 `SearchView`，下方一层 `RecyclerView`
 * 装日志，再叠一层「有焦点就出现」的提示面板和一颗 `RotateLoading`。Compose 侧改成：
 * - 搜索框常驻顶栏下方，输入框的 `ImeAction.Search` 与尾部放大镜都能提交
 * - 提示面板从「跟着输入框焦点显隐」改成**显式开关**（放大镜旁的信息按钮）+ 提交后自动收起。
 *   焦点驱动在 Compose 里得靠 `onFocusChanged` 隔层监听输入框，还要处理初始态，
 *   不如给一个点得到的按钮
 * - 转圈改成浮在内容区顶部的加载圈，不再压住列表第一行
 * - 日志用 [SelectionContainer] 整列可选中复制；旧版 `item_log.xml` 里的是可选中 TextView
 * - 溢出菜单从 `R.menu.dict_rule_debug` 换成下拉菜单，四个入口顺序不变
 *
 * 与旧版的一处有意差别：新日志到达时自动滚到底（`scrollToItem`）。旧版 RecyclerView
 * 不跟随，长堆栈要自己往下拖。
 */
@Composable
fun DictRuleDebugScreen(
    state: DictRuleDebugUiState,
    query: String,
    helpVisible: Boolean,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onToggleHelp: () -> Unit,
    onWordClick: (String) -> Unit,
    onClearLogsClick: () -> Unit,
    onClearHistoryClick: () -> Unit,
    onUrlSrcClick: () -> Unit,
    onResultSrcClick: () -> Unit,
    onPreviewClick: () -> Unit,
    onHelpClick: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {

    val fonts = LocalAppFonts.current
    var menuExpanded by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    LaunchedEffect(state.logs.size) {
        if (state.logs.isNotEmpty()) {
            listState.scrollToItem(state.logs.lastIndex)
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
                        title = { Text(text = stringResource(R.string.dict_rule_debug_title), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                        navigationIcon = {
                                        IconButton(onClick = onBackClick) {
                                            Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                                        }
                                    },
                        actions = {
                                        Box {
                                            IconButton(onClick = { menuExpanded = true }) {
                                                Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more))
                                            }
                                            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                                DropdownMenuItem(onClick = onUrlSrcClick, text = { Text(text = stringResource(R.string.url_source_code)) })
                                                DropdownMenuItem(onClick = onResultSrcClick, text = { Text(text = stringResource(R.string.result_source_code)) })
                                                DropdownMenuItem(onClick = onPreviewClick, text = { Text(text = stringResource(R.string.preview)) })
                                                DropdownMenuItem(onClick = onHelpClick, text = { Text(text = stringResource(R.string.help)) })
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
                    OutlinedTextField(value = query, onValueChange = onQueryChange, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { onSubmit() }), trailingIcon = {
                            IconButton(onClick = onSubmit) {
                                Icon(imageVector = Icons.Outlined.Search, contentDescription = stringResource(R.string.search))
                            }
                        }, placeholder = { Text(text = stringResource(R.string.dict_rule_debug_hint)) })
                    IconButton(onClick = onToggleHelp) {
                        Icon(imageVector = Icons.Outlined.Info, contentDescription = stringResource(R.string.dict_rule_debug_tips))
                    }
                }
                if (helpVisible) {
                    DictRuleDebugTips(
                        onWordClick = onWordClick,
                        onClearLogsClick = onClearLogsClick,
                        onClearHistoryClick = onClearHistoryClick,
                    )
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
                    val emptyTitle: String? = stringResource(R.string.dict_rule_debug_empty)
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
                        items(state.logs) { line ->
                            Text(
                                text = line.text,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = if (line.isError) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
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
}

/** 提示面板：三个测试词 + 两个快捷操作，对应旧布局里那五行 `TextView` 按钮。 */
@Composable
private fun DictRuleDebugTips(
    onWordClick: (String) -> Unit,
    onClearLogsClick: () -> Unit,
    onClearHistoryClick: () -> Unit,
) {

    val fonts = LocalAppFonts.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
        Text(
            text = stringResource(R.string.dict_rule_debug_tip),
            style = MaterialTheme.typography.bodySmall.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = fonts.body,
            ),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
            TestWords.forEach { word ->
                FilterChip(
                    selected = false,
                    onClick = { onWordClick(word) },
                    border = null,
                    label = { Text(text = word, style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                )
            }
        }
        Text(
            text = stringResource(R.string.dict_rule_debug_quick_actions),
            style = MaterialTheme.typography.bodySmall.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = fonts.body,
            ),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
            FilterChip(
                selected = false,
                onClick = onClearLogsClick,
                border = null,
                label = { Text(text = stringResource(R.string.dict_rule_debug_clear_log), style = MaterialTheme.typography.labelMedium, maxLines = 1) },
            )
            FilterChip(
                selected = false,
                onClick = onClearHistoryClick,
                border = null,
                label = { Text(text = stringResource(R.string.dict_rule_debug_clear_history), style = MaterialTheme.typography.labelMedium, maxLines = 1) },
            )
        }
    }
}
