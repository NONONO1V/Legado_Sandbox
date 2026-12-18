package io.legado.app.ui.book.import

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import io.legado.app.model.remote.RemoteBook
import io.legado.app.utils.FileDoc

/** 本地导入 / 远程书籍共用一个骨架，菜单与排序口径按来源分支。 */
enum class ImportBookOrigin {
    Local,
    Remote,
}

/**
 * 列表行模型。
 *
 * 只装画得出来的字段：旧 Adapter 直接把 [io.legado.app.ui.book.import.local.ImportBook]
 * 与 [RemoteBook] 当列表元素，选中集合又拿同一份实体做 `HashSet`，实体一改字段就容易出现
 * 「改名不重组 / 选中态对不上」。这里改用稳定 [key]（本地是 uri、远程是 path），
 * 真源留在各自 ViewModel 的 `rawBooks` 里，回查一律按 key。
 */
@Immutable
data class ImportBookRow(
    val key: String,
    val name: String,
    val isDir: Boolean,
    val isOnBookShelf: Boolean,
    val tag: String,
    val sizeText: String,
    val dateText: String,
) {
    val selectable: Boolean get() = !isDir && !isOnBookShelf
}

/** 两页共用的一份 UI 状态，真源是 `BaseImportBookViewModel.uiState`。 */
@Immutable
data class ImportBookUiState(
    val origin: ImportBookOrigin,
    @StringRes val titleRes: Int,
    @StringRes val scopeRes: Int,
    @StringRes val emptyRes: Int,
    val query: String = "",
    val path: String = "",
    val canGoBack: Boolean = false,
    val loading: Boolean = false,
    val rows: List<ImportBookRow> = emptyList(),
    val selectedKeys: Set<String> = emptySet(),
    val checkableCount: Int = 0,
    val selectedCount: Int = 0,
    /** 本地 0/1/2 = 名称/大小/时间；远程 0/1 = 名称/最后修改。 */
    val sortIndex: Int = 0,
    val sortAscending: Boolean = false,
    val storageHelp: String = "",
    val dialog: ImportBookDialog? = null,
)

/** 声明式弹窗：原 `lib.dialogs.alert/selector/customView` 三套命令式壳全部退场。 */
sealed interface ImportBookDialog {

    /** 首次进入、还没设置书籍保存位置时读 assets/storageHelp.md 说明。 */
    data object StorageHelp : ImportBookDialog

    /** 压缩包里点了一本书，但书架里没有：确认后导入并直接开读。 */
    data class ArchiveImport(val fileDoc: FileDoc, val fileName: String) : ImportBookDialog

    /** 压缩包里有多本符合规则的书：先选书名。 */
    data class ArchiveFileSelect(val fileDoc: FileDoc, val names: List<String>) : ImportBookDialog

    /** 本地：用 js 处理导入文件名。 */
    data class ImportFileName(val js: String) : ImportBookDialog

    /** 远程：本地找不到压缩包，确认后先下载再开读。 */
    data class RemoteDownload(val remoteBook: RemoteBook) : ImportBookDialog

    /** 远程：已在书架的书长按，确认重新加入。 */
    data class AddAgain(val remoteBook: RemoteBook) : ImportBookDialog
}

/** 一次性事件：ViewModel 里没法直接做的 Activity 侧动作。 */
sealed interface ImportBookEvent {
    data class Toast(val message: String) : ImportBookEvent

    /** WebDav 写入被拒（SecurityException），重新拉起目录授权。 */
    data object RequestBookTreeSelect : ImportBookEvent
}

/**
 * 页面动作集合。
 *
 * 绝大多数实现留在两个宿主 Activity：目录选择、权限、Fragment 弹窗、跳转阅读都是平台动作；
 * ViewModel 只改状态与取数。收成数据类是为了让共享 Screen 的形参不超过 5 个。
 */
data class ImportBookActions(
    val onBack: () -> Unit,
    val onQueryChange: (String) -> Unit,
    val onGoBackDir: () -> Unit,
    val onRowClick: (ImportBookRow) -> Unit,
    val onRowLongClick: (ImportBookRow) -> Unit = {},
    val onSelectAll: (Boolean) -> Unit,
    val onRevertSelection: () -> Unit,
    val onAddToBookshelf: () -> Unit,
    val onDismissDialog: () -> Unit,
    val onStorageConfirm: () -> Unit,
    val onStorageCancel: () -> Unit,
    val onArchiveImportConfirm: (ImportBookDialog.ArchiveImport) -> Unit,
    val onArchiveFileSelect: (ImportBookDialog.ArchiveFileSelect, Int) -> Unit,
    val onImportFileNameConfirm: (String) -> Unit = {},
    val onDeleteSelection: () -> Unit = {},
    val onRemoteDownloadConfirm: (ImportBookDialog.RemoteDownload) -> Unit = {},
    val onAddAgainConfirm: (ImportBookDialog.AddAgain) -> Unit = {},
    val onSelectFolder: () -> Unit = {},
    val onScanFolder: () -> Unit = {},
    val onImportFileName: () -> Unit = {},
    val onSortChange: (Int) -> Unit = {},
    val onSortAscendingChange: (Boolean) -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onServerConfig: () -> Unit = {},
    val onHelp: () -> Unit = {},
    val onLog: () -> Unit = {},
)
