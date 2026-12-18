package io.legado.app.ui.book.searchContent

import androidx.compose.runtime.Immutable

/**
 * 全文搜索页的全部 UI 状态，[SearchContentViewModel.uiState] 是唯一真源。
 *
 * 旧版状态散在四处：Activity 字段（`durChapterIndex` / `searchJob` / `initJob`）、
 * `SearchView` 里的输入文本、ViewModel 的可变集合（`searchResultList` /
 * `searchResultCounts` / `cacheChapterNames`）与 Adapter 自己的 `items`。搜索过程中
 * 靠 `binding.tvCurrentSearchInfo.post { }` 直接改控件文本、`adapter.addItems()` 增量刷列表，
 * 转屏后正在进行的搜索会随 `lifecycleScope` 取消，界面上却留着半截结果。
 *
 * 现在搜索结果、进度与开关全在这份 state 里，搜索协程挂在 `viewModelScope`，
 * 转屏继续跑；界面只读 state。
 *
 * [results] 是**已按章节顺序累积**的结果列表（不做二次排序，与旧版逐章 append 一致）。
 * [searched] 表示至少跑完过一次搜索，用来区分「还没搜」与「搜完没命中」——后者才显示空态。
 */
@Immutable
data class SearchContentUiState(
    val loaded: Boolean = false,
    val bookUrl: String = "",
    /** 输入框原文；提交搜索时才裁掉首尾空白。 */
    val query: String = "",
    val results: List<SearchResult> = emptyList(),
    val resultCounts: Int = 0,
    val searching: Boolean = false,
    val scannedChapters: Int = 0,
    val totalChapters: Int = 0,
    val searched: Boolean = false,
    /** 当前阅读章下标，命中的行加粗（旧 `SearchContentAdapter` 的 `isFakeBoldText`）。 */
    val durChapterIndex: Int = 0,
    /** 顶栏两项开关，初值取自 ViewModel 的 companion（跨实例保留，与旧版相同）。 */
    val replaceEnabled: Boolean = false,
    val regexReplace: Boolean = false,
    /** 从阅读页带回来的上次结果，进入时定位到这一条。 */
    val initialIndex: Int = 0,
    /** 没有预填结果时打开页面就聚焦输入框（旧 `initSearchView(noSearchResult)`）。 */
    val requestFocus: Boolean = false,
)
