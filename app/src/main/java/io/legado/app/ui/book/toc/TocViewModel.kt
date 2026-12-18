package io.legado.app.ui.book.toc

import android.app.Application
import android.net.Uri
import androidx.lifecycle.MutableLiveData
import io.legado.app.R
import io.legado.app.base.BaseViewModel
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.exception.NoStackTraceException
import io.legado.app.help.book.BookHelp
import io.legado.app.model.ReadBook
import io.legado.app.model.localBook.LocalBook
import io.legado.app.utils.FileDoc
import io.legado.app.utils.GSON
import io.legado.app.utils.createFileIfNotExist
import io.legado.app.utils.openOutputStream
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.writeText

class TocViewModel(application: Application) : BaseViewModel(application) {
    var bookUrl: String = ""
    var bookData = MutableLiveData<Book>()
    var searchKey: String? = null

    var searchChapterName: Boolean = true
    var searchBookText: Boolean = true
    var searchContent: Boolean = true

    /**
     * 进入目录页时取书。
     *
     * **先用 [ReadBook.book] 的进度校正库快照**：阅读进度的权威值在阅读模块内存里，
     * 写库是异步的（[ReadBook.saveRead] 丢给 `executor`）。只从库里读，会拿到上一次
     * 落库的旧进度 —— 表现就是「从书籍信息页进目录不显示当前章节，退回书架页再进
     * 才显示」：那次来回正好把 `ReadBookActivity.onPause` 里的 `saveRead()` 等到了。
     *
     * 只有 `bookUrl` 相同才覆盖，其余字段一律以库为准（避免把内存里的临时状态写回去）。
     */
    fun initBook(bookUrl: String) {
        this.bookUrl = bookUrl
        execute {
            appDb.bookDao.getBook(bookUrl)?.let { book ->
                ReadBook.book?.takeIf { it.bookUrl == bookUrl }?.let { reading ->
                    book.durChapterIndex = reading.durChapterIndex
                    book.durChapterPos = reading.durChapterPos
                    if (!reading.durChapterTitle.isNullOrBlank()) {
                        book.durChapterTitle = reading.durChapterTitle
                    }
                }
                bookData.postValue(book)
            }
        }
    }

    fun upBookTocRule(book: Book, complete: (Throwable?) -> Unit) {
        execute {
            appDb.bookDao.update(book)
            LocalBook.getChapterList(book).let {
                appDb.bookChapterDao.delByBook(book.bookUrl)
                appDb.bookChapterDao.insert(*it.toTypedArray())
                appDb.bookDao.update(book)
                ReadBook.onChapterListUpdated(book)
                bookData.postValue(book)
            }
        }.onSuccess {
            complete.invoke(null)
        }.onError {
            complete.invoke(it)
        }
    }

    fun reverseToc(success: (book: Book) -> Unit) {
        execute {
            bookData.value?.apply {
                setReverseToc(!getReverseToc())
                val toc = appDb.bookChapterDao.getChapterList(bookUrl)
                // 先用旧 index 创建迁移器, 记住旧缓存文件名
                val migrator = BookHelp.createChapterCacheMigrator(this, toc)
                // 反转后章节序号全部变化, 当前阅读章节的索引同步映射:
                // 旧索引 i 对应新索引 (章节总数 - 1 - i), 保证选中章节不变
                val chapterSize = toc.size
                if (durChapterIndex in 0 until chapterSize) {
                    durChapterIndex = chapterSize - 1 - durChapterIndex
                }
                // 反转并重新编号 (toc.reversed() 共享对象引用, 必须在创建 migrator 之后修改 index)
                val newToc = toc.reversed()
                newToc.forEachIndexed { index, bookChapter ->
                    bookChapter.index = index
                }
                // 倒序后章节序号变化会导致缓存文件名变化, 迁移缓存文件
                migrator.migrate(newToc)
                appDb.bookChapterDao.insert(*newToc.toTypedArray())
                appDb.bookDao.update(this)
                bookData.postValue(this)
            }
        }.onSuccess {
            it?.let(success)
        }
    }

    fun saveBookmark(treeUri: Uri) {
        execute {
            val book = bookData.value
                ?: throw NoStackTraceException(context.getString(R.string.no_book))
            val fileName = "bookmark-${book.name} ${book.author}.json"
            val doc = FileDoc.fromUri(treeUri, true)
            doc.createFileIfNotExist(fileName).writeText(
                GSON.toJson(
                    appDb.bookmarkDao.getByBook(book.name, book.author),
                ),
            )
        }.onError {
            AppLog.put("📤导出失败\n${it.localizedMessage}", it, true)
        }.onSuccess {
            context.toastOnUi("导出成功")
        }
    }

    fun saveBookmarkMd(treeUri: Uri) {
        execute {
            val book = bookData.value
                ?: throw NoStackTraceException(context.getString(R.string.no_book))
            val fileName = "bookmark-${book.name} ${book.author}.md"
            val treeDoc = FileDoc.fromUri(treeUri, true)
            val fileDoc = treeDoc.createFileIfNotExist(fileName)
                .openOutputStream()
                .getOrThrow()
            fileDoc.use { outputStream ->
                outputStream.write("## ${book.name} ${book.author}\n\n".toByteArray())
                appDb.bookmarkDao.getByBook(book.name, book.author).forEach {
                    outputStream.write("#### ${it.chapterName}\n\n".toByteArray())
                    outputStream.write("###### 原文\n ${it.bookText}\n\n".toByteArray())
                    outputStream.write("###### 摘要\n ${it.content}\n\n".toByteArray())
                }
            }
        }.onError {
            AppLog.put("📤导出失败\n${it.localizedMessage}", it, true)
        }.onSuccess {
            context.toastOnUi("导出成功")
        }
    }
}
