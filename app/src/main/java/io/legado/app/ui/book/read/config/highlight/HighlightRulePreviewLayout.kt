package io.legado.app.ui.book.read.config.highlight

import android.graphics.Typeface
import android.text.TextPaint
import io.legado.app.ui.book.read.page.provider.HighlightFontCache
import io.legado.app.utils.dpToPx
import java.text.BreakIterator
import kotlin.math.ceil

/**
 * 预览的排版结果。
 *
 * 预览里有命中字距/行距，它们会改变断行位置，所以必须**先按可用宽度断一次行**再绘制。
 * 这一步从原来的 `TextView.onMeasure` 里搬出来，变成纯计算：给宽度、字号、字型，
 * 还一份行与段的几何，Compose 侧只负责画。
 */
internal data class PreviewLayout(
    val lines: List<PreviewLine>,
    /** 内容总高（px），含最后一行的下留白，不含尾部行距 */
    val height: Float,
)

internal data class PreviewLine(
    val runs: List<PreviewRun>,
    /** 行盒上边（px，相对预览内容顶部） */
    val top: Float,
    /** 文字基线（px，相对预览内容顶部） */
    val baseline: Float,
    /** 行盒下边（含命中行下留白与装饰线占位） */
    val bottom: Float,
    /** 该行是否含命中段：命中行行距与下划线占位只在命中行生效 */
    val matched: Boolean,
)

internal data class PreviewRun(
    /** 本段文字（不跨行） */
    val text: String,
    /** 文字左边界（px，已含命中左留白，与背景色块的左边界同值） */
    val x: Float,
    /** 文字宽（px，不含命中留白） */
    val width: Float,
    val matched: Boolean,
    /** 段前一字符为空白时的宽（px），供九宫格智能策略借用 */
    val leftBlank: Float,
    /** 段后一字符为空白时的宽（px） */
    val rightBlank: Float,
    /** 该段的字形上界（相对基线，负值），装饰线与方框按它定位 */
    val ascent: Float,
    /** 该段的字形下界（相对基线，正值） */
    val descent: Float,
    /** 该段的字体行盒上界（相对基线，比 [ascent] 更外扩，含字体自带行距） */
    val fontTop: Float,
    /** 该段的字体行盒下界（相对基线） */
    val fontBottom: Float,
)

/**
 * 按规则与可用宽度算出预览的行与段。
 *
 * 断行口径与阅读页一致：命中段的左右留白算进占位宽度，命中行额外加行距；
 * 宽度不够时先按词边界回退，极窄时退到单个字形并把留白等比压缩，
 * 保证「至少一个完整字形可见」。
 *
 * @param defaultTextColor 规则未指定字色时的文字颜色
 * @param baseTypeface 未指定规则字体时的字型（界面正文）
 * @param textSizePx 预览字号（px）
 * @param width 可用宽（px）
 * @param lineSpacingExtra 行与行之间的额外间距（px），对应旧 `TextView.setLineSpacing` 的 add
 * @param maxLines 最多排几行，超出时末行收尾并补省略号；`Int.MAX_VALUE` 表示不截
 */
