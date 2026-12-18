package io.legado.app.ui.book.toc.compose

import io.legado.app.data.entities.Bookmark

/**
 * 目录页平台操作与持久化回调集合（Screen 与 Controller 共用，平台调用全部收敛到 Activity）。
 *
 * 与书籍信息页 [io.legado.app.ui.book.info.compose.BookInfoActions] 同一模式：
 * Compose 侧只描述「要点什么」，具体开哪个弹窗、怎么 `setResult`、吐什么 toast 由宿主决定。
 *
 * **旧 `res/menu/book_toc.xml` 14 项 → 13 项 → 15 项**：`menu_search` 一项不进菜单——
 * 搜索框已按用户口径常驻在顶栏下方（见 `docs/architecture/目录页Compose化计划.md` §0.2），
 * 菜单里再放一个「搜索」是重复入口；随后新增「全部展开 / 全部折叠」两项。
 * 该两项是纯 UI 状态（不碰平台、不弹窗），故**不走本类**，由 `TocTopBarActions`
 * 直接调 `TocController.setAllVolumesCollapsed`。
 *
 * **跳章两条线**（与旧代码一致，不可合并）：
 * - 普通章节 → [onOpenChapter]，带 `chapterChanged`（当前章与点击章是否不同）
 * - 书签 → [onOpenBookmark]，带 `chapterPos`，**不写** `chapterChanged`
 *   （`TocActivityResult.parseResult` 对它的默认值是 false）
 * - 视频书章节 → [onOpenVideoChapter]，额外带卷下标与卷内序号
 */
class TocActions(
    val onBackClick: () -> Unit,
    // ── 搜索（常驻框，不在菜单里）──
    /** 搜索词变化：写回 ViewModel 并触发对应 tab 的重新查询 */
    val onSearchKeyChange: (String) -> Unit,
    // ── 溢出菜单：group_text（本地 txt 书才可见）──
    /** 目录规则：弹 `TxtTocRuleDialog` */
    val onTocRegexClick: () -> Unit,
    /** 拆分长章节：取反 + 写 Book + 重载目录 */
    val onSplitLongChapterToggle: () -> Unit,
    // ── 溢出菜单：group_toc ──
    /** 倒序目录：后台迁移缓存文件，完成后 setResult + finish */
    val onReverseTocClick: () -> Unit,
    /** 使用替换规则：取反 + 清空 displayTitle 缓存 + 重查 */
    val onUseReplaceToggle: () -> Unit,
    /** 显示字数：取反 + 刷新列表项 */
    val onLoadWordCountToggle: () -> Unit,
    /** 折叠卷名：取反 + 重查（折叠集合随之重置） */
    val onCollapseVolumeNameToggle: () -> Unit,
    /** 显示完整章节名：取反 + 刷新列表项 */
    val onShowFullChapterNameToggle: () -> Unit,
    // ── 溢出菜单：group_bookmark ──
    /** 导出书签 json */
    val onExportBookmarkClick: () -> Unit,
    /** 导出书签 md */
    val onExportMdClick: () -> Unit,
    /** 书签搜索范围：章节名 */
    val onSearchChapterNameToggle: () -> Unit,
    /** 书签搜索范围：原文 */
    val onSearchBookTextToggle: () -> Unit,
    /** 书签搜索范围：摘要 */
    val onSearchContentToggle: () -> Unit,
    // ── 收尾 ──
    val onLogClick: () -> Unit,
    // ── 跳章 ──
    /** 普通章节：`index` + `chapterChanged` */
    val onOpenChapter: (index: Int, chapterChanged: Boolean) -> Unit,
    /** 视频书章节：`index` + `chapterChanged` + 卷下标 + 卷内序号 */
    val onOpenVideoChapter: (
        index: Int,
        chapterChanged: Boolean,
        durVolumeIndex: Int,
        chapterInVolumeIndex: Int,
    ) -> Unit,
    /** 书签：`index` + `chapterPos`（无 `chapterChanged`） */
    val onOpenBookmark: (index: Int, chapterPos: Int) -> Unit,
    // ── 长按 ──
    /** 章节长按：toast 完整标题（保留旧行为，不换弹窗） */
    val onChapterLongClick: (String) -> Unit,
    /** 书签长按：弹 `BookmarkDialog` 编辑 */
    val onBookmarkLongClick: (Bookmark) -> Unit,
)
