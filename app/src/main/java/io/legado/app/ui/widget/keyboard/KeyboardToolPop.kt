package io.legado.app.ui.widget.keyboard

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.Window
import android.widget.PopupWindow
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.KeyboardAssist
import io.legado.app.lib.dialogs.SelectItem
import io.legado.app.lib.dialogs.selector
import androidx.compose.material3.ripple
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.widget.components.installViewTreeOwnersToWindowRoot
import io.legado.app.utils.activity
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.windowSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import splitties.systemservices.windowManager
import androidx.compose.material3.MaterialTheme

/**
 * 键盘帮助浮窗：键盘上方那排辅助按键（帮助 / 撤销 / 重做 + 用户自定义按键）。
 *
 * 外壳仍是 [PopupWindow]——换 Dialog 或 Fragment 会把输入法挤掉（它们一抢焦点，输入法就
 * 跟着收起），所以宿主不动。位置也不能再交给 `Gravity.BOTTOM` 自己算：宿主是 edge-to-edge，
 * 窗口是全屏的，输入法盖在窗口上而不是把窗口压小，浮窗落在屏幕底就会被输入法整个盖住，
 * 必须按输入法高度往上抬（见 [onGlobalLayout]）。
 * 内容层从 `RecyclerView` + `RecyclerAdapter` 换成 Compose：按键列表是组合内的状态，
 * 数据流每发一次就重组一次，不再需要 `setItems` + `notifyDataSetChanged` 手工同步。
 * 排布也从「等分格子换行」改成「单行 + 横向滑动」，见 [KeyboardToolContent]。
 */
