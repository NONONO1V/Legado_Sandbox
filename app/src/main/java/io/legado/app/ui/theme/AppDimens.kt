package io.legado.app.ui.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 全局 Compose 尺寸令牌（theme-styles.md §7.2）。
 *
 * 这里是 Compose 侧所有 dp 值的唯一定义处：Composable 体内禁止再裸写 `12.dp` / `16.dp`。
 * 原先分散在各 Feature 的 `PageDimens`（精准管理、下载管理等页面就近定义）已并入此处，
 * 新增尺寸一律追加到本对象，不要再另起一个平行对象。
 *
 * 字号不在此定义：文本一律走 `MaterialTheme.typography` 语义样式（选档对照见 theme-styles.md §7.4，
 * 界面字体织入见 AppTypography.kt）。
 */
object AppDimens {

    /**
     * 内容超出一屏、需要翻页的贴底面板的高度占屏比（80%）。
     *
     * 唯一真源，但**不是全局强制**：`FragmentDialogSurface(bottomAligned)` 与
     * `setupReadConfigWindow` 两处固定窗口宿主 clamp 到这个值（调用点写的比例只表示「期望值」）；
     * 底部面板 / 抽屉按内容收缩、默认不套，由确实需要翻页的调用点显式传
     * `maxHeightFraction`（如底栏外观页 `M3Sheet`）。改前能完整显示的面板（阅读菜单「界面」页）
     * 保持原上限，别被统一档位压成滚动列表。
     * 内容少仍按内容收缩（上限而非固定高度）；内容含 `LazyColumn` / `weight` 的面板需要
     * 确定高度，由宿主把窗口或内容区定在 80% 再让内容在其中滚动。
     * **只给内容超出一屏、需要翻页的面板用**：`ScrollArea` 是配置弹窗的统一骨架，
     * 有没有滚动容器不能当判据。内容能一屏显示完的紧凑面板（自动阅读、下划线宽度、
     * 漫画色彩滤镜 / 快捷设置 / 墨水屏等）保持自己的 0.35~0.55，clamp 是上限不会撑高它们。
     * 2026-12-16 由 0.6f 全局放宽到 0.8f（底栏外观页原局部 0.8f 特例随之撤销）。
     * 见 `theme-styles.md` §7.36、§7.38。
     */
    const val PANEL_MAX_HEIGHT_FRACTION = 0.8f

    // ── 通用整页列表 ──

    /** 整页列表（精准管理、下载管理等）的四周内边距 */
    val screenPadding: Dp = 16.dp

    /** 整页列表中卡片之间的纵向间距 */
    val cardSpacing: Dp = 12.dp

    // ── 内嵌 Tab 页（主界面书架 / 发现 / 我的）──

    /** Tab 页分组面板的左右外边距，比整页列表窄，让面板更贴近屏幕边缘 */
    val panelHorizontalPadding: Dp = 12.dp

    /**
     * 相邻分组面板之间的纵向间距。
     *
     * 取 12dp（`AppSpacing.md`）而不是 10dp：本文件所有间距一律 4dp 栅格，
     * 10dp 是唯一一个破栅格的值，跨页拼在一起时与其它 12dp 的间隙对不齐。
     */
    val panelSpacing: Dp = 12.dp

    /** 分组面板首个面板距列表顶部的间距 */
    val panelTopPadding: Dp = 8.dp

    // ── 设置行高度两档 ──

    /**
     * 无副标题的设置行高度。
     *
     * 与 `AppSpacing.listItemMinHeight` 同为 48dp（无障碍最小命中区），这里单列一份，
     * 是为了让「有 / 无副标题」两档放在一起能看出关系。
     */
    val settingsRowHeight: Dp = 48.dp

    /**
     * 有副标题的设置行高度。
     *
     * 实测内容高 = 标题 20 + 间距 2 + 副标题 16 + 上下内边距 8×2 = 54dp，取 4dp 栅格的 56dp。
     * **同一分组内必须只有一档**：混着放行距节奏会突变，扫视时会被读成两组。
     */
    val settingsRowHeightWithSubtitle: Dp = 56.dp