internal fun buildPreviewLayout(
    rule: HighlightRule,
    style: HighlightRuleStyle,
    defaultTextColor: Int,
    baseTypeface: Typeface,
    textSizePx: Float,
    width: Float,
    lineSpacingExtra: Float,
    maxLines: Int = Int.MAX_VALUE,
): PreviewLayout {
    val text = rule.normalizedSampleText()
    if (text.isEmpty()) return PreviewLayout(emptyList(), 0f)

    val styledTypeface = if (style.font.isNotBlank()) {
        HighlightFontCache.getTypefaceFor(style.font, baseTypeface) ?: baseTypeface
    } else {
        baseTypeface
    }
    val basePaint = TextPaint().apply {
        isAntiAlias = true
        textSize = textSizePx
        typeface = baseTypeface
        color = defaultTextColor
    }
    val matchPaint = TextPaint(basePaint).apply { typeface = styledTypeface }
    val availableWidth = width.coerceAtLeast(1f)

    val characters = BreakIterator.getCharacterInstance().apply { setText(text) }
    val words = BreakIterator.getLineInstance().apply { setText(text) }

    val lines = ArrayList<PreviewLine>(8)
    val runs = ArrayList<PreviewRun>(4)
    var lineTop = 0f
    var usedWidth = 0f
    var lineMatched = false

    fun flushLine() {
        // 行盒取字体 metrics 的 top/bottom（含字体自带行距），不用字形界：
        // 字形界只到 ascent/descent，按它排行会比 TextView 明显更紧
        var lineBoxTop = basePaint.fontMetrics.top
        var lineBoxBottom = basePaint.fontMetrics.bottom
        runs.forEach { segment ->
            if (segment.fontTop < lineBoxTop) lineBoxTop = segment.fontTop
            if (segment.fontBottom > lineBoxBottom) lineBoxBottom = segment.fontBottom
        }
        var extraTop = 0f
        var extraBottom = 0f
        if (lineMatched) {
            if (style.lineSpacingEnabled) {
                extraTop = style.lineSpacingTop.previewSpacing()
                extraBottom = style.lineSpacingBottom.previewSpacing()
            }
            // 装饰线画在字形下方，行盒要跟着让出空间，否则下划线会被下一行压住
            extraBottom += decorationReserve(style)
        }
        val baseline = lineTop + extraTop - lineBoxTop
        val bottom = baseline + lineBoxBottom + extraBottom
        lines.add(PreviewLine(runs.toList(), lineTop, baseline, bottom, lineMatched))
        lineTop = bottom + lineSpacingExtra
        runs.clear()
        usedWidth = 0f
        lineMatched = false
    }

    fun appendRun(start: Int, end: Int, matched: Boolean) {
        if (start >= end) return
        var cursor = start
        val runPaint = if (matched) matchPaint else basePaint
        val metrics = runPaint.fontMetrics
        while (cursor < end) {
            if (text[cursor] == '\n') {
                flushLine()
                cursor++
                continue
            }
            val paragraphEnd = text.indexOf('\n', cursor).let { if (it < 0) end else minOf(it, end) }
            // 命中字距在预览里同样占位：断行按「字符宽 + 留白」算，命中段外侧才有留白
            var before = if (matched) style.letterSpacingBefore.previewSpacing() else 0f
            var after = if (matched) style.letterSpacingAfter.previewSpacing() else 0f
            val available = (availableWidth - usedWidth - before - after).coerceAtLeast(0f)
            val count = runPaint.breakText(text, cursor, paragraphEnd, true, available, null)
            var limit = cursor + count
            if (limit < paragraphEnd && !characters.isBoundary(limit)) {
                limit = characters.preceding(limit).coerceAtLeast(cursor)
            }
            if (limit == cursor) {
                if (usedWidth > 0f) {
                    flushLine()
                    continue
                }
                limit = characters.following(cursor).coerceAtMost(paragraphEnd)
                // 极窄预览下也要保证至少一个完整字形可见：先把留白按剩余空间等比压缩
                val room = (availableWidth - ceil(runPaint.measureText(text, cursor, limit)))
                    .coerceAtLeast(0f)
                if (before + after > room) {
                    val scale = if (before + after > 0f) room / (before + after) else 0f
                    before *= scale
                    after *= scale
                }
            } else if (limit < paragraphEnd) {
                val wordEnd = if (words.isBoundary(limit)) limit else words.preceding(limit)
                if (wordEnd > cursor) limit = wordEnd
            }
            val runWidth = ceil(runPaint.measureText(text, cursor, limit))
            runs.add(
                PreviewRun(
                    text = text.substring(cursor, limit),
                    x = usedWidth + before,
                    width = runWidth,
                    matched = matched,
                    leftBlank = if (matched) blankWidth(matchPaint, text, cursor - 1) else 0f,
                    rightBlank = if (matched) blankWidth(matchPaint, text, limit) else 0f,
                    ascent = metrics.ascent,
                    descent = metrics.descent,
                    fontTop = metrics.top,
                    fontBottom = metrics.bottom,
                ),
            )
            usedWidth += runWidth + before + after
            if (matched) lineMatched = true
            cursor = limit
            if (cursor < paragraphEnd) flushLine()
        }
    }

    val regex = runCatching { rule.toRegex() }.getOrNull()

    var cursor = 0
    regex?.findAll(text)?.forEach { match ->
        val start = match.range.first
        val end = match.range.last + 1
        if (start >= end) return@forEach
        // 命中间隔重叠时跳过，保证每段文字只被处理一次
        if (start < cursor) return@forEach
        if (cursor < start) appendRun(cursor, start, false)
        appendRun(start, end, true)
        cursor = end
    }
    if (cursor < text.length) appendRun(cursor, text.length, false)
    if (runs.isNotEmpty()) flushLine()

    // 列表卡片里只给几行高：超出部分整行丢掉，末行收尾补省略号，
    // 否则用户写长了示例文本会把卡片撑成整屏
    val visible = if (maxLines in 1 until lines.size) {
        val kept = lines.subList(0, maxLines).toMutableList()
        kept[kept.lastIndex] = truncateLine(kept.last(), availableWidth, basePaint, matchPaint)
        kept
    } else {
        lines
    }
    return PreviewLayout(visible.toList(), visible.lastOrNull()?.bottom ?: 0f)
}

