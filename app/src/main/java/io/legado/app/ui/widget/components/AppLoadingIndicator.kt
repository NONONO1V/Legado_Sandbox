package io.legado.app.ui.widget.components

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import io.legado.app.ui.theme.LegadoTheme

/**
 * 统一的加载指示器：M3 1.5.0 Expressive 原生 [LoadingIndicator]（形变波浪动画）。
 *
 * 替代 [androidx.compose.material3.CircularProgressIndicator]：
 * - 默认 48dp 容器内绘制 38dp 形变指示器，宿主可用 `Modifier.size(...)` 缩放
 * - 颜色默认取 `colorScheme.primary`（与 `LoadingIndicatorDefaults.indicatorColor` 同值）
 * - 内部吸收 `ExperimentalMaterial3ExpressiveApi` 的 OptIn，调用方无需逐文件声明
 *
 * 注意：`CircularProgressIndicator` 是确定进度环（`progress` 参数表示 0..1 进度）。
 * 带真实进度的场景（下载、导出）不要换成本组件，应保留进度环或改用
 * `LinearProgressIndicator(progress = { ... })`；本组件只用于不确定进度的加载态。
 *
 * @param modifier Modifier；用 `Modifier.size(...)` 控制显示尺寸
 * @param color 指示器颜色，默认 `MaterialTheme.colorScheme.primary`
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppLoadingIndicator(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    LoadingIndicator(
        modifier = modifier,
        color = color,
    )
}

// ── 预览（§10.1 强制）────────────────────────────────────────

@Preview(showBackground = true)
@Composable
private fun AppLoadingIndicatorPreview() {
    LegadoTheme {
        AppLoadingIndicator()
    }
}
