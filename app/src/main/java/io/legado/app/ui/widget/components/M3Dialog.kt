package io.legado.app.ui.widget.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import io.legado.app.ui.theme.AppSpacing

/**
 * M3 居中对话框：基于原生 [BasicAlertDialog]，取代自绘的面板外壳。
 *
 * 原生对话框自带遮罩、圆角、进出动画、点遮罩/返回键关闭；外壳只负责把标题行、
 * 内容、底栏按 Material 3 对话框的排布拼起来。与 [M3Sheet] 的分工：
 * - [M3Sheet] 是贴底抽屉（ModalBottomSheet），适合长列表/顶部拖拽关闭；
 * - [M3Dialog] 是居中对话框，适合表单、取值这类需要聚焦、内容适中的弹窗。
 *
 * 宿主 [androidx.fragment.app.DialogFragment] 需配 `setupSheetWindow()` 把窗口退成全屏
 * 透明壳（dim=0），让本组件独占遮罩与手势，避免双窗口/双遮罩；与 [M3Sheet] 同一口径。
 *
 * - 标题行（[title] + [subtitle] + [startAction] + [endAction]）由本组件拼装，
 *   [title] 为 null 时整行不渲染；
 * - [content] 在 `ColumnScope` 内，可用 `weight(1f)` 吃掉剩余高度；
 * - [bottomBar] 常驻内容底部、不随内容滚动，适合放取消/确认按钮；
 * - [maxHeightFraction] 配合 [fillHeight] 控制对话框高度：默认（false）只按屏幕比例封顶、
 *   内容自适应，超出时由 [content] 自行滚动；传 true 则固定占该比例高度，供
 *   [content] 用 `weight(1f)` 填满剩余空间。
 *
 * @param show 是否展示；false 时什么都不渲染
 * @param onDismissRequest 关闭回调（点遮罩/返回键），调用方在此 dismiss
 * @param title 对话框标题；null 时不渲染标题行
 * @param subtitle 标题下方副标题；null 时不渲染
 * @param startAction 标题行左侧槽（如返回箭头）
 * @param endAction 标题行右侧槽
 * @param bottomBar 内容底部常驻槽
 * @param widthFraction 对话框宽度占屏比；传给需要露出背景正文的弹窗时可调小
 * @param maxHeightFraction 对话框高度占屏比；null 表示不限制
 * @param fillHeight true 时固定占 [maxHeightFraction] 屏高（内容用 weight 填充）
 * @param content 对话框内容
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun M3Dialog(
    show: Boolean,
    onDismissRequest: () -> Unit,
    title: String? = null,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    startAction: (@Composable () -> Unit)? = null,
    endAction: (@Composable () -> Unit)? = null,
    bottomBar: (@Composable ColumnScope.() -> Unit)? = null,
    widthFraction: Float = 0.92f,
    maxHeightFraction: Float? = null,
    fillHeight: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!show) return
    val heightFraction = maxHeightFraction?.coerceIn(0f, 1f)
    // Surface 承担高度约束，内部 Column 填满它——这样 content 的 weight(1f) 才有确定高度可分配。
    // fillHeight 时固定占屏高比例（信息页这类内容用 weight 填满）；否则只按屏高封顶、内容自适应。
    val surfaceModifier = modifier
        .fillMaxWidth(widthFraction.coerceIn(0f, 1f))
        .then(
            when {
                heightFraction == null -> Modifier
                fillHeight -> Modifier.fillMaxHeight(heightFraction)
                else -> Modifier.heightIn(
                    max = LocalConfiguration.current.screenHeightDp.dp * heightFraction,
                )
            },
        )
    val columnModifier = if (fillHeight && heightFraction != null) Modifier.fillMaxSize() else Modifier
    BasicAlertDialog(
        onDismissRequest = onDismissRequest,
        modifier = Modifier.fillMaxWidth(),
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = surfaceModifier,
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(modifier = columnModifier) {
                if (title != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (startAction != null) startAction()
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = AppSpacing.sm),
                        ) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                maxLines = 2,
                            )
                            if (subtitle != null) {
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                    maxLines = 2,
                                    modifier = Modifier.padding(top = AppSpacing.xxs),
                                )
                            }
                        }
                        if (endAction != null) endAction()
                    }
                }
                content()
                if (bottomBar != null) bottomBar()
            }
        }
    }
}