/**
 * 截断末行并补省略号。
 *
 * 从行尾往回收：先整段丢，再按字符收，直到「收后的行宽 + 省略号」落在可用宽内。
 * 省略号单独成段、按常规字色画，不继承命中的背景与下划线——它不属于示例文本。
 */
private fun truncateLine(
    line: PreviewLine,
    width: Float,
    basePaint: TextPaint,
    matchPaint: TextPaint,
): PreviewLine {
    val ellipsis = "…"
    val ellipsisWidth = basePaint.measureText(ellipsis)
    val runs = line.runs.toMutableList()
    while (runs.isNotEmpty()) {
        val last = runs.last()
        if (last.x + last.width + ellipsisWidth <= width) break
        val paint = if (last.matched) matchPaint else basePaint
        var keep = last.text.length
        while (keep > 0 && last.x + paint.measureText(last.text, 0, keep) + ellipsisWidth > width) {
            keep--
        }
        if (keep == 0) {
            runs.removeAt(runs.lastIndex)
            continue
        }
        runs[runs.lastIndex] = last.copy(
            text = last.text.substring(0, keep),
            width = ceil(paint.measureText(last.text, 0, keep)),
        )
        break
    }
    val metrics = basePaint.fontMetrics
    runs.add(
        PreviewRun(
            text = ellipsis,
            x = runs.lastOrNull()?.let { it.x + it.width } ?: 0f,
            width = ellipsisWidth,
            matched = false,
            leftBlank = 0f,
            rightBlank = 0f,
            ascent = metrics.ascent,
            descent = metrics.descent,
            fontTop = metrics.top,
            fontBottom = metrics.bottom,
        ),
    )
    return line.copy(runs = runs.toList())
}

/** 装饰线要在行盒下方占用的高度，与各线型的绘制口径对齐 */
private fun decorationReserve(style: HighlightRuleStyle): Float {
    val offset = style.underlineOffset.toInt().dpToPx().toFloat()
    return when (style.underlineMode) {
        // 实线 / 虚线 / SVG：只多出线距
        1, 2, 5 -> offset
        // 波浪还要让出振幅
        3 -> offset + 3f.dpToPx()
        // 双线还要让出线间距与第二条线的粗细
        4 -> offset + 3f.dpToPx() + style.underlineWidth.toInt().dpToPx()
        else -> 0f
    }
}

/** 相邻字符是空白时返回它的宽度，供九宫格智能策略借用；有字形或越界返回 0 */
private fun blankWidth(paint: TextPaint, text: String, index: Int): Float {
    if (index < 0 || index >= text.length) return 0f
    if (!text[index].isWhitespace()) return 0f
    return paint.measureText(text, index, index + 1)
}

/** 留白取值收敛：非有限值（NaN/Inf）与越界值一并回落到 0，上限沿用编辑页的输入范围 */
private fun Float.previewSpacing(): Float = takeIf { it.isFinite() }
    ?.coerceIn(HighlightRuleStore.MIN_MATCH_SPACING, HighlightRuleStore.MAX_MATCH_SPACING)
    ?: 0f
