package io.legado.app.help.config

import android.graphics.Color
import kotlin.math.PI

/**
 * 高亮规则 CSS 用到的常量。
 *
 * 这些值同时被解析器与绘制层使用：解析器把 CSS 关键字折算成常量，
 * 绘制层按常量分支，避免两处各写一套字符串判断。
 */
object HighlightRuleCss {

    /** background-repeat 的取值 */
    const val TILE_REPEAT = 0
    const val TILE_NO_REPEAT = 1
    const val TILE_REPEAT_X = 2
    const val TILE_REPEAT_Y = 3

    /** background-size 的取值，FIT_NONE 表示沿用规则原有适配方式 */
    const val FIT_NONE = 0
    const val FIT_FILL = 1
    const val FIT_COVER = 2
    const val FIT_CONTAIN = 3

    /** transform 的取值：只影响绘制，不参与排版测量 */
    const val TRANSFORM_NONE = 0
    const val TRANSFORM_ROTATE = 1
    const val TRANSFORM_SCALE = 2
    const val TRANSFORM_TRANSLATE = 3
    const val TRANSFORM_SKEW_X = 4
    const val TRANSFORM_SKEW_Y = 5

    /** text-decoration-style 的取值，与 [HighlightRule.underlineMode] 的实线/虚线/波浪/双线档位对齐 */
    const val DECO_SOLID = 1
    const val DECO_DASHED = 2
    const val DECO_WAVY = 3
    const val DECO_DOUBLE = 4

    /**
     * 九宫格外扩策略。
     *
     * 与 [io.legado.app.ui.book.read.config.highlight.HighlightRule] 的同名常量取值一致；
     * 这里镜像一份是因为 help 层不反向依赖 ui 层，而解析结果要给渲染侧直接用。
     */
    const val BLEED_STRICT = 0
    const val BLEED_SMART = 1
    const val BLEED_FORCE = 2

    /** 命中字距/命中行行距的上限（px），与 [io.legado.app.ui.book.read.config.highlight.HighlightRuleStore.MAX_MATCH_SPACING] 对齐 */
    const val MAX_MATCH_SPACING = 120f
}

/**
 * transform 子集。
 *
 * 只在绘制阶段对命中段做画布变换，**不改变测量宽度与行高**，所以旋转/缩放后
 * 文字可能超出行框压到相邻行——这是"仅绘制变换"的固有代价，换来的是排版体系无需改动。
 */
data class CssTransform(
    val kind: Int = HighlightRuleCss.TRANSFORM_NONE,
    val x: Float = 0f,
    val y: Float = 0f,
)

/**
 * 高亮规则 CSS 真源的解析结果。
 *
 * 所有字段可空：null 表示 CSS 没写这个属性，渲染时沿用 [io.legado.app.ui.book.read.config.highlight.HighlightRule]
 * 里的原字段，因此把一段只写 `color` 的 CSS 贴进老规则，其余样式仍然保留。
 *
 * 颜色占位符（`{primaryColor}`、`{primaryColor|a:0.15}`）在解析阶段就换成具体色值，
 * 由调用方传入的 resolver 提供，解析器本身不依赖阅读配置。
 */
