package io.legado.app.ui.widget.components

import android.view.ViewGroup
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.core.view.WindowCompat
import androidx.fragment.app.DialogFragment
import io.legado.app.R
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.utils.setLayout

/**
 * 宿主 [DialogFragment] 承载 [M3Sheet] 时的窗口设置。
 *
 * M3 原生 `ModalBottomSheet` 自己在 Compose 层画遮罩、圆角、下拉手势，因此外层
 * Fragment 窗口要退成全屏透明壳：背景透明、dim=0、根视图透明、满屏铺开，并关掉
 * decor 拟合系统栏（让 sheet 按 WindowInsets 自行避让）。这样只有一层遮罩、一套
 * 返回键/外部点击处理，避免自绘面板时代常见的双窗口/双遮罩。
 *
 * 与 `BlockRuleConfigDialog.onStart()` 同一口径，调用方在 `onStart` 里 `super` 之后调。
 */
fun DialogFragment.setupSheetWindow() {
    dialog?.window?.let { window ->
        window.setBackgroundDrawableResource(R.color.transparent)
        window.setDimAmount(0f)
        WindowCompat.setDecorFitsSystemWindows(window, false)
    }
    view?.setBackgroundColor(android.graphics.Color.TRANSPARENT)
    setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
}

/**
 * 底部面板：基于 M3 原生 [ModalBottomSheet]，取代旧版自绘 Drawer。
 *
 * 对外签名保持不变，调用点零改动；内部改用 M3 的模态底部面板：自带进出动画、
 * 下拉关闭、点遮罩/返回键关闭，符合 Material You 交互。
 *
 * - 标题行（[title] + [subtitle] + [startAction] + [endAction]）由本组件在内容顶部拼装，
 *   [title] 为 null 时整行不渲染；[subtitle] 非空时在标题下方补一行副标题；
 * - [scrimColor] 透传给原生遮罩；[maxHeightFraction] 用内容最大高度约束实现；
 * - 滑条状态用 `rememberBottomSheetState`，只开放 `Hidden` / `Expanded` 两档，
 *   等价于旧 `skipPartiallyExpanded = true`；
 * - [inWindow] 为旧自绘实现遗留参数，原生 ModalBottomSheet 始终在独立窗口，
 *   该参数保留仅为兼容调用点签名，不再产生影响。
 *
 * @param show 是否展示；false 时什么都不渲染
 * @param onDismissRequest 关闭回调，调用方在此把 `show` 置 false
 * @param title 面板标题；null 时不渲染标题行
 * @param subtitle 标题下方的副标题；null 时不渲染
 * @param startAction 标题行左侧槽（如关闭按钮）
 * @param endAction 标题行右侧槽（如确定按钮）
 * @param scrimColor 遮罩色；null 表示不压暗背景
 * @param maxHeightFraction 内容最大高度占屏比，默认 1f
 * @param content 面板内容
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun M3Sheet(
    show: Boolean,
    onDismissRequest: () -> Unit,
    title: String? = null,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    startAction: (@Composable () -> Unit)? = null,
    endAction: (@Composable () -> Unit)? = null,
    scrimColor: Color? = Color.Black.copy(alpha = 0.4f),
    inWindow: Boolean = false,
    maxHeightFraction: Float = 1f,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!show) return
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        // 只开放「隐藏 / 完全展开」两档，等价于旧 skipPartiallyExpanded = true；
        // 初始为 Hidden 时 ModalBottomSheet 会在入场时自动展开到 Expanded。
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        ),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        scrimColor = scrimColor ?: Color.Transparent,
    ) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .then(if (maxHeightFraction < 1f) Modifier.fillMaxHeight(maxHeightFraction) else Modifier),
        ) {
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
                            style = MaterialTheme.typography.titleLarge.copy(
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                            ),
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
        }
    }
}
