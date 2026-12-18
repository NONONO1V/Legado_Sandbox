package io.legado.app.ui.book.info.compose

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
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Login
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Upload

/**
 * 顶栏右侧操作区（迁移阶段 4）：旧 `res/menu/book_info.xml` 的 Compose 形态。
 *
 * 旧菜单共 **19 个可动作项**（17 个顶层 + `menu_more_settings` 子菜单 3 项；
 * 计划文档与宿主 KDoc 里写的「18 项」是漏计，按 19 项口径执行），分两处落：
 * - 原 `showAsAction="ifRoom"` 的 3 项（自定义按钮 / 编辑 / 分享）直接做顶栏图标按钮；
 * - 其余 16 项收进 overflow 的 [BookInfoOverflowMenu]（原 `showAsAction="never"`）。
 *
 * **旧子菜单的平铺**：`menu_more_settings`（更多设置）下的 3 个显示开关没有 Compose
 * 版二级子菜单组件，按菜单分组标题 + 分隔线打成一组，勾选态与顶层 3 个
 * checkable 同款走菜单勾选项（复选框画在行尾，照旧版 PopupMenu 口径）。
 *
 * **动态可见性 / 勾选态**：旧 `onMenuOpened` 在每次展开前把 11 个 `isVisible`/`isChecked`
 * 按当前 book / 书源 / 配置重算一遍。Compose 侧同口径——点 overflow 按钮时先
 * [BookInfoController.refreshMenu] 再展开，面板内容读到的即最新 [BookInfoMenuState]；
 * 6 个 checkable 的宿主动作内部也已各自 `refreshMenu()`，点完回来勾态即新值。
 * 顶栏上的自定义按钮图标读同一 state 的 `hasCustomBtn`（旧版是
 * `onCreateOptionsMenu` 里设一次 `isVisible`，这里随书源加载 / 换源自动跟进）。
 * **编辑图标同口径读 `inBookshelf`**：旧 `upTvBookshelf` 里
 * `editMenuItem?.isVisible = viewModel.inBookshelf`——编辑的是书架内书籍的元数据，
 * 未入库书籍改不动也存不住，故不在书架不显示（加入 / 移出书架时
 * `refreshHostFlags` 会重算 `menuState`，本函数整体重组，显隐自动跟进）。
 *
 * **图标**：旧 XML 只有 3 枚 ifRoom 图标（`ic_custom` / `ic_edit` / `ic_share`），
 * overflow 项旧版纯文字。这里按书架页大菜单口径给 overflow 项补 Lucide 前置图标：
 * 编辑→[Icons.Outlined.Edit]、分享→[Icons.Outlined.Share]、自定义按钮→[Icons.Outlined.GpsFixed]
 * （最接近 `ic_custom` 同心圆靶形）、登录→[Icons.Outlined.Login]、置顶→[Icons.Outlined.Upload]、
 * 源/书变量→[Icons.Outlined.Code] / [Icons.Outlined.Code]、清除缓存→[Icons.Outlined.Delete]、
 * 日志→[Icons.Outlined.Info]（与书架页「日志」同款）。
 *
 * **着色两条线**：顶栏图标不传 `tint`——图标默认吃 `LocalM3TopBarContentColor`
 * （透明顶栏的白色前景，见顶栏 KDoc）；浮层内的前置图标**必须**显式
 * `iconTintForeground()`——Popup 继承锚点处的 CompositionLocal，不传会跟着顶栏
 * 白前景在浅色面板上看不清（菜单项 KDoc 同款警告）。
 *
 * **布局**：与书架页 / URL 记录页一致，图标按钮直接平铺不另加间距（图标自身留白
 * 已够）；overflow 按钮与菜单同处一个 [Box]，菜单以按钮为锚右下展开。
 *
 * **图标尺寸**：不传 `size`，走图标默认的 `AppIcons.md`（20dp）——顶栏图标与
 * 20sp 标题同档，也是返回键（顶栏里的图标同样吃默认值）的尺寸；
 * 旧版本这里用 `AppIcons.lg`（24dp），比左侧标题和返回键都高出一截，观感不齐。
 * 图标本身仍是 Lucide 24 网格（线宽 2），缩到 20dp 只是等比缩放。
 *
 * @param controller 页面状态持有者（菜单动态态读 [BookInfoController.menuState]）
 * @param actions 平台操作回调（19 项动作全部已在宿主实现）
 */
