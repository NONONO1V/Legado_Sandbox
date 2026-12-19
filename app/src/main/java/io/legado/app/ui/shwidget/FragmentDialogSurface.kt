package io.legado.app.ui.shwidget

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import io.legado.app.ui.theme.appRadius
import androidx.compose.material3.MaterialTheme
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.fragment.app.DialogFragment
import io.legado.app.R
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.utils.setLayout
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.padding

/**
 * Compose 弹窗 Fragment 的统一窗口设置，与 [FragmentDialogSurface] 配套。
 *
 * Fragment 本身就是弹窗窗口，内容层不该再开一层 `androidx.compose.ui.window.Dialog`
 * （那会叠两层遮罩、两套返回键/外部点击处理）。窗口设成**全屏透明**，让面板自己按
 * 原来的 fraction 定尺寸——这样拆壳前后的面板宽度、居中位置、遮罩范围都保持一致。
 *
 * 必须做的两件「去底色」：`io.legado.app.base.BaseDialogFragment`
 * 在 `onViewCreated` 里给 ComposeView 设了不透明的主题底色，不覆盖回透明，圆角外会
 * 露出一个方块；`decorView` 的默认 padding 会把面板挤离屏幕边缘。
 *
 * 墨水屏灰阶由 `io.legado.app.base.BaseDialogFragment` 的
 * `EInkRender.applyRootLayer()` 挂在窗口 content 上，**内容层不要再贴 `eInkGrayscale`**——
 * 那原本是给内层独立窗口补的，现在重复贴会叠两层灰阶。
 *
 * @param dimBehind 是否压暗正文；贴着正文的底部条可传 false
 * @param dismissOnClickOutside 点窗口外是否关闭；进度类弹窗传 false
 */
fun DialogFragment.setupFragmentDialogWindow(
    dimBehind: Boolean = true,
    dismissOnClickOutside: Boolean = true,
) {
    dialog?.window?.run {
        setBackgroundDrawableResource(R.color.transparent)
        decorView.setPadding(0, 0, 0, 0)
        if (!dimBehind) {
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            val attr = attributes
            attr.dimAmount = 0f
            attributes = attr
        }
    }
    view?.setBackgroundColor(android.graphics.Color.TRANSPARENT)
    dialog?.setCanceledOnTouchOutside(dismissOnClickOutside)
    setLayout(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT,
    )
}

/**
 * Compose 弹窗 Fragment 的**无窗口**面板外壳。
 *
 * 与对话框同源
 * （都是面板 + 对话框标题），区别只在**不建第二个窗口**：外层是一个
 * 铺满 Fragment 窗口的透明遮罩，点它关闭；面板按 [widthFraction] / [heightFraction]
 * 定尺寸后居中（或贴底）。配合 [setupFragmentDialogWindow] 使用。
 *
 * 从面板内部弹出的二级确认框仍用对话框等常规组件——它们是从这个窗口里另开的
 * 独立弹层，不属于「Fragment 内容层套壳」。
 *
 * @param bottomAligned 贴底形态：面板靠下、只圆上两角，用于替代底部面板
 * @param widthFraction 面板宽度占窗口比（拆壳前 `Dialog` 里的 `fillMaxWidth(x)` 原样传进来）
 * @param minWidth 面板最小宽，与 [maxWidth] 一起对齐对话框的 `sizeIn` 口径
 * @param maxWidth 面板最大宽：两者都不传时只按 [widthFraction] 撑开；传了就在宽屏上封顶，
 *   实际宽度为 `widthFraction × min(可用宽, maxWidth)`——窄屏仍按比例，宽屏停在比例乘以封顶值
 * @param heightFraction 面板高度占窗口比；与 [heightDp] 二选一，都为 null 时按内容收缩
 * @param maxHeightFraction 面板最高占窗口比，超出由 [content] 自己滚动
 * @param title 非空时渲染统一标题行；自定义标题栏（如多选弹窗）传 null 自己画
 * @param buttons 底部按钮行，放到 `Arrangement.End` 的 Row 里（用对话框按钮行）
 */
@Composable
fun FragmentDialogSurface(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    dismissOnClickOutside: Boolean = true,
    bottomAligned: Boolean = false,
    widthFraction: Float = 1f,
    minWidth: Dp = Dp.Unspecified,
    maxWidth: Dp = Dp.Unspecified,
    heightFraction: Float? = null,
    heightDp: Dp? = null,
    maxHeightFraction: Float? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentPadding: PaddingValues = PaddingValues(AppSpacing.lg),
    borderWidth: Dp = 1.dp,
    title: String? = null,
    subtitle: String? = null,
    titleActions: (@Composable RowScope.() -> Unit)? = null,
    buttons: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {

    val shape: Shape = if (bottomAligned) {
        // 贴底面板只圆朝里的那一侧，下缘与屏幕齐平
        RoundedCornerShape(topStart = appRadius(), topEnd = appRadius())
    } else {
        // M3 原生 shapes：随主题圆角档位联动，等价于旧的 RoundedCornerShape(appRadius())
        MaterialTheme.shapes.large
    }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (dismissOnClickOutside) {
                    // 全屏遮罩只负责点外部关闭，不画按压态（否则整屏闪一块色）
                    Modifier.clickable(
                        interactionSource = null,
                        indication = null,
                        onClick = onDismiss,
                    )
                } else {
                    Modifier
                },
            ),
        contentAlignment = if (bottomAligned) {
            Alignment.BottomCenter
        } else {
            Alignment.Center
        },
    ) {
                Surface(
            modifier = modifier


                .clickable(interactionSource = null, indication = null, onClick = {})


                .widthIn(min = minWidth, max = maxWidth)
                .fillMaxWidth(widthFraction)
                .then(
                    when {
                        heightDp != null -> Modifier.height(heightDp)
                        heightFraction != null -> Modifier.fillMaxHeight(heightFraction)
                        else -> Modifier.wrapContentHeight()
                    },
                )
                .then(
                    if (maxHeightFraction != null) {
                        Modifier.heightIn(max = maxHeight * maxHeightFraction)
                    } else {
                        Modifier
                    },
                )




                .then(
                    if (bottomAligned) {
                        Modifier.heightIn(
                            max = LocalConfiguration.current.screenHeightDp.dp *
                                AppDimens.PANEL_MAX_HEIGHT_FRACTION,
                        )
                    } else {
                        Modifier
                    },
                ),
            color = containerColor,
            shape = shape,
            border = if (borderWidth > 0.dp) BorderStroke(borderWidth, MaterialTheme.colorScheme.outlineVariant) else null,
        ) {
            Column(modifier = Modifier.padding(contentPadding)) {

                            if (title != null) {
                                                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.titleLarge.copy(color = MaterialTheme.colorScheme.primary),
                                            maxLines = 2,
                                        )
                                        if (subtitle != null) {
                                            Spacer(modifier = Modifier.height(AppSpacing.xxs))
                                            Text(
                                                text = subtitle,
                                                style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                                                maxLines = 2,
                                            )
                                        }
                                    }
                                    titleActions?.invoke(this)
                                }
                                Spacer(modifier = Modifier.height(AppSpacing.md))
                            }
                            content()
                            if (buttons != null) {
                                Spacer(modifier = Modifier.height(AppSpacing.lg))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically,
                                    content = buttons,
                                )
                            }

            }
        }
    }
}
