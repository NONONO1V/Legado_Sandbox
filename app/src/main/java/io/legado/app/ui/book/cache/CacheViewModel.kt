package io.legado.app.ui.book.cache

import android.app.Application
import androidx.lifecycle.viewModelScope
import io.legado.app.R
import io.legado.app.base.BaseViewModel
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.BookGroup
import io.legado.app.help.book.BookHelp
import io.legado.app.help.book.CacheManifestHelper
import io.legado.app.help.book.contains
import io.legado.app.help.book.isLocal
import io.legado.app.help.book.isMedia
import io.legado.app.help.book.isVideo
import io.legado.app.help.config.AppConfig
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.model.CacheBook
import io.legado.app.service.ExportBookService
import io.legado.app.utils.ConvertUtils
import io.legado.app.utils.cnCompare
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import splitties.init.appCtx
import java.io.File
import kotlin.math.max

/**
 * 缓存页状态的唯一真源。
 *
 * 旧版把列表数据放在 Activity 的 `allBooks` / `searchKey`、缓存统计放在这里的两个
 * HashMap、刷新靠 `upAdapterLiveData` 通知 Adapter，三处状态各自为政。这里统一收成
 * [uiState]：Room 流由宿主订阅后交给 `setBooks()`，下载/导出这类进程内的可变 Map
 * 由 [refreshExternalState] 取快照，任何变化都只走一次 [publish]。
 *
 * ViewModel 不持 Activity / View / Lifecycle；目录授权、导出服务、清文件、事件总线
 * 都留在 [CacheActivity]。
 */
class CacheViewModel(application: Application) : BaseViewModel(application) {

    private val _uiState = MutableStateFlow(CacheUiState())
    val uiState = _uiState.asStateFlow()

    private var loadChapterCoroutine: Coroutine<Unit>? = null

    /** 缓存每本书已缓存的章节 URL 集合与缓存目录占用，只在 Main 线程写入。 */
    private val cacheChapters = hashMapOf<String, HashSet<String>>()
    private val cacheSizes = hashMapOf<String, Long>()

    private var allBooks: List<Book> = emptyList()
    private var groupList: List<BookGroup> = emptyList()
    private var groupId: Long = -1
    private var searchKey: String = ""

    /** 相同书籍列表不重复扫描缓存目录。 */
    private var lastLoadedBooksKey: String? = null

    /** 正在重新计算的书籍，避免下载进度事件频繁触发重复计算。 */
    private val refreshingBooks = hashSetOf<String>()
    private val pendingRefreshBooks = hashSetOf<String>()
    private var isLoading = false

    val currentGroupId: Long get() = groupId

    fun setGroupId(id: Long) {
        groupId = id
        searchKey = ""
        publish()
    }

    fun setQuery(query: String) {
        searchKey = query
        publish()
    }

    fun setBooks(books: List<Book>) {
        allBooks = sortBooks(books.filter { !it.isLocal })
        loadCacheFiles(allBooks)
        publish()
    }

    fun setGroups(groups: List<BookGroup>) {
        groupList = groups
        publish()
    }

    fun refreshMenu() {
        _uiState.value = _uiState.value.copy(
            menu = CacheMenuState(
                exportUseReplace = AppConfig.exportUseReplace,
                enableCustomExport = AppConfig.enableCustomExport,
                exportNoChapterName = AppConfig.exportNoChapterName,
                exportToWebDav = AppConfig.exportToWebDav,
                exportPictureFile = AppConfig.exportPictureFile,
                parallelExportBook = AppConfig.parallelExportBook,
                exportTypeIndex = AppConfig.exportType,
                exportCharset = AppConfig.exportCharset,
                cacheRate = AppConfig.cacheConcurrentRate,
            ),
        )
    }

    fun showDialog(dialog: CacheDialog) {
        _uiState.value = _uiState.value.copy(dialog = dialog)
    }

    fun dismissDialog() {
        _uiState.value = _uiState.value.copy(dialog = null)
    }

