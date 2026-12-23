package io.legado.app.ai

import android.os.Bundle
import android.widget.Toast
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.ui.config.compose.ConfigPageScaffold
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.widget.components.M3Dialog
import io.legado.app.ui.widget.components.M3Input
import io.legado.app.utils.openUrl

/** 单个提供商的配置页：地址、密钥、模型、启用状态与连接测试。 */
class AiProviderEditActivity : BaseComposeActivity() {

    private val viewModel by viewModels<AiProviderViewModel>()

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        viewModel.refresh()
    }

    @Composable
    override fun ComposeContent() {
        val providerId = remember {
            intent.getStringExtra(EXTRA_PROVIDER_ID)
                ?: "custom_${System.currentTimeMillis()}"
        }
        val initial = remember(providerId) {
            AiProviderStore.find(providerId) ?: AiProviderConfig(
                id = providerId,
                name = "",
                builtIn = false,
                order = AiProviderStore.all().size,
            )
        }
        val models by viewModel.models.collectAsStateWithLifecycle()
        val loading by viewModel.loading.collectAsStateWithLifecycle()
        val account by viewModel.account.collectAsStateWithLifecycle()
        val message by viewModel.message.collectAsStateWithLifecycle()

        var name by remember { mutableStateOf(initial.name) }
        var baseUrl by remember { mutableStateOf(initial.baseUrl) }
        var modelsUrl by remember { mutableStateOf(initial.modelsUrl) }
        var apiKey by remember { mutableStateOf(AiProviderStore.apiKey(providerId)) }
        var model by remember { mutableStateOf(initial.model) }
        var confirmDelete by remember { mutableStateOf(false) }

        LaunchedEffect(message) {
            message?.let {
                Toast.makeText(this@AiProviderEditActivity, it, Toast.LENGTH_SHORT).show()
                viewModel.clearMessage()
            }
        }

        val currentConfig = AiProviderConfig(
            id = providerId,
            name = name.trim().ifBlank { stringResource(R.string.ai_preset_custom) },
            type = initial.type,
            baseUrl = baseUrl.trim(),
            modelsUrl = modelsUrl.trim(),
            model = model.trim(),
            enabled = initial.enabled,
            builtIn = initial.builtIn,
            order = initial.order,
        )
        val title = if (initial.builtIn) {
            stringResource(R.string.ai_provider_edit)
        } else {
            stringResource(R.string.ai_provider_add)
        }

        ConfigPageScaffold(title = title, onBack = { finish() }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                if (initial.type == AiProviderType.WORKBUDDY) {
                    Text(
                        text = stringResource(R.string.ai_provider_workbuddy_summary),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (account?.reauthorizationRequired == false) {
                        Text(
                            text = stringResource(
                                R.string.ai_signed_in_as,
                                account?.nickname ?: account?.id.orEmpty(),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        OutlinedButton(
                            onClick = { viewModel.loadWorkBuddyModels { model = it } },
                            enabled = !loading,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                if (loading) {
                                    stringResource(R.string.ai_models_fetching)
                                } else {
                                    stringResource(R.string.ai_load_models)
                                },
                            )
                        }
                        OutlinedButton(
                            onClick = { viewModel.signOut() },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.ai_sign_out))
                        }
                    } else {
                        Text(
                            text = stringResource(
                                if (account == null) R.string.ai_workbuddy_not_signed_in
                                else R.string.ai_workbuddy_session_expired,
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Text(
                            text = stringResource(R.string.ai_workbuddy_hint),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Button(
                            onClick = { viewModel.signIn { url -> openUrl(url) } },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.ai_sign_in))
                        }
                        if (account != null) {
                            OutlinedButton(
                                onClick = { viewModel.signOut() },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.ai_sign_out))
                            }
                        }
                    }
                } else {
                    M3Input(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(R.string.ai_provider_name)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    M3Input(
                        value = baseUrl,
                        onValueChange = { baseUrl = it },
                        label = { Text(stringResource(R.string.ai_base_url)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    M3Input(
                        value = modelsUrl,
                        onValueChange = { modelsUrl = it },
                        label = { Text(stringResource(R.string.ai_provider_models_url)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    M3Input(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text(stringResource(R.string.ai_api_key)) },
                        isPassword = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.loadModels(currentConfig, apiKey) },
                            enabled = !loading && baseUrl.isNotBlank() && apiKey.isNotBlank(),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                if (loading) {
                                    stringResource(R.string.ai_models_fetching)
                                } else {
                                    stringResource(R.string.ai_load_models)
                                },
                            )
                        }
                        OutlinedButton(
                            onClick = { viewModel.testConnection(currentConfig, apiKey) },
                            enabled = !loading && baseUrl.isNotBlank() && apiKey.isNotBlank() && model.isNotBlank(),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(stringResource(R.string.ai_provider_test))
                        }
                    }
                    if (!loading && (baseUrl.isBlank() || apiKey.isBlank())) {
                        Text(
                            text = stringResource(
                                if (baseUrl.isBlank()) R.string.ai_models_need_url
                                else R.string.ai_models_need_key,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                val showModelField = when (initial.type) {
                    AiProviderType.WORKBUDDY -> account?.reauthorizationRequired == false
                    AiProviderType.OPENAI_COMPAT -> apiKey.isNotBlank()
                }
                if (showModelField) {
                    if (models.isNotEmpty()) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        ) {
                            for (id in models) {
                                FilterChip(
                                    selected = model == id,
                                    onClick = { model = id },
                                    label = { Text(id) },
                                )
                            }
                        }
                    }
                    M3Input(
                        value = model,
                        onValueChange = { model = it },
                        label = { Text(stringResource(R.string.ai_model)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Button(
                    onClick = {
                        viewModel.save(currentConfig, apiKey)
                        finish()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.save))
                }
                if (initial.builtIn) {
                    OutlinedButton(
                        onClick = {
                            viewModel.resetBuiltIn(providerId)
                            finish()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.ai_provider_reset))
                    }
                } else {
                    OutlinedButton(
                        onClick = { confirmDelete = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.ai_provider_delete))
                    }
                }
            }
        }

        if (confirmDelete) {
            M3Dialog(
                show = true,
                onDismissRequest = { confirmDelete = false },
                title = stringResource(R.string.ai_provider_delete),
                startAction = {
                    TextButton(onClick = { confirmDelete = false }) {
                        Text(stringResource(R.string.cancel))
                    }
                },
                endAction = {
                    TextButton(onClick = {
                        viewModel.delete(providerId)
                        confirmDelete = false
                        finish()
                    }) {
                        Text(stringResource(R.string.confirm))
                    }
                },
            ) {
                Text(
                    text = stringResource(R.string.ai_provider_delete_confirm, currentConfig.name),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
                )
            }
        }
    }

    companion object {
        const val EXTRA_PROVIDER_ID = "providerId"
    }
}
