package io.legado.app.ui.book.read.config

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow

/** 页内叠着的子弹窗，同一时刻只开一个。朗读设置是独立 Fragment，不在此列 */
sealed interface ReadAloudDialog {
    data object None : ReadAloudDialog
    data object Speed : ReadAloudDialog
    data object TimerMode : ReadAloudDialog
    data object TimerTime : ReadAloudDialog
    data object TimerChapter : ReadAloudDialog
}

/** 时间定时的候选分钟数，与旧版 `intArrayOf(0, 5, 10, 15, 30, 60, 90, 180)` 一致 */
val ReadAloudTimerMinutes = intArrayOf(0, 5, 10, 15, 30, 60, 90, 180)

/** 语速档位：`AppConfig.ttsSpeechRate` 的合法区间是 0..45，`v + 5 / 10` 得到 0.5x..5.0x */
const val ReadAloudSpeedMax = 45

/** 时间滑块的最大分钟数，旧版 `seekTimer.max = 180` */
const val ReadAloudTimerMax = 180

/**
 * 朗读页状态。
 *
 * 数字原样保留，展示文本由 Screen 用 `stringResource` 拼——`ViewModel` 不持 `Context` 取资源
 * （引擎名同理：`null` 表示未选中引擎，由 Screen 显示「朗读引擎」兜底）。
 */
data class ReadAloudUiState(
    val bookName: String = "",
    val chapterTitle: String = "",
    val author: String? = null,
    val coverPath: String? = null,
    val coverOrigin: String? = null,
    val bookIdentity: String? = null,
    val previewText: String = "",
    /** null 表示尚未选中引擎 */
    val engineTitle: String? = null,
    val paused: Boolean = true,
    val timerMinutes: Int = 0,
    /** 章节定时剩余章数，> 0 时时间滑块不可拖 */
    val timerByChapter: Int = 0,
    val speed: Int = 5,
    /** `AppConfig.defaultSpeechRate`，跟随系统时滑块回到这一档 */
    val defaultSpeed: Int = 5,
    val followSystem: Boolean = false,
    /** 上一段/下一段按钮是「翻段落」还是「翻章节」，由 `mediaButtonPerNext` 决定 */
    val skipByChapter: Boolean = false,
    val prevChapterEnabled: Boolean = false,
    val nextChapterEnabled: Boolean = false,
    val chapterIndex: Int = 0,
    val chapterTotal: Int = 0,
    val dialog: ReadAloudDialog = ReadAloudDialog.None,
) {
    val remainingChapters: Int
        get() = (chapterTotal - chapterIndex).coerceAtLeast(0)

    /** 章节定时生效时时间滑块禁用，与旧版 `seekTimer.isEnabled = false` 一致 */
    val timerSliderEnabled: Boolean
        get() = timerByChapter == 0

    /** 中央按钮图标：暂停中显示播放。 */
    val playIcon: ImageVector
        get() = if (paused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause

    /** 语速显示值：5 → 1.0x、6 → 1.1x（旧版 `"${(v + 5) / 10f}x"`） */
    val speedText: String
        get() = "${(speed + 5) / 10f}x"
}

/** 页面动作表。所有写配置、调朗读服务、弹 Fragment 的动作都在宿主里实现 */
data class ReadAloudActions(
    val onBack: () -> Unit,
    /** 顶栏右侧与底栏「设置」都开 `ReadAloudConfigDialog` */
    val onOpenSettings: () -> Unit,
    val onOpenSpeakEngine: () -> Unit,
    val onPlayPause: () -> Unit,
    /** 上一段/下一段（受 `mediaButtonPerNext` 影响），中间的走带键 */
    val onPrev: () -> Unit,
    val onNext: () -> Unit,
    val onPrevChapter: () -> Unit,
    val onNextChapter: () -> Unit,
    val onOpenChapterList: () -> Unit,
    /** 「退到后台」：关掉本页，朗读服务继续跑 */
    val onStop: () -> Unit,
    /** 时间滑块松手提交，单位分钟 */
    val onTimerCommit: (Int) -> Unit,
    val onOpenSpeed: () -> Unit,
    val onOpenTimerMode: () -> Unit,
    /** 0 按时间、1 按章节 */
    val onTimerModeSelected: (Int) -> Unit,
    val onTimerMinutesSelected: (Int) -> Unit,
    /** 章节数输入原文，校验与提示在宿主 */
    val onChapterTimerConfirm: (String) -> Unit,
    /** 语速弹窗确认：是否跟随系统 + 档位 */
    val onSpeedConfirm: (Boolean, Int) -> Unit,
    val onDismissDialog: () -> Unit,
)
