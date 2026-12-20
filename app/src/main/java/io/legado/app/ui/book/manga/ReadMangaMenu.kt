package io.legado.app.ui.book.manga

import androidx.compose.material3.FilterChip
import io.legado.app.ui.theme.appRadius
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import androidx.compose.material3.ripple
import io.legado.app.ui.theme.LocalAppFonts
import kotlin.math.roundToInt
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.Slider
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Checkbox
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.List
import androidx.compose.material.icons.outlined.Loop
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer

/**
 * 漫画菜单浮层的动作集（旧 `MangaMenu.CallBack` + `handleMangaMenuItem` 的分发）。
 *
 * 溢出菜单项用 [MangaMenuOverflowAction] 枚举分发——`menu/book_manga.xml` 删除后
 * `R.id.menu_*` 不复存在，分发改走枚举。
 */
data class MangaMenuActions(
    /** 顶栏返回箭头（旧 TitleBar 的 up 按钮 → supportFinishAfterTransition） */
    val back: () -> Unit,
    /** 点顶栏空白处打开书籍详情（旧 `titleBar.toolbar.setOnClickListener`） */
    val openBookInfo: () -> Unit,
    /** 顶栏「换源」图标 */
    val changeSource: () -> Unit,
    /** 顶栏「刷新」图标 */
    val refresh: () -> Unit,
    /** 顶栏「离线缓存」图标 */
    val download: () -> Unit,
    /** 点章节名 / 章节链接（旧 `chapterViewClickListener`） */
    val openChapterLink: () -> Unit,
    /** 长按章节名 / 章节链接（旧 `chapterViewLongClickListener`，切「在浏览器打开」） */
    val longClickChapterLink: () -> Unit,
    /** 书源胶囊 → 编辑书源（旧 `book_read_source` 的 `menu_edit_source`） */
    val editSource: () -> Unit,
    /** 书源胶囊 → 停用书源（旧 `menu_disable_source`） */
    val disableSource: () -> Unit,
    /** 底栏进度滑块拖动（旧 `seekReadPage` 的 `onProgressChanged(fromUser)` → `skipToPage`） */
    val skipToPage: (Int) -> Unit,
    /** 上一章 */
    val prevChapter: () -> Unit,
    /** 下一章 */
    val nextChapter: () -> Unit,
    /** 底栏「目录」 */
    val openChapterList: () -> Unit,
    /** 底栏「自动翻页」 */
    val toggleAutoPage: () -> Unit,
    /** 底栏「亮度」 */
    val showBrightness: () -> Unit,
    /** 底栏「设置」 */
    val showSetting: () -> Unit,
    /** 溢出菜单项点击 */
    val overflowAction: (MangaMenuOverflowAction) -> Unit,
    /** 点遮罩 / 关闭入口（旧 `runMenuOut`） */
    val dismiss: () -> Unit,
    /** 收场动画播完（旧 `menuOutListener.onAnimationEnd`：`canShowMenu=false` + 收系统栏） */
    val exitFinished: () -> Unit,
    /** 溢出下拉开合（旧 KEYCODE_MENU 二次按下也走这里） */
    val setOverflowOpen: (Boolean) -> Unit,
)

/** 溢出菜单项（旧 `menu/book_manga.xml` 里非 `showAsAction` 的活项；死项不搬） */
enum class MangaMenuOverflowAction {
    AutoPageToggle,
    AutoScrollToggle,
    AutoSpeed,
    PageAnimToggle,
    SnapToggle,
    FooterConfig,
    EpaperToggle,
    EpaperSetting,
    GrayToggle,
}

/**
 * 漫画菜单浮层（旧 `MangaMenu` + `view_manga_menu.xml`）。
 *
 * 结构与旧版一致：透明点击遮罩盖住正文，顶栏（书名 + 换源 / 刷新 / 缓存 / 更多）从上滑入、
 * 底栏（上一章·进度·下一章 / 目录·自动翻页·亮度·设置）从下滑入。动画用 [Animatable]
 * 进度统一驱动（与阅读页菜单 [io.legado.app.ui.book.read.menu.ReadMenuScreen] 同一套
 * 手法），墨水屏下 [AppConfig.isEInkMode] 直接 snap，跳过动画——对应旧版
 * `runMenuIn(anim = !AppConfig.isEInkMode)`。
 *
 * 遮罩与旧版 `vw_menu_bg` 一样是**透明点击层**（不压暗正文），与阅读菜单的半透明遮罩不同。
 */
