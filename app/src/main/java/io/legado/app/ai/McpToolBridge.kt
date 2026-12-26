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
 * MCP 工具全开放：所有已注册且已启用的工具均向模型提供；读工具直接执行，
 * 写、删除、清理与调试类工具必须经本地确认回调放行。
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

    /** 只读工具：直接执行；其余工具（含写入、删除、清理与调试）一律需本地确认。 */
    private val READ_TOOLS = setOf(
        "legado_ping",
        "legado_get_api_summary",
        "book_source_list",
        "book_source_stats_get",
        "book_source_get",
        "book_source_explore_kinds_get",
        "explore_source_list",
        "explore_books",
        "explore_book_info",
        "rss_source_list",
        "rss_source_stats_get",
        "rss_source_get",
        "rss_source_categories",
        "rss_article_list",
        "rss_article_get",
        "rss_article_content_get",
        "rss_star_list",
        "rss_star_get",
        "rss_read_record_list",
        "rss_read_record_get",
        "rss_rule_subscription_list",
        "rss_rule_subscription_get",
        "bookshelf_stats_get",
        "bookshelf_book_list",
        "bookshelf_book_get",
        "bookshelf_current_book_get",
        "bookshelf_group_list",
        "bookshelf_group_get",
        "bookshelf_chapter_list",
        "bookshelf_chapter_content_get",
        "bookshelf_text_window_get",
        "bookshelf_chapter_snippets_get",
        "bookshelf_text_search",
        "bookshelf_cache_status_get",
        "bookshelf_bookmark_list",
        "bookshelf_bookmark_get",
        "bookshelf_read_record_list",
        "bookshelf_read_record_get",
        "bookshelf_search",
        "bookshelf_book_sources_get",
        "bookshelf_change_source_preview",
        "bookshelf_replace_rule_list",
        "bookshelf_replace_rule_get",
        "bookshelf_tag_list",
        "bookshelf_tag_stats_get",
        "bookshelf_tag_get",
        "bookshelf_book_tags_get",
        "bookshelf_smart_tag_list",
        "settings_rule_stats_get",
        "settings_txt_toc_rule_list",
        "settings_txt_toc_rule_get",
        "settings_replace_rule_list",
        "settings_replace_rule_get",
        "settings_dict_rule_list",
        "settings_dict_rule_get",
        "network_log_list",
        "network_log_get",
        "debug_log_list",
        "debug_log_get",
    )

    /** 返回全部已启用 MCP 工具 schema，直接取自 McpServer 的 `tools/list` 权威清单。 */
    fun toolDefinitions(): List<JsonObject> {
        val payload = """{"jsonrpc":"2.0","id":1,"method":"tools/list"}"""
        val response = McpServer.handleJsonRpc(payload)?.asJsonObject ?: return emptyList()
        val tools = response.get("result")?.asJsonObject
            ?.get("tools")?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()
        return tools.filterIsInstance<JsonObject>()
    }

    /** 供确认弹窗展示的简要描述，覆盖各模块的命名对象与常见标识字段。 */
    fun describeCall(name: String, arguments: JsonObject): String {
        val objectKeys = listOf(
            "source", "group", "tag", "book", "rule", "bookmark", "record", "rss", "feed",
        )
        val nameKeys = listOf(
            "bookSourceName", "name", "bookName", "groupName", "tagName", "title",
            "bookSourceUrl", "bookUrl", "url", "sourceUrl",
        )
        val nested = objectKeys.mapNotNull { key -> arguments.get(key)?.asJsonObjectOrNull() }
            .mapNotNull { obj -> nameKeys.firstNotNullOfOrNull { key -> obj.string(key) } }
            .firstOrNull()
        val directKeys = nameKeys + listOf(
            "group_names", "group_ids", "tag_names", "tag_ids", "book_urls", "book_names",
            "key", "id",
        )
        val target = nested ?: directKeys.firstNotNullOfOrNull { key -> arguments.string(key) }
        val detail = target?.take(80)?.let { "「$it」" }.orEmpty()
        return "$name$detail".take(120)
    }

    private fun JsonElement.asJsonObjectOrNull(): JsonObject? =
        takeIf { it.isJsonObject }?.asJsonObject

    private fun JsonObject.string(key: String): String? {
        val element = get(key) ?: return null
        if (element.isJsonPrimitive && element.asJsonPrimitive.isString) {
            return element.asString.takeIf { it.isNotBlank() }
        }
        if (element.isJsonArray) {
            return element.asJsonArray.mapNotNull { item ->
                item.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString
            }.filter { it.isNotBlank() }.joinToString("、").takeIf { it.isNotBlank() }
        }
        return null
    }

    suspend fun call(
        name: String,
        arguments: JsonObject,
        confirm: suspend (toolName: String, description: String) -> Boolean,
    ): String = withContext(IO) {
        if (name !in READ_TOOLS && !confirm(name, describeCall(name, arguments))) {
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

    /** 当前开放给模型的工具名集合快照（来自 MCP 权威清单）。 */
    fun allowedToolNames(): Set<String> =
        toolDefinitions().mapNotNull { it.get("name")?.asString }.toSet()

    /** 当前被关闭的 MCP 模块；全开放下任一模块关闭都会减少模型可用工具。 */
    fun disabledRequiredModules(): List<McpToolModule> =
        McpToolCatalog.modules.filter { !McpServer.isModuleEnabled(it.id) }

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
