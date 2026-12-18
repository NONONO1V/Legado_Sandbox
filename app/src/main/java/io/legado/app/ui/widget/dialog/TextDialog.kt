@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.widget.dialog
import androidx.compose.material3.ExperimentalMaterial3Api

import android.os.Bundle
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.help.IntentData
import io.legado.app.ui.widget.components.ScrollArea
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.utils.setLayout
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.TopAppBar

/**
 * 长文本弹窗：调试页查看源码 / HTML / jsLib / 规则求值结果。
 *
 * 只负责「一个标题 + 一段可选中复制的等宽文本」。带文档目录、搜索、跳转行号的
 * 帮助文档场景由 `ui/help/HelpDocDialog` 承载，两者不共用一套选择逻辑。
 *
 * 正文走 [IntentData] 传递（源码 HTML 可能几十万字符，直接塞 arguments 会超 Binder 限制），
 * 该通道是一次性取走的，所以用 [remember] 在组合内缓存，避免重组时把内容读成空。
 */
class TextDialog() : BaseComposeDialogFragment() {

    constructor(title: String, content: String?) : this() {
        arguments = Bundle().apply {
            putString(ARG_TITLE, title)
            putString(ARG_CONTENT, IntentData.put(content))
        }
    }

    override fun onStart() {
        super.onStart()
        setLayout(ViewGroup.LayoutParams.MATCH_PARENT, 0.9f)
    }

    @Composable
    override fun ComposeDialogContent() {
        val args = arguments
        val content = remember {
            IntentData.get<String>(args?.getString(ARG_CONTENT)).orEmpty()
        }
        TextDialogContent(
            title = args?.getString(ARG_TITLE).orEmpty(),
            content = content,
            onDismiss = { dismissAllowingStateLoss() },
        )
    }

    companion object {
        private const val ARG_TITLE = "title"
        private const val ARG_CONTENT = "content"
    }
}

@Composable
private fun TextDialogContent(
    title: String,
    content: String,
    onDismiss: () -> Unit,
) {
    val fonts = LocalAppFonts.current
    val shown = if (content.length > MaxLength) {
        content.take(MaxLength) + "\n\n数据太大，无法全部显示…"
    } else {
        content
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background),
    ) {
        TopAppBar(
                title = { Text(text = title, style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.close))
                        }
                    },
            )
        ScrollArea(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(AppSpacing.lg),
        ) {
            SelectionContainer {
                Text(
                    text = shown,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontFamily = fonts.mono,
                    ),
                )
            }
        }
    }
}

private const val MaxLength = 32 * 1024
