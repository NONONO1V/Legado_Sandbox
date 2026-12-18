package io.legado.app.ui.book.read.config.highlight

import androidx.compose.foundation.layout.heightIn

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.widget.components.ScrollArea
import io.legado.app.ui.theme.AppSpacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.Slider

/** 外扩策略的展示顺序，索引即 [HighlightRule] 的 `BLEED_*` 取值：文案 + 说明 */
private val BleedModeRes = listOf(
    R.string.highlight_rule_np_bleed_strict to R.string.highlight_rule_np_bleed_strict_hint,
    R.string.highlight_rule_np_bleed_smart to R.string.highlight_rule_np_bleed_smart_hint,
    R.string.highlight_rule_np_bleed_force to R.string.highlight_rule_np_bleed_force_hint,
)

/**
 * 九宫格调整弹窗。
 *
 * 旧版是程序化拼的 `LinearLayout` + 自绘 `NineSlicePreviewView` 塞进
 * `android.app.AlertDialog`：四条比例滑条靠 `HashMap<String, SeekBar>` 互查上限，
 * 重置时还得用一个 `resetting` 标志跳过「相加不超过 100%」的压回——因为 `SeekBar`
 * 自管状态，改 progress 会再触发一遍监听。本版换成受控的滑块：状态一份、
 * 滑条只是它的投影，压回变成 `onValueChange` 里的 `coerceAtMost`，那句 `resetting`
 * 补丁自然消失。
 *
 * 其余语义逐条保留：
 * - 四条分割比例含义与 `.9.png` 拉伸标记一致，左右相加、上下相加不超过 100%；
 * - 外扩策略「严格 / 智能 / 强制」用 −/+ 循环切换，切换时同步刷新下方说明；
 * - 四边间距 em 可调，正数外撑、负数内收，与策略外扩量叠加；
 * - 「重置」只回退本弹窗内的取值，仍需点确定才写回规则。
 */
