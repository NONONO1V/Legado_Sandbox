package io.legado.app.help.config

import android.content.Context
import androidx.annotation.Keep
import io.legado.app.constant.EventBus
import io.legado.app.constant.PreferKey
import io.legado.app.data.repository.CoverGalleryRepository
import io.legado.app.lib.theme.ThemeStateStore
import io.legado.app.ui.theme.M3ThemeRoles
import io.legado.app.utils.FileUtils
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonArray
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.getPrefString
import io.legado.app.utils.postEvent
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.putPrefString
import io.legado.app.utils.normalizeFileName
import io.legado.app.utils.externalFiles
import io.legado.app.utils.getFile
import io.legado.app.R
import splitties.init.appCtx
import java.util.UUID
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry

/**
 * 应用主题管理器。
 *
 * 将主题、顶栏、底栏、封面图集四个维度的配置组合为一个
 * 「应用主题」整体方案，支持一键切换、导出/导入 zip 包。
 *
 * 导出的 zip 包含 application_theme.json 清单文件和所有
 * 关联资源（背景图、壁纸、图标、封面图片）。
 * 导入时会自动解压资源、创建对应的子配置项。
 *
 * 配置存储在 filesDir/applicationThemes.json 中，单文件最大 5MB。
 */
object ApplicationThemeManager {

    private const val fileName = "applicationThemes.json"
    private const val currentIdKey = "currentApplicationThemeId"
    private const val maxConfigBytes = 5L * 1024 * 1024
    internal const val maxManifestBytes = 2L * 1024 * 1024
    internal const val maxCoverImages = 500
    private val filePath = FileUtils.getPath(appCtx.filesDir, fileName)

    /** 内置默认应用主题的固定 ID，不落盘，不可删除、不可重命名、不可编辑，始终显示在列表首位 */
    const val builtinThemeId = "builtin_default_app_theme"

    /**
     * 内置默认应用主题。
     *
     * 日 / 夜各写入一整套官方 M3 baseline 角色色（[M3ThemeRoles.baselineLight] /
     * [M3ThemeRoles.baselineDark]），而不是空角色走基线：编辑器里能看到每个角色的真实值、
     * 可整份复制作参照；未编辑时观感与官方基线一致，明暗判定仍由 surface 亮度决定。
     * 编辑器保存主题时写的是同一组角色，因此内置主题与用户主题走完全相同的取色路径。
     */
    private val builtinConfig: Config by lazy {
        Config(
            id = builtinThemeId,
            updatedAt = 0L,
            dayM3Roles = M3ThemeRoles.baselineLight,
            nightM3Roles = M3ThemeRoles.baselineDark,
        )
    }

    /** 深拷贝内置默认主题，避免列表项与共享实例互相影响；名称按当前语言现场读取 */
    private fun builtinConfigCopy(): Config = builtinConfig.copy(
        name = appCtx.getString(R.string.application_theme_builtin_name),
        dayM3Roles = builtinConfig.dayM3Roles?.copy(),
        nightM3Roles = builtinConfig.nightM3Roles?.copy(),
    )

    /**
     * 应用主题配置数据类。
     *
     * 配色的唯一真源是日 / 夜两份 [M3ThemeRoles]；壁纸、卡片图、圆角、模糊度都挂在角色集上，
     * 由 [apply] 同步到对应偏好。历史 `.red` 字段只在读盘迁移时解析一次，迁移后立即置空，
     * 不再参与应用、预览和导出。
     *
     * @property id 唯一标识符
     * @property name 主题名称
     * @property author 主题作者；主题包没写时列表卡片用来源标签兜底
     * @property dayCoverGroupId 日间封面图集组 ID
     * @property nightCoverGroupId 夜间封面图集组 ID
     * @property updatedAt 最后更新时间戳
     * @property dayM3Roles 日间 M3 角色色；null 表示未设置，走官方浅色基线
     * @property nightM3Roles 夜间 M3 角色色，语义同 [dayM3Roles]
     */
    @Keep
    data class Config(
        val id: String = UUID.randomUUID().toString(),
        var name: String = "",
        var author: String = "",
        /**
         * 底栏图标包：随主题切换。键为 "{条目key}_{状态}"，值为图标文件绝对路径；
         * null 表示主题不带底栏图标（沿用当前底栏图标 / 默认 Material Symbols 图标）。
         */
        var bottomBarIcons: Map<String, String>? = null,
        var dayCoverGroupId: Long? = null,
        var nightCoverGroupId: Long? = null,
        var updatedAt: Long = System.currentTimeMillis(),
        /** 日间 M3 角色色（配色的唯一真源） */
        var dayM3Roles: M3ThemeRoles? = null,
        /** 夜间 M3 角色色，语义同 [dayM3Roles] */
        var nightM3Roles: M3ThemeRoles? = null,
    )

