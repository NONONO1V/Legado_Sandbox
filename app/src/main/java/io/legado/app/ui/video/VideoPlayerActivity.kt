package io.legado.app.ui.video

import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.WindowManager
import android.view.textclassifier.TextClassifier
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.addCallback
import androidx.activity.viewModels
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.core.widget.NestedScrollView
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.util.UnstableApi
import com.bumptech.glide.Glide
import com.bumptech.glide.request.RequestOptions
import com.shuyu.gsyvideoplayer.listener.GSYSampleCallBack
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.constant.BookType
import io.legado.app.constant.EventBus
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.RssSource
import io.legado.app.help.GlideImageGetter
import io.legado.app.help.InnerBrowserLinkResolver
import io.legado.app.help.TextViewTagHandler
import io.legado.app.help.WebCacheManager
import io.legado.app.help.book.removeType
import io.legado.app.help.config.AppConfig
import io.legado.app.help.webView.PooledWebView
import io.legado.app.help.webView.Scope
import io.legado.app.help.webView.WebJsExtensions
import io.legado.app.help.webView.WebJsExtensions.Companion.buildUseWebInjection
import io.legado.app.help.webView.WebJsExtensions.Companion.nameCache
import io.legado.app.help.webView.WebJsExtensions.Companion.nameJava
import io.legado.app.help.webView.WebJsExtensions.Companion.nameSource
import io.legado.app.help.webView.WebJsExtensions.Companion.wrapUseWebHtml
import io.legado.app.help.webView.WebViewPool
import io.legado.app.help.webView.WebViewPool.installInlineContentRefitOnTouch
import io.legado.app.help.webView.WebViewPool.prepareForInlineContent
import io.legado.app.help.webView.WebViewPool.scheduleInlineContentFit
import io.legado.app.lib.dialogs.alert
import io.legado.app.model.CacheBook
import io.legado.app.model.SourceCallBack
import io.legado.app.model.VideoPlay
import io.legado.app.service.VideoPlayService
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.ui.association.OnLineImportActivity
import io.legado.app.ui.book.source.edit.BookSourceEditActivity
import io.legado.app.ui.book.toc.TocActivityResult
import io.legado.app.ui.login.SourceLoginActivity
import io.legado.app.ui.rss.favorites.RssFavoritesDialog
import io.legado.app.ui.rss.source.edit.RssSourceEditActivity
import io.legado.app.ui.video.config.SettingsDialog
import io.legado.app.ui.video.player.VideoPlayer
import io.legado.app.ui.widget.dialog.PhotoDialog
import io.legado.app.ui.widget.text.ScrollTextView
import io.legado.app.utils.StartActivityContract
import io.legado.app.utils.dpToPx
import io.legado.app.utils.longSnackbar
import io.legado.app.utils.observeEvent
import io.legado.app.utils.observeEventSticky
import io.legado.app.utils.openUrl
import io.legado.app.utils.sendToClip
import io.legado.app.utils.setHtml
import io.legado.app.utils.setMarkdown
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.toggleSystemBar
import io.noties.markwon.Markwon
import io.noties.markwon.MarkwonConfiguration
import io.noties.markwon.ext.tables.TablePlugin
import io.noties.markwon.html.HtmlPlugin
import io.noties.markwon.image.glide.GlideImagesPlugin
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference

/**
 * 视频播放页。
 *
 * 播放器、简介容器都是**宿主持有的长命 View**：`VideoPlayer` 里是 ExoPlayer、弹幕、
 * 自绘控制条与全屏克隆实例，`ScrollTextView` / 内联 WebView 自带滚动与富文本解析，
 * 两者都没有 Compose 等价物。所以本页只把顶栏、信息区、章节条换成 Compose，
 * 内容层仍是 View——与内置浏览器 [io.legado.app.ui.browser.WebViewActivity]、
 * 订阅文章阅读页同一套路。
 *
 * ## 状态同步
 *
 * `VideoPlay` 是进程级单例，字段是普通可变属性，改了不触发重组。旧版靠「改完字段再
 * 手动 `binding.tvName.text = …`」；现在这些赋值收成一份快照：每次改完调 [refreshState]，
 * 把需要画的字段整体拷进 [VideoPlayerUiState]。
 *
 * ## 播放器高度的来源
 *
 * 旧版直接写 `playerView.layoutParams.height`。进了 Compose 之后 `AndroidView` 会用上一级的约束
 * 覆盖 View 的 `layoutParams`，所以高度必须反过来由状态驱动：
 * 调用 [computePlayerHeight] 算出 dp 写进 [VideoPlayerUiState.playerHeight]。
 */
