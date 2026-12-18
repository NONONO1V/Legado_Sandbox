package io.legado.app.ui.book.manage

import android.app.Application
import androidx.lifecycle.viewModelScope
import io.legado.app.R
import io.legado.app.base.BaseViewModel
import io.legado.app.constant.AppLog
import io.legado.app.constant.BookType
import io.legado.app.constant.EventBus
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookGroup
import io.legado.app.data.entities.BookSource
import io.legado.app.help.book.BookHelp
import io.legado.app.help.book.contains
import io.legado.app.help.book.isLocal
import io.legado.app.help.book.removeType
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.LocalConfig
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.model.SourceCallBack
import io.legado.app.model.localBook.LocalBook
import io.legado.app.model.webBook.WebBook
import io.legado.app.ui.book.toc.TocVolumeStateStore
import io.legado.app.utils.FileUtils
import io.legado.app.utils.GSON
import io.legado.app.utils.cnCompare
import io.legado.app.utils.postEvent
import io.legado.app.utils.stackTraceStr
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.writeToOutputStream
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

/**
 * 书架管理页的状态真源。
 *
 * 旧版是两个 `MutableLiveData`（批量换源开关 / 进度）+ Activity 里两条独立的
 * `lifecycleScope.launch` DAO flow + `SearchView` 的查询词 + `BookAdapter` 内部的
 * 选中集合。现在统一成 [StateFlow] 装 [BookshelfManageUiState]：
 *
 * - 分组与书籍两条 Room flow 上收到这里，排序、搜索过滤、行模型转换都在 [rebuildBooks]
 *   一处完成，不再靠 `notifyDataSetChanged()` / `notifyItemRangeChanged()` 刷 View；
 * - 选中集合按 `bookUrl` 存 [Set]，写库时再由 `bookMap` 换回实体；
 * - 批量换源进度不再走 `WaitDialog.setText()`，直接写进 state 由 Compose 弹窗渲染。
 *
 * 保留的旧行为：改分组 / 启停更新 / 删除写库后 `postEvent(BOOKSHELF_REFRESH)` 通知
 * 书架重算标签栏；批量换源逐本 `WebBook.preciseSearchAwait` + 目录抓取 + 延迟；
 * 删除时清掉分卷折叠记录并回调书源。
 */
class BookshelfManageViewModel(application: Application) : BaseViewModel(application) {

    private val _uiState = MutableStateFlow(BookshelfManageUiState())
    val uiState: StateFlow<BookshelfManageUiState> = _uiState.asStateFlow()

    /** 当前分组下**已排序、未过滤**的全部书籍，[rebuildBooks] 的输入。 */
    private var rawBooks: List<Book> = emptyList()

    /** bookUrl → 实体。列表传的是 [BookManageRow]，增删改要的是实体本身。 */
    private var bookMap: Map<String, Book> = emptyMap()
    private var allGroups: List<BookGroup> = emptyList()
    private var sortMode: Int = 0
    private var booksJob: Job? = null
    private var started = false

    /** 行内「分组」按钮点中的那本书，供 `ItemGroup` 回调用。 */
    private var actionItemUrl: String? = null

    var batchChangeSourceCoroutine: Coroutine<Unit>? = null
        private set

    fun start(groupId: Long) {
        if (started) return
        started = true
        _uiState.update {
            it.copy(
                groupId = groupId,
                openBookInfoByClickTitle = AppConfig.openBookInfoByClickTitle,
            )
        }
        resolveGroupName(groupId)
        observeGroups()
        observeBooks(groupId)
    }

    private fun resolveGroupName(groupId: Long) {
        execute {
            appDb.bookGroupDao.getByID(groupId)?.groupName
                ?: context.getString(R.string.no_group)
        }.onSuccess { name ->
            _uiState.update { it.copy(groupName = name) }
        }
    }

    private fun observeGroups() {
        viewModelScope.launch {
            appDb.bookGroupDao.flowAll()
                .catch {
                    AppLog.put("书架管理界面获取分组数据失败\n${it.localizedMessage}", it)
                }
                .flowOn(IO)
                .conflate()
                .collect { list ->
                    allGroups = list
                    _uiState.update {
                        it.copy(
                            groups = list.map { group ->
                                BookGroupRow(group.groupId, group.groupName)
                            },
                        )
                    }
                    // 行里的分组名依赖分组表，分组一变要整表重算
                    rebuildBooks()
                }
        }
    }

