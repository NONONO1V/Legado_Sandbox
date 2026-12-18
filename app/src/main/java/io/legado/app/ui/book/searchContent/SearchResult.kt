package io.legado.app.ui.book.searchContent

import androidx.compose.runtime.Immutable

/**
 * 全文搜索命中项。
 *
 * 纯数据：正文高亮在 Compose 侧由 `SearchContentScreen` 用 `AnnotatedString` 现算。
 * 旧版这里还有个 `getHtmlCompat(textColor, accentColor)` 生成 Spannable 供
 * `SearchContentAdapter` 直接塞给 TextView，Adapter 随第 39 批删除后一并移除——
 * 换成 AnnotatedString 后颜色与下划线分支都能直接取主题 token，不必再转十六进制字符串。
 *
 * 该类型同时被阅读页的搜索菜单复用（`IntentData` 回传链路），字段不做增删。
 */
@Immutable
data class SearchResult(
    val resultCount: Int = 0,
    val resultCountWithinChapter: Int = 0,
    val resultText: String = "",
    val chapterTitle: String = "",
    val query: String = "",
    val pageSize: Int = 0,
    val chapterIndex: Int = 0,
    val pageIndex: Int = 0,
    val queryIndexInResult: Int = 0,
    val queryIndexInChapter: Int = 0,
    val isRegex: Boolean = false,
)
