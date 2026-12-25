package io.legado.app.ai

import com.google.gson.GsonBuilder
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import io.legado.app.web.mcp.McpServer
import io.legado.app.web.mcp.McpToolCatalog
import io.legado.app.web.mcp.McpToolModule
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.withContext

/**
 * App 内 AI 与原生 MCP 内核之间的进程内桥接。
 *
 * 直接调用 [McpServer.handleJsonRpc]，不启动 HTTP 监听，也不开放局域网端口。
 * 工具集按白名单收敛：读工具可直接执行，写与调试工具必须经本地确认回调放行；
 * 删除类与清理类工具不向模型开放。
 */
object McpToolBridge {

    /**
     * 单次工具结果上限（字符）。
     *
     * 需大于 MCP 默认响应的实际体积：MCP 侧 `book_source_get` 只把单个超过 32K 的字符串字段
     * （典型是 jsLib）移到 `large_fields`，但 ruleBookInfo / ruleContent / ruleSearch 等对象字段
     * 合计仍可能让默认响应超过 33K（含缩进美化），上限过低会把 `large_fields` 与分页指引一并截掉，
     * 导致含超长 jsLib 的书源始终无法正常读取。
     */
    private const val MAX_TOOL_RESULT_CHARS = 48_000

    /** 仅用于去除 MCP 传输层的缩进空白，不改变字段内容；独立实例避免受全局 GSON 的美化配置影响。 */
    private val COMPACT_GSON = GsonBuilder().disableHtmlEscaping().create()

    private val READ_TOOLS = setOf(
        "book_source_list",
        "book_source_stats_get",
        "book_source_get",
        "book_source_explore_kinds_get",
        "explore_books",
        "explore_book_info",
        "network_log_list",
        "network_log_get",
        "debug_log_list",
        "debug_log_get",
    )

    /** 需要用户确认后才执行的工具。 */
    private val CONFIRM_TOOLS = setOf(
        "book_source_save",
        "book_source_set_enabled",
        "book_source_debug",
        "book_search",
    )

    private val ALLOWED_TOOLS = READ_TOOLS + CONFIRM_TOOLS

    /** 返回开放给模型的工具 schema，直接取自 McpServer 的 `tools/list` 权威清单。 */
    fun toolDefinitions(): List<JsonObject> {
        val payload = """{"jsonrpc":"2.0","id":1,"method":"tools/list"}"""
        val response = McpServer.handleJsonRpc(payload)?.asJsonObject ?: return emptyList()
        val tools = response.get("result")?.asJsonObject
            ?.get("tools")?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()
        return tools.filterIsInstance<JsonObject>().filter { it.get("name")?.asString in ALLOWED_TOOLS }
    }

    /** 供确认弹窗展示的简要描述。 */
    fun describeCall(name: String, arguments: JsonObject): String = when (name) {
        "book_source_save" -> arguments.get("source")?.asJsonObject
            ?.get("bookSourceName")?.asString?.takeIf { it.isNotBlank() }
            ?: arguments.get("source")?.asJsonObject
                ?.get("bookSourceUrl")?.asString.orEmpty()
        "book_source_debug" -> arguments.get("key")?.asString.orEmpty()
        else -> name
    }

    suspend fun call(
        name: String,
        arguments: JsonObject,
        confirm: suspend (toolName: String, description: String) -> Boolean,
    ): String = withContext(IO) {
        if (name !in ALLOWED_TOOLS) {
            """{"ok":false,"error":"Tool not allowed: $name"}"""
        } else {
            if (name in CONFIRM_TOOLS && !confirm(name, describeCall(name, arguments))) {
                return@withContext """{"ok":false,"error":"User denied tool: $name"}"""
            }
            val request = JsonObject().apply {
                addProperty("jsonrpc", "2.0")
                addProperty("id", 1)
                addProperty("method", "tools/call")
                add("params", JsonObject().apply {
                    addProperty("name", name)
                    add("arguments", arguments)
                })
            }
            val response = McpServer.handleJsonRpc(request.toString())
            extractText(response)
        }
    }

    private fun extractText(response: JsonElement?): String {
        if (response == null) return """{"ok":false,"error":"Empty MCP response"}"""
        val obj = runCatching { response.asJsonObject }.getOrNull()
            ?: return """{"ok":false,"error":"Invalid MCP response"}"""
        val result = obj.get("result")?.takeIf { it.isJsonObject }?.asJsonObject
        val content = result?.get("content")?.takeIf { it.isJsonArray }?.asJsonArray
        val text = content?.filterIsInstance<JsonObject>()
            ?.firstOrNull { it.get("type")?.asString == "text" }
            ?.get("text")?.asString
        val raw = when {
            text != null -> text
            obj.has("error") -> obj.get("error").toString()
            else -> response.toString()
        }
        return fitLimit(raw)
    }