@Composable
internal fun NineSliceAdjustDialog(
    rule: HighlightRule,
    onDismiss: () -> Unit,
    onConfirm: (HighlightRule) -> Unit,
) {
    // 弹窗内的草稿值：确认前一律不写回规则
    var npLeft by rememberSaveable { mutableStateOf(rule.npLeft.coerceIn(0f, 1f)) }
    var npTop by rememberSaveable { mutableStateOf(rule.npTop.coerceIn(0f, 1f)) }
    var npRight by rememberSaveable { mutableStateOf(rule.npRight.coerceIn(0f, 1f)) }
    var npBottom by rememberSaveable { mutableStateOf(rule.npBottom.coerceIn(0f, 1f)) }
    var bleedMode by rememberSaveable {
        mutableIntStateOf(HighlightRule.resolvedBleedMode(rule.bgBleedMode))
    }
    var spacingLeft by rememberSaveable { mutableStateOf(rule.bgSpacingLeft) }
    var spacingRight by rememberSaveable { mutableStateOf(rule.bgSpacingRight) }
    var spacingTop by rememberSaveable { mutableStateOf(rule.bgSpacingTop) }
    var spacingBottom by rememberSaveable { mutableStateOf(rule.bgSpacingBottom) }

    val bitmap by produceState<Bitmap?>(initialValue = null, rule.bgImage) {
        value = rule.bgImage
            ?.takeIf { it.isNotBlank() }
            ?.let { path ->
                withContext(Dispatchers.IO.limitedParallelism(1)) {
                    HighlightRuleBackgroundManager.getBitmap(path)
                }
            }
    }

    fun applyDefaults() {
        npLeft = HighlightRuleStore.DEFAULT_NP_RATIO
        npTop = HighlightRuleStore.DEFAULT_NP_RATIO
        npRight = HighlightRuleStore.DEFAULT_NP_RATIO
        npBottom = HighlightRuleStore.DEFAULT_NP_RATIO
        bleedMode = HighlightRule.BLEED_SMART
        spacingLeft = 0f
        spacingRight = 0f
        spacingTop = 0f
        spacingBottom = 0f
    }

    AlertDialog(
    onDismissRequest = onDismiss,
    title = {
        Text(text = stringResource(R.string.highlight_rule_np_title), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {

                ScrollArea(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    // 滚动条贴本容器右缘 3dp，而容器在面板 16dp 内边距里：外推 16dp 才是面板边缘。
                    // 推到面板边缘后拖柄不再落在内容区，右侧「+」按钮与百分比数值无需再让位
                    scrollbarOutset = AppSpacing.lg,
                ) {
                    NineSlicePreview(
                        bitmap = bitmap,
                        npLeft = npLeft,
                        npTop = npTop,
                        npRight = npRight,
                        npBottom = npBottom,
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.sm))
                    Text(
                        text = stringResource(R.string.highlight_rule_np_split_tip),
                        style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    RatioSliderRow(
                        label = stringResource(R.string.highlight_rule_edge_left),
                        value = npLeft,
                        // 左右相加不超过 100%：对侧已占多少，本侧上限就是剩下的部分
                        onValueChange = { npLeft = it.coerceAtMost(1f - npRight) },
                        onStep = { delta -> npLeft = (npLeft + delta).coerceIn(0f, 1f - npRight) },
                    )
                    RatioSliderRow(
                        label = stringResource(R.string.highlight_rule_edge_right),
                        value = npRight,
                        onValueChange = { npRight = it.coerceAtMost(1f - npLeft) },
                        onStep = { delta -> npRight = (npRight + delta).coerceIn(0f, 1f - npLeft) },
                    )
                    RatioSliderRow(
                        label = stringResource(R.string.highlight_rule_edge_top),
                        value = npTop,
                        onValueChange = { npTop = it.coerceAtMost(1f - npBottom) },
                        onStep = { delta -> npTop = (npTop + delta).coerceIn(0f, 1f - npBottom) },
                    )
                    RatioSliderRow(
                        label = stringResource(R.string.highlight_rule_edge_bottom),
                        value = npBottom,
                        onValueChange = { npBottom = it.coerceAtMost(1f - npTop) },
                        onStep = { delta -> npBottom = (npBottom + delta).coerceIn(0f, 1f - npTop) },
                    )

                    Spacer(modifier = Modifier.height(AppSpacing.sm))
                    BleedStrategyRow(
                        mode = bleedMode,
                        onModeChange = { bleedMode = it },
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.xs))
                    Text(
                        text = stringResource(BleedModeRes[bleedMode.coerceIn(0, 2)].second),
                        style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Spacer(modifier = Modifier.height(AppSpacing.sm))
                    Text(
                        text = stringResource(R.string.highlight_rule_np_spacing_tip),
                        style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    EmSliderRow(
                        label = stringResource(R.string.highlight_rule_np_spacing_left),
                        value = spacingLeft,
                        range = HighlightRuleStore.MIN_BG_SPACING_H..HighlightRuleStore.MAX_BG_SPACING_H,
                        onValueChange = { spacingLeft = it },
                    )
                    EmSliderRow(
                        label = stringResource(R.string.highlight_rule_np_spacing_right),
                        value = spacingRight,
                        range = HighlightRuleStore.MIN_BG_SPACING_H..HighlightRuleStore.MAX_BG_SPACING_H,
                        onValueChange = { spacingRight = it },
                    )
                    EmSliderRow(
                        label = stringResource(R.string.highlight_rule_np_spacing_top),
                        value = spacingTop,
                        range = HighlightRuleStore.MIN_BG_SPACING_V..HighlightRuleStore.MAX_BG_SPACING_V,
                        onValueChange = { spacingTop = it },
                    )
                    EmSliderRow(
                        label = stringResource(R.string.highlight_rule_np_spacing_bottom),
                        value = spacingBottom,
                        range = HighlightRuleStore.MIN_BG_SPACING_V..HighlightRuleStore.MAX_BG_SPACING_V,
                        onValueChange = { spacingBottom = it },
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.sm))
                }
    },
    dismissButton = {
        TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.cancel)) }
    },
    confirmButton = {
        Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { applyDefaults() }) { Text(text = stringResource(R.string.reset)) }
                Button(onClick = {
                            onConfirm(
                                rule.copy(
                                    npLeft = npLeft,
                                    npTop = npTop,
                                    npRight = npRight,
                                    npBottom = npBottom,
                                    bgBleedMode = bleedMode,
                                    bgSpacingLeft = spacingLeft,
                                    bgSpacingRight = spacingRight,
                                    bgSpacingTop = spacingTop,
                                    bgSpacingBottom = spacingBottom,
                                    // 四边间距已是唯一来源，旧字段清零，免得下次加载又当成「未设置」再迁移
                                    bgSpacingH = 0f,
                                    bgSpacingV = 0f,
                                ),
                            )
                        }) { Text(text = stringResource(R.string.confirm)) }
            }
    },
)
}

