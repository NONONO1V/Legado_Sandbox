package io.legado.app.ui.main.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.shwidget.Markdown
import io.legado.app.ui.theme.AppSpacing

/**
 * 主界面宿主级弹窗，统一由 `MainHost.hostDialog` 声明式下发。
 *
 * 启动流程这 5 处旧版是 `alert { ... }` 命令式 View 弹窗，其中两处还 inflate 了
 * `DialogEditTextBinding` / `DialogClipboardImportBinding`；主容器 Compose 化后
 * 它们成了宿主里最后一批 View 弹窗。发现页删书源 / 订阅页删订阅源的两处二次确认
 * 同样收在这里（[DeleteConfirm]），避免页面侧再单独挂一套弹窗状态。
 * 现在状态只放数据与回调，渲染全在 composition 里；
 * 按「弹窗声明式、`onConfirm` 不自动关窗」的口径，每个回调自行把宿主状态置回 null，
 * 渲染层不代劳。
 */
sealed interface MainHostDialog {

    /** 首次启动的隐私协议：正文是 assets 里的 Markdown。 */
    data class PrivacyPolicy(
        val content: String,
        val onAgree: () -> Unit,
        val onRefuse: () -> Unit,
    ) : MainHostDialog

    /** 首次启动设置本地密码：单行密码输入。 */
    data class LocalPassword(
        val onConfirm: (String) -> Unit,
        val onCancel: () -> Unit,
        val onDismiss: () -> Unit,
    ) : MainHostDialog

    /** 上次崩溃后询问是否打开崩溃日志。 */
    data class AppCrash(
        val onConfirm: () -> Unit,
        val onDismiss: () -> Unit,
    ) : MainHostDialog

    /** 检测到较新的 WebDAV 备份，询问是否恢复。 */
    data class WebDavRestore(
        val onConfirm: () -> Unit,
        val onDismiss: () -> Unit,
    ) : MainHostDialog

    /** 剪贴板里探测到导入口令：确认 / 取消都可勾选「记住我的选择」。 */
    data class ClipboardImport(
        val onConfirm: (Boolean) -> Unit,
        val onCancel: (Boolean) -> Unit,
        val onDismiss: () -> Unit,
    ) : MainHostDialog

    /** 删除书源 / 订阅源的二次确认：确认按钮走破坏性样式。 */
    data class DeleteConfirm(
        val description: String,
        val onConfirm: () -> Unit,
        val onDismiss: () -> Unit,
    ) : MainHostDialog
}

/** 宿主状态的唯一渲染入口；放在 [MainRoot] 的 composition 根，弹窗是独立窗口不受布局层影响。 */
@Composable
fun MainHostDialogs(dialog: MainHostDialog?) {
    when (dialog) {
        null -> Unit
        is MainHostDialog.PrivacyPolicy -> PrivacyPolicyDialog(dialog)
        is MainHostDialog.LocalPassword -> LocalPasswordDialog(dialog)
        is MainHostDialog.AppCrash -> AppCrashDialog(dialog)
        is MainHostDialog.WebDavRestore -> WebDavRestoreDialog(dialog)
        is MainHostDialog.ClipboardImport -> ClipboardImportDialog(dialog)
        is MainHostDialog.DeleteConfirm -> DeleteConfirmDialog(dialog)
    }
}

@Composable
private fun PrivacyPolicyDialog(state: MainHostDialog.PrivacyPolicy) {
    // 协议必须表态才能继续：点外部等同拒绝，避免旧版挂起启动协程却留着一个空白界面
    AlertDialog(
        onDismissRequest = state.onRefuse,
        title = { Text(stringResource(R.string.privacy_policy)) },
        text = {
            // Markdown 内部已有 LazyColumn；这里只限高，不能再套 verticalScroll，
            // 否则外层滚动会把内层列表置于无限高度约束，启动时直接抛 IllegalStateException
            Markdown(
                markdown = state.content,
                modifier = Modifier.heightIn(max = 320.dp),
            )
        },
        confirmButton = {
            TextButton(onClick = state.onAgree) {
                Text(stringResource(R.string.agree))
            }
        },
        dismissButton = {
            TextButton(onClick = state.onRefuse) {
                Text(stringResource(R.string.refuse))
            }
        },
    )
}

@Composable
private fun LocalPasswordDialog(state: MainHostDialog.LocalPassword) {
    var password by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = state.onDismiss,
        title = { Text(stringResource(R.string.set_local_password)) },
        text = {
            Column {
                DialogBody(stringResource(R.string.set_local_password_summary))
                Spacer(Modifier.height(AppSpacing.md))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("password") },
                    singleLine = true,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { state.onConfirm(password) }) {
                Text(stringResource(R.string.confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = state.onCancel) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun AppCrashDialog(state: MainHostDialog.AppCrash) {
    AlertDialog(
        onDismissRequest = state.onDismiss,
        title = { Text(stringResource(R.string.draw)) },
        text = { Text(stringResource(R.string.crash_log_confirm_message)) },
        confirmButton = {
            TextButton(onClick = state.onConfirm) {
                Text(stringResource(R.string.yes))
            }
        },
        dismissButton = {
            TextButton(onClick = state.onDismiss) {
                Text(stringResource(R.string.no))
            }
        },
    )
}

@Composable
private fun WebDavRestoreDialog(state: MainHostDialog.WebDavRestore) {
    AlertDialog(
        onDismissRequest = state.onDismiss,
        title = { Text(stringResource(R.string.restore)) },
        text = { Text(stringResource(R.string.webdav_after_local_restore_confirm)) },
        confirmButton = {
            TextButton(onClick = state.onConfirm) {
                Text(stringResource(R.string.confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = state.onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun ClipboardImportDialog(state: MainHostDialog.ClipboardImport) {
    var rememberChoice by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = state.onDismiss,
        title = { Text(stringResource(R.string.clipboard_import_confirm)) },
        text = {
            Column {
                DialogBody(stringResource(R.string.clipboard_import_confirm_summary))
                Spacer(Modifier.height(AppSpacing.md))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { rememberChoice = !rememberChoice },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = rememberChoice,
                        onCheckedChange = { rememberChoice = it },
                    )
                    Spacer(Modifier.width(AppSpacing.sm))
                    DialogBody(stringResource(R.string.clipboard_import_remember))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { state.onConfirm(rememberChoice) }) {
                Text(stringResource(R.string.confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = { state.onCancel(rememberChoice) }) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun DeleteConfirmDialog(state: MainHostDialog.DeleteConfirm) {
    AlertDialog(
        onDismissRequest = state.onDismiss,
        title = { Text(stringResource(R.string.draw)) },
        text = { Text(state.description) },
        confirmButton = {
            // 破坏性操作：确认按钮用 error 色，对齐原 destructive 语义
            TextButton(onClick = state.onConfirm) {
                Text(
                    text = stringResource(R.string.yes),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = state.onDismiss) {
                Text(stringResource(R.string.no))
            }
        },
    )
}

/** 弹窗正文统一走 M3 bodySmall + onSurfaceVariant，避免各处自己写死字号与颜色。 */
@Composable
private fun DialogBody(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall.copy(
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
    )
}
