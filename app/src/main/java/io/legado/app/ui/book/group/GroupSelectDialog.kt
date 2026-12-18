package io.legado.app.ui.book.group

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import io.legado.app.ui.theme.appRadius
import android.os.Bundle
import android.view.View
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.fragment.app.viewModels
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.BookGroup
import androidx.compose.material3.ripple
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.utils.showDialogFragment
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Checkbox
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton

private const val DialogWidthRatio = 0.9f
private const val DialogHeightRatio = 0.9f
private val DialogMaxWidth = 560.dp

/**
 * 书籍分组的多选弹窗（Compose）。
 *
 * 原来是 `BaseDialogFragment(dialog_book_group_picker.xml)` + Toolbar + RecyclerView +
 * `ItemTouchHelper` + `ThemeCheckBox`。UI 换成 [FragmentDialogSurface] 与可拖拽列表，
 * 逻辑层原样保留：[appDb] 的 `bookGroupDao.flowSelect()`、`GroupViewModel.upGroup` 排序、
 * 分组位掩码的加减、[GroupEditDialog] 的新增/编辑入口，以及 [CallBack.upGroup] 回调。
 *
 * 分组用 `groupId` 位掩码多选：选中即加、取消即减，与旧版 `cbGroup` 的写法一致；
 * 判定用 `(selectedGroupId and group.groupId) > 0`，不额外引入选中集合。
 *
 * 与「分组管理」弹窗共用一套拖拽口径：拖拽期间只改本地顺序副本，松手且顺序确实变了
 * 才整体回写 `order`，不在拖拽过程中逐帧落盘。
 */
class GroupSelectDialog() : BaseComposeDialogFragment() {

    constructor(groupId: Long, requestCode: Int = -1) : this() {
        arguments = Bundle().apply {
            putLong("groupId", groupId)
            putInt("requestCode", requestCode)
        }
    }

    private val viewModel: GroupViewModel by viewModels()
    private var groups by mutableStateOf(listOf<BookGroup>())
    private var selectedGroupId by mutableStateOf(0L)
    private var requestCode: Int = -1

