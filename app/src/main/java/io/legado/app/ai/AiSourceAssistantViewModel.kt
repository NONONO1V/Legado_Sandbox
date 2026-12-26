package io.legado.app.ai

import android.app.Application
import androidx.lifecycle.viewModelScope
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import io.legado.app.R
import io.legado.app.base.BaseViewModel
import io.legado.app.constant.PreferKey
import io.legado.app.data.appDb
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.stackTraceStr
import io.legado.app.web.mcp.McpToolModule
import splitties.init.appCtx
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Dispatchers.Main
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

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
    /** 完全信任模式：跳过全部工具调用本地确认（含写入与删除），且不设工具轮次上限 */
    val trustedMode: Boolean = false,
    /** 多会话历史索引与当前会话 */
    val sessions: List<AiChatSession> = emptyList(),
    val activeSessionId: String? = null,
    val message: String? = null,
)

/**
 * AI 助手状态机。
 *
 * 模型通过 OpenAI 兼容 `tool_calls` 协议请求工具，工具经 [McpToolBridge] 在进程内调用
 * 原生 MCP 内核；全部已启用 MCP 工具均开放，写、删除与调试类工具执行前挂起并等待本地确认。
 * 系统提示词按任务域（书源 / 书架及通用）选择，避免书源专属约束干扰书架整理等请求。
 */
class AiSourceAssistantViewModel(application: Application) : BaseViewModel(application) {

    private val _uiState = MutableStateFlow(AiAssistantUiState())
    val uiState = _uiState.asStateFlow()

    private val messages = mutableListOf<AiChatMessage>()
    private var confirmation: CompletableDeferred<Boolean>? = null
    private var assistantJob: Job? = null
    private var stopRequested = false
    private var tools: List<JsonObject> = emptyList()
    private val historyLock = Any()
    private val historyDispatcher = Dispatchers.IO.limitedParallelism(1)

    init {
        tools = McpToolBridge.toolDefinitions()
        loadHistory()
    }

    private fun loadHistory() {
        viewModelScope.launch(IO) {
            val (index, transcript) = synchronized(historyLock) {
                val loaded = AiChatHistoryStore.prune(AiChatHistoryStore.loadIndex())
                loaded to loaded.activeId?.let { AiChatHistoryStore.loadTranscript(it) }
            }
            withContext(Main) {
                _uiState.update { it.copy(sessions = index.sessions, activeSessionId = index.activeId) }
                if (transcript != null) applySession(index.activeId, transcript, index.sessions)
            }
        }
    }

    fun refreshOnEnter() {
        _uiState.update {
            it.copy(
                provider = AiProviderStore.active(),
                disabledModules = McpToolBridge.disabledRequiredModules(),
                contextUsage = contextUsageText(),
                trustedMode = appCtx.getPrefBoolean(PreferKey.aiTrustedMode),
            )
        }
    }

    fun setTrustedMode(enabled: Boolean) {
        appCtx.putPrefBoolean(PreferKey.aiTrustedMode, enabled)
        _uiState.update { it.copy(trustedMode = enabled) }
        if (enabled) confirmation?.complete(true)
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
        refreshSystemPrompt()
        _uiState.update { it.copy(contextUsage = contextUsageText()) }
        persistCurrent()
    }

    fun clearMessage() = _uiState.update { it.copy(message = null) }

    fun clearChat() {
        messages.clear()
        _uiState.update {
            it.copy(entries = emptyList(), streaming = "", message = null, contextUsage = contextUsageText())
        }
        persistCurrent()
    }

    fun newSession() {
        if (_uiState.value.busy) return
        persistCurrent()
        startNewSession("")
    }

    fun openSession(id: String) {
        if (_uiState.value.busy || id == _uiState.value.activeSessionId) return
        persistCurrent()
        val transcript = synchronized(historyLock) {
            AiChatHistoryStore.loadTranscript(id).also {
                val index = AiChatHistoryStore.loadIndex()
                AiChatHistoryStore.saveIndex(index.copy(activeId = id))
            }
        }
        applySession(id, transcript, _uiState.value.sessions)
    }

