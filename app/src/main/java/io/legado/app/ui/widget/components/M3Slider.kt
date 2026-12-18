package io.legado.app.ui.widget.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.legado.app.ui.theme.AppSpacing
import kotlin.math.roundToInt

/** 把值吸附到最近的步进点；steps<=0 时不吸附 */
private fun m3SnapToSteps(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
): Float {
    val v = value.coerceIn(range.start, range.endInclusive)
    if (steps <= 0) return v
    val stepSize = (range.endInclusive - range.start) / (steps + 1)
    val snapped = range.start + ((v - range.start) / stepSize).roundToInt() * stepSize
    return snapped.coerceIn(range.start, range.endInclusive)
}

/**
 * 竖向滑块：阅读页亮度条专用（M3 公开 [androidx.compose.material3.Slider] 无稳定竖向 API，
 * 1.4.0 的 VerticalSlider 是 internal，因此保留 foundation 自绘手势）。
 *
 * 外观严格对齐 M3 1.4.0 原生 Slider 的 Expressive token：轨道 16dp（未选段 secondaryContainer /
 * 已选段 primary）、4×44dp 圆角胶囊拇指（实心 primary、无描边）。横轴分支仅对称保留，当前仅竖轴在用。
 * 触摸逻辑自绘（foundation 手势）：点轨道任意处即跳到该值，按住拖动连续跟随。
 *
 * ## 为什么有竖轴，而不是「横幅旋转 90°」
 *
 * 阅读页的亮度条是竖的。用 `graphicsLayer { rotationZ = -90f }` 把横滑块转过来看似省事，
 * 但**旋转不改变布局**：要让转完的轨道够长，旋转前的宽度就得等于可用高度，而
 * `Modifier.width(可用高度)` 会被上层约束（竖条宽 48dp）按 `enforceIncoming` 夹回 48dp——
 * 结果轨道永远只有 48dp 长，缩在竖条中间跟滑块脱节。所以竖轴直接按竖着排：
 * 轨道 `fillMaxHeight`、已选段 `fillMaxHeight(fraction)` 贴底、滑块沿 y 轴偏移。
 *
 * @param value 当前值
 * @param onValueChange 值变化回调，拖动过程中持续触发
 * @param valueRange 取值区间，默认 0f..1f
 * @param steps 离散档数：0 = 连续；>0 = 在区间内平分 steps+1 个刻度点并吸附
 * @param enabled false 时不响应触摸并整体变淡
 * @param orientation 方向，默认横轴
 * @param touchThickness 短边厚度：横滑块的行高、竖滑块的列宽。默认 48dp（无障碍最小触控
 *   尺寸）。**只能靠这个参数改**——它在内部走 `modifier.then(crossAxis)`，链式顺序上
 *   排在调用方 modifier 之后，所以从外部传 `Modifier.height()` 盖不掉。需要紧凑排布
 *   （如设置弹窗里连排十几行滑块）时把它调小
 * @param onValueChangeFinished 松手（一次拖动结束）时回调，null 不回调。用来做「拖动中只预览、
 *   松手才落库」的场景（亮度写偏好、章节跳转确认），拖动过程仍持续走 [onValueChange]
 */
