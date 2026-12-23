package io.legado.app.ai

import io.legado.app.constant.PreferKey
import io.legado.app.utils.GSON
import io.legado.app.utils.getPrefString
import io.legado.app.utils.putPrefString
import splitties.init.appCtx

/**
 * AI 助手配置与凭据存储。
 *
 * 非敏感连接参数写入默认偏好；API Key 与 WorkBuddy 账号令牌统一写入
 * AndroidKeyStore 加密文件，不进入普通偏好，也不参与备份。
 */
object AiConfigStore {

    private val credentialFile = AiEncryptedAccountFile(
        keyAlias = "legado.ai.assistant.credentials.v1",
        fileName = "ai-assistant-credentials",
        keySubject = "Legado AI Assistant",
    )

    fun connection(): AiConnectionConfig {
        val mode = when (appCtx.getPrefString(PreferKey.aiProviderMode)) {
            AiProviderMode.OPENAI_COMPAT.name -> AiProviderMode.OPENAI_COMPAT
            else -> AiProviderMode.WORKBUDDY
        }
        return AiConnectionConfig(
            mode = mode,
            baseUrl = appCtx.getPrefString(PreferKey.aiBaseUrl).orEmpty(),
            model = appCtx.getPrefString(PreferKey.aiModel).orEmpty(),
            workBuddyModel = appCtx.getPrefString(PreferKey.aiWorkBuddyModel).orEmpty(),
        )
    }

    fun saveConnection(config: AiConnectionConfig) {
        appCtx.putPrefString(PreferKey.aiProviderMode, config.mode.name)
        appCtx.putPrefString(PreferKey.aiBaseUrl, config.baseUrl.trim().trimEnd('/'))
        appCtx.putPrefString(PreferKey.aiModel, config.model.trim())
        appCtx.putPrefString(PreferKey.aiWorkBuddyModel, config.workBuddyModel.trim())
    }

    private fun readEnvelope(): AiCredentialEnvelope =
        runCatching {
            credentialFile.read()?.let { GSON.fromJson(it, AiCredentialEnvelope::class.java) }
        }.getOrNull() ?: AiCredentialEnvelope()

    private fun writeEnvelope(envelope: AiCredentialEnvelope) {
        credentialFile.write(GSON.toJson(envelope))
    }

    /** 按服务商归属键读取 API Key；旧版单密钥字段仅归属当前已保存的服务商 */
    fun apiKey(providerKey: String): String {
        val envelope = readEnvelope()
        val specific = envelope.openAiApiKeys[providerKey].orEmpty()
        if (specific.isNotBlank()) return specific
        val currentProvider = AiProviderPresets.providerKey(connection().baseUrl)
        return if (providerKey == currentProvider) envelope.openAiApiKey else ""
    }

    fun saveApiKey(key: String, providerKey: String) {
        val envelope = readEnvelope()
        writeEnvelope(
            envelope.copy(
                openAiApiKey = "",
                openAiApiKeys = envelope.openAiApiKeys + (providerKey to key.trim()),
            ),
        )
    }

    fun workBuddyAccount(): AiWorkBuddyAccount? = readEnvelope().workBuddyAccount

    fun saveWorkBuddyAccount(account: AiWorkBuddyAccount?) {
        writeEnvelope(readEnvelope().copy(workBuddyAccount = account))
    }

    fun clearAll() {
        appCtx.putPrefString(PreferKey.aiProviderMode, null)
        appCtx.putPrefString(PreferKey.aiBaseUrl, null)
        appCtx.putPrefString(PreferKey.aiModel, null)
        appCtx.putPrefString(PreferKey.aiWorkBuddyModel, null)
        writeEnvelope(AiCredentialEnvelope(openAiApiKeys = emptyMap()))
    }
}
