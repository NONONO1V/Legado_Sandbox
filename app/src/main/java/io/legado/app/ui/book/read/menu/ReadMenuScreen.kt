package io.legado.app.ui.book.read.menu

import io.legado.app.ui.theme.appRadius
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.legado.app.R
import io.legado.app.ui.widget.components.M3SliderOrientation
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.theme.LocalAppFonts
import kotlin.math.roundToInt
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ripple
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import io.legado.app.ui.widget.components.M3Slider
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.Headset
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.List
import androidx.compose.material.icons.outlined.Loop
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.FindReplace
import androidx.compose.material.icons.outlined.SwapHoriz
/**
 * 阅读页菜单（Material 3）。
 *
 * 结构照旧版 `ReadMenu` 的两段式，但换成 Compose + 语义令牌：
 * ```
 * ┌ 顶栏：收起 / 书名 / 换源·刷新·离线缓存 / 更多
 * │       章节名 + 链接 + 自定义按钮 / 书源胶囊
 * │  ……（空白，透出正文；边缘或有一条竖亮度条）
 * │ FAB 行：搜索 / 自动翻页 / 替换 / 夜间
 * └ 底部面板（上圆角）：上一章·进度·下一章 / 四个动作（与顶栏同宽）
 * ```
 *
 * 这一层只做「画」：读 [ReadMenuUiState]，把点击翻译成 [ReadMenuAction]。
 * 数据、时序、跳章确认都在 [ReadMenuViewModel]；开界面/弹窗/改窗口亮度由宿主收
 * [ReadMenuEvent] 处理。配色取 M3 主题角色色，沉浸式由 [ReadMenuRoute] 换槽位。
 *
 * 进场 / 收场动画也在这层：顶栏向上滑出、底部面板向下滑出，播完发
 * [ReadMenuAction.ExitAnimationFinished] 让 ViewModel 收尾。
 */
@Composable
fun ReadMenuScreen(
    state: ReadMenuUiState,
    onAction: (ReadMenuAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 1 = 完全展开，0 = 完全收起
    val progress = remember { Animatable(if (state.visible) 1f else 0f) }
    var shownOnce by remember { mutableStateOf(state.visible) }
    LaunchedEffect(state.visible, state.animate) {
        if (state.visible) {
            shownOnce = true
            if (state.animate) progress.animateTo(1f, tween(220)) else progress.snapTo(1f)
        } else if (shownOnce) {
            if (state.animate) progress.animateTo(0f, tween(160)) else progress.snapTo(0f)
            onAction(ReadMenuAction.ExitAnimationFinished)
        }
    }
    Box(modifier = modifier.fillMaxSize()) {
        // 遮罩：点一下收菜单。阅读正文要透出来，所以是半透明而不是纯色
        val interactionSource = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = progress.value }
                .background(ScrimColor)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = { onAction(ReadMenuAction.Dismiss) },
                ),
        )
        Column(modifier = Modifier.fillMaxSize()) {
            ReadMenuTopBar(
                state = state,
                onAction = onAction,
                modifier = Modifier.graphicsLayer {
                    alpha = progress.value
                    translationY = -(1f - progress.value) * size.height
                },
            )
            // 中间区域：竖亮度条贴在这一层的左/右边缘，浮在正文之上
            // （旧版 ll_brightness 约束在标题栏与底部面板之间，高 0dp 撑满）
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    // 与顶栏/底栏同一套透明度进度：宿主在收场动画**结束后**才把 ComposeView
                    // 置 INVISIBLE（MenuHidden 由 ExitAnimationFinished 触发），这一层不挂
                    // alpha 的话，动画期间亮度条会满不透明原地看着，再随视图突隐；进场时
                    // 则是瞬间出现，比两端栏早一步
                    .graphicsLayer { alpha = progress.value },
            ) {
                if (state.showBrightness) {
                    BrightnessStrip(
                        state = state,
                        onAction = onAction,
                        modifier = Modifier
                            .align(
                                if (state.brightnessVwPos) {
                                    Alignment.CenterEnd
                                } else {
                                    Alignment.CenterStart
                                },
                            )
                            .fillMaxHeight()
                            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.lg),
                    )
                }
            }
            ReadMenuBottomPanel(
                state = state,
                onAction = onAction,
                modifier = Modifier.graphicsLayer {
                    alpha = progress.value
                    translationY = (1f - progress.value) * size.height
                },
            )
        }
    }
}

