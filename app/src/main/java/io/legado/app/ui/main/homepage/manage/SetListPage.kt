package io.legado.app.ui.main.homepage.manage

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.legado.app.R
import io.legado.app.ui.main.homepage.HomepageSourceManageUi

import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.widget.components.VerticalScrollbar
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.foundation.clickable
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults

/**
 * 集列表页面。
 *
 * 展示所有可用的集（书源集或自定义集），支持长按拖拽排序、
 * 启用/禁用、重命名、删除等操作，并提供新建自定义集和浏览书源模块的入口。
 *
 * 样式走 M3 规范：原生卡片、Lucide 图标、开关、
 * 取色读 M3 主题角色色、字号走字号标度、间距走 [AppSpacing]——不再碰 material3。
 *
 * @param sets 当前所有集的 UI 数据列表
 * @param onToggleSet 切换集启用状态的回调
 * @param onSetClick 点击集项的回调
 * @param onRenameSet 重命名集的回调
 * @param onDeleteSet 删除集的回调
 * @param onReorderSets 重新排序集的回调
 * @param onCreateCustomSet 点击"新建自定义集"按钮的回调
 * @param onBrowseSources 点击"浏览书源模块"按钮的回调
 * @param onBrowseRssSources 点击"浏览订阅源模块"按钮的回调
 */
@Composable
fun SetListPage(
    sets: List<HomepageSourceManageUi>,
    onToggleSet: (String, Boolean) -> Unit,
    onSetClick: (String) -> Unit,
    onRenameSet: (String) -> Unit,
    onDeleteSet: (String) -> Unit,
    onReorderSets: (List<String>) -> Unit,
    onCreateCustomSet: () -> Unit,
    onBrowseSources: () -> Unit,
    onBrowseRssSources: () -> Unit,
) {
    // 本地排序列表，拖拽时即时更新
    var localSets by remember(sets) { mutableStateOf(sets) }
    val listState = rememberLazyListState()
    val hapticFeedback = LocalHapticFeedback.current

    // 拖拽排序状态
    val reorderableState = rememberReorderableLazyListState(listState) { from, to ->
        localSets = localSets.toMutableList().apply {
            if (isEmpty()) return@apply
            val fromIndex = from.index.coerceIn(0, lastIndex)
            val toIndex = to.index.coerceIn(0, lastIndex)
            if (fromIndex in indices && toIndex in indices) {
                add(toIndex, removeAt(fromIndex))
            }
        }
    }

    // 拖拽结束后持久化排序
    LaunchedEffect(reorderableState.isAnyItemDragging) {
        if (!reorderableState.isAnyItemDragging) {
            val orderedUrls = localSets.map { it.sourceUrl }
            if (orderedUrls != sets.map { it.sourceUrl }) {
                onReorderSets(orderedUrls)
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(modifier = Modifier.weight(1f, fill = false)) {
            // 左右留白加在列表内容的 contentPadding 上，而不是外面的容器上：
            // 容器留在面板边缘，滚动条才能贴着面板右缘走
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = AppSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                items(localSets, key = { it.sourceUrl }) { set ->
                    ReorderableItem(reorderableState, key = set.sourceUrl) { isDragging ->
                        SetItem(
                            set = set,
                            isDragging = isDragging,
                            onToggle = { onToggleSet(set.sourceUrl, it) },
                            onClick = { onSetClick(set.sourceUrl) },
                            onRename = { onRenameSet(set.sourceUrl) },
                            onDelete = { onDeleteSet(set.sourceUrl) },
                            dragModifier = Modifier
                                .zIndex(if (isDragging) 1f else 0f)
                                .longPressDraggableHandle(
                                    onDragStarted = {
                                        hapticFeedback.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                                    },
                                    onDragStopped = {
                                        hapticFeedback.performHapticFeedback(HapticFeedbackType.GestureEnd)
                                    },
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
        Spacer(modifier = Modifier.height(AppSpacing.sm))
        // 三个入口的文案都在 6~7 个字，横排三等分后每格不到 110dp，按钮文字会被截断，
        // 所以改成整宽纵排—— 的按钮组在窄容器里也是这个排法
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.lg)
                .padding(bottom = AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            OutlinedButton(onClick = onCreateCustomSet, modifier = Modifier.fillMaxWidth()) { Text(text = stringResource(R.string.homepage_new_custom_set)) }
            OutlinedButton(onClick = onBrowseSources, modifier = Modifier.fillMaxWidth()) { Text(text = stringResource(R.string.homepage_browse_source_modules)) }
            OutlinedButton(onClick = onBrowseRssSources, modifier = Modifier.fillMaxWidth()) { Text(text = stringResource(R.string.homepage_browse_rss_source_modules)) }
        }
    }
}

/**
 * 单个集项的 UI 组件。
 * 以卡片形式展示集名称和模块数量，支持长按拖拽排序。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SetItem(
    set: HomepageSourceManageUi,
    isDragging: Boolean,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    dragModifier: Modifier,
) {

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(dragModifier)
        .clickable(onClick = { (onClick)?.invoke() }),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(AppSpacing.lg)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // 拖拽手柄图标（整卡长按即可拖，这里只是给个可见的提示）
                        Icon(imageVector = Icons.Outlined.DragIndicator, contentDescription = stringResource(R.string.homepage_drag_sort), modifier = Modifier.size(AppIcons.sm), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.width(AppSpacing.sm))
                        // 集名称和模块数量
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = set.sourceName,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Medium,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.homepage_module_count, set.moduleCount),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                    maxLines = 1,
                                )
                                // 集类型标识标签
                                val typeLabel = when (set.sourceType) {
                                    "book" -> "书源集"
                                    "rss" -> "订阅源集"
                                    else -> null
                                }
                                if (typeLabel != null) {
                                    SetTypeBadge(text = typeLabel)
                                }
                            }
                        }
                        // 重命名按钮
                        IconButton(onClick = onRename) {
                            Icon(imageVector = Icons.Outlined.Edit, contentDescription = stringResource(R.string.homepage_rename), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        // 删除按钮
                        IconButton(onClick = onDelete) {
                            Icon(imageVector = Icons.Outlined.Delete, contentDescription = stringResource(R.string.homepage_delete), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        // 启用/禁用开关
                        Switch(checked = set.isSelected, onCheckedChange = onToggle)
                    }

        }
    }
}

/**
 * 集类型标签：全圆角小胶囊，底色取槽位 `secondary`、文字取 `secondaryForeground`。
 *
 * 不用标签片——那个是可点击的筛选 chip（28dp 高、带描边），
 * 这里是纯展示的角标，跟在 12sp 的说明文字后面不该再占 28dp。
 */
@Composable
private fun SetTypeBadge(text: String) {

    Box(
        modifier = Modifier
            .background(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(999.dp))
            .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xxs),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall.copy(
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            ),
            maxLines = 1,
        )
    }
}
