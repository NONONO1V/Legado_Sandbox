@file:OptIn(ExperimentalMaterial3Api::class)

package io.legado.app.ui.main.bookshelf.style1

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.legado.app.ui.theme.AppSpacing
import androidx.compose.material3.ripple
import androidx.compose.ui.draw.clip

/**
 * 书架顶栏下方的两行导航：分组 Tab 与二级标签 chip。
 *
 * UI 直用 Material 3：分组行走 [PrimaryScrollableTabRow] + [Tab]（按内容宽度、靠左堆叠、
 * 原生 state layer、自定义短下划线），标签行走 [FilterChip]。配色与排版全部取 `MaterialTheme`。
 * 行为口径（切分组、长按编辑、标签筛选）保持不变。
 */
@Composable
internal fun BookshelfBar(
    groupNames: List<String>,
    selectedGroupIndex: Int,
    showGroupTabs: Boolean,
    onGroupClick: (Int) -> Unit,
    onGroupLongClick: (Int) -> Unit,
    tagLabels: List<String>,
    selectedTagIndex: Int,
    showTagBar: Boolean,
    onTagClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasTabs = showGroupTabs && groupNames.isNotEmpty()
    val hasTags = showTagBar && tagLabels.isNotEmpty()
    if (!hasTabs && !hasTags) return
    // 背景不在这里铺：MainRoot 的壁纸层已统一铺顶栏同色底，
    // 这里再画一层会在半透明顶栏（alpha<100）时与容器底叠加成 C×(2α−α²)，比单层深
    Column(modifier = modifier) {
        if (hasTabs) {
            GroupTabRow(
                groupNames = groupNames,
                selectedIndex = selectedGroupIndex,
                onClick = onGroupClick,
                onLongClick = onGroupLongClick,
            )
        }
        if (hasTags) {
            TagChipRow(
                tagLabels = tagLabels,
                selectedIndex = selectedTagIndex,
                onClick = onTagClick,
                hasTabsAbove = hasTabs,
            )
        }
    }
}

/**
 * 分组 Tab 行：[PrimaryScrollableTabRow] 按内容宽度排列、靠左堆叠，选中态「粗体文字 + 深色短下划线」，
 * 底部保留一条浅色分隔线。分组较多时可横向滚动，选中项由组件自动滚入视野。
 *
 * 用 [PrimaryScrollableTabRow] 而非 [androidx.compose.material3.PrimaryTabRow]：不要均分铺满——
 * 前者按内容收窄、靠左堆叠、不撑满整行；后者把每个 tab 撑到 1/n 行宽。
 * edgePadding 取 0、左留白交给外层 horizontal padding，与下方标签 chip 行的 `start` 对齐；
 * 若用 M3 默认的 52dp，首个 tab 会被推到远离左边的位置。
 *
 * indicator 自定义而非用 M3 默认整格宽：下划线只覆盖文字宽度，
 * 用 `TabIndicatorScope.tabIndicatorOffset` 定位后套一层 padding 收窄，配 primary 深色 + 顶部圆角。
 *
 * 长按编辑分组用 [combinedClickable] 挂在 [Tab] 的内容层（M3 Tab 本身没有长按回调）；
 * 点击交给 [Tab] 自己的 onClick，长按由内容层处理，两者互不干扰。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GroupTabRow(
    groupNames: List<String>,
    selectedIndex: Int,
    onClick: (Int) -> Unit,
    onLongClick: (Int) -> Unit,
) {
    PrimaryScrollableTabRow(
        selectedTabIndex = selectedIndex,
        modifier = Modifier.padding(
            horizontal = AppSpacing.lg,
            vertical = AppSpacing.xs,
        ),
        // 左留白交给外层 horizontal padding，与下方标签 chip 行对齐；不用 M3 默认 52dp
        edgePadding = 0.dp,
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.primary,
        indicator = {
            Box(
                Modifier
                    .tabIndicatorOffset(selectedIndex)
                    .padding(horizontal = AppSpacing.lg)
                    .height(3.dp)
                    .background(
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp),
                    ),
            )
        },
    ) {
        groupNames.forEachIndexed { index, name ->
            val selected = index == selectedIndex
            Tab(
                selected = selected,
                onClick = { onClick(index) },
                text = {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        ),
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .combinedClickable(
                                interactionSource = null,
                                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                                onClick = { onClick(index) },
                                onLongClick = { onLongClick(index) },
                            )
                            .padding(horizontal = AppSpacing.xs),
                    )
                },
            )
        }
    }
}

/**
 * 二级标签 chip 行：横向可滚，选中项走 M3 [FilterChip] 的 selected 态。
 *
 * 上边距分两种情况：上方有分组 Tab 行时取 0——间距已由 Tab 行的 bottom 提供；
 * 上方没有 Tab 行（下拉选分组模式）时取 [AppSpacing.sm]，否则 chip 行会贴到顶栏分隔线。
 *
 * 用 LazyRow 而不是 Row + horizontalScroll：选中项变化时要能滚进视野。选中项已可见
 * 就不动（免得点末尾项整条跳回最左），首帧还没量出任何项时直接 scrollToItem 落位。
 */
@Composable
private fun TagChipRow(
    tagLabels: List<String>,
    selectedIndex: Int,
    onClick: (Int) -> Unit,
    hasTabsAbove: Boolean,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(selectedIndex, tagLabels.size) {
        if (selectedIndex !in tagLabels.indices) return@LaunchedEffect
        val info = listState.layoutInfo
        if (info.visibleItemsInfo.any { it.index == selectedIndex }) return@LaunchedEffect
        if (info.totalItemsCount == 0) {
            listState.scrollToItem(selectedIndex)
        } else {
            listState.animateScrollToItem(selectedIndex)
        }
    }
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        state = listState,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        contentPadding = PaddingValues(
            start = AppSpacing.lg,
            end = AppSpacing.lg,
            top = if (hasTabsAbove) 0.dp else AppSpacing.sm,
            bottom = AppSpacing.xs,
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        itemsIndexed(
            items = tagLabels,
            // 标签名允许重名（用户可自建），索引参与 key 防重复
            key = { index, label -> "$index-$label" },
        ) { index, label ->
            FilterChip(
                selected = index == selectedIndex,
                onClick = { onClick(index) },
                label = { Text(label, maxLines = 1) },
            )
        }
    }
}
