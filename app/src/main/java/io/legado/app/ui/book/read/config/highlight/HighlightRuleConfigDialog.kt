@file:OptIn(ExperimentalFoundationApi::class)
package io.legado.app.ui.book.read.config.highlight

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import io.legado.app.ui.theme.appRadius
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.viewModels
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.constant.EventBus
import io.legado.app.help.book.isLocal
import io.legado.app.model.ReadBook
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.widget.components.M3ChoiceDialog
import io.legado.app.ui.widget.components.M3Sheet
import io.legado.app.ui.widget.components.setupSheetWindow
import io.legado.app.ui.shwidget.MultiChoiceDialog
import io.legado.app.ui.theme.AppSpacing
import androidx.compose.material3.ripple
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonArray
import io.legado.app.utils.getClipText
import io.legado.app.utils.observeEvent
import io.legado.app.utils.readText
import io.legado.app.utils.sendToClip
import io.legado.app.utils.toastOnUi
import splitties.init.appCtx
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.IconButton
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Share
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard

/**
 * 阅读高亮规则的配置弹窗。
 *
 * 外壳走 M3 原生 ModalBottomSheet（[M3Sheet]）：Fragment 窗口退成全屏透明壳，
 * 遮罩/圆角/下拉手势由 sheet 独占；内容层只放规则列表、分组筛选、菜单入口与导入导出
 * 调度，规则状态与保存由 [HighlightRuleConfigViewModel] 承担。
 * 列表顺序由每行的上移 / 下移入口改动并写回规则表；编辑、预设、分组管理与条目菜单
 * 这几个弹窗由 childFragmentManager 启动。
 */