    private fun observeBooks(groupId: Long) {
        booksJob?.cancel()
        booksJob = viewModelScope.launch {
            // getBookSortByGroupId 里有一次同步 DAO 查询，旧版是在主线程直接调的，
            // 这里挪到 IO，避免 Compose 页首帧被数据库阻塞
            val bookSort = withContext(IO) { AppConfig.getBookSortByGroupId(groupId) }
            sortMode = bookSort
            appDb.bookDao.flowByGroup(groupId)
                .map { list -> sortBooks(list, bookSort) }
                .catch {
                    AppLog.put("书架管理界面获取书籍列表失败\n${it.localizedMessage}", it)
                }
                .flowOn(IO)
                .conflate()
                .collect { list ->
                    rawBooks = list
                    bookMap = list.associateBy { it.bookUrl }
                    rebuildBooks()
                }
        }
    }

    private fun sortBooks(list: List<Book>, bookSort: Int): List<Book> = when (bookSort) {
        1 -> list.sortedByDescending { it.latestChapterTime }
        2 -> list.sortedWith { o1, o2 -> o1.name.cnCompare(o2.name) }
        3 -> list.sortedBy { it.order }
        4 -> list.sortedByDescending { max(it.latestChapterTime, it.durChapterTime) }
        else -> list.sortedByDescending { it.durChapterTime }
    }

    /** 排序结果 / 分组表 / 搜索词任一变化后，重算可见列表与选中计数。 */
    private fun rebuildBooks() {
        val query = _uiState.value.query
        val visible = rawBooks.filter { query.isBlank() || it.contains(query) }
        val visibleUrls = visible.mapTo(hashSetOf()) { it.bookUrl }
        _uiState.update { state ->
            state.copy(
                books = visible.map { book -> rowOf(book) },
                selectedCount = state.selectedUrls.count { it in visibleUrls },
                canDrag = sortMode == 3 && query.isBlank(),
            )
        }
    }

    private fun rowOf(book: Book): BookManageRow = BookManageRow(
        bookUrl = book.bookUrl,
        name = book.name,
        author = book.author,
        coverPath = book.getDisplayCover(),
        coverName = book.name,
        coverAuthor = book.author,
        coverOrigin = book.origin,
        originLabel = if (book.isLocal) {
            context.getString(R.string.local_book)
        } else {
            book.originName
        },
        groupLabel = allGroups
            .filter { it.groupId > 0 && (it.groupId and book.group) > 0 }
            .joinToString(",") { it.groupName },
        group = book.group,
        isLocal = book.isLocal,
        order = book.order,
    )

    // ── 界面事件 ────────────────────────────────────────────────────────────

    fun onQueryChange(value: String) {
        _uiState.update { it.copy(query = value) }
        rebuildBooks()
    }

    fun onGroupChange(groupId: Long) {
        resolveGroupName(groupId)
        _uiState.update { it.copy(groupId = groupId) }
        observeBooks(groupId)
    }

    fun onSelectionChange(selected: Set<String>) {
        val visibleUrls = _uiState.value.books.mapTo(hashSetOf()) { it.bookUrl }
        _uiState.update {
            it.copy(
                selectedUrls = selected,
                selectedCount = selected.count { url -> url in visibleUrls },
            )
        }
    }

    fun selectAll(selectAll: Boolean) {
        val state = _uiState.value
        val visibleUrls = state.books.mapTo(hashSetOf()) { it.bookUrl }
        // 取消全选清空整个集合（含当前被搜索词过滤掉的项），与旧 selectedBooks.clear() 一致
        onSelectionChange(if (selectAll) state.selectedUrls + visibleUrls else emptySet())
    }

    fun revertSelection() {
        val state = _uiState.value
        val visibleUrls = state.books.mapTo(hashSetOf()) { it.bookUrl }
        onSelectionChange((state.selectedUrls - visibleUrls) + (visibleUrls - state.selectedUrls))
    }