    fun deleteSession(id: String) {
        if (_uiState.value.busy) return
        val wasActive = _uiState.value.activeSessionId == id
        val updated = synchronized(historyLock) {
            AiChatHistoryStore.deleteTranscript(id)
            val index = AiChatHistoryStore.loadIndex()
            val pruned = AiChatHistoryStore.prune(
                AiChatSessionIndex(index.sessions.filterNot { it.id == id }, index.activeId),
            )
            val activeId = if (wasActive) pruned.sessions.firstOrNull()?.id else pruned.activeId
            pruned.copy(activeId = activeId).also(AiChatHistoryStore::saveIndex)
        }
        if (wasActive) {
            val transcript = synchronized(historyLock) {
                updated.activeId?.let { AiChatHistoryStore.loadTranscript(it) }
            }
            applySession(updated.activeId, transcript, updated.sessions)
        } else {
            _uiState.update { it.copy(sessions = updated.sessions) }
        }
    }

    fun resolveConfirmation(allow: Boolean) {
        confirmation?.complete(allow)
    }

    private fun startNewSession(prompt: String) {
        val now = System.currentTimeMillis()
        val session = AiChatSession(
            id = UUID.randomUUID().toString(),
            title = prompt.take(36).replace('\n', ' ').trim(),
            createdAt = now,
            updatedAt = now,
        )
        val targeted = _uiState.value.targetedSource
        val updated = synchronized(historyLock) {
            val index = AiChatHistoryStore.loadIndex()
            val merged = AiChatSessionIndex(listOf(session) + index.sessions, session.id)
            AiChatHistoryStore.saveIndex(merged)
            AiChatHistoryStore.prune(merged)
        }
        messages.clear()
        _uiState.update {
            it.copy(
                entries = emptyList(),
                streaming = "",
                sessions = updated.sessions,
                activeSessionId = session.id,
                targetedSource = targeted,
                contextUsage = contextUsageText(),
            )
        }
    }

    private fun applySession(
        id: String?,
        transcript: AiChatTranscript?,
        sessions: List<AiChatSession>,
    ) {
        val restored = transcript?.messages.orEmpty().toMutableList()
        val targeted = transcript?.targetedSource
        messages.clear()
        messages.addAll(restored)
        _uiState.update {
            it.copy(
                entries = entriesFrom(restored),
                streaming = "",
                message = null,
                sessions = sessions,
                activeSessionId = id,
                targetedSource = targeted,
            )
        }
        refreshSystemPrompt()
        _uiState.update { it.copy(contextUsage = contextUsageText()) }
    }

    private fun persistCurrent() {
        val id = _uiState.value.activeSessionId ?: return
        val snapshot = messages.toList()
        val targeted = _uiState.value.targetedSource
        viewModelScope.launch(historyDispatcher) {
            val updated = synchronized(historyLock) {
                runCatching {
                    AiChatHistoryStore.saveTranscript(id, AiChatTranscript(snapshot, targeted))
                    val index = AiChatHistoryStore.loadIndex()
                    val now = System.currentTimeMillis()
                    val sessions = index.sessions.map { session ->
                        if (session.id == id) session.copy(
                            title = session.title.ifBlank { titleFrom(snapshot) },
                            updatedAt = now,
                        ) else session
                    }.sortedByDescending { it.updatedAt }
                    // 保留索引中已切换的 activeId，避免异步落盘把当前会话改回旧值
                    val merged = AiChatSessionIndex(sessions, index.activeId ?: id)
                    AiChatHistoryStore.saveIndex(merged)
                    AiChatHistoryStore.prune(merged)
                }.getOrNull()
            }
            if (updated != null) {
                withContext(Main) { _uiState.update { it.copy(sessions = updated.sessions) } }
            }
        }
    }

    private fun entriesFrom(source: List<AiChatMessage>): List<AiAssistantEntry> = buildList {
        for (message in source) {
            when (message.role) {
                "system" -> Unit
                "user", "assistant" -> {
                    val text = message.content.orEmpty()
                    if (text.isNotBlank()) add(AiAssistantEntry(role = message.role, text = text))
                }
                "tool" -> {
                    val text = message.content.orEmpty()
                    add(
                        AiAssistantEntry(
                            role = "tool",
                            text = text,
                            toolName = message.name,
                            isError = isToolResultFailed(text),
                        ),
                    )
                }
            }
        }
    }

