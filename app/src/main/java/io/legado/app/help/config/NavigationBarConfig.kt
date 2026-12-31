package io.legado.app.help.config

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.annotation.IdRes
import androidx.annotation.Keep
import androidx.annotation.StringRes
import androidx.core.content.edit
import androidx.core.graphics.drawable.toDrawable
import com.google.gson.JsonArray
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import io.legado.app.R
import io.legado.app.constant.EventBus
import io.legado.app.lib.theme.EInkRender
import io.legado.app.utils.ColorUtils
import io.legado.app.utils.GSON
import io.legado.app.utils.SvgUtils
import io.legado.app.utils.defaultSharedPreferences
import io.legado.app.utils.externalFiles
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.getFile
import io.legado.app.utils.getPrefString
import io.legado.app.utils.postEvent
import splitties.init.appCtx
import java.io.File

/**
 * 底栏导航栏配置数据类。
 *
 * 底栏的**固定外观**：只有一份，不分日夜，也没有"配置包"概念。
 *
 * 用户能改的只有「底栏外观」页里的形态预设（[layoutMode] + [effectMode]）、文字标签开关
 * （[showLabels]）与「底栏图标」页的自定义图标（[icons]）。
 * **颜色与透明度一律不可自定义**——底栏只跟随主题提供的页面背景与强调色（见
 * [hasBackground] 与渲染侧的取色）。
 *
 * @property layoutMode 布局模式：[LAYOUT_FLOATING] / [LAYOUT_STANDARD] / [LAYOUT_HIDE]
 * @property effectMode 视觉效果：[EFFECT_SOLID] / [EFFECT_FROSTED] / [EFFECT_GLASS] / [EFFECT_GLASS_TEXTURE]
 * @property icons 自定义图标映射，key 格式为 "{itemKey}_{state}"
 * @property updatedAt 最后更新时间戳
 */
