package io.legado.app.ui.book.manage

import android.os.Bundle
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.legado.app.base.BaseComposeActivity
import io.legado.app.data.entities.BookSource
import io.legado.app.help.ExportResultHandler
import io.legado.app.ui.book.group.GroupManageDialog
import io.legado.app.ui.book.group.GroupSelectDialog
import io.legado.app.ui.book.info.BookInfoActivity
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.utils.sendToClip
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity

/**
 * 书架管理。
 *
 * 已迁到 Compose：列表、拖拽排序、滑动框选、搜索、分组菜单、批量操作栏与三个弹窗
 * 全在 [BookshelfManageScreen]，状态真源是 [BookshelfManageViewModel.uiState]。
 * 这里只剩四件必须 Activity 出面的事：
 *
 * 1. 从 intent 取 `groupId` 交给 ViewModel；
 * 2. 三个 `BaseComposeDialogFragment`（分组管理 / 选分组 / 选书源）的 `showDialogFragment`
 *    与它们的回调接口——回调仍要求宿主实现；
 * 3. 导出「在用书源」的 `HandleFileContract` ActivityResult；
 * 4. 点书名跳 [BookInfoActivity]。
 *
 * 顺带清掉的旧件：`ActivityArrangeBookBinding`、`BookAdapter`、`ItemArrangeBookBinding`、
 * 两份菜单、`DragSelectTouchHelper` / `ItemTouchCallback` 与 `FastScrollRecyclerView` 一族。
 * View 版 `ui/widget/SelectActionBar` 已在第 44 批随最后两个消费方（本地导入 /
 * 远程书籍）一起删除；`view_search.xml` 仍有其它 View 页 inflate，继续保留。
 */
class BookshelfManageActivity :
    BaseComposeActivity(),
    SourcePickerDialog.Callback,
    GroupSelectDialog.CallBack {

    private val viewModel by viewModels<BookshelfManageViewModel>()

    private val exportDir = registerForActivityResult(HandleFileContract()) {
        ExportResultHandler.handleExportResult(this, it, { text ->
            sendToClip(text)
        }, null)
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        viewModel.start(intent.getLongExtra("groupId", -1))
    }

    @Composable
    override fun ComposeContent() {
        val state by viewModel.uiState.collectAsStateWithLifecycle()

        BookshelfManageScreen(
            state = state,
            onBackClick = { finish() },
            onQueryChange = viewModel::onQueryChange,
            onGroupChange = viewModel::onGroupChange,
            onSelectionChange = viewModel::onSelectionChange,
            onSelectAll = viewModel::selectAll,
            onRevertSelection = viewModel::revertSelection,
            onCheckSelectedInterval = viewModel::checkSelectedInterval,
            onToggleOpenBookInfoByClickTitle = viewModel::toggleOpenBookInfoByClickTitle,
            onReorder = viewModel::onReorder,
            onGroupManageClick = {
                showDialogFragment<GroupManageDialog>()
            },
            onSelectGroup = { requestCode, groupId ->
                showDialogFragment(GroupSelectDialog(groupId, requestCode))
            },
            onChangeSourceClick = {
                showDialogFragment<SourcePickerDialog>()
            },
            onExportAllUseBookSourceClick = {
                viewModel.saveAllUseBookSourceToFile { file ->
                    exportDir.launch {
                        mode = HandleFileContract.EXPORT
                        fileData = HandleFileContract.FileData(
                            "bookSource.json",
                            file,
                            "application/json",
                        )
                    }
                }
            },
            onDeleteSelectionClick = {
                viewModel.showDialog(BookshelfManageDialog.DeleteSelection)
            },
            onDeleteBookClick = { row ->
                viewModel.showDialog(
                    BookshelfManageDialog.DeleteBook(row.bookUrl, row.isLocal),
                )
            },
            onUpCanUpdate = viewModel::upCanUpdateSelection,
            onClearCache = viewModel::clearCacheSelection,
            onRowGroupClick = viewModel::onRowGroupClick,
            onOpenBook = { row ->
                startActivity<BookInfoActivity> {
                    putExtra("name", row.name)
                    putExtra("author", row.author)
                }
            },
            onDismissDialog = viewModel::dismissDialog,
            onConfirmDeleteSelection = viewModel::deleteSelection,
            onConfirmDeleteBook = viewModel::deleteSingle,
            onCancelBatchChangeSource = viewModel::cancelBatchChangeSource,
        )
    }

    override fun sourceOnClick(source: BookSource) {
        viewModel.changeSourceSelection(source)
    }

    override fun upGroup(requestCode: Int, groupId: Long) {
        viewModel.applyGroup(requestCode, groupId)
    }
}
