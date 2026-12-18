package io.legado.app.ui.book.info.edit

/**
 * 书籍信息编辑页的全部 UI 状态，[BookInfoEditViewModel.uiState] 是唯一真源。
 *
 * 旧版把五个输入框的文本散在 `ActivityBookInfoEditBinding` 的 EditText 里，
 * 另有一份 `Book` 实体在 ViewModel 中，`upView()` 只负责往控件灌值、
 * `saveData()` 才反过来从控件读文本并写回实体。转屏时控件自行恢复文本，
 * 实体却可能已被重建，两者容易错位。
 *
 * 现在遵循「表单原文与解析值分层」：这里的 [name] / [author] / [coverUrl] / [intro]
 * 一律是输入框**原文**（允许空串、允许中间态），只有 [save][BookInfoEditViewModel.save]
 * 一处把它们解析进 `Book` 实体。旧版 `sp_type` 的位置也存成 [typeIndex]，
 * 与 [io.legado.app.R.array.book_type] 的下标一一对应。
 *
 * 封面另有一组快照字段：[coverPath] / [coverName] / [coverAuthor] / [coverOrigin] /
 * [bookUrl] 是 `AppBookCover` 的取图身份，只有「刷新封面 / 选定封面」时才重算。
 * `Book` 是可变实体，同实例改 `customCoverUrl` 不会触发重组，因此用 [coverVersion]
 * 递增配合 `key()` 强制整棵封面重建（与 `BookInfoScreen` 的 `coverEpoch` 同理）。
 */
data class BookInfoEditUiState(
    val loaded: Boolean = false,
    val bookUrl: String = "",
    val name: String = "",
    val author: String = "",
    /** `R.array.book_type` 的下标：0 文本 / 1 音频 / 2 图片 / 3 文件 / 4 视频。 */
    val typeIndex: Int = 0,
    val coverUrl: String = "",
    val intro: String = "",
    val coverName: String = "",
    val coverAuthor: String = "",
    val coverOrigin: String = "",
    val coverPath: String? = null,
    val coverVersion: Int = 0,
)
