@file:OptIn(ExperimentalMaterial3Api::class)

package io.legado.app.ui.main

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.help.config.NavigationBarConfig
import io.legado.app.ui.config.navbar.appearance.navItemIcon
import io.legado.app.ui.theme.appRadius

/**
 * 底栏的呈现状态。
 *
 * 全部由宿主（MainActivity）算好传进来：菜单项的显隐与顺序、选中色/未选色、
 * 角标数。本组件只负责画，不持有这些状态——与 `ConfigSettingsScreen` 同一条规矩，
 * 避免组件内的副本与真实配置脱节。
 *
 * 图标走内置 lucide 矢量（[navItemIcon]，按 item.key 取），与图标设置页 / 外观预览
 * 同一个来源，形状完全一致；角标挂在书架项图标右上。
 *
 * @property badgeCount 书架未读数，<=0 时不画角标
 */
data class BottomBarState(
    val items: List<NavigationBarConfig.NavItem>,
    val selectedId: Int,
    val selectedColor: Int,
    val unselectedColor: Int,
    val badgeCount: Int,
)

/**
 * 底部导航栏（M3 原生实现）。
 *
 * 容器、选中 indicator、点击 ripple / state layer、图标与标签排版全部走 M3 的
 * [NavigationBar] + [NavigationBarItem]——这是「用足 M3 特性」的一部分：
 * 不再自绘弹性滑块与玻璃标记，indicator 与按压反馈交给 M3 原生 state layer。
 *
 * [NavigationBar] 自带 80dp 标准高度；底部导航条避让由外层几何统一算过，故
 * [windowInsets] 默认传空值避免叠加。外层形态壳（圆角 / 边距 / Haze 磨砂玻璃材质）
 * 由 `MainRoot` 的 `BottomBarHazeSurface` 承载，本组件容器色设为透明让底层材质透上来，
 * effectMode（磨砂/玻璃/玻璃质感/实色）设置继续生效，与原生 indicator 叠加。
 *
 * 行为：
 * - 图标：按 key 取内置 lucide 矢量（[navItemIcon]），颜色由 [NavigationBarItem]
 *   根据选中态自动施加（见 [NavigationBarItemDefaults.colors]）
 * - 文字标签全部常显（M3 默认只显示选中项，这里显式设 `alwaysShowLabel = true`）
 * - 角标：书架项图标右上用 M3 [BadgedBox] + [Badge]，数字 > 99 显示 99+
 * - 点击：选中已是当前项时走 `onReselect`（旧版的 `OnNavigationItemReselectedListener`）
 *
 * @param windowInsets 交给 [NavigationBar] 做底部避让；外层几何已算过导航条 inset 时
 *   传空值，避免二次叠加把内容顶高。
 */
@Composable
fun MainBottomBar(
    state: BottomBarState,
    onSelect: (NavigationBarConfig.NavItem) -> Unit,
    onReselect: (NavigationBarConfig.NavItem) -> Unit,
    modifier: Modifier = Modifier,
    windowInsets: WindowInsets = WindowInsets(0.dp),
) {
    val selectedColor = Color(state.selectedColor)
    val unselectedColor = Color(state.unselectedColor)
    // 图标/标签色沿用项目主题（用户强调色 + 次级文字色）。
    // indicator 形状在 M3 1.4.0 被写死成 CornerFull（胶囊），不读 MaterialTheme.shapes，
    // 无法跟随主题圆角；这里把它设为透明，改由 icon 槽位自绘同尺寸、跟随 appRadius 的
    // 圆角底。颜色仍用 M3 原生 secondaryContainer，观感与原 indicator 一致。
    val itemColors = NavigationBarItemDefaults.colors(
        selectedIconColor = selectedColor,
        unselectedIconColor = unselectedColor,
        selectedTextColor = selectedColor,
        unselectedTextColor = unselectedColor,
        indicatorColor = Color.Transparent,
    )
    val indicatorColor = MaterialTheme.colorScheme.secondaryContainer
    val indicatorRadius = appRadius()
    NavigationBar(
        modifier = modifier,
        containerColor = Color.Transparent,
        tonalElevation = 0.dp,
        windowInsets = windowInsets,
    ) {
        state.items.forEach { item ->
            val selected = item.menuId == state.selectedId
            val showBadge = item.key == KEY_BOOKSHELF && state.badgeCount > 0
            val badgeText = if (state.badgeCount > 99) "99+" else state.badgeCount.toString()
            NavigationBarItem(
                selected = selected,
                onClick = {
                    if (selected) onReselect(item) else onSelect(item)
                },
                icon = {
                    // 自绘选中 indicator：尺寸与 M3 原生一致（56×32dp），只把圆角换成
                    // 跟随主题圆角的 appRadius。drawBehind 在图标后面画，不改图标本身的
                    // 测量尺寸（仍是 24dp），M3 布局给 indicator 留的位置不变。
                    val indicatorModifier = Modifier.drawBehind {
                        if (selected) {
                            val w = NavIndicatorWidth.toPx()
                            val h = NavIndicatorHeight.toPx()
                            // 半径钳到半高，保证「全圆」档是标准胶囊，与 M3 观感一致
                            val radius = minOf(indicatorRadius.toPx(), h / 2f)
                            drawRoundRect(
                                color = indicatorColor,
                                topLeft = Offset((size.width - w) / 2f, (size.height - h) / 2f),
                                size = Size(w, h),
                                cornerRadius = CornerRadius(radius),
                            )
                        }
                    }
                    if (showBadge) {
                        BadgedBox(badge = { Badge { Text(badgeText) } }) {
                            Icon(
                                imageVector = navItemIcon(item.key),
                                contentDescription = null,
                                modifier = indicatorModifier,
                            )
                        }
                    } else {
                        Icon(
                            imageVector = navItemIcon(item.key),
                            contentDescription = null,
                            modifier = indicatorModifier,
                        )
                    }
                },
                label = {
                    // 不覆盖 style：NavigationBarItem 注入 M3 的 labelMedium 与
                    // selected/unselected text 色，字体已由 LegadoTheme 织入 MaterialTheme。
                    Text(text = stringResource(item.titleRes), maxLines = 1)
                },
                alwaysShowLabel = true,
                colors = itemColors,
            )
        }
    }
}

/**
 * 自绘 indicator 的尺寸，对齐 M3 `NavigationBarVerticalItemTokens`：
 * ActiveIndicatorWidth 56dp / ActiveIndicatorHeight 32dp。M3 的布局会根据图标尺寸
 * 算出同样的宽高给原生 indicator 留位，这里用固定值画在 icon 槽位背后，两者重合。
 */
private val NavIndicatorWidth = 56.dp
private val NavIndicatorHeight = 32.dp

/** 角标只画在这个 key 上（旧版是按 `R.id.menu_bookshelf` 找的） */
private const val KEY_BOOKSHELF = "bookshelf"
