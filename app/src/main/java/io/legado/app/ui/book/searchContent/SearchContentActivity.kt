package io.legado.app.ui.book.searchContent

import android.content.Intent
import android.os.Bundle
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.legado.app.base.BaseComposeActivity
import io.legado.app.constant.EventBus
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.help.IntentData
import io.legado.app.utils.observeEvent
import io.legado.app.utils.postEvent

/**
 * 正文全文搜索。
 *
 * 页面、搜索进度与结果全在 [SearchContentScreen] / [SearchContentViewModel]，
 * 这里只剩必须 Activity 出面的事：
 *
 * 1. 从 intent 取 `bookUrl` / `searchWord` / `searchResultIndex` 与 `IntentData` 里的上次结果；
 * 2. `EventBus.SAVE_CONTENT` 订阅（缓存完一章后该章变得可搜）；
 * 3. 选中结果后的回传契约：`IntentData` 放 `searchResult$key` / `searchResultList$key`，
 *    intent 带 `key` / `index`，`RESULT_OK` 返回——[io.legado.app.ui.book.read.ReadBookActivity]
 *    的 `searchContentActivity` 回调按这套键取值，不能改。
 *
 * 顺带清掉 `SearchContentAdapter`、`item_search_list.xml` 与 `content_search.xml`。
 */
class SearchContentActivity : BaseComposeActivity() {

    private val viewModel by viewModels<SearchContentViewModel>()

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        viewModel.start(
            bookUrl = intent.getStringExtra("bookUrl").orEmpty(),
            searchWord = intent.getStringExtra("searchWord"),
            searchResultIndex = intent.getIntExtra("searchResultIndex", 0),
            preset = IntentData.get<List<SearchResult>>("searchResultList"),
        )
    }

    override fun observeLiveBus() {
        observeEvent<Pair<Book, BookChapter>>(EventBus.SAVE_CONTENT) { (book, chapter) ->
            viewModel.onChapterSaved(book.bookUrl, chapter.getFileName())
        }
    }

    @Composable
    override fun ComposeContent() {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        val actions = remember(viewModel) {
            SearchContentActions(
                onBack = { finish() },
                onQueryChange = viewModel::onQueryChange,
                onSearch = viewModel::search,
                onOpenResult = ::openSearchResult,
                onCancelSearch = viewModel::cancelSearch,
                onToggleReplace = viewModel::toggleReplace,
                onToggleRegex = viewModel::toggleRegex,
            )
        }
        SearchContentScreen(state = state, actions = actions)
    }

    private fun openSearchResult(index: Int) {
        val results = viewModel.searchResults
        val result = results.getOrNull(index) ?: return
        postEvent(EventBus.SEARCH_RESULT, results)
        val key = System.currentTimeMillis()
        IntentData.put("searchResult$key", result)
        IntentData.put("searchResultList$key", results)
        val data = Intent()
        data.putExtra("key", key)
        data.putExtra("index", index)
        setResult(RESULT_OK, data)
        finish()
    }
}