data class HighlightRuleCssStyle(
    val color: Int? = null,
    val backgroundColor: Int? = null,
    /** 本地背景图路径；空串表示显式声明了 `background-image: none` */
    val backgroundImage: String? = null,
    val bgTileMode: Int? = null,
    val bgFit: Int? = null,
    /** -1..1：相对可偏移范围的横向位置，left=-1、center=0、right=1 */
    val bgOffsetX: Float? = null,
    /** -1..1：纵向位置，top=-1、center=0、bottom=1 */
    val bgOffsetY: Float? = null,
    /** background-size 显式倍数，仅在给定百分比/尺寸时换算 */
    val bgScale: Float? = null,
    /**
     * 九宫格四边分割比例（0..1），来自 `legado-nine-slice`。
     *
     * 四边同时给出才算声明，任一边缺失则整组忽略——单边有意义但拆开写没有，
     * 缺一边时按"没写这个属性"处理，避免渲染出比例不完整的九宫格。
     * 声明了这组值同时也意味着适配方式选九宫格。
     */
    val npLeft: Float? = null,
    val npTop: Float? = null,
    val npRight: Float? = null,
    val npBottom: Float? = null,
    /** 九宫格外扩策略，取值 [HighlightRuleCss.BLEED_STRICT] 等 */
    val bleedMode: Int? = null,
    /** 命中字距（px）：命中段左侧邻字之间留白 */
    val letterSpacingBefore: Float? = null,
    /** 命中字距（px）：命中段右侧邻字之间留白 */
    val letterSpacingAfter: Float? = null,
    /** 命中行上方行距（px）；声明即视为启用命中行行距 */
    val lineSpacingTop: Float? = null,
    /** 命中行下方行距（px） */
    val lineSpacingBottom: Float? = null,
    /** padding 四边，单位 em（与规则 bgSpacing* 同口径），正数向外扩 */
    val paddingLeftEm: Float? = null,
    val paddingRightEm: Float? = null,
    val paddingTopEm: Float? = null,
    val paddingBottomEm: Float? = null,
    val fontWeight: Int? = null,
    val italic: Boolean? = null,
    val underlineMode: Int? = null,
    val underlineColor: Int? = null,
    /** 线的粗细（dp），对应 text-decoration-thickness */
    val underlineWidthDp: Float? = null,
    /** 下划线离文字的距离（dp），对应 text-underline-offset */
    val underlineOffsetDp: Float? = null,
    /** 边框粗细（dp），`border` 系列最终折算成方框下划线 */
    val borderWidthDp: Float? = null,
    /** 边框颜色 */
    val borderColor: Int? = null,
    /** 圆角半径（em），背景色块用 */
    val borderRadiusEm: Float? = null,
    /** 整体不透明度 0..1 */
    val opacity: Float? = null,
    /** 半高背景（荧光笔），背景只覆盖文字下半部分 */
    val halfHeightBg: Boolean? = null,
    /** display:none：命中段不绘制 */
    val displayNone: Boolean? = null,
    val transform: CssTransform? = null,
) {
    val isEmpty: Boolean
        get() = color == null &&
            backgroundColor == null &&
            backgroundImage == null &&
            bgTileMode == null &&
            bgFit == null &&
            bgOffsetX == null &&
            bgOffsetY == null &&
            bgScale == null &&
            npLeft == null &&
            npTop == null &&
            npRight == null &&
            npBottom == null &&
            bleedMode == null &&
            letterSpacingBefore == null &&
            letterSpacingAfter == null &&
            lineSpacingTop == null &&
            lineSpacingBottom == null &&
            paddingLeftEm == null &&
            paddingRightEm == null &&
            paddingTopEm == null &&
            paddingBottomEm == null &&
            fontWeight == null &&
            italic == null &&
            underlineMode == null &&
            underlineColor == null &&
            underlineWidthDp == null &&
            underlineOffsetDp == null &&
            borderWidthDp == null &&
            borderColor == null &&
            borderRadiusEm == null &&
            opacity == null &&
            halfHeightBg == null &&
            displayNone == null &&
            transform == null
}

/**
 * 高亮规则的 CSS 解析器。
 *
 * 高亮规则本身就描述"一段命中的文字"，没有 DOM、也没有级联，所以选择器不参与匹配：
 * 整段 CSS 里所有声明块按出现顺序合并，后面的覆盖前面的。这样用户既可以只写
 * `color: red; background-color: #ffe;`，也可以直接粘贴参考文档里的
 * `[rule="对话"] { ... }` 块。
 *
 * ## 支持范围
 *
 * 文字：color / font-weight / font-style / text-decoration(-line/-style/-color/
 * -thickness) / text-underline-offset / opacity。
 * 背景：background / background-color / background-image / background-repeat /
 * background-position / background-size。
 * 盒模型：padding(-left/top/right/bottom) / border(-width/-style/-color) / border-radius。
 * 其它：display（只认 none）/ transform。
 *
 * ## 本地扩展属性
 *
 * 标准 CSS 无法表达、但规则里存在的样式，用 `legado-` 前缀表达，一条样式串即可完整描述规则：
 *
 * - `legado-nine-slice: 10% 8% 12% 6%`：九宫格四边分割比例（左 上 右 下），
 *   写四个即视为适配方式选九宫格；也接受 `72 36 102 60 / 144 108` 像素写法
 *   （第二段是原图尺寸，折算成比例）。
 * - `legado-nine-slice-bleed: smart`：外扩策略，取值 strict / smart / force。
 * - `legado-letter-spacing-before|after: 2px`：命中段两侧留白。
 * - `legado-line-spacing-top|bottom: 2px`：命中行上下行距，声明即启用。
 *
 * ## 不支持（自绘 Canvas 无法表达，写了会被忽略）
 *
 * font-size、line-height、`letter-spacing`（逐字加宽会破坏排版测量；命中段两端的留白
 * 用上面的 `legado-letter-spacing-*`）、display 的 block / inline-block、float、
 * animation / @keyframes、box-shadow、linear-gradient / radial-gradient、多重背景、
 * `.名字 { }` 分块（项目没有命名分组与 replacement）、`url(builtin:名字)`（项目没有内置素材库，只认本地路径）。
 *
 * ## 动态颜色占位符
 *
 * 支持一组成员：`{textColor}` `{backgroundColor}` `{primaryColor}` /
 * `{accentColor}` `{mutedColor}` `{roleColor}`，以及 `|a:0.15` 透明度后缀。
 * 解析器不自己取色，由 [parse] 的 `colorResolver` 回调提供。
 */
