package io.legado.app.ui.book.import.local

import android.app.Application
import io.legado.app.R
import io.legado.app.constant.AppConst
import io.legado.app.constant.AppLog
import io.legado.app.constant.AppPattern.archiveFileRegex
import io.legado.app.constant.AppPattern.bookFileRegex
import io.legado.app.constant.PreferKey
import io.legado.app.model.localBook.LocalBook
import io.legado.app.ui.book.import.BaseImportBookViewModel
import io.legado.app.ui.book.import.ImportBookOrigin
import io.legado.app.ui.book.import.ImportBookRow
import io.legado.app.ui.book.import.ImportBookUiState
import io.legado.app.utils.AlphanumComparator
import io.legado.app.utils.ConvertUtils
import io.legado.app.utils.FileDoc
import io.legado.app.utils.delete
import io.legado.app.utils.getPrefInt
import io.legado.app.utils.list
import io.legado.app.utils.mapParallel
import io.legado.app.utils.putPrefInt
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.Channel.Factory.UNLIMITED
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.takeWhile

/**
 * 本地导入页的取数与排序。
 *
 * 旧版是 `callbackFlow + DataCallback`：`setItems/addItems/clear/upAdapter` 四个回调把
 * 文件列表塞进一个 `synchronizedList`，再 `map` 里按 `sort/filterKey` 排序，Activity
 * 收到流后交给 Adapter。Compose 侧直接把排序结果投影成 [ImportBookRow] 写进
 * [uiState]，选中集合也从 Adapter 的 `HashSet` 上提到基类（按 uri 字符串）。
 *
 * `FileDoc` 不进列表行模型：导入、删除、开读都按 [keyOf] 回查 [rawBooks]。
 */
class ImportBookViewModel(application: Application) :
    BaseImportBookViewModel(
        application,
        ImportBookUiState(
            origin = ImportBookOrigin.Local,
            titleRes = R.string.import_local,
            scopeRes = R.string.local_book,
            emptyRes = R.string.empty_msg_import_book,
        ),
    ) {

    var rootDoc: FileDoc? = null
    val subDocs = arrayListOf<FileDoc>()
    var sort = context.getPrefInt(PreferKey.localBookImportSort)
    var scanning = false

    private var rawBooks = listOf<ImportBook>()
    private var filterKey = ""

    init {
        setSort(sort)
    }

    private fun keyOf(file: FileDoc): String = file.uri.toString()

    fun fileDocByKey(key: String): FileDoc? = rawBooks.firstOrNull { keyOf(it.file) == key }?.file

    fun updateQuery(key: String?) {
        filterKey = key.orEmpty()
        publish()
    }

    fun changeSort(index: Int) {
        sort = index
        context.putPrefInt(PreferKey.localBookImportSort, index)
        setSort(index)
        // 扫描进行中时只记下排序偏好，不重排正在增量的列表（旧版同口径）
        if (!scanning) publish()
    }

    fun loadDoc(fileDoc: FileDoc) {
        execute {
            val docList = fileDoc.list { item ->
                when {
                    item.name.startsWith(".") -> false
                    item.isDir -> true
                    else -> item.name.matches(bookFileRegex) || item.name.matches(archiveFileRegex)
                }
            }
            rawBooks = docList!!.map { ImportBook(it) }
            clearSelection()
            publish()
        }.onError {
            toast(context.getString(R.string.import_book_list_error, it.localizedMessage.orEmpty()))
        }
    }

    /** 扫描当前文件夹及所有子文件夹，边扫边把命中的文件追加进列表。 */
    suspend fun scanDoc(fileDoc: FileDoc) {
        scanning = true
        try {
            clearRows()
            rawBooks = emptyList()
            val channel = Channel<FileDoc>(UNLIMITED)
            var n = 1
            channel.trySend(fileDoc)
            channel.consumeAsFlow()
                .mapParallel(16) { doc -> doc.list()!! }
                .onEach { fileDocs ->
                    n--
                    val found = fileDocs.filter {
                        if (it.isDir) {
                            n++
                            channel.trySend(it)
                            false
                        } else {
                            it.name.matches(bookFileRegex) || it.name.matches(archiveFileRegex)
                        }
                    }
                    rawBooks = rawBooks + found.map { ImportBook(it) }
                    publish()
                }.takeWhile {
                    n > 0
                }.catch {
                    toast(context.getString(R.string.import_book_scan_error, it.localizedMessage.orEmpty()))
                }.collect()
        } finally {
            // 协程被切目录取消时也要复位，否则排序菜单会一直认为「扫描进行中」
            scanning = false
        }
    }

    fun addSelectedToBookshelf() {
        val keys = state.selectedKeys
        val selected = rawBooks.filter { keyOf(it.file) in keys }
        if (selected.isEmpty()) return
        execute {
            LocalBook.importFiles(selected.map { it.file.uri })
            selected.forEach { it.isOnBookShelf = true }
            clearSelection()
            publish()
        }.onError {
            AppLog.put("添加书架失败\n${it.localizedMessage}", it)
            toast(context.getString(R.string.import_book_add_failed))
        }.onSuccess {
            toast(context.getString(R.string.import_book_add_success))
        }
    }

    fun deleteSelected() {
        val keys = state.selectedKeys
        val selected = rawBooks.filter { keyOf(it.file) in keys }
        if (selected.isEmpty()) return
        execute {
            selected.forEach { it.file.delete() }
            rawBooks = rawBooks.filterNot { it in selected }
            clearSelection()
            publish()
        }.onError {
            toast(context.getString(R.string.import_book_delete_error, it.localizedMessage.orEmpty()))
        }
    }

    private fun publish() {
        val comparator = when (sort) {
            2 -> compareBy<ImportBook>({ !it.isDir }, { -it.lastModified })
            1 -> compareBy({ !it.isDir }, { -it.size })
            else -> compareBy { !it.isDir }
        } then compareBy(AlphanumComparator) { it.name }
        val skipFilter = filterKey.isBlank()
        val rows = rawBooks.asSequence().filter {
            skipFilter || it.name.contains(filterKey)
        }.sortedWith(comparator).map {
            ImportBookRow(
                key = keyOf(it.file),
                name = it.name,
                isDir = it.isDir,
                isOnBookShelf = it.isOnBookShelf,
                tag = it.name.substringAfterLast("."),
                sizeText = ConvertUtils.formatFileSize(it.size),
                dateText = AppConst.dateFormat.format(it.lastModified),
            )
        }.toList()
        setRows(rows)
    }
}
