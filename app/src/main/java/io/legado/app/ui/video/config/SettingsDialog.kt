package io.legado.app.ui.video.config

import android.content.Context
import androidx.compose.runtime.Composable
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.ui.shwidget.setupFragmentDialogWindow

class SettingsDialog(private val context: Context, private val callBack: CallBack? = null) : BaseComposeDialogFragment() {

    override fun onStart() {
        super.onStart()
        setupFragmentDialogWindow()
    }

    @Composable
    override fun ComposeDialogContent() {
        VideoSettingsContent(
            onDismiss = { dismiss() },
        )
    }

    interface CallBack { // 可扩展的回调接口
    }
}