@Composable
fun BookInfoTopBarActions(
    controller: BookInfoController,
    actions: BookInfoActions,
    modifier: Modifier = Modifier,
) {
    // overflow 展开态：本函数局部 remember（计划阶段 4 第 2 条口径）
    var showOverflowMenu by remember { mutableStateOf(false) }
    // 读一次快照即完成订阅：menuState 一变（书籍加载 / 换源 / 开关切换）本函数整体重组
    val menuState = controller.menuState
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        // ── 原 ifRoom 三项：直接图标按钮 ──
        // 自定义按钮：旧 onCreateOptionsMenu 的 menuCustomBtn.isVisible = hasCustomBtn
        if (menuState.hasCustomBtn) {
            IconButton(onClick = actions.onCustomBtnClick) {
                Icon(imageVector = Icons.Outlined.GpsFixed, contentDescription = stringResource(R.string.custom_button))
            }
        }
        // 编辑：仅已加入书架的书籍可见（旧 upTvBookshelf 里
        // editMenuItem?.isVisible = viewModel.inBookshelf，Compose 迁移初版漏搬）。
        // 编辑的是书架内书籍的元数据，未入库书籍改不动也存不住
        if (menuState.inBookshelf) {
            IconButton(onClick = actions.onEditBookClick) {
                Icon(imageVector = Icons.Outlined.Edit, contentDescription = stringResource(R.string.edit))
            }
        }
        IconButton(onClick = actions.onShareBookClick) {
            Icon(imageVector = Icons.Outlined.Share, contentDescription = stringResource(R.string.share))
        }
        // ── overflow：其余 16 项 ──
        Box {
            IconButton(onClick = {
                // 展开前重算动态可见性 / 勾选态（对应旧 onMenuOpened），
                // 再置展开位；popup 内容组合时读到的即新 state
                controller.refreshMenu()
                showOverflowMenu = true
            }) {
                Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more))
            }
            BookInfoOverflowMenu(
                expanded = showOverflowMenu,
                onDismissRequest = { showOverflowMenu = false },
                controller = controller,
                actions = actions,
            )
        }
    }
}

/**
 * overflow 菜单体：旧 `book_info.xml` 里 16 个 `showAsAction="never"` 项 +
 * `menu_more_settings` 子菜单 3 项（平铺为一组）。
 *
 * **仅顶栏一个锚点**：方向三初版底部操作栏曾有共用的「更多」钮，后按用户口径
 * 删除（顶栏已有下拉菜单，底栏不重复放）。菜单内动态态（11 个 isVisible /
 * isChecked）由 [BookInfoController.refreshMenu] 在**展开前**重算，置展开位
 * 之前必须调用它；菜单内容读到的即最新 [BookInfoMenuState]。
 *
 * @param expanded 展开态（调用方持有）
 * @param onDismissRequest 收起回调（点外部 / 点项后由调用方置 false）
 */
