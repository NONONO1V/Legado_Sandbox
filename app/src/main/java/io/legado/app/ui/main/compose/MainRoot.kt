@file:OptIn(ExperimentalHazeApi::class, ExperimentalMaterial3WindowSizeClassApi::class)

package io.legado.app.ui.main.compose

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeState
import io.legado.app.help.config.NavigationBarConfig
import io.legado.app.ui.main.LocalBottomBarPadding
import io.legado.app.ui.main.LocalMainHost
import io.legado.app.ui.main.MainHost
import io.legado.app.ui.main.MainBottomBar
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.widget.components.navigationBarBottomInset

/** 底栏布局档位。prefs 里的字符串在宿主边界转换一次，Compose 侧只用类型。 */
enum class BottomBarLayout { Floating, Standard, Sidebar, Hide }

/** 底栏材质档位；`bottomBarHazeSpec` 按它穷尽取值，没有字符串 `else` 兜底。 */
enum class BottomBarEffect { Solid, Frosted, Glass, GlassTexture }

/** prefs 字符串 → 枚举的唯一转换点；脏值回落标准档。 */
internal fun String.asBottomBarLayout(): BottomBarLayout = when (this) {
    NavigationBarConfig.LAYOUT_FLOATING -> BottomBarLayout.Floating
    NavigationBarConfig.LAYOUT_SIDEBAR -> BottomBarLayout.Sidebar
    NavigationBarConfig.LAYOUT_HIDE -> BottomBarLayout.Hide
    else -> BottomBarLayout.Standard
}

/** prefs 字符串 → 枚举的唯一转换点；脏值回落实色档。 */
internal fun String.asBottomBarEffect(): BottomBarEffect = when (this) {
    NavigationBarConfig.EFFECT_FROSTED -> BottomBarEffect.Frosted
    NavigationBarConfig.EFFECT_GLASS -> BottomBarEffect.Glass
    NavigationBarConfig.EFFECT_GLASS_TEXTURE -> BottomBarEffect.GlassTexture
    else -> BottomBarEffect.Solid
}

/**
 * 底栏外观，由 `MainActivity` 下发。
 *
 * 只放「形态」与「颜色」，不放 Drawable / View：全部渲染都在这一棵 composition 里。
 */
@Immutable
data class MainBottomBarAppearance(
    val layoutMode: BottomBarLayout,
    val effectMode: BottomBarEffect,
    /** `NavigationBarConfig.resolveBottomColor` 的结果，无底色预设为全透明 */
    val backgroundColor: Color,
    /** 主题纯色底，供 Haze 的 fallback scrim 与墨水屏平面使用 */
    val solidSurface: Color,
    val isLight: Boolean,
    val isEInk: Boolean,
) {
    companion object {
        val Initial = MainBottomBarAppearance(
            layoutMode = BottomBarLayout.Standard,
            effectMode = BottomBarEffect.Solid,
            backgroundColor = Color.Transparent,
            solidSurface = Color.Transparent,
            isLight = true,
            isEInk = false,
        )
    }
}

/**
 * M3 `ShortNavigationBar` 的内容高度（64dp，Material3 `NavigationBarTokens.ContainerHeight`）。
 * 壳层按这个值派生高度；用字面值而不引内部 token，避免依赖实验 API。
 */
private val NavigationBarContainerHeight = 64.dp

/** 悬浮档胶囊的左右留白：比标准档的 16dp 略宽，让全圆角收口有呼吸感。 */
private val FloatingBarHorizontalMargin = 20.dp

/** 悬浮胶囊与屏幕底缘的基准间距；无系统导航条时取 TiebaLite 同款的 16dp，有导航条时收为 4dp。 */
private val FloatingBarScreenOffset = 16.dp
private val FloatingBarScreenOffsetWithInset = 4.dp

/** 底栏的几何形态。一次派生同时供内容避让与底栏自身布局使用，无需测量后再回写状态。 */
@Immutable
private data class BottomBarGeometry(
    val horizontalMargin: Dp,
    val bottomMargin: Dp,
    val height: Dp,
    val shape: Shape,
    val contentHorizontalPadding: Dp,
    val contentBottomPadding: Dp,
) {
    /** 内容需要让出的总高度 */
    val occupiedHeight: Dp get() = height + bottomMargin
}

