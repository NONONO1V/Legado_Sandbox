package io.legado.app.ui.widget.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * 有限高内容的竖向滚动区域：内容区滚动，右侧叠 [VerticalScrollbar]。
 *
 * 滚动条用项目统一的 [VerticalScrollbar]
 * （拖拽 / 淡出 / 主题色都与之同源，取 `MaterialTheme.colorScheme`），不再自绘静态细条。
 * 只包有限高内容；无限列表（LazyColumn / LazyVerticalGrid）不要用它，那类自带滚动条。
 *
 * 高度口径：调用方给的是**上限**（`heightIn(max = …)` 或 `Modifier.weight(…, fill = false)`），
 * 内容不满时按内容收起，超出才滚动；别给固定高度。
 *
 * @param contentPadding 内容内边距，只缩进内容，不影响滚动条位置
 * @param scrollbarOutset 滚动条额外向外推出的距离，默认为 0。本组件放在自身带横向内边距的
 *   容器里（典型是弹窗面板的 16dp）时，传容器的横向内边距，把滚动条顶回面板边缘
 * @param state 滚动状态，默认内部 `remember`。需要从外部读滚动位置（如「滚到底收起悬浮层」）
 *   时传自己持有的实例；不要为读位置另加一层 `verticalScroll`，两层滚动会互相抢手势
 */
@Composable
fun ScrollArea(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    state: ScrollState = rememberScrollState(),
    scrollbarOutset: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    // RTL 下「向外」是往左，offset(x) 是绝对方向，跟着翻符号
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val outsetX = if (rtl) -scrollbarOutset else scrollbarOutset
    Box(modifier = modifier) {
        Column(
            // padding 在 verticalScroll 之前：内边距落在视口内侧，滚动条（画在外层 Box）不被一起缩进
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding)
                .verticalScroll(state),
            content = content,
        )
        // 拖柄覆在内容之上；外推只挪滚动条本身，padding 建立的 3dp 留白不跟着变宽。
        // matchParentSize 让轨道只匹配 Box 的实际高度、不参与测量——否则 VerticalScrollbar
        // 内部的 fillMaxHeight 会把 wrapContent 的上一级容器（弹窗面板）撑到 maxHeight 上限，
        // 表现就是登录弹窗内容没几行却占满整屏。上一级高度由内容 Column 决定。
        Box(Modifier.matchParentSize()) {
            VerticalScrollbar(
                state = state,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 3.dp)
                    .offset(x = outsetX),
            )
        }
    }
}
