@file:OptIn(ExperimentalFoundationApi::class)

package io.legado.app.ui.main.my.components

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.legado.app.R
import io.legado.app.ui.main.my.MySettingsAction
import io.legado.app.ui.main.my.MySettingsRowKind
import io.legado.app.ui.main.my.MySettingsSection
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.iconTintMuted
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.IconButton
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import io.legado.app.ui.theme.AppSpacing
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import io.legado.app.ui.theme.AppIcons
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ripple
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import io.legado.app.ui.theme.appRadius

/**
 * 一个设置分组面板（Sh* 版）。
 *
 * 四种 [MySettingsRowKind] 共用同一行组件，差异只在「点击做什么、长按做什么、尾部有什么」，
 * 因此这里先算出差异再统一交给设置行渲染。
 *
 * @param section 分组定义
 * @param themeModeLabel 主题模式当前选项名，由 Screen 从字符串数组解析后传入
 * @param webServiceEnabled Web 服务是否运行中
 * @param webServiceAddress Web 服务运行时的访问地址；为 `null` 时副标题回退到说明文案，
 *   且行尾「⋯」置灰（没有地址可复制/打开）
 * @param onAction 向上抛的动作回调
 */
@Composable
internal fun MySettingsSectionCard(
    section: MySettingsSection,
    themeModeLabel: String,
    webServiceEnabled: Boolean,
    webServiceAddress: String?,
    onAction: (MySettingsAction) -> Unit,
) {
    Surface(
        modifier = Modifier.padding(horizontal = AppDimens.panelHorizontalPadding),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.medium,
    ) {
        Column {
            section.titleRes?.let { titleRes ->
                Text(
                    text = stringResource(titleRes),
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = AppSpacing.lg,
                            top = AppSpacing.sm,
                            end = AppSpacing.lg,
                            bottom = AppSpacing.xxs,
                        ),
                )
            }
            section.rows.forEachIndexed { index, row ->
                val isWebService = row.kind == MySettingsRowKind.WebService
                val summary = when (row.kind) {
                    MySettingsRowKind.ThemeMode -> themeModeLabel
                    MySettingsRowKind.WebService ->
                        webServiceAddress
                            ?: stringResource(R.string.web_service_desc)
                    // 退出不加副标题：整组两行统一走无副标题的 48dp 档，行距才一致
                    MySettingsRowKind.Exit -> null
                    MySettingsRowKind.Action -> row.summaryRes?.let { stringResource(it) }
                }
                ListItem(
                    headlineContent = {
                        Text(
                            text = stringResource(row.titleRes),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = if (row.danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Medium,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    supportingContent = (summary)?.takeIf { it.isNotBlank() }?.let { sub ->
                        {
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    leadingContent = {
                        Icon(
                            imageVector = row.icon,
                            contentDescription = null,
                            tint = if (row.danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(AppIcons.md),
                        )
                    },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (isWebService) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    // 「复制地址 / 浏览器打开」原先只挂在长按上，页面上没有任何可见入口，
                                    // 而整行点击是切换开关——想复制地址的人第一反应是点整行，结果把服务关了。
                                    // 这里补一个一次点击可达的显式入口，长按保留作快捷方式。
                                    IconButton(
                                        onClick = { onAction(MySettingsAction.OpenWebServiceActions) },
                                        // 服务没起来就没有地址，此时按钮置灰而不是弹一个空菜单
                                        enabled = !webServiceAddress.isNullOrBlank(),
                                        modifier = Modifier.size(AppDimens.settingsTrailingButtonSize),
                                    ) {
                                        Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more), tint = iconTintMuted())
                                    }
                                    Switch(checked = webServiceEnabled, onCheckedChange = {
                                        onAction(MySettingsAction.SetWebServiceEnabled(it))
                                    })
                                }
                            }
                            if (row.showChevron) {
                                Spacer(modifier = Modifier.width(AppSpacing.sm))
                                Icon(
                                    imageVector = Icons.Outlined.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(AppIcons.sm),
                                )
                            }
                        }
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clip(RoundedCornerShape(appRadius())).combinedClickable(
                        interactionSource = null,
                        indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                        enabled = true,
                        onClick = {
                            when (row.kind) {
                                MySettingsRowKind.ThemeMode -> onAction(MySettingsAction.OpenThemeModeDialog)
                                // 整行点击与开关等价，保持旧版 SwitchPreference 点整行即切换的行为
                                MySettingsRowKind.WebService -> onAction(MySettingsAction.ToggleWebService)
                                MySettingsRowKind.Exit -> onAction(MySettingsAction.RequestExit)
                                MySettingsRowKind.Action -> onAction(MySettingsAction.OpenRow(row.key))
                            }
                        },
                        onLongClick = if (isWebService) {
                            { onAction(MySettingsAction.OpenWebServiceActions) }
                        } else {
                            null
                        },
                    ),
                )
            }
        }
    }
}
