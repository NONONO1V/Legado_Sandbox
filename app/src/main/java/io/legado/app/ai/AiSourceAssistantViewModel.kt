package io.legado.app.ai

import android.app.Application
import androidx.lifecycle.viewModelScope
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import io.legado.app.R
import io.legado.app.base.BaseViewModel
import io.legado.app.data.appDb
import io.legado.app.utils.stackTraceStr
import io.legado.app.web.mcp.McpToolModule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 一次请求本地确认的工具调用。 */
data class PendingToolConfirmation(
    val toolName: String,
    val description: String,
)

data class AiAssistantUiState(
    val entries: List<AiAssistantEntry> = emptyList(),
    val busy: Boolean = false,
    val streaming: String = "",
    /** 当前激活的提供商；由「提供商」管理页维护 */
    val provider: AiProviderConfig? = AiProviderStore.active(),
    val pendingConfirmation: PendingToolConfirmation? = null,
    /** 白名单工具依赖但被关闭的 MCP 模块；为空表示工具就绪 */
    val disabledModules: List<McpToolModule> = emptyList(),
    /** 当前上下文占用与压缩状态摘要，点击可进入设置 */
    val contextUsage: String = "",
    /** 用户指定的本地书源；为空表示不限定 */
    val targetedSource: AiSourceRef? = null,
    val message: String? = null,
)

/**
 * AI 书源助手状态机。
 *
 * 模型通过 OpenAI 兼容 `tool_calls` 协议请求工具，工具经 [McpToolBridge] 在进程内调用
 * 原生 MCP 内核；写与调试类工具执行前挂起并等待本地确认。
 */
class AiSourceAssistantViewModel(application: Application) : BaseViewModel(application) {

    private val _uiState = MutableStateFlow(AiAssistantUiState())
    val uiState = _uiState.asStateFlow()

    private val messages = mutableListOf<AiChatMessage>()
    private var confirmation: CompletableDeferred<Boolean>? = null
    private var tools: List<JsonObject> = emptyList()

    init {
        tools = McpToolBridge.toolDefinitions()
    }

    fun refreshOnEnter() {
        _uiState.update {
            it.copy(
                provider = AiProviderStore.active(),
                disabledModules = McpToolBridge.disabledRequiredModules(),
                contextUsage = contextUsageText(),
            )
        }
    }

    /** 读取本地书源轻量投影，供选择器搜索与展示。 */
    suspend fun localSources(): List<AiSourceRef> = withContext(IO) {
        appDb.bookSourceDao.allListLite.map {
            AiSourceRef(
                url = it.bookSourceUrl,
                name = it.bookSourceName,
                group = it.bookSourceGroup,
                enabled = it.enabled,
            )
        }
    }

    fun selectSource(source: AiSourceRef?) {
        _uiState.update { it.copy(targetedSource = source) }
        val index = messages.indexOfFirst { it.role == "system" }
        if (index >= 0) {
            messages[index] = AiChatMessage(role = "system", content = buildSystemPrompt(source))
        }
        _uiState.update { it.copy(contextUsage = contextUsageText()) }
    }

    fun clearMessage() = _uiState.update { it.copy(message = null) }

    fun clearChat() {
        messages.clear()
        _uiState.update {
            it.copy(entries = emptyList(), streaming = "", message = null, contextUsage = contextUsageText())
        }
    }

    fun resolveConfirmation(allow: Boolean) {
        confirmation?.complete(allow)
    }

    fun send(prompt: String) {
        val text = prompt.trim()
        if (text.isEmpty() || _uiState.value.busy) return
        val state = _uiState.value
        val provider = state.provider
        val model = provider?.model.orEmpty()
        val ready = provider != null && provider.enabled && model.isNotBlank() && when (provider.type) {
            AiProviderType.OPENAI_COMPAT ->
                provider.baseUrl.isNotBlank() && AiProviderStore.apiKey(provider.id).isNotBlank()
            AiProviderType.WORKBUDDY -> WorkBuddyAuth.hasCredentials()
        }
        if (!ready) {
            val hint = if (provider?.type == AiProviderType.WORKBUDDY &&
                !WorkBuddyAuth.hasCredentials()
            ) {
                if (WorkBuddyAuth.account() == null) {
                    context.getString(R.string.ai_workbuddy_sign_in_required)
                } else {
                    context.getString(R.string.ai_workbuddy_session_expired)
                }
            } else {
                context.getString(R.string.ai_no_config)
            }
            _uiState.update { it.copy(message = hint) }
            return
        }
        messages.add(AiChatMessage(role = "user", content = text))
        _uiState.update {
            it.copy(
                entries = it.entries + AiAssistantEntry(role = "user", text = text),
                busy = true,
                streaming = "",
                message = null,
                contextUsage = contextUsageText(),
            )
        }
        val targeted = state.targetedSource
        viewModelScope.launch {
            runCatching { runAssistantLoop(provider, model, targeted) }
                .onFailure { error -> showError(error) }
                .also {
                    _uiState.update {
                        state -> state.copy(busy = false, streaming = "", contextUsage = contextUsageText())
                    }
                }
        }
    }

