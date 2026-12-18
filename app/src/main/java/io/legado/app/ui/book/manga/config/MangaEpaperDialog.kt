package io.legado.app.ui.book.manga.config

import android.content.DialogInterface
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.book.read.config.ReadConfigDialogSurface
import io.legado.app.ui.book.read.config.setupReadConfigWindow
import io.legado.app.ui.widget.components.ScrollArea
import io.legado.app.ui.shwidget.DetailSlider
import io.legado.app.ui.theme.AppSpacing

/** 漫画墨水屏二值化阈值：滑条确认后即时回传，关闭时落盘。 */
class MangaEpaperDialog : BaseComposeDialogFragment() {

    private val callback get() = activity as? Callback
    private var threshold by mutableIntStateOf(AppConfig.mangaEInkThreshold)

    override fun onStart() {
        super.onStart()
        setupReadConfigWindow(heightFraction = 0.35f, dimBehind = false)
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        AppConfig.mangaEInkThreshold = threshold
    }

    @Composable
    override fun ComposeDialogContent() {
        ReadConfigDialogSurface(
            title = stringResource(R.string.manga_epaper_stting),
            onDismiss = { dismissAllowingStateLoss() },
        ) {
            ScrollArea(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(horizontal = AppSpacing.lg),
            ) {
                DetailSlider(
                    title = stringResource(R.string.manga_epaper_value),
                    value = threshold,
                    valueRange = 0..255,
                    valueFormat = { it.toString() },
                    onValueChange = {
                        threshold = it
                        callback?.updateEepaper(it)
                    },
                )
            }
        }
    }

    interface Callback {
        fun updateEepaper(value: Int)
    }
}
