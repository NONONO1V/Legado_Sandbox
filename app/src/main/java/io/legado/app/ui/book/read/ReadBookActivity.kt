package io.legado.app.ui.book.read

import android.annotation.SuppressLint
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.database.ContentObserver
import android.net.Uri
import android.provider.Settings
import android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import androidx.activity.addCallback
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.appcompat.widget.PopupMenu
import androidx.core.view.get
import androidx.lifecycle.lifecycleScope
import com.jaredrummler.android.colorpicker.ColorPickerDialogListener
import io.legado.app.BuildConfig
import io.legado.app.R
import io.legado.app.constant.AppConst
import io.legado.app.constant.AppLog
import io.legado.app.constant.BookType
import io.legado.app.constant.EventBus
import io.legado.app.constant.PreferKey
import io.legado.app.constant.Status
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.BookProgress
import io.legado.app.data.entities.BookSource
import io.legado.app.exception.NoStackTraceException
import io.legado.app.help.AppWebDav
import io.legado.app.help.IntentData
import io.legado.app.help.TTS
import io.legado.app.help.book.BookHelp
import io.legado.app.help.book.isAudio
import io.legado.app.help.book.isEpub
import io.legado.app.help.book.isLocal
import io.legado.app.help.book.isLocalTxt
import io.legado.app.help.book.isMobi
import io.legado.app.help.book.removeType
import io.legado.app.help.book.simulatedTotalChapterNum
import io.legado.app.help.book.update
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.help.config.ReadTipConfig
import io.legado.app.help.config.ShareNoteTemplateManager
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.help.source.getSourceType
import io.legado.app.ui.book.read.menu.ReadMenuEvent
import io.legado.app.ui.book.read.menu.ReadMenuRoute
import io.legado.app.help.storage.Backup
import io.legado.app.lib.dialogs.SelectItem
import io.legado.app.lib.theme.accentColor
import io.legado.app.lib.theme.backgroundColor
import io.legado.app.model.ReadAloud
import io.legado.app.model.ReadBook
import io.legado.app.model.ReadSessionRecorder
import io.legado.app.model.analyzeRule.AnalyzeRule
import io.legado.app.model.analyzeRule.AnalyzeRule.Companion.setChapter
import io.legado.app.model.analyzeRule.AnalyzeRule.Companion.setCoroutineContext
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject
import io.legado.app.model.jsSource.JsSourceEngine
import io.legado.app.model.localBook.EpubFile
import io.legado.app.model.localBook.MobiFile
import io.legado.app.receiver.NetworkChangedListener
import io.legado.app.receiver.TimeBatteryReceiver
import io.legado.app.service.BaseReadAloudService
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.ui.book.bookmark.BookmarkDialog
import io.legado.app.ui.book.changesource.ChangeBookSourceDialog
import io.legado.app.ui.book.changesource.ChangeChapterSourceDialog
import io.legado.app.ui.book.info.BookInfoActivity
import io.legado.app.ui.book.read.config.AutoReadDialog
import io.legado.app.ui.book.read.config.BgTextConfigDialog.Companion.BG_COLOR
import io.legado.app.ui.book.read.config.BgTextConfigDialog.Companion.TEXT_ACCENT_COLOR
import io.legado.app.ui.book.read.config.BgTextConfigDialog.Companion.TEXT_COLOR
import io.legado.app.ui.book.read.config.BgTextConfigDialog.Companion.UNDERLINE_COLOR
import io.legado.app.ui.book.read.config.highlight.HighlightRuleConfigDialog
import io.legado.app.ui.book.read.config.MoreConfigDialog
import io.legado.app.ui.book.read.config.ReadAloudActivity
import io.legado.app.ui.book.read.config.ReadAloudConfigDialog
import io.legado.app.ui.book.read.config.ReadStyleDialog
import io.legado.app.ui.book.read.config.ScriptTtsEngineDialog
import io.legado.app.ui.book.read.config.TipConfigDialog
import io.legado.app.ui.book.read.config.TipConfigDialog.Companion.TIP_COLOR
import io.legado.app.ui.book.read.config.TipConfigDialog.Companion.TIP_DIVIDER_COLOR
import io.legado.app.ui.book.read.controller.ReadViewChange
import io.legado.app.ui.book.read.controller.ReadViewController
import io.legado.app.ui.book.read.page.ContentTextView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.viewinterop.AndroidView
import io.legado.app.ui.book.read.page.ReadView
import io.legado.app.ui.book.read.dialog.ReadBookDialogHost
import io.legado.app.ui.book.read.dialog.ReadBookDialogState
import io.legado.app.ui.book.read.readaloud.READ_ALOUD_SPEED_MAX
import io.legado.app.ui.book.read.readaloud.ReadAloudPanelAction
import io.legado.app.ui.book.read.readaloud.ReadAloudPanelController
import io.legado.app.ui.book.read.readaloud.ReadAloudPanelRoute
import io.legado.app.ui.book.read.page.delegate.ScrollPageDelegate
import io.legado.app.ui.book.read.page.entities.PageDirection
import io.legado.app.ui.book.read.page.entities.TextPage
import io.legado.app.ui.book.read.page.provider.LayoutProgressListener
import io.legado.app.ui.book.searchContent.SearchContentActivity
import io.legado.app.ui.book.searchContent.SearchResult
import io.legado.app.model.SourceCallBack
import io.legado.app.ui.book.source.edit.BookSourceEditActivity
import io.legado.app.ui.book.toc.TocActivityResult
import io.legado.app.ui.book.toc.rule.TxtTocRuleDialog
import io.legado.app.ui.browser.WebViewActivity
import io.legado.app.ui.dict.DictDialog
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.login.SourceLoginActivity
import io.legado.app.ui.replace.ReplaceRuleActivity
import io.legado.app.ui.replace.edit.ReplaceEditActivity
import io.legado.app.ui.widget.PopupAction
import io.legado.app.ui.widget.dialog.PhotoDialog
import io.legado.app.utils.ACache
import io.legado.app.utils.Debounce
import io.legado.app.utils.LogUtils
import io.legado.app.utils.NetworkUtils
import io.legado.app.utils.StartActivityContract
import io.legado.app.utils.argbHexString
import io.legado.app.utils.buildMainHandler
import io.legado.app.utils.dismissDialogFragment
import io.legado.app.utils.fullScreen
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.getPrefString
import io.legado.app.utils.invisible
import io.legado.app.utils.isAbsUrl
import io.legado.app.utils.isTrue
import io.legado.app.utils.launch
import io.legado.app.utils.navigationBarGravity
import io.legado.app.utils.observeEvent
import io.legado.app.utils.openFileUri
import io.legado.app.utils.openUrl
import io.legado.app.utils.sendToClip
import io.legado.app.utils.observeEventSticky
import io.legado.app.utils.postEvent
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.showHelp
import io.legado.app.utils.startActivity
import io.legado.app.utils.startActivityForBook
import io.legado.app.utils.sysBattery
import io.legado.app.utils.sysScreenOffTime
import io.legado.app.utils.throttle
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.visible
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Dispatchers.Main
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import com.script.rhino.runScriptWithContext
import io.legado.app.model.analyzeRule.AnalyzeUrl.Companion.paramPattern
import io.legado.app.ui.login.SourceLoginJsExtensions
import java.text.DateFormat
import java.text.DecimalFormat
import java.util.Date
import kotlin.coroutines.CoroutineContext

/**
 * 阅读界面
 */
