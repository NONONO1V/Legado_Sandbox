package io.legado.app.ui.book.read.menu

/**
 * 菜单 UI → [ReadMenuViewModel] 的意图。
 *
 * UI 只表达「用户点了什么」，具体是改状态、读数据库还是叫宿主开界面，由 ViewModel 决定。
 */
sealed interface ReadMenuAction {

    /** 点遮罩 / 顶栏收起按钮 */
    data object Dismiss : ReadMenuAction

    /** 点书名/作者 */
    data object OpenBookInfo : ReadMenuAction

    /** 点章节链接 */
    data object OpenChapterLink : ReadMenuAction

    /** 长按章节链接 */
    data object LongClickChapterLink : ReadMenuAction

    data object CustomButton : ReadMenuAction

    data object LongClickCustomButton : ReadMenuAction

    data class BrightnessChange(val value: Int) : ReadMenuAction

    data object BrightnessCommit : ReadMenuAction

    data object ToggleAutoBrightness : ReadMenuAction

    /**
     * 亮度条底部的「位置切换」：把竖亮度条从屏幕左侧换到右侧（旧版
     * `vw_brightness_pos_adjust`，落 `AppConfig.brightnessVwPos`）。
     */
    data object ToggleBrightnessPosition : ReadMenuAction

    /** 顶栏书名左侧的返回箭头（旧版 TitleBar 的 up 按钮），语义「返回上一步」 */
    data object Back : ReadMenuAction

    /** 拖动进度条（只更新显示，不跳转） */
    data class SeekPage(val progress: Int) : ReadMenuAction

    /** 松开进度条 */
    data object SeekPageCommit : ReadMenuAction

    data object PreviousChapter : ReadMenuAction

    data object NextChapter : ReadMenuAction

    data object OpenChapterList : ReadMenuAction

    data object ToggleReadAloud : ReadMenuAction

    data object ShowReadAloudSetting : ReadMenuAction

    data object OpenReadStyle : ReadMenuAction

    data object OpenMoreSetting : ReadMenuAction

    data object OpenSearch : ReadMenuAction

    data object ToggleAutoPage : ReadMenuAction

    data object OpenReplaceRule : ReadMenuAction

    data object ToggleNightTheme : ReadMenuAction

    /** 下拉里的菜单项（含书源胶囊那组） */
    data class MenuItemClick(val itemId: Int) : ReadMenuAction

    /** 收场动画播完 */
    data object ExitAnimationFinished : ReadMenuAction
}
