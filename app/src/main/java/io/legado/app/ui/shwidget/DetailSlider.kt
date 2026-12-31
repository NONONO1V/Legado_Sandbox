package io.legado.app.ui.shwidget

import androidx.compose.material3.MaterialTheme

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.theme.MsIcons
import kotlin.math.roundToInt
import androidx.compose.material3.Slider
import androidx.compose.material3.rememberSliderState

/** 标题列与值列都固定宽，中间滑块吃掉剩余宽度——与旧版 `view_detail_seek_bar.xml` 一致 */
private val SliderTitleWidth = 60.dp

/** 加减按钮的可点区域：图标只有 16dp，不撑开的话很难点中 */
private val SliderStepTouchSize = 32.dp

/**
 * 滑块行的高度。旧版 `DetailSeekBar` 的 seekbar 只有 25dp，几十行连排也不占地方；
 * 滑块默认 48dp（无障碍最小触控尺寸），照默认走会让设置弹窗凭空高出一大截，
 * 所以这里显式压到 32dp——仍能容纳 20dp 的滑块本体，也够手指点中。
 */
private val SliderRowHeight = 32.dp

/**
 * 带标题、当前值和加减按钮的滑块行，取代 `DetailSeekBar`。
 *
 * 复刻旧控件的**回调时机**而不是只看外观：拖动过程只更新本地草稿值（滑块的
 * `onValueChange`），松手才把整数结果交给 [onValueChange]（对应旧版
 * `SeekBarChangeListener.onStopTrackingTouch`）。阅读页这几个滑块每动一下都会
 * `postEvent(UP_CONFIG)` 触发整页重排，拖动中落值会卡。
 *
 * 加减按钮是离散操作，按下即落值，与旧版 `ivSeekPlus/ivSeekReduce` 一致。
 *
 * @param value 外部当前值；变化时会同步回草稿值（比如别处改了同一个配置）
 * @param valueRange 整数取值区间，含端点
 * @param valueFormat 把进度换算成展示文本（旧版的 `DetailSeekBar.valueFormat`）
 * @param onValueChange 松手或点加减后回调，参数是整数进度
 */
@Composable
fun DetailSlider(
    title: String,
    value: Int,
    valueRange: IntRange,
    valueFormat: (Int) -> String,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val first = valueRange.first.toFloat()
    val last = valueRange.last.toFloat()
    var draft by remember { mutableFloatStateOf(value.coerceIn(valueRange).toFloat()) }
    // 外部值变了（别的弹窗改了同一项、或首次组合）就把草稿拉回来。
    // 拖动中本组件自己不回调，所以不会出现「拖到一半被外部值拽回去」。
    LaunchedEffect(value) {
        draft = value.coerceIn(valueRange).toFloat()
    }

    fun commit(candidate: Float) {
        val snapped = candidate.roundToInt().coerceIn(valueRange)
        draft = snapped.toFloat()
        if (snapped != value) {
            onValueChange(snapped)
        }
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onBackground, fontFamily = LocalAppFonts.current.body),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(SliderTitleWidth),
        )
        StepButton(
            icon = MsIcons.Remove,
            size = SliderStepTouchSize,
            bordered = false,
            enabled = draft > first,
            onClick = { commit(draft - 1) },
        )
        key(first, last) {
            val sliderState = rememberSliderState(
                value = draft,
                // 整数吸附：stepSize = 区间跨度 / (steps + 1)，要 stepSize == 1 就得 steps = 跨度 - 1
                steps = (valueRange.last - valueRange.first - 1).coerceAtLeast(0),
                trackRange = first..last,
            )
            sliderState.value = draft
            Slider(
                state = sliderState,
                onValueChange = {
                    sliderState.value = it
                    draft = it
                },
                onValueChangeFinished = { commit(draft) },
                modifier = Modifier.weight(1f),
            )
        }
        StepButton(
            icon = MsIcons.Add,
            size = SliderStepTouchSize,
            bordered = false,
            enabled = draft < last,
            onClick = { commit(draft + 1) },
        )
        Text(
            text = valueFormat(draft.roundToInt()),
            // 值右对齐：旧版是 gravity=right 的 60dp 固定列
            style = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onBackground,
                fontFamily = LocalAppFonts.current.body,
                textAlign = TextAlign.End,
            ),
            maxLines = 1,
            modifier = Modifier.width(SliderTitleWidth),
        )
    }
}
