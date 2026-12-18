package io.legado.app.ui.widget.keyboard

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.text.TextRange
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Compose 输入框与 [KeyboardToolPop] 之间的桥。
 *
 * View 时代键盘工具栏靠 `window.decorView.findFocus()` 拿到正在编辑的 `EditText`，
 * 再调 `editableText.replace` / `onTextContextMenuItem(undo|redo)`。换到 Compose 之后
 * 页面上根本没有 `EditText`（`BasicTextField` 是画出来的，不是 View），这条链路会整条断掉——
 * 工具栏还浮着，但「插字 / 撤销 / 重做」全是空动作。所以页面必须自己回答两个问题：
 * 「当前在编辑哪个框」和「把文本改动落到哪里」。
 *
 * 本类就是这两个问题的收口处：输入框获得焦点时把自己的 [TextFieldState] 登记进来
 * （[onFocusChanged]），页面在组合里用 [watch] 挂上历史记录，之后工具栏的三个动作
 * 直接转发到 [insertText] / [undo] / [redo] 即可。
 *
 * ## 关于撤销/重做
 *
 * View 版的撤销栈在 `EditText` 内部（`onTextContextMenuItem(android.R.id.undo)`），
 * Compose 没有等价物：`TextFieldState` 只在单一方向上持有文本，改动没有历史。
 * 这里给每个框记一份「文本快照序列」（[TextHistory]），`undo/redo` 只是把下标前移后移
 * 再把快照写回 state。三条边界：
 * - **快照与当前项相同就不入栈**：撤销/重做自己写回 state 时会再触发一次
 *   `snapshotFlow`，若照单全收就会把「回到上一条」变成「新增一条」；
 *   靠这条判等，回写天然是幂等空操作，不需要额外的抑制标志。
 * - **新改动截断 redo 分支**：撤销后接着打字，旧 redo 项按常规语义丢弃。
 * - **容量 100 条**：再长也没有使用价值，且长文本每条都要复制一份字符串。
 *
 * @param K 页面自己定义的输入项标识（枚举最合适），只在本页内可见
 */
@Stable
class ComposeEditTarget<K : Any> {

    /** 输入项 → 该输入框的 state。由 [onFocusChanged] / [watch] 登记。 */
    private val states = HashMap<K, TextFieldState>()

    /** 输入项 → 撤销/重做历史。 */
    private val histories = HashMap<K, TextHistory>()

    /** 当前正在编辑的输入项；没有输入框持有焦点时为 null。 */
    private var focusedKey: K? by mutableStateOf(null)

    /** 最近一次获得过焦点的输入项；失焦、滚出视口后仍保留。 */
    private var lastFocusedKey: K? by mutableStateOf(null)

    /** 供宿主判断「有没有正在编辑的框」，拿不到就该提示用户先聚焦。 */
    val activeKey: K?
        get() = focusedKey

    /**
     * 最近焦点项，供「当前没有框持焦」时兜底。
     *
     * 编辑页的输入框在长列表里，一旦滚出视口就被回收，焦点随之丢失，[activeKey] 变 null。
     * 此时用户点「全屏编辑」本意仍是继续编辑刚才那个字段，若只认 [activeKey] 就只剩一句
     * 「请先聚焦输入框」。以最近焦点项兜底，语义与 View 版记录 `lastFocusedEditText` 一致。
     *
     * 不随 [clearFocus] 清空：切页签后回退到上一个页签的字段也能正常打开全屏编辑
     * （回程按字段所属页签定位，不会滚错）。
     */
    val lastKey: K?
        get() = lastFocusedKey

    fun stateOf(key: K): TextFieldState? = states[key]

    /**
     * 页面整体换掉输入区时（Tab 切换、分页切页）清空活动项。
     *
     * 输入框从组合里移除时不一定会派发失焦回调，`focusedKey` 可能仍指向已经离场的框；
     * 这时工具栏插字会写进一个用户看不见的 state。调用方在换区前显式清一次即可。
     * 历史与各框的 state 都保留，切回来接着用。
     */
    fun clearFocus() {
        focusedKey = null
    }

