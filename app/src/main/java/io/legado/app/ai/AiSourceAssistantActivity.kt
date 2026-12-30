package io.legado.app.ai

import android.os.Bundle
import android.widget.Toast
import androidx.activity.viewModels
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.ui.config.compose.ConfigPageScaffold
import io.legado.app.ui.mcp.McpManageActivity
import io.legado.app.ui.shwidget.InlineMarkdown
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.appRadius
import io.legado.app.ui.widget.components.M3Dialog
import io.legado.app.ui.widget.components.M3Input
import io.legado.app.ui.widget.components.M3Sheet
import io.legado.app.utils.startActivity
import io.legado.app.web.mcp.McpToolModule
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * AI 助手页。
 *
 * 入口在「我的 → 服务与系统 → AI 助手」；模型配置、WorkBuddy 登录与工具调用确认都在本页完成。
 * 所有 MCP 工具走进程内桥接，不开启 HTTP 监听。
 */
class AiSourceAssistantActivity : BaseComposeActivity() {

    private val viewModel by viewModels<AiSourceAssistantViewModel>()

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        viewModel.refreshOnEnter()
    }

    override fun onResume() {
        super.onResume()
        // 从 MCP 服务管理页返回后模块开关可能变化，重新计算工具就绪状态
        viewModel.refreshOnEnter()
    }

    @Composable
    override fun ComposeContent() {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        val listState = rememberLazyListState()
        var pickerVisible by remember { mutableStateOf(false) }
        var historyVisible by remember { mutableStateOf(false) }
        var actionMenuExpanded by remember { mutableStateOf(false) }
        var localSources by remember { mutableStateOf(emptyList<AiSourceRef>()) }
        var draft by rememberSaveable { mutableStateOf("") }

        LaunchedEffect(pickerVisible) {
            if (pickerVisible) localSources = viewModel.localSources()
        }
        LaunchedEffect(state.message) {
            state.message?.let { message ->
                Toast.makeText(this@AiSourceAssistantActivity, message, Toast.LENGTH_SHORT).show()
                viewModel.clearMessage()
            }
        }
        val groups = remember(state.entries) { state.entries.toDisplayGroups() }
        LaunchedEffect(groups.size, state.entries.size, state.streaming) {
            val target = if (state.streaming.isNotEmpty()) {
                groups.size
            } else {
                (groups.size - 1).coerceAtLeast(0)
            }
            if (state.streaming.isNotEmpty()) {
                listState.scrollToItem(target)
            } else {
                listState.animateScrollToItem(target)
            }
        }

        ConfigPageScaffold(
            title = stringResource(R.string.ai_assistant_title),
            onBack = { finish() },
            actions = {
                IconButton(onClick = { historyVisible = true }, enabled = !state.busy) {
                    Icon(
                        imageVector = Icons.Outlined.History,
                        contentDescription = stringResource(R.string.ai_history),
                    )
                }
                Box {
                    IconButton(onClick = { actionMenuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Outlined.MoreVert,
                            contentDescription = stringResource(R.string.ai_more_actions),
                        )
                    }
                    DropdownMenu(
                        expanded = actionMenuExpanded,
                        onDismissRequest = { actionMenuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.ai_settings)) },
                            leadingIcon = {
                                Icon(imageVector = Icons.Outlined.Settings, contentDescription = null)
                            },
                            onClick = {
                                actionMenuExpanded = false
                                startActivity<AiProviderManageActivity>()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.ai_clear_chat)) },
                            leadingIcon = {
                                Icon(imageVector = Icons.Outlined.DeleteOutline, contentDescription = null)
                            },
                            enabled = !state.busy,
                            onClick = {
                                actionMenuExpanded = false
                                viewModel.clearChat()
                            },
                        )
                    }
                }
            },
        ) {
            Column(modifier = Modifier.fillMaxSize().imePadding()) {
                StatusStrip(
                    disabledModules = state.disabledModules,
                    contextUsage = state.contextUsage,
                    trustedMode = state.trustedMode,
                    onToggleTrusted = { viewModel.setTrustedMode(it) },
                    onToolsClick = { startActivity<McpManageActivity>() },
                    onContextClick = { startActivity<AiContextSettingsActivity>() },
                )
                HorizontalDivider()
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    state = listState,
                    contentPadding = PaddingValues(
                        horizontal = AppSpacing.lg,
                        vertical = AppSpacing.md,
                    ),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
                ) {
                    if (groups.isEmpty() && state.streaming.isEmpty()) {
                        item(key = "welcome") {
                            WelcomePanel(onPromptSelected = { draft = it })
                        }
                    }
                    itemsIndexed(
                        groups,
                        key = { index, _ -> "${state.activeSessionId}:$index" },
                    ) { index, group ->
                        when (group) {
                            is AiEntryGroup.Message -> MessageBlock(group.entry)
                            is AiEntryGroup.Activity -> ActivityBlock(
                                tools = group.tools,
                                running = state.busy && index == groups.lastIndex,
                            )
                        }
                    }
                    if (state.streaming.isNotEmpty()) {
                        item(key = "streaming") {
                            AssistantMessageBody(text = state.streaming)
                        }
                    }
                    if (state.busy && state.streaming.isEmpty()) {
                        item(key = "thinking") {
                            ThinkingRow()
                        }
                    }
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Column {
                        SourceContextBar(
                            source = state.targetedSource,
                            enabled = !state.busy,
                            onPick = { pickerVisible = true },
                            onClear = { viewModel.selectSource(null) },
                        )
                        InputBar(
                            input = draft,
                            onInputChange = { draft = it },
                            busy = state.busy,
                            onSend = { viewModel.send(it) },
                            onStop = { viewModel.stopGeneration() },
                        )
                    }
                }
            }
        }

        SourcePickerSheet(
            show = pickerVisible,
            sources = localSources,
            selectedUrl = state.targetedSource?.url,
            onDismiss = { pickerVisible = false },
            onSelect = { viewModel.selectSource(it) },
        )

        HistorySheet(
            show = historyVisible,
            sessions = state.sessions,
            activeId = state.activeSessionId,
            onDismiss = { historyVisible = false },
            onSelect = { viewModel.openSession(it) },
            onNew = {
                viewModel.newSession()
                historyVisible = false
            },
            onDelete = { viewModel.deleteSession(it) },
        )

        state.pendingConfirmation?.let { pending ->
            ConfirmDialog(
                pending = pending,
                onResult = { viewModel.resolveConfirmation(it) },
            )
        }
    }

    @Composable
    private fun StatusStrip(
        disabledModules: List<McpToolModule>,
        contextUsage: String,
        trustedMode: Boolean,
        onToggleTrusted: (Boolean) -> Unit,
        onToolsClick: () -> Unit,
        onContextClick: () -> Unit,
    ) {
        val colors = MaterialTheme.colorScheme
        val ready = disabledModules.isEmpty()
        val statusColor = if (ready) colors.primary else colors.error
        val disabledNames = StringBuilder()
        for ((index, module) in disabledModules.withIndex()) {
            if (index > 0) disabledNames.append("、")
            disabledNames.append(stringResource(module.titleRes))
        }
        val statusText = if (ready) {
            stringResource(R.string.ai_tools_ready)
        } else {
            stringResource(R.string.ai_tools_disabled, disabledNames.toString())
        }
        val trustedLabel = stringResource(R.string.ai_trusted_mode)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs),
            shape = MaterialTheme.shapes.medium,
            color = colors.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                ) {
                    Row(
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    ) {
                        FilterChip(
                            selected = false,
                            onClick = onToolsClick,
                            label = {
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (ready) {
                                        Icons.Outlined.CheckCircle
                                    } else {
                                        Icons.Outlined.ErrorOutline
                                    },
                                    contentDescription = null,
                                    tint = statusColor,
                                    modifier = Modifier.size(AppIcons.sm),
                                )
                            },
                        )
                        if (contextUsage.isNotBlank()) {
                            FilterChip(
                                selected = false,
                                onClick = onContextClick,
                                label = {
                                    Text(
                                        text = contextUsage,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                    )
                                },
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                ) {
                    Icon(
                        imageVector = if (trustedMode) Icons.Outlined.LockOpen else Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = if (trustedMode) colors.primary else colors.onSurfaceVariant,
                        modifier = Modifier.size(AppIcons.sm),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = trustedLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.onSurface,
                        )
                        Text(
                            text = stringResource(
                                if (trustedMode) R.string.ai_trusted_mode_summary
                                else R.string.ai_trusted_mode_disabled_summary,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = trustedMode,
                        onCheckedChange = onToggleTrusted,
                        modifier = Modifier.semantics {
                            contentDescription = trustedLabel
                        },
                    )
                }
            }
        }
    }

    @Composable
    private fun MessageBlock(entry: AiAssistantEntry) {
        if (entry.role != "user") {
            AssistantMessageBody(text = entry.text)
            return
        }
        val collapsed = entry.text.length > 80 || entry.text.contains('\n')
        var expanded by remember { mutableStateOf(false) }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            Card(
                modifier = Modifier.widthIn(max = 560.dp),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                ),
            ) {
                Column(modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm)) {
                    Text(
                        text = entry.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = if (expanded || !collapsed) Int.MAX_VALUE else 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (collapsed) {
                        TextButton(
                            onClick = { expanded = !expanded },
                            contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
                            modifier = Modifier.padding(top = AppSpacing.xxs),
                        ) {
                            Text(
                                text = stringResource(
                                    if (expanded) R.string.ai_prompt_collapse else R.string.ai_prompt_expand,
                                ),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun AssistantMessageBody(text: String) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            InlineMarkdown(
                markdown = text,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
            )
        }
    }

    @Composable
    private fun ThinkingRow() {
        Row(
            modifier = Modifier.padding(vertical = AppSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(AppIcons.sm),
                strokeWidth = 2.dp,
            )
            Text(
                text = stringResource(R.string.ai_thinking),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    @Composable
    private fun WelcomePanel(onPromptSelected: (String) -> Unit) {
        val createPrompt = stringResource(R.string.ai_prompt_create_source)
        val fixPrompt = stringResource(R.string.ai_prompt_fix_source)
        val testPrompt = stringResource(R.string.ai_prompt_test_source)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = AppSpacing.xl, bottom = AppSpacing.md),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        ) {
            Column(
                modifier = Modifier.padding(AppSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                Text(
                    text = stringResource(R.string.ai_welcome_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.ai_welcome_summary),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SuggestionChip(
                    onClick = { onPromptSelected(createPrompt) },
                    label = { Text(stringResource(R.string.ai_prompt_create_source_label)) },
                )
                SuggestionChip(
                    onClick = { onPromptSelected(fixPrompt) },
                    label = { Text(stringResource(R.string.ai_prompt_fix_source_label)) },
                )
                SuggestionChip(
                    onClick = { onPromptSelected(testPrompt) },
                    label = { Text(stringResource(R.string.ai_prompt_test_source_label)) },
                )
            }
        }
    }

    @Composable
    private fun ActivityBlock(tools: List<AiAssistantEntry>, running: Boolean) {
        if (tools.isEmpty()) return
        val colors = MaterialTheme.colorScheme
        var expanded by remember { mutableStateOf(false) }
        val failed = tools.any { it.isError }
        val statusText = stringResource(
            when {
                running -> R.string.ai_activity_running
                failed -> R.string.ai_activity_failed
                else -> R.string.ai_activity_done
            },
            tools.size,
        )
        val statusColor = when {
            failed -> colors.error
            running -> colors.primary
            else -> colors.primary
        }
        var steps = ""
        for ((index, tool) in tools.withIndex()) {
            if (index > 0) steps += " → "
            steps += toolLabel(tool.toolName.orEmpty())
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow),
        ) {
            Column(modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = AppSpacing.listItemMinHeight)
                        .clip(RoundedCornerShape(appRadius()))
                        .clickable(
                            interactionSource = null,
                            indication = ripple(color = colors.onSurface),
                            onClick = { expanded = !expanded },
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                ) {
                    Icon(
                        imageVector = when {
                            failed -> Icons.Outlined.ErrorOutline
                            running -> Icons.Outlined.History
                            else -> Icons.Outlined.CheckCircle
                        },
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(AppIcons.sm),
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelMedium,
                        color = statusColor,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = stringResource(
                            if (expanded) R.string.ai_activity_collapse else R.string.ai_activity_expand,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                Text(
                    text = steps,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = AppSpacing.xxs),
                )
                if (expanded) {
                    Column(
                        modifier = Modifier.padding(top = AppSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    ) {
                        for (tool in tools) {
                            ToolStepRow(tool)
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun ToolStepRow(entry: AiAssistantEntry) {
        val colors = MaterialTheme.colorScheme
        val summary = remember(entry.text, entry.toolName) {
            AiToolResultSummary.summarize(entry.toolName, entry.text)
        }
        var rawExpanded by remember { mutableStateOf(false) }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
            color = colors.surfaceContainerLowest,
        ) {
            Column(modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                ) {
                    Icon(
                        imageVector = if (entry.isError) Icons.Outlined.ErrorOutline else Icons.Outlined.Check,
                        contentDescription = null,
                        tint = if (entry.isError) colors.error else colors.primary,
                        modifier = Modifier.size(AppIcons.sm),
                    )
                    Text(
                        text = toolLabel(entry.toolName.orEmpty()),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (entry.isError) colors.error else colors.onSurface,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    TextButton(
                        onClick = { rawExpanded = !rawExpanded },
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
                    ) {
                        Text(
                            text = stringResource(
                                if (rawExpanded) R.string.ai_tool_output_hide else R.string.ai_tool_output_show,
                            ),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
                Text(
                    text = stringResource(summary.messageRes, *summary.args.toTypedArray()),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(start = AppSpacing.xl, bottom = AppSpacing.xxs),
                )
                if (rawExpanded) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        shape = MaterialTheme.shapes.small,
                        color = colors.surfaceContainerLow,
                    ) {
                        Column(
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(AppSpacing.sm),
                        ) {
                            Text(
                                text = entry.text,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun toolLabel(name: String): String = when (name) {
        "book_source_list" -> stringResource(R.string.ai_tool_label_list)
        "book_source_stats_get" -> stringResource(R.string.ai_tool_label_stats)
        "book_source_get" -> stringResource(R.string.ai_tool_label_get)
        "book_source_explore_kinds_get" -> stringResource(R.string.ai_tool_label_kinds)
        "explore_books" -> stringResource(R.string.ai_tool_label_explore_books)
        "explore_book_info" -> stringResource(R.string.ai_tool_label_explore_info)
        "network_log_list" -> stringResource(R.string.ai_tool_label_network_list)
        "network_log_get" -> stringResource(R.string.ai_tool_label_network_get)
        "debug_log_list" -> stringResource(R.string.ai_tool_label_debug_list)
        "debug_log_get" -> stringResource(R.string.ai_tool_label_debug_get)
        "book_source_save" -> stringResource(R.string.ai_tool_label_save)
        "book_source_set_enabled" -> stringResource(R.string.ai_tool_label_enabled)
        "book_source_debug" -> stringResource(R.string.ai_tool_label_debug)
        "book_search" -> stringResource(R.string.ai_tool_label_search)
        else -> when {
            name.endsWith("_delete") || name.endsWith("_clear") ->
                stringResource(R.string.ai_tool_label_delete)
            name.startsWith("bookshelf_") -> stringResource(R.string.ai_tool_label_bookshelf)
            name.startsWith("rss_") -> stringResource(R.string.ai_tool_label_rss)
            name.startsWith("settings_") -> stringResource(R.string.ai_tool_label_settings)
            else -> name
        }
    }

    @Composable
    private fun InputBar(
        input: String,
        onInputChange: (String) -> Unit,
        busy: Boolean,
        onSend: (String) -> Boolean,
        onStop: () -> Unit,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            M3Input(
                value = input,
                onValueChange = onInputChange,
                placeholder = stringResource(R.string.ai_input_hint),
                enabled = !busy,
                singleLine = false,
                maxLines = 4,
                modifier = Modifier.weight(1f),
            )
            FilledIconButton(
                onClick = {
                    if (busy) {
                        onStop()
                    } else {
                        val text = input.trim()
                        if (text.isNotEmpty() && onSend(text)) {
                            onInputChange("")
                        }
                    }
                },
                enabled = busy || input.isNotBlank(),
                colors = if (busy) {
                    IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    )
                } else {
                    IconButtonDefaults.filledIconButtonColors()
                },
            ) {
                Icon(
                    imageVector = if (busy) Icons.Outlined.Close else Icons.AutoMirrored.Outlined.Send,
                    contentDescription = stringResource(
                        if (busy) R.string.ai_stop_generation else R.string.ai_send,
                    ),
                )
            }
        }
    }


    /** 输入区上方的书源上下文条：未指定时为附加入口，已指定时展示紧凑书源卡片。 */
    @Composable
    private fun SourceContextBar(
        source: AiSourceRef?,
        enabled: Boolean,
        onPick: () -> Unit,
        onClear: () -> Unit,
    ) {
        val colors = MaterialTheme.colorScheme
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (source == null) {
                FilterChip(
                    selected = false,
                    onClick = onPick,
                    enabled = enabled,
                    label = {
                        Text(
                            text = stringResource(R.string.ai_pick_source),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.LibraryBooks,
                            contentDescription = null,
                            modifier = Modifier.size(AppIcons.sm),
                        )
                    },
                )
                Text(
                    text = stringResource(R.string.ai_pick_source_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = AppSpacing.sm),
                )
            } else {
                Surface(
                    onClick = onPick,
                    enabled = enabled,
                    modifier = Modifier.weight(1f),
                    shape = MaterialTheme.shapes.medium,
                    color = colors.secondaryContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.LibraryBooks,
                            contentDescription = null,
                            tint = colors.onSecondaryContainer,
                            modifier = Modifier.size(AppIcons.sm),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = source.name,
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = source.url,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSecondaryContainer.copy(alpha = 0.75f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(
                            imageVector = Icons.Outlined.ChevronRight,
                            contentDescription = null,
                            tint = colors.onSecondaryContainer,
                            modifier = Modifier.size(AppIcons.sm),
                        )
                    }
                }
                IconButton(
                    onClick = onClear,
                    enabled = enabled,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.ai_pick_source_clear),
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(AppIcons.sm),
                    )
                }
            }
        }
    }

    /** 本地书源选择抽屉：顶部搜索、不限定选项、轻量书源列表与选中标记。 */
    @Composable
    private fun SourcePickerSheet(
        show: Boolean,
        sources: List<AiSourceRef>,
        selectedUrl: String?,
        onDismiss: () -> Unit,
        onSelect: (AiSourceRef?) -> Unit,
    ) {
        var query by remember { mutableStateOf("") }
        val filtered = remember(sources, query) {
            val keyword = query.trim()
            if (keyword.isEmpty()) sources else sources.filter {
                it.name.contains(keyword, ignoreCase = true) ||
                    it.url.contains(keyword, ignoreCase = true) ||
                    it.group.orEmpty().contains(keyword, ignoreCase = true)
            }
        }
        M3Sheet(
            show = show,
            onDismissRequest = {
                query = ""
                onDismiss()
            },
            title = stringResource(R.string.ai_pick_source_title),
            subtitle = stringResource(R.string.ai_pick_source_subtitle),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.lg)
                    .padding(bottom = AppSpacing.lg),
            ) {
                M3Input(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = stringResource(R.string.ai_pick_source_search),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            modifier = Modifier.size(AppIcons.sm),
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(AppSpacing.sm))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                ) {
                    item {
                        SourceOptionRow(
                            title = stringResource(R.string.ai_pick_source_none),
                            subtitle = stringResource(R.string.ai_pick_source_none_hint),
                            selected = selectedUrl == null,
                            onClick = {
                                onSelect(null)
                                query = ""
                                onDismiss()
                            },
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = AppSpacing.xs))
                    }
                    if (filtered.isEmpty()) {
                        item {
                            Text(
                                text = stringResource(
                                    if (sources.isEmpty()) R.string.ai_pick_source_empty
                                    else R.string.ai_pick_source_no_match,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = AppSpacing.md),
                            )
                        }
                    } else {
                        items(filtered, key = { it.url }) { source ->
                            SourceOptionRow(
                                title = source.name,
                                subtitle = listOfNotNull(
                                    source.group?.takeIf { it.isNotBlank() },
                                    source.url,
                                ).joinToString(" · "),
                                enabled = source.enabled,
                                selected = source.url == selectedUrl,
                                onClick = {
                                    onSelect(source)
                                    query = ""
                                    onDismiss()
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun SourceOptionRow(
        title: String,
        subtitle: String,
        enabled: Boolean? = null,
        selected: Boolean,
        onClick: () -> Unit,
    ) {
        val colors = MaterialTheme.colorScheme
        Surface(
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = if (selected) colors.secondaryContainer else colors.surfaceContainerLow,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (selected) colors.onSecondaryContainer else colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (enabled == false) {
                            Text(
                                text = stringResource(R.string.ai_pick_source_disabled),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.error,
                            )
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) {
                            colors.onSecondaryContainer.copy(alpha = 0.75f)
                        } else {
                            colors.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (selected) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(AppIcons.sm),
                    )
                }
            }
        }
    }

    /** 多会话历史抽屉：新建、切换与删除对话，当前会话高亮。 */
    @Composable
    private fun HistorySheet(
        show: Boolean,
        sessions: List<AiChatSession>,
        activeId: String?,
        onDismiss: () -> Unit,
        onSelect: (String) -> Unit,
        onNew: () -> Unit,
        onDelete: (String) -> Unit,
    ) {
        val formatter = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }
        val currentLabel = stringResource(R.string.ai_history_current)
        M3Sheet(
            show = show,
            onDismissRequest = onDismiss,
            title = stringResource(R.string.ai_history),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.lg)
                    .padding(bottom = AppSpacing.lg),
            ) {
                TextButton(onClick = onNew) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = null,
                        modifier = Modifier.size(AppIcons.sm),
                    )
                    Text(
                        text = stringResource(R.string.ai_history_new),
                        modifier = Modifier.padding(start = AppSpacing.xs),
                    )
                }
                if (sessions.isEmpty()) {
                    Text(
                        text = stringResource(R.string.ai_history_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = AppSpacing.md),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    ) {
                        items(sessions, key = { it.id }) { session ->
                            val current = session.id == activeId
                            val colors = MaterialTheme.colorScheme
                            val subtitle = if (current) {
                                "${formatter.format(session.updatedAt)} · $currentLabel"
                            } else {
                                formatter.format(session.updatedAt)
                            }
                            Surface(
                                onClick = {
                                    onSelect(session.id)
                                    onDismiss()
                                },
                                modifier = Modifier
                                    .fillMaxWidth(),
                                shape = MaterialTheme.shapes.medium,
                                color = if (current) colors.secondaryContainer else colors.surfaceContainerLow,
                            ) {
                                Row(
                                    modifier = Modifier.padding(
                                        horizontal = AppSpacing.md,
                                        vertical = AppSpacing.sm,
                                    ),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = session.title.ifBlank {
                                                stringResource(R.string.ai_history_untitled)
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (current) colors.onSecondaryContainer else colors.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (current) {
                                                colors.onSecondaryContainer.copy(alpha = 0.75f)
                                            } else {
                                                colors.onSurfaceVariant
                                            },
                                        )
                                    }
                                    IconButton(onClick = { onDelete(session.id) }) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = stringResource(R.string.ai_history_delete),
                                            tint = colors.onSurfaceVariant,
                                            modifier = Modifier.size(AppIcons.sm),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun ConfirmDialog(pending: PendingToolConfirmation, onResult: (Boolean) -> Unit) {
        val message = when (pending.toolName) {
            "book_source_debug", "book_search" -> stringResource(R.string.ai_confirm_debug_message)
            else -> stringResource(
                R.string.ai_confirm_write_message,
                pending.description.ifBlank { pending.toolName },
            )
        }
        M3Dialog(
            show = true,
            onDismissRequest = { onResult(false) },
            title = stringResource(R.string.ai_assistant_title),
            bottomBar = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm, Alignment.End),
                ) {
                    TextButton(onClick = { onResult(false) }) {
                        Text(stringResource(R.string.ai_deny))
                    }
                    TextButton(onClick = { onResult(true) }) {
                        Text(stringResource(R.string.ai_allow))
                    }
                }
            },
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
            )
        }
    }
}
