package io.legado.app.help.config

import android.graphics.Color
import kotlin.math.roundToInt

/**
 * 章节标题的一桶样式。
 *
 * 字段为 null 表示 CSS 未声明该项，绘制时回落到 [ReadBookConfig] 的对应配置或上一级桶，
 * 因此未写 CSS 的用户行为与改动前完全一致。
 *
 * 三桶的关系是「整体 → 章节序号 / 章名」的两级回落：序号行与章名行各自只覆盖自己声明过的项，
 * 其余沿用整体。这与阅读页把正文标题分段成多行是同一件事——分段后的首行是序号，其余行是章名，
 * 未分段时只有整体这一桶生效。
 */
data class TitleCssStyle(
    // 常规样式
    val color: Int? = null,
    val fontSizeSp: Int? = null,
    val fontWeight: Int? = null,
    val textAlign: Int? = null,
    /** 斜体：true 斜、false 明确不斜、null 未声明 */
    val italic: Boolean? = null,
    /**
     * 字距（em，相对本段字号）：直接写进 `Paint.letterSpacing`。
     *
     * null 表示未声明、沿用阅读设置的字距；`0` 表示明确不加字距。写成 em 而不是 dp 是
     * 因为 `Paint.letterSpacing` 本身就是 em 口径，换算在解析阶段一次完成。
     */
    val letterSpacingEm: Float? = null,
    /**
     * 行高倍数（相对本段字号）：null 表示未声明、沿用「标题行距」设置。
     *
     * 生效方式是给行盒加**半行距**——上下各撑开 `(倍数 × 字号 − 字高) / 2`、基线随之下移，
     * 与 CSS 的行盒语义一致；不是把行距调大（那会让文字贴住行盒上沿）。
     */
    val lineHeightMul: Float? = null,
    /** 文字阴影，null 表示未声明 */
    val textShadow: TitleCssShadow? = null,
    /** 装饰线（下划线 / 上划线 / 删除线），null 表示未声明 */
    val decoration: TitleCssDecoration? = null,
    // 背景与边框（只对「整体」这一桶有落点，序号/章名桶的这三项会被忽略）
    val backgroundColor: Int? = null,
    /** 统一的边框宽度；四边各自的宽度未声明时回落到这里 */
    val borderWidthDp: Int? = null,
    /** 四边单独宽度：左侧常用作强调条（`border-left: 6px solid #333`） */
    val borderLeftWidthDp: Int? = null,
    val borderRightWidthDp: Int? = null,
    val borderTopWidthDp: Int? = null,
    val borderBottomWidthDp: Int? = null,
    val borderColor: Int? = null,
    /**
     * 单边颜色：未声明时回落到 [borderColor]。
     *
     * 用来做「外框一个色、左侧强调条另一个色」——`border: 1px solid {textColor}` 配
     * `border-left: 5px solid {primaryColor}` 就是这种写法。
     */
    val borderLeftColor: Int? = null,
    val borderRightColor: Int? = null,
    val borderTopColor: Int? = null,
    val borderBottomColor: Int? = null,
    /** 1 实线、2 虚线、0 无边框 */
    val borderStyle: Int? = null,
    val borderRadiusDp: Int? = null,
    // 外边距（外）：上下改变标题与上下文的距离，左右对标题行宽不生效（见 [TitleCssParser] 注释）
    val marginTopDp: Int? = null,
    val marginBottomDp: Int? = null,
    val marginLeftDp: Int? = null,
    val marginRightDp: Int? = null,
    // 内边距：标题文字与背景/边框之间的距离
    val paddingTopDp: Int? = null,
    val paddingBottomDp: Int? = null,
    val paddingLeftDp: Int? = null,
    val paddingRightDp: Int? = null,
) {

    val isEmpty: Boolean
        get() = this == EMPTY

    /**
     * 同桶多段声明合并：本对象是已生效的较前声明，[later] 是较后声明，后者已声明的项覆盖前者。
     */
    fun mergeOn(later: TitleCssStyle): TitleCssStyle = copy(
        color = later.color ?: color,
        fontSizeSp = later.fontSizeSp ?: fontSizeSp,
        fontWeight = later.fontWeight ?: fontWeight,
        textAlign = later.textAlign ?: textAlign,
        italic = later.italic ?: italic,
        letterSpacingEm = later.letterSpacingEm ?: letterSpacingEm,
        lineHeightMul = later.lineHeightMul ?: lineHeightMul,
        textShadow = later.textShadow ?: textShadow,
        decoration = later.decoration ?: decoration,
        backgroundColor = later.backgroundColor ?: backgroundColor,
        borderWidthDp = later.borderWidthDp ?: borderWidthDp,
        borderLeftWidthDp = later.borderLeftWidthDp ?: borderLeftWidthDp,
        borderRightWidthDp = later.borderRightWidthDp ?: borderRightWidthDp,
        borderTopWidthDp = later.borderTopWidthDp ?: borderTopWidthDp,
        borderBottomWidthDp = later.borderBottomWidthDp ?: borderBottomWidthDp,
        borderColor = later.borderColor ?: borderColor,
        borderLeftColor = later.borderLeftColor ?: borderLeftColor,
        borderRightColor = later.borderRightColor ?: borderRightColor,
        borderTopColor = later.borderTopColor ?: borderTopColor,
        borderBottomColor = later.borderBottomColor ?: borderBottomColor,
        borderStyle = later.borderStyle ?: borderStyle,
        borderRadiusDp = later.borderRadiusDp ?: borderRadiusDp,
        marginTopDp = later.marginTopDp ?: marginTopDp,
        marginBottomDp = later.marginBottomDp ?: marginBottomDp,
        marginLeftDp = later.marginLeftDp ?: marginLeftDp,
        marginRightDp = later.marginRightDp ?: marginRightDp,
        paddingTopDp = later.paddingTopDp ?: paddingTopDp,
        paddingBottomDp = later.paddingBottomDp ?: paddingBottomDp,
        paddingLeftDp = later.paddingLeftDp ?: paddingLeftDp,
        paddingRightDp = later.paddingRightDp ?: paddingRightDp,
    )

    /**
     * 以上一级桶 [base] 为底、本对象为覆盖，得到实际生效的样式。
     */
    fun over(base: TitleCssStyle): TitleCssStyle = base.mergeOn(this)

    companion object {
        val EMPTY = TitleCssStyle()
    }
}

