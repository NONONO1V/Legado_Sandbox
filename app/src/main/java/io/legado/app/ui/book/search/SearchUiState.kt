package io.legado.app.ui.book.search

import io.legado.app.data.entities.Book
import io.legado.app.data.entities.SearchBook
import io.legado.app.data.entities.SearchKeyword
import io.legado.app.domain.model.BookShelfState
import io.legado.app.model.webBook.SourceSearchRecord

/** 页内弹窗，同一时刻只开一个；书籍底部弹窗由 [SearchUiState.sheetBook] 单独表达 */
sealed interface SearchDialog {
    data object None : SearchDialog
    data object FontSize : SearchDialog
    data object ClearHistory : SearchDialog
    data object EmptyResult : SearchDialog
}

/** 右下角浮动按钮三态：搜索中 = 停止、可继续 = 继续、其余不显示（对齐旧版 startSearch/searchFinally） */
enum class SearchFabMode { None, Stop, Continue }

/** 慢书源判定阈值，旧版 `duration > 10000` */
const val SearchSlowSourceMillis = 10_000L

/** 进度芯片最多列几个书源名，旧版 `take(2)` */
const val SearchChipNameLimit = 2

/** 书源结果的身份：书架状态按它索引（同名同作者的书不同源要分开） */
internal fun SearchBook.identity(): String = "$bookUrl|$name|$author"

private val SourceSearchRecord.isFinished: Boolean
    get() = status == SourceSearchRecord.Status.SUCCESS ||
        status == SourceSearchRecord.Status.EMPTY ||
        status == SourceSearchRecord.Status.FAILED

private val SourceSearchRecord.isRunning: Boolean
    get() = status == SourceSearchRecord.Status.PENDING ||
        status == SourceSearchRecord.Status.RUNNING

/**
 * 搜索页状态。
 *
 * 结果列表、进度芯片、输入帮助三段都由这一份状态驱动；书架状态按 [shelfStates] 预计算，
 * 不再像旧版那样在 Adapter 的 bind 里逐行回调 Activity。
 */
data class SearchUiState(
    /** 输入框当前文本 */
    val query: String = "",
    /** 已提交的搜索词，空串表示还没搜过 */
    val keyword: String = "",
    /** 过完屏蔽规则的搜索结果 */
    val books: List<SearchBook> = emptyList(),
    /** 未过屏蔽的结果数，进度芯片里的「结果 n」用它 */
    val totalCount: Int = 0,
    val blockedCount: Int = 0,
    val records: List<SourceSearchRecord> = emptyList(),
    val searching: Boolean = false,
    val hasMore: Boolean = true,
    /** 手动停止 / 改过输入之后不再自动续搜，等下一次提交 */
    val searchPaused: Boolean = false,
    val history: List<SearchKeyword> = emptyList(),
    val shelfBooks: List<Book> = emptyList(),
    val groups: List<String> = emptyList(),
    /** 当前搜索范围里的分组名 / 书源名 */
    val scopeNames: List<String> = emptyList(),
    val scopeIsAll: Boolean = true,
    val scopeDisplay: String = "",
    val precision: Boolean = false,
    val showProgress: Boolean = false,
    val progressFontSize: Int = 10,
    /** true 时显示输入帮助（历史 + 书架匹配），false 时显示结果列表 */
    val inputHelpVisible: Boolean = true,
    val menuOpen: Boolean = false,
    val shelfStates: Map<String, BookShelfState> = emptyMap(),
    val dialog: SearchDialog = SearchDialog.None,
    val sheetBook: SearchBook? = null,
) {

    val fabMode: SearchFabMode
        get() = when {
            searching -> SearchFabMode.Stop
            !searchPaused && hasMore && keyword.isNotEmpty() -> SearchFabMode.Continue
            else -> SearchFabMode.None
        }

    val progressCompleted: Int
        get() = records.count { it.isFinished }

    val progressTotal: Int
        get() = records.size

    /** 还有书源没跑完（PENDING / RUNNING），决定芯片显示「慢」还是「未返回」 */
    val chipSearching: Boolean
        get() = records.any { it.isRunning }

    val slowSourceNames: List<String>
        get() = records
            .filter { it.isRunning && it.duration > SearchSlowSourceMillis }
            .map { it.sourceName }

    val failedSourceNames: List<String>
        get() = records
            .filter { it.status == SourceSearchRecord.Status.FAILED }
            .map { it.sourceName }

    /** 搜索进度芯片是否显示：设置里关掉、或一个书源都没开始时不显示 */
    val chipVisible: Boolean
        get() = showProgress && records.isNotEmpty()

    fun shelfStateOf(book: SearchBook): BookShelfState =
        shelfStates[book.identity()] ?: BookShelfState.NOT_IN_SHELF
}

/**
 * 页面动作表。所有写配置、调搜索模型、弹 Fragment 的动作都在宿主里实现。
 */
data class SearchActions(
    val onBack: () -> Unit,
    val onQueryChange: (String) -> Unit,
    val onSubmit: (String) -> Unit,
    val onQueryFocusChanged: (Boolean) -> Unit,
    val onClearQuery: () -> Unit,
    val onOpenMenu: () -> Unit,
    val onDismissMenu: () -> Unit,
    val onToggleSearch: () -> Unit,
    val onLoadMore: () -> Unit,
    /** 进度芯片：打开书源状态面板 */
    val onOpenSourceStatus: () -> Unit,
    val onSetPrecision: (Boolean) -> Unit,
    val onSetShowProgress: (Boolean) -> Unit,
    val onOpenFontSize: () -> Unit,
    val onOpenBlockRule: () -> Unit,
    val onOpenScope: () -> Unit,
    val onOpenSourceManage: () -> Unit,
    val onOpenLog: () -> Unit,
    /** 菜单里点已选中的分组 / 书源 = 从范围里去掉 */
    val onRemoveScope: (String) -> Unit,
    /** 菜单里点未选中的分组 = 加入范围 */
    val onSelectScope: (String) -> Unit,
    /** 「全部书源」 */
    val onClearScope: () -> Unit,
    val onBookClick: (SearchBook) -> Unit,
    val onBookLongClick: (SearchBook) -> Unit,
    val onSearchHistoryKey: (String) -> Unit,
    val onDeleteHistory: (SearchKeyword) -> Unit,
    val onClearHistory: () -> Unit,
    val onConfirmClearHistory: () -> Unit,
    /** 结果为空时：按当前精准搜索开关决定是关精准还是切全部分组 */
    val onFixEmptyResult: () -> Unit,
    val onCommitFontSize: (Int) -> Unit,
    val onResetFontSize: () -> Unit,
    val onDismissDialog: () -> Unit,
    val onDismissSheet: () -> Unit,
    val onAddToShelf: (SearchBook) -> Unit,
    val onShowBookInfo: (SearchBook) -> Unit,
)