@Composable
fun ReadMangaMenuOverlay(
    state: ReadMangaUiState,
    actions: MangaMenuActions,
) {
    val menu = state.menu
    // 1 = 完全展开，0 = 完全收起
    val progress = remember { Animatable(0f) }
    // 是否应留在组合：进场置 true，收场动画播完置 false。`Animatable.value` 不是快照状态，
    // 直接拿它做「退出组合」的判据不会触发重组，透明遮罩会留在组合里一直吃掉点击
    var composed by remember { mutableStateOf(false) }
    val animate = !AppConfig.isEInkMode
    LaunchedEffect(menu.visible) {
        if (menu.visible) {
            composed = true
            if (animate) progress.animateTo(1f, tween(220)) else progress.snapTo(1f)
        } else if (composed) {
            if (animate) progress.animateTo(0f, tween(160)) else progress.snapTo(0f)
            composed = false
            actions.exitFinished()
        }
    }
    if (!composed) {
        return
    }
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = progress.value }
                .clickable(interactionSource = null, indication = null, onClick = actions.dismiss),
        )
        ReadMangaMenuTopBar(
            state = state,
            actions = actions,
            progress = progress.value,
            modifier = Modifier.align(Alignment.TopCenter),
        )
        ReadMangaMenuBottomPanel(
            state = state,
            actions = actions,
            progress = progress.value,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

/**
 * 位移 + 淡入淡出跟随同一进度：顶栏自上而下、底栏自下而上（旧 `anim_readbook_*`）。
 *
 * `translationY` 用整层自身高度（`size.height`）算，退出时刚好滑出屏幕边缘。
 */
private fun Modifier.menuSlide(progress: Float, fromBottom: Boolean): Modifier = graphicsLayer {
    alpha = progress
    translationY = if (fromBottom) {
        (1f - progress) * size.height
    } else {
        -(1f - progress) * size.height
    }
}

/** 顶栏：返回箭头、书名、换源 / 刷新 / 缓存 / 更多；第二行章节信息 + 书源胶囊 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReadMangaMenuTopBar(
    state: ReadMangaUiState,
    actions: MangaMenuActions,
    progress: Float,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .menuSlide(progress, fromBottom = false)
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(start = AppSpacing.xs, end = AppSpacing.sm, bottom = AppSpacing.xs),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                // 旧版单击的是整条工具栏（不是只有书名那几个字）→ 打开书籍详情
                .clip(RoundedCornerShape(appRadius()))
                .clickable(
                    interactionSource = null,
                    indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                    onClick = actions.openBookInfo,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = actions.back) {
                Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back), tint = MaterialTheme.colorScheme.onSurface)
            }
            Text(
                text = state.menu.bookName.ifBlank { stringResource(R.string.loading) },
                style = MaterialTheme.typography.titleMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontFamily = LocalAppFonts.current.body,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .wrapContentHeight(Alignment.CenterVertically)
                    .padding(horizontal = AppSpacing.xs),
            )
            TopBarActionButton(Icons.Outlined.Loop, R.string.change_origin, actions.changeSource)
            TopBarActionButton(Icons.Outlined.Refresh, R.string.refresh, actions.refresh)
            TopBarActionButton(Icons.Outlined.SaveAlt, R.string.offline_cache, actions.download)
            MangaMenuMoreButton(state = state, actions = actions)
        }
        // 第二行（旧 titleBarAddition）：受「显示书名附加信息」开关控制；章节名为空时不占位。
        // IntrinsicSize.Min 收窄行高：书源胶囊是 M3Chip(fillHeight = true)，不收的话内部
        // fillMaxHeight 会把行撑满（阅读页菜单同款坑）
        if (AppConfig.showReadTitleBarAddition && state.menu.chapterTitle.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .padding(start = AppSpacing.sm, end = AppSpacing.xs, top = AppSpacing.xxs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val url = state.menu.chapterUrl?.takeIf { it.isNotBlank() }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    Text(
                        text = state.menu.chapterTitle,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontFamily = LocalAppFonts.current.body,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(appRadius()))
                            .combinedClickable(
                                interactionSource = null,
                                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                                onClick = actions.openChapterLink,
                                onLongClick = actions.longClickChapterLink,
                            ),
                    )
                    url?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontFamily = LocalAppFonts.current.body,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            // 旧版链接与章节名挂同一对手势
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(appRadius()))
                                .combinedClickable(
                                    interactionSource = null,
                                    indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                                    onClick = actions.openChapterLink,
                                    onLongClick = actions.longClickChapterLink,
                                ),
                        )
                    }
                }
                // 书源胶囊：本地书不显示（旧 tvSourceAction.isGone）
                if (!state.menu.isLocalBook) {
                    MangaMenuSourceChip(
                        name = state.menu.sourceName ?: stringResource(R.string.book_source),
                        actions = actions,
                    )
                }
            }
        }
    }
}

/** 顶栏动作按钮（旧 `showAsAction="always"` 的三项：换源 / 刷新 / 离线缓存） */
@Composable
private fun TopBarActionButton(
    icon: ImageVector,
    labelRes: Int,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick) {
        Icon(imageVector = icon, contentDescription = stringResource(labelRes), tint = MaterialTheme.colorScheme.onSurface)
    }
}