/**
 * 菜单在宿主里的唯一入口：把 ViewModel 的状态喂给 UI，并把沉浸式配色换一套槽位。
 *
 * @param onEvent 只有宿主能做的事（开界面、弹窗、改窗口亮度、切系统栏）
 */
@Composable
fun ReadMenuRoute(
    viewModel: ReadMenuViewModel,
    onEvent: (ReadMenuEvent) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // 沉浸时用阅读背景派生色板；非沉浸直接沿用外层主题色板（不传覆盖）。
    val menuScheme = if (state.immersive) {
        readMenuColorScheme(
            bgColor = state.backgroundColor,
            textColor = state.textColor,
        )
    } else {
        null
    }
    LegadoTheme(colorScheme = menuScheme) {
        ReadMenuScreen(state = state, onAction = viewModel::onAction)
    }
    LaunchedEffect(viewModel) {
        viewModel.events.collect(onEvent)
    }
}

/**
 * 沉浸式菜单的配色见 [readMenuColorScheme]（与朗读面板共用，别在这里另推一套）。
 */

/** 顶栏：收起、书名、顶栏动作按钮（换源 / 刷新 / 离线缓存）、更多菜单；第二行章节信息 + 书源胶囊 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReadMenuTopBar(
    state: ReadMenuUiState,
    onAction: (ReadMenuAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(
                start = AppSpacing.xs,
                end = AppSpacing.sm,
                top = AppSpacing.xxs,
                // 底边留白只给一点点：第二行的书源胶囊贴着顶栏下缘（旧版胶囊是 0dp 撑满，
                // 与顶栏底边的空隙本来就窄）
                bottom = AppSpacing.xs,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                // 旧版 `titleBar.toolbar.setOnClickListener { openBookInfoActivity() }`：
                // 单击的是**整条工具栏**，不是只有书名那几个字
                .clip(RoundedCornerShape(appRadius()))
                .clickable(onClick = { onAction(ReadMenuAction.OpenBookInfo) }),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 返回箭头：旧版 TitleBar 的 up 按钮，语义「返回上一步」，与系统返回键同一套处理
            IconButton(onClick = { onAction(ReadMenuAction.Back) }) {
                Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back), tint = MaterialTheme.colorScheme.onBackground)
            }
            // 只显示书名（旧版 `titleBar.title = book.name`）：作者不占第二行，
            // 书名长时由省略号截断。字号用 titleLarge（22sp）：中文字符视觉高度与同行的
            // 24dp 顶栏图标相当；外层 36dp 高度框保证与图标按钮垂直居中对齐
            Text(
                text = state.bookName,
                style = MaterialTheme.typography.titleLarge.copy(
                    color = MaterialTheme.colorScheme.onBackground,
                    fontFamily = LocalAppFonts.current.body,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .height(TopBarIconSize)
                    .wrapContentHeight(Alignment.CenterVertically)
                    .padding(horizontal = AppSpacing.xs),
            )
            // 顶栏动作按钮：旧版 book_read.xml 里 showAsAction="always" 的那几项，
            // 由 ViewModel 按当前书籍决定显隐与顺序；带二级菜单的点图标展开下拉
            state.menuItems.filter { it.showAsAction }.forEach { entry ->
                ReadMenuActionButton(
                    entry = entry,
                    onItemClick = { onAction(ReadMenuAction.MenuItemClick(it)) },
                )
            }
            // 溢出菜单入口：条目来自 ViewModel，旧版是 ActionBar 的「更多」。
            // 上面已经画成图标的（showAsAction）由组件自己剔掉，不再进下拉
            ReadMenuMoreButton(
                entries = state.menuItems,
                onItemClick = { onAction(ReadMenuAction.MenuItemClick(it)) },
            )
        }
        // 第二行（旧版 titleBarAddition）：受「显示书名附加信息」开关控制，关掉后整行不占位
        if (state.showTitleBarAddition) {
            // 与上一行书名之间留 8dp（不加的话章节行紧贴书名行）
            Spacer(modifier = Modifier.height(AppSpacing.sm))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    // 行高由内容决定：章节名 + 1dp + 章节链接 竖向叠放，不再固定撑满。
                    // 必须 IntrinsicSize.Min 收窄：右侧书源胶囊是 AssistChip，内部盒子会拿
                    // 外层 Column 的可用高度当目标，把这一行撑满整屏
                    .height(IntrinsicSize.Min)
                    .padding(start = AppSpacing.sm, end = AppSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 章节名在上、章节链接在下，中间留 1dp（旧版 tv_chapter_name / tv_chapter_url 上下约束）
                val url = state.chapterUrl?.takeIf { it.isNotBlank() }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = if (url == null) {
                        Arrangement.Center
                    } else {
                        Arrangement.spacedBy(1.dp)
                    },
                ) {
                    Text(
                        text = state.chapterTitle,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onBackground,
                            fontFamily = LocalAppFonts.current.body,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            // 点章节名看/复制章节链接；长按切「在浏览器打开」
                            .clip(RoundedCornerShape(appRadius()))
                            .combinedClickable(
                                onClick = { onAction(ReadMenuAction.OpenChapterLink) },
                                onLongClick = { onAction(ReadMenuAction.LongClickChapterLink) },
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
                            modifier = Modifier
                                .fillMaxWidth()
                                // 旧版 tvChapterUrl 也挂了同一个长按监听，链接上的手势与章节名一致
                                .clip(RoundedCornerShape(appRadius()))
                                .combinedClickable(
                                    onClick = { onAction(ReadMenuAction.OpenChapterLink) },
                                    onLongClick = { onAction(ReadMenuAction.LongClickChapterLink) },
                                ),
                        )
                    }
                }
                // 自定义按钮与书源胶囊跟在右侧（旧版同一行，位于链接之后），纵向居中
                if (state.showCustomButton) {
                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                    // 单击/长按子菜单合并到同一个手势检测器，避免 IconButton 的 clickable
                    // 与外部 pointerInput 争抢 down 事件导致长按偶发不触发；视觉按 M3 IconButton 补齐
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .combinedClickable(
                                onClick = { onAction(ReadMenuAction.CustomButton) },
                                onLongClick = { onAction(ReadMenuAction.LongClickCustomButton) },
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(color = MaterialTheme.colorScheme.primary),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(imageVector = Icons.Outlined.GpsFixed, contentDescription = stringResource(R.string.read_menu_custom_button), tint = MaterialTheme.colorScheme.primary)
                    }
                }
                // 书源胶囊：本地书 / 没有书源时不显示（与旧版 tvSourceAction 一致）
                state.sourceName?.takeIf { !state.isLocalBook }?.let { name ->
                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                    ReadMenuSourceChip(
                        name = name,
                        entries = state.sourceMenuItems,
                        onItemClick = { onAction(ReadMenuAction.MenuItemClick(it)) },
                    )
                }
            }
        }
    }
}

/**
 * 顶栏动作按钮：旧版 `book_read.xml` 里 `showAsAction="always"` 的那几项。
 *
 * 带二级菜单的（换源 / 刷新）：**单击直接触发主动作**——`menu_change_source` 在事件消费端
 * （[io.legado.app.ui.book.read.ReadBookActivity.handleReadMenuAction]）已映射到「整书换源」、
 * `menu_refresh` 映射到「刷新当前章节」，正是需求要的默认动作；**长按才展开下拉**
 * （章节换源 / 整书换源，或刷新当前章节 / 之后 / 全部）。
 * 旧版这几个是「长按工具栏图标」出子菜单（不可发现），改为单击主动作、长按下拉。
 * 没有二级菜单的（离线缓存、本地书编码）单击直接触发，长按无下拉。
 *
 * @param entry 菜单条目，图标按 id 查 [readMenuActionIcon]
 * @param onItemClick 条目点击回调（二级菜单里的项也走这里）
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReadMenuActionButton(
    entry: ReadMenuEntry,
    onItemClick: (Int) -> Unit,
) {
    val icon = readMenuActionIcon(entry.id) ?: return

    val hasSubmenu = entry.submenu.isNotEmpty()
    var expanded by remember { mutableStateOf(false) }
    Box {
        // 单击主动作、长按展开子菜单必须走同一个手势检测器：
        // IconButton 内部自带 clickable，若再叠一层 pointerInput(detectTapGestures)，
        // 两套检测器会争抢同一次 down 事件，长按偶发不触发。这里用 combinedClickable
        // 统一处理，并按 M3 IconButton 口径补回 48dp 触摸区、圆形 ripple 与图标 tint。
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .combinedClickable(
                    onClick = { onItemClick(entry.id) },
                    onLongClick = if (hasSubmenu) {
                        { expanded = true }
                    } else {
                        null
                    },
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(color = MaterialTheme.colorScheme.onBackground),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(imageVector = icon, contentDescription = entry.title, tint = MaterialTheme.colorScheme.onBackground)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            entry.submenu.forEach { sub ->
                DropdownMenuItem(text = { Text(text = sub.title) }, onClick = { onItemClick(sub.id) })
            }
        }
    }
}

/** 顶栏动作按钮的图标：与旧版 XML 里这几个 `showAsAction="always"` 项各自指定的 drawable 对应 */
private fun readMenuActionIcon(id: Int): ImageVector? = when (id) {
    R.id.menu_change_source -> Icons.Outlined.Loop
    R.id.menu_refresh -> Icons.Outlined.Refresh
    R.id.menu_download -> Icons.Outlined.SaveAlt
    R.id.menu_set_charset -> Icons.Outlined.Language
    else -> null
}

