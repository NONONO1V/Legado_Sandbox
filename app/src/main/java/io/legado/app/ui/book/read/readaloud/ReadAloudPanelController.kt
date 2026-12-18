package io.legado.app.ui.book.read.readaloud

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.legado.app.R
import io.legado.app.constant.PreferKey
import io.legado.app.data.appDb
import io.legado.app.help.config.AppConfig
import io.legado.app.help.tts.TtsEngineStore
import io.legado.app.lib.dialogs.SelectItem
import io.legado.app.model.ReadBook
import io.legado.app.service.BaseReadAloudService
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.getPrefBoolean

/**
 * 朗读面板的状态持有者。与 `TocController` 同构：持 [androidx.compose.runtime.MutableState]、
 * 由宿主（`ReadBookActivity`）喂事件，Composable 只读 [state]。
 *
 * 为什么不直接让 Composable 读 `BaseReadAloudService` / `AppConfig`：那会违反
 * 「UI 不读 `ReadBook` / `AppConfig` / 数据库」的分层，也让面板无法预览。
 *
 * 刷新分三档，不要合成一个 [refreshAll] 到处调：
 * - [refreshRuntime]：纯静态字段 + SharedPreferences，零 IO，事件里随便调；
 * - [refreshChapterInfo]：查一次章节数（Room 阻塞查询），只在打开面板时调；
 * - [refreshEngine]：只在打开面板与选完引擎后调。
 */
class ReadAloudPanelController(private val context: Context) {

    var state by mutableStateOf(ReadAloudPanelState())
        private set

    /** 面板打开时的一次性全量刷新 */
    fun open() {
        refreshRuntime()
        refreshChapterInfo()
        refreshEngine()
    }

    /** 运行态：播放/暂停、定时剩余、语速、跟随系统、上一下语义。零 IO */
    fun refreshRuntime() {
        state = state.copy(
            running = BaseReadAloudService.isRun,
            paused = BaseReadAloudService.pause,
            timerMinutes = BaseReadAloudService.timeMinute,
            defaultTimerMinutes = AppConfig.ttsTimer,
            timerByChapter = BaseReadAloudService.chapterCount,
            speed = AppConfig.ttsSpeechRate,
            followSystem = AppConfig.ttsFlowSys,
            skipByChapter = context.getPrefBoolean(PreferKey.mediaButtonPerNext, false),
        )
    }

    /** 章节信息：只给章节定时弹窗算「剩余 n 章」 */
    fun refreshChapterInfo() {
        val book = ReadBook.book
        state = state.copy(
            chapterIndex = book?.durChapterIndex ?: 0,
            chapterTotal = book?.let { appDb.bookChapterDao.getChapterCount(it.bookUrl) } ?: 0,
        )
    }

    /** 引擎名：从脚本引擎仓库解析，空则显示占位文案 */
    fun refreshEngine() {
        state = state.copy(engineSummary = resolveEngineSummary())
    }

    /**
     * 定时进度事件（`EventBus.READ_ALOUD_DS`）。同时回读 `chapterCount`：
     * 时间定时会把章节定时清 0，只靠分钟数改不动那行文本。
     */
    fun onTimerTick(minutes: Int) {
        state = state.copy(
            timerMinutes = minutes,
            timerByChapter = BaseReadAloudService.chapterCount,
        )
    }

    private fun resolveEngineSummary(): String {
        return TtsEngineStore.activeEngineName() ?: context.getString(R.string.speak_engine)
    }
}
