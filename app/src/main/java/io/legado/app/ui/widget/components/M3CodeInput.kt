package io.legado.app.ui.widget.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.legado.app.ui.theme.AppSpacing
import kotlinx.coroutines.launch
import java.util.regex.Pattern
import kotlin.math.roundToInt

/**
 * 代码 / JSON 编辑框（Compose 原生实现）。
 *
 * 与旧 `CodeView`（继承 `AutoCompleteTextView`）的分工：**UI 从零用 Compose 写**，
 * 但**高亮规则直接复用原项目的正则定义**——`CodeViewExtensions.kt` 里的
 * `jsonPattern` / `legadoPattern` / `htmlTagPattern` 等 Pattern 与颜色映射原样传入，
 * 旧 View 页与 Compose 页共用同一份规则，两边高亮结果一致。
 *
 * 实现走 [VisualTransformation]：Compose 的文本框本体只画一个 `PasswordMask`（透明），
 * 真正显示的是我们产出的 [androidx.compose.ui.text.AnnotatedString]。
 * **不要试图叠两个 `BasicTextField`**（一个正常、一个 `Color.Unspecified` 垫底）：
 * 那样选区手柄与光标位置会和真实文本错位，滚动也不同步。
 *
 * 高亮算法沿用旧 `CodeView.highlightSyntax`：遍历 pattern→color，
 * `Matcher.find()` 取所有匹配区间逐段染前景色，后写入的颜色覆盖先写入的
 * （与旧实现 `Editable.setSpan` 的覆盖行为一致，故这里也不做顺序归一化）。
 *
 * 不做旧 `CodeView` 的自动缩进 / 关键字补全 / 错误行背景——那些是旧代码编辑器专用能力，
 * 本弹窗只做「编辑一段 JSON」。真要补，在本组件之上加。
 *
 * 右侧自带一条细滚动条（渲染同 [ScrollArea]），**可拖动**：旧 `EditTextFastScroller`
 * 的拖动定位能力保留下来，长 JSON 才不用抖着手势滚几十屏。滚动条只在内容超出时出现。
 *
 * **不要直接放进滚动表单**：内部的 `BasicTextField` 自带 `verticalScroll`，而
 * `Column(Modifier.verticalScroll())` 会以无限高度测子项，Compose 会抛
 * `IllegalStateException`（infinity maximum height constraints）。若必须放在滚动表单里，
 * 调用点要用 `Modifier.heightIn(max = …)` 夹出有界上限；外层是 `weight(1f)` /
 * `fillMaxSize()` 这类有界约束时无需处理。
 *
 * @param value 文本
 * @param onValueChange 文本变化回调
 * @param patterns 高亮规则：正则 → 前景色（ARGB Int）。取自旧项目 `CodeViewExtensions`
 * @param modifier 外部修饰符
 * @param minHeight 最小高度（dp）
 * @param enabled 是否可编辑
 * @param scrollState 滚动状态，默认内部 `remember`。调用方要**跳到某处**（如搜索命中）时传自己持有的实例
 * @param matchSpans 搜索命中区间，全部铺一层底色
 * @param activeMatchSpan 当前命中的区间，底色更深一档
 * @param revealOffset 请求把某个字符偏移滚到可见区（上三分之一处）。调用方每次换值即重新滚一次
 * @param contentPadding 文本与卡片边缘之间的留白。默认四周 8dp；整屏编辑类弹窗要让正文
 *   紧贴顶栏（与帮助弹窗同一口径）时传 `PaddingValues(start/end/bottom …)`，顶部留 0
 */