object HighlightRuleCssParser {

    /** 无单位与 px 折算 em 的基准字号 */
    private const val BASE_FONT_PX = 16f

    private val commentRegex = "/\\*[\\s\\S]*?\\*/".toRegex()
    private val blockRegex = "\\{([^{}]*)\\}".toRegex()
    private val placeholderRegex = "\\{[^{}]*\\}".toRegex()

    /** 占位符哨兵：正常 CSS 里不会出现的控制字符，替换后不参与分块匹配 */
    private const val PLACEHOLDER_MARK = '\u0001'

    private val placeholderIndexRegex = "\u0001(\\d+)\u0001".toRegex()
    private val propertyRegex = "^[a-zA-Z-]+$".toRegex()
    private val urlRegex = "url\\(\\s*['\"]?([^'\")]+?)['\"]?\\s*\\)".toRegex(RegexOption.IGNORE_CASE)
    private val funcRegex = "([a-zA-Z]+)\\s*\\(([^)]*)\\)".toRegex()
    private val numberWithUnitRegex = "^\\s*(-?\\d+(?:\\.\\d+)?)\\s*([a-zA-Z%]*)\\s*$".toRegex()

    /**
     * @param colorResolver 把 `{primaryColor}` / `{primaryColor|a:0.15}` 解析成具体色值；
     *   返回 null 表示这个占位符不认识，该声明被忽略。不传则所有占位符都按忽略处理。
     */
    fun parse(
        css: String?,
        colorResolver: ((String) -> Int?)? = null,
    ): HighlightRuleCssStyle? {
        if (css.isNullOrBlank()) return null
        // 占位符 `{textColor}` 与声明块同形，直接丢给分块正则会被当成一个块，
        // 于是 `background-color: {primaryColor}` 这类写法整段落空。先换成不含花括号的哨兵，
        // 分块完再换回来。
        val placeholders = ArrayList<String>()
        val masked = placeholderRegex.replace(css.replace(commentRegex, "")) { match ->
            placeholders.add(match.value)
            "$PLACEHOLDER_MARK${placeholders.size - 1}$PLACEHOLDER_MARK"
        }
        val body = blockRegex.findAll(masked)
            .joinToString(";") { it.groupValues[1] }
            .ifBlank { masked }
            .let { restorePlaceholders(it, placeholders) }
        val declarations = splitDeclarations(body)
        if (declarations.isEmpty()) return null

        var color: Int? = null
        var backgroundColor: Int? = null
        var backgroundImage: String? = null
        var tile: Int? = null
        var fit: Int? = null
        var offsetX: Float? = null
        var offsetY: Float? = null
        var scale: Float? = null
        var npLeft: Float? = null
        var npTop: Float? = null
        var npRight: Float? = null
        var npBottom: Float? = null
        var bleedMode: Int? = null
        var letterSpacingBefore: Float? = null
        var letterSpacingAfter: Float? = null
        var lineSpacingTop: Float? = null
        var lineSpacingBottom: Float? = null
        var padLeft: Float? = null
        var padRight: Float? = null
        var padTop: Float? = null
        var padBottom: Float? = null
        var fontWeight: Int? = null
        var italic: Boolean? = null
        var decoLine: Int? = null
        var decoStyle: Int? = null
        var underlineColor: Int? = null
        var underlineWidth: Float? = null
        var underlineOffset: Float? = null
        var borderWidthDp: Float? = null
        var borderColor: Int? = null
        var borderRadiusEm: Float? = null
        var opacity: Float? = null
        var halfHeight: Boolean? = null
        var displayNone: Boolean? = null
        var transform: CssTransform? = null

        declarations.forEach { (property, value) ->
            when (property) {
                "color" -> parseColor(value, colorResolver)?.let { color = it }
                "background-color" -> parseColor(value, colorResolver)?.let { backgroundColor = it }
                "background-image" -> backgroundImage = parseBackgroundImage(value) ?: backgroundImage
                "background-repeat" -> parseRepeat(value)?.let { tile = it }
                "background-position" -> parsePosition(value)?.let {
                    offsetX = it.first
                    offsetY = it.second
                }
                "background-size" -> parseSize(value)?.let {
                    fit = it.fit
                    it.scale?.let { s -> scale = s }
                }
                "background" -> parseBackground(value, colorResolver)?.let { shorthand ->
                    shorthand.color?.let { backgroundColor = it }
                    shorthand.image?.let { backgroundImage = it }
                    shorthand.tile?.let { tile = it }
                    shorthand.fit?.let { fit = it }
                    shorthand.scale?.let { scale = it }
                    shorthand.offsetX?.let { offsetX = it }
                    shorthand.offsetY?.let { offsetY = it }
                }
                "reeden-background-height" -> {
                    val v = value.trim().lowercase()
                    halfHeight = v == "half" || v == "50%"
                }
                "legado-nine-slice", "reeden-background-nine-slice" -> {
                    parseNineSlice(value)?.let { ratios ->
                        npLeft = ratios[0]
                        npTop = ratios[1]
                        npRight = ratios[2]
                        npBottom = ratios[3]
                    }
                }
                "legado-nine-slice-bleed" -> parseBleed(value)?.let { bleedMode = it }
                "legado-letter-spacing-before" -> toMatchSpacing(value)?.let { letterSpacingBefore = it }
                "legado-letter-spacing-after" -> toMatchSpacing(value)?.let { letterSpacingAfter = it }
                "legado-line-spacing-top" -> toMatchSpacing(value)?.let { lineSpacingTop = it }
                "legado-line-spacing-bottom" -> toMatchSpacing(value)?.let { lineSpacingBottom = it }
                "padding" -> parsePadding(value)?.let { p ->
                    padTop = p[0]
                    padRight = p[1]
                    padBottom = p[2]
                    padLeft = p[3]
                }
                "padding-left" -> toEm(value)?.let { padLeft = it }
                "padding-right" -> toEm(value)?.let { padRight = it }
                "padding-top" -> toEm(value)?.let { padTop = it }
                "padding-bottom" -> toEm(value)?.let { padBottom = it }
                "font-weight" -> parseFontWeight(value)?.let { fontWeight = it }
                "font-style" -> italic = value.lowercase() in setOf("italic", "oblique")
                "text-decoration" -> parseDecorationShorthand(value, colorResolver)?.let {
                    decoLine = it.line
                    decoStyle = it.style
                    it.color?.let { c -> underlineColor = c }
                }
                "text-decoration-line" -> parseDecorationLine(value)?.let { decoLine = it }
                "text-decoration-style" -> parseDecorationStyle(value)?.let { decoStyle = it }
                "text-decoration-color" -> parseColor(value, colorResolver)?.let { underlineColor = it }
                "text-decoration-thickness" -> toDp(value)?.let { underlineWidth = it }
                "text-underline-offset" -> toDp(value)?.let { underlineOffset = it }
                "border", "border-top", "border-right", "border-bottom", "border-left" ->
                    parseBorder(value, colorResolver)?.let {
                        borderWidthDp = it.widthDp
                        it.color?.let { c -> borderColor = c }
                    }
                "border-width", "border-top-width", "border-right-width",
                "border-bottom-width", "border-left-width",
                -> toDp(value)?.let { borderWidthDp = it }
                "border-color", "border-top-color", "border-right-color",
                "border-bottom-color", "border-left-color",
                -> parseColor(value, colorResolver)?.let { borderColor = it }
                "border-style", "border-top-style", "border-right-style",
                "border-bottom-style", "border-left-style",
                -> if (value.lowercase() in setOf("none", "hidden")) borderWidthDp = 0f
                "border-radius" -> toEm(value)?.let { borderRadiusEm = it }
                "opacity" -> value.trim().toFloatOrNull()?.let { opacity = it.coerceIn(0f, 1f) }
                "display" -> displayNone = value.equals("none", ignoreCase = true)
                "transform" -> parseTransform(value)?.let { transform = it }
            }
        }

        // 边框与下划线是同一套绘制能力（方框），有边框时改用方框档位
        val underlineMode = when {
            borderWidthDp != null && borderWidthDp > 0f -> 8
            decoLine == null -> null
            decoLine == 6 -> 6
            decoStyle != null -> decoStyle
            else -> 1
        }

        val style = HighlightRuleCssStyle(
            color = color,
            backgroundColor = backgroundColor,
            backgroundImage = backgroundImage,
            bgTileMode = tile,
            bgFit = fit,
            bgOffsetX = offsetX,
            bgOffsetY = offsetY,
            bgScale = scale,
            npLeft = npLeft,
            npTop = npTop,
            npRight = npRight,
            npBottom = npBottom,
            bleedMode = bleedMode,
            letterSpacingBefore = letterSpacingBefore,
            letterSpacingAfter = letterSpacingAfter,
            lineSpacingTop = lineSpacingTop,
            lineSpacingBottom = lineSpacingBottom,
            paddingLeftEm = padLeft,
            paddingRightEm = padRight,
            paddingTopEm = padTop,
            paddingBottomEm = padBottom,
            fontWeight = fontWeight,
            italic = italic,
            underlineMode = underlineMode,
            underlineColor = underlineColor,
            underlineWidthDp = underlineWidth,
            underlineOffsetDp = underlineOffset,
            borderWidthDp = borderWidthDp,
            borderColor = borderColor,
            borderRadiusEm = borderRadiusEm,
            opacity = opacity,
            halfHeightBg = halfHeight,
            displayNone = displayNone,
            transform = transform,
        )
        return style.takeIf { !it.isEmpty }
    }

