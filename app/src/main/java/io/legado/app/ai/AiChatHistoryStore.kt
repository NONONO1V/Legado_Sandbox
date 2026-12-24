package io.legado.app.ai

import androidx.core.util.AtomicFile
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import io.legado.app.utils.GSON
import splitties.init.appCtx
import java.io.File
import java.io.FileNotFoundException

/**
 * AI 助手多会话历史（轻量方案）。
 *
 * 沿用 NG「轻量索引 + 打开时按需加载正文」思路：索引只保存会话元数据与当前会话 ID，
 * 正文经 [AiEncryptedAccountFile] 加密写入 `noBackupFilesDir`，不参与备份，也不改 Room schema。
 */
internal object AiChatHistoryStore {

    private const val MAX_SESSIONS = 50
    private const val MAX_TRANSCRIPT_CHARS = 400_000
    private val dir by lazy { File(appCtx.noBackupFilesDir, "ai-chat").apply { mkdirs() } }
    private val indexFile by lazy { AtomicFile(File(dir, "index.json")) }

    /**
     * 显式按字段解析索引，不依赖 Gson 对字段泛型签名的反射：
     * 旧 release 包混淆过字段名（sessions -> a、activeId -> b），同时兼容旧键以保证历史可迁移。
     */
    fun loadIndex(): AiChatSessionIndex = synchronized(this) {
        val raw = try {
            indexFile.readFully().toString(Charsets.UTF_8)
        } catch (_: FileNotFoundException) {
            return@synchronized AiChatSessionIndex()
        }
        val obj = runCatching { JsonParser.parseString(raw).asJsonObject }.getOrNull()
            ?: return@synchronized AiChatSessionIndex()
        val sessions = obj.array("sessions", "a")
            ?.mapNotNull { decodeSession(it) }
            .orEmpty()
        AiChatSessionIndex(sessions, obj.str("activeId", "b"))
    }

    fun saveIndex(index: AiChatSessionIndex) = synchronized(this) {
        val output = indexFile.startWrite()
        try {
            output.write(GSON.toJson(index).toByteArray(Charsets.UTF_8))
            indexFile.finishWrite(output)
        } catch (error: Exception) {
            indexFile.failWrite(output)
            throw error
        }
    }

    /** 与 [loadIndex] 同口径显式解析正文，兼容旧 release 的混淆字段名（messages -> a 等）。 */
    fun loadTranscript(id: String): AiChatTranscript? = synchronized(this) {
        if (id.isBlank()) return@synchronized null
        val encrypted = encryptedFile(id)
        if (!encrypted.exists()) return@synchronized null
        val raw = runCatching { encrypted.read() }.getOrNull() ?: return@synchronized null
        val obj = runCatching { JsonParser.parseString(raw).asJsonObject }.getOrNull()
            ?: return@synchronized null
        val messages = obj.array("messages", "a")
            ?.mapNotNull { decodeMessage(it) }
            .orEmpty()
        val targeted = obj.obj("targetedSource", "b")?.let(::decodeSource)
        AiChatTranscript(messages, targeted)
    }

    fun saveTranscript(id: String, transcript: AiChatTranscript) = synchronized(this) {
        if (id.isBlank()) return@synchronized
        encryptedFile(id).write(GSON.toJson(transcript.copy(messages = boundMessages(transcript.messages))))
    }

    fun deleteTranscript(id: String) = synchronized(this) {
        if (id.isBlank()) return@synchronized
        runCatching { encryptedFile(id).delete() }
    }

    /** 按更新时间淘汰超出上限的会话，返回保留后的索引。 */
    fun prune(index: AiChatSessionIndex): AiChatSessionIndex = synchronized(this) {
        val sorted = index.sessions.sortedByDescending { it.updatedAt }
        val keep = sorted.take(MAX_SESSIONS)
        sorted.drop(MAX_SESSIONS).forEach { deleteTranscript(it.id) }
        val active = index.activeId?.takeIf { id -> keep.any { it.id == id } }
        val result = AiChatSessionIndex(keep, active)
        if (keep.size != index.sessions.size || active != index.activeId) saveIndex(result)
        result
    }