    private fun titleFrom(source: List<AiChatMessage>): String =
        source.firstOrNull { it.role == "user" }?.content.orEmpty()
            .take(36).replace('\n', ' ').trim()

    fun send(prompt: String): Boolean {
        val text = prompt.trim()
        if (text.isEmpty() || _uiState.value.busy) return false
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
            return false
        }
        if (state.activeSessionId == null) {
            startNewSession(text)
        }
        messages.add(AiChatMessage(role = "user", content = text))
        refreshSystemPrompt()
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
        assistantJob = viewModelScope.launch {
            try {
                runAssistantLoop(provider, model, targeted)
            } catch (cancelled: CancellationException) {
                if (stopRequested) {
                    val partial = _uiState.value.streaming.trim()
                    if (partial.isNotEmpty()) {
                        messages.add(AiChatMessage(role = "assistant", content = partial))
                        _uiState.update { state ->
                            state.copy(
                                entries = state.entries + AiAssistantEntry(role = "assistant", text = partial),
                                streaming = "",
                            )
                        }
                    }
                    _uiState.update { it.copy(message = context.getString(R.string.ai_generation_stopped)) }
                }
            } catch (error: Exception) {
                showError(error)
            } finally {
                assistantJob = null
                stopRequested = false
                _uiState.update { state ->
                    state.copy(busy = false, streaming = "", contextUsage = contextUsageText())
                }
                persistCurrent()
            }
        }
        return true
    }

    fun stopGeneration() {
        val job = assistantJob ?: return
        stopRequested = true
        AiChatClient.cancelActiveRequest()
        job.cancel()
    }

    private suspend fun runAssistantLoop(
        provider: AiProviderConfig,
        model: String,
        targetedSource: AiSourceRef?,
    ) {
        if (messages.none { it.role == "system" }) refreshSystemPrompt()
        if (tools.isEmpty()) tools = McpToolBridge.toolDefinitions()
        // 信任模式不设工具轮次上限；普通模式保留上限以防模型陷入工具调用死循环。
        var rounds = 0
        while (rounds < MAX_TOOL_ROUNDS || _uiState.value.trustedMode) {
            rounds++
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
            persistCurrent()
            if (result.toolCalls.isEmpty()) return
            for ((callIndex, call) in result.toolCalls.withIndex()) {
                val arguments = runCatching { JsonParser.parseString(call.arguments).asJsonObject }
                    .getOrDefault(JsonObject())
                val output = try {
                    McpToolBridge.call(
                        name = call.name,
                        arguments = arguments,
                        confirm = ::askConfirmation,
                    )
                } catch (cancelled: CancellationException) {
                    result.toolCalls.drop(callIndex).forEach { pendingCall ->
                        val cancelledOutput = """{"ok":false,"error":"Tool call stopped by user"}"""
                        messages.add(
                            AiChatMessage(
                                role = "tool",
                                toolCallId = pendingCall.id,
                                name = pendingCall.name,
                                content = cancelledOutput,
                            ),
                        )
                        _uiState.update { state ->
                            state.copy(
                                entries = state.entries + AiAssistantEntry(
                                    role = "tool",
                                    text = cancelledOutput,
                                    toolName = pendingCall.name,
                                    isError = true,
                                ),
                            )
                        }
                    }
                    throw cancelled
                }
                messages.add(
                    AiChatMessage(
                        role = "tool",
                        toolCallId = call.id,
                        name = call.name,
                        content = output,
                    ),
                )
                _uiState.update { state ->
                    state.copy(
                        entries = state.entries + AiAssistantEntry(
                            role = "tool",
                            text = output,
                            toolName = call.name,
                            isError = isToolResultFailed(output),
                        ),
                    )
                }
            }
            persistCurrent()
        }
        if (rounds >= MAX_TOOL_ROUNDS && !_uiState.value.trustedMode) {
            _uiState.update {
                it.copy(
                    entries = it.entries + AiAssistantEntry(
                        role = "assistant",
                        text = context.getString(R.string.ai_round_limit, MAX_TOOL_ROUNDS),
                    ),
                )
            }
        }
    }

    private suspend fun askConfirmation(toolName: String, description: String): Boolean {
        if (_uiState.value.trustedMode) return true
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

    private enum class AiTaskDomain { BOOK_SOURCE, BOOKSHELF }

    /** 根据最近一条用户输入与已选书源判断任务域，决定系统提示词的角色与约束。 */
    private fun detectTaskDomain(text: String, targetedSource: AiSourceRef?): AiTaskDomain {
        val lower = text.lowercase()
        val bookshelfHits = listOf(
            "书架", "标签", "书签", "阅读记录", "换源", "书单", "归类",
            "bookshelf", "shelf", "bookmark", "tag",
        ).count { it in lower }
        val sourceHits = listOf(
            "书源", "规则", "jslib", "搜索接口", "目录", "正文",
            "book_source", "rulesearch", "rulecontent", "rulebookinfo",
        ).count { it in lower }
        return when {
            bookshelfHits > 0 && sourceHits == 0 -> AiTaskDomain.BOOKSHELF
            sourceHits > 0 -> AiTaskDomain.BOOK_SOURCE
            targetedSource != null -> AiTaskDomain.BOOK_SOURCE
            else -> AiTaskDomain.BOOKSHELF
        }
    }

    /** 按当前任务域刷新首条 system 消息；用户消息无法改写或关闭系统约束。 */
    private fun refreshSystemPrompt() {
        val latestUser = messages.lastOrNull { it.role == "user" }?.content.orEmpty()
        val source = _uiState.value.targetedSource
        val prompt = buildSystemPrompt(source, detectTaskDomain(latestUser, source))
        val index = messages.indexOfFirst { it.role == "system" }
        if (index >= 0) {
            messages[index] = AiChatMessage(role = "system", content = prompt)
        } else {
            messages.add(0, AiChatMessage(role = "system", content = prompt))
        }
    }

    private fun buildSystemPrompt(
        source: AiSourceRef?,
        domain: AiTaskDomain,
    ): String = when (domain) {
        AiTaskDomain.BOOK_SOURCE -> buildBookSourcePrompt(source)
        AiTaskDomain.BOOKSHELF -> buildBookshelfPrompt()
    }

    private fun buildBookSourcePrompt(source: AiSourceRef?): String = buildString {
        append("你是 Legado 阅读器的书源编写与调试助手。")
        append("请使用提供的 MCP 工具读取现有书源、保存书源、执行搜索与发现调试，根据调试日志迭代修正规则。")
        append("保存书源前先使用 book_source_get 读取同源，避免覆盖已有字段；")
        append("书源 JSON 字段必须严格遵循下方 schema；")
        append("全部已启用的 MCP 工具均可使用，写入、删除与调试类工具执行前会请求本地确认，须先核对影响范围。")
        append("回答使用简洁中文。\n\n")
        append("读取大书源规则：book_source_get 默认不内联 jsLib 等超过 32K 字符的大字段，")
        append("会在 large_fields 中给出字段名与字符数；需要读取或修改这些字段时，")
        append("必须用 field=<字段名>、offset、max_chars 分页拉取，直到 next_offset 为 null，")
        append("并用 sha256 与 total_chars 校验完整。未读全大字段前不要调用 book_source_save 覆盖原书源，")
        append("否则会截断丢失内容。\n\n")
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

    private fun buildBookshelfPrompt(): String = buildString {
        append("你是 Legado 阅读器的书架与阅读数据助手。")
        append("请使用提供的 MCP 工具读取并整理书架：查询书籍、自定义分组、标签、书签、阅读记录与缓存，")
        append("按用户需求创建或调整分组与标签、归类书籍、维护书签与阅读记录。")
        append("全部已启用的 MCP 工具均可使用（含书源、订阅、设置与调试工具）；")
        append("修改前先读取现状并核对目标范围，写入、删除与清理类工具执行前会请求本地确认（完全信任模式视为已授权）。")
        append("回答使用简洁中文。\n\n")
        append("用户没有指定书源时，不要默认把请求理解为书源规则编辑。")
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
        private const val MAX_TOOL_ROUNDS = 24
    }
}
