package io.legado.app.help.tts

import android.content.Context
import com.google.gson.JsonParser
import io.legado.app.data.appDb
import io.legado.app.data.entities.TtsEngineRuntimeEntity
import io.legado.app.data.entities.TtsVoiceEntity
import io.legado.app.exception.NoStackTraceException
import io.legado.app.help.config.AppConfig
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonArray
import splitties.init.appCtx

/**
 * 脚本语音引擎仓库。
 *
 * 只保留 NG 体系里真正被朗读链路和设置界面用到的能力：
 * 预置脚本、用户自定义脚本、当前引擎选择、音色目录与运行时参数。
 */
object TtsEngineStore {

    private const val PREF_NAME = "tts_engine_v2"
    private const val KEY_ENGINES = "engines"
    private const val KEY_DELETED = "deleted"

    private val builtInScripts = listOf(
        "mimo_v25_tts.js",
        "mossland_tts.js",
        "stepaudio_25_tts.js",
        "next_edge_proxy.js",
        "multitts_forwarder.js",
        "microsoft_translator.js"
    )

    private val prefs by lazy {
        appCtx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    }

    private var cachedEngines: List<TtsEngineSetting>? = null

    fun engines(): List<TtsEngineSetting> {
        cachedEngines?.let { return it }
        val deleted = deletedIds()
        val saved = savedEngines().associateBy { it.id }
        // 内置脚本的元数据/脚本正文以 assets 里的新版本为准，否则改了内置脚本后
        // 旧配置（含旧 script）会一直盖住新脚本，新增的 options 字段永远出不来。
        // 用户的个性化数据（启停、选项值、音色、音色目录）继续沿用已保存的值。
        val builtIn = builtInEngines().map { fresh ->
            val old = saved[fresh.id] ?: return@map fresh
            if (old.script == fresh.script) {
                old
            } else {
                fresh.copy(
                    enabled = old.enabled,
                    optionValues = old.optionValues,
                    activeVoiceId = old.activeVoiceId,
                    voices = old.voices,
                    disabledVoiceIds = old.disabledVoiceIds,
                )
            }
        }
        val custom = saved.values.filter { it.id !in builtIn.map { engine -> engine.id } }
        val result = (builtIn + custom)
            .filter { it.id !in deleted }
            .sortedBy { it.name }
        cachedEngines = result
        return result
    }

    fun reloadEngines(): List<TtsEngineSetting> {
        cachedEngines = null
        return engines()
    }

    fun engine(id: String?): TtsEngineSetting? {
        if (id.isNullOrBlank()) return null
        return engines().firstOrNull { it.id == id }
    }

    fun activeEngineId(): String {
        val configured = AppConfig.ttsEngine?.takeIf { it.isNotBlank() }
        // 配置里的 id 必须解析到启用中的引擎，否则朗读服务也会回退到第一个启用引擎，
        // 弹窗选中态/摘要必须跟服务用同一个口径，不能显示一个停用的引擎。
        if (configured != null && engine(configured)?.enabled == true) return configured
        return engines().firstOrNull { it.enabled }?.id.orEmpty()
    }

    /** 摘要显示用：实际参与朗读的引擎名；没有启用引擎时返回 null，由界面显示占位文案。 */
    fun activeEngineName(): String? {
        return engine(activeEngineId())?.takeIf { it.enabled }?.name
            ?: engines().firstOrNull { it.enabled }?.name
    }

    fun activeEngine(): TtsEngineSetting {
        return engine(activeEngineId())?.takeIf { it.enabled }
            ?: engines().firstOrNull { it.enabled }
            ?: throw NoStackTraceException("没有可用的语音引擎，请先在朗读设置中启用一个引擎")
    }

    fun selectEngine(id: String) {
        AppConfig.ttsEngine = id
    }

    fun setEnabled(id: String, enabled: Boolean) {
        val current = engine(id) ?: return
        saveEngine(current.copy(enabled = enabled))
        if (!enabled && activeEngineId() == id) {
            AppConfig.ttsEngine = null
        }
    }

    fun saveEngine(engine: TtsEngineSetting) {
        val deleted = deletedIds().toMutableSet().apply { remove(engine.id) }
        val current = savedEngines().associateBy { it.id }.toMutableMap().apply {
            put(engine.id, engine.forConfigSave())
        }
        persist(current.values.toList(), deleted)
        cachedEngines = null
    }

    fun deleteEngine(id: String): Boolean {
        if (id.isBlank()) return false
        val deleted = deletedIds().toMutableSet().apply { add(id) }
        val current = savedEngines().filterNot { it.id == id }
        persist(current, deleted)
        cachedEngines = null
        if (activeEngineId() == id) {
            AppConfig.ttsEngine = null
        }
        return true
    }

    fun voices(engineId: String): List<TtsVoice> {
        return appDb.ttsVoiceDao.getByEngine(engineId).map { it.toVoice() }
    }

    fun voice(engineId: String, voiceId: String?): TtsVoice? {
        if (voiceId.isNullOrBlank()) return null
        return appDb.ttsVoiceDao.get(engineId, voiceId)?.toVoice()
            ?: engine(engineId)?.effectiveVoices()?.firstOrNull { it.id == voiceId }
    }

