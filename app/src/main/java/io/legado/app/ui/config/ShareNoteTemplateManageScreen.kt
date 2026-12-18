package io.legado.app.ui.config

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.legado.app.R
import io.legado.app.help.config.ShareNoteTemplateManager
import io.legado.app.ui.config.widget.ConfigManageScaffold
import io.legado.app.ui.widget.components.M3ChoiceDialog
import io.legado.app.ui.shwidget.ConfirmDialog
import io.legado.app.ui.theme.AppSpacing
import java.io.File
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.unit.dp

/**
 * 摘录分享模板管理界面的导航/回调参数。
 */
data class ShareNoteTemplateManageArgs(
    val onApply: (ShareNoteTemplateManager.Entry) -> Unit,
    val onStyleChange: (ShareNoteTemplateManager.ShareStyle) -> Unit,
    val onEdit: (ShareNoteTemplateManager.Entry) -> Unit,
    val onMoreActions: (ShareNoteTemplateManager.Entry) -> List<ShareNoteMenuAction>,
    val onAddClick: () -> Unit,
    /** 当前需要 Compose 渲染的弹窗；为 null 表示不显示 */
    val dialog: ShareNoteTemplateDialog? = null,
    /** 删除确认框对应的目标模板；宿主持有，确认时才知道删哪个 */
    val pendingDelete: ShareNoteTemplateManager.Entry? = null,
    /** 在「添加模板」菜单里选了第几项（0=复制内置 / 1=导入 HTML / 2=导入 ZIP） */
    val onAddActionSelected: (Int) -> Unit = {},
    /** 删除确认框点了确定 */
    val onDeleteConfirmed: () -> Unit = {},
    /** 关闭弹窗 */
    val onDismissDialog: () -> Unit = {},
)

/**
 * 本页需要 Compose 渲染的弹窗。
 *
 * 历史：这两处原来是 View 体系的 `selector()` / `alert()`，弹窗自管显隐、
 * 宿主只在回调里分派。现改为声明式，弹窗由 Screen 按 [ShareNoteTemplateManageArgs.dialog] 渲染。
 */
sealed interface ShareNoteTemplateDialog {

    /** 「添加模板」方式选择（复制内置 / 导入 HTML / 导入 ZIP） */
    data object AddActions : ShareNoteTemplateDialog

    /** 删除确认，[entryName] 为模板名 */
    data class ConfirmDelete(val entryName: String) : ShareNoteTemplateDialog
}

/**
 * 摘录分享模板管理界面。
 *
 * 顶部为分享样式快捷卡片（配色/字体），下方为模板列表：
 * 每个模板展示头部预览图、名称、画布/尺寸/来源/更新时间，
 * 支持应用、编辑（仅本地）、更多操作（预览、复制、导出、删除）。
 */
@Composable
fun ShareNoteTemplateManageScreen(
    modifier: Modifier = Modifier,
    entries: List<ShareNoteTemplateManager.Entry>,
    activeDirName: String,
    shareStyle: ShareNoteTemplateManager.ShareStyle,
    previewFiles: Map<String, File>,
    onBackClick: () -> Unit,
    args: ShareNoteTemplateManageArgs,
) {
    ConfigManageScaffold(
        title = stringResource(R.string.share_note_template_manage),
        isMultiSelectMode = false,
        onBackClick = onBackClick,
        onExitMultiSelect = onBackClick,
        bottomBar = {
            ShareNoteTemplateAddButton(
                onClick = args.onAddClick,
            )
        },
    ) { paddingValues ->
        LazyColumn(
            modifier = modifier
                .fillMaxSize()
                .padding(paddingValues),
            // 左右统一 12dp，与「气泡管理」「主题设置」等列表页一致
            contentPadding = PaddingValues(
                start = AppSpacing.md,
                end = AppSpacing.md,
                top = AppSpacing.md,
                bottom = AppSpacing.lg,
            ),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            item {
                ShareNoteStyleQuickCard(
                    shareStyle = shareStyle,
                    onStyleChange = args.onStyleChange,
                )
            }
            items(entries, key = { it.dirName }) { entry ->
                val active = activeDirName == entry.dirName
                ShareNoteTemplateItemCard(
                    entry = entry,
                    isActive = active,
                    previewFile = previewFiles[entry.dirName],
                    onApply = { args.onApply(entry) },
                    onEdit = { args.onEdit(entry) },
                    moreActions = args.onMoreActions(entry),
                )
            }
        }
    }

    when (val dialog = args.dialog) {
        // 三项都是「做什么」，没有「当前选中」可言，传 selectedIndex = -1 不画 radio
        is ShareNoteTemplateDialog.AddActions -> M3ChoiceDialog(
            title = stringResource(R.string.share_note_add_template),
            options = listOf(
                stringResource(R.string.share_note_add_copy_builtin),
                stringResource(R.string.share_note_import_html),
                stringResource(R.string.share_note_import_zip),
            ),
            selectedIndex = -1,
            onSelect = { index ->
                args.onDismissDialog()
                args.onAddActionSelected(index)
            },
            onDismissRequest = args.onDismissDialog,
        )

        is ShareNoteTemplateDialog.ConfirmDelete -> ConfirmDialog(
            title = stringResource(R.string.delete),
            text = dialog.entryName,
            confirmText = stringResource(R.string.confirm),
            onConfirm = { args.onDeleteConfirmed() },
            onDismissRequest = args.onDismissDialog,
            destructive = true,
        )

        null -> Unit
    }
}

/**
 * 添加模板按钮。
 *
 * 位于管理页底部，点击后弹出添加方式选择（复制内置模板/导入 HTML/导入 ZIP）。
 *
 * 现用 M3 `OutlinedButton`，底色/描边/文字色
 * 用颜色参数覆写回原来的 muted 底 + 半透明描边口径（导航栏 inset 与左右边距由 modifier 承担）。
 */
@Composable
private fun ShareNoteTemplateAddButton(
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = AppSpacing.sm, end = AppSpacing.sm, bottom = AppSpacing.lg),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        ),
    ) {
        Text(text = stringResource(R.string.share_note_add_template))
    }
}