    /** zip 包内部数据结构，包含清单和各子配置的打包数据 */
    @Keep
    private data class PackageData(
        val version: Int = 1,
        val config: Config,
        val dayCover: CoverPayload? = null,
        val nightCover: CoverPayload? = null,
    )

    /** zip 包内封面图集的载荷数据 */
    @Keep
    private data class CoverPayload(
        val name: String,
        val images: List<String>,
    )

    /**
     * 导入应用主题时的可选范围，日夜间可独立控制。
     *
     * `importDayTheme` / `importNightTheme` 控制的是日 / 夜那套 M3 角色色与壁纸
     * （[Config.dayM3Roles] / [Config.nightM3Roles]）。
     */
    @Keep
    data class ImportOptions(
        val importDayTheme: Boolean = true,
        val importNightTheme: Boolean = true,
        val importDayBottomBar: Boolean = true,
        val importNightBottomBar: Boolean = true,
        val importDayCover: Boolean = true,
        val importNightCover: Boolean = true,
    )

    /**
     * 删除应用主题时的可选范围，控制是否一并删除关联组件，默认全部不勾选。
     *
     * 配色与壁纸就是应用主题本身的一部分（[Config.dayM3Roles] / [Config.nightM3Roles]），
     * 删主题即删配色，不再单列"是否删除日/夜间主题"两个开关。
     */
    @Keep
    data class DeleteOptions(
        val deleteDayBottomBar: Boolean = false,
        val deleteNightBottomBar: Boolean = false,
        val deleteDayCover: Boolean = false,
        val deleteNightCover: Boolean = false,
    )

    /** 将导入选项持久化到 SharedPreferences */
    fun saveImportOptions(context: Context, options: ImportOptions) {
        context.putPrefBoolean(PreferKey.appThemeImportDayTheme, options.importDayTheme)
        context.putPrefBoolean(PreferKey.appThemeImportNightTheme, options.importNightTheme)
        context.putPrefBoolean(PreferKey.appThemeImportDayBottomBar, options.importDayBottomBar)
        context.putPrefBoolean(PreferKey.appThemeImportNightBottomBar, options.importNightBottomBar)
        context.putPrefBoolean(PreferKey.appThemeImportDayCover, options.importDayCover)
        context.putPrefBoolean(PreferKey.appThemeImportNightCover, options.importNightCover)
    }

    /** 从 SharedPreferences 读取持久化的导入选项，默认全部为 true */
    fun getImportOptions(context: Context): ImportOptions = ImportOptions(
        importDayTheme = context.getPrefBoolean(PreferKey.appThemeImportDayTheme, true),
        importNightTheme = context.getPrefBoolean(PreferKey.appThemeImportNightTheme, true),
        importDayBottomBar = context.getPrefBoolean(PreferKey.appThemeImportDayBottomBar, true),
        importNightBottomBar = context.getPrefBoolean(PreferKey.appThemeImportNightBottomBar, true),
        importDayCover = context.getPrefBoolean(PreferKey.appThemeImportDayCover, true),
        importNightCover = context.getPrefBoolean(PreferKey.appThemeImportNightCover, true),
    )

    /** 将删除选项持久化到 SharedPreferences */
    fun saveDeleteOptions(context: Context, options: DeleteOptions) {
        context.putPrefBoolean(PreferKey.appThemeDeleteDayBottomBar, options.deleteDayBottomBar)
        context.putPrefBoolean(PreferKey.appThemeDeleteNightBottomBar, options.deleteNightBottomBar)
        context.putPrefBoolean(PreferKey.appThemeDeleteDayCover, options.deleteDayCover)
        context.putPrefBoolean(PreferKey.appThemeDeleteNightCover, options.deleteNightCover)
    }

    /** 从 SharedPreferences 读取持久化的删除选项，默认全部为 false */
    fun getDeleteOptions(context: Context): DeleteOptions = DeleteOptions(
        deleteDayBottomBar = context.getPrefBoolean(PreferKey.appThemeDeleteDayBottomBar, false),
        deleteNightBottomBar = context.getPrefBoolean(PreferKey.appThemeDeleteNightBottomBar, false),
        deleteDayCover = context.getPrefBoolean(PreferKey.appThemeDeleteDayCover, false),
        deleteNightCover = context.getPrefBoolean(PreferKey.appThemeDeleteNightCover, false),
    )

    /** 从文件加载所有应用主题配置（内置默认主题始终排在首位且不落盘），自动校验大小和格式 */
    fun load(): MutableList<Config> {
        val items = loadPersisted()
        items.add(0, builtinConfigCopy())
        return items
    }

    /** 判断是否为内置默认应用主题 */
    fun isBuiltin(config: Config): Boolean = config.id == builtinThemeId

