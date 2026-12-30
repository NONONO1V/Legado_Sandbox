@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.legado.app.ui.book.info.compose
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.Scaffold
import io.legado.app.ui.theme.appRadius
import androidx.compose.material3.Surface

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookSource
import io.legado.app.help.config.AppConfig
import io.legado.app.model.BookCover
import io.legado.app.ui.widget.components.M3Chip
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.ripple
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.widget.components.AppBookCover
import io.legado.app.ui.widget.components.navigationBarBottomInset
import io.legado.app.ui.widget.text.ScrollTextView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import io.legado.app.ui.theme.AppIcons
import androidx.compose.foundation.layout.size

/**
 * 下拉刷新指示器的驻留时长。
 *
 * 本页的 `refreshBook()` 在后台跑完全程、**没有完成回调**：ViewModel 的成功分支发
 * `bookData`、失败分支只 `toastOnUi(R.string.error_get_book_info)` 且「无书源」还直接
 * return——用 data 驱动的 `isRefreshing` 在失败时会永久转下去。故与 `BookshelfScreen`
 * 的同类后台场景同一口径：抬手后由协程计时自动收起，值与它保持一致（600ms）。
 */
private const val RefreshSpinnerMs = 600L

/**
 * 头部小封面尺寸（方向三：旧 176dp 大封面 hero 区改为紧凑头部）。
 *
 * 72×96 与旧封面卡 110×160 同比例（0.6875），圆角沿用旧值 5dp；
 * 阴影跟随「显示封面阴影」开关（同旧 `iv_cover_c` 口径）。
 */
private val HeaderCoverWidth = 72.dp
private val HeaderCoverHeight = 96.dp
private val HeaderCoverCornerRadius = 5.dp

/**
 * 书籍详情页 Compose 入口。
 *
 * **方向三「底部常驻操作栏」重设计**（2026-10-24，替代此前的逐值复刻版布局）：
 * 旧版是「176dp 大封面 hero（模糊底图 + 32% 黑罩 + 弧形内容底）+ 独立书名行 +
 * 7 行信息面板 + 旧底部两枚文字按钮」，首屏被元数据占满、简介被挤到折叠线下、
 * CTA 随滚动消失。重设计后：
 * - **紧凑头部**：小封面（72×96）+ 书名 + 作者元数据行 + 分类 chips，一屏顶部
 *   即进入正文信息；删除模糊底图 / 黑罩 / 弧形遮罩 / 横屏双栏，页面回归常规
 *   不透明背景（顶栏改默认样式，不再 transparent 露封面）；
 * - **简介卡**：卡片级「收起/展开」（默认全展开，同旧版），卡片级折叠不依赖
 *   文本行数截断，故纯文本 / usehtml / md / useweb 四形态通用；
 * - **信息面板 7 → 3 行**：阅读（当前章节 + 最新章节 + 阅读记录，整行进目录）、
 *   分组 · 标签（合并一行，subtitle 槽）、来源（换源）；作者入口移头部元数据行，
 *   全部旧入口一个不减；**这 3 行自 2026-12 起常驻在底部操作栏上方**，不再随内容滚动；
 * - **底部常驻操作栏**：书架（图标 + 状态文字）+ 开始/继续阅读（主按钮）；
 *   其上方承载上述 3 行信息面板，两段之间与滚动内容之间各画一条分隔线。
 *
 * 保留不变：四形态简介（[BookInfoIntroSection]）、作者其他作品
 * （[BookInfoAuthorOtherWorksSection]）、顶栏 19 项菜单（[BookInfoTopBarActions]）、
 * 下拉刷新（[PullToRefreshBox]）、根布局清简介选中态手势、LiveData 桥接
 * （Controller 由宿主 observe，Screen 只读 Compose 状态并回调 [BookInfoActions]）。
 *
 * @param controller 页面状态持有者（LiveData 桥接由宿主完成）
 * @param actions 平台操作回调（弹窗/导航/菜单动作，实现在宿主）
 */
