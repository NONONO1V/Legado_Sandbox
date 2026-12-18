package io.legado.app.ui.theme

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.legado.app.constant.EventBus
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ThemeConfig
import io.legado.app.lib.theme.ThemeStateStore
import io.legado.app.lib.theme.transparentNavBar
import io.legado.app.utils.eventObservable

data class PageTopBarColors(
    val containerColor: Color,
    val contentColor: Color,
)

/**
 * 当前主题是否铺了壁纸。
 *
 * 与实际绘制壁纸同源（都读 [ThemeConfig.resolveBgImagePath]）：主题包给了一张背景图，
 * 顶栏/底栏就不该再铺一层实底色把壁纸挡住。
 */
fun hasWallpaper(context: Context): Boolean = ThemeConfig.resolveBgImagePath(context) != null

/**
 * Compose 侧顶栏配色。
 *
 * 顶栏外观：**底色与页面同色**（整页一色，靠底部 1dp 分隔线分界），
 * 不再有用户可配的顶栏配置包（样式 / 颜色 / 壁纸 / 圆角那套已移除），也不再投任何投影。
 * View 侧 `TitleBar` 的落地见 `io.legado.app.ui.widget.TitleBarConfig`，两边同一口径。
 *
 * 保留的可变项：
 * - **沉浸**（透明导航栏）：顶栏整体透明；
 * - [transparentWhenWallpaper]：主题铺了壁纸时顶栏完全透明——壁纸本来就是
 *   这几页的背景，再铺一层同色底会把壁纸上半截挡住。主界面各 tab 都传 true；
 *   阅读菜单等"菜单自己的顶栏"不传，仍按同色底画。
 */
@Composable
fun pageTopBarColors(
    transparentWhenWallpaper: Boolean = false,
    /**
     * 顶栏取比页面深一档的表面色，直接用 M3 原生角色色 `surfaceContainer`，
     * 与下方内容区拉开层次。主界面各 tab 用；普通二级页保持默认 false（与页面同色）。
     * 壁纸 / 沉浸下仍透明，不铺实底挡住壁纸。
     */
    elevated: Boolean = false,
): PageTopBarColors {
    rememberTopBarVersion()
    val context = LocalContext.current
    val transparentNavBar = context.transparentNavBar
    // 壁纸优先：铺了壁纸就整体透明，避免实底色把壁纸上半截挡住
    val wallpaperTransparent = transparentWhenWallpaper && hasWallpaper(context)
    // 沉浸（透明导航栏）下顶栏整体透明，取 0；否则一律实色
    val alphaPercent = if (transparentNavBar || wallpaperTransparent) 0 else 100
    // 顶栏字体与图标统一跟随 M3 角色色 onBackground，
    // 与主题编辑器里设置的 主要文字 一致：不再按窗口亮度算黑白，
    // 否则主题里设的主要文字颜色在顶栏不生效（2026-10-16 反馈：顶栏字体不变主要文字色）。
    val contentColor = MaterialTheme.colorScheme.onBackground
    // elevated 时取 M3 原生 surfaceContainer（深一档，#EEEEEC），否则与页面同色。
    // 不用 surfaceVariant（#E2E3E1），比 surfaceContainer 深得多，
    // 与设计稿「深一档」对不上；主题里现成的角色色没有理由绕道语义槽位去取。
    val surface = if (elevated) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.background
    return PageTopBarColors(
        containerColor = surface.copy(alpha = alphaPercent / 100f),
        contentColor = contentColor,
    )
}

@Composable
fun PageTopBarContainer(
    colors: PageTopBarColors,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier = modifier.pageTopBarBackground(colors)) {
        content()
    }
}

/**
 * 顶栏容器：只把底色铺满整行，不画任何投影。
 *
 * 顶栏与页面同色，靠底部 1dp 分隔线与内容分界（见顶栏组件的 `showDivider`）。
 * 早期用 `Modifier.shadow(..., clip = false)` 四面投影，主界面分页左右滑动到一半时，
 * 相邻两页顶栏的侧阴影会在页面交界处叠成一条竖直暗线；后来改成只画底边的渐隐底影，
 * 观感仍不理想，故投影链路连同「导航栏阴影」设置项一并移除，这里保持纯底色。
 */
@Composable
fun Modifier.pageTopBarBackground(colors: PageTopBarColors): Modifier = this
    .fillMaxWidth()
    .background(colors.containerColor)

/**
 * 顶栏配色版本号：日夜切换与主题色板变化都要让顶栏重算。
 *
 * 日夜切换经 `EventBus.TOP_BAR_CHANGED` 通知（`ApplicationThemeManager.apply` 等处发送）；
 * 主题色板变化走 `ThemeStateStore.version`（`ThemeConfig.applyTheme` 广播）——
 * 过去只有 TOP_BAR_CHANGED 会触发，色板已换而事件未到的一瞬间顶栏会停在旧配色。
 */