    /** 从文件加载用户持久化的应用主题配置，不含内置默认主题 */
    private fun loadPersisted(): MutableList<Config> {
        val file = File(filePath)
        if (!file.isFile) return mutableListOf()
        require(file.length() <= maxConfigBytes) { appCtx.getString(R.string.app_theme_config_too_large) }
        val parsed = GSON.fromJsonArray<Config>(file.readText()).getOrElse {
            throw IllegalStateException(appCtx.getString(R.string.app_theme_config_corrupted), it)
        }
        return parsed.map { sanitize(it) }
            // 防御历史落盘数据中残留的内置 ID，避免 load() 出现重复的内置项
            .filterNot { it.id == builtinThemeId }
            .toMutableList()
    }

    /**
     * 获取当前激活的应用主题 ID。
     *
     * 首次安装 / 删除当前主题后偏好为空，此时回落内置默认主题，确保首装即套用
     * [builtinConfig] 的 M3 角色色，而不是空角色走官方基线。
     */
    fun currentId(context: Context): String =
        context.getPrefString(currentIdKey).takeUnless { it.isNullOrBlank() } ?: builtinThemeId

    /** 按 ID 查找配置 */
    fun find(id: String): Config? = load().firstOrNull { it.id == id }

    // ===== 取色桥（View 侧与 lib/theme 扩展的唯一颜色来源）=====

    /** 色板缓存：key 含日夜、主题 ID 与 [ThemeStateStore.version]，切主题/导入后自动失效 */
    private var cachedScheme: Pair<String, androidx.compose.material3.ColorScheme>? = null

    /**
     * 当前 M3 色板（**非 Composable 版**，供 View 侧与 `lib/theme` 取色扩展使用）。
     *
     * 唯一来源是 [appM3Roles]：M3 角色 → 官方 ColorScheme。Compose 侧经同一份色板渲染，
     * View 侧读这里，两侧同源。缓存键含日夜、主题 ID 与 [ThemeStateStore.version]，
     * 切主题 / 导入后自然失效。
     */
    @Synchronized
    fun appColorScheme(isNight: Boolean = AppConfig.isNightTheme): androidx.compose.material3.ColorScheme {
        val themeId = currentId(appCtx)
        val key = "$isNight|$themeId|${ThemeStateStore.version}"
        cachedScheme?.takeIf { it.first == key }?.let { return it.second }
        val roles = appM3Roles(isNight)
        val scheme = roles.resolveColorScheme(M3ThemeRoles.isDark(roles, fallback = isNight))
        cachedScheme = key to scheme
        return scheme
    }

    /** M3 角色色缓存：key 含日夜、主题 ID 与版本，切主题/导入后自动失效 */
    private var cachedRoles: Pair<String, M3ThemeRoles>? = null

    /**
     * 当前生效的 M3 角色色（配色的唯一真源）。
     *
     * 配色只读 [Config.dayM3Roles] / [Config.nightM3Roles]；字段缺失时回落到内置 M3 基线。
     * 壁纸路径以偏好实时值为准——用户可单独换壁纸而主题配置不变。
     */
    @Synchronized
    fun appM3Roles(isNight: Boolean = AppConfig.isNightTheme): M3ThemeRoles {
        val themeId = currentId(appCtx)
        val key = "$isNight|$themeId|${ThemeStateStore.version}"
        cachedRoles?.takeIf { it.first == key }?.let { return it.second }
        val config = find(themeId)
        val baseRoles = (if (isNight) config?.nightM3Roles else config?.dayM3Roles)
            ?: if (isNight) {
                M3ThemeRoles(surface = "#FF1C1B1F", background = "#FF1C1B1F")
            } else {
                M3ThemeRoles()
            }
        val pref = appCtx.getPrefString(if (isNight) PreferKey.bgImageN else PreferKey.bgImage)
        val resolved = if (pref.isNullOrBlank()) {
            baseRoles
        } else {
            baseRoles.copy(backgroundImagePath = pref)
        }
        cachedRoles = key to resolved
        return resolved
    }

    /** 导出当前应用主题为原生 zip（含所有关联资源） */
    fun exportCurrent(context: Context): File {
        val current = load().firstOrNull { isCurrent(context, it) }
            ?: captureCurrent(context, appCtx.getString(R.string.application_theme_manage))
        validateForApply(context, current)
        return exportConfig(context, current)
    }

