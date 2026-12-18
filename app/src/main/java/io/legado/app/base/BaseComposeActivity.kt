package io.legado.app.base

import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.Composable
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.theme.ComposeGlobalUiController
import io.legado.app.ui.theme.defaultOnReadAloudMiniBarClick
import io.legado.app.ui.theme.initLegadoComposeTheme
import io.legado.app.ui.theme.setLegadoContent

/**
 * Compose Activity 基类。
 *
 * 统一处理所有 Compose 页面必备的初始化流程，子类只需覆写 [ComposeContent]。
 *
 * ## 生命周期
 * ```
 * initLegadoComposeTheme()   // 必须在 super.onCreate 之前
 *   → super.onCreate()
 *     → observeLiveBus()     // 子类注册 LiveBus 事件
 *     → onActivityCreated()  // 子类创建 ViewModel、初始化状态
 *     → setLegadoContent { ComposeContent() }  // 包裹 LegadoTheme + 背景图 + 系统栏
 * ```
 *
 * 自绘壁纸页（`selfManagedBackground = true`）在 `observeLiveBus()` 之后多一次
 * `upBackgroundImage()`，且 `setLegadoContent` 不再画背景层；见各钩子的 KDoc。
 *
 * ## 各层职责
 * - **initLegadoComposeTheme**: 根据全局主题配置设置 XML theme（暗色/亮色/跟随系统）
 * - **setLegadoContent**: 内部 → system bar 设置、背景图加载、edge-to-edge、
 *   LegadoTheme 包裹、ReadAloud mini bar、DebugFloatingBall 生命周期
 * - **onActivityCreated**: 创建 ViewModel、注册 ActivityResult 等
 * - **ComposeContent**: 纯 Compose UI，已在 LegadoTheme 内，直接用 MaterialTheme.colorScheme
 *
 * @see io.legado.app.ui.theme.setLegadoContent
 * @see io.legado.app.ui.theme.LegadoTheme
 */
abstract class BaseComposeActivity : AppCompatActivity() {

    private var recreateRequested = false

    /** 由 `setLegadoContent` 安装的全局 UI 控制器；只用于把迷你栏的刷新 / 隐藏转发给子类。 */
    internal var composeGlobalUiController: ComposeGlobalUiController? = null

    /**
     * 壁纸加载管线。默认不用：`setLegadoContent` 自己解码并画进 Compose 背景层，这与其他
     * Compose 页的行为保持一致。只有 [selfManagedBackground] 为 true 的页面（主界面）才
     * 走这条管线，接住带签名/缓存/占位的 Drawable 自己绘制。
     */
    private val backgroundPipeline by lazy {
        ActivityBackgroundPipeline(this) { drawable ->
            onBackgroundDrawableLoaded(drawable)
        }
    }

    /**
     * 页面是否自己接管壁纸（默认 false）。
     *
     * 开启后两处变化：
     * 1. `setLegadoContent` 不再解码、也不再画 `LegadoBackgroundBox`——可见壁纸全由页面
     *    自己的全屏层画一份，避免双份绘制和 Haze 采样盲区；
     * 2. 基类在 `setContent` 之前调用 [upBackgroundImage]，与 `BaseActivity` 的时序一致
     *    （缓存命中时同步回调，首帧组合就能拿到壁纸）。
     *
     * 只有「壁纸要参与页面内材质采样」这类页面才该开启；普通内容页开启后反而没有背景。
     */
    open val selfManagedBackground: Boolean get() = false

    /**
     * 根 composition 是否绘制背景层（默认 true）。
     *
     * 与 [selfManagedBackground] 的区别：后者是「壁纸由页面自己画进同一棵组合」（主界面），
     * 前者是「页面根本不需要背景层」（阅读页：`ReadView` 自绘不透明底，多一层壁纸只会
     * 多一次解码且从半透明区域透出来）。为 false 时 `setLegadoContent` 跳过解码与
     * `LegadoBackgroundBox`，只保留 `LegadoTheme` 的令牌。
     */
    open val renderPageBackground: Boolean get() = true

    /**
     * 窗口层是否承载壁纸（默认 true）。与 `BaseActivity` 同名同语义：false 时窗口只留
     * 不透明纯色兜底，壁纸由页面自己的 Compose 层绘制。
     */
    protected open val drawWallpaperOnDecorView: Boolean get() = true

    /**
     * 背景图加载完成回调（主线程），与 `BaseActivity` 同名同语义。
     *
     * 自绘壁纸页必须覆写并调用 `super`：默认实现只把结果落到窗口层，页面自己的状态
     * （如主界面的 `mainWallpaper`）要在这里灌进去。
     */
    protected open fun onBackgroundDrawableLoaded(drawable: Drawable?) {
        applyDecorBackground(
            drawable = drawable,
            defaultBackground = backgroundPipeline.defaultBackground,
            drawWallpaperOnDecorView = drawWallpaperOnDecorView,
        )
    }

