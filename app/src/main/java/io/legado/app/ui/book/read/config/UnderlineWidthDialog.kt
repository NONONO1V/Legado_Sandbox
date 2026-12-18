package io.legado.app.ui.book.read.config

import android.content.DialogInterface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.constant.EventBus
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.ui.book.read.ReadBookActivity
import io.legado.app.ui.widget.components.ScrollArea
import io.legado.app.ui.shwidget.DetailSlider
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.utils.postEvent
import androidx.compose.material3.MaterialTheme

/**
 * 下划线粗细 / 距离设置。
 *
 * 预览不再用自绘 `View.onDraw`：一行文字 + 一条由 [offsetDp] 撑开间距的色块即可表达
 * 粗细与距离，尺寸跟着状态走。两条滑条都走 [DetailSlider]，值改动即时写回
 * [ReadBookConfig] 并 `postEvent(UP_CONFIG)`，与阅读页其它面板同一套副作用。
 */
class UnderlineWidthDialog : BaseComposeDialogFragment() {

    /** 0..9 对应 0.5..5.0dp */
    private var widthStep by mutableIntStateOf(
        ((ReadBookConfig.durConfig.underlineWidth / 0.5f) - 1).toInt().coerceIn(0, 9),
    )

    /** 0..20dp */
    private var offset by mutableIntStateOf(
        ReadBookConfig.durConfig.underlineOffset.toInt().coerceIn(0, 20),
    )

    override fun onStart() {
        super.onStart()
        setupReadConfigWindow(heightFraction = 0.5f, dimBehind = false)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        (activity as? ReadBookActivity)?.let { it.bottomDialog++ }
        return super.onCreateView(inflater, container, savedInstanceState)
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        (activity as? ReadBookActivity)?.let { it.bottomDialog-- }
    }

    @Composable
    override fun ComposeDialogContent() {
        ReadConfigDialogSurface(
            title = stringResource(R.string.underline_width_setting),
            onDismiss = { dismissAllowingStateLoss() },
        ) {
            ScrollArea(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(horizontal = AppSpacing.lg),
            ) {
                UnderlinePreview(
                    widthDp = (widthStep + 1) * 0.5f,
                    offsetDp = offset.toFloat(),
                )
                DetailSlider(
                    title = stringResource(R.string.underline_width),
                    value = widthStep,
                    valueRange = 0..9,
                    valueFormat = { "${(it + 1) * 0.5f} dp" },
                    onValueChange = {
                        widthStep = it
                        ReadBookConfig.durConfig.underlineWidth = (it + 1) * 0.5f
                        notifyConfigChanged()
                    },
                )
                DetailSlider(
                    title = stringResource(R.string.underline_offset),
                    value = offset,
                    valueRange = 0..20,
                    valueFormat = { "$it dp" },
                    onValueChange = {
                        offset = it
                        ReadBookConfig.durConfig.underlineOffset = it.toFloat()
                        notifyConfigChanged()
                    },
                )
            }
        }
    }

    private fun notifyConfigChanged() {
        postEvent(EventBus.UP_CONFIG, arrayListOf(6, 9, 11))
    }
}

@Composable
private fun UnderlinePreview(widthDp: Float, offsetDp: Float) {
    val fonts = LocalAppFonts.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(72.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start,
    ) {
        Text(
            text = stringResource(R.string.underline_preview_text),
            style = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = fonts.body,
            ),
        )
        Spacer(Modifier.height(offsetDp.dp.coerceAtMost(32.dp)))
        Box(
            modifier = Modifier
                .width(120.dp)
                .height(widthDp.dp.coerceAtLeast(1.dp))
                .background(MaterialTheme.colorScheme.onSurface),
        )
    }
}
