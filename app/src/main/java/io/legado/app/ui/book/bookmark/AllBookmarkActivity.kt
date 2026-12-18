package io.legado.app.ui.book.bookmark

import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.legado.app.base.BaseComposeActivity
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.Bookmark
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivityForBook
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 所有书签
 *
 * 已迁到 Compose：列表、分组吸顶、折叠全在 [AllBookmarkScreen] 里，这里只剩
 * 数据来源（DAO flow）和两件必须 Activity 出面的事（导出到文件、跳去读书）。
 *
 * 旧的 RecyclerView 实现被替换掉的部分：
 * - 原来写在 Adapter 里的分组/折叠 → Screen 里的 [BookmarkGroup] 与一份 Set
 * - 原来 ItemDecoration 在 Canvas 上手绘组头（连点中判定都要自己算 Rect）→ `stickyHeader`
 */
class AllBookmarkActivity : BaseComposeActivity() {

    private val viewModel by viewModels<AllBookmarkViewModel>()

    private val exportDir = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            when (it.requestCode) {
                1 -> viewModel.exportBookmark(uri)
                2 -> viewModel.exportBookmarkMd(uri)
            }
        }
    }

    @Composable
    override fun ComposeContent() {
        var query by rememberSaveable { mutableStateOf("") }
        val bookmarks by remember(query) {
            val flow = if (query.isBlank()) {
                appDb.bookmarkDao.flowAll()
            } else {
                appDb.bookmarkDao.flowSearchAll(query)
            }
            flow.flowOn(IO).catch {
                AppLog.put("所有书签界面获取数据失败\n${it.localizedMessage}", it)
                emit(emptyList())
            }
        }.collectAsStateWithLifecycle(emptyList())

        AllBookmarkScreen(
            bookmarks = bookmarks,
            query = query,
            onQueryChange = { query = it },
            onExportClick = { exportDir.launch { requestCode = 1 } },
            onExportMdClick = { exportDir.launch { requestCode = 2 } },
            onItemClick = { openBook(it) },
            onItemLongClick = { editBookmark(it) },
            onBackClick = { finish() },
        )
    }

    /** 点书签：书还在书架里就跳到那一章，否则退化成「编辑书签」对话框 */
    private fun openBook(bookmark: Bookmark) {
        lifecycleScope.launch {
            val book = withContext(IO) {
                appDb.bookDao.getBook(bookmark.bookName, bookmark.bookAuthor)
            }
            if (book == null) {
                editBookmark(bookmark)
            } else {
                startActivityForBook(book) {
                    putExtra("index", bookmark.chapterIndex)
                    putExtra("chapterPos", bookmark.chapterPos)
                }
            }
        }
    }

    private fun editBookmark(bookmark: Bookmark) {
        // editPos 只用来决定对话框要不要显示「删除」按钮；Compose 版删完由 flow 自己刷新列表，
        // 不需要 adapter 的位置，传 0 打开删除即可
        showDialogFragment(BookmarkDialog(bookmark, editPos = 0))
    }
}