    /** 导出指定应用主题为原生 zip（application_theme.json + 资源） */
    fun exportConfig(context: Context, config: Config): File {
        val dir = appCtx.cacheDir.resolve("applicationThemeExports").apply { mkdirs() }
        val exportName = config.name.normalizeFileName().ifBlank { "application_theme" }
        return dir.resolve("$exportName.zip").apply {
            ZipOutputStream(outputStream().buffered()).use { zip ->
                // 打包前把本地绝对路径换成 zip 内条目；导入时再落回本地并改写角色里的路径
                val packagedConfig = config.copy(
                    dayM3Roles = packageRoleAssets(zip, config.dayM3Roles, false),
                    nightM3Roles = packageRoleAssets(zip, config.nightM3Roles, true),
                )
                val data = PackageData(
                    config = packagedConfig,
                    dayCover = packageCover(zip, config.dayCoverGroupId, "covers/day"),
                    nightCover = packageCover(zip, config.nightCoverGroupId, "covers/night"),
                )
                zip.putNextEntry(ZipEntry("application_theme.json"))
                zip.write(GSON.toJson(data).toByteArray())
                zip.closeEntry()
            }
        }
    }

    /**
     * 导入原生应用主题包。
     *
     * 仅接受本 App 导出的 zip：根目录必须带 `application_theme.json`。
     */
    suspend fun importFile(file: File, options: ImportOptions? = null): Config {
        require(file.isFile) { appCtx.getString(R.string.app_theme_invalid_format) }
        require(file.length() <= maxConfigBytes) { appCtx.getString(R.string.app_theme_config_too_large) }
        val temp = appCtx.cacheDir.resolve("applicationThemeImport/${UUID.randomUUID()}").apply { mkdirs() }
        try {
            val data = ZipFile(file).use { zip ->
                val manifest = zip.getEntry("application_theme.json")
                    ?: throw IllegalArgumentException(appCtx.getString(R.string.app_theme_invalid_format))
                require(manifest.size <= maxManifestBytes) {
                    appCtx.getString(R.string.app_theme_config_too_large)
                }
                val json = zip.getInputStream(manifest).bufferedReader(Charsets.UTF_8).use { it.readText() }
                GSON.fromJsonObject<PackageData>(json).getOrElse {
                    throw IllegalStateException(appCtx.getString(R.string.app_theme_config_corrupted), it)
                }
            }
            require(data.version == 1) { appCtx.getString(R.string.app_theme_invalid_format) }
            val config = stripComponents(sanitize(data.config), options)
            restoreImportedAssets(file, temp, data, config, options)
            return addImported(config)
        } finally {
            temp.deleteRecursively()
        }
    }

    /** 把 zip 内的壁纸 / 卡片图 / 封面图集落盘，并写回配置里的路径与图集 ID */
    private suspend fun restoreImportedAssets(
        zipFile: File,
        temp: File,
        data: PackageData,
        config: Config,
        options: ImportOptions?,
    ) {
        ZipFile(zipFile).use { zip ->
            fun copyEntry(entry: ZipEntry, name: String): File? {
                val ext = entry.name.substringAfterLast('.', "")
                    .takeIf { it.isNotBlank() && it.length <= 8 }
                    ?.let { ".$it" }
                    .orEmpty()
                val target = File(temp, "${name}_${System.nanoTime()}$ext")
                if (!target.canonicalPath.startsWith(temp.canonicalPath)) return null
                zip.getInputStream(entry).use { input ->
                    FileOutputStream(target).use { output -> input.copyTo(output) }
                }
                return target.takeIf { it.isFile }
            }

            fun materialize(raw: String?, name: String): String? {
                if (raw.isNullOrBlank()) return null
                if (raw.startsWith("http", true) || File(raw).isAbsolute) return raw
                val entry = zip.getEntry(raw) ?: return null
                return copyEntry(entry, name)?.absolutePath
            }

            fun collect(prefix: String, name: String): List<File> = zip.entries().asSequence()
                .filter { !it.isDirectory && it.name.startsWith("$prefix/") && ".." !in it.name }
                .sortedBy { it.name }
                .mapIndexedNotNull { index, entry -> copyEntry(entry, "${name}_$index") }
                .toList()

            if (options?.importDayTheme != false) {
                config.dayM3Roles = config.dayM3Roles?.let { roles ->
                    roles.copy(
                        backgroundImagePath = materialize(roles.backgroundImagePath, "day_wallpaper"),
                    )
                }
            }
            if (options?.importNightTheme != false) {
                config.nightM3Roles = config.nightM3Roles?.let { roles ->
                    roles.copy(
                        backgroundImagePath = materialize(roles.backgroundImagePath, "night_wallpaper"),
                    )
                }
            }

            val repo = CoverGalleryRepository()
            if (config.dayCoverGroupId != null && data.dayCover != null) {
                val files = collect("covers/day", "day_cover")
                if (files.isEmpty()) {
                    config.dayCoverGroupId = null
                } else {
                    val groupId = repo.addGroup(data.dayCover.name.ifBlank { "${config.name} 日间封面" })
                    repo.addImageFiles(appCtx, groupId, files)
                    config.dayCoverGroupId = groupId
                }
            }
            if (config.nightCoverGroupId != null && data.nightCover != null) {
                val files = collect("covers/night", "night_cover")
                if (files.isEmpty()) {
                    config.nightCoverGroupId = null
                } else {
                    val groupId = repo.addGroup(data.nightCover.name.ifBlank { "${config.name} 夜间封面" })
                    repo.addImageFiles(appCtx, groupId, files)
                    config.nightCoverGroupId = groupId
                }
            }
        }
    }

