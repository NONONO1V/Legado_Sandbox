package io.legado.app.ai

/** AI 提供商类型。 */
enum class AiProviderType {
    /** 任意 OpenAI 兼容 Chat Completions 端点。 */
    OPENAI_COMPAT,

    /** WorkBuddy 账号通道（设备码登录，使用账号内置模型额度）。 */
    WORKBUDDY,
}

/**
 * 单个 AI 提供商配置。
 *
 * API Key 与 WorkBuddy 令牌单独加密保存，以 [id] 为归属键，不进入本结构。
 */
data class AiProviderConfig(
    val id: String,
    val name: String,
    val type: AiProviderType = AiProviderType.OPENAI_COMPAT,
    val baseUrl: String = "",
    val modelsUrl: String = "",
    val model: String = "",
    val enabled: Boolean = true,
    val builtIn: Boolean = true,
    val order: Int = 0,
)
