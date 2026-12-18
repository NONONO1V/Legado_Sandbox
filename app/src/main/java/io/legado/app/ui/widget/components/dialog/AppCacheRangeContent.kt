package io.legado.app.ui.widget.components.dialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.shwidget.FragmentDialogSurface
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.width
import io.legado.app.ui.theme.AppSpacing

/**
 * 起止章节输入：两个数字输入框，范围不合法时禁用「开始下载」。
 * 供音频/视频播放页的章节缓存范围弹窗共用。
 */
@Composable
fun AppCacheRangeContent(
    bookName: String,
    totalChapterNum: Int,
    defaultStart: Int,
    onDismiss: () -> Unit,
    onConfirm: (start: Int, end: Int) -> Unit,
) {
    val total = totalChapterNum.coerceAtLeast(1)
    var startText by remember { mutableStateOf(defaultStart.coerceIn(1, total).toString()) }
    var endText by remember { mutableStateOf(total.toString()) }
    val start = startText.toIntOrNull()
    val end = endText.toIntOrNull()
    val startValid = start != null && start in 1..total
    val endValid = end != null && end in 1..total && start != null && end >= start

    FragmentDialogSurface(
        onDismiss = onDismiss,
        // 对齐拆壳前对话框的平台默认窗口宽：面板宽 0.9 屏、夹在 280~560dp
        widthFraction = 0.9f,
        minWidth = 280.dp,
        maxWidth = 560.dp,
        maxHeightFraction = 0.9f,
        title = stringResource(R.string.offline_cache),
        subtitle = bookName,
        buttons = {
            // 弹窗按钮行唯一口径：取消 Ghost 左 → sm → 确认 Primary 右
                        TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.cancel))
            }
            Spacer(modifier = Modifier.width(AppSpacing.sm))
            Button(onClick = { if (start != null && end != null) onConfirm(start, end) }, enabled = startValid && endValid) {
                Text(text = stringResource(R.string.download_start))
            }
        },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 输入框没有 M3 OutlinedTextField 的浮动态 label 形态，只有 placeholder；
            // 这个弹窗里两个框并排，占位符比浮动态标签更紧凑，视觉可接受
            OutlinedTextField(value = startText, onValueChange = { startText = it.filter(Char::isDigit).take(5) }, modifier = Modifier.weight(1f), singleLine = true, isError = !startValid, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), placeholder = { Text(text = stringResource(R.string.start_chapter)) })
            Text(
                text = stringResource(R.string.to),
                style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface).copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
            )
            OutlinedTextField(value = endText, onValueChange = { endText = it.filter(Char::isDigit).take(5) }, modifier = Modifier.weight(1f), singleLine = true, isError = !endValid, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), placeholder = { Text(text = stringResource(R.string.end)) })
        }
        Spacer(Modifier.height(8.dp))
        // bodySmall(12sp) 的 xs 档，默认色就是弱化色（onSurfaceVariant）
        Text(
            text = stringResource(R.string.chapter) + " 1 ~ " + total,
            style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
        )
    }
}
