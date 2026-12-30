@file:OptIn(ExperimentalFoundationApi::class)

package io.legado.app.ui.config.compose

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import io.legado.app.ui.theme.AppDimens
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import io.legado.app.ui.theme.AppSpacing
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Surface
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import io.legado.app.ui.theme.AppIcons
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.material3.ripple
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import io.legado.app.ui.theme.appRadius

/** 一条设置项的交互方式 */
enum class ConfigRowKind {
    /** 点击执行动作：跳转页面、打开子配置、弹对话框或选择器 */
    Action,

    /** 尾部开关，直接切换偏好值 */
    Switch,

    /** 行尾下拉选值；trigger 自带箭头，行尾不再画右箭头 */
    Select,
}

/**
 * 一条设置项。
 *
 * 文案持有资源 id 而不是已解析字符串，语言切换与自定义字体都能跟着 MaterialTheme 响应。
 *
 * @param key 稳定标识，回调时用它区分动作；沿用原偏好键
 * @param titleRes 主文案
 * @param icon 行首图标；`null` 表示不占位
 * @param summaryRes 副标题；`null` 时该行收缩为单行高度
 * @param kind 交互类型
 * @param danger 危险操作行，标题与图标转为错误色
 */
data class ConfigRow(
    val key: String,
    @StringRes val titleRes: Int,
    val icon: ImageVector? = null,
    @StringRes val summaryRes: Int? = null,
    val kind: ConfigRowKind = ConfigRowKind.Action,
    val danger: Boolean = false,
)

/** 一个设置分组；标题为 `null` 时不显示 */
data class ConfigSection(
    @StringRes val titleRes: Int?,
    val rows: List<ConfigRow>,
)

/**
 * 设置页通用渲染：M3 分组面板 + M3 设置行。
 *
 * 行组件统一走原生设置行（原生 M3 `ListItem` + state layer + 语义排版），
 * 与「我的」页同一套观感：无行间分隔线、靠 tonal 色块分组、中性分组标题。
 *
 * 开关态、动态副标题、尾部控件都由调用方按 key 提供，本层不持有副本——
 * 偏好值可能在别处被改动（恢复备份、Web 服务、返回子页面），持有副本会与真实值脱节。
 *
 * @param sections 分组定义
 * @param onRowClick 普通行点击回调，参数为 [ConfigRow.key]
 * @param switchChecked 取某个开关行的当前值
 * @param onSwitchChange 开关行切换回调
 * @param summaryOverride 按 key 覆盖副标题；返回 `null` 表示沿用 [ConfigRow.summaryRes]
 * @param rowEnabled 按 key 决定行是否可交互
 * @param onRowLongClick 行长按回调；`null` 表示不支持长按
 * @param rowTrailing 按 key 提供尾部控件；开关行优先用自己的开关
 * @param filterQuery 关键词过滤；非空时只保留标题或副标题命中的行
 * @param sectionCardHorizontalPadding 分组卡片左右外边距
 */
@Composable
fun ConfigSettingsScreen(
    sections: List<ConfigSection>,
    onRowClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    switchChecked: (String) -> Boolean = { false },
    onSwitchChange: (String, Boolean) -> Unit = { _, _ -> },
    summaryOverride: (String) -> String? = { null },
    rowEnabled: (String) -> Boolean = { true },
    onRowLongClick: ((String) -> Unit)? = null,
    rowTrailing: (@Composable (String) -> Unit)? = null,
    filterQuery: String = "",
    sectionCardHorizontalPadding: Dp = AppDimens.panelHorizontalPadding,
) {
    val query = filterQuery.trim().lowercase()
    val visibleSections = if (query.isEmpty()) {
        sections
    } else {
        sections.mapNotNull { section ->
            val matched = section.rows.filter { row ->
                val summary = summaryOverride(row.key)
                    ?: row.summaryRes?.let { stringResource(it) }
                stringResource(row.titleRes).lowercase().contains(query) ||
                    summary?.lowercase()?.contains(query) == true
            }
            matched.takeIf { it.isNotEmpty() }?.let { ConfigSection(section.titleRes, it) }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = AppDimens.panelTopPadding,
            bottom = AppDimens.panelSpacing,
        ),
        verticalArrangement = Arrangement.spacedBy(AppDimens.panelSpacing),
    ) {
        items(
            items = visibleSections,
            key = { section -> section.rows.first().key },
        ) { section ->
            ConfigSectionCard(
                section = section,
                switchChecked = switchChecked,
                onRowClick = onRowClick,
                onSwitchChange = onSwitchChange,
                summaryOverride = summaryOverride,
                rowEnabled = rowEnabled,
                onRowLongClick = onRowLongClick,
                rowTrailing = rowTrailing,
                cardHorizontalPadding = sectionCardHorizontalPadding,
            )
        }
    }
}

/** 单个分组：标题 + 若干 M3 设置行 */
@Composable
private fun ConfigSectionCard(
    section: ConfigSection,
    switchChecked: (String) -> Boolean,
    onRowClick: (String) -> Unit,
    onSwitchChange: (String, Boolean) -> Unit,
    summaryOverride: (String) -> String?,
    rowEnabled: (String) -> Boolean,
    onRowLongClick: ((String) -> Unit)?,
    rowTrailing: (@Composable (String) -> Unit)?,
    cardHorizontalPadding: Dp,
) {
    Surface(
        modifier = Modifier.padding(horizontal = cardHorizontalPadding).fillMaxWidth(),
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
            section.rows.forEach { row ->
                val isSwitch = row.kind == ConfigRowKind.Switch
                val isSelect = row.kind == ConfigRowKind.Select
                val enabled = rowEnabled(row.key)
                ListItem(
                    headlineContent = {
                        Text(
                            text = stringResource(row.titleRes),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = if (!(enabled)) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else if (row.danger) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                fontWeight = FontWeight.Medium,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    supportingContent = (
                        summaryOverride(row.key)
                            ?: row.summaryRes?.let { stringResource(it) }
                        )?.takeIf { it.isNotBlank() }?.let { sub ->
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
                        row.icon?.let { icon ->
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (row.danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(AppIcons.md),
                            )
                        }
                    },
                    trailingContent = {
                        // 只有「跳转下一层」的 Action 行才画右箭头：
                        // Switch 行本身有开关、Select 行本身有下拉箭头，再画一枚是多余的。
                        // 行尾自定义控件（图标预览、当前选项名）仍按 key 正常提供。
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (isSwitch) {
                                Switch(
                                    checked = switchChecked(row.key),
                                    onCheckedChange = { onSwitchChange(row.key, it) },
                                    enabled = enabled,
                                )
                            } else {
                                rowTrailing?.let { slot -> slot(row.key) }
                                if (!isSelect) {
                                    Spacer(modifier = Modifier.width(AppSpacing.sm))
                                    Icon(
                                        imageVector = Icons.Outlined.ChevronRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(AppIcons.sm),
                                    )
                                }
                            }
                        }
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clip(RoundedCornerShape(appRadius())).combinedClickable(
                        interactionSource = null,
                        indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                        enabled = enabled,
                        onClick = {
                            (
                                if (isSwitch) {
                                    null
                                } else {
                                    { onRowClick(row.key) }
                                }
                                )?.invoke()
                        },
                        onLongClick = if (isSwitch) null else onRowLongClick?.let { longClick -> { longClick(row.key) } },
                    ),
                )
            }
        }
    }
}
