package io.legado.app.ui.widget

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.util.StateSet
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.google.android.material.tabs.TabLayout
import io.legado.app.R
import io.legado.app.constant.Theme
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ThemeConfig
import io.legado.app.lib.theme.accentColor
import io.legado.app.lib.theme.backgroundColor
import io.legado.app.lib.theme.getPrimaryTextColor
import io.legado.app.lib.theme.primaryColor
import io.legado.app.lib.theme.transparentNavBar
import io.legado.app.ui.theme.appThemeColors
import io.legado.app.utils.MenuExtensions
import io.legado.app.utils.applyTint

/**
 * TitleBar 顶栏配色落地扩展函数集。
 *
 * 顶栏外观：**底色与页面同色**（`appThemeColors().topBar`，即页面底色），
 * 整页一色，顶栏只靠标题字号与底部 1dp 分隔线区分——不再有用户可配的顶栏配置
 * （样式 / 颜色 / 壁纸 / 圆角那套已移除）。
 *
 * 各分支（墨水屏、透明导航栏、页面自管不透明度）保留原有行为，只是不再读配置。
 */

fun TitleBar.applyTopBarConfig() {
    if (skipTopBarConfig) return
    if (AppConfig.isEInkMode) {
        applyEInkpageTopBarColors()
        return
    }
    if (!opaque && context.transparentNavBar) {
        setBackgroundColor(Color.TRANSPARENT)
        applyTopBarContentColor()
        applyTransparentTopBarChildConfig()
        return
    }
    if (ignoreTopBarOpacity) {
        setBackgroundColor(context.primaryColor)
        applyTopBarContentColor()
        applyTopBarChildConfig()
        return
    }
    applyDefaultpageTopBarColors()
}

/**
 * 墨水屏渲染下的顶栏落地。
 *
 * 墨水屏只该把彩色换成灰阶：纸白/墨黑平面 + 1dp 分隔线，不投阴影。
 */
private fun TitleBar.applyEInkpageTopBarColors() {
    setBackgroundResource(R.drawable.bg_eink_border_bottom)
    elevation = 0f
    applyTopBarContentColor()
    applyTopBarChildConfig()
}

/**
 * 默认顶栏落地：底色与页面同色，不透明，不投投影。
 *
 * 与 View 侧 `TitleBar` 的落地保持同一口径，避免"标题栏一个色、页面底另一个色"；
 * Compose 侧顶栏见 `io.legado.app.ui.theme.pageTopBarColors`。
 */
private fun TitleBar.applyDefaultpageTopBarColors() {
    val backgroundColor = appThemeColors().topBar
    background = regularBackground(backgroundColor, 0f, 100)
    val contentColor = topBarContentColor()
    applyTopBarContentColor(contentColor)
    applyTopBarChildConfig(contentColor)
}

/** 应用顶栏内容颜色（文字、图标着色） */
private fun TitleBar.applyTopBarContentColor(contentColor: Int = topBarContentColor()) {
    setTextColor(contentColor)
    setColorFilter(contentColor)
    toolbar.menu.applyTint(context, topBarTheme, contentColor)
}

/**
 * 顶栏内容色（标题、标签栏、搜索框、返回与菜单图标）的统一取色入口。
 *
 * View 侧 [TitleBar] 与 Compose 侧顶栏（[io.legado.app.ui.theme.pageTopBarColors]）都走这里：
 * 同一根顶栏的前景必须同色，否则会出现"标题深色、图标浅色"这类不一致；取色依据又必须落在
 * 顶栏实际压着的底色上，否则会与底色撞色（历史实现里图标按"主题主色"取、文字按"顶栏背景"取，
 * 于是自定义顶栏背景色与"透明顶栏压壁纸"这两种场景都会翻车）。
 *
 * 规则（按可靠性排序）：
 * 1. 顶栏底层（底色 + 可选的顶栏壁纸，两层各带透明度）合成出来不是全透明 → 按合成结果的亮度
 *    取深浅。这条**优先于**页面写死的 [topBarTheme]：顶栏底色是主题/用户配出来的，写死深浅会
 *    配出"纸白顶栏压白图标"。合成必须逐层做：只拿壁纸本身的深浅判定，会把"半透明壁纸压在不透明
 *    浅底色上"判成深底而配上白字（2026-10-12 反馈的"顶栏文字看不清"）。
 * 2. 顶栏完全没有底色（"顶栏颜色透明" / 未配顶栏背景）→ 页面显式声明的 [topBarTheme] 说了算
 *    （书籍详情页这类透明顶栏底下是封面图，亮度无从判定）。
 * 3. 顶栏没底色、页面也没声明 → 按顶栏背后实际显示的窗口背景取色：有主界面壁纸时用壁纸的
 *    平均亮度，没有壁纸时用主题背景色。
 *
 * @param topBarBackground 顶栏自身底色（含 alpha）；顶栏完全透明或底色解析不出来时传 null
 * @param topBarWallpaperColor 顶栏自带壁纸的平均色（**已按 wallpaperAlpha 带 alpha**），
 *   用 `pageTopBarColors.wallpaperAverageColor(file)?.let { pageTopBarColors.withOpacity(it, alpha) }` 取得；
 *   没叠壁纸时传 null。壁纸压在底色之上，必须与底色合成后再判深浅。
 */
