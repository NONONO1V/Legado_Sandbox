package io.legado.app.help.tts

import io.legado.app.constant.AppPattern

internal fun isReadAloudSynthesisTextSilent(text: String): Boolean {
    return text.isBlank() || text.matches(AppPattern.notReadAloudRegex)
}