    /**
     * 行尾图标按钮（如 Web 服务行的「⋯」）的命中区边长。
     *
     * 无障碍要求独立控件 ≥44dp；图标按钮默认 36dp，直接放进 48dp 高的行会不够点。
     */
    val settingsTrailingButtonSize: Dp = 44.dp

    /** 面板描边与行分隔线的粗细 */
    val dividerThickness: Dp = 1.dp

    // ── 缓存管理页 ──

    /** 缓存卡片的内边距 */
    val manageCardPadding: Dp = 12.dp

    /** 缓存卡片内各行的纵向间距 */
    val manageRowSpacing: Dp = 6.dp

    /** 卡片操作按钮的高度与最小宽度（48dp 同时满足无障碍最小命中区） */
    val manageActionHeight: Dp = 34.dp
    val manageActionMinWidth: Dp = 48.dp

    /** 卡片操作按钮之间的间距 */
    val manageActionSpacing: Dp = 8.dp

    /** 操作按钮的左右内边距 */
    val manageActionPaddingHorizontal: Dp = 10.dp

    /** 禁用状态文字的不透明度（卡片操作按钮与批量按钮共用） */
    const val DISABLED_CONTENT_ALPHA = 0.45f

    /** 缓存列表卡片封面的宽高（3:4） */
    val manageCoverWidth: Dp = 60.dp
    val manageCoverHeight: Dp = 80.dp

    /** 章节弹窗的章节行最小高度 */
    val manageChapterRowHeight: Dp = 52.dp

    /**
     * Tab 行的垂直区段间隔（10dp），标签栏统一按上下对称 `padding(vertical = this)` 使用。
     * 名字里的 `Top` 是历史命名：最初只用于「Tab 与顶栏之间」的单侧 `top`。
     *
     * 采用者：存储管理 / 下载管理 / 编辑配色三页。三页都遵守「Tab 的 `bottom` 与紧随列表的
     * `contentPadding(top)` 二选一」——Tab 已给 bottom，列表就不再补 top。
     * 水平缩进各页自定（两页管理页 `screenPadding`(16dp)、编辑配色页 `AppSpacing.md`(12dp)），
     * 见 `docs/project-rules/compose/theme-styles.md` §7.33。
     */
    val manageTabTopPadding: Dp = 10.dp

    // ── 空态（图标槽）──

    /**
     * 空态插图尺寸。
     *
     * 阅读记录 / 网址记录 / 存储管理三页的空态图标原来各写各的（48 / 64 / 24dp），
     * 统一到 48dp：比 AppIcons.lg（24dp）有「插图」的存在感，又不至于像 64dp 那样抢标题。
     */
    val emptyStateIconSize: Dp = 48.dp

    /**
     * 状态小圆点直径（统一 8dp）。
     *
     * 原为「顶栏图标右上角的徽标点」而设，采用者：书源管理页的「发现状态」点、
     * 网址记录页的「有筛选条件」点、模块状态页列表行首的运行状态点。
     * 尺寸一致所以共用一个槽位，不要再按页各写一个 8dp / 10dp。
     */
    val statusDotSize: Dp = 8.dp

    // ── 阅读记录页 ──

    /** 「合并同名书」弹窗候选列表的最大高度，超出后列表内滚动，避免撑破弹窗 */
    val readRecordMergeCandidatesMaxHeight: Dp = 240.dp

    /** 时间轴竖线轨宽（圆点与时间列都在这条轨里居中） */
    val readRecordTimelineRailWidth: Dp = 20.dp

    /** 时间轴竖线的粗细与单格长度 */
    val readRecordTimelineLineWidth: Dp = 2.dp
    val readRecordTimelineLineHeight: Dp = 48.dp

    /** 时间轴圆点直径 */
    val readRecordTimelineDotSize: Dp = 12.dp

    /** 时间轴行首时间列（HH:mm）的宽度 */
    val readRecordTimelineTimeWidth: Dp = 48.dp

    /** 时间轴行的封面尺寸（比卡片封面小一档，行更紧凑） */
    val readRecordCoverTimelineWidth: Dp = 40.dp
    val readRecordCoverTimelineHeight: Dp = 54.dp

    /** 记录卡片（按日聚合 / 最近阅读 / 阅读时长）的封面尺寸 */
    val readRecordCoverCardWidth: Dp = 44.dp
    val readRecordCoverCardHeight: Dp = 60.dp

