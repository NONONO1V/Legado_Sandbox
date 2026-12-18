package io.legado.app.ui.book.cache

import android.os.Bundle
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.constant.AppLog
import io.legado.app.constant.EventBus
import io.legado.app.constant.IntentAction
import io.legado.app.data.AppDatabase
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.help.ConcurrentRateLimiter
import io.legado.app.help.book.BookHelp
import io.legado.app.help.book.getExportFileName
import io.legado.app.help.book.tryParesExportFileName
import io.legado.app.help.config.AppConfig
import io.legado.app.lib.dialogs.SelectItem
import io.legado.app.model.CacheBook
import io.legado.app.service.ExportBookService
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.utils.ACache
import io.legado.app.utils.FileDoc
import io.legado.app.utils.checkWrite
import io.legado.app.utils.enableCustomExport
import io.legado.app.utils.flowWithLifecycleAndDatabaseChange
import io.legado.app.utils.isContentScheme
import io.legado.app.utils.observeEvent
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startService
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.verificationField
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 缓存 / 下载 / 导出页宿主。
 *
 * 旧版是 `VMBaseActivity<ActivityCacheBookBinding, CacheViewModel>`：Activity 自己持有
 * `allBooks` / `searchKey` / `menu`、装 SearchView、用 `onMenuOpened` 手改菜单勾选态，
 * 列表靠 Adapter + `notifyItemChanged` 增量刷新。Compose 侧只保留五件必须 Activity
 * 出面的事：目录授权、导出服务、缓存文件清理、事件总线订阅、Room 流订阅；
 * 其余状态与取数全在 [CacheViewModel]，UI 在 [CacheScreen]。
 */
class CacheActivity : BaseComposeActivity() {

    private val viewModel by viewModels<CacheViewModel>()
    private val exportBookPathKey = "exportBookPath"

    private var booksFlowJob: Job? = null

    /** 目录选择结果回来时要做什么；旧版把位置塞进 requestCode，过滤后位置会错位。 */
    private sealed interface ExportTarget {
        data object SetFolderOnly : ExportTarget
        data object All : ExportTarget
        data class Single(val bookUrl: String) : ExportTarget
    }

    private var pendingExportTarget: ExportTarget = ExportTarget.SetFolderOnly

    private val exportDir = registerForActivityResult(HandleFileContract()) { result ->
        val uri = result.uri ?: return@registerForActivityResult
        val path = if (uri.isContentScheme()) {
            uri.toString()
        } else {
            uri.path ?: return@registerForActivityResult
        }
        ACache.get().put(exportBookPathKey, path)
        when (val target = pendingExportTarget) {
            ExportTarget.SetFolderOnly -> Unit
            ExportTarget.All -> startExport(path, null)
            is ExportTarget.Single -> if (enableCustomExport()) {
                viewModel.showDialog(
                    CacheDialog.SectionExport(
                        target.bookUrl,
                        path,
                        AppConfig.episodeExportFileName.orEmpty(),
                    ),
                )
            } else {
                startExport(path, target.bookUrl)
            }
        }
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        viewModel.setGroupId(intent.getLongExtra("groupId", -1))
        viewModel.refreshMenu()
        observeBookData()
        observeGroupData()
    }

    override fun observeLiveBus() {
        observeEvent<String>(EventBus.EXPORT_BOOK) {
            viewModel.refreshExternalState()
        }
        observeEvent<String>(EventBus.UP_DOWNLOAD) { bookUrl ->
            viewModel.onDownloadChanged(bookUrl)
        }
        observeEvent<String>(EventBus.UP_DOWNLOAD_STATE) {
            viewModel.refreshExternalState()
        }
        observeEvent<Pair<Book, BookChapter>>(EventBus.SAVE_CONTENT) { (book, chapter) ->
            viewModel.onChapterSaved(book, chapter)
        }
    }

    private fun observeBookData() {
        booksFlowJob?.cancel()
        booksFlowJob = lifecycleScope.launch {
            appDb.bookDao.flowByGroup(viewModel.currentGroupId)
                .flowWithLifecycleAndDatabaseChange(
                    lifecycle,
                    table = AppDatabase.BOOK_TABLE_NAME,
                ).catch {
                    AppLog.put("缓存管理界面获取书籍列表失败\n${it.localizedMessage}", it)
                }.flowOn(IO).conflate().collect { books ->
                    viewModel.setBooks(books)
                }
        }
    }