    /**
     * 重新加载主题壁纸（主题/壁纸偏好变更后调用）。
     *
     * 普通 Compose 页不覆写也不调用；它们靠 `setLegadoContent` 的一次性解码。
     */
    open fun upBackgroundImage() {
        backgroundPipeline.load()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // 必须在 super.onCreate 之前调用 setTheme()；半透明弹窗页保留 manifest 主题
        if (!transparentWindow()) {
            initLegadoComposeTheme()
        }
        super.onCreate(savedInstanceState)
        observeLiveBus()
        // 自绘壁纸页：在 setContent 之前同步/异步起一次加载，缓存命中时首帧就有图
        if (selfManagedBackground) {
            upBackgroundImage()
        }
        onActivityCreated(savedInstanceState)
        setLegadoContent(
            transparentBackground = transparentWindow(),
            renderBackground = renderPageBackground && !selfManagedBackground,
        ) {
            ComposeContent()
        }
    }

    /**
     * 重建统一走「销毁 + 全新 startActivity」。
     *
     * 两点原因：
     * 1. 合并同一实例周期内的多次重建请求。一次配置变更（应用主题/顶栏/底栏等）可能同时
     *    被 AppCompat 模式切换、事件总线、onConfigurationChanged 等多路触发，竞态双重建
     *    会在部分 ROM 上破坏窗口/输入状态（见 docs/archive/主题列表应用主题后UI卡死根因分析.md）。
     * 2. 原地 `super.recreate()` 走的是 ActivityTaskManager 的「原地重启动」，重建出的
     *    Compose 实例存在缺陷：输入与状态写入正常，但重组/重绘调度不再触发
     *    （见 `docs/project-rules/compose/theme-styles.md` §7.8.1）。全新启动的实例链路健康，
     *    因此这里接管为「先启动新实例、再销毁旧实例」，并透传原 intent 以保留启动参数。
     */
    override fun recreate() {
        if (recreateRequested || isFinishing || isDestroyed) return
        recreateRequested = true
        startActivity(Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION))
        finish()
    }

    /**
     * 模板方法：在 super.onCreate 之后、setContent 之前调用。
     *
     * 适合创建 ViewModel、注册 ActivityResult launcher、初始化 LiveData 观察者等。
     * 此时 Activity 已完全初始化，但 Compose 尚未开始组合。
     */
    open fun onActivityCreated(savedInstanceState: Bundle?) {}

    /**
     * 弹窗型半透明页开关（默认 false，即普通全屏页）。
     *
     * 返回 true 时有两处效果：
     * 1. 跳过 [initLegadoComposeTheme]——它会 `setTheme(AppTheme_Dark/Light)`，
     *    把 manifest 里 `AppTheme.Transparent` 的透明窗口覆盖成不透明全屏；
     * 2. Compose 根不画不透明底色（见 `setLegadoContent(transparentBackground)`），
     *    窗口保持透出调用方的观感，压暗只由弹窗自身的遮罩提供。
     *
     * 典型场景：文件/目录选择、登录验证一类的对话框式 Activity。
     * 普通内容页不要开——透明根会让背后的调用方直接透出来。
     */
    open fun transparentWindow(): Boolean = false

    /**
     * 事件订阅入口（模板方法）。
     *
     * 子类覆写此方法，调用 observeEvent() 注册感兴趣的事件。
     * 观察者与 Activity 生命周期绑定，销毁时自动移除。
     *
     * 示例：
     * ```
     * override fun observeLiveBus() {
     *     observeEvent<String>(EventBus.SOME_EVENT) { handle(it) }
     * }
     * ```
     */
    open fun observeLiveBus() {}

    /**
     * 朗读迷你栏开关（默认跟 `AppConfig.readAloudFloatingUi`）。
     *
     * 朗读页自己必须返回 false，否则迷你栏会盖住它自己的底栏；与 `BaseActivity` 同名钩子
     * 保持同一语义，由 `setLegadoContent` 安装的迷你栏控制器向本类查询。
     */
    open fun showReadAloudMiniBar(): Boolean = AppConfig.readAloudFloatingUi

    /**
     * 以下五个钩子与 `BaseActivity` / `ReadAloudMiniBarHost` 同名同语义，默认值也一致。
     * `setLegadoContent` 安装的 `ComposeReadAloudMiniBarHost` 会向本类查询；阅读页需要
     * 改底边距离、底色与点击行为，换到 Compose 基类后才能继续覆写。
     */
    open fun lockReadAloudMiniBarPosition(): Boolean = false

    open fun readAloudMiniBarBottomMarginDp(): Int = 76

    open fun defaultReadAloudMiniBarColor(): Int = 0xFF665185.toInt()

    open fun onReadAloudMiniBarClick() {
        defaultOnReadAloudMiniBarClick()
    }

    open fun onReadAloudMiniBarLongClick(): Boolean = false

    /** 与 `BaseActivity.refreshReadAloudMiniBar()` 同名：转发给 Compose 侧的控制器。 */
    protected fun refreshReadAloudMiniBar() {
        composeGlobalUiController?.refreshMiniBar()
    }

    /** 与 `BaseActivity.hideReadAloudMiniBar()` 同名：转发给 Compose 侧的控制器。 */
    protected fun hideReadAloudMiniBar() {
        composeGlobalUiController?.hideMiniBar()
    }

    /**
     * Compose 内容入口。
     *
     * 此方法在 [setLegadoContent] 的 lambda 中调用，已被 [io.legado.app.ui.theme.LegadoTheme]
     * 包裹，可直接使用 MaterialTheme.colorScheme 获取当前主题色。
     */
    @Composable
    abstract fun ComposeContent()
}