class VideoPlayerActivity :
    BaseComposeActivity(),
    SettingsDialog.CallBack,
    RssFavoritesDialog.Callback {

    companion object {
        @Volatile
        private var currentInstance: WeakReference<VideoPlayerActivity>? = null
    }

    private val viewModel by viewModels<VideoPlayerViewModel>()

    /**
     * 播放器实例手工构造。
     *
     * 旧版由 `activity_video_player.xml` inflate（`VideoPlayer(context, attrs)`）；
     * 现在没有 XML，走 `VideoPlayer(context)`，gsy 在 `init()` 里按 `getLayoutId()`
     * 自己 inflate 控制条，与带 attrs 构造等价。
     */
    private val playerView: VideoPlayer by lazy { VideoPlayer(this) }

    /** 简介容器（旧布局 `tv_intro_container`）：装 `ScrollTextView` 或内联 WebView */
    private val introContainer: FrameLayout by lazy { FrameLayout(this) }

    /** 简介滚动容器（旧布局 `scroll_view_r`）：`ScrollTextView` 之外的兜底滚动 */
    private val introScrollView: NestedScrollView by lazy {
        NestedScrollView(this).apply {
            addView(
                introContainer,
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ),
            )
        }
    }

    private var state by mutableStateOf(VideoPlayerUiState())

    private var initIntroView = false
    private val introTextView by lazy {
        initIntroView = true
        val inflater = LayoutInflater.from(this)
        val view = inflater.inflate(R.layout.view_book_intro, introContainer, false) as ScrollTextView
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
            view.revealOnFocusHint = false
        }
        view
    }
    private var pooledWebView: PooledWebView? = null
    private val imgAvailableWidth by lazy {
        val textView = introTextView
        textView.width - textView.paddingLeft - textView.paddingRight - 8.dpToPx()
    }
    private var initGetter = false
    private val glideImageGetter by lazy {
        initGetter = true
        GlideImageGetter(
            this,
            introTextView,
            lifecycle,
            imgAvailableWidth,
            VideoPlay.source?.getKey(),
        )
    }

    private val textViewTagHandler by lazy {
        TextViewTagHandler(object : TextViewTagHandler.OnButtonClickListener {
            override fun onButtonClick(name: String, click: String) {
                viewModel.onButtonClick(this@VideoPlayerActivity, "info button $name", click)
            }
        })
    }
    private var isNew = true
    private var isStartingNew = false
    private var isFullScreen = false
    private var orientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED

    // 标记当前实例正被新实例替换，跳过 finish 弹窗和 onDestroy 中的 saveRead
    private var isFinishingDueToReplacement = false

    // 标记当前实例正把播放移交给悬浮窗：此时 VideoPlay 里的静态播放态引用要交给服务消费，
    // 不能在 onDestroy 中清空（否则服务 clonePlayState 拿到 null，小窗无法接管播放）
    private var isHandoffToFloatingWindow = false

    private val bookSourceEditResult =
        registerForActivityResult(StartActivityContract(BookSourceEditActivity::class.java)) {
            if (it.resultCode == RESULT_OK) {
                viewModel.upSource { refreshState() }
            }
        }
    private val rssSourceEditResult =
        registerForActivityResult(StartActivityContract(RssSourceEditActivity::class.java)) {
            if (it.resultCode == RESULT_OK) {
                viewModel.upSource()
            }
        }
    private val tocActivityResult = registerForActivityResult(TocActivityResult()) {
        it?.let {
            if (it[2] as Boolean) {
                VideoPlay.chapterInVolumeIndex = it[0] as Int
                val durChapterPos = it[1] as Int
                VideoPlay.durVolumeIndex = it[3] as Int
                VideoPlay.chapterInVolumeIndex = it[4] as Int
                VideoPlay.upEpisodes()
                VideoPlay.saveRead(durChapterPos)
                refreshState()
                VideoPlay.startPlay(playerView)
            }
        }
    }

    override fun showReadAloudMiniBar(): Boolean = true

    @OptIn(UnstableApi::class)
    override fun onActivityCreated(savedInstanceState: Bundle?) {
        // 改用 standard 启动模式后，新实例创建时自动 finish 旧实例，
        // 避免返回栈中出现多个 VideoPlayerActivity
        currentInstance?.get()?.let { old ->
            old.isFinishingDueToReplacement = true
            old.finish()
        }
        currentInstance = WeakReference(this)
        playerView.enlargeImageRes = R.drawable.ic_fullscreen
        // 首帧就要有高度：旧版由 XML 的 wrap_content 撑开，Compose 版得先给一个 16:9
        state = state.copy(playerHeight = computePlayerHeight(0, 0))
        isNew = intent.getBooleanExtra("isNew", true)
        if (isNew) {
            startNewSession()
        } else {
            VideoPlay.clonePlayState(playerView)
            // 从小窗回到播放页：参数已拷入本实例，断开静态引用，避免持有已销毁的悬浮窗/服务
            VideoPlay.clearPlayState()
            playerView.setSurfaceToPlay()
            playerView.startAfterPrepared()
            state = state.copy(title = VideoPlay.videoTitle.orEmpty())
        }
        setupPlayerView()
        viewModel.upStarMenuData.observe(this) { refreshState() }
        // 静音播放视频toast提示
        if (VideoPlay.mutePlay) {
            toastOnUi(R.string.mute_play_enabled)
        }
        refreshState()
        // 简介区仍是 View（`ScrollTextView` / 内联 WebView），只装配一次；封面 / 书名 / 作者
        // 已进 Compose，由 refreshState 的字段驱动
        VideoPlay.book?.let { showBookIntro(it) }
        onBackPressedDispatcher.addCallback(this) {
            if (isFullScreen) {
                toggleFullScreen()
                return@addCallback
            }
            finish()
        }
    }

    @Composable
    override fun ComposeContent() {
        VideoPlayerScreen(
            state = state,
            actions = actions,
            playerView = playerView,
            introContainer = introScrollView,
        )
    }

    private val actions: VideoPlayerActions by lazy {
        VideoPlayerActions(
            onBack = { finish() },
            onSystemBack = {
                if (isFullScreen) {
                    toggleFullScreen()
                } else {
                    finish()
                }
            },
            onMenuAction = ::onMenuAction,
            onSelectEpisode = ::selectEpisode,
            onSelectVolume = ::selectVolume,
            onOpenToc = {
                VideoPlay.book?.bookUrl?.let { tocActivityResult.launch(it) }
            },
            onQuickJump = ::performQuickJump,
        )
    }

    /**
     * 把 `VideoPlay` 里需要画的字段整体快照进 [state]。
     *
     * `title` 不在这里覆盖：它由 `EventBus.VIDEO_SUB_TITLE` 与启动参数写入，用
     * `VideoPlay.videoTitle` 兜底会把章节名冲掉。
     */
    private fun refreshState() {
        val book = VideoPlay.book
        val source = VideoPlay.source
        state = state.copy(
            hasBook = book != null,
            bookName = book?.name.orEmpty(),
            bookAuthor = book?.getRealAuthor().orEmpty(),
            bookCover = book?.getDisplayCover(),
            bookOrigin = book?.origin,
            bookUrl = book?.bookUrl,
            episodes = VideoPlay.episodes.orEmpty(),
            episodeIndex = VideoPlay.chapterInVolumeIndex,
            volumes = VideoPlay.volumes.toList(),
            volumeIndex = VideoPlay.durVolumeIndex,
            fullScreen = isFullScreen,
            // 快捷跳转只依赖「开关 + 是否全屏」，不要求书籍详情：订阅源视频、直链播放同样显示
            quickJumpVisible = VideoPlay.quickJumpButtonsEnabled && !isFullScreen,
            quickJumpMinutesA = VideoPlay.quickJumpMinutesA,
            quickJumpMinutesB = VideoPlay.quickJumpMinutesB,
            favoriteVisible = VideoPlay.rssStar != null || VideoPlay.rssRecord != null,
            isFavorite = VideoPlay.rssStar != null,
            customButtonVisible = (source as? BookSource)?.customButton == true,
            cacheVisible = book != null,
            loginVisible = !source?.loginUrl.isNullOrBlank(),
        )
    }

    /**
     * 按视频宽高算播放器高度（dp）。
     *
     * 口径与旧版 `setupPlayerView` / `onPrepared` 一致：屏幕宽按比例折算，
     * 高度不超过半屏；尺寸未知时按 16:9。
     */
    private fun computePlayerHeight(videoWidth: Int, videoHeight: Int) = with(resources.displayMetrics) {
        val px = if (videoWidth > 0 && videoHeight > 0) {
            widthPixels * videoHeight / videoWidth
        } else {
            widthPixels * 9 / 16
        }
        val capped = if (px < heightPixels / 2) px else heightPixels / 2
        (capped / density).dp
    }

    /**
     * 初始化新的播放会话：停止旧播放、重置状态、加载新书源数据、开始播放。
     */
    private fun startNewSession() {
        // 标记新会话启动，跳过 onResume 恢复旧视频
        isStartingNew = true
        // 停止上一次的播放并释放媒体，防止 onResume 时旧视频被恢复
        VideoPlay.stopLoading()
        VideoPlay.stopPlayback()
        // 重置可能残留的上一次播放状态，防止旧链接/标题泄漏到新会话
        VideoPlay.singleUrl = false
        VideoPlay.videoUrl = null
        VideoPlay.videoTitle = null
        intent.getStringExtra("videoUrl")?.let {
            VideoPlay.videoUrl = it
            VideoPlay.singleUrl = true
        }
        intent.getStringExtra("videoTitle")?.let {
            state = state.copy(title = it)
            VideoPlay.videoTitle = it
        }
        val sourceKey = intent.getStringExtra("sourceKey")
        val sourceType = intent.getIntExtra("sourceType", 0)
        val bookUrl = intent.getStringExtra("bookUrl")
        val record = intent.getStringExtra("record")
        VideoPlay.inBookshelf = intent.getBooleanExtra("inBookshelf", true)
        if (!VideoPlay.initSource(sourceKey, sourceType, bookUrl, record)) {
            finish()
            return
        }
        VideoPlay.startPlay(playerView)
        VideoPlay.saveRead()
    }

    private fun performQuickJump(minutes: Int) {
        val duration = playerView.getDuration()
        // 直播/时长未知时 duration 为 0 或负数，coerceIn 的区间非法会抛异常，直接不跳转
        if (duration <= 0) return
        val currentPosition = playerView.getCurrentPositionWhenPlaying()
        val jumpMs = minutes * 60 * 1000L
        val newPosition = (currentPosition + jumpMs).coerceIn(0L, duration.toLong())
        playerView.seekTo(newPosition)
    }

    /**
     * 选中章节（旧版 `ChapterAdapter` 的点击回调）。
     *
     * 列表选中态由 [VideoPlayerUiState.episodeIndex] 驱动，不再需要适配器里那对
     * `notifyItemChanged`。
     */
    private fun selectEpisode(index: Int) {
        if (index == VideoPlay.chapterInVolumeIndex) return
        VideoPlay.chapterInVolumeIndex = index
        VideoPlay.saveRead(0)
        refreshState()
        VideoPlay.startPlay(playerView)
    }

    /**
     * 选中卷（旧版 `ChapterAdapter` 的卷点击回调）。
     *
     * 换卷后章节列表整体换掉，`chapterInVolumeIndex` 归零。
     */
    private fun selectVolume(index: Int) {
        if (index == VideoPlay.durVolumeIndex) return
        VideoPlay.durVolumeIndex = index
        VideoPlay.chapterInVolumeIndex = 0
        VideoPlay.upEpisodes()
        VideoPlay.saveRead(0)
        refreshState()
        VideoPlay.startPlay(playerView)
    }

    inner class CustomWebViewClient(
        private val source: io.legado.app.data.entities.BaseSource?,
    ) : WebViewClient() {
        private val jsStr = buildUseWebInjection(source)
        override fun shouldOverrideUrlLoading(
            view: WebView?,
            request: WebResourceRequest?,
        ): Boolean {
            request?.let {
                val uri = it.url
                return when (uri.scheme) {
                    "http", "https" -> false
                    "legado", "yuedu" -> {
                        startActivity<OnLineImportActivity> {
                            data = uri
                        }
                        true
                    }

                    else -> {
                        // 旧版在这个位置用的是 binding.root，Compose 页没有根 View 了，
                        // 用窗口的 decorView 承载 Snackbar 即可
                        window.decorView.longSnackbar(R.string.jump_to_another_app, R.string.confirm) {
                            openUrl(uri)
                        }
                        true
                    }
                }
            }
            return true
        }
        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
            super.onPageStarted(view, url, favicon)
            view?.evaluateJavascript(jsStr, null)
        }
        override fun onPageFinished(view: WebView?, url: String?) {
            super.onPageFinished(view, url)
            view?.let {
                scheduleInlineContentFit(it, afterLayout = {
                    introContainer.requestLayout()
                })
            }
        }
    }

    private fun showBookIntro(book: Book) {
        val intro = book.getDisplayIntro()
        if (intro?.startsWith("<useweb>") == true) {
            val lastIndex = intro.lastIndexOf("<")
            if (lastIndex < 8) {
                introTextView.text = intro
                return
            }
            val rawHtml = intro.substring(8, lastIndex)
            val source = VideoPlay.source
            // wrapUseWebHtml 会同步拼装 jsLib，URL 未命中缓存时内部 runBlocking 会阻塞主线程
            // 先切 IO 拼装，完成后回主线程做 WebView 装配 + loadDataWithBaseURL
            lifecycleScope.launch {
                val html = withContext(IO) { wrapUseWebHtml(rawHtml, source) }
                bindUseWebIntro(html, source)
            }
            return
        }
        if (!initIntroView || pooledWebView != null) {
            destroyWeb()
            introContainer.removeAllViews()
            introContainer.addView(introTextView)
        }
        if (intro.isNullOrBlank()) {
            return
        }
        val tvIntro = introTextView
        if (intro.startsWith("<usehtml>")) {
            val lastIndex = intro.lastIndexOf("<")
            if (lastIndex < 9) {
                tvIntro.text = intro
                return
            }
            val html = intro.substring(9, lastIndex)
            tvIntro.setHtml(
                html,
                glideImageGetter,
                textViewTagHandler,
                imgOnLongClickListener = {
                    showDialogFragment(PhotoDialog(it, VideoPlay.source?.getKey()))
                },
                imgOnClickListener = {
                    viewModel.onButtonClick(this@VideoPlayerActivity, "info image", it)
                },
            )
        } else if (intro.startsWith("<md>")) {
            val lastIndex = intro.lastIndexOf("<")
            if (lastIndex < 4) {
                tvIntro.text = intro
                return
            }
            val mark = intro.substring(4, lastIndex)
            lifecycleScope.launch {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    tvIntro.setTextClassifier(TextClassifier.NO_OP)
                }
                val context = this@VideoPlayerActivity
                val markwon: Markwon
                val markdown = withContext(IO) {
                    markwon = Markwon.builder(context)
                        .usePlugin(object : io.noties.markwon.AbstractMarkwonPlugin() {
                            override fun configureConfiguration(builder: MarkwonConfiguration.Builder) {
                                builder.linkResolver(InnerBrowserLinkResolver)
                            }
                        })
                        .usePlugin(
                            GlideImagesPlugin.create(
                                Glide.with(context)
                                    .applyDefaultRequestOptions(
                                        RequestOptions()
                                            .override(imgAvailableWidth)
                                            .encodeQuality(88),
                                    ),
                            ),
                        )
                        .usePlugin(HtmlPlugin.create())
                        .usePlugin(TablePlugin.create(context))
                        .build()
                    markwon.toMarkdown(mark)
                }
                tvIntro.setMarkdown(
                    markwon,
                    markdown,
                    imgOnLongClickListener = { source ->
                        showDialogFragment(PhotoDialog(source, VideoPlay.source?.getKey()))
                    },
                )
            }
        } else {
            tvIntro.text = intro
        }
    }

    /**
     * 主线程执行 useweb 简介的 WebView 装配与内容加载。
     *
     * 前置假设：html 已在 IO 线程拼装完成（参考 [showBookIntro] 的 <useweb> 分支），
     * 本方法内不再触碰 SharedJsScope 相关同步接口。
     */
    private fun bindUseWebIntro(html: String, source: io.legado.app.data.entities.BaseSource?) {
        val pooledWebView = this.pooledWebView ?: let {
            val pooledWebView = WebViewPool.acquire(this, Scope.INLINE)
            val webView = pooledWebView.realWebView
            webView.onResume()
            prepareForInlineContent(webView)
            installInlineContentRefitOnTouch(webView) {
                introContainer.requestLayout()
            }
            webView.webViewClient = CustomWebViewClient(source)
            webView.addJavascriptInterface(WebCacheManager, nameCache)
            source?.let {
                webView.addJavascriptInterface(it, nameSource)
                val webJsExtensions = WebJsExtensions(it, this, webView)
                webView.addJavascriptInterface(webJsExtensions, nameJava)
            }
            pooledWebView
        }
        val webView = pooledWebView.realWebView
        prepareForInlineContent(webView)
        installInlineContentRefitOnTouch(webView) {
            introContainer.requestLayout()
        }
        if (initIntroView || this.pooledWebView == null) {
            initIntroView = false
            this.pooledWebView = pooledWebView
            introContainer.removeAllViews()
            introContainer.addView(webView)
        }
        val bookUrl = VideoPlay.book?.bookUrl
            ?.takeIf { it.startsWith("http", true) }
            ?.substringBefore(",")
        webView.loadDataWithBaseURL(bookUrl, html, "text/html", "utf-8", bookUrl)
    }

    private fun toggleFullScreen() {
        isFullScreen = !isFullScreen
        toggleSystemBar(!isFullScreen)
        if (isFullScreen) {
            orientation = requestedOrientation
            requestedOrientation = if (VideoPlay.isPortraitVideo) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT // 竖屏
            } else {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE // 横屏
            }
            playerView.startWindowFullscreen(this, false, false)
        } else {
            requestedOrientation = orientation
            playerView.postDelayed({
                playerView.backFromFull(this)
            }, if (VideoPlay.isPortraitVideo) 300 else 0)
        }
        // 顶栏 / 信息区 / 章节条的收起与展开由 fullScreen 驱动
        refreshState()
    }

    @Suppress("DEPRECATION")
    @SuppressLint("SwitchIntDef")
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (isFullScreen) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_FORCE_NOT_FULLSCREEN)
            window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            window.addFlags(WindowManager.LayoutParams.FLAG_FORCE_NOT_FULLSCREEN)
            when (newConfig.orientation) {
                Configuration.ORIENTATION_LANDSCAPE -> {
                    if (!VideoPlay.isPortraitVideo) {
                        toggleFullScreen()
                    }
                }
                Configuration.ORIENTATION_PORTRAIT -> {
                    if (VideoPlay.isPortraitVideo) {
                        toggleFullScreen()
                    }
                }
            }
        }
    }

    private fun setupPlayerView() {
        playerView.isNeedOrientationUtils = false // 关闭自带的屏幕方向控制
        // R7：横屏小窗按钮与竖屏标题栏菜单共用同一悬浮窗入口
        playerView.onFloatWindowClick = { startFloatingWindow() }
        playerView.fullscreenButton.setOnClickListener { toggleFullScreen() }
        // 这个监听器会被 gsy 的 cloneParams() 复制到小窗播放器上，而小窗（挂在 Service 上）
        // 比本 Activity 活得久 —— 直接传 lambda 会让小窗强持有已销毁的 Activity。
        // 用弱引用包一层：退到小窗后本 Activity 可被回收，回调自动变 no-op。
        val backFromFull = WeakReference(this)
        playerView.setBackFromFullScreenListener {
            backFromFull.get()?.toggleFullScreen()
        }
        playerView.setVideoAllCallBack(object : GSYSampleCallBack() {
            @SuppressLint("SourceLockedOrientationActivity")
            override fun onPrepared(url: String?, vararg objects: Any?) {
                super.onPrepared(url, *objects)
                playerView.post {
                    val player = playerView.getCurrentPlayer()
                    if (VideoPlay.lockCurScreen && !player.getLockCurScreen()) {
                        player.lockTouchLogic()
                    }
                    // 根据实际视频比例再次调整（旧版写 layoutParams，现在写状态）
                    val videoWidth = playerView.currentVideoWidth
                    val videoHeight = playerView.currentVideoHeight
                    if (videoWidth > 0 && videoHeight > 0) {
                        val aspectRatio = videoHeight.toFloat() / videoWidth.toFloat()
                        val isPortraitVideo = aspectRatio > 1.2
                        VideoPlay.isPortraitVideo = isPortraitVideo
                        if (isFullScreen && isPortraitVideo) {
                            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT // 提前进入了全屏，并且默认横屏了，纠正回来
                            return@post
                        }
                        if (VideoPlay.startFull && VideoPlay.autoPlay && !isFullScreen) {
                            toggleFullScreen()
                            return@post
                        }
                        state = state.copy(
                            playerHeight = computePlayerHeight(videoWidth, videoHeight),
                        )
                    }
                }
            }
        })
    }

    /**
     * 菜单项分发（旧版 `onCompatOptionsItemSelected` 的十支）。
     *
     * 顶栏常驻项与溢出项共用本入口：菜单可见性已由 [VideoPlayerUiState] 决定，
     * 这里不再判断「菜单项存不存在」。
     */
    private fun onMenuAction(action: VideoMenuAction) {
        when (action) {
            VideoMenuAction.CustomButton -> {
                (VideoPlay.source as? BookSource)?.let { source ->
                    VideoPlay.book?.let { book ->
                        SourceCallBack.callBackBtn(
                            this,
                            SourceCallBack.CLICK_CUSTOM_BUTTON,
                            source,
                            book,
                            VideoPlay.chapter,
                            BookType.video,
                        )
                    }
                }
            }

            VideoMenuAction.Favorite -> viewModel.addFavorite {
                VideoPlay.rssStar?.let { showDialogFragment(RssFavoritesDialog(it)) }
            }

            VideoMenuAction.FloatWindow -> startFloatingWindow()

            VideoMenuAction.VideoCache -> showVideoCacheRangeDialog()

            VideoMenuAction.Settings -> showDialogFragment(SettingsDialog(this))

            VideoMenuAction.Login -> VideoPlay.source?.let { s ->
                when (s) {
                    is BookSource -> {
                        startActivity<SourceLoginActivity> {
                            putExtra("bookType", BookType.video)
                        }
                    }
                    is RssSource -> {
                        startActivity<SourceLoginActivity> {
                            putExtra("type", "rssSource")
                            putExtra("key", s.getKey())
                        }
                    }
                }
            }

            VideoMenuAction.CopyUrl -> {
                val url = VideoPlay.videoUrl
                if (url.isNullOrBlank()) {
                    toastOnUi("暂无播放地址")
                    return
                }
                VideoPlay.book?.let {
                    SourceCallBack.callBackBtn(
                        this,
                        SourceCallBack.CLICK_COPY_PLAY_URL,
                        VideoPlay.source as? BookSource,
                        it,
                        VideoPlay.chapter,
                        BookType.video,
                        url,
                    ) {
                        sendToClip(url)
                    }
                }
            }

            VideoMenuAction.OpenOtherPlayer -> {
                val url = VideoPlay.videoUrl
                if (url.isNullOrBlank()) {
                    toastOnUi("暂无播放地址")
                    return
                }
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(url.toUri(), "video/*")
                }
                startActivity(intent)
            }

            VideoMenuAction.EditSource -> VideoPlay.source?.let { s ->
                when (s) {
                    is BookSource -> bookSourceEditResult.launch {
                        putExtra("sourceUrl", s.getKey())
                    }
                    is RssSource -> rssSourceEditResult.launch {
                        putExtra("sourceUrl", s.getKey())
                    }
                }
            }

            VideoMenuAction.Log -> showDialogFragment<AppLogDialog>()
        }
    }

    /**
     * 章节缓存弹窗：弹窗只负责选范围，确认后立刻消失，
     * 所以实际动作放在 Activity 的作用域里做（弹窗自己的协程会被一起取消）。
     */
    private fun showVideoCacheRangeDialog() {
        val book = VideoPlay.book ?: return
        showDialogFragment(
            VideoCacheRangeDialog { start, end ->
                // CacheBook 按 bookUrl 取书，书还没入库（例如没放入书架）时缓存不成立，先查一次目录避免静默失败
                lifecycleScope.launch(IO) {
                    val chapters = appDb.bookChapterDao.getChapterList(book.bookUrl, start - 1, end - 1)
                    if (chapters.isEmpty()) {
                        toastOnUi(R.string.chapter_list_empty)
                    } else {
                        CacheBook.start(this@VideoPlayerActivity, book, start - 1, end - 1)
                        toastOnUi(R.string.download_start)
                    }
                }
            },
        )
    }

    private fun startFloatingWindow() {
        // 接管媒体的是"当前真正在播放"的那个实例：竖屏是 playerView 本身，横屏是全屏克隆实例。
        // 为什么必须是 getCurrentPlayer()：gsy 全屏时把画面克隆到一个新实例上，小屏 playerView
        // 已不是媒体监听者，它的进度/播放态停在进入全屏前（甚至 mHadPlay=false）。
        // 直接保存 playerView 会让小窗克隆到这份陈旧状态 —— 表现为画面冻结在某一帧、按钮显示▶。
        // 为什么两个都要 needDestroy=false：Activity 窗口销毁时，实例的 onSurfaceDestroyed
        // 会走 gsy 的 super 分支把媒体一起释放，小窗随之冻结在最后一帧（横屏特有，竖屏正常）。
        val handingOffPlayer = playerView.getCurrentPlayer()
        VideoPlay.savePlayState(handingOffPlayer)
        playerView.needDestroy = false
        handingOffPlayer.needDestroy = false
        // 启动悬浮窗服务
        val intent = Intent(this, VideoPlayService::class.java).apply {
            putExtra("isNew", false)
        }
        ContextCompat.startForegroundService(this, intent)
        // 注意：光在这里清 playerView（本 Activity 的实例）**并不能**解决小窗那条泄漏。
        // gsy 的 cloneParams() 是在服务侧复制到 FloatingPlayer 上的，泄漏链指向的是
        // FloatingPlayer → mBackFromFullScreenListener，清本 Activity 的实例无效。
        // 真正的两处修复：
        //   1) 下面把监听器包成"弱引用持有 this"，即使被复制过去也不会强引用 Activity；
        //   2) VideoPlayService.onStartCommand 在 setupPlayerView() 之后对 FloatingPlayer 显式置空。
        playerView.setBackFromFullScreenListener(null)
        playerView.setVideoAllCallBack(null)
        // 标记本次销毁是"移交给小窗"，静态播放态引用要留给服务消费，不能在 onDestroy 里清掉
        isHandoffToFloatingWindow = true
        finish() // 如果在播放器复刻前活动被销毁，会导致状态继承异常（这里服务创建很快，没发现异常）
    }

    override fun observeLiveBus() {
        observeEventSticky<String>(EventBus.VIDEO_SUB_TITLE) {
            state = state.copy(title = it)
        }

        observeEvent<ArrayList<Int>>(EventBus.UP_VIDEO_INFO) {
            it.forEach { value ->
                when (value) {
                    1 -> refreshState()
                }
            }
        }

        observeEvent<Boolean>(EventBus.VIDEO_CONFIG_CHANGED) {
            refreshState()
            // 更新播放器静音状态
            playerView.setMute(VideoPlay.mutePlay)
            // 全屏播放器是 gsy 克隆出来的第二个实例，它内部的快进条要单独刷新
            // （旧版 updateQuickJumpButtonsState 的最后一句话，别漏）
            playerView.getFullWindowPlayer()?.updateQuickJumpButtons()
        }
    }

    override fun finish() {
        if (isFinishingDueToReplacement) {
            // 被新实例替换时直接 finish，不弹窗、不回调
            super.finish()
            return
        }
        val book = VideoPlay.book ?: return super.finish()
        if (VideoPlay.inBookshelf) {
            callBackBookEnd()
            return super.finish()
        }
        if (!AppConfig.showAddToShelfAlert) {
            callBackBookEnd()
            viewModel.removeFromBookshelf {
                super.finish()
            }
        } else {
            alert(title = getString(R.string.add_to_bookshelf)) {
                setMessage(getString(R.string.check_add_bookshelf, book.name))
                okButton {
                    VideoPlay.book?.removeType(BookType.notShelf)
                    VideoPlay.book?.save()
                    VideoPlay.inBookshelf = true
                    setResult(RESULT_OK)
                    super.finish()
                }
                noButton {
                    callBackBookEnd()
                    viewModel.removeFromBookshelf {
                        super.finish()
                    }
                }
            }
        }
    }

    private fun callBackBookEnd() {
        SourceCallBack.callBackBook(SourceCallBack.END_READ, VideoPlay.source as BookSource?, VideoPlay.book, VideoPlay.chapter)
    }

    override fun updateFavorite(title: String?, group: String?) {
        viewModel.updateFavorite(title, group)
    }

    override fun deleteFavorite() {
        viewModel.delFavorite()
    }

    override fun onStart() {
        super.onStart()
        if (initGetter) {
            glideImageGetter.start()
        }
    }

    override fun onStop() {
        super.onStop()
        if (initGetter) {
            glideImageGetter.stop()
        }
    }

    /**
     * 暂停时记录视频阅读时长
     */
    override fun onPause() {
        super.onPause()
        // 移交给小窗时不能暂停：本 Activity 退到后台是为了让悬浮窗接管播放，
        // 无条件 onPause() 会让小窗一接管就是暂停态（画面定格、"▶"按钮），
        // 用户必须先点一下才继续播放。这里只记录阅读时长，不打断播放。
        if (isHandoffToFloatingWindow) {
            VideoPlay.flushReadTime()
            return
        }
        VideoPlay.onPause()
    }

    /**
     * 恢复时标记视频阅读开始
     */
    override fun onResume() {
        super.onResume()
        if (isStartingNew) {
            // 新会话启动时跳过恢复旧视频，新内容加载完成后由 startPlayLogic 自动播放
            isStartingNew = false
            VideoPlay.markReadStart()
            return
        }
        VideoPlay.onResume()
    }

    override fun onDestroy() {
        destroyWeb()
        if (currentInstance?.get() == this) {
            currentInstance = null
        }
        super.onDestroy()
        if (initGetter) {
            glideImageGetter.clear()
        }
        if (!isFinishingDueToReplacement) {
            // 仅跳过操作 VideoPlay 单例的方法（会影响新实例的播放器）
            VideoPlay.saveRead()
            VideoPlay.stopLoading()
        }
        // 移交给小窗时不能释放播放器：媒体要交给悬浮窗继续播。
        // 横屏时 getCurrentPlayer() 返回的恰恰是"正在播放的全屏克隆实例"，
        // 在这里 release() 会把刚移交的媒体释放掉 —— 这正是"横屏进小窗画面冻结在第一帧"的根因
        // （竖屏时服务已先把监听者抢过去，isCurrentMediaListener() 为 false 才侥幸没触发，所以竖屏正常）。
        // 未移交（正常退出/被替换）时才释放，避免资源泄漏。
        if (!isHandoffToFloatingWindow) {
            playerView.getCurrentPlayer().release()
        }
        // 网络状态监听必须无条件注销 —— 与是否移交小窗无关。
        // 横屏会存在两个实例（小屏 + 全屏克隆），全屏那个不一定走 release()，
        // 它的 ConnectivityBroadcastReceiver 会留在 LoadedApk.mReceivers 里，
        // 经 mNetChangeListener → GSYVideoView$3 → this$0 把本 Activity 挂住（LeakCanary 实测的泄漏）。
        // 两个实例都清一遍；该方法幂等，重复调用安全。
        playerView.releaseNetworkStateForGood()
        playerView.peekFullWindowPlayer()?.releaseNetworkStateForGood()
        // 静态播放态引用若仍指向本实例（且本次不是移交给小窗），必须断开：
        // 否则 VideoPlay.sMediaPlayerListener 会长期持有已销毁的 Activity（LeakCanary 报的 APPLICATION LEAK）。
        // 移交给小窗时引用要留给服务 clonePlayState 消费，由服务侧 clone 完成后 clearPlayState()。
        if (!isHandoffToFloatingWindow) {
            VideoPlay.clearPlayState()
        }
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun destroyWeb() {
        pooledWebView?.let { WebViewPool.release(it) }
        pooledWebView = null
    }
}