    /** 首尾两个选中项之间的行全部补上；一个都没选时旧版会抛异常，这里直接返回。 */
    fun checkSelectedInterval() {
        val state = _uiState.value
        val positions = state.books.indices.filter {
            state.books[it].bookUrl in state.selectedUrls
        }
        if (positions.isEmpty()) return
        val from = positions.first()
        val to = positions.last()
        onSelectionChange(
            state.selectedUrls + state.books.subList(from, to + 1).map { it.bookUrl },
        )
    }

    fun toggleOpenBookInfoByClickTitle() {
        val next = !AppConfig.openBookInfoByClickTitle
        AppConfig.openBookInfoByClickTitle = next
        _uiState.update { it.copy(openBookInfoByClickTitle = next) }
    }

    /** 松手后按当前可见顺序整体重排 `order` 并写库（手动排序 + 无搜索词时才会调用）。 */
    fun onReorder(rows: List<BookManageRow>) {
        if (!_uiState.value.canDrag) return
        val ordered = rows.mapIndexedNotNull { index, row ->
            bookMap[row.bookUrl]?.copy(order = index + 1)
        }
        if (ordered.isEmpty()) return
        rawBooks = ordered
        bookMap = ordered.associateBy { it.bookUrl }
        rebuildBooks()
        updateBook(*ordered.toTypedArray())
    }

    fun showDialog(dialog: BookshelfManageDialog) {
        _uiState.update { it.copy(dialog = dialog) }
    }

    fun dismissDialog() {
        _uiState.update { it.copy(dialog = null) }
    }

    fun onRowGroupClick(bookUrl: String) {
        actionItemUrl = bookUrl
    }

    /** 当前可见且仍存在的选中实体。 */
    private fun selectedBooks(): List<Book> {
        val state = _uiState.value
        return state.books
            .filter { it.bookUrl in state.selectedUrls }
            .mapNotNull { bookMap[it.bookUrl] }
    }

    fun deleteSelection(deleteOriginal: Boolean) {
        LocalConfig.deleteBookOriginal = deleteOriginal
        deleteBooks(selectedBooks(), deleteOriginal)
        dismissDialog()
    }

    fun deleteSingle(bookUrl: String, deleteOriginal: Boolean) {
        LocalConfig.deleteBookOriginal = deleteOriginal
        bookMap[bookUrl]?.let { deleteBooks(listOf(it), deleteOriginal) }
        dismissDialog()
    }

    fun upCanUpdateSelection(canUpdate: Boolean) = upCanUpdate(selectedBooks(), canUpdate)

    fun clearCacheSelection() = clearCache(selectedBooks())

    fun changeSourceSelection(source: BookSource) = changeSource(selectedBooks(), source)

    /** [io.legado.app.ui.book.group.GroupSelectDialog.CallBack.upGroup] 的落点。 */
    fun applyGroup(requestCode: Int, groupId: Long) {
        val selected = selectedBooks()
        val changed = when (requestCode) {
            BookshelfManageRequest.MoveToGroup -> selected.map { it.copy(group = groupId) }
            BookshelfManageRequest.ItemGroup ->
                actionItemUrl
                    ?.let { url -> bookMap[url]?.copy(group = groupId) }
                    ?.let { listOf(it) }
                    ?: emptyList()
            BookshelfManageRequest.AddToGroup -> selected.map {
                it.copy(group = it.group or groupId)
            }
            BookshelfManageRequest.RemoveFromGroup -> selected.map {
                it.copy(group = it.group and groupId.inv())
            }
            else -> emptyList()
        }
        actionItemUrl = null
        if (changed.isNotEmpty()) {
            updateBook(*changed.toTypedArray())
        }
    }

    fun cancelBatchChangeSource() {
        batchChangeSourceCoroutine?.cancel()
        batchChangeSourceCoroutine = null
        _uiState.update {
            if (it.dialog is BookshelfManageDialog.BatchChangeSource) {
                it.copy(dialog = null, batchProcess = "")
            } else {
                it
            }
        }
    }

    // ── 写库与批量任务（沿用旧实现，只把 LiveData 换成 state） ─────────────────

    fun upCanUpdate(books: List<Book>, canUpdate: Boolean) {
        execute {
            val array = Array(books.size) {
                books[it].copy(canUpdate = canUpdate).apply {
                    if (!canUpdate) {
                        removeType(BookType.updateError)
                    }
                }
            }
            appDb.bookDao.update(*array)
        }.onFinally {
            // 更新状态影响「不可更新」等智能标签的命中，写库完成后刷新书架标签栏
            postEvent(EventBus.BOOKSHELF_REFRESH, "")
        }
    }

