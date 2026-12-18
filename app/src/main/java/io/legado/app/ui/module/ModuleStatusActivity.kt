package io.legado.app.ui.module

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import io.legado.app.ui.theme.initLegadoComposeTheme
import io.legado.app.ui.theme.setLegadoContent

class ModuleStatusActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        initLegadoComposeTheme()
        super.onCreate(savedInstanceState)
        setLegadoContent {
            ModuleStatusScreen(onBackClick = { finish() })
        }
    }
}
