package io.legado.app.ui.association

import android.os.Bundle
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.fragment.app.viewModels
import io.legado.app.R
import io.legado.app.data.appDb
import io.legado.app.data.entities.ReplaceRule
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert

/**
 * 导入替换规则弹窗。
 *
 * 骨架与状态机在 [BaseImportSourceDialog]。差异：
 * - 名字带分组，显示成 `规则名(分组)`；
 * - 「更新」比较 pattern / replacement / isRegex / scope 四项（旧版逐项比，不比时间戳）；
 * - 顶栏只有「自定义分组」一项。旧版 `onMenuItemClick` 里还有 `menu_keep_original_name`
 *   分支，但 `menu/import_replace.xml` 从未 inflate 那一项，是死代码，本次不再保留。
 */
class ImportReplaceRuleDialog() : BaseImportSourceDialog<ReplaceRule>() {

    constructor(source: String, finishOnDismiss: Boolean = false) : this() {
        arguments = Bundle().apply {
            putString("source", source)
            putBoolean("finishOnDismiss", finishOnDismiss)
        }
    }

    private val viewModel by viewModels<ImportReplaceRuleViewModel>()

    private var menuExpanded by mutableStateOf(false)
    private var showGroupDialog by mutableStateOf(false)

    /** 导入时统一改用的分组名；null 表示不改分组 */
    private var groupName by mutableStateOf<String?>(null)
    private var appendGroup by mutableStateOf(false)

    override val titleRes: Int
        get() = R.string.import_replace_rule

    override val items: List<ReplaceRule>
        get() = viewModel.allRules

    override val selectStatus: MutableList<Boolean>
        get() = viewModel.selectStatus

    override fun observeImport() {
        viewModel.errorLiveData.observe(viewLifecycleOwner) { handleError(it) }
        viewModel.successLiveData.observe(viewLifecycleOwner) { handleSuccess(it) }
    }

    override fun startImport(source: String) {
        viewModel.import(source)
    }

    override fun importSelected(onFinally: () -> Unit) {
        viewModel.groupName = groupName
        viewModel.isAddGroup = appendGroup
        viewModel.importSelect(onFinally)
    }

    override fun rowOf(index: Int, item: ReplaceRule): ImportSourceRow {
        val local = viewModel.checkRules.getOrNull(index)
        return ImportSourceRow(
            name = if (item.group.isNullOrBlank()) {
                item.name
            } else {
                "${item.name}(${item.group})"
            },
            badge = when {
                local == null -> ImportSourceBadge.New
                item.pattern != local.pattern ||
                    item.replacement != local.replacement ||
                    item.isRegex != local.isRegex ||
                    item.scope != local.scope -> ImportSourceBadge.Update

                else -> ImportSourceBadge.Existing
            },
            checked = viewModel.selectStatus.getOrNull(index) == true,
        )
    }

    override fun parseItem(code: String): ReplaceRule? = GSON.fromJsonObject<ReplaceRule>(code).getOrNull()

    override fun onItemEdited(index: Int, item: ReplaceRule) {
        viewModel.allRules[index] = item
        refresh()
    }

    @Composable
    override fun ImportTitleActions() {
        val groupTitle = groupName?.takeIf { it.isNotBlank() }?.let { name ->
            val label = stringResource(R.string.diy_edit_source_group_title, name)
            if (appendGroup) "+$label" else label
        } ?: stringResource(R.string.diy_source_group)

        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more))
            }
            ImportSourceOverflowMenu(
                expanded = menuExpanded,
                onExpandedChange = { menuExpanded = it },
                actions = listOf(
                    ImportMenuAction(
                        text = groupTitle,
                        onClick = { showGroupDialog = true },
                    ),
                ),
            )
        }
    }

    @Composable
    override fun ImportOverlays() {
        if (showGroupDialog) {
            // 同书源：分组查询按弹窗一次生命周期缓存，避免每次重组查一遍数据库
            val groups = remember { appDb.replaceRuleDao.allGroups() }
            ImportGroupDialog(
                groups = groups,
                onConfirm = { name, append ->
                    groupName = name
                    appendGroup = append
                    showGroupDialog = false
                },
                onDismissRequest = { showGroupDialog = false },
            )
        }
    }
}
