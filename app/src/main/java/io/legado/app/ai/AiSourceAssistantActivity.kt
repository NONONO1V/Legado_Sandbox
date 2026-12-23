package io.legado.app.ai

import android.os.Bundle
import android.widget.Toast
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.ui.config.compose.ConfigPageScaffold
import io.legado.app.ui.mcp.McpManageActivity
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.widget.components.M3Dialog
import io.legado.app.ui.widget.components.M3Input
import io.legado.app.ui.widget.components.M3Sheet
import io.legado.app.utils.startActivity
import io.legado.app.web.mcp.McpToolModule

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
        var localSources by remember { mutableStateOf(emptyList<AiSourceRef>()) }

        LaunchedEffect(pickerVisible) {
            if (pickerVisible) localSources = viewModel.localSources()
        }
        LaunchedEffect(state.message) {
            state.message?.let { message ->
                Toast.makeText(this@AiSourceAssistantActivity, message, Toast.LENGTH_SHORT).show()
                viewModel.clearMessage()
            }
        }
        LaunchedEffect(state.entries.size, state.streaming) {
            val target = if (state.streaming.isNotEmpty()) {
                state.entries.size
            } else {
                state.entries.size - 1
            }
            if (target >= 0) listState.animateScrollToItem(target)
        }

        ConfigPageScaffold(
            title = stringResource(R.string.ai_assistant_title),
            onBack = { finish() },
            actions = {
                IconButton(onClick = { startActivity<AiProviderManageActivity>() }) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = stringResource(R.string.ai_settings),
                    )
                }
                IconButton(onClick = { viewModel.clearChat() }) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.ai_clear_chat),
                    )
                }
            },
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                ToolsStatusRow(
                    disabledModules = state.disabledModules,
                    onClick = { startActivity<McpManageActivity>() },
                )
                HorizontalDivider()
                ContextStatusRow(
                    text = state.contextUsage,
                    onClick = { startActivity<AiContextSettingsActivity>() },
                )
                HorizontalDivider()
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    state = listState,
                    contentPadding = PaddingValues(
                        horizontal = AppSpacing.lg,
                        vertical = AppSpacing.md,
                    ),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                ) {
                    itemsIndexed(state.entries, key = { index, _ -> index }) { _, entry ->
                        EntryCard(entry)
                    }
                    if (state.streaming.isNotEmpty()) {
                        item {
                            EntryCard(AiAssistantEntry(role = "assistant", text = state.streaming))
                        }
                    }
                }
                HorizontalDivider()
                SourceContextBar(
                    source = state.targetedSource,
                    enabled = !state.busy,
                    onPick = { pickerVisible = true },
                    onClear = { viewModel.selectSource(null) },
                )
                InputBar(
                    busy = state.busy,
                    onSend = { viewModel.send(it) },
                )
            }
        }

        SourcePickerSheet(
            show = pickerVisible,
            sources = localSources,
            selectedUrl = state.targetedSource?.url,
            onDismiss = { pickerVisible = false },
            onSelect = { viewModel.selectSource(it) },
        )

        state.pendingConfirmation?.let { pending ->
            ConfirmDialog(
                pending = pending,
                onResult = { viewModel.resolveConfirmation(it) },
            )
        }
    }

    @Composable
    private fun ToolsStatusRow(
        disabledModules: List<McpToolModule>,
        onClick: () -> Unit,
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            Icon(
                imageVector = if (ready) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                contentDescription = null,
                tint = statusColor,
                modifier = Modifier.size(AppIcons.sm),
            )
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodySmall,
                color = statusColor,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(AppIcons.sm),
            )
        }
    }

    @Composable
    private fun ContextStatusRow(text: String, onClick: () -> Unit) {
        val colors = MaterialTheme.colorScheme
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(AppIcons.sm),
            )
        }
    }

    @Composable
    private fun EntryCard(entry: AiAssistantEntry) {
        val colors = MaterialTheme.colorScheme
        val isTool = entry.role == "tool"
        val isUser = entry.role == "user"
        val label = when {
            isTool -> stringResource(R.string.ai_tool_call, entry.toolName.orEmpty())
            isUser -> stringResource(R.string.ai_send)
            else -> stringResource(R.string.ai_assistant_title)
        }
        val containerColor = when {
            isTool -> colors.surfaceContainerLow
            isUser -> colors.primaryContainer
            else -> colors.surfaceContainerHighest
        }
        val textColor = when {
            isTool -> colors.onSurfaceVariant
            isUser -> colors.onPrimaryContainer
            else -> colors.onSurface
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = containerColor),
        ) {
            Column(modifier = Modifier.padding(AppSpacing.md)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = if (entry.isError) colors.error else textColor,
                )
                Text(
                    text = if (isTool) entry.text.take(1200) else entry.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = textColor,
                    modifier = Modifier.padding(top = AppSpacing.xs),
                )
            }
        }
    }

    @Composable
    private fun InputBar(busy: Boolean, onSend: (String) -> Unit) {
        var input by remember { mutableStateOf("") }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            M3Input(
                value = input,
                onValueChange = { input = it },
                placeholder = stringResource(R.string.ai_input_hint),
                enabled = !busy,
                singleLine = false,
                maxLines = 4,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = {
                    val text = input.trim()
                    if (text.isNotEmpty()) {
                        input = ""
                        onSend(text)
                    }
                },
                enabled = !busy && input.isNotBlank(),
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Send,
                    contentDescription = stringResource(R.string.ai_send),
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
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(MaterialTheme.shapes.medium)
                        .background(colors.secondaryContainer)
                        .clickable(enabled = enabled, onClick = onPick)
                        .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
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
                IconButton(
                    onClick = onClear,
                    enabled = enabled,
                    modifier = Modifier.size(36.dp),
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .background(if (selected) colors.secondaryContainer else colors.surfaceContainerLow)
                .clickable(onClick = onClick)
                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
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

    @Composable
    private fun ConfirmDialog(pending: PendingToolConfirmation, onResult: (Boolean) -> Unit) {
        val message = when (pending.toolName) {
            "book_source_save" -> stringResource(R.string.ai_confirm_write_message, pending.description)
            "book_source_debug", "book_search" -> stringResource(R.string.ai_confirm_debug_message)
            else -> stringResource(R.string.ai_tool_call, pending.toolName)
        }
        M3Dialog(
            show = true,
            onDismissRequest = { onResult(false) },
            title = stringResource(R.string.ai_assistant_title),
            startAction = {
                TextButton(onClick = { onResult(false) }) {
                    Text(stringResource(R.string.ai_deny))
                }
            },
            endAction = {
                TextButton(onClick = { onResult(true) }) {
                    Text(stringResource(R.string.ai_allow))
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
