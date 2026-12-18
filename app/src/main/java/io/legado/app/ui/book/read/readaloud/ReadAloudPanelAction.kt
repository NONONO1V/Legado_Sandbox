package io.legado.app.ui.book.read.readaloud

/**
 * 朗读面板上的动作。UI 层只发这些，具体「调哪个服务、要不要顺带刷新状态」都由
 * `ReadBookActivity` 决定（旧 `ReadAloudDialog.CallBack` 的替代者）。
 */
sealed interface ReadAloudPanelAction {

    /** 播放 / 暂停。未开播时启动朗读，暂停中恢复，播放中暂停 */
    data object PlayPause : ReadAloudPanelAction

    /** 停止朗读并关闭面板 */
    data object Stop : ReadAloudPanelAction

    /** 上一段 / 下一段（受 `mediaButtonPerNext` 影响，由宿主判断） */
    data object PrevParagraph : ReadAloudPanelAction
    data object NextParagraph : ReadAloudPanelAction

    /** 上一章 / 下一章（翻正文，不是朗读服务的跳章） */
    data object PreviousChapter : ReadAloudPanelAction
    data object NextChapter : ReadAloudPanelAction

    /** 打开目录页，**面板不关** */
    data object OpenChapterList : ReadAloudPanelAction

    /** 收起面板并展开阅读菜单 */
    data object OpenMainMenu : ReadAloudPanelAction

    /** 退到后台继续朗读 */
    data object ToBackstage : ReadAloudPanelAction

    /** 朗读设置（原 `ReadAloudConfigDialog`，叠在面板之上） */
    data object OpenSettings : ReadAloudPanelAction

    /** 引擎选择（原 `ScriptTtsEngineDialog`） */
    data object OpenSpeakEngine : ReadAloudPanelAction

    /** 语速跟随系统开关 */
    data class ToggleFollowSystem(val follow: Boolean) : ReadAloudPanelAction

    /** 语速落盘（滑块抬手 / ± 按钮）；拖动中只改本地显示值，不发这个 */
    data class SpeedCommitted(val speed: Int) : ReadAloudPanelAction

    /** 定时滑块落盘（抬手才生效，旧版 `onStopTrackingTouch`） */
    data class TimerCommitted(val minutes: Int) : ReadAloudPanelAction

    /** 点定时图标：把当前滑块值存成下次默认定时（旧版 `AppConfig.ttsTimer = progress` + toast） */
    data object SaveTimerDefault : ReadAloudPanelAction

    /** 时间定时选了具体分钟数 */
    data class SetTimerByMinutes(val minutes: Int) : ReadAloudPanelAction

    /** 章节定时：传原始输入，空 / 非数字 / 超剩余章数的校验在宿主做（要弹 toast） */
    data class SetTimerByChapter(val input: String) : ReadAloudPanelAction
}
