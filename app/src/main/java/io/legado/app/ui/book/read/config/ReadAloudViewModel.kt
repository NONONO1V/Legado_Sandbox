package io.legado.app.ui.book.read.config

import android.app.Application
import io.legado.app.base.BaseViewModel
import io.legado.app.constant.PreferKey
import io.legado.app.data.appDb
import io.legado.app.help.config.AppConfig
import io.legado.app.help.tts.TtsEngineStore
import io.legado.app.lib.dialogs.SelectItem
import io.legado.app.model.BookCover
import io.legado.app.model.ReadBook
import io.legado.app.service.BaseReadAloudService
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.getPrefBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * 朗读页状态。
 *
 * 刷新分三档（与 `ReadAloudPanelController` 同构，不要合成一个全量刷新到处调）：
 * - [refreshRuntime]：纯静态字段 + SharedPreferences，零 IO，事件里随便调；
 * - [refreshMeta]：书名 / 章节名 / 封面 / 试听段，只读内存单例；
 * - [refreshChapterState]：查一次章节数（Room 阻塞查询）与上下章可用性；
 * - [refreshEngine]：从脚本引擎仓库解析当前引擎名。
 *
 * 只写状态，不碰 `ReadAloudService` 与配置——那些要 `Context`，留在宿主。
 */
class ReadAloudViewModel(application: Application) : BaseViewModel(application) {

    private val _uiState = MutableStateFlow(ReadAloudUiState())

    /** 页面唯一状态真源：事件总线推一帧，这里写一帧 */
    val uiState = _uiState.asStateFlow()

    fun update(block: ReadAloudUiState.() -> ReadAloudUiState) {
        _uiState.update(block)
    }

    fun setDialog(dialog: ReadAloudDialog) = update { copy(dialog = dialog) }

    /** 运行态：播放/暂停、定时剩余、语速、跟随系统、上一下语义。零 IO */
    fun refreshRuntime() = update {
        copy(
            paused = BaseReadAloudService.pause,
            timerMinutes = BaseReadAloudService.timeMinute,
            timerByChapter = BaseReadAloudService.chapterCount,
            speed = AppConfig.ttsSpeechRate,
            defaultSpeed = AppConfig.defaultSpeechRate,
            followSystem = AppConfig.ttsFlowSys,
            skipByChapter = context.getPrefBoolean(PreferKey.mediaButtonPerNext, false),
        )
    }

    /** 书籍与章节信息：朗读服务有活动书籍时以服务为准，否则回落到阅读页当前书 */
    fun refreshMeta() {
        val book = ReadBook.book
        val paragraph = BaseReadAloudService.activePreviewText
            ?: ReadBook.curTextChapter?.paragraphs?.firstOrNull {
                ReadBook.durChapterPos in it.chapterIndices
            }?.text?.replace("\n", "")?.trim()
        update {
            copy(
                bookName = BaseReadAloudService.activeBookName ?: book?.name ?: "",
                chapterTitle = BaseReadAloudService.activeChapterTitle
                    ?: book?.durChapterTitle ?: "",
                author = BaseReadAloudService.activeBookAuthor ?: book?.author,
                coverPath = BaseReadAloudService.activeBookCover
                    ?: book?.let { BookCover.getDisplayCover(it) },
                coverOrigin = book?.origin,
                bookIdentity = book?.bookUrl,
                previewText = paragraph?.takeIf { it.isNotEmpty() }
                    ?: (BaseReadAloudService.activeChapterTitle ?: book?.durChapterTitle ?: ""),
            )
        }
    }

    /** 上下章可用性走服务口径（跨书时 `activeChapterIndex` 为 -1）；弹窗提示走 `ReadBook.book` */
    fun refreshChapterState() = execute {
        val book = ReadBook.book
        val index = serviceChapterIndex()
        val size = serviceChapterSize()
        val hintIndex = book?.durChapterIndex ?: 0
        val hintTotal = book?.let { appDb.bookChapterDao.getChapterCount(it.bookUrl) } ?: 0
        update {
            copy(
                chapterIndex = hintIndex,
                chapterTotal = hintTotal,
                prevChapterEnabled = index > 0,
                nextChapterEnabled = index >= 0 && size > 0 && index < size - 1,
            )
        }
    }

    /** 引擎名：从脚本引擎仓库解析，空则由界面显示占位文案 */
    fun refreshEngine() = execute {
        val title = TtsEngineStore.activeEngineName()
        update { copy(engineTitle = title) }
    }

    /**
     * 定时进度事件（`EventBus.READ_ALOUD_DS`）。同时回读 `chapterCount`：
     * 时间定时会把章节定时清 0，只改分钟数改不动那行文本。
     */
    fun onTimerTick(minutes: Int) = update {
        copy(timerMinutes = minutes, timerByChapter = BaseReadAloudService.chapterCount)
    }

    private fun serviceChapterIndex(): Int {
        BaseReadAloudService.activeChapterIndex.takeIf { it >= 0 }?.let { return it }
        val book = ReadBook.book ?: return -1
        val activeBookUrl = BaseReadAloudService.activeBookUrl
        return if (activeBookUrl == null || activeBookUrl == book.bookUrl) {
            book.durChapterIndex
        } else {
            -1
        }
    }

    private fun serviceChapterSize(): Int {
        BaseReadAloudService.activeChapterSize.takeIf { it > 0 }?.let { return it }
        val book = ReadBook.book ?: return 0
        val activeBookUrl = BaseReadAloudService.activeBookUrl
        return if (activeBookUrl == null || activeBookUrl == book.bookUrl) {
            ReadBook.simulatedChapterSize.takeIf { it > 0 }
                ?: appDb.bookChapterDao.getChapterCount(book.bookUrl)
        } else {
            0
        }
    }
}
