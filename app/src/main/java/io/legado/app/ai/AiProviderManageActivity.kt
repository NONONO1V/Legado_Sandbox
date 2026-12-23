package io.legado.app.ai

import android.os.Bundle
import android.widget.Toast
import androidx.activity.viewModels
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.ui.config.compose.ConfigPageScaffold
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.widget.components.M3Dialog
import io.legado.app.utils.startActivity
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** AI 提供商管理页：独立维护各服务商的地址、密钥、模型与启用状态，长按左侧抓手拖动排序。 */
class AiProviderManageActivity : BaseComposeActivity() {

    private val viewModel by viewModels<AiProviderViewModel>()

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        viewModel.refresh()
    }

    override fun onResume() {
        super.onResume()
        viewModel.refresh()
    }

    @Composable
    override fun ComposeContent() {
        val providers by viewModel.providers.collectAsStateWithLifecycle()
        val activeId by viewModel.activeId.collectAsStateWithLifecycle()
        val keyConfigured by viewModel.keyConfigured.collectAsStateWithLifecycle()
        val account by viewModel.account.collectAsStateWithLifecycle()
        val message by viewModel.message.collectAsStateWithLifecycle()
        var searchVisible by remember { mutableStateOf(false) }
        var query by remember { mutableStateOf("") }
        var pendingDelete by remember { mutableStateOf<AiProviderConfig?>(null) }

        // 拖拽过程中使用本地顺序，避免流回冲导致跳动；松手后再整体提交一次
        var localProviders by remember(providers) { mutableStateOf(providers) }
        val lazyListState = rememberLazyListState()
        val reorderableState = rememberReorderableLazyListState(lazyListState) { from, to ->
            localProviders = localProviders.toMutableList().apply {
                if (isEmpty()) return@apply
                val fromIndex = from.index.coerceIn(0, lastIndex)
                val toIndex = to.index.coerceIn(0, lastIndex)
                if (fromIndex in indices && toIndex in indices) {
                    add(toIndex, removeAt(fromIndex))
                }
            }
        }
        LaunchedEffect(reorderableState.isAnyItemDragging) {
            if (!reorderableState.isAnyItemDragging &&
                localProviders.map { it.id } != providers.map { it.id }
            ) {
                AiProviderStore.reorder(localProviders.map { it.id })
                viewModel.refresh()
            }
        }
        // 搜索态下只显示子集，按子集重排会打乱被过滤项的顺序，因此禁用拖动
        val canDrag = query.isBlank()

        LaunchedEffect(message) {
            message?.let {
                Toast.makeText(this@AiProviderManageActivity, it, Toast.LENGTH_SHORT).show()
                viewModel.clearMessage()
            }
        }
        ConfigPageScaffold(
            title = stringResource(R.string.ai_providers_title),
            onBack = { finish() },
            actions = {
                IconButton(
                    onClick = {
                        searchVisible = !searchVisible
                        if (!searchVisible) query = ""
                    },
                ) {
                    Icon(
                        imageVector = if (searchVisible) Icons.Outlined.Close else Icons.Outlined.Search,
                        contentDescription = stringResource(R.string.ai_provider_search),
                    )
                }
                IconButton(onClick = {
                    startActivity<AiProviderEditActivity>()
                }) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = stringResource(R.string.ai_provider_add),
                    )
                }
            },
            searchQuery = if (searchVisible) query else null,
            onSearchQueryChange = if (searchVisible) ({ query = it }) else null,
        ) {
            val visible = localProviders.filter { config ->
                query.isBlank() ||
                    config.name.contains(query, ignoreCase = true) ||
                    config.baseUrl.contains(query, ignoreCase = true)
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = lazyListState,
                contentPadding = PaddingValues(
                    horizontal = AppSpacing.lg,
                    vertical = AppSpacing.md,
                ),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                items(
                    count = visible.size,
                    key = { visible[it].id },
                ) { index ->
                    val config = visible[index]
                    ReorderableItem(reorderableState, key = config.id) { isDragging ->
                        ProviderCard(
                            config = config,
                            isActive = config.id == activeId,
                            hasKey = keyConfigured[config.id] == true,
                            workBuddyAccount = account,
                            dragModifier = Modifier
                                .zIndex(if (isDragging) 1f else 0f)
                                .then(if (canDrag) Modifier.longPressDraggableHandle() else Modifier),
                            onEdit = {
                                startActivity<AiProviderEditActivity> {
                                    putExtra(AiProviderEditActivity.EXTRA_PROVIDER_ID, config.id)
                                }
                            },
                            onSetActive = { viewModel.setActive(config.id) },
                            onToggle = { enabled -> viewModel.setEnabled(config.id, enabled) },
                            onDelete = { pendingDelete = config },
                        )
                    }
                }
            }
        }

        pendingDelete?.let { config ->
            M3Dialog(
                show = true,
                onDismissRequest = { pendingDelete = null },
                title = stringResource(R.string.ai_provider_delete),
                startAction = {
                    TextButton(onClick = { pendingDelete = null }) {
                        Text(stringResource(R.string.cancel))
                    }
                },
                endAction = {
                    TextButton(onClick = {
                        viewModel.delete(config.id)
                        pendingDelete = null
                    }) {
                        Text(stringResource(R.string.confirm))
                    }
                },
            ) {
                Text(
                    text = stringResource(R.string.ai_provider_delete_confirm, config.name),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
                )
            }
        }
    }
}

