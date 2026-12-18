package io.legado.app.ui.shwidget

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

/**
 * 搜索命中词的默认高亮底色。
 *
 * 半透明黄，深浅两套主题下都够醒目，与旧 `SearchHighlightUtils` 的默认黄同口径。
 * 用它而不是槽位色，是因为高亮必须在任意主题（含用户自定义配色）下都读得出来。
 */
val ShHighlightBackground = Color(0x66FFEB3B)

/**
 * 把 [query] 在 [text] 里的每次出现都标成高亮（底色 + 半粗）。
 *
 * 旧实现靠 `SearchHighlightUtils` 生成 `Spanned` 喂给 TextView；Compose 的
 * [androidx.compose.foundation.text.BasicText] 只吃 `AnnotatedString`，
 * 所以日志、崩溃日志、帮助搜索三处统一走这里，别再各写一份切片逻辑。
 *
 * 查询为空或没有命中时原样返回，不做无谓的内存分配。
 */
fun highlightQuery(
    text: String,
    query: String,
    background: Color = ShHighlightBackground,
): AnnotatedString {
    if (query.isEmpty()) return AnnotatedString(text)
    return buildAnnotatedString {
        var cursor = 0
        while (true) {
            val hit = text.indexOf(query, cursor, ignoreCase = true)
            if (hit < 0) {
                append(text.substring(cursor))
                break
            }
            append(text.substring(cursor, hit))
            withStyle(SpanStyle(background = background, fontWeight = FontWeight.SemiBold)) {
                append(text.substring(hit, hit + query.length))
            }
            cursor = hit + query.length
        }
    }
}
