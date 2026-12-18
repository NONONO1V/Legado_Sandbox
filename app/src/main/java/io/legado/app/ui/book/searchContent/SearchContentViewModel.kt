package io.legado.app.ui.book.searchContent

import android.app.Application
import androidx.lifecycle.viewModelScope
import io.legado.app.base.BaseViewModel
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.help.book.BookHelp
import io.legado.app.help.book.ContentProcessor
import io.legado.app.help.book.isLocal
import io.legado.app.help.config.AppConfig
import io.legado.app.utils.ChineseUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 全文搜索页的状态真源。
 *
 * 旧版把搜索跑在 Activity 的 `lifecycleScope.launch(IO)` 里，逐章 `tvCurrentSearchInfo.post { }`
 * 改控件文本、`adapter.addItems()` 增量刷列表：协程随 Activity 销毁而取消，转屏后
 * 正在搜的结果直接丢掉，界面却停在半截。现在搜索协程挂在 `viewModelScope`，
 * 结果、进度与两个开关全写进 [SearchContentUiState]，界面只读 state。
 *
 * 搜索算法与旧版逐行等价（同一套 `searchPosition` / `getResultAndQueryIndex` 窗口逻辑），
 * 只是把「逐章推 UI」换成「逐章推 state」。
 */
class SearchContentViewModel(application: Application) : BaseViewModel(application) {

    companion object {
        /** 净化 / 正则两个开关在旧版就是 companion 静态量，跨页面实例保留，这里维持原样。 */
        var replaceEnabled: Boolean = false
        var regexReplace: Boolean = false
    }

    private val _uiState = MutableStateFlow(SearchContentUiState())
    val uiState: StateFlow<SearchContentUiState> = _uiState.asStateFlow()

    private var book: Book? = null
    private var contentProcessor: ContentProcessor? = null

    /** 已缓存正文的章节文件名，只有命中的章节才值得解析内容。 */
    private val cacheChapterNames = hashSetOf<String>()
    private var searchJob: Job? = null
    private var started = false

    /** 供 Activity 回传给阅读页用；与 [SearchContentUiState.results] 同一份。 */
    val searchResults: List<SearchResult>
        get() = _uiState.value.results

    /**
     * 由 Activity 在 `onActivityCreated` 调用一次。
     *
     * @param preset 阅读页经 `IntentData` 带回来的上次结果；非 null 时只回填输入框、
     *   不重新搜索（对齐旧版 `submit = searchResultList == null`）
     */
    fun start(
        bookUrl: String,
        searchWord: String?,
        searchResultIndex: Int,
        preset: List<SearchResult>?,
    ) {
        if (started) return
        started = true
        _uiState.update {
            it.copy(
                bookUrl = bookUrl,
                query = searchWord.orEmpty(),
                results = preset.orEmpty(),
                resultCounts = preset?.size ?: 0,
                searched = preset != null,
                initialIndex = searchResultIndex,
                requestFocus = preset == null,
                replaceEnabled = replaceEnabled,
                regexReplace = regexReplace,
            )
        }
        if (bookUrl.isEmpty()) {
            // 旧版取不到 bookUrl 时直接 return，页面停在空壳；这里把 loading 收掉即可
            _uiState.update { it.copy(loaded = true) }
            return
        }
        execute {
            appDb.bookDao.getBook(bookUrl)?.also { loaded ->
                book = loaded
                contentProcessor = ContentProcessor.get(loaded.name, loaded.origin)
                cacheChapterNames.addAll(BookHelp.getChapterFiles(loaded))
            }
        }.onSuccess { loaded ->
            if (loaded == null) {
                // 书被删了也要把 loading 收掉，否则界面一直空转
                _uiState.update { it.copy(loaded = true) }
                return@onSuccess
            }
            _uiState.update {
                it.copy(loaded = true, durChapterIndex = loaded.durChapterIndex)
            }
            if (preset == null && !searchWord.isNullOrBlank()) {
                runSearch(searchWord)
            }
        }
    }

    fun onQueryChange(value: String) {
        _uiState.update { it.copy(query = value) }
    }

    fun search() {
        runSearch(_uiState.value.query)
    }

    fun cancelSearch() {
        searchJob?.cancel()
        searchJob = null
        _uiState.update { it.copy(searching = false) }
    }

    fun toggleReplace() {
        replaceEnabled = !replaceEnabled
        _uiState.update { it.copy(replaceEnabled = replaceEnabled) }
    }

    fun toggleRegex() {
        regexReplace = !regexReplace
        _uiState.update { it.copy(regexReplace = regexReplace) }
    }

    /**
     * `EventBus.SAVE_CONTENT` 的落点：该章刚缓存完，补进可搜索集合。
     *
     * 旧版还会 `notifyItemChanged(chapter.index)` 重绑那一行，但 `convert` 里
     * `payloads` 非空时并没有任何字段变化——视觉上等于空操作，这里不再刷新列表。
     */
    fun onChapterSaved(bookUrl: String, fileName: String) {
        if (bookUrl != _uiState.value.bookUrl) return
        cacheChapterNames.add(fileName)
    }

