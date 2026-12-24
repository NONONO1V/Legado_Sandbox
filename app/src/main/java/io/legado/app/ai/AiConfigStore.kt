package io.legado.app.ai

import com.google.gson.JsonParser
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

    /**
     * 显式按字段解析凭据文件，不依赖 Gson 反射字段名：
     * 正式键名来自 `@SerializedName`（openai_api_key / openai_api_keys / workbuddy_account），
     * 同时兼容旧 release 若丢失注解时被混淆成的 a / b / c。
     */
    private fun readEnvelope(): AiCredentialEnvelope {
        val raw = runCatching { credentialFile.read() }.getOrNull() ?: return AiCredentialEnvelope()
        val obj = runCatching { JsonParser.parseString(raw).asJsonObject }.getOrNull()
            ?: return AiCredentialEnvelope()
        val account = (obj.get("workbuddy_account") ?: obj.get("c"))
            ?.takeIf { it.isJsonObject }?.asJsonObject
        val keys = (obj.get("openai_api_keys") ?: obj.get("b"))
            ?.takeIf { it.isJsonObject }?.asJsonObject
            ?.entrySet()
            ?.mapNotNull { (key, value) ->
                value?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }
                    ?.asString?.let { key to it }
            }
            ?.toMap()
            .orEmpty()
        val legacyKey = (obj.get("openai_api_key") ?: obj.get("a"))
            ?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }
            ?.asString.orEmpty()
        return AiCredentialEnvelope(
            openAiApiKey = legacyKey,
            openAiApiKeys = keys,
            workBuddyAccount = account?.let { element ->
                runCatching { GSON.fromJson(element, AiWorkBuddyAccount::class.java) }.getOrNull()
            },
        )
    }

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
