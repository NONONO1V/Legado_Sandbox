package io.legado.app.ui.config

import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.unit.dp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.buildAnnotatedString
import io.legado.app.R
import io.legado.app.help.storage.ValidationResult
import io.legado.app.ui.widget.components.ScrollArea
import io.legado.app.ui.theme.AppSpacing
import androidx.compose.material3.Button
import androidx.compose.material3.Text

/**
 * 备份文件验证详情弹窗。
 *
 * 展示单个文件的验证结果：提示信息、详情、缺失字段以及是否可恢复。
 */
@Composable
fun ValidationErrorDetailDialog(
    result: ValidationResult,
    onDismiss: () -> Unit,
) {
    val message = buildAnnotatedString {
        append(result.message)
        if (result.details.isNotBlank()) {
            append("\n\n${result.details}")
        }
        if (result.missingFields.isNotEmpty()) {
            append("\n\n${stringResource(R.string.fvd_missing_fields, result.missingFields.joinToString(", "))}")
        }
        append("\n\n")
        append(if (result.canRestore) "✅ " else "❌ ")
        if (result.canRestore) {
            append(stringResource(R.string.fvd_can_restore))
        } else {
            append(stringResource(R.string.fvd_cannot_restore))
        }
    }

    AlertDialog(
    onDismissRequest = onDismiss,
    title = {
        Text(text = result.fileName, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {

                // scrollbarOutset：面板内边距 16dp，滚动条要顶到面板边缘，否则会压在这段文字的右端
                ScrollArea(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    scrollbarOutset = AppSpacing.lg,
                ) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
    },
    confirmButton = {
        Button(onClick = onDismiss) { Text(text = stringResource(R.string.confirm)) }
    },
)
}
