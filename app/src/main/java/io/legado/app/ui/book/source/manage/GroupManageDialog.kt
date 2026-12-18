package io.legado.app.ui.book.source.manage

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.fragment.app.activityViewModels
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.data.appDb
import io.legado.app.ui.shwidget.GroupManagePanel
import io.legado.app.ui.shwidget.GroupManageRow
import io.legado.app.ui.shwidget.GroupNameEditor
import io.legado.app.utils.setLayout
import kotlinx.coroutines.flow.conflate

/**
 * 书源分组管理。
 *
 * UI 从零用 Compose 写（原来是 `BaseDialogFragment(R.layout.dialog_recycler_view)` +
 * `ItemGroupManageBinding` + RecyclerView + `ItemTouchHelper`，新增/改名是
 * `alert { customView = DialogEditTextBinding }`）。数据仍是
 * `appDb.bookSourceDao.flowGroups()`，增删改与排序仍走 [BookSourceViewModel]。
 *
 * 与替换规则 / RSS 源两处分组管理的唯一差别是这里支持拖拽排序
 * （[BookSourceViewModel.upGroupOrder]），其余交互共用 [GroupManagePanel]。
 */
class GroupManageDialog : BaseComposeDialogFragment() {

    /** 内联输入行的目标；`oldName == null` 表示新增 */
    private data class Editing(val oldName: String?)

    private val viewModel: BookSourceViewModel by activityViewModels()
    private var groups by mutableStateOf(listOf<String>())
    private var editing by mutableStateOf<Editing?>(null)

    override fun onStart() {
        super.onStart()
        // 面板自己画圆角；不清窗口与根视图底色，圆角外会露出一圈方形底
        clearWindowBackdrop()
        setLayout(0.9f, 0.9f)
    }

    @Composable
    override fun ComposeDialogContent() {
        LaunchedEffect(Unit) {
            appDb.bookSourceDao.flowGroups().conflate().collect {
                groups = it
            }
        }

        val currentEditing = editing
        val editorContent: (@Composable () -> Unit)? = if (currentEditing != null) {
            {
                GroupNameEditor(
                    initialValue = currentEditing.oldName.orEmpty(),
                    onSubmit = { name ->
                        val oldName = currentEditing.oldName
                        if (oldName == null) {
                            viewModel.addGroup(name)
                        } else {
                            viewModel.upGroup(oldName, name)
                        }
                        editing = null
                    },
                    onCancel = { editing = null },
                )
            }
        } else {
            null
        }

        GroupManagePanel(
            title = stringResource(R.string.group_manage),
            rows = groups.map { GroupManageRow(key = it, label = it) },
            draggable = true,
            onAdd = { editing = Editing(null) },
            onEdit = { editing = Editing(it.key) },
            onDelete = { viewModel.delGroup(it.key) },
            onReorder = { viewModel.upGroupOrder(it.map { row -> row.key }) },
            editor = editorContent,
            onClose = { dismissAllowingStateLoss() },
        )
    }
}
