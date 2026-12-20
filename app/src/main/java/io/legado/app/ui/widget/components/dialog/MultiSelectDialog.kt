package io.legado.app.ui.widget.components.dialog

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Badge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.theme.pageCardContainerColor
import io.legado.app.ui.theme.pageTopBarColors
import io.legado.app.ui.shwidget.FragmentDialogSurface
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text

/**
 * 多选项目数据模型
 */
data class MultiSelectItem(
    val key: String, // 唯一标识
    val title: String, // 主标题
    val subtitle: String? = null, // 副标题 (如文件名)
    val size: String? = null, // 大小信息 (如"2.5 MB")
    val rawSize: Long? = null,
    val count: String? = null, // 数量信息 (如"128 个")
    val group: String, // 分组名称
    val iconEmoji: String? = null, // Emoji图标 (如"📦")
    val selected: Boolean = true, // 是否选中
)

/**
 * 分组数据模型
 */
data class MultiSelectGroup(
    val name: String, // 分组名称
    val iconEmoji: String? = null, // 分组图标
    val items: List<MultiSelectItem>, // 该分组的项目
)

/**
 * 通用的多选对话框组件
 *
 * 功能特性:
 * - 分组显示项目
 * - 显示多种信息(标题、副标题、大小、数量、图标)
 * - 实时计算选中项总大小
 * - 全选/全不选快捷按钮
 * - 主题适配
 * - 可选插槽: 标题栏动作按钮、行尾内容、独立的确定回调(如开始恢复)
 */
@Composable
fun MultiSelectDialogContent(
    title: String, // 对话框标题
    description: String? = null, // 描述文字
    groups: List<MultiSelectGroup>, // 分组数据
    selectedKeys: Set<String>, // 已选中的 key 集合
    totalSizeCalculator: (List<MultiSelectItem>) -> String?, // 总大小计算器
    onSelectionChange: (String, Boolean) -> Unit, // 选择变化回调
    onDismiss: () -> Unit, // 关闭回调
    onSelectAll: () -> Unit, // 全选回调
    onDeselectAll: () -> Unit, // 全不选回调
    headerAction: (@Composable () -> Unit)? = null, // 标题栏动作按钮插槽 (如 检测格式)
    itemTrailing: (@Composable (MultiSelectItem) -> Unit)? = null, // 行尾内容插槽 (如验证状态图标)
    headerContent: (@Composable () -> Unit)? = null,
    onConfirm: (() -> Unit)? = null, // 确定按钮回调, 为空时确定按钮仅关闭弹窗
) {
    val bodyFont = LocalAppFonts.current.body
    val topBarColor = pageTopBarColors().containerColor
    val cardColor = pageCardContainerColor()

    // 计算选中项
    val selectedItems = remember(groups, selectedKeys) {
        groups.flatMap { it.items }.filter { it.key in selectedKeys }
    }

    // 计算总大小
    val totalSize = remember(selectedItems) {
        totalSizeCalculator(selectedItems)
    }

    FragmentDialogSurface(
        onDismiss = onDismiss,
        widthFraction = 0.9f,
        maxHeightFraction = 0.92f,
        containerColor = cardColor,
        // 内容区自己控制内边距；原来是 M3 Surface（无描边），这里保持无描边
        contentPadding = PaddingValues(0.dp),
        borderWidth = 0.dp,
    ) {
        // 标题栏
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(topBarColor)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            // 左侧，标题和描述
            Column(
                modifier = Modifier.weight(1f, fill = false),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontFamily = bodyFont,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!description.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = bodyFont,
                        ),
                    )
                }
            }

            // 右侧，有动作按钮时放按钮（已选数量下移到底部），否则显示已选数量
            if (headerAction != null) {
                Box(
                    modifier = Modifier
                        .padding(start = 16.dp)
                        .align(Alignment.CenterVertically),
                ) {
                    headerAction()
                }
            } else {
                Text(
                    text = stringResource(
                        R.string.multi_select_selected_count,
                        selectedItems.size,
                        groups.sumOf { it.items.size },
                    ),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = bodyFont,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 16.dp),
                )
            }
        }

        // 项目列表
        headerContent?.invoke()

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .padding(vertical = 8.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        ) {
            // 分组显示 (分组名为空时按平铺列表处理, 不渲染分组头)
            groups.forEach { group ->
                if (group.name.isNotBlank()) {
                    // 分组标题
                    item {
                        GroupHeader(
                            groupName = group.name,
                            iconEmoji = group.iconEmoji,
                        )
                    }
                }

                // 分组内的项目
                items(group.items, key = { it.key }) { item ->
                    MultiSelectItemRow(
                        item = item,
                        isSelected = item.key in selectedKeys,
                        onSelectionChange = { isSelected ->
                            onSelectionChange(item.key, isSelected)
                        },
                        trailing = itemTrailing,
                    )
                }

                // 分组间距
                item {
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }

        // 底部信息区：总大小显示（在操作按钮上方）
        // 标题栏有动作按钮时，已选数量从标题栏下移到这里显示
        if (totalSize != null || headerAction != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (headerAction != null) {
                    Text(
                        text = stringResource(
                            R.string.multi_select_selected_count,
                            selectedItems.size,
                            groups.sumOf { it.items.size },
                        ),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = bodyFont,
                        ),
                    )
                    if (totalSize != null) {
                        Spacer(modifier = Modifier.height(2.dp))
                    }
                }
                if (totalSize != null) {
                    Text(
                        text = stringResource(R.string.multi_select_total_size, totalSize),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.primary,
                            fontFamily = bodyFont,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        ),
                    )
                }
            }
        }

        // 操作按钮
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onSelectAll,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minWidth = 96.dp),
            ) { Text(text = stringResource(R.string.select_all)) }

            OutlinedButton(
                onClick = onDeselectAll,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minWidth = 96.dp),
            ) { Text(text = stringResource(R.string.un_select_all)) }

            Button(
                onClick = onConfirm ?: onDismiss,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minWidth = 96.dp),
            ) { Text(text = stringResource(R.string.confirm)) }
        }
    }
}

