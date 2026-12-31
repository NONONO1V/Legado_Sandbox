package io.legado.app.ui.main.my.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import io.legado.app.R
import io.legado.app.ui.main.my.MySettingsAction
import io.legado.app.ui.main.my.MySettingsRow
import io.legado.app.ui.main.my.MySettingsRowKind
import io.legado.app.ui.main.my.MySettingsSection
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.ExpressiveMotionTheme
import io.legado.app.ui.theme.MsIcons
import io.legado.app.ui.theme.iconTintMuted

/**
 * 一个设置分组面板（Sh* 版）。
 *
 * 采用 M3 Expressive 的分段列表表达分组：组标题在卡片之外、用主题主色加粗显示；
 * 同组条目由 [SegmentedListItem] 渲染成连体卡片，项间只留 [AppSpacing.xxs]（2dp）。
 * 条目区包在 [ExpressiveMotionTheme] 内，按压形变等组件动效走 Expressive 方案。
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
    Column(
        modifier = Modifier.padding(horizontal = AppDimens.panelHorizontalPadding),
    ) {
        section.titleRes?.let { titleRes ->
            Text(
                text = stringResource(titleRes),
                style = MaterialTheme.typography.titleSmall.copy(
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                ),
                modifier = Modifier.padding(
                    start = AppSpacing.sm,
                    top = AppSpacing.xs,
                    end = AppSpacing.sm,
                    bottom = AppSpacing.sm,
                ),
            )
        }
        // 仅条目区局部切到 Expressive 动效，颜色 / 形状 / 排版继承外层主题
        ExpressiveMotionTheme {
            Column(
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
            ) {
                section.rows.forEachIndexed { index, row ->
                    MySettingsRowItem(
                        row = row,
                        index = index,
                        count = section.rows.size,
                        themeModeLabel = themeModeLabel,
                        webServiceEnabled = webServiceEnabled,
                        webServiceAddress = webServiceAddress,
                        onAction = onAction,
                    )
                }
            }
        }
    }
}

/**
 * 单个设置行，使用 M3 Expressive 原生 [SegmentedListItem]：
 * 圆角由 [ListItemDefaults.segmentedShapes] 按组内位置计算（首项/末项外角大圆角、中间项小圆角），
 * 按压时的形状过渡、水波纹与标签字重切换均由组件原生完成，不再自绘裁剪与 ripple。
 */
@Composable
private fun MySettingsRowItem(
    row: MySettingsRow,
    index: Int,
    count: Int,
    themeModeLabel: String,
    webServiceEnabled: Boolean,
    webServiceAddress: String?,
    onAction: (MySettingsAction) -> Unit,
) {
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
    val summaryText = summary?.takeIf { it.isNotBlank() }
    SegmentedListItem(
        onClick = {
            when (row.kind) {
                MySettingsRowKind.ThemeMode -> onAction(MySettingsAction.OpenThemeModeDialog)
                // 整行点击与开关等价，保持旧版 SwitchPreference 点整行即切换的行为
                MySettingsRowKind.WebService -> onAction(MySettingsAction.ToggleWebService)
                MySettingsRowKind.Exit -> onAction(MySettingsAction.RequestExit)
                MySettingsRowKind.Action -> onAction(MySettingsAction.OpenRow(row.key))
            }
        },
        shapes = ListItemDefaults.segmentedShapes(index = index, count = count),
        onLongClick = if (isWebService) {
            { onAction(MySettingsAction.OpenWebServiceActions) }
        } else {
            null
        },
        colors = ListItemDefaults.segmentedColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
            disabledContainerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.28f),
        ),
        contentPadding = if (summaryText == null) {
            PaddingValues(AppSpacing.lg)
        } else {
            PaddingValues(horizontal = AppSpacing.lg, vertical = AppSpacing.md)
        },
        leadingContent = {
            Icon(
                imageVector = row.icon,
                contentDescription = null,
                tint = if (row.danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(AppIcons.md),
            )
        },
        supportingContent = summaryText?.let { sub ->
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
                            Icon(imageVector = MsIcons.MoreVert, contentDescription = stringResource(R.string.more), tint = iconTintMuted())
                        }
                        Switch(checked = webServiceEnabled, onCheckedChange = {
                            onAction(MySettingsAction.SetWebServiceEnabled(it))
                        })
                    }
                }
                if (row.showChevron) {
                    Spacer(modifier = Modifier.width(AppSpacing.sm))
                    Icon(
                        imageVector = MsIcons.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(AppIcons.sm),
                    )
                }
            }
        },
    ) {
        Text(
            text = stringResource(row.titleRes),
            style = MaterialTheme.typography.titleMedium.copy(
                color = if (row.danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