/**
 * 底部：FAB 行 + 上圆角面板。
 *
 * 整段与顶栏同宽（`fillMaxWidth`，不做宽屏限宽）：顶栏是满宽的，底部若在平板 / 横屏上
 * 收窄居中会两头不一致。宽屏上 FAB 行 SpaceBetween 间距拉大是既定口径，与旧版一致。
 */
@Composable
private fun ReadMenuBottomPanel(
    state: ReadMenuUiState,
    onAction: (ReadMenuAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        // FAB 行浮在面板上方（旧版 ll_floating_button：四个 FAB 之间用等权 Space 撑满整行）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                // 底边多留一点：四个按钮离下方面板上缘远一些，不然像是粘在面板上
                .padding(
                    start = AppSpacing.md,
                    end = AppSpacing.md,
                    top = AppSpacing.xs,
                    bottom = AppSpacing.md,
                ),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MenuFab(
                icon = Icons.Outlined.Search,
                label = stringResource(R.string.search),
                onClick = { onAction(ReadMenuAction.OpenSearch) },
            )
            MenuFab(
                icon = if (state.autoPageRunning) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                label = stringResource(R.string.auto_next_page),
                active = state.autoPageRunning,
                onClick = { onAction(ReadMenuAction.ToggleAutoPage) },
            )
            MenuFab(
                icon = Icons.Outlined.FindReplace,
                label = stringResource(R.string.replace),
                onClick = { onAction(ReadMenuAction.OpenReplaceRule) },
            )
            MenuFab(
                icon = if (state.isNight) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                label = stringResource(R.string.night),
                active = state.isNight,
                onClick = { onAction(ReadMenuAction.ToggleNightTheme) },
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(
                    RoundedCornerShape(
                        topStart = appRadius(),
                        topEnd = appRadius(),
                    ),
                )
                .background(MaterialTheme.colorScheme.background)
                .navigationBarsPadding()
                .padding(top = AppSpacing.xs),
        ) {
            // 亮度不在底部面板里：旧版它是屏幕边缘的一条**竖条**（见 [BrightnessStrip]）
            ChapterProgressRow(state = state, onAction = onAction)
            // 进度行与动作行之间**不加分隔线**：旧版这两行是连通的，只靠上下间距区分
            MenuActionRow(state = state, onAction = onAction)
        }
    }
}

