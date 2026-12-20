package io.legado.app.ui.book.search

import android.app.Application
import androidx.lifecycle.viewModelScope
import io.legado.app.base.BaseViewModel
import io.legado.app.constant.AppLog
import io.legado.app.constant.PreferKey
import io.legado.app.data.appDb
import io.legado.app.data.entities.SearchBook
import io.legado.app.data.entities.SearchKeyword
import io.legado.app.domain.model.BookShelfState
import io.legado.app.help.book.BookshelfMatcher
import io.legado.app.help.config.AppConfig
import io.legado.app.model.blockrule.BlockRuleStore
import io.legado.app.model.webBook.SearchModel
import io.legado.app.model.webBook.SourceSearchRecord
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.getPrefInt
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.putPrefInt
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 搜索页状态。
 *
 * 与旧版相比，五份 `LiveData`（`upAdapterLiveData` / `searchBookLiveData` / `searchFinishLiveData` /
 * `isSearchLiveData` / `sourceRecordsLiveData`）合成一份 `StateFlow`；屏蔽过滤从 Activity 的
 * observer 挪进来，搜索结果、结果计数、屏蔽数一次更新，不再靠「再读一次 records」对齐口径。
 *
 * 搜索本身仍交给 [SearchModel]，本类只做状态投影，不碰 UI。
 */
class SearchViewModel(application: Application) : BaseViewModel(application) {

    val searchScope = SearchScope(AppConfig.searchScope)

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState = _uiState.asStateFlow()

    /** 已提交的搜索词（分页续搜时复用）；空串表示还没搜过 */
    private var searchKey = ""
    private var hasMore = true
    private var searchID = 0L

    /** 未过屏蔽的原始结果，屏蔽规则变化时按它重过滤 */
    private var rawBooks: List<SearchBook> = emptyList()

    private var historyJob: Job? = null
    private var shelfJob: Job? = null

    private val searchModel = SearchModel(
        viewModelScope,
        object : SearchModel.CallBack {

            override fun getSearchScope(): SearchScope = searchScope

            override fun onSearchStart() {
                _uiState.update { it.copy(searching = true, inputHelpVisible = false) }
            }

            override fun onSearchSuccess(searchBooks: List<SearchBook>) {
                rawBooks = searchBooks
                publishBooks()
            }

            override fun onSearchProgress(completed: Int, total: Int, resultCount: Int) = Unit

            override fun onSearchFinish(isEmpty: Boolean, hasMore: Boolean) {
                this@SearchViewModel.hasMore = hasMore
                _uiState.update { state ->
                    state.copy(
                        searching = false,
                        hasMore = hasMore,
                        // 旧版：空结果且不是「全部书源」时弹补救弹窗
                        dialog = if (isEmpty && !searchScope.isAll() && state.dialog == SearchDialog.None) {
                            SearchDialog.EmptyResult
                        } else {
                            state.dialog
                        },
                    )
                }
            }

            override fun onSearchCancel(exception: Throwable?) {
                _uiState.update { it.copy(searching = false) }
                exception?.let { context.toastOnUi(it.localizedMessage) }
            }

            override fun onSourceStatesChanged(records: List<SourceSearchRecord>) {
                _uiState.update { it.copy(records = records) }
            }
        },
    )

    init {
        _uiState.update {
            it.copy(
                precision = context.getPrefBoolean(PreferKey.precisionSearch),
                showProgress = context.getPrefBoolean(PreferKey.showSearchProgress),
                progressFontSize = context.getPrefInt(PreferKey.searchProgressFontSize, 10),
            )
        }
        syncScope()
        bindHistory("")
        viewModelScope.launch {
            appDb.bookSourceDao.flowEnabledGroups().collect { groups ->
                _uiState.update { it.copy(groups = groups) }
            }
        }
        // 书架增删后重算行内状态（旧版靠 payload "isInBookshelf" 逐个刷新）
        viewModelScope.launch {
            BookshelfMatcher.refreshSignal.collect {
                refreshShelfStates()
            }
        }
    }

    // ---------- 输入 ----------

    /**
     * 输入框文本变化：停掉正在跑的搜索、刷新输入帮助。
     *
     * `searchPaused = true` 同时压掉「继续搜索」按钮与触底自动续搜，等价于旧版
     * `onQueryTextChange` 里的 `stop()` + `fbStartStop.invisible()`。
     */
    fun onQueryChange(text: String) {
        execute { searchModel.cancelSearch() }
        _uiState.update {
            it.copy(query = text, searching = false, searchPaused = true, menuOpen = false)
        }
        bindHistory(text.trim())
    }