class HighlightRuleConfigDialog :
    BaseComposeDialogFragment(),
    HighlightPresetRuleDialog.Callback,
    HighlightRuleGroupManageDialog.Callback,
    HighlightRuleEditDialog.Callback {

    private val viewModel: HighlightRuleConfigViewModel by viewModels()

    /** 待导出规则暂存，文件回调返回时使用 */
    private var pendingExportRules: List<HighlightRule>? = null

    /** 供列表渲染的筛选结果；写入即触发组合刷新 */
    private var displayedRules by mutableStateOf<List<HighlightRule>>(emptyList())

    /** 标题下方的分组与规则数量 */
    private var subtitle by mutableStateOf("")

    /** 空态面板与列表的切换开关 */
    private var showEmpty by mutableStateOf(true)

    /** 主题配置变更时递增，令骨架连同配色整体重组 */
    private var refreshVersion by mutableIntStateOf(0)

    /** 顶栏溢出菜单展开态 */
    private var menuExpanded by mutableStateOf(false)

    /** 当前挂起的二级对话框；null 表示没有 */
    private var pendingDialog by mutableStateOf<PendingDialog?>(null)

    /** 文件导入回调：读取用户所选文件并解析为规则列表 */
    private val importDoc = registerForActivityResult(HandleFileContract()) { result ->
        result.uri?.let { uri ->
            runCatching {
                val text = uri.readText(requireContext())
                val imported = GSON.fromJsonArray<HighlightRule>(text).getOrNull()
                if (imported.isNullOrEmpty()) {
                    context?.toastOnUi(R.string.highlight_rule_import_invalid)
                } else {
                    viewModel.importRules(imported)
                    applyGroupFilter()
                    context?.toastOnUi(R.string.highlight_rule_import_success)
                }
            }.onFailure {
                context?.toastOnUi(getString(R.string.highlight_rule_read_file_error, it.localizedMessage))
            }
        }
    }

    /** 文件导出回调：把规则 JSON 写入用户指定的文件，或回落到剪贴板 */
    private val exportResult = registerForActivityResult(HandleFileContract()) { result ->
        val rules = pendingExportRules ?: return@registerForActivityResult
        pendingExportRules = null
        result.uri?.let {
            context?.toastOnUi(getString(R.string.highlight_rule_exported, rules.size))
        }
        result.clipboardJson?.let {
            requireContext().sendToClip(it)
            context?.toastOnUi(getString(R.string.highlight_rule_copied, rules.size))
        }
    }

    override fun onStart() {
        super.onStart()
        // M3 原生抽屉：窗口退成全屏透明壳，遮罩/圆角/下拉手势由 ModalBottomSheet 独占
        setupSheetWindow()
    }

    /** 全局配置变更时重取配色并重组列表 */
    override fun observeLiveBus() {
        observeEvent<ArrayList<Int>>(EventBus.UP_CONFIG) {
            if (it.contains(1) || it.contains(2)) {
                refreshVersion++
            }
        }
    }

    @Composable
    override fun ComposeDialogContent() {
        LaunchedEffect(Unit) { loadRules() }

        key(refreshVersion) {
            M3Sheet(
                show = true,
                onDismissRequest = { dismissAllowingStateLoss() },
                title = stringResource(R.string.highlight_rule_dialog_title),
                maxHeightFraction = 0.8f,
                endAction = {
                    Box {
                        IconButton(onClick = { showMenu() }) {
                            Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.action_menu))
                        }
                        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                            DropdownMenuItem(text = { Text(text = stringResource(R.string.select_rule)) }, onClick = {
                                showRuleSelector()
                            })
                            DropdownMenuItem(text = { Text(text = stringResource(R.string.add)) }, onClick = {
                                editRule(null)
                            })
                            DropdownMenuItem(text = { Text(text = stringResource(R.string.preset_rules)) }, onClick = {
                                showPresetRules()
                            })
                            DropdownMenuItem(text = { Text(text = stringResource(R.string.group_manage)) }, onClick = {
                                showGroupManager()
                            })
                            DropdownMenuItem(text = { Text(text = stringResource(R.string.share_rules)) }, onClick = {
                                shareRules(getFilteredRules())
                            })
                            DropdownMenuItem(text = { Text(text = stringResource(R.string.import_rules)) }, onClick = {
                                showImportChooser()
                            })
                            DropdownMenuItem(text = { Text(text = stringResource(R.string.export_rules)) }, onClick = {
                                showExportChooser(getFilteredRules())
                            })
                            DropdownMenuItem(text = { Text(text = stringResource(R.string.restore_default)) }, onClick = {
                                resetRules()
                            })
                        }
                    }
                },
            ) {

                val fonts = LocalAppFonts.current

                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = fonts.body,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs),
                )

                if (showEmpty) {
                    run {
                        val emptyModifier: Modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                        val emptyIcon: (@Composable () -> Unit)? = null
                        val emptyTitle: String? = stringResource(R.string.highlight_rule_empty)
                        val emptyDescription: String? = stringResource(R.string.highlight_rule_empty_desc)
                        val emptyTitleColor: Color? = null
                        val emptyActions: (@Composable () -> Unit)? = {
                            Button(onClick = { showPresetRules() }) { Text(text = stringResource(R.string.highlight_rule_preset)) }
                        }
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
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(
                            horizontal = AppSpacing.lg,
                            vertical = AppSpacing.sm,
                        ),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    ) {
                        itemsIndexed(displayedRules, key = { _, rule -> rule.id }) { index, rule ->
                            HighlightRuleCard(
                                rule = rule,
                                index = index,
                                lastIndex = displayedRules.lastIndex,
                                onEdit = { editRule(rule) },
                                onMore = { showItemMenu(rule) },
                                onEnabledChange = { enabled ->
                                    if (rule.enabled != enabled) {
                                        viewModel.setRuleEnabled(rule, enabled)
                                        applyGroupFilter()
                                    }
                                },
                                onMoveUp = { moveRule(index, -1) },
                                onMoveDown = { moveRule(index, 1) },
                            )
                        }
                    }
                }

                PendingDialogLayer()
            }
        }
    }

    /** 二级对话框统一在这里按状态渲染，继承骨架提供的阅读页配色 */
    @Composable
    private fun PendingDialogLayer() {
        when (val dialog = pendingDialog) {
            PendingDialog.ResetConfirm -> AlertDialog(
                onDismissRequest = { pendingDialog = null },
                title = { Text(text = stringResource(R.string.restore_default)) },
                text = { Text(text = stringResource(R.string.highlight_rule_reset_desc)) },
                confirmButton = {
                    TextButton(onClick = {
                        viewModel.resetRules()
                        applyGroupFilter()
                        pendingDialog = null
                    }) {
                        Text(text = stringResource(R.string.confirm))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingDialog = null }) {
                        Text(text = stringResource(R.string.cancel))
                    }
                },
            )

            is PendingDialog.DeleteConfirm -> AlertDialog(
                onDismissRequest = { pendingDialog = null },
                title = { Text(text = stringResource(R.string.delete)) },
                text = { Text(text = stringResource(R.string.highlight_rule_delete_confirm, dialog.rule.name)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            viewModel.deleteRule(dialog.rule)
                            applyGroupFilter()
                            pendingDialog = null
                        },
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                    ) {
                        Text(text = stringResource(R.string.delete))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingDialog = null }) {
                        Text(text = stringResource(R.string.cancel))
                    }
                },
            )

            PendingDialog.ImportChooser -> M3ChoiceDialog(
                title = stringResource(R.string.import_rules),
                options = listOf(
                    stringResource(R.string.import_from_clipboard),
                    stringResource(R.string.import_from_file),
                ),
                selectedIndex = -1,
                onSelect = { index ->
                    pendingDialog = null
                    when (index) {
                        0 -> importRulesFromClipboard()
                        1 -> importDoc.launch {
                            mode = HandleFileContract.FILE
                            title = getString(R.string.import_rules)
                            allowExtensions = arrayOf("json", "txt")
                        }
                    }
                },
                onDismissRequest = { pendingDialog = null },
            )

            is PendingDialog.ExportChooser -> M3ChoiceDialog(
                title = stringResource(R.string.export_rules),
                options = listOf(
                    stringResource(R.string.export_to_clipboard),
                    stringResource(R.string.export_to_file),
                ),
                selectedIndex = -1,
                onSelect = { index ->
                    pendingDialog = null
                    when (index) {
                        0 -> exportRulesToClipboard(dialog.rules)
                        1 -> exportRulesToFile(dialog.rules)
                    }
                },
                onDismissRequest = { pendingDialog = null },
            )

            is PendingDialog.RuleSelector -> MultiChoiceDialog(
                title = stringResource(R.string.select_rule),
                options = dialog.names,
                checkedIndices = emptySet(),
                onConfirm = { indices ->
                    pendingDialog = PendingDialog.RuleSelectorAction(indices)
                },
                onDismissRequest = { pendingDialog = null },
            )

            is PendingDialog.RuleSelectorAction -> M3ChoiceDialog(
                title = stringResource(R.string.select_rule),
                options = listOf(
                    stringResource(R.string.highlight_rule_share_selected),
                    stringResource(R.string.highlight_rule_delete_selected),
                ),
                selectedIndex = -1,
                onSelect = { index ->
                    pendingDialog = null
                    val picked = viewModel.rules.filterIndexed { i, _ -> i in dialog.indices }
                    if (picked.isEmpty()) {
                        context?.toastOnUi(getString(R.string.highlight_rule_pick_first))
                    } else {
                        when (index) {
                            0 -> shareRules(picked)
                            1 -> {
                                viewModel.deleteRules(picked.map { it.id }.toSet())
                                applyGroupFilter()
                            }
                        }
                    }
                },
                onDismissRequest = { pendingDialog = null },
            )

            is PendingDialog.ItemMenu -> {
                val rule = dialog.rule
                AlertDialog(
    onDismissRequest = { pendingDialog = null },
    title = {
        Text(text = rule.name.ifBlank { stringResource(R.string.highlight_rule_unnamed) }, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {

                            Column(modifier = Modifier.fillMaxWidth()) {
                                ItemMenuRow(
                                    icon = Icons.Outlined.Edit,
                                    label = stringResource(R.string.edit),
                                ) {
                                    pendingDialog = null
                                    editRule(rule)
                                }
                                ItemMenuRow(
                                    icon = Icons.Outlined.ContentCopy,
                                    label = stringResource(R.string.export),
                                ) {
                                    pendingDialog = null
                                    showExportChooser(listOf(rule))
                                }
                                ItemMenuRow(
                                    icon = Icons.Outlined.Share,
                                    label = stringResource(R.string.share),
                                ) {
                                    pendingDialog = null
                                    shareRules(listOf(rule))
                                }
                                ItemMenuRow(
                                    icon = Icons.Outlined.Delete,
                                    label = stringResource(R.string.delete),
                                    destructive = true,
                                ) {
                                    pendingDialog = null
                                    deleteRule(rule)
                                }
                            }
    },
    confirmButton = {
        TextButton(
                                    onClick = { pendingDialog = null },
                                ) {
                                    Text(text = stringResource(R.string.cancel))
                                }
    },
)
            }

            null -> Unit
        }
    }

    /** 展开顶栏溢出菜单 */
    private fun showMenu() {
        menuExpanded = true
    }

    /** 弹出单条规则的「更多」操作菜单；并入二级弹窗状态，随组合一起释放 */
    private fun showItemMenu(rule: HighlightRule) {
        pendingDialog = PendingDialog.ItemMenu(rule)
    }

    /** 上移 / 下移一项后写回顺序；越界调用直接忽略 */
    private fun moveRule(index: Int, offset: Int) {
        val target = index + offset
        if (index !in displayedRules.indices || target !in displayedRules.indices) return
        val next = displayedRules.toMutableList()
        val moved = next.removeAt(index)
        next.add(target, moved)
        displayedRules = next
        persistRuleOrder()
    }

    /** 把当前列表顺序写回规则表并刷新副标题 */
    private fun persistRuleOrder() {
        val ordered = displayedRules
        if (ordered.isEmpty()) return
        if (!viewModel.reorderRules(ordered)) return
        updateSubtitle()
    }

    /** 从 ViewModel 加载全部规则并应用当前分组筛选 */
    private fun loadRules() {
        viewModel.loadRules()
        applyGroupFilter()
    }

    /** 按当前分组筛选规则后刷新列表、空状态和副标题 */
    private fun applyGroupFilter() {
        displayedRules = getFilteredRules()
        updateEmptyState()
        updateSubtitle()
    }

    /** 获取经过当前分组筛选后的规则列表 */
    private fun getFilteredRules(): List<HighlightRule> = viewModel.filteredRules()

    /** 更新页面副标题，显示当前分组名和筛选后的规则数量 */
    private fun updateSubtitle() {
        val groupText = viewModel.currentGroup ?: getString(R.string.highlight_rule_all_groups)
        subtitle = getString(R.string.highlight_rule_subtitle, groupText, getFilteredRules().size)
    }

    /** 切换到指定分组并刷新列表，供外部调用 */
    fun switchToGroup(group: String?) {
        viewModel.switchToGroup(group)
        applyGroupFilter()
    }

    /** 按列表是否为空切换空态面板 */
    private fun updateEmptyState() {
        showEmpty = displayedRules.isEmpty()
    }

    /** 挂起恢复默认的确认对话框 */
    private fun resetRules() {
        pendingDialog = PendingDialog.ResetConfirm
    }

    /** 打开规则编辑弹窗；新增规则时预填当前书籍书名和书源 URL 作为作用范围 */
    private fun editRule(rule: HighlightRule?) {
        val defaultGroup = rule?.group ?: viewModel.currentGroup
        val defaultScope = if (rule == null) {
            ReadBook.book?.let { book ->
                val parts = mutableListOf<String>()
                parts.add(book.name)
                if (book.origin.isNotBlank() && !book.isLocal) {
                    parts.add(book.origin)
                }
                parts.joinToString(";")
            }
        } else {
            null
        }
        HighlightRuleEditDialog(rule, defaultGroup, defaultScope)
            .show(childFragmentManager, "highlightRuleEdit")
    }

    /** 编辑弹窗保存回传：落库后立即按当前分组刷新列表 */
    override fun onHighlightRuleSaved(rule: HighlightRule) {
        viewModel.upsertRule(rule)
        applyGroupFilter()
    }

    /** 挂起删除指定规则的确认对话框 */
    private fun deleteRule(rule: HighlightRule) {
        pendingDialog = PendingDialog.DeleteConfirm(rule)
    }

    /** 打开预设规则弹窗，选择后经 [HighlightPresetRuleDialog.Callback] 回传 */
    private fun showPresetRules() {
        HighlightPresetRuleDialog(viewModel.currentGroup)
            .show(childFragmentManager, "highlightPresetRule")
    }

    override fun onAddPresetRule(rule: HighlightRule) {
        viewModel.addRule(rule)
        applyGroupFilter()
    }

    /** 打开分组管理弹窗，回传走 [HighlightRuleGroupManageDialog.Callback] */
    private fun showGroupManager() {
        HighlightRuleGroupManageDialog()
            .show(childFragmentManager, "highlightRuleGroupManage")
    }

    override fun onGroupChanged(oldGroup: String?, newGroup: String?) {
        if (oldGroup != null && viewModel.currentGroup == oldGroup) {
            viewModel.switchToGroup(newGroup)
        }
        loadRules()
    }

    override fun onSelectGroup(group: String?) {
        viewModel.switchToGroup(group)
        applyGroupFilter()
    }

    /** 挂起多选对话框，可批量选择规则进行分享或删除 */
    private fun showRuleSelector() {
        if (viewModel.rules.isEmpty()) {
            context?.toastOnUi(getString(R.string.highlight_rule_none_selectable))
            return
        }
        val names = viewModel.rules.map {
            "${it.name.ifBlank { getString(R.string.highlight_rule_untitled) }} / ${it.group}"
        }
        pendingDialog = PendingDialog.RuleSelector(names)
    }

    /** 挂起导入方式选择对话框 */
    private fun showImportChooser() {
        pendingDialog = PendingDialog.ImportChooser
    }

    /** 挂起导出方式选择对话框；无规则可导出时直接提示 */
    private fun showExportChooser(targetRules: List<HighlightRule>) {
        if (targetRules.isEmpty()) {
            context?.toastOnUi(getString(R.string.highlight_rule_none_to_export))
            return
        }
        pendingDialog = PendingDialog.ExportChooser(targetRules)
    }

    /** 读取剪贴板文本并解析为高亮规则列表后导入 */
    private fun importRulesFromClipboard() {
        val clip = requireContext().getClipText()
        if (clip.isNullOrBlank()) {
            context?.toastOnUi(R.string.highlight_rule_clipboard_empty)
            return
        }
        val imported = GSON.fromJsonArray<HighlightRule>(clip).getOrNull()
        if (imported.isNullOrEmpty()) {
            context?.toastOnUi(R.string.highlight_rule_import_invalid)
            return
        }
        viewModel.importRules(imported)
        applyGroupFilter()
        context?.toastOnUi(R.string.highlight_rule_import_success)
    }

    /** 将规则列表序列化为 JSON 并复制到系统剪贴板 */
    private fun exportRulesToClipboard(targetRules: List<HighlightRule>) {
        requireContext().sendToClip(GSON.toJson(targetRules))
        context?.toastOnUi(getString(R.string.highlight_rule_copied, targetRules.size))
    }

    /** 启动系统文件选择器将规则 JSON 写入用户指定的文件 */
    private fun exportRulesToFile(targetRules: List<HighlightRule>) {
        pendingExportRules = targetRules
        exportResult.launch {
            mode = HandleFileContract.EXPORT
            fileData = HandleFileContract.FileData(
                "highlightRule.json",
                GSON.toJson(targetRules).toByteArray(),
                "application/json",
            )
        }
    }

    /** 通过系统分享面板将规则 JSON 以纯文本方式分享给其他应用 */
    private fun shareRules(targetRules: List<HighlightRule>) {
        if (targetRules.isEmpty()) {
            context?.toastOnUi(getString(R.string.highlight_rule_none_to_share))
            return
        }
        val json = GSON.toJson(targetRules)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, json)
        }
        startActivity(Intent.createChooser(intent, getString(R.string.highlight_rule_share_title)))
    }

    @Suppress("unused")
    private companion object {
        /** 卡片浮起态的缩放比例、透明度与阴影高度（dp） */
        const val DRAG_SCALE = 1.03f
        const val DRAG_ALPHA = 0.92f
        const val DRAG_ELEVATION = 10f
    }
}

