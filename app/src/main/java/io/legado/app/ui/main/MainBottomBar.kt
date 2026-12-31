package io.legado.app.ui.main

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.help.config.NavigationBarConfig
import io.legado.app.ui.config.navbar.appearance.NavItemAnimatedIcon
import io.legado.app.ui.theme.ExpressiveMotionTheme

/**
 * 底栏的呈现状态。
 *
 * 全部由宿主（MainActivity）算好传进来：菜单项的显隐与顺序、选中色/未选色、
 * 角标数。本组件只负责画，不持有这些状态——与 `ConfigSettingsScreen` 同一条规矩，
 * 避免组件内的副本与真实配置脱节。
 *
 * 图标走 Material Symbols Rounded 动画矢量（[NavItemAnimatedIcon]，按 item.key 取），
 * 与侧栏、图标设置页 / 外观预览同一个来源；选中时由描边态过渡到填充态，角标挂在书架项右上。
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
 * 底部导航栏（M3 Expressive 原生实现）。
 *
 * 容器、选中指示器、点击 ripple / state layer、图标与标签排版全部走 M3 的
 * [ShortNavigationBar] + [ShortNavigationBarItem]：
 * - 指示器宽度从 0 向两侧展开、淡入与选中色过渡由 M3 原生 `motionScheme` 动效完成，
 *   不再用 `drawBehind` 自绘静态圆角矩形；本组件包在 [ExpressiveMotionTheme] 内，
 *   局部使用 Expressive 动效方案，其余页面仍为默认的 standard；
 * - 指示器形状为 M3 固定的全圆角胶囊（56×32dp），不再跟随主题圆角设置；
 * - 内容高 64dp（[ShortNavigationBar] 的最小高度），标准档与悬浮档一致；悬浮档的全圆角胶囊外形
 *   （左右 20dp 边距、[androidx.compose.foundation.shape.CircleShape]）由调用方 `MainRoot`
 *   的几何与形态壳提供，标准档也在壳内底部留出与悬浮档同值的间距，两档内容区因此落在同一
 *   高度，切换档位时图标不跳动；本组件只负责内容，标签有内容即常显；
 * - **调用方不能传 `Modifier.fillMaxWidth()`**：M3 1.5.0 的 `EqualWeightContentMeasurePolicy`
 *   用 `constraints.constrain(Constraints.fixed(itemWidth))` 算子项宽度。外层容器本身给的是松约束，
 *   但 `fillMaxWidth` 挂在栏自身会把约束收紧为 `minWidth == maxWidth`，`Surface(propagateMinConstraints = true)`
 *   再把 `minWidth` 透传给内部 `Layout`，紧约束下的 `minWidth`
 *   会把每项撑回整条栏宽、后续项被裁掉（只剩第一项）。不传宽度 modifier 即可，
 *   栏宽由 [ShortNavigationBar] 自己按 `maxWidth` 撑满；只传 `Modifier.height(...)` 定高不受影响；
 * - 外层形态壳（圆角 / 边距 / Haze 磨砂玻璃材质）仍由 `MainRoot` 的
 *   `BottomBarHazeSurface` 承载，本组件容器色设为透明让底层材质透上来，
 *   effectMode（磨砂/玻璃/玻璃质感/实色）设置继续生效。
 *
 * 行为：
 * - 图标：按 key 取 Material Symbols Rounded 动画矢量（[NavItemAnimatedIcon]），选中切填充态，
 *   颜色由 [ShortNavigationBarItem] 根据选中态自动施加（见 [ShortNavigationBarItemDefaults.colors]）
 * - 角标：书架项图标右上用 M3 [BadgedBox] + [Badge]，数字 > 99 显示 99+
 * - 点击：选中已是当前项时走 `onReselect`（旧版的 `OnNavigationItemReselectedListener`）
 *
 * @param windowInsets 交给 [ShortNavigationBar] 做底部避让；外层几何已算过导航条 inset 时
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
    // 图标/标签色沿用项目主题（用户强调色 + 次级文字色），指示器用 M3 的
    // secondaryContainer，与旧版自绘底同色；Top 图标位下标签与图标同色。
    val itemColors = ShortNavigationBarItemDefaults.colors(
        selectedIconColor = selectedColor,
        unselectedIconColor = unselectedColor,
        selectedTextColorTopIconPosition = selectedColor,
        unselectedTextColor = unselectedColor,
        selectedIndicatorColor = MaterialTheme.colorScheme.secondaryContainer,
    )
    // 仅底栏局部切到 Expressive 动效，颜色 / 形状 / 排版继承外层主题
    ExpressiveMotionTheme {
        ShortNavigationBar(
            modifier = modifier,
            containerColor = Color.Transparent,
            windowInsets = windowInsets,
        ) {
            state.items.forEach { item ->
                val selected = item.menuId == state.selectedId
                val showBadge = item.key == KEY_BOOKSHELF && state.badgeCount > 0
                val badgeText = if (state.badgeCount > 99) "99+" else state.badgeCount.toString()
                ShortNavigationBarItem(
                    selected = selected,
                    onClick = {
                        if (selected) onReselect(item) else onSelect(item)
                    },
                    icon = {
                        if (showBadge) {
                            BadgedBox(badge = { Badge { Text(badgeText) } }) {
                                NavItemAnimatedIcon(key = item.key, selected = selected)
                            }
                        } else {
                            NavItemAnimatedIcon(key = item.key, selected = selected)
                        }
                    },
                    label = {
                        // 不覆盖 style：ShortNavigationBarItem 注入 M3 的 labelMedium 与
                        // selected/unselected text 色，字体已由 LegadoTheme 织入 MaterialTheme。
                        Text(text = stringResource(item.titleRes), maxLines = 1)
                    },
                    colors = itemColors,
                )
            }
        }
    }
}

/** 角标只画在这个 key 上（旧版是按 `R.id.menu_bookshelf` 找的） */
private const val KEY_BOOKSHELF = "bookshelf"