    // ── 网址记录页 ──

    /** 筛选面板的标签列宽（域名 / 来源 / 方法 / 状态） */
    val urlRecordFilterLabelWidth: Dp = 50.dp

    /** 详情弹窗的标签列宽 */
    val urlRecordDetailLabelWidth: Dp = 80.dp

    /** 详情弹窗可选中文本（URL / Body）的最大高度，超出后内部滚动 */
    val urlRecordSelectableMaxHeight: Dp = 100.dp

    // ── 书籍封面（AppBookCover）──

    /** 封面圆角，对齐 View 版 CoverImageView 的 12px 描边圆角 */
    val bookCoverCornerRadius: Dp = 4.dp

    // ── 书架条目（列表 / 网格，尺寸对齐原 item_bookshelf_* 布局）──

    /** 标准列表条目：开启"显示外边框"时的内边距 */
    val shelfItemBorderPadding: Dp = 8.dp

    /**
     * 条目默认内边距（横向 8dp）。
     *
     * 它与列表自身的 [shelfContentHorizontalPadding]（8dp）相加，得到屏幕边距
     * **16dp**——沿用现有的「列表给一半、条目给一半」，这样同样依赖
     * [shelfContentHorizontalPadding] 的网格布局不必跟着动。
     */
    val shelfItemPaddingHorizontal: Dp = 8.dp

    /**
     * 条目默认内边距（纵向 **8dp**）。
     *
     * 实测列表里相邻两条的封面间隔恒为 **24dp**、且条目之间没有任何分隔线。
     * 但 Legado 的列表自己还会用 `AppConfig.bookshelfMargin`（默认 12px ≈ 4.4dp）
     * 在条目之间再加一层 `Arrangement.spacedBy`，所以条目这侧只能给 8dp——
     * 8 + 8 + 8.7 ≈ 24.7dp，默认观感才落在那个数上。
     * 用户把间距调大时总间隙跟着变大，这是 Legado 自己的可配项，不与既有口径冲突。
     */
    val shelfItemPaddingVertical: Dp = 8.dp

    /** 书架列表左右内边距（对齐原 RecyclerView 的 8dp padding） */
    val shelfContentHorizontalPadding: Dp = 8.dp

    /** 条目外边框粗细 */
    val shelfItemBorderWidth: Dp = 0.8.dp

    /** 外边框填充透明度（对齐 View 侧 bookBorderBackground 的 0.41f） */
    const val SHELF_ITEM_BORDER_FILL_ALPHA = 0.41f

    /** 外边框描边与背景色的混合比例（对齐 View 侧 bookBorderBackground 的 0.22f） */
    const val SHELF_ITEM_BORDER_BLEND = 0.22f

    /**
     * 标准列表封面宽度。
     *
     * 实测书架（dpr 2.75）：封面主体 206×289px → **74.9 × 105.1dp**，取 75dp；
     * 高宽比见 [SHELF_COVER_ASPECT]。
     */
    val shelfCoverWidth: Dp = 75.dp

    /** 紧凑列表封面宽度 */
    val shelfCoverWidthCompact: Dp = 48.dp

    /** 封面与文字列的间距（实测是 30px ≈ 10.9dp，取 12dp） */
    val shelfCoverNameSpacing: Dp = 12.dp

    /** 书名相对文字列的起始内边距 */
    val shelfTitleStartPadding: Dp = 2.dp

    /** 书名与未读角标之间的间距 */
    val shelfBadgeRowSpacing: Dp = 8.dp

    /** 作者/阅读进度/最新章节行的图标尺寸（对齐 archive-main 的 14dp 小图标） */
    val shelfMetaIconSize: Dp = 14.dp

    /** meta 行图标与文字之间的间距 */
    val shelfMetaIconSpacing: Dp = 4.dp

    /** 书名行与首个 meta 行之间的间距（对齐 archive-main 的 6dp） */
    val shelfMetaFirstSpacing: Dp = 6.dp

    /**
     * meta 行之间的额外间距。
     *
     * 行高已显式压紧（见 BookshelfItemParts 的行高常量），行与行不再加 padding，
     * 观感对齐参考分支；紧凑列表的"作者 • 章节"分隔点仍复用它做左右留白。
     */
    val shelfMetaSpacing: Dp = 0.dp