    // 回调优先找宿主 Activity，Fragment 宿主（如新版发现主界面）回退到上级 Fragment
    private val callBack: CallBack? get() = (activity as? CallBack) ?: (parentFragment as? CallBack)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        arguments?.let {
            selectedGroupId = it.getLong("groupId")
            requestCode = it.getInt("requestCode", -1)
        }
    }

    override fun onStart() {
        super.onStart()
        // 全屏透明窗口 + 清掉根 ComposeView 的不透明底色，面板圆角外才不会露出底色方块
        setupFragmentDialogWindow()
    }

    @Composable
    override fun ComposeDialogContent() {
        LaunchedEffect(Unit) {
            appDb.bookGroupDao.flowSelect().catch {
                AppLog.put("书籍分组选择界面获取分组数据失败\n${it.localizedMessage}", it)
            }.flowOn(IO).conflate().collect {
                groups = it
            }
        }

        FragmentDialogSurface(
            onDismiss = { this@GroupSelectDialog.dismissAllowingStateLoss() },
            widthFraction = DialogWidthRatio,
            heightFraction = DialogHeightRatio,
            maxWidth = DialogMaxWidth,
            title = stringResource(R.string.group_select),
            titleActions = {
                IconButton(onClick = { this@GroupSelectDialog.openGroupEdit(null) }) {
                    Icon(imageVector = Icons.Outlined.Add, contentDescription = stringResource(R.string.add_group))
                }
            },
            buttons = {
                                TextButton(onClick = { this@GroupSelectDialog.dismissAllowingStateLoss() }) {
                    Text(text = stringResource(R.string.cancel))
                }
                Spacer(modifier = Modifier.width(AppSpacing.sm))
                Button(onClick = {
                        this@GroupSelectDialog.callBack?.upGroup(
                            this@GroupSelectDialog.requestCode,
                            this@GroupSelectDialog.selectedGroupId,
                        )
                        this@GroupSelectDialog.dismissAllowingStateLoss()
                    }) {
                    Text(text = stringResource(R.string.confirm))
                }
            },
        ) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (this@GroupSelectDialog.groups.isEmpty()) {
                    run {
                        val emptyModifier: Modifier = Modifier.fillMaxSize()
                        val emptyIcon: (@Composable () -> Unit)? = null
                        val emptyTitle: String? = stringResource(R.string.empty)
                        val emptyDescription: String? = null
                        val emptyTitleColor: Color? = null
                        val emptyActions: (@Composable () -> Unit)? = null
                        Column(
                            modifier = emptyModifier.padding(horizontal = AppSpacing.xxl, vertical = AppSpacing.xxl),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            if (emptyIcon != null) {
                                Box(modifier = Modifier.padding(bottom = AppSpacing.lg)) {
                                    emptyIcon()
                                }
                            }
                            if (emptyTitle != null) {
                                Text(
                                    text = emptyTitle,
                                    style = MaterialTheme.typography.titleMedium.copy(textAlign = TextAlign.Center),
                                    color = emptyTitleColor ?: MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            if (emptyTitle != null && emptyDescription != null) {
                                Spacer(modifier = Modifier.height(AppSpacing.sm))
                            }
                            if (emptyDescription != null) {
                                Text(
                                    text = emptyDescription,
                                    style = MaterialTheme.typography.bodyMedium.copy(textAlign = TextAlign.Center),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (emptyActions != null) {
                                Spacer(modifier = Modifier.height(AppSpacing.lg))
                                emptyActions()
                            }
                        }
                    }
                } else {
                    GroupSelectList(
                        groups = this@GroupSelectDialog.groups,
                        selectedGroupId = this@GroupSelectDialog.selectedGroupId,
                        onToggle = { group, checked ->
                            this@GroupSelectDialog.toggleGroup(group, checked)
                        },
                        onEdit = { group -> this@GroupSelectDialog.openGroupEdit(group) },
                        onReorder = { ordered -> this@GroupSelectDialog.upGroupOrder(ordered) },
                    )
                }
            }
        }
    }

    private fun openGroupEdit(group: BookGroup?) {
        showDialogFragment(GroupEditDialog(group))
    }

    /** 与旧版 `cbGroup` 一致：位掩码选中即加、取消即减 */
    private fun toggleGroup(group: BookGroup, checked: Boolean) {
        selectedGroupId = if (checked) {
            selectedGroupId + group.groupId
        } else {
            selectedGroupId - group.groupId
        }
    }

    /** 拖拽松手后整体重排 `order`；找不到某一行时整批不写，避免落不完整顺序 */
    private fun upGroupOrder(ordered: List<BookGroup>) {
        val byId = groups.associateBy { it.groupId }
        val updated = ordered.mapIndexed { index, group ->
            byId[group.groupId]?.copy(order = index + 1) ?: return
        }
        viewModel.upGroup(*updated.toTypedArray())
    }

    interface CallBack {
        fun upGroup(requestCode: Int, groupId: Long)
    }
}

/** 可长按拖拽的分组列表；拖拽只动本地副本，松手才由宿主写库 */
@Composable
private fun GroupSelectList(
    groups: List<BookGroup>,
    selectedGroupId: Long,
    onToggle: (BookGroup, Boolean) -> Unit,
    onEdit: (BookGroup) -> Unit,
    onReorder: (List<BookGroup>) -> Unit,
) {
    var localGroups by remember(groups) { mutableStateOf(groups) }
    val lazyListState = rememberLazyListState()
    val reorderableState = rememberReorderableLazyListState(lazyListState) { from, to ->
        localGroups = localGroups.toMutableList().apply {
            if (isEmpty()) return@apply
            val fromIndex = from.index.coerceIn(0, lastIndex)
            val toIndex = to.index.coerceIn(0, lastIndex)
            if (fromIndex in indices && toIndex in indices) {
                add(toIndex, removeAt(fromIndex))
            }
        }
    }
    LaunchedEffect(reorderableState.isAnyItemDragging) {
        if (!reorderableState.isAnyItemDragging &&
            localGroups.map { it.groupId } != groups.map { it.groupId }
        ) {
            onReorder(localGroups)
        }
    }

    LazyColumn(
        state = lazyListState,
        modifier = Modifier.fillMaxSize(),
    ) {
        items(localGroups, key = { it.groupId }) { group ->
            ReorderableItem(reorderableState, key = group.groupId) { isDragging ->
                GroupSelectRow(
                    group = group,
                    checked = (selectedGroupId and group.groupId) > 0,
                    onCheckedChange = { checked -> onToggle(group, checked) },
                    onEdit = { onEdit(group) },
                    dragModifier = Modifier
                        .zIndex(if (isDragging) 1f else 0f)
                        .longPressDraggableHandle(),
                )
            }
        }
    }
}

/** 一行分组：拖拽手柄 + 复选框 + 名称（点文字也能取反）+ 编辑 */
@Composable
private fun GroupSelectRow(
    group: BookGroup,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onEdit: () -> Unit,
    dragModifier: Modifier,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 0.dp, vertical = AppSpacing.xs)
        .clip(MaterialTheme.shapes.small)
        .background(MaterialTheme.colorScheme.surfaceContainerLow)
        .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = Icons.Outlined.DragIndicator, contentDescription = null, modifier = dragModifier.size(AppIcons.sm), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.width(AppSpacing.sm))
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Spacer(modifier = Modifier.width(AppSpacing.sm))
        Text(
            text = group.groupName,
            style = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = LocalAppFonts.current.body,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(appRadius()))
                .clickable(
                    interactionSource = null,
                    indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                    onClick = { onCheckedChange(!checked) },
                ),
        )
        IconButton(onClick = onEdit) {
            Icon(imageVector = Icons.Outlined.Edit, contentDescription = stringResource(R.string.edit))
        }
    }
}
