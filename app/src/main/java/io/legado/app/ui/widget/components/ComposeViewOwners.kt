package io.legado.app.ui.widget.components

import android.content.Context
import android.content.ContextWrapper
import android.view.View
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.findViewTreeViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.findViewTreeSavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/**
 * 给挂在**已有视图树**里的 [ComposeView] 补三件套（Lifecycle / ViewModelStore /
 * SavedStateRegistry）。
 *
 * 组合建立时要向上找 `ViewTreeLifecycleOwner` 取 recomposer，找不到直接抛
 * `IllegalStateException: ViewTreeLifecycleOwner not found from <view>`。Activity / Fragment
 * 的视图树自带这一套，只要宿主把 ComposeView `addView` 到页面里就没问题——这个扩展是给
 * 「ComposeView 自己就是这棵子树的顶」、但又要按帧立刻建组合的场合兜底的。
 *
 * 浮层宿主（`PopupWindow` / `WindowManager.addView`）不要用这个，用
 * [installViewTreeOwnersToWindowRoot]。
 *
 * @param anchor 页面里已经在视图树上的 View（一般传 `android.R.id.content` 或宿主根视图）；
 * @param fallbackContext 取不到时退到 Context 链上找 `LifecycleOwner` 等（Activity 本身就是）。
 */
internal fun ComposeView.installViewTreeOwnersFrom(
    anchor: View,
    fallbackContext: Context = context,
) {
    resolveViewTreeOwnerSet(anchor, fallbackContext).applyIfAbsentTo(this)
}

/**
 * 把三件套沿 parent 链补到窗口根视图（`PopupWindow` 的 `PopupDecorView`、`WindowManager`
 * 独立窗口的根），只补还没有 owner 的层——已有 owner 的层（例如 Activity 的 decor）原样保留。
 *
 * 为什么不能只补自己：Compose 取 recomposer 是从**窗口根视图**开始找 owner 的，所以异常里的
 * `<view>` 是 decor 而不是 ComposeView——
 * `IllegalStateException: ViewTreeLifecycleOwner not found from android.widget.PopupWindow$PopupDecorView`
 * （2026-11-14 键盘工具栏 `KeyboardToolPop` 实机崩溃；栈里 `WindowRecomposer_androidKt.getWindowRecomposer`
 * 的 receiver 就是 decor，只给自己打标的那版因此没修好）。
 *
 * 调用时机：`PopupWindow.showAtLocation()` **返回之后**。`show` 只是同步把 decor 建好并交给
 * WindowManager，真正的 `onAttachedToWindow` 要等下一帧的 `Choreographer.doFrame`（崩溃栈正是
 * 这条路径），所以这会儿 parent 链已经完整、组合还没建，正好补标。
 */
internal fun View.installViewTreeOwnersToWindowRoot(
    anchor: View,
    fallbackContext: Context = context,
) {
    val ownerSet = resolveViewTreeOwnerSet(anchor, fallbackContext)
    var current: View? = this
    while (current != null) {
        ownerSet.applyIfAbsentTo(current)
        current = current.parent as? View
    }
}

/** 三件套的一次性快照；哪一件没取到就不写哪一件，交给 Compose 自己按需报错 */
private class ViewTreeOwnerSet(
    private val lifecycleOwner: LifecycleOwner?,
    private val viewModelStoreOwner: ViewModelStoreOwner?,
    private val savedStateRegistryOwner: SavedStateRegistryOwner?,
) {

    /**
     * 只填空缺：`findViewTreeXxx` 会一路向上找，能查到就说明这棵子树已经有 owner 了，
     * 覆盖上去反而会把更精确的那个（Activity / Fragment 自己的）换掉。
     */
    fun applyIfAbsentTo(view: View) {
        if (view.findViewTreeLifecycleOwner() == null) {
            lifecycleOwner?.let { view.setViewTreeLifecycleOwner(it) }
        }
        if (view.findViewTreeViewModelStoreOwner() == null) {
            viewModelStoreOwner?.let { view.setViewTreeViewModelStoreOwner(it) }
        }
        if (view.findViewTreeSavedStateRegistryOwner() == null) {
            savedStateRegistryOwner?.let { view.setViewTreeSavedStateRegistryOwner(it) }
        }
    }
}

private fun resolveViewTreeOwnerSet(anchor: View, fallbackContext: Context): ViewTreeOwnerSet {
    val ownerContext = fallbackContext.findOwnerContext()
    return ViewTreeOwnerSet(
        lifecycleOwner = anchor.findViewTreeLifecycleOwner()
            ?: ownerContext as? LifecycleOwner,
        viewModelStoreOwner = anchor.findViewTreeViewModelStoreOwner()
            ?: ownerContext as? ViewModelStoreOwner,
        savedStateRegistryOwner = anchor.findViewTreeSavedStateRegistryOwner()
            ?: ownerContext as? SavedStateRegistryOwner,
    )
}

private tailrec fun Context.findOwnerContext(): Context = when (this) {
    is LifecycleOwner, is ViewModelStoreOwner, is SavedStateRegistryOwner -> this
    is ContextWrapper -> baseContext.findOwnerContext()
    else -> this
}
