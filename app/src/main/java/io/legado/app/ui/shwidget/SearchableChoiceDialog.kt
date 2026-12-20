package io.legado.app.ui.shwidget

import io.legado.app.ui.theme.appRadius
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme

import androidx.compose.material3.RadioButton

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import io.legado.app.R
import androidx.compose.material3.ripple
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.widget.components.AppSearchBar
import io.legado.app.ui.widget.components.VerticalScrollbar
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton

/**
 * 可搜索的单选列表弹窗：顶部搜索框实时过滤选项，列表限高滚动带拖拽滚动块。
 *
 * 用于新版发现/订阅左上角的源切换弹窗（源列表可达数百项，必须可搜索）：
 * - 过滤规则：忽略大小写的包含匹配（拼音/首字母不参与，保持与源搜索页一致的最简口径）；
 * - 弹窗配色全部取自 M3 主题角色色，深浅色主题自动跟随；
 * - 选项多时限高滚动，右侧 [VerticalScrollbar] 提供拖拽滚动块。
 *
 * @param title 弹窗标题
 * @param options 选项文案，顺序与业务枚举一致
 * @param selectedIndex 当前选中项下标（基于 [options] 原始下标）；越界时视作无选中项
 * @param onSelect 选中项回调，参数为 [options] 原始下标（选中即回调，由调用点关闭弹窗）
 * @param onDismissRequest 取消或点击弹窗外部时的回调
 */
@Composable
fun SearchableChoiceDialog(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    // 搜索词变化时按包含关系过滤，保留原始下标供回调
    val filtered = remember(options, query) {
        if (query.isBlank()) {
            options.indices.toList()
        } else {
            val q = query.trim()
            options.indices.filter { options[it].contains(q, ignoreCase = true) }
        }
    }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        title = {
            Text(text = title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
        },
        text = {
            // M3 AlertDialog 的 text 槽位是 Box 语义：不套 Column 时搜索框与列表会叠在同一处
            Column {
                // 搜索框统一走 AppSearchBar：底色/描边跟随主题的搜索框槽位
                AppSearchBar(
                    query = query,
                    onQueryChange = { query = it },
                    hint = stringResource(R.string.search),
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = AppDimens.dialogOptionsMaxHeight)
                        .padding(top = AppSpacing.sm),
                ) {
                    val listState = rememberLazyListState()
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = AppDimens.scrollbarRailWidth / 2),
                        contentPadding = PaddingValues(bottom = AppSpacing.sm),
                    ) {
                        itemsIndexed(filtered, key = { _, index -> index }) { _, originalIndex ->
                            DialogOptionRow(
                                label = options[originalIndex],
                                selected = originalIndex == selectedIndex,
                                onClick = { onSelect(originalIndex) },
                            )
                        }
                        if (filtered.isEmpty()) {
                            item {
                                Text(
                                    text = stringResource(R.string.search_empty_title),
                                    modifier = Modifier.padding(
                                        horizontal = AppSpacing.sm,
                                        vertical = AppSpacing.sm,
                                    ),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontFamily = LocalAppFonts.current.body,
                                    ),
                                )
                            }
                        }
                    }
                    VerticalScrollbar(
                        state = listState,
                        modifier = Modifier.align(Alignment.CenterEnd),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismissRequest,
            ) {
                Text(text = stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun DialogOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(appRadius()))
            .clickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onBackground),
                onClick = onClick,
            )
            .padding(
                start = AppSpacing.sm,
                top = AppSpacing.sm,
                end = AppSpacing.sm,
                bottom = AppSpacing.sm,
            ),
    ) {
        RadioButton(
            selected = selected,
            onClick = { onClick() },
        )
        Spacer(modifier = Modifier.width(AppSpacing.sm))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                fontFamily = LocalAppFonts.current.body,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
