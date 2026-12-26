package io.legado.app.ai

import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.withContext

/**
 * 长对话上下文压缩。
 *
 * 当会话估算 token 达到 [AiContextSettings.thresholdTokens] 时，保留系统提示与最近一轮完整对话，
 * 把更早的内容交给当前模型生成摘要；摘要请求失败时退化为省略旧工具输出，避免静默丢失消息配对。
 */
object AiContextCompactor {

    private const val MAX_KEEP_MESSAGES = 8
    private const val MAX_TRANSCRIPT_CHARS = 24_000
    private const val MAX_SUMMARY_CHARS = 3_000
    private const val MAX_PER_MESSAGE_CHARS = 4_000

    private val SUMMARY_INSTRUCTION = """
你是 Legado 阅读器 AI 助手的对话摘要器。把用户提供的历史对话压缩为简洁事实清单，重点保留：
涉及的书源、书籍、分组、标签名称与标识、已确认的修改与操作结果、调试结论、报错要点、尚未解决的问题。
只输出事实条目，不要输出建议、寒暄或解释，不超过 600 字。
""".trimIndent()

    /**
     * 检查并按需压缩 [messages]（原地替换内容）。
     *
     * @return 是否实际压缩或裁剪了历史内容
     */
    suspend fun compactIfNeeded(
        provider: AiProviderConfig,
        model: String,
        messages: MutableList<AiChatMessage>,
    ): Boolean = withContext(IO) {
        val threshold = AiContextSettings.thresholdTokens()
        if (threshold == Int.MAX_VALUE || AiContextSettings.estimateTokens(messages) < threshold) {
            return@withContext false
        }
        val cut = safeCutIndex(messages) ?: return@withContext false
        val transcript = buildTranscript(messages, cut)
        val summarized = runCatching {
            AiChatClient.complete(
                config = provider,
                model = model,
                messages = listOf(
                    AiChatMessage(role = "system", content = SUMMARY_INSTRUCTION),
                    AiChatMessage(role = "user", content = transcript),
                ),
                tools = emptyList(),
            ).content.trim()
        }.getOrNull()

        if (!summarized.isNullOrBlank()) {
            val summaryMessage = AiChatMessage(
                role = "system",
                content = "[历史对话摘要]\n${summarized.take(MAX_SUMMARY_CHARS)}",
            )
            val compacted = mutableListOf(messages[0], summaryMessage)
            compacted.addAll(messages.subList(cut, messages.size))
            messages.clear()
            messages.addAll(compacted)
            return@withContext true
        }

        // 摘要不可用时的保守回退：只省略折叠段里的工具输出，保留全部消息角色与 tool_call_id 配对。
        val trimmed = messages.toMutableList()
        for (index in 1 until cut) {
            val message = trimmed[index]
            if (message.role == "tool") {
                trimmed[index] = message.copy(content = "[历史工具输出已省略]")
            }
        }
        if (AiContextSettings.estimateTokens(trimmed) >= threshold) return@withContext false
        messages.clear()
        messages.addAll(trimmed)
        true
    }

    /**
     * 从尾部向前找出安全的保留起点：保留最近若干条消息，且切点不落在 tool 结果上，
     * 也不拆开带 tool_calls 的助手消息与其工具结果。
     */
    private fun safeCutIndex(messages: List<AiChatMessage>): Int? {
        if (messages.size < 3) return null
        val keepBudget = (AiContextSettings.window().toLong() / 5)
            .coerceIn(2_000L, 16_000L)
            .toInt()
        var used = 0
        var cut = messages.size
        while (cut > 1 && messages.size - cut < MAX_KEEP_MESSAGES) {
            cut--
            used += AiContextSettings.estimateTokens(listOf(messages[cut]))
            if (used >= keepBudget) break
        }
        while (cut > 1 && isUnsafeCut(messages, cut)) cut--
        return cut.takeIf { it >= 2 && it < messages.size }
    }

    private fun isUnsafeCut(messages: List<AiChatMessage>, cut: Int): Boolean {
        if (messages[cut].role == "tool") return true
        val previous = messages[cut - 1]
        return previous.role == "assistant" && previous.toolCalls.isNotEmpty()
    }

    private fun buildTranscript(messages: List<AiChatMessage>, cut: Int): String = buildString {
        for (index in 1 until cut) {
            val message = messages[index]
            append('[').append(message.role).append("] ")
            append(message.content.orEmpty().take(MAX_PER_MESSAGE_CHARS))
            if (message.toolCalls.isNotEmpty()) {
                append(" tool_calls=")
                append(message.toolCalls.joinToString(",") { it.name })
            }
            append('\n')
            if (length >= MAX_TRANSCRIPT_CHARS) break
        }
    }.take(MAX_TRANSCRIPT_CHARS)
}