    suspend fun ensureVoiceCatalog(engine: TtsEngineSetting): TtsEngineSetting {
        if (!engine.supportsVoiceFetch()) return engine
        val existing = voices(engine.id)
        if (existing.isNotEmpty()) {
            return if (engine.effectiveVoices().isEmpty()) {
                engine.copy(runtimeVoices = existing)
            } else {
                engine
            }
        }
        val fetched = runCatching { TtsScriptEngineClient.fetchVoices(engine) }
            .getOrNull()
            .orEmpty()
        if (fetched.isEmpty()) return engine
        val now = System.currentTimeMillis()
        appDb.ttsVoiceDao.replaceForEngine(
            engine.id,
            fetched.map { voice ->
                TtsVoiceEntity(
                    engineId = engine.id,
                    id = voice.id,
                    name = voice.name,
                    language = voice.language,
                    gender = voice.gender,
                    style = voice.style,
                    tagsJson = GSON.toJson(voice.tags),
                    sampleText = voice.sampleText,
                    extraJson = voice.extra?.let { GSON.toJson(it) } ?: "{}",
                    updatedAt = now
                )
            }
        )
        return engine.copy(runtimeVoices = fetched)
    }

    fun saveRuntimeParams(
        engineId: String,
        speed: Int,
        volume: Int,
        pitch: Int
    ) {
        val runtime = appDb.ttsEngineRuntimeDao.get(engineId)
        appDb.ttsEngineRuntimeDao.upsert(
            TtsEngineRuntimeEntity(
                engineId = engineId,
                speed = speed.coerceIn(0, 100),
                volume = volume.coerceIn(0, 100),
                pitch = pitch.coerceIn(0, 100),
                voiceParamsJson = runtime?.voiceParamsJson ?: "{}",
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    private fun savedEngines(): List<TtsEngineSetting> {
        val json = prefs.getString(KEY_ENGINES, null).orEmpty()
        if (json.isBlank()) return emptyList()
        return runCatching { GSON.fromJsonArray<TtsEngineSetting>(json).getOrThrow() }
            .getOrDefault(emptyList())
    }

    private fun deletedIds(): Set<String> {
        val json = prefs.getString(KEY_DELETED, null).orEmpty()
        if (json.isBlank()) return emptySet()
        return runCatching {
            GSON.fromJsonArray<String>(json).getOrThrow().toSet()
        }.getOrDefault(emptySet())
    }

    private fun persist(engines: List<TtsEngineSetting>, deleted: Set<String>) {
        prefs.edit()
            .putString(KEY_ENGINES, GSON.toJson(engines))
            .putString(KEY_DELETED, GSON.toJson(deleted.toList()))
            .apply()
    }

    private fun builtInEngines(): List<TtsEngineSetting> {
        return builtInScripts.mapNotNull { fileName ->
            runCatching {
                val script = appCtx.assets.open("defaultData/tts/$fileName").use {
                    it.readBytes().toString(Charsets.UTF_8)
                }
                engineFromScript(script, fileName)
            }.getOrNull()
        }
    }

    internal fun engineFromScript(script: String, fileName: String): TtsEngineSetting? {
        val meta = parseScriptMetadata(script)
        val id = meta["uuid"]?.takeIf { it.isNotBlank() }
            ?: fileName.substringBeforeLast('.')
        val url = meta["url"].orEmpty()
        return TtsEngineSetting(
            id = id,
            name = meta["name"]?.takeIf { it.isNotBlank() } ?: id,
            type = TtsEngineType.SCRIPT,
            enabled = meta["enabled"]?.equals("true", ignoreCase = true) ?: true,
            builtIn = true,
            script = script,
            url = url,
            baseUrl = url,
            contentType = meta["audioType"]?.takeIf { it.isNotBlank() } ?: "audio/x-wav",
            sampleText = meta["sampleText"],
            defaultSpeed = meta["defaultSpeed"]?.toIntOrNull() ?: 50,
            defaultVolume = meta["defaultVolume"]?.toIntOrNull() ?: 50,
            defaultPitch = meta["defaultPitch"]?.toIntOrNull() ?: 50,
            capabilities = meta["capabilities"]
                ?.split(Regex("[,\\s]+"))
                ?.filter { it.isNotBlank() }
                ?.toSet()
                ?: emptySet()
        )
    }

    internal fun parseScriptMetadata(script: String): Map<String, String> {
        val result = linkedMapOf<String, String>()
        script.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (!trimmed.startsWith("//")) return@forEach
            val body = trimmed.removePrefix("//").trim()
            if (!body.startsWith("@")) return@forEach
            val keyValue = body.removePrefix("@").split(Regex("\\s+"), limit = 2)
            if (keyValue.size == 2) {
                result[keyValue[0].lowercase()] = keyValue[1].trim()
            }
        }
        return result
    }

    private fun TtsEngineSetting.forConfigSave(): TtsEngineSetting = copy(
        runtimeSpeed = null,
        runtimeVolume = null,
        runtimePitch = null,
        runtimeVoices = null,
        runtimeOfflineIssue = null
    )

    private fun TtsVoiceEntity.toVoice(): TtsVoice = TtsVoice(
        id = id,
        name = name,
        language = language,
        gender = gender,
        style = style,
        tags = runCatching { GSON.fromJsonArray<String>(tagsJson).getOrThrow() }
            .getOrDefault(emptyList()),
        sampleText = sampleText,
        extra = runCatching { JsonParser.parseString(extraJson).asJsonObject }
            .getOrNull()
    )

}