    private fun runSearch(rawQuery: String) {
        val keyword = rawQuery.trim()
        if (keyword.isEmpty()) return
        val currentBook = book ?: return
        searchJob?.cancel()
        _uiState.update {
            it.copy(
                query = rawQuery,
                results = emptyList(),
                resultCounts = 0,
                searching = true,
                scannedChapters = 0,
                totalChapters = 0,
                searched = false,
            )
        }
        searchJob = viewModelScope.launch {
            val chapters = withContext(IO) {
                runCatching { appDb.bookChapterDao.getChapterList(currentBook.bookUrl) }
                    .onFailure {
                        AppLog.put("全文搜索取目录出错\n${it.localizedMessage}", it)
                    }
                    .getOrDefault(emptyList())
            }
            _uiState.update { it.copy(totalChapters = chapters.size) }
            val isLocalBook = currentBook.isLocal
            try {
                for (chapter in chapters) {
                    ensureActive()
                    if (!isLocalBook && !cacheChapterNames.contains(chapter.getFileName())) {
                        _uiState.update { it.copy(scannedChapters = it.scannedChapters + 1) }
                        continue
                    }
                    val chapterResults = withContext(IO) { searchChapter(keyword, chapter) }
                    ensureActive()
                    if (chapterResults.isNotEmpty()) {
                        _uiState.update {
                            it.copy(
                                results = it.results + chapterResults,
                                resultCounts = it.resultCounts + chapterResults.size,
                            )
                        }
                    }
                    _uiState.update { it.copy(scannedChapters = it.scannedChapters + 1) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.put("全文搜索出错\n${e.localizedMessage}", e)
            } finally {
                // 主动取消不算「搜完」：不要把空列表渲染成「无结果」空态
                _uiState.update {
                    if (isActive) {
                        it.copy(searching = false, searched = true)
                    } else {
                        it.copy(searching = false)
                    }
                }
            }
        }
    }

    private suspend fun searchChapter(query: String, chapter: BookChapter): List<SearchResult> {
        val currentBook = book ?: return emptyList()
        val processor = contentProcessor ?: return emptyList()
        val chapterContent = BookHelp.getContent(currentBook, chapter) ?: return emptyList()
        currentCoroutineContext().ensureActive()
        chapter.title = when (AppConfig.chineseConverterType) {
            1 -> ChineseUtils.t2s(chapter.title)
            2 -> ChineseUtils.s2t(chapter.title)
            else -> chapter.title
        }
        currentCoroutineContext().ensureActive()
        val content = processor.getContent(
            currentBook,
            chapter,
            chapterContent,
            useReplace = replaceEnabled,
        ).toString()
        val results = mutableListOf<SearchResult>()
        searchPosition(content, query).forEachIndexed { index, position ->
            currentCoroutineContext().ensureActive()
            val construct = getResultAndQueryIndex(content, position, query)
            results.add(
                SearchResult(
                    resultCountWithinChapter = index,
                    resultText = construct.second,
                    chapterTitle = chapter.title,
                    query = query,
                    chapterIndex = chapter.index,
                    queryIndexInResult = construct.first,
                    queryIndexInChapter = position,
                    isRegex = regexReplace,
                ),
            )
        }
        return results
    }

    private suspend fun searchPosition(content: String, pattern: String): List<Int> {
        val position: MutableList<Int> = mutableListOf()
        if (regexReplace) { // 正则表达式搜索
            try {
                Regex(pattern).findAll(content).forEach { match ->
                    currentCoroutineContext().ensureActive()
                    position.add(match.range.first)
                }
            } catch (e: Exception) {
                return position
            }
        } else {
            var index = content.indexOf(pattern)
            while (index >= 0) {
                currentCoroutineContext().ensureActive()
                position.add(index)
                index = content.indexOf(pattern, index + pattern.length)
            }
        }
        return position
    }

    private fun getResultAndQueryIndex(
        content: String,
        queryIndexInContent: Int,
        query: String,
    ): Pair<Int, String> {
        // 左右移动20个字符，构建关键词周边文字，在搜索结果里显示
        // 判断段落，只在关键词所在段落内分割
        // 利用标点符号分割完整的句
        // length和设置结合，自由调整周边文字长度
        val length = 20
        var po1 = queryIndexInContent - length
        var po2 = queryIndexInContent + query.length + length
        if (po1 < 0) {
            po1 = 0
        }
        if (po2 > content.length) {
            po2 = content.length
        }
        val queryIndexInResult = queryIndexInContent - po1
        val newText = content.substring(po1, po2)
        return queryIndexInResult to newText
    }
}
