package io.legado.app.ui.book.audio

import androidx.compose.ui.graphics.vector.ImageVector
import io.legado.app.model.AudioPlay
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ListAlt
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RepeatOn
import androidx.compose.material.icons.outlined.Shuffle

/**
 * 音频播放页的可画状态。
 *
 * 数据全部来自 [io.legado.app.model.AudioPlay] 单例与进程内静态值：
 * 事件总线推一帧、宿主写一帧，页面不持有播放器。
 *
 * 背景是「模糊封面 + 黑色遮罩」，底色与文字色与主题无关，
 * 因此 `AudioPlayScreen` 内部固定包一层深色 tokens（见该文件）。
 */
data class AudioPlayUiState(
    val title: String = "",
    val subtitle: String = "",
    val coverPath: String? = null,
    val coverSourceOrigin: String? = null,
    /** 图集取图身份，取书的 bookUrl。 */
    val coverIdentity: String? = null,
    val coverName: String? = null,
    val coverAuthor: String? = null,
    /** 是否正在播放，决定中央按钮画播放还是暂停。 */
    val playing: Boolean = false,
    /** 当前播放模式，图标由 [playModeIcon] 映射。 */
    val playMode: AudioPlay.PlayMode = AudioPlay.PlayMode.LIST_END_STOP,
    /** 总时长（毫秒）。0 表示时长未知，此时进度条不可拖动。 */
    val duration: Int = 0,
    /** 当前播放位置（毫秒）。 */
    val progress: Int = 0,
    val speed: Float = 1f,
    /** 定时关闭剩余分钟数，0 表示未设置。 */
    val timerMinute: Int = 0,
    val loading: Boolean = false,
    val hasLyric: Boolean = false,
    val customBtnVisible: Boolean = false,
    val loginVisible: Boolean = false,
    val wakeLock: Boolean = false,
    val cacheEnabled: Boolean = false,
    val prevEnabled: Boolean = false,
    val nextEnabled: Boolean = false,
    /** 非空即弹出「加入书架」确认，值是书名。 */
    val addToShelfPrompt: String? = null,
    /** 非空即显示定时 / 倍速滑块浮层。 */
    val slider: AudioSliderKind? = null,
) {

    /** 播放模式按钮图标：顺序播完停止 / 单章循环 / 随机 / 列表循环。 */
    val playModeIcon: ImageVector
        get() = when (playMode) {
            AudioPlay.PlayMode.LIST_END_STOP -> Icons.Outlined.ListAlt
            AudioPlay.PlayMode.SINGLE_LOOP -> Icons.Outlined.RepeatOn
            AudioPlay.PlayMode.RANDOM -> Icons.Outlined.Shuffle
            AudioPlay.PlayMode.LIST_LOOP -> Icons.Outlined.Repeat
        }

    /** 中央按钮图标：播放中显示暂停。 */
    val playIcon: ImageVector
        get() = if (playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow
}

/** 顶部两个滑块浮层各自的量纲。 */
enum class AudioSliderKind {
    /** 定时关闭，0..180 分钟。 */
    Timer,

    /** 播放速度，0.5x..3.0x，步进 0.1。 */
    Speed,
}

/**
 * 页面动作表。宿主实现全部平台动作，Composable 只按名字调用。
 */
data class AudioPlayActions(
    val onBack: () -> Unit,
    val onPlayPause: () -> Unit,
    /** 长按中央按钮：停止播放。 */
    val onStop: () -> Unit,
    val onPrev: () -> Unit,
    val onNext: () -> Unit,
    val onChapterList: () -> Unit,
    val onPlayMode: () -> Unit,
    val onOpenTimer: () -> Unit,
    val onOpenSpeed: () -> Unit,
    /** 进度条松手提交。 */
    val onSeek: (Int) -> Unit,
    val onCustomBtn: () -> Unit,
    val onChangeSource: () -> Unit,
    val onLogin: () -> Unit,
    val onAudioCache: () -> Unit,
    val onCopyUrl: () -> Unit,
    val onEditSource: () -> Unit,
    val onToggleWakeLock: () -> Unit,
    val onToggleCacheEnabled: () -> Unit,
    val onSkipCredits: () -> Unit,
    val onLog: () -> Unit,
    /** 滑块松手提交：定时是分钟数，倍速是倍率。 */
    val onSliderCommit: (Float) -> Unit,
    val onDismissSlider: () -> Unit,
    val onAddToShelfConfirm: () -> Unit,
    val onAddToShelfDismiss: () -> Unit,
)