/**
 * 竖亮度条（旧版 `ll_brightness`）：贴在屏幕左 / 右边缘、浮在正文之上的一条半透明竖条。
 *
 * 自上而下三样：**自动亮度开关 / 竖滑块 / 位置切换**。
 * - 位置由 `AppConfig.brightnessVwPos` 决定（左或右），底部那个左右箭头按钮就是切它的
 *   （旧版 `vw_brightness_pos_adjust`）——这也是「把亮度调节控件在屏幕左侧右侧切换」的按键；
 * - 「跟随系统亮度」时滑块只是展示当前值（旧版 `seekBrightness.isEnabled = false`）；
 * - 整条不消费点击：旧版 `llBrightness.setOnClickListener(null)`，点它不会收菜单。
 *
 * 竖滑块用 [M3Slider] 的 `Vertical` 排布：最小值在下、最大值在上（与旧版
 * `VerticalSeekBar` 的 `CW270` 同向）。轨道铺满两根图标之间的高度，与旧版
 * `VerticalSeekBarWrapper` + `layout_weight=1` 的效果一致。
 */
@Composable
private fun BrightnessStrip(
    state: ReadMenuUiState,
    onAction: (ReadMenuAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .width(BrightnessStripWidth)
            .clip(RoundedCornerShape(BrightnessStripRadius))
            .background(MaterialTheme.colorScheme.background.copy(alpha = BrightnessStripAlpha))
            .padding(vertical = AppSpacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        IconButton(onClick = { onAction(ReadMenuAction.ToggleAutoBrightness) }) {
            Icon(imageVector = Icons.Outlined.LightMode, contentDescription = stringResource(R.string.brightness), tint = if (state.autoBrightness) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // 竖滑块用 M3Slider 的竖向排布（不是把横的转 90°：旋转不改变布局，宽度会被
        // 竖条 48dp 的上层约束夹住，轨道只能缩在中间）。weight(1f) 让它吃满两根图标之间的高度
        M3Slider(
            value = state.brightness.toFloat(),
            onValueChange = { onAction(ReadMenuAction.BrightnessChange(it.roundToInt())) },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            valueRange = BrightnessRange,
            enabled = !state.autoBrightness,
            orientation = M3SliderOrientation.Vertical,
            onValueChangeFinished = { onAction(ReadMenuAction.BrightnessCommit) },
        )
        // 位置切换：亮度条左右换位（旧版 vw_brightness_pos_adjust）
        IconButton(onClick = { onAction(ReadMenuAction.ToggleBrightnessPosition) }) {
            Icon(imageVector = Icons.Outlined.SwapHoriz, contentDescription = stringResource(R.string.adjust_pos), tint = MaterialTheme.colorScheme.onBackground)
        }
    }
}

/** 章节进度：上一章 / 滑块 / 下一章，滑块下方一行页数说明 */
@Composable
private fun ChapterProgressRow(
    state: ReadMenuUiState,
    onAction: (ReadMenuAction) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChapterStepButton(
            text = stringResource(R.string.previous_chapter),
            enabled = state.previousChapterEnabled,
            // 与滑块之间留一档 xs（4dp），别贴着滑块的 thumb
            modifier = Modifier.padding(end = AppSpacing.xs),
            onClick = { onAction(ReadMenuAction.PreviousChapter) },
        )
        // 进度条下面不再放「第 xx / xx 章 / 第 xx / xx 页」：一章内的页码对翻章没帮助，
        // 且这行已经顶着「目录 / 朗读 / 界面 / 设置」，多一行会把底栏顶高
        Slider(
            value = state.pageProgress.toFloat(),
            onValueChange = { onAction(ReadMenuAction.SeekPage(it.roundToInt())) },
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = AppSpacing.xs),
            valueRange = 0f..state.pageMax.coerceAtLeast(1).toFloat(),
            enabled = state.pageMax > 0,
            onValueChangeFinished = { onAction(ReadMenuAction.SeekPageCommit) },
        )
        ChapterStepButton(
            text = stringResource(R.string.next_chapter),
            enabled = state.nextChapterEnabled,
            // 与滑块之间留一档 xs（4dp），别贴着滑块的 thumb
            modifier = Modifier.padding(start = AppSpacing.xs),
            onClick = { onAction(ReadMenuAction.NextChapter) },
        )
    }
}

/** 四个动作：目录 / 朗读 / 界面 / 设置 */
@Composable
private fun MenuActionRow(
    state: ReadMenuUiState,
    onAction: (ReadMenuAction) -> Unit,
) {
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
            onClick = { onAction(ReadMenuAction.OpenChapterList) },
        )
        // 朗读：图标固定耳机（旧版 ivReadAloud 是静态 drawable，只换色不换图），
        // 运行中只是文字/图标染主色
        MenuActionItem(
            icon = Icons.Outlined.Headset,
            label = stringResource(R.string.read_aloud),
            active = state.readAloudRunning,
            modifier = Modifier.weight(1f),
            onLongClick = { onAction(ReadMenuAction.ShowReadAloudSetting) },
            onClick = { onAction(ReadMenuAction.ToggleReadAloud) },
        )
        MenuActionItem(
            icon = Icons.Outlined.FormatSize,
            label = stringResource(R.string.interface_setting),
            modifier = Modifier.weight(1f),
            onClick = { onAction(ReadMenuAction.OpenReadStyle) },
        )
        MenuActionItem(
            icon = Icons.Outlined.Settings,
            label = stringResource(R.string.setting),
            modifier = Modifier.weight(1f),
            onClick = { onAction(ReadMenuAction.OpenMoreSetting) },
        )
    }
}