    fun updateBook(vararg book: Book) {
        execute {
            appDb.bookDao.update(*book)
        }.onFinally {
            // 改分组会同时改变原分组与新分组的标签命中数量，必须通知书架重算标签栏
            postEvent(EventBus.BOOKSHELF_REFRESH, "")
        }
    }

    private fun deleteBooks(books: List<Book>, deleteOriginal: Boolean) {
        execute {
            // 分卷折叠记录只属于在架书籍，书删了记录随之删（各删除入口同一口径）
            books.forEach { TocVolumeStateStore.clear(it.bookUrl) }
            appDb.bookDao.delete(*books.toTypedArray())
            books.forEach {
                if (it.isLocal) {
                    // 本地书由 LocalBook 一并清缓存与封面
                    LocalBook.deleteBook(it, deleteOriginal)
                } else {
                    // 移出书架要连缓存一起清：缓存清单会让 clearInvalidCache 跳过该目录，
                    // 不清的话这份缓存会一直占着空间
                    BookHelp.clearCache(it)
                    val source = appDb.bookSourceDao.getBookSource(it.origin)
                    SourceCallBack.callBackBook(SourceCallBack.DEL_BOOK_SHELF, source, it)
                }
            }
        }.onFinally {
            postEvent(EventBus.BOOKSHELF_REFRESH, "")
        }
    }

    fun saveAllUseBookSourceToFile(success: (file: File) -> Unit) {
        execute {
            val path = "${context.filesDir}/shareBookSource.json"
            FileUtils.delete(path)
            val file = FileUtils.createFileWithReplace(path)
            val sources = appDb.bookDao.getAllUseBookSource()
            file.outputStream().buffered().use {
                GSON.writeToOutputStream(it, sources)
            }
            file
        }.onSuccess {
            success.invoke(it)
        }.onError {
            context.toastOnUi(it.stackTraceStr)
        }
    }

    fun changeSource(books: List<Book>, source: BookSource) {
        batchChangeSourceCoroutine?.cancel()
        batchChangeSourceCoroutine = execute {
            val changeSourceDelay = AppConfig.batchChangeSourceDelay * 1000L
            books.forEachIndexed { index, book ->
                _uiState.update { it.copy(batchProcess = "${index + 1} / ${books.size}") }
                if (book.isLocal) return@forEachIndexed
                if (book.origin == source.bookSourceUrl) return@forEachIndexed
                val newBook = WebBook.preciseSearchAwait(source, book.name, book.author)
                    .onFailure {
                        AppLog.put("搜索书籍出错\n${it.localizedMessage}", it, true)
                    }.getOrNull() ?: return@forEachIndexed
                kotlin.runCatching {
                    if (newBook.tocUrl.isEmpty()) {
                        WebBook.getBookInfoAwait(source, newBook)
                    }
                }.onFailure {
                    AppLog.put("获取书籍详情出错\n${it.localizedMessage}", it, true)
                    return@forEachIndexed
                }
                WebBook.getChapterListAwait(source, newBook)
                    .onFailure {
                        AppLog.put("获取目录出错\n${it.localizedMessage}", it, true)
                    }.getOrNull()?.let { toc ->
                        book.migrateTo(newBook, toc)
                        book.removeType(BookType.updateError)
                        appDb.bookDao.insert(newBook)
                        appDb.bookChapterDao.insert(*toc.toTypedArray())
                    }
                delay(changeSourceDelay)
            }
        }.onStart {
            _uiState.update {
                it.copy(dialog = BookshelfManageDialog.BatchChangeSource, batchProcess = "")
            }
        }.onFinally {
            _uiState.update {
                if (it.dialog is BookshelfManageDialog.BatchChangeSource) {
                    it.copy(dialog = null, batchProcess = "")
                } else {
                    it
                }
            }
        }
    }

    fun clearCache(books: List<Book>) {
        execute {
            books.forEach {
                BookHelp.clearCache(it)
            }
        }.onSuccess {
            context.toastOnUi(R.string.clear_cache_success)
        }
    }
}