    /**
     * 按导入选项剥离未选中的组件，将对应字段置为默认值。
     *
     * 配色与壁纸内联在 [Config.dayM3Roles] / [Config.nightM3Roles] 里，
     * 由 `importDayTheme` / `importNightTheme` 两个开关整套接/不接，不在这里按字段剥离。
     */
    internal fun stripComponents(config: Config, options: ImportOptions?): Config {
        if (options == null) return config
        return config.copy(
            dayM3Roles = config.dayM3Roles.takeIf { options.importDayTheme },
            nightM3Roles = config.nightM3Roles.takeIf { options.importNightTheme },
            bottomBarIcons = if (options.importDayBottomBar || options.importNightBottomBar) config.bottomBarIcons else null,
            dayCoverGroupId = if (options.importDayCover) config.dayCoverGroupId else null,
            nightCoverGroupId = if (options.importNightCover) config.nightCoverGroupId else null,
        )
    }

    internal fun addImported(imported: Config): Config {
        val items = load()
        val baseName = imported.name.trim().ifBlank { appCtx.getString(io.legado.app.R.string.application_theme_manage) }
        // 同名配置直接覆盖（复用原有 ID），避免反复追加“名称 2”；内置默认主题不参与同名覆盖
        val existingIndex = items.indexOfFirst { it.id != builtinThemeId && it.name == baseName }
        val next = if (existingIndex >= 0) {
            imported.copy(id = items[existingIndex].id, name = baseName, updatedAt = System.currentTimeMillis())
        } else {
            imported.copy(
                id = UUID.randomUUID().toString(),
                name = uniqueName(baseName, items.map { it.name }.toSet()),
                updatedAt = System.currentTimeMillis(),
            )
        }
        if (existingIndex >= 0) items[existingIndex] = next else items.add(next)
        save(items)
        // 导入即把主题携带的底栏图标收成一份「图标集」（默认未启用，应用该主题时才点亮）。
        // 之前只在 apply() 里入集，导致「导入多个带图标的主题，画廊却只有一个」。
        next.bottomBarIcons?.takeIf { it.isNotEmpty() }?.let { icons ->
            NavBarIconSetStore.upsert(
                NavBarIconSet(
                    id = next.id,
                    name = next.name.ifBlank { appCtx.getString(R.string.nav_bar_icon) },
                    isActive = next.id == currentId(appCtx),
                    source = "theme:${next.id}",
                    icons = icons,
                ),
            )
        }
        return next
    }

    /** 判断指定配置是否与当前系统状态完全匹配 */
    fun isCurrent(context: Context, config: Config): Boolean = currentId(context) == config.id &&
        (config.dayCoverGroupId == null || selectedCoverGroupId(context, false) == config.dayCoverGroupId) &&
        (config.nightCoverGroupId == null || selectedCoverGroupId(context, true) == config.nightCoverGroupId)

    /**
     * 从当前系统状态快照生成一个新配置。
     *
     * 配色取当前生效的 M3 角色色；壁纸路径以偏好实时值为准——用户可以单独换壁纸，
     * 那份改动不会回写主题配置，快照时必须以实际生效值为准。
     */
    fun captureCurrent(context: Context, name: String, id: String? = null): Config {
        val current = find(currentId(context))
        return Config(
            id = id ?: UUID.randomUUID().toString(),
            name = name.trim(),
            // 从某套主题快照出来的副本沿用原作者（相当于"改了颜色但出处还在"）
            author = current?.author.orEmpty(),
            dayM3Roles = appM3Roles(false).copy(
                backgroundImagePath = context.getPrefString(PreferKey.bgImage),
            ),
            nightM3Roles = appM3Roles(true).copy(
                backgroundImagePath = context.getPrefString(PreferKey.bgImageN),
            ),
            dayCoverGroupId = selectedCoverGroupId(context, false),
            nightCoverGroupId = selectedCoverGroupId(context, true),
        )
    }

    /** 新增配置（名称不能重复） */
    fun add(config: Config) {
        val items = load()
        require(config.name.isNotBlank())
        require(items.none { it.name == config.name })
        items.add(config)
        save(items)
    }

    /** 替换配置（同 ID 覆盖，名称不能与其他配置重复）；内置默认主题固定不变，忽略覆盖 */
    fun replace(config: Config) {
        if (config.id == builtinThemeId) return
        val items = load()
        require(config.name.isNotBlank())
        require(items.none { it.id != config.id && it.name == config.name })
        val index = items.indexOfFirst { it.id == config.id }
        if (index >= 0) items[index] = config else items.add(config)
        save(items)
    }

