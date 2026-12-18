@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.config.navbar.appearance
import androidx.compose.material3.ExperimentalMaterial3Api

import io.legado.app.ui.theme.appRadius
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.help.config.NavigationBarConfig
import io.legado.app.ui.widget.components.M3ChoiceDialog
import androidx.compose.material3.ripple
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.widget.components.AppDrawablePainter
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults

/**
 * 底栏图标页状态：当前生效的底栏配置（自定义图标就存在它的 `icons` 里）。
 *
 * [config] 为 null 表示**还没读到**：Activity 在 `onActivityCreated` 才 `load()`，
 * 不能在构造期就去读 SharedPreferences——那时 Context 还没 attach，
 * `getPackageName()` 会是 null（实测启动即崩）。首帧按"无自定义图标"渲染，读到后重组。
 */
data class NavBarIconState(
    val config: NavigationBarConfig? = null,
    /** 当前点开的图标位弹窗；为 null 表示不显示 */
    val dialog: NavBarIconDialog? = null,
)

/**
 * 点图标位后弹的「选择图片 / 删除」菜单。
 *
 * 历史：这里原来拉的是 View 体系 `selector()`，弹窗由 AlertDialog 自己管，
 * 宿主只在回调里按index 分派。现在改成声明式，弹窗显隐由 [NavBarIconState.dialog] 决定。
 */
data class NavBarIconDialog(
    /** 弹窗标题（「常规图标」/「选中图标」） */
    val title: String,
    val item: NavigationBarConfig.NavItem,
    val iconState: String,
)

/**
 * 底栏图标页向上抛的一次性动作。平台操作（文件选择、写配置、应用图标）一律由宿主执行。
 */
sealed interface NavBarIconAction {

    /** 点某个图标位：宿主据此算出标题并把弹窗打开 */
    data class ShowActions(
        val item: NavigationBarConfig.NavItem,
        val iconState: String,
    ) : NavBarIconAction

    /** 选中菜单项，[index] 对应 [NavBarIconDialog] 里的选项下标（0=选择图片，1=删除） */
    data class SelectMenuItem(val index: Int) : NavBarIconAction

    /** 关闭菜单 */
    data object DismissDialog : NavBarIconAction
}

/**
 * 「底栏图标」页：给每个底栏条目分别设置「常规 / 选中」两套图标。
 *
 * 这套配置原来挤在旧底栏管理页（「更多设置」）里，现在独立成页、挂在
 * `NavBarAppearanceScreen`（底栏外观）下——形态与配色在底栏外观页，图标在本页。
 *
 * 只做展示与事件上抛；读写配置、应用图标都在宿主 `NavBarIconActivity`。
 */
@Composable
fun NavBarIconScreen(
    state: NavBarIconState,
    onAction: (NavBarIconAction) -> Unit,
    onBack: () -> Unit,
) {

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                title = { Text(text = stringResource(R.string.nav_bar_icon), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                        }
                    },
            )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = AppSpacing.md,
                end = AppSpacing.md,
                top = AppSpacing.xs,
                bottom = AppSpacing.xl,
            ),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            item {
                Text(
                    text = stringResource(R.string.nav_bar_icon_summary),
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = LocalAppFonts.current.body,
                    ),
                    modifier = Modifier.padding(
                        start = AppSpacing.xs,
                        top = AppSpacing.xs,
                        bottom = AppSpacing.sm,
                    ),
                )
            }
            items(NavigationBarConfig.items, key = { it.key }) { item ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                ) {
                    Column(modifier = Modifier.padding(AppSpacing.lg)) {
                                            Row(
                                                modifier = Modifier.padding(AppSpacing.md),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = stringResource(item.titleRes),
                                                    style = MaterialTheme.typography.bodyMedium.copy(
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        fontFamily = LocalAppFonts.current.body,
                                                    ),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                Spacer(modifier = Modifier.width(AppSpacing.sm))
                                                NavBarIconSlot(
                                                    config = state.config,
                                                    item = item,
                                                    selected = false,
                                                    onClick = {
                                                        onAction(
                                                            NavBarIconAction.ShowActions(
                                                                item,
                                                                NavigationBarConfig.STATE_NORMAL,
                                                            ),
                                                        )
                                                    },
                                                )
                                                Spacer(modifier = Modifier.width(AppSpacing.sm))
                                                NavBarIconSlot(
                                                    config = state.config,
                                                    item = item,
                                                    selected = true,
                                                    onClick = {
                                                        onAction(
                                                            NavBarIconAction.ShowActions(
                                                                item,
                                                                NavigationBarConfig.STATE_SELECTED,
                                                            ),
                                                        )
                                                    },
                                                )
                                            }

                    }
                }
            }
        }
    }

    // 「选择图片 / 删除」是纯动作菜单，没有「当前选中项」可言，
    // 所以借用选择对话框的列表外观但传 selectedIndex = -1（不画 radio）
    state.dialog?.let { dialog ->
        M3ChoiceDialog(
            title = dialog.title,
            options = listOf(
                stringResource(R.string.select_image),
                stringResource(R.string.delete),
            ),
            selectedIndex = -1,
            onSelect = { index -> onAction(NavBarIconAction.SelectMenuItem(index)) },
            onDismissRequest = { onAction(NavBarIconAction.DismissDialog) },
        )
    }
}

/**
 * 一个图标位：点它选图 / 删除（由宿主弹菜单）。
 *
 * 预览走 `NavigationBarConfig.customIconDrawable`——它认 SVG、带解码缓存、并按墨水屏转灰阶，
 * 与底栏实际渲染同一口径；这里只负责把 Drawable 画进 Compose。
 *
 * 未设自定义图标时返回 null，此时改画 [navItemIcon] 的 lucide 矢量——那正是底栏在同样
 * 条件下实际画的图标，所以槽位既不会空着，也不会出现「预览一套、底栏另一套」。
 */
@Composable
private fun NavBarIconSlot(
    config: NavigationBarConfig?,
    item: NavigationBarConfig.NavItem,
    selected: Boolean,
    onClick: () -> Unit,
) {

    val context = LocalContext.current
    val drawable = remember(config, item, selected) {
        config?.let { NavigationBarConfig.customIconDrawable(context, it, item, selected) }
    }
    val shape = RoundedCornerShape(appRadius())
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (drawable != null) {
            Image(
                painter = remember(drawable) { AppDrawablePainter(drawable) },
                contentDescription = stringResource(
                    if (selected) R.string.navigation_icon_selected else R.string.navigation_icon_normal,
                ),
                modifier = Modifier.size(AppIcons.md),
            )
        } else {
            // 没设自定义图标时画底栏真正用的 lucide 图标，而不是另画一套内置素材：
            // 槽位展示的默认图标必须与用户在主界面看到的完全一致。
            Icon(imageVector = navItemIcon(item.key), contentDescription = stringResource(
                    if (selected) R.string.navigation_icon_selected else R.string.navigation_icon_normal,
                ), modifier = Modifier.size(AppIcons.md), tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
