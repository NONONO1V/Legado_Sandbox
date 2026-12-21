package io.legado.app.ui.main.bookshelf.style1

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.widget.components.M3Input

/**
 * 「通过 URL 添加书籍」弹窗（M3 [AlertDialog]）。
 *
 * 口径不变：多行输入——`BookshelfViewModel.addBookByUrl` 按 `\n` 拆行，支持一次贴多条链接。
 * 提交后由宿主亮等待框并逐条解析（见 `BookshelfMainActions.onAddByUrl`）。
 * 空白输入不给提交（确定置灰），避免"框闪一下"的空转。
 *
 * 弹窗开关由调用方持有（页内 UI 状态），这里只管内容与两个出口。
 */
@Composable
internal fun AddBookByUrlDialog(
    onDismiss: () -> Unit,
    onConfirm: (url: String) -> Unit,
) {
    var url by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_book_url)) },
        text = {
            // 横线形态输入框（M3 Filled TextField，底部一条指示线），与规则/编辑弹窗口径一致。
            // 多行输入：原 minLines=3 的起始高度用 heightIn(min) 保留，最多 6 行。
            M3Input(
                value = url,
                onValueChange = { url = it },
                placeholder = stringResource(R.string.add_book_url_hint),
                singleLine = false,
                maxLines = 6,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(url.trim()) },
                enabled = url.isNotBlank(),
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
