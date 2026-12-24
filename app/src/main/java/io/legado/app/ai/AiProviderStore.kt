package io.legado.app.ai

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import io.legado.app.R
import io.legado.app.constant.PreferKey
import io.legado.app.utils.getPrefString
import io.legado.app.utils.putPrefString
import splitties.init.appCtx

/** 持久化提供商列表与当前激活项；密钥仍由 [AiConfigStore] 加密保存。 */
object AiProviderStore {

    const val WORKBUDDY_ID = "workbuddy"

    private val GSON = Gson()

    /** 内置提供商：WorkBuddy 账号 + OpenAI 兼容端点预设。 */
    fun builtIn(): List<AiProviderConfig> = buildList {
        add(
            AiProviderConfig(
                id = WORKBUDDY_ID,
                name = appCtx.getString(R.string.ai_provider_workbuddy),
                type = AiProviderType.WORKBUDDY,
                builtIn = true,
                order = 0,
            ),
        )
        AiProviderPresets.all.forEachIndexed { index, preset ->
            add(
                AiProviderConfig(
                    id = preset.id,
                    name = appCtx.getString(preset.nameRes),
                    baseUrl = preset.baseUrl,
                    modelsUrl = preset.modelsUrl.orEmpty(),
                    builtIn = true,
                    order = index + 1,
                ),
            )
        }
    }

    /** 全部提供商（含内置与自定义），按保存顺序排列；首次读取时迁移旧配置。 */
    fun all(): List<AiProviderConfig> {
        val raw = appCtx.getPrefString(PreferKey.aiProviders)
        val stored = if (raw.isNullOrBlank()) null else decodeProviders(raw)
        if (stored == null) {
            val migrated = migrateLegacy()
            saveAll(migrated)
            return migrated
        }
        // 补齐版本升级后新增的内置项；内置项名称跟随当前语言资源，未填密钥时清除预置模型
        val defaults = builtIn()
        val defaultsById = defaults.associateBy { it.id }
        val normalized = stored.map { config ->
            val default = defaultsById[config.id]
            if (default != null && config.builtIn) {
                val model = config.model.takeIf {
                    it.isBlank() || config.type != AiProviderType.OPENAI_COMPAT ||
                        AiConfigStore.apiKey(config.id).isNotBlank()
                }.orEmpty()
                config.copy(name = default.name, model = model)
            } else {
                config
            }
        }
        val existingIds = normalized.map { it.id }.toSet()
        val merged = normalized + defaults.filter { it.id !in existingIds }
        return merged.sortedBy { it.order }
    }

    fun find(id: String): AiProviderConfig? = all().firstOrNull { it.id == id }

    fun activeId(): String {
        val saved = appCtx.getPrefString(PreferKey.aiActiveProviderId)
        val list = all()
        return saved?.takeIf { id -> list.any { it.id == id } } ?: WORKBUDDY_ID
    }

    fun active(): AiProviderConfig? = find(activeId())

    fun setActive(id: String) {
        appCtx.putPrefString(PreferKey.aiActiveProviderId, id)
    }

    fun save(config: AiProviderConfig) {
        val list = all().toMutableList()
        val index = list.indexOfFirst { it.id == config.id }
        if (index >= 0) list[index] = config else list.add(config)
        saveAll(list)
    }

    fun delete(id: String) {
        val list = all().filterNot { it.id == id || it.builtIn }
        saveAll(list)
        AiConfigStore.saveApiKey("", id)
        if (activeId() == id) setActive(WORKBUDDY_ID)
    }

    fun setEnabled(id: String, enabled: Boolean) {
        find(id)?.let { save(it.copy(enabled = enabled)) }
    }

    fun reorder(orderedIds: List<String>) {
        val byId = all().associateBy { it.id }
        val ordered = orderedIds.mapNotNull { byId[it] }
            .mapIndexed { index, config -> config.copy(order = index) }
        val missing = all().filterNot { it.id in orderedIds }
        saveAll(ordered + missing.mapIndexed { index, config -> config.copy(order = ordered.size + index) })
    }

    fun apiKey(id: String): String = AiConfigStore.apiKey(id)

    fun saveApiKey(id: String, key: String) = AiConfigStore.saveApiKey(key, id)

