package io.legado.app.ui.book.manga

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.PagerSnapHelper
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import io.legado.app.BuildConfig
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.constant.BookType
import io.legado.app.constant.EventBus
import io.legado.app.constant.MangaReadMode
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.BookProgress
import io.legado.app.data.entities.BookSource
import io.legado.app.databinding.DialogDownloadChoiceBinding
import io.legado.app.help.book.isImage
import io.legado.app.help.book.isLocal
import io.legado.app.help.book.removeType
import io.legado.app.help.source.getSourceType
import io.legado.app.help.ConcurrentRateLimiter
import io.legado.app.help.config.AppConfig
import io.legado.app.help.storage.Backup
import io.legado.app.model.CacheBook
import io.legado.app.lib.dialogs.alert
import io.legado.app.model.ReadManga
import io.legado.app.receiver.NetworkChangedListener
import io.legado.app.ui.book.changesource.ChangeBookSourceDialog
import io.legado.app.ui.browser.WebViewActivity
import io.legado.app.ui.book.info.BookInfoActivity
import io.legado.app.ui.book.source.edit.BookSourceEditActivity
import io.legado.app.ui.book.manga.config.MangaColorFilterConfig
import io.legado.app.ui.book.manga.config.MangaColorFilterDialog
import io.legado.app.ui.book.manga.config.MangaEpaperDialog
import io.legado.app.ui.book.manga.config.MangaFooterConfig
import io.legado.app.ui.book.manga.config.MangaFooterSettingDialog
import io.legado.app.ui.book.manga.config.MangaQuickSettingDialog
import io.legado.app.ui.book.manga.entities.BaseMangaPage
import io.legado.app.ui.book.manga.entities.MangaPage
import io.legado.app.ui.book.manga.recyclerview.MangaAdapter
import io.legado.app.ui.book.manga.recyclerview.MangaLayoutManager
import io.legado.app.ui.book.manga.recyclerview.ScrollTimer
import io.legado.app.ui.book.manga.recyclerview.WebtoonFrame
import io.legado.app.ui.book.manga.recyclerview.WebtoonRecyclerView
import io.legado.app.ui.book.read.ReadBookActivity.Companion.RESULT_DELETED
import io.legado.app.ui.book.toc.TocActivityResult
import io.legado.app.ui.widget.number.InputNumberDialog
import io.legado.app.ui.widget.ReaderInfoBarView
import io.legado.app.ui.widget.recycler.LoadMoreView
import io.legado.app.utils.GSON
import io.legado.app.utils.NetworkUtils
import io.legado.app.utils.StartActivityContract
import io.legado.app.utils.canScroll
import io.legado.app.utils.dpToPx
import io.legado.app.utils.fastBinarySearch
import io.legado.app.utils.findCenterViewPosition
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.getCompatColor
import io.legado.app.utils.gone
import io.legado.app.utils.observeEvent
import io.legado.app.utils.openUrl
import io.legado.app.utils.startActivity
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.toggleSystemBar
import io.legado.app.utils.visible
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DecimalFormat
import kotlin.math.ceil

/**
 * 漫画阅读页。
 *
 * 进组合的是「菜单浮层」（[ReadMangaMenuOverlay]）与「加载 / 失败覆盖层」两块；页面的
 * 内容引擎与状态条仍是长命 View，由宿主在 `initContentView()` 里搭成一棵稳定的 View 树
 * 交给 `AndroidView(factory = …)`：
 *
 * - [WebtoonFrame] + [WebtoonRecyclerView]：自带缩放手势、点击分区与惯性滚动的取词引擎，
 *   内部还有 `MangaLayoutManager` 的反向布局与 `PagerSnapHelper` 吸附；
 * - [ReaderInfoBarView]：Canvas 自绘的底部状态条（时间 / 电量 / 页码 / 进度）。
 *
 * 菜单浮层整块换成了 Compose：旧 `MangaMenu` / `view_manga_menu.xml` /
 * `menu/book_manga.xml` 已删，顶栏三图标 + 9 项溢出菜单由 [MangaMenuActions] /
 * [MangaMenuOverflowAction] 分发，勾选与可见性镜像在 [MangaMenuState]。
 */
