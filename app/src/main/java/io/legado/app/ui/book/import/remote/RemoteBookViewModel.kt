package io.legado.app.ui.book.import.remote

import android.app.Application
import io.legado.app.R
import io.legado.app.constant.AppConst
import io.legado.app.constant.AppLog
import io.legado.app.constant.BookType
import io.legado.app.data.appDb
import io.legado.app.exception.NoStackTraceException
import io.legado.app.help.AppWebDav
import io.legado.app.help.config.AppConfig
import io.legado.app.lib.webdav.Authorization
import io.legado.app.model.analyzeRule.CustomUrl
import io.legado.app.model.localBook.LocalBook
import io.legado.app.model.remote.RemoteBook
import io.legado.app.model.remote.RemoteBookWebDav
import io.legado.app.ui.book.import.BaseImportBookViewModel
import io.legado.app.ui.book.import.ImportBookEvent
import io.legado.app.ui.book.import.ImportBookOrigin
import io.legado.app.ui.book.import.ImportBookRow
import io.legado.app.ui.book.import.ImportBookUiState
import io.legado.app.utils.AlphanumComparator
import io.legado.app.utils.ConvertUtils

/**
 * 远程书籍页的取数与排序。
 *
 * 与本地页同构：`callbackFlow + DataCallback` 与 `permissionDenialLiveData` 一并退场，
 * 列表 / 筛选 / 排序 / 多选计数写进共享 `uiState`，权限拒绝改走一次性事件
 * [ImportBookEvent.RequestBookTreeSelect]，由宿主重新拉起目录授权。
 */
class RemoteBookViewModel(application: Application) :
    BaseImportBookViewModel(
        application,
        ImportBookUiState(
            origin = ImportBookOrigin.Remote,
            titleRes = R.string.remote_book,
            scopeRes = R.string.remote_book,
            emptyRes = R.string.empty,
        ),
    ) {

    var sortKey = RemoteBookSort.Default
    var sortAscending = false
    val dirList = arrayListOf<RemoteBook>()
    var isDefaultWebdav = false

    private var remoteBookWebDav: RemoteBookWebDav? = null
    private var rawBooks = listOf<RemoteBook>()
    private var filterKey = ""

    init {
        setSort(if (sortKey == RemoteBookSort.Name) 0 else 1, sortAscending)
    }

    fun remoteBookByKey(key: String): RemoteBook? = rawBooks.firstOrNull { it.path == key }

    fun updateQuery(key: String?) {
        filterKey = key.orEmpty()
        publish()
    }

    /** 菜单点排序项：换项重置为升序，点同一项时由宿主自己按「点两次反转」的语义处理。 */
    fun changeSort(index: Int) {
        sortKey = if (index == 0) RemoteBookSort.Name else RemoteBookSort.Default
        sortAscending = true
        setSort(index, true)
        publish()
    }

    fun setAscending(ascending: Boolean) {
        sortAscending = ascending
        setSort(state.sortIndex, ascending)
        publish()
    }

    fun initData(onSuccess: () -> Unit) {
        execute {
            isDefaultWebdav = false
            appDb.serverDao.get(AppConfig.remoteServerId)?.getWebDavConfig()?.let {
                val authorization = Authorization(it)
                remoteBookWebDav = RemoteBookWebDav(it.url, authorization, AppConfig.remoteServerId)
                return@execute
            }
            isDefaultWebdav = true
            remoteBookWebDav = AppWebDav.defaultBookWebDav
                ?: throw NoStackTraceException(context.getString(R.string.import_book_webdav_missing))
        }.onError {
            toast(context.getString(R.string.import_book_webdav_init_error, it.localizedMessage.orEmpty()))
        }.onSuccess {
            onSuccess()
        }
    }

    fun loadRemoteBookList(path: String?, loadCallback: (loading: Boolean) -> Unit) {
        executeLazy {
            val bookWebDav = remoteBookWebDav
                ?: throw NoStackTraceException(context.getString(R.string.import_book_webdav_missing))
            clearRows()
            rawBooks = emptyList()
            val url = path ?: bookWebDav.rootBookUrl
            rawBooks = bookWebDav.getRemoteBookList(url)
            publish()
        }.onError {
            AppLog.put("获取webDav书籍出错\n${it.localizedMessage}", it)
            toast(context.getString(R.string.import_book_webdav_list_error, it.localizedMessage.orEmpty()))
        }.onStart {
            loadCallback(true)
        }.onFinally {
            loadCallback(false)
        }.start()
    }

    fun addToBookshelf(books: Collection<RemoteBook>, finally: () -> Unit = {}) {
        if (books.isEmpty()) {
            finally()
            return
        }
        execute {
            val bookWebDav = remoteBookWebDav
                ?: throw NoStackTraceException(context.getString(R.string.import_book_webdav_missing))
            books.forEach { remoteBook ->
                val downloadBookUri = bookWebDav.downloadRemoteBook(remoteBook)
                LocalBook.importFiles(downloadBookUri).forEach { book ->
                    book.origin = BookType.webDavTag + CustomUrl(remoteBook.path)
                        .putAttribute("serverID", bookWebDav.serverID)
                        .toString()
                    book.save()
                }
                remoteBook.isOnBookShelf = true
            }
            publish()
        }.onError {
            AppLog.put("导入出错\n${it.localizedMessage}", it)
            toast(context.getString(R.string.import_book_import_error, it.localizedMessage.orEmpty()))
            if (it is SecurityException) {
                emitEvent(ImportBookEvent.RequestBookTreeSelect)
            }
        }.onFinally {
            finally()
        }
    }

    fun addSelectedToBookshelf(finally: () -> Unit = {}) {
        val keys = state.selectedKeys
        val selected = rawBooks.filter { it.path in keys }
        addToBookshelf(selected) {
            clearSelection()
            finally()
        }
    }

    private fun publish() {
        val skipFilter = filterKey.isBlank()
        val filtered = if (skipFilter) {
            rawBooks
        } else {
            rawBooks.filter {
                it.filename.contains(filterKey)
            }
        }
        val sorted = if (sortAscending) {
            when (sortKey) {
                RemoteBookSort.Name -> filtered.sortedWith(
                    compareBy<RemoteBook> { !it.isDir } then compareBy(AlphanumComparator) { it.filename },
                )

                else -> filtered.sortedWith(compareBy({ !it.isDir }, { it.lastModify }))
            }
        } else {
            when (sortKey) {
                RemoteBookSort.Name -> filtered.sortedWith { o1, o2 ->
                    val compare = -compareValues(o1.isDir, o2.isDir)
                    if (compare == 0) {
                        return@sortedWith -AlphanumComparator.compare(o1.filename, o2.filename)
                    }
                    return@sortedWith compare
                }

                else -> filtered.sortedWith { o1, o2 ->
                    val compare = -compareValues(o1.isDir, o2.isDir)
                    if (compare == 0) {
                        return@sortedWith -compareValues(o1.lastModify, o2.lastModify)
                    }
                    return@sortedWith compare
                }
            }
        }
        val rows = sorted.map {
            ImportBookRow(
                key = it.path,
                name = it.filename,
                isDir = it.isDir,
                isOnBookShelf = it.isOnBookShelf,
                tag = it.contentType,
                sizeText = ConvertUtils.formatFileSize(it.size),
                dateText = AppConst.dateFormat.format(it.lastModify),
            )
        }
        setRows(rows)
    }
}
