package io.legado.app.ui.rss.source.edit

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import io.legado.app.R
import io.legado.app.model.login.LoginUiV2
import io.legado.app.data.entities.RssSource

/**
 * 订阅源编辑页的四个板块。
 *
 * [key] 不是枚举名：它是跨页面传参用的字面量，全屏编辑（[io.legado.app.ui.code.CodeEditActivity]）
 * 的 `tabKey` 回传、订阅源内容查询页的 `navigateToEdit` 都按 "base"/"start"/"list"/"webView"
 * 这套值走，改名会直接断掉定位。
 */
enum class RssEditTab(val key: String, @StringRes val labelRes: Int, val literalLabel: String = "") {
    Base("base", R.string.source_tab_base),
    Start("start", R.string.source_tab_start),
    ArticleList("list", R.string.source_tab_list),
    WebView("webView", 0, "WEB_VIEW"),
    ;

    companion object {
        fun byKey(key: String?): RssEditTab? = entries.firstOrNull { it.key == key }
    }
}

/**
 * 表单里的 36 个输入项。
 *
 * [key] 与旧 `EditEntity.key` 逐字一致：全屏编辑回程的 `fieldKey`、内容查询页跳转定位的
 * `fieldKey` 都靠它反查。抽成枚举的第二个理由是给「当前在编辑哪个框」一个标识——
 * [io.legado.app.ui.widget.keyboard.ComposeEditTarget] 要在光标处插字、全屏编辑要写回同一个框。
 *
 * 两项没有文案资源（旧布局里就是硬编码字面量）：`jsLib` 与 `shouldOverrideUrlLoading`，
 * 走 [literalLabel]；[labelRes] 为 0 表示取字面量。
 */
enum class RssEditField(
    val key: String,
    val tab: RssEditTab,
    @StringRes val labelRes: Int,
    val literalLabel: String = "",
    val checkBox: Boolean = false,
) {
    // 基础
    SourceName("sourceName", RssEditTab.Base, R.string.source_name),
    SourceUrl("sourceUrl", RssEditTab.Base, R.string.source_url),
    SourceIcon("sourceIcon", RssEditTab.Base, R.string.source_icon),
    SourceGroup("sourceGroup", RssEditTab.Base, R.string.source_group),
    SourceComment("sourceComment", RssEditTab.Base, R.string.comment),
    SearchUrl("searchUrl", RssEditTab.Base, R.string.r_search_url),
    SortUrl("sortUrl", RssEditTab.Base, R.string.sort_url),
    LoginUrl("loginUrl", RssEditTab.Base, R.string.login_url),
    LoginUi("loginUi", RssEditTab.Base, R.string.login_ui),
    LoginCheckJs("loginCheckJs", RssEditTab.Base, R.string.login_check_js),
    CoverDecodeJs("coverDecodeJs", RssEditTab.Base, R.string.cover_decode_js),
    Header("header", RssEditTab.Base, R.string.source_http_header),
    VariableComment("variableComment", RssEditTab.Base, R.string.variable_comment),
    ConcurrentRate("concurrentRate", RssEditTab.Base, R.string.concurrent_rate),
    JsLib("jsLib", RssEditTab.Base, 0, "jsLib"),

    // 起始页
    StartHtml("startHtml", RssEditTab.Start, R.string.r_startHtml),
    StartStyle("startStyle", RssEditTab.Start, R.string.r_startStyle),
    StartJs("startJs", RssEditTab.Start, R.string.r_startJs),
    PreloadJs("preloadJs", RssEditTab.Start, R.string.r_preloadJs),

    // 列表规则
    RuleArticles("ruleArticles", RssEditTab.ArticleList, R.string.r_articles),
    RuleNextPage("ruleNextPage", RssEditTab.ArticleList, R.string.r_next),
    RuleTitle("ruleTitle", RssEditTab.ArticleList, R.string.r_title),
    RulePubDate("rulePubDate", RssEditTab.ArticleList, R.string.r_date),
    RuleDescription("ruleDescription", RssEditTab.ArticleList, R.string.r_description),
    RuleImage("ruleImage", RssEditTab.ArticleList, R.string.r_image),
    RuleLink("ruleLink", RssEditTab.ArticleList, R.string.r_link),

    // WebView：前四项是复选框，值存 "true"/"false" 与其它字段同构
    EnableJs("enableJs", RssEditTab.WebView, R.string.enable_js, checkBox = true),
    LoadWithBaseUrl("loadWithBaseUrl", RssEditTab.WebView, R.string.load_with_base_url, checkBox = true),
    ShowWebLog("showWebLog", RssEditTab.WebView, R.string.load_with_web_log, checkBox = true),
    CacheFirst("cacheFirst", RssEditTab.WebView, R.string.cache_first, checkBox = true),
    RuleContent("ruleContent", RssEditTab.WebView, R.string.r_content),
    Style("style", RssEditTab.WebView, R.string.r_style),
    InjectJs("injectJs", RssEditTab.WebView, R.string.r_inject_js),
    ContentWhitelist("contentWhitelist", RssEditTab.WebView, R.string.c_whitelist),
    ContentBlacklist("contentBlacklist", RssEditTab.WebView, R.string.c_blacklist),
    ShouldOverrideUrlLoading(
        "shouldOverrideUrlLoading",
        RssEditTab.WebView,
        0,
        "url跳转拦截(js, 返回true拦截,js变量url,可以通过js打开url,比如调用阅读搜索,添加书架等,简化规则写法,不用webView js注入)",
    ),
    ;

    companion object {
        fun byKey(key: String?): RssEditField? = entries.firstOrNull { it.key == key }
    }
}