@Composable
fun BookInfoScreen(
    controller: BookInfoController,
    actions: BookInfoActions,
    modifier: Modifier = Modifier,
) {
    // 当前简介 TextView（文本形态才有），供根布局在按下时清选中态——
    // 对应旧宿主 dispatchTouchEvent 的 initIntroView + currentFocus 判定。
    // 持 MutableState 本身（不用 by 委托）：简介分支要往这里注册/反注册，
    // 且要作为 MutableState 传给 BookInfoIntroSection
    val introTextViewState = remember { mutableStateOf<ScrollTextView?>(null) }
    Box(
        modifier = modifier
            .fillMaxSize()
            // 重设计后页面是常规不透明底（旧版底下垫的是模糊封面 + 黑罩，
            // Scaffold 容器设为透明，故根布局铺 MaterialTheme.colorScheme.background）
            .background(MaterialTheme.colorScheme.background)
            // 旧宿主 dispatchTouchEvent：ACTION_DOWN 时若简介 TextView 有选中态即 clearFocus
            // （选中态下点页面任意处都能取消选择）。Initial 派发只观察不消费，
            // 不影响子节点的点击与滚动手势
            .pointerInput(introTextViewState) {
                // awaitPointerEvent 是 AwaitPointerEventScope 成员（PointerInputScope 没有），
                // 需经 awaitPointerEventScope 取得该接收者（仓里 ExploreShowListContent 的
                // 手势块同理包在 awaitEachGesture 里，其 block 接收者即 AwaitPointerEventScope）
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        val textView = introTextViewState.value ?: continue
                        if (textView.hasSelection()) {
                            textView.clearFocus()
                        }
                    }
                }
            },
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    // 旧版 TitleBar 的 app:title="@string/book_info"：静态「书籍信息」
                    title = { Text(text = stringResource(R.string.book_info), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                    navigationIcon = {
                        IconButton(onClick = actions.onBackClick) {
                            Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                        }
                    },
                    // 旧 book_info.xml 19 个可动作项（3 项 ifRoom 图标 + 16 项 overflow），
                    // 详见 BookInfoTopBarActions；迁移到 M3 TopAppBar 时不能漏挂此槽位，
                    // 漏挂会让右侧自定义按钮 / 编辑 / 分享 / 更多图标全部消失。
                    actions = {
                        BookInfoTopBarActions(controller = controller, actions = actions)
                    },
                )
            },
            // 方向三：底部操作栏常驻，横竖屏同一布局（旧横屏双栏与内嵌动作栏已删除）
            bottomBar = { BookInfoBottomBar(controller = controller, actions = actions) },
        ) { paddingValues ->
            BookInfoContent(
                controller = controller,
                actions = actions,
                introTextViewState = introTextViewState,
                modifier = Modifier.padding(paddingValues),
            )
        }
    }
}

/**
 * 内容区：紧凑头部 → 简介卡 → 作者其他作品，外套下拉刷新容器。
 *
 * 3 行信息面板不在这里——它已常驻在底部操作栏上方（[BookInfoBottomBar]）。
 *
 * 下拉刷新的驻留时机见 [RefreshSpinnerMs]；overscroll 必须置空工厂
 * （官方 PullToRefreshBox 同样依赖关掉平台 overscroll，否则下拉位移被拉伸弧吃掉），
 * 否则下拉位移被平台拉伸弧吃掉、指示器不出现。
 *
 * 旧版「内容底铺满视口」（fillViewport + v_spacer_bottom）不再需要：页面根已铺
 * 不透明背景，内容超高时自然撑高可滚。
 */
