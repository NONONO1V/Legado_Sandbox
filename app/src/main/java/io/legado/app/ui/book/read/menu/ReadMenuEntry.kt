package io.legado.app.ui.book.read.menu

import androidx.compose.runtime.Immutable

/**
 * 阅读菜单下拉里的一条可点项。
 *
 * 条目由 [ReadMenuViewModel] 按当前书籍/章节/配置现算出来（可见性、勾选态都在那边），
 * UI 只负责画和回抛 id。这些 id 原先由 `menu/book_read*.xml` 顺带定义，xml 已删除，
 * 现在登记在 `values/ids.xml`，不再挂到 ActionBar 上。
 *
 * @param id 菜单项 id（`R.id.menu_*`），点击后由 ViewModel 转成 [ReadMenuEvent.MenuItemAction]
 * @param showAsAction 是否画成顶栏图标按钮（旧版 `book_read.xml` 里 `showAsAction="always"` 的几项：
 *   换源 / 刷新 / 离线缓存 / 本地书的编码设置），而不是只出现在「更多」下拉里
 * @param separatorBefore 与上一条不等同组时画分隔线
 * @param submenu 二级菜单：对应旧版「长按图标弹出子菜单」的两个入口（换源 / 刷新）
 */
@Immutable
data class ReadMenuEntry(
    val id: Int,
    val title: String,
    val checkable: Boolean = false,
    val checked: Boolean = false,
    val showAsAction: Boolean = false,
    val separatorBefore: Boolean = false,
    val submenu: List<ReadMenuEntry> = emptyList(),
)
