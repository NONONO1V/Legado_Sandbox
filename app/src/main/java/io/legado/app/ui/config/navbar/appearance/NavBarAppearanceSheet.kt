@file:OptIn(ExperimentalHazeApi::class)

package io.legado.app.ui.config.navbar.appearance

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import io.legado.app.R
import io.legado.app.help.config.NavigationBarConfig
import io.legado.app.ui.theme.MsIcons
import io.legado.app.ui.widget.components.M3Sheet
import androidx.compose.material3.ripple
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.CardDefaults

/**
 * 一种「底栏形态」= 布局 + 效果 的组合。
 *
 * 与「底栏外观」逐项对应：关闭 / 经典固定 / 固定磨砂 / 悬浮 / 悬浮磨砂 /
 * 通透玻璃 / 玻璃质感。只存两个既有字段（layoutMode、effectMode），
 * 不新增一套"形态"概念——渲染层按这两个字段派生几何与材质。
 */
data class NavBarPreset(
    val layoutMode: String,
    val effectMode: String,
    @StringRes val titleRes: Int,
    @StringRes val summaryRes: Int,
) {
    val hidden: Boolean get() = layoutMode == NavigationBarConfig.LAYOUT_HIDE
    val floating: Boolean get() = layoutMode == NavigationBarConfig.LAYOUT_FLOATING
}

/** 页面状态：只带"当前生效的形态" */
data class NavBarAppearanceState(
    val layoutMode: String = NavigationBarConfig.LAYOUT_FLOATING,
    val effectMode: String = NavigationBarConfig.EFFECT_GLASS,
) {
    fun matches(preset: NavBarPreset): Boolean = layoutMode == preset.layoutMode && effectMode == preset.effectMode
}

/**
 * 7 个预设。
 *
 * 每条注释里的「有/无底色」指 [NavigationBarConfig.hasBackground]——它是**派生属性**
 * （`layoutMode == STANDARD || effectMode == SOLID`），不在本数据类里声明，
 * [NavigationBarConfig.backgroundOpacity] 再由它推导。所以选预设只需写这两个字段。
 *
 * 材质档位由渲染层按 effectMode 派生：磨砂 26dp / 玻璃质感 18dp / 通透玻璃 12dp
 * 模糊半径，越靠后越透；这里不存任何强度数值。
 */
val navBarPresets: List<NavBarPreset> = listOf(
    NavBarPreset(
        NavigationBarConfig.LAYOUT_HIDE,
        NavigationBarConfig.EFFECT_SOLID,
        R.string.nav_bar_preset_off,
        R.string.nav_bar_preset_off_s,
        // 没有底栏可画：按纯色口径派生成「有底色」，但没有任何渲染目标
    ),
    NavBarPreset(
        NavigationBarConfig.LAYOUT_STANDARD,
        NavigationBarConfig.EFFECT_SOLID,
        R.string.nav_bar_preset_classic,
        R.string.nav_bar_preset_classic_s,
        // 有底色：贴页面背景的纯色实底，无模糊
    ),
    NavBarPreset(
        NavigationBarConfig.LAYOUT_STANDARD,
        NavigationBarConfig.EFFECT_FROSTED,
        R.string.nav_bar_preset_classic_frosted,
        R.string.nav_bar_preset_classic_frosted_s,
        // 有底色：在纯色实底之上叠磨砂模糊
    ),
    NavBarPreset(
        NavigationBarConfig.LAYOUT_FLOATING,
        NavigationBarConfig.EFFECT_SOLID,
        R.string.nav_bar_preset_floating,
        R.string.nav_bar_preset_floating_s,
        // 有底色：悬浮形态但仍是纯色实底（effectMode 是 SOLID）
    ),
    NavBarPreset(
        NavigationBarConfig.LAYOUT_FLOATING,
        NavigationBarConfig.EFFECT_FROSTED,
        R.string.nav_bar_preset_floating_frosted,
        R.string.nav_bar_preset_floating_frosted_s,
        // 无底色：观感只由磨砂材质提供，模糊半径 26dp
    ),
    NavBarPreset(
        NavigationBarConfig.LAYOUT_FLOATING,
        NavigationBarConfig.EFFECT_GLASS,
        R.string.nav_bar_preset_clear_glass,
        R.string.nav_bar_preset_clear_glass_s,
        // 无底色：最轻的模糊与色调，通透度最高（12dp）
    ),
    NavBarPreset(
        NavigationBarConfig.LAYOUT_FLOATING,
        NavigationBarConfig.EFFECT_GLASS_TEXTURE,
        R.string.nav_bar_preset_glass_texture,
        R.string.nav_bar_preset_glass_texture_s,
        // 无底色：模糊与色调介于前两档之间（18dp）
    ),
)