@Composable
private fun BookInfoContent(
    controller: BookInfoController,
    actions: BookInfoActions,
    introTextViewState: MutableState<ScrollTextView?>,
    modifier: Modifier = Modifier,
) {
    // 下拉刷新状态。必须真实、**不可写成 false 常量**——PullToRefreshBox 的指示器
    // 进/出刷新态由 isRefreshing 驱动，恒 false 时 onRefresh 后再也进不了转圈态
    // 收起时机见 [RefreshSpinnerMs] 的说明
    var refreshing by remember { mutableStateOf(false) }
    val refreshScope = rememberCoroutineScope()
    // 简介卡折叠态（方向三新增）：默认全展开（同旧版），收起是卡片级折叠
    var introCollapsed by remember { mutableStateOf(false) }
    CompositionLocalProvider(LocalOverscrollFactory provides null) {
        PullToRefreshBox(
            isRefreshing = refreshing,
            modifier = modifier,
            onRefresh = {
                refreshing = true
                actions.onRefreshMenuClick()
                // 后台刷新无完成回调，转一小会儿自动收起（与 BookshelfScreen 同口径）
                refreshScope.launch {
                    delay(RefreshSpinnerMs)
                    refreshing = false
                }
            },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
            ) {
                BookInfoHeader(controller = controller, actions = actions)
                BookInfoIntroCard(
                    intro = controller.introText,
                    book = controller.book,
                    bookSource = controller.introBookSource,
                    actions = actions,
                    introTextViewState = introTextViewState,
                    collapsed = introCollapsed,
                    onToggle = { introCollapsed = !introCollapsed },
                )
                // 3 行信息面板（目录 / 分组·标签 / 来源）已移到底部常驻区，
                // 见 [BookInfoBottomBar]：换组、换源、进目录都不必再滑过简介
                // 作者其他作品（旧 ll_author_other_works：简介区之后）
                BookInfoAuthorOtherWorksSection(
                    visible = controller.authorOtherWorksVisible,
                    state = controller.authorOtherWorksState,
                    onRefresh = actions.onSearchAuthorOtherWorks,
                    onShowBookInfo = actions.onShowBookInfo,
                    onAddToShelf = actions.onAddToShelf,
                    getShelfState = controller::getBookShelfState,
                )
                // 底部呼吸空间：常驻操作栏在布局流内（不遮挡），但最后一项贴太近
                Spacer(modifier = Modifier.height(AppSpacing.sm))
            }
        }
    }
}

