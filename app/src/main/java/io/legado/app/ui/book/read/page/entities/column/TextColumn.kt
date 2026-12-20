package io.legado.app.ui.book.read.page.entities.column

import android.graphics.Canvas
import android.graphics.Typeface
import android.os.Build
import androidx.annotation.Keep
import io.legado.app.help.PaintPool
import io.legado.app.help.config.CssTransform
import io.legado.app.help.config.HighlightRuleCss
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.ui.book.read.page.ContentTextView
import io.legado.app.ui.book.read.page.entities.TextLine
import io.legado.app.ui.book.read.page.entities.TextLine.Companion.emptyTextLine
import io.legado.app.ui.book.read.page.provider.ChapterProvider
import io.legado.app.ui.book.read.page.provider.HighlightFontCache

/**
 * 文字列
 */
@Keep
data class TextColumn(
    override var start: Float,
    override var end: Float,
    override val charData: String,
    override val textColor: Int? = null,
    override val underlineMode: Int = 0,
    override val underlineColor: Int? = null,
    override val underlineWidth: Float = 1f,
    override val underlineOffset: Float = 2f,
    override val underlineSvgPath: String = "",
    override val bgColor: Int? = null,
    override val bgImage: String = "",
    override val bgImageFit: Int = 0,
    override val bgImageScale: Float = 1f,
    override val npLeft: Float = 0.1f,
    override val npTop: Float = 0.1f,
    override val npRight: Float = 0.1f,
    override val npBottom: Float = 0.1f,
    override val bgBleedMode: Int = 1,
    override val bgSpacingLeft: Float = 0f,
    override val bgSpacingRight: Float = 0f,
    override val bgSpacingTop: Float = 0f,
    override val bgSpacingBottom: Float = 0f,
    override val fontPath: String = "",
    override val fontWeight: Int? = null,
    override val displayNone: Boolean = false,
    override val cssTileMode: Int = HighlightRuleCss.TILE_REPEAT,
    override val cssOffsetX: Float = 0f,
    override val cssOffsetY: Float = 0f,
    override val cssFit: Int = HighlightRuleCss.FIT_NONE,
    override val transform: CssTransform? = null,
    override val cssBorderRadiusEm: Float = 0f,
    override val cssHalfHeightBg: Boolean = false,
) : TextBaseColumn {

    override var textLine: TextLine = emptyTextLine

    override var selected: Boolean = false
        set(value) {
            if (field != value) {
                textLine.invalidate()
            }
            field = value
        }
    override var isSearchResult: Boolean = false
        set(value) {
            if (field != value) {
                textLine.invalidate()
                if (value) {
                    textLine.searchResultColumnCount++
                } else {
                    textLine.searchResultColumnCount--
                }
            }
            field = value
        }
    override var isCurrentSearchResult: Boolean = false
        set(value) {
            if (field != value) {
                textLine.invalidate()
            }
            field = value
        }

    override fun draw(view: ContentTextView, canvas: Canvas) {
        // display:none：命中段整段不绘制（文字、下划线、选中框都不画）
        if (displayNone) return
        // 优先取本行画笔：标题分段后的次行用缩放后的字号绘制，
        // 不能再按 isTitle 一律取首行标题画笔（测量与绘制必须同源）
        val srcPaint = textLine.lineTextPaint
            ?: if (textLine.isTitle) {
                ChapterProvider.titlePaint
            } else {
                ChapterProvider.contentPaint
            }
        val drawColor = if (textLine.isReadAloud || isSearchResult) {
            ReadBookConfig.textAccentColor
        } else if (textLine.isTitle) {
            // 高亮规则自带颜色时用它的；否则用本行画笔的颜色——三桶 CSS
            // （整体 / 章节序号 / 章名）已把颜色分别写进各自画笔，不能再按整体色覆盖
            textColor ?: srcPaint.color
        } else {
            textColor ?: ReadBookConfig.textColor
        }
        // 用池化副本绘制：变细擦除要临时改 style/color/strokeWidth、高亮字体要临时换 typeface，
        // 而 titlePaint/contentPaint 会被后台预渲染线程（TextPageRender）并发使用，
        // 改共享画笔会让对侧在同一窗口里画出"变细/变色"的字
        val textPaint = PaintPool.obtain()
        textPaint.set(srcPaint)
        if (textPaint.color != drawColor) {
            textPaint.color = drawColor
        }
        // 高亮规则指定字体时替换画笔字体（副本用完即回收，无需还原）
        if (fontPath.isNotEmpty()) {
            HighlightFontCache.getTypefaceFor(fontPath, textPaint.typeface)?.let {
                textPaint.typeface = it
            }
        }
        // CSS font-weight：在字体替换之后叠加，避免被高亮字体的原始字重顶掉
        fontWeight?.let { weight ->
            textPaint.typeface = createWeightTypeface(textPaint.typeface, weight)
        }
        val y = textLine.lineBase - textLine.lineTop
        if (underlineMode == 7) {
            textPaint.textSkewX = -0.25f
        }
        // CSS transform：只用 save/restore 包住绘制，测量与排版不受影响
        val cssTransform = transform
        if (cssTransform != null && cssTransform.kind != HighlightRuleCss.TRANSFORM_NONE) {
            canvas.save()
            applyCssTransform(canvas, cssTransform, start, y)
            drawTextInternal(canvas, textPaint, y, eraseBgColor())
            canvas.restore()
        } else {
            drawTextInternal(canvas, textPaint, y, eraseBgColor())
        }
        PaintPool.recycle(textPaint)
        if (selected && !isSearchResult) {
            canvas.drawRect(start, 0f, end, textLine.height, view.selectedPaint)
        }
    }

    private fun drawTextInternal(canvas: Canvas, textPaint: android.graphics.Paint, y: Float, eraseBg: Int?) {
        val x = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            val letterSpacing = textPaint.letterSpacing * textPaint.textSize
            start + letterSpacing * 0.5f
        } else {
            start
        }
        canvas.drawText(charData, x, y, textPaint)
        // 变细：用"字后面实际的颜色"擦掉字心边缘；drawThinStroke 内部会还原画笔
        ChapterProvider.drawThinStroke(canvas, textPaint, textLine.isTitle, charData, 0, charData.length, x, y, eraseBg)
    }

    /** 按字重生成 Typeface。API 28 以下没有可变字重，只能粗体/常规二选一 */
    private fun createWeightTypeface(base: Typeface?, weight: Int): Typeface {
        val safeBase = base ?: Typeface.DEFAULT
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Typeface.create(safeBase, weight.coerceIn(1, 1000), underlineMode == 7)
        } else {
            Typeface.create(
                safeBase,
                if (weight >= 600) Typeface.BOLD else Typeface.NORMAL,
            )
        }
    }

    /**
     * CSS transform：锚点取命中段左边缘与基线。
     *
     * [Canvas.skew] 的参数是 tan 值而不是角度，这里把 deg 换算过去。
     */
    private fun applyCssTransform(
        canvas: Canvas,
        transform: CssTransform,
        anchorX: Float,
        anchorY: Float,
    ) {
        when (transform.kind) {
            HighlightRuleCss.TRANSFORM_ROTATE -> canvas.rotate(transform.x, anchorX, anchorY)
            HighlightRuleCss.TRANSFORM_SCALE -> canvas.scale(transform.x, transform.y, anchorX, anchorY)
            HighlightRuleCss.TRANSFORM_TRANSLATE -> canvas.translate(transform.x, transform.y)
            HighlightRuleCss.TRANSFORM_SKEW_X -> canvas.skew(
                kotlin.math.tan(Math.toRadians(transform.x.toDouble())).toFloat(),
                0f,
            )
            HighlightRuleCss.TRANSFORM_SKEW_Y -> canvas.skew(
                0f,
                kotlin.math.tan(Math.toRadians(transform.y.toDouble())).toFloat(),
            )
        }
    }
}