    /** 焦点变化：搜索中或失焦且已有结果时收起输入帮助（对齐旧版 `setOnQueryTextFocusChangeListener`） */
    fun onQueryFocusChanged(focused: Boolean) {
        val state = _uiState.value
        val hide = state.searching ||
            (!focused && state.books.isNotEmpty() && state.query.isNotBlank())
        _uiState.update { it.copy(inputHelpVisible = !hide) }
    }

    /** 提交搜索词：存历史 + 从第一页重搜 */
    fun submit(key: String) {
        val trimmed = key.trim()
        _uiState.update {
            it.copy(
                query = trimmed,
                keyword = trimmed,
                inputHelpVisible = false,
                searchPaused = false,
                dialog = SearchDialog.None,
            )
        }
        if (trimmed.isEmpty()) return
        saveSearchKey(trimmed)
        searchKey = ""
        search(trimmed)
    }

    /** 右下角按钮：搜索中 = 停止，否则续搜 */
    fun toggleSearch() {
        if (_uiState.value.searching) {
            execute { searchModel.cancelSearch() }
            _uiState.update { it.copy(searching = false, searchPaused = true) }
        } else {
            _uiState.update { it.copy(searchPaused = false) }
            search("")
        }
    }

    /** 触底续搜：搜索中 / 手动停过 / 没更多 / 还没搜过都不动 */
    fun loadMore() {
        val state = _uiState.value
        if (state.searching || state.searchPaused || !state.hasMore || state.keyword.isEmpty()) {
            return
        }
        search("")
    }

    private fun search(key: String) {
        execute {
            if ((searchKey == key) || key.isNotEmpty()) {
                searchModel.cancelSearch()
                searchID = System.currentTimeMillis()
                rawBooks = emptyList()
                searchKey = key
                hasMore = true
                _uiState.update {
                    it.copy(
                        books = emptyList(),
                        totalCount = 0,
                        blockedCount = 0,
                        shelfStates = emptyMap(),
                    )
                }
            }
            if (searchKey.isEmpty()) {
                return@execute
            }
            searchModel.search(searchID, searchKey)
            // getBookSourceParts() 会顺手剔除已失效的分组；旧版靠观察 stateLiveData 再搜一次，
            // 这里只要把范围显示同步回来（搜索本身用的已经是修正后的书源表）
            syncScope()
        }
    }

    fun pause() = searchModel.pause()

    fun resume() = searchModel.resume()

    // ---------- 结果 ----------

    /** 过屏蔽规则并重算书架状态；结果数 / 屏蔽数一起落，芯片口径不会再分叉 */
    private fun publishBooks() {
        val filtered = BlockRuleStore.filterSearchBooks(context, rawBooks)
        val states = filtered.toShelfStates()
        _uiState.update {
            it.copy(
                books = filtered,
                totalCount = rawBooks.size,
                blockedCount = rawBooks.size - filtered.size,
                shelfStates = states,
            )
        }
    }

    private fun refreshShelfStates() {
        val states = _uiState.value.books.toShelfStates()
        _uiState.update { it.copy(shelfStates = states) }
    }

    private fun List<SearchBook>.toShelfStates(): Map<String, BookShelfState> = associate { it.identity() to BookshelfMatcher.getState(it.name, it.author, it.bookUrl) }

    /** 屏蔽规则弹窗确认后调用：缓存失效 + 重新过滤 */
    fun applyBlockRules() {
        BlockRuleStore.invalidateCache()
        publishBooks()
    }

    // ---------- 搜索范围 ----------

    private fun syncScope() {
        _uiState.update {
            it.copy(
                scopeNames = searchScope.displayNames,
                scopeIsAll = searchScope.isAll(),
                scopeDisplay = searchScope.display,
            )
        }
    }

    /** 范围变化后：结果页可见就按当前关键词重搜（对齐旧版观察 `stateLiveData` 的逻辑） */
    private fun applyScopeChange(change: () -> Unit) {
        change()
        syncScope()
        val state = _uiState.value
        if (!state.inputHelpVisible && state.query.isNotBlank()) {
            submit(state.query)
        }
    }

    fun selectScope(name: String) = applyScopeChange { searchScope.update(name) }