/**
 * 文字阴影（`text-shadow`）的解析结果，长度单位已在解析阶段折算成绝对值。
 *
 * Canvas 只能叠一层阴影，写了多层的样式只取第一条；[color] 为 0 表示沿用文字色
 * （CSS 的 currentColor 语义），由绘制侧补。
 */
data class TitleCssShadow(
    val dx: Float = 0f,
    val dy: Float = 0f,
    val blur: Float = 0f,
    val color: Int = 0,
)

/**
 * 装饰线（`text-decoration`）的解析结果。
 *
 * 三条线可以同时存在（`underline overline`），线型与颜色共用一套：
 * [lineStyle] 与高亮的 [io.legado.app.ui.book.read.page.provider.CharStyle.underlineMode]
 * 档位对齐——1 实线、2 虚线、3 波浪、4 双线。
 *
 * 厚度与偏移按 dp 存（null 表示未声明，绘制侧给默认值）。
 */
data class TitleCssDecoration(
    val underline: Boolean = false,
    val overline: Boolean = false,
    val lineThrough: Boolean = false,
    /** 1 实线、2 虚线、3 波浪、4 双线 */
    val lineStyle: Int = 1,
    /** 线色；0 表示未声明，回落到文字色 */
    val color: Int = 0,
    val thicknessDp: Float? = null,
    /** 下划线相对基线的偏移（dp），正数向下 */
    val underlineOffsetDp: Float? = null,
) {
    val isEmpty: Boolean
        get() = !underline && !overline && !lineThrough

    companion object {
        const val SOLID = 1
        const val DASHED = 2
        const val WAVY = 3
        const val DOUBLE = 4
    }
}

/**
 * 标题三部分样式：整体、章节序号、章名。
 *
 * [num] 与 [name] 是「只含自己声明过的项」的差量。消费方不需要先把它们与 [overall] 合并：
 * 序号/章名行的画笔基线已经吃进整体样式（[overall]），再合并一次会把整体声明的字号重新写成
 * 绝对值，把分段次行的缩放（titleSubScale）顶掉。要拿"实际生效的完整样式"才用 [TitleCssStyle.over]。
 */
data class TitleCssParts(
    val overall: TitleCssStyle = TitleCssStyle.EMPTY,
    val num: TitleCssStyle = TitleCssStyle.EMPTY,
    val name: TitleCssStyle = TitleCssStyle.EMPTY,
) {
    companion object {
        val EMPTY = TitleCssParts()
    }
}