    /** 重命名配置；内置默认主题名称固定，忽略重命名 */
    fun rename(id: String, name: String) {
        if (id == builtinThemeId) return
        val items = load()
        val nextName = name.trim()
        require(nextName.isNotBlank())
        require(items.none { it.id != id && it.name == nextName })
        val index = items.indexOfFirst { it.id == id }
        if (index >= 0) {
            items[index] = items[index].copy(name = nextName, updatedAt = System.currentTimeMillis())
            save(items)
        }
    }

    /** 删除配置，若删除的是当前配置则清除激活标记；内置默认主题不可删除 */
    fun delete(context: Context, id: String) {
        if (id == builtinThemeId) return
        save(load().filterNot { it.id == id })
        if (currentId(context) == id) context.putPrefString(currentIdKey, "")
    }

    /**
     * 将指定配置按给定顺序移到用户配置区最前。
     *
     * 落盘顺序即列表顺序（内置默认主题由代码生成、恒在首位），因此按 [ids] 的迭代顺序
     * 取出目标项再整体保存即可；内置主题不在 [Config.id] 命中范围内，天然不受影响。
     */
    fun toTop(ids: Set<String>) {
        if (ids.isEmpty()) return
        val items = load().filterNot { it.id == builtinThemeId }.toMutableList()
        val moved = items.filter { it.id in ids }
        if (moved.isEmpty()) return
        items.removeAll { it.id in ids }
        items.addAll(0, moved)
        save(items)
    }

    /**
     * 删除配置并可选删除关联组件。
     *
     * @param context 上下文
     * @param id 要删除的主题配置 ID
     * @param options 删除选项，控制是否一并删除关联的主题、顶栏、底栏、封面图集
     */
    suspend fun deleteWithComponents(context: Context, id: String, options: DeleteOptions) {
        // 内置默认主题不可删除
        if (id == builtinThemeId) return
        val config = load().firstOrNull { it.id == id }

        // 删除关联的底栏图标目录（图标随主题，存于 navigationBarIcons/<themeId>/）
        if ((options.deleteDayBottomBar || options.deleteNightBottomBar) && config != null) {
            appCtx.externalFiles.getFile("navigationBarIcons", config.id).deleteRecursively()
        }

        // 删除关联的日间封面图集
        if (options.deleteDayCover && config?.dayCoverGroupId != null) {
            CoverGalleryRepository().deleteGroup(config.dayCoverGroupId!!)
        }

        // 删除关联的夜间封面图集
        if (options.deleteNightCover && config?.nightCoverGroupId != null) {
            CoverGalleryRepository().deleteGroup(config.nightCoverGroupId!!)
        }

        // 最后删除主题配置本身
        save(load().filterNot { it.id == id })
        if (currentId(context) == id) context.putPrefString(currentIdKey, "")
        // 背景图留到配置删完再清：判据是「是否还被其它主题引用」，必须在移除本主题之后算
        config?.let { deleteOrphanBackgroundImages(context, it) }
    }

    /**
     * 清理被删主题的专属背景图，避免主题删了图片还占空间。
     *
     * 逐层拦截，宁可留文件也不误删用户自己的图：
     * - 只处理应用自管理的拷贝（URL 壁纸按 URL 落盘的缓存、主题目录内的文件名），
     *   用户从相册选的绝对路径不属于主题资源，一律不动；
     * - 仍被其它主题引用、或当前偏好仍指向它的文件保留。
     */
    private fun deleteOrphanBackgroundImages(context: Context, removed: Config) {
        val entries = listOf(
            PreferKey.bgImage to removed.dayM3Roles?.backgroundImagePath,
            PreferKey.bgImageN to removed.nightM3Roles?.backgroundImagePath,
        )
        val remaining = load()
        entries.forEach { (prefKey, rawPath) ->
            if (rawPath.isNullOrBlank()) return@forEach
            val stillUsed = remaining.any {
                it.dayM3Roles?.backgroundImagePath == rawPath ||
                    it.nightM3Roles?.backgroundImagePath == rawPath
            }
            if (stillUsed) return@forEach
            if (context.getPrefString(prefKey) == rawPath) return@forEach
            val filePath = when {
                rawPath.startsWith("http") ->
                    FileUtils.getPath(appCtx.externalFiles, prefKey, ThemeConfig.getUrlToFile(rawPath))
                // 不含分隔符 = 主题目录内的文件名；含分隔符是绝对路径，属用户文件
                !rawPath.contains(File.separator) ->
                    FileUtils.getPath(appCtx.externalFiles, prefKey, rawPath)
                else -> return@forEach
            }
            FileUtils.delete(filePath)
        }
    }

