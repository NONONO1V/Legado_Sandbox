package io.legado.app.ui.book.group

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.fragment.app.viewModels
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.BookGroup
import io.legado.app.ui.shwidget.GroupManagePanel
import io.legado.app.ui.shwidget.GroupManageRow
import io.legado.app.utils.setLayout
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn

/**
 * 书籍分组管理。
 *
 * UI 从零用 Compose 写（原来是 `BaseDialogFragment(R.layout.dialog_recycler_view)` +
 * `ItemBookGroupManageBinding` + RecyclerView + `ItemTouchHelper`），逻辑层完全复用：
 * 数据仍是 `appDb.bookGroupDao.flowAll()`、显隐与排序仍走 [GroupViewModel]。
 *
 * 与另外三个「分组管理」弹窗共用 [GroupManagePanel]。这里有两个差别：
 * 1. 分组是 [BookGroup] 实体，显示名走 `getManageName`（内置分组带「(全部)」之类后缀）；
 * 2. 内置分组不能删，且「添加 / 编辑」要打开完整的 [GroupEditDialog]（分组名之外还有
 *    封面、书籍排序、刷新开关；已同样改为 Compose），所以这里不给删除按钮，
 *    也不启用面板的内联改名槽。
 */
class GroupManageDialog : BaseComposeDialogFragment() {

    private val viewModel: GroupViewModel by viewModels()
    private var groups by mutableStateOf(listOf<BookGroup>())

    override fun onStart() {
        super.onStart()
        // 面板自己画圆角；不清窗口与根视图底色，圆角外会露出一圈方形底
        clearWindowBackdrop()
        setLayout(0.9f, 0.9f)
    }

    @Composable
    override fun ComposeDialogContent() {
        val context = LocalContext.current
        LaunchedEffect(Unit) {
            appDb.bookGroupDao.flowAll().catch {
                AppLog.put("书籍分组管理界面获取分组数据失败\n${it.localizedMessage}", it)
            }.flowOn(IO).conflate().collect {
                groups = it
            }
        }

        val rows = groups.map { group ->
            GroupManageRow(
                key = group.groupId.toString(),
                label = group.getManageName(context),
                visible = group.show,
            )
        }
        GroupManagePanel(
            title = stringResource(R.string.group_manage),
            rows = rows,
            draggable = true,
            onAdd = ::addGroup,
            onEdit = { row ->
                groups.find { it.groupId.toString() == row.key }?.let {
                    showDialogFragment(GroupEditDialog(it))
                }
            },
            onVisibleChange = { row, checked ->
                groups.find { it.groupId.toString() == row.key }?.let {
                    // copy 再 update：直接改 flow 里的对象，Room 重发时 equals 相等 → 不重组
                    viewModel.upGroup(it.copy(show = checked))
                }
            },
            onReorder = ::upGroupOrder,
            onClose = { dismissAllowingStateLoss() },
        )
    }

    private fun addGroup() {
        if (appDb.bookGroupDao.canAddGroup) {
            showDialogFragment(GroupEditDialog())
        } else {
            toastOnUi("分组已达上限(64个)")
        }
    }

    /** 拖拽松手后整体重排 `order`，与旧版 `onClearView` 的写法一致，只是改成 copy 不脏原对象 */
    private fun upGroupOrder(ordered: List<GroupManageRow>) {
        val byKey = groups.associateBy { it.groupId.toString() }
        // 拖拽期间数据若已变（找不到某一行），整批不写，避免把不完整的顺序落库
        val updated = ordered.mapIndexed { index, row ->
            byKey[row.key]?.copy(order = index + 1) ?: return
        }
        viewModel.upGroup(*updated.toTypedArray())
    }
}