    private fun encryptedFile(id: String) = AiEncryptedAccountFile(
        keyAlias = "legado.ai.chat.history.v1",
        fileName = "ai-chat-${id.filter { it.isLetterOrDigit() || it == '-' || it == '_' }}",
        keySubject = "Legado AI Chat History",
    )

    /** 极端长会话兜底：保留 system 与最近消息，且切点不落在孤立的 tool 消息上。 */
    private fun boundMessages(messages: List<AiChatMessage>): List<AiChatMessage> {
        if (GSON.toJson(messages).length <= MAX_TRANSCRIPT_CHARS) return messages
        val system = messages.filter { it.role == "system" }
        val rest = messages.filterNot { it.role == "system" }.toMutableList()
        while (rest.isNotEmpty() && GSON.toJson(system + rest).length > MAX_TRANSCRIPT_CHARS) {
            rest.removeAt(0)
            while (rest.isNotEmpty() && (rest.first().role == "tool" || rest.first().toolCalls.isNotEmpty())) {
                rest.removeAt(0)
            }
        }
        return system + rest
    }

    // ---- 显式 JSON 解码：不依赖字段泛型签名，同时兼容旧 release 的混淆键名 ----

    private fun decodeSession(element: JsonElement): AiChatSession? {
        val obj = element.asJsonObjectOrNull() ?: return null
        val id = obj.str("id", "a") ?: return null
        return AiChatSession(
            id = id,
            title = obj.str("title", "b").orEmpty(),
            createdAt = obj.lng("createdAt", "c") ?: 0L,
            updatedAt = obj.lng("updatedAt", "d") ?: 0L,
        )
    }

    private fun decodeMessage(element: JsonElement): AiChatMessage? {
        val obj = element.asJsonObjectOrNull() ?: return null
        val role = obj.str("role", "a") ?: return null
        val toolCalls = obj.array("toolCalls", "c")
            ?.mapNotNull { decodeToolCall(it) }
            .orEmpty()
        return AiChatMessage(
            role = role,
            content = obj.str("content", "b"),
            toolCalls = toolCalls,
            toolCallId = obj.str("toolCallId", "d"),
            name = obj.str("name", "e"),
        )
    }

    private fun decodeToolCall(element: JsonElement): AiToolCall? {
        val obj = element.asJsonObjectOrNull() ?: return null
        val id = obj.str("id", "a") ?: return null
        return AiToolCall(
            id = id,
            name = obj.str("name", "b").orEmpty(),
            arguments = obj.str("arguments", "c").orEmpty(),
        )
    }

    private fun decodeSource(obj: JsonObject): AiSourceRef? {
        val url = obj.str("url", "a") ?: return null
        return AiSourceRef(
            url = url,
            name = obj.str("name", "b").orEmpty(),
            group = obj.str("group", "c"),
            enabled = obj.bool("enabled", "d") ?: true,
        )
    }

    private fun JsonElement.asJsonObjectOrNull(): JsonObject? =
        if (isJsonObject) asJsonObject else null

    private fun JsonObject.str(vararg keys: String): String? {
        for (key in keys) {
            val el = get(key)
            if (el != null && el.isJsonPrimitive && el.asJsonPrimitive.isString) {
                return el.asString
            }
        }
        return null
    }

    private fun JsonObject.lng(vararg keys: String): Long? {
        for (key in keys) {
            val el = get(key)
            if (el != null && el.isJsonPrimitive && el.asJsonPrimitive.isNumber) {
                return el.asLong
            }
        }
        return null
    }

    private fun JsonObject.bool(vararg keys: String): Boolean? {
        for (key in keys) {
            val el = get(key)
            if (el != null && el.isJsonPrimitive && el.asJsonPrimitive.isBoolean) {
                return el.asBoolean
            }
        }
        return null
    }

    private fun JsonObject.array(vararg keys: String): JsonArray? {
        for (key in keys) {
            val el = get(key)
            if (el != null && el.isJsonArray) {
                return el.asJsonArray
            }
        }
        return null
    }

    private fun JsonObject.obj(vararg keys: String): JsonObject? {
        for (key in keys) {
            val el = get(key)
            if (el != null && el.isJsonObject) {
                return el.asJsonObject
            }
        }
        return null
    }
}
