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
 * 标题的装饰线：下划线、上划线、删除线。
 *
 * 与 [TitleBoxStyle] 同属标题的绘制装饰，区别是它按**每一行**画（标题折成多行时每行都带），
 * 而 [TitleBoxStyle] 只挂在标题块首行、覆盖整块。
 *
 * 坐标由调用方给出（`draw` 的 canvas 已平移到本行 lineTop），这里只负责在基线上下把线画出来：
 * 上划线贴 ascent，删除线落在字身中部，下划线在基线下方 [underlineOffset] 处。
 * 四条长度单位都是 px，dp 换算在 [io.legado.app.ui.book.read.page.provider.ChapterProvider] 里完成。
 */
@Keep
data class TitleDecoration(
    val underline: Boolean = false,
    val overline: Boolean = false,
    val lineThrough: Boolean = false,
    /** 1 实线、2 虚线、3 波浪、4 双线；与高亮 `underlineMode` 的档位一致 */
    val lineStyle: Int = STYLE_SOLID,
    val color: Int = 0,
    /** 线宽（px） */
    val thickness: Float = 0f,
    /** 下划线相对基线的偏移（px），正数向下 */
    val underlineOffset: Float = 0f,
) {

    val isEmpty: Boolean
        get() = !underline && !overline && !lineThrough

    /**
     * @param baseline 本行基线（相对 lineTop）
     * @param ascent 字体上沿（负值），用于定位上划线
     * @param textSize 字号，用于定位删除线
     */
    fun draw(
        canvas: Canvas,
        baseline: Float,
        left: Float,
        right: Float,
        ascent: Float,
        textSize: Float,
    ) {
        if (isEmpty || right <= left) return
        if (thickness <= 0f || Color.alpha(color) == 0) return
        val paint = PaintPool.obtain()
        paint.style = Paint.Style.STROKE
        paint.isAntiAlias = true
        paint.color = color
        paint.strokeWidth = thickness
        paint.strokeCap = Paint.Cap.BUTT
        if (underline) {
            drawLine(canvas, paint, left, baseline + underlineOffset, right)
        }
        if (overline) {
            // ascent 通常为负，直接加在基线上就是字身顶部
            drawLine(canvas, paint, left, baseline + ascent, right)
        }
        if (lineThrough) {
            drawLine(canvas, paint, left, baseline - textSize * THROUGH_RATIO, right)
        }
        PaintPool.recycle(paint)
    }

    private fun drawLine(canvas: Canvas, paint: Paint, left: Float, y: Float, right: Float) {
        when (lineStyle) {
            STYLE_DASHED -> {
                paint.pathEffect = DashPathEffect(
                    floatArrayOf(6f.dpToPx(), 4f.dpToPx()),
                    0f,
                )
                canvas.drawLine(left, y, right, y, paint)
                paint.pathEffect = null
            }

            STYLE_WAVY -> {
                canvas.drawPath(wavyPath(left, y, right), paint)
            }

            STYLE_DOUBLE -> {
                // 双线：两条细线夹着一条空白，总厚度与单线接近，视觉上不会更重
                val thin = (thickness * 0.5f).coerceAtLeast(1f.dpToPx().toFloat())
                val gap = 1.5f.dpToPx()
                paint.strokeWidth = thin
                canvas.drawLine(left, y - gap, right, y - gap, paint)
                canvas.drawLine(left, y + gap, right, y + gap, paint)
                paint.strokeWidth = thickness
            }

            else -> canvas.drawLine(left, y, right, y, paint)
        }
    }

    /** 波浪线：一个波长内上下各一次二次贝塞尔，与正文下划线的画法一致 */
    private fun wavyPath(left: Float, y: Float, right: Float): Path {
        val amplitude = 2f.dpToPx()
        val waveLength = 10f.dpToPx()
        val path = Path()
        path.moveTo(left, y)
        var x = left
        while (x < right) {
            val nextX = (x + waveLength).coerceAtMost(right)
            path.quadTo((x + nextX) / 2f, y - amplitude, nextX, y)
            x = nextX
            if (x < right) {
                val nextX2 = (x + waveLength).coerceAtMost(right)
                path.quadTo((x + nextX2) / 2f, y + amplitude, nextX2, y)
                x = nextX2
            }
        }
        return path
    }

    companion object {
        const val STYLE_SOLID = 1
        const val STYLE_DASHED = 2
        const val STYLE_WAVY = 3
        const val STYLE_DOUBLE = 4

        /** 删除线落在基线以上多少倍字号处（近似字身中部） */
        private const val THROUGH_RATIO = 0.28f
    }
}
