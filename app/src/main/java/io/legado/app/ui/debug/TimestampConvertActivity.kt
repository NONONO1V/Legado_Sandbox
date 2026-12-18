package io.legado.app.ui.debug

import androidx.compose.runtime.Composable
import io.legado.app.base.BaseComposeActivity

class TimestampConvertActivity : BaseComposeActivity() {

    @Composable
    override fun ComposeContent() {
        TimestampConvertScreen(onBackClick = { finish() })
    }
}
