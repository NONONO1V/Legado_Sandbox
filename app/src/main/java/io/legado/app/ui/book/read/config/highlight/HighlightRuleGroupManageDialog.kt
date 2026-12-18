@file:OptIn(ExperimentalFoundationApi::class)
package io.legado.app.ui.book.read.config.highlight

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.fragment.app.viewModels
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.ui.shwidget.ConfirmDialog
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.TextInputDialog
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.utils.sendToClip
import io.legado.app.utils.toastOnUi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.MenuDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults

/**
 * 高亮规则分组管理弹窗（Compose）。
 *
 * 旧版是贴底的 `BaseDialogFragment(dialog_highlight_rule_group_manage.xml)` +
 * `RecyclerAdapter` + 手写 `ViewBindingHolder`，自己用 `bottomBackground` /
 * `ColorUtils.blendColors` 算 6 个色值并 `setTint`，还在 `observeLiveBus()` 里
 * 监听 `UP_CONFIG` 重算颜色；输入弹窗用代码生成 `EditText` + `alert`。本版统一到
 * [BaseComposeDialogFragment] + [FragmentDialogSurface] 的 `bottomAligned` 形态：
 *
 * - 颜色全部走 MaterialTheme.colorScheme，`initTheme()` / `observeLiveBus()` 整块删除
 *   （主题切换由 Compose 重组自动接住）；下拉收起手势同 [HighlightPresetRuleDialog]
 *   一并放弃，关闭走标题栏 X / 点遮罩 / 返回键；
 * - 输入用 [TextInputDialog]（校验失败不关窗）、删除用 [ConfirmDialog]、
 *   长按/三点菜单用下拉菜单，全部由 `uiState` 声明式控制；
 * - 数据仍由 [HighlightRuleGroupManageViewModel] 增删改查，Compose 侧只镜像
 *   `groups` 与规则总数；旧布局里硬编码的中文文案改成 EN / 简中资源。
 *
 * **回调契约变更**：旧版把 `onChanged` / `onSelectGroup` 作为构造参数 lambda 传入，
 * Fragment 被系统用无参构造重建后两个 lambda 必然丢失。本版改成 [Callback] 接口，
 * 按项目统一口径从 parentFragment 链 / Activity 解析，重建安全（宿主
 * `HighlightRuleConfigDialog` 用 `childFragmentManager` 启动本弹窗）。
 */
class HighlightRuleGroupManageDialog() : BaseComposeDialogFragment() {

    interface Callback {
        fun onGroupChanged(oldGroup: String?, newGroup: String?)
        fun onSelectGroup(group: String?)
    }

    private val callback: Callback?
        get() = (parentFragment as? Callback) ?: (activity as? Callback)

    private val viewModel by viewModels<HighlightRuleGroupManageViewModel>()

    override fun onStart() {
        super.onStart()
        // 全屏透明窗口；贴底面板自己吃 60% 屏高（与高亮弹窗族统一上限一致）
        setupFragmentDialogWindow()
    }

