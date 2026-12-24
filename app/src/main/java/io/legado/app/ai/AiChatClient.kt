package io.legado.app.ai

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.LinkedHashMap

/**
 * 书源助手的模型客户端。
 *
 * OpenAI 兼容端点与 WorkBuddy 账号通道共用同一套 Chat Completions 请求体与 SSE 解析；
 * 差异仅在目标地址、鉴权头与 WorkBuddy 响应中的 `code` 字段校验。
 */
object AiChatClient {

    private val MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient.Builder().build()
    @Volatile
    private var activeCall: Call? = null

    /** 取消当前正在进行的流式请求。 */
    fun cancelActiveRequest() {
        activeCall?.cancel()
    }

    data class Completion(
        val content: String,
        val toolCalls: List<AiToolCall>,
    )

    /** 从 OpenAI 兼容 `GET /models` 拉取当前密钥可用的模型 ID。 */
    suspend fun listModels(modelsUrl: String, apiKey: String): List<String> = withContext(IO) {
        val url = modelsUrl.trim()
        require(url.isNotEmpty()) { "模型列表地址未配置" }
        require(apiKey.isNotBlank()) { "请先填写 API Key" }
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $apiKey")
            .header("Accept", "application/json")
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("获取模型列表失败 HTTP ${response.code}")
            val body = response.body ?: throw IOException("模型列表响应为空")
            val json = runCatching { JsonParser.parseString(body.string()).asJsonObject }
                .getOrElse { throw IOException("模型列表响应格式无效") }
            val data = json.get("data")?.takeIf { it.isJsonArray }?.asJsonArray
                ?: throw IOException("模型列表响应缺少 data")
            data.mapNotNull { element ->
                val obj = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
                val id = obj.get("id") ?: obj.get("model") ?: obj.get("name")
                id?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }
                    ?.asString?.trim()?.takeIf { it.isNotEmpty() }
            }.distinct().take(200)
        }
    }

    /** 发送一次最小非流式请求，验证接口地址与密钥是否可用。 */
    suspend fun testConnection(config: AiProviderConfig, apiKey: String): Unit = withContext(IO) {
        val url = chatUrl(config.baseUrl)
        require(apiKey.isNotBlank()) { "请先填写 API Key" }
        val body = JsonObject().apply {
            addProperty("model", config.model)
            addProperty("stream", false)
            addProperty("max_tokens", 1)
            add("messages", JsonArray().apply {
                add(JsonObject().apply {
                    addProperty("role", "user")
                    addProperty("content", "hi")
                })
            })
        }.toString().toRequestBody(MEDIA_TYPE)
        val request = Request.Builder()
            .url(url)
            .post(body)
            .header("Authorization", "Bearer $apiKey")
            .header("Accept", "application/json")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("连接测试失败 HTTP ${response.code}")
        }
    }

    suspend fun complete(
        config: AiProviderConfig,
        model: String,
        messages: List<AiChatMessage>,
        tools: List<JsonObject>,
        onDelta: (String) -> Unit = {},
    ): Completion = withContext(IO) {
        val body = buildRequestBody(model, messages, tools).toString().toRequestBody(MEDIA_TYPE)
        val isWorkBuddy = config.type == AiProviderType.WORKBUDDY
        val request = if (isWorkBuddy) {
            WorkBuddyAuth.withAccount { account ->
                WorkBuddyAuth.applyChatHeaders(
                    Request.Builder()
                        .url(WorkBuddyAuth.API + WorkBuddyAuth.CHAT_PATH)
                        .post(body),
                    account,
                ).build()
            }
        } else {
            Request.Builder()
                .url(chatUrl(config.baseUrl))
                .post(body)
                .header("Authorization", "Bearer ${AiProviderStore.apiKey(config.id)}")
                .header("Accept", "text/event-stream, application/json")
                .build()
        }
        readStream(request, isWorkBuddy, onDelta)
    }

    private fun chatUrl(baseUrl: String): String {
        val base = baseUrl.trim().trimEnd('/')
        require(base.isNotEmpty()) { "接口地址未配置" }
        return if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
    }

    private fun buildRequestBody(
        model: String,
        messages: List<AiChatMessage>,
        tools: List<JsonObject>,
    ): JsonObject = JsonObject().apply {
        addProperty("model", model)
        addProperty("stream", true)
        add("messages", JsonArray().apply {
            messages.forEach { message ->
                add(JsonObject().apply {
                    addProperty("role", message.role)
                    message.toolCallId?.let { addProperty("tool_call_id", it) }
                    message.name?.let { addProperty("name", it) }
                    message.content?.let { addProperty("content", it) }
                    if (message.toolCalls.isNotEmpty()) {
                        add("tool_calls", JsonArray().apply {
                            message.toolCalls.forEach { call ->
                                add(JsonObject().apply {
                                    addProperty("id", call.id)
                                    addProperty("type", "function")
                                    add("function", JsonObject().apply {
                                        addProperty("name", call.name)
                                        addProperty("arguments", call.arguments)
                                    })
                                })
                            }
                        })
                    }
                })
            }
        })
        if (tools.isNotEmpty()) {
            add("tools", JsonArray().apply {
                tools.forEach { definition ->
                    add(JsonObject().apply {
                        addProperty("type", "function")
                        add("function", JsonObject().apply {
                            addProperty("name", definition.get("name")?.asString.orEmpty())
                            addProperty("description", definition.get("description")?.asString.orEmpty())
                            add("parameters", definition.get("inputSchema") ?: JsonObject())
                        })
                    })
                }
            })
            addProperty("tool_choice", "auto")
        }
    }

    private suspend fun readStream(
        request: Request,
        workBuddyResponse: Boolean,
        onDelta: (String) -> Unit,
    ): Completion = withContext(IO) {
        val call = client.newCall(request)
        activeCall = call
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("模型请求失败 HTTP ${response.code}")
                }
                val body = response.body ?: throw IOException("模型响应为空")
                val content = StringBuilder()
                val calls = LinkedHashMap<Int, MutableToolCall>()
                body.charStream().buffered().use { reader ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val line = reader.readLine() ?: break
                        val data = line.trim().takeIf { it.startsWith("data:") }
                            ?.removePrefix("data:")?.trim() ?: continue
                        if (data == "[DONE]") break
                        val json = runCatching { JsonParser.parseString(data).asJsonObject }.getOrNull()
                            ?: continue
                        if (workBuddyResponse) WorkBuddyAuth.checkStreamEnvelope(json)
                        val choice = json.get("choices")?.takeIf { it.isJsonArray }?.asJsonArray
                            ?.firstOrNull()?.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                        val delta = choice.get("delta")?.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                        delta.get("content")?.takeIf { !it.isJsonNull && it.isJsonPrimitive }
                            ?.asString?.let { piece ->
                                content.append(piece)
                                onDelta(piece)
                            }
                        delta.get("tool_calls")?.takeIf { it.isJsonArray }?.asJsonArray
                            ?.forEach { element -> accumulateToolCall(element, calls) }
                    }
                }
                Completion(
                    content = content.toString(),
                    toolCalls = calls.values.sortedBy { it.index }.mapNotNull { it.complete() },
                )
            }
        } finally {
            if (activeCall === call) activeCall = null
        }
    }

    private fun accumulateToolCall(
        element: JsonElement,
        calls: MutableMap<Int, MutableToolCall>,
    ) {
        val item = element.takeIf { it.isJsonObject }?.asJsonObject ?: return
        val index = item.get("index")?.takeIf { it.isJsonPrimitive }?.asInt ?: 0
        val slot = calls.getOrPut(index) { MutableToolCall(index) }
        item.get("id")?.takeIf { it.isJsonPrimitive }?.asString?.let { slot.id = it }
        val function = item.get("function")?.takeIf { it.isJsonObject }?.asJsonObject ?: return
        function.get("name")?.takeIf { it.isJsonPrimitive }?.asString?.let { slot.name += it }
        function.get("arguments")?.takeIf { it.isJsonPrimitive }?.asString?.let { slot.arguments += it }
    }

    private class MutableToolCall(val index: Int) {
        var id: String = ""
        var name: String = ""
        var arguments: String = ""

        fun complete(): AiToolCall? {
            val toolName = name.trim()
            if (toolName.isEmpty()) return null
            return AiToolCall(
                id = id.ifBlank { "call_$index" },
                name = toolName,
                arguments = arguments.ifBlank { "{}" },
            )
        }
    }
}
