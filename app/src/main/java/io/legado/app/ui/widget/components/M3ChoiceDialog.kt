package io.legado.app.ui.widget.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.legado.app.R

/**
 * 单选列表弹窗：M3 [AlertDialog] 外壳 + [M3RadioGroup] 选项行。
 *
 * 选中即回调并关闭由调用方负责；本组件不持有选中态。
 *
 * @param title 弹窗标题
 * @param options 选项文案
 * @param selectedIndex 当前选中下标，越界视为未选中
 * @param onSelect 选中回调（下标）
 * @param onDismissRequest 取消 / 点外部 / 返回键
 */
@Composable
fun M3ChoiceDialog(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onDismissRequest: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(text = title) },
        text = {
            M3RadioGroup(
                options = options,
                selectedIndex = selectedIndex,
                onSelect = onSelect,
            )
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(text = stringResource(R.string.cancel))
            }
        },
    )
}
