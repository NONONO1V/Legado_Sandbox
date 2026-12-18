package io.legado.app.ui.book.toc.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.legado.app.R
import io.legado.app.ui.theme.iconTintForeground
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.List
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Upload

/**
 * 顶栏右侧操作区：旧 `res/menu/book_toc.xml` 的 Compose 形态。
 *
 * ## 项数：旧 14 项 → 13 项 → 15 项
 *
 * 旧菜单有 14 个可动作项，其中 `menu_search`（SearchView）在新形态里**不进菜单**——
 * 搜索框已按用户口径常驻在顶栏下方一行（见计划文档 §0.2），菜单里再放一个「搜索」
 * 就是重复入口，于是变成 13 项。
 *
 * 之后新增「全部展开 / 全部折叠」两项（`expand_all` / `collapse_all`），共 **15 项**：
 * 卷折叠状态改为持久化后，需要一个不依赖逐个点卷头的批量入口；两项只在目录里真有
 * 分卷时出现（`menuState.hasVolumes`），单本无分卷的书菜单仍是 13 项。
 *
 * ## 分组随 tab 切换（对应旧 `onMenuOpened` 的三组 `setGroupVisible`）
 *
 * - 目录 tab → `group_text`（仅本地 txt 书可见）+ `group_toc`
 * - 书签 tab → `group_bookmark`
 * - 「日志」恒可见
 *
 * 可见性与勾选态在点 overflow 按钮时先刷新一次（[TocController.refreshMenu]）再展开，
 * 与旧版 `onMenuOpened` 同口径；切换开关后各自刷新，回到面板即新值。
 *
 * ## 着色两条线
 *
 * 顶栏图标不传 `tint`——图标默认吃 `LocalM3TopBarContentColor`；浮层内的前置图标
 * **必须**显式 `iconTintForeground()`，否则会跟着顶栏前景色在浅色面板上看不清。
 *
 * ## 图标尺寸
 *
 * 不传 `size`，走图标默认的 `AppIcons.md`（20dp）——与 20sp 标题、返回键同档。
 */
@Composable
fun TocTopBarActions(
    controller: TocController,
    actions: TocActions,
    pageIndex: Int,
    modifier: Modifier = Modifier,
) {
    // 展开态本函数局部 remember（与书籍信息页 `BookInfoTopBarActions` 同口径）
    var showOverflowMenu by remember { mutableStateOf(false) }
    // 读一次快照即完成订阅：menuState 一变（切 tab / 开关切换）本函数整体重组
    val menuState = controller.menuState
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Box {
            IconButton(onClick = {
                // 展开前重算动态可见性 / 勾选态（对应旧 onMenuOpened），再置展开位
                controller.refreshMenu()
                showOverflowMenu = true
            }) {
                Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more))
            }
            DropdownMenu(expanded = showOverflowMenu, onDismissRequest = { showOverflowMenu = false }) {
                if (pageIndex == TocPageIndex) {
                    // ── 目录 tab ──
                    // group_text：本地 txt 书才有「目录规则 / 拆分长章节」
                    if (menuState.isLocalTxt) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.txt_toc_rule)) }, leadingIcon = {
                                Icon(imageVector = Icons.Outlined.List, contentDescription = null, tint = iconTintForeground())
                            }, onClick = actions.onTocRegexClick)
                        DropdownMenuItem(text = { Text(stringResource(R.string.split_long_chapter)) }, leadingIcon = { Checkbox(checked = menuState.splitLongChapterChecked, onCheckedChange = null) }, onClick = {  actions.onSplitLongChapterToggle() })
                    }
                    DropdownMenuItem(text = { Text(stringResource(R.string.reverse_toc)) }, leadingIcon = {
                            Icon(imageVector = Icons.Outlined.SwapVert, contentDescription = null, tint = iconTintForeground())
                        }, onClick = actions.onReverseTocClick)
                    DropdownMenuItem(text = { Text(stringResource(R.string.use_replace)) }, leadingIcon = { Checkbox(checked = menuState.useReplaceChecked, onCheckedChange = null) }, onClick = {  actions.onUseReplaceToggle() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.load_word_count)) }, leadingIcon = { Checkbox(checked = menuState.countWordsChecked, onCheckedChange = null) }, onClick = {  actions.onLoadWordCountToggle() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.collapse_volume_name)) }, leadingIcon = { Checkbox(checked = menuState.collapseVolumeChecked, onCheckedChange = null) }, onClick = {  actions.onCollapseVolumeNameToggle() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.show_full_chapter_name)) }, leadingIcon = { Checkbox(checked = menuState.showFullChapterNameChecked, onCheckedChange = null) }, onClick = {  actions.onShowFullChapterNameToggle() })
                    // 批量：只有目录里真有分卷时才给这两项（跟着折叠状态一起持久化）
                    if (menuState.hasVolumes) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.expand_all)) }, leadingIcon = {
                                Icon(imageVector = Icons.Outlined.ExpandMore, contentDescription = null, tint = iconTintForeground())
                            }, onClick = { controller.setAllVolumesCollapsed(false) })
                        DropdownMenuItem(text = { Text(stringResource(R.string.collapse_all)) }, leadingIcon = {
                                Icon(imageVector = Icons.Outlined.ExpandLess, contentDescription = null, tint = iconTintForeground())
                            }, onClick = { controller.setAllVolumesCollapsed(true) })
                    }
                } else {
                    // ── 书签 tab ──
                    DropdownMenuItem(text = { Text(stringResource(R.string.export)) }, leadingIcon = {
                            Icon(imageVector = Icons.Outlined.Upload, contentDescription = null, tint = iconTintForeground())
                        }, onClick = actions.onExportBookmarkClick)
                    DropdownMenuItem(text = { Text(stringResource(R.string.export_md)) }, leadingIcon = {
                            Icon(imageVector = Icons.Outlined.FileDownload, contentDescription = null, tint = iconTintForeground())
                        }, onClick = actions.onExportMdClick)
                    DropdownMenuItem(text = { Text(stringResource(R.string.bookmark_search_chapter_name)) }, leadingIcon = { Checkbox(checked = menuState.searchChapterNameChecked, onCheckedChange = null) }, onClick = {  actions.onSearchChapterNameToggle() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.bookmark_search_book_text)) }, leadingIcon = { Checkbox(checked = menuState.searchBookTextChecked, onCheckedChange = null) }, onClick = {  actions.onSearchBookTextToggle() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.bookmark_search_content)) }, leadingIcon = { Checkbox(checked = menuState.searchContentChecked, onCheckedChange = null) }, onClick = {  actions.onSearchContentToggle() })
                }
                HorizontalDivider()
                DropdownMenuItem(text = { Text(stringResource(R.string.log)) }, leadingIcon = {
                        Icon(imageVector = Icons.Outlined.Info, contentDescription = null, tint = iconTintForeground())
                    }, onClick = actions.onLogClick)
            }
        }
    }
}
