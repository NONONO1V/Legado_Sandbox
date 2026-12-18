package io.legado.app.ui.main.rss.compose

/**
 * 订阅页条目长按菜单的动作。
 *
 * Compose 侧只负责"用户点了哪一项"，编辑、置顶、登录、删除等行为仍由 Fragment
 * 执行——这些行为要开 Activity、弹 View 对话框，属于平台操作，不下沉到 Compose。
 * 菜单项与旧版 rss_main_item 菜单一一对应（该菜单文件已删，仅作文案对照）。
 */
enum class RssSourceMenuAction {
    Edit,
    ToTop,
    Login,
    Disable,
    Delete,
}
