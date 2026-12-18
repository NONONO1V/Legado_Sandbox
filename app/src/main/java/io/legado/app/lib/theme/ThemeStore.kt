package io.legado.app.lib.theme

import android.content.Context
import androidx.annotation.CheckResult
import androidx.annotation.ColorInt
import io.legado.app.constant.PreferKey
import io.legado.app.ui.theme.appThemeColors
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.putPrefBoolean
import splitties.init.appCtx

/**
 * 主题取色桥（**纯静态，无实例状态**）。
 *
 * 原生阅读主题移除后，ThemeStore 从「SharedPreferences 色板存储」退化为这一层薄桥：
 * 所有静态 getter 都转 [io.legado.app.ui.theme.appThemeColors]（View 侧取色桥，
 * 与 Compose 侧同一份 M3 色板），参数里的 `context` 只为兼容存量
 * 调用保留。颜色真源是 `M3ThemeRoles → ColorScheme`，**这里不再持久化任何颜色**。
 *
 * 历史：写接口（`editTheme` + 文本色 setter 一族）、`app_themes` prefs 里的旧色板键
 * （主色 / 强调色 / 背景 / 底栏 / 状态栏 / 导航栏 / 文本色）以及
 * `coloredStatusBar` / `isConfigured` 一族原生口径开关，已随原生主题移除一并删除；
 * 老用户设备上的残留数据由 [migrateLegacyPrefs] 在启动时清一次。
 *
 * @author Aidan Follestad (afollestad), Karim Abou Zeid (kabouzeid)
 */
@Suppress("unused")
object ThemeStore {

    /** 原生主题时代的 SharedPreferences 文件名，见 [migrateLegacyPrefs] */
    private const val LEGACY_PREFS_NAME = "app_themes"

    /**
     * 一次性迁移：清掉 [LEGACY_PREFS_NAME] 里原生主题时代的旧色板键。
     *
     * 那个文件在当前版本没有任何读写方，但老用户设备上还躺着历史数据（主色 / 强调色 /
     * 背景 / 底栏 / 状态栏 / 导航栏 / 文本色等）。留着只会让后来人对着陈旧数据排查
     * 「为什么改了不生效」。清理记录写默认 prefs（[PreferKey.legacyThemeStoreCleaned]），
     * 只执行一次。
     */
    fun migrateLegacyPrefs() {
        if (appCtx.getPrefBoolean(PreferKey.legacyThemeStoreCleaned, false)) return
        appCtx.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
        appCtx.putPrefBoolean(PreferKey.legacyThemeStoreCleaned, true)
    }

    // ===== 静态 getter：全部转发 View 侧取色桥 =====

    /**
     * 主色——取自当前主题槽位（[appThemeColors]）。
     *
     * 原生口径里这是「主题主色」，取自 M3 色板的 primary。
     */
    @CheckResult
    @ColorInt
    fun primaryColor(context: Context = appCtx): Int = appThemeColors().primary

    /** 主色加深一档（原生口径的状态栏色，保留给存量调用方） */
    @CheckResult
    @ColorInt
    fun primaryColorDark(context: Context): Int = appThemeColors().primaryDark

    /** 强调色：用户设过应用级覆盖值（`AppConfig.appAccentColor`）时用覆盖值，否则跟主题主色 */
    @CheckResult
    @ColorInt
    fun accentColor(context: Context = appCtx): Int = appThemeColors().accent

    /**
     * 状态栏色：跟顶栏（也就是页面底）同色。
     *
     * 顶栏与页面底同色，状态栏跟着同色——否则会出现「状态栏一个色、
     * 顶栏一个色」的断层。
     */
    @CheckResult
    @ColorInt
    @Suppress("UNUSED_PARAMETER")
    fun statusBarColor(context: Context, transparent: Boolean): Int = appThemeColors().topBar

    /** 导航栏色：跟底栏底色 */
    @CheckResult
    @ColorInt
    @Suppress("UNUSED_PARAMETER")
    fun navigationBarColor(context: Context): Int = appThemeColors().bottomBackground

    /**
     * 主文本色：跟取色桥的前景槽位。
     *
     * 原生时代这里读 `app_themes` prefs 的 `text_color_primary`（默认回落 XML 主题的
     * `textColorPrimary`）。写入口随原生主题移除删除后，那个键永不被写，读它等于永远拿
     * XML 默认——而 XML 主题（AppTheme_Light/Dark）是旧色板体系，用户导入的
     * 主题改不了它。改读 `foreground`：与 500 多处 `context.primaryColor` 一族同源，
     * View 侧文本色从此跟随当前主题。内置默认主题下两值几乎一致
     * （foreground #09090B vs XML 默认 #DE000000），无视觉回归。
     */
    @CheckResult
    @ColorInt
    @Suppress("UNUSED_PARAMETER")
    fun textColorPrimary(context: Context): Int = appThemeColors().foreground

    /** 次要文本色：跟取色桥的次要前景槽位，迁移原因见 [textColorPrimary] */
    @CheckResult
    @ColorInt
    @Suppress("UNUSED_PARAMETER")
    fun textColorSecondary(context: Context): Int = appThemeColors().mutedForeground

    /** 页面底色，取自 M3 色板的 background */
    @CheckResult
    @ColorInt
    @Suppress("UNUSED_PARAMETER")
    fun backgroundColor(context: Context = appCtx): Int = appThemeColors().background

    /**
     * 底栏底色：没有这个槽位，默认跟页面底，可被应用级偏好覆盖
     * （`AppConfig.appBottomBackground`）。
     */
    @CheckResult
    @ColorInt
    @Suppress("UNUSED_PARAMETER")
    fun bottomBackground(context: Context = appCtx): Int = appThemeColors().bottomBackground

    /**
     * 透明导航栏（沉浸模式）：没有这个槽位，降级为应用级偏好
     * （`AppConfig.appTransparentNavBar`）。
     */
    @CheckResult
    @Suppress("UNUSED_PARAMETER")
    fun transparentNavBar(context: Context): Boolean = appThemeColors().transparentNavBar
}