/**
 * 章节标题 CSS 子集解析器。
 *
 * 阅读页正文是自绘 Canvas，没有 DOM，CSS 选择器无从匹配；这里不解释选择器语义，
 * 只按最后一级选择器的类名把声明**分桶**到「整体 / 章节序号 / 章名」，解析出的每桶
 * 与阅读页正文标题的分段结果对应（分段首行 = 序号，其余行 = 章名）。
 *
 * 写法：
 * ```css
 * .title { background: #F7F7F5; border: 1px solid #E5E5E5; border-radius: 12px;
 *          padding: 10px 16px; margin-top: 12px; margin-bottom: 12px; }
 * .title .num  { color: #9A9A9A; font-size: 14px; font-weight: 400; }
 * .title .name { color: #222222; font-size: 22px; font-weight: 700; }
 * ```
 * 也兼容不带块写法的旧格式（整段就是声明），此时全部并入「整体」。
 *
 * 支持的属性：
 * - 常规：`color`、`font-size`（sp）、`font-weight`、`font-style`、`text-align`
 * - 字距与行高：`letter-spacing`（折算成 em 写进画笔）、`line-height`（倍数，给行盒加半行距）
 * - 阴影：`text-shadow`（只取第一条，`dx dy blur color`）
 * - 装饰线：`text-decoration`（简写及 `-line` / `-style` / `-color` / `-thickness`）、
 *   `text-underline-offset`；线型认实线 / 虚线 / 波浪 / 双线，点线按虚线处理
 * - 背景：`background`、`background-color`
 * - 边框：`border`（简写）、`border-width`、`border-color`、`border-style`、`border-radius`；
 *   四边可单独设 `border-left/right/top/bottom`（简写）或 `border-*-width`
 * - 边距：`margin`（1~4 值简写）与 `margin-top/right/bottom/left`
 * - 内边距：`padding`（1~4 值简写）与 `padding-top/right/bottom/left`
 *
 * 数值单位口径：`px` / `dp` / `dip` / `pt` 与无单位值一律按 `font-size` 算 sp、其余算 dp 直传；
 * `em` / `rem` 按**基准字号**折算成绝对值再走同一条路——整体的基准是传入的标题字号，
 * 序号/章名的基准是整体的最终字号，元素自身的 `padding` / `margin` 则以本段声明的字号为准。
 * 因此 `.title { padding: 0.8em }` 与 `.num { font-size: 0.68em }` 都能随字号设置等比缩放。
 *
 * 颜色支持动态占位符（`{textColor}`、`{primaryColor}`、`{primaryColor|a:0.15}` 等），
 * 解析器不自己取色，由调用方通过 [parse] 的 `colorResolver` 提供；返回 null 表示不认识，
 * 该声明被忽略，绘制侧回落到原有字段（`border-color` 因此回落到文字色，即 currentColor 语义）。
 *
 * 单边简写（如 `border-left: 6px solid #333`）只改自己这一条边的宽度与颜色，
 * 全局 `border-color` 由 `border` / `border-color` 决定——所以「灰框 + 红竖条」可以同时表达。
 * 四边宽度或颜色不一致时按逐边裁剪填充绘制，虚线降级为实线（填充路径画不出描边虚线）。
 *
 * 分部位与整体的分工：`.num` / `.name` 只能覆盖**本行文字自己的样式**（`color`、`font-size`、
 * `font-weight`、`font-style`、`letter-spacing`、`line-height`、`text-shadow`）；`background`、
 * `border`、`border-radius`、`padding`、`margin` 描述的是整块标题的盒子，写在分部位里会被忽略；
 * `text-decoration` 同理只认整体——它在整块标题上画的是一组贯通的线。`text-align` 也只认整体，
 * 它作用于整行。
 *
 * 明确不支持（没有落点，不是解析漏了）：`box-shadow`、`display`、`float`、`vertical-align`、
 * `text-indent`、`-webkit-text-stroke`、`text-emphasis`；左右外边距不缩窄标题行宽，
 * 需要左右留白请用 `padding`。
 */
object TitleCssParser {

    /** 分桶结果：整体 */
    private const val BUCKET_OVERALL = 0

    /** 分桶结果：章节序号 */
    private const val BUCKET_NUM = 1

    /** 分桶结果：章名 */
    private const val BUCKET_NAME = 2

    private const val SIDE_LEFT = 0
    private const val SIDE_RIGHT = 1
    private const val SIDE_TOP = 2
    private const val SIDE_BOTTOM = 3

    /** 装饰线的写入通道：简写与四个子属性各走一条分支 */
    private const val DECO_SHORTHAND = 0
    private const val DECO_LINE = 1
    private const val DECO_STYLE = 2
    private const val DECO_COLOR = 3
    private const val DECO_THICKNESS = 4
    private const val DECO_OFFSET = 5

    private val commentRegex = "/\\*[\\s\\S]*?\\*/".toRegex()
    private val blockRegex = "([^{}]*)\\{([^{}]*)\\}".toRegex()

    /** 动态颜色占位符，如 `{primaryColor}`、`{primaryColor|a:0.15}` */
    private val placeholderRegex = "\\{([^{}]*)\\}".toRegex()

    /** 占位符替换后的哨兵字符：`{textColor}` 与声明块同形，必须先藏起来再切块 */
    private const val SENTINEL = '\u0001'
    private val lengthRegex = "^\\s*(-?\\d+(?:\\.\\d+)?)\\s*(px|dp|dip|sp|pt|rem|em|%)?\\s*$"
        .toRegex(RegexOption.IGNORE_CASE)

