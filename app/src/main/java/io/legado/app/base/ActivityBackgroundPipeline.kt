package io.legado.app.base

import android.graphics.drawable.Drawable
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import io.legado.app.constant.AppLog
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ThemeConfig
import io.legado.app.ui.theme.appThemeColors
import io.legado.app.utils.fullWindowMetrics
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 主题壁纸加载管线：[BaseActivity]（View 宿主）与 [BaseComposeActivity]（Compose 宿主）共用。
 *
 * 拆到宿主基类之外，是为了让「换基类」不等于「换一套壁纸行为」：签名判空、进程级缓存命中、
 * 上一张图占位、异步解码与失败兜底是一条完整链路，任何一侧只实现一半都会出现主界面背景
 * 比底栏晚一拍、清除背景图后闪不回纯色、或解码失败时窗口层残留旧图这类问题。
 *
 * 管线只负责**取图并回调**，窗口层要不要真的画这张图由宿主的
 * `drawWallpaperOnDecorView` 决定（见 [applyDecorBackground]）。
 */
internal class ActivityBackgroundPipeline(
    private val activity: ComponentActivity,
    private val enabled: Boolean = true,
    private val onLoaded: (Drawable?) -> Unit,
) {

    /** 应用任何背景图之前 decorView 的原始背景（主题纯色底），无背景图时恢复它 */
    private var defaultDecorBackground: Drawable? = null

    val defaultBackground: Drawable? get() = defaultDecorBackground

    fun load() {
        if (!enabled) return
        // 首次调用时记录原始窗口背景（initTheme 设置的纯色底），
        // 供背景图缺失/加载失败时恢复；此时必然还没应用过任何背景图
        if (defaultDecorBackground == null) {
            defaultDecorBackground = activity.window.decorView.background
        }
        // 签名为 null 表示未配置背景图或图片文件不存在（应显示纯色底）。
        // 这条路径没有任何解码/模糊工作，必须同步落地：若仍绕一圈异步回调，
        // 主界面背景会比底栏晚一拍甚至更久，两者的过渡节奏就对不齐了
        // （底栏色值同步可读，见 MainActivity.syncBottomBarAppearance）。
        val signature = ThemeConfig.getBackgroundSignature(activity)
        if (signature == null) {
            onLoaded(null)
            return
        }
        // 命中进程级缓存：同步应用，Activity 重建/返回主界面时无需重新解码，无闪烁
        ThemeConfig.getCachedBgImage(signature)?.let {
            onLoaded(it)
            return
        }
        // 未命中缓存且确实配置了背景图：先用最近一次应用的背景图占位，
        // 避免异步解码期间先显示纯色底再跳变成背景图
        var placeholderApplied = false
        ThemeConfig.getLastBgImage(signature)?.let {
            onLoaded(it)
            placeholderApplied = true
        }
        val metrics = activity.windowManager.fullWindowMetrics
        activity.lifecycleScope.launch(Dispatchers.Default) {
            val drawable = try {
                ThemeConfig.getBgImage(activity, metrics)
            } catch (_: OutOfMemoryError) {
                activity.toastOnUi("背景图片太大,内存溢出")
                null
            } catch (e: Exception) {
                AppLog.put("加载背景出错\n${e.localizedMessage}", e)
                null
            }
            withContext(Dispatchers.Main) {
                if (!activity.isFinishing && !activity.isDestroyed) {
                    if (drawable != null) {
                        ThemeConfig.cacheBgImage(signature, drawable)
                        onLoaded(drawable)
                    } else if (!placeholderApplied) {
                        // 加载失败且无占位时回调 null（恢复纯色底，清除旧背景图），
                        // 有占位时保留占位图，避免闪回纯色
                        onLoaded(null)
                    }
                }
            }
        }
    }
}

/**
 * 把加载结果落到窗口层。
 *
 * `drawWallpaperOnDecorView = true` 时由 decorView 承载壁纸；false 表示本页壁纸由自己的
 * 全屏 Compose 层绘制，窗口层只留一份**不透明纯色**兜底。窗口背景不能置 null：decorView
 * 没有背景 drawable 时硬件渲染不会整帧覆盖窗口表面，滑动等局部重绘场景会残留上一帧像素。
 */
internal fun ComponentActivity.applyDecorBackground(
    drawable: Drawable?,
    defaultBackground: Drawable?,
    drawWallpaperOnDecorView: Boolean,
) {
    if (drawWallpaperOnDecorView) {
        window.decorView.background = drawable ?: defaultBackground
    } else {
        // 用主题实色把「非 null 且不透明」钉死，不受 windowBackground 变化影响
        window.decorView.setBackgroundColor(appThemeColors(AppConfig.isNightTheme).background)
    }
}
