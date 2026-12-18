package io.legado.app.ui.widget.components

import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.math.min

/** 顶部/底部触发自动滚动的热点区，占列表高度的比例 */
private const val EDGE_RATIO = 0.12f

/** 自动滚动的最大速度，px / 帧 */
private const val MAX_SCROLL_VELOCITY = 18f

private const val AUTO_SCROLL_INTERVAL_MS = 16L

/**
 * 纵向滑动框选：手指在列表上纵向拖动，把划过的行批量置成同一状态。
 *
 * 这是旧 View 侧 `DragSelectTouchHelper`（挂在 RecyclerView 上的 `OnItemTouchListener`）
 * 在 Compose 侧的等价物——Compose 没有这个东西，只能自己按 `pointerInput` 拼。
 * 行为口径与旧版一致：
 * - **起点决定方向**：起始行本来没选中 → 划过的全选中；本来已选中 → 划过的全取消。
 *   中途不会来回翻转，一次手势只有一种结果
 * - **区间补齐**：手指滑得快时中间行收不到 move 事件，所以每次命中新行都把
 *   「上一行 → 当前行」之间整段补齐，而不是只处理当前行
 * - **边缘自动滚动**：手指停在顶部/底部热点区时列表继续滚，滚出来的行继续被框进来
 *
 * 挂在哪：直接挂在 `LazyColumn` 上（不要挂在外层 Box）——item 的
 * `LazyListItemInfo.offset` 是相对列表视口的，与 `pointerInput` 拿到的坐标天然对齐。
 *
 * 需要配合的两件事：
 * - 传 [enabled] 而不是靠重组开关：拖拽排序手柄也吃纵向拖动，手柄长按生效后要能
 *   在这里实时让路，但 [enabled] 变化不会重启 `pointerInput`（手势中途重启会丢状态）
 * - 监听 [onDragStateChange]：框选期间行的单击回调要停掉，否则抬手时
 *   `clickable` 仍会触发一次点击，把起始行的状态又翻回去
 *
 * @param state 列表状态，用来算命中行与自动滚动
 * @param itemCount 可见数据条数（就是喂给 `items()` 的那个 list 的 size）
 * @param isSelected 某一行当前是否已选中
 * @param onSelectChange 把某一行置成选中/未选中
 * @param slideAreaStartDp 起手区左边界，默认整行都能起手；旧 View 侧是
 *   `setSlideArea(left, right)`，替换规则页用的就是 16~50dp 这一条
 * @param enabled 本次手势是否允许启动框选，在 `onDragStart` 时才求值
 * @param onDragStateChange 框选开始/结束
 */
@Composable
fun Modifier.dragSelect(
    state: LazyListState,
    itemCount: () -> Int,
    isSelected: (index: Int) -> Boolean,
    onSelectChange: (index: Int, selected: Boolean) -> Unit,
    slideAreaStartDp: Float = 0f,
    slideAreaEndDp: Float = Float.MAX_VALUE,
    enabled: () -> Boolean = { true },
    onDragStateChange: (dragging: Boolean) -> Unit = {},
): Modifier {
    // 这几个每次重组都会换，用 UpdatedState 保证手势协程里拿到的是最新的，
    // 不然整个拖动过程中都在操作第一次重组时的旧集合
    val currentItemCount by rememberUpdatedState(itemCount)
    val currentIsSelected by rememberUpdatedState(isSelected)
    val currentOnSelectChange by rememberUpdatedState(onSelectChange)
    val currentEnabled by rememberUpdatedState(enabled)
    val currentOnDragStateChange by rememberUpdatedState(onDragStateChange)

    // 一次手势的瞬时状态。放在 Composable 里而不是 pointerInput 内部，
    // 是因为自动滚动那个协程也要读它们
    var dragging by remember { mutableStateOf(false) }
    var target by remember { mutableStateOf(false) }
    var lastIndex by remember { mutableIntStateOf(-1) }
    var lastY by remember { mutableFloatStateOf(0f) }
    var velocity by remember { mutableFloatStateOf(0f) }

    val density = LocalDensity.current
    val startPx = with(density) { slideAreaStartDp.dp.toPx() }
    val endPx =
        if (slideAreaEndDp == Float.MAX_VALUE) {
            Float.MAX_VALUE
        } else {
            with(density) { slideAreaEndDp.dp.toPx() }
        }

    fun hitIndex(y: Float): Int {
        val items = state.layoutInfo.visibleItemsInfo
        var hit = -1
        for (i in 0 until items.size) {
            val item = items[i]
            if (y >= item.offset && y < item.offset + item.size) {
                hit = item.index
                break
            }
        }
        return hit
    }

    fun applyTo(index: Int) {
        if (index < 0 || index >= currentItemCount()) return
        val from = if (lastIndex < 0) index else min(lastIndex, index)
        val to = if (lastIndex < 0) index else max(lastIndex, index)
        for (i in from..to) {
            if (currentIsSelected(i) != target) {
                currentOnSelectChange(i, target)
            }
        }
        lastIndex = index
    }

    LaunchedEffect(dragging) {
        if (!dragging) return@LaunchedEffect
        while (true) {
            val v = velocity
            if (v != 0f) {
                // foundation 1.12 里 LazyListState 上没有 scrollBy 扩展，
                // 走 ScrollableState 的成员 scroll + ScrollScope.scrollBy
                state.scroll(MutatePriority.UserInput) {
                    scrollBy(v)
                }
                // 手指停在边缘不动时不会再有 move 事件，
                // 靠这里继续把新滚出来的行框进来
                val hit = hitIndex(lastY)
                if (hit >= 0) applyTo(hit)
            }
            delay(AUTO_SCROLL_INTERVAL_MS)
        }
    }

    return this.pointerInput(startPx, endPx) {
        detectVerticalDragGestures(
            onDragStart = { offset ->
                if (!currentEnabled()) return@detectVerticalDragGestures
                if (offset.x < startPx || offset.x > endPx) return@detectVerticalDragGestures
                val index = hitIndex(offset.y)
                if (index < 0) return@detectVerticalDragGestures
                lastY = offset.y
                lastIndex = -1
                velocity = 0f
                target = !currentIsSelected(index)
                dragging = true
                currentOnDragStateChange(true)
                applyTo(index)
            },
            onDragEnd = {
                dragging = false
                velocity = 0f
                lastIndex = -1
                currentOnDragStateChange(false)
            },
            onDragCancel = {
                dragging = false
                velocity = 0f
                lastIndex = -1
                currentOnDragStateChange(false)
            },
            onVerticalDrag = { change, _ ->
                if (!dragging) return@detectVerticalDragGestures
                val y = change.position.y
                lastY = y
                val height = size.height.toFloat()
                val edge = height * EDGE_RATIO
                velocity = when {
                    y < edge -> -((edge - y) / edge) * MAX_SCROLL_VELOCITY
                    y > height - edge -> ((y - (height - edge)) / edge) * MAX_SCROLL_VELOCITY
                    else -> 0f
                }
                val hit = hitIndex(y)
                if (hit >= 0) applyTo(hit)
            },
        )
    }
}
