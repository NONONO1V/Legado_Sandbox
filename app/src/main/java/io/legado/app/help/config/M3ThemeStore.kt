package io.legado.app.help.config

import androidx.annotation.Keep
import androidx.compose.material3.ColorScheme
import io.legado.app.constant.PreferKey
import io.legado.app.lib.theme.ThemeStateStore
import io.legado.app.ui.theme.M3ThemeRoles
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonArray
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.getPrefString
import io.legado.app.utils.putPrefString
import splitties.init.appCtx
import java.io.File

/**
 * 主题配色存储（全应用唯一一份日 / 夜 M3 角色色）。
 *
 * 取代原「应用主题」体系：不再有多套主题列表与主题包导入导出，只有一份配色，
 * 存进偏好 [PREF_KEY]（JSON 字符串），随 `config.xml` 备份 / 恢复自动迁移。
 *
 * [appM3Roles] / [appColorScheme] 是 Compose 侧与 View 侧唯一的取色入口：
 * View 侧与 `lib/theme` 经它拿 M3 色板，与 Compose 侧同源。
 */
object M3ThemeStore {

    /** 配色偏好的键名 */
    const val PREF_KEY = "m3ThemeRoles"

    /** 旧版应用主题存储文件与激活 ID 偏好键，仅用于一次性迁移 */
    private const val LEGACY_FILE_NAME = "applicationThemes.json"
    private const val LEGACY_CURRENT_ID_KEY = "currentApplicationThemeId"

    /** 一份配色的日 / 夜两套角色色 */
    @Keep
    data class ThemeRoles(
        val dayM3Roles: M3ThemeRoles? = null,
        val nightM3Roles: M3ThemeRoles? = null,
    )

    /** 旧版 `applicationThemes.json` 的读取结构，仅用于迁移当前主题 */
    @Keep
    private data class LegacyConfig(
        val id: String = "",
        val dayM3Roles: M3ThemeRoles? = null,
        val nightM3Roles: M3ThemeRoles? = null,
    )

    /** 色板缓存：key 含日夜、配色原始值与 [ThemeStateStore.version]，改配色 / 恢复备份后自动失效 */
    private var cachedScheme: Pair<String, ColorScheme>? = null

    /** M3 角色色缓存，同 [cachedScheme] */
    private var cachedRoles: Pair<String, M3ThemeRoles>? = null

    /**
     * 读取当前配色（日 / 夜两套角色色）。
     *
     * 偏好里没有值时尝试从旧版 `applicationThemes.json` 的当前激活主题迁移一次；
     * 迁移不到则返回空角色集（取色回落到 M3 基线的日 / 夜色板）。
     */
    @Synchronized
    fun load(): ThemeRoles {
        val raw = appCtx.getPrefString(PREF_KEY)
        if (!raw.isNullOrBlank()) {
            return GSON.fromJsonObject<ThemeRoles>(raw).getOrNull() ?: ThemeRoles()
        }
        val migrated = migrateLegacy() ?: ThemeRoles()
        // 迁移结果直接落偏好，不走 save()：load() 可能在 Compose 组合期间被调用，
        // 这里不能触发 ThemeStateStore 状态变更；后续 save() / 恢复备份才广播。
        appCtx.putPrefString(PREF_KEY, GSON.toJson(migrated))
        return migrated
    }

    /** 保存配色（写偏好并令取色缓存失效） */
    fun save(day: M3ThemeRoles?, night: M3ThemeRoles?) {
        appCtx.putPrefString(PREF_KEY, GSON.toJson(ThemeRoles(day, night)))
        ThemeStateStore.notifyThemeChanged()
    }

    /**
     * 当前生效的 M3 角色色（配色的唯一真源）。
     *
     * 未配置时回落到 [M3ThemeRoles.baselineLight] / [M3ThemeRoles.baselineDark]；
     * 壁纸路径以偏好实时值为准——用户可单独换壁纸而不改配色。
     */
    @Synchronized
    fun appM3Roles(isNight: Boolean = AppConfig.isNightTheme): M3ThemeRoles {
        val raw = appCtx.getPrefString(PREF_KEY)
        val key = "$isNight|$raw|${ThemeStateStore.version}"
        cachedRoles?.takeIf { it.first == key }?.let { return it.second }
        val theme = load()
        val baseRoles = (if (isNight) theme.nightM3Roles else theme.dayM3Roles)
            ?: if (isNight) M3ThemeRoles.baselineDark else M3ThemeRoles.baselineLight
        val pref = appCtx.getPrefString(if (isNight) PreferKey.bgImageN else PreferKey.bgImage)
        val resolved = if (pref.isNullOrBlank()) {
            baseRoles
        } else {
            baseRoles.copy(backgroundImagePath = pref)
        }
        cachedRoles = key to resolved
        return resolved
    }

    /**
     * 当前 M3 色板（非 Composable 版，供 View 侧与 `lib/theme` 取色扩展使用）。
     *
     * 唯一来源是 [appM3Roles]：M3 角色 → 官方 ColorScheme。Compose 侧经同一份色板渲染，
     * 两侧同源。缓存键含日夜、配色原始值与 [ThemeStateStore.version]，改配色 / 恢复备份后自然失效。
     */
    @Synchronized
    fun appColorScheme(isNight: Boolean = AppConfig.isNightTheme): ColorScheme {
        val raw = appCtx.getPrefString(PREF_KEY)
        val key = "$isNight|$raw|${ThemeStateStore.version}"
        cachedScheme?.takeIf { it.first == key }?.let { return it.second }
        val roles = appM3Roles(isNight)
        val scheme = roles.resolveColorScheme(M3ThemeRoles.isDark(roles, fallback = isNight))
        cachedScheme = key to scheme
        return scheme
    }

    /**
     * 从旧版「应用主题」文件迁移当前激活主题的配色。
     *
     * 只读一次：旧文件存在且当前激活 ID 对应其中一套主题、且该主题带有角色色时返回，
     * 内置默认主题 / 无激活记录 / 解析失败均返回 null，走 M3 基线。
     */
    private fun migrateLegacy(): ThemeRoles? {
        val file = File(appCtx.filesDir, LEGACY_FILE_NAME)
        if (!file.isFile) return null
        val list = runCatching {
            GSON.fromJsonArray<LegacyConfig>(file.readText()).getOrNull()
        }.getOrNull() ?: return null
        val currentId = appCtx.getPrefString(LEGACY_CURRENT_ID_KEY)
        val current = list.firstOrNull { it.id == currentId } ?: return null
        if (current.dayM3Roles == null && current.nightM3Roles == null) return null
        return ThemeRoles(current.dayM3Roles, current.nightM3Roles)
    }
}
