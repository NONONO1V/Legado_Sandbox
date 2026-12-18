package io.legado.app.ui.book.read.page.entities

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.os.Build
import android.text.TextPaint
import androidx.annotation.Keep
import io.legado.app.help.PaintPool
import io.legado.app.help.book.isImage
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.HighlightRuleCss
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.model.ReadBook
import io.legado.app.ui.book.read.page.ContentTextView
import io.legado.app.ui.book.read.page.entities.TextPage.Companion.emptyTextPage
import io.legado.app.ui.book.read.config.highlight.HighlightRule
import io.legado.app.ui.book.read.page.entities.column.BaseColumn
import io.legado.app.ui.book.read.page.entities.column.ImageColumn
import io.legado.app.ui.book.read.page.entities.column.TextBaseColumn
import io.legado.app.ui.book.read.page.entities.column.TextColumn
import io.legado.app.ui.book.read.page.provider.ChapterProvider
import io.legado.app.utils.canvasrecorder.CanvasRecorderFactory
import io.legado.app.utils.canvasrecorder.recordIfNeededThenDraw
import io.legado.app.utils.dpToPx
import splitties.init.appCtx
import kotlin.math.roundToInt

/**
 * 行信息
 */
@Keep
@Suppress("unused", "MemberVisibilityCanBePrivate")
data class TextLine(
    var text: String = "",
    private val textColumns: ArrayList<BaseColumn> = arrayListOf(),
    var lineTop: Float = 0f,
    var lineBase: Float = 0f,
    var lineBottom: Float = 0f,
    var indentWidth: Float = 0f,
    var paragraphNum: Int = 0,
    var chapterPosition: Int = 0,
    var pagePosition: Int = 0,
    val isTitle: Boolean = false,
    var isParagraphEnd: Boolean = false,
    var isImage: Boolean = false,
    var isHtml: Boolean = false,
    var startX: Float = 0f,
    var indentSize: Int = 0,
    var extraLetterSpacing: Float = 0f,
    var extraLetterSpacingOffsetX: Float = 0f,
    var wordSpacing: Float = 0f,
    var exceed: Boolean = false,
    var onlyTextColumn: Boolean = true,
) {

    val columns: List<BaseColumn> get() = textColumns
    val charSize: Int get() = text.length
    val lineStart: Float get() = textColumns.firstOrNull()?.start ?: 0f
    val lineEnd: Float get() = textColumns.lastOrNull()?.end ?: 0f
    val chapterIndices: IntRange get() = chapterPosition..chapterPosition + charSize
    val height: Float inline get() = lineBottom - lineTop
    val canvasRecorder = CanvasRecorderFactory.create()
    var searchResultColumnCount = 0
    var hasAnimatedColumn = false
    var isReadAloud: Boolean = false
        set(value) {
            if (field != value) {
                invalidate()
            }
            if (value) {
                textPage.hasReadAloudSpan = true
            }
            field = value
        }
    var textPage: TextPage = emptyTextPage
    var isLeftLine = true

    /**
     * 本行实际使用的文字画笔：宽度/高度/字体度量按它量，绘制也按它画，两者必须同源。
     *
     * 由 setTypeText 在创建行时写入（标题分段后的次行放缩放后的画笔）。
     * 为 null 时按 isTitle 回退到 ChapterProvider 的首行标题/正文共享画笔，
     * 图片行、HTML 行等不经 setTypeText 创建的行不受影响。
     *
     * 曾经的坑：绘制层只按 isTitle 取 ChapterProvider.titlePaint，次行量的是次行字号、
     * 画的是首行字号，表现为「调次行缩放时字号不变、只有行距/字距在动」。
     */
    var lineTextPaint: TextPaint? = null

    /**
     * 标题「整体」这一部分的外框装饰（背景 / 边框 / 圆角）。
     *
     * 只有标题块的首行持有：坐标相对本行 lineTop，覆盖整块标题而非单行。
     * null 表示这一块标题没有声明任何背景或边框，绘制与改动前完全一致。
     */
    var titleBox: TitleBoxStyle? = null

    /**
     * 标题的装饰线（下划线 / 上划线 / 删除线），来自标题 CSS 的 `text-decoration`。
     *
     * 与 [titleBox] 不同，它按**每一行**画：标题折成多行时每行取自己的起止位置。
     * null 表示没有声明，绘制与改动前完全一致。
     */
    var titleDecoration: TitleDecoration? = null

    /**
     * 本行的半行距（px）：CSS `line-height` 比字高大时，上下各分到的余量。
     *
     * [upTopBottom] 已经把这段余量让进 lineTop（文字因此下移），所以盒子类装饰要把它补回来，
     * 否则标题外框会在文字上方少一截、下方多一截。0 表示该行没有声明行高。
     */
    var lineHalfLeading: Float = 0f

    /**
     * 是否是「分段后的标题」行：这些行之间用独立的标题行距（不跟随正文行距），
     * 九宫格背景的上下撑开量也要按标题行距算，否则背景会按正文行距撑开、与文字行距不一致。
     */
    var useTitleLineSpacing: Boolean = false

    /**
     * 向行中添加文本列
     */
    fun addColumn(column: BaseColumn) {
        if (column !is TextColumn) {
            onlyTextColumn = false
        }
        if (column is ImageColumn && column.isAnimated) {
            hasAnimatedColumn = true
        }
        column.textLine = this
        textColumns.add(column)
    }

    /**
     * 向行中批量添加文本列
     */
    fun addColumns(columns: Collection<BaseColumn>) {
        onlyTextColumn = false
        columns.forEach { column ->
            if (column is ImageColumn && column.isAnimated) {
                hasAnimatedColumn = true
            }
            column.textLine = this
        }
        textColumns.addAll(columns)
    }

    /**
     * 获取指定位置的文本列，越界时返回最后一个
     * FIXED: 修复了当 textColumns 为空时调用 last() 导致的 NoSuchElementException
     * 同时修正了空列占位对象的构造函数参数，确保编译通过。
     */
    fun getColumn(index: Int): BaseColumn = textColumns.getOrElse(index) {
        textColumns.lastOrNull() ?: TextColumn(0f, 0f, "")
    }

    /**
     * 从后向前获取指定位置的文本列
     */
    fun getColumnReverseAt(index: Int, offset: Int = 0): BaseColumn = textColumns[textColumns.lastIndex - offset - index]

    /**
     * 获取行内文本列数量
     */
    fun getColumnsCount(): Int = textColumns.size

    /**
     * 更新行的顶部、底部和基线位置
     */
    fun upTopBottom(durY: Float, textHeight: Float, fontMetrics: Paint.FontMetrics) {
        lineTop = ChapterProvider.paddingTop + durY
        lineBottom = lineTop + textHeight
        lineBase = lineBottom - fontMetrics.descent
    }

    /**
     * 判断触摸坐标是否在当前行范围内
     */
    fun isTouch(x: Float, y: Float, relativeOffset: Float): Boolean = y > lineTop + relativeOffset &&
        y < lineBottom + relativeOffset &&
        x >= lineStart &&
        x <= lineEnd + 20.dpToPx()

    /**
     * 判断触摸Y坐标是否在当前行范围内
     */
    fun isTouchY(y: Float, relativeOffset: Float): Boolean = y > lineTop + relativeOffset &&
        y < lineBottom + relativeOffset

    /**
     * 判断行是否在可视区域内
     */
    fun isVisible(relativeOffset: Float): Boolean {
        val top = lineTop + relativeOffset
        val bottom = lineBottom + relativeOffset
        val width = bottom - top
        val visibleTop = ChapterProvider.paddingTop
        val visibleBottom = ChapterProvider.visibleBottom
        val visible = when {
            // 完全可视
            top >= visibleTop && bottom <= visibleBottom -> true
            top <= visibleTop && bottom >= visibleBottom -> true
            // 上方第一行部分可视
            top < visibleTop && bottom > visibleTop && bottom < visibleBottom -> {
                if (isImage) {
                    true
                } else {
                    val visibleRate = (bottom - visibleTop) / width
                    visibleRate > 0.6
                }
            }
            // 下方第一行部分可视
            top > visibleTop && top < visibleBottom && bottom > visibleBottom -> {
                if (isImage) {
                    true
                } else {
                    val visibleRate = (visibleBottom - top) / width
                    visibleRate > 0.6
                }
            }
            // 不可视
            else -> false
        }
        return visible
    }

    /**
     * 绘制整行内容，包含优化渲染和普通渲染两种模式
     */
    fun draw(view: ContentTextView, canvas: Canvas) {
        // 标题外框会画到本行 lineTop..lineBottom 之外（上下内边距 + 整块高度），
        // 行级缓存的位图高度只有 height，装不下，这类行直接走实时绘制；
        // 装饰线的下划线同样可能落到行底之外，一并排除
        if (titleBox != null || titleDecoration != null) {
            drawTextLine(view, canvas)
            return
        }
        if (AppConfig.optimizeRender && !hasAnimatedColumn) {
            canvasRecorder.recordIfNeededThenDraw(canvas, view.width, height.toInt()) {
                drawTextLine(view, this)
            }
        } else {
            drawTextLine(view, canvas)
        }
    }

    /**
     * 绘制行内文本和列内容，包含搜索高亮、墨水屏下划线、自定义下划线等
     */
    private fun drawTextLine(view: ContentTextView, canvas: Canvas) {
        // 标题整体外框先铺底描边，后面的文字、背景色块与下划线都画在它上面
        titleBox?.draw(canvas)
        drawCurrentSearchResultBackgrounds(canvas)
        drawStyledBackgrounds(canvas)
        if (checkFastDraw()) {
            fastDrawTextLine(view, canvas)
        } else {
            for (i in columns.indices) {
                columns[i].draw(view, canvas)
            }
        }

        // 墨水屏模式下的朗读和搜索下划线
        if (AppConfig.isEInkMode && (isReadAloud || searchResultColumnCount > 0)) {
            val underlinePaint = PaintPool.obtain()
            underlinePaint.set(ChapterProvider.contentPaint)
            underlinePaint.strokeWidth = einkUnderlineWidth
            val lineY = height - einkUnderlineWidth
            canvas.drawLine(lineStart + indentWidth, lineY, lineEnd, lineY, underlinePaint)
            PaintPool.recycle(underlinePaint)
        }

        drawStyledUnderlines(canvas)
        drawTitleDecoration(canvas)

        val underlineMode = ReadBookConfig.underlineMode
        if (underlineMode == 0) return
        if (!isImage && !isHtml && ReadBook.book?.isImage != true) {
            drawUnderline(canvas, underlineMode)
        }
    }

    /**
     * 快速绘制纯文本行，适用于优化渲染模式
     */
    @SuppressLint("NewApi")
    private fun fastDrawTextLine(view: ContentTextView, canvas: Canvas) {
        val textPaint = lineTextPaint
            ?: if (isTitle) ChapterProvider.titlePaint else ChapterProvider.contentPaint
        val textColor = if (isReadAloud) {
            ReadBookConfig.textAccentColor
        } else {
            // 标题三桶 CSS 的颜色已写进本行画笔（整体/序号/章名各一份），直接用画笔自己的颜色
            textPaint.color
        }
        if (textPaint.color != textColor) {
            textPaint.color = textColor
        }
        val paint = PaintPool.obtain()
        paint.set(textPaint)
        val letterSpacing = paint.letterSpacing * paint.textSize
        val letterSpacingHalf = letterSpacing * 0.5f
        if (extraLetterSpacing != 0f) {
            paint.letterSpacing += extraLetterSpacing
        }
        if (wordSpacing != 0f) {
            paint.wordSpacing = wordSpacing
        }
        val offsetX = if (atLeastApi35) letterSpacingHalf else extraLetterSpacingOffsetX
        val textX = startX + offsetX
        val baseline = lineBase - lineTop
        canvas.drawText(text, indentSize, text.length, textX, baseline, paint)
        // 变细：用背景均色擦掉字心边缘。快画路径只服务"纯文本行"（checkFastDraw 已排除
        // 带色块/图片/搜索命中的行），字后面就是页面背景，所以不需要列级的局部背景色
        ChapterProvider.drawThinStroke(canvas, paint, isTitle, text, indentSize, text.length, textX, baseline)
        PaintPool.recycle(paint)
        for (i in columns.indices) {
            val column = columns[i] as TextColumn
            if (column.selected && !column.isSearchResult) {
                canvas.drawRect(column.start, 0f, column.end, height, view.selectedPaint)
            }
        }
    }

    /**
     * 画标题的装饰线（CSS `text-decoration`）。
     *
     * 画在文字之后：删除线要压住字形，下划线本来就在基线下方。长度取本行文字的实际起止
     * （含行首缩进），因此 `padding-left` 让出的空白不会多出一截线。
     */
    private fun drawTitleDecoration(canvas: Canvas) {
        val decoration = titleDecoration ?: return
        val paint = lineTextPaint ?: ChapterProvider.titlePaint
        decoration.draw(
            canvas = canvas,
            baseline = lineBase - lineTop,
            left = lineStart + indentWidth,
            right = lineEnd,
            ascent = paint.fontMetrics.ascent,
            textSize = paint.textSize,
        )
    }

    /**
     * 绘制全局下划线（朗读标记除外），支持实线/虚线/波浪线/点线
     */
    private fun drawUnderline(canvas: Canvas, underlineMode: Int) {
        val underlineWidth = ReadBookConfig.durConfig.underlineWidth
        val underlineColor = ReadBookConfig.durConfig.curUnderlineColor()
        val paint = PaintPool.obtain()
        paint.set(ChapterProvider.contentPaint)
        paint.color = underlineColor
        paint.strokeWidth = underlineWidth.dpToPx()
        paint.style = android.graphics.Paint.Style.STROKE
        paint.isAntiAlias = true
        val underlineOffset = ReadBookConfig.durConfig.underlineOffset
        val lineY = height + underlineOffset.dpToPx()
        val startX = lineStart + indentWidth
        val endX = lineEnd
        when (underlineMode) {
            1 -> canvas.drawLine(startX, lineY, endX, lineY, paint)
            2 -> drawDashedLine(canvas, paint, startX, lineY, endX, underlineWidth)
            3 -> drawWavyLine(canvas, paint, startX, lineY, endX, underlineWidth)
            4 -> drawDottedLine(canvas, paint, startX, lineY, endX, underlineWidth)
        }
        PaintPool.recycle(paint)
    }

    /**
     * 绘制虚线下划线，每段8dp线段+5dp间隔
     */
    private fun drawDashedLine(canvas: Canvas, paint: Paint, startX: Float, y: Float, endX: Float, underlineWidth: Float) {
        paint.strokeWidth = underlineWidth.dpToPx()
        val dashLen = 8.dpToPx().toFloat()
        val gapLen = 5.dpToPx().toFloat()
        var x = startX
        while (x < endX) {
            val x2 = (x + dashLen).coerceAtMost(endX)
            canvas.drawLine(x, y, x2, y, paint)
            x += dashLen + gapLen
        }
    }

    /**
     * 绘制点线下划线，2dp圆点+4dp间隔
     */
    private fun drawDottedLine(canvas: Canvas, paint: Paint, startX: Float, y: Float, endX: Float, underlineWidth: Float) {
        paint.strokeWidth = underlineWidth.dpToPx()
        val dotSize = 2.dpToPx().toFloat()
        val gapLen = 4.dpToPx().toFloat()
        paint.strokeCap = Paint.Cap.ROUND
        var x = startX
        while (x < endX) {
            val x2 = (x + dotSize).coerceAtMost(endX)
            canvas.drawLine(x, y, x2, y, paint)
            x += dotSize + gapLen
        }
    }

    /**
     * 绘制波浪线下划线，使用贝塞尔曲线实现
     */
    private fun drawWavyLine(canvas: Canvas, paint: Paint, startX: Float, y: Float, endX: Float, underlineWidth: Float) {
        paint.strokeWidth = underlineWidth.dpToPx()
        val path = Path()
        val waveAmplitude = 3.dpToPx().toFloat()
        val waveLength = 12.dpToPx().toFloat()
        path.moveTo(startX, y)
        var currentX = startX
        while (currentX < endX) {
            val nextX = (currentX + waveLength).coerceAtMost(endX)
            val midX = (currentX + nextX) / 2
            path.quadTo(midX, y - waveAmplitude, nextX, y)
            currentX = nextX
            if (currentX < endX) {
                val nextX2 = (currentX + waveLength).coerceAtMost(endX)
                val midX2 = (currentX + nextX2) / 2
                path.quadTo(midX2, y + waveAmplitude, nextX2, y)
                currentX = nextX2
            }
        }
        canvas.drawPath(path, paint)
    }

    /**
     * 判断是否满足快速绘制条件
     */
    fun checkFastDraw(): Boolean {
        if (!AppConfig.optimizeRender || exceed || !onlyTextColumn || textPage.isMsgPage) {
            return false
        }
        if (wordSpacing != 0f && (!atLeastApi26 || !wordSpacingWorking)) {
            return false
        }
        if (searchResultColumnCount != 0) {
            return false
        }
        return columns.none {
            it is TextBaseColumn &&
                (
                    it.textColor != null ||
                        it.underlineMode != 0 ||
                        it.bgImage.isNotEmpty() ||
                        it.bgColor != null ||
                        it.fontPath.isNotEmpty() ||
                        it.fontWeight != null ||
                        it.displayNone ||
                        it.transform != null
                    )
        }
    }

    private fun drawStyledBackgrounds(canvas: Canvas) {
        if (isImage || columns.isEmpty()) return
        // 检查是否有背景颜色或背景图片
        if (columns.none { (it as? TextBaseColumn)?.let { c -> c.bgImage.isNotEmpty() || c.bgColor != null } == true }) return

        // 绘制背景颜色段
        drawBgColorSegments(canvas)

        // 绘制背景图片段
        drawBgImageSegments(canvas)
    }

    private fun drawBgColorSegments(canvas: Canvas) {
        var rangeStart = 0f
        var rangeEnd = 0f
        var currentBgColor: Int? = null
        var currentRadiusEm = 0f
        var currentHalfHeight = false
        var active = false
        columns.forEachIndexed { index, column ->
            val textColumn = column as? TextBaseColumn
            // display:none 的命中段不画背景色，视作无背景
            val hidden = textColumn?.displayNone == true
            val bgColor = if (hidden) null else textColumn?.bgColor
            val bgImage = if (hidden) "" else (textColumn?.bgImage ?: "")
            val radiusEm = textColumn?.cssBorderRadiusEm ?: 0f
            val halfHeight = textColumn?.cssHalfHeightBg ?: false
            // 只有在没有背景图片时才绘制背景颜色
            when {
                (bgColor == null || bgImage.isNotEmpty()) && active -> {
                    drawBgColorSegment(canvas, rangeStart, rangeEnd, currentBgColor!!, currentRadiusEm, currentHalfHeight)
                    active = false
                }
                bgColor != null && bgImage.isEmpty() && !active -> {
                    rangeStart = textColumn!!.start
                    rangeEnd = textColumn.end
                    currentBgColor = bgColor
                    currentRadiusEm = radiusEm
                    currentHalfHeight = halfHeight
                    active = true
                }
                bgColor != null &&
                    bgImage.isEmpty() &&
                    bgColor == currentBgColor &&
                    radiusEm == currentRadiusEm &&
                    halfHeight == currentHalfHeight &&
                    active -> {
                    rangeEnd = textColumn!!.end
                }
                bgColor != null && bgImage.isEmpty() && active -> {
                    drawBgColorSegment(canvas, rangeStart, rangeEnd, currentBgColor!!, currentRadiusEm, currentHalfHeight)
                    rangeStart = textColumn!!.start
                    rangeEnd = textColumn.end
                    currentBgColor = bgColor
                    currentRadiusEm = radiusEm
                    currentHalfHeight = halfHeight
                }
            }
            if (active && index == columns.lastIndex) {
                drawBgColorSegment(canvas, rangeStart, rangeEnd, currentBgColor!!, currentRadiusEm, currentHalfHeight)
            }
        }
    }

    private fun drawBgColorSegment(
        canvas: Canvas,
        startX: Float,
        endX: Float,
        bgColor: Int,
        radiusEm: Float,
        halfHeight: Boolean,
    ) {
        val paint = PaintPool.obtain()
        paint.style = android.graphics.Paint.Style.FILL
        paint.color = bgColor
        val rawTop = bgPaddingTop
        val bottom = height - bgPaddingBottom
        // 半高荧光笔：只覆盖行的下半部分
        val top = if (halfHeight) rawTop + (bottom - rawTop) / 2f else rawTop
        val radius = radiusEm * styleTextSize
        if (radius > 0f) {
            canvas.drawRoundRect(startX, top, endX, bottom, radius, radius, paint)
        } else {
            canvas.drawRect(startX, top, endX, bottom, paint)
        }
        PaintPool.recycle(paint)
    }

    private fun drawBgImageSegments(canvas: Canvas) {
        var rangeStartIndex = 0
        var rangeEndIndex = 0
        var currentBgImage = ""
        var currentBgImageFit = 0
        var currentBgImageScale = 1f
        var currentNpLeft = 0.1f
        var currentNpTop = 0.1f
        var currentNpRight = 0.1f
        var currentNpBottom = 0.1f
        var currentBleedMode = HighlightRule.BLEED_SMART
        var currentSpacingLeft = 0f
        var currentSpacingRight = 0f
        var currentSpacingTop = 0f
        var currentSpacingBottom = 0f
        var currentTileMode = HighlightRuleCss.TILE_REPEAT
        var currentOffsetX = 0f
        var currentOffsetY = 0f
        var currentCssFit = HighlightRuleCss.FIT_NONE
        var active = false
        fun sameStyle(
            bgImage: String,
            bgImageFit: Int,
            bgImageScale: Float,
            npLeft: Float,
            npTop: Float,
            npRight: Float,
            npBottom: Float,
            bleedMode: Int,
            spacingLeft: Float,
            spacingRight: Float,
            spacingTop: Float,
            spacingBottom: Float,
            tileMode: Int,
            offsetX: Float,
            offsetY: Float,
            cssFit: Int,
        ) = bgImage == currentBgImage &&
            bgImageFit == currentBgImageFit &&
            bgImageScale == currentBgImageScale &&
            npLeft == currentNpLeft &&
            npTop == currentNpTop &&
            npRight == currentNpRight &&
            npBottom == currentNpBottom &&
            bleedMode == currentBleedMode &&
            spacingLeft == currentSpacingLeft &&
            spacingRight == currentSpacingRight &&
            spacingTop == currentSpacingTop &&
            spacingBottom == currentSpacingBottom &&
            tileMode == currentTileMode &&
            offsetX == currentOffsetX &&
            offsetY == currentOffsetY &&
            cssFit == currentCssFit

        // 段的首尾列下标决定"邻字是谁"，智能策略要靠它判断能否借用邻接空白
        fun flush() = drawBgImageSegment(canvas, rangeStartIndex, rangeEndIndex)
        columns.forEachIndexed { index, column ->
            val textColumn = column as? TextBaseColumn
            // display:none 的命中段不画背景图
            val hidden = textColumn?.displayNone == true
            val bgImage = if (hidden) "" else (textColumn?.bgImage ?: "")
            val bgImageFit = textColumn?.bgImageFit ?: 0
            val bgImageScale = textColumn?.bgImageScale ?: 1f
            val npLeft = textColumn?.npLeft ?: 0.1f
            val npTop = textColumn?.npTop ?: 0.1f
            val npRight = textColumn?.npRight ?: 0.1f
            val npBottom = textColumn?.npBottom ?: 0.1f
            val bleedMode = textColumn?.bgBleedMode ?: HighlightRule.BLEED_SMART
            val spacingLeft = textColumn?.bgSpacingLeft ?: 0f
            val spacingRight = textColumn?.bgSpacingRight ?: 0f
            val spacingTop = textColumn?.bgSpacingTop ?: 0f
            val spacingBottom = textColumn?.bgSpacingBottom ?: 0f
            val tileMode = textColumn?.cssTileMode ?: HighlightRuleCss.TILE_REPEAT
            val offsetX = textColumn?.cssOffsetX ?: 0f
            val offsetY = textColumn?.cssOffsetY ?: 0f
            val cssFit = textColumn?.cssFit ?: HighlightRuleCss.FIT_NONE
            when {
                bgImage.isEmpty() && active -> {
                    flush()
                    active = false
                }
                bgImage.isNotEmpty() && !active -> {
                    rangeStartIndex = index
                    rangeEndIndex = index
                    currentBgImage = bgImage
                    currentBgImageFit = bgImageFit
                    currentBgImageScale = bgImageScale
                    currentNpLeft = npLeft
                    currentNpTop = npTop
                    currentNpRight = npRight
                    currentNpBottom = npBottom
                    currentBleedMode = bleedMode
                    currentSpacingLeft = spacingLeft
                    currentSpacingRight = spacingRight
                    currentSpacingTop = spacingTop
                    currentSpacingBottom = spacingBottom
                    currentTileMode = tileMode
                    currentOffsetX = offsetX
                    currentOffsetY = offsetY
                    currentCssFit = cssFit
                    active = true
                }
                bgImage.isNotEmpty() &&
                    sameStyle(
                        bgImage, bgImageFit, bgImageScale, npLeft, npTop, npRight, npBottom,
                        bleedMode, spacingLeft, spacingRight, spacingTop, spacingBottom,
                        tileMode, offsetX, offsetY, cssFit,
                    ) -> {
                    rangeEndIndex = index
                }
                bgImage.isNotEmpty() -> {
                    flush()
                    rangeStartIndex = index
                    rangeEndIndex = index
                    currentBgImage = bgImage
                    currentBgImageFit = bgImageFit
                    currentBgImageScale = bgImageScale
                    currentNpLeft = npLeft
                    currentNpTop = npTop
                    currentNpRight = npRight
                    currentNpBottom = npBottom
                    currentBleedMode = bleedMode
                    currentSpacingLeft = spacingLeft
                    currentSpacingRight = spacingRight
                    currentSpacingTop = spacingTop
                    currentSpacingBottom = spacingBottom
                    currentTileMode = tileMode
                    currentOffsetX = offsetX
                    currentOffsetY = offsetY
                    currentCssFit = cssFit
                }
            }
            if (active && index == columns.lastIndex) {
                flush()
            }
        }
    }

    /**
     * 绘制高亮规则匹配文本的下划线段
     */
    private fun drawStyledUnderlines(canvas: Canvas) {
        if (isImage || columns.isEmpty()) return
        if (columns.none { (it as? TextBaseColumn)?.underlineMode?.let { m -> m != 0 } == true }) return
        var rangeStart = 0f
        var rangeEnd = 0f
        var mode = 0
        var color = 0
        var width = 1f
        var offset = 2f
        var svgPath = ""
        var radius = 0f
        var active = false
        columns.forEachIndexed { index, column ->
            val textColumn = column as? TextBaseColumn
            val currentMode = if (textColumn?.displayNone == true) 0 else textColumn?.underlineMode ?: 0
            val currentColor = textColumn?.underlineColor
                ?: textColumn?.textColor
                ?: ReadBookConfig.textColor
            val currentWidth = textColumn?.underlineWidth ?: 1f
            val currentOffset = textColumn?.underlineOffset ?: 2f
            val currentSvgPath = textColumn?.underlineSvgPath ?: ""
            val currentRadius = textColumn?.cssBorderRadiusEm ?: 0f
            val shouldContinue = active &&
                currentMode == mode &&
                currentColor == color &&
                currentWidth == width &&
                currentOffset == offset &&
                currentSvgPath == svgPath &&
                currentRadius == radius
            when {
                currentMode == 0 && active -> {
                    drawUnderlineSegment(canvas, rangeStart, rangeEnd, mode, color, width, offset, svgPath, radius)
                    active = false
                }
                currentMode != 0 && !active -> {
                    rangeStart = textColumn!!.start
                    rangeEnd = textColumn.end
                    mode = currentMode
                    color = currentColor
                    width = currentWidth
                    offset = currentOffset
                    svgPath = currentSvgPath
                    radius = currentRadius
                    active = true
                }
                currentMode != 0 && shouldContinue -> {
                    rangeEnd = textColumn!!.end
                }
                currentMode != 0 -> {
                    drawUnderlineSegment(canvas, rangeStart, rangeEnd, mode, color, width, offset, svgPath, radius)
                    rangeStart = textColumn!!.start
                    rangeEnd = textColumn.end
                    mode = currentMode
                    color = currentColor
                    width = currentWidth
                    offset = currentOffset
                    svgPath = currentSvgPath
                    radius = currentRadius
                }
            }
            if (active && index == columns.lastIndex) {
                drawUnderlineSegment(canvas, rangeStart, rangeEnd, mode, color, width, offset, svgPath, radius)
            }
        }
    }

    /**
     * 绘制当前搜索结果匹配区域的高亮背景
     */
    private fun drawCurrentSearchResultBackgrounds(canvas: Canvas) {
        if (columns.isEmpty() || searchResultColumnCount == 0) return
        var startX = 0f
        var endX = 0f
        var active = false
        columns.forEachIndexed { index, column ->
            val textColumn = column as? TextBaseColumn
            val current = textColumn?.isCurrentSearchResult == true
            when {
                current && !active -> {
                    startX = textColumn.start
                    endX = textColumn.end
                    active = true
                }
                current -> {
                    endX = textColumn.end
                }
                active -> {
                    drawCurrentSearchRange(canvas, startX, endX)
                    active = false
                }
            }
            if (active && index == columns.lastIndex) {
                drawCurrentSearchRange(canvas, startX, endX)
            }
        }
    }

    /**
     * 绘制搜索结果匹配范围的圆角背景
     */
    private fun drawCurrentSearchRange(canvas: Canvas, startX: Float, endX: Float) {
        val paint = PaintPool.obtain()
        paint.set(ChapterProvider.contentPaint)
        paint.color = ReadBookConfig.currentSearchHitBgColor
        paint.style = android.graphics.Paint.Style.FILL
        canvas.drawRoundRect(
            startX,
            searchPadding,
            endX,
            height - searchPadding,
            searchRadius,
            searchRadius,
            paint,
        )
        PaintPool.recycle(paint)
    }

    /**
     * 绘制单段下划线，用于高亮规则匹配区域，支持实线/虚线/波浪线/双下划线/自定义SVG/删除线/方框
     */
    private fun drawUnderlineSegment(
        canvas: Canvas,
        startX: Float,
        endX: Float,
        underlineMode: Int,
        underlineColor: Int,
        underlineWidth: Float = 1f,
        underlineOffset: Float = 2f,
        svgPathStr: String = "",
        radiusEm: Float = 0f,
    ) {
        val paint = PaintPool.obtain()
        paint.set(ChapterProvider.contentPaint)
        paint.color = underlineColor
        paint.strokeWidth = underlineWidth.dpToPx()
        paint.style = android.graphics.Paint.Style.STROKE
        paint.isAntiAlias = true
        val lineY = height + underlineOffset.dpToPx()
        when (underlineMode) {
            1 -> canvas.drawLine(startX, lineY, endX, lineY, paint)
            2 -> drawDashedLine(canvas, paint, startX, lineY, endX, underlineWidth)
            3 -> drawWavyLine(canvas, paint, startX, lineY, endX, underlineWidth)
            4 -> {
                val line2Y = lineY + doubleLineGap + underlineWidth.dpToPx()
                canvas.drawLine(startX, lineY, endX, lineY, paint)
                canvas.drawLine(startX, line2Y, endX, line2Y, paint)
            }
            5 -> {
                if (svgPathStr.isNotBlank()) {
                    drawSvgPath(canvas, startX, endX, lineY, svgPathStr, paint)
                }
            }
            6 -> {
                // 删除线：在文字垂直中线处绘制
                val fm = paint.fontMetrics
                val baselineY = height - fm.descent
                val centerY = baselineY + (fm.ascent + fm.descent) / 2f
                canvas.drawLine(startX, centerY, endX, centerY, paint)
            }
            8 -> {
                // 方框：紧贴文字绘制矩形，整行匹配时自动变为长方形
                val fm = paint.fontMetrics
                val baselineY = height - fm.descent
                val pad = 1.dpToPx().toFloat()
                val boxTop = baselineY + fm.ascent - pad
                val boxBottom = baselineY + fm.descent + pad
                // border-radius 作用在方框上；圆角半径按字号缩放
                val radius = radiusEm * styleTextSize
                if (radius > 0f) {
                    canvas.drawRoundRect(startX, boxTop, endX, boxBottom, radius, radius, paint)
                } else {
                    canvas.drawRect(startX, boxTop, endX, boxBottom, paint)
                }
            }
        }
        PaintPool.recycle(paint)
    }

    private fun drawSvgPath(
        canvas: Canvas,
        startX: Float,
        endX: Float,
        lineY: Float,
        svgPathStr: String,
        paint: Paint,
    ) {
        val baseWidth = 100f
        val baseY = 50f
        val path = io.legado.app.ui.book.read.config.SvgPathParser.parse(svgPathStr) ?: return

        val width = endX - startX
        val scaleX = width / baseWidth
        val scaleY = 1f
        val translateX = startX
        val translateY = lineY - baseY

        canvas.save()
        canvas.translate(translateX, translateY)
        canvas.scale(scaleX, scaleY)
        canvas.drawPath(path, paint)
        canvas.restore()
    }

    /**
     * 当前行正文/标题实际使用的画笔，用于把间距（em）换算成像素、以及量取邻字墨迹。
     * 优先取本行画笔（标题分段次行是缩放后的字号），回退才按 isTitle 取共享画笔。
     */
    private val stylePaint: Paint
        get() = lineTextPaint
            ?: if (isTitle) ChapterProvider.titlePaint else ChapterProvider.contentPaint

    /** 当前行字号，用于把背景图间距（em）换算成像素 */
    private val styleTextSize: Float get() = stylePaint.textSize

    /**
     * 当前行正文/标题的字体度量：九宫格上下范围以文字上下界为基准，不能用行盒内缩——
     * 文字基线贴着行盒底部，按行盒内缩会把字身上下各切掉一段（表现为背景包不住文字）。
     */
    private val styleFontMetrics: Paint.FontMetrics get() = stylePaint.fontMetrics

    /**
     * 邻接空白字符的宽度：邻字是无字形的空白（空格/制表符等）时返回其推进宽度，否则返回 0。
     * 智能策略只借用这份空白向外扩，邻字有字形时绝不外扩。
     */
    private fun blankNeighborWidth(index: Int): Float {
        val neighbor = columns.getOrNull(index) as? TextBaseColumn ?: return 0f
        val char = neighbor.charData
        if (char.isEmpty() || !char.isBlank()) return 0f
        return neighbor.end - neighbor.start
    }

    /**
     * 行内正文可用区域的右边界（与列坐标同为绝对坐标）。
     *
     * 列坐标由排版时 `absStartX + x` 生成（含 paddingLeft），所以用"本行起点 + 一页正文宽度"还原；
     * 再与页面右边界取小：双栏时本行在右栏两者相等，在左栏时只有取小才落在左栏的右边界上。
     */
    private fun contentRightEdge(): Float {
        val bound = lineStart + ChapterProvider.visibleWidth
        return minOf(bound, ChapterProvider.visibleRight.toFloat())
    }

    /**
     * 匹配段右侧可借用的空白宽度（智能策略用）。
     *
     * - 邻字本身是空白（空格等）→ 借它的推进宽度；
     * - 匹配段一直排到本行最后一列（段末 / 行末）→ 右侧到内容区右边界之间同样是空白，也可借用，
     *   但最多一个字符宽，否则段末右侧不外扩、与左侧（段首缩进的全角空格）不对称；
     * - 其余情况（邻字有字形）返回 0，绝不外扩。
     */
    private fun rightBlankSpace(endIndex: Int, endX: Float): Float {
        val neighbor = blankNeighborWidth(endIndex + 1)
        if (neighbor > 0f) return neighbor
        if (endIndex != columns.lastIndex) return 0f
        val remain = contentRightEdge() - endX
        if (remain <= 0f) return 0f
        return minOf(remain, styleTextSize)
    }

    /**
     * 行与行之间空白（行距）的一半：智能策略用它把背景上下撑开，正好填满行距段、
     * 与相邻行的背景相接，又不会压到上下行的字形。
     */
    private fun halfLineGap(): Float {
        val spacing = if (useTitleLineSpacing) {
            ChapterProvider.titleLineSpacing
        } else {
            ChapterProvider.lineSpacingExtra
        }
        val lineGap = height * (spacing - 1f)
        return if (lineGap > 0f) lineGap / 2f else 0f
    }

    /**
     * 绘制一段连续的背景图。[startIndex]..[endIndex] 为同一套样式的连续列，
     * 两端之外的第一列就是"邻字"，智能策略据此判断能否借用空白。
     */
    private fun drawBgImageSegment(canvas: Canvas, startIndex: Int, endIndex: Int) {
        val first = columns.getOrNull(startIndex) as? TextBaseColumn ?: return
        val last = columns.getOrNull(endIndex) as? TextBaseColumn ?: return
        val bitmap = getBgBitmap(first.bgImage) ?: return
        val startX = first.start
        val endX = last.end
        if (first.bgImageFit == 3) {
            // 九宫格：按用户调整的分割比例与外扩策略切图拉伸；上下以文字上下界为基准
            val textSize = styleTextSize
            val baseline = lineBase - lineTop
            val fontMetrics = styleFontMetrics
            drawNineSlice(
                bitmap, canvas, startX, baseline + fontMetrics.ascent, endX,
                baseline + fontMetrics.descent,
                first.npLeft, first.npTop, first.npRight, first.npBottom,
                first.bgBleedMode,
                leftBlankWidth = blankNeighborWidth(startIndex - 1),
                rightBlankWidth = rightBlankSpace(endIndex, endX),
                verticalBlankSpace = halfLineGap(),
                maxBleedX = textSize,
                spacingLeft = first.bgSpacingLeft * textSize,
                spacingRight = first.bgSpacingRight * textSize,
                spacingTop = first.bgSpacingTop * textSize,
                spacingBottom = first.bgSpacingBottom * textSize,
            )
            return
        }
        // 其余适配方式保持原有绘制范围
        val top = bgPaddingTop
        val bottom = height - bgPaddingBottom
        // CSS background-size / position / repeat 优先：写了任一项就按 CSS 口径绘制
        if (first.cssFit != HighlightRuleCss.FIT_NONE ||
            first.cssTileMode != HighlightRuleCss.TILE_REPEAT ||
            first.cssOffsetX != 0f ||
            first.cssOffsetY != 0f
        ) {
            drawCssBackground(canvas, first, bitmap, startX, endX, top, bottom)
            return
        }
        val paint = PaintPool.obtain()
        paint.style = android.graphics.Paint.Style.FILL
        paint.isAntiAlias = true
        paint.isFilterBitmap = true
        val rectWidth = endX - startX
        val rectHeight = bottom - top
        val scale = first.bgImageScale.coerceIn(0.1f, 5f)
        when (first.bgImageFit) {
            1 -> {
                val sw = rectWidth * scale
                val sh = rectHeight * scale
                val dx = startX + (rectWidth - sw) / 2f
                val dy = top + (rectHeight - sh) / 2f
                canvas.save()
                canvas.clipRect(startX, top, endX, bottom)
                canvas.drawBitmap(bitmap, null, android.graphics.RectF(dx, dy, dx + sw, dy + sh), paint)
                canvas.restore()
            }
            2 -> {
                val bw = bitmap.width.toFloat()
                val bh = bitmap.height.toFloat()
                val fitScale = (rectWidth / bw).coerceAtLeast(rectHeight / bh) * scale
                val scaledW = bw * fitScale
                val scaledH = bh * fitScale
                val dx = startX + (rectWidth - scaledW) / 2f
                val dy = top + (rectHeight - scaledH) / 2f
                canvas.save()
                canvas.clipRect(startX, top, endX, bottom)
                canvas.drawBitmap(bitmap, null, android.graphics.RectF(dx, dy, dx + scaledW, dy + scaledH), paint)
                canvas.restore()
            }
            else -> {
                val tileBitmap = if (scale != 1f) {
                    val sw = (bitmap.width * scale).toInt().coerceAtLeast(1)
                    val sh = (bitmap.height * scale).toInt().coerceAtLeast(1)
                    getScaledBitmap("${first.bgImage}_s$scale", bitmap, sw, sh)
                } else {
                    bitmap
                }
                val shader = BitmapShader(tileBitmap, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
                val matrix = android.graphics.Matrix()
                matrix.setTranslate(startX, top)
                shader.setLocalMatrix(matrix)
                paint.shader = shader
                canvas.drawRect(startX, top, endX, bottom, paint)
                paint.shader = null
            }
        }
        PaintPool.recycle(paint)
    }

    /**
     * 按 CSS `background-size` / `background-position` / `background-repeat` 绘制背景图。
     *
     * 与规则自身的 `bgImageFit` 互斥：只有写了 CSS 背景属性的命中段走这里。
     * `background-position` 的 -1..1 映射到"容器尺寸减图像尺寸"的可偏移范围，
     * 与浏览器里 left/center/right 的落点一致（图像大于容器时值为负，方向自然相反）。
     */
    private fun drawCssBackground(
        canvas: Canvas,
        column: TextBaseColumn,
        bitmap: Bitmap,
        startX: Float,
        endX: Float,
        top: Float,
        bottom: Float,
    ) {
        val rectWidth = endX - startX
        val rectHeight = bottom - top
        if (rectWidth <= 0f || rectHeight <= 0f) return
        val paint = PaintPool.obtain()
        paint.style = Paint.Style.FILL
        paint.isAntiAlias = true
        paint.isFilterBitmap = true
        val bw = bitmap.width.toFloat()
        val bh = bitmap.height.toFloat()
        val scale = column.bgImageScale.coerceIn(0.1f, 5f)
        val drawW: Float
        val drawH: Float
        when (column.cssFit) {
            HighlightRuleCss.FIT_FILL -> {
                drawW = rectWidth
                drawH = rectHeight
            }
            HighlightRuleCss.FIT_COVER -> {
                val s = maxOf(rectWidth / bw, rectHeight / bh)
                drawW = bw * s
                drawH = bh * s
            }
            HighlightRuleCss.FIT_CONTAIN -> {
                val s = minOf(rectWidth / bw, rectHeight / bh)
                drawW = bw * s
                drawH = bh * s
            }
            else -> {
                drawW = bw * scale
                drawH = bh * scale
            }
        }
        val freeW = rectWidth - drawW
        val freeH = rectHeight - drawH
        val dx = startX + (column.cssOffsetX + 1f) / 2f * freeW
        val dy = top + (column.cssOffsetY + 1f) / 2f * freeH
        canvas.save()
        canvas.clipRect(startX, top, endX, bottom)
        when (column.cssTileMode) {
            HighlightRuleCss.TILE_NO_REPEAT -> {
                canvas.drawBitmap(
                    bitmap,
                    null,
                    android.graphics.RectF(dx, dy, dx + drawW, dy + drawH),
                    paint,
                )
            }
            HighlightRuleCss.TILE_REPEAT_X -> {
                val scaled = scaledTiledBitmap(column.bgImage, bitmap, drawW, drawH)
                val shader = BitmapShader(scaled, Shader.TileMode.REPEAT, Shader.TileMode.CLAMP)
                val matrix = android.graphics.Matrix()
                matrix.setTranslate(dx, dy)
                shader.setLocalMatrix(matrix)
                paint.shader = shader
                // 纵向只铺一行，横向铺满命中段
                canvas.drawRect(startX, dy, endX, dy + drawH, paint)
                paint.shader = null
            }
            HighlightRuleCss.TILE_REPEAT_Y -> {
                val scaled = scaledTiledBitmap(column.bgImage, bitmap, drawW, drawH)
                val shader = BitmapShader(scaled, Shader.TileMode.CLAMP, Shader.TileMode.REPEAT)
                val matrix = android.graphics.Matrix()
                matrix.setTranslate(dx, dy)
                shader.setLocalMatrix(matrix)
                paint.shader = shader
                // 横向只铺一列，纵向铺满行高
                canvas.drawRect(dx, top, dx + drawW, bottom, paint)
                paint.shader = null
            }
            else -> {
                val scaled = scaledTiledBitmap(column.bgImage, bitmap, drawW, drawH)
                val shader = BitmapShader(scaled, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
                val matrix = android.graphics.Matrix()
                matrix.setTranslate(dx, dy)
                shader.setLocalMatrix(matrix)
                paint.shader = shader
                canvas.drawRect(startX, top, endX, bottom, paint)
                paint.shader = null
            }
        }
        canvas.restore()
        PaintPool.recycle(paint)
    }

    /** 平铺前按目标尺寸缩小/放大，复用它处同一份位图缓存 */
    private fun scaledTiledBitmap(key: String, bitmap: Bitmap, w: Float, h: Float): Bitmap {
        val iw = w.toInt().coerceAtLeast(1)
        val ih = h.toInt().coerceAtLeast(1)
        if (iw == bitmap.width && ih == bitmap.height) return bitmap
        return getScaledBitmap("${key}_css${iw}x$ih", bitmap, iw, ih)
    }

    /**
     * 触发行重绘，同时刷新页面缓存
     */
    fun invalidate() {
        invalidateSelf()
        textPage.invalidate()
    }

    /**
     * 仅触发行自身缓存失效
     */
    fun invalidateSelf() {
        canvasRecorder.invalidate()
    }

    /**
     * 释放 Canvas 录制器资源
     */
    fun recycleRecorder() {
        canvasRecorder.recycle()
    }

    /**
     * 静态常量和兼容性检测
     */
    @SuppressLint("NewApi")
    companion object {
        val emptyTextLine = TextLine()
        private val atLeastApi26 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
        val atLeastApi28 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
        private val atLeastApi35 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM
        private val bgPaddingTop = 1.dpToPx().toFloat()
        private val bgPaddingBottom = 1.dpToPx().toFloat()
        private val waveAmplitude = 3.dpToPx().toFloat()
        private val waveLength = 12.dpToPx().toFloat()
        private val doubleLineGap = 3.dpToPx().toFloat()
        private val searchRadius = 5.dpToPx().toFloat()
        private val searchPadding = 1.dpToPx().toFloat()
        private val einkUnderlineWidth = 1.dpToPx().toFloat()
        private val bgBitmapCache = android.util.LruCache<String, Bitmap>(16 * 1024 * 1024)
        private val bgScaledBitmapCache = android.util.LruCache<String, Bitmap>(8 * 1024 * 1024)

        /** 智能策略借用邻接空白时只取其中的一部分，给后面那个字留出余量 */
        private const val SMART_BLANK_RATIO = 0.8f

        /**
         * 智能策略的最小外扩量（em）：一点空白都借不到时（中文密排、行末等）也要留出这么一点，
         * 否则目标矩形刚好等于匹配文字的外框，四角装饰只能压在自己匹配到的字上，
         * 表现为"背景包不住文字"。
         */
        private const val SMART_MIN_BLEED_RATIO = 0.1f
        private val bgSampleWidth by lazy {
            appCtx.resources.displayMetrics.widthPixels
        }
        private val bgSampleHeight by lazy {
            appCtx.resources.displayMetrics.heightPixels
        }

        fun getBgBitmap(path: String): Bitmap? {
            if (path.isBlank()) return null
            bgBitmapCache.get(path)?.let { return it }
            val bitmap = loadBgBitmap(path) ?: return null
            bgBitmapCache.put(path, bitmap)
            return bitmap
        }

        /**
         * 按分割比例换算出的左右四角厚度（位图像素，返回 `[左, 右]`），并按 [limit] 夹一次。
         *
         * 与 [drawNineSlice] 的切分口径一致（含"强制模式按可用空间夹一次"这一步），
         * 供排版阶段估算"强制"策略要给邻字让出多少空间——两边用量必须一致，否则推开的
         * 距离与背景实际外扩量对不上。
         */
        fun nineSliceSideWidth(
            bitmap: Bitmap,
            npLeft: Float,
            npRight: Float,
            limit: Float,
        ): FloatArray {
            val bw = bitmap.width
            if (bw <= 0) return floatArrayOf(0f, 0f)
            val rightCutX = bw - (bw * npRight.coerceIn(0f, 1f)).roundToInt()
            val leftCutX = (bw * npLeft.coerceIn(0f, 1f)).roundToInt().coerceAtMost(rightCutX)
            return floatArrayOf(
                leftCutX.toFloat().coerceAtMost(limit),
                (bw - rightCutX).toFloat().coerceAtMost(limit),
            )
        }

        /**
         * 手动九宫格绘制：按 [npLeft]/[npTop]/[npRight]/[npBottom]（占位图宽高比例，0-1，
         * 左右相加、上下相加不超过 1）把位图切成 3×3，四个角保持原始尺寸，四条边与中心分别拉伸。
         *
         * 四角一律画在目标矩形内部（对齐 .9.png 语义），目标矩形 = 匹配区 + 自动外扩 + 手动间距：
         * - [bleedMode] 决定**自动外扩**量：[HighlightRule.BLEED_STRICT] 不外扩；
         *   [HighlightRule.BLEED_SMART] 只占用邻接空白（水平借 [leftBlankWidth]/[rightBlankWidth]，
         *   垂直借 [verticalBlankSpace]，即一半行距）；[HighlightRule.BLEED_FORCE] 按四角厚度外扩，
         *   即原来的"向外包裹文字"行为，可能压到相邻未匹配文字。
         * - [spacingLeft]/[spacingRight]/[spacingTop]/[spacingBottom] 为手动微调（调用方已换算成像素）：
         *   正数把背景向外撑大、离文字更远，负数向内收；与自动外扩叠加，所以"严格 + 正间距"也仍是
         *   用户主动往外撑。
         * 目标矩形放不下两侧边框时按比例收缩，避免短匹配 / 大间距时绘制区域失控。
         * 行末/行首的角装饰溢出由排版期预留解决（见 TextChapterLayout 的 wrapEndBleed），
         * 绘制层不做特殊处理。
         */
        fun drawNineSlice(
            bitmap: Bitmap,
            canvas: Canvas,
            left: Float,
            top: Float,
            right: Float,
            bottom: Float,
            npLeft: Float,
            npTop: Float,
            npRight: Float,
            npBottom: Float,
            bleedMode: Int,
            leftBlankWidth: Float,
            rightBlankWidth: Float,
            verticalBlankSpace: Float,
            maxBleedX: Float,
            spacingLeft: Float,
            spacingRight: Float,
            spacingTop: Float,
            spacingBottom: Float,
        ) {
            val bw = bitmap.width
            val bh = bitmap.height
            if (bw <= 0 || bh <= 0) return
            // 切割点先按 0-1 换算，交叉（比例之和超 1 的异常数据）时压回保证三段单调
            val rightCutX = bw - (bw * npRight.coerceIn(0f, 1f)).roundToInt()
            val leftCutX = (bw * npLeft.coerceIn(0f, 1f)).roundToInt().coerceAtMost(rightCutX)
            val rightCutY = bh - (bh * npBottom.coerceIn(0f, 1f)).roundToInt()
            val leftCutY = (bh * npTop.coerceIn(0f, 1f)).roundToInt().coerceAtMost(rightCutY)
            val srcX = intArrayOf(0, leftCutX, rightCutX, bw)
            val srcY = intArrayOf(0, leftCutY, rightCutY, bh)
            var leftW = srcX[1].toFloat()
            var rightW = (bw - srcX[2]).toFloat()
            var topH = srcY[1].toFloat()
            var bottomH = (bh - srcY[2]).toFloat()
            // 强制模式的外扩量取四角厚度，但必须先按可用空间夹一次：四角厚度是**位图原始像素**，
            // 与字号无关（1024px 宽的图、npTop=0.1 就是上下各 100px），不夹会铺满整行并压到上下行。
            // 水平上限 [maxBleedX]（一个字宽）、垂直上限 [verticalBlankSpace]（半格行距）。
            if (bleedMode == HighlightRule.BLEED_FORCE) {
                leftW = leftW.coerceAtMost(maxBleedX)
                rightW = rightW.coerceAtMost(maxBleedX)
                topH = topH.coerceAtMost(verticalBlankSpace)
                bottomH = bottomH.coerceAtMost(verticalBlankSpace)
            }
            // 两侧厚度之和超过匹配区时按比例收缩（与拆分前的口径一致，短匹配 / 大图时不失控）
            val matchW = right - left
            val matchH = bottom - top
            val horizontalFixed = leftW + rightW
            if (horizontalFixed > matchW && horizontalFixed > 0f) {
                val ratio = matchW / horizontalFixed
                leftW *= ratio
                rightW *= ratio
            }
            val verticalFixed = topH + bottomH
            if (verticalFixed > matchH && verticalFixed > 0f) {
                val ratio = matchH / verticalFixed
                topH *= ratio
                bottomH *= ratio
            }
            // 自动外扩量：按策略决定（[maxBleedX] 就是一个字宽，即字号）
            val smartMinBleed = maxBleedX * SMART_MIN_BLEED_RATIO
            val bleedLeft: Float
            val bleedRight: Float
            val bleedTop: Float
            val bleedBottom: Float
            when (bleedMode) {
                HighlightRule.BLEED_FORCE -> {
                    bleedLeft = leftW
                    bleedRight = rightW
                    bleedTop = topH
                    bleedBottom = bottomH
                }
                HighlightRule.BLEED_STRICT -> {
                    bleedLeft = 0f
                    bleedRight = 0f
                    bleedTop = 0f
                    bleedBottom = 0f
                }
                else -> {
                    // 借到的空白只取其中一部分；借不到时用最小外扩兜底，保证目标矩形比文字外框大一点
                    bleedLeft = maxOf(leftBlankWidth * SMART_BLANK_RATIO, smartMinBleed)
                    bleedRight = maxOf(rightBlankWidth * SMART_BLANK_RATIO, smartMinBleed)
                    bleedTop = maxOf(verticalBlankSpace, smartMinBleed)
                    bleedBottom = maxOf(verticalBlankSpace, smartMinBleed)
                }
            }
            // 四角/边条装饰只能占用"这一侧实际让出来的空隙"（自动外扩 + 手动间距）：
            // 超出部分会画到匹配文字上面，看起来就像背景没包住自己的文字。
            // 强制模式的空隙本来就等于四角自身，这里等价于不夹；严格模式不外扩也不夹，
            // 保持"只覆盖匹配文字"的原有观感。
            val marginLeft = (bleedLeft + spacingLeft).coerceAtLeast(0f)
            val marginRight = (bleedRight + spacingRight).coerceAtLeast(0f)
            val marginTop = (bleedTop + spacingTop).coerceAtLeast(0f)
            val marginBottom = (bleedBottom + spacingBottom).coerceAtLeast(0f)
            if (bleedMode != HighlightRule.BLEED_STRICT) {
                leftW = leftW.coerceAtMost(marginLeft)
                rightW = rightW.coerceAtMost(marginRight)
                topH = topH.coerceAtMost(marginTop)
                bottomH = bottomH.coerceAtMost(marginBottom)
            }
            // 目标矩形 = 匹配区 + 自动外扩 + 手动间距（正数向外撑、负数向内收）。
            // 强制模式会外扩到邻字上方，排版阶段已把邻字推开（见 TextChapterLayout.computeNeighborPush）
            val frameLeft = left - bleedLeft - spacingLeft
            val frameRight = right + bleedRight + spacingRight
            val frameTop = top - bleedTop - spacingTop
            val frameBottom = bottom + bleedBottom + spacingBottom
            if (frameRight - frameLeft <= 0f || frameBottom - frameTop <= 0f) return
            val dstX = floatArrayOf(frameLeft, frameLeft + leftW, frameRight - rightW, frameRight)
            val dstY = floatArrayOf(frameTop, frameTop + topH, frameBottom - bottomH, frameBottom)
            val paint = PaintPool.obtain()
            paint.style = android.graphics.Paint.Style.FILL
            paint.isAntiAlias = true
            paint.isFilterBitmap = true
            // 切片共享的边界若只是恰好贴合，两侧切片各自做抗锯齿会在拼接处留下半透明的
            // "切线"，底下的页面背景（尤其背景图片）会从缝里透出来。内部边界各向外扩半个
            // 像素让相邻切片互相叠压，拼缝处始终被完整覆盖；外框边缘保持原位不动。
            val seamOverlap = 0.5f
            for (row in 0..2) {
                for (col in 0..2) {
                    if (srcX[col] == srcX[col + 1] ||
                        srcY[row] == srcY[row + 1] ||
                        dstX[col] == dstX[col + 1] ||
                        dstY[row] == dstY[row + 1]
                    ) {
                        continue
                    }
                    canvas.drawBitmap(
                        bitmap,
                        android.graphics.Rect(srcX[col], srcY[row], srcX[col + 1], srcY[row + 1]),
                        android.graphics.RectF(
                            if (col == 0) dstX[col] else dstX[col] - seamOverlap,
                            if (row == 0) dstY[row] else dstY[row] - seamOverlap,
                            if (col == 2) dstX[col + 1] else dstX[col + 1] + seamOverlap,
                            if (row == 2) dstY[row + 1] else dstY[row + 1] + seamOverlap,
                        ),
                        paint,
                    )
                }
            }
            PaintPool.recycle(paint)
        }

        private fun openBgImageStream(path: String): java.io.InputStream? = try {
            when {
                path.startsWith("assets://") -> appCtx.assets.open(path.removePrefix("assets://"))
                path.startsWith("content://") ->
                    appCtx.contentResolver.openInputStream(android.net.Uri.parse(path))
                else -> {
                    val file = java.io.File(path)
                    if (file.exists()) {
                        file.inputStream()
                    } else {
                        val assetPath = if (path.startsWith("bg/")) path else "bg/$path"
                        kotlin.runCatching { appCtx.assets.open(assetPath) }.getOrNull()
                    }
                }
            }
        } catch (e: Exception) {
            null
        }

        private fun getScaledBitmap(path: String, source: Bitmap, width: Int, height: Int): Bitmap {
            if (width <= 0 || height <= 0) return source
            val key = "${path}_${width}_$height"
            bgScaledBitmapCache.get(key)?.let { return it }
            val scaled = Bitmap.createScaledBitmap(source, width, height, true)
            bgScaledBitmapCache.put(key, scaled)
            return scaled
        }

        private fun loadBgBitmap(path: String): Bitmap? = try {
            val ctx = appCtx
            if (path.startsWith("assets://")) {
                val assetPath = path.removePrefix("assets://")
                ctx.assets.open(assetPath).use { input ->
                    decodeSampledBitmap(input)
                }
            } else if (path.startsWith("content://")) {
                val uri = android.net.Uri.parse(path)
                ctx.contentResolver.openInputStream(uri)?.use { input ->
                    decodeSampledBitmap(input)
                }
            } else {
                val file = java.io.File(path)
                if (file.exists()) {
                    decodeSampledBitmapFile(path)
                } else {
                    val assetPath = if (path.startsWith("bg/")) path else "bg/$path"
                    kotlin.runCatching {
                        ctx.assets.open(assetPath).use { input ->
                            decodeSampledBitmap(input)
                        }
                    }.getOrNull()
                }
            }
        } catch (e: Exception) {
            null
        }

        private fun decodeSampledBitmap(input: java.io.InputStream): Bitmap? {
            val buffered = if (input.markSupported()) input else java.io.BufferedInputStream(input)
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            buffered.mark(buffered.available())
            BitmapFactory.decodeStream(buffered, null, options)
            options.inSampleSize = calculateInSampleSize(options, bgSampleWidth, bgSampleHeight)
            options.inJustDecodeBounds = false
            buffered.reset()
            return BitmapFactory.decodeStream(buffered, null, options)
        }

        private fun decodeSampledBitmapFile(path: String): Bitmap? {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, options)
            options.inSampleSize = calculateInSampleSize(options, bgSampleWidth, bgSampleHeight)
            options.inJustDecodeBounds = false
            return BitmapFactory.decodeFile(path, options)
        }

        private fun calculateInSampleSize(
            options: BitmapFactory.Options,
            reqWidth: Int,
            reqHeight: Int,
        ): Int {
            val (height, width) = options.outHeight to options.outWidth
            var inSampleSize = 1
            if (height > reqHeight || width > reqWidth) {
                val halfHeight = height / 2
                val halfWidth = width / 2
                while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
                    inSampleSize *= 2
                }
            }
            return inSampleSize
        }

        fun clearBgBitmapCache() {
            bgBitmapCache.evictAll()
            bgScaledBitmapCache.evictAll()
        }

        fun copyBgImageToInternal(context: android.content.Context, sourcePath: String): String? {
            if (sourcePath.startsWith("assets://")) return sourcePath
            return try {
                val dir = java.io.File(context.filesDir, "bg_images")
                if (!dir.exists()) dir.mkdirs()
                val hash = Integer.toHexString(sourcePath.hashCode()).replace("-", "n")
                val ext = sourcePath.substringAfterLast('.', "png")
                val fileName = "bg_$hash.$ext"
                val destFile = java.io.File(dir, fileName)
                if (destFile.exists()) return destFile.absolutePath
                if (sourcePath.startsWith("content://")) {
                    val uri = android.net.Uri.parse(sourcePath)
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        java.io.FileOutputStream(destFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                } else {
                    val srcFile = java.io.File(sourcePath)
                    if (srcFile.exists()) {
                        srcFile.inputStream().use { input ->
                            java.io.FileOutputStream(destFile).use { output ->
                                input.copyTo(output)
                            }
                        }
                    } else {
                        return sourcePath
                    }
                }
                destFile.absolutePath
            } catch (e: Exception) {
                sourcePath
            }
        }

        fun cleanupUnusedBgImages(context: android.content.Context, usedPaths: Set<String>) {
            val dir = java.io.File(context.filesDir, "bg_images")
            if (!dir.exists()) return
            dir.listFiles()?.forEach { file ->
                if (file.absolutePath !in usedPaths) {
                    bgBitmapCache.remove(file.absolutePath)
                    file.delete()
                }
            }
        }
        private val wordSpacingWorking by lazy {
            // issue 3785 3846
            val paint = PaintPool.obtain()
            val text = "一二 三"
            val width1 = paint.measureText(text)
            try {
                paint.wordSpacing = 10f
                val width2 = paint.measureText(text)
                width2 - width1 == 10f
            } catch (e: NoSuchMethodError) {
                false
            } finally {
                PaintPool.recycle(paint)
            }
        }
    }
}