/**
 * 紧凑头部（方向三）：小封面 + 书名 + 作者元数据行 + 作者行下的分类 chips。
 *
 * 取代旧「176dp 大封面 hero（模糊底图 + 弧形 + 封面卡）+ 独立书名行 + 独立分类行」。
 * 封面点击 / 长按、书名点击 / 长按、作者点击 / 长按、chips 点击 / 长按全部保留
 * （旧封面卡与书名行的两个监听原样搬来）。
 *
 * 书名 maxLines=2 + 默认截断：旧 `tvName` 是单行 HSV（放得下居中、放不下横滚），
 * 但头部书名左侧被小封面占位、滚动起点固定，没有那套两全需求，不搬 ScrollNode 方案。
 *
 * 分类 chips 在文字列内、作者行之下（与书名作者同左对齐，过长换行）：
 * 旧版是封面下方整行 LabelsBar，见 [BookInfoKindsRow]。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookInfoHeader(
    controller: BookInfoController,
    actions: BookInfoActions,
    modifier: Modifier = Modifier,
) {
    val fonts = LocalAppFonts.current
    val book = controller.book ?: return
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = AppDimens.screenPadding,
                    end = AppDimens.screenPadding,
                    top = AppSpacing.md,
                    // chips 挪进文字列后，头部底部间距由本行承担（旧版是
                    // kinds 行 contentPadding 的 bottom=xs）
                    bottom = AppSpacing.xs,
                ),
        ) {
            // 小封面：阴影与卡底跟随「显示封面阴影」开关（旧 iv_cover_c 口径）；
            // 换封面（同实例改 customCoverUrl）不触发重组，靠 coverEpoch 整树重建
            key(controller.coverEpoch) {
                AppBookCover(
                    name = book.name,
                    author = book.getRealAuthor(),
                    coverPath = BookCover.getDisplayCover(book),
                    galleryIdentity = book.bookUrl,
                    contentDescription = stringResource(R.string.img_cover),
                    sourceOrigin = book.origin,
                    cornerRadius = HeaderCoverCornerRadius,
                    modifier = Modifier
                        .width(HeaderCoverWidth)
                        .height(HeaderCoverHeight)
                        .then(
                            if (AppConfig.bookCoverShadow) {
                                Modifier.shadow(8.dp, RoundedCornerShape(HeaderCoverCornerRadius))
                            } else {
                                Modifier
                            },
                        )
                        // 点击涟漪裁成圆角（shadow 的默认 clip 只在开阴影时生效）
                        .clip(RoundedCornerShape(HeaderCoverCornerRadius))
                        .combinedClickable(
                            interactionSource = null,
                            indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                            onClick = actions.onChangeCoverClick,
                            onLongClick = actions.onShowCoverPhoto,
                        ),
                )
            }
            Spacer(modifier = Modifier.width(AppSpacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = book.name,
                    // 旧 tv_name 18sp（约等于 titleMedium 档）
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface),
                    maxLines = 2,
                    modifier = Modifier
                        .clip(RoundedCornerShape(appRadius()))
                        .combinedClickable(
                            interactionSource = null,
                            indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                            onClick = actions.onBookNameClick,
                            onLongClick = actions.onBookNameLongClick,
                        ),
                )
                Spacer(modifier = Modifier.height(AppSpacing.xs))
                // 作者元数据行（旧作者行的入口：点击 / 长按转搜索）
                Text(
                    text = book.getRealAuthor(),
                    // 与书名同字号（titleLarge），字重降为 Normal 以区分层级
                    style = MaterialTheme.typography.titleLarge.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = fonts.body,
                        fontWeight = FontWeight.Normal,
                    ),
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(appRadius()))
                        .combinedClickable(
                            interactionSource = null,
                            indication = ripple(color = MaterialTheme.colorScheme.onSurfaceVariant),
                            onClick = actions.onAuthorClick,
                            onLongClick = actions.onAuthorLongClick,
                        ),
                )
                Spacer(modifier = Modifier.height(AppSpacing.xs))
                // 分类 chips：作者行之下、与书名作者同左对齐（文字列内），
                // 过长自动换行。旧版是封面下方整行 LabelsBar（放得下居中/放不下横滚），
                // 方向三初版原样搬了整行；按用户口径挪进来并改为换行
                BookInfoKindsRow(
                    kinds = controller.kinds,
                    clickable = controller.kindsClickable,
                    onKindClick = actions.onKindClick,
                    onKindLongClick = actions.onKindLongClick,
                )
            }
        }
    }
}

/**
 * 分类 chips 行（旧 `lb_kind` LabelsBar 的 Compose 版）。
 *
 * 与旧版及方向三初版的差异：**不再横滚**。旧 LabelsBar 与初版 Compose 都是
 * 「放得下居中、放不下整行横滚」的两全写法；现按用户口径挪进头部文字列、
 * 与书名作者同左对齐，标签过长时 [FlowRow] 自动换行——多行自然撑高头部，
 * 不截断、不横滚。水平间距沿用旧行内 chip 间距（sm），换行行距取 xs。
 *
 * 空列表整行隐藏不留白（旧 upKinds 的 `lbKind.gone()`）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BookInfoKindsRow(
    kinds: List<String>,
    clickable: Boolean,
    onKindClick: (String) -> Unit,
    onKindLongClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (kinds.isEmpty()) return
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
        kinds.forEach { kind ->
            M3Chip(
                text = kind,
                selected = false,
                onClick = { if (clickable) onKindClick(kind) },
                onLongClick = if (clickable) {
                    { onKindLongClick(kind) }
                } else {
                    null
                },
            )
        }
    }
}

/**
 * 简介卡（方向三）：标题行 + 「收起/展开」+ 四形态简介内容。
 *
 * **默认全展开**（同旧版，旧版没有折叠）；「收起」是**卡片级**折叠——内容整体离开
 * 组合，不依赖文本行数截断，故纯文本 / usehtml / md / useweb 四形态通用
 * （usehtml 的 Markwon、useweb 的池化 WebView 都不做 maxLines 截断）。
 * 收起时 useweb 的 WebView 随 onRelease 归还池，展开时重建（用户主动操作，可接受）。
 *
 * 卡内边距口径：标题行左右 8dp 与简介文字左侧（旧 ScrollTextView 的
 * paddingStart=8dp）对齐；展开态底部间距由各形态自带的 paddingBottom 承担，
 * 收起态（无内容）补在标题行上。
 */
