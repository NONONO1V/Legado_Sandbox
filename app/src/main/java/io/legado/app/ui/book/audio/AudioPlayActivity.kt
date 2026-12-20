package io.legado.app.ui.book.audio

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.dirror.lyricviewx.LyricViewX
import com.dirror.lyricviewx.OnPlayClickListener
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.constant.BookType
import io.legado.app.constant.EventBus
import io.legado.app.constant.Status
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.BookSource
import io.legado.app.help.book.isAudio
import io.legado.app.help.book.removeType
import io.legado.app.help.config.AppConfig
import io.legado.app.lib.theme.ThemeStore.accentColor
import io.legado.app.model.AudioPlay
import io.legado.app.model.BookCover
import io.legado.app.model.CacheBook
import io.legado.app.model.SourceCallBack
import io.legado.app.service.AudioPlayService
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.ui.book.audio.config.AudioSkipCredits
import io.legado.app.ui.book.changesource.ChangeBookSourceDialog
import io.legado.app.ui.book.source.edit.BookSourceEditActivity
import io.legado.app.ui.book.toc.TocActivityResult
import io.legado.app.ui.login.SourceLoginActivity
import io.legado.app.utils.StartActivityContract
import io.legado.app.utils.gone
import io.legado.app.utils.observeEvent
import io.legado.app.utils.observeEventSticky
import io.legado.app.utils.sendToClip
import io.legado.app.utils.setLightStatusBar
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity
import io.legado.app.utils.startActivityForBook
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.visible
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import io.legado.app.model.login.isLoginUiV2

/**
 * 音频播放页。
 *
 * 第 47 批：宿主换 [BaseComposeActivity]，顶栏 / 封面 / 副标题 / 进度 / 控制栏与实际菜单
 * 全部迁到 `AudioPlayScreen`；两处 View 保留为稳定实例：
 * - 背景：模糊封面 `ImageView` + 半透明遮罩，图片加载仍走 `BookCover.loadBlur`；
 * - 歌词：`LyricViewX` 是第三方自绘 View，只有它自己知道怎么排版与高亮。
 *
 * 播放状态不落 ViewModel 的 LiveData：事件总线推一帧就写一帧 `uiState`，
 * 宿主只负责把平台动作（服务、弹窗、跳转）接起来。
 */