    /** 阅读进度条与上一行、百分比的间距 */
    val shelfProgressSpacing: Dp = 2.dp

    /** 阅读进度条高度 */
    val shelfProgressThickness: Dp = 2.dp

    /** 阅读进度条的下内边距 */
    val shelfProgressVerticalPadding: Dp = 4.dp

    /** 阅读进度百分比与进度条的间距 */
    val shelfProgressPercentSpacing: Dp = 4.dp

    /**
     * 标签胶囊圆角。
     *
     * 对齐原 bg_tag 的 8dp 固定值，不走 composeActionShape：胶囊本体缩小后
     * 9dp 的主题圆角会让小胶囊接近半圆、显得更胖。
     */
    val shelfTagChipCornerRadius: Dp = 8.dp

    /**
     * 标签胶囊的水平内边距。
     *
     * 原 View 版 createTagView 写的是 setPadding(8,4,8,4)，单位是 px（约 2dp/1dp），
     * 这里取 4dp/2dp：比"px 当 dp 用"的原版稍宽松，但明显小于第一版误放的 8dp/4dp。
     */
    val shelfTagChipPaddingHorizontal: Dp = 4.dp

    /** 标签胶囊的垂直内边距 */
    val shelfTagChipPaddingVertical: Dp = 2.dp

    /** 标签胶囊描边粗细（对齐原 bg_tag 的 0.5dp） */
    val shelfTagChipBorderWidth: Dp = 0.5.dp

    /** 标签胶囊之间的水平间距（对齐原 Flexbox 子项 margin 4px×2 ≈ 2dp） */
    val shelfTagChipSpacing: Dp = 2.dp

    /** 标签胶囊换行时的垂直间距（对齐原 margin 2px×2 ≈ 1dp） */
    val shelfTagChipVerticalSpacing: Dp = 1.dp

    /** 标签区与上一行的间距 */
    val shelfTagRowsSpacing: Dp = 2.dp

    /** 简介与上一行的间距 */
    val shelfIntroSpacing: Dp = 4.dp

    /** 网格条目外内边距 */
    val shelfGridItemPadding: Dp = 4.dp

    /** 网格书名与封面之间的间距 */
    val shelfGridNameSpacing: Dp = 6.dp

    /** 列表样式文件夹封面的起始外边距 */
    val shelfFolderCoverStartMargin: Dp = 8.dp

    /** 列表样式文件夹封面的上外边距 */
    val shelfFolderCoverTopMargin: Dp = 8.dp

    /** 列表样式文件夹封面的下外边距 */
    val shelfFolderCoverBottomMargin: Dp = 12.dp

    /** 网格封面上的书名叠层内边距 */
    val shelfGridOverlayNamePadding: Dp = 4.dp

    /** 未读角标：字号以外的内边距 */
    val shelfBadgePaddingHorizontal: Dp = 4.dp

    /** 未读角标垂直内边距 */
    val shelfBadgePaddingVertical: Dp = 1.dp

    /** 未读角标最小尺寸 */
    val shelfBadgeMinSize: Dp = 14.dp

    /** 状态下标（角标 / 加载指示器）距条目边缘的间距 */
    val shelfBadgeMargin: Dp = 5.dp

    /** 列表条目加载指示器尺寸 */
    val shelfListLoadingSize: Dp = 26.dp

    /** 网格条目加载指示器尺寸 */
    val shelfGridLoadingSize: Dp = 22.dp

    /** 加载指示器线宽 */
    val shelfLoadingStrokeWidth: Dp = 2.dp

    /** 读取进度轨道的透明度（对齐 View 侧 25% 强调色轨道） */
    const val SHELF_PROGRESS_TRACK_ALPHA = 0.25f

    /** 封面宽高比：书本封面高度 = 宽度 × 该系数（对齐 CoverImageView 的 4/3） */
    const val BOOK_COVER_ASPECT = 4f / 3f

