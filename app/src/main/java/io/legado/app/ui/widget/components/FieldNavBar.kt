package io.legado.app.ui.widget.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.legado.app.ui.theme.AppSpacing

/**
 * 编辑页的规则字段快速定位条。
 *
 * 编辑页一个页签下有 4~15 个规则框，规则框又是多行、高度不一，滚到某个字段要盲翻。
 * 这里把当前页签的全部字段做成胶囊排一行，点哪个跳哪个，反向地滚列表时高亮跟着走。
 *
 * 三个约定：
 * 1. **选中态交给 M3 [FilterChip]**：选中走 `secondaryContainer` 底/`onSecondaryContainer`
 *    字，未选中走 outline 描边与 `onSurfaceVariant` 字，state layer 由 M3 负责。
 *    去描边（`border = null`）靠色阶区分选中，避免浅色底上多一圈线。
 * 2. **只在选中项移出可视区时才滚**：字段随手指滚动逐个变化，每次都滚会让胶囊条
 *    一直抖；已看得见就不动。
 * 3. **滚动行为由调用方决定**：本组件只管高亮与点击，不持有列表状态，避免把
 *    「列表怎么滚」的策略拆到两个文件里。
 *
 * @param labels 当前页签的字段名，顺序即列表项顺序
 * @param selectedIndex 当前高亮下标，通常取列表首个可见项的下标
 * @param onSelect 点击某个胶囊，参数为该字段在列表中的下标
 */
@Composable
fun FieldNavBar(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 空页签（如订阅源的 WEB_VIEW 之外没有字段时）整条不占位置
    if (labels.isEmpty()) return
    val state = rememberLazyListState()
    LaunchedEffect(selectedIndex, labels.size) {
        if (selectedIndex !in labels.indices) return@LaunchedEffect
        val visible = state.layoutInfo.visibleItemsInfo
        if (visible.any { it.index == selectedIndex }) return@LaunchedEffect
        // 停靠左侧：右侧留出后续字段，视线不来回跳
        state.animateScrollToItem(selectedIndex)
    }
    LazyRow(
        state = state,
        modifier = modifier.fillMaxWidth(),
        // 与页面其余内容同一左右留白，胶囊条看起来是页面的一部分而不是漂浮层
        contentPadding = PaddingValues(
            start = AppSpacing.lg,
            top = AppSpacing.xs,
            end = AppSpacing.lg,
            bottom = AppSpacing.sm,
        ),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        itemsIndexed(labels) { index, label ->
            FilterChip(
                selected = index == selectedIndex,
                onClick = { onSelect(index) },
                label = { Text(label) },
                border = null,
            )
        }
    }
}