/** 顶栏「更多」：展开溢出下拉（旧 KEYCODE_MENU 二次按下 / 溢出图标打开的 options menu） */
@Composable
private fun MangaMenuMoreButton(
    state: ReadMangaUiState,
    actions: MangaMenuActions,
) {
    Box {
        IconButton(onClick = { actions.setOverflowOpen(true) }) {
            Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more_menu), tint = MaterialTheme.colorScheme.onSurface)
        }
        MangaMenuOverflow(state = state, actions = actions)
    }
}

/** 溢出下拉：`menu/book_manga.xml` 的 9 个活项，勾选态读 [MangaMenuState] 的镜像字段 */
@Composable
private fun MangaMenuOverflow(
    state: ReadMangaUiState,
    actions: MangaMenuActions,
) {
    val menu = state.menu
    // 条目不多但带勾选项，仍限高防止极端字号下顶满整屏
    DropdownMenu(
        expanded = menu.overflowOpen,
        onDismissRequest = { actions.setOverflowOpen(false) },
        modifier = Modifier.heightIn(max = 420.dp),
    ) {
        DropdownMenuItem(text = { Text(stringResource(R.string.enable_auto_page_scroll)) }, leadingIcon = { Checkbox(checked = menu.autoScrollPage, onCheckedChange = null) }, onClick = { actions.overflowAction(MangaMenuOverflowAction.AutoPageToggle) })
        DropdownMenuItem(text = { Text(stringResource(R.string.enable_auto_scroll)) }, leadingIcon = { Checkbox(checked = menu.autoScroll, onCheckedChange = null) }, onClick = { actions.overflowAction(MangaMenuOverflowAction.AutoScrollToggle) })
        if (menu.autoScrollPage || menu.autoScroll) {
            DropdownMenuItem(onClick = { actions.overflowAction(MangaMenuOverflowAction.AutoSpeed) }, text = { Text(text = stringResource(R.string.manga_auto_page_speed, menu.autoSpeed)) })
        }
        HorizontalDivider()
        DropdownMenuItem(text = { Text(stringResource(R.string.disable_manga_page_anim)) }, leadingIcon = { Checkbox(checked = menu.pageAnimDisabled, onCheckedChange = null) }, onClick = { actions.overflowAction(MangaMenuOverflowAction.PageAnimToggle) })
        // 吸附项只在横向翻页且动画未禁用时出现（旧 upMenu / 点击处理里的 isVisible 联动）
        if (menu.horizontalScroll && !menu.pageAnimDisabled) {
            DropdownMenuItem(text = { Text(stringResource(R.string.disable_horizontal_page_snap)) }, leadingIcon = { Checkbox(checked = menu.snapDisabled || menu.pageAnimDisabled, onCheckedChange = null) }, onClick = { actions.overflowAction(MangaMenuOverflowAction.SnapToggle) })
        }
        DropdownMenuItem(onClick = { actions.overflowAction(MangaMenuOverflowAction.FooterConfig) }, text = { Text(text = stringResource(R.string.manga_footer_config)) })
        DropdownMenuItem(text = { Text(stringResource(R.string.manga_epaper)) }, leadingIcon = { Checkbox(checked = menu.epaper, onCheckedChange = null) }, onClick = { actions.overflowAction(MangaMenuOverflowAction.EpaperToggle) })
        if (menu.epaper) {
            DropdownMenuItem(onClick = { actions.overflowAction(MangaMenuOverflowAction.EpaperSetting) }, text = { Text(text = stringResource(R.string.manga_epaper_stting)) })
        }
        DropdownMenuItem(text = { Text(stringResource(R.string.enable_manga_gray)) }, leadingIcon = { Checkbox(checked = menu.gray, onCheckedChange = null) }, onClick = { actions.overflowAction(MangaMenuOverflowAction.GrayToggle) })
    }
}

