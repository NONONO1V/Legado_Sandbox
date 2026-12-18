package io.legado.app.ui.book.manage

/**
 * 分组下拉里的一行。
 *
 * `BookGroup` 覆写了 `equals`/`hashCode`（`BookGroup.kt:63`），不能直接当列表元素，
 * 否则分组改名后 Room 重发的新列表与当前列表逐元素相等，那一行不会重组。
 */
data class BookGroupRow(
    val groupId: Long,
    val groupName: String,
)

/**
 * 书架管理列表里的一行书。
 *
 * `Book` 覆写 `equals`/`hashCode` 只比 `bookUrl`（`Book.kt:131`），直接喂给
 * `LazyColumn.items` 会出现「改名 / 改分组后那一行不重组」。这里拆成全字段参与 equals
 * 的纯值模型，实体另存 [BookshelfManageViewModel] 的 `bookMap` 供写库使用。
 *
 * 封面四件套是 [io.legado.app.ui.widget.components.AppBookCover] 的取图身份，
 * 与旧 `ivCover.load(book, false)` 一致：`coverPath` 取 `getDisplayCover()`
 * （自定义封面优先）、`coverOrigin` 用来补全站内相对地址。
 */
data class BookManageRow(
    val bookUrl: String,
    val name: String,
    val author: String,
    val coverPath: String?,
    val coverName: String,
    val coverAuthor: String,
    val coverOrigin: String,
    /** 本地书显示「本地」，其余显示书源名。 */
    val originLabel: String,
    /** 命中分组名逗号连接；空串时界面回落 `no_group`。 */
    val groupLabel: String,
    val group: Long,
    val isLocal: Boolean,
    val order: Int,
)

/** 页面内弹窗，全部声明式挂在 [BookshelfManageUiState.dialog] 上，Compose 页不再用 View 弹窗。 */
sealed interface BookshelfManageDialog {

    /** 批量删除确认：始终带「同时删除源文件」勾选框。 */
    data object DeleteSelection : BookshelfManageDialog

    /** 单行删除确认：只有本地书才显示「同时删除源文件」勾选框。 */
    data class DeleteBook(val bookUrl: String, val isLocal: Boolean) : BookshelfManageDialog

    /** 批量换源进度；返回键 / 取消会连带取消 `batchChangeSourceCoroutine`。 */
    data object BatchChangeSource : BookshelfManageDialog
}

/**
 * [io.legado.app.ui.book.group.GroupSelectDialog] 的 requestCode。
 *
 * 旧版 22 / 34 / 42 散在 Activity 里、12 藏在 `BookAdapter.groupRequestCode`；
 * 现在收在一处，Activity 的 `upGroup` 与界面发起选组都读这里。
 */
object BookshelfManageRequest {
    const val ItemGroup = 12
    const val MoveToGroup = 22
    const val AddToGroup = 34
    const val RemoveFromGroup = 42
}

/**
 * 书架管理页的全部 UI 状态，[BookshelfManageViewModel.uiState] 是唯一真源。
 *
 * 旧版状态散在四处：Activity 字段（`groupId` / `groupName` / `books` / `groupList`）、
 * `SearchView` 里的查询词、`BookAdapter` 私有的 `selectedBooks` / `actionItem`、
 * ViewModel 的两个 `MutableLiveData`（批量换源进度）。转屏时前两套由 View 自行恢复、
 * 后两套由 ViewModel 保留，极易错位。现在全收进这一份。
 *
 * [books] 是「已按分组排序规则排好 + 已按 [query] 过滤」的**可见列表**，
 * [selectedUrls] 则保留跨过滤条件的选中集合；[selectedCount] 只数仍存在于可见列表里的
 * 选中项，与旧 `adapter.selection.size` 的口径一致。
 */
data class BookshelfManageUiState(
    val groupId: Long = -1,
    val groupName: String = "",
    val groups: List<BookGroupRow> = emptyList(),
    val books: List<BookManageRow> = emptyList(),
    val query: String = "",
    val selectedUrls: Set<String> = emptySet(),
    val selectedCount: Int = 0,
    /** 手动排序（3）且没有搜索词时才允许拖拽；搜索态下重排会把被过滤掉那些的顺序写乱。 */
    val canDrag: Boolean = false,
    val openBookInfoByClickTitle: Boolean = false,
    val dialog: BookshelfManageDialog? = null,
    val batchProcess: String = "",
)
