package io.legado.app.ui.book.info.compose

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.legado.app.R
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.SearchBook
import io.legado.app.data.repository.ReadRecordRepository
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.LocalConfig
import io.legado.app.help.book.BookTagHelper
import io.legado.app.help.book.isLocal
import io.legado.app.help.book.isLocalTxt
import io.legado.app.help.book.isWebFile
import io.legado.app.model.login.isLoginUiV2
import io.legado.app.ui.book.info.BookInfoViewModel
import io.legado.app.utils.ConvertUtils
import io.legado.app.utils.FileDoc
import io.legado.app.utils.formatReadDuration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import splitties.init.appCtx

/**
 * 书籍详情页菜单的动态可见性 / 勾选态。
 *
 * 对应原 View 版 `onMenuOpened` 里那一堆 `menu.findItem(...)?.isVisible / isChecked`：
 * 展开菜单前必须按当前 book / 书源 / 配置重算一遍，否则残留上次的可见性。
 * Compose 侧由 Controller 在菜单展开前 [refreshMenu] 刷新，Screen 直接读。
 */
data class BookInfoMenuState(
    val inBookshelf: Boolean = false,
    val hasCustomBtn: Boolean = false,
    val hasBookSource: Boolean = false,
    val hasLoginUrl: Boolean = false,
    val isLocalTxt: Boolean = false,
    val isLocal: Boolean = false,
    val canUpdateChecked: Boolean = true,
    val splitLongChapterChecked: Boolean = true,
    val deleteAlertChecked: Boolean = false,
    val showReadRecordChecked: Boolean = false,
    val showAuthorOtherWorksChecked: Boolean = false,
    val showBookTagChecked: Boolean = false,
)

/**
 * 书籍详情页状态持有者。
 *
 * 收拢 View 版 `BookInfoActivity` 里散落在 `showBook` / `upGroup` / `upTag` / `upKinds` /
 * `upReadRecord` / `upLoading` / `showAuthorOtherWorks` 的 UI 状态与数据副作用。
 * LiveData → 本类的桥接由宿主在 `onActivityCreated` 完成；Screen 只读这里的 Compose 状态
 * 并回调 [BookInfoActions]。
 *
 * ViewModel（951 行）与 UI 框架无关，整体复用不改；本类只负责把它的输出转成 Compose 状态。
 *
 * @param scope 阅读记录 Flow 收集等协程的作用域（宿主 viewModelScope）
 */