    /**
     * 把工具输出收敛到 [MAX_TOOL_RESULT_CHARS] 以内，且保证结果始终是合法 JSON。
     *
     * MCP 侧用全局 GSON 输出（默认带缩进美化），书源列表等工具很容易因空白翻倍超过上限；
     * 直接 `take(n)` 会截断在字符串中间，调用方解析失败后把正常结果误判为错误（异常红色标记），
     * 模型也拿不到可用的结构化内容。这里先尝试紧凑序列化尽量完整保留；仍超限时退回带
     * `ok` / `truncated` / `preview` 及关键导航字段（`large_fields` / `field_read_hint` / 分页游标等）
     * 的合法封装，保证模型仍能继续分页读取。
     */
    private fun fitLimit(text: String): String {
        if (text.length <= MAX_TOOL_RESULT_CHARS) return text
        val element = runCatching { JsonParser.parseString(text) }.getOrNull()
            ?: return text.take(MAX_TOOL_RESULT_CHARS)
        val compact = runCatching { COMPACT_GSON.toJson(element) }.getOrNull()
            ?: return text.take(MAX_TOOL_RESULT_CHARS)
        if (compact.length <= MAX_TOOL_RESULT_CHARS) return compact
        return truncatedEnvelope(element, compact)
    }

    /** 超限兜底：保留原文的顶层状态与大字段分页指引，附带截断说明与可读前缀，确保 `ok` 仍可被解析。 */
    private fun truncatedEnvelope(element: JsonElement, compact: String): String {
        val source = element.takeIf { it.isJsonObject }?.asJsonObject
        val meta = JsonObject().apply {
            val ok = source?.get("ok")?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isBoolean }
            if (ok != null) add("ok", ok) else addProperty("ok", true)
            addProperty("truncated", true)
            addProperty("original_chars", compact.length)
            addProperty(
                "message",
                "工具输出超过 $MAX_TOOL_RESULT_CHARS 字符，已截断；请缩小查询范围，或用 field / offset / max_chars 分页拉取大字段。",
            )
            source?.get("warnings")
                ?.takeIf { it.isJsonArray && it.asJsonArray.size() > 0 }
                ?.let { add("warnings", it) }
            val nav = navigationFields(source)
            if (nav != null && nav.entrySet().isNotEmpty()) add("normalized_data", nav)
        }
        var size = MAX_TOOL_RESULT_CHARS
        while (size > 0) {
            val envelope = meta.deepCopy().apply { addProperty("preview", compact.take(size)) }
            val json = COMPACT_GSON.toJson(envelope)
            if (json.length <= MAX_TOOL_RESULT_CHARS) return json
            size = (size.toLong() * (MAX_TOOL_RESULT_CHARS - 512) / json.length).toInt()
        }
        return COMPACT_GSON.toJson(meta)
    }

    /** 从被截断的 normalized_data 中保留小型导航字段，让模型仍可继续分页读取或校验完整性。 */
    private fun navigationFields(source: JsonObject?): JsonObject? {
        val data = source?.get("normalized_data")?.takeIf { it.isJsonObject }?.asJsonObject
            ?: return null
        val keys = setOf(
            "large_fields", "field_read_hint", "bookSourceName", "bookSourceUrl",
            "field", "offset", "next_offset", "total_chars", "sha256",
            "total", "limit", "has_more",
        )
        return JsonObject().apply {
            for ((key, value) in data.entrySet()) {
                if (key in keys && COMPACT_GSON.toJson(value).length <= 2_000) add(key, value)
            }
        }
    }

    /** 测试与诊断用的工具名集合快照。 */
    fun allowedToolNames(): Set<String> = ALLOWED_TOOLS.toSet()

    /**
     * 白名单工具依赖但当前被关闭的 MCP 模块。
     *
     * 依赖集合从 [ALLOWED_TOOLS] 反查 [McpToolCatalog]，避免模块开关增删后与这里脱节。
     */
    fun disabledRequiredModules(): List<McpToolModule> {
        val requiredIds = ALLOWED_TOOLS.mapNotNull { McpToolCatalog.moduleOf(it)?.id }.toSet()
        return McpToolCatalog.modules.filter { it.id in requiredIds && !McpServer.isModuleEnabled(it.id) }
    }

    /** 读取书源字段说明资源，作为系统提示词上下文注入，减少模型臆造字段。 */
    fun bookSourceSchema(): String {
        val payload = """{"jsonrpc":"2.0","id":1,"method":"resources/read","params":{"uri":"legado://schema/book-source"}}"""
        val response = McpServer.handleJsonRpc(payload) ?: return ""
        val contents = response.asJsonObject.get("result")?.asJsonObject
            ?.get("contents")?.takeIf { it.isJsonArray }?.asJsonArray ?: return ""
        return contents.filterIsInstance<JsonObject>()
            .joinToString("\n") { it.get("text")?.asString.orEmpty() }
            .take(MAX_TOOL_RESULT_CHARS)
    }
}
