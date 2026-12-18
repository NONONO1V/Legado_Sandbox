package io.legado.app.help.config

import io.legado.app.help.book.ChapterTitleSplitter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 当前标题设置 → 等价 CSS。
 *
 * 阅读界面的「标题样式 (CSS)」在用户还没手写过 CSS 时显示这段文本，让他能在现有设置上
 * 直接改，而不是面对一个空框——和高亮规则编辑面板里的 CSS 是同一套做法。
 *
 * **整体这一桶给的是真声明**：字号 = 正文大小 + 标题增量，颜色 = 当前主题正文色，
 * 字重 = 标题字重，对齐 = 标题位置，上下间距 = 标题间距。保存后这些项以 CSS 为准，
 * 对应滑块不再生效——只想"看清当前设置"而不改一个字就保存的，调用方应保持 `titleCss`
 * 为空，别把投影固化下来（见 `TipConfigDialog` 的 onSave）。
 *
 * **分部位两桶只给骨架**：章节序号 / 章名的字号由 `titleSubScale` 相对首行缩放得出，
 * 写绝对 `font-size` 会把这个比例顶掉（见 [TitleCssParser] 的分部位说明），所以
 * `.num` / `.name` 里只把换算后的字号写成注释——看一眼知道当前多大，真要固定字号时
 * 取消注释即可。未开启分段时这两桶根本不参与绘制，干脆只留一行说明。
 */
fun ReadBookConfig.titleCssSource(): String {
    val totalSize = textSize + titleSize
    val align = when (titleMode) {
        1 -> "center"
        3 -> "right"
        else -> "left"
    }
    val splitEnabled = titleSplitMode != ChapterTitleSplitter.MODE_NONE
    // 章名行按 titleSubScale 缩放；与 ChapterProvider 里 titleSubPaint 的算法一致
    val subSize = (totalSize * titleSubScale).roundToInt().coerceAtLeast(1)
    return buildString {
        appendLine("/* 当前标题设置的等价样式；保存后字号、颜色、字重、对齐、上下间距以 CSS 为准 */")
        appendLine(".title {")
        append("  color: ").append(textColor.toTitleCssHex()).append(";\n")
        append("  font-size: ").append(totalSize).append("px;\n")
        append("  font-weight: ").append(getTitleBoldWeight()).append(";\n")
        append("  text-align: ").append(align).append(";\n")
        append("  margin-top: ").append(titleTopSpacing).append("px;\n")
        append("  margin-bottom: ").append(titleBottomSpacing).append("px;\n")
        append("}")
        if (splitEnabled) {
            appendLine()
            appendLine()
            appendLine("/* 分段的两桶：首行是章节序号，其余行是章名。只认本行文字自己的样式")
            appendLine("   （color / font-size / font-weight / font-style / letter-spacing /")
            appendLine("   line-height / text-shadow），背景、边框与装饰线只认整体。")
            appendLine("   字号默认由「次行字号」比例缩放，下面的注释取消掉即改成固定字号 */")
            appendLine(".title .num {")
            append("  /* font-size: ").append(totalSize).appendLine("px; */")
            appendLine("}")
            appendLine(".title .name {")
            append("  /* font-size: ").append(subSize).appendLine("px; */")
            append("}")
        } else {
            appendLine()
            appendLine()
            appendLine("/* 分段未开启，只有整体这一桶生效；开启「分段模式」后可用")
            appendLine("   .title .num（章节序号）/ .title .name（章名）单独设样式 */")
        }
    }
}

/** 全不透明输出 `#RRGGBB`，带透明度才补 alpha 通道（与高亮规则投影同口径） */
private fun Int.toTitleCssHex(): String {
    val alpha = (this ushr 24) and 0xFF
    return if (alpha == 0xFF) {
        String.format(Locale.US, "#%06X", this and 0xFFFFFF)
    } else {
        String.format(Locale.US, "#%08X", this)
    }
}