fun resolveTopBarContentColor(
    context: Context,
    topBarTheme: Theme,
    topBarBackground: Int?,
    topBarWallpaperColor: Int? = null,
): Int {
    val solid = resolveTopBarSurfaceColor(context, topBarBackground, topBarWallpaperColor)
    if (solid != null) {
        // 背景越亮文字越深：亮背景(>0.5)用深色文字，暗背景用浅色文字。
        // 与 MenuExtensions.getMenuColor 透明导航栏分支的取色约定保持一致。
        return context.getPrimaryTextColor(ColorUtils.calculateLuminance(solid) > 0.5)
    }
    if (topBarTheme != Theme.Auto) {
        return MenuExtensions.getMenuColor(context, topBarTheme)
    }
    return context.getPrimaryTextColor(windowBackgroundLuminance(context) > 0.5f)
}

/**
 * 顶栏前景实际压着的那块颜色：底色与壁纸层依次压在窗口背景之上，逐层合成。
 *
 * 顶栏底色与顶栏壁纸都是**半透明**的（用户会把壁纸透明度调低），只取其中一层判深浅都不成立——
 * 必须像真正绘制那样一层层压上去（LayerDrawable 的绘制顺序即此顺序）。
 * 两层都不可用（全透明或解析不出）时返回 null，交给调用方按页面声明 / 窗口背景回退。
 */
private fun resolveTopBarSurfaceColor(
    context: Context,
    topBarBackground: Int?,
    topBarWallpaperColor: Int?,
): Int? {
    var surface: Int? = null
    if (topBarBackground != null && Color.alpha(topBarBackground) > 0) {
        surface = ColorUtils.compositeColors(topBarBackground, windowBackgroundColor(context))
    }
    if (topBarWallpaperColor != null && Color.alpha(topBarWallpaperColor) > 0) {
        surface = ColorUtils.compositeColors(
            topBarWallpaperColor,
            surface ?: windowBackgroundColor(context),
        )
    }
    return surface
}

/**
 * 顶栏背后窗口背景的代表色：有主界面壁纸时按**壁纸平均色**，否则用主题背景色。
 *
 * 取真实平均色而不是"按亮度取黑白"：顶栏底色与壁纸是半透明压在它上面的，只有同色系合成
 * 才接近实际渲染出来的颜色；黑白近似会把中性色调的壁纸推成纯黑/纯白，贴着 0.5 阈值就判反。
 */
private fun windowBackgroundColor(context: Context): Int {
    val path = ThemeConfig.resolveBgImagePath(context) ?: return context.backgroundColor
    return ThemeConfig.getImageAverageColor(path) ?: context.backgroundColor
}

/**
 * 顶栏背后窗口背景的亮度：有主界面壁纸时按壁纸平均亮度，否则按主题背景色。
 *
 * 只按主题背景色判断深浅，会在"浅色背景色 + 深色壁纸"（或反之）这类组合里取反——
 * 主界面与"我的"子界面的顶栏都压在壁纸上，这正是顶栏文字/图标撞色的主要来源。
 */
private fun windowBackgroundLuminance(context: Context): Float = ThemeConfig.getBgImageLuminance(context)
    ?: ColorUtils.calculateLuminance(context.backgroundColor).toFloat()

/**
 * 顶栏内容颜色：按顶栏自身底色取色（见 [resolveTopBarContentColor]），
 * 顶栏透明时回落到窗口背景（壁纸）亮度。
 *
 * 取色依据直接来自 [background] 这块 Drawable——底色各自带透明度，由 [resolveSolidColor]
 * 合成回一块代表色（见该函数说明）。这样"顶栏背景被谁改过"（透明导航栏、墨水屏纸白、
 * 页面自己置透明）都能自动跟着走，不必在这里再认一遍分支。
 *
 * internal 而非 private：`TitleBar.attachToActivity` 在窗口附加后还要给返回/菜单图标上色，
 * 书架的顶栏分组选择器等自定义子视图也要按同一规则取色，它们都必须复用这个函数，
 * 否则会与标题各按一套规则取色。
 */
internal fun TitleBar.topBarContentColor(): Int = resolveTopBarContentColor(
    context = context,
    topBarTheme = topBarTheme,
    topBarBackground = background.resolveSolidColor(),
)

/**
 * 只重算顶栏前景色，不改背景。
 *
 * 供"顶栏背景被调用方另行改掉"的页面使用：书籍详情页与音频播放页会把顶栏改成透明以露出
 * 封面/封面模糊底图，而 `applyTopBarConfig` 早已按"不透明底"算好了内容色——背景一改，
 * 按底色取的深浅就过期了，标题会停在旧配色上、与随后重算的图标不同色。
 */
