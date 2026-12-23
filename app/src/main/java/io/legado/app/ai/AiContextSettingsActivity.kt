package io.legado.app.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.ui.config.compose.ConfigPageScaffold
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.widget.components.M3Slider

/** AI 助手上下文窗口与自动压缩阈值设置页。 */
class AiContextSettingsActivity : BaseComposeActivity() {

    @Composable
    override fun ComposeContent() {
        var window by remember { mutableStateOf(AiContextSettings.window()) }
        var threshold by remember { mutableStateOf(AiContextSettings.thresholdPercent()) }

        ConfigPageScaffold(
            title = stringResource(R.string.ai_context_title),
            onBack = { finish() },
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    horizontal = AppSpacing.lg,
                    vertical = AppSpacing.md,
                ),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
            ) {
                item {
                    Text(
                        text = stringResource(R.string.ai_context_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                        ) {
                            Text(
                                text = stringResource(R.string.ai_context_window),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = stringResource(R.string.ai_context_window_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                                AiContextSettings.WINDOWS.forEach { tokens ->
                                    FilterChip(
                                        selected = window == tokens,
                                        onClick = {
                                            window = tokens
                                            AiContextSettings.setWindow(tokens)
                                        },
                                        label = { Text(AiContextSettings.windowLabel(tokens)) },
                                    )
                                }
                            }
                        }
                    }
                }
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                        ) {
                            Text(
                                text = stringResource(R.string.ai_context_compaction),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            val summary = if (threshold == 0) {
                                stringResource(R.string.ai_context_compaction_off)
                            } else {
                                val tokens = AiContextSettings.formatTokens(
                                    (window.toLong() * threshold / 100).toInt(),
                                )
                                stringResource(R.string.ai_context_compaction_on, threshold, tokens)
                            }
                            Text(
                                text = summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            M3Slider(
                                value = threshold.toFloat(),
                                onValueChange = { value ->
                                    val next = value.toInt().coerceIn(0, AiContextSettings.MAX_THRESHOLD_PERCENT)
                                    threshold = next
                                    AiContextSettings.setThresholdPercent(next)
                                },
                                modifier = Modifier.fillMaxWidth(),
                                valueRange = 0f..AiContextSettings.MAX_THRESHOLD_PERCENT.toFloat(),
                                steps = AiContextSettings.MAX_THRESHOLD_PERCENT / 10 - 1,
                            )
                        }
                    }
                }
            }
        }
    }
}