    /**
     * 输入框焦点变化时调用。
     *
     * 失焦只在「当前活动项仍是自己」时才清空：焦点在两个框之间切换时，旧框的
     * 失焦回调可能晚于新框的获焦回调，无脑清空会把刚拿到的活动项又抹掉。
     */
    fun onFocusChanged(key: K, state: TextFieldState, focused: Boolean) {
        states[key] = state
        if (focused) {
            focusedKey = key
            lastFocusedKey = key
        } else if (focusedKey == key) {
            focusedKey = null
        }
    }

    /**
     * 挂上历史记录，须在组合里通过 `LaunchedEffect` 调用（它是个长挂起，靠作用域取消）。
     *
     * 用 `snapshotFlow` 而不是 `onValueChange`：工具栏插字、全屏编辑回写都绕过了组件的
     * 回调，只有观察 state 本身才不漏。
     */
    suspend fun watch(key: K, state: TextFieldState) {
        states[key] = state
        val history = histories.getOrPut(key) { TextHistory() }
        snapshotFlow { state.text.toString() }
            .distinctUntilChanged()
            .collect { history.record(it) }
    }

    /**
     * 在光标处插入文本（键盘工具栏的自定义按键）。
     *
     * 与 View 版 `sendText` 等价：选区非空就整段替换，否则插入在光标处并把光标挪到插入内容之后。
     *
     * @return 是否真的插入了——没有聚焦的框或文本为空时返回 false，调用方不用额外判断
     */
    fun insertText(text: String): Boolean {
        if (text.isEmpty()) return false
        val key = focusedKey ?: return false
        val state = states[key] ?: return false
        state.edit {
            val start = selection.min
            val end = selection.max
            replace(start, end, text)
            this.selection = TextRange(start + text.length)
        }
        return true
    }

    /** 撤销当前活动框的上一步改动；无可撤销内容时返回 false。 */
    fun undo(): Boolean = step { it.undo() }

    /** 重做当前活动框被撤销的改动；无可重做内容时返回 false。 */
    fun redo(): Boolean = step { it.redo() }

    /**
     * 整体替换某个框的文本并定位光标（全屏编辑的返回值）。
     *
     * 不要求该框此刻有焦点：从全屏编辑回来时输入框可能已经失焦，
     * 但用户显然还是要看到自己刚编辑完的内容。
     *
     * @param cursor 目标光标位，越界（含 -1）时落到末尾
     */
    fun setText(key: K, text: String, cursor: Int) {
        val state = states[key] ?: return
        state.edit {
            replace(0, length, text)
            this.selection = TextRange(if (cursor in 0..length) cursor else length)
        }
    }

    private fun step(block: (TextHistory) -> String?): Boolean {
        val key = focusedKey ?: return false
        val state = states[key] ?: return false
        val history = histories.getOrPut(key) { TextHistory() }
        val text = block(history) ?: return false
        state.edit {
            replace(0, length, text)
            placeCursorAfterCharAt(length - 1)
        }
        return true
    }
}

/**
 * 单个输入框的文本快照栈。
 *
 * 用「下标 + 可截断的队列」而不是两个栈：撤销后继续输入时，标准语义是丢弃 redo 分支，
 * 单下标天然表达这件事，两个栈要手工清空另一侧。
 */
private class TextHistory(private val capacity: Int = 100) {

    private val entries = ArrayDeque<String>()

    /** 当前所处快照下标；-1 表示还没记过任何内容。 */
    private var index = -1

    fun record(text: String) {
        // 与当前快照相同：要么是回写自己触发的重复上报，要么内容确实没变，都不入栈
        if (entries.getOrNull(index) == text) return
        while (entries.size > index + 1) {
            entries.removeLast()
        }
        entries.addLast(text)
        if (entries.size > capacity) {
            entries.removeFirst()
        }
        index = entries.lastIndex
    }

    fun undo(): String? = if (index > 0) entries[--index] else null

    fun redo(): String? = if (index < entries.lastIndex) entries[++index] else null
}
