package io.legado.app.base

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Bundle
import android.util.AttributeSet
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.addCallback
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AppCompatActivity
import androidx.viewbinding.ViewBinding
import io.legado.app.R
import io.legado.app.constant.AppConst
import io.legado.app.constant.EventBus
import io.legado.app.constant.Theme
import io.legado.app.help.config.AppConfig
import io.legado.app.lib.theme.ThemeStore
import io.legado.app.lib.theme.backgroundColor
import io.legado.app.lib.theme.primaryColor
import io.legado.app.model.ReadBook
import io.legado.app.service.BaseReadAloudService
import io.legado.app.ui.book.read.ReadBookActivity
import io.legado.app.ui.book.read.config.ReadAloudActivity
import io.legado.app.ui.widget.ReadAloudMiniBarController
import io.legado.app.ui.widget.ReadAloudMiniBarHost
import io.legado.app.ui.widget.TitleBar
import io.legado.app.ui.widget.applyTopBarConfig
import io.legado.app.ui.widget.topBarContentColor
import io.legado.app.ui.debuglog.DebugFloatingBallManager
import io.legado.app.ui.debuglog.DebugLogPanelDialog
import io.legado.app.utils.ColorUtils
import io.legado.app.utils.applyBackgroundTint
import io.legado.app.utils.applyOpenTint
import io.legado.app.utils.applyTint
import io.legado.app.utils.disableAutoFill
import io.legado.app.utils.fullScreen
import io.legado.app.utils.hideSoftInput
import io.legado.app.utils.observeEvent
import io.legado.app.utils.setLightStatusBar
import io.legado.app.utils.setNavigationBarColorAuto
import io.legado.app.utils.setStatusBarColorAuto
import io.legado.app.utils.startActivity