    fun removeScope(name: String) = applyScopeChange { searchScope.remove(name) }

    fun clearScope() = applyScopeChange { searchScope.update("") }

    fun setScopeFromDialog(scope: SearchScope) = applyScopeChange { searchScope.update(scope.toString()) }

    /** Intent 带进来的搜索范围：只当次生效，不写回偏好（旧版 `save = false`） */
    fun adoptScope(raw: String) {
        searchScope.update(raw, postValue = false, save = false)
        syncScope()
    }

    /** 屏蔽规则弹窗要拿未过滤的结果做预览 */
    fun rawSearchBooks(): List<SearchBook> = rawBooks

    // ---------- 设置 ----------

    fun setPrecision(enabled: Boolean) {
        context.putPrefBoolean(PreferKey.precisionSearch, enabled)
        _uiState.update { it.copy(precision = enabled, menuOpen = false) }
        val query = _uiState.value.query
        if (query.isNotBlank()) {
            submit(query)
        }
    }

    fun setShowProgress(enabled: Boolean) {
        context.putPrefBoolean(PreferKey.showSearchProgress, enabled)
        _uiState.update { it.copy(showProgress = enabled) }
    }

    fun setProgressFontSize(size: Int) {
        context.putPrefInt(PreferKey.searchProgressFontSize, size)
        _uiState.update { it.copy(progressFontSize = size) }
    }

    fun resetProgressFontSize() = setProgressFontSize(10)

    // ---------- 历史 ----------

    private fun saveSearchKey(key: String) {
        execute {
            appDb.searchKeywordDao.get(key)?.let {
                it.usage += 1
                it.lastUseTime = System.currentTimeMillis()
                appDb.searchKeywordDao.update(it)
            } ?: appDb.searchKeywordDao.insert(SearchKeyword(key, 1))
        }
    }

    fun deleteHistory(searchKeyword: SearchKeyword) {
        execute { appDb.searchKeywordDao.delete(searchKeyword) }
    }

    fun clearHistory() {
        execute { appDb.searchKeywordDao.deleteAll() }
        _uiState.update { it.copy(dialog = SearchDialog.None) }
    }

    /** 输入帮助里的两条流：搜索历史 + 书架同名书籍 */
    private fun bindHistory(key: String) {
        historyJob?.cancel()
        shelfJob?.cancel()
        shelfJob = viewModelScope.launch {
            if (key.isBlank()) {
                _uiState.update { it.copy(shelfBooks = emptyList()) }
                return@launch
            }
            appDb.bookDao.flowSearch(key).conflate().collect { books ->
                _uiState.update { it.copy(shelfBooks = books) }
            }
        }
        historyJob = viewModelScope.launch {
            val flow = if (key.isBlank()) {
                appDb.searchKeywordDao.flowByTime()
            } else {
                appDb.searchKeywordDao.flowSearch(key)
            }
            flow.catch {
                AppLog.put("搜索界面获取搜索历史数据失败\n${it.localizedMessage}", it)
            }.flowOn(IO).conflate().collect { keywords ->
                _uiState.update { it.copy(history = keywords) }
            }
        }
    }

    // ---------- 弹窗与书架 ----------

    fun setDialog(dialog: SearchDialog) = _uiState.update { it.copy(dialog = dialog) }

    fun dismissDialog() = setDialog(SearchDialog.None)

    fun setMenuOpen(open: Boolean) = _uiState.update { it.copy(menuOpen = open) }

    fun openSheet(book: SearchBook) = _uiState.update { it.copy(sheetBook = book, menuOpen = false) }

    fun dismissSheet() = _uiState.update { it.copy(sheetBook = null) }

    /** 空结果补救：精准搜索开着就关掉，否则切回全部书源；两条路径都会重搜 */
    fun fixEmptyResult() {
        if (_uiState.value.precision) {
            setPrecision(false)
        } else {
            clearScope()
        }
        dismissDialog()
    }

    fun shelfStateOf(book: SearchBook): BookShelfState = _uiState.value.shelfStateOf(book)

    fun addToBookshelf(book: SearchBook) {
        execute {
            appDb.bookDao.insert(book.toBook())
            // BookshelfMatcher 会通过 flowShelfKeys() 自动感知 DB 变化并刷新
        }.onError {
            AppLog.put("加入书架失败", it)
        }
    }

    override fun onCleared() {
        super.onCleared()
        searchModel.close()
    }
}
