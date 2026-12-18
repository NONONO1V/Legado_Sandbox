package io.legado.app.ui.main.bookshelf.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.legado.app.ui.theme.AppSpacing

/**
 * 书架页专用的 M3 大面板弹窗外壳。
 *
 * 与通用大面板弹窗同用途（装列表/一整屏开关的宽面板），
 * 但材质走 M3：容器 [Surface] 取 `MaterialTheme.colorScheme.surfaceContainerHigh` 与
 * `MaterialTheme.shapes.large`，标题走 `MaterialTheme.typography`，不带 Sh* 取色。
 * 之所以在书架目录内单独建一个：按 material3.md 的迁移口径，
 * 各页自带 M3 外壳、互不干扰。
 *
 * 内容区的滚动/分段由调用方自己写；本组件只提供外壳、标题与尺寸。
 */
@Composable
internal fun M3LargePanelDialog(
    onDismiss: () -> Unit,
    widthRatio: Float,
    heightRatio: Float,
    maxWidth: Dp,
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = modifier
                .fillMaxWidth(widthRatio)
                .fillMaxHeight(heightRatio)
                .widthIn(max = maxWidth),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
        ) {
            Column(modifier = Modifier.padding(AppSpacing.lg)) {
                if (title != null) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (subtitle != null) {
                        Spacer(modifier = Modifier.height(AppSpacing.xs))
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(modifier = Modifier.height(AppSpacing.md))
                }
                content()
            }
        }
    }
}