    /**
     * 把哨兵换回 `{...}`，让 [parseColor] 收到原始占位符。
     *
     * 下标取不到时替换成空串：宁可这一条声明解析失败，也不要留一个哨兵字符进颜色值。
     */
    private fun restorePlaceholders(text: String, placeholders: List<String>): String {
        if (placeholders.isEmpty()) return text
        return placeholderIndexRegex.replace(text) { match ->
            placeholders.getOrNull(match.groupValues[1].toIntOrNull() ?: -1).orEmpty()
        }
    }

    /**
     * 按分号切声明、再按第一个冒号切属性与值。
     *
     * 不能用 `属性名\s*:` 直接全文扫描：`url(file:///a.png)` 里的 `file:` 会被当成属性名。
     * 按"第一个冒号"切分可以让 `background-image: url(file:///a.png)` 正确落位；
     * 顺带丢弃属性名不像 CSS 属性的片段。
     *
     * 换行也算分隔符：标准 CSS 要求分号收尾，但手写和从别处粘贴的样式经常一条一行不带分号，
     * 只认分号会把整段粘成一条声明。
     */
    private fun splitDeclarations(body: String): List<Pair<String, String>> {
        val result = ArrayList<Pair<String, String>>()
        body.split(";", "\n").forEach { raw ->
            val colon = raw.indexOf(':')
            if (colon <= 0) return@forEach
            val property = raw.substring(0, colon).trim().lowercase()
            val value = raw.substring(colon + 1).trim()
            if (property.isEmpty() || value.isEmpty()) return@forEach
            if (!propertyRegex.matches(property)) return@forEach
            result.add(property to value)
        }
        return result
    }

