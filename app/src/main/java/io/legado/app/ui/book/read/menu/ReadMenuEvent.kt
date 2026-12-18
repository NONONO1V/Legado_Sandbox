package io.legado.app.ui.book.read.menu

/**
 * [ReadMenuViewModel] → 宿主的单向事件。
 *
 * ViewModel 不持有 Activity：需要开界面、弹对话框、改窗口亮度、切系统栏这类
 * 只有宿主能做的事，都从这里抛出去。
 */
sealed interface ReadMenuEvent {

    /** 菜单已展开：宿主把 ComposeView 设为可见、暂停自动翻页、更新系统栏 */
    data object MenuShown : ReadMenuEvent

    /** 收场结束：宿主把 ComposeView 设为不可见并恢复自动翻页 */
    data object MenuHidden : ReadMenuEvent

    /** 把亮度应用到窗口（0..255） */
    data class ApplyBrightness(val value: Float) : ReadMenuEvent

    data object OpenBookInfo : ReadMenuEvent

    data object OpenChapterLink : ReadMenuEvent

    data object LongClickChapterLink : ReadMenuEvent

    data class CustomButton(val longClick: Boolean) : ReadMenuEvent

    /** 下拉里点了某项：宿主按 id 执行对应动作 */
    data class MenuItemAction(val itemId: Int) : ReadMenuEvent

    data object OpenChapterList : ReadMenuEvent

    data object ToggleReadAloud : ReadMenuEvent

    data object ShowReadAloudSetting : ReadMenuEvent

    data object OpenReadStyle : ReadMenuEvent

    data object OpenMoreSetting : ReadMenuEvent

    data object OpenSearch : ReadMenuEvent

    data object AutoPage : ReadMenuEvent

    data object OpenReplaceRule : ReadMenuEvent

    data object ShowHelp : ReadMenuEvent

    /** 章节跳转前的确认（宿主弹窗） */
    data class ConfirmSkipChapter(val index: Int) : ReadMenuEvent

    /** 确认过（或无需确认）后的跳章 */
    data class SkipToChapter(val index: Int) : ReadMenuEvent

    /**
     * 顶栏书名左侧的返回箭头（旧版 TitleBar 的 up 按钮）：语义是「返回上一步」，
     * 与系统返回键同一套处理（宿主直接转给 `onBackPressedDispatcher`），
     * 不自己决定是收起菜单还是退出阅读页。
     */
    data object Back : ReadMenuEvent
}