@Keep
data class NavigationBarConfig(
    var layoutMode: String = LAYOUT_STANDARD,
    var effectMode: String = EFFECT_SOLID,
    /**
     * 是否在图标下方显示文字标签。
     *
     * 默认 false：Material 的 AUTO 在有 4 个以上条目时本来就不显示标签，
     * 保持现状不改变既有观感；想要标签的用户在这里打开。
     */
    var showLabels: Boolean = false,
    var icons: Map<String, String> = emptyMap(),
    var updatedAt: Long = System.currentTimeMillis(),
) {

    /**
     * 底栏导航项元数据：key 用于自定义图标的存储与默认图标映射，menuId 是页面标识
     * （[io.legado.app.ui.main.MainPage] 与底栏共用）。菜单资源已随 Compose 重写删除，
     * 这里不再持有图标资源——没有自定义图标时由调用方按 [key] 画同义的 `MsIcons.*` 矢量。
     */
    data class NavItem(
        val key: String,
        @StringRes val titleRes: Int,
        @IdRes val menuId: Int,
    )

    fun toJson(): String = GSON.toJson(this)

    fun copySelf(): NavigationBarConfig = copy(icons = icons.toMap())

    /**
     * 该形态是否铺**页面背景**实底。
     *
     * 取代原先可配置的 `opacity`：标准布局（含「固定磨砂」＝经典固定 + 磨砂）与所有实色
     * 形态都保留页面底色，悬浮的磨砂 / 玻璃款没有底色、观感只由材质提供。
     * 与形态预设一一对应，用户无法单独改这个数值。
     */
    val hasBackground: Boolean
        get() = layoutMode == LAYOUT_STANDARD || effectMode == EFFECT_SOLID

    /** 背景不透明度（0-100），由 [hasBackground] 推导，供渲染侧当作原来的 opacity 用 */
    val backgroundOpacity: Int get() = if (hasBackground) 100 else 0

    /** 获取布局模式的本地化显示文本 */
    fun getLayoutModeText(context: Context = appCtx): String = when (layoutMode) {
        LAYOUT_STANDARD -> context.getString(R.string.nav_bar_layout_standard)
        LAYOUT_SIDEBAR -> context.getString(R.string.nav_bar_layout_sidebar)
        LAYOUT_HIDE -> context.getString(R.string.nav_bar_layout_hide)
        else -> context.getString(R.string.nav_bar_layout_floating)
    }

    /** 获取效果模式的本地化显示文本 */
    fun getEffectModeText(context: Context = appCtx): String = when (effectMode) {
        EFFECT_SOLID -> context.getString(R.string.nav_bar_effect_solid)
        EFFECT_FROSTED -> context.getString(R.string.nav_bar_effect_frosted)
        EFFECT_GLASS_TEXTURE -> context.getString(R.string.nav_bar_effect_glass_texture)
        else -> context.getString(R.string.nav_bar_effect_glass)
    }

    companion object {
        /** 布局模式：浮动底栏 */
        const val LAYOUT_FLOATING = "floating"

        /** 布局模式：标准底栏 */
        const val LAYOUT_STANDARD = "standard"

        /**
         * 布局模式：侧边栏。
         *
         * 保留常量只为兼容旧配置与旧底栏页（渲染侧从来没有实现过这个分支），
         * 新的「底栏外观」页不提供它。
         */
        const val LAYOUT_SIDEBAR = "sidebar"

        /**
         * 布局模式：关闭底栏（不显示底栏，内容底部内边距归零）。
         *
         * 页面切换交给主界面的左右滑动，所以关掉底栏不会把用户困在书架页。
         */
        const val LAYOUT_HIDE = "hide"

        /** 效果模式：纯色 */
        const val EFFECT_SOLID = "solid"

        /** 效果模式：通透玻璃（最轻的实时模糊，底色近乎透明） */
        const val EFFECT_GLASS = "glass"

        /** 效果模式：玻璃质感（模糊与色调比通透玻璃略重） */
        const val EFFECT_GLASS_TEXTURE = "glassTexture"

        /** 效果模式：磨砂 */
        const val EFFECT_FROSTED = "frosted"

        /** 图标状态：常规 */
        const val STATE_NORMAL = "normal"

        /** 图标状态：选中 */
        const val STATE_SELECTED = "selected"

        private const val PREF_KEY_ACTIVE_DAY = "activeDayNavBarId"
        private const val PREF_KEY_ACTIVE_NIGHT = "activeNightNavBarId"
        private const val PREF_KEY_CUSTOM_CONFIGS = "customNavBarConfigs"

        /** 图标缓存容量上限：按解码后的位图字节数计，避免用户直接选相册大图把缓存撑爆 */
        private const val ICON_CACHE_MAX_BYTES = 12 * 1024 * 1024

        /**
         * 图标解码结果缓存（SVG 位图与位图图标都进这里）。
         *
         * 存的是 [Drawable.createFromPath] **原样返回的 Drawable 实例**，而不是"等价重建"的产物：
         * 底栏图标在首次进入主界面时会被连续应用两次（`upBottomMenu` 一次、`initView` 再确认一次），
         * 每次都要重新解码 10 张图（设备实测单次约 0.5s 主线程阻塞）。
         * 换成 `BitmapFactory` + `BitmapDrawable` 的等价重建会改变渲染（实测底栏区 884 个像素不同），
         * 原样复用则逐像素一致。按字节数计容量：图标过大（用户直接选相册大图）时不入缓存，
         * 行为与改动前一致，也不会把缓存撑爆。
         */
        private val iconDrawableCache = object : LruCache<String, Drawable>(ICON_CACHE_MAX_BYTES) {
            override fun sizeOf(key: String, value: Drawable): Int = when (value) {
                is BitmapDrawable -> value.bitmap?.byteCount ?: 0
                else -> 1024
            }
        }

        /** 图标位图缓存（按字节计容量），与 [iconDrawableCache] 共用同一份解码结果 */
        private val iconBitmapCache = object : LruCache<String, Bitmap>(ICON_CACHE_MAX_BYTES) {
            override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
        }

        /**
         * 位图包成 Drawable 并缓存。
         *
         * 包一层本身很便宜，但启动期底栏图标会被应用两次以上，复用同一实例可以少一次分配；
         * 统一用 appCtx 的资源构造，避免静态缓存间接持有 Activity。
         */
        private fun drawableOf(cacheKey: String, bitmap: Bitmap): Drawable = synchronized(iconDrawableCache) {
            iconDrawableCache[cacheKey]
        } ?: bitmap.toDrawable(appCtx.resources).also {
            synchronized(iconDrawableCache) { iconDrawableCache.put(cacheKey, it) }
        }

        /** 清空图标缓存（配置变更时调用） */
        fun clearIconCache() {
            iconDrawableCache.evictAll()
            iconBitmapCache.evictAll()
        }

        /**
         * 预解码当前激活配置的自定义图标（供 App 启动时后台调用）。
         *
         * 底栏图标首次应用时必须同步解码（实测 10 张合计约 0.6s 主线程阻塞），
         * 启动时先在后台解好，主线程应用底栏时直接命中缓存。
         * 多张图并行解码：源图往往是用户相册里的大图，单张 PNG 解压就要上百毫秒，
         * 串行解完窗口太长容易赶不上。未配置自定义图标时直接返回。
         */
        suspend fun preloadActiveIcons(context: Context) {
            val config = runCatching { activeConfig(context) }.getOrNull()
                ?: return
            if (config.icons.isEmpty()) return
            coroutineScope {
                config.icons.values.forEach { path ->
                    launch(Dispatchers.IO) { runCatching { loadIconDrawable(context, path) } }
                }
            }
        }

        /** 生成图标缓存 key：基于文件路径、最后修改时间和大小 */
        private fun iconCacheKey(path: String): String {
            val file = java.io.File(path)
            return "${file.absolutePath}|${file.lastModified()}|${file.length()}"
        }

        /** 底栏导航项列表：首页、书架、发现、RSS、我的 */
        val items = listOf(
            NavItem("homepage", R.string.homepage, R.id.menu_homepage),
            NavItem("bookshelf", R.string.bookshelf, R.id.menu_bookshelf),
            NavItem("discovery", R.string.discovery, R.id.menu_discovery),
            NavItem("rss", R.string.rss, R.id.menu_rss),
            NavItem("my", R.string.my, R.id.menu_my_config),
        )

        fun fromJson(json: String): NavigationBarConfig = GSON.fromJsonObject<NavigationBarConfig>(json).getOrThrow()

        /** 新装应用的默认外观：**经典固定**（标准布局 + 实色） */
        fun defaultConfig(): NavigationBarConfig = NavigationBarConfig(
            layoutMode = LAYOUT_STANDARD,
            effectMode = EFFECT_SOLID,
            updatedAt = 0L,
        )

        /**
         * 解析结果缓存。
         *
         * 主界面每次 onResume、底栏签名比对（[currentSignature]）都会走到 [activeConfig]
         * → 这里。缓存键直接用原始 JSON 字符串（比字符串比解析便宜得多），任何写入
         * （[saveConfig]）都会让键失效。
         */
        @Volatile
        private var cachedConfig: Pair<String, NavigationBarConfig>? = null

        /**
         * 读取当前底栏外观。
         *
         * 只有一份、不分日夜；旧数据（多配置包 / 日夜两份）一律丢弃，解析不出来就用
         * [defaultConfig]。返回副本，调用方可直接改实例。
         */
        fun loadConfig(context: Context): NavigationBarConfig {
            val stored = context.getPrefString(PREF_KEY_CUSTOM_CONFIGS).orEmpty()
            cachedConfig?.takeIf { it.first == stored }?.let { return it.second.copySelf() }
            val config = runCatching {
                stored.takeIf { it.isNotBlank() && it.trimStart().startsWith("{") }
                    ?.let { fromJson(it) }
            }.getOrNull() ?: defaultConfig()
            cachedConfig = stored to config.copySelf()
            return config
        }

        /** 保存底栏外观 */
        fun saveConfig(context: Context, config: NavigationBarConfig) {
            val json = GSON.toJson(config)
            context.defaultSharedPreferences.edit(commit = true) {
                putString(PREF_KEY_CUSTOM_CONFIGS, json)
            }
            // 写盘后键本就变了，这里再显式清一次，兜住失败/时序异常
            cachedConfig = null
        }

        /**
         * 修正自定义图标的保存路径（备份恢复后调用）。
         *
         * 图标在配置里存的是绝对路径，跨包名恢复后它仍指向原包名的
         * `Android/data/<旧包名>/files/navigationBarIcons/...`，当前进程读不了（EACCES）。
         * 这里按「当前应用图标目录下有没有同名文件」重新定位：能找到就改成当前路径，
         * 找不到就丢掉这条图标（底栏回退内置图标），避免留下一条永远读不了的坏路径。
         *
         * @return 是否有路径被改写
         */
        fun repairIconPaths(context: Context): Boolean {
            val config = loadConfig(context)
            if (config.icons.isEmpty()) return false
            val root = context.externalFiles.getFile("navigationBarIcons")
            val globalDir = root.getFile("global")
            val repaired = config.icons.mapNotNull { (key, path) ->
                val name = File(path).name
                val global = File(globalDir, name)
                when {
                    global.canRead() -> key to global.absolutePath
                    File(path).canRead() -> key to path
                    // 图标也可能随主题存放在 navigationBarIcons/<themeId>/ 下，按文件名再找一份可读的
                    else -> root.walkTopDown()
                        .firstOrNull { it.isFile && it.name == name && it.canRead() }
                        ?.let { key to it.absolutePath }
                }
            }.toMap()
            if (repaired == config.icons) return false
            config.icons = repaired
            saveConfig(context, config)
            clearIconCache()
            return true
        }

        private fun parseConfigArray(stored: String): List<NavigationBarConfig> {
            val array = runCatching {
                GSON.fromJson(stored, JsonArray::class.java)
            }.getOrNull() ?: return emptyList()
            return array.mapNotNull { element ->
                runCatching {
                    GSON.fromJson(element, NavigationBarConfig::class.java)
                }.getOrNull()
            }
        }

        /**
         * 解析旧版 JSON 对象格式（多个独立的 JSON 对象拼接成的字符串）。
         * 通过手动字符扫描提取每个 `{}` 块，兼容历史数据。
         */
        private fun parseLegacyConfigObjects(stored: String): List<String> {
            val result = mutableListOf<String>()
            var depth = 0
            var start = -1
            var inString = false
            var escaped = false
            stored.forEachIndexed { index, char ->
                if (escaped) {
                    escaped = false
                    return@forEachIndexed
                }
                when {
                    char == '\\' && inString -> escaped = true
                    char == '"' -> inString = !inString
                    !inString && char == '{' -> {
                        if (depth == 0) start = index
                        depth++
                    }
                    !inString && char == '}' -> {
                        depth--
                        if (depth == 0 && start >= 0) {
                            result.add(stored.substring(start, index + 1))
                            start = -1
                        }
                    }
                }
            }
            return result
        }

        /** 获取当前底栏外观（只有一份，不分日夜） */
        fun activeConfig(context: Context): NavigationBarConfig = loadConfig(context)

        /**
         * 生成当前外观的签名摘要，用于缓存失效判断。
         *
         * 带上 `AppConfig.isNightTheme`：形态在浅色 / 深色下共用一份，但两套主题的
         * **令牌不同**（页面背景、强调色），切模式必须让底栏按新令牌重建，否则会停在旧配色。
         */
        fun currentSignature(context: Context): String {
            val config = activeConfig(context)
            val iconSignature = config.icons.entries
                .sortedBy { it.key }
                .joinToString("|") { "${it.key}:${it.value}" }
            return listOf(
                AppConfig.isNightTheme,
                config.layoutMode,
                config.effectMode,
                config.hasBackground,
                config.showLabels,
                config.updatedAt,
                iconSignature,
            ).joinToString("|")
        }

        /** 应用指定外观：存盘 + 应用主题 + 发送事件总线通知 */
        fun applyConfig(context: Context, config: NavigationBarConfig, recreate: Boolean = false) {
            saveConfig(context, config)
            ThemeConfig.applyTheme(context)
            postEvent(EventBus.NAVIGATION_BAR_CHANGED, AppConfig.isNightTheme)
            if (recreate) postEvent(EventBus.RECREATE, "")
        }

        /** 根据形态是否有底色，把主题页面背景色套上对应透明度得到底栏背景色 */
        fun resolveBottomColor(baseColor: Int, config: NavigationBarConfig): Int {
            // backgroundOpacity 由 [NavigationBarConfig.hasBackground] 推导：
            // 标准布局/实色形态=100（铺主题页面背景），悬浮玻璃/磨砂=0（完全透出下方内容）。
            val alpha = config.backgroundOpacity.coerceIn(0, 100) / 100f
            return ColorUtils.withAlpha(baseColor, alpha)
        }

        /**
         * 仅取自定义图标；没有则返回 null。
         *
         * 底栏（[io.legado.app.ui.main.MainBottomBar]）与设置页的图标预览都走这里：
         * 拿到 null 时由调用方按 [NavItem.key] 画同义的 `MsIcons.*` 矢量图标，不再经 Drawable
         * 通道。若这里回退内置图标，`MsIcons.*` 分支永远走不到（调用方只会看到非 null 的位图），
         * 预览与底栏也就失去了同一口径。
         *
         * 自定义图标仍保留墨水屏灰阶（[withEInkGrayscale]）。
         */
        fun customIconDrawable(context: Context, config: NavigationBarConfig, item: NavItem, selected: Boolean): Drawable? {
            val state = if (selected) STATE_SELECTED else STATE_NORMAL
            val icon = loadIconDrawable(context, config.icons[iconKey(item.key, state)])
                ?: loadIconDrawable(context, config.icons[iconKey(item.key, STATE_NORMAL)])
                ?: return null
            return icon.withEInkGrayscale()
        }

        /**
         * 墨水屏渲染：让自定义图标也走灰阶。
         *
         * 包一层共享同一张底图的 [BitmapDrawable]，而不是直接改传入实例的 `colorFilter`——
         * 自定义图标来自 [iconDrawableCache]，改它会污染缓存（关掉开关后图标仍是灰的）。
         * 包一层不重新解码，代价只有一次对象分配；非位图（内置图标由主题色染色，本身已无彩）
         * 原样返回。
         */
        private fun Drawable.withEInkGrayscale(): Drawable {
            val filter = EInkRender.androidFilterOrNull() ?: return this
            val bitmap = (this as? BitmapDrawable)?.bitmap ?: return this
            return BitmapDrawable(appCtx.resources, bitmap).apply { colorFilter = filter }
        }

        /** 生成图标存储 key："{itemKey}_{state}" */
        fun iconKey(itemKey: String, state: String): String = "${itemKey}_$state"

        /**
         * 读取自定义图标，结果进 [iconDrawableCache]（键含文件修改时间与大小，换图即失效）。
         *
         * SVG 用 [SvgUtils] 解析（[Drawable.createFromPath] 不支持 SVG）；
         * 位图图标用 [Drawable.createFromPath] 原样解码后缓存。
         *
         * 图标路径是配置文件里的绝对路径，备份恢复（尤其跨包名/跨设备）后可能指向
         * 其它应用的外部目录或已删掉的文件，读取会抛 EACCES/ENOENT。这里整体兜住：
         * 读不到就当没有自定义图标，由调用方回退到内置图标——不能让异常冒到
         * Activity resume（曾经因为一张 svg 直接崩主界面）。
         */
        private fun loadIconDrawable(context: Context, path: String?): Drawable? {
            if (path.isNullOrBlank()) return null
            return runCatching { decodeIconDrawable(context, path) }.getOrNull()
        }

        private fun decodeIconDrawable(context: Context, path: String): Drawable? {
            val cacheKey = iconCacheKey(path)
            synchronized(iconDrawableCache) {
                iconDrawableCache[cacheKey]?.let { return it }
            }
            val file = java.io.File(path)
            if (file.extension.equals("svg", ignoreCase = true)) {
                val targetSize = (context.resources.displayMetrics.density * 48).toInt()
                return SvgUtils.createBitmapFromFile(path, targetSize, targetSize)
                    ?.let { drawableOf(cacheKey, it) }
            }
            val bitmap = synchronized(iconBitmapCache) {
                iconBitmapCache[cacheKey]?.takeIf { !it.isRecycled }
                    ?: decodeIconBitmap(path, iconDecodeTarget(context)).also {
                        if (it != null) iconBitmapCache.put(cacheKey, it)
                    }
            }
            return bitmap?.let { drawableOf(cacheKey, it) }
        }

        /**
         * 图标解码目标尺寸（px）：底栏图标按 22-23dp 绘制，取 96dp 留 4 倍余量。
         *
         * 用户常直接从相册选图，动辄一两千像素、十几 MB。底栏只显示几十像素，
         * 整张解码既慢（实测单张 80-140ms，10 张近 1 秒、首屏还会做两遍）
         * 又会因为单张超出缓存上限而根本留不住；先按目标尺寸降采样再交给 ImageView，
         * 时间与内存都成倍下降。
         */
        private fun iconDecodeTarget(context: Context): Int = (context.resources.displayMetrics.density * 96).toInt().coerceAtLeast(1)

        /** 按目标尺寸降采样解码图标位图 */
        private fun decodeIconBitmap(path: String, targetSize: Int): Bitmap? = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            var sampleSize = 1
            while (bounds.outWidth / (sampleSize * 2) >= targetSize &&
                bounds.outHeight / (sampleSize * 2) >= targetSize
            ) {
                sampleSize *= 2
            }
            BitmapFactory.decodeFile(
                path,
                BitmapFactory.Options().apply { inSampleSize = sampleSize },
            )
        }.getOrNull()
    }
}