    private fun observeGroupData() {
        lifecycleScope.launch {
            appDb.bookGroupDao.flowAll().catch {
                AppLog.put("缓存管理界面获取分组数据失败\n${it.localizedMessage}", it)
            }.flowOn(IO).conflate().collect { groups ->
                viewModel.setGroups(groups)
            }
        }
    }

    @Composable
    override fun ComposeContent() {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        CacheScreen(state = state, actions = buildActions())
    }

    private fun buildActions() = CacheActions(
        onBack = { finish() },
        onQueryChange = viewModel::setQuery,
        onMenuAction = ::onMenuAction,
        onToggleAllDownload = {
            if (CacheBook.isRun) {
                CacheBook.stop(this)
                viewModel.refreshExternalState()
            } else {
                viewModel.showDialog(CacheDialog.DownloadConfirm(all = false))
            }
        },
        onDownloadRange = { all ->
            if (CacheBook.isRun) {
                CacheBook.stop(this)
                viewModel.refreshExternalState()
            } else {
                viewModel.showDialog(CacheDialog.DownloadConfirm(all = all))
            }
        },
        onGroupSelect = { groupId ->
            viewModel.setGroupId(groupId)
            observeBookData()
        },
        onToggleDownload = ::toggleBookDownload,
        onClearCache = { bookUrl ->
            val book = viewModel.bookByUrl(bookUrl)
            if (book != null) {
                viewModel.showDialog(CacheDialog.ClearCache(bookUrl, book.name))
            }
        },
        onExport = ::exportBook,
        onDismissDialog = viewModel::dismissDialog,
        onClearCacheConfirm = { bookUrl ->
            lifecycleScope.launch(IO) {
                viewModel.bookByUrl(bookUrl)?.let { BookHelp.clearCache(it) }
                viewModel.clearCache(bookUrl)
                viewModel.dismissDialog()
            }
            Unit
        },
        onClearAllCacheConfirm = {
            lifecycleScope.launch(IO) {
                BookHelp.clearCache()
                viewModel.clearAllCache()
                viewModel.dismissDialog()
            }
            Unit
        },
        onDownloadConfirm = { all ->
            viewModel.dismissDialog()
            viewModel.visibleBooks().forEach { book ->
                CacheBook.start(
                    this,
                    book,
                    if (all) 0 else book.durChapterIndex,
                    book.lastChapterIndex,
                )
            }
            viewModel.refreshExternalState()
        },
        onExportTypeConfirm = { index ->
            AppConfig.exportType = index
            viewModel.refreshMenu()
            viewModel.dismissDialog()
        },
        onExportFileNameConfirm = { value ->
            AppConfig.bookExportFileName = value
            viewModel.dismissDialog()
        },
        onCharsetConfirm = { value ->
            AppConfig.exportCharset = value.ifBlank { "UTF-8" }
            viewModel.refreshMenu()
            viewModel.dismissDialog()
        },
        onCacheRateConfirm = { value ->
            if (value.isNotBlank() && !ConcurrentRateLimiter.isValidRate(value)) {
                toastOnUi(R.string.cache_rate_invalid)
            } else {
                AppConfig.cacheConcurrentRate = value.ifBlank { null }
                viewModel.refreshMenu()
                viewModel.dismissDialog()
            }
        },
        onSectionExportConfirm = ::confirmSectionExport,
        onPreviewFileName = ::previewFileName,
    )

    private fun onMenuAction(action: CacheMenuAction) {
        when (action) {
            CacheMenuAction.ExportAll -> exportAll()
            CacheMenuAction.ClearAllCache -> viewModel.showDialog(CacheDialog.ClearAllCache)
            CacheMenuAction.ToggleReplace -> {
                AppConfig.exportUseReplace = !AppConfig.exportUseReplace
                viewModel.refreshMenu()
            }

            CacheMenuAction.ToggleCustomExport -> {
                AppConfig.enableCustomExport = !AppConfig.enableCustomExport
                viewModel.refreshMenu()
            }

            CacheMenuAction.ToggleWebDav -> {
                AppConfig.exportToWebDav = !AppConfig.exportToWebDav
                viewModel.refreshMenu()
            }

            CacheMenuAction.ToggleNoChapterName -> {
                AppConfig.exportNoChapterName = !AppConfig.exportNoChapterName
                viewModel.refreshMenu()
            }

            CacheMenuAction.TogglePicsFile -> {
                AppConfig.exportPictureFile = !AppConfig.exportPictureFile
                viewModel.refreshMenu()
            }

            CacheMenuAction.ToggleParallelExport -> {
                AppConfig.parallelExportBook = !AppConfig.parallelExportBook
                viewModel.refreshMenu()
            }

            CacheMenuAction.ExportFolder -> selectExportFolder(ExportTarget.SetFolderOnly)
            CacheMenuAction.ExportFileName -> viewModel.showDialog(
                CacheDialog.ExportFileName(AppConfig.bookExportFileName.orEmpty()),
            )

            CacheMenuAction.ExportType -> viewModel.showDialog(CacheDialog.ExportType)
            CacheMenuAction.Charset -> viewModel.showDialog(
                CacheDialog.Charset(AppConfig.exportCharset),
            )

            CacheMenuAction.CacheRate -> viewModel.showDialog(
                CacheDialog.CacheRate(AppConfig.cacheConcurrentRate.orEmpty()),
            )

            CacheMenuAction.Log -> showDialogFragment<AppLogDialog>()
        }
    }