@Composable
private fun rememberBottomBarGeometry(layout: BottomBarLayout): BottomBarGeometry? {
    val navInset = navigationBarBottomInset
    return remember(layout, navInset) {
        // 悬浮档胶囊与屏幕底缘的间距，也是标准档内容区底部留出的同值间距
        val screenOffset = if (navInset > 0.dp) FloatingBarScreenOffsetWithInset else FloatingBarScreenOffset
        when (layout) {
            BottomBarLayout.Hide -> null
            // 悬浮档：20dp 左右边距、距底 16dp（有系统导航条时 4dp + inset）、
            // 64dp 高全圆角胶囊（对齐参考图的 pill 外形）。
            // 标准档贴底全宽，但在底部留出与悬浮档完全相同的 screenOffset（contentBottomPadding），
            // 两档的 64dp 内容区因此落在同一高度，切换档位时图标与标签位置重合、不跳动。
            // 标准档的导航条 inset 留在 Haze 壳内，ShortNavigationBar 只占顶部 64dp 绘制，
            // 底部留白与 inset 区域仍由玻璃材质覆盖。
            BottomBarLayout.Floating -> BottomBarGeometry(
                horizontalMargin = FloatingBarHorizontalMargin,
                bottomMargin = navInset + screenOffset,
                height = NavigationBarContainerHeight,
                shape = CircleShape,
                contentHorizontalPadding = 0.dp,
                contentBottomPadding = 0.dp,
            )

            BottomBarLayout.Standard -> BottomBarGeometry(
                horizontalMargin = 0.dp,
                bottomMargin = 0.dp,
                height = NavigationBarContainerHeight + navInset + screenOffset,
                shape = RectangleShape,
                contentHorizontalPadding = 0.dp,
                contentBottomPadding = screenOffset,
            )

            BottomBarLayout.Sidebar -> BottomBarGeometry(
                horizontalMargin = 0.dp,
                bottomMargin = 0.dp,
                height = NavigationBarContainerHeight,
                shape = RectangleShape,
                contentHorizontalPadding = 0.dp,
                contentBottomPadding = 0.dp,
            )
        }
    }
}

/**
 * 主界面的**唯一 composition 根**。
 *
 * 壁纸与 5 个 Tab 一起放进 [BottomBarHazeSource]，底栏材质层作为后绘制的同级节点
 * 挂 `hazeBlur`：source 与 surface 在同一棵 composition 里共享 [HazeState]，
 * 不需要跨树坐标换算，壁纸也只画一份。收敛成单 ComposeView 正是为了消掉
 * 「View 层壁纸采不进 Haze」这个采样盲区。
 *
 * 底栏高度由 [rememberBottomBarGeometry] 一次派生，通过 [LocalBottomBarPadding]
 * 声明式下发给各页；不再测量像素后回写全局状态。
 *
 * 窗口层由 `BaseComposeActivity` 按 `drawWallpaperOnDecorView` 开关统一只设不透明纯色兜底
 * （不能置 null，否则硬件渲染局部重绘会残留上一帧）；本页开关为 false，壁纸不重复绘制，
 * 兜底色又被全屏 Compose 根完全覆盖，正常路径下不可见。
 *
 * 日夜切换的交叉淡化也在这棵树里：起点层叠在 hazeSource 内按 progress 淡出，底栏底色
 * 同步 lerp，两者共用 [rememberMainThemeFade] 给的一个进度。
 */
@Composable
fun MainRoot(
    host: MainHost,
    initialPage: Int,
    onPageSettled: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Snackbar 状态在主壳根创建，五个 tab 共用一条队列（见 LocalSnackbarHostState）。
    val snackbarHostState = remember { SnackbarHostState() }
    CompositionLocalProvider(
        LocalMainHost provides host,
        LocalSnackbarHostState provides snackbarHostState,
    ) {
        MainRootContent(initialPage, onPageSettled, modifier)
    }
}

