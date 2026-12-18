package io.legado.app.ui.sourcedebug

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.legado.app.model.Debug
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 书源 / 订阅源调试页的共享 ViewModel。
 *
 * 两页旧实现除了「从哪个 DAO 取源」「调 `Debug.startDebug` 的哪个重载」「几份源码」
 * 之外逐行相同：一样的 `BaseViewModel.execute + observe((Int,String)->Unit)` 回调桥、
 * 一样的 `LogFindBar` 查找状态机、一样的 `initExploreKinds / initSortKinds` 异步回填。
 * 这里把回调桥换成 [StateFlow]，把查找与分类逻辑收进同一份状态；子类只剩三四个钩子。
 *
 * 一处必须保留的全局态：`Debug.callback` 是单例字段，`Debug` 的流水线靠它往回打日志，
 * 所以每次 `startDebug` 都要重新指向当前页面，[onCleared] 里 `cancelDebug(true)` 把它清空。
 */
abstract class SourceDebugModel(application: Application) :
    AndroidViewModel(application),
    Debug.Callback {

    private val _uiState = MutableStateFlow(SourceDebugUiState())
    val uiState: StateFlow<SourceDebugUiState> = _uiState.asStateFlow()

    /** 按 intent 里的 key 从 DAO 读出源实体；在 IO 线程调用。 */
    protected abstract suspend fun loadSource(sourceKey: String)

    /** 源是否已就绪（未就绪时提交查询由宿主 toast，不进流水线）。 */
    protected abstract fun hasSource(): Boolean

    /** 把 key 交给 `Debug` 启动流水线；传进来的 scope 是 `viewModelScope`。 */
    protected abstract fun runDebug(scope: CoroutineScope, key: String, localDebug: Boolean)

    /** 发现 / 分类候选；`refresh` 为真时先清缓存（书源侧才有实际动作）。 */
    protected abstract suspend fun loadKindsFromSource(refresh: Boolean): List<SourceDebugKind>

    /** 源码类日志（state 10/20/30/40）：返回 true 表示已消费，不写进日志列表。 */
    protected open fun onSourceLog(state: Int, msg: String): Boolean = false

    fun init(sourceKey: String?) {
        if (sourceKey == null) return
        viewModelScope.launch(Dispatchers.IO) {
            loadSource(sourceKey)
            loadKindsInternal(refresh = false)
        }
    }

    fun refreshKinds() {
        viewModelScope.launch(Dispatchers.IO) {
            loadKindsInternal(refresh = true)
        }
    }

    /**
     * 候选列表的第一个会写进帮助面板那颗 chip；首个 title 以 `ERROR:` 开头说明
     * 规则求值就失败了，旧版会追加一条日志并收起帮助面板，这里保持同行为。
     */
    private suspend fun loadKindsInternal(refresh: Boolean) {
        val kinds = try {
            loadKindsFromSource(refresh).filter { it.url.isNotBlank() }
        } catch (e: Exception) {
            appendLog("获取分类出错\n${e.message}".trimEnd(), isError = true)
            _uiState.update { it.copy(kinds = emptyList(), helpVisible = false) }
            return
        }
        val first = kinds.firstOrNull()
        if (first != null && first.title.startsWith("ERROR:")) {
            appendLog("获取分类出错\n${first.url}", isError = true)
            _uiState.update { it.copy(kinds = emptyList(), kindText = first.query, helpVisible = false) }
            return
        }
        _uiState.update {
            it.copy(kinds = kinds, kindText = first?.query.orEmpty())
        }
    }

    fun setQuery(query: String) {
        _uiState.update { it.copy(query = query) }
    }

    fun toggleHelp() {
        _uiState.update { it.copy(helpVisible = !it.helpVisible) }
    }

    fun hideHelp() {
        _uiState.update { it.copy(helpVisible = false) }
    }

    /** 「刷新发现」后重新展开提示面板，对齐旧 `openOrCloseHelp(true)`。 */
    fun openHelp() {
        _uiState.update { it.copy(helpVisible = true) }
    }

    fun toggleLocalDebug() {
        // 旧版是 `MenuItem.isChecked` 取反，不持久化：每次进页面默认关，下次开始调试才生效
        _uiState.update { it.copy(localDebug = !it.localDebug) }
    }

    /** 提交一次调试；源没就绪时返回 false，由宿主 toast。 */
    fun startDebug(key: String): Boolean {
        if (!hasSource()) return false
        _uiState.update {
            it.copy(
                query = key,
                logs = emptyList(),
                loading = true,
                helpVisible = false,
                findQuery = "",
                findMatches = emptyList(),
                findIndex = -1,
            )
        }
        Debug.callback = this
        try {
            runDebug(viewModelScope, key, _uiState.value.localDebug)
        } catch (e: Exception) {
            appendLog("启动调试失败: ${e.message}\n${e.stackTraceToString()}", isError = true)
            _uiState.update { it.copy(loading = false) }
        }
        return true
    }

    fun stopDebug() {
        Debug.cancelDebug(false)
        _uiState.update { it.copy(loading = false) }
        appendLog("■ 已手动停止调试")
    }

    fun clearLogs() {
        _uiState.update { it.copy(logs = emptyList()) }
    }

    /** 选中某个发现 / 分类：旧版是 `searchView.setQuery(..., true)`，等于直接提交。 */
    fun selectKind(index: Int): Boolean {
        val kind = _uiState.value.kinds.getOrNull(index) ?: return false
        _uiState.update { it.copy(kindText = kind.query) }
        return startDebug(kind.query)
    }

    /** 菜单「查看源码」用：state 到源码文本的映射由子类在 [onSourceLog] 里写入。 */
    fun srcCode(state: Int): String = _uiState.value.srcCodes[state].orEmpty()

    protected fun putSrcCode(state: Int, msg: String) {
        _uiState.update { it.copy(srcCodes = it.srcCodes + (state to msg)) }
    }

    override fun printLog(state: Int, msg: String) {
        if (onSourceLog(state, msg)) return
        appendLog(msg, isError = state == -1)
        // Debug 用 -1 表示失败收尾、1000 表示正常收尾，两者都要停转圈
        if (state == -1 || state == 1000) {
            _uiState.update { it.copy(loading = false) }
        }
        refreshFindCount()
    }

    private fun appendLog(text: String, isError: Boolean = false) {
        _uiState.update { it.copy(logs = it.logs + SourceDebugLog(text, isError)) }
    }

    fun toggleFindBar() {
        _uiState.update { old ->
            if (old.findVisible) {
                old.copy(
                    findVisible = false,
                    findQuery = "",
                    findMatches = emptyList(),
                    findIndex = -1,
                )
            } else {
                old.copy(findVisible = true)
            }
        }
    }

    fun closeFindBar() {
        _uiState.update {
            it.copy(
                findVisible = false,
                findQuery = "",
                findMatches = emptyList(),
                findIndex = -1,
            )
        }
    }

    fun onFindQueryChange(query: String) {
        _uiState.update { old ->
            if (query.isBlank()) {
                old.copy(findQuery = query, findMatches = emptyList(), findIndex = -1)
            } else {
                val current = old.currentOccurrence
                val matches = findOccurrences(query, old.logs)
                val index = when {
                    matches.isEmpty() -> -1
                    current != null && current in matches -> matches.indexOf(current)
                    else -> 0
                }
                old.copy(findQuery = query, findMatches = matches, findIndex = index)
            }
        }
    }

    fun findNext() = moveFind(1)

    fun findPrev() = moveFind(-1)

    private fun moveFind(step: Int) {
        _uiState.update { old ->
            val size = old.findMatches.size
            if (size == 0) return@update old
            old.copy(findIndex = (old.findIndex + step + size) % size)
        }
    }

    /**
     * 调试中新日志到达时重算匹配；保持当前定位处不变，不自动滚动。
     * 旧版这是在 `observe` 回调里手工调的，现在跟 `appendLog` 绑在一起不会漏。
     */
    private fun refreshFindCount() {
        _uiState.update { old ->
            if (!old.findVisible || old.findQuery.isBlank()) return@update old
            val current = old.currentOccurrence
            val matches = findOccurrences(old.findQuery, old.logs)
            val index = current?.let { matches.indexOf(it) }?.takeIf { it >= 0 }
                ?: if (matches.isEmpty()) -1 else matches.lastIndex
            old.copy(findMatches = matches, findIndex = index)
        }
    }

    private fun findOccurrences(query: String, logs: List<SourceDebugLog>): List<FindOccurrence> {
        val result = mutableListOf<FindOccurrence>()
        logs.forEachIndexed { itemIndex, line ->
            var start = line.text.indexOf(query, ignoreCase = true)
            while (start >= 0) {
                result.add(FindOccurrence(itemIndex, start))
                start = line.text.indexOf(query, start + query.length, ignoreCase = true)
            }
        }
        return result
    }

    override fun onCleared() {
        super.onCleared()
        Debug.cancelDebug(true)
    }
}