/** 书源胶囊 + 下拉（编辑书源 / 停用书源），替代旧版锚在胶囊上的 `PopupMenu` */
@Composable
private fun MangaMenuSourceChip(
    name: String,
    actions: MangaMenuActions,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = false,
            onClick = { expanded = true },
            modifier = Modifier.widthIn(max = 96.dp).fillMaxHeight(),
            border = null,
            label = { Text(text = name, style = MaterialTheme.typography.labelMedium, maxLines = 1) },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(onClick = actions.editSource, text = { Text(text = stringResource(R.string.edit_book_source)) })
            DropdownMenuItem(onClick = actions.disableSource, text = { Text(text = stringResource(R.string.disable_book_source)) })
        }
    }
}

/** 底栏：上一章·进度·下一章 / 目录·自动翻页·亮度·设置（旧 `bottom_menu`） */
@Composable
private fun ReadMangaMenuBottomPanel(
    state: ReadMangaUiState,
    actions: MangaMenuActions,
    progress: Float,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .menuSlide(progress, fromBottom = true)
            .fillMaxWidth()
            .clip(
                RoundedCornerShape(
                    topStart = appRadius(),
                    topEnd = appRadius(),
                ),
            )
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
            .padding(vertical = AppSpacing.xs),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChapterStepButton(
                text = stringResource(R.string.previous_chapter),
                enabled = state.menu.preEnabled,
                modifier = Modifier.padding(end = AppSpacing.xl),
                onClick = actions.prevChapter,
            )
            Slider(
                value = state.menu.seekValue.toFloat(),
                onValueChange = { actions.skipToPage(it.roundToInt()) },
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = AppSpacing.xs),
                valueRange = 0f..(state.menu.seekCount - 1).coerceAtLeast(1).toFloat(),
                enabled = state.menu.seekCount > 1,
            )
            ChapterStepButton(
                text = stringResource(R.string.next_chapter),
                enabled = state.menu.nextEnabled,
                modifier = Modifier.padding(start = AppSpacing.xl),
                onClick = actions.nextChapter,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        ) {
            MenuActionItem(
                icon = Icons.Outlined.List,
                label = stringResource(R.string.chapter_list),
                modifier = Modifier.weight(1f),
                onClick = actions.openChapterList,
            )
            MenuActionItem(
                icon = Icons.Outlined.Timer,
                label = stringResource(R.string.manga_menu_auto),
                active = state.menu.autoScrollPage || state.menu.autoScroll,
                modifier = Modifier.weight(1f),
                onClick = actions.toggleAutoPage,
            )
            MenuActionItem(
                icon = Icons.Outlined.LightMode,
                label = stringResource(R.string.brightness),
                modifier = Modifier.weight(1f),
                onClick = actions.showBrightness,
            )
            MenuActionItem(
                icon = Icons.Outlined.Settings,
                label = stringResource(R.string.setting),
                modifier = Modifier.weight(1f),
                onClick = actions.showSetting,
            )
        }
    }
}

/** 上一章 / 下一章：Outline 按钮，不可用时压透明（对齐阅读页菜单的 `ChapterStepButton`） */
@Composable
private fun ChapterStepButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(onClick = onClick, modifier = modifier.alpha(if (enabled) 1f else 0.4f), enabled = enabled) { Text(text = text) }
}

/** 底栏动作里的单项：图标 + 标签，等宽（对齐阅读页菜单的 `MenuActionItem`） */
@Composable
private fun MenuActionItem(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    val contentColor = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(appRadius()))
            .clickable(
                interactionSource = null,
                indication = ripple(color = contentColor),
                onClick = onClick,
            )
            .padding(vertical = AppSpacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(imageVector = icon, contentDescription = label, modifier = Modifier.size(AppIcons.md), tint = contentColor)
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(
                color = contentColor,
                fontFamily = LocalAppFonts.current.body,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
