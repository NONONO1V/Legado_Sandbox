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
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject

/**
 * 漫画色彩滤镜：亮度与 RGBA 五路滑条。
 *
 * 配置在创建时读出为 [MangaColorFilterConfig]，滑条确认后即时回传
 * [Callback.updateColorFilter]，关闭时一次性落盘。
 */
class MangaColorFilterDialog : BaseComposeDialogFragment() {

    private val config =
        GSON.fromJsonObject<MangaColorFilterConfig>(AppConfig.mangaColorFilter).getOrNull()
            ?: MangaColorFilterConfig()
    private val callback get() = activity as? Callback

    private var brightness by mutableIntStateOf(config.l)
    private var red by mutableIntStateOf(config.r)
    private var green by mutableIntStateOf(config.g)
    private var blue by mutableIntStateOf(config.b)
    private var alpha by mutableIntStateOf(config.a)

    override fun onStart() {
        super.onStart()
        setupReadConfigWindow(heightFraction = 0.5f, dimBehind = false)
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        AppConfig.mangaColorFilter = config.toJson()
    }

    @Composable
    override fun ComposeDialogContent() {
        ReadConfigDialogSurface(
            title = stringResource(R.string.manga_color_filter),
            onDismiss = { dismissAllowingStateLoss() },
        ) {
            ScrollArea(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(horizontal = AppSpacing.lg),
            ) {
                DetailSlider(
                    title = stringResource(R.string.brightness),
                    value = brightness,
                    valueRange = 0..255,
                    valueFormat = { it.toString() },
                    onValueChange = {
                        brightness = it
                        config.l = it
                        notifyChanged()
                    },
                )
                DetailSlider(
                    title = "R",
                    value = red,
                    valueRange = 0..255,
                    valueFormat = { it.toString() },
                    onValueChange = {
                        red = it
                        config.r = it
                        notifyChanged()
                    },
                )
                DetailSlider(
                    title = "G",
                    value = green,
                    valueRange = 0..255,
                    valueFormat = { it.toString() },
                    onValueChange = {
                        green = it
                        config.g = it
                        notifyChanged()
                    },
                )
                DetailSlider(
                    title = "B",
                    value = blue,
                    valueRange = 0..255,
                    valueFormat = { it.toString() },
                    onValueChange = {
                        blue = it
                        config.b = it
                        notifyChanged()
                    },
                )
                DetailSlider(
                    title = "A",
                    value = alpha,
                    valueRange = 0..255,
                    valueFormat = { it.toString() },
                    onValueChange = {
                        alpha = it
                        config.a = it
                        notifyChanged()
                    },
                )
            }
        }
    }

    private fun notifyChanged() {
        callback?.updateColorFilter(config)
    }

    interface Callback {
        fun updateColorFilter(config: MangaColorFilterConfig)
    }
}