    /**
     * 书架**列表**封面的高宽比系数（高 = 宽 × 该值）：**7/5**。
     *
     * 与 [BOOK_COVER_ASPECT]（4/3）不同，所以单独开一个常量而不是改那个——
     * 探索页与书架网格沿用 3:4，那是 Legado 自己的口径，不该被列表形态带走。
     * 列表封面实测 74.9 × 105.1dp = 5:7，比 3:4 更瘦长。
     */
    const val SHELF_COVER_ASPECT = 7f / 5f

    // ── 发现页（书源列表 + 展开后的书源分类区）──

    /** 书源条目左右内边距（对齐原 item_find_book 根布局的 16dp） */
    val exploreRowHorizontalPadding: Dp = 16.dp

    /** 书源条目上内边距（对齐原根布局的 12dp；底部为 0，相邻条目间距就是这 12dp） */
    val exploreRowTopPadding: Dp = 12.dp

    /** 书源条目下内边距（原实现只有末项保留 12dp，这里并入列表的底部 contentPadding） */
    val exploreRowBottomPadding: Dp = 12.dp

    /** 书源标题行的左右内边距（对齐原 ll_title 的 10dp） */
    val exploreTitleHorizontalPadding: Dp = 10.dp

    /** 书源标题行的上下内边距（对齐原 ll_title 的 6dp） */
    val exploreTitleVerticalPadding: Dp = 6.dp

    /** 标题行尾部控件（加载圈 / 展开箭头）尺寸 */
    val exploreTitleIconSize: Dp = 20.dp

    /** 标题行尾部控件之间的间距（对齐原 rotate_loading 的 4dp marginRight） */
    val exploreTitleIconSpacing: Dp = 4.dp

    /** 分类区与标题行之间的间距（对齐原 flexbox 的 8dp marginTop + 3dp padding） */
    val exploreKindsTopSpacing: Dp = 11.dp

    /**
     * 分类项之间的间距。
     *
     * 对齐原 FlexboxLayout 的实际间隙：子项 margin 3dp×2 + divider 占位 8dp = 14dp。
     * 这个值直接决定断行组成（同一行能放下几个胶囊），不能凭观感取小值。
     *
     * 只用于分类区；「发现页管理」表单的项间距是另一套值，见
     * [exploreFormItemSpacingHorizontal]（参考分支 RowUiForm 的子项 margin 不同）。
     */
    val exploreKindSpacing: Dp = 14.dp

    /**
     * 分类项左右内边距上限（原 item_fillet_* 的 12dp 收紧到 8dp）。
     *
     * 输入框/下拉项固定取此值；分类胶囊按格子可用宽度自适应收窄（最多 8dp），
     * 5/6 列窄槽不会因 padding 挤占文字导致截断（见 ExploreKindLayout.LocalExploreKindChipPadding）。
     */
    val exploreKindHorizontalPadding: Dp = 8.dp

    /**
     * 分类区 6 列加权网格的行列间距（对齐 MD3-main KindRow / ExploreKindSelectSheet 的 spacedBy(8dp)）。
     *
     * 只用于分类区的 span 网格（ExploreKindsContent）；FlexWrapLayout 消费方
     * （「发现页管理」表单、分组展开弹窗）仍用 [exploreKindSpacing]（14dp 精确 flex 口径），不能混用。
     */
    val exploreKindGridSpacing: Dp = 8.dp

    /** 分类项上下内边距（对齐 item_fillet_* 的 4dp） */
    val exploreKindVerticalPadding: Dp = 4.dp

    /**
     * 下拉选择项里名称与当前值之间的间距。
     *
     * 参考实现是 Spinner（名称与值之间没有显式间距），这里收紧到 8dp：
     * 胶囊宽度由书源的 flexBasisPercent 决定且往往只有 1/3 行宽，间距越小值能显示的字越多。
     */
    val exploreSelectValueSpacing: Dp = 8.dp

    /**
     * 「发现页管理」表单的项间距（横向）。
     *
     * 对齐参考分支 RowUiForm.createRowLayoutParams 的子项 margin：4dp×2 = 8dp。
     * 与分类区的 [exploreKindSpacing]（14dp）不同源，不能混用。
     */
    val exploreFormItemSpacingHorizontal: Dp = 8.dp

    /** 「发现页管理」表单的项间距（纵向）：参考分支子项 margin 6dp×2 = 12dp */
    val exploreFormItemSpacingVertical: Dp = 12.dp