    private data class SizeResult(val fit: Int, val scale: Float? = null)

    private data class BgShorthand(
        val color: Int? = null,
        val image: String? = null,
        val tile: Int? = null,
        val fit: Int? = null,
        val scale: Float? = null,
        val offsetX: Float? = null,
        val offsetY: Float? = null,
    )

    private data class BorderResult(val widthDp: Float, val color: Int? = null)

    private data class DecorationResult(
        val line: Int? = null,
        val style: Int? = null,
        val color: Int? = null,
    )

    /** `background-image: url(...)` 只接受本地路径；`none` 表示清空 */
    private fun parseBackgroundImage(value: String): String? {
        if (value.equals("none", ignoreCase = true)) return ""
        val raw = urlRegex.find(value)?.groupValues?.get(1)?.trim() ?: return null
        if (raw.isEmpty()) return null
        // 网络地址与内置素材需要额外下载/打包，绘制层拿不到，直接忽略而不是留一个永远画不出来的路径
        if (raw.startsWith("http://", true) || raw.startsWith("https://", true)) return null
        if (raw.startsWith("builtin:", true)) return null
        // 渐变无法用位图背景表达
        if (raw.contains("gradient", true)) return null
        return raw
    }

    private fun parseRepeat(value: String): Int? = when (value.trim().lowercase()) {
        "repeat" -> HighlightRuleCss.TILE_REPEAT
        "no-repeat" -> HighlightRuleCss.TILE_NO_REPEAT
        "repeat-x" -> HighlightRuleCss.TILE_REPEAT_X
        "repeat-y" -> HighlightRuleCss.TILE_REPEAT_Y
        else -> null
    }

    /** 位置折算成 -1..1；只认关键字与百分比，像素值按背景框不可知忽略 */
    private fun parsePosition(value: String): Pair<Float, Float>? {
        val parts = value.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (parts.isEmpty()) return null
        if (parts.size == 1) {
            return when (parts[0]) {
                "left" -> -1f to 0f
                "right" -> 1f to 0f
                "top" -> 0f to -1f
                "bottom" -> 0f to 1f
                "center" -> 0f to 0f
                else -> keywordOffset(parts[0])?.let { it to it }
            }
        }
        val x = keywordOffset(parts[0]) ?: return null
        val y = keywordOffset(parts[1]) ?: return null
        return x to y
    }

    private fun keywordOffset(token: String): Float? = when (token) {
        "left", "top" -> -1f
        "center" -> 0f
        "right", "bottom" -> 1f
        else -> token.removeSuffix("%").toFloatOrNull()?.let { percent ->
            // 0%→-1、50%→0、100%→1
            ((percent / 100f) * 2f - 1f).coerceIn(-1f, 1f)
        }
    }

