package io.legado.app.ui.book.read

import android.content.Context
import androidx.compose.runtime.Composable
import io.legado.app.R
import io.legado.app.ui.theme.LegadoTheme

/**
 * 文本操作菜单的显示状态（锚点）。为 null 表示不显示。
 *
 * 字段与原 `TextActionMenu.show()` 的 7 个入参同义，区别只是从「方法传参」
 * 变成「宿主持有的状态」——因为 Compose `Popup` 由状态驱动，不存在命令式
 * show/dismiss（ADR-0006 §3.3）。
 *
 * 前 4 个字段一律是**宿主内容区坐标**（相对 `binding.root`），与原 `showAtLocation`
 * 的入参语义一致——判定阈值 300 与贴靠位置都在这一坐标系里。
 *
 * [hostOffsetX] / [hostOffsetY] 是**宿主根视图在窗口中的位置**，用于把上面 4 个值
 * 换算到 Compose `Popup` 需要的窗口坐标。两个坐标系必须分开：
 * - 原 `showAtLocation` 的 `Gravity.TOP` 基准是 `getWindowVisibleDisplayFrame()`
 *   （内容区顶部，状态栏**下方**）；
 * - Compose `Popup` 的 `IntOffset` 基准是**整个窗口顶部**（状态栏**上方**）。
 * 两者相差一个状态栏高度，不做换算会让菜单整体上移、压住选中文字。
 *
 * @param startX 选中文字左端 X
 * @param startTopY 选中文字顶部 Y —— 决定菜单向上还是向下生长（阈值 300，见 ADR-0006 §3.1）
 * @param startBottomY 选中文字底部 Y —— 向下生长时的贴靠位置
 * @param windowHeight 窗口高度（含导航栏补偿），向上生长时用来算底部对齐
 * @param hostOffsetX 宿主根视图在窗口中的 X 偏移
 * @param hostOffsetY 宿主根视图在窗口中的 Y 偏移（通常等于状态栏高度）
 */
data class TextActionMenuState(
    val startX: Int,
    val startTopY: Int,
    val startBottomY: Int,
    val windowHeight: Int,
    val hostOffsetX: Int = 0,
    val hostOffsetY: Int = 0,
)

/**
 * 文本操作菜单的 Compose 宿主。
 *
 * 挂在阅读页已有的 `binding.readMenu` ComposeView 里——与 `ReadMenuRoute`、
 * `ReadBookDialogHost` 共用同一个。菜单是 `Popup`（独立窗口），阅读菜单收起
 * （`readMenu` GONE）不影响它显示。
 *
 * 与原实现的行为对应关系：
 * - `setOnDismissListener` 里的「非展开模式下复位」→ [onExpandedChange] 写 false
 * - `adapter.setItems(visibleMenuItems)` → 由 [items] + [visibleCount] 现算
 * - `callBack.onMenuItemSelected` 返回 false 才自己处理 → [onItemClick] 的 Boolean 返回值
 *
 * @param context 用于 `toast` / `startActivity`，由宿主传入而不从 Composable 里取
 * @param onHostItemClick 交回宿主（Activity）处理，返回 true 表示已处理
 */
@Composable
fun TextActionMenuRoute(
    context: Context,
    state: TextActionMenuState?,
    items: List<TextActionItem>,
    visibleCount: Int,
    expanded: Boolean,
    selectedText: String,
    onExpandedChange: (Boolean) -> Unit,
    onHostItemClick: (TextActionItem) -> Boolean,
    onItemHandled: () -> Unit,
) {
    if (state == null) return
    LegadoTheme {
        TextActionMenuPopup(
            items = items,
            visibleCount = visibleCount,
            expanded = expanded,
            onExpandedChange = onExpandedChange,
            onItemClick = { item ->
                // 先给宿主（Activity）处理，返回 false 才走菜单自身的复制/分享/系统项逻辑。
                // 与原 `if (!callBack.onMenuItemSelected(it.itemId)) onMenuItemSelected(it)` 同序。
                if (!onHostItemClick(item)) {
                    TextActionMenuItems.onItemClick(context, item, selectedText)
                }
                onItemHandled()
                true
            },
            onItemLongClick = { item ->
                // 长按只有「朗读」一项有语义：切「朗读选中内容」↔「从选择处一直朗读」。
                // 其余项一律消费但不响应 —— 不能返回 false：未消费的长按在抬手时会
                // 补一次 onClick，等于「长按复制」变成「真的复制了」。
                if (item.intentKey == null && item.id == R.id.menu_aloud) {
                    TextActionMenuItems.toggleSpeakMode(context)
                }
                true
            },
            onDismissRequest = { onExpandedChange(false) },
            startX = state.startX,
            startTopY = state.startTopY,
            startBottomY = state.startBottomY,
            windowHeight = state.windowHeight,
            hostOffsetX = state.hostOffsetX,
            hostOffsetY = state.hostOffsetY,
        )
    }
}
