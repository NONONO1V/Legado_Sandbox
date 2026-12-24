package io.legado.app.ai

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import io.legado.app.R

/** 工具调用结果的一句话摘要；完整原始输出仍保存在 [AiAssistantEntry.text] 中供展开查看。 */
internal data class AiToolSummary(
    val messageRes: Int,
    val args: List<Any> = emptyList(),
)

/** 从 MCP 工具返回的 JSON 中提炼面向用户的简要结果，避免对话区被完整 JSON 淹没。 */
internal object AiToolResultSummary {

    private const val MAX_TEXT_CHARS = 160

    fun summarize(toolName: String?, raw: String): AiToolSummary {
        val obj = runCatching { JsonParser.parseString(raw).asJsonObject }.getOrNull()
            ?: return AiToolSummary(R.string.ai_tool_summary_done)
        val warnings = obj.get("warnings")?.takeIf { it.isJsonArray }?.asJsonArray
            ?.mapNotNull { element ->
                element.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString
            }.orEmpty()
        if (isToolResultFailed(raw)) {
            val errorElement = obj.get("error")
            val error = errorElement?.asStringOrNull()
                ?: errorElement?.asJsonObjectOrNull()?.string("message")?.take(MAX_TEXT_CHARS)
                ?: warnings.firstOrNull()
                ?: obj.get("normalized_data")?.asJsonObjectOrNull()?.string("error_message")
                ?: raw.trim().take(MAX_TEXT_CHARS).ifBlank { "Unknown error" }
            return AiToolSummary(R.string.ai_tool_summary_error, listOf(error.take(MAX_TEXT_CHARS)))
        }
        if (obj.bool("truncated") == true) {
            val originalChars = obj.int("original_chars") ?: 0
            return AiToolSummary(R.string.ai_tool_summary_truncated, listOf(originalChars))
        }
        val data = obj.get("normalized_data")?.asJsonObjectOrNull()
        return when (toolName) {
            "book_source_list" -> {
                val size = data?.arraySize("sources") ?: 0
                val total = data?.int("total") ?: size
                AiToolSummary(R.string.ai_tool_summary_list, listOf(size, total))
            }
            "book_source_stats_get" -> {
                val total = data?.int("total") ?: 0
                val enabled = data?.int("enabled") ?: 0
                AiToolSummary(R.string.ai_tool_summary_stats, listOf(total, enabled))
            }
            "book_source_get", "book_source_save", "book_source_set_enabled" -> {
                val source = data?.asJsonObjectOrNull("source")
                    ?: data?.asJsonObjectOrNull("book_source")
                val name = source?.string("bookSourceName") ?: data?.string("bookSourceName")
                val url = source?.string("bookSourceUrl")
                    ?: data?.string("bookSourceUrl") ?: data?.string("url")
                val title = listOfNotNull(name, url).joinToString(" · ").take(MAX_TEXT_CHARS)
                if (title.isNotBlank()) {
                    val res = if (toolName == "book_source_save") {
                        R.string.ai_tool_summary_saved
                    } else {
                        R.string.ai_tool_summary_source
                    }
                    AiToolSummary(res, listOf(title))
                } else {
                    AiToolSummary(R.string.ai_tool_summary_done)
                }
            }
            "book_source_debug" -> {
                val logs = data?.arraySize("logs") ?: 0
                val done = data?.get("done")?.asBoolean != false
                if (done) {
                    AiToolSummary(R.string.ai_tool_summary_debug, listOf(logs))
                } else {
                    val error = warnings.firstOrNull() ?: "Debug timed out"
                    AiToolSummary(R.string.ai_tool_summary_error, listOf(error.take(MAX_TEXT_CHARS)))
                }
            }
            "book_search", "network_log_list", "debug_log_list",
            "book_source_explore_kinds_get", "explore_books", "explore_book_info",
            "network_log_get", "debug_log_get" -> {
                val arrayCount = data?.entrySet()?.firstOrNull { it.value.isJsonArray }
                    ?.value?.asJsonArray?.size()
                val count = arrayCount ?: data?.int("total") ?: data?.int("count") ?: 0
                AiToolSummary(R.string.ai_tool_summary_count, listOf(count))
            }
            else -> {
                val note = warnings.firstOrNull()?.take(MAX_TEXT_CHARS)
                if (note.isNullOrBlank()) {
                    AiToolSummary(R.string.ai_tool_summary_done)
                } else {
                    AiToolSummary(R.string.ai_tool_summary_note, listOf(note))
                }
            }
        }
    }

    private fun JsonElement.asJsonObjectOrNull(): JsonObject? =
        takeIf { it.isJsonObject }?.asJsonObject

    private fun JsonObject.asJsonObjectOrNull(key: String): JsonObject? =
        get(key)?.asJsonObjectOrNull()

    private fun JsonElement.asStringOrNull(): String? =
        takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString?.takeIf { it.isNotBlank() }

    private fun JsonObject.string(key: String): String? = get(key)?.asStringOrNull()

    private fun JsonObject.bool(key: String): Boolean? =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isBoolean }?.asBoolean

    private fun JsonObject.int(key: String): Int? =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asInt

    private fun JsonObject.arraySize(key: String): Int? =
        get(key)?.takeIf { it.isJsonArray }?.asJsonArray?.size()
}

/**
 * MCP 工具输出是否应标记为失败。
 *
 * 仅在 JSON 可解析且显式给出 `ok=false`，或返回的是 JSON-RPC 错误信封（顶层含 `error`）时判失败；
 * 非 JSON 文本（例如旧会话里被截断的历史输出）不再视为失败，避免正常结果被误标成红色错误。
 */
internal fun isToolResultFailed(raw: String): Boolean {
    val obj = runCatching { JsonParser.parseString(raw).asJsonObject }.getOrNull() ?: return false
    val ok = obj.get("ok")
        ?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isBoolean }
        ?.asBoolean
    if (ok != null) return !ok
    return obj.has("error")
}