    /** 事件总线驱动：下载状态、导出进度都是进程内可变 Map，取一次快照重发行。 */
    fun refreshExternalState() {
        publish()
    }

    fun onChapterSaved(book: Book, chapter: BookChapter) {
        // 视频书保存的是解析出的播放地址，不能据此认为章节已离线
        if (book.isVideo) return
        cacheChapters[book.bookUrl]?.add(chapter.url)
        publish()
    }

    fun onDownloadChanged(bookUrl: String) {
        publish()
        val book = allBooks.firstOrNull { it.bookUrl == bookUrl } ?: return
        if (!book.isVideo) return
        viewModelScope.launch {
            refreshCache(book)
            publish()
        }
    }

    fun clearCache(bookUrl: String) {
        cacheChapters[bookUrl] = hashSetOf()
        cacheSizes[bookUrl] = 0L
        lastLoadedBooksKey = null
        publish()
    }

    fun clearAllCache() {
        cacheChapters.clear()
        cacheSizes.clear()
        lastLoadedBooksKey = null
        publish()
    }

    /** 平台动作按 key 回查实体；列表行只带画得出来的字段。 */
    fun bookByUrl(bookUrl: String): Book? = allBooks.firstOrNull { it.bookUrl == bookUrl }

    fun visibleBooks(): List<Book> = filterBooks(allBooks)
    fun visibleBookUrls(): List<String> = visibleBooks().map { it.bookUrl }

    private fun filterBooks(books: List<Book>): List<Book> {
        val key = searchKey.trim()
        return if (key.isEmpty()) books else books.filter { it.contains(key) }
    }

    private fun sortBooks(books: List<Book>): List<Book> =
        when (AppConfig.getBookSortByGroupId(groupId)) {
            1 -> books.sortedByDescending { it.latestChapterTime }
            2 -> books.sortedWith { o1, o2 -> o1.name.cnCompare(o2.name) }
            3 -> books.sortedBy { it.order }
            4 -> books.sortedByDescending { max(it.latestChapterTime, it.durChapterTime) }
            else -> books.sortedByDescending { it.durChapterTime }
        }

    private fun publish() {
        val exportProgress = ExportBookService.exportProgress
        val exportMsg = ExportBookService.exportMsg
        val rows = filterBooks(allBooks).map { book ->
            val chapters = cacheChapters[book.bookUrl]
            val progress = exportProgress[book.bookUrl]
            CacheBookRow(
                bookUrl = book.bookUrl,
                name = book.name,
                author = book.getRealAuthor(),
                coverPath = book.getDisplayCover(),
                sourceOrigin = book.origin,
                isLocal = book.isLocal,
                isVideo = book.isVideo,
                totalChapterNum = book.totalChapterNum,
                cachedCount = chapters?.size ?: 0,
                cacheLoaded = chapters != null,
                cacheSizeText = ConvertUtils.formatFileSize(cacheSizes[book.bookUrl] ?: 0L),
                downloading = CacheBook.cacheBookMap[book.bookUrl]?.isRun() == true,
                exportMsg = exportMsg[book.bookUrl],
                exportProgress = progress?.let { value ->
                    if (book.totalChapterNum > 0) {
                        value.toFloat() / book.totalChapterNum
                    } else {
                        0f
                    }
                },
            )
        }
        val groupName = groupList.firstOrNull { it.groupId == groupId }?.groupName
        _uiState.value = _uiState.value.copy(
            subtitle = groupName ?: appCtx.getString(R.string.no_group),
            query = searchKey,
            rows = rows,
            groups = groupList.map { CacheGroupRow(it.groupId, it.groupName) },
            groupId = groupId,
            downloadRunning = CacheBook.isRun,
        )
    }