    /** 模型列表地址；未单独指定时按 [AiProviderConfig.baseUrl] 推导。 */
    fun resolvedModelsUrl(config: AiProviderConfig): String {
        val custom = config.modelsUrl.trim()
        if (custom.isNotEmpty()) return custom
        val base = config.baseUrl.trim().trimEnd('/')
        val chatRoot = if (base.endsWith("/chat/completions")) {
            base.removeSuffix("/chat/completions").trimEnd('/')
        } else {
            base
        }
        return "$chatRoot/models"
    }

    private fun saveAll(list: List<AiProviderConfig>) {
        val normalized = list.mapIndexed { index, config -> config.copy(order = index) }
        appCtx.putPrefString(PreferKey.aiProviders, GSON.toJson(normalized))
    }

    /** 将旧版单连接配置迁移为提供商列表，避免升级后丢失已填地址、密钥与模型。 */
    private fun migrateLegacy(): List<AiProviderConfig> {
        val legacy = AiConfigStore.connection()
        val configs = builtIn().toMutableList()
        val active = when (legacy.mode) {
            AiProviderMode.WORKBUDDY -> {
                configs[0] = configs[0].copy(model = legacy.workBuddyModel)
                WORKBUDDY_ID
            }
            AiProviderMode.OPENAI_COMPAT -> {
                if (legacy.baseUrl.isBlank()) {
                    WORKBUDDY_ID
                } else {
                    val preset = AiProviderPresets.match(legacy.baseUrl)
                    val id = preset?.id ?: "custom_${System.currentTimeMillis()}"
                    val legacyKey = AiConfigStore.apiKey(AiProviderPresets.providerKey(legacy.baseUrl))
                    val index = configs.indexOfFirst { it.id == id }
                    val base = if (index >= 0) configs[index] else AiProviderConfig(
                        id = id,
                        name = appCtx.getString(R.string.ai_preset_custom),
                        order = configs.size,
                    )
                    val updated = base.copy(
                        baseUrl = legacy.baseUrl,
                        modelsUrl = preset?.modelsUrl.orEmpty(),
                        model = legacy.model,
                        builtIn = preset != null,
                        enabled = true,
                    )
                    if (index >= 0) configs[index] = updated else configs.add(updated)
                    if (legacyKey.isNotBlank()) AiConfigStore.saveApiKey(legacyKey, id)
                    id
                }
            }
        }
        setActive(active)
        return configs
    }

    /**
     * 显式按字段解析提供商列表，不依赖 Gson 对字段名与泛型签名的反射：
     * 旧 release 包混淆过字段名（id -> a、name -> b、type -> c … order -> i），此处兼容两套键名。
     */
    private fun decodeProviders(raw: String): List<AiProviderConfig>? {
        val array = runCatching { JsonParser.parseString(raw).asJsonArray }.getOrNull() ?: return null
        return array.mapNotNull { element ->
            val obj = element?.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            val id = obj.str("id", "a") ?: return@mapNotNull null
            val typeName = obj.str("type", "c").orEmpty()
            val type = AiProviderType.values().firstOrNull { it.name == typeName }
                ?: AiProviderType.OPENAI_COMPAT
            AiProviderConfig(
                id = id,
                name = obj.str("name", "b").orEmpty(),
                type = type,
                baseUrl = obj.str("baseUrl", "d").orEmpty(),
                modelsUrl = obj.str("modelsUrl", "e").orEmpty(),
                model = obj.str("model", "f").orEmpty(),
                enabled = obj.bool("enabled", "g") ?: true,
                builtIn = obj.bool("builtIn", "h") ?: true,
                order = obj.lng("order", "i")?.toInt() ?: 0,
            )
        }
    }

    private fun JsonObject.str(vararg keys: String): String? {
        for (key in keys) {
            val el = get(key)
            if (el != null && el.isJsonPrimitive && el.asJsonPrimitive.isString) return el.asString
        }
        return null
    }

    private fun JsonObject.bool(vararg keys: String): Boolean? {
        for (key in keys) {
            val el = get(key)
            if (el != null && el.isJsonPrimitive && el.asJsonPrimitive.isBoolean) return el.asBoolean
        }
        return null
    }

    private fun JsonObject.lng(vararg keys: String): Long? {
        for (key in keys) {
            val el = get(key)
            if (el != null && el.isJsonPrimitive && el.asJsonPrimitive.isNumber) return el.asLong
        }
        return null
    }
}