/**
 * FAB 行里的单个方形按钮：M3 `FilledTonalIconButton`，激活态切 `FilledIconButton`。
 *
 * 激活态取 `primary/onPrimary` 而非 `primaryContainer/onPrimaryContainer`：沉浸式色板
 * （[readMenuColorScheme]）里 primary 跟阅读文字色走，而 `primaryContainer` 只是低 alpha
 * 的同色容器，在护眼绿 / 深色阅读背景上对比不够；primary 才是快照里对比明确的那一支。
 * 两态的 shape 与 state layer 全由 M3 提供，不再自绘底色与描边。
 */
@Composable
private fun MenuFab(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    active: Boolean = false,
) {
    if (active) {
        FilledIconButton(onClick = onClick, modifier = Modifier.size(FabSize)) {
            Icon(imageVector = icon, contentDescription = label)
        }
    } else {
        FilledTonalIconButton(onClick = onClick, modifier = Modifier.size(FabSize)) {
            Icon(imageVector = icon, contentDescription = label)
        }
    }
}

/**
 * 底部四个动作里的单项：按 M3 `NavigationBarItem` 的视觉口径排布——等宽、图标在上标签在下、
 * 激活态主色；这里只是动作行不是页面导航，所以不套真的 `NavigationBar`，直接取语义色与原生
 * state layer。
 *
 * [onLongClick] 只给「朗读」用（长按进朗读设置），其余项传 null 走普通点击。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MenuActionItem(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val contentColor = if (active) colors.primary else colors.onSurfaceVariant
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .then(
                if (onLongClick == null) {
                    Modifier.clickable(onClick = onClick)
                } else {
                    Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
                },
            )
            .padding(vertical = AppSpacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(imageVector = icon, contentDescription = label, modifier = Modifier.size(AppIcons.md), tint = contentColor)
        Spacer(modifier = Modifier.height(AppSpacing.xs))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(
                color = contentColor,
                fontFamily = LocalAppFonts.current.body,
            ),
            maxLines = 1,
            // 四项等宽挤在窄屏上，长语言（如德语）不配 ellipsis 会被硬切半个字
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 上一章 / 下一章：M3 `OutlinedButton`。
 *
 * [enabled] 为 false 时由原生按钮自己处理禁用态（不可点、置灰），不再在外层套 `alpha`——
 * 第一章没有上一章、最后一章没有下一章。[modifier] 给调用方微调位置用（如往中间平移一点）。
 */
