package io.legado.app.ui.book.import

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.constant.AppPattern
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.help.config.AppConfig
import io.legado.app.model.localBook.LocalBook
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.utils.ArchiveUtils
import io.legado.app.utils.FileDoc
import io.legado.app.utils.startActivityForBook
import io.legado.app.utils.toastOnUi

/**
 * 本地导入 / 远程书籍两页的共同宿主。
 *
 * 旧版是 `VMBaseActivity<ActivityImportBookBinding, VM>`：基类 inflate 布局、
 * 装 SearchView、用 `suspendCancellableCoroutine + alert` 问书籍保存位置，
 * 子类各自操作 binding 里的 RecyclerView / 空态 / 进度条。Compose 侧换成
 * [BaseComposeActivity] 后，这里只保留四件必须 Activity 出面的事：
 *
 * 1. `HandleFileContract` 目录授权（WebDav 写入被拒或首次进入都要复用）；
 * 2. 读 assets/storageHelp.md 并弹「选择书籍保存位置」说明；
 * 3. 压缩包内书目的枚举、导入与开读（[ArchiveUtils] / [LocalBook] / DAO 都在这层）；
 * 4. [ImportBookScreen] 的组合与一次性事件收集。
 *
 * 两个子类只实现 `buildActions()` 与自己的目录/服务器初始化，不再碰布局。
 */
abstract class BaseImportBookActivity<VM : BaseImportBookViewModel> : BaseComposeActivity() {

    protected abstract val viewModel: VM

    /** 目录授权成功后要跑的初始化；旧版是 `setBookStorage()` 挂起协程的续体。 */
    private var storageReadyAction: (() -> Unit)? = null

    protected val localBookTreeSelect = registerForActivityResult(HandleFileContract()) { result ->
        val uri = result.uri
        if (uri != null) {
            AppConfig.defaultBookTreeUri = uri.toString()
            val action = storageReadyAction
            storageReadyAction = null
            action?.invoke()
        } else {
            storageReadyAction = null
            onBookStorageDenied()
        }
    }

    /** 远程页未设保存位置就退出；本地页按旧版口径仍继续显示空态引导。 */
    protected open fun onBookStorageDenied() = Unit

    /**
     * 确认保存位置：已配置就直接跑 [onReady]，否则弹说明弹窗，确认后由
     * [launchBookStorage] 拉起目录选择，结果回到 [localBookTreeSelect]。
     */
    protected fun requestBookStorage(onReady: () -> Unit) {
        if (!AppConfig.defaultBookTreeUri.isNullOrBlank()) {
            onReady()
            return
        }
        storageReadyAction = onReady
        viewModel.setStorageHelp(readStorageHelp())
        viewModel.showDialog(ImportBookDialog.StorageHelp)
    }

    protected fun confirmBookStorage() {
        viewModel.dismissDialog()
        localBookTreeSelect.launch {
            title = getString(R.string.select_book_folder)
        }
    }

    protected fun cancelBookStorage() {
        viewModel.dismissDialog()
        storageReadyAction = null
        onBookStorageDenied()
    }

    private fun readStorageHelp(): String = runCatching {
        String(assets.open("storageHelp.md").readBytes())
    }.getOrDefault("")

    protected fun startReadBook(book: Book) {
        startActivityForBook(book)
    }

    /** 点到一个压缩包：列出里面符合书籍规则的文件，单本直接进，多本先选。 */
    protected fun onArchiveFileClick(fileDoc: FileDoc) {
        val fileNames = runCatching {
            ArchiveUtils.getArchiveFilesName(fileDoc) {
                it.matches(AppPattern.bookFileRegex)
            }
        }.getOrElse {
            toastOnUi(R.string.unsupport_archivefile_entry)
            return
        }
        if (fileNames.isEmpty()) {
            toastOnUi(R.string.unsupport_archivefile_entry)
        } else if (fileNames.size == 1) {
            openArchiveEntry(fileDoc, fileNames[0])
        } else {
            viewModel.showDialog(ImportBookDialog.ArchiveFileSelect(fileDoc, fileNames))
        }
    }

    /** 压缩包内某一本：书架里已有就直接开读，否则问是否导入。 */
    protected fun openArchiveEntry(fileDoc: FileDoc, fileName: String) {
        appDb.bookDao.getBookByFileName(fileName)?.let {
            startReadBook(it)
        } ?: viewModel.showDialog(ImportBookDialog.ArchiveImport(fileDoc, fileName))
    }

    protected fun importArchiveAndRead(fileDoc: FileDoc, fileName: String) {
        viewModel.dismissDialog()
        LocalBook.importArchiveFile(fileDoc.uri, fileName) {
            it.contains(fileName)
        }.firstOrNull()?.let {
            startReadBook(it)
        }
    }

    @Composable
    final override fun ComposeContent() {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        LaunchedEffect(Unit) {
            viewModel.events.collect { event ->
                when (event) {
                    is ImportBookEvent.Toast -> toastOnUi(event.message)
                    ImportBookEvent.RequestBookTreeSelect -> localBookTreeSelect.launch {
                        title = getString(R.string.select_book_folder)
                    }
                }
            }
        }
        ImportBookScreen(state = state, actions = buildActions())
    }

    protected abstract fun buildActions(): ImportBookActions
}
