package io.legado.app.ui.main.bookshelf.style1

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.legado.app.R

/**
 * 「导入书单」弹窗（M3 [AlertDialog]）：输入网址 / JSON 文本，或选一个本地 txt / json 文件。
 *
 * 三条出口与原实现一一对应：确定 → 按文本导入、选择文件 → 宿主拉系统文件选择器、
 * 取消 → 什么都不做。「选择文件」放正文区（M3 AlertDialog 只有两个按钮槽）。
 *
 * **文件选择走宿主而不是这里**：`registerForActivityResult` 注册在宿主构造期
 * （见 `BookshelfMainActions`），页面侧只发"去选文件"的信号，并把目标分组带上——
 * 选文件期间用户可能切分组，落点必须是点导入时那一组。
 */
@Composable
internal fun ImportBookshelfDialog(
    onDismiss: () -> Unit,
    onPickFile: () -> Unit,
    onConfirm: (text: String) -> Unit,
) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.import_bookshelf)) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text("url/json") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(
                    onClick = onPickFile,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.select_file))
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(text.trim()) },
                enabled = text.isNotBlank(),
            ) {
                Text(stringResource(R.string.confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}