@Composable
private fun ProviderCard(
    config: AiProviderConfig,
    isActive: Boolean,
    hasKey: Boolean,
    workBuddyAccount: AiWorkBuddyAccount?,
    dragModifier: Modifier,
    onEdit: () -> Unit,
    onSetActive: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            Icon(
                imageVector = Icons.Outlined.DragIndicator,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = dragModifier.size(AppIcons.sm),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onEdit),
                    ) {
                        Text(
                            text = config.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val subtitle = if (config.type == AiProviderType.WORKBUDDY) {
                            stringResource(R.string.ai_provider_workbuddy_summary)
                        } else {
                            config.baseUrl.ifBlank { stringResource(R.string.ai_base_url) }
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    val enabledLabel = stringResource(R.string.ai_provider_enabled)
                    Switch(
                        checked = config.enabled,
                        onCheckedChange = onToggle,
                        modifier = Modifier.semantics { contentDescription = enabledLabel },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                ) {
                    if (isActive) {
                        AssistChip(
                            onClick = {},
                            enabled = false,
                            label = { Text(stringResource(R.string.ai_provider_active)) },
                        )
                    } else {
                        TextButton(onClick = onSetActive) {
                            Text(stringResource(R.string.ai_provider_set_active))
                        }
                    }
                    TextButton(onClick = onEdit) {
                        Text(stringResource(R.string.ai_provider_edit))
                    }
                    when (config.type) {
                        AiProviderType.WORKBUDDY -> {
                            val expired = workBuddyAccount?.reauthorizationRequired == true
                            val status = when {
                                workBuddyAccount == null -> stringResource(R.string.ai_workbuddy_not_signed_in)
                                expired -> stringResource(R.string.ai_workbuddy_session_expired)
                                else -> stringResource(R.string.ai_workbuddy_signed_in)
                            }
                            Text(
                                text = status,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (workBuddyAccount == null || expired) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                            )
                        }
                        AiProviderType.OPENAI_COMPAT -> if (!hasKey) {
                            Text(
                                text = stringResource(R.string.ai_provider_no_key),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                                maxLines = 1,
                            )
                        }
                    }
                }
                if (!config.builtIn) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(onClick = onDelete) {
                            Text(stringResource(R.string.delete))
                        }
                    }
                }
            }
        }
    }
}