@Composable
private fun BookInfoIntroCard(
    intro: String?,
    book: Book?,
    bookSource: BookSource?,
    actions: BookInfoActions,
    introTextViewState: MutableState<ScrollTextView?>,
    collapsed: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fonts = LocalAppFonts.current
    // 书籍未加载：旧 showBookIntro 尚未执行，整卡不渲染
    if (book == null) return
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = AppDimens.screenPadding)
            .padding(top = AppSpacing.sm, bottom = AppSpacing.sm)
            .clip(RoundedCornerShape(appRadius()))
            .background(MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = AppSpacing.sm,
                    end = AppSpacing.sm,
                    top = AppSpacing.sm,
                    // 展开态简介自带 8dp 上边距（BookIntroAndroidView），收起态才需要底部间距
                    bottom = if (collapsed) AppSpacing.sm else 0.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                // 用 intro（「简介」）而非 book_intro（「内容简介」）：
                // 后者同时是空简介的占位文案，标题与占位会重复显示同一句
                text = stringResource(R.string.intro),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontFamily = fonts.heading,
                ),
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = stringResource(if (collapsed) R.string.expand else R.string.collapse),
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.primary,
                    fontFamily = fonts.body,
                ),
                modifier = Modifier
                    .clip(RoundedCornerShape(AppSpacing.xs))
                    .clickable { onToggle() }
                    .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
            )
        }
        if (!collapsed) {
            BookInfoIntroSection(
                intro = intro,
                book = book,
                bookSource = bookSource,
                actions = actions,
                introTextViewState = introTextViewState,
            )
        }
    }
}

/**
 * 3 行信息面板（方向三，旧 7 行的合并形态）。
 *
 * 旧 7 行逐个对照新落点（**入口一个不减**）：
 * - 旧作者行 → 头部元数据行（点击 / 长按转搜索，[BookInfoHeader]）；
 * - 旧最新章节行 + 旧目录行 + 旧阅读记录行 → **行 1「阅读」**：title 取目录文案
 *   （`toc_s` 含当前章节），subtitle 拼最新章节 + 阅读记录；整行进目录
 *   （旧目录行只有行尾按钮可点，这里整行可点），行尾「查看」进阅读记录页
 *   （旧阅读记录行的行尾按钮）；webFile 时目录入口整体隐藏（旧 `showToc`
 *   同款判定），行 1 退化为纯信息展示；
 * - 旧分组行 + 旧标签行 → **行 2「分组 · 标签」**：title 分组、subtitle 标签，
 *   整行改分组（旧分组行行尾按钮），行尾「设置标签」（旧标签行行尾按钮）；
 * - 旧来源行 → **行 3「来源」**：整行跳书源编辑，行尾「换源」，原样保留。
 *
 * 分隔线只画到可见末行（设置面板既定样式：行内有分隔线，
 * 旧版平铺无分隔线是组件化既定偏差）。
 *
 * **常驻位置**：自 2026-12 起挂载在 [BookInfoBottomBar] 的顶部，与「继续阅读」
 * 同屏，不再随内容滚动。代价是常驻高度多出 3 行左右，短屏下首屏可见内容变少；
 * 换来的是换组 / 换源 / 进目录三个高频动作不必先滑过简介。
 */