class AudioPlayActivity :
    BaseComposeActivity(),
    ChangeBookSourceDialog.CallBack,
    AudioPlay.CallBack {

    private val viewModel by viewModels<AudioPlayViewModel>()

    private lateinit var backgroundRoot: FrameLayout
    private lateinit var backgroundImage: ImageView
    private lateinit var lyricRoot: FrameLayout
    private lateinit var lyricView: LyricViewX

    private var lyricOn = false
    private var oldLyric: String? = null

    /** 退出询问只弹一次，避免返回键连按重复入栈。 */
    private var exitPrompted = false

    private val tocActivityResult = registerForActivityResult(TocActivityResult()) {
        it?.let { result ->
            if (result[0] != AudioPlay.book?.durChapterIndex || result[1] == 0) {
                AudioPlay.skipTo(result[0] as Int)
            }
        }
    }

    private val sourceEditResult =
        registerForActivityResult(StartActivityContract(BookSourceEditActivity::class.java)) {
            if (it.resultCode == RESULT_OK) {
                viewModel.upSource()
            }
        }

    private val actions = AudioPlayActions(
        onBack = { finish() },
        onPlayPause = { playButton() },
        onStop = { AudioPlay.stop() },
        onPrev = { AudioPlay.prev() },
        onNext = { AudioPlay.next() },
        onChapterList = {
            AudioPlay.book?.let { tocActivityResult.launch(it.bookUrl) }
        },
        onPlayMode = { AudioPlay.changePlayMode() },
        onOpenTimer = { viewModel.update { copy(slider = AudioSliderKind.Timer) } },
        onOpenSpeed = { viewModel.update { copy(slider = AudioSliderKind.Speed) } },
        onSeek = { progress ->
            viewModel.update { copy(progress = progress) }
            AudioPlay.adjustProgress(progress)
        },
        onCustomBtn = {
            val source = AudioPlay.bookSource
            val book = AudioPlay.book
            if (source != null && book != null) {
                SourceCallBack.callBackBtn(
                    this,
                    SourceCallBack.CLICK_CUSTOM_BUTTON,
                    source,
                    book,
                    AudioPlay.durChapter,
                    BookType.audio,
                )
            }
        },
        onChangeSource = {
            AudioPlay.book?.let {
                showDialogFragment(ChangeBookSourceDialog(it.name, it.author))
            }
        },
        onLogin = {
            if (AudioPlay.bookSource != null) {
                startActivity<SourceLoginActivity> {
                    putExtra("bookType", BookType.audio)
                }
            }
        },
        onAudioCache = { showAudioCacheRangeDialog() },
        onCopyUrl = {
            val book = AudioPlay.book
            if (book != null) {
                val url = AudioPlayService.url
                SourceCallBack.callBackBtn(
                    this,
                    SourceCallBack.CLICK_COPY_PLAY_URL,
                    AudioPlay.bookSource,
                    book,
                    AudioPlay.durChapter,
                    BookType.audio,
                    url,
                ) {
                    sendToClip(url)
                }
            }
        },
        onEditSource = {
            AudioPlay.bookSource?.let {
                sourceEditResult.launch {
                    putExtra("sourceUrl", it.bookSourceUrl)
                }
            }
        },
        onToggleWakeLock = {
            AppConfig.audioPlayUseWakeLock = !AppConfig.audioPlayUseWakeLock
            viewModel.update { copy(wakeLock = AppConfig.audioPlayUseWakeLock) }
        },
        onToggleCacheEnabled = {
            AppConfig.audioPlayCacheEnabled = !AppConfig.audioPlayCacheEnabled
            viewModel.update { copy(cacheEnabled = AppConfig.audioPlayCacheEnabled) }
        },
        onSkipCredits = {
            AudioPlay.book?.let {
                showDialogFragment(AudioSkipCredits.newInstance(it))
            }
        },
        onLog = { showDialogFragment<AppLogDialog>() },
        onSliderCommit = { value ->
            when (viewModel.uiState.value.slider) {
                AudioSliderKind.Timer -> AudioPlay.setTimer(value.roundToInt())
                AudioSliderKind.Speed -> AudioPlay.setSpeed((value * 10).roundToInt() / 10f)
                null -> Unit
            }
            viewModel.update { copy(slider = null) }
        },
        onDismissSlider = { viewModel.update { copy(slider = null) } },
        onAddToShelfConfirm = {
            AudioPlay.book?.removeType(BookType.notShelf)
            AudioPlay.book?.save()
            SourceCallBack.callBackBook(
                SourceCallBack.ADD_BOOK_SHELF,
                AudioPlay.bookSource,
                AudioPlay.book,
            )
            AudioPlay.inBookshelf = true
            setResult(RESULT_OK)
            viewModel.update { copy(addToShelfPrompt = null) }
            finish()
        },
        onAddToShelfDismiss = {
            viewModel.update { copy(addToShelfPrompt = null) }
            callBackBookEnd()
            viewModel.removeFromBookshelf { finishWithoutPrompt() }
        },
    )

    @Composable
    override fun ComposeContent() {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        AudioPlayScreen(
            state = state,
            actions = actions,
            backgroundRoot = backgroundRoot,
            lyricRoot = lyricRoot,
        )
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        AudioPlay.register(this)
        buildContentViews()
        viewModel.initData(intent) {
            refreshMeta()
        }
    }

    override fun onPostCreate(savedInstanceState: Bundle?) {
        super.onPostCreate(savedInstanceState)
        // 底色是模糊封面 + 黑色遮罩，状态栏恒用白色图标；
        // 放 onPostCreate 是因为 setLegadoContent 里的 enableEdgeToEdge 会按系统深浅再设一次
        setLightStatusBar(false)
    }

    override fun observeLiveBus() {
        observeEventSticky<AudioPlay.PlayMode>(EventBus.PLAY_MODE_CHANGED) { mode ->
            viewModel.update { copy(playMode = mode) }
        }
        observeEvent<Boolean>(EventBus.MEDIA_BUTTON) {
            if (it) playButton()
        }
        observeEventSticky<Int>(EventBus.AUDIO_STATE) { state ->
            AudioPlay.status = state
            viewModel.update { copy(playing = state == Status.PLAY) }
        }
        observeEventSticky<String>(EventBus.AUDIO_SUB_TITLE) { subtitle ->
            viewModel.update {
                copy(
                    subtitle = subtitle,
                    prevEnabled = AudioPlay.durChapterIndex > 0,
                    nextEnabled = AudioPlay.durChapterIndex < AudioPlay.simulatedChapterSize - 1,
                )
            }
        }
        observeEventSticky<Int>(EventBus.AUDIO_SIZE) { size ->
            viewModel.update { copy(duration = size) }
        }
        observeEventSticky<Int>(EventBus.AUDIO_PROGRESS) { progress ->
            viewModel.update { copy(progress = progress) }
        }
        observeEventSticky<Float>(EventBus.AUDIO_SPEED) { speed ->
            viewModel.update { copy(speed = speed) }
        }
        observeEventSticky<Int>(EventBus.AUDIO_DS) { minute ->
            viewModel.update { copy(timerMinute = minute) }
        }
    }

    /**
     * 背景与歌词两处 View 由宿主构造：封面加载、歌词排版都依赖 Android View 的能力，
     * Compose 侧只负责给出尺寸与显隐。
     */
    private fun buildContentViews() {
        backgroundRoot = FrameLayout(this).apply {
            setBackgroundColor(0xFF000000.toInt())
        }
        backgroundImage = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
        }
        backgroundRoot.addView(
            backgroundImage,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        // 封面之上压一层 56% 黑，保证浅色封面上的白字仍可读
        val mask = View(this).apply { setBackgroundColor(0x90000000.toInt()) }
        backgroundRoot.addView(
            mask,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )

        lyricView = LyricViewX(this)
        lyricRoot = FrameLayout(this)
        lyricRoot.addView(
            lyricView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        lyricView.gone()
    }

    /** 数据就绪后把书名 / 封面 / 菜单可见性一次性灌进状态，并加载模糊背景。 */
    private fun refreshMeta() {
        val book = AudioPlay.book
        val coverPath = book?.let { BookCover.getDisplayCover(it) }
        viewModel.update {
            copy(
                title = book?.name.orEmpty(),
                coverPath = coverPath,
                coverIdentity = book?.bookUrl,
                coverName = book?.name,
                coverAuthor = book?.author,
                coverSourceOrigin = AudioPlay.bookSource?.bookSourceUrl,
                customBtnVisible = AudioPlay.bookSource?.customButton == true,
                loginVisible = AudioPlay.bookSource?.let { !it.loginUrl.isNullOrBlank() || it.isLoginUiV2() } ?: false,
                wakeLock = AppConfig.audioPlayUseWakeLock,
                cacheEnabled = AppConfig.audioPlayCacheEnabled,
            )
        }
        upCover(coverPath)
        val lyric = AudioPlay.durChapter?.getVariable("lyric")?.takeIf { it.isNotBlank() }
        upLyric(lyric ?: AudioPlay.durLyric)
    }

    private fun upCover(path: String?) {
        val origin = AudioPlay.bookSource?.bookSourceUrl
        BookCover.loadBlur(this, path, sourceOrigin = origin).into(backgroundImage)
    }

    private fun playButton(noLyr: Boolean = true) {
        when (AudioPlay.status) {
            Status.PLAY if noLyr -> AudioPlay.pause(this)
            Status.PAUSE -> AudioPlay.resume(this)
            else -> AudioPlay.loadOrUpPlayUrl()
        }
    }

    private fun showAudioCacheRangeDialog() {
        val book = AudioPlay.book ?: return
        showDialogFragment(
            AudioCacheRangeDialog { start, end ->
                // CacheBook 按 bookUrl 取书，书还没入库（例如没放入书架）时缓存不成立，先查一次目录避免静默失败
                lifecycleScope.launch(IO) {
                    val chapters = appDb.bookChapterDao.getChapterList(book.bookUrl, start - 1, end - 1)
                    if (chapters.isEmpty()) {
                        toastOnUi(R.string.chapter_list_empty)
                    } else {
                        CacheBook.start(this@AudioPlayActivity, book, start - 1, end - 1)
                        toastOnUi(R.string.download_start)
                    }
                }
            },
        )
    }

    override fun upLoading(loading: Boolean) {
        viewModel.update { copy(loading = loading) }
    }

    override fun upLyric(lyric: String?) {
        if (oldLyric == lyric) return
        oldLyric = lyric
        val hasLyric = !lyric.isNullOrBlank()
        viewModel.update { copy(hasLyric = hasLyric) }
        if (!hasLyric) {
            lyricView.gone()
            return
        }
        lyricView.loadLyric(lyric)
        lyricView.visible()
        if (lyricOn) {
            upLyricP(AudioPlay.durChapterPos)
            return
        }
        lyricOn = true
        lyricView.apply {
            setNormalTextSize(50F)
            setCurrentTextSize(60F)
            setTimelineTextColor(accentColor())
            setDraggable(
                true,
                object : OnPlayClickListener {
                    override fun onPlayClick(time: Long): Boolean {
                        AudioPlay.adjustProgress(time.toInt())
                        playButton(false)
                        return true
                    }
                },
            )
        }
        lyricView.postDelayed({ upLyricP(AudioPlay.durChapterPos) }, 100)
    }

    override fun upLyricP(position: Int) {
        lyricView.updateTime(position.toLong(), false)
    }

    override val oldBook: Book?
        get() = AudioPlay.book

    override fun changeTo(source: BookSource, book: Book, toc: List<BookChapter>) {
        if (book.isAudio) {
            viewModel.changeTo(source, book, toc)
            return
        }
        AudioPlay.stop()
        lifecycleScope.launch {
            withContext(IO) {
                AudioPlay.book?.migrateTo(book, toc)
                book.removeType(BookType.updateError)
                AudioPlay.book?.delete()
                appDb.bookDao.insert(book)
            }
            startActivityForBook(book)
            finishWithoutPrompt()
        }
    }

    override fun finish() {
        val book = AudioPlay.book
        if (book == null || exitPrompted) {
            super.finish()
            return
        }
        if (AudioPlay.inBookshelf) {
            callBackBookEnd()
            super.finish()
            return
        }
        if (!AppConfig.showAddToShelfAlert) {
            callBackBookEnd()
            viewModel.removeFromBookshelf { finishDirectly() }
            return
        }
        exitPrompted = true
        viewModel.update { copy(addToShelfPrompt = book.name) }
    }

    /** 已经做过退出询问，直接走上一级类收尾。 */
    private fun finishWithoutPrompt() {
        exitPrompted = true
        finishDirectly()
    }

    /** 跳过本类的退出询问，直接结束（lambda 里不写 `super.finish()`）。 */
    private fun finishDirectly() = super.finish()

    private fun callBackBookEnd() {
        SourceCallBack.callBackBook(
            SourceCallBack.END_READ,
            AudioPlay.bookSource,
            AudioPlay.book,
            AudioPlay.durChapter,
        )
    }

    override fun onDestroy() {
        super.onDestroy()
        if (AudioPlay.status != Status.PLAY) {
            AudioPlay.stop()
        }
        AudioPlay.unregister(this)
    }
}
