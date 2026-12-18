package io.legado.app.help.config

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.LayerDrawable
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.util.LruCache
import androidx.annotation.Keep
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.graphics.ColorUtils as AndroidXColorUtils
import io.legado.app.constant.EventBus
import io.legado.app.constant.PreferKey
import io.legado.app.constant.Theme
import io.legado.app.lib.theme.EInkRender
import io.legado.app.lib.theme.ThemeStateStore
import io.legado.app.lib.theme.ThemeTransition
import io.legado.app.model.BookCover
import io.legado.app.ui.theme.M3ThemeRoles
import io.legado.app.ui.theme.appThemeColors
import io.legado.app.utils.BitmapUtils
import io.legado.app.utils.FileUtils
import io.legado.app.utils.externalFiles
import io.legado.app.utils.getPrefString
import io.legado.app.utils.postEvent
import io.legado.app.utils.stackBlur
import kotlin.math.roundToInt
import splitties.init.appCtx
import java.io.File
import androidx.core.graphics.drawable.toDrawable
import io.legado.app.utils.MD5Utils
import io.legado.app.utils.toastOnUi

@Keep
object ThemeConfig {
    private val recreateHandler = Handler(Looper.getMainLooper())

    /** 连续编辑（颜色选择器、滑条等）的重建合并窗口：把一串修改合并成一次重建 */
    private const val recreateEditDelay = 500L

    /** [AppConfig.themeMode] 的「跟随系统」取值，见 `R.array.theme_mode_v` 与 `theme_mode` */
    private const val THEME_MODE_SYSTEM = "0"

    /** 已排队广播的延迟，-1 表示当前没有排队，见 [notifyRecreate] */
    private var recreatePendingDelay = -1L

    private val recreateRunnable = Runnable {
        recreatePendingDelay = -1L
        postEvent(EventBus.RECREATE, "")
    }

    /**
     * 请求重建界面（广播 [EventBus.RECREATE]）。
     *
     * @param immediate 一次性动作（日夜切换、跟随系统时系统翻转）传 true：下一次主线程消息即广播，
     *                  不让用户在切换后干等；连续编辑保持默认 false：尾沿防抖 [recreateEditDelay]，
     *                  把一串修改合并成一次重建，避免每拖一下颜色/滑条都重建整个页面。
     *
     * 历史（勿随手改回固定长窗口）：2026-09-10 的「重建风暴」修复曾让所有请求统一走 1500ms 尾沿防抖，
     * 结果是**整次日夜切换被推迟 1.5s 才起步**（用户侧就是"切个主题要等好几秒"），
     * 且在分批送达配置变化的 ROM 上窗口还会被持续顺延。风暴真正的根因是
     * `App.onConfigurationChanged` 又走一次 `applyDayNight` 的反馈环，它已在同一轮修复里断开；
     * 剩下的那对重复请求（App 主动切换 + 随后送来的配置变化回声）改由 [consumeNightModeEcho]
     * 在源头过滤，因此切换路径不再需要靠时间窗来防止重复广播。
     */
    fun notifyRecreate(immediate: Boolean = false) {
        val delay = if (immediate) 0L else recreateEditDelay
        // 已排队的广播只会被更早的时刻提前，不会被后来的请求推迟（合并编辑的同时不拖慢切换）
        if (recreatePendingDelay in 0 until delay) return
        recreateHandler.removeCallbacks(recreateRunnable)
        recreatePendingDelay = delay
        recreateHandler.postDelayed(recreateRunnable, delay)
    }

    /** 本 App 主动发起的日夜切换目标值（仅在实际会引发配置变化时非空），见 [consumeNightModeEcho] */
    private var requestedNightMode: Boolean? = null

