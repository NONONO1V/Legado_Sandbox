package io.legado.app.ui.book.source.edit

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import io.legado.app.R
import io.legado.app.data.entities.BookSource
import io.legado.app.model.login.LoginUiV2

/**
 * 书源编辑页的六个板块。
 *
 * [key] 不是枚举名：它是跨页面传参用的字面量。全屏编辑（[io.legado.app.ui.code.CodeEditActivity]）
 * 回程的 `tabKey`、[io.legado.app.ui.book.source.manage.SourceContentSearchDialog] 的
 * `navigateToEdit` 都按 "base"/"search"/"explore"/"info"/"toc"/"content" 这套值走，改名会断掉定位。
 * 段评板块（`review`）在旧版整块被注释且布局控件 `visibility="gone"`，不迁。
 */
enum class BookEditTab(val key: String, @StringRes val labelRes: Int) {
    Base("base", R.string.source_tab_base),
    Search("search", R.string.source_tab_search),
    Explore("explore", R.string.source_tab_find),
    Info("info", R.string.source_tab_info),
    Toc("toc", R.string.source_tab_toc),
    Content("content", R.string.source_tab_content),
    ;

    companion object {
        fun byKey(key: String?): BookEditTab? = entries.firstOrNull { it.key == key }
    }
}

/**
 * 表单里的 66 个输入项。
 *
 * [key] 与旧 `EditEntity.key` 逐字一致。**不同板块之间存在重复 key**（`name` / `bookList` /
 * `bookUrl` 等），所以 [byKey] 必须带 [BookEditTab] 才能唯一反查；旧版全屏编辑回程同时回传
 * `tabKey` + `fieldKey` 正是为此。枚举项名则带板块前缀，保证 [ComposeEditTarget] 的 key 唯一。
 *
 * 唯一没有文案资源的是 `jsLib`（旧布局里就是硬编码字面量），走 [literalLabel]。
 */
