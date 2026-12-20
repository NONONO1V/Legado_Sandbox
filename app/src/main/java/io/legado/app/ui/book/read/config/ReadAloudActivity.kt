package io.legado.app.ui.book.read.config

import android.graphics.Bitmap
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.core.graphics.ColorUtils as AndroidXColorUtils
import androidx.core.graphics.get
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.constant.EventBus
import io.legado.app.constant.PreferKey
import io.legado.app.constant.Status
import io.legado.app.data.appDb
import io.legado.app.help.config.AppConfig
import io.legado.app.help.glide.ImageLoader
import io.legado.app.model.BookCover
import io.legado.app.model.ReadAloud
import io.legado.app.model.ReadBook
import io.legado.app.service.BaseReadAloudService
import io.legado.app.ui.book.toc.TocActivityResult
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.observeEvent
import io.legado.app.utils.setLightStatusBar
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 封面取不到时用的底色，与旧版 `applyFallbackTheme` 的基色一致 */
private val FallbackTint = 0xFF665185.toInt()

/** 背景遮罩的两端色，与旧版 `GradientDrawable` 参数一致 */
private val MaskTint = 0xFF22172D.toInt()
private val DeepTint = 0xFF140E1C.toInt()

/**
 * 朗读页。
 *
 * 整页与音频播放页同型：背景是模糊封面 + 主色渐变遮罩（后台按封面主色算），
 * 其余控件全在 Compose 里画（见 [ReadAloudScreen]）。宿主只留四件事：
 * 构造背景层、调朗读服务 / 存配置、目录跳转、事件总线转状态。
 *
 * 本页自己就是朗读页，[showReadAloudMiniBar] 必须返回 false，否则迷你栏会盖住底栏。
 */
