package io.legado.app.ui.shwidget

import androidx.compose.material3.MaterialTheme

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import io.legado.app.R
import io.legado.app.ui.widget.components.M3Input
/**
 * 单行 / 多行文本输入弹窗。
 *
 * 取代旧 View 体系的 `alert { DialogEditTextBinding.inflate(...) }` 那套写法——
 * 那是 `DialogEditTextBinding` + `customView` 的组合，样式接不住主题，
 * 且每次都要写一遍 `okButton` / `cancelButton` 样板。
 *
 * 单行用 M3Input，多行（[multiline]）用 M3 OutlinedTextField。
 * 传 [initialValue] 的旧弹窗大多还会在确定时做校验（JSON 格式、是否为空等），
 * 校验失败时**不要关窗**——由调用方在 [onConfirm] 里自行决定要不要回写关闭。
 *
 * 与本包 [NumberPickerDialog] 一样是**声明式**的：显隐由调用方控制。
 *
 * @param title 标题
 * @param initialValue 输入框初值
 * @param onConfirm 确认回调，回调输入框当前文本（不自动关窗）
 * @param onDismissRequest 取消 / 点外部关闭
 * @param placeholder 空值时的占位提示
 * @param isPassword 是否遮罩显示，回传的仍是明文
 * @param multiline true 时用多行输入框，[initialValue] 之外的换行会保留
 * @param minLines 多行时的最小行数
 */
@Composable
fun TextInputDialog(
    title: String,
    initialValue: String,
    onConfirm: (String) -> Unit,
    onDismissRequest: () -> Unit,
    placeholder: String? = null,
    isPassword: Boolean = false,
    multiline: Boolean = false,
    minLines: Int = 5,
) {
    var value by remember { mutableStateOf(initialValue) }

    AlertDialog(
    onDismissRequest = onDismissRequest,
    title = {
        Text(text = title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {

                if (multiline) {
                    OutlinedTextField(
                        value = value,
                        onValueChange = { value = it },
                        placeholder = { if (placeholder != null) Text(text = placeholder) },
                        minLines = minLines,
                        maxLines = minLines + 5,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    M3Input(
                        value = value,
                        onValueChange = { value = it },
                        placeholder = placeholder,
                        isPassword = isPassword,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
    },
    dismissButton = {
        TextButton(onClick = onDismissRequest) {
                Text(text = stringResource(R.string.cancel))
            }
    },
    confirmButton = {
        Button(
                onClick = { onConfirm(value) },
            ) {
                Text(text = stringResource(R.string.confirm))
            }
    },
)
}