@Composable
private fun ChapterStepButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(onClick = onClick, modifier = modifier, enabled = enabled) { Text(text = text) }
}

/** 遮罩色：固定半透明黑，深浅主题下都能把正文压下去 */
private val ScrimColor = Color.Black.copy(alpha = 0.36f)

/**
 * 顶栏「更多」：图标按钮 + 下拉面板。
 *
 * 条目由 [ReadMenuViewModel] 按当前书籍现算。**只放没画成顶栏图标的项**——
 * `showAsAction` 的几条（换源 / 刷新 / 离线缓存 / 本地书编码）已经在顶栏上了，
 * 再列进下拉就是同一动作两个入口，与旧版 ActionBar 的行为也不符（那几条是
 * `showAsAction="always"`，本来就不会落进 overflow）。
 *
 * 带 [ReadMenuEntry.submenu] 的项在原版是「长按工具栏图标」才出的子菜单，
 * 这里改成行尾箭头点开二级，避免长按不可发现。
 */
@Composable
private fun ReadMenuMoreButton(
    entries: List<ReadMenuEntry>,
    onItemClick: (Int) -> Unit,
) {
    var rootExpanded by remember { mutableStateOf(false) }
    var subMenu by remember { mutableStateOf<ReadMenuEntry?>(null) }
    // 顶栏已用图标表达的项不再重复出现在下拉里
    val overflowEntries = remember(entries) { entries.filterNot { it.showAsAction } }
    Box {
        IconButton(onClick = { rootExpanded = true }) {
            Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more), tint = MaterialTheme.colorScheme.onBackground)
        }
        // 高度交给 M3：按锚点下方可用空间自适应，有空位就整面板展开，
        // 空间不足时由 DropdownMenu 自身在可用范围内滚动，不顶满整屏
        DropdownMenu(
            expanded = rootExpanded || subMenu != null,
            onDismissRequest = {
                rootExpanded = false
                subMenu = null
            },
        ) {
            val current = subMenu
            if (current == null) {
                overflowEntries.forEachIndexed { index, entry ->
                    // 首个条目不画分隔线：原来的分组线是相对「换源」那几条算的，
                    // 把它们剔掉后首条会顶出一条悬空的分隔线
                    if (entry.separatorBefore && index > 0) HorizontalDivider()
                    ReadMenuDropItem(
                        entry = entry,
                        onOpenSubmenu = { subMenu = it },
                        onItemClick = onItemClick,
                    )
                }
            } else {
                current.submenu.forEach { entry ->
                    ReadMenuDropItem(
                        entry = entry,
                        onOpenSubmenu = {},
                        onItemClick = onItemClick,
                    )
                }
            }
        }
    }
}