@Composable
private fun BookInfoInfoPanel(
    controller: BookInfoController,
    actions: BookInfoActions,
    modifier: Modifier = Modifier,
) {
    val book = controller.book ?: return
    val toc = controller.tocText
    val lasted = controller.lastedText
    val readRecord = controller.readRecordText
    val group = controller.groupText
    val tag = controller.tagText
    // 行 1：目录文案优先（webFile / 加载失败时为 null），回退最新章节文案
    val row1Title = toc ?: lasted
    // 行 1 副标题：有目录文案时才拼最新章节（避免与 title 重复），阅读记录按开关拼接
    val row1Subtitle = buildList {
        if (toc != null) lasted?.let { add(it) }
        readRecord?.let { add(it) }
    }.joinToString(" · ").takeIf { it.isNotBlank() }
    // 目录入口：旧 showToc = !isWebFile && toc != null
    val showTocEntry = !controller.isWebFile && toc != null
    // 行 2：分组或标签任一有值即显示（标签开关关掉时只剩分组）
    val showRow2 = group != null || tag != null
    Surface(
        modifier = modifier
            .padding(horizontal = AppDimens.screenPadding)
            .padding(top = AppSpacing.sm, bottom = AppSpacing.sm),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.medium,
    ) {
        Column {
            if (row1Title != null) {
                ListItem(
                    headlineContent = {
                        Text(
                            text = row1Title,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Medium,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    supportingContent = (row1Subtitle)?.takeIf { it.isNotBlank() }?.let { sub ->
                        {
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    leadingContent = {
                        Icon(
                            imageVector = if (showTocEntry) Icons.Outlined.Navigation else Icons.Outlined.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(AppIcons.md),
                        )
                    },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (readRecord != null) {
                                TextButton(onClick = actions.onReadRecordClick, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.view_read_record)) }
                            }
                        }
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(
                        interactionSource = null,
                        indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                        enabled = true,
                        onClick = { (if (showTocEntry) actions.onTocClick else null)?.invoke() },
                    ),
                )
            }
            if (showRow2) {
                ListItem(
                    headlineContent = {
                        Text(
                            text = group ?: stringResource(R.string.no_group),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Medium,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    supportingContent = (tag)?.takeIf { it.isNotBlank() }?.let { sub ->
                        {
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Outlined.LibraryBooks,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(AppIcons.md),
                        )
                    },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (tag != null) {
                                TextButton(onClick = actions.onSetTagClick, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.set_book_tag)) }
                            }
                        }
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(
                        interactionSource = null,
                        indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                        enabled = true,
                        onClick = { (actions.onChangeGroupClick)?.invoke() },
                    ),
                )
            }
            ListItem(
                headlineContent = {
                    Text(
                        text = stringResource(R.string.origin_show, book.originName),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Medium,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                leadingContent = {
                    Icon(
                        imageVector = Icons.Outlined.Public,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(AppIcons.md),
                    )
                },
                trailingContent = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = actions.onChangeSourceClick, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.change_origin)) }
                    }
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(
                    interactionSource = null,
                    indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                    enabled = true,
                    onClick = { (actions.onOriginClick)?.invoke() },
                ),
            )
        }
    }
}

