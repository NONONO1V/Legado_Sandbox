package io.legado.app.ui.book.info.edit

import android.app.Application
import android.database.sqlite.SQLiteConstraintException
import io.legado.app.base.BaseViewModel
import io.legado.app.constant.AppLog
import io.legado.app.constant.BookType
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.help.book.BookHelp
import io.legado.app.help.book.addType
import io.legado.app.help.book.isAudio
import io.legado.app.help.book.isImage
import io.legado.app.help.book.isLocal
import io.legado.app.help.book.isVideo
import io.legado.app.help.book.removeType
import io.legado.app.model.ReadBook
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * 书籍信息编辑页的状态真源。
 *
 * 旧版只有一个 `MutableLiveData<Book>`，UI 把五个输入框的文本放在
 * `ActivityBookInfoEditBinding` 里自己管，`saveData()` 再一次性读控件写回实体。
 * 现在改成 [StateFlow] 装 [BookInfoEditUiState]：输入框只往这里写原文，
 * [save] 是唯一把原文解析进 `Book` 的地方，避免中间态被视图归一化顶掉。
 *
 * 封面是另一处坑：`Book` 是 Room 的可变实体，`customCoverUrl` 就地改不会触发重组。
 * 旧版靠 `ivCover.load(book)` 命令式重画，Compose 侧改成 [upCover] 里递增
 * `coverVersion`，由界面 `key(version)` 强制整棵封面重建。
 */
class BookInfoEditViewModel(application: Application) : BaseViewModel(application) {

    private val _uiState = MutableStateFlow(BookInfoEditUiState())
    val uiState: StateFlow<BookInfoEditUiState> = _uiState.asStateFlow()

    /** 正在编辑的实体；只有 [loadBook] 与 [save] 会碰它。 */
    private var book: Book? = null

    fun loadBook(bookUrl: String?) {
        if (bookUrl.isNullOrBlank() || _uiState.value.loaded || book != null) return
        execute {
            appDb.bookDao.getBook(bookUrl)
        }.onSuccess { loaded ->
            if (loaded == null) {
                // 取不到书时旧版是空表单（保存时 book 为 null 直接返回），
                // 这里同样要把 loaded 置真，否则 loading 会一直转下去
                _uiState.update { it.copy(loaded = true) }
                return@onSuccess
            }
            book = loaded
            _uiState.update {
                it.copy(
                    loaded = true,
                    bookUrl = loaded.bookUrl,
                    name = loaded.name,
                    author = loaded.author,
                    typeIndex = when {
                        loaded.isVideo -> 4
                        loaded.isImage -> 2
                        loaded.isAudio -> 1
                        else -> 0
                    },
                    coverUrl = loaded.getDisplayCover().orEmpty(),
                    intro = loaded.getDisplayIntro().orEmpty(),
                )
            }
            upCover()
        }
    }

    fun onNameChange(value: String) = _uiState.update { it.copy(name = value) }

    fun onAuthorChange(value: String) = _uiState.update { it.copy(author = value) }

    fun onTypeChange(index: Int) = _uiState.update { it.copy(typeIndex = index) }

    fun onCoverUrlChange(value: String) = _uiState.update { it.copy(coverUrl = value) }

    fun onIntroChange(value: String) = _uiState.update { it.copy(intro = value) }

    /** 刷新封面 / 选定封面：先把输入框原文落到实体，再重取封面快照。 */
    fun applyCoverUrl(coverUrl: String) {
        book?.customCoverUrl = coverUrl
        _uiState.update { it.copy(coverUrl = coverUrl) }
        upCover()
    }

    /** 「刷新封面」按钮：用当前输入框里的地址重画。 */
    fun refreshCover() {
        applyCoverUrl(_uiState.value.coverUrl)
    }

    private fun upCover() {
        val current = book ?: return
        _uiState.update {
            it.copy(
                coverName = current.name,
                coverAuthor = current.author,
                coverOrigin = current.origin,
                coverPath = current.getDisplayCover(),
                coverVersion = it.coverVersion + 1,
            )
        }
    }

    /**
     * 把表单原文一次性解析进实体并写库。
     *
     * 与旧版 `saveData()` 逐字对应：类型位运算、`customCoverUrl` / `customIntro`
     * 与原始值相同时回填 null、`BookHelp.updateCacheFolder` 搬缓存目录。
     */
    fun save(onSaved: () -> Unit) {
        val current = book ?: return
        val texts = _uiState.value
        execute {
            val oldBook = current.copy()
            current.name = texts.name
            current.author = texts.author
            val local = if (current.isLocal) BookType.local else 0
            val bookType = when (texts.typeIndex) {
                4 -> BookType.video or local
                2 -> BookType.image or local
                1 -> BookType.audio or local
                else -> BookType.text or local
            }
            current.removeType(
                BookType.video,
                BookType.local,
                BookType.image,
                BookType.audio,
                BookType.text,
            )
            current.addType(bookType)
            // 空串与 null 在 getDisplayCover()/getDisplayIntro() 里等价，
            // 与旧版「和原值相同才回填 null」的口径保持一致
            current.customCoverUrl = texts.coverUrl
                .takeIf { it.isNotEmpty() && it != current.coverUrl }
            current.customIntro = texts.intro
                .takeIf { it.isNotEmpty() && it != current.intro }
            BookHelp.updateCacheFolder(oldBook, current)
            if (ReadBook.book?.bookUrl == current.bookUrl) {
                ReadBook.book = current
            }
            appDb.bookDao.update(current)
        }.onSuccess {
            onSaved.invoke()
        }.onError {
            if (it is SQLiteConstraintException) {
                AppLog.put("书籍信息保存失败，存在相同书名作者书籍\n$it", it, true)
            } else {
                AppLog.put("书籍信息保存失败\n$it", it, true)
            }
        }
    }
}