    /** 扫描书籍缓存文件；相同列表不重算，每本书独立并行查询。 */
    private fun loadCacheFiles(books: List<Book>) {
        if (isLoading) return
        val booksKey = books.map { it.bookUrl }.sorted().joinToString(",")
        if (booksKey == lastLoadedBooksKey) return
        loadChapterCoroutine?.cancel()
        loadChapterCoroutine = execute {
            isLoading = true
            try {
                val newBooks = books.filter { !cacheChapters.contains(it.bookUrl) }
                if (newBooks.isEmpty()) {
                    lastLoadedBooksKey = booksKey
                    return@execute
                }
                val results = newBooks.map { book ->
                    async(Dispatchers.IO) {
                        try {
                            calcBookCache(book)
                        } catch (e: Exception) {
                            hashSetOf<String>() to 0L
                        }
                    }
                }.awaitAll()
                // 结果统一回到 Main 线程写入，界面同时在读这两个 Map
                withContext(Dispatchers.Main) {
                    newBooks.forEachIndexed { index, book ->
                        val (chapterCaches, cacheSize) = results[index]
                        cacheChapters[book.bookUrl] = chapterCaches
                        cacheSizes[book.bookUrl] = cacheSize
                    }
                    publish()
                }
                lastLoadedBooksKey = booksKey
            } finally {
                isLoading = false
            }
        }
    }

    /** 计算单本书的已缓存章节与缓存目录占用。 */
    private suspend fun calcBookCache(book: Book): Pair<HashSet<String>, Long> {
        val chapters = appDb.bookChapterDao.getChapterList(book.bookUrl)
        val cacheNames = BookHelp.getCacheFiles(setOf(book.getFolderName()))[book.getFolderName()]
            ?: hashSetOf()
        val chapterCaches = hashSetOf<String>()
        if (book.isMedia) {
            // 音视频章节的离线内容是媒体文件，按媒体缓存判定（地址可能变过，走可用缓存地址）
            book.totalChapterNum = chapters.size
            val manifest = CacheManifestHelper.read(book)
            chapters.forEach { chapter ->
                val cached = chapter.isVolume ||
                    CacheManifestHelper.cachedMediaUrl(book, chapter, manifest) != null
                if (cached) {
                    chapterCaches.add(chapter.url)
                }
            }
            // 清单功能之前缓存的老书：地址已被新解析结果覆盖，只有一章时按缓存内容反推
            if (chapterCaches.isEmpty() && chapters.size == 1) {
                CacheManifestHelper.recoverLegacyMediaUrl(book)?.let {
                    chapterCaches.add(chapters.first().url)
                }
            }
        } else if (cacheNames.isNotEmpty()) {
            book.totalChapterNum = chapters.size
            // 标题/序号被目录刷新改过时按当前名字找不到缓存文件，清单里记着缓存当时的名字
            val manifest = CacheManifestHelper.read(book)
            chapters.forEach { chapter ->
                val cached = chapter.isVolume ||
                    CacheManifestHelper.cachedTextFileName(book, chapter, manifest, cacheNames) != null
                if (cached) {
                    chapterCaches.add(chapter.url)
                }
            }
        }
        val cacheSize = File(BookHelp.cachePath, book.getFolderName())
            .takeIf { it.exists() }
            ?.walkTopDown()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L
        return chapterCaches to cacheSize
    }

    /** 视频书缓存的是一章一个媒体文件，下载进度中需要按媒体缓存状态刷新。 */
    private suspend fun refreshCache(book: Book) {
        synchronized(refreshingBooks) {
            if (!refreshingBooks.add(book.bookUrl)) {
                // 刷新期间又来了事件，记下来补一次，避免界面停在中间值
                pendingRefreshBooks.add(book.bookUrl)
                return
            }
        }
        try {
            do {
                synchronized(pendingRefreshBooks) {
                    pendingRefreshBooks.remove(book.bookUrl)
                }
                val (chapterCaches, cacheSize) =
                    withContext(Dispatchers.IO) { calcBookCache(book) }
                withContext(Dispatchers.Main) {
                    cacheChapters[book.bookUrl] = chapterCaches
                    cacheSizes[book.bookUrl] = cacheSize
                }
            } while (synchronized(pendingRefreshBooks) {
                    pendingRefreshBooks.contains(book.bookUrl)
                })
        } finally {
            synchronized(refreshingBooks) {
                refreshingBooks.remove(book.bookUrl)
            }
        }
    }
}
