package io.legado.app.ui.book.read.config.highlight

import java.util.Locale

/**
 * 规则字段 → CSS 文本。
 *
 * 编辑面板的 CSS 输入框用它给出一份「当前规则的等价样式」，用户打开一条已有规则
 * 就能在现有写法上改，而不是面对一个空框。
 *
 * 凡是绘制会读到的字段都写进文本，所以这段投影可以整段复制到另一条规则、另一台设备
 * 并还原出同样的样式。标准 CSS 表达不了的几项走 `legado-` 前缀的扩展属性
 * （见 [io.legado.app.help.config.HighlightRuleCssParser] 的说明）：九宫格比例、
 * 外扩策略、命中字距、命中行行距。
 *
 * 唯一不写的两处：
 * - [HighlightRule.font]：设备本地 URI，写进文本后换台设备必然失效，与其给一个看似有效的
 *   路径，不如继续由控件维护；
 * - 第 5 档下划线的 [HighlightRule.underlineSvgPath]：那是一条 SVG 路径，塞进样式串后
 *   整段文本就没法读了，同样留给控件。
 *
 * 九宫格适配（`bgImageFit == 3`）不再省略 `background-size`：写入的是百分比倍数，
 * 解析回来是「未指定适配方式 + 缩放倍数」，适配方式仍由 `legado-nine-slice` 决定，
 * 不会被降级成平铺。
 */
internal fun HighlightRule.toCssText(): String {
    val lines = ArrayList<String>(16)

    textColor?.let { lines.add("color: ${it.toCssHex()}") }

    when (underlineMode) {
        // 实线 / 虚线 / 波浪 / 双线
        1, 2, 3, 4 -> {
            lines.add("text-decoration-line: underline")
            if (underlineMode != 1) {
                val style = when (underlineMode) {
                    2 -> "dashed"
                    3 -> "wavy"
                    else -> "double"
                }
                lines.add("text-decoration-style: $style")
            }
            underlineColor?.let { lines.add("text-decoration-color: ${it.toCssHex()}") }
            appendUnderlineMetrics(lines)
        }
        // 删除线
        6 -> {
            lines.add("text-decoration-line: line-through")
            underlineColor?.let { lines.add("text-decoration-color: ${it.toCssHex()}") }
            appendUnderlineMetrics(lines)
        }
        // 斜体由字型槽位实现，CSS 用 font-style 表达
        7 -> lines.add("font-style: italic")
        // 方框与边框共用绘制槽位
        8 -> {
            val color = underlineColor ?: textColor ?: DEFAULT_BORDER_COLOR
            lines.add("border: ${underlineWidth.toCssNumber()}px solid ${color.toCssHex()}")
        }
    }

    bgColor?.let { lines.add("background-color: ${it.toCssHex()}") }
    val image = bgImage?.takeIf { it.isNotBlank() }
    if (image != null) {
        lines.add("background-image: url(\"$image\")")
        when (bgImageFit) {
            1 -> lines.add("background-size: 100% 100%")
            2 -> lines.add("background-size: cover")
            0 -> lines.add("background-repeat: repeat")
            HighlightRule.FIT_NINE_SLICE -> {
                // 九宫格缩放只影响目标框大小，适配方式由下一行的比例决定
                if (bgImageScale != 1f) {
                    lines.add("background-size: ${(bgImageScale * 100f).toCssNumber()}%")
                }
                val ratios = listOf(npLeft, npTop, npRight, npBottom)
                lines.add("legado-nine-slice: ${ratios.joinToString(" ") { it.toCssPercent() }}")
                lines.add(
                    "legado-nine-slice-bleed: " +
                        HighlightRule.resolvedBleedMode(bgBleedMode).toCssBleed(),
                )
            }
        }
    }

    val padding = listOf(bgSpacingTop, bgSpacingRight, bgSpacingBottom, bgSpacingLeft)
    if (padding.any { it != 0f }) {
        lines.add("padding: ${padding.joinToString(" ") { "${it.toCssNumber()}em" }}")
    }

    if (letterSpacingBefore != 0f) {
        lines.add("legado-letter-spacing-before: ${letterSpacingBefore.toCssNumber()}px")
    }
    if (letterSpacingAfter != 0f) {
        lines.add("legado-letter-spacing-after: ${letterSpacingAfter.toCssNumber()}px")
    }
    if (lineSpacingEnabled) {
        if (lineSpacingTop != 0f) {
            lines.add("legado-line-spacing-top: ${lineSpacingTop.toCssNumber()}px")
        }
        if (lineSpacingBottom != 0f) {
            lines.add("legado-line-spacing-bottom: ${lineSpacingBottom.toCssNumber()}px")
        }
    }

    // 规则本身没有圆角字段（[HighlightRuleStyle.borderRadiusEm] 只来自 CSS），投影也就不写
    // 一条一行、分号收尾：解析端按分号切声明，换成纯换行会让整段粘成一条
    if (lines.isEmpty()) return ""
    return lines.joinToString(";\n") + ";"
}

/** 线宽与偏移；等于默认值（1dp / 2dp）时不写，解析端会沿用规则原字段 */
private fun HighlightRule.appendUnderlineMetrics(lines: MutableList<String>) {
    if (underlineWidth != DEFAULT_UNDERLINE_WIDTH) {
        lines.add("text-decoration-thickness: ${underlineWidth.toCssNumber()}px")
    }
    if (underlineOffset != DEFAULT_UNDERLINE_OFFSET) {
        lines.add("text-underline-offset: ${underlineOffset.toCssNumber()}px")
    }
}

/** 整数不带小数点，其余保留两位，避免投影里出现 `1.0em` 这类噪音 */
private fun Float.toCssNumber(): String = if (this % 1f == 0f) toInt().toString() else String.format(Locale.US, "%.2f", this)

/** 分割比例按百分比输出，整数部分不带小数：0.1 → `10%` */
private fun Float.toCssPercent(): String {
    val percent = this * 100f
    return if (percent % 1f == 0f) {
        "${percent.toInt()}%"
    } else {
        String.format(Locale.US, "%.1f%%", percent)
    }
}

/** 外扩策略的三种取值，解析端同时接受数字 */
private fun Int.toCssBleed(): String = when (this) {
    HighlightRule.BLEED_STRICT -> "strict"
    HighlightRule.BLEED_FORCE -> "force"
    else -> "smart"
}

/** 全不透明输出 `#RRGGBB`，带透明度才补 alpha 通道 */
private fun Int.toCssHex(): String {
    val alpha = (this ushr 24) and 0xFF
    return if (alpha == 0xFF) {
        String.format(Locale.US, "#%06X", this and 0xFFFFFF)
    } else {
        String.format(Locale.US, "#%08X", this)
    }
}

/** 与 [HighlightRule] 的字段默认值保持一致 */
private const val DEFAULT_UNDERLINE_WIDTH = 1f
private const val DEFAULT_UNDERLINE_OFFSET = 2f

/** `0xFF000000.toInt()` 不是编译期常量，只能用 val */
private val DEFAULT_BORDER_COLOR = 0xFF000000.toInt()
