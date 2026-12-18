package io.legado.app.ui.book.read.config.highlight

import io.legado.app.ui.theme.appRadius
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.util.LruCache
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.help.config.CssTransform
import io.legado.app.help.config.HighlightRuleCss
import io.legado.app.lib.theme.uiTypefaceForRole
import io.legado.app.ui.book.read.config.SvgPathParser
import io.legado.app.ui.book.read.page.entities.TextLine
import io.legado.app.ui.book.read.page.provider.HighlightFontCache
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.theme.UiFontRole
import io.legado.app.utils.dpToPx
import kotlin.math.tan
import androidx.compose.material3.MaterialTheme

/** 预览字号，与旧 `HighlightPreviewTextView.setTextSize(SP, 15f)` 一致 */
private val PreviewTextSize = 15.sp

/** 行与行之间的额外间距，对应旧 `setLineSpacing(density * 4f, 1f)` 的 add 分量 */
private val PreviewLineSpacing = 4.dp

/**
 * CSS 背景图按目标尺寸缩放后的副本。
 *
 * 键含路径与目标宽高：平铺时位图要缩到 `drawW × drawH` 才能让 `BitmapShader` 重复贴，
 * 同一预览反复重绘不该重复分配。阅读页有一份同样的缓存（`bgScaledBitmapCache`），
 * 那边是页面级绘制、条目更多；预览的目标尺寸只有命中段一种，条目极少。
 */
private val previewScaledBitmaps = object : LruCache<String, Bitmap>(2 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
}

/**
 * 高亮规则预览块。
 *
 * 不用 `AndroidView` 包 `TextView`：预览的全部内容（命中字距、命中行行距、九宫格背景图、
 * 四档下划线）都是自绘的，走控件只会多一层测量回调与 `Spannable` 中转。这里的分工是
 * 「[buildPreviewLayout] 算几何，[DrawScope] 按几何画」——宽度由 Compose 的约束直接给出，
 * 不再需要把构建推迟到 `onMeasure`。
 *
 * 编辑页与列表卡片共用同一份绘制：卡片那边传 [maxLines] 限行、把底色换成卡片的次级底
 * （[containerColor]）、去掉 [showBorder] 的描边，视觉上仍是原来那个浅底小方块。
 *
 * @param minHeight 卡片最小高度，悬浮预览比卡片里那份更矮；列表卡片传 0
 * @param textSize 预览字号，默认 15sp；列表卡片跟 `MaterialTheme.typography.bodyMedium`
 * @param contentPadding 内边距，卡片里比编辑页小一档
 * @param containerColor 底色，`Color.Unspecified` 表示用输入框底色
 * @param showBorder 是否画一圈描边，列表卡片已有外层容器，不需要
 * @param maxLines 最多排几行，超出末行补省略号
 */
@Composable
internal fun HighlightRulePreviewBlock(
    rule: HighlightRule,
    modifier: Modifier = Modifier,
    minHeight: Dp = 70.dp,
    textSize: TextUnit = PreviewTextSize,
    contentPadding: Dp = AppSpacing.md,
    containerColor: Color = Color.Unspecified,
    showBorder: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
) {

    val context = LocalContext.current
    val density = LocalDensity.current
    // 读一次界面字体：导入字体后预览跟着换，不用重开弹窗
    val fonts = LocalAppFonts.current
    val textColor = MaterialTheme.colorScheme.onSurface.toArgb()
    val baseTypeface = remember(fonts.body) { context.uiTypefaceForRole(UiFontRole.Body) }
    val textSizePx = with(density) { textSize.toPx() }
    val lineSpacingExtra = with(density) { PreviewLineSpacing.toPx() }
    val shape = RoundedCornerShape(appRadius())

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .clip(shape)
            .background(if (containerColor == Color.Unspecified) MaterialTheme.colorScheme.surfaceContainerHigh else containerColor)
            .then(if (showBorder) Modifier.border(1.dp, MaterialTheme.colorScheme.outline, shape) else Modifier)
            .padding(contentPadding),
    ) {
        // constraints 已扣掉上面的内边距，直接就是可用宽
        val widthPx = constraints.maxWidth.toFloat()
        // 主题色也进 key：CSS 里的 {textColor} 这类占位符按当前主题解析，换配色要跟着重算
        val style = remember(rule, textColor) { HighlightRuleStyle.from(rule) }
        val layout = remember(
            rule,
            style,
            widthPx,
            textColor,
            baseTypeface,
            textSizePx,
            lineSpacingExtra,
            maxLines,
        ) {
            buildPreviewLayout(
                rule = rule,
                style = style,
                defaultTextColor = textColor,
                baseTypeface = baseTypeface,
                textSizePx = textSizePx,
                width = widthPx,
                lineSpacingExtra = lineSpacingExtra,
                maxLines = maxLines,
            )
        }
        ComposeCanvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(with(density) { layout.height.toDp() }),
        ) {
            drawPreview(layout, style, textColor, baseTypeface, textSizePx)
        }
    }
}

