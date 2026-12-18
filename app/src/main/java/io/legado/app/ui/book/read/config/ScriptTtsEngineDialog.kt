package io.legado.app.ui.book.read.config

import android.os.Bundle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.help.tts.TtsEngineSetting
import io.legado.app.help.tts.TtsEngineStore
import io.legado.app.help.tts.TtsScriptEngineClient
import io.legado.app.ui.widget.components.M3Select
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import io.legado.app.ui.widget.components.M3Input
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.width
/**
 * 脚本语音引擎选择弹窗。
 *
 * 这里使用 NG 脚本引擎：
 * 列表里选引擎，展开后由脚本的 `options()` 动态生成表单（apiKey / baseUrl / model 等），
 * 音色从脚本的 `voices()` 拉取并落库。选中、启停、参数、音色只改界面状态，
 * 点确认才统一保存并生效；取消或按返回丢弃本次改动。
 */
class ScriptTtsEngineDialog : BaseComposeDialogFragment() {

    fun interface CallBack {
        fun upSpeakEngineSummary()
    }

    override fun onStart() {
        super.onStart()
        setupFragmentDialogWindow()
    }

    private fun notifyEngineChanged() {
        parentFragmentManager.fragments.forEach { fragment ->
            (fragment as? CallBack)?.upSpeakEngineSummary()
        }
        (activity as? CallBack)?.upSpeakEngineSummary()
    }