abstract class BaseActivity<VB : ViewBinding>(
    val fullScreen: Boolean = true,
    private val theme: Theme = Theme.Auto,
    private val toolBarTheme: Theme = Theme.Auto,
    private val transparent: Boolean = false,
    private val imageBg: Boolean = true,
    private val showOpenMenuIcon: Boolean = true,
) : AppCompatActivity(),
    ReadAloudMiniBarHost {

    protected abstract val binding: VB
    private var readAloudMiniBarController: ReadAloudMiniBarController? = null

    val isInMultiWindow: Boolean
        @SuppressLint("ObsoleteSdkInt")
        get() {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                isInMultiWindowMode
            } else {
                false
            }
        }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppContextWrapper.wrap(newBase))
    }

    override fun onCreateView(
        parent: View?,
        name: String,
        context: Context,
        attrs: AttributeSet,
    ): View? {
        if (AppConst.menuViewNames.contains(name) && parent?.parent is FrameLayout) {
            (parent.parent as View).setBackgroundColor(backgroundColor)
        }
        return super.onCreateView(parent, name, context, attrs)
    }

    @SuppressLint("ObsoleteSdkInt")
    override fun onCreate(savedInstanceState: Bundle?) {
        window.decorView.disableAutoFill()
        initTheme()
        super.onCreate(savedInstanceState)
        setupSystemBar()
        setContentView(binding.root)
        findViewById<ViewGroup>(android.R.id.content)?.let {
            readAloudMiniBarController = ReadAloudMiniBarController(this, this, it)
        }
        upBackgroundImage()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            findViewById<TitleBar>(R.id.title_bar)
                ?.onMultiWindowModeChanged(isInMultiWindowMode, fullScreen)
        }
        onBackPressedDispatcher.addCallback(this) {
            finish()
        }
        observeLiveBus() // 模板方法：子类覆写 observeLiveBus() 注册事件订阅，自动在 onCreate 中调用
        observeEvent<Int>(EventBus.ALOUD_STATE) {
            refreshReadAloudMiniBar()
        }
        // 顶栏配置变更时，重新应用顶栏配置到当前 Activity 的 TitleBar
        observeEvent<Boolean>(EventBus.TOP_BAR_CHANGED) { isNightMode ->
            if (isNightMode == AppConfig.isNightTheme) {
                findViewById<TitleBar>(R.id.title_bar)?.applyTopBarConfig()
            }
        }
        onActivityCreated(savedInstanceState)
    }

    override fun onResume() {
        super.onResume()
        DebugFloatingBallManager.onActivityResumed(this)
        refreshReadAloudMiniBar()
    }

    override fun onPause() {
        super.onPause()
        readAloudMiniBarController?.onPause()
        DebugFloatingBallManager.onActivityPaused(this)
    }

    override fun onDestroy() {
        super.onDestroy()
        DebugFloatingBallManager.onActivityDestroyed(this)
        DebugLogPanelDialog.onActivityDestroyed(this)
    }

    @RequiresApi(Build.VERSION_CODES.O)
    override fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean, newConfig: Configuration) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig)
        findViewById<TitleBar>(R.id.title_bar)
            ?.onMultiWindowModeChanged(isInMultiWindowMode, fullScreen)
        setupSystemBar()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        findViewById<TitleBar>(R.id.title_bar)
            ?.onMultiWindowModeChanged(isInMultiWindow, fullScreen)
        setupSystemBar()
    }

    abstract fun onActivityCreated(savedInstanceState: Bundle?)

    final override fun onCreateOptionsMenu(menu: Menu): Boolean {
        val bool = onCompatCreateOptionsMenu(menu)
        // 顶栏菜单图标必须与标题同色：这里传入顶栏的内容色（按顶栏实际底色取），而不是只传主题——
        // 只传主题时图标按"主题主色 / 背景色"取色，于是"我的"里的各个子界面（书源管理、目录规则、
        // 替换净化、字典规则、主题设置、其它设置等）在自定义顶栏背景色、深色壁纸、墨水屏纸白顶栏
        // 下会出现"标题深色、图标浅色"这类不一致
        val titleBar = findViewById<TitleBar>(R.id.title_bar)
        if (titleBar == null || titleBar.skipTopBarConfig) {
            // 有意跳过统一顶栏的页面（skipTopBarConfig，如阅读页菜单）自己决定顶栏颜色，
            // 这里不能替它按"顶栏实际底色"取色，否则会与页面自己给书名/图标上的色不一致
            menu.applyTint(this, toolBarTheme)
        } else {
            menu.applyTint(this, titleBar.topBarTheme, titleBar.topBarContentColor())
        }
        return bool
    }

    override fun onMenuOpened(featureId: Int, menu: Menu): Boolean {
        menu.applyOpenTint(this, showOpenMenuIcon)
        return super.onMenuOpened(featureId, menu)
    }

    open fun onCompatCreateOptionsMenu(menu: Menu) = super.onCreateOptionsMenu(menu)

    final override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            supportFinishAfterTransition()
            return true
        }
        return onCompatOptionsItemSelected(item)
    }

    open fun onCompatOptionsItemSelected(item: MenuItem) = super.onOptionsItemSelected(item)

    open fun initTheme() {
        when (theme) {
            Theme.Transparent -> setTheme(R.style.AppTheme_Transparent)
            Theme.Dark -> {
                setTheme(R.style.AppTheme_Dark)
                window.decorView.applyBackgroundTint(backgroundColor)
            }

            Theme.Light -> {
                setTheme(R.style.AppTheme_Light)
                window.decorView.applyBackgroundTint(backgroundColor)
            }

            else -> {
                if (ColorUtils.isColorLight(primaryColor)) {
                    setTheme(R.style.AppTheme_Light)
                } else {
                    setTheme(R.style.AppTheme_Dark)
                }
                window.decorView.applyBackgroundTint(backgroundColor)
            }
        }
    }

    /** 壁纸加载管线；View 宿主与 Compose 宿主共用一份（见 `ActivityBackgroundPipeline`） */
    private val backgroundPipeline by lazy {
        ActivityBackgroundPipeline(this, enabled = imageBg) { drawable ->
            onBackgroundDrawableLoaded(drawable)
        }
    }

    open fun upBackgroundImage() {
        backgroundPipeline.load()
    }

    /**
     * 窗口层是否承载壁纸。默认 true：绝大多数页面由 `decorView.background` 画壁纸。
     *
     * 覆写为 false 表示本页壁纸由自己的全屏 Compose 层绘制，窗口层只留一份**不透明纯色**
     * 兜底。窗口背景不能置 null：decorView 没有背景 drawable 时硬件渲染不会整帧覆盖窗口
     * 表面，滑动等局部重绘场景会残留上一帧像素，造成持续闪烁。
     */
    protected open val drawWallpaperOnDecorView: Boolean get() = true

    /**
     * 背景图异步解码完成回调（主线程）。
     *
     * [drawable] 为 null 表示无背景图配置或加载失败。需要壁纸的页面恢复
     * 管线记录的原始窗口背景（进入界面时的主题纯色底），实现「清除背景图后回到纯色」；
     * 自行绘制壁纸的页面则始终只兜底纯色，不会把同一张图再画到窗口层。
     *
     * 子类若需要在背景就绪后做同步处理，必须覆写本方法并调用 `super`，而不是在
     * [upBackgroundImage] 调用后同步取值——解码是异步的，返回时背景尚未生效。
     */
    protected open fun onBackgroundDrawableLoaded(drawable: Drawable?) {
        applyDecorBackground(
            drawable = drawable,
            defaultBackground = backgroundPipeline.defaultBackground,
            drawWallpaperOnDecorView = drawWallpaperOnDecorView,
        )
    }

    open fun setupSystemBar() {
        if (fullScreen && !isInMultiWindow) {
            fullScreen()
        }
        val isTransparentStatusBar = AppConfig.isTransparentStatusBar
        val statusBarColor = ThemeStore.statusBarColor(this, isTransparentStatusBar)
        setStatusBarColorAuto(statusBarColor, isTransparentStatusBar, fullScreen)
        if (toolBarTheme == Theme.Dark) {
            setLightStatusBar(false)
        } else if (toolBarTheme == Theme.Light) {
            setLightStatusBar(true)
        }
        upNavigationBarColor()
    }

    open fun upNavigationBarColor() {
        val nbColor = ThemeStore.navigationBarColor(this)
        if (AppConfig.immNavigationBar) {
            setNavigationBarColorAuto(nbColor, transparent = true)
        } else {
            setNavigationBarColorAuto(ColorUtils.darkenColor(nbColor))
        }
    }

    /**
     * 事件订阅入口（模板方法）
     *
     * 子类覆写此方法，调用 observeEvent() / observeEventSticky() 注册感兴趣的事件。
     * 由 BaseActivity.onCreate() 自动调用，无需手动触发。
     * 观察者与 Activity 生命周期绑定，销毁时自动移除，无需手动注销。
     *
     * 示例：
     *   override fun observeLiveBus() {
     *       observeEvent<String>(EventBus.BOOKSHELF_REFRESH) { refreshBookshelf() }
     *   }
     */
    open fun observeLiveBus() {
    }

    protected fun refreshReadAloudMiniBar() {
        readAloudMiniBarController?.refresh()
    }

    protected fun hideReadAloudMiniBar() {
        readAloudMiniBarController?.hide()
    }

    open override fun showReadAloudMiniBar(): Boolean = AppConfig.readAloudFloatingUi

    open override fun lockReadAloudMiniBarPosition(): Boolean = false

    open override fun readAloudMiniBarBottomMarginDp(): Int = 76

    open override fun defaultReadAloudMiniBarColor(): Int = 0xFF665185.toInt()

    open override fun onReadAloudMiniBarClick() {
        BaseReadAloudService.activeBookUrl?.let { bookUrl ->
            startActivity<ReadBookActivity> {
                putExtra("bookUrl", bookUrl)
            }
        } ?: ReadBook.book?.let { book ->
            startActivity<ReadBookActivity> {
                putExtra("bookUrl", book.bookUrl)
            }
        } ?: startActivity<ReadAloudActivity>()
    }

    open override fun onReadAloudMiniBarLongClick(): Boolean = false

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean = try {
        super.dispatchTouchEvent(ev)
    } catch (e: IllegalArgumentException) {
        e.printStackTrace()
        false
    }

    override fun finish() {
        currentFocus?.hideSoftInput()
        super.finish()
    }
}