/**
 * 下拉里的单条：复选 / 二级入口 / 普通点击。
 *
 * 复选项直接回传 id——勾选态由 Activity 处理完写回 `MenuItem`，下一帧快照再带回来，
 * 避免 Compose 先行改本地状态、与真实的业务状态脱节。
 */
@Composable
private fun ReadMenuDropItem(
    entry: ReadMenuEntry,
    onOpenSubmenu: (ReadMenuEntry) -> Unit,
    onItemClick: (Int) -> Unit,
) {
    when {
        entry.submenu.isNotEmpty() -> DropdownMenuItem(text = { Text(entry.title) }, trailingIcon = {
            Icon(imageVector = Icons.Outlined.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }, onClick = { onOpenSubmenu(entry) })

        entry.checkable -> DropdownMenuItem(text = { Text(entry.title) }, leadingIcon = { Checkbox(checked = entry.checked, onCheckedChange = null) }, onClick = { onItemClick(entry.id) })

        else -> DropdownMenuItem(text = { Text(text = entry.title) }, onClick = { onItemClick(entry.id) })
    }
}

/** 书源胶囊 + 下拉（登录 / 付费 / 编辑书源 / 禁用书源），替代旧版锚在胶囊上的 PopupMenu */
@Composable
private fun ReadMenuSourceChip(
    name: String,
    entries: List<ReadMenuEntry>,
    onItemClick: (Int) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        AssistChip(
            onClick = { expanded = true },
            label = {
                Text(
                    text = name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            // 旧版胶囊 maxWidth 120dp；顶栏这一行还要挤下自定义按钮与「更多」，收窄一点
            modifier = Modifier.widthIn(max = 96.dp),
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            entries.forEach { entry ->
                DropdownMenuItem(text = { Text(text = entry.title) }, onClick = { onItemClick(entry.id) })
            }
        }
    }
}

/**
 * 预览：菜单的静态样子。
 *
 * 真机走 `ReadMenuRoute`（接 `ReadMenuViewModel`），这里只喂一份假状态做视觉回归。
 * 第二个预览按宽屏（840dp）验底部段满宽排布（与顶栏一致）。
 */
@Preview(showBackground = true, widthDp = 400, heightDp = 800)
@Preview(name = "宽屏（平板/横屏）", showBackground = true, widthDp = 840, heightDp = 800)
@Composable
private fun ReadMenuScreenPreview() {
    LegadoTheme {
        ReadMenuScreen(
            state = ReadMenuUiState(
                visible = true,
                bookName = "示例书籍",
                chapterTitle = "第一章 章节标题",
                chapterUrl = "https://example.com/1",
                sourceName = "示例书源",
                showCustomButton = true,
                brightness = 160,
                pageProgress = 3,
                pageMax = 12,
            ),
            onAction = {},
        )
    }
}

/** 亮度取值域（与 `SeekBar max=255` 一致） */
private val BrightnessRange = 0f..255f

/** FAB 直径 */
private val FabSize = 40.dp

/** 顶栏图标按钮边长——书名也与它等高 */
private val TopBarIconSize = 36.dp

/** 竖亮度条宽度（旧版 `ll_brightness` 的 wrap_content：24dp 图标 + 8dp 边距 ≈ 40dp） */
private val BrightnessStripWidth = 48.dp

/**
 * 竖亮度条圆角。
 *
 * **故意不跟主题圆角档位**：这是浮在
 * 正文上的一条窄条（48dp 宽），全局圆角默认 12dp、主题还能调到 0~24dp，圆角一大整条会显
 * 得厚。沿用旧版 5dp，与「贴正文的浮层」这一定位一致。
 */
private val BrightnessStripRadius = 5.dp

/**
 * 竖亮度条底色透明度。
 *
 * 同样**故意不跟令牌**：旧版写死 `@color/transparent30`，0.3 是「能看出是条、又不挡住正文」
 * 的实测值；亮度条底色本身已跟随阅读背景（沉浸式时取换槽位后的 `background`），只差透明度
 * 这一项，给它加滑杆没有对应场景。
 */
private const val BrightnessStripAlpha = 0.3f