    private fun parseSize(value: String): SizeResult? = when (value.trim().lowercase()) {
        "cover" -> SizeResult(HighlightRuleCss.FIT_COVER)
        "contain" -> SizeResult(HighlightRuleCss.FIT_CONTAIN)
        "auto" -> null
        else -> {
            val parts = value.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            when {
                // 100% 100% 等价于把图拉满命中框
                parts.size == 2 && parts[0].startsWith("100%") && parts[1].startsWith("100%") ->
                    SizeResult(HighlightRuleCss.FIT_FILL)
                // 百分比宽度：按比例缩放，高度自适应
                parts.isNotEmpty() -> parts[0].removeSuffix("%").toFloatOrNull()
                    ?.let { SizeResult(HighlightRuleCss.FIT_NONE, (it / 100f).coerceIn(0.1f, 5f)) }
                else -> null
            }
        }
    }

    /** padding 简写：1/2/3/4 值分别按 CSS 的上/右/下/左展开 */
    private fun parsePadding(value: String): Array<Float>? {
        val tokens = value.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return null
        val values = tokens.map { toEm(it) ?: return null }
        return when (values.size) {
            1 -> arrayOf(values[0], values[0], values[0], values[0])
            2 -> arrayOf(values[0], values[1], values[0], values[1])
            3 -> arrayOf(values[0], values[1], values[2], values[1])
            else -> arrayOf(values[0], values[1], values[2], values[3])
        }
    }

    /**
     * 长度折算成 em。
     *
     * `em` 直接用；`px`/`dp`/无单位按 16px 基准换算；`%` 对 padding 没有参照，
     * 按 16px 基准当百分比处理。超出 ±2em 的值截断。
     */
    private fun toEm(value: String): Float? {
        val match = numberWithUnitRegex.matchEntire(value) ?: return null
        val number = match.groupValues[1].toFloatOrNull() ?: return null
        return when (match.groupValues[2].lowercase()) {
            "em" -> number.coerceIn(-2f, 2f)
            "px", "dp", "dip", "" -> (number / BASE_FONT_PX).coerceIn(-2f, 2f)
            else -> null
        }
    }

    /** 线宽/偏移按 dp 存，项目画笔本身用 dp */
    private fun toDp(value: String): Float? {
        val match = numberWithUnitRegex.matchEntire(value) ?: return null
        val number = match.groupValues[1].toFloatOrNull() ?: return null
        return when (match.groupValues[2].lowercase()) {
            "px", "dp", "dip", "" -> number.coerceIn(0f, 20f)
            "em" -> (number * BASE_FONT_PX).coerceIn(0f, 20f)
            else -> null
        }
    }

    /**
     * 命中间距按 px 存，上限比线宽宽松得多（[HighlightRuleCss.MAX_MATCH_SPACING]）。
     *
     * 负数没有意义：命中段只会向外撑开，收窄要改文字位置，属于排版层的事。
     */
    private fun toMatchSpacing(value: String): Float? {
        val match = numberWithUnitRegex.matchEntire(value) ?: return null
        val number = match.groupValues[1].toFloatOrNull() ?: return null
        val px = when (match.groupValues[2].lowercase()) {
            "px", "dp", "dip", "" -> number
            "em" -> number * BASE_FONT_PX
            else -> return null
        }
        return px.coerceIn(0f, HighlightRuleCss.MAX_MATCH_SPACING)
    }

    /**
     * 九宫格四边分割比例。
     *
     * 两种写法：
     * - `10% 8% 12% 6%`：直接给百分比，最直观；
     * - `72 36 102 60 / 144 108`：第一段是像素内缩、第二段是原图尺寸，
     *   按边折算成比例；第二段缺失或非正数时，四个数按「≤1 当比例、其余当百分比」解释。
     *
     * 左右相加超过 100% 会把这一对等比压回 100%，与控件里的约束一致；四边都参与绘制，
     * 缺任一边都不成立，所以返回值固定是长度 4 的数组。
     */
    private fun parseNineSlice(value: String): FloatArray? {
        val groups = value.split("/").map { it.trim() }.filter { it.isNotEmpty() }
        val insets = groups.firstOrNull()
            ?.split(Regex("\\s+"))
            ?.filter { it.isNotEmpty() }
            ?: return null
        if (insets.size != 4) return null
        val source = groups.getOrNull(1)
            ?.split(Regex("\\s+"))
            ?.mapNotNull { it.toFloatOrNull() }
            ?.takeIf { it.size == 2 && it[0] > 0f && it[1] > 0f }
        val ratios = FloatArray(4)
        insets.forEachIndexed { index, token ->
            val percent = token.endsWith("%")
            val number = token.removeSuffix("%").toFloatOrNull() ?: return null
            val ratio = when {
                percent -> number / 100f
                source != null -> number / (if (index % 2 == 0) source[0] else source[1])
                number <= 1f -> number
                else -> number / 100f
            }
            ratios[index] = ratio.coerceIn(0f, 0.9f)
        }
        val horizontal = ratios[0] + ratios[2]
        if (horizontal > 1f) {
            ratios[0] /= horizontal
            ratios[2] /= horizontal
        }
        val vertical = ratios[1] + ratios[3]
        if (vertical > 1f) {
            ratios[1] /= vertical
            ratios[3] /= vertical
        }
        return ratios
    }