    /** usehtml 文本内容的内边距（对齐原 ScrollTextView 的 8dp） */
    val exploreHtmlContentPadding: Dp = 8.dp

    /** usehtml 文本内容的最小高度（对齐原 ScrollTextView 的 minHeight 48dp） */
    val exploreHtmlMinHeight: Dp = 48.dp

    /** usehtml 图片可用宽度在屏幕宽度上的扣减（对齐原实现减去的 48dp 左右留白） */
    val exploreHtmlImageMargin: Dp = 48.dp

    /** useweb 内容加载中的占位高度（对齐原 120dp 的 loading 高度） */
    val exploreWebLoadingHeight: Dp = 120.dp

    /** 标题行背景填充透明度（对齐 bg_find_book_group 的 transparent10 = 6%） */
    const val EXPLORE_TITLE_BG_ALPHA = 0.063f

    // ── 订阅页（RSS 源网格）──

    /** 网格单元的内边距（对齐原 item_rss 根布局的 16dp） */
    val rssGridItemPadding: Dp = 16.dp

    /** 订阅源图标尺寸（对齐原 iv_icon 的 50dp） */
    val rssGridIconSize: Dp = 50.dp

    /** 订阅源图标圆角（对齐原 FilletImageView 的 radius 12dp） */
    val rssGridIconCornerRadius: Dp = 12.dp

    /** 图标与名称之间的间距（对齐原 tv_name 的 marginTop 16dp） */
    val rssGridNameSpacing: Dp = 16.dp

    // ── 发现列表页（ExploreShow，对齐原 View 布局）──

    /** 列表条目内边距（对齐 item_search 封面与文字列的 8dp margin） */
    val exploreShowItemPadding: Dp = 8.dp

    /** 列表条目封面尺寸（对齐 item_search 的 iv_cover 80x110dp） */
    val exploreShowListCoverWidth: Dp = 80.dp
    val exploreShowListCoverHeight: Dp = 110.dp

    /** 书架状态角标尺寸（对齐 iv_in_bookshelf 的 18dp） */
    val exploreShowShelfBadgeSize: Dp = 18.dp

    /** 书架状态角标到封面的间距与内边距（对齐 margin/padding 4dp/2dp） */
    val exploreShowShelfBadgeMargin: Dp = 4.dp
    val exploreShowShelfBadgePadding: Dp = 2.dp

    /** 书架状态角标背景圆角（对齐 bg_shelf_icon 的 4dp） */
    val exploreShowShelfBadgeCornerRadius: Dp = 4.dp

    /** 网格/瀑布流小绿点与书名的间距（对齐 marginEnd 3dp） */
    val exploreShowShelfDotSpacing: Dp = 3.dp

    /** 分类标签胶囊：内边距 / 圆角 / 间距（对齐 LabelsBar 的 3px padding、2px 圆角与 margin） */
    val exploreShowLabelPaddingHorizontal: Dp = 3.dp
    val exploreShowLabelCornerRadius: Dp = 2.dp
    val exploreShowLabelSpacing: Dp = 2.dp

    /** 左右滑动手势切换分类的最小水平距离 */
    val exploreShowMinSwipeDistance: Dp = 100.dp

    /** 屏蔽进度悬浮芯片的圆角与阴影（对齐原 Compose 芯片 16dp/4dp） */
    val exploreShowBlockChipCornerRadius: Dp = 16.dp
    val exploreShowBlockChipShadowElevation: Dp = 4.dp

    /** 分类网格选择弹窗：每行列数与容器透明度（对齐参考分支 tag picker 的 3 列磨砂观感） */
    const val TAG_DIALOG_COLUMNS = 3
    const val TAG_DIALOG_CONTAINER_ALPHA = 0.92f

    /** 顶栏高度：新版发现/订阅头部行自占的高度（对齐旧版 TitleBar 的 toolbar 56dp） */
    val topBarHeight: Dp = 56.dp

    /** 书架状态小绿点尺寸（列表 8dp、网格/瀑布流 6dp，对齐 CircleImageView） */
    val exploreShowShelfDotSizeList: Dp = 8.dp
    val exploreShowShelfDotSizeSmall: Dp = 6.dp

