package io.legado.app.ui.debug

import androidx.compose.runtime.Composable
import io.legado.app.base.BaseComposeActivity

class PingTestActivity : BaseComposeActivity() {

    @Composable
    override fun ComposeContent() {
        PingTestScreen(onBackClick = { finish() })
    }
}
