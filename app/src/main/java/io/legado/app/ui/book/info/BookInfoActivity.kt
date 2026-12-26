package io.legado.app.ui.book.info

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.constant.AppLog
import io.legado.app.constant.BookType
import io.legado.app.constant.EventBus
import io.legado.app.data.appDb
import io.legado.app.exception.NoStackTraceException
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.BookChapter
import io.legado.app.help.AppWebDav
import io.legado.app.help.book.BookTagHelper
import io.legado.app.help.book.addType
import io.legado.app.help.book.getRemoteUrl
import io.legado.app.help.book.isAudio
import io.legado.app.help.book.isImage
import io.legado.app.help.book.isLocal
import io.legado.app.help.book.isVideo
import io.legado.app.help.book.isWebFile
import io.legado.app.help.book.removeType
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ApplicationThemeManager
import io.legado.app.help.config.LocalConfig
import io.legado.app.lib.dialogs.selector
import io.legado.app.model.BookCover
import io.legado.app.model.SourceCallBack
import io.legado.app.model.remote.RemoteBookWebDav
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.ui.association.OnLineImportActivity
import io.legado.app.ui.book.audio.AudioPlayActivity
import io.legado.app.ui.book.changecover.ChangeCoverDialog
import io.legado.app.ui.book.changesource.ChangeBookSourceDialog
import io.legado.app.ui.book.group.GroupSelectDialog
import io.legado.app.ui.book.info.compose.BookInfoActions
import io.legado.app.ui.book.info.compose.BookInfoController
import io.legado.app.ui.book.info.compose.BookInfoScreen
import io.legado.app.ui.book.info.edit.BookInfoEditActivity
import io.legado.app.ui.book.manga.ReadMangaActivity
import io.legado.app.ui.book.read.ReadBookActivity
import io.legado.app.ui.book.read.ReadBookActivity.Companion.RESULT_DELETED
import io.legado.app.ui.book.search.SearchActivity
import io.legado.app.ui.book.source.edit.BookSourceEditActivity
import io.legado.app.ui.book.readRecord.BookReadRecordActivity
import io.legado.app.ui.book.toc.TocActivityResult
import io.legado.app.ui.video.VideoPlayerActivity
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.login.SourceLoginActivity
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.widget.dialog.PhotoDialog
import io.legado.app.ui.widget.dialog.VariableDialog
import io.legado.app.ui.widget.dialog.WaitDialog
import io.legado.app.utils.ColorUtils
import io.legado.app.utils.GSON
import io.legado.app.utils.StartActivityContract
import io.legado.app.utils.longSnackbar
import io.legado.app.utils.longToastOnUi
import io.legado.app.utils.observeEvent
import io.legado.app.utils.openFileUri
import io.legado.app.utils.openUrl
import io.legado.app.utils.postEvent
import io.legado.app.utils.sendToClip
import io.legado.app.utils.setLightStatusBar
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Checkbox
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton

/**
 * 书籍详情页宿主（Compose 化，迁移阶段 0~4 见 `docs/architecture/书籍信息页Compose化计划.md`）。
 *
 * Activity 只保留三类职责：
 * 1. 平台操作（共享弹窗、跳转、toast、持久化），经 [BookInfoActions] 提供给 Screen；
 * 2. ViewModel LiveData → [BookInfoController] 的状态桥接；
 * 3. 5 个共享弹窗的回调（[GroupSelectDialog] / [ChangeBookSourceDialog] / [ChangeCoverDialog] /
 *    [VariableDialog] / [BookTagSelectDialog]）——其中 [GroupSelectDialog]、
 *    [ChangeCoverDialog] 与 [BookTagSelectDialog] 已 Compose 化，其余仍是 View 弹窗；
 *    无论哪种实现，宿主都继续 `implements` + `showDialogFragment` 打开，回调接口不变。
 *
 * **迁移期说明**：简介区（四形态渲染）、WebView 装配已随阶段 2 接入 Compose；
 * 作者其他作品区与长按弹窗已随阶段 3 声明式化（宿主不再实现 `SearchAdapter.CallBack`）；
 * 顶栏菜单 19 项已随阶段 4 挂到 Screen 的顶栏 actions + 下拉菜单
 * （宿主不再inflate options menu，只保留 `BookInfoActions` 里的动作实现）；
 * 下拉刷新留待阶段 5 收尾；Controller 状态已按最终形态建全。
 */
