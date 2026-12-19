package io.legado.app.ui.config.navbar.appearance

import io.legado.app.ui.theme.appRadius
import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.help.config.NavigationBarConfig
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.SpaceDashboard
import androidx.compose.material.icons.outlined.VisibilityOff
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
    /** 与 [NavigationBarConfig.hasBackground] 同源：决定预览画实底还是半透明材质底 */
    val hasBackground: Boolean
        get() = layoutMode == NavigationBarConfig.LAYOUT_STANDARD ||
            effectMode == NavigationBarConfig.EFFECT_SOLID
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
                .padding(horizontal = AppSpacing.lg)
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
            .clip(RoundedCornerShape(appRadius()))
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
                    Icon(imageVector = Icons.Outlined.VisibilityOff, contentDescription = null, modifier = Modifier.padding(end = AppSpacing.sm).size(AppIcons.md), tint = MaterialTheme.colorScheme.onSurfaceVariant)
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

/**
 * 底栏缩略图：按实际底栏的几何与条目外观等比呈现。
 *
 * 对齐 `MainRoot.rememberBottomBarGeometry` + `MainBottomBar`：
 * - 悬浮档左右 20dp 边距、底部 10dp 边距、28dp 圆角；标准档全宽直角；两者内容高度均为
 *   M3 `NavigationBar` 的 80dp；
 * - 选中 indicator 为 56×32dp 胶囊，色用 secondaryContainer，圆角跟随 [appRadius] 并钳到
 *   半高，与真实底栏自绘的 indicator 同规格；
 * - 图标 24dp、标签用 M3 labelMedium 且常显，条目直接取 [NavigationBarConfig.items]。
 *
 * 有底色档画实底，无底色档画半透明底近似磨砂/玻璃的通透观感。「关闭底栏」没有底栏可预览，
 * 由调用方 [NavBarPresetCard] 单独处理（叉号放在标题左边）。
 */
@Composable
private fun NavBarPresetPreview(
    preset: NavBarPreset,
    showLabels: Boolean,
    modifier: Modifier = Modifier,
) {
    val floating = preset.floating
    val barShape = if (floating) RoundedCornerShape(28.dp) else RoundedCornerShape(0.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(100.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (floating) 20.dp else 0.dp)
                .then(if (floating) Modifier.padding(bottom = 10.dp) else Modifier)
                .height(80.dp)
                .then(
                    if (floating && preset.hasBackground) {
                        Modifier.shadow(elevation = 12.dp, shape = barShape)
                    } else {
                        Modifier
                    },
                )
                .clip(barShape)
                .background(
                    if (preset.hasBackground) {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.55f)
                    },
                ),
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
                                    .clip(RoundedCornerShape(minOf(appRadius(), 16.dp)))
                                    .background(MaterialTheme.colorScheme.secondaryContainer),
                            )
                        }
                        Icon(
                            imageVector = navItemIcon(item.key),
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                            tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (showLabels) {
                        Text(
                            text = stringResource(item.titleRes),
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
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

/**
 * 底栏条目的示意图标。
 *
 * 底栏没有自定义图标时一律画这里的 lucide 矢量：内置的 `ic_bottom_*` 双态素材已随
 * Compose 重写删除，`NavItem` 也不再持有图标资源——默认图标只有这一处定义，
 * 底栏、外观预览、图标设置页与图标库都从 [navItemIcon] 取，形状完全一致，
 * 着色则各按所在容器取主题色（预览卡片用 `MaterialTheme.colorScheme.primary` / `mutedForeground`）。
 *
 * key 有两套口径，都要认：底栏本体与外观预览走 [NavigationBarConfig.NavItem.key]（发现是
 * `discovery`），「底栏项目」弹窗走 `AppConfig.navItemOrder` 的 key（发现是 `explore`）——
 * 同一个页面两个名字，少认一个就会落进 else 显示成 LayoutDashboard。
 */
internal fun navItemIcon(key: String): ImageVector = when (key) {
    "homepage" -> Icons.Outlined.Home
    "bookshelf" -> Icons.Outlined.MenuBook
    "discovery", "explore" -> Icons.Outlined.Explore
    "rss" -> Icons.Outlined.BookmarkAdd
    "my" -> Icons.Outlined.Person
    else -> Icons.Outlined.SpaceDashboard
}
