package io.legado.app.ui.book.manga

import io.legado.app.ui.theme.appRadius
import androidx.compose.ui.draw.clip
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.legado.app.R
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.theme.AppSpacing
import androidx.compose.material3.ripple
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.layout.size

/**
 * 漫画阅读页的 Compose 骨架。
 *
 * 内容区是一棵由宿主搭好的稳定 View 树（内容引擎 + 状态条，见
 * [ReadMangaActivity.initContentView]），这里只写一个 [AndroidView] 把它挂进组合；
 * 上面依次叠菜单浮层与加载 / 失败覆盖层——旧版 `activity_manga.xml` 里
 * `fl_loading` 是最后一层（盖住菜单），`mangaMenu` 在它之下，顺序照搬。
 *
 * @param state 页面状态（覆盖层 + 菜单）
 * @param contentRoot 宿主建好的内容根容器（整页只挂一次，不要在 `factory` 里新建）
 * @param actions 菜单浮层的动作集
 * @param onRetry 「重新加载」回调（旧 `tv_retry` 的点击）
 */
@Composable
fun ReadMangaScreen(
    state: ReadMangaUiState,
    contentRoot: View,
    actions: MangaMenuActions,
    onRetry: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { contentRoot },
            modifier = Modifier.fillMaxSize(),
        )
        ReadMangaMenuOverlay(state = state, actions = actions)
        if (state.loading) {
            ReadMangaLoadingOverlay(state = state, onRetry = onRetry)
        }
    }
}

/**
 * 加载 / 失败覆盖层。
 *
 * 旧布局是 `fl_loading` 里叠两行 LinearLayout：`ll_loading`（转圈 + 提示语）与
 * `ll_retry`（原因 + 「重新加载」），靠互相 `isGone` 切换。这里用 [state] 的 `failed`
 * 一次判完，两个分支不会同时出现。
 */
@Composable
private fun ReadMangaLoadingOverlay(
    state: ReadMangaUiState,
    onRetry: () -> Unit,
) {

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (state.failed) {
                state.message?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontFamily = LocalAppFonts.current.body,
                            textAlign = TextAlign.Center,
                        ),
                    )
                }
                if (state.retryEnabled) {
                    // 旧版 `tv_retry` 是 AccentTextView：18sp 主色调、四周 16dp 留白
                    Text(
                        text = stringResource(R.string.retry),
                        modifier = Modifier
                            .padding(AppSpacing.lg)
                            .clip(RoundedCornerShape(appRadius()))
                            .clickable(
                                interactionSource = null,
                                indication = ripple(color = MaterialTheme.colorScheme.tertiaryContainer),
                                onClick = onRetry,
                            ),
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            fontFamily = LocalAppFonts.current.body,
                        ),
                    )
                }
            } else {
                if (state.showSpinner) {
                    // 旧版 `pb_loading`：36dp、主色调、不限进度
                    CircularProgressIndicator(modifier = Modifier.size(36.dp))
                }
                Text(
                    text = stringResource(R.string.loading),
                    modifier = Modifier.padding(top = AppSpacing.md),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = LocalAppFonts.current.body,
                    ),
                )
            }
        }
    }
}