/** 当前挂起的二级对话框形态 */
private sealed interface PendingDialog {
    object ResetConfirm : PendingDialog
    data class DeleteConfirm(val rule: HighlightRule) : PendingDialog
    object ImportChooser : PendingDialog
    data class ExportChooser(val rules: List<HighlightRule>) : PendingDialog
    data class RuleSelector(val names: List<String>) : PendingDialog
    data class RuleSelectorAction(val indices: Set<Int>) : PendingDialog

    /** 单条规则的「更多」菜单 */
    data class ItemMenu(val rule: HighlightRule) : PendingDialog
}

/** 「更多」菜单的一行：图标 + 文案，删除项用错误色 */
@Composable
private fun ItemMenuRow(
    icon: ImageVector,
    label: String,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {

    val contentColor = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(AppSpacing.listItemMinHeight)
            .clip(RoundedCornerShape(appRadius()))
            .clickable(
                interactionSource = null,
                indication = ripple(color = contentColor),
                onClick = onClick,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = contentColor)
        Spacer(modifier = Modifier.width(AppSpacing.md))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                color = contentColor,
                fontFamily = LocalAppFonts.current.body,
            ),
        )
    }
}

/** 单条规则卡片：摘要、预览、启用开关与排序 / 编辑入口 */
@Composable
private fun HighlightRuleCard(
    rule: HighlightRule,
    index: Int,
    lastIndex: Int,
    onEdit: () -> Unit,
    onMore: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
) {

    val fonts = LocalAppFonts.current
    val unnamedLabel = stringResource(R.string.highlight_rule_unnamed)

    ElevatedCard(
        modifier = Modifier.fillMaxWidth()
        .combinedClickable(
            enabled = true,
            onClick = { (onEdit)?.invoke() },
            onLongClick = onMore,
        ),
        // Sheet 背景是 surfaceContainerLow，卡片提高一档到 surfaceContainer 才能拉开层级
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(modifier = Modifier.padding(AppSpacing.lg)) {

                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = rule.name.ifBlank { unnamedLabel },
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontFamily = fonts.heading,
                                    fontWeight = FontWeight.Medium,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Switch(checked = rule.enabled, onCheckedChange = onEnabledChange)
                        }
                        Text(
                            text = rule.styleSummary(),
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontFamily = fonts.body,
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = AppSpacing.xxs),
                        )
                        Text(
                            text = buildRulePattern(rule),
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontFamily = fonts.body,
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = AppSpacing.xxs),
                        )
                        HighlightRulePreviewBlock(
                            rule = rule,
                            modifier = Modifier.padding(top = AppSpacing.sm),
                            minHeight = 0.dp,
                            textSize = MaterialTheme.typography.bodyMedium.fontSize,
                            contentPadding = AppSpacing.sm,
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            showBorder = false,
                            maxLines = 3,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = AppSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Spacer(modifier = Modifier.weight(1f))
                            IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
                                Icon(imageVector = Icons.Outlined.Edit, contentDescription = stringResource(R.string.edit))
                            }
                            IconButton(onClick = onMore, modifier = Modifier.size(32.dp)) {
                                Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more))
                            }
                            IconButton(onClick = onMoveUp, enabled = index > 0, modifier = Modifier.size(32.dp)) {
                                Icon(imageVector = Icons.Outlined.ExpandLess, contentDescription = stringResource(R.string.highlight_rule_move_up))
                            }
                            IconButton(onClick = onMoveDown, enabled = index < lastIndex, modifier = Modifier.size(32.dp)) {
                                Icon(imageVector = Icons.Outlined.ExpandMore, contentDescription = stringResource(R.string.highlight_rule_move_down))
                            }
                        }
                    }

        }
    }
}

/** 卡片上的规则范围与匹配式摘要 */
private fun buildRulePattern(rule: HighlightRule): String = buildString {
    append(rule.group)
    append(" / ")
    append(rule.targetScopeLabel())
    append(" / ")
    append(rule.displayPattern())
    if (!rule.scope.isNullOrBlank()) {
        append(" / ")
        append(appCtx.getString(R.string.highlight_rule_summary_only, rule.scope!!.replace(";", "; ").trim()))
    }
    if (!rule.excludeScope.isNullOrBlank()) {
        append(" / ")
        append(
            appCtx.getString(
                R.string.highlight_rule_summary_exclude,
                rule.excludeScope!!.replace(";", "; ").trim(),
            ),
        )
    }
    if (!rule.layoutScope.isNullOrBlank()) {
        append(" / ")
        append(
            appCtx.getString(
                R.string.highlight_rule_summary_layout,
                rule.layoutScope!!.replace(";", "; ").trim(),
            ),
        )
    }
    if (rule.themeScope != HighlightRule.THEME_ALL) {
        append(" / ")
        append(rule.themeScopeLabel())
    }
}