/**
 * 分组标题
 */
@Composable
private fun GroupHeader(
    groupName: String,
    iconEmoji: String?,
) {
    val bodyFont = LocalAppFonts.current.body
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (iconEmoji != null) {
            Text(
                text = iconEmoji,
                style = MaterialTheme.typography.bodyLarge.copy(fontFamily = bodyFont),
                modifier = Modifier.padding(end = 8.dp),
            )
        }

        Text(
            text = groupName,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.primary,
                fontFamily = bodyFont,
                fontWeight = FontWeight.Bold,
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )

        HorizontalDivider(
            modifier = Modifier
                .weight(1f)
                .padding(start = 8.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        )
    }
}

/**
 * 多选项行
 */
@Composable
private fun MultiSelectItemRow(
    item: MultiSelectItem,
    isSelected: Boolean,
    onSelectionChange: (Boolean) -> Unit,
    trailing: (@Composable (MultiSelectItem) -> Unit)? = null,
) {
    val bodyFont = LocalAppFonts.current.body
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 复选框
        Checkbox(checked = isSelected, onCheckedChange = onSelectionChange, modifier = Modifier.padding(end = 8.dp))

        // 内容区域
        Column(
            modifier = Modifier.weight(1f),
        ) {
            // 主标题行
            Row(
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (item.iconEmoji != null) {
                    Text(
                        text = item.iconEmoji,
                        style = MaterialTheme.typography.bodyLarge.copy(fontFamily = bodyFont),
                        modifier = Modifier.padding(end = 6.dp),
                    )
                }

                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        },
                        fontFamily = bodyFont,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }

            // 副标题和详细信息
            Row(
                modifier = Modifier.padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // 副标题 (文件名)
                if (item.subtitle != null) {
                    Text(
                        text = item.subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = bodyFont,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }

                // 数量信息
                if (item.count != null) {
                    Badge(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ) {
                        Text(
                            text = item.count,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = bodyFont),
                        )
                    }
                }

                // 大小信息
                if (item.size != null) {
                    Text(
                        text = item.size,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = bodyFont,
                            fontWeight = FontWeight.Medium,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }

        // 行尾插槽 (如验证状态图标)
        trailing?.invoke(item)
    }
}