class ReadBookActivity :
    BaseReadBookActivity(),
    View.OnTouchListener,
    ReadView.CallBack,
    ContentTextView.SelectionHost,
    PopupMenu.OnMenuItemClickListener,
    SearchMenu.CallBack,
    ScriptTtsEngineDialog.CallBack,
    ChangeBookSourceDialog.CallBack,
    ChangeChapterSourceDialog.CallBack,
    ReadBook.CallBack,
    AutoReadDialog.CallBack,
    TxtTocRuleDialog.CallBack,
    ColorPickerDialogListener,
    LayoutProgressListener {

    private val tocActivity =
        registerForActivityResult(TocActivityResult()) {
            it?.let {
                viewModel.openChapter(it[0] as Int, it[1] as Int)
            }
        }
    private val sourceEditActivity =
        registerForActivityResult(StartActivityContract(BookSourceEditActivity::class.java)) {
            if (it.resultCode == RESULT_OK) {
                viewModel.upBookSource {
                    upMenuView()
                }
            }
        }
    private val replaceActivity =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (it.resultCode == RESULT_OK) {
                viewModel.replaceRuleChanged()
            }
        }
    private val searchContentActivity =
        registerForActivityResult(StartActivityContract(SearchContentActivity::class.java)) {
            val data = it.data ?: return@registerForActivityResult
            val key = data.getLongExtra("key", System.currentTimeMillis())
            val index = data.getIntExtra("index", 0)
            val searchResult = IntentData.get<SearchResult>("searchResult$key")
            val searchResultList = IntentData.get<List<SearchResult>>("searchResultList$key")
            if (searchResult != null && searchResultList != null) {
                viewModel.searchContentQuery = searchResult.query
                searchMenu.upSearchResultList(searchResultList)
                isShowingSearchResult = true
                viewModel.searchResultIndex = index
                searchMenu.updateSearchResultIndex(index)
                searchMenu.selectedSearchResult?.let { currentResult ->
                    ReadBook.saveCurrentBookProgress() // 退出全文搜索恢复此时进度
                    skipToSearch(currentResult)
                    showActionMenu()
                }
            }
        }
    private val bookInfoActivity =
        registerForActivityResult(StartActivityContract(BookInfoActivity::class.java)) {
            if (it.resultCode == RESULT_OK) {
                setResult(RESULT_DELETED)
                super.finish()
            } else {
                ReadBook.loadOrUpContent()
            }
        }
    private val selectImageDir = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            ACache.get().put(AppConst.imagePathKey, uri.toString())
            viewModel.saveImage(it.value, uri)
        }
    }
    private var backupJob: Job? = null
    private var tts: TTS? = null
    private var shareNotePreviewOverlay: ShareNotePreviewOverlay? = null

    /**
     * 文本操作菜单的显示状态。原`TextActionMenu` 是命令式句柄（`show()` / `dismiss()`
     * 主动调），迁Compose 后改为「宿主持有 state，弹层按state 决定是否出现」
     * （ADR-0006 §3.3：Compose 侧没有等价的命令式刷新）。
     *
     * 为 null 表示不显示。字段装的是**全部定位所需的锚点**，
     * 与原 `show()` 的 7 个入参同义，只是从「传参」变成「存状态」。
     */
    private var textActionMenuState by mutableStateOf<TextActionMenuState?>(null)

    /** 菜单项列表，与 [textActionMenuState] 配套；配置变更时整体替换。 */
    private var textActionItems by mutableStateOf<List<TextActionItem>>(emptyList())

    /** 展开态。折叠态下展示前 N 项，其余归「更多」。 */
    private var textActionExpanded by mutableStateOf(false)

    /** 主菜单展示条数，来自 `TextMenuConfig.getTextMenuVisibleCount`。 */
    private var textActionVisibleCount by mutableStateOf(7)

    private val popupAction: PopupAction by lazy {
        PopupAction(this)
    }
    override val isInitFinish: Boolean get() = viewModel.isInitFinish
    private val isAutoPage get() = readView.isAutoPage
    override var isShowingSearchResult = false
    override var isSelectingSearchResult = false
        set(value) {
            field = value && isShowingSearchResult
        }

    // 两个选择手柄所在行的顶部，用于把放大镜对准手柄所指的文字
    private var cursorLeftLineTop = 0f
    private var cursorRightLineTop = 0f
    private val timeBatteryReceiver = TimeBatteryReceiver()
    private var screenTimeOut: Long = 0
    private var loadStates: Boolean = false
    private val nextPageDebounce by lazy { Debounce { keyPage(PageDirection.NEXT) } }
    private val prevPageDebounce by lazy { Debounce { keyPage(PageDirection.PREV) } }
    private var bookChanged = false
    private var pageChanged = false
    private val handler by lazy { buildMainHandler() }
    private val screenOffRunnable by lazy { Runnable { keepScreenOn(false) } }
    private val executor = ReadBook.executor
    private val upSeekBarThrottle = throttle(200) {
        runOnUiThread {
            upSeekBarProgress()
            readMenuViewModel.syncSeekBar()
        }
    }

    // 恢复跳转前进度对话框的交互结果
    private var confirmRestoreProcess: Boolean? = null
    private val networkChangedListener by lazy {
        NetworkChangedListener(this)
    }
    private var justInitData: Boolean = false

    /**
     * 阅读页弹层状态。原先是9 处 `alert{}` / `selector{}` 命令式弹窗，2026-10-19 起收进 Compose。
     *
     * 业务逻辑（协程、数据库、跳转）仍留在本Activity 的方法里，这里只放状态与回调，
     * 由 [ReadBookDialogHost] 渲染。`syncDialog: AlertDialog?` 已随之删除——
     * 「关掉弹窗」现在是 `readBookDialog = null` 一次状态写入，不需要持有对话框实例。
     */
    private var readBookDialog by mutableStateOf<ReadBookDialogState?>(null)

    /**
     * 朗读面板是否展开。与 [readBookDialog] 分开持有是刻意的：
     *
     * 1. `readBookDialog` 是**单槽**——放进去的是一份快照，而朗读面板要跟着
     *    `ALOUD_STATE` / `READ_ALOUD_DS` 实时变（播放图标、定时剩余），快照会僵在打开那一刻；
     * 2. 面板随时可能被确认类弹窗撞上（例如跳章确认），共用一个槽会互相顶掉；
     * 3. 面板的「停/关」语义是 `bottomDialog` 的加减，与弹窗状态无关。
     *
     * 面板状态本身在 [readAloudPanelController]，这里只管开与关。
     */
    private var readAloudPanelVisible by mutableStateOf(false)
    private val readAloudPanelController by lazy { ReadAloudPanelController(this) }
    private var needSyncReadAloudOnResume: Boolean = false
    private var readAloudBackPressedOnce: Boolean = false // 朗读返回键计数
    private var autoShelfAccumMs = 0L
    private var autoShelfLastResume = 0L
    private var autoShelfJob: Job? = null

    /**
     * 阅读配置变更编排层。在 [onActivityCreated] 创建、[onDestroy] 置空。
     *
     * 取代原先散在 `observeLiveBus` 里的 13 分支 `when`：那 13 个分支里
     * 10 个是纯「变更 → 引擎调用」映射（放Activity 里只是无意义转发），
     * 另 3 个（0/5/13）需要外壳能力，已收敛为 [ReadViewController.Host] 三个方法。
     */
    private var readViewController: ReadViewController? = null

    /**
     * [ReadViewController.Host] 的本Activity 实现：只提供「只有外壳能做」的三件事。
     *
     * 做成独立类而非匿名对象，是为了不把三段实现塞进 Activity 的方法体里
     * 让 [onActivityCreated] 更好读；也便于将来 Compose 化时换实现。
     */
    private inner class ReadViewHost : ReadViewController.Host {

        override fun upSystemUiVisibility() {
            this@ReadBookActivity.upSystemUiVisibility()
        }

        override fun isInitFinish(): Boolean = this@ReadBookActivity.isInitFinish

        override fun runOnMain(block: () -> Unit) {
            lifecycleScope.launch { block() }
        }
    }

    /**
     * 页面外壳进组合，内容仍是那棵长命 View 树（见 `BaseReadBookActivity.initContentView`）。
     *
     * 根 composition 不画背景（`renderPageBackground = false`），可见底全部由 `ReadView` 自绘。
     * 用 `factory = { root }` 而不是每次重建：阅读引擎、选区手柄与两个面板都持有实例状态。
     */
    @Composable
    override fun ComposeContent() {
        AndroidView(
            factory = { root },
            modifier = Modifier.fillMaxSize(),
        )
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onActivityCreated(savedInstanceState: Bundle?) {
        super.onActivityCreated(savedInstanceState)
        // 阅读菜单：状态在 ReadMenuViewModel，UI 是 Compose，宿主只在事件里做「开界面/弹窗/改亮度」
        readMenu.setContent {
            ReadMenuRoute(readMenuViewModel, ::handleReadMenuEvent)
            // 弹层宿主。与 ReadMenuRoute 共用同一个 ComposeView——Dialog 是独立窗口，
            // 菜单收起（readMenu GONE）不影响弹层显示，两者互不遮挡。
            ReadBookDialogHost(
                state = readBookDialog,
                onDismiss = { readBookDialog = null },
            )
            // 朗读面板：同一个 ComposeView 里的第三个窗口（Dialog 独立窗口，与菜单 GONE 无关）。
            // 关闭时整棵子树退出组合——底部面板的收起动画在回调 onDismissRequest 之前已经播完。
            if (readAloudPanelVisible) {
                ReadAloudPanelRoute(
                    state = readAloudPanelController.state,
                    onAction = ::handleReadAloudPanelAction,
                    onDismissRequest = ::closeReadAloudPanel,
                )
            }
        }
        if (readMenuViewModel.state.value.visible) {
            readMenu.visible()
        }
        // 文本选择菜单用**独立** ComposeView，不能挂 readMenu：
        // readMenu 在布局里是 android:visibility="gone"，只在阅读菜单打开时才 visible()。
        // Compose 的 Popup 依赖宿主 ComposeView 的 composition，宿主 GONE 时不会重组，
        // 于是 state 写完但菜单永远不出现——这是把 Commission 挂错宿主导致的，
        // 不是 Popup 本身有问题。（Dialog 是独立窗口，所以 ReadBookDialogHost 挂 readMenu 没事。）
        root.addView(
            ComposeView(this).apply {
                // 零尺寸即可：内容全是 Popup，本视图自身不显示任何东西，
                // 只作为 Composition 宿主存在。不能 GONE——GONE 会停掉重组。
                layoutParams = FrameLayout.LayoutParams(0, 0)
                setViewCompositionStrategy(
                    ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed,
                )
                // 主题由 TextActionMenuRoute 自己套，这里不重复包 LegadoTheme
                setContent {
                    TextActionMenuRoute(
                        context = this@ReadBookActivity,
                        state = textActionMenuState,
                        items = textActionItems,
                        visibleCount = textActionVisibleCount,
                        expanded = textActionExpanded,
                        selectedText = selectedText,
                        onExpandedChange = { textActionExpanded = it },
                        onHostItemClick = { onMenuItemSelected(it.id) },
                        onItemHandled = ::onMenuActionFinally,
                    )
                }
            },
        )
        cursorLeft.setColorFilter(accentColor)
        cursorRight.setColorFilter(accentColor)
        cursorLeft.setOnTouchListener(this)
        cursorRight.setOnTouchListener(this)
        // 选区放大镜由浮层自绘，接上阅读视图（浮层在手柄之上，布局里位于手柄后面）
        selectionMagnifier.readView = readView
        readView.magnifierOverlay = selectionMagnifier
        // 宿主回调显式注入。构造期（setContentView 时）ReadView 已跑过一轮回调，那次注定落在 null 上。
        //
        // 行序是硬约束，不要调整：attachCallBack 内刻意没有补调 screenOffTimerStart —— 它全是
        // handler.post 异步体，而下一行的 upScreenTimeOut() 会在同一个主线程消息内先把
        // screenTimeOut 赋好值，两次 post 读到的是同一个值，补调只是纯粹多 post 一次。
        // 若在这两行之间插入其他 init 调用、或把 upScreenTimeOut() 挪走，
        // 息屏倒计时会静默失效（症状：静置不熄屏），务必先确认语义。
        readView.attachCallBack(this)
        window.setBackgroundDrawable(null)
        upScreenTimeOut()
        ReadBook.register(this)
        // 外壳交互能力（选择手柄、图片点击、搜索结果状态）注入，onDestroy 时对称摘除。
        //
        // 位置在 upScreenTimeOut() 之后是刻意的：上面那段注释已把 attachCallBack 与
        // upScreenTimeOut() 之间划为不可插入区（息屏倒计时的行序硬约束），
        // 所以外壳注入排在这两行之后，不挤占它们之间的窗口。
        readView.attachSelectionHost(this)
        // 配置变更编排层：与 attachCallBack 同一区段构造，A 已就绪故可安全持有 readView
        readViewController = ReadViewController(readView, ReadViewHost())
        onBackPressedDispatcher.addCallback(this) {
            if (webSearchPanel.isShown) {
                if (webSearchPanel.canGoBack()) {
                    webSearchPanel.goBack()
                } else {
                    webSearchPanel.close()
                }
                return@addCallback
            }
            if (isShowingSearchResult) {
                exitSearchMenu()
                restoreLastBookProcess()
                return@addCallback
            }
            if (ReadBook.lastBookProgress != null && confirmRestoreProcess != false) {
                restoreLastBookProcess()
                return@addCallback
            }
            if (isAutoPage) {
                autoPageStop()
                return@addCallback
            }
            // 朗读返回键处理：未启用朗读悬窗时，第一次暂停并提示，第二次停止并退出
            if (BaseReadAloudService.isRun && !AppConfig.readAloudFloatingUi) {
                if (!readAloudBackPressedOnce) {
                    readAloudBackPressedOnce = true
                    toastOnUi(R.string.read_aloud_pause)
                    ReadAloud.pause(this@ReadBookActivity)
                } else {
                    readAloudBackPressedOnce = false
                    ReadAloud.stop(this@ReadBookActivity)
                    finish()
                }
                return@addCallback
            }
            if (getPrefBoolean("disableReturnKey") && !menuLayoutIsVisible) {
                return@addCallback
            }
            finish()
        }
    }

    override fun onPostCreate(savedInstanceState: Bundle?) {
        super.onPostCreate(savedInstanceState)
        viewModel.initReadBookConfig(intent)
        // 使用 handler.post 替代 IdleHandler 以确保在所有设备上可靠触发
        // 部分华为/荣耀 Android 10 设备上 Looper.IdleHandler 可能永不触发
        handler.post {
            viewModel.initData(intent)
        }
        justInitData = true
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        viewModel.initData(intent)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        upSystemUiVisibility()
        if (hasFocus) {
            readMenuViewModel.syncBrightness()
            readView.upStatusBar()
            readMenuViewModel.syncBrightness()
        } else if (!menuLayoutIsVisible) {
            ReadBook.cancelPreDownloadTask()
        }
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean) {
        super.onMultiWindowModeChanged(isInMultiWindowMode)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            // 上游在此先调 `BaseActivity.setupSystemBar()`：那套链在 Compose 基类里不存在，
            // 而阅读页的三种情况（沉浸、菜单显示、弹层）全由 `syncMultiWindowSystemBars`
            // 里的 `upSystemUiVisibility` / `readView.upStatusBar` 自己判，无需再补一次状态栏配色
            syncMultiWindowSystemBars(isInMultiWindowMode)
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    override fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean, newConfig: Configuration) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig)
        syncMultiWindowSystemBars(isInMultiWindowMode)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        upSystemUiVisibility()
        readView.upStatusBar()
        readView.upStatusBar()
        postUpStatusBar()
        // 横竖屏切换时提前清除缓存的预加载章节，防止后续章节切换使用旧容器尺寸的排版数据
        // ReadView.onSizeChanged 也会触发相同逻辑，此处作为兜底保障时序更早执行
        ReadBook.prevTextChapter = null
        ReadBook.nextTextChapter = null
    }

    private fun syncMultiWindowSystemBars(isInMultiWindowMode: Boolean) {
        // 上游用 `BaseActivity.fullScreen` 构造参数做前置判断：那是"整页全屏型 Activity"的标志位。
        // Compose 基类没有这个字段，而阅读页本身就是全屏页，退出小窗即恒需重建沉浸标志
        if (!isInMultiWindowMode) {
            fullScreen()
        }
        upSystemUiVisibility(isInMultiWindowMode, !menuLayoutIsVisible, bottomDialog > 0)
        upNavigationBarColor()
        readView.upStatusBar(isInMultiWindowMode)
        postUpStatusBar()
    }

    private fun postUpStatusBar() {
        // 厂商小窗展开动画结束前 WindowInsets 可能仍停留在小窗尺寸，下一帧再同步一次
        readView.post {
            if (!isFinishing && !isDestroyed) {
                readView.upStatusBar()
            }
        }
    }

    override fun onTopResumedActivityChanged(isTopResumedActivity: Boolean) {
        if (!isTopResumedActivity) {
            ReadBook.cancelPreDownloadTask()
        }
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    override fun onResume() {
        super.onResume()
        if (isCurrentBookReadAloudBook() && (BaseReadAloudService.isPlay() || needSyncReadAloudOnResume)) {
            syncReadAloudProgress(allowChapterMismatch = true)
            needSyncReadAloudOnResume = false
        }
        refreshReadAloudMiniBar()
        if (!BaseReadAloudService.isPlay()) {
            ReadBook.markReadStart()
        }
        if (bookChanged) {
            bookChanged = false
            autoShelfAccumMs = 0
            autoShelfLastResume = 0
            ReadBook.callBack = this
            viewModel.initData(intent)
            justInitData = true
        } else {
            // web端阅读时，app处于阅读界面，本地记录会覆盖web保存的进度，在此处恢复
            ReadBook.webBookProgress?.let {
                ReadBook.setProgress(it)
                ReadBook.webBookProgress = null
            }
            // 从其他界面（如设置）切换主题后回到阅读页，Activity 未重建但主题已变，
            // 需要清除旧排版使高亮规则按新主题重新匹配。
            if (ReadBook.clearTextChapterIfThemeChanged()) {
                ReadBook.loadOrUpContent()
            }
        }
        upSystemUiVisibility()
        readView.upStatusBar()
        registerReceiver(timeBatteryReceiver, timeBatteryReceiver.filter)
        readView.upTime()
        // 粘性广播经 LiveEventBus 传递初始电量在部分机型上不可靠，直接查一次系统电量，
        // 保证进入/回到阅读界面时页眉页脚立刻显示真实电量而不是默认值
        readView.upBattery(sysBattery)
        screenOffTimerStart()
        // 网络监听，当从无网切换到网络环境时同步进度（注意注册的同时就会收到监听，因此界面激活时无需重复执行同步操作）
        networkChangedListener.register()
        networkChangedListener.onNetworkChanged = {
            // 当网络是可用状态且无需初始化时同步进度（初始化中已有同步进度逻辑）
            if (AppConfig.syncBookProgressPlus && NetworkUtils.isAvailable() && !justInitData && ReadBook.inBookshelf) {
                ReadBook.syncProgress({ progress -> sureNewProgress(progress) })
            }
        }
        startAutoShelfTimer()
    }

    override fun onPause() {
        super.onPause()
        autoPageStop()
        backupJob?.cancel()
        needSyncReadAloudOnResume = BaseReadAloudService.isPlay() && isCurrentBookReadAloudBook()
        if (!BaseReadAloudService.isPlay()) {
            ReadBook.flushReadTime()
        }
        ReadBook.saveRead()
        ReadBook.cancelPreDownloadTask()
        unregisterReceiver(timeBatteryReceiver)
        upSystemUiVisibility()
        if (!BuildConfig.DEBUG && ReadBook.inBookshelf) {
            if (AppConfig.syncBookProgressPlus) {
                ReadBook.syncProgress()
            } else {
                ReadBook.uploadProgress()
            }
        }
        if (!BuildConfig.DEBUG) {
            Backup.autoBack(this)
        }
        justInitData = false
        networkChangedListener.unRegister()
        stopAutoShelfTimer()
    }

    /**
     * 启动“阅读时长达到设定值后自动加入书架”计时
     */
    private fun startAutoShelfTimer() {
        stopAutoShelfTimer()
        if (!AppConfig.autoAddShelfEnabled) return
        autoShelfLastResume = SystemClock.elapsedRealtime()
        autoShelfJob = lifecycleScope.launch {
            while (isActive) {
                delay(1000)
                checkAutoShelf()
            }
        }
    }

    private fun stopAutoShelfTimer(accumulate: Boolean = true) {
        autoShelfJob?.cancel()
        autoShelfJob = null
        if (accumulate && autoShelfLastResume > 0) {
            autoShelfAccumMs += SystemClock.elapsedRealtime() - autoShelfLastResume
            autoShelfLastResume = 0
        }
    }

    private fun checkAutoShelf() {
        val book = ReadBook.book ?: return
        if (ReadBook.inBookshelf || book.isLocal) {
            stopAutoShelfTimer(accumulate = false)
            return
        }
        val targetMs = AppConfig.autoAddShelfMinMinutes * 60000L
        val elapsed = autoShelfAccumMs + (SystemClock.elapsedRealtime() - autoShelfLastResume)
        if (elapsed >= targetMs) {
            autoAddToShelf(book)
        }
    }

    private fun autoAddToShelf(book: Book) {
        book.removeType(BookType.notShelf)
        book.save()
        SourceCallBack.callBackBook(SourceCallBack.ADD_BOOK_SHELF, ReadBook.bookSource, book)
        ReadBook.inBookshelf = true
        setResult(RESULT_OK)
        stopAutoShelfTimer(accumulate = false)
        toastOnUi(R.string.auto_add_shelf_toast)
    }

    private fun syncReadAloudProgress(allowChapterMismatch: Boolean = false) {
        if (!isCurrentBookReadAloudBook()) return
        val ttsChapterIndex = BaseReadAloudService.lastTtsChapterIndex
        val ttsProgress = BaseReadAloudService.lastTtsProgress
        if (BaseReadAloudService.shouldIgnoreProgressSync(ReadBook.durChapterIndex, ttsChapterIndex)) {
            return
        }
        if (ttsProgress <= 0) return
        if (ttsChapterIndex != ReadBook.durChapterIndex) {
            if (ttsChapterIndex >= 0) {
                ReadBook.openChapter(
                    ttsChapterIndex,
                    ttsProgress,
                    upContent = true,
                    fromReadAloudSync = true,
                ) {
                    applyReadAloudProgress(ttsProgress)
                }
            } else if (allowChapterMismatch) {
                upContent()
            }
            return
        }
        applyReadAloudProgress(ttsProgress)
    }

    private fun applyReadAloudProgress(ttsProgress: Int) {
        ReadBook.curTextChapter?.let { textChapter ->
            if (!textChapter.isCompleted) return
            ReadBook.durChapterPos = ttsProgress
            val pageIndex = ReadBook.durPageIndex
            if (pageIndex >= 0) {
                val aloudSpanStart = ttsProgress - textChapter.getReadLength(pageIndex)
                textChapter.getPage(pageIndex)?.upPageAloudSpan(aloudSpanStart)
            }
            upContent()
        }
    }

    /**
     * 阅读菜单项动作。
     *
     * 菜单模型（条目、可见性、勾选态）现在由 `ReadMenuViewModel` 提供，这里只按 id 执行
     * 动作：开界面、弹窗、改正文。以前这些挂在 ActionBar 的 `onOptionsItemSelected` 上，
     * 顺手也保留了从 `MenuItem` 转进来的入口。
     */
    private fun handleReadMenuAction(itemId: Int): Boolean {
        when (itemId) {
            R.id.menu_change_source,
            R.id.menu_book_change_source,
            -> {
                readMenuViewModel.hide()
                ReadBook.book?.let {
                    showDialogFragment(ChangeBookSourceDialog(it.name, it.author))
                }
            }

            R.id.menu_chapter_change_source -> lifecycleScope.launch {
                val book = ReadBook.book ?: return@launch
                val chapter =
                    appDb.bookChapterDao.getChapter(book.bookUrl, ReadBook.durChapterIndex)
                        ?: return@launch
                readMenuViewModel.hide()
                showDialogFragment(
                    ChangeChapterSourceDialog(book.name, book.author, chapter.index, chapter.title),
                )
            }

            R.id.menu_refresh,
            R.id.menu_refresh_dur,
            -> {
                if (ReadBook.bookSource == null) {
                    upContent()
                } else {
                    ReadBook.book?.let {
                        ReadBook.curTextChapter = null
                        readView.upContent()
                        viewModel.refreshContentDur(it)
                    }
                }
            }

            R.id.menu_refresh_after -> {
                if (ReadBook.bookSource == null) {
                    upContent()
                } else {
                    ReadBook.book?.let {
                        ReadBook.clearTextChapter()
                        readView.upContent()
                        viewModel.refreshContentAfter(it)
                    }
                }
            }

            R.id.menu_refresh_all -> {
                if (ReadBook.bookSource == null) {
                    upContent()
                } else {
                    ReadBook.book?.let {
                        refreshContentAll(it)
                    }
                }
            }

            R.id.menu_download -> showDownloadDialog()
            R.id.menu_add_bookmark -> addBookmark()
            // 书源胶囊下拉那四项：以前挂在 ReadMenu.CallBack 上，Compose 化之后走同一条
            // MenuItemAction 通道，漏了它们就表现为「点了没反应」
            R.id.menu_login -> showLogin()
            R.id.menu_chapter_pay -> payAction()
            R.id.menu_edit_source -> openSourceEditActivity()
            R.id.menu_disable_source -> disableSource()
            R.id.menu_simulated_reading -> showSimulatedReading()
            R.id.menu_edit_content -> showDialogFragment(ContentEditDialog())
            R.id.menu_update_toc -> ReadBook.book?.let {
                if (it.isEpub) {
                    BookHelp.clearCache(it)
                    EpubFile.clear()
                }
                if (it.isMobi) {
                    MobiFile.clear()
                }
                loadChapterList(it)
            }

            R.id.menu_enable_replace -> changeReplaceRuleState()
            R.id.menu_re_segment -> ReadBook.book?.let {
                it.setReSegment(!it.getReSegment())
                ReadBook.loadContent(false)
            }

            R.id.menu_del_ruby_tag -> ReadBook.book?.let {
                if (it.getDelTag(Book.rubyTag)) {
                    it.removeDelTag(Book.rubyTag)
                } else {
                    it.addDelTag(Book.rubyTag)
                }
                refreshContentAll(it)
            }

            R.id.menu_del_h_tag -> ReadBook.book?.let {
                if (it.getDelTag(Book.hTag)) {
                    it.removeDelTag(Book.hTag)
                } else {
                    it.addDelTag(Book.hTag)
                }
                refreshContentAll(it)
            }

            R.id.menu_page_anim -> showPageAnimConfig {
                readView.upPageAnim()
                ReadBook.loadContent(false)
            }

            R.id.menu_log -> showDialogFragment<AppLogDialog>()
            R.id.menu_toc_regex -> showDialogFragment(
                TxtTocRuleDialog(ReadBook.book?.tocUrl),
            )

            R.id.menu_reverse_content -> ReadBook.book?.let {
                viewModel.reverseContent(it)
            }

            R.id.menu_set_charset -> showCharsetConfig()
            R.id.menu_image_style -> {
                val imgStyles =
                    arrayListOf(
                        Book.imgStyleDefault,
                        Book.imgStyleFull,
                        Book.imgStyleText,
                        Book.imgStyleSingle,
                    )
                readBookDialog = ReadBookDialogState.ImageStyle(
                    title = getString(R.string.image_style),
                    options = imgStyles,
                    // selector 原本不预选任何项（无checked），这里传 -1 表示「未选中」
                    selectedIndex = -1,
                    onSelect = { index ->
                        val imageStyle = imgStyles[index]
                        ReadBook.book?.setImageStyle(imageStyle)
                        if (imageStyle == Book.imgStyleSingle) {
                            ReadBook.book?.setPageAnim(0) // 切换图片样式single后，自动切换为覆盖
                            readView.upPageAnim()
                        }
                        ReadBook.loadContent(false)
                    },
                )
            }

            R.id.menu_get_progress -> ReadBook.book?.let {
                viewModel.syncBookProgress(it) { progress ->
                    sureSyncProgress(progress)
                }
            }

            R.id.menu_cover_progress -> ReadBook.book?.let {
                ReadBook.uploadProgress(true) { toastOnUi(R.string.upload_book_success) }
            }

            R.id.menu_same_title_removed -> {
                ReadBook.book?.let {
                    val textChapter = ReadBook.curTextChapter
                    if (textChapter != null &&
                        !textChapter.sameTitleRemoved &&
                        BookHelp.removeSameTitle(it, textChapter.chapter)
                    ) {
                        toastOnUi("未找到可移除的重复标题")
                    }
                }
                viewModel.reverseRemoveSameTitle()
            }

            R.id.menu_effective_replaces -> showDialogFragment<EffectiveReplacesDialog>()

            R.id.menu_highlight_rule_config -> {
                readMenuViewModel.hide()
                showDialogFragment(HighlightRuleConfigDialog())
            }

            R.id.menu_help -> showHelp()

            else -> return false
        }
        return true
    }

    /** 其它 PopupMenu 仍会走 `onOptionsItemSelected`，转成 id 复用同一套动作 */
    override fun onOptionsItemSelected(item: MenuItem): Boolean = handleReadMenuAction(item.itemId) || super.onOptionsItemSelected(item)

    private fun refreshContentAll(book: Book) {
        ReadBook.clearTextChapter()
        readView.upContent()
        viewModel.refreshContentAll(book)
    }

    override fun onMenuItemClick(item: MenuItem): Boolean = onOptionsItemSelected(item)

    /**
     * 按键拦截,显示菜单
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val keyCode = event.keyCode
        val action = event.action
        val isDown = action == 0

        if (keyCode == KeyEvent.KEYCODE_MENU) {
            if (isDown && !readMenuViewModel.canShowMenu) {
                readMenuViewModel.show()
                return true
            }
            if (!isDown && !readMenuViewModel.canShowMenu) {
                readMenuViewModel.canShowMenu = true
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    /**
     * 鼠标滚轮事件
     */
    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (0 != (event.source and InputDevice.SOURCE_CLASS_POINTER)) {
            if (event.action == MotionEvent.ACTION_SCROLL) {
                val axisValue = event.getAxisValue(MotionEvent.AXIS_VSCROLL)
                LogUtils.d("onGenericMotionEvent", "axisValue = $axisValue")
                // 获得垂直坐标上的滚动方向
                if (axisValue < 0.0f) { // 滚轮向下滚
                    mouseWheelPage(PageDirection.NEXT, axisValue)
                } else { // 滚轮向上滚
                    mouseWheelPage(PageDirection.PREV, axisValue)
                }
                return true
            }
        }
        return super.onGenericMotionEvent(event)
    }

    /**
     * 按键事件
     */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (menuLayoutIsVisible) {
            return super.onKeyDown(keyCode, event)
        }
        val longPress = event.repeatCount > 0
        when {
            isPrevKey(keyCode) -> {
                handleKeyPage(PageDirection.PREV, longPress)
                return true
            }

            isNextKey(keyCode) -> {
                handleKeyPage(PageDirection.NEXT, longPress)
                return true
            }
        }
        when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> if (volumeKeyPage(PageDirection.PREV, longPress)) {
                return true
            }

            KeyEvent.KEYCODE_VOLUME_DOWN -> if (volumeKeyPage(PageDirection.NEXT, longPress)) {
                return true
            }

            KeyEvent.KEYCODE_PAGE_UP -> {
                handleKeyPage(PageDirection.PREV, longPress)
                return true
            }

            KeyEvent.KEYCODE_PAGE_DOWN -> {
                handleKeyPage(PageDirection.NEXT, longPress)
                return true
            }

            KeyEvent.KEYCODE_SPACE -> {
                handleKeyPage(PageDirection.NEXT, longPress)
                return true
            }
        }

        return super.onKeyDown(keyCode, event)
    }

    /**
     * 松开按键事件
     */
    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN -> {
                if (volumeKeyPage(PageDirection.NONE, false)) {
                    return true
                }
            }
        }
        return super.onKeyUp(keyCode, event)
    }

    /**
     * view触摸,文字选择
     */
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouch(v: View, event: MotionEvent): Boolean = run {
        if (!readView.isTextSelected) {
            return false
        }
        when (event.action) {
            MotionEvent.ACTION_DOWN -> dismissTextActionMenu()
            MotionEvent.ACTION_MOVE -> {
                val reverseStart = readView.curPage.getReverseStartCursor()
                val reverseEnd = readView.curPage.getReverseEndCursor()
                // 反向拖动时两个手柄角色互换，手指实际驱动的是另一个端点
                val byStartCursor = if (v === cursorLeft) !reverseStart else reverseEnd
                when (v) {
                    cursorLeft -> if (!reverseStart) {
                        readView.curPage.selectStartMove(
                            event.rawX + cursorLeft.width,
                            event.rawY - cursorLeft.height,
                        )
                    } else {
                        readView.curPage.selectEndMove(
                            event.rawX - cursorRight.width,
                            event.rawY - cursorRight.height,
                        )
                    }

                    cursorRight -> if (reverseEnd) {
                        readView.curPage.selectStartMove(
                            event.rawX + cursorLeft.width,
                            event.rawY - cursorLeft.height,
                        )
                    } else {
                        readView.curPage.selectEndMove(
                            event.rawX - cursorRight.width,
                            event.rawY - cursorRight.height,
                        )
                    }
                }
                showCursorMagnifier(byStartCursor)
                // 手柄拖到屏幕上下边缘时自动翻页，实现跨页选择
                readView.curPage.checkSelectAutoPage(event.rawX, event.rawY, byStartCursor)
            }

            MotionEvent.ACTION_UP -> {
                readView.dismissSelectionMagnifier()
                // 松手时取消排队中的跨页翻页，避免手指已经抬起还继续翻
                readView.curPage.cancelSelectAutoPage()
                readView.curPage.resetReverseCursor()
                showTextActionMenu()
            }

            MotionEvent.ACTION_CANCEL -> {
                readView.dismissSelectionMagnifier()
                readView.curPage.cancelSelectAutoPage()
            }
        }
        return true
    }

    /**
     * 拖动手柄时显示放大镜，放大镜对准手指正在移动的那个端点所指的文字
     */
    private fun showCursorMagnifier(byStartCursor: Boolean) = run {
        val x: Float
        val centerY: Float
        if (byStartCursor) {
            x = cursorLeft.x + cursorLeft.width
            centerY = (cursorLeft.y + cursorLeftLineTop) / 2f
        } else {
            x = cursorRight.x
            centerY = (cursorRight.y + cursorRightLineTop) / 2f
        }
        readView.showSelectionMagnifier(x, centerY)
    }

    /**
     * 更新文字选择开始位置
     */
    override fun upSelectedStart(x: Float, y: Float, top: Float) = run {
        cursorLeft.x = x - cursorLeft.width
        cursorLeft.y = y
        cursorLeft.visible(true)
        cursorLeftLineTop = top
        textMenuPosition.x = x
        // 锚点被翻页带到屏幕外时不要把菜单定位点也带出去，否则菜单会跑到屏幕外。
        // 直读 curPage.headerHeight：Activity 侧的 headerHeight 转发 val 在 A'-3 会随
        // CallBack 一并删除，这里先切断对该转发 val 的自用，避免届时编译红。
        // 本函数运行在选择端点跟随路径上，已在 PageView 构造之后，取值同原转发链等价。
        textMenuPosition.y = top.coerceAtLeast(readView.curPage.headerHeight.toFloat())
    }

    /**
     * 更新文字选择结束位置
     */
    override fun upSelectedEnd(x: Float, y: Float, top: Float) = run {
        cursorRight.x = x
        cursorRight.y = y
        cursorRight.visible(true)
        cursorRightLineTop = top
    }

    /**
     * 跨页选择自动翻页后端点落到新页，放大镜跟着移到新的端点行
     */
    override fun onSelectAutoPageTurned(dragStartPoint: Boolean) {
        showCursorMagnifier(dragStartPoint)
    }

    /**
     * 取消文字选择
     */
    override fun onCancelSelect() = run {
        cursorLeft.invisible()
        cursorRight.invisible()
        dismissTextActionMenu()
    }

    /**
     * 显示文本操作菜单
     *
     * 原实现是 `textActionMenu.show(7 个锚点入参)`；迁 Compose 后改为写入
     * [textActionMenuState]，弹层由状态驱动（ADR-0006 §3.3）。
     * 菜单项与可见条数在此一并刷新——对应原 `show()` 开头那次 `upMenu()`。
     */
    override fun showTextActionMenu() {
        val navigationBarHeight =
            if (!ReadBookConfig.hideNavigationBar && navigationBarGravity == Gravity.BOTTOM) {
                navigationBar.height
            } else {
                0
            }
        // 跨页选择时锚点手柄可能停在屏幕外，菜单定位点夹回屏幕内，避免菜单跑到屏幕外
        val menuTop = cursorLeft.y.toInt().coerceIn(0, root.height)
        // 对应原 upMenu()：每次显示前按最新配置重建菜单项
        textActionItems = TextActionMenuItems.build(this)
        textActionVisibleCount = TextMenuConfig.getTextMenuVisibleCount(this)
        if (!getPrefBoolean(PreferKey.expandTextMenu)) {
            textActionExpanded = false
        }
        // 锚点是**内容区坐标**（相对 root），而 Compose Popup 要**窗口坐标**。
        // 原 showAtLocation 的 Gravity.TOP 基准是 getWindowVisibleDisplayFrame()（状态栏下方），
        // 与内容区一致故无需换算；Compose 必须自己补这层差，否则菜单上移压住选中文字。
        val hostLocation = IntArray(2)
        root.getLocationInWindow(hostLocation)
        textActionMenuState = TextActionMenuState(
            startX = textMenuPosition.x.toInt(),
            startTopY = textMenuPosition.y.toInt(),
            startBottomY = menuTop,
            windowHeight = root.height + navigationBarHeight,
            hostOffsetX = hostLocation[0],
            hostOffsetY = hostLocation[1],
        )
    }

    /** 收起文本菜单。对应原 `textActionMenu.dismiss()`。 */
    private fun dismissTextActionMenu() {
        textActionMenuState = null
        textActionExpanded = false
    }

    /**
     * 菜单相关配置变更后由 [io.legado.app.ui.book.read.config.MoreConfigDialog] 调用。
     *
     * 对应原 `upMenu()`：按最新配置重建菜单项与可见条数，并同步展开态。
     * 菜单不显示时只更新数据不弹出——原实现同样只在已显示时才有可见效果。
     */
    fun onTextMenuConfigChanged() {
        textActionItems = TextActionMenuItems.build(this)
        textActionVisibleCount = TextMenuConfig.getTextMenuVisibleCount(this)
        textActionExpanded = getPrefBoolean(PreferKey.expandTextMenu)
    }

    /**
     * 当前选择的文本。菜单在 Compose 侧读它，故必须由宿主提供而非弹层自取。
     */
    val selectedText: String get() = readView.getSelectText()

    /**
     * 文本选择菜单操作。
     *
     * 原签名带 `override`（实现 `TextActionMenu.CallBack`）。菜单迁 Compose 后该接口
     * 已删，本方法改为由 [TextActionMenuRoute] 的 `onHostItemClick` 直接调用
     * ——不再经由弹层的回调接口中转（ADR-0006 §4 第 3 项）。
     */
    fun onMenuItemSelected(itemId: Int): Boolean {
        when (itemId) {
            R.id.menu_aloud -> when (AppConfig.contentSelectSpeakMod) {
                1 -> lifecycleScope.launch {
                    readView.aloudStartSelect()
                }

                else -> speak(readView.getSelectText())
            }

            R.id.menu_bookmark -> readView.curPage.let {
                val bookmark = it.createBookmark()
                if (bookmark == null) {
                    toastOnUi(R.string.create_bookmark_error)
                } else {
                    showDialogFragment(BookmarkDialog(bookmark))
                }
                return true
            }

            R.id.menu_replace -> {
                val scopes = arrayListOf<String>()
                ReadBook.book?.name?.let {
                    scopes.add(it)
                }
                ReadBook.bookSource?.bookSourceUrl?.let {
                    scopes.add(it)
                }
                val text = selectedText.lineSequence().joinToString("\n") { it.trim() }
                replaceActivity.launch(
                    ReplaceEditActivity.startIntent(
                        this,
                        pattern = text,
                        scope = scopes.joinToString(";"),
                    ),
                )
                return true
            }

            R.id.menu_search_content -> {
                viewModel.searchContentQuery = selectedText
                openSearchActivity(selectedText)
                return true
            }

            R.id.menu_web_search -> {
                webSearchPanel.open(selectedText)
                return true
            }

            R.id.menu_text_menu_config -> {
                showDialogFragment(TextMenuConfigDialog())
                return true
            }

            R.id.menu_highlight_rule -> {
                showDialogFragment(HighlightRuleConfigDialog())
                return true
            }

            R.id.menu_dict -> {
                showDialogFragment(DictDialog(selectedText))
                return true
            }

            R.id.menu_share_image -> {
                showShareNotePreviewOverlay(selectedText)
                return true
            }
        }
        return false
    }

    /**
     * 摘录分享：展示分享图片预览弹层
     */
    private fun showShareNotePreviewOverlay(selection: String) {
        val text = selection.trim()
        if (text.isBlank()) return
        lifecycleScope.launch {
            val payload = buildShareNotePayload(text)
            val entries = runCatching {
                withContext(IO) {
                    ShareNoteTemplateManager.loadEntries()
                }
            }.getOrElse {
                AppLog.put("摘录分享模板加载失败\n${it.localizedMessage}", it, true)
                toastOnUi(it.localizedMessage ?: getString(R.string.error))
                return@launch
            }
            val entry = entries.firstOrNull { it.dirName == ShareNoteTemplateManager.lastDirName() }
                ?: entries.firstOrNull()
            if (entry == null) {
                toastOnUi(R.string.share_note_no_template)
                return@launch
            }
            shareNotePreviewOverlay?.dismiss()
            shareNotePreviewOverlay = ShareNotePreviewOverlay.show(
                activity = this@ReadBookActivity,
                parent = root,
                entry = entry,
                payload = payload,
            )
        }
    }

    /**
     * 构建摘录分享图片所需的载荷数据
     */
    private suspend fun buildShareNotePayload(text: String): ShareNoteImageRenderer.Payload {
        val book = ReadBook.book
        val now = Date()
        val readTimeMs = book?.let { currentShareNoteReadTime(it, now.time) } ?: 0L
        val readTimeText = readTimeMs.takeIf { it > 0L }?.let(::formatShareNoteDuration).orEmpty()
        val progressText = currentShareNoteProgressText()
        val tags = book?.shareNoteTags().orEmpty()
        return ShareNoteImageRenderer.Payload(
            generatedAt = DateFormat.getDateTimeInstance().format(now),
            profile = ShareNoteImageRenderer.Profile(
                name = getString(R.string.share_note_reader),
                avatar = null,
            ),
            book = ShareNoteImageRenderer.Book(
                title = book?.name.orEmpty().ifBlank { getString(R.string.book_name) },
                author = book?.getRealAuthor().orEmpty(),
                description = book?.getDisplayIntro().orEmpty(),
                cover = book?.getDisplayCover()?.let(::normalizeShareNoteCoverUrl),
                type = tags,
                kind = tags,
                tags = tags,
                wordCountText = book?.wordCount.orEmpty(),
                readTimeText = readTimeText,
                readStatusText = readTimeText.takeIf { it.isNotBlank() }
                    ?.let { getString(R.string.share_note_read_prefix, it) }.orEmpty(),
                readProgressText = progressText,
                readProgressPercent = parseShareNoteProgressPercent(progressText),
                lastReadTime = book?.durChapterTime?.takeIf { it > 0L }?.let {
                    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(it))
                }.orEmpty(),
            ),
            note = ShareNoteImageRenderer.Note(
                createAt = DateFormat.getDateInstance().format(now),
                sectionName = currentShareNoteChapterTitle(),
                description = text,
            ),
        )
    }

    private suspend fun currentShareNoteReadTime(book: Book, now: Long): Long {
        val saved = appDb.readRecordDao.getBookReadTimeCalculated(
            AppConst.androidId,
            book.name,
            book.author,
        ).first()
        // 已落库总时长不含当前未收口的会话，补齐从当前会话起点到此刻的时长
        val live = if (AppConfig.enableReadRecord && ReadBook.book?.bookUrl == book.bookUrl) {
            ReadSessionRecorder.getOpenSessionElapsed(AppConst.androidId, book.name, book.author, now)
        } else {
            0L
        }
        return saved + live
    }

    private fun formatShareNoteDuration(mss: Long): String {
        val days = mss / (1000 * 60 * 60 * 24)
        val hours = mss % (1000 * 60 * 60 * 24) / (1000 * 60 * 60)
        val minutes = mss % (1000 * 60 * 60) / (1000 * 60)
        val seconds = mss % (1000 * 60) / 1000
        val d = if (days > 0) getString(R.string.duration_day, days) else ""
        val h = if (hours > 0) getString(R.string.duration_hour, hours) else ""
        val m = if (minutes > 0) getString(R.string.duration_minute, minutes) else ""
        val s = if (seconds > 0 && days == 0L && hours == 0L) {
            getString(R.string.duration_second, seconds)
        } else {
            ""
        }
        return "$d$h$m$s".ifBlank { getString(R.string.duration_zero) }
    }

    private fun currentShareNoteProgressText(): String = runCatching {
        currentTextShareNoteProgressText()
    }.getOrDefault("")

    private fun currentTextShareNoteProgressText(): String {
        val chapterSize = currentShareNoteChapterSize()
        if (chapterSize <= 0) return ""
        val textChapter = ReadBook.curTextChapter
        val currentPage = runCatching { readView.curPage.textPage }.getOrNull()
        val chapterIndex = firstValidChapterIndex(
            chapterSize,
            textChapter?.chapter?.index,
            ReadBook.durChapterIndex,
            ReadBook.book?.durChapterIndex,
            currentPage?.takeIf { it.chapterSize > 0 }?.chapterIndex,
        )
        val pageSize = textChapter?.pageSize?.takeIf { it > 0 }
            ?: currentPage?.pageSize?.takeIf { it > 0 }
            ?: 0
        val pageIndex = textChapter
            ?.getPageIndexByCharIndex(ReadBook.durChapterPos)
            ?.takeIf { it >= 0 }
            ?: currentPage?.index?.takeIf { it >= 0 }
            ?: 0
        return shareNoteProgressText(chapterIndex, chapterSize, pageIndex, pageSize)
    }

    private fun currentShareNoteChapterSize(): Int = ReadBook.simulatedChapterSize.takeIf { it > 0 }
        ?: ReadBook.chapterSize.takeIf { it > 0 }
        ?: ReadBook.book?.simulatedTotalChapterNum()?.takeIf { it > 0 }
        ?: ReadBook.book?.totalChapterNum?.takeIf { it > 0 }
        ?: 0

    private fun firstValidChapterIndex(chapterSize: Int, vararg candidates: Int?): Int = candidates.firstOrNull { it != null && it in 0 until chapterSize } ?: 0

    private fun parseShareNoteProgressPercent(progressText: String): Float? {
        val valueText = shareNoteProgressPercentRegex.find(progressText)
            ?.groupValues
            ?.getOrNull(1)
            ?: progressText.trim()
        return valueText.replace(',', '.')
            .toFloatOrNull()
            ?.div(100f)
            ?.coerceIn(0f, 1f)
    }

    private fun shareNoteProgressText(
        chapterIndex: Int,
        chapterSize: Int,
        pageIndex: Int,
        pageSize: Int,
    ): String {
        if (chapterSize <= 0) return ""
        val safeChapterIndex = chapterIndex.coerceIn(0, chapterSize - 1)
        val safePageSize = pageSize.coerceAtLeast(0)
        val safePageIndex = if (safePageSize > 0) {
            pageIndex.coerceIn(0, safePageSize - 1)
        } else {
            0
        }
        val progress = if (safePageSize <= 0) {
            (safeChapterIndex + 1.0) / chapterSize.toDouble()
        } else {
            safeChapterIndex.toDouble() / chapterSize.toDouble() +
                (safePageIndex + 1.0) / safePageSize.toDouble() / chapterSize.toDouble()
        }.coerceIn(0.0, 1.0)
        return DecimalFormat("0.0%").format(progress)
    }

    private fun Book.shareNoteTags(): String = customTag?.trim()?.takeIf { it.isNotBlank() }
        ?: kind?.trim()?.takeIf { it.isNotBlank() }
        ?: when {
            isAudio -> "音频"
            isEpub -> "EPUB"
            isMobi -> "MOBI"
            isLocalTxt -> "TXT"
            isLocal -> getString(R.string.local)
            else -> ""
        }

    private fun currentShareNoteChapterTitle(): String = ReadBook.curTextChapter?.chapter?.title
        ?: ReadBook.book?.durChapterTitle
        ?: ""

    private fun normalizeShareNoteCoverUrl(raw: String): String? {
        val value = raw.trim()
        if (value.isBlank()) return null
        if (value.startsWith("http", ignoreCase = true) ||
            value.startsWith("file:", ignoreCase = true) ||
            value.startsWith("content:", ignoreCase = true) ||
            value.startsWith("data:", ignoreCase = true)
        ) {
            return value
        }
        return runCatching {
            java.io.File(value).takeIf { it.exists() }?.toURI()?.toString()
        }.getOrNull() ?: value
    }

    /**
     * 文本选择菜单操作完成
     */
    /** 菜单项操作完成后的收尾：收起菜单并取消选区。 */
    fun onMenuActionFinally() = run {
        dismissTextActionMenu()
        readView.cancelSelect()
    }

    private fun speak(text: String) {
        if (tts == null) {
            tts = TTS()
        }
        tts?.speak(text)
    }

    /**
     * 鼠标滚轮翻页
     */
    private fun mouseWheelPage(direction: PageDirection, distance: Float) {
        if (menuLayoutIsVisible || !AppConfig.mouseWheelPage) {
            return
        }
        if (readView.isScroll) {
            // 滚动视图时滚动,否则翻页
            (readView.pageDelegate as? ScrollPageDelegate)?.curPage?.scroll((distance * 50).toInt())
        } else {
            keyPageDebounce(direction, mouseWheel = true, longPress = false)
        }
    }

    /**
     * 音量键翻页
     */
    private fun volumeKeyPage(direction: PageDirection, longPress: Boolean): Boolean {
        if (!AppConfig.volumeKeyPage) {
            return false
        }
        if (!AppConfig.volumeKeyPageOnPlay && BaseReadAloudService.isPlay()) {
            return false
        }
        handleKeyPage(direction, longPress)
        return true
    }

    private fun handleKeyPage(direction: PageDirection, longPress: Boolean) {
        if (AppConfig.keyPageOnLongPress || direction == PageDirection.NONE) {
            keyPage(direction)
        } else {
            keyPageDebounce(direction, longPress = longPress)
        }
    }

    private fun keyPageDebounce(
        direction: PageDirection,
        mouseWheel: Boolean = false,
        longPress: Boolean,
    ) {
        if (longPress) {
            return
        }
        nextPageDebounce.apply {
            wait = if (mouseWheel) 200L else 600L
            leading = !mouseWheel
            trailing = mouseWheel
        }
        prevPageDebounce.apply {
            wait = if (mouseWheel) 200L else 600L
            leading = !mouseWheel
            trailing = mouseWheel
        }
        when (direction) {
            PageDirection.NEXT -> nextPageDebounce.invoke()
            PageDirection.PREV -> prevPageDebounce.invoke()
            else -> {}
        }
    }

    private fun keyPage(direction: PageDirection) {
        readView.cancelSelect()
        readView.pageDelegate?.isCancel = false
        readView.pageDelegate?.keyTurnPage(direction)
    }

    override fun upMenuView() {
        handler.post {
            readMenuViewModel.refresh()
        }
    }

    override fun loadChapterList(book: Book) {
        ReadBook.upMsg(getString(R.string.toc_updateing))
        viewModel.loadChapterList(book)
    }

    /**
     * 内容加载完成
     */
    override fun contentLoadFinish() {
        if (intent.getBooleanExtra("readAloud", false)) {
            intent.removeExtra("readAloud")
            ReadBook.readAloud()
        }
        loadStates = true
    }

    /**
     * 更新内容
     */
    override fun upContent(
        relativePosition: Int,
        resetPageOffset: Boolean,
        success: (() -> Unit)?,
    ) {
        lifecycleScope.launch {
            readView.upContent(relativePosition, resetPageOffset)
            if (relativePosition == 0) {
                upSeekBarProgress()
            }
            loadStates = false
            success?.invoke()
        }
    }

    override suspend fun upContentAwait(
        relativePosition: Int,
        resetPageOffset: Boolean,
        success: (() -> Unit)?,
    ) = withContext(Main.immediate) {
        readView.upContent(relativePosition, resetPageOffset)
        if (relativePosition == 0) {
            upSeekBarProgress()
        }
        loadStates = false
    }

    override fun upPageAnim(upRecorder: Boolean) {
        lifecycleScope.launch {
            readView.upPageAnim(upRecorder)
        }
    }

    override fun notifyBookChanged() {
        bookChanged = true
        if (!ReadBook.inBookshelf) {
            viewModel.removeFromBookshelf { super.finish() }
        }
    }

    override fun cancelSelect() {
        runOnUiThread {
            readView.cancelSelect()
        }
    }

    /**
     * 页面改变
     */
    override fun pageChanged() {
        pageChanged = true
        readView.onPageChange()
        handler.post {
            upSeekBarProgress()
        }
        executor.execute {
            startBackupJob()
        }
    }

    /**
     * 更新进度条位置
     */
    private fun upSeekBarProgress() {
        val progress = when (AppConfig.progressBarBehavior) {
            "page" -> ReadBook.durPageIndex
            // 其余取值按章节进度
            else -> ReadBook.durChapterIndex
        }
        readMenuViewModel.setSeekPage(progress)
    }

    /**
     * 显示菜单
     */
    override fun showMenuBar() {
        readMenuViewModel.show()
    }

    override val oldBook: Book?
        get() = ReadBook.book

    override fun changeTo(source: BookSource, book: Book, toc: List<BookChapter>) {
        if (!book.isAudio) {
            viewModel.changeTo(book, toc)
        } else {
            ReadAloud.stop(this)
            lifecycleScope.launch {
                withContext(IO) {
                    ReadBook.book?.migrateTo(book, toc)
                    book.removeType(BookType.updateError)
                    ReadBook.book?.delete()
                    appDb.bookDao.insert(book)
                }
                startActivityForBook(book)
                finish()
            }
        }
    }

    override fun replaceContent(content: String) {
        ReadBook.book?.let {
            viewModel.saveContent(it, content)
        }
    }

    override fun showActionMenu() {
        when {
            isAutoPage -> showDialogFragment<AutoReadDialog>()
            isShowingSearchResult -> searchMenu.runMenuIn()
            else -> readMenuViewModel.show()
        }
    }

    /**
     * 显示朗读面板（Compose）。与旧 `ReadAloudDialog` 的两条行为一一对应：
     *
     * - `bottomDialog` 自增是**必须**的：它驱动 `onMenuShow()`（暂停/恢复自动翻页、
     *   隐藏朗读迷你条）与 `upSystemUiVisibility(..., bottomDialog > 0)`；
     * - 已有底部弹层时不叠第二个，直接忽略（旧版是「创建后再 dismiss 自己」）。
     */
    override fun showReadAloudDialog() {
        if (bottomDialog > 0) return
        bottomDialog++
        readAloudPanelController.open()
        readAloudPanelVisible = true
    }

    /** 关闭朗读面板。[bottomDialog] 的档位语义见 [showReadAloudDialog] */
    private fun closeReadAloudPanel() {
        if (!readAloudPanelVisible) return
        readAloudPanelVisible = false
        if (bottomDialog > 0) bottomDialog--
    }

    /**
     * 朗读面板的动作路由。旧 `ReadAloudDialog.CallBack` 的替代者——
     * 面板只发语义动作，「调服务 / 弹窗 / toast」都在这里落地。
     */
    private fun handleReadAloudPanelAction(action: ReadAloudPanelAction) {
        when (action) {
            ReadAloudPanelAction.PlayPause -> when {
                // 面板内不能调 onClickReadAloud()：它在非悬浮 UI 模式下会再 showReadAloudDialog()，
                // 形成「点播放又弹一个面板」。直接启动朗读，面板保持打开。
                !BaseReadAloudService.isRun ->
                    toggleReadAloud(launchUi = false, allowPauseWhenRunning = false)

                BaseReadAloudService.pause -> ReadAloud.resume(this)
                else -> ReadAloud.pause(this)
            }

            ReadAloudPanelAction.Stop -> {
                ReadAloud.stop(this)
                closeReadAloudPanel()
            }

            ReadAloudPanelAction.PrevParagraph -> {
                if (readAloudPanelController.state.skipByChapter) {
                    ReadAloud.prevChapter(this)
                } else {
                    ReadAloud.prevParagraph(this)
                }
            }

            ReadAloudPanelAction.NextParagraph -> {
                if (readAloudPanelController.state.skipByChapter) {
                    ReadAloud.nextChapter(this)
                } else {
                    ReadAloud.nextParagraph(this)
                }
            }

            ReadAloudPanelAction.PreviousChapter ->
                ReadBook.moveToPrevChapter(upContent = true, toLast = false)

            ReadAloudPanelAction.NextChapter -> ReadBook.moveToNextChapter(true)

            // 目录：面板不关（旧版 callBack.openChapterList() 之后也没有 dismiss）
            ReadAloudPanelAction.OpenChapterList -> openChapterList()

            ReadAloudPanelAction.OpenMainMenu -> {
                showMenuBar()
                closeReadAloudPanel()
            }

            ReadAloudPanelAction.ToBackstage -> finish()

            ReadAloudPanelAction.OpenSettings -> showDialogFragment<ReadAloudConfigDialog>()

            ReadAloudPanelAction.OpenSpeakEngine -> showDialogFragment<ScriptTtsEngineDialog>()

            is ReadAloudPanelAction.ToggleFollowSystem -> {
                AppConfig.ttsFlowSys = action.follow
                restartReadAloudForSpeechRate()
                readAloudPanelController.refreshRuntime()
            }

            is ReadAloudPanelAction.SpeedCommitted -> {
                AppConfig.ttsSpeechRate = action.speed.coerceIn(0, READ_ALOUD_SPEED_MAX)
                restartReadAloudForSpeechRate()
                readAloudPanelController.refreshRuntime()
            }

            is ReadAloudPanelAction.TimerCommitted -> {
                ReadAloud.setTimer(this, action.minutes)
                readAloudPanelController.refreshRuntime()
            }

            // 旧版 ivTimer 的语义：把滑块当前值存成下次的默认定时
            ReadAloudPanelAction.SaveTimerDefault -> {
                AppConfig.ttsTimer = readAloudPanelController.state.timerSliderValue
                toastOnUi(getString(R.string.read_aloud_timer_saved))
                readAloudPanelController.refreshRuntime()
            }

            is ReadAloudPanelAction.SetTimerByMinutes -> {
                ReadAloud.setTimer(this, action.minutes)
                readAloudPanelController.refreshRuntime()
            }

            is ReadAloudPanelAction.SetTimerByChapter -> setReadAloudTimerByChapter(action.input)
        }
    }

    /**
     * 改语速/跟随系统后让当前段重读：只写 `AppConfig` 服务不会重读，听感毫无变化。
     * 旧版 `upTtsSpeechRate()` 的三步在这里复刻（运行中才需要）。
     */
    private fun restartReadAloudForSpeechRate() {
        ReadAloud.upTtsSpeechRate(this)
        // 只在真正播放中才重读；服务已停止或本就暂停时不动，避免误触发恢复。
        if (BaseReadAloudService.isPlay()) {
            ReadAloud.pause(this)
            ReadAloud.resume(this)
        }
    }

    /**
     * 章节定时的校验与落地。空 / 非数字 / 超剩余章数都只 toast，不改状态——
     * 与旧版 `AlertDialog` + `validateAndSetChapterTimer` 等价。
     */
    private fun setReadAloudTimerByChapter(input: String) {
        val book = ReadBook.book
        if (book == null) {
            toastOnUi(getString(R.string.read_aloud_no_book))
            return
        }
        val remaining = appDb.bookChapterDao.getChapterCount(book.bookUrl) - book.durChapterIndex
        val chapterCount = input.trim().toIntOrNull()
        when {
            input.isBlank() -> toastOnUi(getString(R.string.read_aloud_chapter_timer_empty))
            chapterCount == null || chapterCount < 0 ->
                toastOnUi(getString(R.string.read_aloud_chapter_timer_invalid))

            chapterCount == 0 -> {
                ReadAloud.setTimerByChapter(this, 0)
                toastOnUi(getString(R.string.read_aloud_chapter_timer_cancelled))
            }

            chapterCount > remaining ->
                toastOnUi(getString(R.string.read_aloud_chapter_timer_exceed, remaining))

            else -> {
                ReadAloud.setTimerByChapter(this, chapterCount)
                toastOnUi(getString(R.string.read_aloud_chapter_timer_set, chapterCount))
            }
        }
        readAloudPanelController.refreshRuntime()
    }

    /** 引擎选完后刷面板上的引擎名（`ScriptTtsEngineDialog.CallBack`） */
    override fun upSpeakEngineSummary() {
        if (readAloudPanelVisible) readAloudPanelController.refreshEngine()
    }

    /**
     * 自动翻页
     */
    private fun autoPage() {
        ReadAloud.stop(this)
        if (isAutoPage) {
            autoPageStop()
        } else {
            readView.autoPager.start()
            readMenuViewModel.setAutoPage(true)
            screenTimeOut = -1L
            screenOffTimerStart()
        }
    }

    override fun autoPageStop() {
        if (isAutoPage) {
            readView.autoPager.stop()
            readMenuViewModel.setAutoPage(false)
            dismissDialogFragment<AutoReadDialog>()
            upScreenTimeOut()
        }
    }

    private fun openSourceEditActivity() {
        ReadBook.bookSource?.let {
            sourceEditActivity.launch {
                putExtra("sourceUrl", it.bookSourceUrl)
            }
        }
    }

    private fun openBookInfoActivity() {
        ReadBook.book?.let {
            bookInfoActivity.launch {
                putExtra("name", it.name)
                putExtra("author", it.author)
            }
        }
    }

    /**
     * 替换
     */
    private fun openReplaceRule() {
        replaceActivity.launch(Intent(this, ReplaceRuleActivity::class.java))
    }

    /**
     * 打开目录
     */
    override fun openChapterList() {
        ReadBook.book?.let {
            tocActivity.launch(it.bookUrl)
        }
    }

    /**
     * 打开搜索界面
     */
    override fun openSearchActivity(searchWord: String?) {
        val book = ReadBook.book ?: return
        searchContentActivity.launch {
            putExtra("bookUrl", book.bookUrl)
            putExtra("searchWord", searchWord ?: viewModel.searchContentQuery)
            putExtra("searchResultIndex", viewModel.searchResultIndex)
            viewModel.searchResultList?.first()?.let {
                if (it.query == viewModel.searchContentQuery) {
                    IntentData.put("searchResultList", viewModel.searchResultList)
                }
            }
        }
    }

    /**
     * 禁用书源
     */
    private fun disableSource() {
        viewModel.disableSource()
    }

    /**
     * 显示阅读样式配置（「界面」页）。
     *
     * 非私有：「信息」页关闭后要走这里把界面页弹回来，见 [TipConfigDialog.onDismiss]。
     */
    fun showReadStyle() {
        showDialogFragment<ReadStyleDialog>()
    }

    /**
     * 显示「信息」配置页。与界面页互斥：由 [ReadStyleDialog] 关掉自己后再调用。
     */
    fun showTipConfig() {
        showDialogFragment<TipConfigDialog>()
    }

    /**
     * 显示更多设置。
     *
     * 非私有：从「更多设置」串联到「点击区域设置」后，关闭后者要走这里把来源面板弹回来，
     * 见 [io.legado.app.ui.book.read.config.ClickActionConfigDialog.onDismiss]。
     */
    fun showMoreSetting() {
        showDialogFragment<MoreConfigDialog>()
    }

    override fun showSearchSetting() {
        showDialogFragment<MoreConfigDialog>()
    }

    /**
     * 更新状态栏,导航栏
     */
    override fun upSystemUiVisibility() {
        upSystemUiVisibility(isInMultiWindow, !menuLayoutIsVisible, bottomDialog > 0)
        upNavigationBarColor()
    }

    // 退出全文搜索
    override fun exitSearchMenu() {
        if (isShowingSearchResult) {
            isShowingSearchResult = false
            searchMenu.invalidate()
            searchMenu.invisible()
            ReadBook.clearSearchResult()
            readView.cancelSelect(true)
        }
    }

    /* 恢复到 全文搜索/进度条跳转前的位置 */
    private fun restoreLastBookProcess() {
        if (confirmRestoreProcess == true) {
            ReadBook.restoreLastBookProgress()
        } else if (confirmRestoreProcess == null) {
            // 原先的 noButton 与 onCancelled 做的是同一件事（都清 lastBookProgress +
            // 置 confirmRestoreProcess=false），Compose 侧合并为 onCancel 一处。
            readBookDialog = ReadBookDialogState.RestoreLastProcess(
                title = getString(R.string.draw),
                message = getString(R.string.restore_last_book_process),
                onConfirm = {
                    confirmRestoreProcess = true
                    ReadBook.restoreLastBookProgress() // 恢复启动全文搜索前的进度
                    readBookDialog = null
                },
                onCancel = {
                    ReadBook.lastBookProgress = null
                    confirmRestoreProcess = false
                },
            )
        }
    }

    private fun showLogin() {
        ReadBook.bookSource?.let {
            startActivity<SourceLoginActivity> {
                putExtra("bookType", BookType.text)
            }
        }
    }

    private fun payAction() {
        val book = ReadBook.book ?: return
        if (book.isLocal) return
        val chapter = appDb.bookChapterDao.getChapter(book.bookUrl, ReadBook.durChapterIndex)
        if (chapter == null) {
            toastOnUi("no chapter")
            return
        }
        readBookDialog = ReadBookDialogState.ChapterPay(
            title = getString(R.string.chapter_pay),
            message = chapter.title,
            onConfirm = {
                readBookDialog = null
                Coroutine.async(lifecycleScope) {
                    val source =
                        ReadBook.bookSource ?: throw NoStackTraceException("no book source")
                    val payAction = source.getContentRule().payAction
                    if (payAction.isNullOrBlank()) {
                        throw NoStackTraceException("no pay action")
                    }
                    val java = SourceLoginJsExtensions(this@ReadBookActivity, source, BookType.text)
                    runScriptWithContext {
                        source.evalJS(payAction) {
                            put("java", java)
                            put("book", book)
                            put("chapter", chapter)
                            put("title", chapter.title)
                            put("baseUrl", chapter.url)
                            put("result", null)
                            put("src", null)
                        }.toString()
                    }
                }.onSuccess(IO) {
                    if (it.isAbsUrl()) {
                        startActivity<WebViewActivity> {
                            val bookSource = ReadBook.bookSource
                            putExtra("title", getString(R.string.chapter_pay))
                            putExtra("url", it)
                            putExtra("sourceOrigin", bookSource?.bookSourceUrl)
                            putExtra("sourceName", bookSource?.bookSourceName)
                            putExtra("sourceType", bookSource?.getSourceType())
                        }
                    } else if (it.isTrue()) {
                        // 购买成功后刷新目录
                        ReadBook.book?.let {
                            ReadBook.curTextChapter = null
                            BookHelp.delContent(book, chapter)
                            loadChapterList(book)
                        }
                    }
                }.onError {
                    AppLog.put("执行购买操作出错\n${it.localizedMessage}", it, true)
                }
            },
        )
    }

    /**
     * 执行正文图片 click 脚本。部分单文件 JS 书源在会话缓存缺失时会返回延迟标记，
     * 需再回调 mainJs 的 onImageClick 生成会话并写入缓存，否则弹出的 WebView 轮询不到会话。
     */
    private fun evalImageClick(
        source: BookSource,
        java: SourceLoginJsExtensions,
        book: Book,
        chapter: BookChapter,
        click: String,
        src: String,
        coroutineContext: CoroutineContext,
    ): Any? {
        val result = source.evalJS(click) {
            put("java", java)
            put("book", book)
            put("chapter", chapter)
            put("result", src)
        }
        if (result?.toString() == MAIN_JS_IMAGE_CLICK_DEFERRED &&
            !source.mainJs.isNullOrBlank()
        ) {
            val handled = JsSourceEngine(source, coroutineContext).callFunctionIfExists(
                "onImageClick",
                listOf(
                    "click" to click,
                    "result" to src,
                    "book" to book,
                    "chapter" to chapter,
                    "uiJava" to java,
                ),
            ).isTrue()
            if (!handled) {
                throw NoStackTraceException("单文件JS源未处理延迟图片点击")
            }
        }
        return result
    }

    /**
     * 点击图片
     */
    override fun oldClickImg(src: String): Boolean {
        val urlMatcher = paramPattern.matcher(src)
        if (urlMatcher.find()) {
            val urlOptionStr = src.substring(urlMatcher.end())
            val urlOptionMap = GSON.fromJsonObject<Map<String, String>>(urlOptionStr).getOrNull()
            val click = urlOptionMap?.get("click")
            if (click != null) {
                Coroutine.async(lifecycleScope, IO) {
                    val source = ReadBook.bookSource ?: return@async
                    val java = SourceLoginJsExtensions(this@ReadBookActivity, source, BookType.text)
                    val book = ReadBook.book ?: return@async
                    val chapter = appDb.bookChapterDao.getChapter(book.bookUrl, ReadBook.durChapterIndex) ?: throw Exception("no find chapter")
                    runScriptWithContext {
                        evalImageClick(source, java, book, chapter, click, src, coroutineContext)
                    }
                }.onError {
                    AppLog.put("执行图片链接click键值出错\n${it.localizedMessage}", it, true)
                }
                return true
            }
            val jsStr = urlOptionMap?.get("js") ?: return false
            Coroutine.async(lifecycleScope, IO) {
                val source = ReadBook.bookSource ?: return@async
                val book = ReadBook.book ?: return@async
                val chapter = appDb.bookChapterDao.getChapter(book.bookUrl, ReadBook.durChapterIndex) ?: throw Exception("no find chapter")
                val urlNoOption = src.take(urlMatcher.start())
                AnalyzeRule(book, source).apply {
                    setCoroutineContext(coroutineContext)
                    setBaseUrl(chapter.url)
                    setChapter(chapter)
                    evalJS(jsStr, urlNoOption)
                }
            }.onError {
                AppLog.put("执行图片链接js键值出错\n${it.localizedMessage}", it, true)
            }
            return true
        }
        return false
    }

    override fun clickImg(click: String, src: String) {
        Coroutine.async(lifecycleScope, IO) {
            val source = ReadBook.bookSource ?: return@async
            val java = SourceLoginJsExtensions(this@ReadBookActivity, source, BookType.text)
            val book = ReadBook.book ?: return@async
            val chapter = appDb.bookChapterDao.getChapter(book.bookUrl, ReadBook.durChapterIndex) ?: throw Exception("no find chapter")
            runScriptWithContext {
                evalImageClick(source, java, book, chapter, click, src, coroutineContext)
            }
        }.onError {
            AppLog.put("执行图片链接click键值出错\n${it.localizedMessage}", it, true)
        }
    }

    /**
     * 朗读按钮
     */
    fun onClickReadAloud() {
        if (AppConfig.readAloudFloatingUi) {
            toggleReadAloud(launchUi = false, allowPauseWhenRunning = false)
        } else {
            toggleReadAloud(launchUi = false, allowPauseWhenRunning = false)
            showReadAloudDialog()
        }
    }

    private fun toggleReadAloud(launchUi: Boolean, allowPauseWhenRunning: Boolean) {
        autoPageStop()
        // 重置朗读返回键计数（当用户主动操作朗读时）
        readAloudBackPressedOnce = false
        when {
            !BaseReadAloudService.isRun -> {
                ReadAloud.upReadAloudClass()
                val scrollPageAnim = ReadBook.pageAnim() == 3
                if (scrollPageAnim) {
                    val pos = readView.getReadAloudPos()
                    if (pos != null) {
                        val (index, line) = pos
                        if (ReadBook.durChapterIndex != index) {
                            ReadBook.openChapter(index, line.chapterPosition, false) {
                                ReadBook.readAloud(startPos = line.pagePosition)
                                if (launchUi) openReadAloudActivity()
                            }
                        } else {
                            ReadBook.durChapterPos = line.chapterPosition
                            ReadBook.readAloud(startPos = line.pagePosition)
                            if (launchUi) openReadAloudActivity()
                        }
                    } else {
                        ReadBook.readAloud()
                        if (launchUi) openReadAloudActivity()
                    }
                } else {
                    ReadBook.readAloud()
                    if (launchUi) openReadAloudActivity()
                }
            }

            BaseReadAloudService.pause -> {
                val scrollPageAnim = ReadBook.pageAnim() == 3
                if (scrollPageAnim && pageChanged) {
                    pageChanged = false
                    val pos = readView.getReadAloudPos()
                    if (pos != null) {
                        val (index, line) = pos
                        if (ReadBook.durChapterIndex != index) {
                            ReadBook.openChapter(index, line.chapterPosition, false) {
                                ReadBook.readAloud(startPos = line.pagePosition)
                                if (launchUi) openReadAloudActivity()
                            }
                        } else {
                            ReadBook.durChapterPos = line.chapterPosition
                            ReadBook.readAloud(startPos = line.pagePosition)
                            if (launchUi) openReadAloudActivity()
                        }
                    } else {
                        ReadBook.readAloud()
                        if (launchUi) openReadAloudActivity()
                    }
                } else if (BaseReadAloudService.hasPendingChapterSwitch()) {
                    ReadBook.readAloud()
                    if (launchUi) openReadAloudActivity()
                } else {
                    ReadAloud.resume(this)
                    if (launchUi) openReadAloudActivity()
                }
            }

            else -> {
                if (launchUi) {
                    openReadAloudActivity()
                } else if (allowPauseWhenRunning) {
                    ReadAloud.pause(this)
                } else {
                    refreshReadAloudMiniBar()
                }
            }
        }
    }

    private fun openReadAloudActivity() {
        startActivity<ReadAloudActivity>()
    }

    override fun readAloudMiniBarBottomMarginDp(): Int = 124

    override fun defaultReadAloudMiniBarColor(): Int = backgroundColor

    override fun lockReadAloudMiniBarPosition(): Boolean = false

    override fun onReadAloudMiniBarClick() {
        if (isCurrentBookReadAloudBook()) {
            openReadAloudActivity()
        } else {
            super.onReadAloudMiniBarClick()
        }
    }

    override fun onReadAloudMiniBarLongClick(): Boolean {
        showReadAloudDialog()
        return true
    }

    private fun showHelp() {
        showHelp("readMenuHelp")
    }

    /**
     * 长按图片
     */
    @SuppressLint("RtlHardcoded")
    override fun onImageLongPress(x: Float, y: Float, src: String) {
        popupAction.setItems(
            listOf(
                SelectItem(getString(R.string.show), "show"),
                SelectItem(getString(R.string.refresh), "refresh"),
                SelectItem(getString(R.string.action_save), "save"),
                SelectItem(getString(R.string.menu), "menu"),
                SelectItem(getString(R.string.select_folder), "selectFolder"),
            ),
        )
        popupAction.onActionClick = {
            when (it) {
                "show" -> showDialogFragment(PhotoDialog(src, isBook = true))
                "refresh" -> viewModel.refreshImage(src)
                "save" -> {
                    val path = ACache.get().getAsString(AppConst.imagePathKey)
                    if (path.isNullOrEmpty()) {
                        selectImageDir.launch {
                            value = src
                        }
                    } else {
                        viewModel.saveImage(src, path.toUri())
                    }
                }

                "menu" -> showActionMenu()
                "selectFolder" -> selectImageDir.launch()
            }
            popupAction.dismiss()
        }
        val navigationBarHeight =
            if (!ReadBookConfig.hideNavigationBar && navigationBarGravity == Gravity.BOTTOM) {
                navigationBar.height
            } else {
                0
            }
        popupAction.showAtLocation(
            readView,
            Gravity.BOTTOM or Gravity.LEFT,
            x.toInt(),
            root.height + navigationBarHeight - y.toInt(),
        )
    }

    /**
     * colorSelectDialog
     */
    override fun onColorSelected(dialogId: Int, color: Int) = ReadBookConfig.durConfig.run {
        when (dialogId) {
            TEXT_COLOR -> {
                setCurTextColor(color)
                postEvent(EventBus.UP_CONFIG, arrayListOf(2, 6, 9, 11))
                if (AppConfig.readBarStyleFollowPage) {
                    postEvent(EventBus.UPDATE_READ_ACTION_BAR, true)
                }
            }

            TEXT_ACCENT_COLOR -> {
                setCurTextAccentColor(color)
                postEvent(EventBus.UP_CONFIG, arrayListOf(2, 6, 9, 11))
                if (AppConfig.readBarStyleFollowPage) {
                    postEvent(EventBus.UPDATE_READ_ACTION_BAR, true)
                }
            }

            BG_COLOR -> {
                setCurBg(0, color.argbHexString)
                postEvent(EventBus.UP_CONFIG, arrayListOf(1))
                if (AppConfig.readBarStyleFollowPage) {
                    postEvent(EventBus.UPDATE_READ_ACTION_BAR, true)
                }
            }

            UNDERLINE_COLOR -> {
                setCurUnderlineColor(color)
                postEvent(EventBus.UP_CONFIG, arrayListOf(6, 9, 11))
            }

            TIP_COLOR -> {
                ReadTipConfig.tipColor = color
                postEvent(EventBus.TIP_COLOR, "")
                postEvent(EventBus.UP_CONFIG, arrayListOf(2))
            }

            TIP_DIVIDER_COLOR -> {
                ReadTipConfig.tipDividerColor = color
                postEvent(EventBus.TIP_COLOR, "")
                postEvent(EventBus.UP_CONFIG, arrayListOf(2))
            }
        }
    }

    /**
     * colorSelectDialog
     */
    override fun onDialogDismissed(dialogId: Int) = Unit

    override fun onTocRegexDialogResult(tocRegex: String) {
        ReadBook.book?.let {
            it.tocUrl = tocRegex
            loadChapterList(it)
        }
    }

    private fun sureSyncProgress(progress: BookProgress) {
        readBookDialog = ReadBookDialogState.SyncProgress(
            title = getString(R.string.get_book_progress),
            message = getString(R.string.current_progress_exceeds_cloud),
            confirmText = getString(R.string.confirm),
            onConfirm = {
                ReadBook.setProgress(progress)
                readBookDialog = null
            },
        )
    }

    /* 进度条跳转到指定章节 */
    private fun skipToChapter(index: Int) {
        ReadBook.saveCurrentBookProgress() // 退出章节跳转恢复此时进度
        viewModel.openChapter(index)
    }

    /* 全文搜索跳转 */
    override fun navigateToSearch(searchResult: SearchResult, index: Int) {
        viewModel.searchResultIndex = index
        skipToSearch(searchResult)
    }

    override fun onMenuShow() {
        readView.autoPager.pause()
        if (BaseReadAloudService.isRun) {
            hideReadAloudMiniBar()
        }
        // 底部弹窗（样式/主题等）打开或关闭会改变状态栏背后是阅读背景还是菜单顶栏，
        // 这里同步刷新图标深浅，避免沿用菜单态或旧背景的取色
        upSystemUiVisibility()
    }

    private fun isCurrentBookReadAloudBook(): Boolean = BaseReadAloudService.isActiveBook(ReadBook.book?.bookUrl)

    override fun onMenuHide() {
        readView.autoPager.resume()
        if (BaseReadAloudService.isRun) {
            refreshReadAloudMiniBar()
        }
        upSystemUiVisibility()
    }

    /**
     * 阅读菜单事件。
     *
     * `ReadMenuViewModel` 不持有 View，需要开界面、弹窗、改窗口亮度、切系统栏时都抛到这里；
     * 菜单自身的状态与数据（章节信息、进度、亮度配置、菜单条目）已在 ViewModel 里处理完。
     */
    private fun handleReadMenuEvent(event: ReadMenuEvent) {
        when (event) {
            ReadMenuEvent.MenuShown -> {
                readMenu.visible()
                onMenuShow()
                upSystemUiVisibility()
            }

            ReadMenuEvent.MenuHidden -> {
                readMenu.invisible()
                onMenuHide()
                upSystemUiVisibility()
            }

            is ReadMenuEvent.ApplyBrightness -> setScreenBrightness(event.value)

            // 顶栏返回箭头：与系统返回键同一套处理（搜索面板 / 自动翻页 / 朗读 / 退出阅读页）
            ReadMenuEvent.Back -> onBackPressedDispatcher.onBackPressed()

            ReadMenuEvent.OpenBookInfo -> openBookInfoActivity()

            ReadMenuEvent.OpenChapterLink -> openChapterLink()

            ReadMenuEvent.LongClickChapterLink -> onChapterLinkLongClick()

            is ReadMenuEvent.CustomButton -> openCustomButton(event.longClick)

            is ReadMenuEvent.MenuItemAction -> {
                handleReadMenuAction(event.itemId)
                readMenuViewModel.refresh()
            }

            ReadMenuEvent.OpenChapterList -> openChapterList()

            ReadMenuEvent.ToggleReadAloud -> onClickReadAloud()

            ReadMenuEvent.ShowReadAloudSetting -> showReadAloudDialog()

            ReadMenuEvent.OpenReadStyle -> showReadStyle()

            ReadMenuEvent.OpenMoreSetting -> showMoreSetting()

            ReadMenuEvent.OpenSearch -> openSearchActivity(null)

            ReadMenuEvent.AutoPage -> autoPage()

            ReadMenuEvent.OpenReplaceRule -> openReplaceRule()

            ReadMenuEvent.ShowHelp -> showHelp()

            is ReadMenuEvent.ConfirmSkipChapter -> confirmSkipChapter(event.index)

            is ReadMenuEvent.SkipToChapter -> skipToChapter(event.index)
        }
    }

    /** 跳章确认：业务标记（`confirmSkipToChapter`）在 ViewModel，这里只负责弹窗 */
    private fun confirmSkipChapter(index: Int) {
        readBookDialog = ReadBookDialogState.SkipChapter(
            title = getString(R.string.confirm_skip_chapter),
            message = getString(R.string.confirm_skip_chapter_message),
            onConfirm = {
                readMenuViewModel.confirmSkipToChapter(index)
                readBookDialog = null
            },
            onCancel = { readMenuViewModel.cancelSkipToChapter() },
        )
    }

    private fun openChapterLink() {
        if (ReadBook.isLocalBook) {
            openLocalBookWithChapterClip()
            return
        }
        val chapterUrl = ReadBook.curTextChapter?.chapter?.getAbsoluteURL() ?: return
        if (AppConfig.readUrlInBrowser) {
            openUrl(chapterUrl.substringBefore(",{"))
        } else {
            startActivity<WebViewActivity> {
                val bookSource = ReadBook.bookSource
                putExtra("title", ReadBook.curTextChapter?.title)
                putExtra("url", chapterUrl)
                putExtra("sourceOrigin", bookSource?.bookSourceUrl)
                putExtra("sourceName", bookSource?.bookSourceName)
                putExtra("sourceType", bookSource?.getSourceType())
            }
        }
    }

    private fun onChapterLinkLongClick() {
        if (ReadBook.isLocalBook) {
            ReadBook.book?.let { sendToClip(it.bookUrl) }
            return
        }
        readBookDialog = ReadBookDialogState.OpenChapterLinkInBrowser(
            title = getString(R.string.open_fun),
            message = getString(R.string.use_browser_open),
            onConfirm = {
                AppConfig.readUrlInBrowser = true
                readBookDialog = null
            },
            onCancel = { AppConfig.readUrlInBrowser = false },
        )
    }

    /**
     * 本地书：调起系统应用打开文件，并后台查询当前章节名复制到剪贴板
     */
    private fun openLocalBookWithChapterClip() {
        val book = ReadBook.book ?: return
        runCatching {
            openFileUri(Uri.parse(book.bookUrl))
        }.onFailure {
            toastOnUi("打开文件失败: ${it.localizedMessage}")
        }
        Coroutine.async(lifecycleScope) {
            val chapter = appDb.bookChapterDao.getChapter(book.bookUrl, ReadBook.durChapterIndex)
            runOnUiThread {
                if (chapter != null && chapter.title.isNotBlank()) {
                    sendToClip(chapter.title)
                } else {
                    toastOnUi("章节名获取失败，请尝试不同的目录规则")
                }
            }
        }
    }

    private fun openCustomButton(longClick: Boolean) {
        val book = ReadBook.book ?: return
        val chapter = appDb.bookChapterDao.getChapter(book.bookUrl, ReadBook.durChapterIndex)
        SourceCallBack.callBackBtn(
            this,
            if (longClick) {
                SourceCallBack.LONG_CLICK_CUSTOM_BUTTON
            } else {
                SourceCallBack.CLICK_CUSTOM_BUTTON
            },
            ReadBook.bookSource,
            book,
            chapter,
            BookType.text,
        )
    }

    private var brightnessObserver: ContentObserver? = null

    /**
     * 设置窗口亮度（0..255）。
     *
     * 亮度值本身由 ViewModel 管，窗口属性只有宿主能改，所以走 [ReadMenuEvent.ApplyBrightness]。
     */
    private fun setScreenBrightness(value: Float) {
        fun applyToWindow(value: Float) {
            val params = window.attributes
            params.screenBrightness = value
            window.attributes = params
        }
        val autoBrightness = BRIGHTNESS_OVERRIDE_NONE
        val followSystem = getPrefBoolean("brightnessAuto", true) ||
            !getPrefBoolean(PreferKey.showBrightnessView, true)
        if (followSystem || value == autoBrightness) {
            applyToWindow(autoBrightness)
            return
        }
        val brightness = if (value < 1f) 0.004f else value / 255f
        // 拉满且系统亮度也拉满：先把窗口交还给系统，等用户在系统里调暗了再接管
        val isSunMax = brightness == 1f && getCurrentBrightness() == 255
        if (!isSunMax) {
            applyToWindow(brightness)
            return
        }
        brightnessObserver = object : ContentObserver(buildMainHandler()) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                super.onChange(selfChange, uri)
                if (brightnessObserver == null) return
                if (uri == Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS)) {
                    val sysBrightness = getCurrentBrightness()
                    when {
                        sysBrightness < 200 -> {
                            applyToWindow(brightness)
                            brightnessObserver?.let { contentResolver.unregisterContentObserver(it) }
                            brightnessObserver = null
                        }

                        sysBrightness < 255 -> applyToWindow(brightness)

                        else -> applyToWindow(autoBrightness)
                    }
                }
            }
        }
        contentResolver.registerContentObserver(
            Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS),
            false,
            brightnessObserver!!,
        )
        applyToWindow(autoBrightness)
    }

    private fun getCurrentBrightness(): Int = try {
        Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS)
    } catch (_: Settings.SettingNotFoundException) {
        -1
    }

    override fun onLayoutPageCompleted(index: Int, page: TextPage) {
        upSeekBarThrottle.invoke()
        readView.onLayoutPageCompleted(index, page)
    }

    /* 全文搜索跳转 */
    private fun skipToSearch(searchResult: SearchResult) {
        if (searchResult.chapterIndex != ReadBook.durChapterIndex) {
            viewModel.openChapter(searchResult.chapterIndex) {
                jumpToPosition(searchResult)
            }
        } else {
            jumpToPosition(searchResult)
        }
    }

    private fun jumpToPosition(searchResult: SearchResult) {
        val curTextChapter = ReadBook.curTextChapter ?: return
        searchMenu.updateSearchInfo()
        val searchResultPositions =
            viewModel.searchResultPositions(curTextChapter, searchResult)
        val (pageIndex, lineIndex, charIndex, addLine, charIndex2) = searchResultPositions
        ReadBook.skipToPage(pageIndex) {
            isSelectingSearchResult = true
            readView.curPage.selectStartMoveIndex(0, lineIndex, charIndex)
            when (addLine) {
                0 -> readView.curPage.selectEndMoveIndex(
                    0,
                    lineIndex,
                    charIndex + searchResultPositions[5] - 1,
                )

                1 -> readView.curPage.selectEndMoveIndex(
                    0,
                    lineIndex + 1,
                    charIndex2,
                )
                // consider change page, jump to scroll position
                -1 -> readView.curPage.selectEndMoveIndex(1, 0, charIndex2)
            }
            readView.isTextSelected = true
            isSelectingSearchResult = false
        }
    }

    override fun addBookmark() {
        val book = ReadBook.book
        val page = ReadBook.curTextChapter?.getPage(ReadBook.durPageIndex)
        if (book != null && page != null) {
            val bookmark = book.createBookMark().apply {
                chapterIndex = ReadBook.durChapterIndex
                chapterPos = ReadBook.durChapterPos
                chapterName = page.title
                bookText = page.text.trim()
            }
            showDialogFragment(BookmarkDialog(bookmark))
        }
    }

    override fun changeReplaceRuleState() {
        ReadBook.book?.let {
            it.setUseReplaceRule(!it.getUseReplaceRule())
            ReadBook.saveRead()
            viewModel.replaceRuleChanged()
        }
    }

    private fun startBackupJob() {
        backupJob?.cancel()
        backupJob = lifecycleScope.launch(IO) {
            delay(300000)
            ReadBook.book?.let {
                AppWebDav.uploadBookProgress(it)
                ensureActive()
                it.update()
                Backup.autoBack(this@ReadBookActivity)
            }
        }
    }

    override fun sureNewProgress(progress: BookProgress) {
        readBookDialog = ReadBookDialogState.SyncProgress(
            title = getString(R.string.get_book_progress),
            message = getString(R.string.cloud_progress_exceeds_current),
            confirmText = getString(R.string.confirm),
            onConfirm = {
                ReadBook.setProgress(progress)
                readBookDialog = null
            },
        )
    }

    override fun finish() {
        val book = ReadBook.book ?: return super.finish()
        if (ReadBook.inBookshelf) {
            callBackBookEnd()
            return super.finish()
        }
        if (!AppConfig.showAddToShelfAlert) {
            callBackBookEnd()
            viewModel.removeFromBookshelf { super.finish() }
        } else {
            readBookDialog = ReadBookDialogState.AddToBookshelf(
                title = getString(R.string.add_to_bookshelf),
                message = getString(R.string.check_add_bookshelf, book.name),
                onConfirm = {
                    ReadBook.book?.removeType(BookType.notShelf)
                    ReadBook.book?.save()
                    SourceCallBack.callBackBook(SourceCallBack.ADD_BOOK_SHELF, ReadBook.bookSource, ReadBook.book)
                    ReadBook.inBookshelf = true
                    setResult(RESULT_OK)
                    readBookDialog = null
                },
                onCancel = {
                    callBackBookEnd()
                    viewModel.removeFromBookshelf { super.finish() }
                },
            )
        }
    }

    private fun callBackBookEnd() {
        SourceCallBack.callBackBook(SourceCallBack.END_READ, ReadBook.bookSource, ReadBook.book, ReadBook.curTextChapter?.chapter)
    }

    override fun onDestroy() {
        super.onDestroy()
        brightnessObserver?.let {
            contentResolver.unregisterContentObserver(it)
            brightnessObserver = null
        }
        shareNotePreviewOverlay?.dismiss()
        shareNotePreviewOverlay = null
        tts?.clearTts()
        dismissTextActionMenu()
        popupAction.dismiss()
        webSearchPanel.onDestroy()
        readView.onDestroy()
        // 与 attachCallBack 对称：摘掉宿主引用，避免 ReadView 持有 Activity（onDestroy 之后不再使用）
        readView.detachCallBack(this)
        // 与 attachSelectionHost 对称：摘掉外壳引用，避免页面视图持有已销毁的宿主
        readView.detachSelectionHost(this)
        // 编排层随之置空：它持 readView 与 Host（Host 指向本 Activity），不置空等于延长 Activity 寿命
        readViewController = null
        ReadBook.unregister(this)
        stopAutoShelfTimer(accumulate = false)
        handler.removeCallbacksAndMessages(null) // 清理Handler消息
        if (!ReadBook.inBookshelf && !isChangingConfigurations) {
            viewModel.removeFromBookshelf(null)
        }
        if (!BuildConfig.DEBUG) {
            Backup.autoBack(this)
        }
    }

    override fun observeLiveBus() = run {
        observeEvent<String>(EventBus.TIME_CHANGED) { readView.upTime() }
        observeEvent<Int>(EventBus.BATTERY_CHANGED) { readView.upBattery(it) }
        observeEvent<Boolean>(EventBus.MEDIA_BUTTON) {
            if (it) {
                toggleReadAloud(launchUi = false, allowPauseWhenRunning = true)
            } else {
                ReadBook.readAloud(!BaseReadAloudService.pause)
            }
        }
        // 新 payload：Set<ReadViewChange>，枚举集有类型安全且 when 强制穷尽
        observeEvent<Set<ReadViewChange>>(EventBus.UP_CONFIG_V2) {
            readViewController?.apply(it)
        }
        // 旧 payload：裸 ArrayList<Int>，双 tag 过渡期保留。
        // 生产方全部迁到 UP_CONFIG_V2 后，连同下面这段一起删除。
        observeEvent<ArrayList<Int>>(EventBus.UP_CONFIG) { rawList ->
            val changes = rawList.mapNotNull { value ->
                ReadViewChange.fromRaw(value).also {
                    // 原 when 无 else，未知值静默忽略；这里显式留痕，
                    // 避免「配错了但没人知道」。实测唯一命中的是已废弃的 7。
                    if (it == null) {
                        LogUtils.e(TAG, "UP_CONFIG 收到已废弃或非法的 value: $value")
                    }
                }
            }.toSet()
            readViewController?.apply(changes)
        }
        observeEvent<Int>(EventBus.ALOUD_STATE) {
            // 朗读停止时重置返回键计数
            if (it == Status.STOP) {
                readAloudBackPressedOnce = false
            }
            if (isCurrentBookReadAloudBook() && (it == Status.STOP || it == Status.PAUSE)) {
                ReadBook.curTextChapter?.let { textChapter ->
                    val page = textChapter.getPageByReadPos(ReadBook.durChapterPos)
                    if (page != null) {
                        page.removePageAloudSpan()
                        readView.upContent(resetPageOffset = false)
                    }
                }
            }
            refreshReadAloudMiniBar()
            // 面板上的播放/暂停图标、剩余时间都来自服务静态字段，事件到了就重拼一次
            if (readAloudPanelVisible) readAloudPanelController.refreshRuntime()
        }
        // 定时进度（含时间定时的每分钟 tick）：旧 ReadAloudDialog 直接回写 SeekBar
        observeEvent<Int>(EventBus.READ_ALOUD_DS) { readAloudPanelController.onTimerTick(it) }
        observeEventSticky<Int>(EventBus.TTS_PROGRESS) {
            lifecycleScope.launch(IO) {
                if (BaseReadAloudService.isPlay() && isCurrentBookReadAloudBook()) {
                    syncReadAloudProgress(allowChapterMismatch = false)
                }
            }
            refreshReadAloudMiniBar()
        }
        observeEvent<Boolean>(PreferKey.keepLight) {
            upScreenTimeOut()
        }
        observeEvent<Boolean>(PreferKey.textSelectAble) {
            readView.curPage.upSelectAble(it)
        }
        observeEvent<String>(PreferKey.showBrightnessView) {
            readMenuViewModel.syncBrightness()
        }
        observeEvent<List<SearchResult>>(EventBus.SEARCH_RESULT) {
            viewModel.searchResultList = it
        }
        observeEvent<Boolean>(EventBus.UPDATE_READ_ACTION_BAR) {
            readMenuViewModel.reset()
        }
        observeEvent<Boolean>(EventBus.SHOW_READ_MENU) {
            showActionMenu()
        }
        observeEvent<Boolean>(EventBus.UP_SEEK_BAR) {
            readMenuViewModel.syncSeekBar()
        }
        observeEvent<Boolean>(EventBus.REFRESH_BOOK_CONTENT) {
            // 书源js函数触发刷新
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                ReadBook.book?.let {
                    ReadBook.curTextChapter = null
                    readView.upContent()
                    viewModel.refreshContentDur(it)
                }
            }
        }
        observeEvent<Boolean>(EventBus.REFRESH_BOOK_TOC) {
            // 书源js函数触发刷新
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                ReadBook.book?.let {
                    loadChapterList(it)
                }
            }
        }
    }

    private fun upScreenTimeOut() {
        val keepLightPrefer = getPrefString(PreferKey.keepLight)?.toInt() ?: 0
        screenTimeOut = keepLightPrefer * 1000L
        screenOffTimerStart()
    }

    /**
     * 重置黑屏时间
     */
    override fun screenOffTimerStart() {
        handler.post {
            if (screenTimeOut < 0) {
                keepScreenOn(true)
                return@post
            }
            val t = screenTimeOut - sysScreenOffTime
            if (t > 0) {
                keepScreenOn(true)
                handler.removeCallbacks(screenOffRunnable)
                handler.postDelayed(screenOffRunnable, screenTimeOut)
            } else {
                keepScreenOn(false)
            }
        }
    }

    companion object {
        const val RESULT_DELETED = 100
        private const val MAIN_JS_IMAGE_CLICK_DEFERRED =
            "__legado_main_js_image_click_deferred__"
        private const val TAG = "ReadBookActivity"
        private val shareNoteProgressPercentRegex = Regex("""(\d+(?:[,.]\d+)?)\s*%""")
    }
}