    /**
     * @param baseFontSizeSp 整体这一桶的基准字号（sp），用于折算 `em` / `rem`；
     *   传 0 表示没有基准，此时 `em` 退化成按原数字解释，与改动前的行为一致。
     * @param colorResolver 把 `{primaryColor}` / `{primaryColor|a:0.15}` 解析成具体色值；
     *   返回 null 表示不认识，对应声明被忽略。不传则所有占位符都按忽略处理。
     */
    fun parse(
        css: String?,
        baseFontSizeSp: Float = 0f,
        colorResolver: ((String) -> Int?)? = null,
    ): TitleCssParts {
        if (css.isNullOrBlank()) return TitleCssParts.EMPTY
        // 占位符 `{primaryColor}` 与「声明块」的花括号同形，直接跑 blockRegex 会把
        // `border: 1px solid {textColor}` 切成一个假块、并让真正的块错位。
        // 先把占位符换成不含花括号的哨兵形式，解析颜色时再还原成原 token 交给 resolver
        val cleaned = css.replace(commentRegex, "").replace(placeholderRegex) { match ->
            "$SENTINEL${match.groupValues[1]}$SENTINEL"
        }
        // 旧格式：整段就是声明，没有选择器块
        if (!cleaned.contains('{')) {
            return TitleCssParts(
                overall = parseDeclarations(cleaned, baseFontSizeSp, colorResolver),
            )
        }
        val blocks = blockRegex.findAll(cleaned).map {
            it.groupValues[1] to it.groupValues[2]
        }.toList()

        // 第一遍只处理整体：它是序号/章名的字号基准，必须先拿到最终字号
        var overall = TitleCssStyle.EMPTY
        blocks.forEach { (selectors, body) ->
            if (selectors.split(',').any { bucketOf(it) == BUCKET_OVERALL }) {
                overall = overall.mergeOn(
                    parseDeclarations(body, baseFontSizeSp, colorResolver),
                )
            }
        }
        val overallFontSizeSp = overall.fontSizeSp?.toFloat()?.takeIf { it > 0f }
            ?: baseFontSizeSp

        // 第二遍处理序号/章名：em 相对整体字号（CSS 里它们是整体的下一级）。
        // 同一段声明被 `h1, .num { }` 这类多选择器同时命中时，两遍各自入桶，与 CSS 语义一致
        var num = TitleCssStyle.EMPTY
        var name = TitleCssStyle.EMPTY
        blocks.forEach { (selectors, body) ->
            val buckets = selectors.split(',').mapNotNull { bucketOf(it) }.toSet()
            if (BUCKET_NUM !in buckets && BUCKET_NAME !in buckets) return@forEach
            val declared = parseDeclarations(body, overallFontSizeSp, colorResolver)
            if (declared.isEmpty) return@forEach
            if (BUCKET_NUM in buckets) num = num.mergeOn(declared)
            if (BUCKET_NAME in buckets) name = name.mergeOn(declared)
        }
        return TitleCssParts(overall, num, name)
    }

    /**
     * 按选择器的最后一级类名分桶。
     *
     * 取最后一段复合选择器，这样 `.title .num`、`.title > .num`、`#title .num` 都能落到序号桶；
     * 认不出的选择器直接忽略，避免把无关声明套到标题上。
     */
    private fun bucketOf(selector: String): Int? {
        val normalized = selector.trim().lowercase()
        if (normalized.isEmpty()) return null
        val last = normalized.split(' ', '>', '+', '~', '\n', '\t')
            .lastOrNull { it.isNotBlank() } ?: return null
        val name = last.removePrefix(".").removePrefix("#").removePrefix(":")
        return when {
            name.contains("num") || name == "index" || name == "serial" -> BUCKET_NUM
            name.contains("name") || name == "main" || name.contains("text") -> BUCKET_NAME
            name.contains("title") ||
                name == "h1" ||
                name == "h2" ||
                name == "heading" ||
                name == "chapter" -> BUCKET_OVERALL
            else -> null
        }
    }

    private fun parseDeclarations(
        body: String,
        parentFontSizeSp: Float,
        resolver: ((String) -> Int?)?,
    ): TitleCssStyle {
        val declarations = body.split(';').mapNotNull { declaration ->
            val colon = declaration.indexOf(':')
            if (colon <= 0) return@mapNotNull null
            val property = declaration.substring(0, colon).trim().lowercase()
            val value = declaration.substring(colon + 1).trim()
            if (property.isEmpty() || value.isEmpty()) return@mapNotNull null
            property to value
        }
        if (declarations.isEmpty()) return TitleCssStyle.EMPTY
        // 字号先算：本段的 padding / margin 以「本段声明后的字号」为 em 基准，
        // 例如 .title { font-size: 1.2em; padding: 0.8em } 的内边距相对的是 1.2 倍后的字号
        var style = TitleCssStyle.EMPTY
        declarations.forEach { (property, value) ->
            if (property == "font-size") {
                style = applyDeclaration(style, property, value, parentFontSizeSp, resolver)
            }
        }
        val ownFontSizeSp = style.fontSizeSp?.toFloat()?.takeIf { it > 0f } ?: parentFontSizeSp
        declarations.forEach { (property, value) ->
            if (property != "font-size") {
                style = applyDeclaration(style, property, value, ownFontSizeSp, resolver)
            }
        }
        return style
    }