@Composable
internal fun BookInfoOverflowMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    controller: BookInfoController,
    actions: BookInfoActions,
) {
    // 读一次快照即完成订阅：refreshMenu 后本函数重组，菜单读到新 state
    val menuState = controller.menuState
    DropdownMenu(expanded = expanded, onDismissRequest = onDismissRequest) {
        // 旧菜单序平铺：upload / refresh / login / top / set_source_variable /
        // set_book_variable / copy_book_url / copy_toc_url / can_update /
        // split_long_chapter / delete_alert
        // 上传：仅本地书可见（旧 menu_upload.isVisible = isLocal）
        if (menuState.isLocal) {
            DropdownMenuItem(text = { Text(stringResource(R.string.upload_to_remote)) }, leadingIcon = {
                    Icon(imageVector = Icons.Outlined.Upload, contentDescription = null, tint = iconTintForeground())
                }, onClick = actions.onUploadClick)
        }
        DropdownMenuItem(text = { Text(stringResource(R.string.refresh)) }, leadingIcon = {
                Icon(imageVector = Icons.Outlined.Refresh, contentDescription = null, tint = iconTintForeground())
            }, onClick = actions.onRefreshMenuClick)
        // 登录：仅书源配了 loginUrl 可见（旧 menu_login.isVisible）
        if (menuState.hasLoginUrl) {
            DropdownMenuItem(text = { Text(stringResource(R.string.login)) }, leadingIcon = {
                    Icon(imageVector = Icons.Outlined.Login, contentDescription = null, tint = iconTintForeground())
                }, onClick = actions.onLoginClick)
        }
        DropdownMenuItem(text = { Text(stringResource(R.string.to_top)) }, leadingIcon = {
                Icon(imageVector = Icons.Outlined.Upload, contentDescription = null, tint = iconTintForeground())
            }, onClick = actions.onTopBookClick)
        // 源变量 / 书变量：仅有书源可见（旧两条 isVisible = bookSource != null）
        if (menuState.hasBookSource) {
            DropdownMenuItem(text = { Text(stringResource(R.string.set_source_variable)) }, leadingIcon = {
                    Icon(imageVector = Icons.Outlined.Code, contentDescription = null, tint = iconTintForeground())
                }, onClick = actions.onSetSourceVariableClick)
            DropdownMenuItem(text = { Text(stringResource(R.string.set_book_variable)) }, leadingIcon = {
                    Icon(imageVector = Icons.Outlined.Code, contentDescription = null, tint = iconTintForeground())
                }, onClick = actions.onSetBookVariableClick)
        }
        DropdownMenuItem(text = { Text(stringResource(R.string.copy_book_url)) }, leadingIcon = {
                Icon(imageVector = Icons.Outlined.ContentCopy, contentDescription = null, tint = iconTintForeground())
            }, onClick = actions.onCopyBookUrlClick)
        DropdownMenuItem(text = { Text(stringResource(R.string.copy_toc_url)) }, leadingIcon = {
                Icon(imageVector = Icons.Outlined.ContentCopy, contentDescription = null, tint = iconTintForeground())
            }, onClick = actions.onCopyTocUrlClick)
        // 允许更新：仅非本地书（有书源）可见；勾态 = book.canUpdate
        if (menuState.hasBookSource) {
            DropdownMenuItem(text = { Text(stringResource(R.string.allow_update)) }, leadingIcon = { Checkbox(checked = menuState.canUpdateChecked, onCheckedChange = null) }, onClick = {  actions.onCanUpdateToggle() })
        }
        // 拆分长章节：仅本地 txt 可见；勾态 = book.getSplitLongChapter()
        if (menuState.isLocalTxt) {
            DropdownMenuItem(text = { Text(stringResource(R.string.split_long_chapter)) }, leadingIcon = { Checkbox(checked = menuState.splitLongChapterChecked, onCheckedChange = null) }, onClick = {  actions.onSplitLongChapterToggle() })
        }
        // 删除提醒：恒可见；勾态 = LocalConfig.bookInfoDeleteAlert
        DropdownMenuItem(text = { Text(stringResource(R.string.delete_alert)) }, leadingIcon = { Checkbox(checked = menuState.deleteAlertChecked, onCheckedChange = null) }, onClick = {  actions.onDeleteAlertToggle() })
        // ── 旧 menu_more_settings 子菜单平铺：3 个显示开关 ──
        HorizontalDivider()
        DropdownMenuItem(text = { Text(stringResource(R.string.more_settings)) }, enabled = false, onClick = {})
        DropdownMenuItem(text = { Text(stringResource(R.string.show_read_record_in_book_info)) }, leadingIcon = { Checkbox(checked = menuState.showReadRecordChecked, onCheckedChange = null) }, onClick = {  actions.onShowReadRecordToggle() })
        DropdownMenuItem(text = { Text(stringResource(R.string.show_author_other_works_in_book_info)) }, leadingIcon = { Checkbox(checked = menuState.showAuthorOtherWorksChecked, onCheckedChange = null) }, onClick = {  actions.onShowAuthorOtherWorksToggle() })
        DropdownMenuItem(text = { Text(stringResource(R.string.show_book_tag_in_book_info)) }, leadingIcon = { Checkbox(checked = menuState.showBookTagChecked, onCheckedChange = null) }, onClick = {  actions.onShowBookTagToggle() })
        // ── 收尾：清除缓存 / 日志 ──
        HorizontalDivider()
        DropdownMenuItem(text = { Text(stringResource(R.string.clear_cache)) }, leadingIcon = {
                Icon(imageVector = Icons.Outlined.Delete, contentDescription = null, tint = iconTintForeground())
            }, onClick = actions.onClearCacheClick)
        DropdownMenuItem(text = { Text(stringResource(R.string.log)) }, leadingIcon = {
                Icon(imageVector = Icons.Outlined.Info, contentDescription = null, tint = iconTintForeground())
            }, onClick = actions.onLogClick)
    }
}
