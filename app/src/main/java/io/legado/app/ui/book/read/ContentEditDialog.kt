package io.legado.app.ui.book.read

import androidx.compose.material3.Text

import android.app.Application
import android.content.DialogInterface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.fragment.app.viewModels
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.lifecycleScope
import io.legado.app.R
import io.legado.app.base.BaseViewModel
import io.legado.app.data.appDb
import io.legado.app.data.entities.BookChapter
import io.legado.app.help.book.BookHelp
import io.legado.app.help.book.ContentProcessor
import io.legado.app.help.book.isLocal
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.model.ReadBook
import io.legado.app.model.webBook.WebBook
import io.legado.app.ui.widget.dialog.BaseContentEditDialog
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.material3.TextButton
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import io.legado.app.ui.widget.components.M3Input

/**
 * 书籍正文内容编辑。
 *
 * 界面全在 [BaseContentEditDialog] 里，本类只负责「取哪一章的正文、存回哪一章」，
 * 外加一个旧版就有的隐藏入口：点标题改章节名。
 */
class ContentEditDialog : BaseContentEditDialog() {

    private val viewModel by viewModels<ContentEditViewModel>()

    /** 正在改名的那一章；null 表示没在改名 */
    private var editingChapter by mutableStateOf<BookChapter?>(null)
    private var titleDraft by mutableStateOf("")

    override fun getTitle(): CharSequence = ReadBook.curTextChapter?.title ?: getString(R.string.edit_content)

    override fun getSourceType(): String = "chapterContent"

    override fun getSourceKey(): String = ReadBook.book?.bookUrl ?: ""

    override val onTitleClick: (() -> Unit)? = {
        lifecycleScope.launch {
            val book = ReadBook.book ?: return@launch
            val chapter = withContext(IO) {
                appDb.bookChapterDao.getChapter(book.bookUrl, ReadBook.durChapterIndex)
            } ?: return@launch
            titleDraft = chapter.title
            editingChapter = chapter
        }
    }

    override fun onContentReady() {
        viewModel.loadStateLiveData.observe(viewLifecycleOwner) { setLoading(it) }
        // 异步加载章节内容，落位到当前阅读进度所在行
        viewModel.initContent { content ->
            setContentText(content)
            scrollToOffset(ReadBook.durChapterPos)
        }
    }

    override fun onSave(content: String): Boolean {
        // 内容未变化时不保存，避免覆盖缓存
        if (content == viewModel.content) {
            return true
        }
        saveChapter(content)
        return true
    }

    override fun onReset() {
        viewModel.initContent(true) { content ->
            setContentText(content)
            ReadBook.loadContent(ReadBook.durChapterIndex, resetPageOffset = false)
        }
    }

    override fun onCancel(dialog: DialogInterface) {
        super.onCancel(dialog)
        // 取消时自动保存
        val content = contentText()
        if (content != viewModel.content) {
            saveChapter(content)
        }
    }

    @Composable
    override fun ContentOverlay() {
        val chapter = editingChapter ?: return
        AlertDialog(
            onDismissRequest = { editingChapter = null },
            title = {
                Text(text = stringResource(R.string.edit))
            },
            text = {
                M3Input(
                    value = titleDraft,
                    onValueChange = { titleDraft = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(text = stringResource(R.string.name)) },
                )
            },
            dismissButton = {
                TextButton(onClick = { editingChapter = null }) {
                    Text(text = stringResource(R.string.cancel))
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        editingChapter = null
                        renameChapter(chapter, titleDraft)
                    },
                ) {
                    Text(text = stringResource(R.string.confirm))
                }
            },
        )
    }

    private fun saveChapter(content: String) {
        Coroutine.async {
            val book = ReadBook.book ?: return@async
            val chapter = appDb.bookChapterDao
                .getChapter(book.bookUrl, ReadBook.durChapterIndex)
                ?: return@async
            BookHelp.saveText(book, chapter, content)
            ReadBook.loadContent(ReadBook.durChapterIndex, resetPageOffset = false)
        }
    }

    private fun renameChapter(chapter: BookChapter, title: String) {
        chapter.title = title
        lifecycleScope.launch {
            withContext(IO) {
                chapter.update()
            }
            setContentTitle(chapter.getDisplayTitle())
            ReadBook.loadContent(ReadBook.durChapterIndex, resetPageOffset = false)
        }
    }

    class ContentEditViewModel(application: Application) : BaseViewModel(application) {
        val loadStateLiveData = MutableLiveData<Boolean>()
        var content: String? = null

        fun initContent(reset: Boolean = false, success: (String) -> Unit) {
            execute {
                val book = ReadBook.book ?: return@execute null
                val chapter = appDb.bookChapterDao
                    .getChapter(book.bookUrl, ReadBook.durChapterIndex)
                    ?: return@execute null

                if (reset) {
                    content = null
                    BookHelp.delContent(book, chapter)
                    if (!book.isLocal) {
                        ReadBook.bookSource?.let { bookSource ->
                            WebBook.getContentAwait(bookSource, book, chapter)
                        }
                    }
                }

                // 懒加载书源且当前章节未完全加载，提示用户稍后编辑
                val bookSource = ReadBook.bookSource
                if (bookSource != null && bookSource.nextPageLazyLoad) {
                    val textChapter = ReadBook.curTextChapter
                    if (textChapter != null &&
                        textChapter.chapter.index == chapter.index &&
                        !textChapter.isFullyLoaded()
                    ) {
                        return@execute "[已开启下一页懒加载，加载完成后可编辑]"
                    }
                }

                // 从缓存文件读取（懒加载完成后已保存完整内容）
                return@execute content ?: let {
                    val contentProcessor = ContentProcessor.get(book.name, book.origin)
                    val cachedContent = BookHelp.getContent(book, chapter) ?: return@let null
                    contentProcessor.getContent(book, chapter, cachedContent, includeTitle = false)
                        .toString()
                }
            }.onStart {
                loadStateLiveData.postValue(true)
            }.onSuccess {
                content = it
                success.invoke(it ?: "")
            }.onFinally {
                loadStateLiveData.postValue(false)
            }
        }
    }
}
