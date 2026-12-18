package io.legado.app.ui.book.toc

import android.app.Activity.RESULT_OK
import android.content.Intent
import android.os.Bundle
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewModelScope
import io.legado.app.base.BaseComposeActivity
import io.legado.app.constant.EventBus
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.model.ReadBook
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.ui.book.bookmark.BookmarkDialog
import io.legado.app.ui.book.toc.compose.TocActions
import io.legado.app.ui.book.toc.compose.TocController
import io.legado.app.ui.book.toc.compose.TocScreen
import io.legado.app.ui.book.toc.rule.TxtTocRuleDialog
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.widget.dialog.WaitDialog
import io.legado.app.utils.longToastOnUi
import io.legado.app.utils.observeEvent
import io.legado.app.utils.observeEventSticky
import io.legado.app.utils.showDialogFragment

/**
 * 目录。
 *
 * Compose 化后本文件只剩三件必须 Activity 出面的事：
 * 1. **文件导出**（[HandleFileContract]）——书签 json / md 导出要系统文件选择器；
 * 2. **TxtTocRuleDialog.CallBack**——共享 View 弹窗的回调方（弹窗本体不迁移）；
 * 3. **`setResult` + `finish`**——对外结果契约 [TocActivityResult] 必须由 Activity 写。
 *
 * 其余（顶栏 tab / 搜索 / 双页列表 / 菜单 / 底栏）全在
 * [TocScreen] 与 `compose/` 下的各 pane / actions / controller 里。
 */
class TocActivity :
    BaseComposeActivity(),
    TxtTocRuleDialog.CallBack {

    private val viewModel by viewModels<TocViewModel>()

    private val exportDir = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            when (it.requestCode) {
                1 -> viewModel.saveBookmark(uri)
                2 -> viewModel.saveBookmarkMd(uri)
            }
        }
    }

    private val waitDialog by lazy { WaitDialog(this) }

    private val controller: TocController by lazy {
        TocController(
            viewModel = viewModel,
            actions = actions,
            scope = viewModel.viewModelScope,
        )
    }

    private val actions: TocActions by lazy { buildActions() }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        viewModel.bookData.observe(this) { controller.onBookLoaded(it) }
        intent.getStringExtra("bookUrl")?.let {
            viewModel.initBook(it)
        }
    }

    /**
     * 三个 LiveBus 事件从 `ChapterListFragment` 平移到宿主。
     *
     * 旧版 Fragment 自己 observe；Compose 侧 pane 是组合函数，拿不到 `observeEvent` 的
     * 接收者，故由宿主 observe 后转成 Controller 上的**状态**（不是一次性事件）——
     * 这样 pane 稍后才组合也不会漏掉。
     */
    override fun observeLiveBus() {
        observeEvent<Pair<Book, BookChapter>>(EventBus.SAVE_CONTENT) { (book, chapter) ->
            controller.onContentSaved(book, chapter)
        }
        observeEventSticky<String>(EventBus.TOC_PARTIAL_LOADED) { bookUrl ->
            controller.onTocPartialLoaded(bookUrl)
        }
        observeEventSticky<String>(EventBus.TOC_LOAD_COMPLETE) { bookUrl ->
            controller.onTocLoadComplete(bookUrl)
        }
    }

    /**
     * 平台操作集合（与书籍信息页同一模式）。
     *
     * 旧 `onCompatOptionsItemSelected` 的 14 个分支逐条落到这里（去掉 `menu_search`）。
     */
    private fun buildActions() = TocActions(
        onBackClick = { finish() },
        // ── 搜索（常驻框）──
        onSearchKeyChange = { controller.updateSearchKey(it) },
        // ── group_text（本地 txt）──
        onTocRegexClick = {
            showDialogFragment(
                TxtTocRuleDialog(viewModel.bookData.value?.tocUrl),
            )
        },
        onSplitLongChapterToggle = {
            viewModel.bookData.value?.let { book ->
                // 旧版读 MenuItem 的 isChecked 再取反；这里直接从 book 取反（同一语义）
                book.setSplitLongChapter(!book.getSplitLongChapter())
                upBookAndToc(book)
            }
        },
        // ── group_toc ──
        onReverseTocClick = {
            viewModel.reverseToc {
                setResult(
                    RESULT_OK,
                    Intent().apply {
                        putExtra("index", it.durChapterIndex)
                        putExtra("chapterPos", 0)
                    },
                )
                // 旧版这里还会刷新一次章节列表，随即就 finish 了，无意义，省略
                finish()
            }
        },
        onUseReplaceToggle = { controller.toggleUseReplace() },
        onLoadWordCountToggle = { controller.toggleCountWords() },
        onCollapseVolumeNameToggle = { controller.toggleCollapseVolume() },
        onShowFullChapterNameToggle = { controller.toggleShowFullChapterName() },
        // ── group_bookmark ──
        onExportBookmarkClick = {
            exportDir.launch {
                requestCode = 1
            }
        },
        onExportMdClick = {
            exportDir.launch {
                requestCode = 2
            }
        },
        onSearchChapterNameToggle = {
            controller.updateSearchChapterName(!viewModel.searchChapterName)
        },
        onSearchBookTextToggle = {
            controller.updateSearchBookText(!viewModel.searchBookText)
        },
        onSearchContentToggle = {
            controller.updateSearchContent(!viewModel.searchContent)
        },
        // ── 收尾 ──
        onLogClick = { showDialogFragment<AppLogDialog>() },
        // ── 跳章（外部契约，见 TocActivityResult）──
        onOpenChapter = { index, chapterChanged ->
            setResult(
                RESULT_OK,
                Intent()
                    .putExtra("index", index)
                    .putExtra("chapterChanged", chapterChanged),
            )
            finish()
        },
        onOpenVideoChapter = { index, chapterChanged, durVolumeIndex, chapterInVolumeIndex ->
            setResult(
                RESULT_OK,
                Intent()
                    .putExtra("index", index)
                    .putExtra("chapterChanged", chapterChanged)
                    .putExtra("durVolumeIndex", durVolumeIndex)
                    .putExtra("chapterInVolumeIndex", chapterInVolumeIndex),
            )
            finish()
        },
        onOpenBookmark = { index, chapterPos ->
            setResult(
                RESULT_OK,
                Intent()
                    .putExtra("index", index)
                    .putExtra("chapterPos", chapterPos),
            )
            finish()
        },
        // ── 长按 ──
        onChapterLongClick = { longToastOnUi(it) },
        onBookmarkLongClick = { showDialogFragment(BookmarkDialog(it, editPos = 0)) },
    )

    override fun onTocRegexDialogResult(tocRegex: String) {
        viewModel.bookData.value?.let { book ->
            book.tocUrl = tocRegex
            upBookAndToc(book)
        }
    }

    private fun upBookAndToc(book: Book) {
        waitDialog.show()
        viewModel.upBookTocRule(book) {
            waitDialog.dismiss()
            if (ReadBook.book == book) {
                if (it == null) {
                    ReadBook.upMsg(null)
                } else {
                    ReadBook.upMsg("LoadTocError:${it.localizedMessage}")
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        controller.clear()
    }

    @Composable
    override fun ComposeContent() {
        TocScreen(controller = controller, actions = actions)
    }
}