    private fun toggleBookDownload(bookUrl: String) {
        val book = viewModel.bookByUrl(bookUrl) ?: return
        val running = CacheBook.cacheBookMap[bookUrl]
        if (running != null && !running.isStop()) {
            CacheBook.remove(this, bookUrl)
        } else {
            CacheBook.start(this, book, 0, book.lastChapterIndex)
        }
        viewModel.refreshExternalState()
    }

    private fun exportBook(bookUrl: String) {
        val path = ACache.get().getAsString(exportBookPathKey)
        lifecycleScope.launch {
            if (path.isNullOrEmpty() ||
                withContext(IO) { !FileDoc.fromDir(path).checkWrite() }
            ) {
                selectExportFolder(ExportTarget.Single(bookUrl))
            } else if (enableCustomExport()) {
                viewModel.showDialog(
                    CacheDialog.SectionExport(
                        bookUrl,
                        path,
                        AppConfig.episodeExportFileName.orEmpty(),
                    ),
                )
            } else {
                startExport(path, bookUrl)
            }
        }
    }

    private fun exportAll() {
        val path = ACache.get().getAsString(exportBookPathKey)
        if (path.isNullOrEmpty()) {
            selectExportFolder(ExportTarget.All)
        } else {
            startExport(path, null)
        }
    }

    private fun selectExportFolder(target: ExportTarget) {
        val default = arrayListOf<SelectItem<Int>>()
        ACache.get().getAsString(exportBookPathKey)
            ?.takeIf { it.isNotEmpty() }
            ?.let { default.add(SelectItem(it, -1)) }
        pendingExportTarget = target
        exportDir.launch {
            title = getString(R.string.export_folder)
            otherActions = default
        }
    }

    /** bookUrl 为 null 时导出当前可见的全部书；旧版用 position（-10）表达同一件事。 */
    private fun startExport(path: String, bookUrl: String?) {
        val exportType = if (AppConfig.exportType == 1) "epub" else "txt"
        val urls = if (bookUrl != null) listOf(bookUrl) else viewModel.visibleBookUrls()
        if (urls.isEmpty()) {
            toastOnUi(R.string.no_book)
            return
        }
        urls.forEach { url ->
            startService<ExportBookService> {
                action = IntentAction.start
                putExtra("bookUrl", url)
                putExtra("exportType", exportType)
                putExtra("exportPath", path)
            }
        }
    }

    private fun confirmSectionExport(
        dialog: CacheDialog.SectionExport,
        form: CacheSectionForm,
    ) {
        if (form.allExport) {
            startExport(dialog.path, dialog.bookUrl)
            viewModel.dismissDialog()
            return
        }
        if (!verificationField(form.scope)) {
            toastOnUi(R.string.error_scope_input)
            return
        }
        if (viewModel.bookByUrl(dialog.bookUrl) == null) return
        if (form.fileName.isNotBlank() && tryParesExportFileName(form.fileName)) {
            AppConfig.episodeExportFileName = form.fileName
        }
        startService<ExportBookService> {
            action = IntentAction.start
            putExtra("bookUrl", dialog.bookUrl)
            putExtra("exportType", "epub")
            putExtra("exportPath", dialog.path)
            putExtra("epubSize", form.size.toIntOrNull() ?: 1)
            putExtra("epubScope", form.scope)
        }
        viewModel.dismissDialog()
    }

    private fun previewFileName(bookUrl: String, js: String): String {
        val book = viewModel.bookByUrl(bookUrl) ?: return "Error"
        if (js.isBlank() || !tryParesExportFileName(js)) return "Error"
        return "${getString(R.string.result_analyzed)}: ${book.getExportFileName("epub", 1, js)}"
    }
}
