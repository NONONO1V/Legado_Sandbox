package io.legado.app.ui.welcome

import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.core.graphics.drawable.toDrawable
import androidx.lifecycle.lifecycleScope
import io.legado.app.base.BaseComposeActivity
import io.legado.app.constant.PreferKey
import io.legado.app.constant.Theme
import io.legado.app.data.appDb
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ThemeConfig
import io.legado.app.lib.theme.backgroundColor
import io.legado.app.ui.book.read.ReadBookActivity
import io.legado.app.ui.main.MainActivity
import io.legado.app.utils.BitmapUtils
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.getPrefInt
import io.legado.app.utils.getPrefString
import io.legado.app.utils.setStatusBarColorAuto
import io.legado.app.utils.startActivity
import io.legado.app.utils.windowSize
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 欢迎页（主入口，Compose 宿主）。
 *
 * 原实现是 `BaseActivity<ActivityWelcomeBinding>` + `activity_welcome.xml`：一个 ConstraintLayout
 * 承载标题组/书本图标/底部标语，壁纸直接铺在 `decorView.background`。换到 Compose 宿主后：
 * - 内容层改 [WelcomeScreen]（Compose 原生写法），`ActivityWelcomeBinding` 与布局随之删除；
 * - [selfManagedBackground] 让根不画第二份壁纸——欢迎图由本类自己解码后落 `decorView`，
 *   与原来的路径一致；
 * - 自定义欢迎图铺上时内容层整体让位：图通常是用户自己设计好的完整页面（带题名/logo），
 *   再叠一层标题与图标只会压在图上的文字上，所以此时不渲染 [WelcomeScreen]；
 * - 显隐偏好（welcomeShow*）按当前日夜主题读取后传给 [WelcomeScreen]；
 * - 定时跳转改用 [lifecycleScope] + [delay]，不再依赖 View 的 `postDelayed`。
 *
 * 系统栏沿用 `setLegadoContent` 的自动配置（全屏、透明状态栏、导航栏），额外在
 * [onPostCreate] 按主题背景色校正状态栏图标明暗——与原来的 `setupSystemBar` 等价。
 *
 * Launcher1~6 是各桌面提供的启动别名，继续继承本类。
 */
open class WelcomeActivity : BaseComposeActivity() {

    /** 欢迎图由本类自己解码并铺到 decorView，根 composition 不再画第二份 */
    override val selfManagedBackground: Boolean get() = true

    /**
     * 自定义欢迎图是否真的铺上了。
     *
     * 只有解码成功才置真。不能只读 `customWelcome` 开关——路径失效、文件被删、
     * 解码失败时壁纸会退回基类管线，此时若内容层也已让位，屏幕上只剩一张空底。
     *
     * [upBackgroundImage] 由基类在 `setLegadoContent` 之前调用，因此首帧组合读到的
     * 已是终值，不需要再包一层 State 触发重组。
     */
    private var customWelcomeShown = false

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        if (intent.flags and Intent.FLAG_ACTIVITY_BROUGHT_TO_FRONT != 0) {
            // 避免从桌面启动程序后，会重新实例化入口类的 activity
            finish()
            return
        }
        val welcomeShowTime = getPrefInt(PreferKey.welcomeShowTime, 500)
        if (welcomeShowTime == 0) {
            startMainActivity()
        } else {
            lifecycleScope.launch {
                delay(welcomeShowTime.toLong())
                startMainActivity()
            }
        }
    }

    override fun onPostCreate(savedInstanceState: Bundle?) {
        super.onPostCreate(savedInstanceState)
        // setLegadoContent 已做全屏 + 透明状态栏；这里只按主题背景色校正图标明暗，
        // 与原 setupSystemBar 的 setStatusBarColorAuto(backgroundColor, true, fullScreen) 等价。
        setStatusBarColorAuto(backgroundColor, true, fullScreen = true)
    }

    /**
     * 自定义欢迎图：与原来一致，按主题取 welcomeImage / welcomeImageDark，
     * 支持 9.png 与普通位图两条解码路径，铺到 decorView。
     * 未开启自定义欢迎页、或解码失败时交回基类通用壁纸管线。
     */
    override fun upBackgroundImage() {
        customWelcomeShown = false
        if (getPrefBoolean(PreferKey.customWelcome)) {
            val path = when (ThemeConfig.getTheme()) {
                Theme.Dark -> getPrefString(PreferKey.welcomeImageDark)
                else -> getPrefString(PreferKey.welcomeImage)
            }
            val decoded: Drawable? = path?.let { p ->
                runCatching {
                    if (p.endsWith(".9.png")) {
                        BitmapUtils.decodeNinePatchDrawable(p)
                    } else {
                        val size = windowManager.windowSize
                        BitmapUtils.decodeBitmap(p, size.widthPixels, size.heightPixels)
                            ?.toDrawable(resources)
                    }
                }.getOrNull()
            }
            if (decoded != null) {
                window.decorView.background = decoded
                customWelcomeShown = true
                return
            }
        }
        super.upBackgroundImage()
    }

    @Composable
    override fun ComposeContent() {
        // 铺上自定义欢迎图时整页留白给图本身：图上通常已经带了题名与版式，
        // 再叠标题、图标、署名只会盖住它。welcomeShow* 只对纯色/通用壁纸底生效。
        if (!customWelcomeShown) {
            val dark = ThemeConfig.getTheme() == Theme.Dark
            WelcomeScreen(
                showText = if (dark) AppConfig.welcomeShowTextDark else AppConfig.welcomeShowText,
                showIcon = if (dark) AppConfig.welcomeShowIconDark else AppConfig.welcomeShowIcon,
            )
        }
    }

    private fun startMainActivity() {
        if (isFinishing || isDestroyed) return
        startActivity<MainActivity>()
        if (getPrefBoolean(PreferKey.defaultToRead) && appDb.bookDao.lastReadBook != null) {
            startActivity<ReadBookActivity>()
        }
        finish()
    }
}

class Launcher1 : WelcomeActivity()
class Launcher2 : WelcomeActivity()
class Launcher3 : WelcomeActivity()
class Launcher4 : WelcomeActivity()
class Launcher5 : WelcomeActivity()
class Launcher6 : WelcomeActivity()
class Launcher7 : WelcomeActivity()
class Launcher8 : WelcomeActivity()
class Launcher9 : WelcomeActivity()
class Launcher10 : WelcomeActivity()
class Launcher11 : WelcomeActivity()
