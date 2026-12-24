package io.legado.app.ai

import com.google.gson.annotations.SerializedName

/** AI 凭据来源。 */
enum class AiProviderMode {
    /** 任意 OpenAI 兼容 Chat Completions 端点。 */
    OPENAI_COMPAT,

    /** WorkBuddy 账号通道（设备码登录，使用账号内置模型额度）。 */
    WORKBUDDY,
}

/** 非敏感的 AI 连接配置。密钥与账号令牌单独加密保存；两套模型 ID 按凭据来源隔离。 */
data class AiConnectionConfig(
    val mode: AiProviderMode = AiProviderMode.WORKBUDDY,
    val baseUrl: String = "",
    val model: String = "",
    val workBuddyModel: String = "",
)

/** WorkBuddy 账号令牌，字段与上游 `/v2/plugin/auth/` 系列响应一致。 */
data class AiWorkBuddyAccount(
    @SerializedName("id") val id: String = "",
    @SerializedName("nickname") val nickname: String? = null,
    @SerializedName("uid") val uid: String? = null,
    @SerializedName("enterprise_id") val enterpriseId: String? = null,
    @SerializedName("domain") val domain: String? = null,
    @SerializedName("access_token") val accessToken: String = "",
    @SerializedName("refresh_token") val refreshToken: String = "",
    @SerializedName("expires_at") val expiresAt: Long? = null,
    @SerializedName("reauthorization_required") val reauthorizationRequired: Boolean = false,
) {
    override fun toString() = "AiWorkBuddyAccount"
}

/** 加密凭据文件内容。 */
internal data class AiCredentialEnvelope(
    /** 旧版单密钥字段，仅用于兼容迁移 */
    @SerializedName("openai_api_key") val openAiApiKey: String = "",
    /** 按服务商归属键分别保存的 API Key */
    @SerializedName("openai_api_keys") val openAiApiKeys: Map<String, String> = emptyMap(),
    @SerializedName("workbuddy_account") val workBuddyAccount: AiWorkBuddyAccount? = null,
)

/** 单次模型工具调用请求。 */
data class AiToolCall(
    val id: String,
    val name: String,
    val arguments: String,
)

/** 对话消息。工具结果与助手消息使用同一结构，便于直接序列化为 OpenAI 消息数组。 */
data class AiChatMessage(
    val role: String,
    val content: String? = null,
    val toolCalls: List<AiToolCall> = emptyList(),
    val toolCallId: String? = null,
    val name: String? = null,
)

/** 单条界面展示记录（对话或工具调用日志）。 */
data class AiAssistantEntry(
    val role: String,
    val text: String,
    val toolName: String? = null,
    val isError: Boolean = false,
)

/** 本地书源引用，用于限定 AI 助手本轮对话的操作对象。 */
data class AiSourceRef(
    val url: String,
    val name: String,
    val group: String? = null,
    val enabled: Boolean = true,
)

/** 会话元数据；正文另存加密文件，避免索引膨胀。 */
data class AiChatSession(
    val id: String = "",
    val title: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

/** 会话索引文件。 */
internal data class AiChatSessionIndex(
    val sessions: List<AiChatSession> = emptyList(),
    val activeId: String? = null,
)

/** 会话正文，加密写入 noBackupFilesDir。 */
internal data class AiChatTranscript(
    val messages: List<AiChatMessage> = emptyList(),
    val targetedSource: AiSourceRef? = null,
)
