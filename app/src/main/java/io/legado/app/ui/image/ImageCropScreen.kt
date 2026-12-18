package io.legado.app.ui.image

import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.viewinterop.AndroidView
import io.legado.app.R
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close

/**
 * 裁剪页 Compose 骨架。
 *
 * `PhotoView` 与 `ImageCropOverlayView` 是项目自绘 View，两者靠 `FrameLayout.LayoutParams`
 * 联动（裁剪框尺寸决定图片 View 的宽高与偏移），没有 Compose 等价物，因此整块内容区
 * 保留为宿主创建的稳定容器 [cropRoot]，Compose 只画底部动作栏。
 * 内容区自己铺深色画布，动作栏跟随页面色板，不再写死 `#FF111111` / 白色。
 */
@Composable
fun ImageCropScreen(
    state: ImageCropUiState,
    actions: ImageCropActions,
    cropRoot: View,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            factory = { cropRoot },
            modifier = Modifier.fillMaxSize(),
        )
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .navigationBarsPadding()
                .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = actions.onCancel, enabled = !state.saving) {
                Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.cancel), tint = MaterialTheme.colorScheme.onSurface)
            }
            Text(
                text = stringResource(R.string.image_crop_hint),
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontFamily = LocalAppFonts.current.body,
                    textAlign = TextAlign.Center,
                ),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = AppSpacing.md),
            )
            IconButton(onClick = actions.onConfirm, enabled = !state.saving) {
                Icon(imageVector = Icons.Outlined.Check, contentDescription = stringResource(R.string.confirm), tint = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}
