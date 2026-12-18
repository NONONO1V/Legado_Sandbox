package io.legado.app.ui.book.manga

/**
 * 漫画阅读页的可画状态。
 *
 * 页面里只有「加载 / 失败覆盖层」与「菜单浮层」进了组合：内容引擎 [WebtoonFrame] +
 * [WebtoonRecyclerView]、Canvas 自绘的状态条 [io.legado.app.ui.widget.ReaderInfoBarView]
 * 还是长命 View，由宿主持有实例。
 *
 * 旧版覆盖层容器各有自己的可见性（`fl_loading` 整块、`ll_loading` 转圈行、`ll_retry`
 * 失败行），这里收成一份状态，避免组合侧再判断「谁遮谁」。
 */
data class ReadMangaUiState(
    /** 覆盖层是否可见（旧 `fl_loading`） */
    val loading: Boolean = true,
    /** 是否画转圈：墨水屏下旧版只留文字（旧 `pb_loading`） */
    val showSpinner: Boolean = true,
    /** 是否处在失败分支（旧 `ll_retry`），为 false 时画转圈 + 「加载中」 */
    val failed: Boolean = false,
    /** 「重新加载」是否可点（旧 `tv_retry` 的可见性由 `loadFail(msg, retry)` 的 retry 决定） */
    val retryEnabled: Boolean = true,
    /** 失败原因（旧 `tv_msg`） */
    val message: String? = null,
    /** 菜单浮层（旧 `MangaMenu` + `menu/book_manga.xml`） */
    val menu: MangaMenuState = MangaMenuState(),
)

/**
 * 菜单浮层状态（旧 `view_manga_menu.xml` + `menu/book_manga.xml`）。
 *
 * 字段分两类：
 * - 「书名 / 章节 / 源 / 进度条」是旧 `MangaMenu.upBookView` / `upSeekBar` 灌的动态值，
 *   由宿主在翻页、换源返回、菜单打开等时机写入；
 * - 勾选 / 可见性是旧 `upMenu`（以及点击处理里对 `MenuItem` 的 `isChecked` / `isVisible`
 *   改写）的投影，镜像自 [AppConfig] 与自动翻页标志——`AppConfig` 是普通单例，写它不触发
 *   重组，所以这些值必须走状态才能让下拉菜单即时刷新勾选。
 */
data class MangaMenuState(
    /** 浮层是否显示（旧 `MangaMenu.runMenuIn` / `runMenuOut`） */
    val visible: Boolean = false,
    /** 溢出下拉是否展开（旧 `KEYCODE_MENU` 二次按下 / 顶栏「更多」打开的 options menu） */
    val overflowOpen: Boolean = false,
    /** 书名（旧 `titleBar.title`） */
    val bookName: String = "",
    /** 章节名（旧 `tv_chapter_name`），无章节时为空串不占位 */
    val chapterTitle: String = "",
    /** 章节链接（旧 `tv_chapter_url`），本地书为 null */
    val chapterUrl: String? = null,
    /** 书源名（旧 `tv_source_action`），无书源时显示「书源」兜底文案 */
    val sourceName: String? = null,
    /** 本地书：隐藏书源胶囊（旧 `tvSourceAction.isGone`） */
    val isLocalBook: Boolean = false,
    /** 当前页（旧 `seekReadPage.progress`，由 `upSeekBar` 灌入） */
    val seekValue: Int = 0,
    /** 当前章图片数（旧 `seekReadPage.max = count - 1`） */
    val seekCount: Int = 0,
    /** 上一章可点（旧 `tvPre.isEnabled`） */
    val preEnabled: Boolean = false,
    /** 下一章可点（旧 `tvNext.isEnabled`） */
    val nextEnabled: Boolean = false,
    /** 自动翻页运行中（旧 `enableAutoScrollPage`，勾选态镜像） */
    val autoScrollPage: Boolean = false,
    /** 自动滚动运行中（旧 `enableAutoScroll`，勾选态镜像） */
    val autoScroll: Boolean = false,
    /** 自动翻页速度（镜像 [io.legado.app.help.config.AppConfig.mangaAutoPageSpeed]，菜单项标题用它格式化） */
    val autoSpeed: Int = 0,
    /** 禁用漫画翻页动画（镜像 `AppConfig.disableMangaPageAnim`） */
    val pageAnimDisabled: Boolean = false,
    /** 禁用横向吸附（镜像 `AppConfig.disableHorizontalPageSnap`） */
    val snapDisabled: Boolean = false,
    /** 横向翻页（镜像 `AppConfig.enableMangaHorizontalScroll`，决定吸附项可见性） */
    val horizontalScroll: Boolean = false,
    /** 墨水屏模式（镜像 `AppConfig.enableMangaEInk`） */
    val epaper: Boolean = false,
    /** 灰度模式（镜像 `AppConfig.enableMangaGray`） */
    val gray: Boolean = false,
)
