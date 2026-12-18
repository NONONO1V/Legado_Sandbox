@file:OptIn(ExperimentalMaterial3Api::class)

package io.legado.app.ui.main.compose

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailDefaults
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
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
import io.legado.app.ui.main.BottomBarState
import io.legado.app.ui.theme.appRadius

/**
 * 宽屏左侧导航栏（M3 原生 [NavigationRail]）。
 *
 * 与底部 [io.legado.app.ui.main.MainBottomBar] 共享同一份 [BottomBarState] 与选中/重选回调，
 * 只是容器换成竖直档：窄屏显示底部 NavigationBar、宽屏显示本组件，两者行为完全一致。
 * 图标仍走 [navItemIcon]（与图标设置页同源），角标仍只挂在书架项。
 *
 * header 放 [MainMenuButton]，与窄屏顶栏的汉堡是同一个全局抽屉入口。
 *
 * [windowInsets] 用 M3 默认（含状态栏 + 左侧），让 header 汉堡不被状态栏遮挡；
 * 这与各页顶栏自己补的 statusBarsPadding 分属不同横向区域，不会二次叠加。
 */
@Composable
fun MainNavRail(
    state: BottomBarState,
    onSelect: (NavigationBarConfig.NavItem) -> Unit,
    onReselect: (NavigationBarConfig.NavItem) -> Unit,
    modifier: Modifier = Modifier,
    windowInsets: WindowInsets = NavigationRailDefaults.windowInsets,
) {
    val selectedColor = Color(state.selectedColor)
    val unselectedColor = Color(state.unselectedColor)
    // M3 1.4.0 把 indicator 形状写死成 CornerFull（胶囊），不读 MaterialTheme.shapes，
    // 无法跟随主题圆角；设为透明后由 icon 槽位自绘同尺寸、跟随 appRadius 的圆角底。
    // 颜色仍用 M3 原生 secondaryContainer，观感与原 indicator 一致。
    val itemColors = NavigationRailItemDefaults.colors(
        selectedIconColor = selectedColor,
        unselectedIconColor = unselectedColor,
        selectedTextColor = selectedColor,
        unselectedTextColor = unselectedColor,
        indicatorColor = Color.Transparent,
    )
    val indicatorColor = MaterialTheme.colorScheme.secondaryContainer
    val indicatorRadius = appRadius()
    NavigationRail(
        modifier = modifier,
        containerColor = Color.Transparent,
        windowInsets = windowInsets,
        header = { MainMenuButton() },
    ) {
        state.items.forEach { item ->
            val selected = item.menuId == state.selectedId
            val showBadge = item.key == KEY_BOOKSHELF && state.badgeCount > 0
            val badgeText = if (state.badgeCount > 99) "99+" else state.badgeCount.toString()
            NavigationRailItem(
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
                label = { Text(text = stringResource(item.titleRes), maxLines = 1) },
                colors = itemColors,
            )
        }
    }
}

/**
 * 自绘 indicator 的尺寸，对齐 M3 `NavigationRailVerticalItemTokens`：
 * ActiveIndicatorWidth 56dp / ActiveIndicatorHeight 32dp。
 */
private val NavIndicatorWidth = 56.dp
private val NavIndicatorHeight = 32.dp

/** 角标只画在这个 key 上，与 `MainBottomBar` 保持一致 */
private const val KEY_BOOKSHELF = "bookshelf"
