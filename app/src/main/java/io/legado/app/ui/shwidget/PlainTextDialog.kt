package io.legado.app.ui.shwidget

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.widget.components.ScrollArea
import io.legado.app.ui.theme.LocalAppFonts
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import io.legado.app.ui.theme.AppSpacing

/**
 * 纯文本弹窗（日志堆栈 / 文件内容 / 源码片段）。
 *
 * 与 `ui/widget/dialog/TextDialog` 的分工：本组件是原生 `AlertDialog` 外壳，自带一个
 * `Dialog` 窗口，适合在已有 Compose 页面里再叠一层小弹窗；`TextDialog` 本身是
 * Fragment 窗口，适合装下整屏长文本，两者不套用同一层外壳。
 * 正文放在原生卡片的弱背景里（代码块的观感），可选等宽字体，[monospace] 为 true 时堆栈、
 * 源码按原缩进对齐。
 *
 * 超过 [maxLength] 的正文截断显示——与旧实现一致，避免一次塞进几十万字符卡死布局。
 */
@Composable
fun PlainTextDialog(
    title: String,
    content: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    monospace: Boolean = false,
    maxLength: Int = 32 * 1024,
) {

    val fonts = LocalAppFonts.current
    val text = if (content.length > maxLength) {
        content.take(maxLength) + "\n\n数据太大，无法全部显示…"
    } else {
        content
    }
    AlertDialog(
    onDismissRequest = onDismiss,
    modifier = modifier,
    title = {
        Text(text = title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {

                // 正文放在弱背景卡片里（代码块的观感），内边距跟主题的卡片刻度走
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Column(modifier = Modifier.padding(AppSpacing.lg)) {

                                            ScrollArea(modifier = Modifier.heightIn(max = 420.dp)) {
                                                SelectionContainer {
                                                    Text(
                                                        text = text,
                                                        style = MaterialTheme.typography.bodyMedium.copy(
                                                            color = MaterialTheme.colorScheme.onBackground,
                                                            fontFamily = if (monospace) fonts.mono else fonts.body,
                                                        ),
                                                    )
                                                }
                                            }

                    }
                }
    },
    confirmButton = {
        TextButton(
                        onClick = onDismiss,
                    ) {
                        Text(text = stringResource(R.string.confirm))
                    }
    },
)
}
