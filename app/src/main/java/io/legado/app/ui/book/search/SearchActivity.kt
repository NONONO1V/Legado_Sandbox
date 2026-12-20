package io.legado.app.ui.book.search

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import io.legado.app.base.BaseComposeActivity
import io.legado.app.data.appDb
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.BookSourcePart
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.ui.blockrule.BlockRuleConfigDialog
import io.legado.app.ui.book.info.BookInfoActivity
import io.legado.app.ui.book.source.manage.BookSourceActivity
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 搜索页。
 *
 * UI 全在 [SearchScreen]；宿主只剩四件事：接收 Intent（关键词 / 搜索范围）、
 * 分发 Fragment 弹窗（范围 / 书源状态 / 屏蔽规则 / 日志）、跳详情页、页面生命周期里
 * 暂停恢复搜索。菜单从 AppCompat Menu 换成 Compose 下拉，不再有 `onMenuOpened` 手改勾选态。
 */
class SearchActivity :
    BaseComposeActivity(),
    SearchScopeDialog.Callback {

    private val viewModel by viewModels<SearchViewModel>()

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        receiptIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receiptIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.resume()
    }

    override fun onPause() {
        viewModel.pause()
        super.onPause()
    }

    @Composable
    override fun ComposeContent() {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        SearchScreen(state = state, actions = searchActions())
    }

    @Suppress("LongMethod")
    private fun searchActions() = SearchActions(
        onBack = { finish() },
        onQueryChange = viewModel::onQueryChange,
        onSubmit = viewModel::submit,
        onQueryFocusChanged = viewModel::onQueryFocusChanged,
        onClearQuery = { viewModel.onQueryChange("") },
        onOpenMenu = { viewModel.setMenuOpen(true) },
        onDismissMenu = { viewModel.setMenuOpen(false) },
        onToggleSearch = viewModel::toggleSearch,
        onLoadMore = viewModel::loadMore,
        onOpenSourceStatus = { showDialogFragment(SearchSourceStatusDialog()) },
        onSetPrecision = viewModel::setPrecision,
        onSetShowProgress = viewModel::setShowProgress,
        onOpenFontSize = {
            viewModel.setMenuOpen(false)
            viewModel.setDialog(SearchDialog.FontSize)
        },
        onOpenBlockRule = {
            viewModel.setMenuOpen(false)
            showBlockRuleConfig()
        },
        onOpenScope = {
            viewModel.setMenuOpen(false)
            showDialogFragment<SearchScopeDialog>()
        },
        onOpenSourceManage = {
            viewModel.setMenuOpen(false)
            startActivity<BookSourceActivity>()
        },
        onOpenLog = {
            viewModel.setMenuOpen(false)
            showDialogFragment(AppLogDialog())
        },
        onRemoveScope = viewModel::removeScope,
        onSelectScope = viewModel::selectScope,
        onClearScope = viewModel::clearScope,
        onBookClick = { book ->
            startActivity<BookInfoActivity> {
                putExtra("name", book.name)
                putExtra("author", book.author)
                putExtra("bookUrl", book.bookUrl)
                putExtra("origin", book.origin)
            }
        },
        onBookLongClick = viewModel::openSheet,
        onSearchHistoryKey = ::onHistoryKey,
        onDeleteHistory = viewModel::deleteHistory,
        onClearHistory = { viewModel.setDialog(SearchDialog.ClearHistory) },
        onConfirmClearHistory = viewModel::clearHistory,
        onFixEmptyResult = viewModel::fixEmptyResult,
        onCommitFontSize = {
            viewModel.setProgressFontSize(it)
            viewModel.dismissDialog()
        },
        onResetFontSize = viewModel::resetProgressFontSize,
        onDismissDialog = viewModel::dismissDialog,
        onDismissSheet = viewModel::dismissSheet,
        onAddToShelf = viewModel::addToBookshelf,
        onShowBookInfo = { book ->
            viewModel.dismissSheet()
            startActivity<BookInfoActivity> {
                putExtra("name", book.name)
                putExtra("author", book.author)
                putExtra("bookUrl", book.bookUrl)
                putExtra("origin", book.origin)
            }
        },
    )

    /**
     * 点历史词：同一词直接搜；书架里已有同名书时只填不搜（旧版同口径，避免把书架书当新书搜）。
     */
    private fun onHistoryKey(key: String) {
        if (viewModel.uiState.value.query == key) {
            viewModel.submit(key)
            return
        }
        lifecycleScope.launch {
            val hasShelfBook = withContext(Dispatchers.IO) {
                appDb.bookDao.findByName(key).isNotEmpty()
            }
            if (hasShelfBook) {
                viewModel.onQueryChange(key)
            } else {
                viewModel.submit(key)
            }
        }
    }

    private fun showBlockRuleConfig() {
        val dialog = BlockRuleConfigDialog()
        dialog.sourceUrl = ""
        dialog.allBooks = viewModel.rawSearchBooks()
        dialog.onRulesChanged = { viewModel.applyBlockRules() }
        dialog.show(supportFragmentManager, "searchBlockRuleConfig")
    }

    /**
     * 处理传入数据：搜索范围只当次生效（`save = false`），关键词为空时聚焦输入框。
     */
    private fun receiptIntent(intent: Intent?) {
        intent?.getStringExtra("searchScope")?.let {
            viewModel.adoptScope(it)
        }
        val key = intent?.getStringExtra("key")
        if (!key.isNullOrBlank()) {
            viewModel.submit(key)
        }
    }

    override fun onSearchScopeOk(searchScope: SearchScope) {
        viewModel.setScopeFromDialog(searchScope)
    }

    companion object {

        fun start(context: Context, key: String?, searchScope: String? = null) {
            context.startActivity<SearchActivity> {
                putExtra("key", key)
                putExtra("searchScope", searchScope)
            }
        }

        fun start(context: Context, source: BookSource, key: String? = null) {
            context.startActivity<SearchActivity> {
                putExtra("key", key)
                putExtra("searchScope", SearchScope(source).toString())
            }
        }

        fun start(context: Context, source: BookSourcePart, key: String? = null) {
            context.startActivity<SearchActivity> {
                putExtra("key", key)
                putExtra("searchScope", SearchScope(source).toString())
            }
        }
    }
}
