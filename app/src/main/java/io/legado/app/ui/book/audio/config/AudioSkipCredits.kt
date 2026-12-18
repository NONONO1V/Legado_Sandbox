package io.legado.app.ui.book.audio.config

import android.content.DialogInterface
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.data.entities.Book
import io.legado.app.ui.shwidget.DetailSlider
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.ui.theme.AppSpacing
import java.lang.ref.WeakReference

private const val MaxSkipSeconds = 180
private val DialogWidthRatio = 0.9f
private val DialogMaxWidth = 480.dp

/**
 * 音频片头 / 片尾跳过秒数（Compose）。
 *
 * 旧版 `dialog_audio_skip_credits.xml` 是 NestedScrollView + 两个 `DetailSeekBar`，
 * 窗口清掉了 `FLAG_DIM_BEHIND`（面板压在播放页上、不压暗正文）。Compose 版用
 * [setupFragmentDialogWindow] 的 `dimBehind = false` 保持同一观感，两个滑块换成
 * [DetailSlider]——它在松手或点加减时才回调整数，与旧 View 的回调时机一致。
 *
 * [Book] 仍通过伴生对象的弱引用传递：这里改的是播放页持有的那个实例，关窗时
 * [Book.save] 直接落库；若改成 arguments 传 Parcelable 副本，宿主对象就不会更新。
 * 进程重建后引用丢失时不再抛异常，直接关闭面板。
 */
class AudioSkipCredits() : BaseComposeDialogFragment() {

    companion object {
        private var bookRef: WeakReference<Book>? = null

        fun newInstance(book: Book): AudioSkipCredits {
            return AudioSkipCredits().apply {
                bookRef = WeakReference(book)
            }
        }
    }

    private val book: Book? get() = bookRef?.get()

    override fun onStart() {
        super.onStart()
        setupFragmentDialogWindow(dimBehind = false)
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        book?.save()
    }

    @Composable
    override fun ComposeDialogContent() {
        val target = book
        if (target == null) {
            LaunchedEffect(Unit) {
                this@AudioSkipCredits.dismissAllowingStateLoss()
            }
            return
        }

        var openSeconds by remember { mutableIntStateOf(target.getOpenCredits()) }
        var closeSeconds by remember { mutableIntStateOf(target.getCloseCredits()) }

        FragmentDialogSurface(
            onDismiss = { this@AudioSkipCredits.dismissAllowingStateLoss() },
            widthFraction = DialogWidthRatio,
            maxWidth = DialogMaxWidth,
            title = stringResource(R.string.skip_book_credits),
        ) {
            DetailSlider(
                title = stringResource(R.string.credits_open),
                value = openSeconds,
                valueRange = 0..MaxSkipSeconds,
                valueFormat = { it.toString() },
                onValueChange = {
                    openSeconds = it
                    target.setOpenCredits(it)
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(AppSpacing.md))
            DetailSlider(
                title = stringResource(R.string.credits_close),
                value = closeSeconds,
                valueRange = 0..MaxSkipSeconds,
                valueFormat = { it.toString() },
                onValueChange = {
                    closeSeconds = it
                    target.setCloseCredits(it)
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
