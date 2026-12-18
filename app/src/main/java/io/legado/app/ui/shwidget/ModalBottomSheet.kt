package io.legado.app.ui.shwidget

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.legado.app.ui.widget.components.M3Sheet
/**
 * 底部面板：内部委托 M3 `ModalBottomSheet`，对外 API 保持不变。
 *
 * 对 M3 `ModalBottomSheet` 的轻封装：内部委托原生 BottomSheet + 手势，
 * 圆角/底色/灰阶由 M3 主题统一提供；标题栏固定在顶部、内容独立滚动，
 * 调用方无需关心底层实现。
 *
 * 新代码可直接用 M3 `ModalBottomSheet`，本封装仅保留以兼容既有调用点。
 *
 * @param show 是否展示；false 时什么都不渲染
 * @param onDismissRequest 收起动画播完后的回调，调用方在此把 `show` 置 false
 * @param title 面板标题
 * @param modifier 修饰符
 * @param startAction 标题行左侧槽（如返回按钮），可空
 * @param endAction 标题行右侧槽（如确定按钮），可空
 * @param content 面板内容，自带纵向滚动；不要在里面再放无限高度的 LazyColumn
 */
@Composable
fun ModalBottomSheet(
    show: Boolean,
    onDismissRequest: () -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    startAction: (@Composable () -> Unit)? = null,
    endAction: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    M3Sheet(
        show = show,
        onDismissRequest = onDismissRequest,
        title = title,
        modifier = modifier,
        startAction = startAction,
        endAction = endAction,
        content = content,
    )
}
