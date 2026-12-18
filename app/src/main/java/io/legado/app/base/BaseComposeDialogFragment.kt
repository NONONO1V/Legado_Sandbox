package io.legado.app.base

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import io.legado.app.R
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.theme.LegadoTheme

/**
 * Compose 弹窗基类。
 *
 * **全项目唯一真源**：所有 Compose 弹窗 Fragment 都继承本类。历史上
 * `ui.widget.components.dialog` 下还有一个同名基类（覆写 `DialogContent()`、
 * 构造参数传 0），已删除并统一到本类；不要再新建第二套弹窗 Fragment 基类。
 *
 * 沿用 [BaseDialogFragment] 的窗口/墨水屏/遮罩处理，只把内容层换成 Compose：
 * 子类覆写 [ComposeDialogContent]，不再碰任何 XML 布局。
 *
 * [ComposeDialogContent] 里**直接画面板**（面板、
 * `ReadConfigDialogSurface` 等），不要再套对话框 /
 * `androidx.compose.ui.window.Dialog` 等：Fragment 本身已经是弹窗窗口，
 * 再开一层会出现双窗口/双遮罩。从面板里弹出的二级确认弹窗不在此列。
 * 窗口尺寸/底色由子类的 `onStart` 设置（如 `setupReadConfigWindow()`）。
 *
 * 与 Compose 页面的基类 [BaseComposeActivity] 对称：
 * ```kotlin
 * class FooDialog : BaseComposeDialogFragment() {
 *     @Composable
 *     override fun ComposeDialogContent() { … }
 * }
 * ```
 *
 * 尺寸仍由 [BaseDialogFragment] 的 `setLayout()` 在 `onStart` 里给（弹窗是独立窗口，
 * Compose 的 `fillMaxSize` 只能吃满窗口，决定不了窗口本身多大）。
 */
abstract class BaseComposeDialogFragment : BaseDialogFragment(R.layout.dialog_compose_host) {

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = ComposeView(requireContext()).apply {
        // 跟随 Fragment 的 viewLifecycle 释放组合，避免弹窗反复开关时泄漏
        setViewCompositionStrategy(
            ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed,
        )
        setContent {
            LegadoTheme {
                ComposeDialogContent()
            }
        }
    }

    final override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) = Unit

    /**
     * 面板自己画圆角时清掉窗口与根 `ComposeView` 的主题底色。
     *
     * [BaseDialogFragment.onViewCreated] 会给根视图刷一层不透明的 `backgroundColor`，
     * 窗口本身还有系统默认的方形背景；只清其中一个，圆角外都会留下一圈直角方块。
     * 子类在 `onStart` 里 `super.onStart()` 之后、`setLayout` 之前调它即可。
     * 墨水屏除外：那层 `bg_eink_border_*` 描边由基类挂在 ON_START，是面板外观的一部分。
     *
     * 已有成套窗口设置（`setupReadConfigWindow` / `setupFragmentDialogWindow`）的弹窗
     * 不要重复调，那两个函数已经各自处理了透明底色与窗口尺寸。
     */
    protected fun clearWindowBackdrop() {
        dialog?.window?.setBackgroundDrawableResource(R.color.transparent)
        if (!AppConfig.isEInkMode) {
            view?.setBackgroundColor(android.graphics.Color.TRANSPARENT)
        }
    }

    @Composable
    abstract fun ComposeDialogContent()
}