@Composable
fun M3CodeInput(
    value: String,
    onValueChange: (String) -> Unit,
    patterns: Map<Pattern, Int>,
    modifier: Modifier = Modifier,
    minHeight: Int = 200,
    enabled: Boolean = true,
    scrollState: ScrollState = rememberScrollState(),
    matchSpans: List<IntRange> = emptyList(),
    activeMatchSpan: IntRange? = null,
    revealOffset: Int? = null,
    contentPadding: PaddingValues = PaddingValues(AppSpacing.sm),
    outlined: Boolean = true,
) {
    /*
     * 文本由调用方持有（外部是唯一真相），但**选区与输入法组字必须留在本组件内**。
     *
     * 早先直接写 `TextFieldValue(value, TextRange(value.length))` 传下去：每敲一个字符，
     * 回调只把纯文本交回去，外部状态一变就触发重组，于是又一次按"光标在末尾"重建
     * ——点中间想插字，下一个字符仍落在结尾；拖选后一按键选区就没了；输入法组字
     * （拼音待选串）也会因为选区被重建成末尾而中断。表现就是「光标无法移动」。
     *
     * 现在维持一份内部 [TextFieldValue]：只有外部文本真的被整体换掉（重置、全屏编辑
     * 回传）才重建成末尾光标，其余时候只把最新选区写回自己。
     * 外部替换那一帧在组合期**只读不写**，收进内部状态放到 [SideEffect]，避免组合期回写
     * 已读状态（会多跑一轮重组，也容易写成环）。
     */
    val editorState = remember { mutableStateOf(TextFieldValue(value)) }
    val externalReplaced = editorState.value.text != value
    if (externalReplaced) {
        SideEffect {
            editorState.value = TextFieldValue(value, TextRange(value.length))
        }
    }
    M3CodeInputContent(
        value = if (externalReplaced) {
            TextFieldValue(value, TextRange(value.length))
        } else {
            editorState.value
        },
        onValueChange = {
            editorState.value = it
            onValueChange(it.text)
        },
        patterns = patterns,
        modifier = modifier,
        minHeight = minHeight,
        enabled = enabled,
        scrollState = scrollState,
        matchSpans = matchSpans,
        activeMatchSpan = activeMatchSpan,
        revealOffset = revealOffset,
        contentPadding = contentPadding,
        outlined = outlined,
    )
}

private val M3MinThumbHeight = 24.dp

/** 滚动条的触控宽度：滑块只有 4dp，留 12dp 的拖动热区 */
private val M3ScrollBarTouchWidth = 12.dp

@Composable
private fun M3CodeInputContent(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    patterns: Map<Pattern, Int>,
    modifier: Modifier,
    minHeight: Int,
    enabled: Boolean,
    onFocusChanged: (Boolean) -> Unit = {},
    scrollState: ScrollState = rememberScrollState(),
    matchSpans: List<IntRange> = emptyList(),
    activeMatchSpan: IntRange? = null,
    revealOffset: Int? = null,
    contentPadding: PaddingValues = PaddingValues(AppSpacing.sm),
    outlined: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.small
    val textStyle = MaterialTheme.typography.bodySmall.copy(
        color = colors.onSurface,
    )
    // 只按 patterns / 命中区间依赖，不按 value 依赖——文本每敲一个字符都要重算高亮
    val transformation = remember(patterns, matchSpans, activeMatchSpan) {
        M3CodeHighlightTransformation(
            patterns = patterns,
            matchSpans = matchSpans,
            activeMatchSpan = activeMatchSpan,
            matchColor = colors.primary.copy(alpha = 0.22f),
            activeMatchColor = colors.primary.copy(alpha = 0.45f),
        )
    }
    // 文本布局结果只服务「跳到某处」，塞普通持有者里：写快照状态会触发布局期的重组循环
    val layoutHolder = remember { arrayOfNulls<TextLayoutResult>(1) }
    var viewportHeightPx by remember { mutableIntStateOf(0) }

    LaunchedEffect(revealOffset) {
        val target = revealOffset ?: return@LaunchedEffect
        // 文本刚被整体换掉时本轮布局还没跑，等一帧再读 layoutResult
        withFrameNanos { }
        val layout = layoutHolder[0] ?: return@LaunchedEffect
        val offset = target.coerceIn(0, layout.layoutInput.text.length)
        val lineTop = layout.getLineTop(layout.getLineForOffset(offset))
        // 命中行停在上三分之一处，上下都留出上下文
        scrollState.animateScrollTo((lineTop - viewportHeightPx / 3f).roundToInt().coerceAtLeast(0))
    }

    // outlined=false 时去掉卡片描边与浅灰底，正文直接落在弹窗背景上（M3 原生编辑区观感）；
    // 滚动条、裁剪、padding、尺寸约束不变。默认 true 保持其它调用点外观不变。
    val containerModifier = if (outlined) {
        Modifier
            .clip(shape)
            .background(colors.surfaceContainerLow)
            .border(1.dp, colors.outlineVariant, shape)
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = minHeight.dp)
            .then(containerModifier)
            .padding(contentPadding)
            .onSizeChanged { viewportHeightPx = it.height },
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            textStyle = textStyle,
            cursorBrush = SolidColor(colors.onSurface),
            visualTransformation = transformation,
            enabled = enabled,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
            onTextLayout = { layoutHolder[0] = it },
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .onFocusChanged { onFocusChanged(it.hasFocus) },
        )
        M3CodeScrollBar(
            scrollState = scrollState,
            viewportHeightPx = viewportHeightPx,
            modifier = Modifier.align(Alignment.TopEnd),
        )
    }
}

