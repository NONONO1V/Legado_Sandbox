package io.legado.app.ai

import io.legado.app.R

/**
 * OpenAI 兼容端点的服务商预设。
 *
 * 各厂商的 chat 路径前缀并不统一（`/v1`、`/api/paas/v4`、`/compatible-mode/v1` 等），
 * 且部分厂商的模型列表路径与 chat 不同根，因此把两个地址一并收在预设里。
 * 模型 ID 需填写密钥后从厂商列表拉取或手填，不预置默认模型。
 */
data class AiProviderPreset(
    val id: String,
    val nameRes: Int,
    val baseUrl: String,
    val modelsUrl: String? = null,
) {
    /** 模型列表地址；未单独指定时按 `[baseUrl]/models` 推导 */
    val resolvedModelsUrl: String
        get() {
            val base = baseUrl.trim().trimEnd('/')
            val chatRoot = if (base.endsWith("/chat/completions")) {
                base.removeSuffix("/chat/completions").trimEnd('/')
            } else {
                base
            }
            return modelsUrl ?: "$chatRoot/models"
        }
}

object AiProviderPresets {

    val all: List<AiProviderPreset> = listOf(
        AiProviderPreset(
            id = "deepseek",
            nameRes = R.string.ai_preset_deepseek,
            baseUrl = "https://api.deepseek.com",
            modelsUrl = "https://api.deepseek.com/models",
        ),
        AiProviderPreset(
            id = "qwen",
            nameRes = R.string.ai_preset_qwen,
            baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1",
            modelsUrl = "https://dashscope.aliyuncs.com/api/v1/models",
        ),
        AiProviderPreset(
            id = "zhipu",
            nameRes = R.string.ai_preset_zhipu,
            baseUrl = "https://open.bigmodel.cn/api/paas/v4",
        ),
        AiProviderPreset(
            id = "kimi",
            nameRes = R.string.ai_preset_kimi,
            baseUrl = "https://api.moonshot.cn/v1",
        ),
        AiProviderPreset(
            id = "siliconflow",
            nameRes = R.string.ai_preset_siliconflow,
            baseUrl = "https://api.siliconflow.cn/v1",
        ),
        AiProviderPreset(
            id = "openai",
            nameRes = R.string.ai_preset_openai,
            baseUrl = "https://api.openai.com/v1",
        ),
        AiProviderPreset(
            id = "openrouter",
            nameRes = R.string.ai_preset_openrouter,
            baseUrl = "https://openrouter.ai/api/v1",
        ),
    )

    /** 按接口地址精确匹配预设；自定义地址返回 null */
    fun match(baseUrl: String): AiProviderPreset? {
        val normalized = baseUrl.trim().trimEnd('/')
        return all.firstOrNull { it.baseUrl.trimEnd('/').equals(normalized, ignoreCase = true) }
    }

    /** API Key 的归属键：预设用 ID，自定义地址用规范化地址，避免不同服务商共用密钥 */
    fun providerKey(baseUrl: String): String {
        val normalized = baseUrl.trim().trimEnd('/')
        return match(normalized)?.id ?: "custom:${normalized.lowercase()}"
    }
}