enum class BookEditField(
    val key: String,
    val tab: BookEditTab,
    @StringRes val labelRes: Int,
    val literalLabel: String = "",
) {
    // 基本（13）
    BaseSourceUrl("bookSourceUrl", BookEditTab.Base, R.string.source_url),
    BaseSourceName("bookSourceName", BookEditTab.Base, R.string.source_name),
    BaseSourceGroup("bookSourceGroup", BookEditTab.Base, R.string.source_group),
    BaseSourceComment("bookSourceComment", BookEditTab.Base, R.string.comment),
    BaseLoginUrl("loginUrl", BookEditTab.Base, R.string.login_url),
    BaseLoginUi("loginUi", BookEditTab.Base, R.string.login_ui),
    BaseLoginCheckJs("loginCheckJs", BookEditTab.Base, R.string.login_check_js),
    BaseCoverDecodeJs("coverDecodeJs", BookEditTab.Base, R.string.cover_decode_js),
    BaseBookUrlPattern("bookUrlPattern", BookEditTab.Base, R.string.book_url_pattern),
    BaseHeader("header", BookEditTab.Base, R.string.source_http_header),
    BaseVariableComment("variableComment", BookEditTab.Base, R.string.variable_comment),
    BaseConcurrentRate("concurrentRate", BookEditTab.Base, R.string.concurrent_rate),
    BaseJsLib("jsLib", BookEditTab.Base, 0, "jsLib"),

    // 搜索规则（11）
    SearchUrl("searchUrl", BookEditTab.Search, R.string.r_search_url),
    SearchCheckKeyWord("checkKeyWord", BookEditTab.Search, R.string.check_key_word),
    SearchBookList("bookList", BookEditTab.Search, R.string.r_book_list),
    SearchName("name", BookEditTab.Search, R.string.r_book_name),
    SearchAuthor("author", BookEditTab.Search, R.string.r_author),
    SearchKind("kind", BookEditTab.Search, R.string.rule_book_kind),
    SearchWordCount("wordCount", BookEditTab.Search, R.string.rule_word_count),
    SearchLastChapter("lastChapter", BookEditTab.Search, R.string.rule_last_chapter),
    SearchIntro("intro", BookEditTab.Search, R.string.rule_book_intro),
    SearchCoverUrl("coverUrl", BookEditTab.Search, R.string.rule_cover_url),
    SearchBookUrl("bookUrl", BookEditTab.Search, R.string.r_book_url),

    // 发现规则（10）
    ExploreUrl("exploreUrl", BookEditTab.Explore, R.string.r_find_url),
    ExploreBookList("bookList", BookEditTab.Explore, R.string.r_book_list),
    ExploreName("name", BookEditTab.Explore, R.string.r_book_name),
    ExploreAuthor("author", BookEditTab.Explore, R.string.r_author),
    ExploreKind("kind", BookEditTab.Explore, R.string.rule_book_kind),
    ExploreWordCount("wordCount", BookEditTab.Explore, R.string.rule_word_count),
    ExploreLastChapter("lastChapter", BookEditTab.Explore, R.string.rule_last_chapter),
    ExploreIntro("intro", BookEditTab.Explore, R.string.rule_book_intro),
    ExploreCoverUrl("coverUrl", BookEditTab.Explore, R.string.rule_cover_url),
    ExploreBookUrl("bookUrl", BookEditTab.Explore, R.string.r_book_url),

    // 详情页规则（11）
    InfoInit("init", BookEditTab.Info, R.string.rule_book_info_init),
    InfoName("name", BookEditTab.Info, R.string.r_book_name),
    InfoAuthor("author", BookEditTab.Info, R.string.r_author),
    InfoKind("kind", BookEditTab.Info, R.string.rule_book_kind),
    InfoWordCount("wordCount", BookEditTab.Info, R.string.rule_word_count),
    InfoLastChapter("lastChapter", BookEditTab.Info, R.string.rule_last_chapter),
    InfoIntro("intro", BookEditTab.Info, R.string.rule_book_intro),
    InfoCoverUrl("coverUrl", BookEditTab.Info, R.string.rule_cover_url),
    InfoTocUrl("tocUrl", BookEditTab.Info, R.string.rule_toc_url),
    InfoCanReName("canReName", BookEditTab.Info, R.string.rule_can_re_name),
    InfoDownloadUrls("downloadUrls", BookEditTab.Info, R.string.download_url_rule),

    // 目录规则（10）
    TocPreUpdateJs("preUpdateJs", BookEditTab.Toc, R.string.pre_update_js),
    TocChapterList("chapterList", BookEditTab.Toc, R.string.rule_chapter_list),
    TocChapterName("chapterName", BookEditTab.Toc, R.string.rule_chapter_name),
    TocChapterUrl("chapterUrl", BookEditTab.Toc, R.string.rule_chapter_url),
    TocFormatJs("formatJs", BookEditTab.Toc, R.string.format_js_rule),
    TocIsVolume("isVolume", BookEditTab.Toc, R.string.rule_is_volume),
    TocUpdateTime("updateTime", BookEditTab.Toc, R.string.rule_update_time),
    TocIsVip("isVip", BookEditTab.Toc, R.string.rule_is_vip),
    TocIsPay("isPay", BookEditTab.Toc, R.string.rule_is_pay),
    TocNextTocUrl("nextTocUrl", BookEditTab.Toc, R.string.rule_next_toc_url),

    // 正文规则（11）
    ContentContent("content", BookEditTab.Content, R.string.rule_book_content),
    ContentNextContentUrl("nextContentUrl", BookEditTab.Content, R.string.rule_next_content),
    ContentSubContent("subContent", BookEditTab.Content, R.string.rule_sub_content),
    ContentReplaceRegex("replaceRegex", BookEditTab.Content, R.string.rule_replace_regex),
    ContentTitle("title", BookEditTab.Content, R.string.rule_chapter_name),
    ContentSourceRegex("sourceRegex", BookEditTab.Content, R.string.rule_source_regex),
    ContentImageStyle("imageStyle", BookEditTab.Content, R.string.rule_image_style),
    ContentImageDecode("imageDecode", BookEditTab.Content, R.string.rule_image_decode),
    ContentWebJs("webJs", BookEditTab.Content, R.string.rule_web_js),
    ContentPayAction("payAction", BookEditTab.Content, R.string.rule_pay_action),
    ContentCallBackJs("callBackJs", BookEditTab.Content, R.string.rule_call_back),
    ;

    companion object {
        /**
         * 优先按板块匹配：六个板块里有 8 个重复 key，只给 [key] 时反查到的第一个
         * 不一定是目标框。没带板块时退化为全局首个匹配，兼容旧数据里只回传 `fieldKey` 的情况。
         */
        fun byKey(key: String?, tab: BookEditTab? = null): BookEditField? {
            if (key.isNullOrBlank()) return null
            return if (tab != null) {
                entries.firstOrNull { it.tab == tab && it.key == key }
            } else {
                entries.firstOrNull { it.key == key }
            }
        }
    }
}