    private fun applyDeclaration(
        style: TitleCssStyle,
        property: String,
        value: String,
        emBaseSp: Float,
        resolver: ((String) -> Int?)?,
    ): TitleCssStyle = when (property) {
        "color" -> parseColor(value, resolver)?.let { style.copy(color = it) } ?: style
        "font-size" -> parseLength(firstToken(value), emBaseSp)?.let {
            // 字号过小会让测量失去意义，上限防止一行都放不下
            style.copy(fontSizeSp = it.roundToInt().coerceIn(1, 200))
        } ?: style
        "font-weight" -> parseFontWeight(value)?.let {
            style.copy(fontWeight = it)
        } ?: style
        "font-style" -> when (value.lowercase()) {
            "italic", "oblique" -> style.copy(italic = true)
            "normal" -> style.copy(italic = false)
            else -> style
        }
        "text-align" -> parseTextAlign(value)?.let {
            style.copy(textAlign = it)
        } ?: style
        "letter-spacing" -> parseLetterSpacing(value, emBaseSp)?.let {
            style.copy(letterSpacingEm = it)
        } ?: style
        "line-height" -> parseLineHeight(value, emBaseSp)?.let {
            style.copy(lineHeightMul = it)
        } ?: style
        "text-shadow" -> if (value.trim().equals("none", ignoreCase = true)) {
            // `none` 要能把前面声明的阴影清掉，不能按「解析失败、保持原样」处理
            style.copy(textShadow = null)
        } else {
            parseTextShadow(value, emBaseSp, resolver)?.let {
                style.copy(textShadow = it)
            } ?: style
        }
        "text-decoration" -> applyTextDecoration(style, value, emBaseSp, resolver, DECO_SHORTHAND)
        "text-decoration-line" -> applyTextDecoration(style, value, emBaseSp, resolver, DECO_LINE)
        "text-decoration-style" -> applyTextDecoration(style, value, emBaseSp, resolver, DECO_STYLE)
        "text-decoration-color" -> applyTextDecoration(style, value, emBaseSp, resolver, DECO_COLOR)
        "text-decoration-thickness" ->
            applyTextDecoration(style, value, emBaseSp, resolver, DECO_THICKNESS)
        "text-underline-offset" -> applyTextDecoration(style, value, emBaseSp, resolver, DECO_OFFSET)
        "background", "background-color" -> parseColor(firstToken(value), resolver)?.let {
            style.copy(backgroundColor = it)
        } ?: style
        "border" -> applyBorderShorthand(style, value, emBaseSp, resolver)
        "border-width" -> parseBorderWidth(value, emBaseSp)?.let {
            style.copy(borderWidthDp = it)
        } ?: style
        "border-left" -> applySideBorder(style, value, SIDE_LEFT, emBaseSp, resolver)
        "border-right" -> applySideBorder(style, value, SIDE_RIGHT, emBaseSp, resolver)
        "border-top" -> applySideBorder(style, value, SIDE_TOP, emBaseSp, resolver)
        "border-bottom" -> applySideBorder(style, value, SIDE_BOTTOM, emBaseSp, resolver)
        "border-left-width" -> parseBorderWidth(value, emBaseSp)?.let {
            style.copy(borderLeftWidthDp = it)
        } ?: style
        "border-right-width" -> parseBorderWidth(value, emBaseSp)?.let {
            style.copy(borderRightWidthDp = it)
        } ?: style
        "border-top-width" -> parseBorderWidth(value, emBaseSp)?.let {
            style.copy(borderTopWidthDp = it)
        } ?: style
        "border-bottom-width" -> parseBorderWidth(value, emBaseSp)?.let {
            style.copy(borderBottomWidthDp = it)
        } ?: style
        "border-color" -> parseColor(value, resolver)?.let {
            style.copy(borderColor = it)
        } ?: style
        "border-style" -> parseBorderStyle(value)?.let {
            style.copy(borderStyle = it)
        } ?: style
        "border-radius" -> parseLength(firstToken(value), emBaseSp)?.let {
            style.copy(borderRadiusDp = it.roundToInt().coerceIn(0, 400))
        } ?: style
        "margin" -> applyBoxShorthand(style, value, shorthand = true, emBaseSp)
        "padding" -> applyBoxShorthand(style, value, shorthand = false, emBaseSp)
        "margin-top" -> parseLength(firstToken(value), emBaseSp)?.let {
            style.copy(marginTopDp = it.roundToInt().coerceIn(0, 300))
        } ?: style
        "margin-bottom" -> parseLength(firstToken(value), emBaseSp)?.let {
            style.copy(marginBottomDp = it.roundToInt().coerceIn(0, 300))
        } ?: style
        "margin-left" -> parseLength(firstToken(value), emBaseSp)?.let {
            style.copy(marginLeftDp = it.roundToInt().coerceIn(0, 300))
        } ?: style
        "margin-right" -> parseLength(firstToken(value), emBaseSp)?.let {
            style.copy(marginRightDp = it.roundToInt().coerceIn(0, 300))
        } ?: style
        "padding-top" -> parseLength(firstToken(value), emBaseSp)?.let {
            style.copy(paddingTopDp = it.roundToInt().coerceIn(0, 300))
        } ?: style
        "padding-bottom" -> parseLength(firstToken(value), emBaseSp)?.let {
            style.copy(paddingBottomDp = it.roundToInt().coerceIn(0, 300))
        } ?: style
        "padding-left" -> parseLength(firstToken(value), emBaseSp)?.let {
            style.copy(paddingLeftDp = it.roundToInt().coerceIn(0, 300))
        } ?: style
        "padding-right" -> parseLength(firstToken(value), emBaseSp)?.let {
            style.copy(paddingRightDp = it.roundToInt().coerceIn(0, 300))
        } ?: style
        else -> style
    }