@Composable
private fun rememberTopBarVersion(): Int {
    val lifecycleOwner = LocalLifecycleOwner.current
    var version by remember { mutableStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = Observer<Boolean> { isNightMode ->
            if (isNightMode == AppConfig.isNightTheme) {
                version += 1
            }
        }
        val observable = eventObservable<Boolean>(EventBus.TOP_BAR_CHANGED)
        observable.observe(lifecycleOwner, observer)
        onDispose {
            observable.removeObserver(observer)
        }
    }
    return version + ThemeStateStore.version
}

/**
 * 卡片容器色。
 *
 * 改走 M3 角色色 surfaceContainerLow（见该文件说明）：默认由色板推导的取值与原来的
 * `surfaceVariant` **完全相同**，视觉零变化，但链路已接通——外部主题灌进来后这里会跟着变。
 *
 * 其余 `pageXxx()` 仍读色板：它们带"按背景亮度做 lerp"的推导逻辑，
 * 推导规则已随迁移收敛到 M3 角色色，各页直接读对应角色。
 */
@Composable
fun pageCardContainerColor(): Color = MaterialTheme.colorScheme.surfaceContainerLow

@Composable
fun pageCardElevatedContainerColor(): Color = MaterialTheme.colorScheme.surfaceContainerHigh

/**
 * 分组面板容器色（设置类页面的成组卡片）。
 *
 * 与首页模块卡片 `GlassCard` 的默认容器色取同一口径：半透明 `surfaceVariant`，
 * 让壁纸透出来——设置页与首页都是"壁纸上的卡片"，透明度不一致会显得两套观感。
 * 暗色下不做加亮：首页那套同样只调 alpha，保持一致才能"像首页一样"。
 */
@Composable
fun pagePanelContainerColor(): Color = MaterialTheme.colorScheme.surfaceContainerLow

@Composable
fun pageHeaderContainerColor(): Color = MaterialTheme.colorScheme.surfaceVariant

@Composable
fun pageSecondaryTextColor(): Color = MaterialTheme.colorScheme.onSurfaceVariant

@Composable
fun pageAccentColor(): Color = MaterialTheme.colorScheme.primary

@Composable
fun pageSurfaceVariantColor(): Color = MaterialTheme.colorScheme.surfaceVariant

@Composable
fun pageMutedIconTint(): Color = MaterialTheme.colorScheme.onSurfaceVariant

/**
 * 顶栏容器颜色（向后兼容）。
 *
 * 顶栏与页面同色，靠底部 1dp 分隔线分界——不再是主色实心块，
 * 所以这里取的是槽位的 background，不是 secondary。
 */
@Composable
fun pageTopBarContainerColor(): Color = MaterialTheme.colorScheme.background

// ==================== 页面级语义色（交通灯档） ====================
// success / warning / info / special 是 M3 无对应角色的独立语义色 → 按背景明暗各存一档
// （2026-11-07 接通槽位）：浅色底全部 ≥4.83:1，深色底 ≥7.59:1。
// 页面（网址记录徽标、下载管理状态、调试工具结果等）一律从这里取，
// 禁止 Composable 体内写 Color(0xFF...)。改配色只动槽位，这一层不用动。
// 危险 / 错误态用 error 作前景，**不是**以 error 作按钮底色——后者深色下对比不足，
// 深色主题下当文字用只有 2.1:1；弱化 / 未知态用 onSurfaceVariant。

/** 成功 / 通过：2xx 响应、下载完成、测试通过 */
@Composable
fun pageSuccessColor(): Color = semanticColor(SuccessLight, SuccessDark)

/** 警告：4xx 响应、PUT 等变更类请求、降级状态 */
@Composable
fun pageWarningColor(): Color = semanticColor(WarningLight, WarningDark)

/** 信息 / 常规：GET 等安全方法、普通提示 */
@Composable
fun pageInfoColor(): Color = semanticColor(InfoLight, InfoDark)

/** 特殊分类：语义档覆盖不到的第四种区分色，当前唯一消费方是网址记录的 POST 方法徽标 */
@Composable
fun pageSpecialColor(): Color = semanticColor(SpecialLight, SpecialDark)

@Composable
private fun semanticColor(light: Color, dark: Color): Color =
    if (MaterialTheme.colorScheme.background.luminance() <= 0.5f) dark else light

private val SuccessLight = Color(0xFF15803D)
private val SuccessDark = Color(0xFF22C55E)
private val WarningLight = Color(0xFFB45309)
private val WarningDark = Color(0xFFF59E0B)
private val InfoLight = Color(0xFF2563EB)
private val InfoDark = Color(0xFF60A5FA)
private val SpecialLight = Color(0xFF9333EA)
private val SpecialDark = Color(0xFFC084FC)