/**
 * 「底栏外观」底部抽屉。
 *
 * 顶栏 + 一行「显示文字标签」开关 + 7 张形态卡（每张带一个底栏缩略图）。
 * 只做展示与配置读写；渲染由 [NavigationBarConfig] 与 `MainRoot` 按这两个字段派生，
 * 所以旧配置与自定义图标都照旧生效。
 *
 * ## 为什么是抽屉而不是全屏页
 *
 * 原先是独立 Activity（`NavBarAppearanceActivity`，已删），从主题设置页另起一屏。
 * 这份内容是「挑一个外观」——一次性、有明确终点，弹层比整页更贴合，也省掉一次页面跳转。
 *
 * ## 两个必须注意的实现约束
 *
 * 1. **状态在这里自持**。弹层没有 Activity 可依附，原先挂在宿主上的 `state` 改成
 *    `remember` + 回读，每次写配置后重新读一次（存盘与应用都会改底栏渲染，回读的才是真值）。
 * 2. **内容区必须自己滚**。[M3Sheet] 基于原生 `ModalBottomSheet`，内容区只是普通 `Column`，
 *    不自带滚动；外层又用 `fillMaxHeight(maxHeightFraction)` 把高度锁在
 *    [AppDimens.PANEL_MAX_HEIGHT_FRACTION]（80%）
 *    屏高，7 张卡超出后若不给内容加 `verticalScroll` 就会被裁剪、翻不动。这里用普通
 *    `Column + verticalScroll`（不是 `LazyColumn`——无限高度套 LazyColumn 才会在测量阶段崩）。
 *
 * 逐项图标设置仍走独立页 `NavBarIconActivity`（本页旧「更多设置」入口已随全屏页一起删）。
 */
@Composable
fun NavBarAppearanceSheet(
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    // 初值给默认形态，真正的配置在下面异步回填。同步读会卡住首帧：
    // NavigationBarConfig.activeConfig() 内部要读 SharedPreferences，首次还走一遍 GSON 解析。
    var state by remember { mutableStateOf(NavBarAppearanceState()) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        state = withContext(Dispatchers.IO) { readNavBarAppearanceState(context) }
        loaded = true
    }

    // 7 张卡超出一屏，按全局上限锁到 80% 屏高并在面板内滚动。
    // 上限统一走 AppDimens.PANEL_MAX_HEIGHT_FRACTION（2026-12-16 从 60% 放宽到 80%），
    // 本页不再单独设局部常量。
    M3Sheet(
        show = true,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.nav_bar_appearance),
        maxHeightFraction = AppDimens.PANEL_MAX_HEIGHT_FRACTION,
    ) {
        // 内容区左右没有内边距（只有标题行有），这里补齐并与标题行的 lg 对齐。
        // 外壳 M3Sheet 已按 maxHeightFraction 把高度锁在 80% 屏高，这里给普通 Column
        // 加 verticalScroll 才能在有限高度内翻动 7 张卡（原生 ModalBottomSheet 不自带滚动）。
        Column(
            modifier = Modifier
                // 底部补 xl：M3Sheet 的内容容器没有底部内边距，滚到末张卡时卡片会直接
                // 贴住弹层底边，留出与全屏页（编辑配色等）一致的收尾留白。
                .padding(start = AppSpacing.lg, end = AppSpacing.lg, bottom = AppSpacing.xl)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
            Text(
                text = stringResource(R.string.nav_bar_appearance_summary),
                style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                modifier = Modifier.padding(top = AppSpacing.xs),
            )
            // 配置回填完成前不画卡片：否则会先闪一份默认形态（通透玻璃）再跳到真实值。
            // 标题与说明行已经在上面画出来了，所以这里不会看到空白弹层。
            if (loaded) {
                navBarPresets.forEach { preset ->
                    NavBarPresetCard(
                        preset = preset,
                        selected = state.matches(preset),
                        // 底栏图标已删，文字标签常显
                        showLabels = true,
                        onClick = {
                            updateNavBarAppearance(context) {
                                layoutMode = preset.layoutMode
                                effectMode = preset.effectMode
                            }
                            // 存盘已同步落盘，这里回读只是拿真值，重解析一次代价可接受
                            state = readNavBarAppearanceState(context)
                        },
                    )
                }
            }
        }
    }
}