    /**
     * `margin` / `padding` 的 1~4 值简写，按 CSS 的上、右、下、左顺序展开。
     *
     * 判成 shorthand 只是为了选写入哪组字段，分支逻辑完全一致。
     */
    private fun applyBoxShorthand(
        style: TitleCssStyle,
        value: String,
        shorthand: Boolean,
        emBaseSp: Float,
    ): TitleCssStyle {
        val parts = value.split(' ', '\t')
            .filter { it.isNotBlank() }
            .mapNotNull { parseLength(it, emBaseSp) }
        if (parts.isEmpty()) return style
        val top = parts[0]
        val right = parts.getOrNull(1) ?: top
        val bottom = parts.getOrNull(2) ?: top
        val left = parts.getOrNull(3) ?: right
        return if (shorthand) {
            style.copy(
                marginTopDp = top.roundToInt().coerceIn(0, 300),
                marginRightDp = right.roundToInt().coerceIn(0, 300),
                marginBottomDp = bottom.roundToInt().coerceIn(0, 300),
                marginLeftDp = left.roundToInt().coerceIn(0, 300),
            )
        } else {
            style.copy(
                paddingTopDp = top.roundToInt().coerceIn(0, 300),
                paddingRightDp = right.roundToInt().coerceIn(0, 300),
                paddingBottomDp = bottom.roundToInt().coerceIn(0, 300),
                paddingLeftDp = left.roundToInt().coerceIn(0, 300),
            )
        }
    }

    /**
     * `border` 简写：宽度、样式、颜色三者顺序不限。
     *
     * `border: none` / `border: 0` 表示不要边框（宽度置 0），否则无法覆盖上一段声明的边框。
     * 简写会重置四边的单独宽度——与 CSS 的层叠顺序一致，后写的 `border-left` 才会生效。
     */
    private fun applyBorderShorthand(
        style: TitleCssStyle,
        value: String,
        emBaseSp: Float,
        resolver: ((String) -> Int?)?,
    ): TitleCssStyle {
        val lower = value.lowercase().trim()
        if (lower == "none" || lower == "0") {
            return style.copy(
                borderWidthDp = 0,
                borderLeftWidthDp = 0,
                borderRightWidthDp = 0,
                borderTopWidthDp = 0,
                borderBottomWidthDp = 0,
            )
        }
        var width: Int? = null
        var color: Int? = null
        var borderStyle: Int? = null
        value.split(' ', '\t').filter { it.isNotBlank() }.forEach { token ->
            val styleKind = parseBorderStyle(token)
            if (styleKind != null) {
                borderStyle = styleKind
                return@forEach
            }
            val length = parseLength(token, emBaseSp)
            if (length != null) {
                width = length.roundToInt().coerceIn(0, 40)
            } else {
                parseColor(token, resolver)?.let { color = it }
            }
        }
        if (width == null && color == null && borderStyle == null) return style
        return style.copy(
            borderWidthDp = width ?: style.borderWidthDp ?: 1,
            borderLeftWidthDp = null,
            borderRightWidthDp = null,
            borderTopWidthDp = null,
            borderBottomWidthDp = null,
            borderColor = color ?: style.borderColor,
            borderStyle = borderStyle ?: style.borderStyle ?: 1,
        )
    }

    /**
     * `border-left/right/top/bottom` 简写：只覆盖这一条边的宽度，颜色与虚实写进全局字段。
     *
     * 外框是一支画笔一个颜色，四边无法各自上色；宽度才是这里真正需要的差异
     * （左侧强调条就是靠一条更粗的边做出来的）。
     */
    private fun applySideBorder(
        style: TitleCssStyle,
        value: String,
        side: Int,
        emBaseSp: Float,
        resolver: ((String) -> Int?)?,
    ): TitleCssStyle {
        val lower = value.lowercase().trim()
        var width: Int? = null
        var color: Int? = null
        var borderStyle: Int? = null
        if (lower == "none" || lower == "0") {
            width = 0
        } else {
            value.split(' ', '\t').filter { it.isNotBlank() }.forEach { token ->
                val styleKind = parseBorderStyle(token)
                if (styleKind != null) {
                    borderStyle = styleKind
                    return@forEach
                }
                val length = parseLength(token, emBaseSp)
                if (length != null) {
                    width = length.roundToInt().coerceIn(0, 40)
                } else {
                    parseColor(token, resolver)?.let { color = it }
                }
            }
        }
        if (width == null && color == null && borderStyle == null) return style
        // 单边只改自己这一条：颜色写进边色，不动全局 border-color。
        // CSS 里 border-left 本来就不影响其它边，这样 `border: 1px solid 灰; border-left: 5px solid 红`
        // 才能得到灰框 + 红竖条，而不是整圈都变红
        val base = if (borderStyle != null) style.copy(borderStyle = borderStyle) else style
        val edgeWidth = width ?: style.borderWidthDp ?: 1
        return when (side) {
            SIDE_LEFT -> base.copy(
                borderLeftWidthDp = edgeWidth,
                borderLeftColor = color ?: base.borderLeftColor,
            )
            SIDE_RIGHT -> base.copy(
                borderRightWidthDp = edgeWidth,
                borderRightColor = color ?: base.borderRightColor,
            )
            SIDE_TOP -> base.copy(
                borderTopWidthDp = edgeWidth,
                borderTopColor = color ?: base.borderTopColor,
            )
            else -> base.copy(
                borderBottomWidthDp = edgeWidth,
                borderBottomColor = color ?: base.borderBottomColor,
            )
        }
    }