    @Composable
    override fun ComposeDialogContent() {
        val host = this@HighlightRuleGroupManageDialog
        val dismiss = { host.dismissAllowingStateLoss() }
        val context = LocalContext.current
        val vm = host.viewModel

        var groups by remember { mutableStateOf(emptyList<String>()) }
        var totalRules by remember { mutableStateOf(0) }
        var groupInput by remember { mutableStateOf<GroupInput?>(null) }
        var deleteTarget by remember { mutableStateOf<String?>(null) }
        var menuGroup by remember { mutableStateOf<String?>(null) }

        LaunchedEffect(Unit) {
            vm.loadData()
            groups = vm.groups.toList()
            totalRules = vm.rules.size
        }

        /** ViewModel 内部已重新 loadData()，这里只把结果搬回 Compose 状态。 */
        fun refresh() {
            groups = vm.groups.toList()
            totalRules = vm.rules.size
        }

        fun exportGroup(group: String) {
            val rules = vm.rulesInGroup(group)
            if (rules.isEmpty()) {
                context.toastOnUi(R.string.highlight_rule_group_none_to_export)
            } else {
                context.sendToClip(HighlightRuleRepository.encodeRules(rules))
                context.toastOnUi(
                    context.getString(R.string.highlight_rule_copied, rules.size),
                )
            }
        }

        FragmentDialogSurface(
            onDismiss = dismiss,
            bottomAligned = true,
            heightFraction = 0.6f,
            title = stringResource(R.string.group_manage),
            subtitle = stringResource(R.string.highlight_rule_group_manage_hint),
            titleActions = {
                IconButton(onClick = { groupInput = GroupInput(null) }) {
                    Icon(imageVector = Icons.Outlined.Add, contentDescription = stringResource(R.string.highlight_rule_group_add))
                }
                IconButton(onClick = dismiss) {
                    Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.back))
                }
            },
        ) {
            Card(
                modifier = Modifier.fillMaxWidth()
        .clickable(onClick = {
                    host.callback?.onSelectGroup(null)
                    dismiss()
                }),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Column(modifier = Modifier.padding(AppSpacing.lg)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = stringResource(R.string.highlight_rule_group_view_all),
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                color = MaterialTheme.colorScheme.onSurface,
                                                fontFamily = LocalAppFonts.current.body,
                                                fontWeight = FontWeight.Medium,
                                            ),
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            text = stringResource(R.string.highlight_rule_count, totalRules),
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontFamily = LocalAppFonts.current.body,
                                            ),
                                        )
                                    }

                }
            }
            Spacer(modifier = Modifier.height(AppSpacing.sm))
            if (groups.isEmpty()) {
                run {
                    val emptyModifier: Modifier = Modifier.weight(1f)
                    val emptyIcon: (@Composable () -> Unit)? = null
                    val emptyTitle: String? = stringResource(R.string.highlight_rule_group_empty)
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
                // 贴底面板有确定高度，列表必须吃 weight 才拿得到边界
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                ) {
                    items(groups, key = { it }) { group ->
                        GroupRow(
                            group = group,
                            count = vm.groupCount(group),
                            onClick = {
                                host.callback?.onSelectGroup(group)
                                dismiss()
                            },
                            onLongClick = { menuGroup = group },
                            onRename = { groupInput = GroupInput(group) },
                            onMore = { menuGroup = group },
                            menuExpanded = menuGroup == group,
                            onMenuDismiss = { menuGroup = null },
                            onMenuRename = { groupInput = GroupInput(group) },
                            onMenuExport = { exportGroup(group) },
                            onMenuDelete = { deleteTarget = group },
                        )
                    }
                }
            }
        }

        val pendingInput = groupInput
        if (pendingInput != null) {
            val source = pendingInput.source
            val isAdd = source == null
            TextInputDialog(
                title = stringResource(
                    if (isAdd) {
                        R.string.highlight_rule_group_add
                    } else {
                        R.string.highlight_rule_group_rename
                    }
                ),
                initialValue = source.orEmpty(),
                placeholder = stringResource(R.string.highlight_rule_group_name_hint),
                onConfirm = { raw ->
                    val name = raw.trim()
                    when {
                        name.isBlank() -> {
                            context.toastOnUi(R.string.highlight_rule_group_name_empty)
                        }
                        groups.contains(name) && name != source -> {
                            context.toastOnUi(R.string.highlight_rule_group_name_exists)
                        }
                        else -> {
                            if (isAdd) {
                                vm.addGroup(name)
                                refresh()
                                host.callback?.onGroupChanged(null, null)
                            } else {
                                vm.renameGroup(source.orEmpty(), name)
                                refresh()
                                host.callback?.onGroupChanged(source, name)
                            }
                            groupInput = null
                        }
                    }
                },
                onDismissRequest = { groupInput = null },
            )
        }

        val pendingDelete = deleteTarget
        if (pendingDelete != null) {
            ConfirmDialog(
                title = stringResource(R.string.highlight_rule_group_delete_title),
                text = stringResource(R.string.highlight_rule_group_delete_message),
                confirmText = stringResource(R.string.delete),
                destructive = true,
                onConfirm = {
                    if (pendingDelete == HighlightRuleGroupStore.DEFAULT_GROUP) {
                        context.toastOnUi(R.string.highlight_rule_group_default_locked)
                    } else {
                        vm.deleteGroup(pendingDelete)
                        refresh()
                        host.callback?.onGroupChanged(pendingDelete, null)
                    }
                    deleteTarget = null
                },
                onDismissRequest = { deleteTarget = null },
            )
        }
    }
}

/** 输入框状态：source 为 null 表示新增分组，非空表示重命名该分组。 */
private data class GroupInput(val source: String?)

@Composable
private fun GroupRow(
    group: String,
    count: Int,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onRename: () -> Unit,
    onMore: () -> Unit,
    menuExpanded: Boolean,
    onMenuDismiss: () -> Unit,
    onMenuRename: () -> Unit,
    onMenuExport: () -> Unit,
    onMenuDelete: () -> Unit,
) {

    val fonts = LocalAppFonts.current
    val isDefault = group == HighlightRuleGroupStore.DEFAULT_GROUP
    Card(
        modifier = Modifier.fillMaxWidth()
        .combinedClickable(
            enabled = true,
            onClick = { (onClick)?.invoke() },
            onLongClick = onLongClick,
        ),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(AppSpacing.lg)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = group,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontFamily = fonts.body,
                                    fontWeight = FontWeight.Medium,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = stringResource(R.string.highlight_rule_count, count),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontFamily = fonts.body,
                                ),
                            )
                        }
                        IconButton(onClick = onRename) {
                            Icon(imageVector = Icons.Outlined.Edit, contentDescription = stringResource(R.string.edit))
                        }
                        Box {
                            IconButton(onClick = onMore) {
                                Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more))
                            }
                            if (menuExpanded) {
                                DropdownMenu(expanded = true, onDismissRequest = onMenuDismiss) {
                                    DropdownMenuItem(onClick = onMenuRename, text = { Text(text = stringResource(R.string.edit)) })
                                    DropdownMenuItem(onClick = onMenuExport, text = { Text(text = stringResource(R.string.export)) })
                                    if (!isDefault) {
                                        DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, onClick = onMenuDelete, colors = MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.error, leadingIconColor = MaterialTheme.colorScheme.error, trailingIconColor = MaterialTheme.colorScheme.error))
                                    }
                                }
                            }
                        }
                    }

        }
    }
}