class KeyboardToolPop(
    private val context: Context,
    private val scope: CoroutineScope,
    private val rootView: View,
    private val callBack: CallBack,
) : PopupWindow(
    // 高度先给 1px，等内容量出自然高度再钉（见 [contentHeight] 的注释）。不能给
    // WRAP_CONTENT：decor 是 FrameLayout，`WRAP_CONTENT` 在 AT_MOST(屏幕高) 下按上限
    // 取用，窗口会被量成整屏——工具栏铺满屏幕、把输入法顶掉，实机表现是「键盘一闪就收」
    ViewGroup.LayoutParams.MATCH_PARENT,
    1,
),
    ViewTreeObserver.OnGlobalLayoutListener {

    /** 自定义按键，按 `serialNo` 升序由数据库给出 */
    private var assists by mutableStateOf<List<KeyboardAssist>>(emptyList())

    private val composeView = ComposeView(context).apply {
        // 高度必须显式写 WRAP_CONTENT：PopupWindow 的 decor 是个 FrameLayout，内容没有
        // LayoutParams 时按 FrameLayout 的默认值 MATCH_PARENT 挂进去。窗口高度由内容回填
        // （见 [contentHeight]），这里只是别让 decor 抢先决定尺寸
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        )
        // 浮窗会在键盘收发时反复 show/dismiss：脱离窗口就释放组合，再显示时按同一份
        // content 重建；按键列表存在组合之外，不会丢
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent {
            LegadoTheme {
                KeyboardToolContent(
                    assists = assists,
                    maxHeightPx = maxToolbarHeight,
                    onHelp = ::helpAlert,
                    onUndo = { callBack.onUndoClicked() },
                    onRedo = { callBack.onRedoClicked() },
                    onSendText = { callBack.sendText(it) },
                    onHeightChanged = { height ->
                        contentHeight = height
                        // 窗口高度跟内容走：窗口初值是 1px，这里钉到位。判据用「窗口高度」
                        // 而不是内容高度——每次 show 后组合会重建、回调再来一次，这时内容
                        // 高度没变但窗口又回到 1px 了。update 会重新布局，挪到下一帧开头
                        if (height > 0 && isShowing && this@KeyboardToolPop.height != height) {
                            rootView.post {
                                if (isShowing && this@KeyboardToolPop.height != height) {
                                    update(ViewGroup.LayoutParams.MATCH_PARENT, height)
                                }
                                applyRootPadding()
                            }
                        }
                    },
                )
            }
        }
    }

    private var mIsSoftKeyBoardShowing = false

    /**
     * 输入法高度（px），由宿主在 `insets` 回调里写（`WindowInsetsCompat.imeHeight`）。
     *
     * 它同时是「输入法是否弹出」的判据、浮窗的抬升量（[onGlobalLayout]）和给宿主补的内边距
     * 基数（[applyRootPadding]）。只在 `onGlobalLayout` 里读，那时候 insets 已经派发完、
     * 值是最新的。
     */
    var initialPadding = 0

    /** 上一次给浮窗设的抬升量，用来判断输入法是不是换了高度 */
    private var appliedImeHeight = -1

    /**
     * 内容自然高度（px），窗口高度与宿主底部内边距都按它来。
     *
     * 不能读视图尺寸：组合在挂到窗口之后才建立，`attachToWindow` 里那次 `measure` 量到
     * 的是 0；也不能信窗口量出来的高度——decor 是 `FrameLayout`，`WRAP_CONTENT` 在
     * `AT_MOST(屏幕高)` 下会按上限取用，量出来就是整屏。只能由内容在布局阶段自己量一次
     * （上限 [maxToolbarHeight]，见 [KeyboardToolContent]）再回填到这里。
     */
    private var contentHeight = 0

    /** 上一次给根视图设的底部内边距，用来避免在布局回调里反复设置引起回环 */
    private var appliedBottomPadding = -1

    init {
        contentView = composeView

        isTouchable = true
        isOutsideTouchable = false
        isFocusable = false
        // 不可聚焦 + INPUT_METHOD_NEEDED：点按键时输入法不收起，光标仍留在原来的输入框里。
        // 它不会让浮窗跑到输入法上面，抬升量得自己算（见 [onGlobalLayout]）
        inputMethodMode = INPUT_METHOD_NEEDED
        upAdapterData()
    }

    /**
     * 挂上布局监听，开始跟随输入法。
     *
     * 调用方必须同时把输入法高度喂给 [initialPadding]（页面里那段
     * `setOnApplyWindowInsetsListenerCompat { softKeyboardTool.initialPadding = insets.imeHeight }`）：
     * 浮窗的显示 / 收起、抬升量、宿主内边距全都只认这个值，不再自己从可见区域反推。
     */
    fun attachToWindow(window: Window) {
        window.decorView.viewTreeObserver.addOnGlobalLayoutListener(this)
    }

    override fun onGlobalLayout() {
        // 输入法高度只认一个来源：宿主在 insets 回调里写的 [initialPadding]。不能用
        // `getWindowVisibleDisplayFrame` 反推——宿主是 edge-to-edge，窗口不会被输入法压小，
        // 可见区域在输入法收发、页面内边距自己变化时会来回跳（2026-11-14 实机日志里同一个
        // 键盘先后报 764 和 -121），报成 -121 就会把浮窗 dismiss、内边距清零，
        // 看起来是「键盘还开着、工具栏却没了」。
        val imeHeight = initialPadding
        val preShowing = mIsSoftKeyBoardShowing
        mIsSoftKeyBoardShowing = imeHeight > 0
        applyRootPadding()
        if (imeHeight > 0) {
            if (!isShowing) {
                // y 在 BOTTOM 引力下是「从底边往上抬」（`Gravity.apply` 里
                // `outRect.bottom = container.bottom - yAdj`）。窗口是全屏的，输入法盖在窗口
                // 上而不是把窗口压小，抬 0 会让浮窗落在屏幕底、整个藏在输入法后面
                showAtLocation(rootView, Gravity.BOTTOM, 0, imeHeight)
                appliedImeHeight = imeHeight
                // 浮窗内容是自己的 PopupDecorView，跟页面视图树断开；Compose 取 recomposer 是从
                // 窗口根视图（decor）开始找 LifecycleOwner 的，不补就抛 IllegalStateException。
                // show() 只同步把 decor 交给 WindowManager，attach 要等下一帧的 doFrame，
                // 所以这会儿 parent 链已经完整、组合还没建，正好沿链补三件套
                composeView.installViewTreeOwnersToWindowRoot(rootView, context)
                // 组合重建前先用上次量到的高度对齐一次，别让窗口停在 1px 等下个回调
                contentHeight.takeIf { it > 0 }?.let {
                    update(ViewGroup.LayoutParams.MATCH_PARENT, it)
                }
            } else if (imeHeight != appliedImeHeight) {
                // 输入法换了高度（切键盘、横竖屏）：跟着挪一次，别让浮窗压在输入法上
                appliedImeHeight = imeHeight
                update(0, imeHeight, ViewGroup.LayoutParams.MATCH_PARENT, height.coerceAtLeast(1))
            }
        } else if (preShowing) {
            dismiss()
        }
    }

    /**
     * 给宿主根视图补出浮窗占了的高度，免得浮窗压在输入框上。
     *
     * 高度从 [contentHeight] 取；内容还没量到（或量出的值超半屏，说明被约束顶满了）
     * 时只补 `initialPadding`。
     */
    private fun applyRootPadding() {
        // 内容高度上限已经在测量侧定死（[maxToolbarHeight]），这里再兜一次底：万一量出
        // 整屏那种离谱值就当没有——页面被顶没会连带输入法一起收掉，看起来就是「键盘一闪就退」
        val toolbarHeight = contentHeight.takeIf { it in 1..maxToolbarHeight * 2 } ?: 0
        val bottom = if (mIsSoftKeyBoardShowing) {
            initialPadding + toolbarHeight
        } else {
            0
        }
        if (bottom == appliedBottomPadding) return
        appliedBottomPadding = bottom
        rootView.setPadding(0, 0, 0, bottom)
    }

    /**
     * 工具栏高度上限：屏幕高的三分之一。
     *
     * 单行横滑后内容只有一行，正常远低于这个值；留着只是兜底——万一哪天按键被写成多行
     * （带换行的字面量）或者有人把它改回多行排布，也不至于把输入法整块盖掉。
     */
    private val maxToolbarHeight: Int by lazy {
        windowManager.windowSize.heightPixels / 3
    }

    /**
     * 拉取自定义按键。旧版在这里 `setItems` 刷适配器；现在是组合状态，
     * `flowByType` 每发一次就重组一次。
     */
    @Suppress("MemberVisibilityCanBePrivate")
    fun upAdapterData() {
        scope.launch {
            appDb.keyboardAssistsDao.flowByType(0).catch {
                AppLog.put("键盘帮助浮窗获取数据失败\n${it.localizedMessage}", it)
            }.flowOn(IO).collect {
                assists = it
            }
        }
    }

    private fun helpAlert() {
        val items = arrayListOf(
            SelectItem(context.getString(R.string.assists_key_config), "keyConfig"),
        )
        items.addAll(callBack.helpActions())
        context.selector(context.getString(R.string.help), items) { _, selectItem, _ ->
            when (selectItem.value) {
                "keyConfig" -> config()
                else -> callBack.onHelpActionSelect(selectItem.value)
            }
        }
    }

    private fun config() {
        composeView.activity?.showDialogFragment(KeyboardAssistsConfig())
    }

    interface CallBack {

        fun helpActions(): List<SelectItem<String>> = arrayListOf()

        fun onHelpActionSelect(action: String)

        fun sendText(text: String)

        fun onUndoClicked()
        fun onRedoClicked()
    }
}