internal fun TitleBar.refreshTopBarContentColor() {
    applyTopBarContentColor()
    applyTopBarChildConfig()
}

/**
 * 解析背景代表的纯色（含 alpha）：底色这些图层自底向顶逐个合成。
 *
 * 解析不出的图层（自定义 Drawable、API < 24 的渐变）跳过不参与合成；全都解析不出时返回 null。
 */
private fun Drawable?.resolveSolidColor(): Int? {
    if (this == null) return null
    return when (this) {
        is ColorDrawable -> color
        is GradientDrawable -> resolveGradientSolidColor()
        is LayerDrawable -> {
            var resolved: Int? = null
            for (i in 0 until numberOfLayers) {
                val layer = getDrawable(i).resolveSolidColor() ?: continue
                resolved = resolved?.let { ColorUtils.compositeColors(layer, it) } ?: layer
            }
            resolved
        }
        else -> null
    }
}

/**
 * GradientDrawable.getColor() 为 API 24 新增，函数级守卫满足 lint NewApi 检查；
 * 低版本读不出纯色，回退 null 交给 [resolveTopBarContentColor] 按页面声明 / 窗口背景取色
 */
private fun GradientDrawable.resolveGradientSolidColor(): Int? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return null
    return color?.defaultColor?.takeIf { it != Color.TRANSPARENT }
}

/**
 * 应用顶栏子 View 配色（TabLayout、SearchView）。
 *
 * 取色与标题、图标同源（[TitleBar.topBarContentColor]）：此前这里按"透明底栏 / 主题主色"
 * 单独取色，于是标签栏文字与标题会不一致，顶栏背景不是主题主色时还会与底色撞色。
 */
private fun TitleBar.applyTopBarChildConfig() {
    applyTopBarChildConfig(topBarContentColor())
}

/** 生成默认样式的纯色背景 Drawable（无圆角，顶栏与页面同色） */
private fun regularBackground(color: Int, radius: Float, alphaPercent: Int): Drawable = GradientDrawable().apply {
    setColor(withOpacity(color, alphaPercent))
    cornerRadii = if (radius > 0f) {
        floatArrayOf(0f, 0f, 0f, 0f, radius, radius, radius, radius)
    } else {
        null
    }
}

private fun TitleBar.applyTopBarChildConfig(
    contentColor: Int = topBarContentColor(),
) {
    findViewById<TabLayout?>(R.id.tab_layout)?.applyTopBarChildConfig(contentColor)
    findViewById<View?>(R.id.search_view)?.applyTopBarChildConfig(contentColor)
}

private fun TitleBar.applyTransparentTopBarChildConfig() {
    val contentColor = topBarContentColor()
    findViewById<TabLayout?>(R.id.tab_layout)?.apply {
        setBackgroundColor(Color.TRANSPARENT)
        setTabTextColors(tabTextColorStateList(contentColor))
        // 标签栏透明时指示器直接叠在页面背景上，用全局强调色保证可见
        setSelectedTabIndicatorColor(context.accentColor)
    }
    findViewById<View?>(R.id.search_view)?.applyTopBarChildConfig(contentColor)
}

private fun View.applyTopBarChildConfig(contentColor: Int) {
    if (this !is TabLayout && id != R.id.search_view) return
    val tagBarColor = ContextCompat.getColor(context, R.color.background_menu)
    if (this is TabLayout && id == R.id.tab_layout) {
        val tagBarAlpha = if (context.transparentNavBar) 0 else 100
        val barColor = withOpacity(tagBarColor, tagBarAlpha)
        setBackgroundColor(barColor)
        setTabTextColors(tabTextColorStateList(contentColor))
        setSelectedTabIndicatorColor(context.accentColor)
    }
    if (id == R.id.search_view) {
        background = searchViewBackground()
        applyTint(contentColor)
        (this as? SearchView)?.setContentTint(contentColor)
    }
}

private fun View.searchViewBackground(): Drawable {
    val radius = 35f * resources.displayMetrics.density
    val strokeWidth = (0.5f * resources.displayMetrics.density).coerceAtLeast(1f).toInt()
    val color = ContextCompat.getColor(context, R.color.transparent10)
    return GradientDrawable().apply {
        cornerRadius = radius
        setColor(color)
        setStroke(strokeWidth, color)
    }
}

private fun tabTextColorStateList(contentColor: Int): ColorStateList {
    val normalColor = ColorUtils.setAlphaComponent(contentColor, 200)
    return ColorStateList(
        arrayOf(
            intArrayOf(android.R.attr.state_selected),
            StateSet.WILD_CARD,
        ),
        intArrayOf(contentColor, normalColor),
    )
}

/** 透明度百分比（0-100）转 Alpha 值（0-255） */
private fun opacityToAlpha(opacity: Int): Int = opacity.coerceIn(0, 100) * 255 / 100

/** 给颜色叠加指定透明度（百分比 0-100） */
private fun withOpacity(color: Int, opacity: Int): Int {
    val alpha = opacityToAlpha(opacity)
    return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
}
