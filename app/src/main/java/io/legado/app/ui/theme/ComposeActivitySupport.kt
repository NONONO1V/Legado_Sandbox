/**
 * Legado Compose Activity 支持类。
 *
 * 提供一系列扩展函数和 Compose 组件，用于统一处理 Compose 页面的主题初始化、
 * 系统栏设置、背景图加载等功能。
 *
 * ## 主要功能
 * - [initLegadoComposeTheme]：根据全局配置设置 XML theme（用于 View 系统兼容）
 * - [setupLegadoComposeSystemBar]：配置状态栏和导航栏
 * - [loadLegadoBackgroundDrawable]：加载主题背景图
 * - [LegadoThemeWithBackground]：包裹主题和背景的 Compose 组件
 * - [setLegadoContent]：一站式设置 Compose 内容（含主题、背景、系统栏）
 *
 * ## 使用方式
 * ```kotlin
 * class MyActivity : AppCompatActivity() {
 *     override fun onCreate(savedInstanceState: Bundle?) {
 *         initLegadoComposeTheme()
 *         super.onCreate(savedInstanceState)
 *         setLegadoContent {
 *             MyComposableContent()
 *         }
 *     }
 * }
 * ```
 *
 * @see BaseComposeActivity 已封装好的 Compose Activity 基类
 */
package io.legado.app.ui.theme

import android.graphics.drawable.Drawable
import android.os.Build
import android.util.DisplayMetrics
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.constant.EventBus
import io.legado.app.constant.Theme
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ThemeConfig
import io.legado.app.lib.theme.ThemeStore
import io.legado.app.lib.theme.primaryColor
import io.legado.app.model.ReadBook
import io.legado.app.service.BaseReadAloudService
import io.legado.app.ui.book.read.ReadBookActivity
import io.legado.app.ui.book.read.config.ReadAloudActivity
import io.legado.app.ui.debuglog.DebugFloatingBallManager
import io.legado.app.ui.debuglog.DebugLogPanelDialog
import io.legado.app.ui.widget.ReadAloudMiniBarController
import io.legado.app.ui.widget.ReadAloudMiniBarHost
import io.legado.app.utils.ColorUtils
import io.legado.app.utils.fullScreen
import io.legado.app.utils.observeEvent
import io.legado.app.utils.setNavigationBarColorAuto
import io.legado.app.utils.setStatusBarColorAuto
import io.legado.app.utils.startActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 初始化 Compose Activity 的 XML 主题。
 *
 * 根据 [ThemeConfig.getTheme] 的结果设置对应的 XML style（暗色/亮色），
 * 确保 View 系统组件（如 AlertDialog）也能跟随主题。
 *
 * **注意**：此方法必须在 `super.onCreate()` 之前调用。
 */
fun ComponentActivity.initLegadoComposeTheme() {
    when (ThemeConfig.getTheme()) {
        Theme.Dark -> setTheme(R.style.AppTheme_Dark)
        Theme.Light -> setTheme(R.style.AppTheme_Light)
        else -> {
            if (ColorUtils.isColorLight(primaryColor)) {
                setTheme(R.style.AppTheme_Light)
            } else {
                setTheme(R.style.AppTheme_Dark)
            }
        }
    }
}

/**
 * 配置 Compose Activity 的系统栏（状态栏 + 导航栏）。
 *
 * - 全屏模式
 * - 设置状态栏颜色和透明度
 * - 设置导航栏颜色（支持沉浸模式）
 */
fun ComponentActivity.setupLegadoComposeSystemBar() {
    fullScreen()
    val isTransparentStatusBar = AppConfig.isTransparentStatusBar
    val statusBarColor = ThemeStore.statusBarColor(this, isTransparentStatusBar)
    setStatusBarColorAuto(statusBarColor, isTransparentStatusBar, true)
    if (AppConfig.immNavigationBar) {
        setNavigationBarColorAuto(ThemeStore.navigationBarColor(this), transparent = true)
    } else {
        setNavigationBarColorAuto(ColorUtils.darkenColor(ThemeStore.navigationBarColor(this)))
    }
}

