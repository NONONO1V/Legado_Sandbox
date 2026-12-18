package io.legado.app.ui.association

import android.content.DialogInterface
import android.os.Bundle
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookSource
import io.legado.app.exception.NoStackTraceException
import io.legado.app.model.analyzeRule.AnalyzeUrl
import io.legado.app.model.webBook.WebBook
import io.legado.app.ui.book.info.BookInfoActivity
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.utils.GSON
import io.legado.app.utils.NetworkUtils
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.withContext
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text

/**
 * 添加书籍链接到书架，需要对应网站书源。
 *
 * `${origin}/${path}, {origin: bookSourceUrl}`，按以下顺序尝试匹配书源并添加网址：
 * 1. UrlOption 中指定的书源网址 bookSourceUrl；
 * 2. 在所有启用的书源中匹配 origin；
 * 3. 在所有启用的书源中用详情页正则匹配 `${origin}/${path}, {origin: bookSourceUrl}`。
 *
 * 旧版是 `BaseDialogFragment` + 内部 ViewModel + 两个 `MutableLiveData`（加载圈 /
 * 失败 toast）+ `RotateLoading`。本版收口到 [BaseComposeDialogFragment] +
 * [FragmentDialogSurface]：整条链路是一次性任务，直接在 [LaunchedEffect] 里跑完，
 * 成功跳详情、失败 toast，两条路径都关窗；不再需要 LiveData，也避开 `Coroutine`
 * 「任务太快完成时回调不执行」的陷阱。
 *
 * [onDismiss] 里 `finishOnDismiss` 的时序不能丢：在线导入页传 true，
 * 关窗后才结束 Activity（同 `BaseImportSourceDialog` 口径）。
 */
class AddToBookshelfDialog() : BaseComposeDialogFragment() {

    constructor(bookUrl: String, finishOnDismiss: Boolean = false) : this() {
        arguments = Bundle().apply {
            putString("bookUrl", bookUrl)
            putBoolean("finishOnDismiss", finishOnDismiss)
        }
    }

    override fun onStart() {
        super.onStart()
        // 全屏透明窗口，面板自己按 0.9 宽 + 内容高居中（对应旧 setLayout(0.9f, WRAP_CONTENT)）
        setupFragmentDialogWindow()
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        if (arguments?.getBoolean("finishOnDismiss") == true) {
            activity?.finish()
        }
    }

    @Composable
    override fun ComposeDialogContent() {
        val host = this@AddToBookshelfDialog
        val dismiss = { host.dismissAllowingStateLoss() }
        val fonts = LocalAppFonts.current

        LaunchedEffect(Unit) {
            val bookUrl = host.arguments?.getString("bookUrl")
            if (bookUrl.isNullOrBlank()) {
                host.toastOnUi(host.getString(R.string.debug_url_empty))
                dismiss()
                return@LaunchedEffect
            }
            // 已在书架时不再走书源匹配，直接跳详情页
            val existing = withContext(IO) { appDb.bookDao.getBook(bookUrl) }
            if (existing != null) {
                AppLog.put(
                    host.getString(R.string.already_in_bookshelf),
                    null,
                    true,
                    dialogName = "添加到书架",
                )
                host.openBookInfo(existing)
                dismiss()
                return@LaunchedEffect
            }
            runCatching {
                withContext(IO) {
                    val book = host.resolveBook(bookUrl)
                    appDb.searchBookDao.insert(book.toSearchBook())
                    book
                }
            }.onSuccess { book ->
                host.openBookInfo(book)
                dismiss()
            }.onFailure { error ->
                AppLog.put(
                    "添加书籍 $bookUrl 出错",
                    error,
                    dialogName = "添加到书架",
                )
                host.toastOnUi(
                    error.localizedMessage ?: host.getString(R.string.wrong_format)
                )
                dismiss()
            }
        }

        FragmentDialogSurface(
            onDismiss = dismiss,
            widthFraction = 0.9f,
            maxWidth = 560.dp,
            title = stringResource(R.string.add_to_bookshelf),
            buttons = {
                TextButton(onClick = dismiss) { Text(text = stringResource(R.string.cancel)) }
            },
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 96.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
                Text(
                    text = stringResource(R.string.loading),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = fonts.body,
                    ),
                    modifier = Modifier.padding(bottom = AppSpacing.sm),
                )
            }
        }
    }

    private fun openBookInfo(book: Book) {
        startActivity<BookInfoActivity> {
            putExtra("name", book.name)
            putExtra("author", book.author)
            putExtra("bookUrl", book.bookUrl)
        }
    }

    /** 逐级匹配书源并取回书籍信息；失败原因会作为 toast 文案直接显示给用户。 */
    private suspend fun resolveBook(bookUrl: String): Book {
        val baseUrl = NetworkUtils.getBaseUrl(bookUrl)
            ?: throw NoStackTraceException(
                getString(R.string.book_url_wrong_format)
            )
        val urlMatcher = AnalyzeUrl.paramPattern.matcher(bookUrl)
        if (urlMatcher.find()) {
            val origin = GSON.fromJsonObject<AnalyzeUrl.UrlOption>(
                bookUrl.substring(urlMatcher.end())
            ).getOrNull()?.getOrigin()
            origin?.let { originUrl ->
                appDb.bookSourceDao.getBookSource(originUrl)?.let { source ->
                    getBookInfo(bookUrl, source)?.let { return it }
                }
            }
        }
        appDb.bookSourceDao.getBookSourceAddBook(baseUrl)?.let { source ->
            getBookInfo(bookUrl, source)?.let { return it }
        }
        appDb.bookSourceDao.hasBookUrlPattern.forEach { part ->
            try {
                val source = part.getBookSource()!!
                if (bookUrl.matches(source.bookUrlPattern!!.toRegex())) {
                    getBookInfo(bookUrl, source)?.let { return it }
                }
            } catch (_: Exception) {
                // 单条书源规则异常不影响继续匹配其它书源
            }
        }
        throw NoStackTraceException(getString(R.string.no_matching_book_source))
    }

    private suspend fun getBookInfo(bookUrl: String, source: BookSource): Book? =
        runCatching {
            val book = Book(
                bookUrl = bookUrl,
                origin = source.bookSourceUrl,
                originName = source.bookSourceName,
            )
            WebBook.getBookInfoAwait(source, book)
        }.getOrNull()
}