/**
 * 代码框右侧的细滚动条。滑块高度按内容占比伸缩，拖动时按比例换算成滚动位移。
 *
 * 拖动热区 12dp、视觉滑块 4dp：热区太窄在长文本里很难按中，太宽又会抢走右侧文字的点击。
 */
@Composable
private fun M3CodeScrollBar(
    scrollState: ScrollState,
    viewportHeightPx: Int,
    modifier: Modifier = Modifier,
) {
    val maxValue = scrollState.maxValue
    if (maxValue <= 0 || viewportHeightPx <= 0) return
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val minThumbPx = with(density) { M3MinThumbHeight.toPx() }
    val thumbPx = (viewportHeightPx.toFloat() * viewportHeightPx / (viewportHeightPx + maxValue))
        .coerceIn(minThumbPx, viewportHeightPx.toFloat())
    val travelPx = (viewportHeightPx - thumbPx).coerceAtLeast(1f)
    Box(
        modifier = modifier
            .width(M3ScrollBarTouchWidth)
            .height(with(density) { viewportHeightPx.toDp() })
            .pointerInput(maxValue, travelPx) {
                detectVerticalDragGestures { change, dragAmount ->
                    change.consume()
                    // 滑块走 travelPx 对应内容走 maxValue，按比例放大拖动量
                    val delta = dragAmount * maxValue / travelPx
                    scope.launch {
                        scrollState.scrollTo(
                            (scrollState.value + delta).toInt().coerceIn(0, maxValue),
                        )
                    }
                }
            },
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset {
                    // 在 offset lambda 里读滚动值：只触发重新布局，不带着整块代码框重组
                    IntOffset(0, (travelPx * scrollState.value / maxValue).roundToInt())
                }
                .padding(end = 3.dp)
                .width(4.dp)
                .height(with(density) { thumbPx.toDp() })
                .clip(CircleShape)
                .background(colors.outlineVariant),
        )
    }
}

/**
 * 按 [patterns] 给源码上色的 [VisualTransformation]。
 *
 * [OffsetMapping] 是恒等映射：本变换**只改颜色不改文本长度**，
 * 所有高亮都是零宽的样式 Span，选区与光标偏移天然对齐。
 *
 * 搜索命中先铺背景、再染前景，两组属性互不覆盖；命中区间由调用方按同一份文本算好传入，
 * 这里不再自己扫一遍，避免与调用方的匹配结果对不上。
 */
private class M3CodeHighlightTransformation(
    private val patterns: Map<Pattern, Int>,
    private val matchSpans: List<IntRange>,
    private val activeMatchSpan: IntRange?,
    private val matchColor: Color,
    private val activeMatchColor: Color,
) : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText =
        TransformedText(highlight(text), OffsetMapping.Identity)

    private fun highlight(text: AnnotatedString): AnnotatedString = buildAnnotatedString {
        append(text)
        val length = text.length
        matchSpans.forEach { span ->
            val start = span.first.coerceIn(0, length)
            val end = (span.last + 1).coerceIn(start, length)
            if (start < end) {
                addStyle(SpanStyle(background = matchColor), start, end)
            }
        }
        activeMatchSpan?.let { span ->
            val start = span.first.coerceIn(0, length)
            val end = (span.last + 1).coerceIn(start, length)
            if (start < end) {
                addStyle(SpanStyle(background = activeMatchColor), start, end)
            }
        }
        for ((pattern, colorInt) in patterns) {
            val matcher = pattern.matcher(text.text)
            while (matcher.find()) {
                addStyle(
                    SpanStyle(color = Color(colorInt)),
                    matcher.start(),
                    matcher.end(),
                )
            }
        }
    }
}