/**
 * 加载当前主题的背景图 Drawable。
 *
 * 根据屏幕尺寸解码适当大小的背景图，避免内存浪费。
 *
 * @return 背景图 Drawable，如果未配置或加载失败则返回 null
 */
fun ComponentActivity.loadLegadoBackgroundDrawable(): Drawable? = try {
    val metrics = DisplayMetrics()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val bounds = windowManager.currentWindowMetrics.bounds
        metrics.widthPixels = bounds.width()
        metrics.heightPixels = bounds.height()
    } else {
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getMetrics(metrics)
    }
    ThemeConfig.getBgImage(this, metrics)
} catch (_: Exception) {
    null
}

/**
 * 背景图容器组件。
 *
 * 在内容层下方原样渲染主题背景图（不叠任何遮罩）：背景图的明暗与取向由主题作者
 * 在选图时决定，页内再加一层半透明页底色会把作者的意图改掉，也与主界面（View 侧
 * `BaseActivity` 直接把图铺到 `decorView`）的观感不一致。
 *
 * 如果没有背景图，则使用纯色背景。
 *
 * @param backgroundDrawable 背景图可绘制对象
 * @param modifier 修饰符
 * @param backgroundColor 无背景图时的纯色底
 * @param transparentBackground true 时无背景图也不画纯色底（弹窗型半透明页，
 * 让窗口透出调用方，压暗只由弹窗自身遮罩提供）
 * @param content 子组件内容
 */
@Composable
fun LegadoBackgroundBox(
    backgroundDrawable: Drawable?,
    modifier: Modifier = Modifier,
    backgroundColor: Color = MaterialTheme.colorScheme.background,
    transparentBackground: Boolean = false,
    content: @Composable () -> Unit,
) {
    Box(modifier = modifier.fillMaxSize()) {
        if (backgroundDrawable != null) {
            Image(
                bitmap = backgroundDrawable.toBitmap().asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else if (!transparentBackground) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(backgroundColor),
            )
        }
        content()
    }
}

/**
 * 带背景的 Legado 主题组件。
 *
 * 组合 [LegadoTheme] 和 [LegadoBackgroundBox]，提供完整的主题 + 背景图容器。
 *
 * @param backgroundDrawable 背景图可绘制对象
 * @param transparentBackground true 时无背景图也不画纯色底（弹窗型半透明页）
 * @param content 子组件内容
 */
@Composable
fun LegadoThemeWithBackground(
    backgroundDrawable: Drawable?,
    transparentBackground: Boolean = false,
    content: @Composable () -> Unit,
) {
    LegadoTheme {
        LegadoBackgroundBox(
            backgroundDrawable = backgroundDrawable,
            transparentBackground = transparentBackground,
        ) {
            content()
        }
    }
}

/**
 * 一站式设置 Compose Activity 的内容。
 *
 * 封装了以下操作：
 * 1. 配置系统栏（状态栏 + 导航栏）
 * 2. 启用 Edge-to-Edge 模式
 * 3. 异步加载背景图
 * 4. 包裹 [LegadoThemeWithBackground] 主题容器
 * 5. 安装全局 UI 组件（朗读迷你栏、调试悬浮球）
 *
 * @param transparentBackground true 时无背景图也不画纯色底（弹窗型半透明页，
 * 见 [io.legado.app.base.BaseComposeActivity.transparentWindow]）
 * @param renderBackground false 时根不画背景、也不再自行解码：页面自己接管壁纸
 * （见 [io.legado.app.base.BaseComposeActivity.selfManagedBackground]），只保留
 * [LegadoTheme] 提供的令牌。默认值保持所有普通 Compose 页既有行为不变。
 * @param content Compose 内容
 */