    /**
     * 应用主题配置。
     * 依次应用配色与壁纸、顶栏、底栏、封面图集，
     * 然后发送事件总线通知 UI 刷新。
     *
     * 颜色不需要在这里落盘——[appColorScheme] 直接按 `currentId` 读 [Config.dayM3Roles] /
     * [Config.nightM3Roles]。壁纸的图片路径与铺法仍要同步进 `PreferKey.bgImage` /
     * `bgImageFit`：`ThemeConfig.getBgImage` 与 `getBackgroundSignature` 按这两个偏好键解析文件。
     * 壁纸模糊与透明度不在此列——它们已改读主题角色里对应的非颜色字段。
     */
    fun apply(context: Context, config: Config) {
        validateForApply(context, config)
        val wasNight = AppConfig.isNightTheme
        context.putPrefString(PreferKey.bgImage, config.dayM3Roles?.backgroundImagePath)
        context.putPrefString(PreferKey.bgImageN, config.nightM3Roles?.backgroundImagePath)
        context.putPrefString(PreferKey.bgImageFit, config.dayM3Roles?.backgroundImageFit ?: "")
        context.putPrefString(PreferKey.bgImageFitN, config.nightM3Roles?.backgroundImageFit ?: "")

        val coverRepository = CoverGalleryRepository()
        // 封面图集为 null 表示「未设置」，应用时重置为默认（不使用图集），而非保持现状
        coverRepository.setSelectedGroup(false, config.dayCoverGroupId)
        coverRepository.setSelectedGroup(true, config.nightCoverGroupId)

        // 底栏图标跟随主题：把主题带的图标包套到全局底栏配置上
        applyBottomBarIcons(context, config.bottomBarIcons)
        // 同步「底栏图标集」画廊的启用态：带图标则标该集为当前使用；
        // 不带图标（全局图标已被重置）时清空启用标记，避免旧集仍显示「当前使用」
        val icons = config.bottomBarIcons
        if (!icons.isNullOrEmpty()) {
            NavBarIconSetStore.upsert(
                NavBarIconSet(
                    id = config.id,
                    name = config.name.ifBlank { appCtx.getString(R.string.nav_bar_icon) },
                    isActive = true,
                    source = "theme:${config.id}",
                    icons = icons,
                ),
            )
        } else {
            NavBarIconSetStore.clearActive()
        }

        AppConfig.isNightTheme = wasNight
        ThemeConfig.applyDayNight(context)
        context.putPrefString(currentIdKey, config.id)
        postEvent(EventBus.TOP_BAR_CHANGED, wasNight)
        postEvent(EventBus.NAVIGATION_BAR_CHANGED, wasNight)
        postEvent(EventBus.BOOKSHELF_REFRESH, "")
    }

    /** 把主题带的底栏图标包写入全局底栏配置（图标随主题切换） */
    private fun applyBottomBarIcons(context: Context, icons: Map<String, String>?) {
        val current = NavigationBarConfig.activeConfig(context)
        val updated = current.copySelf().apply {
            this.icons = icons ?: emptyMap()
            updatedAt = System.currentTimeMillis()
        }
        NavigationBarConfig.saveConfig(context, updated)
    }

    /**
     * 生成配置摘要文本，用于列表展示。
     *
     * 只列底栏 / 封面两个**引用型**组件：配色与壁纸就是应用主题本身，
     * 再列一行等于把列表标题重复一遍。
     */
    fun summary(context: Context, config: Config): String {
        val covers = CoverGalleryRepository()
        val dayCover = covers.getGroupName(config.dayCoverGroupId) ?: context.getString(io.legado.app.R.string.application_theme_not_set)
        val nightCover = covers.getGroupName(config.nightCoverGroupId) ?: context.getString(io.legado.app.R.string.application_theme_not_set)
        return appCtx.getString(R.string.app_theme_summary_format, dayCover, nightCover)
    }

    /** 安全保存配置列表：先写临时文件再原子替换，并备份原文件；内置默认主题由代码生成，不落盘 */
    private fun save(items: List<Config>) {
        val persisted = items.filterNot { it.id == builtinThemeId }
        val target = FileUtils.createFileIfNotExist(filePath)
        val temp = File("$filePath.tmp")
        temp.writeText(GSON.toJson(persisted))
        if (target.exists()) target.copyTo(File("$filePath.bak"), overwrite = true)
        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
        // 主题列表变了（新增 / 覆盖 / 删除 / 重命名）都要让取色缓存失效：
        // 覆盖当前主题时 ID 与日夜都不变，只有版本号变了才不会读到旧槽位
        ThemeStateStore.notifyThemeChanged()
    }

    private fun selectedCoverGroupId(context: Context, isNight: Boolean): Long? = context.getPrefString(
        if (isNight) PreferKey.coverCollectionNight else PreferKey.coverCollectionDay,
    )?.toLongOrNull()

