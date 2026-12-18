package io.legado.app.ui.book.read.readaloud

import androidx.compose.runtime.Immutable
import io.legado.app.help.config.AppConfig

/** 定时滑块上限（分钟），旧版 `android:max="180"`。宿主与面板共用一份，别在两处各写 180 */
internal const val READ_ALOUD_TIMER_MAX = 180

/** 语速滑块上限，旧版 `android:max="45"`。± 按钮与滑块都按它夹取 */
internal const val READ_ALOUD_SPEED_MAX = 45

/**
 * 阅读页「朗读」面板的全部可见状态（原 `ReadAloudDialog` 的 UI 数据）。
 *
 * 只放「画出来要用」的字段，不放行为——所有动作都经 [ReadAloudPanelAction] 交给
 * `ReadBookActivity`，UI 层不直接读 `ReadBook` / `AppConfig` / 数据库。
 *
 * 派生值（定时文本、剩余章数、滑块位置）在这里算：它们由字段唯一决定，
 * 放进 state 会出现「字段变了派生值没跟着变」。
 * 语速显示值 `(v+5)/10` 例外——拖动中要用手指的临时值，留在 UI 层算。
 *
 * @param running 朗读服务是否在跑（`BaseReadAloudService.isRun`）
 * @param paused 是否处于暂停态（`BaseReadAloudService.pause`）。未开播时也是 true，
 *   所以播放按钮图标只看它：paused 为 true 画「播放」，false 画「暂停」
 * @param timerMinutes 定时剩余分钟（`BaseReadAloudService.timeMinute`，章节定时时为 0）
 * @param defaultTimerMinutes 定时滑块的兜底值（`AppConfig.ttsTimer`，没设定时器时滑块停在这）
 * @param timerByChapter 章节定时剩余章数（`BaseReadAloudService.chapterCount`，>0 时定时文本改显示章数）
 * @param speed 语速原始值 0..45（`AppConfig.ttsSpeechRate`），显示时换算成 `(v+5)/10`
 * @param followSystem 语速跟随系统（`AppConfig.ttsFlowSys`）；true 时整组语速控件禁用
 * @param skipByChapter 上/下一按钮跳章还是跳段（`PreferKey.mediaButtonPerNext`）
 * @param engineSummary 已解析好的引擎名（数字 id 查库、JSON 取 title、空则「系统 TTS」）
 * @param chapterIndex 当前章节下标（0 基），只给章节定时弹窗算剩余章数用
 * @param chapterTotal 全书章节数，同上
 */
@Immutable
data class ReadAloudPanelState(
    val running: Boolean = false,
    val paused: Boolean = true,
    val timerMinutes: Int = 0,
    val defaultTimerMinutes: Int = 0,
    val timerByChapter: Int = 0,
    val speed: Int = AppConfig.defaultSpeechRate,
    val followSystem: Boolean = true,
    val skipByChapter: Boolean = false,
    val engineSummary: String = "",
    val chapterIndex: Int = 0,
    val chapterTotal: Int = 0,
) {

    /** 章节定时弹窗的「剩余 n 章」；末章之后不为负 */
    val remainingChapters: Int get() = (chapterTotal - chapterIndex).coerceAtLeast(0)

    /** 定时滑块的当前位置：有剩余时间显示剩余时间，否则回落到上次保存的默认值 */
    val timerSliderValue: Int get() = if (timerMinutes > 0) timerMinutes else defaultTimerMinutes
}