    /** 列表条目内各行的纵向间距（对齐 name container 与文字列的 3dp 间距） */
    val exploreShowRowSpacing: Dp = 3.dp

    /** 分类 Tab 容器内边距（对齐 tabs_container 的 8/4dp） */
    val exploreShowTabsHorizontalPadding: Dp = 8.dp
    val exploreShowTabsVerticalPadding: Dp = 4.dp

    /** 分类 Tab 行之间的间距（对齐行 bottomMargin 2dp） */
    val exploreShowTabRowSpacing: Dp = 2.dp

    /** 分类 Tab 内边距（对齐 createTabView 的 12/6dp） */
    val exploreShowTabHorizontalPadding: Dp = 12.dp
    val exploreShowTabVerticalPadding: Dp = 6.dp

    /** 分类 Tab 之间的间距（对齐 marginEnd 6dp） */
    val exploreShowTabSpacing: Dp = 6.dp

    /** 分类 Tab 圆角与描边粗细（对齐 createTabBackground 的 16dp/1dp） */
    val exploreShowTabCornerRadius: Dp = 16.dp
    val exploreShowTabBorderWidth: Dp = 1.dp

    /** 选中 Tab 自动滚入视野时的边缘留白（对齐 ensureTabVisible 的 12dp） */
    val exploreShowTabVisiblePadding: Dp = 12.dp

    /** 网格/瀑布流的列间距 = clamp(列宽 * 5%, 2dp..80dp)，换算后按半份作条目边距 */
    const val EXPLORE_SHOW_COLUMN_SPACING_RATIO = 0.05f
    val exploreShowMinColumnSpacing: Dp = 2.dp
    val exploreShowMaxColumnSpacing: Dp = 80.dp

    /** 网格书名与封面的间距（对齐 item_explore_show_grid 的 4dp） */
    val exploreShowGridNameSpacing: Dp = 4.dp

    /** 瀑布流卡片内文字边距（对齐 6dp） */
    val exploreShowWaterfallPadding: Dp = 6.dp

    /** 瀑布流卡片边框粗细（对齐 card_border_background_no_radius 的 0.8dp） */
    val exploreShowWaterfallBorderWidth: Dp = 0.8.dp

    /** 瀑布流卡片背景填充透明度（对齐 card_bg_water #69 的 41%） */
    const val EXPLORE_SHOW_WATERFALL_FILL_ALPHA = 0.41f

    /** 瀑布流卡片边框透明度（对齐 card_border_water #39 的 22%） */
    const val EXPLORE_SHOW_WATERFALL_BORDER_ALPHA = 0.22f

    /** 加载更多 footer 的 spinner 尺寸与上下留白（沿用旧版 footer 的 36dp/6dp） */
    val exploreShowLoadMoreSize: Dp = 36.dp
    val exploreShowLoadMoreSpacing: Dp = 6.dp
    val exploreShowLoadMorePadding: Dp = 10.dp
    val exploreShowLoadMoreStrokeWidth: Dp = 2.dp

    /** 屏蔽进度悬浮芯片的内边距与外边距（对齐原 Compose 芯片 16/8dp） */
    val exploreShowBlockChipPaddingHorizontal: Dp = 16.dp
    val exploreShowBlockChipPaddingVertical: Dp = 8.dp
    val exploreShowBlockChipOuterHorizontal: Dp = 16.dp
    val exploreShowBlockChipOuterTop: Dp = 8.dp

    /** 新版发现分类区的最大高度（超高时内部滚动，保证内容列表可见） */
    val exploreShowKindsMaxHeight: Dp = 280.dp

    // ── 新版订阅文章布局（对齐 item_rss_article_1/4 的图高）──

    /** 单列大图条目的图片高度（对齐 item_rss_article_1 的 220dp） */
    val rssModernCardImageHeight: Dp = 220.dp

    /** 三列网格条目的图片高度（对齐 item_rss_article_4 的 182dp） */
    val rssModernCompactImageHeight: Dp = 182.dp

    // ── 弹窗 ──

    /** 单选列表弹窗的选项区最大高度，超出后滚动，避免弹窗顶穿屏幕 */
    val dialogOptionsMaxHeight: Dp = 320.dp

