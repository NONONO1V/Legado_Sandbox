package io.legado.app.ui.book.import.remote

import android.net.Uri
import android.os.Bundle
import androidx.activity.viewModels
import io.legado.app.data.appDb
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.LocalConfig
import io.legado.app.model.remote.RemoteBook
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.ui.book.import.BaseImportBookActivity
import io.legado.app.ui.book.import.ImportBookActions
import io.legado.app.ui.book.import.ImportBookDialog
import io.legado.app.utils.ArchiveUtils
import io.legado.app.utils.FileDoc
import io.legado.app.utils.find
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.showHelp
import java.io.File

/**
 * 展示远程书籍。
 *
 * 与本地导入页共用 `ImportBookScreen` / `BaseImportBookViewModel`；这里只保留
 * WebDav 目录栈、服务器配置弹窗、日志 / 帮助入口与压缩包开读。旧版的
 * `RemoteBookAdapter`、`activity_import_book.xml`、`menu/book_remote.xml` 与
 * `permissionDenialLiveData` 一并退场。
 */
class RemoteBookActivity :
    BaseImportBookActivity<RemoteBookViewModel>(),
    ServersDialog.Callback {

    override val viewModel by viewModels<RemoteBookViewModel>()

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        requestBookStorage { startLoad() }
    }

    override fun onBookStorageDenied() {
        finish()
    }

    private fun startLoad() {
        if (!LocalConfig.webDavBookHelpVersionIsLast) {
            showHelp("webDavBookHelp")
        }
        viewModel.initData { upPath() }
    }

    private fun upPath() {
        var path = if (viewModel.isDefaultWebdav) {
            "books" + File.separator
        } else {
            File.separator
        }
        for (dir in viewModel.dirList) {
            path = path + dir.filename + File.separator
        }
        viewModel.setPath(path, viewModel.dirList.isNotEmpty())
        viewModel.clearSelection()
        viewModel.loadRemoteBookList(viewModel.dirList.lastOrNull()?.path) {
            viewModel.setLoading(it)
        }
    }

    private fun goBackDir(): Boolean {
        if (viewModel.dirList.isEmpty()) return false
        viewModel.dirList.removeLastOrNull()
        upPath()
        return true
    }

    private fun startRead(remoteBook: RemoteBook) {
        val downloadFileName = remoteBook.filename
        if (!ArchiveUtils.isArchive(downloadFileName)) {
            appDb.bookDao.getBookByFileName(downloadFileName)?.let {
                startReadBook(it)
            }
        } else {
            val treeUri = AppConfig.defaultBookTreeUri ?: return
            val downloadArchiveFileDoc = FileDoc.fromUri(Uri.parse(treeUri), true)
                .find(downloadFileName)
            if (downloadArchiveFileDoc == null) {
                viewModel.showDialog(ImportBookDialog.RemoteDownload(remoteBook))
            } else {
                onArchiveFileClick(downloadArchiveFileDoc)
            }
        }
    }

    override fun onDialogDismiss(tag: String) {
        viewModel.initData { upPath() }
    }

    override fun buildActions(): ImportBookActions = ImportBookActions(
        onBack = { finish() },
        onQueryChange = { viewModel.updateQuery(it) },
        onGoBackDir = { goBackDir() },
        onRowClick = { row ->
            val remoteBook = viewModel.remoteBookByKey(row.key)
            if (remoteBook != null) {
                when {
                    row.isDir -> {
                        viewModel.dirList.add(remoteBook)
                        upPath()
                    }

                    row.isOnBookShelf -> startRead(remoteBook)
                    else -> viewModel.toggleSelection(row.key)
                }
            }
        },
        onRowLongClick = { row ->
            if (row.isOnBookShelf) {
                viewModel.remoteBookByKey(row.key)?.let {
                    viewModel.showDialog(ImportBookDialog.AddAgain(it))
                }
            }
        },
        onSelectAll = viewModel::selectAll,
        onRevertSelection = viewModel::revertSelection,
        onAddToBookshelf = {
            viewModel.setLoading(true)
            viewModel.addSelectedToBookshelf { viewModel.setLoading(false) }
        },
        onDismissDialog = viewModel::dismissDialog,
        onStorageConfirm = { confirmBookStorage() },
        onStorageCancel = { cancelBookStorage() },
        onArchiveImportConfirm = { dialog ->
            importArchiveAndRead(dialog.fileDoc, dialog.fileName)
        },
        onArchiveFileSelect = { dialog, index ->
            dialog.names.getOrNull(index)?.let {
                openArchiveEntry(dialog.fileDoc, it)
            }
        },
        onRemoteDownloadConfirm = { dialog ->
            viewModel.dismissDialog()
            viewModel.addToBookshelf(setOf(dialog.remoteBook)) {
                startRead(dialog.remoteBook)
            }
        },
        onAddAgainConfirm = { dialog ->
            viewModel.dismissDialog()
            viewModel.setLoading(true)
            viewModel.addToBookshelf(setOf(dialog.remoteBook)) {
                viewModel.setLoading(false)
            }
        },
        onRefresh = { upPath() },
        onSortChange = { index ->
            if (viewModel.state.sortIndex == index) {
                viewModel.setAscending(!viewModel.state.sortAscending)
            } else {
                viewModel.changeSort(index)
            }
        },
        onSortAscendingChange = viewModel::setAscending,
        onServerConfig = { showDialogFragment<ServersDialog>() },
        onHelp = { showHelp("webDavBookHelp") },
        onLog = { showDialogFragment<AppLogDialog>() },
    )
}