/** 预览：居中显示背景图并叠加四条分割线，线随滑条实时移动 */
@Composable
private fun NineSlicePreview(
    bitmap: Bitmap?,
    npLeft: Float,
    npTop: Float,
    npRight: Float,
    npBottom: Float,
) {
    val gridColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    val lineColor = MaterialTheme.colorScheme.error
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(200.dp)
            .padding(bottom = AppSpacing.sm),
    ) {
        drawRect(color = gridColor)
        val image = bitmap ?: return@Canvas
        val cw = size.width
        val ch = size.height
        if (cw <= 0f || ch <= 0f) return@Canvas
        val aspect = image.width.toFloat() / image.height
        val drawWidth: Float
        val drawHeight: Float
        val originX: Float
        val originY: Float
        if (aspect > cw / ch) {
            drawWidth = cw
            drawHeight = cw / aspect
            originX = 0f
            originY = (ch - drawHeight) / 2f
        } else {
            drawHeight = ch
            drawWidth = ch * aspect
            originX = (cw - drawWidth) / 2f
            originY = 0f
        }
        drawImage(
            image = image.asImageBitmap(),
            dstOffset = IntOffset(originX.roundToInt(), originY.roundToInt()),
            dstSize = IntSize(drawWidth.roundToInt(), drawHeight.roundToInt()),
        )
        val stroke = 2.dp.toPx()
        fun verticalLine(x: Float) = drawLine(
            color = lineColor,
            start = Offset(x, originY),
            end = Offset(x, originY + drawHeight),
            strokeWidth = stroke,
        )
        fun horizontalLine(y: Float) = drawLine(
            color = lineColor,
            start = Offset(originX, y),
            end = Offset(originX + drawWidth, y),
            strokeWidth = stroke,
        )
        verticalLine(originX + drawWidth * npLeft)
        verticalLine(originX + drawWidth * (1f - npRight))
        horizontalLine(originY + drawHeight * npTop)
        horizontalLine(originY + drawHeight * (1f - npBottom))
    }
}

/** 分割比例行：标签 + −/+ 夹滑条 + 百分比文本 */
@Composable
private fun RatioSliderRow(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    onStep: (Float) -> Unit,
) {
    SliderRowShell(
        label = label,
        valueText = "${(value * 100).roundToInt()}%",
        onMinus = { onStep(-0.01f) },
        onPlus = { onStep(0.01f) },
    ) {
        Slider(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f),
            valueRange = 0f..1f,
        )
    }
}

/** 间距行：标签 + −/+ 夹滑条 + em 文本，一格 0.01em */
@Composable
private fun EmSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    fun quantize(raw: Float) = (raw * 100f).roundToInt() / 100f
    val step = (range.endInclusive - range.start) / 100f
    SliderRowShell(
        label = label,
        valueText = formatEm(value),
        onMinus = { onValueChange(quantize(value - step).coerceIn(range.start, range.endInclusive)) },
        onPlus = { onValueChange(quantize(value + step).coerceIn(range.start, range.endInclusive)) },
    ) {
        Slider(
            value = value,
            onValueChange = { onValueChange(quantize(it)) },
            modifier = Modifier.weight(1f),
            valueRange = range,
        )
    }
}

/** 三行滑条共用的外壳：左标签定宽 60dp，右数值定宽 48dp */
@Composable
private fun SliderRowShell(
    label: String,
    valueText: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    slider: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = AppSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
            modifier = Modifier.width(60.dp),
        )
        StepButton(text = "−", onClick = onMinus)
        slider()
        StepButton(text = "+", onClick = onPlus)
        Text(
            text = valueText,
            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface).copy(textAlign = TextAlign.Center),
            modifier = Modifier.width(48.dp),
        )
    }
}

@Composable
private fun StepButton(text: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.height(32.dp)) { Text(text = text) }
}

/** 外扩策略行：−/+ 循环切换三档 */
@Composable
private fun BleedStrategyRow(mode: Int, onModeChange: (Int) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = AppSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.highlight_rule_np_bleed_label),
            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
            modifier = Modifier.width(60.dp),
        )
        StepButton(
            text = "−",
            onClick = { onModeChange((mode - 1 + BleedModeRes.size) % BleedModeRes.size) },
        )
        Text(
            text = stringResource(BleedModeRes[mode.coerceIn(0, 2)].first),
            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface).copy(textAlign = TextAlign.Center),
            modifier = Modifier.weight(1f),
        )
        StepButton(
            text = "+",
            onClick = { onModeChange((mode + 1) % BleedModeRes.size) },
        )
    }
}
