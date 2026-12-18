package io.legado.app.ui.book.read.config.highlight

import androidx.core.graphics.ColorUtils
import androidx.core.graphics.toColorInt
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.CssTransform
import io.legado.app.help.config.HighlightRuleCss
import io.legado.app.help.config.HighlightRuleCssParser
import io.legado.app.help.config.HighlightRuleCssStyle
import io.legado.app.help.config.ReadBookConfig
import kotlin.math.roundToInt

/**
 * 高亮规则的统一样式快照。样式模型
 *
 * 从 `HighlightRule` 中抽取预览和阅读渲染共同需要的样式字段，
 * 避免配置页预览与阅读页实际绘制各自解析一套样式。
 */
data class HighlightRuleStyle(
    val textColor: Int?,
    val underlineMode: Int,
    val underlineColor: Int?,
    val underlineWidth: Float,
    val underlineOffset: Float,
    val underlineSvgPath: String,
    val bgColor: Int?,
    val bgImage: String,
    val bgImageFit: Int,
    val bgImageScale: Float,
    /** 九宫格分割比例，适配方式为九宫格(bgImageFit=3)时生效 */
    val npLeft: Float = 0.1f,
    val npTop: Float = 0.1f,
    val npRight: Float = 0.1f,
    val npBottom: Float = 0.1f,
    /** 九宫格外扩策略，取值 HighlightRule.BLEED_*，已在 [from] 中解析为确定值 */
    val bgBleedMode: Int = HighlightRule.BLEED_SMART,
    /** 背景图左间距（em），正数向外撑大、负数向内收 */
    val bgSpacingLeft: Float = 0f,
    /** 背景图右间距（em），正数向外撑大、负数向内收 */
    val bgSpacingRight: Float = 0f,
    /** 背景图上间距（em），正数向外撑大、负数向内收 */
    val bgSpacingTop: Float = 0f,
    /** 背景图下间距（em），正数向外撑大、负数向内收 */
    val bgSpacingBottom: Float = 0f,
    /** 命中字距（px）：命中段左侧留白 */
    val letterSpacingBefore: Float = 0f,
    /** 命中字距（px）：命中段右侧留白 */
    val letterSpacingAfter: Float = 0f,
    /** 命中行上下行距：是否只给包含命中的行加行距 */
    val lineSpacingEnabled: Boolean = false,
    /** 命中行上方行距（px） */
    val lineSpacingTop: Float = 0f,
    /** 命中行下方行距（px） */
    val lineSpacingBottom: Float = 0f,
    /** 高亮字体路径，空串表示跟随阅读字体 */
    val font: String = "",
    /** 字重（100..900），null 表示跟随正文 */
    val fontWeight: Int? = null,
    /** display:none，命中段不绘制 */
    val displayNone: Boolean = false,
    /** background-repeat，取值 [HighlightRuleCss.TILE_REPEAT] 等 */
    val bgTileMode: Int = HighlightRuleCss.TILE_REPEAT,
    /** background-position 横向，-1..1 */
    val bgOffsetX: Float = 0f,
    /** background-position 纵向，-1..1 */
    val bgOffsetY: Float = 0f,
    /** background-size，取值 [HighlightRuleCss.FIT_NONE] 等；NONE 时回退 [bgImageFit] */
    val bgFit: Int = HighlightRuleCss.FIT_NONE,
    /** transform：只影响绘制，不参与排版 */
    val transform: CssTransform? = null,
    /** 背景圆角半径（em），随字号缩放 */
    val borderRadiusEm: Float = 0f,
    /** 半高背景：背景只覆盖文字下半部分（荧光笔） */
    val halfHeightBg: Boolean = false,
) {

    val resolvedTextColor: Int
        get() = textColor ?: 0xFF111111.toInt()

    val resolvedAccentColor: Int
        get() = underlineColor ?: textColor ?: 0xFF63C37D.toInt()

    val hasDecoration: Boolean
        get() = underlineMode != 0 || bgImage.isNotBlank() || bgColor != null

    /** 是否设置了命中字距：只影响排版留白，不影响字形是否绘制 */
    val hasLetterSpacing: Boolean
        get() = letterSpacingBefore > 0f || letterSpacingAfter > 0f

    /** 是否设置了命中行行距：只影响命中行所在行高 */
    val hasLineSpacing: Boolean
        get() = lineSpacingEnabled && (lineSpacingTop > 0f || lineSpacingBottom > 0f)

    /** 是否设置了任何命中排版留白（字距或行距） */
    val hasMatchSpacing: Boolean
        get() = hasLetterSpacing || hasLineSpacing

    /**
     * 是否写了任一 CSS 背景属性。
     *
     * 写了就按 CSS 口径绘制（尺寸/重复/定位都跟浏览器同一套换算），不再回退原生适配档位；
     * 判据与阅读页 `TextLine.drawBgImageSegment` 里的分支条件保持一致。
     */
    val hasCssBackground: Boolean
        get() = bgFit != HighlightRuleCss.FIT_NONE ||
            bgTileMode != HighlightRuleCss.TILE_REPEAT ||
            bgOffsetX != 0f ||
            bgOffsetY != 0f

    companion object {
        /**
         * 从规则生成样式快照。
         *
         * 规则带 CSS 真源时，先取原字段做基线，再用 CSS 里写过的属性覆盖——
         * 只写 `color` 的 CSS 不会把背景、下划线等其他样式清空。
         */
        fun from(rule: HighlightRule): HighlightRuleStyle {
            val base = HighlightRuleStyle(
                textColor = rule.textColor,
                underlineMode = rule.underlineMode,
                underlineColor = rule.underlineColor,
                underlineWidth = rule.underlineWidth,
                underlineOffset = rule.underlineOffset,
                underlineSvgPath = rule.underlineSvgPath.orEmpty(),
                bgColor = rule.bgColor,
                bgImage = rule.bgImage.orEmpty(),
                bgImageFit = rule.bgImageFit,
                bgImageScale = rule.bgImageScale,
                npLeft = rule.npLeft,
                npTop = rule.npTop,
                npRight = rule.npRight,
                npBottom = rule.npBottom,
                bgBleedMode = HighlightRule.resolvedBleedMode(rule.bgBleedMode),
                bgSpacingLeft = rule.bgSpacingLeft,
                bgSpacingRight = rule.bgSpacingRight,
                bgSpacingTop = rule.bgSpacingTop,
                bgSpacingBottom = rule.bgSpacingBottom,
                letterSpacingBefore = rule.letterSpacingBefore,
                letterSpacingAfter = rule.letterSpacingAfter,
                lineSpacingEnabled = rule.lineSpacingEnabled,
                lineSpacingTop = rule.lineSpacingTop,
                lineSpacingBottom = rule.lineSpacingBottom,
                font = rule.font.orEmpty(),
            )
            val css = HighlightRuleCssParser.parse(rule.css) { token -> resolvePlaceholder(token) }
                ?: return base
            return base.withCss(css)
        }

        /**
         * 解析文档里的动态颜色占位符：`{textColor}`、`{primaryColor|a:0.15}` 等。
         *
         * 返回 null 表示不认识的占位符，对应声明会被忽略——宁可不上色，也不要写死一个
         * 在深色主题下看不清的颜色。
         */
        private fun resolvePlaceholder(token: String): Int? {
            if (!token.startsWith("{") || !token.endsWith("}")) return null
            val inner = token.substring(1, token.length - 1)
            val segments = inner.split("|")
            val name = segments.firstOrNull()?.trim()?.lowercase() ?: return null
            val alpha = segments.drop(1)
                .firstOrNull { it.startsWith("a:", ignoreCase = true) }
                ?.substring(2)
                ?.toFloatOrNull()
            val bg = backgroundBaseColor()
            val base = when (name) {
                "textcolor" -> ReadBookConfig.textColor
                "backgroundcolor" -> bg
                "primarycolor", "accentcolor" -> ReadBookConfig.textAccentColor
                // 项目没有角色体系，roleColor 回退文字色与文档口径一致
                "rolecolor" -> ReadBookConfig.textColor
                "mutedcolor" -> ColorUtils.blendARGB(ReadBookConfig.textColor, bg, 0.45f)
                else -> return null
            }
            return if (alpha != null) withAlpha(base, alpha) else base
        }

        /** 当前阅读背景色：纯色背景取配置，图片背景按主题亮暗兜底 */
        private fun backgroundBaseColor(): Int = runCatching {
            if (ReadBookConfig.durConfig.curBgType() == 0) {
                ReadBookConfig.durConfig.curBgStr().toColorInt()
            } else if (AppConfig.isNightTheme) {
                0xFF000000.toInt()
            } else {
                0xFFFFFFFF.toInt()
            }
        }.getOrDefault(0xFFFFFFFF.toInt())

        private fun withAlpha(color: Int, alpha: Float): Int {
            val a = (alpha.coerceIn(0f, 1f) * 255f).roundToInt()
            return (color and 0x00FFFFFF) or (a shl 24)
        }

        /** 在颜色已有 alpha 的基础上再乘一次不透明度 */
        private fun applyOpacity(color: Int?, opacity: Float): Int? {
            if (color == null) return null
            if (opacity >= 1f) return color
            val current = (color ushr 24) and 0xFF
            val scaled = (current * opacity.coerceIn(0f, 1f)).roundToInt()
            return (color and 0x00FFFFFF) or (scaled shl 24)
        }
    }

    /** CSS 覆盖：未声明的属性保留基线值 */
    private fun withCss(css: HighlightRuleCssStyle): HighlightRuleStyle {
        val alpha = css.opacity ?: 1f
        return copy(
            textColor = applyOpacity(css.color ?: textColor, alpha),
            underlineMode = css.underlineMode
                ?: if (css.italic == true) 7 else underlineMode,
            // 边框与删除线/下划线共用同一套绘制槽位
            underlineColor = applyOpacity(css.underlineColor ?: css.borderColor ?: underlineColor, alpha),
            underlineWidth = css.underlineWidthDp ?: css.borderWidthDp ?: underlineWidth,
            underlineOffset = css.underlineOffsetDp ?: underlineOffset,
            bgColor = applyOpacity(css.backgroundColor ?: bgColor, alpha),
            // 显式写了 background-image: none 时清空背景图，回到纯色/无背景
            bgImage = css.backgroundImage ?: bgImage,
            bgImageScale = css.bgScale ?: bgImageScale,
            // 九宫格比例只能整组给，声明了就说明适配方式要按九宫格（3）走
            bgImageFit = if (css.npLeft != null) HighlightRule.FIT_NINE_SLICE else bgImageFit,
            npLeft = css.npLeft ?: npLeft,
            npTop = css.npTop ?: npTop,
            npRight = css.npRight ?: npRight,
            npBottom = css.npBottom ?: npBottom,
            bgBleedMode = css.bleedMode ?: bgBleedMode,
            letterSpacingBefore = css.letterSpacingBefore ?: letterSpacingBefore,
            letterSpacingAfter = css.letterSpacingAfter ?: letterSpacingAfter,
            lineSpacingTop = css.lineSpacingTop ?: lineSpacingTop,
            lineSpacingBottom = css.lineSpacingBottom ?: lineSpacingBottom,
            // 命中行行距由字段单独开关，CSS 里写了上下行距就当作要开
            lineSpacingEnabled = lineSpacingEnabled ||
                css.lineSpacingTop != null ||
                css.lineSpacingBottom != null,
            bgSpacingLeft = css.paddingLeftEm ?: bgSpacingLeft,
            bgSpacingRight = css.paddingRightEm ?: bgSpacingRight,
            bgSpacingTop = css.paddingTopEm ?: bgSpacingTop,
            bgSpacingBottom = css.paddingBottomEm ?: bgSpacingBottom,
            fontWeight = css.fontWeight ?: fontWeight,
            displayNone = css.displayNone ?: displayNone,
            bgTileMode = css.bgTileMode ?: bgTileMode,
            bgOffsetX = css.bgOffsetX ?: bgOffsetX,
            bgOffsetY = css.bgOffsetY ?: bgOffsetY,
            bgFit = css.bgFit ?: bgFit,
            transform = css.transform ?: transform,
            borderRadiusEm = css.borderRadiusEm ?: borderRadiusEm,
            halfHeightBg = css.halfHeightBg ?: halfHeightBg,
        )
    }
}
