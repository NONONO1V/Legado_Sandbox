package io.legado.app.ui.book.read.page.entities

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import androidx.annotation.Keep
import io.legado.app.help.PaintPool
import io.legado.app.utils.dpToPx

/**
 * 章节标题「整体」这一部分的外框装饰。
 *
 * 坐标是相对**标题块首行的 lineTop**（TextLine.draw 的 canvas 已平移到该行的顶部），
 * 只有标题块首行持有它，绘制时先铺底再描边，随后的文字与下划线照常绘制在其上。
 *
 * CSS 的 padding 在这里表现为「框向文字外侧扩」，不改变标题行的排版宽度——标题行仍按整行宽
 * 折行，左右内边距只扩大框，不会让文字离框更远。这是自绘排版没有盒子树的固有限制，
 * 见 [io.legado.app.help.config.TitleCssParser] 的说明。
 *
 * 四条边可以各自不同宽、各自不同色（`border-left: 6px solid #333` 这类写法靠一条更粗、
 * 更醒目的左边做强调条）。四边同宽同色时走描边路径，圆角与虚线都保得住；
 * 否则改为「按边裁剪 + 填充环带」，**虚线会降级成实线**——填充路径画不出描边虚线效果。
 */
@Keep
data class TitleBoxStyle(
    val top: Float = 0f,
    val bottom: Float = 0f,
    val left: Float = 0f,
    val right: Float = 0f,
    val backgroundColor: Int = 0,
    /** 统一的边框宽度；四边宽度全为 0 时作为兜底 */
    val borderWidth: Float = 0f,
    val borderLeftWidth: Float = 0f,
    val borderRightWidth: Float = 0f,
    val borderTopWidth: Float = 0f,
    val borderBottomWidth: Float = 0f,
    /** 统一的边框色；单边色为 0（未声明）时回落到这里 */
    val borderColor: Int = 0,
    val borderLeftColor: Int = 0,
    val borderRightColor: Int = 0,
    val borderTopColor: Int = 0,
    val borderBottomColor: Int = 0,
    val dashed: Boolean = false,
    val radius: Float = 0f,
) {

    private val hasBackground: Boolean
        get() = Color.alpha(backgroundColor) != 0

    /** 四条边的实际宽度，顺序为左、右、上、下 */
    private val sideWidths: FloatArray
        get() {
            val l = borderLeftWidth.coerceAtLeast(0f)
            val r = borderRightWidth.coerceAtLeast(0f)
            val t = borderTopWidth.coerceAtLeast(0f)
            val b = borderBottomWidth.coerceAtLeast(0f)
            // 只给了统一宽度（老构造点或只有 `border` 简写）时四边同宽
            if (l == 0f && r == 0f && t == 0f && b == 0f && borderWidth > 0f) {
                return floatArrayOf(borderWidth, borderWidth, borderWidth, borderWidth)
            }
            return floatArrayOf(l, r, t, b)
        }

    /** 四条边的实际颜色，顺序同 [sideWidths]；未单独声明的边回落到 [borderColor] */
    private val sideColors: IntArray
        get() = intArrayOf(
            borderLeftColor.takeIf { Color.alpha(it) != 0 } ?: borderColor,
            borderRightColor.takeIf { Color.alpha(it) != 0 } ?: borderColor,
            borderTopColor.takeIf { Color.alpha(it) != 0 } ?: borderColor,
            borderBottomColor.takeIf { Color.alpha(it) != 0 } ?: borderColor,
        )

    private val hasBorder: Boolean
        get() = sideWidths.any { it > 0f } && sideColors.any { Color.alpha(it) != 0 }

    fun draw(canvas: Canvas) {
        if (right <= left || bottom <= top) return
        if (hasBackground) {
            val paint = PaintPool.obtain()
            paint.style = Paint.Style.FILL
            paint.isAntiAlias = true
            paint.color = backgroundColor
            drawShape(canvas, paint, 0f)
            PaintPool.recycle(paint)
        }
        if (!hasBorder) return
        val widths = sideWidths
        val colors = sideColors
        val uniform = widths.all { it == widths[0] } && colors.all { it == colors[0] }
        if (uniform) {
            drawUniformBorder(canvas, widths[0], colors[0])
        } else {
            drawPerSideBorder(canvas, widths, colors)
        }
    }

    /** 四边等宽同色：描边圆角矩形，右侧/下侧内缩半个线宽避免溢出 */
    private fun drawUniformBorder(canvas: Canvas, width: Float, color: Int) {
        val paint = PaintPool.obtain()
        paint.style = Paint.Style.STROKE
        paint.isAntiAlias = true
        paint.color = color
        paint.strokeWidth = width
        if (dashed) {
            paint.pathEffect = DashPathEffect(
                floatArrayOf(4f.dpToPx(), 3f.dpToPx()),
                0f,
            )
        }
        drawShape(canvas, paint, width / 2f)
        PaintPool.recycle(paint)
    }

    /**
     * 四边宽度或颜色不一致：取外轮廓与内轮廓的差集填充成环带，再按四条边的区域分别上色。
     *
     * 内轮廓四条边各内缩自己的宽度，圆角半径同步减掉最大的那条边宽——左边粗的强调条
     * 在圆角处会自然收窄，与手画的效果接近。颜色靠 `clipRect` 分区：同一条环带画四遍，
     * 每遍只在自己那条边的范围内可见，圆角因此保得住。
     *
     * 绘制顺序是上、右、下、左，角落归后画的那条边——左侧强调条会贯穿上下两端。
     */
    private fun drawPerSideBorder(canvas: Canvas, widths: FloatArray, colors: IntArray) {
        val lw = widths[0]
        val rw = widths[1]
        val tw = widths[2]
        val bw = widths[3]
        val outer = Path()
        outer.addRoundRect(left, top, right, bottom, radius, radius, Path.Direction.CW)
        val innerRadius = (radius - widths.max()).coerceAtLeast(0f)
        val inner = Path()
        inner.addRoundRect(
            left + lw,
            top + tw,
            right - rw,
            bottom - bw,
            innerRadius,
            innerRadius,
            Path.Direction.CW,
        )
        val ring = Path()
        ring.op(outer, inner, Path.Op.DIFFERENCE)
        val paint = PaintPool.obtain()
        paint.style = Paint.Style.FILL
        paint.isAntiAlias = true

        fun band(clipLeft: Float, clipTop: Float, clipRight: Float, clipBottom: Float, color: Int) {
            if (clipRight <= clipLeft || clipBottom <= clipTop) return
            if (Color.alpha(color) == 0) return
            canvas.save()
            canvas.clipRect(clipLeft, clipTop, clipRight, clipBottom)
            paint.color = color
            canvas.drawPath(ring, paint)
            canvas.restore()
        }

        band(left, top, right, top + tw, colors[2])
        band(right - rw, top, right, bottom, colors[1])
        band(left, bottom - bw, right, bottom, colors[3])
        band(left, top, left + lw, bottom, colors[0])
        PaintPool.recycle(paint)
    }

    private fun drawShape(canvas: Canvas, paint: Paint, inset: Float) {
        val l = left + inset
        val t = top + inset
        val r = right - inset
        val b = bottom - inset
        if (r <= l || b <= t) return
        if (radius > 0f) {
            canvas.drawRoundRect(l, t, r, b, radius, radius, paint)
        } else {
            canvas.drawRect(l, t, r, b, paint)
        }
    }
}
