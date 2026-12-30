package io.legado.app.ui.main.my

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import io.legado.app.R
import io.legado.app.ui.main.my.components.MySettingsSectionCard
import io.legado.app.ui.main.my.components.ThemeModeChoiceDialog
import io.legado.app.ui.shwidget.ConfirmDialog
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.iconTintForeground
import io.legado.app.ui.main.LocalBottomBarPadding
import androidx.compose.ui.unit.Dp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Public
import androidx.compose.foundation.clickable
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.ripple
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import io.legado.app.ui.theme.appRadius

/**
 * 「我的」主屏幕。
 *
 * 只做三件事：把状态翻译成展示文案、把分组交给 [MySettingsSectionCard] 渲染、按状态条件渲染弹窗。
 * 跳转、启停服务、读写剪贴板等平台操作一律通过 [onAction] 抛给宿主 Fragment，
 * 本文件不引用任何平台 API（state-events.md §4.1）。
 *
 * 背景保持透明：主界面壁纸由 `MainRoot` 的壁纸层统一承载，
 * 这里铺不透明底色会把壁纸盖掉，与书架、首页等其它 Tab 的观感不一致。
 *
 * 顶栏是 M3 小顶栏（不折叠）；[contentPadding] 是 Scaffold 传入的顶栏 inset，
 * 与底栏让位高度合并进列表的 `contentPadding`。
 *
 * @param state 页面状态
 * @param bottomBarPadding 底部要给底栏让出的高度，默认从 `LocalBottomBarPadding` 读，避免最后一项被遮挡
 * @param contentPadding 顶栏 inset（来自 Scaffold），默认空，供独立预览调用
 * @param onAction 用户动作回调
 */
@Composable
internal fun MySettingsScreen(
    modifier: Modifier = Modifier,
    state: MySettingsUiState,
    bottomBarPadding: Dp = LocalBottomBarPadding.current,
    contentPadding: PaddingValues = PaddingValues(),
    onAction: (MySettingsAction) -> Unit,
) {
    val sections = remember(state.debugToolsVisible) {
        MySettingsCatalog.visibleSections(state.debugToolsVisible)
    }
    val themeModeLabels = stringArrayResource(R.array.theme_mode).toList()
    val bottomPadding = bottomBarPadding

    // Scaffold 的 innerPadding 已含顶栏高度：顶部再叠加 panelTopPadding，
    // 让第一张卡片与顶栏之间留出背景色间隙——否则卡片紧贴顶栏、两者同色会连成一片。
    // 底部把底栏让位与分组间距并进来。
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + AppDimens.panelTopPadding,
            bottom = maxOf(contentPadding.calculateBottomPadding(), bottomPadding) + AppDimens.panelSpacing,
            start = contentPadding.calculateStartPadding(LayoutDirection.Ltr),
            end = contentPadding.calculateEndPadding(LayoutDirection.Ltr),
        ),
        verticalArrangement = Arrangement.spacedBy(AppDimens.panelSpacing),
    ) {
        items(
            items = sections,
            // 分组标题可能为空，用分组首行的 key 作为标识，保证唯一且跨重组稳定
            key = { section -> section.rows.first().key },
        ) { section ->
            MySettingsSectionCard(
                section = section,
                themeModeLabel = themeModeLabels.getOrNull(state.themeModeIndex).orEmpty(),
                webServiceEnabled = state.webServiceEnabled,
                webServiceAddress = state.webServiceAddress,
                onAction = onAction,
            )
        }
    }

    when (state.dialog) {
        MySettingsDialog.ThemeMode -> ThemeModeChoiceDialog(
            labels = themeModeLabels,
            selectedIndex = state.themeModeIndex,
            onSelect = { onAction(MySettingsAction.SetThemeMode(it)) },
            onDismissRequest = { onAction(MySettingsAction.DismissDialog) },
        )

        MySettingsDialog.WebServiceActions -> AlertDialog(
            onDismissRequest = { onAction(MySettingsAction.DismissDialog) },
            title = {
                Text(text = stringResource(R.string.web_service), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
            },
            text = {
                // 这是操作列表（复制地址 / 浏览器打开），不是单选：两项都没有"当前选中"状态，
                // 用选择对话框的 radio 行会让人以为能勾选。按弹窗内容规范走
                // 列表项 + 分隔线（同崩溃日志等弹窗）；主题模式选择器才是真正的
                // 「选一个值」，保留卡片式 ThemeModeChoiceDialog，两者不强行同形态。
                Column {
                    ListItem(
                        headlineContent = {
                            Text(
                                text = stringResource(R.string.copy_url),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Medium,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        leadingContent = {
                            Icon(imageVector = Icons.Outlined.ContentCopy, contentDescription = null, tint = iconTintForeground())
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(interactionSource = null, indication = ripple(color = MaterialTheme.colorScheme.onSurface), onClick = { onAction(MySettingsAction.CopyWebServiceAddress) }),
                    )
                    HorizontalDivider()
                    ListItem(
                        headlineContent = {
                            Text(
                                text = stringResource(R.string.open_in_browser),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Medium,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        leadingContent = {
                            Icon(imageVector = Icons.Outlined.Public, contentDescription = null, tint = iconTintForeground())
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(interactionSource = null, indication = ripple(color = MaterialTheme.colorScheme.onSurface), onClick = { onAction(MySettingsAction.OpenWebServiceAddressInBrowser) }),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { onAction(MySettingsAction.DismissDialog) }) { Text(text = stringResource(R.string.cancel)) }
            },
        )

        // 「退出」在列表最末、整行都是热区，滑动到底部误触的代价是整个应用退出，必须二次确认
        MySettingsDialog.ConfirmExit -> ConfirmDialog(
            title = stringResource(R.string.exit),
            text = stringResource(R.string.exit_confirm),
            confirmText = stringResource(R.string.confirm),
            destructive = true,
            onConfirm = { onAction(MySettingsAction.ConfirmExit) },
            onDismissRequest = { onAction(MySettingsAction.DismissDialog) },
        )

        null -> Unit
    }
}