@Composable
fun M3Slider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    enabled: Boolean = true,
    orientation: M3SliderOrientation = M3SliderOrientation.Horizontal,
    touchThickness: Dp = AppSpacing.listItemMinHeight,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    // 对齐 M3 1.4.0 SliderTokens：轨道 16dp、拇指 4×44dp 圆角胶囊（实心 primary、无描边）
    val trackThickness = 16.dp
    val thumbWidth = 4.dp
    val thumbHeight = 44.dp
    val span = (valueRange.endInclusive - valueRange.start).takeIf { it > 0f } ?: 1f
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)

    // 短边（触控厚度）：横滑块限高、竖滑块限宽，长边交给调用方的 modifier 撑开
    val crossAxis = when (orientation) {
        M3SliderOrientation.Horizontal -> Modifier.height(touchThickness)
        M3SliderOrientation.Vertical -> Modifier.width(touchThickness)
    }

    BoxWithConstraints(
        modifier = modifier
            .then(crossAxis)
            .alpha(if (enabled) 1f else 0.4f)
            .pointerInput(enabled, valueRange, steps, orientation) {
                if (!enabled) return@pointerInput
                // 触摸点 → 0..1 进度。竖轴顶部是最大值，所以 y 要反过来
                fun progressOf(position: Offset): Float = when (orientation) {
                    M3SliderOrientation.Horizontal ->
                        (position.x / size.width.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                    M3SliderOrientation.Vertical ->
                        (1f - position.y / size.height.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                }

                fun report(position: Offset) {
                    onValueChange(
                        m3SnapToSteps(
                            valueRange.start + progressOf(position) * (valueRange.endInclusive - valueRange.start),
                            valueRange,
                            steps,
                        ),
                    )
                }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    report(down.position)
                    drag(down.id) { change -> report(change.position) }
                    // drag 返回即抬手：这里才是「拖动结束」，不是 onValueChange 的每一次回调
                    onValueChangeFinished?.invoke()
                }
            },
    ) {
        when (orientation) {
            M3SliderOrientation.Horizontal -> {
                val trackWidthDp = maxWidth
                // 轨道（未选段）：M3 InactiveTrackColor = secondaryContainer
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(trackThickness)
                        .background(colors.secondaryContainer, CircleShape)
                        .align(Alignment.Center),
                )
                // 已选段：M3 ActiveTrackColor = primary
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .height(trackThickness)
                        .background(colors.primary, CircleShape)
                        .align(Alignment.CenterStart),
                )
                // 拇指：4×44dp 圆角胶囊、实心 primary；圆心落在 fraction 处，两侧不越出轨道
                val maxThumbLeft = (trackWidthDp.value - thumbWidth.value).coerceAtLeast(0f)
                val thumbLeft = (fraction * trackWidthDp.value - thumbWidth.value / 2f)
                    .coerceIn(0f, maxThumbLeft)
                Box(
                    modifier = Modifier
                        .offset(x = thumbLeft.dp)
                        .size(width = thumbWidth, height = thumbHeight)
                        .background(colors.primary, CircleShape)
                        .align(Alignment.CenterStart),
                )
            }
            M3SliderOrientation.Vertical -> {
                val trackHeightDp = maxHeight
                // 轨道：竖着铺满可用高度；未选段 secondaryContainer（M3 InactiveTrackColor）
                Box(
                    modifier = Modifier
                        .width(trackThickness)
                        .fillMaxHeight()
                        .background(colors.secondaryContainer, CircleShape)
                        .align(Alignment.Center),
                )
                // 已选段：从底部往上长，primary（M3 ActiveTrackColor）
                Box(
                    modifier = Modifier
                        .width(trackThickness)
                        .fillMaxHeight(fraction)
                        .background(colors.primary, CircleShape)
                        .align(Alignment.BottomCenter),
                )
                // 拇指：竖向 M3 是 44dp 宽×4dp 高胶囊、实心 primary；圆心落在 fraction 处。
                // 沿轨道方向（y）的尺寸是 thumbWidth(4dp)，clamp 边界按它算，别用 thumbHeight
                val maxThumbBottom = (trackHeightDp.value - thumbWidth.value).coerceAtLeast(0f)
                val thumbBottom = (fraction * trackHeightDp.value - thumbWidth.value / 2f)
                    .coerceIn(0f, maxThumbBottom)
                // offset 的 y 轴向下为正；从底部对齐往上推，所以要取负
                Box(
                    modifier = Modifier
                        .offset(y = (-thumbBottom).dp)
                        .size(width = thumbHeight, height = thumbWidth)
                        .background(colors.primary, CircleShape)
                        .align(Alignment.BottomCenter),
                )
            }
        }
    }
}