/** 顶部四个独立开关，与 36 个规则字段分开存（它们不在 Tab 里）。 */
enum class RssEditFlag {
    Enabled,
    SingleUrl,
    CookieJar,
    Preload,
}

/** 保存成功后要做什么。存枚举而不是回调，避免把 Activity 的引用塞进 ViewModel。 */
enum class SavePurpose {
    Finish,
    Debug,
    Login,
    Variable,
}

/** 声明式弹窗：退出不保存确认、目标地址已存在时的覆盖警告。 */
sealed interface RssEditDialog {
    data object ExitConfirm : RssEditDialog

    data class OverwriteConfirm(val name: String, val irrecoverable: Boolean) : RssEditDialog
}

/** 一次性事件。保存完成、变量弹窗数据就绪都只发一次，不能用 StateFlow 承载。 */
sealed interface RssEditEvent {
    data class Saved(val source: RssSource, val purpose: SavePurpose) : RssEditEvent

    data class ShowVariable(
        val title: String,
        val key: String,
        val variable: String,
        val comment: String,
    ) : RssEditEvent
}

/**
 * 定位请求：切到目标 Tab 并把列表滚到该字段。
 *
 * [tick] 每次自增，保证连续两次定位同一个字段也会重新触发 `LaunchedEffect`。
 */
@Immutable
data class RssLocateRequest(val field: RssEditField, val tick: Long)

/**
 * 订阅源编辑页的状态真源。
 *
 * 旧版的文本散在 `ArrayList<EditEntity>` 里、由 Adapter 的 `TextWatcher` 就地改，
 * 四个列表随 Tab 整体换进换出。这里改成一份 [values]：所有编辑（含键盘工具栏插字、
 * 全屏编辑回写、粘贴/JSON 覆盖）都只改这张表，保存时一次性解析成 [RssSource]。
 *
 * [values] 里复选框也是字符串（"true"/"false"），与旧 `EditEntity.value` 同构，
 * 这样全屏编辑与定位不需要为复选框开特例。
 */
@Immutable
data class RssSourceEditUiState(
    val loaded: Boolean = false,
    val values: Map<RssEditField, String> = emptyMap(),
    val enabled: Boolean = true,
    val singleUrl: Boolean = false,
    val enabledCookieJar: Boolean = true,
    val preload: Boolean = false,
    val typeIndex: Int = 0,
    val articleStyleIndex: Int = 0,
    val autoComplete: Boolean = false,
    val tabIndex: Int = 0,
    val dialog: RssEditDialog? = null,
    val locate: RssLocateRequest? = null,
) {
    val hasLoginUrl: Boolean
        get() = !values[RssEditField.LoginUrl].isNullOrBlank() ||
            LoginUiV2.isV2(values[RssEditField.LoginUi])
}