    private suspend fun runAssistantLoop(
        provider: AiProviderConfig,
        model: String,
        targetedSource: AiSourceRef?,
    ) {
        if (messages.none { it.role == "system" }) {
            messages.add(0, AiChatMessage(role = "system", content = buildSystemPrompt(targetedSource)))
        }
        if (tools.isEmpty()) tools = McpToolBridge.toolDefinitions()
        repeat(MAX_TOOL_ROUNDS) {
            val compacted = AiContextCompactor.compactIfNeeded(provider, model, messages)
            if (compacted) {
                _uiState.update {
                    it.copy(
                        message = context.getString(R.string.ai_context_compacted),
                        contextUsage = contextUsageText(),
                    )
                }
            }
            val result = AiChatClient.complete(
                config = provider,
                model = model,
                messages = messages.toList(),
                tools = tools,
                onDelta = { piece -> _uiState.update { state -> state.copy(streaming = state.streaming + piece) } },
            )
            val assistantText = result.content.trim()
            messages.add(
                AiChatMessage(
                    role = "assistant",
                    content = assistantText.ifEmpty { null },
                    toolCalls = result.toolCalls,
                ),
            )
            if (assistantText.isNotEmpty()) {
                _uiState.update { state ->
                    state.copy(
                        streaming = "",
                        entries = state.entries + AiAssistantEntry(role = "assistant", text = assistantText),
                    )
                }
            } else {
                _uiState.update { it.copy(streaming = "") }
            }
            if (result.toolCalls.isEmpty()) return
            for (call in result.toolCalls) {
                val arguments = runCatching { JsonParser.parseString(call.arguments).asJsonObject }
                    .getOrDefault(JsonObject())
                val output = McpToolBridge.call(
                    name = call.name,
                    arguments = arguments,
                    confirm = ::askConfirmation,
                )
                messages.add(
                    AiChatMessage(
                        role = "tool",
                        toolCallId = call.id,
                        name = call.name,
                        content = output,
                    ),
                )
                val failed = runCatching {
                    JsonParser.parseString(output).asJsonObject.get("ok")?.asBoolean == false
                }.getOrDefault(true)
                _uiState.update { state ->
                    state.copy(
                        entries = state.entries + AiAssistantEntry(
                            role = "tool",
                            text = output,
                            toolName = call.name,
                            isError = failed,
                        ),
                    )
                }
            }
        }
        _uiState.update {
            it.copy(
                entries = it.entries + AiAssistantEntry(
                    role = "assistant",
                    text = context.getString(R.string.ai_round_limit, MAX_TOOL_ROUNDS),
                ),
            )
        }
    }

    private suspend fun askConfirmation(toolName: String, description: String): Boolean {
        val deferred = CompletableDeferred<Boolean>()
        confirmation = deferred
        _uiState.update { it.copy(pendingConfirmation = PendingToolConfirmation(toolName, description)) }
        return try {
            deferred.await()
        } finally {
            confirmation = null
            _uiState.update { it.copy(pendingConfirmation = null) }
        }
    }

    private fun buildSystemPrompt(source: AiSourceRef? = _uiState.value.targetedSource): String =
        buildString {
            append("你是 Legado 阅读器的书源编写与调试助手。")
            append("请使用提供的 MCP 工具读取现有书源、保存书源、执行搜索与发现调试，根据调试日志迭代修正规则。")
            append("保存书源前先使用 book_source_get 读取同源，避免覆盖已有字段；")
            append("书源 JSON 字段必须严格遵循下方 schema；")
            append("不要调用删除类工具。回答使用简洁中文。\n\n")
            if (source != null) {
                append("当前已指定本地书源：").append(source.name)
                    .append("（").append(source.url).append("，")
                    .append(if (source.enabled) "已启用" else "已停用")
                if (!source.group.isNullOrBlank()) append("，分组：").append(source.group)
                append("）。")
                append("本轮对话读取、修改、调试书源时默认针对此书源；")
                append("调用 book_source_save 时须保持 bookSourceUrl 与指定书源一致，除非用户明确要求另建书源。\n\n")
            }
            append("书源字段说明：\n")
            append(McpToolBridge.bookSourceSchema())
        }

    private fun contextUsageText(): String {
        val used = AiContextSettings.estimateTokens(messages)
        val current = AiContextSettings.formatTokens(used)
        val limit = AiContextSettings.windowLabel(AiContextSettings.window())
        val percent = AiContextSettings.thresholdPercent()
        val compact = if (percent == 0) {
            context.getString(R.string.ai_context_compact_off_short)
        } else {
            context.getString(R.string.ai_context_compact_short, percent)
        }
        return context.getString(R.string.ai_context_usage, current, limit, compact)
    }

    private fun showError(error: Throwable) {
        _uiState.update {
            it.copy(
                message = error.message?.takeIf { text -> text.isNotBlank() }
                    ?: error.stackTraceStr.take(200),
            )
        }
    }

    companion object {
        private const val MAX_TOOL_ROUNDS = 8
    }
}