/** 顶部六个独立开关，与 66 个输入项分开存（它们不在 Tab 里）。 */
enum class BookEditFlag {
    Enabled,
    EnabledExplore,
    EnabledCookieJar,
    EventListener,
    CustomButton,
    NextPageLazyLoad,
}

/** 保存成功后要做什么。存枚举而不是回调，避免把 Activity 的引用塞进 ViewModel。 */
enum class BookSavePurpose {
    Finish,
    Debug,
    Login,
    Search,
    UsedApi,
    Variable,
}

/** 声明式弹窗：退出不保存确认、目标地址已存在时的覆盖警告。 */
sealed interface BookEditDialog {
    data object ExitConfirm : BookEditDialog

    data class OverwriteConfirm(val name: String, val irrecoverable: Boolean) : BookEditDialog
}

/** 一次性事件。保存完成、变量弹窗数据就绪都只发一次，不能用 StateFlow 承载。 */
sealed interface BookEditEvent {
    data class Saved(val source: BookSource, val purpose: BookSavePurpose) : BookEditEvent

    data class ShowVariable(
        val title: String,
        val key: String,
        val variable: String,
        val comment: String,
    ) : BookEditEvent
}

/**
 * 定位请求：切到目标 Tab 并把列表滚到该字段。
 *
 * [tick] 每次自增，保证连续两次定位同一个字段也会重新触发 `LaunchedEffect`。
 */
@Immutable
data class BookLocateRequest(val field: BookEditField, val tick: Long)

/**
 * 书源编辑页的状态真源。
 *
 * 旧版文本散在六个 `ArrayList<EditEntity>` 里、由 Adapter 的 `TextWatcher` 就地改，
 * 六个列表随 Tab 整体换进换出。这里改成一份 [values]：所有编辑（含键盘工具栏插字、
 * 全屏编辑回写、粘贴/JSON 覆盖）都只改这张表，保存时一次性解析成 [BookSource]。
 */
@Immutable
data class BookSourceEditUiState(
    val loaded: Boolean = false,
    val values: Map<BookEditField, String> = emptyMap(),
    val enabled: Boolean = true,
    val enabledExplore: Boolean = true,
    val enabledCookieJar: Boolean = false,
    val eventListener: Boolean = false,
    val customButton: Boolean = false,
    val nextPageLazyLoad: Boolean = false,
    val typeIndex: Int = 0,
    val autoComplete: Boolean = false,
    val tabIndex: Int = 0,
    val dialog: BookEditDialog? = null,
    val locate: BookLocateRequest? = null,
) {
    val hasLoginUrl: Boolean
        get() = !values[BookEditField.BaseLoginUrl].isNullOrBlank() ||
            LoginUiV2.isV2(values[BookEditField.BaseLoginUi])
}
