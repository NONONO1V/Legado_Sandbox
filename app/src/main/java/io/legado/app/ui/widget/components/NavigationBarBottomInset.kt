package io.legado.app.ui.widget.components

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 底部导航条高度。用于在滚动容器 `contentPadding` 中补底部 inset，
 * 使内容铺满系统栏、最后一项可滚动到导航条上方完整可点。
 * 详见 compose/migration-review.md §14.3。
 */
val navigationBarBottomInset: Dp
    @Composable
    get() {
        val density = LocalDensity.current
        val px = WindowInsets.navigationBars.getBottom(density)
        return (px / density.density).dp
    }
