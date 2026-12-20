package io.legado.app.help.glide

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ApplicationThemeManager
import splitties.init.appCtx

/**
 * 通用默认封面图：没有自定义封面、也没有封面图集时使用的中性占位。
 *
 * 旧版是 `image_cover_default.png` 那张固定灰蓝插画，既不随主题变色，也和现代界面
 * 不搭。这里改为按当前主题色即时绘制：柔和衬底 + 极简书本轮廓 + 一小段强调色，
 * 与 Compose 侧 `BookCoverPlaceholder` 的排版占位同一套取色与装饰语言。
 *
 * 固定尺寸渲染，与控件实际像素无关（和 [HtmlCoverRenderer] 的 600×900 同一口径），
 * 由各控件的 centerCrop 负责适配。`BookCover.upDefaultCover()` 在主题/封面设置变化时
 * 会重建，所以配色不会残留旧主题。
 */
object CoverPlaceholderDrawable {

    private const val WIDTH = 300
    private const val HEIGHT = 400

    fun create(): BitmapDrawable {
        val scheme = ApplicationThemeManager.appColorScheme(AppConfig.isNightTheme)
        val surface = lerp(scheme.surfaceContainerLow, scheme.surfaceVariant, 0.45f).toArgb()
        val accent = scheme.primary.toArgb()
        val line = scheme.onSurfaceVariant.toArgb()
        val border = scheme.outlineVariant.toArgb()

        val bitmap = createBitmap(WIDTH, HEIGHT)
        val canvas = Canvas(bitmap)
        canvas.drawColor(surface)

        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
        }
        stroke.color = border
        stroke.strokeWidth = 2f
        canvas.drawRoundRect(
            RectF(2f, 2f, WIDTH - 2f, HEIGHT - 2f),
            12f,
            12f,
            stroke,
        )

        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
        val left = WIDTH * 0.12f
        val top = HEIGHT * 0.10f
        canvas.drawRoundRect(
            RectF(left, top, left + WIDTH * 0.02f, top + HEIGHT * 0.055f),
            3f,
            3f,
            fill,
        )

        stroke.color = line
        stroke.strokeWidth = 2.5f
        val bookWidth = WIDTH * 0.46f
        val bookHeight = HEIGHT * 0.34f
        val bookLeft = (WIDTH - bookWidth) / 2f
        val bookTop = HEIGHT * 0.36f
        canvas.drawRoundRect(
            RectF(bookLeft, bookTop, bookLeft + bookWidth, bookTop + bookHeight),
            8f,
            8f,
            stroke,
        )
        val spine = bookLeft + bookWidth * 0.16f
        canvas.drawLine(spine, bookTop + 6f, spine, bookTop + bookHeight - 6f, stroke)

        canvas.drawRoundRect(
            RectF(left, HEIGHT * 0.82f, left + WIDTH * 0.14f, HEIGHT * 0.82f + 3f),
            1.5f,
            1.5f,
            fill,
        )
        return BitmapDrawable(appCtx.resources, bitmap)
    }
}