    /**
     * 记下「本次日夜切换由 App 主动发起」，供随后的配置变化回调识别自身回声。
     *
     * 只在目标日夜状态与当前配置不同（即确实会收到配置变化回调）时才记录：否则会留下一个陈旧标记，
     * 把后来真正的系统翻转（跟随系统）误判成回声，漏掉那次重建。
     * 必须在 [initNightMode] 改动配置之前调用。
     */
    private fun markNightModeRequested(context: Context) {
        val configNight =
            (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        requestedNightMode = AppConfig.isNightTheme.takeIf { it != configNight }
    }

    /**
     * 消费一次「本 App 主动切换」标记，返回这条配置变化是否为我们自己切换产生的回声。
     *
     * 回声对应的重建请求已在 [applyDayNight] 里发过，再发一次就是重复重建窗口（「重建风暴」的构成之一）。
     * 标记只消费一次，且无论结果如何都会清空：跟随系统时由系统翻转触发的回调、或标记已用掉时
     * 一律返回 false，调用方仍会正常请求重建——最坏情况只是多一次重建，绝不会漏掉重建。
     */
    fun consumeNightModeEcho(night: Boolean): Boolean {
        val requested = requestedNightMode
        requestedNightMode = null
        return requested == night
    }

    /**
     * 当前基础主题（日/夜）。
     *
     * 墨水屏渲染不再是独立主题：它只覆盖色板与交互（见 [AppConfig.isEInkMode]），
     * 日/夜的 XML 主题与 `values-night` 资源限定符仍由这里决定，
     * 因此墨水屏渲染在夜间同样走暗色资源，而不是永远当作白天。
     */
    fun getTheme() = if (AppConfig.isNightTheme) Theme.Dark else Theme.Light

    fun isDarkTheme(): Boolean = getTheme() == Theme.Dark

    fun applyDayNight(context: Context) {
        // 过渡起点（上一轮显示的颜色/背景图）只能在主题改动前快照，且必须早于任何表面按新主题落地
        ThemeTransition.notifyThemeChanged()
        applyTheme(context)
        // 必须在 initNightMode 之前判断：之后配置就已变成新值，无从区分"会否真的收到配置变化回调"
        markNightModeRequested(context)
        initNightMode()
        BookCover.upDefaultCover()
        // 日夜切换是一次性动作：立即请求重建，别让用户在切换后干等（旧版 1500ms 尾沿防抖的代价）
        notifyRecreate(immediate = true)
    }

    fun applyDayNightInit(context: Context) {
        applyTheme(context)
        // 启动时按用户设置设定模式，随后送来的配置变化回调同样是自家回声：
        // 若不标记，启动瞬间就会请求一次重建（还会被 LiveEventBus 粘住，让刚订阅的主界面白重建一次）
        markNightModeRequested(context)
        initNightMode()
    }

    /**
     * 把夜间模式设置同步给 AppCompat。
     *
     * 「跟随系统」必须真的交给 AppCompat 跟随（[AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM]），
     * 不能按"此刻系统的昼夜"固化成 YES/NO：调色板走 [AppConfig.isNightTheme] 的实时系统值，
     * 而 XML/主题资源（`values-night` 限定符、`android.R.attr.textColorPrimary` 等）走 AppCompat 的
     * 默认夜间模式。一旦固化，系统昼夜翻转后就会出现"背景/调色板跟随了、字体颜色没跟随"
     * （浅底浅字、黑底黑字），且重建窗口也救不回来——新窗口仍按固化模式取资源。
     */
    private fun initNightMode() {
        val targetMode = when {
            AppConfig.themeMode == THEME_MODE_SYSTEM ->
                AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM

            AppConfig.isNightTheme -> AppCompatDelegate.MODE_NIGHT_YES
            else -> AppCompatDelegate.MODE_NIGHT_NO
        }
        AppCompatDelegate.setDefaultNightMode(targetMode)
    }

    /**
     * 获取链接获取图片文件名
     */
    fun getUrlToFile(url: String): String {
        val suffix = when {
            url.contains(".9.png", ignoreCase = true) -> ".9.png"
            url.contains(".png", ignoreCase = true) -> ".png"
            url.contains(".gif", ignoreCase = true) -> ".gif"
            url.contains("webp", ignoreCase = true) -> ".webp"
            else -> ".jpg"
        }
        return MD5Utils.md5Encode16(url) + suffix
    }

    /**
     * 当前日/夜主题的壁纸模糊档位，落成 `Bitmap.stackBlur` 的像素半径。
     *
     * 真源是 M3 角色集里的 `backgroundImageBlur`，经非 Composable 的
     * [ApplicationThemeManager.appM3Roles] 直接取出（壁纸参数本就存在角色集里，
     * 不再绕道 View 兼容槽位）；旧的 `PreferKey.bgImageBlurring` / `bgImageNBlurring`
     * 偏好链路已删除，虚化只在「编辑配色 → 壁纸·模糊」一处配置，不再有第二个写入口。
     *
     * 编辑器滑杆是 0..[M3ThemeRoles.BLUR_MAX] 的整数档位。这里按档位 1:1 直传 stackBlur，
     * **不乘屏幕密度**：旧偏好存的也是同一量级的像素半径，乘密度会把 50 档放大成
     * 150px 半径，既过模糊又拖慢 CPU 模糊。未设置 / 0 表示不虚化。
     */
    private fun backgroundImageBlurRadius(isNight: Boolean): Int =
        ApplicationThemeManager.appM3Roles(isNight)
            .backgroundImageBlur
            ?.coerceIn(0, M3ThemeRoles.BLUR_MAX)
            ?: 0

    /**
     * 当前日/夜主题的壁纸不透明度，真源是 [M3ThemeRoles.backgroundImageOpacity]。
     *
     * 与 [backgroundImageBlurRadius] 同一条口径：经非 Composable 的
     * [ApplicationThemeManager.appM3Roles] 直接取值，没有应用级偏好需要搬运，
     * 配置入口只有「编辑配色 → 壁纸·透明度」。值域 0..1，未设置按不透明处理。
     */
    private fun backgroundImageOpacity(isNight: Boolean): Float =
        ApplicationThemeManager.appM3Roles(isNight)
            .backgroundImageOpacity
            ?.coerceIn(0f, 1f)
            ?: 1f

    /**
     * 把壁纸按不透明度叠到主题**页面底色**上，得到一个仍然完全不透明的成品 Drawable。
     *
     * 不能只给壁纸 `setAlpha` 了事：它最终是 `window.decorView.background`，而
     * `BaseActivity` 要求 decorView 背景不透明（置空/半透明会让硬件渲染在局部重绘时
     * 残留上一帧像素）。只设 alpha 透出的是 `windowBackground` 的静态色，不是当前主题的
     * 页面底色，浅色主题切深色主题时会串色。这里垫一层 [ColorDrawable] 与壁纸一起合成，
     * 玻璃采样副本、日夜过渡层拿到的都是最终成品，不需要各自再处理透明度。
     */
    private fun Drawable.withWallpaperOpacity(opacity: Float, backgroundColor: Int): Drawable {
        if (opacity >= 1f) return this
        alpha = (opacity * 255).roundToInt().coerceIn(0, 255)
        return LayerDrawable(arrayOf(ColorDrawable(backgroundColor), this))
    }

    fun getBgImage(context: Context, metrics: DisplayMetrics): Drawable? {
        val themeMode = getTheme()
        val preferenceKey = when (themeMode) {
            Theme.Light -> PreferKey.bgImage
            Theme.Dark -> PreferKey.bgImageN
            else -> return null
        }
        var path = context.getPrefString(preferenceKey)
        if (path.isNullOrBlank()) return null
        if (path.startsWith("http")) {
            val name = getUrlToFile(path)
            val fileRoot = context.externalFiles
            val filePath = FileUtils.getPath(fileRoot, preferenceKey, name)
            if (!FileUtils.exist(filePath)) {
                appCtx.toastOnUi("未缓存在线背景图\n请重新应用主题")
                return null
            }
            path = filePath
        } else if (!path.contains(File.separator)) {
            // 只有文件名，拼接完整路径
            val filePath = FileUtils.getPath(context.externalFiles, preferenceKey, path)
            if (FileUtils.exist(filePath)) {
                path = filePath
            } else {
                return null
            }
        }
        val isNight = themeMode == Theme.Dark
        val opacity = backgroundImageOpacity(isNight)
        val backgroundColor = appThemeColors(isNight).background
        if (path.endsWith(".9.png")) {
            return BitmapUtils.decodeNinePatchDrawable(path)
                ?.withEInkFilter()
                ?.withWallpaperOpacity(opacity, backgroundColor)
        }
        val bgImgBlu = backgroundImageBlurRadius(isNight)
        val bgImgFit = when (themeMode) {
            Theme.Light -> context.getPrefString(PreferKey.bgImageFit)
            Theme.Dark -> context.getPrefString(PreferKey.bgImageFitN)
            else -> null
        }
        // 当 Activity 在后台重建时 windowSize 可能为 0，使用屏幕真实尺寸作为兜底
        val safeWidth = if (metrics.widthPixels > 0) metrics.widthPixels else context.resources.displayMetrics.widthPixels
        val safeHeight = if (metrics.heightPixels > 0) metrics.heightPixels else context.resources.displayMetrics.heightPixels
        val bgImage = BitmapUtils
            .decodeBitmap(path, safeWidth, safeHeight)
        // 按主题声明的铺法缩到屏幕大小：fill 拉伸铺满（默认）/ cover 裁剪铺满 / contain 完整显示
        val filled = bgImage?.fitBackground(safeWidth, safeHeight, bgImgFit)
        val drawable = if (bgImgBlu == 0) {
            filled?.toDrawable(context.resources)
        } else {
            filled?.stackBlur(bgImgBlu)?.toDrawable(context.resources)
        }
        return drawable
            ?.withEInkFilter()
            ?.withWallpaperOpacity(opacity, backgroundColor)
    }

    /**
     * 背景图「适应」显示：等比缩放到能完整放进屏幕（**不裁切**），居中，四周留白透出
     * 底层主题底色——与 ImageView **fitCenter** 一致（整图完整可见，不裁切、
     * 不拉伸、不平铺）。2784×6024 这类图直接设 View 背景会按原尺寸/居中只露出中间一小块，
     * 这里缩到完整显示后铺在屏幕大小的画布上，星星恢复成小而密。
     */
    private fun Bitmap.fitInside(targetW: Int, targetH: Int): Bitmap {
        if (targetW <= 0 || targetH <= 0 || width <= 0 || height <= 0) return this
        val scale = minOf(targetW.toFloat() / width, targetH.toFloat() / height)
        val fw = (width * scale).toInt().coerceAtLeast(1)
        val fh = (height * scale).toInt().coerceAtLeast(1)
        val scaled = if (fw == width && fh == height) this else Bitmap.createScaledBitmap(this, fw, fh, true)
        if (fw == targetW && fh == targetH) return scaled
        val result = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        Canvas(result).drawBitmap(scaled, (targetW - fw) / 2f, (targetH - fh) / 2f, null)
        return result
    }

    /**
     * 按背景图铺法把位图缩放到屏幕大小。
     *
     * - `cover`：等比放大到铺满、裁掉溢出（centerCrop）
     * - `contain`：等比缩到完整放进屏幕、居中留白（fitCenter，见 [fitInside]）；
     *   编辑器的下拉没有这一档，留着是因为老主题包里可能带这个值
     * - `9-slice`：九宫格，四角不缩放、边与中心拉伸（见 [fitNineSlice]）
     * - `fill`：拉伸到铺满全屏（fitXY）
     * - 未声明 / 认不出的取值：按 `cover` 处理（见 [ThemeImageFit.resolve]）——
     *   与导出侧、内置主题写死的默认值保持一致
     */
    private fun Bitmap.fitBackground(targetW: Int, targetH: Int, fit: String?): Bitmap {
        // contain 只存在于老主题包，编辑器的下拉里没有这一档
        if (fit?.trim()?.lowercase() == "contain") return fitInside(targetW, targetH)
        return when (ThemeImageFit.resolve(fit)) {
            ThemeImageFit.FILL -> fitFill(targetW, targetH)
            ThemeImageFit.NINE_SLICE -> fitNineSlice(targetW, targetH)
            // cover（含未声明）：等比放大到铺满屏幕、居中裁掉溢出。
            // 位图侧要自己算，没有 Compose 的 ContentScale.Crop 可用
            else -> fitCover(targetW, targetH)
        }
    }

    /**
     * 九宫格拉伸：把原图按 [ThemeImageFit.NINE_SLICE_INSET] 切成 3×3，
     * 四角保持原尺寸比例、四边与中心拉伸，铺满目标尺寸。
     *
     * 主题包没有 `.9.png` 那种切边块（导入时已被解成裸位图），所以四边取同一个固定比例，
     * 与高亮器的九宫格（那里是让用户逐条填 `npLeft/npTop/npRight/npBottom`）口径一致，
     * 只是切边来源不同。
     */
    private fun Bitmap.fitNineSlice(targetW: Int, targetH: Int): Bitmap {
        if (targetW <= 0 || targetH <= 0 || width <= 0 || height <= 0) return this
        val inset = ThemeImageFit.NINE_SLICE_INSET
        val srcL = (width * inset).roundToInt().coerceIn(0, width)
        val srcR = (width * (1f - inset)).roundToInt().coerceIn(srcL, width)
        val srcT = (height * inset).roundToInt().coerceIn(0, height)
        val srcB = (height * (1f - inset)).roundToInt().coerceIn(srcT, height)
        val dstL = (targetW * inset).roundToInt().coerceIn(0, targetW)
        val dstR = (targetW * (1f - inset)).roundToInt().coerceIn(dstL, targetW)
        val dstT = (targetH * inset).roundToInt().coerceIn(0, targetH)
        val dstB = (targetH * (1f - inset)).roundToInt().coerceIn(dstT, targetH)
        val srcX = intArrayOf(0, srcL, srcR, width)
        val srcY = intArrayOf(0, srcT, srcB, height)
        val dstX = intArrayOf(0, dstL, dstR, targetW)
        val dstY = intArrayOf(0, dstT, dstB, targetH)
        val out = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        for (row in 0..2) {
            for (col in 0..2) {
                val src = Rect(srcX[col], srcY[row], srcX[col + 1], srcY[row + 1])
                val dst = Rect(dstX[col], dstY[row], dstX[col + 1], dstY[row + 1])
                if (src.width() <= 0 || src.height() <= 0) continue
                if (dst.width() <= 0 || dst.height() <= 0) continue
                canvas.drawBitmap(this, src, dst, paint)
            }
        }
        return out
    }

    /** 拉伸铺满：直接缩到屏幕大小（不保比例，fitXY） */
    private fun Bitmap.fitFill(targetW: Int, targetH: Int): Bitmap {
        if (targetW <= 0 || targetH <= 0 || width <= 0 || height <= 0) return this
        return if (width == targetW && height == targetH) {
            this
        } else {
            Bitmap.createScaledBitmap(this, targetW, targetH, true)
        }
    }

    /** 裁剪铺满：等比放大到覆盖屏幕，保留中心区域（centerCrop） */
    private fun Bitmap.fitCover(targetW: Int, targetH: Int): Bitmap {
        if (targetW <= 0 || targetH <= 0 || width <= 0 || height <= 0) return this
        val scale = maxOf(targetW.toFloat() / width, targetH.toFloat() / height)
        val sw = (width * scale).toInt().coerceAtLeast(1)
        val sh = (height * scale).toInt().coerceAtLeast(1)
        val scaled = if (sw == width && sh == height) this else Bitmap.createScaledBitmap(this, sw, sh, true)
        val x = ((sw - targetW) / 2).coerceAtLeast(0)
        val y = ((sh - targetH) / 2).coerceAtLeast(0)
        return Bitmap.createBitmap(scaled, x, y, targetW, targetH)
    }

    /**
     * 墨水屏渲染下的背景图滤镜（不开启时返回原 Drawable，并清掉可能残留的旧滤镜）。
     *
     * 滤镜挂在 Drawable 实例上而不是把位图重画一遍：`BitmapDrawable.setColorFilter` 存的是
     * state 里的 Paint，`constantState?.newDrawable()?.mutate()` 会连着 Paint 一起复制，
     * 所以 [getCachedBgImage] 取出的副本、以及主界面 content_container 的玻璃采样副本都带着滤镜，
     * 每帧不需要再加一次离屏合成。签名里带了墨水屏开关（见 [getBackgroundSignature]），
     * 缓存不会在开关两态之间混用。
     */
    private fun Drawable.withEInkFilter(): Drawable = apply {
        colorFilter = EInkRender.androidFilterOrNull()
    }

    // ==================== 背景图进程级缓存（消除重建时的纯色闪烁） ====================

    /** 背景图签名 → 解码结果缓存。整屏 ARGB 位图约 10MB/张，最多保留 2 张（当前 + 上一张切换占位） */
    private val bgDrawableCache = object : LruCache<String, Drawable>(2) {}

    /** 最近一次成功解码的背景图（签名 + Drawable），未命中缓存时用作解码期间的占位 */
    @Volatile
    private var lastBgImage: Pair<String, Drawable>? = null

    /**
     * 计算当前主题背景的签名，取图逻辑与 [getBgImage] 保持一致。
     * 纳入主题模式（日/夜）、背景路径、文件最后修改时间与大小、模糊强度、壁纸不透明度、
     * 合成用的页面底色与**墨水屏渲染开关**，任一变化都会使签名不同而触发重新解码。
     * 底色必须在签名里：不透明度小于 1 时壁纸会与它一起合成进 Drawable，只换配色
     * 而不重解码会留着上一层主题的旧底色。
     * 未配置背景图、或配置的图片文件不存在时返回 null（此时应显示纯色底，
     * 不得使用占位图）。
     */
    fun getBackgroundSignature(context: Context): String? {
        val night = AppConfig.isNightTheme
        val prefKey = if (night) PreferKey.bgImageN else PreferKey.bgImage
        val path = resolveBgImagePath(context) ?: return null
        // 与 getBgImage 用同一组函数取值，签名才不会和实际解码结果错位
        val blurring = backgroundImageBlurRadius(night)
        val opacity = backgroundImageOpacity(night)
        val backgroundColor = appThemeColors(night).background
        val file = File(path)
        val fit = context.getPrefString(if (night) PreferKey.bgImageFitN else PreferKey.bgImageFit)
        return "bg:$prefKey:${file.absolutePath}:${file.lastModified()}:${file.length()}:$blurring:$opacity:$backgroundColor:$fit:${AppConfig.isEInkMode}"
    }

    /**
     * 解析当前日/夜主题下窗口背景图（主界面壁纸）的真实文件路径。
     * 与 [getBgImage] 同一套规则：在线背景需先落到缓存文件，仅文件名的需拼接完整路径，
     * 绝对路径须为真实存在的文件，否则视为无背景图。
     */
    fun resolveBgImagePath(context: Context): String? {
        val prefKey = if (AppConfig.isNightTheme) PreferKey.bgImageN else PreferKey.bgImage
        val rawPath = context.getPrefString(prefKey).orEmpty()
        if (rawPath.isBlank()) return null
        return when {
            rawPath.startsWith("http") ->
                FileUtils
                    .getPath(context.externalFiles, prefKey, getUrlToFile(rawPath))
                    .takeIf { FileUtils.exist(it) }
            !rawPath.contains(File.separator) ->
                FileUtils
                    .getPath(context.externalFiles, prefKey, rawPath)
                    .takeIf { FileUtils.exist(it) }
            else -> rawPath.takeIf { File(it).isFile }
        }
    }

    /** 背景图亮度采样尺寸：只需判断整体偏亮还是偏暗，24x24 足够而解码开销可忽略 */
    private const val bgLuminanceSampleSize = 24

    /**
     * 居中裁切采样时的高度比例下限。
     *
     * 顶部/底栏这类"宽条"容器上，窄高图按宽高比算出来的可见条带可能只剩一两行采样像素，
     * 平均值会随图片内容抖动；取个下限保证采样面足够大。
     */
    private const val cropBandMinFraction = 0.2f

    /**
     * 图片采样结果：平均亮度与平均色。
     *
     * 同一趟解码同时算出两者——"图是深是浅"与"图是什么颜色"是同一个采样，
     * 分成两次开流既浪费也容易让两处结论不一致。
     */
    private class ImageSample(val luminance: Float, val averageColor: Int)

    /** 采样失败（图片损坏/解不出来）的占位：亮度取负值，[getImageLuminance] 据此返回 null */
    private val failedImageSample = ImageSample(-1f, 0)

    /** 图片签名（路径 + 修改时间 + 大小 + 裁切比例）→ 采样结果。容量按日/夜与前后两张图留余量 */
    private val bgSampleCache = object : LruCache<String, ImageSample>(8) {}

    /**
     * 解码缩略图并采样平均亮度与平均色；结果按路径 + 修改时间 + 大小 + 裁切比例缓存，失败也缓存。
     *
     * 这类图会在顶栏重组热路径上被反复问到，不缓存就会每次重新开流解码。
     *
     * @param cropAspectRatio 非空且为正时，只统计**居中裁切**成该宽高比的那条横向区域
     *   （见 [getImageAverageColor] 的说明）；null 表示按整图统计。
     */
    private fun sampleImage(path: String, cropAspectRatio: Float?): ImageSample {
        val file = File(path)
        val key = "${file.absolutePath}|${file.lastModified()}|${file.length()}|${cropAspectRatio ?: 0f}"
        bgSampleCache.get(key)?.let { return it }
        val sample = kotlin.runCatching {
            val bitmap = BitmapUtils
                .decodeBitmap(path, bgLuminanceSampleSize, bgLuminanceSampleSize)
                ?: return@runCatching failedImageSample
            val width = bitmap.width
            val height = bitmap.height
            if (width <= 0 || height <= 0) return@runCatching failedImageSample
            val pixels = IntArray(width * height)
            bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
            bitmap.recycle()
            // center-crop 显示时纵向露出的比例：可见高度 = 图片宽 / 目标宽高比
            val bandFraction = cropAspectRatio
                ?.takeIf { it > 0f }
                ?.let { (width / it) / height }
                ?.coerceIn(cropBandMinFraction, 1f)
                ?: 1f
            val bandHeight = (height * bandFraction + 0.5f).toInt().coerceIn(1, height)
            val top = (height - bandHeight) / 2
            var luminanceSum = 0.0
            var red = 0L
            var green = 0L
            var blue = 0L
            var count = 0
            for (y in top until top + bandHeight) {
                val rowStart = y * width
                for (x in 0 until width) {
                    val pixel = pixels[rowStart + x]
                    luminanceSum += AndroidXColorUtils.calculateLuminance(pixel)
                    red += Color.red(pixel)
                    green += Color.green(pixel)
                    blue += Color.blue(pixel)
                    count++
                }
            }
            ImageSample(
                luminance = (luminanceSum / count).toFloat(),
                averageColor = Color.rgb(
                    (red / count).toInt(),
                    (green / count).toInt(),
                    (blue / count).toInt(),
                ),
            )
        }.getOrDefault(failedImageSample)
        bgSampleCache.put(key, sample)
        return sample
    }

    /**
     * 图片文件的平均亮度（0..1），解不出来时返回 null。
     *
     * 用于"压在图片上的文字该用深色还是浅色"（顶栏透明时压在主界面壁纸上）。
     */
    fun getImageLuminance(path: String): Float? = sampleImage(path, cropAspectRatio = null).luminance.takeIf { it >= 0f }

    /**
     * 图片文件的平均色（不含 alpha），解不出来时返回 null。
     *
     * 与 [getImageLuminance] 同一份采样。亮度只能回答"图是深是浅"；当这张图是**半透明压在半透明
     * 底色上**时（顶栏壁纸就是这样），必须先按同一套透明度把两侧合成成一块颜色，才能判深浅。
     *
     * @param cropAspectRatio 非空时只统计居中裁切成该宽高比的区域。图片按 center-crop 铺开时四边
     *   根本显示不出来，而宽图上下常带留白/黑边——按整图平均会把这些从不显示的区域算进去，
     *   把"实际很亮"的图判成暗图（2026-10-12 的顶栏白字压浅底就是这个原因）。
     *   传 null 表示按整图统计。
     */
    fun getImageAverageColor(path: String, cropAspectRatio: Float? = null): Int? = sampleImage(path, cropAspectRatio)
        .takeIf { it.luminance >= 0f }
        ?.averageColor

    /**
     * 窗口背景图（主界面壁纸）的平均亮度（0..1）；未配置背景图或解不出来时返回 null。
     *
     * 顶栏透明时文字与图标实际压在壁纸上，只按主题背景色判断深浅会在"浅色底 + 深色壁纸"
     * 这类组合里取反（深色文字压深色壁纸），表现为顶栏文字/图标与底色撞色。
     */
    fun getBgImageLuminance(context: Context): Float? {
        val path = resolveBgImagePath(context) ?: return null
        return getImageLuminance(path)
    }

    /** 命中缓存返回独立副本（mutate），避免多窗口共享同一 Drawable 实例导致状态冲突 */
    fun getCachedBgImage(signature: String): Drawable? = bgDrawableCache.get(signature)?.constantState?.newDrawable()?.mutate()

    /** 缓存解码结果 */
    fun cacheBgImage(signature: String, drawable: Drawable) {
        bgDrawableCache.put(signature, drawable)
        lastBgImage = signature to drawable
    }

    /** 最近一次应用的背景图（排除指定签名），供未命中缓存时作占位，返回独立副本 */
    fun getLastBgImage(excludeSignature: String): Drawable? = lastBgImage?.takeIf { it.first != excludeSignature }
        ?.second?.constantState?.newDrawable()?.mutate()

    /**
     * 通知界面「色板变了」。
     *
     * 以前这里还要把主色 / 强调色 / 背景色 / 底栏色写进 ThemeStore 的偏好，
     * 现在颜色只有主题槽位一个真源（见 [io.legado.app.ui.theme.appThemeColors]），
     * 写偏好这一步没了，只剩下「让已经读过的颜色重新取一遍」这件事。
     *
     * 保留 [context] 参数为的是不动那批存量调用点（墨水屏开关、底栏配置、旧主题设置页……）。
     */
    @Suppress("UNUSED_PARAMETER")
    fun applyTheme(context: Context) {
        // 色板已更新：让 Compose 侧的读色（LegadoTheme/CommonPageColors）立刻重组，
        // 不依赖随后的重建窗口（跟随系统翻转、重建被判定为回声而跳过等场景）
        ThemeStateStore.notifyThemeChanged()
    }
}