fun ComponentActivity.setLegadoContent(
    transparentBackground: Boolean = false,
    renderBackground: Boolean = true,
    content: @Composable () -> Unit,
) {
    setupLegadoComposeSystemBar()
    val bgState: MutableState<Drawable?> = mutableStateOf(null)
    enableEdgeToEdge()
    setContent {
        if (renderBackground) {
            LegadoThemeWithBackground(
                backgroundDrawable = bgState.value,
                transparentBackground = transparentBackground,
            ) {
                content()
            }
        } else {
            // 自绘壁纸页：根不画任何背景；窗口层由宿主留不透明纯色兜底，
            // 可见壁纸只由页面自己的全屏层画一份（主界面的 Haze 采样就挂在那层）
            LegadoTheme { content() }
        }
    }
    (this as? AppCompatActivity)?.installComposeGlobalUi()
    if (renderBackground) {
        lifecycleScope.launch(Dispatchers.Default) {
            val drawable = loadLegadoBackgroundDrawable()
            launch(Dispatchers.Main) { bgState.value = drawable }
        }
    }
}

private fun AppCompatActivity.installComposeGlobalUi() {
    val controller = ComposeGlobalUiController(this)
    controller.attach()
    (this as? BaseComposeActivity)?.composeGlobalUiController = controller
    lifecycle.addObserver(controller)
}

internal class ComposeGlobalUiController(
    private val activity: AppCompatActivity,
) : DefaultLifecycleObserver {

    private var readAloudMiniBarController: ReadAloudMiniBarController? = null
    private val readAloudMiniBarHost = ComposeReadAloudMiniBarHost(activity)

    internal fun refreshMiniBar() {
        readAloudMiniBarController?.refresh()
    }

    internal fun hideMiniBar() {
        readAloudMiniBarController?.hide()
    }

    fun attach() {
        activity.findViewById<ViewGroup>(android.R.id.content)?.let { parent ->
            readAloudMiniBarController = ReadAloudMiniBarController(
                activity = activity,
                host = readAloudMiniBarHost,
                parent = parent,
            )
        }
        activity.observeEvent<Int>(EventBus.ALOUD_STATE) {
            readAloudMiniBarController?.refresh()
        }
    }

    override fun onResume(owner: LifecycleOwner) {
        DebugFloatingBallManager.onActivityResumed(activity)
        readAloudMiniBarController?.refresh()
    }

    override fun onPause(owner: LifecycleOwner) {
        readAloudMiniBarController?.onPause()
        DebugFloatingBallManager.onActivityPaused(activity)
    }

    override fun onDestroy(owner: LifecycleOwner) {
        DebugFloatingBallManager.onActivityDestroyed(activity)
        DebugLogPanelDialog.onActivityDestroyed(activity)
    }
}

/**
 * 朗读迷你栏点击的默认行为：优先回到正在朗读的书，其次回到当前阅读的书，都没有才开朗读页。
 *
 * 抽成扩展是为了让 [BaseComposeActivity.onReadAloudMiniBarClick] 与本类共用一份实现——
 * 子类覆写后调 `super` 与未覆写时走的是同一段逻辑。
 */
internal fun ComponentActivity.defaultOnReadAloudMiniBarClick() {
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

private class ComposeReadAloudMiniBarHost(
    private val activity: AppCompatActivity,
) : ReadAloudMiniBarHost {

    /**
     * 宿主页自己可以关掉（朗读页 `showReadAloudMiniBar() = false`，否则迷你栏盖住自己的底栏）。
     *
     * [BaseComposeActivity] 上的钩子与 `BaseActivity` 同名同语义，非 Compose 宿主按配置走。
     */
    private val host: BaseComposeActivity? get() = activity as? BaseComposeActivity

    override fun showReadAloudMiniBar(): Boolean =
        host?.showReadAloudMiniBar() ?: AppConfig.readAloudFloatingUi

    override fun lockReadAloudMiniBarPosition(): Boolean =
        host?.lockReadAloudMiniBarPosition() ?: false

    override fun readAloudMiniBarBottomMarginDp(): Int =
        host?.readAloudMiniBarBottomMarginDp() ?: 76

    override fun defaultReadAloudMiniBarColor(): Int =
        host?.defaultReadAloudMiniBarColor() ?: 0xFF665185.toInt()

    override fun onReadAloudMiniBarClick() {
        val composeHost = host
        if (composeHost != null) {
            composeHost.onReadAloudMiniBarClick()
        } else {
            activity.defaultOnReadAloudMiniBarClick()
        }
    }

    override fun onReadAloudMiniBarLongClick(): Boolean =
        host?.onReadAloudMiniBarLongClick() ?: false
}