    private fun parseBorderWidth(value: String, emBaseSp: Float): Int? = parseLength(firstToken(value), emBaseSp)?.roundToInt()?.coerceIn(0, 40)

    /**
     * `letter-spacing`：`Paint.letterSpacing` 本身是 em 口径，这里统一折算成 em。
     *
     * `0.3em` 直接取 0.3，`4px` 除以本段字号。上限 2em、下限 -0.5em——再往外不是「字距」
     * 而是排版事故，负值过大会让字形互相吞掉。
     */
    private fun parseLetterSpacing(value: String, emBaseSp: Float): Float? {
        if (value.trim().equals("normal", ignoreCase = true)) return 0f
        val match = lengthRegex.matchEntire(value.trim()) ?: return null
        val number = match.groupValues[1].toFloatOrNull() ?: return null
        val em = when (match.groupValues[2].lowercase()) {
            "em", "rem" -> number
            "", "px", "dp", "dip", "pt" -> if (emBaseSp > 0f) number / emBaseSp else null
            else -> null
        } ?: return null
        return em.coerceIn(-0.5f, 2f)
    }

    /**
     * `line-height`：无单位值与 em 都是倍数，`%` 除以 100，`px` 除以字号。
     *
     * `normal` 返回 null（交回「标题行距」设置）——本项目的"正常行高"由该设置定义。
     */
    private fun parseLineHeight(value: String, emBaseSp: Float): Float? {
        if (value.trim().equals("normal", ignoreCase = true)) return null
        val match = lengthRegex.matchEntire(value.trim()) ?: return null
        val number = match.groupValues[1].toFloatOrNull() ?: return null
        val mul = when (match.groupValues[2].lowercase()) {
            "", "em", "rem" -> number
            "%" -> number / 100f
            "px", "dp", "dip", "pt" -> if (emBaseSp > 0f) number / emBaseSp else null
            else -> null
        } ?: return null
        return mul.coerceIn(0.5f, 4f)
    }

    /**
     * `text-shadow`：只取第一条阴影（`Paint` 只有一层）。
     *
     * 三个长度按 CSS 顺序是「水平偏移、垂直偏移、模糊半径」，其余 token 当颜色。
     * 模糊半径为 0 就是硬边描影——`-1px -1px 0 {textColor|a:0.45}` 与 `0 0 4px` 同属这一族。
     */
    private fun parseTextShadow(
        value: String,
        emBaseSp: Float,
        resolver: ((String) -> Int?)?,
    ): TitleCssShadow? {
        val first = splitTopLevel(value) ?: return null
        var lengths = 0
        var dx = 0f
        var dy = 0f
        var blur = 0f
        var color = 0
        first.split(' ', '\t').filter { it.isNotBlank() }.forEach { token ->
            val length = parseLength(token, emBaseSp)
            if (length != null && lengths < 3) {
                when (lengths) {
                    0 -> dx = length
                    1 -> dy = length
                    else -> blur = length
                }
                lengths++
            } else {
                parseColor(token, resolver)?.let { color = it }
            }
        }
        if (lengths == 0) return null
        return TitleCssShadow(dx, dy, blur.coerceIn(0f, 40f), color)
    }

    /** 逗号分隔的多层值里取第一段；括号内的逗号（`rgba(…, …)`）不算分隔符 */
    private fun splitTopLevel(value: String): String? {
        var depth = 0
        value.forEachIndexed { index, char ->
            when (char) {
                '(' -> depth++
                ')' -> if (depth > 0) depth--
                ',' -> if (depth == 0) return value.substring(0, index).trim()
            }
        }
        return value.trim().takeIf { it.isNotEmpty() }
    }

    /** 点线按虚线处理（与高亮侧 `underlineMode` 的档位一致），其余不认识的线型返回 null */
    private fun parseDecorationStyle(value: String): Int? = when (value.lowercase()) {
        "solid" -> TitleCssDecoration.SOLID
        "dashed", "dotted" -> TitleCssDecoration.DASHED
        "wavy" -> TitleCssDecoration.WAVY
        "double" -> TitleCssDecoration.DOUBLE
        else -> null
    }