    /** 外扩策略：三个关键字，或直接给 0/1/2 */
    private fun parseBleed(value: String): Int? = when (value.trim().lowercase()) {
        "strict" -> HighlightRuleCss.BLEED_STRICT
        "smart", "auto" -> HighlightRuleCss.BLEED_SMART
        "force" -> HighlightRuleCss.BLEED_FORCE
        else -> value.trim().toIntOrNull()?.takeIf { it in 0..2 }
    }

    private fun parseFontWeight(value: String): Int? = when (value.trim().lowercase()) {
        "normal" -> 400
        "bold", "bolder" -> 700
        "lighter" -> 300
        else -> value.trim().toIntOrNull()?.takeIf { it in 100..900 }
    }

    private fun parseDecorationLine(value: String): Int? {
        val lower = value.lowercase()
        return when {
            lower.contains("none") -> 0
            lower.contains("line-through") -> 6
            lower.contains("underline") -> 1
            lower.contains("overline") -> 1
            else -> null
        }
    }

    private fun parseDecorationStyle(value: String): Int? = when (value.trim().lowercase()) {
        "solid" -> HighlightRuleCss.DECO_SOLID
        "dashed" -> HighlightRuleCss.DECO_DASHED
        "dotted" -> HighlightRuleCss.DECO_DASHED
        "wavy" -> HighlightRuleCss.DECO_WAVY
        "double" -> HighlightRuleCss.DECO_DOUBLE
        else -> null
    }

    /** `text-decoration: underline wavy green`：一行里同时给出线型、样式和颜色 */
    private fun parseDecorationShorthand(value: String, resolver: ((String) -> Int?)?): DecorationResult? {
        val tokens = value.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return null
        var line: Int? = null
        var style: Int? = null
        var color: Int? = null
        tokens.forEach { token ->
            when {
                token.lowercase() in setOf("none", "underline", "line-through", "overline") ->
                    line = parseDecorationLine(token)
                parseDecorationStyle(token) != null -> style = parseDecorationStyle(token)
                parseColor(token, resolver) != null -> color = parseColor(token, resolver)
            }
        }
        if (line == null && style == null && color == null) return null
        return DecorationResult(line, style, color)
    }

    /** `border: 1px solid #f00`：宽度 + 样式 + 颜色，样式只用于判定是否画线 */
    private fun parseBorder(value: String, resolver: ((String) -> Int?)?): BorderResult? {
        val tokens = value.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return null
        if (tokens.size == 1 && tokens[0].equals("none", ignoreCase = true)) {
            return BorderResult(0f)
        }
        var width: Float? = null
        var color: Int? = null
        tokens.forEach { token ->
            if (token.lowercase() in setOf("solid", "dashed", "dotted", "double", "none")) return@forEach
            val parsedColor = parseColor(token, resolver)
            if (parsedColor != null) {
                color = parsedColor
                return@forEach
            }
            if (width == null) toDp(token)?.let { width = it }
        }
        // 只写颜色/样式不写宽度时按 1dp 处理
        return BorderResult(width ?: 1f, color)
    }

    /**
     * `background` 复合简写。
     *
     * 只有一种 `url(...)`、一个 repeat 关键字、一个 position、`/` 后的 size 会被识别；
     * 颜色可以出现在任意位置。渐变与多层背景忽略。
     */
    private fun parseBackground(value: String, resolver: ((String) -> Int?)?): BgShorthand? {
        val lower = value.lowercase()
        if (lower == "none") return BgShorthand(image = "")
        // 多层背景用逗号分隔，只取第一层
        val firstLayer = value.substringBefore(",").trim()
        var rest = firstLayer
        var image: String? = null
        urlRegex.find(firstLayer)?.let { match ->
            image = parseBackgroundImage(match.value)
            rest = rest.replace(match.value, " ")
        }
        val slash = rest.indexOf('/')
        val positionPart: String
        val sizePart: String?
        if (slash >= 0) {
            positionPart = rest.substring(0, slash)
            sizePart = rest.substring(slash + 1)
        } else {
            positionPart = rest
            sizePart = null
        }
        var color: Int? = null
        var tile: Int? = null
        var fit: Int? = null
        var scale: Float? = null
        val positionTokens = ArrayList<String>()
        positionPart.split(Regex("\\s+")).forEach { token ->
            val t = token.trim()
            if (t.isEmpty()) return@forEach
            val parsedColor = parseColor(t, resolver)
            when {
                parsedColor != null -> color = parsedColor
                parseRepeat(t) != null -> tile = parseRepeat(t)
                t in setOf("left", "right", "top", "bottom", "center") ||
                    t.endsWith("%") -> positionTokens.add(t)
                t.toFloatOrNull() != null -> positionTokens.add(t)
            }
        }
        val offset = positionTokens.takeIf { it.isNotEmpty() }
            ?.joinToString(" ")
            ?.let { parsePosition(it) }
        sizePart?.let { part ->
            parseSize(part.trim())?.let {
                fit = it.fit
                scale = it.scale
            }
        }
        if (color == null && image == null && tile == null && fit == null && offset == null) {
            return null
        }
        return BgShorthand(color, image, tile, fit, scale, offset?.first, offset?.second)
    }