/** 实际绘制层：宿主能力一律从 [LocalMainHost] 读，不再逐层传参。 */
@Composable
private fun MainRootContent(
    initialPage: Int,
    onPageSettled: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val host = LocalMainHost.current
    val hazeState = rememberBottomBarHazeState()
    // 日夜切换会清任务重建窗口，新 composition 没有旧值；起点由 ThemeTransition 发布，
    // 页面背景与底栏共用这一个 progress
    val fade = rememberMainThemeFade()
    val progress = fade?.progress ?: 1f
    // 抽屉状态提到整个主壳根：顶栏汉堡与宽屏 Rail 的汉堡共用同一个抽屉。
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    // 宽屏判定：Compact 用底部 NavigationBar，Medium/Expanded 用左侧 NavigationRail。
    val activity = LocalContext.current.findActivity()
    val widthClass = calculateWindowSizeClass(activity).widthSizeClass
    val useRail = widthClass != WindowWidthSizeClass.Compact
    LegadoTheme {
        val baseAppearance = host.bottomBarAppearance
        val fadeBarColor = fade?.startBarColor
        val appearance = if (fadeBarColor != null && progress < 1f) {
            baseAppearance.copy(
                backgroundColor = lerp(fadeBarColor, baseAppearance.backgroundColor, progress),
            )
        } else {
            baseAppearance
        }
        // Rail 档不画底部栏层，几何只服务窄屏；底部避让量在宽屏归零（Rail 靠 Row 占位而非覆盖）。
        val geometry = rememberBottomBarGeometry(appearance.layoutMode)
        val bottomPadding = if (useRail) 0.dp else (geometry?.occupiedHeight ?: 0.dp)

        CompositionLocalProvider(
            LocalDrawerState provides drawerState,
            LocalUseNavigationRail provides useRail,
        ) {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = { MainDrawerContent() },
            ) {
                Box(modifier.fillMaxSize()) {
                    BottomBarHazeSource(hazeState, Modifier.fillMaxSize()) {
                        val wallpaper = host.mainWallpaper
                        if (wallpaper != null) {
                            Image(
                                painter = wallpaper.rememberPainter(),
                                contentDescription = null,
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            // 无壁纸时给纯色实底：采样源透明会让模糊/降级都退化成「玻璃不显示」
                            Box(Modifier.fillMaxSize().background(host.mainSolidBackground))
                        }
                        // 宽屏用 Row 给 Rail 留位（占位而非覆盖，页面内容宽度自然收窄）；
                        // 窄屏保留原结构，BottomBarHazeSource 的采样区覆盖整屏。
                        if (useRail) {
                            Row(Modifier.fillMaxSize()) {
                                MainNavRail(
                                    state = host.bottomBarState.copy(
                                        selectedId = host.navState.selectedMenuId,
                                    ),
                                    onSelect = { item -> host.onNavItemSelected(item.menuId) },
                                    onReselect = { item -> host.onNavItemReselected(item.menuId) },
                                    modifier = Modifier.fillMaxHeight(),
                                )
                                CompositionLocalProvider(LocalBottomBarPadding provides bottomPadding) {
                                    MainScreen(
                                        initialPage = initialPage,
                                        onPageSettled = onPageSettled,
                                        modifier = Modifier.weight(1f).fillMaxHeight(),
                                    )
                                }
                            }
                        } else {
                            CompositionLocalProvider(LocalBottomBarPadding provides bottomPadding) {
                                MainScreen(
                                    initialPage = initialPage,
                                    onPageSettled = onPageSettled,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                        // 起点层放在 hazeSource 内：过渡期间底栏玻璃采到的也是这份混合结果
                        if (fade != null && progress < 1f) {
                            MainThemeFadeOverlay(fade, Modifier.fillMaxSize())
                        }
                    }
                    // Rail 档不画底部栏层（左侧导航已占位）；窄屏保留 Haze / 日夜淡化 / 外观档位。
                    if (!useRail) {
                        MainBottomBarLayer(
                            hazeState = hazeState,
                            appearance = appearance,
                            geometry = geometry,
                        )
                    }
                    // Snackbar 画在底栏之上：bottomPadding 是底栏让位高度（宽屏 Rail 档为 0），
                    // 避免 Snackbar 被悬浮/标准底栏盖住。五个 tab 共用这一个宿主。
                    MainSnackbarHost(
                        bottomPadding = bottomPadding,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                    // 宿主启动流程的弹窗也挂在这棵 composition 里：状态由 MainHost 下发，
                    // 不再从 Activity 里命令式 inflate View 弹窗
                    MainHostDialogs(dialog = host.hostDialog)
                }
            }
        }
    }
}

/**
 * 底栏形态层：几何参数由 [rememberBottomBarGeometry] 派生，这里只用 `Modifier` 链画出来。
 * 实色档与墨水屏不挂 `hazeBlur`，悬浮且有底色时加一层统一 elevation。
 */
@Composable
private fun BoxScope.MainBottomBarLayer(
    hazeState: HazeState,
    appearance: MainBottomBarAppearance,
    geometry: BottomBarGeometry?,
) {
    val geo = geometry ?: return
    val host = LocalMainHost.current
    val floating = appearance.layoutMode == BottomBarLayout.Floating
    // 悬浮胶囊对齐 TiebaLite：统一 1dp 轻阴影，不再用 12dp 的大投影
    val shadowElevation: Dp = if (floating && !appearance.isEInk) 1.dp else 0.dp

    val spec = bottomBarHazeSpec(appearance.effectMode, appearance.solidSurface, appearance.isLight)
    val useSolid = !spec.enabled || appearance.isEInk

    Box(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .padding(
                start = geo.horizontalMargin,
                end = geo.horizontalMargin,
                bottom = geo.bottomMargin,
            )
            .height(geo.height)
            .then(
                if (shadowElevation > 0.dp) {
                    Modifier.shadow(
                        elevation = shadowElevation,
                        shape = geo.shape,
                        ambientColor = Color.Black,
                        spotColor = Color.Black,
                    )
                } else {
                    Modifier
                },
            ),
    ) {
        BottomBarHazeSurface(
            state = hazeState,
            spec = spec,
            shape = geo.shape,
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (useSolid) {
                            Modifier.background(
                                if (appearance.isEInk) appearance.solidSurface else appearance.backgroundColor,
                            )
                        } else {
                            Modifier
                        },
                    )
                    .padding(
                        start = geo.contentHorizontalPadding,
                        end = geo.contentHorizontalPadding,
                        bottom = geo.contentBottomPadding,
                    ),
            ) {
                if (appearance.isEInk) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(EInkDivider)
                            .align(Alignment.TopCenter),
                    )
                }
                // 不要给 MainBottomBar 传 fillMaxWidth：ShortNavigationBar 的 EqualWeight
                // 测量策略用 constraints.constrain(fixed(itemWidth)) 算子项宽度。外层 Box
                // 本身给的是松约束（minWidth = 0），但调用方挂上的 fillMaxWidth 会把栏自身
                // 的约束收紧成 minWidth == maxWidth == 栏宽，Surface 又以 propagateMinConstraints
                // 把 minWidth 透传给内部 Layout；minWidth 会把每个子项撑回整条栏宽，
                // 其余项被挤出裁剪区，表现为底栏只显示第一个。这里不传宽度 modifier，
                // 栏宽由 ShortNavigationBar 自己按 maxWidth 撑满。
                MainBottomBar(
                    state = host.bottomBarState.copy(selectedId = host.navState.selectedMenuId),
                    onSelect = { item -> host.onNavItemSelected(item.menuId) },
                    onReselect = { item -> host.onNavItemReselected(item.menuId) },
                    // 只定高、不定宽：宽度仍由 ShortNavigationBar 按 maxWidth 撑满
                    modifier = Modifier.height(NavigationBarContainerHeight),
                )
            }
        }
    }
}

/** 墨水屏顶部 1px 分隔线 */
private val EInkDivider = Color(0xFFBDBDBD)

/**
 * 从 Compose 的 Context 里取宿主 Activity。
 *
 * `calculateWindowSizeClass` 需要 Activity 而非普通 Context；ComposeView 挂在一棵
 * ContextWrapper 链上，逐层剥到 Activity 为止。主壳必然在 Activity 内，取不到就直接失败。
 */
private tailrec fun Context.findActivity(): Activity = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> error("MainRoot 必须挂在 Activity 上下文中")
}