class ReadMangaActivity :
    BaseComposeActivity(),
    ReadManga.Callback,
    ChangeBookSourceDialog.CallBack,
    MangaColorFilterDialog.Callback,
    ScrollTimer.ScrollCallback,
    MangaEpaperDialog.Callback,
    MangaQuickSettingDialog.Callback {

    private val mLayoutManager by lazy {
        MangaLayoutManager(this)
    }
    private val mAdapter: MangaAdapter by lazy {
        MangaAdapter(this)
    }

    private val mPagerSnapHelper: PagerSnapHelper by lazy {
        PagerSnapHelper()
    }

    /** 图片预取：直接写书籍图片缓存，与页面显示共用同一份数据 */
    private val mImagePrefetcher by lazy {
        MangaImagePrefetcher(lifecycleScope)
    }

    private lateinit var mMangaFooterConfig: MangaFooterConfig
    private val mLabelBuilder by lazy { StringBuilder() }

    /** 菜单键闩（旧 `MangaMenu.canShowMenu`）：首按开菜单，再按开溢出菜单 */
    private var canShowMenu: Boolean = false

    private val networkChangedListener by lazy {
        NetworkChangedListener(this)
    }

    private var justInitData: Boolean = false

    /** 上次的首个可见项位置，用于判断阅读方向（对日漫右开也成立） */
    private var lastFirstVisibleItem = -1

    /** 页面比例缓存当前归属的书 */
    private var ratiosBookUrl: String? = null
    private var syncDialog: AlertDialog? = null
    private val mScrollTimer by lazy {
        ScrollTimer(this, recyclerView, lifecycleScope).apply {
            setSpeed(AppConfig.mangaAutoPageSpeed)
        }
    }
    private var enableAutoScrollPage = false
    private var enableAutoScroll = false
    private val mLinearInterpolator by lazy {
        LinearInterpolator()
    }

    private val loadMoreView by lazy {
        LoadMoreView(this).apply {
            setBackgroundColor(getCompatColor(R.color.book_ant_10))
        }
    }

    // 打开目录返回选择章节返回结果
    private val tocActivity = registerForActivityResult(TocActivityResult()) {
        it?.let {
            viewModel.openChapter(it[0] as Int, it[1] as Int)
        }
    }
    private val bookInfoActivity =
        registerForActivityResult(StartActivityContract(BookInfoActivity::class.java)) {
            if (it.resultCode == RESULT_OK) {
                setResult(RESULT_DELETED)
                super.finish()
            } else {
                ReadManga.loadOrUpContent()
            }
        }
    private val sourceEditActivity =
        registerForActivityResult(StartActivityContract(BookSourceEditActivity::class.java)) {
            ReadManga.book?.let(ReadManga::upWebBook)
            refreshMenuInfo()
        }
    private val viewModel by viewModels<ReadMangaViewModel>()

    /** 覆盖层状态（旧 `fl_loading` / `ll_loading` / `ll_retry` 三个容器的可见性组合） */
    private var state by mutableStateOf(ReadMangaUiState())

    // 长命 View：在 initContentView() 里建成一棵稳定的 View 树，之后只加进组合一次
    private lateinit var contentRoot: FrameLayout
    private lateinit var webtoonFrame: WebtoonFrame
    private lateinit var recyclerView: WebtoonRecyclerView
    private lateinit var infobar: ReaderInfoBarView

    private val loadingViewVisible get() = state.loading
    private val df by lazy {
        DecimalFormat("0.0%")
    }

    /** 菜单浮层动作集：装配一次，ComposeContent 里喂给 [ReadMangaMenuOverlay] */
    private val mangaMenuActions by lazy {
        MangaMenuActions(
            back = { supportFinishAfterTransition() },
            openBookInfo = ::openBookInfoActivity,
            changeSource = {
                closeMenu()
                ReadManga.book?.let {
                    showDialogFragment(ChangeBookSourceDialog(it.name, it.author))
                }
            },
            refresh = {
                state = state.copy(loading = true)
                ReadManga.book?.let { viewModel.refreshContentDur(it) }
            },
            download = ::showDownloadDialog,
            openChapterLink = ::openChapterLink,
            longClickChapterLink = ::confirmReadUrlInBrowser,
            editSource = ::openSourceEditActivity,
            disableSource = ::disableSource,
            skipToPage = ::skipToPage,
            prevChapter = { ReadManga.moveToPrevChapter(true) },
            nextChapter = { ReadManga.moveToNextChapter(true) },
            openChapterList = {
                closeMenu()
                openChapterList()
            },
            toggleAutoPage = {
                closeMenu()
                toggleAutoPage()
            },
            showBrightness = {
                closeMenu()
                showBrightness()
            },
            showSetting = ::showMangaSetting,
            overflowAction = ::handleMenuAction,
            dismiss = ::closeMenu,
            exitFinished = {
                // 旧 menuOutListener.onAnimationEnd：`canShowMenu=false` + 收系统栏
                canShowMenu = false
                upSystemUiVisibility(false)
            },
            setOverflowOpen = { open ->
                state = state.copy(menu = state.menu.copy(overflowOpen = open))
            },
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        upLayoutInDisplayCutoutMode()
        super.onCreate(savedInstanceState)
    }

    @Composable
    override fun ComposeContent() {
        ReadMangaScreen(
            state = state,
            contentRoot = contentRoot,
            actions = mangaMenuActions,
            onRetry = {
                state = state.copy(failed = false)
                ReadManga.loadOrUpContent()
            },
        )
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        initContentView()
        ReadManga.register(this)
        upSystemUiVisibility(false)
        initRecyclerView()
        state = state.copy(showSpinner = !AppConfig.isEInkMode)
        mAdapter.addFooterView { loadMoreView.footerBinding }
        loadMoreView.setOnClickListener {
            if (!loadMoreView.isLoading && ReadManga.hasNextChapter) {
                loadMoreView.startLoad()
                ReadManga.loadOrUpContent()
            }
        }
        loadMoreView.gone()
        mMangaFooterConfig =
            GSON.fromJsonObject<MangaFooterConfig>(AppConfig.mangaFooterConfig).getOrNull()
                ?: MangaFooterConfig()
    }

    /**
     * 搭出 `activity_manga.xml` 原本那棵 View 树。
     *
     * 顺序与层级照搬旧布局：内容引擎铺满、状态条贴底（20dp 高、底距 10dp、左右内边距 10dp、
     * 默认隐藏）、菜单浮层盖在最上面（默认隐藏，由 `runMenuIn` 显示）。加载覆盖层不在
     * 这棵树里——它已进组合，叠在这棵树之上。
     */
    private fun initContentView() {
        webtoonFrame = WebtoonFrame(this)
        recyclerView = WebtoonRecyclerView(this)
        webtoonFrame.addView(
            recyclerView,
            FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT),
        )
        infobar = ReaderInfoBarView(this).apply {
            visibility = View.GONE
            val padding = 10.dpToPx()
            setPadding(padding, 0, padding, 0)
        }
        contentRoot = FrameLayout(this).apply {
            addView(webtoonFrame, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(
                infobar,
                FrameLayout.LayoutParams(MATCH_PARENT, 20.dpToPx()).apply {
                    gravity = Gravity.BOTTOM
                    bottomMargin = 10.dpToPx()
                },
            )
        }
    }

    override fun observeLiveBus() {
        observeEvent<MangaFooterConfig>(EventBus.UP_MANGA_CONFIG) {
            mMangaFooterConfig = it
            val item = mAdapter.getItem(recyclerView.findCenterViewPosition())
            upInfoBar(item)
        }
    }

    private fun initRecyclerView() {
        val mangaColorFilter =
            GSON.fromJsonObject<MangaColorFilterConfig>(AppConfig.mangaColorFilter).getOrNull()
                ?: MangaColorFilterConfig()
        mAdapter.run {
            setMangaImageColorFilter(mangaColorFilter)
            enableMangaEInk(AppConfig.enableMangaEInk, AppConfig.mangaEInkThreshold)
            enableGray(AppConfig.enableMangaGray)
        }
        setHorizontalScroll(MangaReadMode.isHorizontal(AppConfig.mangaReadMode))
        recyclerView.run {
            adapter = mAdapter
            itemAnimator = null
            layoutManager = mLayoutManager
            setHasFixedSize(true)
            // 多留几页在 ViewHolder 缓存里，配合图片内存缓存，回看时不必重新绑定+解码
            setItemViewCacheSize(4)
            setDisableClickScroll(AppConfig.disableClickScroll)
            setDisableMangaScale(AppConfig.disableMangaScale)
            addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                    prefetchByScroll()
                }
            })
            setPreScrollListener { _, _, _, position ->
                if (mAdapter.isNotEmpty()) {
                    val item = mAdapter.getItem(position)
                    if (item is BaseMangaPage) {
                        if (ReadManga.durChapterIndex < item.chapterIndex) {
                            ReadManga.moveToNextChapter()
                        } else if (ReadManga.durChapterIndex > item.chapterIndex) {
                            ReadManga.moveToPrevChapter()
                        } else {
                            ReadManga.durChapterPos = item.index
                            ReadManga.curPageChanged()
                        }
                        if (item is MangaPage) {
                            upMenuSeek(item.index, item.imageCount)
                            refreshMenuInfo()
                            upInfoBar(item)
                        }
                    }
                }
            }
        }
        webtoonFrame.run {
            onTouchMiddle {
                if (!state.menu.visible && !loadingViewVisible) {
                    openMenu()
                }
            }
            onNextPage {
                scrollToNext()
            }
            onPrevPage {
                scrollToPrev()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        viewModel.initData(intent)
    }

    override fun onPostCreate(savedInstanceState: Bundle?) {
        super.onPostCreate(savedInstanceState)
        viewModel.initData(intent)
        justInitData = true
    }

    override fun upContent() {
        lifecycleScope.launch {
            setTitle(ReadManga.book?.name)
            val data = withContext(IO) { ReadManga.mangaContents }
            val pos = data.pos
            val list = data.items
            val curFinish = data.curFinish
            val nextFinish = data.nextFinish
            val bookUrl = ReadManga.book?.bookUrl
            if (bookUrl != null && bookUrl != ratiosBookUrl) {
                // 换书后旧书的页面比例不再有意义，清掉避免脏数据参与平均
                MangaRatios.clear()
                ratiosBookUrl = bookUrl
            }
            mAdapter.submitList(list) {
                if (curFinish) {
                    prefetchFirstScreen(pos)
                }
                if (loadingViewVisible && curFinish) {
                    infobar.isVisible = true
                    upInfoBar(list[pos])
                    mLayoutManager.scrollToPositionWithOffset(pos, 0)
                    state = state.copy(loading = false)
                    loadMoreView.visible()
                    refreshMenuInfo()
                    upMenuSeek(ReadManga.durChapterPos, ReadManga.curMangaChapter!!.imageCount)
                }

                if (curFinish) {
                    if (!ReadManga.hasNextChapter) {
                        loadMoreView.noMore("暂无章节了！")
                    } else if (nextFinish) {
                        loadMoreView.stopLoad()
                    } else {
                        loadMoreView.startLoad()
                    }
                }
            }
        }
    }

    private fun upInfoBar(page: Any?) {
        if (page !is MangaPage) {
            return
        }
        val chapterIndex = page.chapterIndex
        val chapterSize = page.chapterSize
        val chapterPos = page.index
        val imageCount = page.imageCount
        val chapterName = page.mChapterName
        mMangaFooterConfig.run {
            mLabelBuilder.clear()
            infobar.isGone = hideFooter
            infobar.textInfoAlignment = footerOrientation
            infobar.showBattery = !hideBattery

            if (!hideChapterName) {
                mLabelBuilder.append(chapterName).append(" ")
            }

            if (!hidePageNumber) {
                if (!hidePageNumberLabel) {
                    mLabelBuilder.append(getString(R.string.manga_check_page_number))
                }
                mLabelBuilder.append("${chapterPos + 1}/$imageCount").append(" ")
            }

            if (!hideChapter) {
                if (!hideChapterLabel) {
                    mLabelBuilder.append(getString(R.string.manga_check_chapter))
                }
                mLabelBuilder.append("${chapterIndex + 1}/$chapterSize").append(" ")
            }

            if (!hideProgressRatio) {
                if (!hideProgressRatioLabel) {
                    mLabelBuilder.append(getString(R.string.manga_check_progress))
                }
                val percent = if (chapterSize == 0 || imageCount == 0 && chapterIndex == 0) {
                    "0.0%"
                } else if (imageCount == 0) {
                    df.format((chapterIndex + 1.0f) / chapterSize.toDouble())
                } else {
                    var percent =
                        df.format(
                            chapterIndex * 1.0f / chapterSize + 1.0f /
                                chapterSize * (chapterPos + 1) / imageCount.toDouble(),
                        )
                    if (percent == "100.0%" && (chapterIndex + 1 != chapterSize || chapterPos + 1 != imageCount)) {
                        percent = "99.9%"
                    }
                    percent
                }
                mLabelBuilder.append(percent)
            }
        }
        infobar.update(
            if (mLabelBuilder.isEmpty()) "" else mLabelBuilder.toString(),
        )
    }

    override fun onResume() {
        super.onResume()
        ReadManga.markReadStart()
        networkChangedListener.register()
        networkChangedListener.onNetworkChanged = {
            // 当网络是可用状态且无需初始化时同步进度（初始化中已有同步进度逻辑）
            if (AppConfig.syncBookProgressPlus && NetworkUtils.isAvailable() && !justInitData && ReadManga.inBookshelf) {
                ReadManga.syncProgress({ progress -> sureNewProgress(progress) })
            }
        }
        if (enableAutoScrollPage) {
            mScrollTimer.isEnabledPage = true
        }
        if (enableAutoScroll) {
            mScrollTimer.isEnabled = true
        }
    }

    override fun onPause() {
        super.onPause()
        ReadManga.flushReadTime()
        if (ReadManga.inBookshelf) {
            ReadManga.saveRead()
            if (!BuildConfig.DEBUG) {
                if (AppConfig.syncBookProgressPlus) {
                    ReadManga.syncProgress()
                } else {
                    ReadManga.uploadProgress()
                }
            }
        }
        if (!BuildConfig.DEBUG) {
            Backup.autoBack(this)
        }
        ReadManga.cancelPreDownloadTask()
        networkChangedListener.unRegister()
        mScrollTimer.isEnabledPage = false
        mScrollTimer.isEnabled = false
    }

    override fun loadFail(msg: String, retry: Boolean) {
        lifecycleScope.launch {
            if (loadingViewVisible) {
                // 旧版：ll_loading 收起、ll_retry 显示、tv_retry 按 retry 显示、tv_msg 换文案
                state = state.copy(failed = true, retryEnabled = retry, message = msg)
            } else {
                loadMoreView.error(null, "加载失败，点击重试")
            }
        }
    }

    override fun onDestroy() {
        ReadManga.unregister(this)
        // 退出页面时停止预取，避免销毁后仍在下图
        mImagePrefetcher.clear()
        recyclerView.adapter = null
        super.onDestroy()
    }

    override fun onLowMemory() {
        super.onLowMemory()
        Glide.get(this).clearMemory()
    }

    override fun sureNewProgress(progress: BookProgress) {
        syncDialog?.dismiss()
        syncDialog = alert(R.string.get_book_progress) {
            setMessage(R.string.cloud_progress_exceeds_current)
            okButton {
                ReadManga.setProgress(progress)
            }
            noButton()
        }
    }

    override fun showLoading() {
        lifecycleScope.launch {
            state = state.copy(loading = true)
        }
    }

    override fun startLoad() {
        lifecycleScope.launch {
            loadMoreView.startLoad()
        }
    }

    override fun scrollBy(distance: Int) {
        if (!recyclerView.canScroll(1)) {
            return
        }
        val time = ceil(16f / distance * 10000).toInt()
        recyclerView.smoothScrollBy(10000, 10000, mLinearInterpolator, time)
    }

    override fun scrollPage() {
        scrollToNext()
    }

    override val oldBook: Book?
        get() = ReadManga.book

    override fun changeTo(source: BookSource, book: Book, toc: List<BookChapter>) {
        if (book.isImage) {
            state = state.copy(loading = true)
            viewModel.changeTo(book, toc)
        } else {
            toastOnUi("所选择的源不是漫画源")
        }
    }

    override fun updateColorFilter(config: MangaColorFilterConfig) {
        mAdapter.setMangaImageColorFilter(config)
        updateWindowBrightness(config.l)
    }

    // ---------- 菜单浮层（旧 MangaMenu.CallBack + options menu 的分发） ----------

    /**
     * 溢出菜单项分发（旧 `handleMangaMenuItem` 的活项；XML 里 6 个 `visible=false` 的死项不搬）。
     *
     * 勾选 / 可见性不再写 `MenuItem`，改写 `AppConfig` 后经 [refreshMenuProjection] 镜回状态，
     * 下拉菜单才能在下一帧刷新勾选。
     */
    private fun handleMenuAction(action: MangaMenuOverflowAction) {
        when (action) {
            MangaMenuOverflowAction.AutoPageToggle ->
                setAutoPageEnabled(!state.menu.autoScrollPage)

            MangaMenuOverflowAction.AutoScrollToggle ->
                setAutoScrollEnabled(!state.menu.autoScroll)

            MangaMenuOverflowAction.AutoSpeed -> showNumberPickerDialog(
                1,
                getString(R.string.setting_manga_auto_page_speed),
                AppConfig.mangaAutoPageSpeed,
            ) {
                AppConfig.mangaAutoPageSpeed = it
                state = state.copy(menu = state.menu.copy(autoSpeed = it))
                mScrollTimer.setSpeed(it)
                if (enableAutoScrollPage) {
                    mScrollTimer.isEnabledPage = true
                }
            }

            MangaMenuOverflowAction.PageAnimToggle -> {
                val disable = !state.menu.pageAnimDisabled
                AppConfig.disableMangaPageAnim = disable
                if (disable) {
                    mPagerSnapHelper.attachToRecyclerView(null)
                } else {
                    if (AppConfig.enableMangaHorizontalScroll && !AppConfig.disableHorizontalPageSnap) {
                        mPagerSnapHelper.attachToRecyclerView(recyclerView)
                    }
                }
                refreshMenuProjection()
            }

            MangaMenuOverflowAction.SnapToggle -> {
                val disable = !AppConfig.disableHorizontalPageSnap
                AppConfig.disableHorizontalPageSnap = disable
                if (disable) {
                    mPagerSnapHelper.attachToRecyclerView(null)
                } else {
                    mPagerSnapHelper.attachToRecyclerView(recyclerView)
                }
                refreshMenuProjection()
            }

            MangaMenuOverflowAction.FooterConfig -> showDialogFragment(MangaFooterSettingDialog())

            MangaMenuOverflowAction.EpaperToggle -> {
                val enable = !state.menu.epaper
                AppConfig.enableMangaEInk = enable
                // 墨水屏与灰度互斥（旧 menu_epaper_manga 分支）
                AppConfig.enableMangaGray = false
                mAdapter.enableMangaEInk(enable, AppConfig.mangaEInkThreshold)
                refreshMenuProjection()
            }

            MangaMenuOverflowAction.EpaperSetting -> showDialogFragment(MangaEpaperDialog())

            MangaMenuOverflowAction.GrayToggle -> {
                val enable = !state.menu.gray
                AppConfig.enableMangaGray = enable
                AppConfig.enableMangaEInk = false
                mAdapter.enableGray(enable)
                refreshMenuProjection()
            }
        }
    }

    /** 点章节名 / 章节链接（旧 `chapterViewClickListener`） */
    private fun openChapterLink() {
        if (ReadManga.book?.isLocal == true) {
            return
        }
        if (AppConfig.readUrlInBrowser) {
            state.menu.chapterUrl?.let { openUrl(it.substringBefore(",{")) }
        } else {
            startActivity<WebViewActivity> {
                putExtra("title", state.menu.chapterTitle)
                putExtra("url", state.menu.chapterUrl)
                putExtra("sourceOrigin", ReadManga.bookSource?.bookSourceUrl)
                putExtra("sourceName", ReadManga.bookSource?.bookSourceName)
                putExtra("sourceType", ReadManga.bookSource?.getSourceType())
            }
        }
    }

    /** 长按章节名 / 章节链接：切「在浏览器打开」（旧 `chapterViewLongClickListener`） */
    private fun confirmReadUrlInBrowser() {
        if (ReadManga.book?.isLocal == true) {
            return
        }
        alert(R.string.open_fun) {
            setMessage(R.string.use_browser_open)
            okButton {
                AppConfig.readUrlInBrowser = true
            }
            noButton {
                AppConfig.readUrlInBrowser = false
            }
        }
    }

    /** 打开菜单浮层（旧 `runMenuIn`）：打开前刷新一次章节信息与勾选投影 */
    private fun openMenu() {
        refreshMenuInfo()
        refreshMenuProjection()
        state = state.copy(menu = state.menu.copy(visible = true))
        upSystemUiVisibility(true)
    }

    /** 关闭菜单浮层（旧 `runMenuOut`；收尾在 `exitFinished` 回调里） */
    private fun closeMenu() {
        state = state.copy(menu = state.menu.copy(visible = false, overflowOpen = false))
    }

    /** 章节信息灌进菜单（旧 `MangaMenu.upBookView`） */
    private fun refreshMenuInfo() {
        val chapter = ReadManga.curMangaChapter
        val isLocal = ReadManga.book?.isLocal == true
        state = state.copy(
            menu = state.menu.copy(
                bookName = ReadManga.book?.name ?: "",
                sourceName = ReadManga.bookSource?.bookSourceName,
                isLocalBook = isLocal,
                chapterTitle = chapter?.chapter?.title ?: "",
                chapterUrl = if (isLocal) null else chapter?.chapter?.getAbsoluteURL(),
                preEnabled = ReadManga.durChapterIndex != 0,
                nextEnabled = ReadManga.durChapterIndex != ReadManga.simulatedChapterSize - 1,
            ),
        )
    }

    /** 进度条灌进菜单（旧 `MangaMenu.upSeekBar`） */
    private fun upMenuSeek(value: Int, count: Int) {
        state = state.copy(menu = state.menu.copy(seekValue = value, seekCount = count))
    }

    /**
     * 把 `AppConfig` 与自动翻页标志镜像进菜单状态（旧 `upMenu` 的勾选 / 可见部分）。
     *
     * `AppConfig` 是普通单例，写它不触发重组；菜单里的勾选要即时刷新就必须走这里。
     */
    private fun refreshMenuProjection() {
        state = state.copy(
            menu = state.menu.copy(
                autoScrollPage = enableAutoScrollPage,
                autoScroll = enableAutoScroll,
                autoSpeed = AppConfig.mangaAutoPageSpeed,
                pageAnimDisabled = AppConfig.disableMangaPageAnim,
                snapDisabled = AppConfig.disableHorizontalPageSnap,
                horizontalScroll = AppConfig.enableMangaHorizontalScroll,
                epaper = AppConfig.enableMangaEInk,
                gray = AppConfig.enableMangaGray,
            ),
        )
    }

    private fun openBookInfoActivity() {
        ReadManga.book?.let {
            bookInfoActivity.launch {
                putExtra("name", it.name)
                putExtra("author", it.author)
            }
        }
    }

    private fun openSourceEditActivity() {
        ReadManga.bookSource?.let {
            sourceEditActivity.launch {
                putExtra("sourceUrl", it.bookSourceUrl)
            }
        }
    }

    private fun disableSource() {
        lifecycleScope.launch(IO) {
            ReadManga.bookSource?.let {
                it.enabled = false
                appDb.bookSourceDao.update(it)
            }
        }
    }

    private fun openChapterList() {
        ReadManga.book?.let {
            tocActivity.launch(it.bookUrl)
        }
    }

    private fun toggleAutoPage() {
        if (enableAutoScrollPage || enableAutoScroll) {
            setAutoPageEnabled(false)
            return
        }
        if (AppConfig.enableMangaHorizontalScroll) {
            setAutoPageEnabled(true, scrollImmediately = true)
        } else {
            setAutoScrollEnabled(true)
        }
    }

    private fun showBrightness() {
        showDialogFragment(MangaColorFilterDialog())
    }

    private fun showMangaSetting() {
        showDialogFragment(MangaQuickSettingDialog())
    }

    private fun setAutoPageEnabled(enable: Boolean, scrollImmediately: Boolean = false) {
        enableAutoScrollPage = enable
        enableAutoScroll = false
        mScrollTimer.isEnabledPage = enable
        mScrollTimer.isEnabled = false
        if (enable && scrollImmediately) {
            recyclerView.post { scrollPage() }
        }
        refreshMenuProjection()
    }

    private fun setAutoScrollEnabled(enable: Boolean) {
        enableAutoScroll = enable
        enableAutoScrollPage = false
        mScrollTimer.isEnabled = enable
        mScrollTimer.isEnabledPage = false
        if (enable) {
            mPagerSnapHelper.attachToRecyclerView(null)
        } else if (AppConfig.enableMangaHorizontalScroll) {
            mPagerSnapHelper.attachToRecyclerView(recyclerView)
        }
        refreshMenuProjection()
    }

    /**
     * 显示离线缓存对话框，可选择章节范围与缓存并发率
     * 并发率输入校验：仅允许 "纯数字" 或 "次数/毫秒" 两种格式
     */
    @SuppressLint("InflateParams", "SetTextI18n")
    private fun showDownloadDialog() {
        ReadManga.book?.let { book ->
            var rateEdit: android.widget.EditText? = null
            val alertDialog = alert(titleResource = R.string.offline_cache) {
                val alertBinding = DialogDownloadChoiceBinding.inflate(layoutInflater).apply {
                    editStart.setText((book.durChapterIndex + 1).toString())
                    editEnd.setText(book.totalChapterNum.toString())
                    AppConfig.cacheConcurrentRate?.let { editRate.setText(it) }
                }
                rateEdit = alertBinding.editRate
                customView { alertBinding.root }
                positiveButton(R.string.confirm)
                cancelButton()
            }
            alertDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val rate = rateEdit?.text?.toString() ?: ""
                if (rate.isNotBlank() && !ConcurrentRateLimiter.isValidRate(rate)) {
                    toastOnUi(R.string.cache_rate_invalid)
                    return@setOnClickListener
                }
                AppConfig.cacheConcurrentRate = if (rate.isBlank()) null else rate
                val start = alertDialog.findViewById<android.widget.EditText>(R.id.edit_start)
                    ?.text?.toString()?.let { if (it.isEmpty()) 0 else it.toInt() } ?: 0
                val end = alertDialog.findViewById<android.widget.EditText>(R.id.edit_end)
                    ?.text?.toString()?.let { if (it.isEmpty()) book.totalChapterNum else it.toInt() }
                    ?: book.totalChapterNum
                CacheBook.start(this@ReadMangaActivity, book, start - 1, end - 1)
                alertDialog.hide()
            }
        }
    }

    private fun upSystemUiVisibility(menuIsVisible: Boolean) {
        toggleSystemBar(menuIsVisible)
        if (enableAutoScroll) {
            mScrollTimer.isEnabled = !menuIsVisible
        }
        if (enableAutoScrollPage) {
            mScrollTimer.isEnabledPage = !menuIsVisible
        }
    }

    // 处理按键事件
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val keyCode = event.keyCode
        val isDown = event.action == KeyEvent.ACTION_DOWN

        if (keyCode == KeyEvent.KEYCODE_MENU) {
            if (isDown && !canShowMenu) {
                openMenu()
                return true
            }
            if (isDown && canShowMenu) {
                // 菜单已开时再按菜单键 → 展开溢出菜单（旧版落到 super 打开 options menu）
                state = state.copy(menu = state.menu.copy(overflowOpen = true))
                return true
            }
            if (!isDown && !canShowMenu) {
                canShowMenu = true
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    /**
     * 按阅读方向预取后面/前面的页面。
     *
     * 方向用「首个可见项位置相对上次的增减」判断，而不是 dx/dy 的正负：
     * 日漫从右往左翻（reverseLayout）时 dx 的符号与非日漫相反，按 dx 判方向会把预取打到已读的一侧。
     */
    private fun prefetchByScroll() {
        if (mAdapter.isEmpty()) return
        val first = mLayoutManager.findFirstVisibleItemPosition()
        val last = mLayoutManager.findLastVisibleItemPosition()
        if (first < 0 || last < 0) return
        val forward = lastFirstVisibleItem < 0 || first >= lastFirstVisibleItem
        lastFirstVisibleItem = first
        val count = AppConfig.mangaPreDownloadNum.coerceAtLeast(1)
        val positions = if (forward) {
            (last + 1)..(last + count)
        } else {
            (first - 1) downTo (first - count)
        }
        mImagePrefetcher.prefetch(mAdapter.getItems(), positions)
    }

    /**
     * 首屏预热：章节内容一就绪就开始下当前页附近的图。
     *
     * 不这么做的话，首图要等 RecyclerView 绑定（含布局）之后才开始下载，
     * 前面几百毫秒的启动时间被白白浪费。
     */
    private fun prefetchFirstScreen(pos: Int) {
        // 首屏最多预热 5 张：再多也只是把流量花在用户可能不会看的页上
        val count = AppConfig.mangaPreDownloadNum.coerceIn(1, 5)
        lastFirstVisibleItem = pos
        mImagePrefetcher.prefetch(mAdapter.getItems(), pos until (pos + count))
    }

    // 设置是否启用水平滚动
    private fun setHorizontalScroll(enable: Boolean) {
        mAdapter.isHorizontal = enable
        if (enable) {
            mLayoutManager.reverseLayout = MangaReadMode.isJapanese(AppConfig.mangaReadMode)
            if (!enableAutoScroll) {
                if (AppConfig.disableHorizontalPageSnap || AppConfig.disableMangaPageAnim) {
                    mPagerSnapHelper.attachToRecyclerView(null)
                } else {
                    mPagerSnapHelper.attachToRecyclerView(recyclerView)
                }
            }
            mLayoutManager.orientation = LinearLayoutManager.HORIZONTAL
        } else {
            mLayoutManager.reverseLayout = false
            mPagerSnapHelper.attachToRecyclerView(null)
            mLayoutManager.orientation = LinearLayoutManager.VERTICAL
        }
    }
    private fun setDisableMangaScale(disable: Boolean) {
        webtoonFrame.disableMangaScale = disable
        recyclerView.disableMangaScale = disable
        if (disable) {
            recyclerView.resetZoom()
        }
    }

    private fun setDisableClickScroll(disable: Boolean) {
        webtoonFrame.disabledClickScroll = disable
    }

    private fun upLayoutInDisplayCutoutMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    private fun scrollToNext() {
        scrollPageTo(1)
    }

    private fun scrollToPrev() {
        scrollPageTo(-1)
    }

    private fun scrollPageTo(direction: Int) {
        if (!recyclerView.canScroll(direction)) {
            return
        }
        var dx = 0
        var dy = 0
        if (AppConfig.enableMangaHorizontalScroll) {
            dx = recyclerView.run {
                width - paddingStart - paddingEnd
            }
        } else {
            dy = recyclerView.run {
                height - paddingTop - paddingBottom
            }
        }
        dx *= direction
        dy *= direction
        if (AppConfig.disableMangaPageAnim) {
            recyclerView.scrollBy(dx, dy)
        } else {
            recyclerView.smoothScrollBy(dx, dy)
        }
    }

    private fun showNumberPickerDialog(
        min: Int,
        title: String,
        initValue: Int,
        callback: (Int) -> Unit,
    ) {
        InputNumberDialog(this)
            .setTitle(title)
            .setMaxValue(9999)
            .setMinValue(min)
            .setValue(initValue)
            .show {
                callback.invoke(it)
            }
    }

    override fun finish() {
        val book = ReadManga.book ?: return super.finish()

        if (ReadManga.inBookshelf) {
            return super.finish()
        }

        if (!AppConfig.showAddToShelfAlert) {
            viewModel.removeFromBookshelf { super.finish() }
        } else {
            alert(title = getString(R.string.add_to_bookshelf)) {
                setMessage(getString(R.string.check_add_bookshelf, book.name))
                okButton {
                    ReadManga.book?.removeType(BookType.notShelf)
                    ReadManga.book?.save()
                    ReadManga.inBookshelf = true
                    setResult(RESULT_OK)
                }
                noButton { viewModel.removeFromBookshelf { super.finish() } }
            }
        }
    }

    fun updateWindowBrightness(brightness: Int) {
        val layoutParams = window.attributes
        val normalizedBrightness = brightness.toFloat() / 255.0f
        layoutParams.screenBrightness = normalizedBrightness.coerceIn(0f, 1f)
        window.attributes = layoutParams
        // 强制刷新屏幕
        window.decorView.postInvalidate()
    }

    private fun skipToPage(index: Int) {
        val durChapterIndex = ReadManga.durChapterIndex
        val itemPos = mAdapter.getItems().fastBinarySearch {
            val chapterIndex: Int
            val pageIndex: Int
            if (it is BaseMangaPage) {
                chapterIndex = it.chapterIndex
                pageIndex = it.index
            } else {
                error("unknown item type")
            }
            val delta = chapterIndex - durChapterIndex
            if (delta != 0) {
                delta
            } else {
                pageIndex - index
            }
        }
        if (itemPos > -1) {
            mLayoutManager.scrollToPositionWithOffset(itemPos, 0)
            upInfoBar(mAdapter.getItem(itemPos))
            ReadManga.durChapterPos = index
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> {
                scrollToPrev()
                return true
            }

            KeyEvent.KEYCODE_VOLUME_DOWN -> {
                scrollToNext()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun updateEepaper(value: Int) {
        mAdapter.updateThreshold(value)
    }

    @SuppressLint("NotifyDataSetChanged")
    override fun onMangaQuickSettingChanged(reloadContent: Boolean) {
        setHorizontalScroll(MangaReadMode.isHorizontal(AppConfig.mangaReadMode))
        setDisableMangaScale(AppConfig.disableMangaScale)
        setDisableClickScroll(AppConfig.disableClickScroll)
        mAdapter.notifyDataSetChanged()
        refreshMenuProjection()
        if (reloadContent) {
            ReadManga.loadContent()
        }
    }

    override fun onMangaPreloadChanged() {
        // 新数量在下一次滚动/换章时生效，正在跑的预取先停掉
        mImagePrefetcher.clear()
    }
}