class ReadAloudActivity :
    BaseComposeActivity(),
    ScriptTtsEngineDialog.CallBack {

    private val viewModel by viewModels<ReadAloudViewModel>()

    private lateinit var backgroundRoot: FrameLayout
    private lateinit var backgroundImage: ImageView
    private lateinit var backgroundMask: View

    /** 背景封面只在换书时重载，避免每次 ALOUD_STATE 都重新进 Glide */
    private var lastCover: String? = null

    private val tocActivity = registerForActivityResult(TocActivityResult()) {
        it?.let { data ->
            ReadBook.openChapter(data[0] as Int, data[1] as Int)
            refreshAll()
        }
    }

    override fun showReadAloudMiniBar(): Boolean = false

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        buildBackground()
        refreshAll()
    }

    override fun onPostCreate(savedInstanceState: Bundle?) {
        super.onPostCreate(savedInstanceState)
        // 页面是模糊封面 + 深色遮罩，恒用白色系统栏图标：setLegadoContent 里 enableEdgeToEdge
        // 会按系统深浅再设一次，所以改到这里
        setLightStatusBar(false)
    }

    override fun onResume() {
        super.onResume()
        refreshAll()
    }

    @Composable
    override fun ComposeContent() {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        ReadAloudScreen(
            state = state,
            actions = readAloudActions(),
            backgroundRoot = backgroundRoot,
        )
    }

    override fun observeLiveBus() {
        observeEvent<Int>(EventBus.ALOUD_STATE) {
            refreshAll()
            if (it == Status.STOP) finish()
        }
        observeEvent<Int>(EventBus.READ_ALOUD_DS) {
            viewModel.onTimerTick(it)
        }
        observeEvent<Int>(EventBus.TTS_PROGRESS) {
            if (BaseReadAloudService.shouldIgnoreProgressSync(
                    ReadBook.durChapterIndex,
                    BaseReadAloudService.lastTtsChapterIndex,
                )
            ) {
                return@observeEvent
            }
            viewModel.refreshMeta()
            viewModel.refreshChapterState()
        }
    }

    /** 引擎选完后刷新胶囊上的引擎名（`ScriptTtsEngineDialog.CallBack`） */
    override fun upSpeakEngineSummary() {
        viewModel.refreshEngine()
    }

    private fun readAloudActions() = ReadAloudActions(
        onBack = { finish() },
        onOpenSettings = { showDialogFragment<ReadAloudConfigDialog>() },
        onOpenSpeakEngine = { showDialogFragment(ScriptTtsEngineDialog()) },
        onPlayPause = {
            if (BaseReadAloudService.pause) {
                ReadAloud.resume(this)
            } else {
                ReadAloud.pause(this)
            }
        },
        onPrev = {
            if (getPrefBoolean(PreferKey.mediaButtonPerNext, false)) {
                ReadAloud.prevChapter(this)
            } else {
                ReadAloud.prevParagraph(this)
            }
        },
        onNext = {
            if (getPrefBoolean(PreferKey.mediaButtonPerNext, false)) {
                ReadAloud.nextChapter(this)
            } else {
                ReadAloud.nextParagraph(this)
            }
        },
        onPrevChapter = { ReadAloud.prevChapter(this) },
        onNextChapter = { ReadAloud.nextChapter(this) },
        onOpenChapterList = {
            val book = ReadBook.book
            if (book != null) tocActivity.launch(book.bookUrl)
        },
        onStop = { finish() },
        onTimerCommit = { ReadAloud.setTimer(this, it) },
        onOpenSpeed = { viewModel.setDialog(ReadAloudDialog.Speed) },
        onOpenTimerMode = { viewModel.setDialog(ReadAloudDialog.TimerMode) },
        onTimerModeSelected = { index ->
            viewModel.setDialog(
                if (index == 0) ReadAloudDialog.TimerTime else ReadAloudDialog.TimerChapter,
            )
        },
        onTimerMinutesSelected = { minutes ->
            ReadAloud.setTimer(this, minutes)
            viewModel.setDialog(ReadAloudDialog.None)
            viewModel.refreshRuntime()
        },
        onChapterTimerConfirm = { input ->
            viewModel.setDialog(ReadAloudDialog.None)
            applyChapterTimer(input)
        },
        onSpeedConfirm = { followSystem, speed ->
            viewModel.setDialog(ReadAloudDialog.None)
            applySpeed(followSystem, speed)
        },
        onDismissDialog = { viewModel.setDialog(ReadAloudDialog.None) },
    )

    private fun refreshAll() {
        viewModel.refreshRuntime()
        viewModel.refreshMeta()
        viewModel.refreshChapterState()
        viewModel.refreshEngine()
        loadBackgroundCover()
    }

    /**
     * 背景层：黑色底 + 模糊封面 + 主色渐变遮罩。
     *
     * 模糊仍走 `BookCover.loadBlur`（Glide 变换链），Compose 侧没有等价管线，所以这一层
     * 保留成稳定 View 交给 `AndroidView(factory = ...)`。
     */
    private fun buildBackground() {
        backgroundRoot = FrameLayout(this).apply { setBackgroundColor(0xFF000000.toInt()) }
        backgroundImage = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        backgroundRoot.addView(
            backgroundImage,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        backgroundMask = View(this)
        backgroundRoot.addView(
            backgroundMask,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        applyBackgroundTint(FallbackTint)
    }

    private fun loadBackgroundCover() {
        val book = ReadBook.book
        val activeCover = BaseReadAloudService.activeBookCover
        val cover = activeCover ?: book?.let { BookCover.getDisplayCover(it) } ?: return
        if (lastCover == cover) return
        lastCover = cover
        if (activeCover != null) {
            BookCover.loadBlur(this, activeCover, false, null).into(backgroundImage)
        } else if (book != null) {
            BookCover.loadBlur(this, cover, sourceOrigin = book.origin).into(backgroundImage)
        }
        updateTintFromCover(cover)
    }

    /** 取封面主色当遮罩色，失败就保持兜底色——纯装饰，失败不提示 */
    private fun updateTintFromCover(cover: String) {
        lifecycleScope.launch(Dispatchers.IO) {
            val bitmap = runCatching {
                ImageLoader.loadBitmap(this@ReadAloudActivity, cover).submit().get()
            }.getOrNull() ?: return@launch
            val dominant = extractDominantColor(bitmap)
            withContext(Dispatchers.Main) { applyBackgroundTint(dominant) }
        }
    }

    private fun applyBackgroundTint(baseColor: Int) {
        val pageColor = AndroidXColorUtils.blendARGB(baseColor, MaskTint, 0.32f)
        backgroundMask.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                AndroidXColorUtils.setAlphaComponent(pageColor, 182),
                AndroidXColorUtils.setAlphaComponent(DeepTint, 220),
            ),
        )
    }

    /** 18×18 网格取均值，比 `Palette` 轻，也够用（与旧版同口径） */
    private fun extractDominantColor(bitmap: Bitmap): Int {
        val stepX = (bitmap.width / 18).coerceAtLeast(1)
        val stepY = (bitmap.height / 18).coerceAtLeast(1)
        var red = 0L
        var green = 0L
        var blue = 0L
        var count = 0L
        for (x in 0 until bitmap.width step stepX) {
            for (y in 0 until bitmap.height step stepY) {
                val pixel = bitmap[x, y]
                red += android.graphics.Color.red(pixel)
                green += android.graphics.Color.green(pixel)
                blue += android.graphics.Color.blue(pixel)
                count++
            }
        }
        if (count == 0L) return FallbackTint
        return android.graphics.Color.rgb(
            (red / count).toInt(),
            (green / count).toInt(),
            (blue / count).toInt(),
        )
    }

    /**
     * 改语速 / 跟随系统后让当前段按新语速重读：只写 `AppConfig` 服务不会重读。
     *
     * 旧版是「勾选即生效 + 确认再落一次」，这里合并成确认一次，避免关掉弹窗留半截状态。
     */
    private fun applySpeed(followSystem: Boolean, speed: Int) {
        AppConfig.ttsFlowSys = followSystem
        AppConfig.ttsSpeechRate = speed.coerceIn(0, ReadAloudSpeedMax)
        ReadAloud.upTtsSpeechRate(this)
        // 与服务里 upSpeechRate 的顺序一致：更新语速后再重读当前段。
        if (BaseReadAloudService.isPlay()) {
            ReadAloud.pause(this)
            ReadAloud.resume(this)
        }
        viewModel.refreshRuntime()
    }

    /**
     * 章节定时：空 / 非数字 / 负数 / 超剩余章数都只 toast，不写入配置。
     *
     * 弹窗由调用方先关（旧版 `setPositiveButton` 也是点完即关），所以这里只做校验与提示。
     * 章节数要查库，放 IO；旧版在主线程直接查（`getChapterCount`），这里顺手挪走。
     */
    private fun applyChapterTimer(input: String) {
        val book = ReadBook.book
        if (book == null) {
            toastOnUi(getString(R.string.read_aloud_no_book))
            return
        }
        val trimmed = input.trim()
        val chapterCount = trimmed.toIntOrNull()
        when {
            trimmed.isEmpty() -> toastOnUi(getString(R.string.read_aloud_chapter_timer_empty))
            chapterCount == null || chapterCount < 0 ->
                toastOnUi(getString(R.string.read_aloud_chapter_timer_invalid))

            else -> lifecycleScope.launch {
                val remaining = withContext(Dispatchers.IO) {
                    appDb.bookChapterDao.getChapterCount(book.bookUrl) - book.durChapterIndex
                }
                when {
                    chapterCount == 0 -> {
                        ReadAloud.setTimerByChapter(this@ReadAloudActivity, 0)
                        toastOnUi(getString(R.string.read_aloud_chapter_timer_cancelled))
                    }

                    chapterCount > remaining ->
                        toastOnUi(getString(R.string.read_aloud_chapter_timer_exceed, remaining))

                    else -> {
                        ReadAloud.setTimerByChapter(this@ReadAloudActivity, chapterCount)
                        toastOnUi(getString(R.string.read_aloud_chapter_timer_set, chapterCount))
                    }
                }
                viewModel.refreshRuntime()
            }
        }
    }
}