    private fun parseTransform(value: String): CssTransform? {
        val match = funcRegex.find(value) ?: return null
        val name = match.groupValues[1].lowercase()
        val args = match.groupValues[2].split(",").map { it.trim() }.filter { it.isNotEmpty() }
        return when (name) {
            "rotate" -> parseAngle(args.getOrNull(0))?.let {
                CssTransform(HighlightRuleCss.TRANSFORM_ROTATE, x = it)
            }
            "scale" -> {
                val sx = args.getOrNull(0)?.toFloatOrNull() ?: return null
                val sy = args.getOrNull(1)?.toFloatOrNull() ?: sx
                CssTransform(
                    HighlightRuleCss.TRANSFORM_SCALE,
                    sx.coerceIn(0.2f, 4f),
                    sy.coerceIn(0.2f, 4f),
                )
            }
            "translate" -> {
                val tx = parsePx(args.getOrNull(0)) ?: return null
                val ty = parsePx(args.getOrNull(1)) ?: 0f
                CssTransform(
                    HighlightRuleCss.TRANSFORM_TRANSLATE,
                    tx.coerceIn(-60f, 60f),
                    ty.coerceIn(-60f, 60f),
                )
            }
            "translatey" -> {
                val ty = parsePx(args.getOrNull(0)) ?: return null
                CssTransform(HighlightRuleCss.TRANSFORM_TRANSLATE, 0f, ty.coerceIn(-60f, 60f))
            }
            "translatex" -> {
                val tx = parsePx(args.getOrNull(0)) ?: return null
                CssTransform(HighlightRuleCss.TRANSFORM_TRANSLATE, tx.coerceIn(-60f, 60f), 0f)
            }
            "skewx" -> parseAngle(args.getOrNull(0))?.let {
                CssTransform(HighlightRuleCss.TRANSFORM_SKEW_X, x = it.coerceIn(-80f, 80f))
            }
            "skewy" -> parseAngle(args.getOrNull(0))?.let {
                CssTransform(HighlightRuleCss.TRANSFORM_SKEW_Y, y = it.coerceIn(-80f, 80f))
            }
            else -> null
        }
    }

    private fun parseAngle(value: String?): Float? {
        if (value == null) return null
        val match = numberWithUnitRegex.matchEntire(value) ?: return null
        val number = match.groupValues[1].toFloatOrNull() ?: return null
        return when (match.groupValues[2].lowercase()) {
            "rad" -> number * 180f / PI.toFloat()
            "turn" -> number * 360f
            "grad" -> number * 0.9f
            else -> number
        }
    }

    private fun parsePx(value: String?): Float? {
        if (value == null) return null
        val match = numberWithUnitRegex.matchEntire(value) ?: return null
        return match.groupValues[1].toFloatOrNull()
    }

    /**
     * 颜色：动态占位符 → 命名色 → hex。
     *
     * 占位符交给 [resolver]，返回 null 说明不认识，这条声明整体忽略。
     */
    private fun parseColor(value: String, resolver: ((String) -> Int?)?): Int? {
        val trimmed = value.trim()
        if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
            return resolver?.invoke(trimmed)
        }
        val named = when (trimmed.lowercase()) {
            "red" -> "#FF0000"
            "green" -> "#008000"
            "blue" -> "#0000FF"
            "black" -> "#000000"
            "white" -> "#FFFFFF"
            "gray", "grey" -> "#808080"
            "yellow" -> "#FFFF00"
            "orange" -> "#FFA500"
            "purple" -> "#800080"
            "pink" -> "#FFC0CB"
            "cyan", "aqua" -> "#00FFFF"
            "magenta", "fuchsia" -> "#FF00FF"
            "brown" -> "#A52A2A"
            "gold" -> "#FFD700"
            "transparent" -> "#00000000"
            else -> trimmed
        }
        return try {
            Color.parseColor(named)
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