/**
 * 底部常驻区：3 行信息面板（目录 / 分组·标签 / 来源）+ 书架 + 开始/继续阅读。
 *
 * 与旧版 `fl_action` 的差异：
 * - **常驻**：旧 XML 的 `fl_action` 本就钉在页面底部；Compose 迁移版做成 scaffold
 *   bottomBar 后反而在横屏摘除（内嵌右栏底）。方向三起横竖屏统一挂 bottomBar，
 *   CTA 永不消失；
 * - **书架从文字按钮改为图标 + 状态文字**：不在架 `BookmarkPlus` + 「放入书架」，
 *   在架 `Bookmark` + 「删除书籍」（后者是点击行为语义，文案沿用旧 shelfButtonText
 *   的两个字符串，不新增）；
 * - **主按钮文案按在架状态二选一**：不在架「开始阅读」（`start_read`）、在架
 *   「继续阅读」（`continue_read`，字符串资源已存在）；
 * - **overflow 只在顶栏**：方向三初版底栏曾有与顶栏共用的「更多」钮，后按
 *   用户口径删除（顶栏已有下拉菜单，底栏不重复放）；[BookInfoOverflowMenu]
 *   随之只剩顶栏一个锚点。
 *
 * 纯色底 + 两条分隔线（旧 `fl_action` 是 `@color/background_menu` 实底 +
 * `bg_divider_line`）：本页底下就是页面背景，底栏同色，没有线分不出
 * 「内容底」「信息面板」「固定动作栏」三段。信息面板那条线是常驻改造后新增的。
 * 按钮行内边距口径与缓存管理页底部栏一致
 * （`AppDimens.screenPadding` + `navigationBarBottomInset`）。
 */
@Composable
private fun BookInfoBottomBar(
    controller: BookInfoController,
    actions: BookInfoActions,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // 3 行信息面板常驻在操作栏上方：原先跟简介一起滚动，换分组 / 换源 / 进目录
        // 都要先滑到简介末尾；钉到这里后与「继续阅读」同屏可见。
        // 上下各一条分隔线把「滚动内容 | 信息面板 | 操作按钮」三段分开——
        // 面板本身是卡片，不画线时滚到底的内容会贴着卡片上沿，像被裁了一半。
        HorizontalDivider()
        BookInfoInfoPanel(controller = controller, actions = actions)
        HorizontalDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = AppDimens.screenPadding,
                    end = AppDimens.screenPadding,
                    top = AppSpacing.sm,
                    bottom = AppSpacing.sm + navigationBarBottomInset,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            BookInfoShelfButton(
                inBookshelf = controller.inBookshelf,
                onClick = actions.onShelfClick,
            )
            Button(onClick = actions.onReadClick, modifier = Modifier.weight(1f).height(36.dp)) {
                Text(
                    text = if (controller.inBookshelf) {
                        stringResource(R.string.continue_read)
                    } else {
                        stringResource(R.string.start_read)
                    },
                )
            }
        }
    }
}

/**
 * 底部栏书架按钮：图标 + 状态文字（竖排，48dp 宽）。
 *
 * 图标与 tint 表意在架状态（不在架 `BookmarkPlus` + muted，在架 `Bookmark` +
 * 主题强调色），文字表点击行为（「放入书架」/「删除书籍」，旧底部栏同款字符串）。
 * 自绘而不用按钮：底部栏两个槽位里另一个是主按钮，文字按钮在这里
 * 会破坏「图标钮 + 主按钮」的节奏；48dp 触达区域 + 垂直双元素也是常见底栏口径。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookInfoShelfButton(
    inBookshelf: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fonts = LocalAppFonts.current
    Column(
        modifier = modifier
            .width(48.dp)
            .clip(RoundedCornerShape(AppSpacing.sm))
            .combinedClickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = onClick,
            )
            .padding(vertical = AppSpacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(imageVector = if (inBookshelf) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkAdd, contentDescription = null, tint = if (inBookshelf) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = if (inBookshelf) {
                stringResource(R.string.remove_from_bookshelf)
            } else {
                stringResource(R.string.add_to_bookshelf)
            },
            style = MaterialTheme.typography.bodySmall.copy(
                color = if (inBookshelf) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = fonts.body,
            ),
            maxLines = 1,
        )
    }
}