/** 帮助 / 撤销 / 重做三个固定按键的字面量（与旧版一致，不走文案资源） */
private const val HELP_CHAR = "❓"
private const val UNDO_CHAR = "↩\uFE0F"
private const val REDO_CHAR = "↪\uFE0F"

/** 一个格子：按键字面量 + 点击回调 */
private class ToolCell(val label: String, val onClick: () -> Unit)

/**
 * 浮窗内容：单行按键，横向滑动。
 *
 * 按键按文字宽度排（不再等分压缩），所以「一行显示几个」由内容决定——短按键一行能排十来个，
 * 超出一屏就左右滑，不会像等分布局那样把长文字截成省略号。
 *
 * 不用 `LazyRow`：按键总量只有几十个，而懒布局量不出「内容自然高度」（需要有限约束）。
 * 根节点用 `Modifier.layout` 量一次拿到高度回报宿主——窗口高度、页面底部内边距都按它来；
 * 跟着窗口约束走的话首帧只有 1px，内容会被裁掉，也永远量不出真实高度。
 */
@Composable
private fun KeyboardToolContent(
    assists: List<KeyboardAssist>,
    maxHeightPx: Int,
    onHelp: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSendText: (String) -> Unit,
    onHeightChanged: (Int) -> Unit,
) {

    val cells = buildList {
        add(ToolCell(HELP_CHAR, onHelp))
        // minSdk 29，撤销/重做两个按键恒在（旧版有 SDK_INT 判断，已被 minSdk 覆盖）
        add(ToolCell(UNDO_CHAR, onUndo))
        add(ToolCell(REDO_CHAR, onRedo))
        assists.forEach { assist ->
            add(ToolCell(assist.key) { onSendText(assist.value) })
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val width = constraints.maxWidth
                // minWidth 给 0：自己就是外层的测量者，内层的 padding 要能扣掉自己的边距
                val placeable = measurable.measure(
                    Constraints(
                        minWidth = 0,
                        maxWidth = width,
                        minHeight = 0,
                        maxHeight = maxHeightPx,
                    ),
                )
                onHeightChanged(placeable.height)
                layout(width, placeable.height) {
                    placeable.place(0, 0)
                }
            }
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(5.dp)
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        cells.forEach { cell ->
            ToolCellView(cell)
        }
    }
}

@Composable
private fun ToolCellView(cell: ToolCell, modifier: Modifier = Modifier) {

    Box(
        modifier = modifier
            .padding(3.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .clickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = cell.onClick,
            )
            .padding(horizontal = 12.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = cell.label,
            style = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                fontFamily = LocalAppFonts.current.body,
            ),
            // 横向滚动给的是无限宽约束，文字按自身宽度铺开、不会被截断；
            // maxLines 只是防住带换行的按键把单行撑成两行
            maxLines = 1,
        )
    }
}
