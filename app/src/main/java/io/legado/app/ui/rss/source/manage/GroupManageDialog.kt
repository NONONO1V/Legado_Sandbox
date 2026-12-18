package io.legado.app.ui.rss.source.manage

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
 * RSS 源分组管理。
 *
 * UI 从零用 Compose 写（原来是 `BaseDialogFragment(R.layout.dialog_recycler_view)` +
 * `ItemGroupManageBinding` + RecyclerView，新增/改名是
 * `alert { customView = DialogEditTextBinding }`）。数据仍是
 * `appDb.rssSourceDao.flowGroups()`，增删改仍走 [RssSourceViewModel]。
 *
 * 旧版底部有一个只负责关窗的「确定」按钮，新版统一为面板底部的「关闭」；
 * 其余弹窗的按钮口径一致。分组顺序不可拖拽（旧版没有 `ItemTouchHelper`）。
 */
class GroupManageDialog : BaseComposeDialogFragment() {

    /** 内联输入行的目标；`oldName == null` 表示新增 */
    private data class Editing(val oldName: String?)

    private val viewModel: RssSourceViewModel by activityViewModels()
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
            appDb.rssSourceDao.flowGroups().conflate().collect {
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
            onAdd = { editing = Editing(null) },
            onEdit = { editing = Editing(it.key) },
            onDelete = { viewModel.delGroup(it.key) },
            editor = editorContent,
            onClose = { dismissAllowingStateLoss() },
        )
    }
}