    /**
     * 把 M3 角色集里的壁纸 / 卡片图打进 zip，并把路径换成包内条目名。
     *
     * 在线图片只保留 URL；本地文件已丢失时置空，避免导出一份带悬空引用的包。
     */
    private fun packageRoleAssets(
        zip: ZipOutputStream,
        roles: M3ThemeRoles?,
        isNight: Boolean,
    ): M3ThemeRoles? {
        roles ?: return null
        val mode = if (isNight) "night" else "day"
        return roles.copy(
            backgroundImagePath = packageAsset(
                zip,
                roles.backgroundImagePath,
                "wallpaper/$mode",
                if (isNight) PreferKey.bgImageN else PreferKey.bgImage,
            ),
        )
    }

    private fun packageAsset(
        zip: ZipOutputStream,
        path: String?,
        entryPrefix: String,
        prefDirKey: String,
    ): String? {
        val raw = path?.takeIf { it.isNotBlank() } ?: return null
        if (raw.startsWith("http", true)) return raw
        val source = File(raw).takeIf { it.isFile }
            ?: appCtx.externalFiles.getFile(prefDirKey).getFile(raw).takeIf { it.isFile }
            ?: return null
        return addZipFile(zip, source, entryPrefix)
    }

    private fun packageCover(zip: ZipOutputStream, groupId: Long?, prefix: String): CoverPayload? {
        val group = CoverGalleryRepository().allGroupsWithImages()
            .firstOrNull { it.group.id == groupId } ?: return null
        val images = group.images.mapIndexedNotNull { index, image ->
            File(image.path).takeIf { it.isFile }?.let { addZipFile(zip, it, "$prefix/$index") }
        }
        return CoverPayload(group.group.name, images)
    }

    private fun addZipFile(zip: ZipOutputStream, file: File, basePath: String): String {
        val extension = file.extension.takeIf { it.isNotBlank() }?.let { ".$it" }.orEmpty()
        val path = "$basePath$extension"
        zip.putNextEntry(ZipEntry(path))
        file.inputStream().buffered().use { it.copyTo(zip) }
        zip.closeEntry()
        return path
    }

    private fun uniqueName(base: String, used: Set<String>): String {
        val normalized = base.trim().ifBlank { appCtx.getString(R.string.app_theme_component_default_name) }
        if (normalized !in used) return normalized
        var index = 2
        while ("$normalized $index" in used) index++
        return "$normalized $index"
    }

    /**
     * 校验配置是否可以应用：壁纸文件存在性、子配置是否存在。
     *
     * 颜色不需要校验——[M3ThemeRoles] 的角色是**可空字符串**，解析失败只表示该角色未设置，
     * 会由官方 ColorScheme 基线补齐，不存在"这份配置应用不了"的情况。
     */
    private fun validateForApply(context: Context, config: Config) {
        listOf(config.dayM3Roles to false, config.nightM3Roles to true).forEach { (roles, isNight) ->
            roles?.backgroundImagePath?.takeIf { File(it).isAbsolute }?.let { path ->
                require(File(path).isFile) {
                    appCtx.getString(
                        R.string.app_theme_bg_image_missing,
                        appCtx.getString(if (isNight) R.string.night else R.string.day),
                    )
                }
            }
        }
        val groupIds = CoverGalleryRepository().allGroupsWithImages().map { it.group.id }.toSet()
        config.dayCoverGroupId?.let { require(it in groupIds) { appCtx.getString(R.string.app_theme_day_cover_missing) } }
        config.nightCoverGroupId?.let { require(it in groupIds) { appCtx.getString(R.string.app_theme_night_cover_missing) } }
    }

    /** 清洗并验证导入的配置数据，确保所有字段合法 */
    private fun sanitize(source: Config): Config {
        val id = runCatching { source.id }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: UUID.randomUUID().toString()
        val name = runCatching { source.name }.getOrNull()?.trim()?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException(appCtx.getString(R.string.app_theme_name_invalid))
        return Config(
            id = id,
            name = name,
            // 作者不是必填：老配置里没有这个字段，GSON 反序列化出来可能是 null
            author = runCatching { source.author }.getOrNull()?.trim().orEmpty(),
            bottomBarIcons = runCatching { source.bottomBarIcons }.getOrNull(),
            dayCoverGroupId = runCatching { source.dayCoverGroupId }.getOrNull(),
            nightCoverGroupId = runCatching { source.nightCoverGroupId }.getOrNull(),
            updatedAt = runCatching { source.updatedAt }.getOrDefault(System.currentTimeMillis()),
            dayM3Roles = runCatching { source.dayM3Roles }.getOrNull(),
            nightM3Roles = runCatching { source.nightM3Roles }.getOrNull(),
        )
    }
}
