package io.legado.app.ui.book.read

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.widget.components.AppImage
import java.io.File
import androidx.compose.material3.MaterialTheme

/**
 * 摘录分享模板头部预览图。
 *
 * 预览文件由 [ShareNoteImageRenderer.renderPreview] 生成，缓存于模板目录 .preview 下。
 * 模板选择对话框与模板管理页共用。
 *
 * 预览图走统一封装 [AppImage]；`cacheKey` 保留原来的 Glide `signature` 语义：
 * 文件内容可能被重写、路径不变，靠「路径:长度:修改时间」做缓存键失效旧图。
 */
@Composable
internal fun ShareNoteTemplatePreview(
    modifier: Modifier = Modifier,
    previewFile: File?,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow),
        contentAlignment = Alignment.Center,
    ) {
        if (previewFile != null && previewFile.exists() && previewFile.length() > 0L) {
            AppImage(
                model = previewFile.absolutePath,
                contentDescription = null,
                cacheKey = "${previewFile.absolutePath}:${previewFile.length()}:${previewFile.lastModified()}",
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = stringResource(R.string.share_note_preview_label),
                // BasicText 没有 textAlign 参数，对齐放进 style（M3 Text 的那个参数只是语法糖）
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = LocalAppFonts.current.body,
                    textAlign = TextAlign.Center,
                ),
            )
        }
    }
}

@Preview(name = "Empty", locale = "zh")
@Composable
private fun ShareNoteTemplatePreviewEmpty() {
    LegadoTheme {
        ShareNoteTemplatePreview(
            modifier = Modifier,
            previewFile = null,
        )
    }
}

@Preview(name = "Filled", locale = "zh")
@Composable
private fun ShareNoteTemplatePreviewFilled() {
    LegadoTheme {
        ShareNoteTemplatePreview(
            modifier = Modifier,
            previewFile = null,
        )
    }
}