    // ── 通用快速滚动条（VerticalScrollbar）──
    // 对齐参考分支 NG_main 阅读页目录抽屉的快速滚动块（NgLazyListFastScroller 的 FLOATING_HANDLE 变体）：
    // 无常驻轨道，只有一块带上下箭头的浮动拖柄

    /** 拖拽感应区宽度（比拖柄宽，拖柄贴右缘） */
    val scrollbarRailWidth: Dp = 28.dp

    /** 浮动拖柄宽度 */
    val scrollbarHandleWidth: Dp = 24.dp

    /** 浮动拖柄高度：能放下上下两个箭头 */
    val scrollbarHandleHeight: Dp = 56.dp

    /** 浮动拖柄圆角 */
    val scrollbarHandleCornerRadius: Dp = 12.dp

    /** 浮动拖柄描边粗细 */
    val scrollbarHandleBorderWidth: Dp = 0.5.dp

    /** 拖柄内箭头尺寸 */
    val scrollbarChevronSize: Dp = 16.dp

    /** 两个箭头之间的间距 */
    val scrollbarChevronSpacing: Dp = 2.dp

    /** 拖柄上下内缩：拖柄不会贴到列表首尾 */
    val scrollbarVerticalPadding: Dp = 8.dp

    /** 拖柄投阴影高度（墨水屏用 0） */
    val scrollbarHandleShadowElevation: Dp = 2.dp
    val scrollbarHandleShadowElevationEInk: Dp = 0.dp

    /** 拖柄底色掺入主题主色的比例（日间 / 夜间），让拖柄比纯容器色更"活"一点 */
    const val SCROLLBAR_HANDLE_BLEND_LIGHT = 0.06f
    const val SCROLLBAR_HANDLE_BLEND_DARK = 0.12f

    /** 拖柄整体透明度（日间 / 夜间；墨水屏不透明） */
    const val SCROLLBAR_HANDLE_ALPHA_LIGHT = 0.90f
    const val SCROLLBAR_HANDLE_ALPHA_DARK = 0.94f

    /** 拖柄描边色透明度（常规 / 墨水屏） */
    const val SCROLLBAR_HANDLE_BORDER_ALPHA = 0.14f
    const val SCROLLBAR_HANDLE_BORDER_ALPHA_EINK = 0.42f

    /** 拖柄阴影色透明度（日间 / 夜间） */
    const val SCROLLBAR_HANDLE_SHADOW_ALPHA_LIGHT = 0.12f
    const val SCROLLBAR_HANDLE_SHADOW_ALPHA_DARK = 0.28f

    /** 拖柄内箭头颜色相对主色的透明度 */
    const val SCROLLBAR_HANDLE_ICON_ALPHA = 0.86f

    // ── 组件层尺寸 ──

    /** 单选圆外径。与复选框的 18dp 同规格，保持选择控件视觉一致 */
    val shRadioButtonSize: Dp = 18.dp

    /** 单选圆内点直径 */
    val shRadioButtonDotSize: Dp = 8.dp

    /** 计数角标的最小边长（单位数时是圆形，多位数时撑宽成胶囊） */
    val shCountBadgeMinSize: Dp = 18.dp

    /** 计数角标的水平内边距 */
    val shCountBadgePaddingHorizontal: Dp = 4.dp

    /** 计数角标的垂直内边距 */
    val shCountBadgePaddingVertical: Dp = 1.dp

    /** 图表绘图区默认高度（柱状图 / 折线图共用，横轴标签另算） */
    val shChartPlotHeight: Dp = 120.dp

    /** 底部操作栏高度（对齐 AppSpacing.bottomBarHeight） */
    val actionBarHeight: Dp = 56.dp

    /** 底部面板拖动条宽度 */
    val sheetDragHandleWidth: Dp = 32.dp

    /** 底部面板拖动条高度 */
    val sheetDragHandleHeight: Dp = 4.dp

    /** 底部面板标题行与内容区的间距 */
    val sheetTitleContentSpacing: Dp = 16.dp

    /** 底部面板收起手势的下拉距离阈值（px 换算见底部面板） */
    val sheetDismissThreshold: Dp = 96.dp

    /** 底部面板收起手势的fling速度阈值（px/s，低于它只回弹） */
    const val SHEET_DISMISS_FLING_VELOCITY = 800f
}
