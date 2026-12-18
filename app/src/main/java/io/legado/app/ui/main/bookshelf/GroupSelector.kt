package io.legado.app.ui.main.bookshelf

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.legado.app.ui.theme.AppSpacing

/**
 * 分组选择器，横向滚动列表展示所有分组。
 *
 * 每枚是 M3 [FilterChip]，选中态由组件自己表达，取色与 state layer 走 MaterialTheme。
 */
@Composable
internal fun GroupSelector(
    groups: List<BookshelfTagGroupUi>,
    selectedGroupId: Long,
    onSelect: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(
            horizontal = AppSpacing.lg,
            vertical = AppSpacing.sm,
        ),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
        items(groups, key = { it.groupId }) { group ->
            FilterChip(
                selected = group.groupId == selectedGroupId,
                onClick = { onSelect(group.groupId) },
                label = { Text("${group.groupName} · ${group.tags.size}") },
            )
        }
    }
}