    /**
     * `text-decoration` 及其子属性。
     *
     * 简写与 `-line` 都是**整组替换**：出现行关键字就重设三条线，不出现则保持原样；
     * `-style` / `-color` / `-thickness` / `text-underline-offset` 只改自己那一项。
     * `none` 一律清空——否则先写 `underline` 再写 `none` 会清不掉。
     */
    private fun applyTextDecoration(
        style: TitleCssStyle,
        value: String,
        emBaseSp: Float,
        resolver: ((String) -> Int?)?,
        kind: Int,
    ): TitleCssStyle {
        val current = style.decoration ?: TitleCssDecoration()
        if (value.trim().equals("none", ignoreCase = true)) {
            return style.copy(decoration = null)
        }
        val tokens = value.split(' ', '\t').filter { it.isNotBlank() }
        return when (kind) {
            DECO_LINE, DECO_SHORTHAND -> {
                var underline = false
                var overline = false
                var lineThrough = false
                var hasLineToken = false
                tokens.forEach { token ->
                    when (token.lowercase()) {
                        "underline" -> {
                            underline = true
                            hasLineToken = true
                        }

                        "overline" -> {
                            overline = true
                            hasLineToken = true
                        }

                        "line-through" -> {
                            lineThrough = true
                            hasLineToken = true
                        }

                        "blink" -> hasLineToken = true
                    }
                }
                var result = style
                if (hasLineToken) {
                    result = if (!underline && !overline && !lineThrough) {
                        // 只写了 blink 这类不可画的关键字：没有可画的线，等同清空
                        result.copy(decoration = null)
                    } else {
                        result.copy(
                            decoration = current.copy(
                                underline = underline,
                                overline = overline,
                                lineThrough = lineThrough,
                            ),
                        )
                    }
                }
                if (kind == DECO_SHORTHAND) {
                    // 简写里顺带写的线型 / 颜色 / 厚度一并生效
                    val base = result.decoration ?: return result
                    var lineStyle = base.lineStyle
                    var color = base.color
                    var thickness = base.thicknessDp
                    tokens.forEach { token ->
                        val parsedStyle = parseDecorationStyle(token)
                        val length = if (parsedStyle == null) parseLength(token, emBaseSp) else null
                        when {
                            parsedStyle != null -> lineStyle = parsedStyle
                            length != null -> thickness = length.coerceIn(0f, 20f)
                            else -> parseColor(token, resolver)?.let { color = it }
                        }
                    }
                    result = result.copy(
                        decoration = base.copy(
                            lineStyle = lineStyle,
                            color = color,
                            thicknessDp = thickness,
                        ),
                    )
                }
                result
            }

            DECO_STYLE -> {
                var parsed: Int? = null
                for (token in tokens) {
                    parsed = parseDecorationStyle(token)
                    if (parsed != null) break
                }
                val lineStyle = parsed ?: return style
                style.copy(decoration = current.copy(lineStyle = lineStyle))
            }

            DECO_COLOR -> {
                val color = parseColor(value, resolver) ?: return style
                style.copy(decoration = current.copy(color = color))
            }

            DECO_THICKNESS -> {
                val thickness = parseLength(firstToken(value), emBaseSp) ?: return style
                style.copy(decoration = current.copy(thicknessDp = thickness.coerceIn(0f, 20f)))
            }

            else -> {
                val offset = parseLength(firstToken(value), emBaseSp) ?: return style
                style.copy(
                    decoration = current.copy(underlineOffsetDp = offset.coerceIn(-20f, 40f)),
                )
            }
        }
    }

    /** 只认实线与虚线；点线按虚线处理，其余样式（double/groove 等）忽略。 */
    private fun parseBorderStyle(value: String): Int? = when (value.lowercase()) {
        "solid" -> 1
        "dashed", "dotted", "double" -> 2
        "none", "hidden" -> 0
        else -> null
    }

    /** 取简写值里的第一个 token：`background: #fff url(...) no-repeat` 只认颜色那一段。 */
    private fun firstToken(value: String): String = value.split(' ', '\t').firstOrNull { it.isNotBlank() } ?: value

    /** 支持 hex、常见命名色与动态占位符；Color.parseColor 本身不认 red/blue 这类名字。 */
    private fun parseColor(value: String, resolver: ((String) -> Int?)?): Int? {
        val token = firstToken(value)
        // 动态占位符（{textColor} / {primaryColor|a:0.15}）：解析器不自己取色，交给调用方。
        // 返回 null 表示不认识，这条声明被忽略，绘制侧回落到原有字段。
        // 占位符在 parse 里已被换成哨兵形式，这里还原回带花括号的原 token
        if (token.length > 1 && token.first() == SENTINEL && token.last() == SENTINEL) {
            return resolver?.invoke("{${token.substring(1, token.length - 1)}}")
        }
        if (token.startsWith("{")) return resolver?.invoke(token)
        // rgb()/rgba() 不在子集内，显式忽略而不是靠异常兜底
        if (token.startsWith("rgb", ignoreCase = true)) return null
        val named = when (token.lowercase()) {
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
            "transparent" -> "#00000000"
            else -> token
        }
        return try {
            Color.parseColor(named)
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    /**
     * 长度：`px` / `dp` / `dip` / `pt` 与无单位值原样返回，`em` / `rem` 按 [emBaseSp] 折算。
     *
     * 折算发生在解析阶段，绘制侧只看到绝对值，不必再区分单位。基准为 0（没有字号上下文）时
     * 退回原数字，保持与改动前一致。
     */
    private fun parseLength(value: String, emBaseSp: Float): Float? {
        val match = lengthRegex.matchEntire(value) ?: return null
        val number = match.groupValues[1].toFloatOrNull() ?: return null
        val unit = match.groupValues[2].lowercase()
        return if ((unit == "em" || unit == "rem") && emBaseSp > 0f) {
            number * emBaseSp
        } else {
            number
        }
    }

    private fun parseFontWeight(value: String): Int? = when (value.lowercase()) {
        "normal" -> 400
        "bold", "bolder" -> 700
        "lighter" -> 300
        else -> value.toIntOrNull()?.takeIf { it in 100..900 }
    }

    private fun parseTextAlign(value: String): Int? = when (value.lowercase()) {
        "left", "start" -> 0
        "center" -> 1
        "right", "end" -> 3
        else -> null
    }
}
