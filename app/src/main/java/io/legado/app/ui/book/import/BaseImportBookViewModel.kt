package io.legado.app.ui.book.import

import android.app.Application
import androidx.lifecycle.viewModelScope
import io.legado.app.base.BaseViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 本地导入 / 远程书籍两页共用的状态持有者。
 *
 * 旧版两个 ViewModel 各写一份 `callbackFlow + DataCallback`，Activity 拿到流再喂
 * RecyclerView.Adapter，排序、筛选、选中集合散落在 Adapter 的 `HashSet` 里。Compose 侧
 * 改成一份 [StateFlow]：列表、搜索词、路径、加载态、多选计数、弹窗全在 [uiState]，
 * 两个页面只负责提供自己的行数据与排序规则。
 *
 * `initialState` 由构造函数传入而不是抽象属性：基类初始化时读子类的 `open val`
 * 会拿到未初始化的值。
 */
abstract class BaseImportBookViewModel(
    application: Application,
    initialState: ImportBookUiState,
) : BaseViewModel(application) {

    private val _uiState = MutableStateFlow(initialState)
    val uiState: StateFlow<ImportBookUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<ImportBookEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<ImportBookEvent> = _events.asSharedFlow()

    val state get() = _uiState.value

    protected fun updateState(block: (ImportBookUiState) -> ImportBookUiState) {
        _uiState.update(block)
    }

    protected fun emitEvent(event: ImportBookEvent) {
        _events.tryEmit(event)
    }

    protected fun toast(message: String) {
        viewModelScope.launch { _events.emit(ImportBookEvent.Toast(message)) }
    }

    fun setQuery(query: String) = updateState { it.copy(query = query) }

    fun setLoading(loading: Boolean) = updateState { it.copy(loading = loading) }

    fun setPath(path: String, canGoBack: Boolean) = updateState {
        it.copy(path = path, canGoBack = canGoBack)
    }

    fun setStorageHelp(text: String) = updateState { it.copy(storageHelp = text) }

    fun showDialog(dialog: ImportBookDialog) = updateState { it.copy(dialog = dialog) }

    fun dismissDialog() = updateState { it.copy(dialog = null) }

    fun setSort(index: Int, ascending: Boolean = state.sortAscending) = updateState {
        it.copy(sortIndex = index, sortAscending = ascending)
    }

    /**
     * 列表重发时同步清掉已经不在（或已加入书架）的选中项，否则底部计数会一直带着
     * 上次目录的残留 key。
     */
    fun setRows(rows: List<ImportBookRow>) {
        val selectable = rows.filter { it.selectable }.mapTo(HashSet()) { it.key }
        updateState {
            val keys = it.selectedKeys.intersect(selectable)
            it.copy(
                rows = rows,
                selectedKeys = keys,
                checkableCount = selectable.size,
                selectedCount = keys.size,
            )
        }
    }

    fun clearRows() {
        updateState {
            it.copy(
                rows = emptyList(),
                selectedKeys = emptySet(),
                checkableCount = 0,
                selectedCount = 0,
            )
        }
    }

    fun clearSelection() {
        updateState { it.copy(selectedKeys = emptySet(), selectedCount = 0) }
    }

    fun toggleSelection(key: String) {
        updateState {
            val keys = if (key in it.selectedKeys) {
                it.selectedKeys - key
            } else {
                it.selectedKeys + key
            }
            it.copy(selectedKeys = keys, selectedCount = keys.size)
        }
    }

    fun selectAll(selectAll: Boolean) {
        val keys = if (selectAll) {
            state.rows.filter { it.selectable }.map { it.key }.toSet()
        } else {
            emptySet()
        }
        updateState { it.copy(selectedKeys = keys, selectedCount = keys.size) }
    }

    fun revertSelection() {
        val keys = state.rows.filter { it.selectable }.map { it.key }.toSet() - state.selectedKeys
        updateState { it.copy(selectedKeys = keys, selectedCount = keys.size) }
    }
}