/** 读当前生效的底栏配置（只有一份，不分日夜） */
private fun readNavBarAppearanceState(context: Context): NavBarAppearanceState {
    val config = NavigationBarConfig.activeConfig(context)
    return NavBarAppearanceState(
        layoutMode = config.layoutMode,
        effectMode = config.effectMode,
    )
}

/**
 * 修改当前生效的那份底栏配置（只有一份、不分日夜）：存盘 + 应用。
 *
 * 不在这里回读——调用方拿到的是 [NavBarAppearanceState]，回读要连它一起刷新，
 * 拆成两步比在这里偷偷改状态更直白。
 */
private fun updateNavBarAppearance(
    context: Context,
    block: NavigationBarConfig.() -> Unit,
) {
    val updated = NavigationBarConfig.activeConfig(context).copySelf().apply {
        block()
        updatedAt = System.currentTimeMillis()
    }
    NavigationBarConfig.applyConfig(context, updated)
}

/**
 * 一张形态卡：底栏缩略图 + 名称 + 说明，选中项用 M3 [RadioButton]。
 *
 * 用 M3 [OutlinedCard] 让 7 个选项各自成卡、彼此分开；单选语义交给原生 [RadioButton]：
 * 选中态、按压 ripple 与对勾动画都由 M3 提供，不再自绘圆底对勾或主色描边，
 * 靠 RadioButton 的选中圆点区分，符合 M3 单选列表的规范观感。
 *
 * 整张卡片仍是点击热区（缩略图与标题行都可点），RadioButton 复用同一个 [onClick]，
 * 两者指向同一动作，不会出现两个选中态打架。
 */
