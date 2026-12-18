package io.legado.app.ui.book.read.menu

import androidx.compose.runtime.Immutable

/**
 * 阅读页菜单的全部可见状态。
 *
 * 只放「画出来要用」的字段，不放行为——所有动作都经 [ReadMenuAction] 交给
 * [ReadMenuViewModel]，UI 层不直接读 `ReadBook` / `AppConfig` / 数据库。
 *
 * @param visible 是否展开；置 false 触发收场动画
 * @param animate false 时直接跳到终态（墨水屏等场景不做动画）
 * @param brightness 屏幕亮度 0..255，与系统 `screenBrightness` 同一刻度
 * @param pageProgress 章内进度 0..[pageMax]
 * @param pageText 进度条下面的那行说明（如「第 3/12 页」），空串则不占位
 * @param menuItems 顶栏「更多」下拉的条目
 * @param sourceMenuItems 书源胶囊下拉的条目（登录 / 付费 / 编辑 / 禁用）
 * @param immersive 沉浸式菜单：配色跟随阅读背景
 * @param backgroundColor 沉浸式菜单底色（[immersive] 为 false 时忽略）
 * @param textColor 沉浸式菜单文字色（[immersive] 为 false 时忽略）
 */
@Immutable
data class ReadMenuUiState(
    val visible: Boolean = false,
    val animate: Boolean = true,
    /** 书名。顶栏标题只显示它（作者不占位，与旧版 `titleBar.title = book.name` 一致） */
    val bookName: String = "",
    /**
     * 是否显示第二行「章节名 + 链接 + 自定义按钮 + 书源胶囊」。
     *
     * 对应旧版 `titleBarAddition` 的显隐，偏好键 `showReadTitleAddition`
     * （更多设置里「显示书名附加信息」，漫画页共用一个键）。
     */
    val showTitleBarAddition: Boolean = true,
    val chapterTitle: String = "",
    val chapterUrl: String? = null,
    val sourceName: String? = null,
    val isLocalBook: Boolean = false,
    val showCustomButton: Boolean = false,
    val showBrightness: Boolean = true,
    val brightness: Int = 128,
    val autoBrightness: Boolean = false,
    /**
     * 竖亮度条贴在屏幕右侧还是左侧（旧版 `AppConfig.brightnessVwPos`：
     * false 左 / true 右），由亮度条底部那个「位置切换」按钮翻转
     */
    val brightnessVwPos: Boolean = false,
    val pageProgress: Int = 0,
    val pageMax: Int = 1,
    val pageText: String = "",
    val autoPageRunning: Boolean = false,
    val isNight: Boolean = false,
    val readAloudRunning: Boolean = false,
    /** 已在第一章时「上一章」置灰（旧版是 `tvPre.isEnabled`） */
    val previousChapterEnabled: Boolean = true,
    /** 已在最后一章时「下一章」置灰 */
    val nextChapterEnabled: Boolean = true,
    val menuItems: List<ReadMenuEntry> = emptyList(),
    val sourceMenuItems: List<ReadMenuEntry> = emptyList(),
    val immersive: Boolean = false,
    val backgroundColor: Int = 0,
    val textColor: Int = 0,
)