    @Composable
    override fun ComposeDialogContent() {

        val fonts = LocalAppFonts.current
        val initialEngines = remember { TtsEngineStore.engines() }
        var engines by remember { mutableStateOf(initialEngines) }
        var selectedId by remember { mutableStateOf(TtsEngineStore.activeEngineId()) }
        var expandedId by remember { mutableStateOf<String?>(null) }
        // 音色目录异步落库后需要重组一次，否则切到别的引擎仍读到旧列表
        var voiceCatalogVersion by remember { mutableStateOf(0) }
        // 从已保存的引擎回填，否则下次打开会回退到脚本默认值，确认时还会把持久化值覆盖成空
        var optionTexts by remember {
            mutableStateOf(initialEngines.associate { it.id to it.optionValues })
        }
        var voiceIds by remember {
            mutableStateOf(
                initialEngines.mapNotNull { engine ->
                    engine.activeVoiceId?.let { engine.id to it }
                }.toMap()
            )
        }

        LaunchedEffect(selectedId) {
            val engine = TtsEngineStore.engine(selectedId) ?: return@LaunchedEffect
            val resolved = withContext(Dispatchers.IO) { TtsEngineStore.ensureVoiceCatalog(engine) }
            voiceCatalogVersion++
            // 已回填（或用户在本次弹窗内改过）就不再覆盖，否则切回来会把用户选的音色冲掉
            if (!voiceIds[engine.id].isNullOrBlank()) return@LaunchedEffect
            val firstVoice = resolved.activeVoiceId?.takeIf { it.isNotBlank() }
                ?: resolved.effectiveVoices().firstOrNull()?.id
            if (!firstVoice.isNullOrBlank()) {
                voiceIds = voiceIds + (engine.id to firstVoice)
            }
        }

        FragmentDialogSurface(
            onDismiss = ::dismiss,
            widthFraction = 0.92f,
            maxWidth = 720.dp,
            // 引擎数量固定且少，按内容收缩即可；maxHeightFraction 只兜底长列表，
            // 不再用 heightFraction 把面板撑到 90% 屏高（那会在列表下方留一大片空白）
            maxHeightFraction = AppDimens.PANEL_MAX_HEIGHT_FRACTION,
            title = stringResource(R.string.speak_engine),
            buttons = {
                                TextButton(onClick = ::dismiss) {
                    Text(text = stringResource(R.string.cancel))
                }
                Spacer(modifier = Modifier.width(AppSpacing.sm))
                Button(onClick = {


                        engines.forEach { engine ->
                            TtsEngineStore.saveEngine(
                                engine.copy(
                                    optionValues = optionTexts[engine.id].orEmpty(),
                                    activeVoiceId = voiceIds[engine.id] ?: engine.activeVoiceId
                                )
                            )
                        }
                        if (selectedId.isNotBlank()) {
                            TtsEngineStore.selectEngine(selectedId)
                            notifyEngineChanged()
                        }
                        dismiss()
                    }) {
                    Text(text = stringResource(R.string.confirm))
                }
            },
        ) {
            if (engines.isEmpty()) {
                Text(
                    text = "没有可用的语音引擎",
                    style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = fonts.body),
                    modifier = Modifier.padding(AppSpacing.lg),
                )
            } else {
                LazyColumn(
                    // fill = false：引擎少时列表按内容高度显示，面板不拉高；
                    // 引擎多到超过外壳高度上限时才收缩并滚动。
                    // 用默认 fill = true 会把列表撑满整个上限，少数引擎时下方空一大片。
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                ) {
                    items(engines, key = { it.id }) { engine ->
                        EngineCard(
                            engine = engine,
                            selected = engine.id == selectedId,
                            expanded = engine.id == expandedId,
                            options = remember(engine.id) {
                                runCatching { TtsScriptEngineClient.loadOptions(engine) }
                                    .getOrDefault(emptyList())
                            },
                            optionValues = optionTexts[engine.id].orEmpty(),
                            voices = remember(engine.id, voiceCatalogVersion) {
                                TtsEngineStore.voices(engine.id).ifEmpty { engine.effectiveVoices() }
                            },
                            selectedVoiceId = voiceIds[engine.id] ?: engine.activeVoiceId,
                            onSelect = {
                                // 只改界面状态，确认时才 selectEngine 生效。
                                selectedId = engine.id
                                // 停用中的引擎被选中时先在本地打开，否则确认后朗读服务会回退到别的引擎。
                                if (!engine.enabled) {
                                    engines = engines.map {
                                        if (it.id == engine.id) it.copy(enabled = true) else it
                                    }
                                }
                            },
                            onEnabledChange = { enabled ->
                                // 启停同样先留在本地，确认时随 saveEngine 一起落盘。
                                val updated = engines.map {
                                    if (it.id == engine.id) it.copy(enabled = enabled) else it
                                }
                                engines = updated
                                if (!enabled && selectedId == engine.id) {
                                    // 回退目标从本地列表算，store 里的启停还没改。
                                    selectedId = updated.firstOrNull { it.enabled }?.id.orEmpty()
                                }
                            },
                            onExpand = {
                                expandedId = if (expandedId == engine.id) null else engine.id
                            },
                            onOptionChange = { key, value ->
                                // 只改界面状态，确认时统一保存。
                                val updated = optionTexts[engine.id].orEmpty() + (key to value)
                                optionTexts = optionTexts + (engine.id to updated)
                            },
                            onVoiceChange = { id ->
                                voiceIds = voiceIds + (engine.id to id)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EngineCard(
    engine: TtsEngineSetting,
    selected: Boolean,
    expanded: Boolean,
    options: List<io.legado.app.help.tts.TtsScriptOption>,
    optionValues: Map<String, String>,
    voices: List<io.legado.app.help.tts.TtsVoice>,
    selectedVoiceId: String?,
    onSelect: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    onExpand: () -> Unit,
    onOptionChange: (String, String) -> Unit,
    onVoiceChange: (String) -> Unit,
) {

    val fonts = LocalAppFonts.current
    // 同一时刻只展开一个下拉，避免多个 Popup 叠加
    var expandedSelectKey by remember { mutableStateOf<String?>(null) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(AppSpacing.lg)) {

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = selected, onClick = onSelect)
                            Spacer(Modifier.padding(horizontal = AppSpacing.xs))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = engine.name,
                                    style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface, fontFamily = fonts.body),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = engine.url.ifBlank { "脚本引擎" },
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontFamily = fonts.body,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Switch(checked = engine.enabled, onCheckedChange = onEnabledChange)
                            IconButton(onClick = onExpand) {
                                Icon(imageVector = Icons.Outlined.ExpandMore, contentDescription = stringResource(R.string.speak_engine), modifier = Modifier.graphicsLayer { rotationZ = if (expanded) 180f else 0f }, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (expanded) {
                            Spacer(Modifier.height(AppSpacing.sm))
                            options.forEach { option ->
                                val key = option.safeKey
                                val currentValue = optionValues[key] ?: option.defaultValue.orEmpty()
                                when (option.normalizedType) {
                                    "select" -> {
                                        val values = option.safeValues
                                        if (values.isEmpty()) {
                                            // 声明了 select 但脚本没给候选，回退成普通输入框
                                            OptionLabel(option.displayLabel)
                                            Spacer(Modifier.height(AppSpacing.xs))
                                            OutlinedTextField(value = currentValue, onValueChange = { onOptionChange(key, it) }, modifier = Modifier.fillMaxWidth())
                                        } else {
                                            M3Select(
                                                value = values.firstOrNull { it.value == currentValue }?.label
                                                    ?: currentValue.ifBlank { values.first().label },
                                                expanded = expandedSelectKey == key,
                                                onExpandedChange = { open ->
                                                    expandedSelectKey = if (open) key else null
                                                },
                                                modifier = Modifier.fillMaxWidth(),
                                                label = { OptionLabel(option.displayLabel) },
                                            ) { dismiss ->
                                                values.forEach { item ->
                                                    DropdownMenuItem(onClick = {
                                                            onOptionChange(key, item.value)
                                                            dismiss()
                                                        }, text = { Text(text = item.label) })
                                                }
                                            }
                                        }
                                    }
                                    "boolean" -> {
                                        OptionLabel(option.displayLabel)
                                        Spacer(Modifier.height(AppSpacing.xs))
                                        Switch(checked = currentValue.equals("true", ignoreCase = true), onCheckedChange = { checked ->
                                                onOptionChange(key, checked.toString())
                                            },)
                                    }
                                    else -> {
                                        // 标签独立写在输入框上方：输入框的 placeholder 叠加在输入框内，
                                        // 有默认值时标签与值挤在一起，看起来像乱码。
                                        OptionLabel(option.displayLabel)
                                        Spacer(Modifier.height(AppSpacing.xs))
                                        M3Input(
                                            value = currentValue,
                                            onValueChange = { onOptionChange(key, it) },
                                            modifier = Modifier.fillMaxWidth(),
                                            isPassword = option.normalizedType == "password",
                                        )
                                    }
                                }
                                Spacer(Modifier.height(AppSpacing.sm))
                            }
                            if (voices.isNotEmpty()) {
                                Text(
                                    text = stringResource(R.string.tts_voice),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontFamily = fonts.body,
                                    ),
                                )
                                voices.forEach { voice ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        RadioButton(selected = voice.id == selectedVoiceId, onClick = { onVoiceChange(voice.id) })
                                        Spacer(Modifier.padding(horizontal = AppSpacing.xs))
                                        Text(
                                            text = voice.name,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                color = MaterialTheme.colorScheme.onSurface,
                                                fontFamily = fonts.body,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }

        }
    }
}

@Composable
private fun OptionLabel(text: String) {

    val fonts = LocalAppFonts.current
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall.copy(
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontFamily = fonts.body,
        ),
    )
}