@Composable
private fun NavBarPresetCard(
    preset: NavBarPreset,
    selected: Boolean,
    showLabels: Boolean,
    onClick: () -> Unit,
) {
    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = onClick,
            ),
        // 抽屉背景是 surfaceContainerLow，卡片提高一档到 surfaceContainer 才能拉开层级
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(modifier = Modifier.padding(AppSpacing.md)) {
            if (preset.hidden) {
                // 「关闭底栏」没有底栏可预览：左侧 eye-off 图标垂直居中，右侧一列标题 + 说明
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(imageVector = MsIcons.VisibilityOff, contentDescription = null, modifier = Modifier.padding(end = AppSpacing.sm).size(AppIcons.md), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(preset.titleRes),
                            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(preset.summaryRes),
                            style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    RadioButton(selected = selected, onClick = onClick)
                }
            } else {
                NavBarPresetPreview(preset = preset, showLabels = showLabels)
                Spacer(modifier = Modifier.height(AppSpacing.sm))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(preset.titleRes),
                        style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    RadioButton(selected = selected, onClick = onClick)
                }
                Text(
                    text = stringResource(preset.summaryRes),
                    style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 缩略图里三档材质的示意参数（与真实档位 `bottomBarHazeSpec` 同序：磨砂最糊、通透最清、质感居中） */
private data class PreviewHazeMaterial(
    val blurRadius: Dp,
    val tintAlpha: Float,
    val fallbackAlpha: Float,
    val noiseFactor: Float,
)

private val PreviewNeutralDark = Color(0xFF16181C)

/**
 * 非实色档的缩略图材质参数。
 *
 * 真实渲染参数见 `ui/main/compose/BottomBarHaze.kt` 的 `bottomBarHazeSpec`（模糊 26 / 12 / 18dp，
 * 色调 0.20 / 0.10 / 0.15，噪点 0.14 / 0.06 / 0.10）。缩略图只有 100dp 高，照搬时三档肉眼
 * 几乎分不出，所以这里适当拉开模糊与色调差距，fallback 透明度也按档位分开（旧系统没有真
 * 模糊时才用 fallback，真实底栏的 fallback 统一接近实底）；**仅用于挑外观时的示意**，真机
 * 观感以真实渲染参数为准。
 */
private fun previewHazeMaterial(effectMode: String): PreviewHazeMaterial? = when (effectMode) {
    NavigationBarConfig.EFFECT_FROSTED -> PreviewHazeMaterial(24.dp, 0.28f, 0.86f, 0.14f)
    NavigationBarConfig.EFFECT_GLASS -> PreviewHazeMaterial(6.dp, 0.08f, 0.24f, 0.03f)
    NavigationBarConfig.EFFECT_GLASS_TEXTURE -> PreviewHazeMaterial(14.dp, 0.16f, 0.56f, 0.12f)
    else -> null
}

/**
 * 底栏缩略图：按实际底栏的几何与条目外观等比呈现。
 *
 * 对齐 `MainRoot.rememberBottomBarGeometry` + `MainBottomBar`：
 * - 悬浮档左右 20dp 边距、底部 16dp 边距、64dp 高全圆角胶囊、1dp 阴影；
 *   标准档全宽直角、容器高 80dp（64dp 内容 + 底部 16dp 留白），两档 64dp 内容区
 *   落在同一高度，图标位置重合；
 * - 选中 indicator 为 56×32dp 全圆角胶囊，色用 secondaryContainer；图标 24dp、标签用
 *   M3 labelMedium 且常显，条目直接取 [NavigationBarConfig.items]；
 * - 缩略页底图（模拟书封与正文条）铺满预览区：实色档盖实底，磨砂 / 通透玻璃 / 玻璃质感
 *   三档用 Haze 对底图做真实采样（模糊、tint 与噪点，档位差异见 [previewHazeMaterial]），
 *   这样三种材质的区别在缩略图里能直接看出来。「关闭底栏」没有底栏可预览，由调用方
 *   [NavBarPresetCard] 单独处理（叉号放在标题左边）。
 */
@Composable
private fun NavBarPresetPreview(
    preset: NavBarPreset,
    showLabels: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val floating = preset.floating
    val barShape = if (floating) CircleShape else RectangleShape
    val material = remember(preset.effectMode) { previewHazeMaterial(preset.effectMode) }
    // 只有材质档需要采样底图；实色档不创建 HazeState，省掉无谓的图层捕获
    val hazeState = if (material != null) rememberHazeState() else null
    val neutral = if (scheme.surface.luminance() > 0.5f) Color.White else PreviewNeutralDark

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(100.dp)
            .clip(MaterialTheme.shapes.medium),
        contentAlignment = Alignment.BottomCenter,
    ) {
        NavBarPreviewPage(
            modifier = Modifier
                .matchParentSize()
                .then(if (hazeState != null) Modifier.hazeSource(hazeState) else Modifier),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (floating) 20.dp else 0.dp)
                .padding(bottom = if (floating) 16.dp else 0.dp)
                .height(if (floating) 64.dp else 80.dp)
                .then(
                    if (floating) {
                        Modifier.shadow(elevation = 1.dp, shape = barShape)
                    } else {
                        Modifier
                    },
                )
                .clip(barShape),
        ) {
            if (material != null && hazeState != null) {
                val style = rememberPreviewHazeStyle(material, neutral, scheme.surface)
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .hazeBlur(input = HazeInput.Sources(hazeState), style = style),
                )
            } else {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(scheme.surfaceContainerLow),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    // 标准档容器高 80dp，内容区只占顶部 64dp，与悬浮档的 64dp 内容区等高
                    .padding(bottom = if (floating) 0.dp else 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NavigationBarConfig.items.forEachIndexed { index, item ->
                    val active = index == 0
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (active) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 56.dp, height = 32.dp)
                                        .clip(CircleShape)
                                        .background(scheme.secondaryContainer),
                                )
                            }
                            NavItemAnimatedIcon(
                                key = item.key,
                                selected = active,
                                modifier = Modifier.size(24.dp),
                                tint = if (active) scheme.primary else scheme.onSurfaceVariant,
                            )
                        }
                        if (showLabels) {
                            Text(
                                text = stringResource(item.titleRes),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = if (active) scheme.primary else scheme.onSurfaceVariant,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 缩略图的页面底图：四块模拟书封 + 两条正文条，给模糊 / 通透差异提供可辨认的细节 */
@Composable
private fun NavBarPreviewPage(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Canvas(modifier = modifier) {
        drawRect(color = scheme.surfaceContainerLow)
        val w = size.width
        val h = size.height
        val coverRadius = CornerRadius(8.dp.toPx())
        val covers = listOf(
            Triple(0.04f, 0.74f, scheme.primary.copy(alpha = 0.40f)),
            Triple(0.27f, 0.66f, scheme.tertiary.copy(alpha = 0.44f)),
            Triple(0.50f, 0.70f, scheme.secondary.copy(alpha = 0.44f)),
            Triple(0.73f, 0.62f, scheme.error.copy(alpha = 0.32f)),
        )
        covers.forEach { (startX, heightFraction, color) ->
            drawRoundRect(
                color = color,
                topLeft = Offset(w * startX, h * 0.08f),
                size = Size(w * 0.19f, h * heightFraction),
                cornerRadius = coverRadius,
            )
        }
        val lineRadius = CornerRadius(2.dp.toPx())
        drawRoundRect(
            color = scheme.onSurface.copy(alpha = 0.42f),
            topLeft = Offset(w * 0.04f, h * 0.80f),
            size = Size(w * 0.34f, 3.dp.toPx()),
            cornerRadius = lineRadius,
        )
        drawRoundRect(
            color = scheme.onSurface.copy(alpha = 0.24f),
            topLeft = Offset(w * 0.04f, h * 0.89f),
            size = Size(w * 0.52f, 2.dp.toPx()),
            cornerRadius = lineRadius,
        )
    }
}

/** 缩略图材质样式；按需重建，避免每次重组新建 [HazeBlurStyle] 导致节点反复重解析 */
@Composable
private fun rememberPreviewHazeStyle(
    material: PreviewHazeMaterial,
    neutral: Color,
    surface: Color,
): HazeBlurStyle = remember(material, neutral, surface) {
    HazeBlurStyle {
        blurRadius(material.blurRadius)
        backgroundColor(Color.Transparent)
        colorEffects(listOf(HazeColorEffect.tint(neutral.copy(alpha = material.tintAlpha))))
        fallbackColorEffect(HazeColorEffect.tint(surface.copy(alpha = material.fallbackAlpha)))
        noiseFactor(material.noiseFactor)
        alpha(1f)
    }
}
