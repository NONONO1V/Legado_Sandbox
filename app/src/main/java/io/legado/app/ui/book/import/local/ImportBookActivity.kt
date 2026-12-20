package io.legado.app.ui.book.import.local

import android.net.Uri
import android.os.Bundle
import androidx.activity.viewModels
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.lifecycleScope
import io.legado.app.R
import io.legado.app.data.appDb
import io.legado.app.help.config.AppConfig
import io.legado.app.lib.permission.Permissions
import io.legado.app.lib.permission.PermissionsCompat
import io.legado.app.ui.book.import.BaseImportBookActivity
import io.legado.app.ui.book.import.ImportBookActions
import io.legado.app.ui.book.import.ImportBookDialog
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.utils.ArchiveUtils
import io.legado.app.utils.FileDoc
import io.legado.app.utils.isContentScheme
import io.legado.app.utils.isUri
import io.legado.app.utils.launch
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Dispatchers.Main
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 导入本地书籍。
 *
 * 已迁到 Compose：列表、搜索、排序、扫描、多选操作栏与四类弹窗全在
 * [io.legado.app.ui.book.import.ImportBookScreen]，状态真源是 [ImportBookViewModel.uiState]。
 * 这里只剩目录授权、存储权限、文件树遍历与压缩包开读这些平台动作。
 *
 * 顺带清掉的旧件：`ActivityImportBookBinding` / `ItemImportBookBinding`、
 * `ImportBookAdapter`、三份菜单 XML 与 View 版 `SelectActionBar`。
 */
class ImportBookActivity : BaseImportBookActivity<ImportBookViewModel>() {

    override val viewModel by viewModels<ImportBookViewModel>()

    private var scanDocJob: Job? = null

    private val selectFolder = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            AppConfig.importBookPath = uri.toString()
            initRootDoc(true)
        }
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        requestBookStorage {
            if (AppConfig.importBookPath.isNullOrBlank()) {
                AppConfig.importBookPath = AppConfig.defaultBookTreeUri
            }
            initRootDoc()
        }
    }

    private fun initRootDoc(changedFolder: Boolean = false) {
        if (viewModel.rootDoc != null && !changedFolder) {
            upPath()
            return
        }
        val lastPath = AppConfig.importBookPath
        if (lastPath.isNullOrBlank()) {
            // 空态由 Compose 侧的空态布局承担，这里只需拉起目录选择
            selectFolder.launch()
            return
        }
        val rootUri = if (lastPath.isUri()) {
            lastPath.toUri()
        } else {
            Uri.fromFile(File(lastPath))
        }
        if (rootUri.isContentScheme()) {
            initRootPath(rootUri)
        } else {
            initRootPath(rootUri.path!!)
        }
    }

    private fun initRootPath(rootUri: Uri) {
        runCatching {
            val doc = DocumentFile.fromTreeUri(this, rootUri)
            if (doc == null || doc.name.isNullOrEmpty() || !doc.isDirectory) {
                selectFolder.launch()
            } else {
                viewModel.subDocs.clear()
                viewModel.rootDoc = FileDoc.fromDocumentFile(doc)
                upPath()
            }
        }.onFailure {
            selectFolder.launch()
        }
    }

    private fun initRootPath(path: String) {
        PermissionsCompat.Builder()
            .addPermissions(*Permissions.Group.STORAGE)
            .rationale(R.string.tip_perm_request_storage)
            .onGranted {
                runCatching {
                    val file = File(path)
                    if (!file.isDirectory) {
                        selectFolder.launch()
                    } else {
                        viewModel.subDocs.clear()
                        viewModel.rootDoc = FileDoc.fromFile(file)
                        upPath()
                    }
                }.onFailure {
                    selectFolder.launch()
                }
            }
            .request()
    }

    private fun upPath() {
        viewModel.rootDoc?.let {
            if (scanDocJob?.isActive == true) {
                scanDocJob?.cancel()
                viewModel.setLoading(false)
            }
            upDocs(it)
        }
    }

    private fun upDocs(rootDoc: FileDoc) {
        var path = rootDoc.name + File.separator
        var lastDoc = rootDoc
        for (doc in viewModel.subDocs) {
            lastDoc = doc
            path = path + doc.name + File.separator
        }
        viewModel.setPath(path, viewModel.subDocs.isNotEmpty())
        viewModel.clearRows()
        viewModel.clearSelection()
        viewModel.loadDoc(lastDoc)
    }

    /** 扫描当前文件夹及所有子文件夹。 */
    private fun scanFolder() {
        val doc = viewModel.rootDoc ?: return
        val lastDoc = viewModel.subDocs.lastOrNull() ?: doc
        viewModel.clearRows()
        viewModel.setLoading(true)
        scanDocJob?.cancel()
        scanDocJob = lifecycleScope.launch(IO) {
            try {
                viewModel.scanDoc(lastDoc)
            } finally {
                withContext(Main) {
                    viewModel.setLoading(false)
                }
            }
        }
    }

    private fun goBackDir(): Boolean {
        if (viewModel.subDocs.isEmpty()) return false
        viewModel.subDocs.removeAt(viewModel.subDocs.lastIndex)
        upPath()
        return true
    }

    private fun startRead(fileDoc: FileDoc) {
        if (!ArchiveUtils.isArchive(fileDoc.name)) {
            appDb.bookDao.getBookByFileName(fileDoc.name)?.let {
                val filePath = fileDoc.toString()
                if (it.bookUrl != filePath) {
                    it.bookUrl = filePath
                    appDb.bookDao.insert(it)
                }
                startReadBook(it)
            }
        } else {
            onArchiveFileClick(fileDoc)
        }
    }

    override fun buildActions(): ImportBookActions = ImportBookActions(
        onBack = { finish() },
        onQueryChange = { viewModel.updateQuery(it) },
        onGoBackDir = { goBackDir() },
        onRowClick = { row ->
            val fileDoc = viewModel.fileDocByKey(row.key)
            if (fileDoc != null) {
                when {
                    row.isDir -> {
                        viewModel.subDocs.add(fileDoc)
                        upPath()
                    }

                    row.isOnBookShelf -> startRead(fileDoc)
                    else -> viewModel.toggleSelection(row.key)
                }
            }
        },
        onSelectAll = viewModel::selectAll,
        onRevertSelection = viewModel::revertSelection,
        onAddToBookshelf = { viewModel.addSelectedToBookshelf() },
        onDeleteSelection = viewModel::deleteSelected,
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
        onImportFileNameConfirm = { js ->
            AppConfig.bookImportFileName = js
        },
        onImportFileName = {
            viewModel.showDialog(
                ImportBookDialog.ImportFileName(AppConfig.bookImportFileName.orEmpty()),
            )
        },
        onSelectFolder = { selectFolder.launch() },
        onScanFolder = { scanFolder() },
        onSortChange = viewModel::changeSort,
    )
}
