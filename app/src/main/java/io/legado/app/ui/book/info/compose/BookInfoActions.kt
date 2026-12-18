package io.legado.app.ui.book.info.compose

import android.net.Uri
import io.legado.app.data.entities.SearchBook

/**
 * 书籍详情页平台操作与持久化回调集合（Screen 与 Controller 共用，平台调用全部收敛到 Activity）。
 *
 * 与发现页 [io.legado.app.ui.book.explore.compose.ExploreShowActions] 同一模式：
 * Compose 侧只描述「要点什么」，具体开哪个弹窗、跳哪个 Activity、吐什么 toast 由宿主决定。
 * 宿主是共享弹窗（GroupSelect / ChangeBookSource / ChangeCover / Variable / BookTagSelect）的
 * 回调方，弹窗本体不迁移，故这些操作只能以无参 lambda 暴露。
 *
 * 简介区（四形态）回调：usehtml 图片长按 / 图片点击 / 自定义按钮点击，useweb 链接拦截，
 * 均由宿主经书源 js 或系统能力完成。
 */
class BookInfoActions(
    val onBackClick: () -> Unit,
    // ── 封面区 ──
    /** 点封面：换封面弹窗 */
    val onChangeCoverClick: () -> Unit,
    /** 长按封面：查看封面大图（宿主内部取 BookCover.getDisplayCover） */
    val onShowCoverPhoto: () -> Unit,
    // ── 底部操作栏 ──
    /** 「开始阅读」：宿主内部处理 webFile 下载选择链路 */
    val onReadClick: () -> Unit,
    /** 「加入书架 / 移出书架」：宿主内部处理删除确认 */
    val onShelfClick: () -> Unit,
    // ── 信息行 ──
    /** 点作者名：书源 js 回调后转搜索 */
    val onAuthorClick: () -> Unit,
    val onAuthorLongClick: () -> Unit,
    /** 点书名：书源 js 回调后转搜索 */
    val onBookNameClick: () -> Unit,
    val onBookNameLongClick: () -> Unit,
    /** 点来源行：跳书源编辑 */
    val onOriginClick: () -> Unit,
    /** 「换源」按钮 */
    val onChangeSourceClick: () -> Unit,
    /** 「查看目录」行 */
    val onTocClick: () -> Unit,
    /** 「阅读记录」行 */
    val onReadRecordClick: () -> Unit,
    /** 「分组」行尾设置按钮 */
    val onChangeGroupClick: () -> Unit,
    /** 「标签」行尾设置按钮 */
    val onSetTagClick: () -> Unit,
    // ── 分类标签行 ──
    /** 点某个分类标签：有书源时走 js 回调后转搜索，无书源时直接搜索 */
    val onKindClick: (String) -> Unit,
    /** 长按某个分类标签：只发 js 回调，不跳转 */
    val onKindLongClick: (String) -> Unit,
    // ── 下拉刷新 ──
    val onRefresh: () -> Unit,
    // ── 作者其他作品 ──
    val onSearchAuthorOtherWorks: () -> Unit,
    /** 点条目：详情页堆叠跳转（宿主走 jumpToBookInfo，带 MAX_STACK_DEPTH 淘汰） */
    val onShowBookInfo: (SearchBook) -> Unit,
    /** 长按条目弹窗里的「加入书架」 */
    val onAddToShelf: (SearchBook) -> Unit,
    // ── 顶栏菜单（19 项，checkable 的 6 项由宿主读写 AppConfig/LocalConfig）──
    val onCustomBtnClick: () -> Unit,
    val onEditBookClick: () -> Unit,
    val onShareBookClick: () -> Unit,
    val onUploadClick: () -> Unit,
    val onRefreshMenuClick: () -> Unit,
    val onLoginClick: () -> Unit,
    val onTopBookClick: () -> Unit,
    val onSetSourceVariableClick: () -> Unit,
    val onSetBookVariableClick: () -> Unit,
    val onCopyBookUrlClick: () -> Unit,
    val onCopyTocUrlClick: () -> Unit,
    val onCanUpdateToggle: () -> Unit,
    val onSplitLongChapterToggle: () -> Unit,
    val onClearCacheClick: () -> Unit,
    val onLogClick: () -> Unit,
    val onDeleteAlertToggle: () -> Unit,
    val onShowReadRecordToggle: () -> Unit,
    val onShowAuthorOtherWorksToggle: () -> Unit,
    val onShowBookTagToggle: () -> Unit,
    // ── 简介区（四形态，阶段 2 接入）──
    /** 简介内图片长按查看大图（宿主弹 PhotoDialog，sourceUrl 取书源快照） */
    val onShowPhoto: (url: String, sourceUrl: String?) -> Unit,
    /** 简介内图片点击（宿主走书源 js button "info image"） */
    val onInfoImageClick: (url: String) -> Unit,
    /** 简介内自定义按钮点击（宿主走书源 js button "info button $name"） */
    val onInfoButtonClick: (name: String, click: String) -> Unit,
    /**
     * useweb 简介内链接拦截（http/https 由 WebView 自载，不回调）：
     * legado/yuedu 宿主跳在线导入；其余 scheme snackbar 确认后外部打开
     */
    val onIntroWebLinkClick: (Uri) -> Unit,
)
