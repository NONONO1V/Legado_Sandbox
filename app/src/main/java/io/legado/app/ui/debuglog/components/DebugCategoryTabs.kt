package io.legado.app.ui.debuglog.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import io.legado.app.model.debug.DebugCategory
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.List
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Notifications

/**
 * 调试日志分类 Tab 组件
 *
 * 显示各分类标签页，支持显示每个分类的日志数量。
 *
 * 分类多（10 个）且带图标，等宽分段式的标签栏会把它们挤在一行，因此这里用
 * **横向滚动的标签片行**：标签片自带选中态底色，图标走 `leadingIcon` 槽。
 *
 * @param selectedCategory 当前选中的分类
 * @param categories 要显示的分类列表
 * @param categoryCounts 各分类的日志数量映射，分类 -> 数量
 * @param onCategorySelected 分类选择回调
 */
@Composable
fun DebugCategoryTabs(
    selectedCategory: DebugCategory,
    categories: List<DebugCategory>,
    categoryCounts: Map<DebugCategory, Int> = emptyMap(),
    onCategorySelected: (DebugCategory) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        categories.forEach { category ->
            val isSelected = category == selectedCategory
            val count = categoryCounts[category] ?: 0
            FilterChip(
                selected = isSelected,
                onClick = { onCategorySelected(category) },
                border = null,
                label = {
                    Text(
                        text = if (count > 0) "${category.displayName}($count)" else category.displayName,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = getIconForCategory(category),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = if (isSelected) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                },
            )
        }
    }
}

/**
 * 根据分类获取对应的图标
 */
@Composable
private fun getIconForCategory(category: DebugCategory): ImageVector = when (category) {
    DebugCategory.ALL -> Icons.Outlined.List
    DebugCategory.APP -> Icons.Outlined.Info
    DebugCategory.NETWORK -> Icons.Outlined.Cloud
    DebugCategory.RULE -> Icons.Outlined.Code
    DebugCategory.SOURCE -> Icons.Outlined.Code
    DebugCategory.RSS -> Icons.Outlined.Code
    DebugCategory.TOAST -> Icons.Outlined.Notifications
    DebugCategory.CHECK -> Icons.Outlined.CheckCircle
    DebugCategory.CRASH -> Icons.Outlined.ErrorOutline
    DebugCategory.READER -> Icons.Outlined.MenuBook
}