class BookInfoController(
    private val viewModel: BookInfoViewModel,
    private val actions: BookInfoActions,
    private val scope: CoroutineScope,
) {
    private val readRecordRepository by lazy { ReadRecordRepository(appDb.readRecordDao) }
    private var readRecordJob: Job? = null
    private var chapterList: List<BookChapter>? = null

    // ── 书籍与书架状态 ──

    var book by mutableStateOf<Book?>(null)
        private set
    var inBookshelf by mutableStateOf(false)
        private set
    var isWebFile by mutableStateOf(false)
        private set

    /** 目录行文案（`toc_s` 格式串，含"加载中/加载失败/当前章节名"三种态） */
    var tocText by mutableStateOf<String?>(null)
        private set

    /** 最新章节行文案（`lasted_show` 格式串） */
    var lastedText by mutableStateOf<String?>(null)
        private set

    // ── 信息行 ──

    /** 分组行文案；null 表示该行不显示（本地书籍无分组等） */
    var groupText by mutableStateOf<String?>(null)
        private set

    /** 标签行文案；null 表示整行隐藏 */
    var tagText by mutableStateOf<String?>(null)
        private set

    /** 阅读记录行文案；null 表示整行隐藏 */
    var readRecordText by mutableStateOf<String?>(null)
        private set

    // ── 简介区（四形态分派在 Screen 侧 BookInfoIntroSection）──

    /** 简介原文（`book.getDisplayIntro()`，customIntro 优先；含 `<useweb>`/`<usehtml>`/`<md>` 前缀） */
    var introText by mutableStateOf<String?>(null)
        private set

    /**
     * 简介渲染所需书源快照：usehtml 的图片源与 PhotoDialog sourceUrl、useweb 的 JS 桥与注入。
     *
     * ViewModel 的 `upBook` 在 postValue(book) 前先设好 bookSource，故 [onBookLoaded]
     * 里同步采集即可（旧版 showBookIntro 也是同一时机读 viewModel.bookSource）。
     */
    var introBookSource by mutableStateOf<BookSource?>(null)
        private set

    // ── 分类标签行 ──

    var kinds by mutableStateOf<List<String>>(emptyList())
        private set

    /** 有书源时标签可点（走 js 回调转搜索），纯本地书只作展示 */
    var kindsClickable by mutableStateOf(false)
        private set

    // ── 作者其他作品 ──

    var authorOtherWorksState by mutableStateOf<BookInfoViewModel.AuthorOtherWorksState>(
        BookInfoViewModel.AuthorOtherWorksState.Idle,
    )
        private set

    /** 区块整体可见性（配置开关 + 本地书 + 作者为空 三条任一不满足即隐藏） */
    var authorOtherWorksVisible by mutableStateOf(false)
        private set

    // ── 菜单 ──

    var menuState by mutableStateOf(BookInfoMenuState())
        private set

    /**
     * 宿主侧标志位同步入口。
     *
     * `inBookshelf` / `bookSource` / `hasCustomBtn` 是 ViewModel 上的普通 var（非 LiveData），
     * 变化不会自动重组；宿主在加入书架、换源、编辑书源返回等时机调用本方法推一次。
     */
    fun refreshHostFlags() {
        inBookshelf = viewModel.inBookshelf
        refreshMenu()
        // 书架状态变化会改变标签行可见性（标签属书架管理功能）
        book?.let { upTag(it) }
    }

    /** 菜单展开前刷新动态可见性 / 勾选态（对应原 onMenuOpened） */
    fun refreshMenu() {
        val book = this.book
        val source = viewModel.bookSource
        menuState = BookInfoMenuState(
            inBookshelf = viewModel.inBookshelf,
            hasCustomBtn = viewModel.hasCustomBtn,
            hasBookSource = source != null,
            hasLoginUrl = source?.let { !it.loginUrl.isNullOrBlank() || it.isLoginUiV2() } ?: false,
            isLocalTxt = book?.isLocalTxt ?: false,
            isLocal = book?.isLocal ?: false,
            canUpdateChecked = book?.canUpdate ?: true,
            splitLongChapterChecked = book?.getSplitLongChapter() ?: true,
            deleteAlertChecked = LocalConfig.bookInfoDeleteAlert,
            showReadRecordChecked = AppConfig.bookInfoShowReadRecord,
            showAuthorOtherWorksChecked = AppConfig.bookInfoShowAuthorOtherWorks,
            showBookTagChecked = AppConfig.bookInfoShowBookTag,
        )
    }

    // ── LiveData 桥接入口（宿主 observe 后调用）──

    fun onBookLoaded(book: Book) {
        this.book = book
        isWebFile = book.isWebFile
        // 书架标志必须随每本书刷新：controller.inBookshelf 驱动底部操作栏的
        // 书架按钮（图标 / 状态文字）与主按钮文案（开始 / 继续阅读），漏了这次同步，
        // 「书架里的书」进详情页会错显「放入书架 + 开始阅读」
        // （viewModel.initData 里 inBookshelf 先于 upBook 就设好，这里直接取）
        inBookshelf = viewModel.inBookshelf
        refreshMenu()
        upKinds(book)
        upTag(book)
        upReadRecord(book)
        loadGroupName(book)
        upAuthorOtherWorksVisibility(book)
        viewModel.prepareAuthorOtherWorks(book)
        lastedText = appCtx.getString(R.string.lasted_show, book.latestChapterTitle)
        // 目录行文案 = toc_s + book.durChapterTitle（即"当前章节"），依赖 book 与 chapterList
        // 两样。旧版只在 upLoading（章节列表回来）时才算，于是**从阅读页返回详情页**
        // 时不会重算 —— 内存里的 Book 快照停在进入详情页那一刻，目录行也就停在
        // 旧进度。这里在拿到新书快照时补算一次；首次进入时 chapterList 还是空的，
        // 跳过即可，等 onChapterListLoaded 再算，免得先闪一下"加载失败"。
        if (!chapterList.isNullOrEmpty()) {
            updateTocText(false)
        }
        // 简介随每本书刷新（旧 showBookIntro 在 showBook 内调用，同一时机）
        introText = book.getDisplayIntro()
        introBookSource = viewModel.bookSource
    }

    fun onTocLoading(isLoading: Boolean) {
        updateTocText(isLoading)
    }

    fun onChapterListLoaded(chapterList: List<BookChapter>) {
        this.chapterList = chapterList
        updateTocText(false)
    }

    fun onAuthorOtherWorksState(state: BookInfoViewModel.AuthorOtherWorksState) {
        authorOtherWorksState = state
    }

    // ── 数据副作用（原 Activity 私有方法平移）──

    private fun updateTocText(isLoading: Boolean) {
        tocText = when {
            isLoading -> appCtx.getString(R.string.toc_s, appCtx.getString(R.string.loading))
            chapterList.isNullOrEmpty() -> {
                // 加载失败时最新章节回退到 book 上的旧值（原 upLoading 的 else 分支同理）
                val latest = book?.latestChapterTitle.orEmpty()
                lastedText = appCtx.getString(R.string.lasted_show, latest)
                appCtx.getString(R.string.toc_s, appCtx.getString(R.string.error_load_toc))
            }

            else -> {
                // 标题按 durChapterIndex 从**已加载的目录**里取，而不是直接用
                // book.durChapterTitle：后者只在 ReadBook.saveRead() 落库时才更新，
                // 翻章后到落库前仍是旧值。而 durChapterIndex 已由
                // BookInfoViewModel.upBook 用内存值校正过，始终是最新章号。
                // 目录里查不到（比如目录被服务端换过、index 越界）才回退库里的标题。
                val index = book?.durChapterIndex
                val title = chapterList?.firstOrNull { it.index == index }?.title
                    ?: book?.durChapterTitle.orEmpty()
                val latest = book?.latestChapterTitle.orEmpty()
                lastedText = appCtx.getString(R.string.lasted_show, latest)
                appCtx.getString(R.string.toc_s, title)
            }
        }
    }

    /**
     * 分类标签行。本地书籍额外在末尾追加文件大小（原 upKinds 的 IO 查询）。
     *
     * 有书源时 [kindsClickable] 为 true，Screen 的点击回调转 [BookInfoActions.onKindClick]；
     * 无书源时标签只作展示，不可点（原 setLabels 不带监听的分支）。
     */
    private fun upKinds(book: Book) {
        scope.launch {
            var kinds = book.getKindList()
            if (book.isLocal) {
                withContext(Dispatchers.IO) {
                    val size = FileDoc.fromFile(book.bookUrl).size
                    if (size > 0) {
                        kinds = kinds.toMutableList().apply {
                            add(ConvertUtils.formatFileSize(size))
                        }
                    }
                }
            }
            this@BookInfoController.kinds = kinds
            kindsClickable = viewModel.bookSource != null
        }
    }

    /**
     * 标签行文案。标签属书架管理功能：未加入书架（或关了「显示标签」开关）时整行隐藏。
     *
     * 刷新入口见 [refreshTag]（宿主 setTags / 书架状态变化时调用）。
     */
    fun refreshTag(book: Book) = upTag(book)

    private fun upTag(book: Book) {
        if (!AppConfig.bookInfoShowBookTag || !viewModel.inBookshelf) {
            tagText = null
            return
        }
        val tags = BookTagHelper.parse(book.customTag)
        val text = if (tags.isEmpty()) {
            appCtx.getString(R.string.bookshelf_tag_none)
        } else {
            tags.joinToString(", ")
        }
        tagText = appCtx.getString(R.string.book_tag_s, text)
    }

    /**
     * 阅读记录行文案。
     *
     * 原实现每次 showBook 都取消上一个收集再重开（切书时旧书的 Flow 必须断），
     * 这里沿用同一口径：`readRecordJob?.cancel()` 后重 launch。
     *
     * 刷新入口见 [refreshReadRecord]（宿主切换「显示阅读记录」开关时调用）。
     */
    fun refreshReadRecord(book: Book) = upReadRecord(book)

    private fun upReadRecord(book: Book) {
        if (!AppConfig.enableReadRecord || !AppConfig.bookInfoShowReadRecord) {
            readRecordText = null
            return
        }
        readRecordJob?.cancel()
        readRecordJob = scope.launch {
            readRecordRepository.getBookReadTime(book.name, book.author)
                .collect { totalReadTime ->
                    readRecordText = if (totalReadTime <= 0L) {
                        appCtx.getString(R.string.no_read_record)
                    } else {
                        val totalStr = formatReadDuration(appCtx, totalReadTime)
                        appCtx.getString(R.string.book_read_time_label, totalStr)
                    }
                }
        }
    }

    /**
     * 分组行文案刷新入口（宿主 GroupSelectDialog.upGroup 回调时调用）。
     */
    fun refreshGroupName(book: Book) = loadGroupName(book)

    /** 分组名异步查库（原 loadGroup 回调写 tvGroup） */
    private fun loadGroupName(book: Book) {
        viewModel.loadGroup(book.group) { names ->
            groupText = if (names.isNullOrEmpty()) {
                val none = if (book.isLocal) {
                    appCtx.getString(R.string.local_no_group)
                } else {
                    appCtx.getString(R.string.no_group)
                }
                appCtx.getString(R.string.group_s, none)
            } else {
                appCtx.getString(R.string.group_s, names)
            }
        }
    }

    /**
     * 作者其他作品区块可见性刷新入口（宿主切换「显示作者其他作品」开关时调用）。
     */
    fun refreshAuthorOtherWorksVisibility(book: Book) = upAuthorOtherWorksVisibility(book)

    private fun upAuthorOtherWorksVisibility(book: Book) {
        authorOtherWorksVisible = AppConfig.bookInfoShowAuthorOtherWorks &&
            !book.isLocal &&
            book.getRealAuthor().isNotBlank()
    }

    // ── 封面 ──

    /**
     * 封面重绘代号。
     *
     * 换封面弹窗改的是**同一个 Book 实例**的 `customCoverUrl`（宿主 coverChangeTo），
     * Compose 状态对象没换、不会重组；[io.legado.app.ui.widget.components.AppBookCover]
     * 内部的 `requestKey` 也不含 customCoverUrl，靠它自己察觉不到。
     * 旧版是 coverChangeTo 里直接 `showCover(book)` 重载。这里宿主调 [refreshCover]
     * 递增本代号，Screen 用 `key(coverEpoch)` 把封面子树整体重建，路径自然重算。
     */
    var coverEpoch by mutableStateOf(0)
        private set

    /** 换封面后调用：递增 [coverEpoch] 触发封面重绘 */
    fun refreshCover() {
        coverEpoch++
    }

    // ── Screen 侧便捷读取 ──

    fun getBookShelfState(book: SearchBook) = viewModel.getBookShelfState(book)

    /** 宿主销毁时取消仍在收集的 Flow（对应原 Activity.onDestroy 的 readRecordJob?.cancel()） */
    fun clear() {
        readRecordJob?.cancel()
        readRecordJob = null
    }
}
