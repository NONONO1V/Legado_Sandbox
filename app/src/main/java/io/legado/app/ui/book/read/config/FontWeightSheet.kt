package io.legado.app.ui.book.read.config

import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import io.legado.app.R
import io.legado.app.ui.widget.components.M3Sheet
import io.legado.app.ui.theme.AppSpacing
import androidx.compose.material3.ripple
import io.legado.app.ui.theme.LocalAppFonts
import kotlin.math.roundToInt
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.Slider
import androidx.compose.material3.rememberSliderState
import androidx.compose.ui.unit.dp

/** 精细模式的字重区间（旧版 SeekBar `max = 800` + `progress = value - 100`） */
private val FineWeightRange = 100..900

/**
 * 字重面板（原 `TextFontWeightConverter` 里手搓的那个 Dialog）。
 *
 * 两种模式，模式按钮在标题行右侧切换：
 * - **粗略**（`AppConfig.textBoldMode == 0`）：`R.array.text_font_weight` 三档，存 0/1/2；
 * - **精细**（`== 1`）：正文与标题各一条 100~900 的滑条，存原始字重值。
 *
 * 精细模式依赖 `Typeface.create(family, weight, italic)`，API 28 以下不可用——是否允许切换
 * 与首次提示都在 `ReadStyleDialog` 里判（它还要写 `AppConfig`），本组件只管画与转发。
 *
 * 与旧版唯一的行为差异：滑条**松手才落值**（旧版 `onProgressChanged` 里就写配置并
 * `postEvent`，拖动中每像素都触发整页重排）。本面板其余四条滑条也是抬手落值，保持一致。
 */
@Composable
internal fun FontWeightSheet(
    fineMode: Boolean,
    coarseValue: Int,
    textWeight: Int,
    titleWeight: Int,
    onToggleMode: () -> Unit,
    onCoarseChange: (Int) -> Unit,
    onFineChange: (text: Int, title: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    M3Sheet(
        show = true,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.text_font_weight_converter),
        // 旧版标题栏右侧就是模式切换钮（文案写的是「切过去之后是什么模式」）
        endAction = {
            TextButton(onClick = onToggleMode, modifier = Modifier.height(32.dp)) {
                Text(
                    text = stringResource(
                        if (fineMode) R.string.text_bold_coarse_mode else R.string.text_bold_fine_mode,
                    ),
                )
            }
        },
    ) {
        if (fineMode) {
            FineWeightEditor(
                textWeight = textWeight,
                titleWeight = titleWeight,
                onCommit = onFineChange,
            )
        } else {
            CoarseWeightList(selected = coarseValue, onSelect = onCoarseChange)
        }
    }
}

/** 粗略模式：三行等宽文字，选中项染强调色（旧版是三个 16sp TextView，选中换色） */
@Composable
private fun CoarseWeightList(selected: Int, onSelect: (Int) -> Unit) {
    val labels = LocalContext.current.resources.getStringArray(R.array.text_font_weight)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
    ) {
        // 用索引循环而不是 forEachIndexed：lambda 里要调 @Composable，索引循环不用操心内联
        for (index in labels.indices) {
            CoarseWeightRow(
                label = labels[index],
                selected = index == selected,
                onClick = { onSelect(index) },
            )
        }
    }
}

@Composable
private fun CoarseWeightRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text = label,
        style = MaterialTheme.typography.bodyLarge.copy(
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            fontFamily = LocalAppFonts.current.body,
        ),
        maxLines = 1,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = null,
                indication = ripple(color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface),
                onClick = onClick,
            )
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
    )
}

/** 精细模式：正文、标题两块，各含数值、字重名、滑条与「细 / 粗」两端标注 */
@Composable
private fun FineWeightEditor(
    textWeight: Int,
    titleWeight: Int,
    onCommit: (text: Int, title: Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.xl),
    ) {
        WeightEditor(
            label = stringResource(R.string.text_bold_content),
            value = textWeight,
            onCommit = { onCommit(it, titleWeight) },
        )
        Spacer(modifier = Modifier.height(AppSpacing.lg))
        WeightEditor(
            label = stringResource(R.string.text_bold_title),
            value = titleWeight,
            onCommit = { onCommit(textWeight, it) },
        )
    }
}

/**
 * 单条字重滑条：拖动中只改本地草稿（数值与字重名跟着手指走），松手才回调。
 *
 * 草稿在 [LaunchedEffect] 里跟随外部值——外部改了同一项（或在粗略/精细之间来回切）能拉回来。
 */
@Composable
private fun WeightEditor(
    label: String,
    value: Int,
    onCommit: (Int) -> Unit,
) {
    val fonts = LocalAppFonts.current
    val names = LocalContext.current.resources.getStringArray(R.array.text_font_weight_fine)
    var draft by remember { mutableFloatStateOf(value.coerceIn(FineWeightRange).toFloat()) }
    LaunchedEffect(value) {
        draft = value.coerceIn(FineWeightRange).toFloat()
    }
    val shown = draft.roundToInt()
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.primary, fontFamily = fonts.body),
            maxLines = 1,
            modifier = Modifier.padding(bottom = AppSpacing.sm),
        )
        Text(
            text = shown.toString(),
            // 旧版是 gravity=center 的 18sp 数值；BasicText 没有 gravity，靠 textAlign + 满宽达到同样效果
            style = MaterialTheme.typography.titleMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = fonts.mono,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = fontWeightName(shown, names),
            style = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = fonts.body,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
            modifier = Modifier.fillMaxWidth(),
        )
        val sliderState = rememberSliderState(
            value = draft,
            steps = FineWeightRange.last - FineWeightRange.first - 1,
            trackRange = FineWeightRange.first.toFloat()..FineWeightRange.last.toFloat(),
        )
        sliderState.value = draft
        Slider(
            state = sliderState,
            onValueChange = {
                sliderState.value = it
                draft = it
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = AppSpacing.sm),
            onValueChangeFinished = { onCommit(draft.roundToInt()) },
        )
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.text_bold_thin),
                style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = fonts.body),
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(R.string.text_bold_bold),
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = fonts.body,
                    textAlign = TextAlign.End,
                ),
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** 把 100~900 映射到 `R.array.text_font_weight_fine` 的八档名称（旧版同款区间） */
internal fun fontWeightName(value: Int, names: Array<String>): String = when {
    value <= 150 -> names.getOrElse(0) { "" }
    value <= 250 -> names.getOrElse(1) { "" }
    value <= 350 -> names.getOrElse(2) { "" }
    value <= 450 -> names.getOrElse(3) { "" }
    value <= 550 -> names.getOrElse(4) { "" }
    value <= 650 -> names.getOrElse(5) { "" }
    value <= 750 -> names.getOrElse(6) { "" }
    else -> names.getOrElse(7) { "" }
}

/** 粗略 → 精细：0 正常 → 400、1 粗体 → 700、2 细体 → 300 */
internal fun coarseToFineWeight(value: Int): Int = when (value) {
    1 -> 700
    2 -> 300
    else -> 400
}

/** 精细 → 粗略：≥600 记粗体、≤350 记细体、其余正常 */
internal fun fineToCoarseWeight(value: Int): Int = when {
    value >= 600 -> 1
    value <= 350 -> 2
    else -> 0
}