class BookInfoActivity :
    BaseComposeActivity(),
    GroupSelectDialog.CallBack,
    ChangeBookSourceDialog.CallBack,
    ChangeCoverDialog.CallBack,
    VariableDialog.Callback,
    BookTagSelectDialog.Callback {

    companion object {
        /**
         * 详情页堆叠深度上限：内部跳转（作者其他作品、底部弹窗查看详情）超过该层数时，
         * 淘汰最底层（最旧）实例再入栈，形成滑动窗口，避免深度浏览时任务栈无限增长
         */
        private const val MAX_STACK_DEPTH = 3

        /** 存活实例注册表（弱引用，按创建顺序排列），用于统计当前堆叠深度 */
        private val liveInstances = ArrayList<WeakReference<BookInfoActivity>>()

        private fun register(instance: BookInfoActivity) {
            liveInstances.removeAll { it.get() == null || it.get() === instance }
            liveInstances.add(WeakReference(instance))
        }

        private fun unregister(instance: BookInfoActivity) {
            liveInstances.removeAll { it.get() == null || it.get() === instance }
        }

        /** 当前有效实例（排除已销毁、正在退出、正在重建的），同时顺带清理失效引用 */
        private fun aliveInstances(): List<BookInfoActivity> {
            liveInstances.removeAll { it.get() == null || it.get()!!.isDestroyed }
            return liveInstances.mapNotNull { ref ->
                ref.get()?.takeUnless { it.isFinishing || it.isChangingConfigurations }
            }
        }

        /**
         * 详情页内部跳转到另一本书的详情页。
         * 堆叠深度达到 [MAX_STACK_DEPTH] 时先 finish 最底层（最旧）实例再入栈新实例，
         * 栈内最多保留最近浏览的 [MAX_STACK_DEPTH] 本书。
         */
        fun jumpToBookInfo(context: Context, configIntent: Intent.() -> Unit) {
            val instances = aliveInstances()
            if (instances.size >= MAX_STACK_DEPTH) {
                instances.firstOrNull()?.finish()
            }
            context.startActivity<BookInfoActivity>(configIntent)
        }
    }

    private val viewModel by viewModels<BookInfoViewModel>()

    private val tocActivityResult = registerForActivityResult(TocActivityResult()) {
        it?.let {
            viewModel.getBook(false)?.let { book ->
                lifecycleScope.launch {
                    withContext(IO) {
                        val durChapterIndex = it[0] as Int
                        val durChapterPos = it[1] as Int
                        val durVolumeIndex = it[3] as Int
                        val chapterInVolumeIndex = it[4] as Int
                        book.durChapterIndex = durChapterIndex
                        book.durChapterPos = durChapterPos
                        chapterChanged = it[2] as Boolean
                        book.durVolumeIndex = durVolumeIndex
                        book.chapterInVolumeIndex = chapterInVolumeIndex
                        appDb.bookDao.update(book)
                    }
                    startReadActivity(book)
                }
            }
        } ?: let {
            if (!viewModel.inBookshelf) {
                viewModel.delBook(clearSearchBooks = false) // 进目录会保存book，此时退出目录触发的book删除，保留搜索记录以便再次进入
            }
        }
    }
    private val localBookTreeSelect = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { treeUri ->
            AppConfig.defaultBookTreeUri = treeUri.toString()
        }
    }
    private val readBookResult = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        viewModel.upBook(intent)
        when (it.resultCode) {
            RESULT_OK -> {
                viewModel.inBookshelf = true
                controller.refreshHostFlags()
            }

            RESULT_DELETED -> {
                setResult(RESULT_OK)
                finish()
            }
        }
    }
    private val infoEditResult = registerForActivityResult(
        StartActivityContract(BookInfoEditActivity::class.java),
    ) {
        if (it.resultCode == RESULT_OK) {
            viewModel.upEditBook()
        }
    }
    private val editSourceResult = registerForActivityResult(
        StartActivityContract(BookSourceEditActivity::class.java),
    ) {
        if (it.resultCode == RESULT_CANCELED) {
            return@registerForActivityResult
        }
        book?.let { book ->
            // 书源 URL 可能已变更（含迁移关联书籍），重新从数据库加载书籍以获取最新 origin，
            // 否则用内存缓存的旧 origin 查源会查不到（旧 URL 的源已被删除），导致详情页显示“没有源”
            val freshBook = appDb.bookDao.getBook(book.bookUrl) ?: book
            viewModel.bookSource =
                appDb.bookSourceDao.getBookSource(freshBook.origin)?.also { source ->
                    viewModel.hasCustomBtn = source.customButton
                }
            viewModel.refreshBook(freshBook)
        }
        // 书源换源后 customButton / loginUrl 都可能变，菜单与标签行的可点性都要重算
        controller.refreshHostFlags()
    }
    private var chapterChanged = false

    /** 删除书籍二次确认：旧版是 View `alert { }` + CheckBox + yesButton/noButton，现改声明式。 */
    private var deleteBookConfirm by mutableStateOf<Book?>(null)

    /** 纯确认/提示类弹窗（上传、清缓存、不支持文件）：旧版是 View `alert { }`，现改声明式。 */
    private data class SimpleConfirm(
        val title: String,
        val message: String,
        val confirmText: String,
        val dismissText: String,
        val onConfirm: () -> Unit,
    )

    private var simpleConfirm by mutableStateOf<SimpleConfirm?>(null)

    private val waitDialog by lazy { WaitDialog(this) }
    private val book get() = viewModel.getBook(false)

    private val controller: BookInfoController by lazy {
        BookInfoController(
            viewModel = viewModel,
            actions = actions,
            scope = viewModel.viewModelScope,
        )
    }

    private val actions: BookInfoActions by lazy { buildActions() }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        register(this)
        viewModel.bookData.observe(this) { controller.onBookLoaded(it) }
        viewModel.chapterListData.observe(this) { controller.onChapterListLoaded(it) }
        viewModel.authorOtherWorksData.observe(this) { controller.onAuthorOtherWorksState(it) }
        viewModel.waitDialogData.observe(this) { upWaitDialogStatus(it) }
        viewModel.initData(intent)
    }

    /**
     * 状态栏图标明暗按**顶栏实际底色**判定，不再写死白图标。
     *
     * 顶栏默认带 `statusBarsPadding`，
     * 画的是页面背景槽位 `MaterialTheme.colorScheme.background`（`pageTopBarColors`：顶栏与页面同色），
     * 所以状态栏区域的明暗由该槽位决定——与 `BaseReadBookActivity.upSystemUiVisibility`
     * 里阅读菜单的处理同一口径（那边踩过同型的坑：按主题主色判定，而浅色主题主色近黑，
     * 白顶栏配深色图标，状态栏的时间电量直接看不见）。
     *
     * 原来是写死 `setLightStatusBar(false)`，阶段 1「透明顶栏压在模糊封面上」的遗留；
     * 方向三起重设计把顶栏换回不透明主题底，浅色主题下白图标压浅底直接看不见
     * （2026-10-25 反馈），故改为按槽位亮度算：浅底 → 深图标，深底 → 白图标。
     *
     * 时机必须在 onPostCreate：`BaseComposeActivity.onCreate` 末尾的 `setLegadoContent` →
     * `setupLegadoComposeSystemBar()` 会先按 `ThemeStore.statusBarColor`（对应
     * `topBar` 槽位，未配顶栏色时与 `background` 同色）自动设一次，判定本身是对的；
     * 但随后的 `enableEdgeToEdge()` 还会按**系统**深浅模式再设一次——系统模式与用户
     * 自设的应用主题可以不一致（系统亮 + 应用暗），自动值会被它带偏。放在这里既晚于
     * 它们（覆写赢），又早于首帧绘制。
     *
     * 不能放 onActivityCreated（onCreate 内、setContent 之前）：那时 decor 尚未创建，
     * Samsung Android 15 上 `PhoneWindow.getInsetsController` 对 `mDecor == null` 直接 NPE
     * （`setLegadoContent` 自己的调用之所以没事，是 `fullScreen()` 先建了 decor）。
     *
     * 磨砂 / 沉浸（透明导航栏）下顶栏被压透明，状态栏区域露出的是页面根铺的同一槽位，
     * 亮度判定不受影响；`appColorScheme()` 与 Compose 侧同一份 M3 色板
     * （日夜开关 + 导入主题 + `ThemeStateStore.version` 缓存键）。
     */
    override fun onPostCreate(savedInstanceState: Bundle?) {
        super.onPostCreate(savedInstanceState)
        setLightStatusBar(
            ColorUtils.isColorLight(
                ApplicationThemeManager.appColorScheme().background.toArgb(),
            ),
        )
    }

    override fun observeLiveBus() {
        viewModel.actionLive.observe(this) {
            when (it) {
                "selectBooksDir" -> localBookTreeSelect.launch {
                    title = getString(R.string.select_book_folder)
                }
            }
        }

        observeEvent<Boolean>(EventBus.REFRESH_BOOK_INFO) {
            // 书源js函数触发刷新
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                refreshBook()
            }
        }

        observeEvent<Boolean>(EventBus.REFRESH_BOOK_TOC) {
            // 书源js函数触发刷新
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                refreshToc()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.initData(intent)
    }

    /**
     * 平台操作集合。
     *
     * 与发现页同一模式：Compose 侧只描述「点什么」，开哪个弹窗、跳哪个 Activity 由宿主决定。
     * 19 个菜单项的动作实现也全部落在这里（原 `onCompatOptionsItemSelected` 平移），
     * 阶段 4 已由 Screen 的 [io.legado.app.ui.book.info.compose.BookInfoTopBarActions]
     * 挂到顶栏 actions + 下拉菜单（本文件不再涉及菜单 UI）。
     */
    private fun buildActions() = BookInfoActions(
        onBackClick = { finish() },
        // ── 封面区（阶段 1 接入 UI，动作先就位）──
        onChangeCoverClick = {
            viewModel.getBook()?.let {
                showDialogFragment(
                    ChangeCoverDialog(it.name, it.author),
                )
            }
        },
        onShowCoverPhoto = {
            viewModel.getBook(false)?.let { book ->
                BookCover.getDisplayCover(book)?.let { path ->
                    showDialogFragment(PhotoDialog(path, isBook = true))
                }
            }
        },
        // ── 底部操作栏 ──
        onReadClick = {
            viewModel.getBook()?.let { book ->
                if (book.isWebFile) {
                    showWebFileDownloadAlert {
                        readBook(it)
                    }
                } else {
                    readBook(book)
                }
            }
        },
        onShelfClick = {
            viewModel.getBook()?.let { book ->
                if (viewModel.inBookshelf) {
                    deleteBook()
                } else {
                    if (book.isWebFile) {
                        showWebFileDownloadAlert()
                    } else {
                        viewModel.addToBookshelf(success = {
                            controller.refreshHostFlags()
                        })
                    }
                }
            }
        },
        // ── 信息行 ──
        onAuthorClick = {
            viewModel.getBook(false)?.let { book ->
                SourceCallBack.callBackBtn(
                    this,
                    SourceCallBack.CLICK_AUTHOR,
                    viewModel.bookSource,
                    book,
                    null,
                    result = book.author,
                ) {
                    SearchActivity.start(this, book.author)
                }
            }
        },
        onAuthorLongClick = {
            viewModel.getBook(false)?.let { book ->
                SourceCallBack.callBackBtn(
                    this,
                    SourceCallBack.LONG_CLICK_AUTHOR,
                    viewModel.bookSource,
                    book,
                    null,
                    result = book.author,
                ) {
                    SearchActivity.start(this, book.author)
                }
            }
        },
        onBookNameClick = {
            viewModel.getBook(false)?.let { book ->
                SourceCallBack.callBackBtn(
                    this,
                    SourceCallBack.CLICK_BOOK_NAME,
                    viewModel.bookSource,
                    book,
                    null,
                    result = book.name,
                ) {
                    SearchActivity.start(this, book.name)
                }
            }
        },
        onBookNameLongClick = {
            viewModel.getBook(false)?.let { book ->
                SourceCallBack.callBackBtn(
                    this,
                    SourceCallBack.LONG_CLICK_BOOK_NAME,
                    viewModel.bookSource,
                    book,
                    null,
                    result = book.name,
                ) {
                    SearchActivity.start(this, book.name)
                }
            }
        },
        onOriginClick = {
            viewModel.getBook()?.let { book ->
                if (book.isLocal) return@let
                if (!appDb.bookSourceDao.has(book.origin)) {
                    toastOnUi(R.string.error_no_source)
                    return@let
                }
                editSourceResult.launch {
                    putExtra("sourceUrl", book.origin)
                }
            }
        },
        onChangeSourceClick = {
            viewModel.getBook()?.let { book ->
                showDialogFragment(ChangeBookSourceDialog(book.name, book.author))
            }
        },
        onTocClick = {
            viewModel.getBook()?.let { book ->
                AppLog.putReaderDebug(
                    "[TOC] 点击查看目录: bookUrl=${book.bookUrl}, " +
                        "inBookshelf=${viewModel.inBookshelf}, " +
                        "chapterListData.size=${viewModel.chapterListData.value?.size}",
                )
                if (!viewModel.inBookshelf) {
                    viewModel.saveBook(book) {
                        // 点击目录会保存book
                        viewModel.saveChapterList {
                            openChapterList()
                        }
                    }
                } else {
                    openChapterList()
                }
            }
        },
        onReadRecordClick = { openBookReadRecord() },
        onChangeGroupClick = {
            viewModel.getBook()?.let {
                showDialogFragment(
                    GroupSelectDialog(it.group),
                )
            }
        },
        onSetTagClick = {
            viewModel.getBook()?.let {
                showDialogFragment(
                    BookTagSelectDialog(it.customTag),
                )
            }
        },
        // ── 分类标签行 ──
        onKindClick = { kind ->
            viewModel.getBook()?.let { book ->
                val source = viewModel.bookSource ?: return@let
                SourceCallBack.callBackBtn(
                    this,
                    SourceCallBack.CLICK_BOOK_LABEL,
                    source,
                    book,
                    null,
                    result = kind,
                ) {
                    SearchActivity.start(this, source, kind)
                }
            }
        },
        onKindLongClick = { kind -> onKindLongClickImpl(kind) },
        // ── 下拉刷新 ──
        onRefresh = { refreshBook() },
        // ── 作者其他作品 ──
        onSearchAuthorOtherWorks = { viewModel.searchAuthorOtherWorks() },
        onShowBookInfo = { book ->
            jumpToBookInfo(this) {
                putExtra("name", book.name)
                putExtra("author", book.author)
                putExtra("bookUrl", book.bookUrl)
                putExtra("origin", book.origin)
                putExtra("fromAuthorOtherWorks", true)
            }
        },
        onAddToShelf = { book -> viewModel.addAuthorOtherWorkToBookshelf(book) },
        // ── 顶栏菜单 18 项 ──
        onCustomBtnClick = {
            viewModel.bookSource?.customButton?.let {
                viewModel.getBook()?.let { book ->
                    SourceCallBack.callBackBtn(
                        this,
                        SourceCallBack.CLICK_CUSTOM_BUTTON,
                        viewModel.bookSource,
                        book,
                        null,
                    )
                }
            }
        },
        onEditBookClick = {
            viewModel.getBook()?.let {
                infoEditResult.launch {
                    putExtra("bookUrl", it.bookUrl)
                }
            }
        },
        onShareBookClick = {
            viewModel.getBook()?.let {
                val bookJson = GSON.toJson(it)
                val shareStr = "${it.bookUrl}#$bookJson"
                SourceCallBack.callBackBtn(
                    this,
                    SourceCallBack.CLICK_SHARE_BOOK,
                    viewModel.bookSource,
                    it,
                    null,
                    result = shareStr,
                ) {
                    val intent = Intent(Intent.ACTION_SEND)
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    intent.putExtra(Intent.EXTRA_TEXT, shareStr)
                    intent.type = "text/plain"
                    startActivity(Intent.createChooser(intent, it.name))
                }
            }
        },
        onUploadClick = {
            viewModel.getBook()?.let { book ->
                book.getRemoteUrl()?.let {
                    simpleConfirm = SimpleConfirm(
                        title = getString(R.string.draw),
                        message = getString(R.string.sure_upload),
                        confirmText = getString(R.string.confirm),
                        dismissText = getString(R.string.cancel),
                        onConfirm = { upLoadBook(book) },
                    )
                } ?: upLoadBook(book)
            }
        },
        onRefreshMenuClick = { refreshBook() },
        // 注意：不能写成 `viewModel.bookSource?.let { ... } ?: {}`——buildActions 执行时
        // 书源还没异步加载完，那样会把 onLoginClick 定死成空实现。判空必须留在点击时
        onLoginClick = {
            viewModel.bookSource?.let {
                startActivity<SourceLoginActivity> {
                    putExtra("type", "bookSource")
                    putExtra("key", it.bookSourceUrl)
                    putExtra("bookUrl", book?.bookUrl)
                }
            }
        },
        onTopBookClick = { viewModel.topBook() },
        onSetSourceVariableClick = { setSourceVariable() },
        onSetBookVariableClick = { setBookVariable() },
        onCopyBookUrlClick = {
            viewModel.getBook()?.let {
                SourceCallBack.callBackBtn(
                    this,
                    SourceCallBack.CLICK_COPY_BOOK_URL,
                    viewModel.bookSource,
                    it,
                    null,
                    result = it.bookUrl,
                ) {
                    sendToClip(it.bookUrl)
                }
            }
        },
        onCopyTocUrlClick = {
            viewModel.getBook()?.let {
                SourceCallBack.callBackBtn(
                    this,
                    SourceCallBack.CLICK_COPY_TOC_URL,
                    viewModel.bookSource,
                    it,
                    null,
                    result = it.tocUrl,
                ) {
                    sendToClip(it.tocUrl)
                }
            }
        },
        onCanUpdateToggle = {
            viewModel.getBook()?.let {
                val checked = controller.menuState.canUpdateChecked
                it.canUpdate = !checked
                if (viewModel.inBookshelf) {
                    if (!it.canUpdate) {
                        it.removeType(BookType.updateError)
                        toastOnUi("已禁止更新，书架刷新时将不再检查此书的新章节")
                    }
                    viewModel.saveBook(it)
                }
                controller.refreshMenu()
            }
        },
        onSplitLongChapterToggle = {
            viewModel.getBook()?.let {
                val checked = controller.menuState.splitLongChapterChecked
                controller.onTocLoading(true)
                it.setSplitLongChapter(!checked)
                viewModel.loadBookInfo(it, false)
                controller.refreshMenu()
                if (!checked) longToastOnUi(R.string.need_more_time_load_content)
            }
        },
        // 同上：book 要等 initData 异步回来，判空留到点击时
        onClearCacheClick = {
            viewModel.getBook()?.let { book ->
                simpleConfirm = SimpleConfirm(
                    title = getString(R.string.clear_cache),
                    message = getString(R.string.sure_clear_cache, book.name),
                    confirmText = getString(R.string.yes),
                    dismissText = getString(R.string.no),
                    onConfirm = {
                        SourceCallBack.callBackBtn(
                            this@BookInfoActivity,
                            SourceCallBack.CLICK_CLEAR_CACHE,
                            viewModel.bookSource,
                            book,
                            null,
                        ) {
                            viewModel.clearCache(book)
                        }
                    },
                )
            }
        },
        onLogClick = { showDialogFragment<AppLogDialog>() },
        onDeleteAlertToggle = {
            LocalConfig.bookInfoDeleteAlert = !controller.menuState.deleteAlertChecked
            controller.refreshMenu()
        },
        onShowReadRecordToggle = {
            AppConfig.bookInfoShowReadRecord = !controller.menuState.showReadRecordChecked
            viewModel.getBook()?.let { controller.refreshReadRecord(it) }
            controller.refreshMenu()
        },
        onShowAuthorOtherWorksToggle = {
            AppConfig.bookInfoShowAuthorOtherWorks =
                !controller.menuState.showAuthorOtherWorksChecked
            viewModel.getBook()?.let { controller.refreshAuthorOtherWorksVisibility(it) }
            controller.refreshMenu()
        },
        onShowBookTagToggle = {
            AppConfig.bookInfoShowBookTag = !controller.menuState.showBookTagChecked
            viewModel.getBook()?.let { controller.refreshTag(it) }
            controller.refreshMenu()
        },
        // ── 简介区（阶段 2 接入）──
        onShowPhoto = { url, sourceUrl ->
            showDialogFragment(PhotoDialog(url, sourceUrl))
        },
        onInfoImageClick = { url ->
            viewModel.onButtonClick(this, "info image", url)
        },
        onInfoButtonClick = { name, click ->
            viewModel.onButtonClick(this, "info button $name", click)
        },
        onIntroWebLinkClick = { uri ->
            // useweb 简介内链接（http/https 由 WebView 自载，不回调到这里）：
            // 旧 CustomWebViewClient 的 shouldOverrideUrlLoading 平移
            when (uri.scheme) {
                "legado", "yuedu" -> {
                    startActivity<OnLineImportActivity> {
                        data = uri
                    }
                }

                else -> {
                    // 旧版锚 binding.root；Compose 版改锚 contentView（发现页同一口径）
                    findViewById<View>(android.R.id.content)
                        ?.longSnackbar(R.string.jump_to_another_app, R.string.confirm) {
                            openUrl(uri)
                        }
                }
            }
        },
    )

    /** 长按分类标签：只发 js 回调，不跳转（返回 true 消费长按事件） */
    private fun onKindLongClickImpl(kind: String): Boolean {
        viewModel.getBook()?.let { book ->
            val source = viewModel.bookSource ?: return false
            SourceCallBack.callBackBtn(
                this,
                SourceCallBack.LONG_CLICK_BOOK_LABEL,
                source,
                book,
                null,
                result = kind,
            )
            return true
        }
        return false
    }

    private fun refreshBook() {
        controller.onTocLoading(true)
        viewModel.getBook()?.let {
            viewModel.refreshBook(it)
        }
    }

    private fun refreshToc() {
        controller.onTocLoading(true)
        viewModel.getBook()?.let {
            viewModel.loadChapter(it, true, isFromBookInfo = true)
        }
    }

    private fun upLoadBook(
        book: Book,
        bookWebDav: RemoteBookWebDav? = AppWebDav.defaultBookWebDav,
    ) {
        lifecycleScope.launch {
            waitDialog.setText("上传中.....")
            waitDialog.show()
            try {
                bookWebDav
                    ?.upload(book)
                    ?: throw NoStackTraceException("未配置webDav")
                // 更新书籍最后更新时间,使之比远程书籍的时间新
                book.lastCheckTime = System.currentTimeMillis()
                viewModel.saveBook(book)
            } catch (e: Exception) {
                toastOnUi(e.localizedMessage)
            } finally {
                waitDialog.dismiss()
            }
        }
    }

    private fun openBookReadRecord() {
        viewModel.getBook(false)?.let { book ->
            startActivity<BookReadRecordActivity> {
                putExtra(BookReadRecordActivity.EXTRA_BOOK_NAME, book.name)
                putExtra(BookReadRecordActivity.EXTRA_BOOK_AUTHOR, book.author)
            }
        }
    }

    private fun setSourceVariable() {
        lifecycleScope.launch {
            val source = viewModel.bookSource
            if (source == null) {
                toastOnUi("书源不存在")
                return@launch
            }
            val comment =
                source.getDisplayVariableComment("源变量可在js中通过source.getVariable()获取")
            val variable = withContext(IO) { source.getVariable() }
            showDialogFragment(
                VariableDialog(
                    getString(R.string.set_source_variable),
                    source.getKey(),
                    variable,
                    comment,
                ),
            )
        }
    }

    private fun setBookVariable() {
        lifecycleScope.launch {
            val source = viewModel.bookSource
            if (source == null) {
                toastOnUi("书源不存在")
                return@launch
            }
            val book = viewModel.getBook() ?: return@launch
            val variable = withContext(IO) { book.getCustomVariable() }
            val comment = source.getDisplayVariableComment(
                """书籍变量可在js中通过book.getVariable("custom")获取""",
            )
            showDialogFragment(
                VariableDialog(
                    getString(R.string.set_book_variable),
                    book.bookUrl,
                    variable,
                    comment,
                ),
            )
        }
    }

    override fun setVariable(key: String, variable: String?) {
        when (key) {
            viewModel.bookSource?.getKey() -> viewModel.bookSource?.setVariable(variable)
            viewModel.bookData.value?.bookUrl -> viewModel.bookData.value?.let {
                it.putCustomVariable(variable)
                if (viewModel.inBookshelf) {
                    viewModel.saveBook(it)
                }
            }
        }
    }

    private fun deleteBook() {
        viewModel.getBook()?.let { book ->
            if (LocalConfig.bookInfoDeleteAlert) {
                deleteBookConfirm = book
            } else {
                performDeleteBook(book, LocalConfig.deleteBookOriginal)
            }
        }
    }

    /**
     * 真正执行删除。
     *
     * 本地书才显示「同时删除源文件」勾选框，确认时把勾选结果写回 [LocalConfig]；
     * 云端书沿用已有的 `deleteBookOriginal` 值，与旧版 `yesButton` 的读法一致。
     */
    private fun performDeleteBook(book: Book, deleteFile: Boolean) {
        if (book.isLocal) {
            LocalConfig.deleteBookOriginal = deleteFile
        }
        SourceCallBack.callBackBook(
            SourceCallBack.DEL_BOOK_SHELF,
            viewModel.bookSource,
            book,
        )
        viewModel.delBook(LocalConfig.deleteBookOriginal) {
            setResult(RESULT_OK)
            finish()
        }
    }

    private fun openChapterList() {
        viewModel.getBook()?.let {
            tocActivityResult.launch(it.bookUrl)
        }
    }

    private fun showWebFileDownloadAlert(
        onClick: ((Book) -> Unit)? = null,
    ) {
        val webFiles = viewModel.webFiles
        if (webFiles.isEmpty()) {
            toastOnUi("Unexpected webFileData")
            return
        }
        selector(
            R.string.download_and_import_file,
            webFiles,
        ) { _, webFile, _ ->
            if (webFile.isSupported) {
                /* import */
                viewModel.importOrDownloadWebFile<Book>(webFile) {
                    onClick?.invoke(it)
                }
            } else if (webFile.isSupportDecompress) {
                /* 解压筛选后再选择导入项 */
                viewModel.importOrDownloadWebFile<Uri>(webFile) { uri ->
                    viewModel.getArchiveFilesName(uri) { fileNames ->
                        if (fileNames.size == 1) {
                            viewModel.importArchiveBook(uri, fileNames[0]) {
                                onClick?.invoke(it)
                            }
                        } else {
                            showDecompressFileImportAlert(uri, fileNames, onClick)
                        }
                    }
                }
            } else {
                simpleConfirm = SimpleConfirm(
                    title = getString(R.string.draw),
                    message = getString(R.string.file_not_supported, webFile.name),
                    confirmText = getString(R.string.open_fun),
                    dismissText = getString(R.string.no),
                    onConfirm = {
                        /* download only */
                        viewModel.importOrDownloadWebFile<Uri>(webFile) {
                            openFileUri(it, "*/*")
                        }
                    },
                )
            }
        }
    }

    private fun showDecompressFileImportAlert(
        archiveFileUri: Uri,
        fileNames: List<String>,
        success: ((Book) -> Unit)? = null,
    ) {
        if (fileNames.isEmpty()) {
            toastOnUi(R.string.unsupport_archivefile_entry)
            return
        }
        selector(
            R.string.import_select_book,
            fileNames,
        ) { _, name, _ ->
            viewModel.importArchiveBook(archiveFileUri, name) {
                success?.invoke(it)
            }
        }
    }

    private fun readBook(book: Book) {
        if (!viewModel.inBookshelf) {
            book.addType(BookType.notShelf)
            viewModel.saveBook(book) {
                viewModel.saveChapterList {
                    startReadActivity(book)
                }
            }
        } else {
            viewModel.saveBook(book) {
                startReadActivity(book)
            }
        }
    }

    private fun startReadActivity(book: Book) {
        when {
            book.isAudio -> readBookResult.launch(
                Intent(this, AudioPlayActivity::class.java)
                    .putExtra("bookUrl", book.bookUrl)
                    .putExtra("inBookshelf", viewModel.inBookshelf),
            )

            book.isVideo -> readBookResult.launch(
                Intent(this, VideoPlayerActivity::class.java)
                    .putExtra("bookUrl", book.bookUrl)
                    .putExtra("inBookshelf", viewModel.inBookshelf),
            )

            else -> readBookResult.launch(
                Intent(
                    this,
                    if (!book.isLocal && book.isImage && AppConfig.showMangaUi) {
                        ReadMangaActivity::class.java
                    } else {
                        ReadBookActivity::class.java
                    },
                )
                    .putExtra("bookUrl", book.bookUrl)
                    .putExtra("inBookshelf", viewModel.inBookshelf)
                    .putExtra("chapterChanged", chapterChanged),
            )
        }
    }

    private fun upWaitDialogStatus(isShow: Boolean) {
        val showText = "Loading....."
        if (isShow) {
            waitDialog.run {
                setText(showText)
                show()
            }
        } else {
            waitDialog.dismiss()
        }
    }

    // ── 共享弹窗回调（宿主实现，弹窗本体 Compose / View 均可）──

    override val oldBook: Book?
        get() = viewModel.bookData.value

    override fun changeTo(source: BookSource, book: Book, toc: List<BookChapter>) {
        viewModel.changeTo(source, book, toc)
    }

    override fun coverChangeTo(coverUrl: String) {
        viewModel.bookData.value?.let { book ->
            book.customCoverUrl = coverUrl
            // 同一个 Book 实例改字段不触发 Compose 重组，递增 coverEpoch 让封面子树重建
            // （Screen 侧 key(coverEpoch) 包住 AppBookCover，对应旧版 showCover(book) 重载）
            controller.refreshCover()
            if (viewModel.inBookshelf) {
                viewModel.saveBook(book)
            }
        }
    }

    override fun upGroup(requestCode: Int, groupId: Long) {
        viewModel.getBook()?.let { book ->
            book.group = groupId
            controller.refreshGroupName(book)
            if (viewModel.inBookshelf) {
                // 改分组会同时改变原分组与新分组的标签命中数量，写库完成后必须刷新书架标签栏
                viewModel.saveBook(book) {
                    postEvent(EventBus.BOOKSHELF_REFRESH, "")
                }
            } else if (groupId > 0) {
                viewModel.addToBookshelf({
                    controller.refreshHostFlags()
                    postEvent(EventBus.BOOKSHELF_REFRESH, "")
                }, groupId)
            }
        }
    }

    override fun setTags(tags: List<String>) {
        viewModel.getBook()?.let { book ->
            book.customTag = BookTagHelper.join(tags)
            controller.refreshTag(book)
            if (viewModel.inBookshelf) {
                // 新增标签同步注册进所属分组的标签配置，与管理标签"添加标签"行为一致
                viewModel.registerBookTags(book, tags)
                // 刷新事件必须在写库完成后发出，否则书架可能读到旧的 customTag
                viewModel.saveBook(book) {
                    postEvent(EventBus.BOOKSHELF_REFRESH, "")
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        unregister(this)
        controller.clear()
    }

    @Composable
    override fun ComposeContent() {
        BookInfoScreen(controller = controller, actions = actions)
        val confirm = simpleConfirm
        if (confirm != null) {
            AlertDialog(
                onDismissRequest = { simpleConfirm = null },
                title = { Text(text = confirm.title) },
                text = { Text(text = confirm.message) },
                confirmButton = {
                    TextButton(onClick = {
                        simpleConfirm = null
                        confirm.onConfirm()
                    }) {
                        Text(text = confirm.confirmText)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { simpleConfirm = null }) {
                        Text(text = confirm.dismissText)
                    }
                },
            )
        }
        val bookToDelete = deleteBookConfirm
        if (bookToDelete != null) {
            var deleteFile by remember { mutableStateOf(LocalConfig.deleteBookOriginal) }
            AlertDialog(
                onDismissRequest = { deleteBookConfirm = null },
                title = {
                    Text(text = stringResource(R.string.draw), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
                },
                text = {
                    Column {
                        Text(
                            text = stringResource(R.string.sure_del),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontFamily = LocalAppFonts.current.body,
                            ),
                        )
                        if (bookToDelete.isLocal) {
                            Spacer(modifier = Modifier.height(AppSpacing.md))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = deleteFile, onCheckedChange = { deleteFile = it })
                                Spacer(modifier = Modifier.width(AppSpacing.sm))
                                Text(
                                    text = stringResource(R.string.delete_book_file),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontFamily = LocalAppFonts.current.body,
                                    ),
                                )
                            }
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { deleteBookConfirm = null }) {
                        Text(text = stringResource(R.string.no))
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            deleteBookConfirm = null
                            performDeleteBook(bookToDelete, deleteFile)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                    ) {
                        Text(text = stringResource(R.string.yes))
                    }
                },
            )
        }
    }
}