/** 按排版结果逐行逐段绘制：背景 → 文字 → 装饰线，与阅读页的绘制顺序一致 */
private fun DrawScope.drawPreview(
    layout: PreviewLayout,
    style: HighlightRuleStyle,
    defaultTextColor: Int,
    baseTypeface: Typeface,
    textSizePx: Float,
) {
    if (layout.lines.isEmpty()) return
    val matchTypeface = if (style.font.isNotBlank()) {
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
    val matchPaint = TextPaint(basePaint).apply {
        typeface = matchTypeface
        color = style.textColor ?: defaultTextColor
    }
    val accentColor = style.resolvedAccentColor

    drawIntoCanvas { canvas ->
        val native = canvas.nativeCanvas
        layout.lines.forEach { line ->
            line.runs.forEach { run ->
                if (run.matched) {
                    // display:none 的命中段整段不画，连背景一起省掉
                    if (style.displayNone) return@forEach
                    drawRunBackground(native, style, line, run, textSizePx)
                }
                drawRunText(native, style, line, run, if (run.matched) matchPaint else basePaint)
                if (run.matched && style.underlineMode != 0 && style.underlineMode != 7) {
                    drawRunDecoration(native, style, accentColor, line, run)
                }
            }
        }
    }
}

/**
 * 命中段背景。
 *
 * 与阅读页一样分两趟：先底色、再把背景图盖上去。图里有透明像素时会透出底色，
 * 所以「图优先、有图就不画底色」在这里是错的——阅读页从不会跳过底色。
 */
private fun drawRunBackground(
    canvas: Canvas,
    style: HighlightRuleStyle,
    line: PreviewLine,
    run: PreviewRun,
    textSizePx: Float,
) {
    drawRunBgColor(canvas, style, line, run, textSizePx)
    val bitmap = if (style.bgImage.isNotBlank()) TextLine.getBgBitmap(style.bgImage) else null
    if (bitmap != null) {
        drawRunBgImage(canvas, style, line, run, bitmap, textSizePx)
    }
}

/** 纯色底色：支持半高（荧光笔）与圆角 */
private fun drawRunBgColor(
    canvas: Canvas,
    style: HighlightRuleStyle,
    line: PreviewLine,
    run: PreviewRun,
    textSizePx: Float,
) {
    val bgColor = style.bgColor ?: return
    val paint = Paint().apply {
        this.style = Paint.Style.FILL
        this.color = bgColor
        isAntiAlias = true
    }
    val rectHeight = line.bottom - line.top
    // 半高背景（荧光笔）：只覆盖行盒下半部分
    val top = if (style.halfHeightBg) line.top + rectHeight / 2f else line.top
    val radius = (style.borderRadiusEm * textSizePx).coerceAtLeast(0f)
    if (radius > 0f) {
        canvas.drawRoundRect(run.x, top, run.x + run.width, line.bottom, radius, radius, paint)
    } else {
        canvas.drawRect(run.x, top, run.x + run.width, line.bottom, paint)
    }
}

private fun drawRunBgImage(
    canvas: Canvas,
    style: HighlightRuleStyle,
    line: PreviewLine,
    run: PreviewRun,
    bitmap: Bitmap,
    textSizePx: Float,
) {
    val scale = style.bgImageScale.coerceIn(0.1f, 5f)
    // 与正文渲染同一基准：上下取文字上下界，不用行盒内缩
    val sliceTop = line.baseline + run.ascent
    val sliceBottom = line.baseline + run.descent
    val rectHeight = line.bottom - line.top
    val paint = Paint().apply {
        this.style = Paint.Style.FILL
        isAntiAlias = true
        isFilterBitmap = true
    }
    if (style.bgImageFit == HighlightRule.FIT_NINE_SLICE) {
        TextLine.drawNineSlice(
            bitmap = bitmap,
            canvas = canvas,
            left = run.x,
            top = sliceTop,
            right = run.x + run.width,
            bottom = sliceBottom,
            npLeft = style.npLeft,
            npTop = style.npTop,
            npRight = style.npRight,
            npBottom = style.npBottom,
            bleedMode = style.bgBleedMode,
            leftBlankWidth = run.leftBlank,
            rightBlankWidth = run.rightBlank,
            // 行盒里字形之外的空白（上下各一半），智能策略只在这些空里外扩
            verticalBlankSpace = ((line.bottom - line.top) - (run.descent - run.ascent))
                .coerceAtLeast(0f) / 2f,
            maxBleedX = textSizePx,
            spacingLeft = style.bgSpacingLeft * textSizePx,
            spacingRight = style.bgSpacingRight * textSizePx,
            spacingTop = style.bgSpacingTop * textSizePx,
            spacingBottom = style.bgSpacingBottom * textSizePx,
        )
        return
    }
    // 写了 CSS 背景属性就按 CSS 口径绘制，与阅读页的分支顺序一致：九宫格优先于 CSS
    if (style.hasCssBackground) {
        drawRunCssBackground(canvas, style, line, run, bitmap)
        return
    }
    when (style.bgImageFit) {
        // 拉伸：整图铺满命中宽高，再按比例缩放
        1 -> {
            val sw = run.width * scale
            val sh = rectHeight * scale
            val dx = run.x + (run.width - sw) / 2f
            val dy = line.top + (rectHeight - sh) / 2f
            canvas.save()
            canvas.clipRect(run.x, line.top, run.x + run.width, line.bottom)
            canvas.drawBitmap(bitmap, null, RectF(dx, dy, dx + sw, dy + sh), paint)
            canvas.restore()
        }
        // 裁剪：等比放大到盖满命中区，超出部分裁掉
        2 -> {
            val bw = bitmap.width.toFloat()
            val bh = bitmap.height.toFloat()
            val fitScale = (run.width / bw).coerceAtLeast(rectHeight / bh) * scale
            val scaledW = bw * fitScale
            val scaledH = bh * fitScale
            val dx = run.x + (run.width - scaledW) / 2f
            val dy = line.top + (rectHeight - scaledH) / 2f
            canvas.save()
            canvas.clipRect(run.x, line.top, run.x + run.width, line.bottom)
            canvas.drawBitmap(bitmap, null, RectF(dx, dy, dx + scaledW, dy + scaledH), paint)
            canvas.restore()
        }
        // 平铺：BitmapShader 重复贴，偏移对齐命中段左上角
        else -> {
            val tileBitmap = scaledBitmap(
                style.bgImage,
                bitmap,
                bitmap.width * scale,
                bitmap.height * scale,
            )
            val shader = BitmapShader(tileBitmap, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
            shader.setLocalMatrix(Matrix().apply { setTranslate(run.x, line.top) })
            paint.shader = shader
            canvas.drawRect(run.x, line.top, run.x + run.width, line.bottom, paint)
        }
    }
}

/**
 * 按 `background-size` / `background-repeat` / `background-position` 绘制背景图。
 *
 * 与 `bgImageFit` 的原生档位互斥：只有写了任一 CSS 背景属性才走这里（见 [HighlightRuleStyle.hasCssBackground]）。
 * 口径与阅读页 `TextLine.drawCssBackground` 一致——`background-position` 的 -1..1 映射到
 * 「容器尺寸减图像尺寸」的可偏移范围，图像大于容器时该值为负，方向自然与浏览器相反。
 */
private fun drawRunCssBackground(
    canvas: Canvas,
    style: HighlightRuleStyle,
    line: PreviewLine,
    run: PreviewRun,
    bitmap: Bitmap,
) {
    val rectWidth = run.width
    val rectHeight = line.bottom - line.top
    if (rectWidth <= 0f || rectHeight <= 0f) return
    val paint = Paint().apply {
        this.style = Paint.Style.FILL
        isAntiAlias = true
        isFilterBitmap = true
    }
    val bitmapWidth = bitmap.width.toFloat()
    val bitmapHeight = bitmap.height.toFloat()
    val scale = style.bgImageScale.coerceIn(0.1f, 5f)
    val drawWidth: Float
    val drawHeight: Float
    when (style.bgFit) {
        HighlightRuleCss.FIT_FILL -> {
            drawWidth = rectWidth
            drawHeight = rectHeight
        }

        HighlightRuleCss.FIT_COVER -> {
            val cover = maxOf(rectWidth / bitmapWidth, rectHeight / bitmapHeight)
            drawWidth = bitmapWidth * cover
            drawHeight = bitmapHeight * cover
        }

        HighlightRuleCss.FIT_CONTAIN -> {
            val contain = minOf(rectWidth / bitmapWidth, rectHeight / bitmapHeight)
            drawWidth = bitmapWidth * contain
            drawHeight = bitmapHeight * contain
        }

        // 未声明尺寸就按原图 × 缩放倍数，与原生平铺档位的默认宽高一致
        else -> {
            drawWidth = bitmapWidth * scale
            drawHeight = bitmapHeight * scale
        }
    }
    val dx = run.x + (style.bgOffsetX + 1f) / 2f * (rectWidth - drawWidth)
    val dy = line.top + (style.bgOffsetY + 1f) / 2f * (rectHeight - drawHeight)
    canvas.save()
    canvas.clipRect(run.x, line.top, run.x + rectWidth, line.bottom)
    when (style.bgTileMode) {
        HighlightRuleCss.TILE_NO_REPEAT -> canvas.drawBitmap(
            bitmap,
            null,
            RectF(dx, dy, dx + drawWidth, dy + drawHeight),
            paint,
        )

        // 横向重复：纵向只铺一行，横向铺满命中段
        HighlightRuleCss.TILE_REPEAT_X -> {
            paint.shader = repeatShader(
                style.bgImage,
                bitmap,
                drawWidth,
                drawHeight,
                dx,
                dy,
                repeatX = true,
            )
            canvas.drawRect(run.x, dy, run.x + rectWidth, dy + drawHeight, paint)
        }

        // 纵向重复：横向只铺一列，纵向铺满行盒
        HighlightRuleCss.TILE_REPEAT_Y -> {
            paint.shader = repeatShader(
                style.bgImage,
                bitmap,
                drawWidth,
                drawHeight,
                dx,
                dy,
                repeatX = false,
            )
            canvas.drawRect(dx, line.top, dx + drawWidth, line.bottom, paint)
        }

        else -> {
            paint.shader = repeatShader(
                style.bgImage,
                bitmap,
                drawWidth,
                drawHeight,
                dx,
                dy,
                repeatX = true,
                repeatY = true,
            )
            canvas.drawRect(run.x, line.top, run.x + rectWidth, line.bottom, paint)
        }
    }
    canvas.restore()
}

/** 构造按目标尺寸缩放的平铺着色器，偏移由 [dx] / [dy] 指定 */
private fun repeatShader(
    key: String,
    bitmap: Bitmap,
    width: Float,
    height: Float,
    dx: Float,
    dy: Float,
    repeatX: Boolean,
    repeatY: Boolean = false,
): BitmapShader {
    val scaled = scaledBitmap(key, bitmap, width, height)
    val shader = BitmapShader(
        scaled,
        if (repeatX) Shader.TileMode.REPEAT else Shader.TileMode.CLAMP,
        if (repeatY) Shader.TileMode.REPEAT else Shader.TileMode.CLAMP,
    )
    shader.setLocalMatrix(Matrix().apply { setTranslate(dx, dy) })
    return shader
}

/** 平铺前把位图缩到目标尺寸；尺寸没变就复用原图，避免多一次分配 */
private fun scaledBitmap(key: String, bitmap: Bitmap, width: Float, height: Float): Bitmap {
    val targetWidth = width.toInt().coerceAtLeast(1)
    val targetHeight = height.toInt().coerceAtLeast(1)
    if (targetWidth == bitmap.width && targetHeight == bitmap.height) return bitmap
    val cacheKey = "${key}_${targetWidth}x$targetHeight"
    previewScaledBitmaps.get(cacheKey)?.let { return it }
    return Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
        .also { previewScaledBitmaps.put(cacheKey, it) }
}

private fun drawRunText(
    canvas: Canvas,
    style: HighlightRuleStyle,
    line: PreviewLine,
    run: PreviewRun,
    paint: TextPaint,
) {
    // 斜体档位靠倾斜字形实现，没有装饰线
    val skew = if (run.matched && style.underlineMode == 7) -0.25f else 0f
    val oldSkew = paint.textSkewX
    paint.textSkewX = skew
    val transform = style.transform
        ?.takeIf { run.matched && it.kind != HighlightRuleCss.TRANSFORM_NONE }
    // transform 只包住字形：与阅读页一致，背景与装饰线在各自独立的绘制阶段，不跟着转
    if (transform != null) {
        canvas.save()
        applyPreviewTransform(canvas, transform, run.x, line.baseline)
    }
    canvas.drawText(run.text, run.x, line.baseline, paint)
    if (transform != null) canvas.restore()
    paint.textSkewX = oldSkew
}

/**
 * CSS transform：锚点取命中段左边缘与基线。
 *
 * [Canvas.skew] 的参数是 tan 值而不是角度，这里把 deg 换算过去；
 * 变换不参与测量，旋转/缩放后文字可能压到相邻行，与阅读页的固有代价相同。
 * 预览画布高度按排版结果给，向下平移或放大的部分会被卡片边界裁掉。
 */
private fun applyPreviewTransform(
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
            tan(Math.toRadians(transform.x.toDouble())).toFloat(),
            0f,
        )

        HighlightRuleCss.TRANSFORM_SKEW_Y -> canvas.skew(
            0f,
            tan(Math.toRadians(transform.y.toDouble())).toFloat(),
        )
    }
}

