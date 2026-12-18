package io.legado.app.ui.widget.dialog

import android.content.Context
import androidx.activity.ComponentDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.theme.LocalAppFonts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding

/**
 * 等待弹窗：转圈 + 一行提示语，点外部不关闭。
 *
 * 外壳用 `ComponentDialog`（普通 `Dialog` 的窗口不带 `ViewTreeLifecycleOwner`，`ComposeView`
 * 附着即崩）：调用方（Activity、Compose 页、批处理）都是先 `show()`，再在异步回调里反复
 * `setText()` / `dismiss()`，改成 Fragment 事务改不动这批命令式调用点。内容层换成 Compose，
 * 提示语存在 [message] 里，弹窗已经显示时再改也会即时刷新。
 */
@Suppress("unused")
class WaitDialog(context: Context) : ComponentDialog(context) {

    /** 提示语；空串时按 `R.string.loading` 兜底 */
    private var message by mutableStateOf("")

    private val contentView = ComposeView(context).apply {
        // 同一个实例会反复 show/dismiss，视图每次都要脱离窗口：交给它自动释放组合，
        // 再次 show 时按同一份 content 重建；提示语在组合之外，不会丢
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent {
            LegadoTheme {
                WaitDialogContent(message = message)
            }
        }
    }

    init {
        setCanceledOnTouchOutside(false)
        // 面板自己画底色与圆角，窗口留透明，免得圆角外露出一圈方形底
        window?.setBackgroundDrawableResource(R.color.transparent)
        setContentView(contentView)
    }

    fun setText(text: String): WaitDialog {
        message = text
        return this
    }

    fun setText(res: Int): WaitDialog {
        message = context.getString(res)
        return this
    }
}

@Composable
private fun WaitDialogContent(message: String) {
    val loadingText = stringResource(R.string.loading)
        Surface(
        modifier = Modifier.widthIn(min = 132.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.small,
        border = if (1.dp > 0.dp) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
    ) {
        Column(modifier = Modifier.padding(PaddingValues(horizontal = AppSpacing.xl, vertical = AppSpacing.lg))) {

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(AppIcons.lg))
                        Text(
                            text = message.ifEmpty { loadingText },
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontFamily = LocalAppFonts.current.body,
                            ),
                        )
                    }

        }
    }
}