/** 装饰线：1 实线 / 2 虚线 / 3 波浪 / 4 双线 / 5 SVG / 6 删除线 / 8 方框 */
private fun drawRunDecoration(
    canvas: Canvas,
    style: HighlightRuleStyle,
    color: Int,
    line: PreviewLine,
    run: PreviewRun,
) {
    val paint = Paint().apply {
        this.color = color
        this.style = Paint.Style.STROKE
        strokeWidth = style.underlineWidth.dpToPx()
        isAntiAlias = true
    }
    val startX = run.x
    val endX = run.x + run.width
    val baseline = line.baseline
    val offsetPx = style.underlineOffset.toInt().dpToPx().toFloat()
    val lineY = baseline + offsetPx
    when (style.underlineMode) {
        1 -> canvas.drawLine(startX, lineY, endX, lineY, paint)

        2 -> {
            paint.pathEffect = DashPathEffect(floatArrayOf(10f, 10f), 0f)
            canvas.drawLine(startX, lineY, endX, lineY, paint)
        }

        3 -> {
            val amplitude = 3f.dpToPx()
            val waveLength = 12f.dpToPx()
            val path = Path().apply { moveTo(startX, lineY) }
            var currentX = startX
            while (currentX < endX) {
                val nextX = (currentX + waveLength).coerceAtMost(endX)
                path.quadTo((currentX + nextX) / 2f, lineY - amplitude, nextX, lineY)
                currentX = nextX
                if (currentX < endX) {
                    val nextX2 = (currentX + waveLength).coerceAtMost(endX)
                    path.quadTo((currentX + nextX2) / 2f, lineY + amplitude, nextX2, lineY)
                    currentX = nextX2
                }
            }
            canvas.drawPath(path, paint)
        }

        4 -> {
            val line2Y = lineY + 3f.dpToPx() + style.underlineWidth.dpToPx()
            canvas.drawLine(startX, lineY, endX, lineY, paint)
            canvas.drawLine(startX, line2Y, endX, line2Y, paint)
        }

        5 -> {
            val svgPath = style.underlineSvgPath
            if (svgPath.isNotBlank()) {
                SvgPathParser.parse(svgPath)?.let { path ->
                    canvas.save()
                    // SVG 图纸按 100×100 画，横向按命中宽等比铺开
                    canvas.translate(startX, baseline + 6f.dpToPx() - 50f)
                    canvas.scale(run.width / 100f, 1f)
                    canvas.drawPath(path, paint)
                    canvas.restore()
                }
            }
        }

        6 -> {
            val centerY = baseline + (run.ascent + run.descent) / 2f
            canvas.drawLine(startX, centerY, endX, centerY, paint)
        }

        8 -> {
            val pad = 1f.dpToPx()
            canvas.drawRect(
                startX,
                baseline + run.ascent - pad,
                endX,
                baseline + run.descent + pad,
                paint,
            )
        }
    }
}
