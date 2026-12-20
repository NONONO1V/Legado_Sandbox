package io.legado.app.ui.code

import android.app.Application
import android.content.Intent
import com.google.gson.JsonParser
import io.github.rosemoe.sora.langs.textmate.TextMateLanguage
import io.github.rosemoe.sora.langs.textmate.registry.FileProviderRegistry
import io.github.rosemoe.sora.langs.textmate.registry.GrammarRegistry
import io.github.rosemoe.sora.langs.textmate.registry.ThemeRegistry
import io.github.rosemoe.sora.langs.textmate.registry.model.ThemeModel
import io.github.rosemoe.sora.langs.textmate.registry.provider.AssetsFileResolver
import io.legado.app.R
import io.legado.app.base.BaseViewModel
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.exception.NoStackTraceException
import io.legado.app.help.CacheManager
import io.legado.app.help.config.AppConfig
import io.legado.app.help.http.BackstageWebView
import io.legado.app.help.webView.WebJsExtensions.Companion.nameCache
import io.legado.app.utils.GSON
import io.legado.app.utils.printOnDebug
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.eclipse.tm4e.core.registry.IThemeSource
import org.jsoup.Jsoup
import splitties.init.appCtx

/**
 * 代码编辑视图模型。
 *
 * Compose 化后正文文本仍留在 [io.github.rosemoe.sora.widget.CodeEditor]（语法高亮、撤销栈、
 * 搜索器都在 View 里），所以这里**不持 View**：[uiState] 只装 Compose 画得出来的状态，
 * 需要落到编辑器的动作（格式化结果、切换字段、语言变更）走 [events] 一次性事件送回宿主。
 *
 * [sourceJson] 整篇留在 ViewModel 而不进 [CodeEditUiState]：它可能有几十 KB，
 * 放进 state 会让搜索框每敲一个字都复制一遍。UI 只看 [CodeEditUiState.hasSourceJson]。
 */
class CodeEditViewModel(application: Application) : BaseViewModel(application) {

    companion object {
        /** 搜索词跨编辑器实例保留，与旧版 Activity 的静态字段同口径。 */
        private var findText = ""
        private var replaceText = ""
        private var isRegex = true
    }

    private val themeFileNames = arrayOf(
        "d_monokai_dimmed",
        "d_monokai",
        "d_modern",
        "l_modern",
        "d_solarized",
        "l_solarized",
        "d_abyss",
        "l_quiet",
    )

    /** 判脏基线：切换规则字段时会一并更新，保存时与编辑器当前文本比较。 */
    var initialText = ""

    var cursorPosition = 0
    var language: TextMateLanguage? = null
    var languageName = "source.js"
    var initialLanguageName = "source.js"
    var writable = true
    var sourceType: String? = null
    var sourceJson: String? = null
    var fieldKey: String? = null
    var tabKey: String? = null

    /**
     * 非空表示当前页面是「直接编辑某个 JS 书源的主脚本」，保存时由本页写库
     * （[io.legado.app.model.jsSource.JsSourceUpsert]），而不是把文本回传给调用方。
     */
    var jsSourceUrl: String? = null

    private var loadedTitle: String? = null
    private var started = false

    private val themeRegistry: ThemeRegistry = ThemeRegistry.getInstance()

    private val _uiState = MutableStateFlow(CodeEditUiState())
    val uiState: StateFlow<CodeEditUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<CodeEditEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<CodeEditEvent> = _events.asSharedFlow()

    /** Sora 的 TextMate 语法/主题注册表是进程级单例，只初始化一次。 */
    fun initSora() {
        FileProviderRegistry.getInstance().addFileProvider(
            AssetsFileResolver(appCtx.assets),
        )
        GrammarRegistry.getInstance().loadGrammars("textmate/languages.json")
    }

    /**
     * 从 Intent 或缓存加载正文。加载完成只翻 [CodeEditUiState.loaded]，宿主在组合里
     * 收到后统一装配编辑器（文本、字号、语言、光标），不再用回调直接摸 View。
     */
    fun start(intent: Intent) {
        if (started) return
        started = true
        execute {
            val targetSourceUrl = intent.getStringExtra(CodeEditActivity.EXTRA_JS_SOURCE_URL)
                ?.takeIf(String::isNotBlank)
            if (targetSourceUrl != null) {
                // 直接编辑 JS 书源：脚本来自数据库，保存也由本页负责
                val source = appDb.bookSourceDao.getBookSource(targetSourceUrl)
                    ?: throw NoStackTraceException(
                        appCtx.getString(R.string.js_source_error_not_found),
                    )
                jsSourceUrl = targetSourceUrl
                initialText = source.mainJs.orEmpty()
                loadedTitle = source.bookSourceName
                languageName = "source.js"
                sourceType = CodeFieldCatalog.BOOK_SOURCE
                sourceJson = GSON.toJson(source)
            } else {
                val cacheKey = intent.getStringExtra("cacheKey")
                if (cacheKey != null) {
                    // 只读预览（HelpDocDialog 等）：从内存取，保持 writable = false，读后即删
                    val cacheText = CacheManager.getFromMemory(cacheKey) as? String
                        ?: throw Exception(appCtx.getString(R.string.js_source_error_empty))
                    CacheManager.deleteMemory(cacheKey)
                    writable = false
                    initialText = cacheText
                } else {
                    // 可编辑文本：小文本走 "text" 直传，大文本走 CodeEditLauncher 内存中转
                    initialText = CodeEditLauncher.readText(intent)
                        ?: throw Exception(appCtx.getString(R.string.js_source_error_empty))
                }
                if (isHtmlStr(initialText)) {
                    languageName = "text.html.basic"
                } else {
                    intent.getStringExtra("languageName")?.let { languageName = it }
                }
                loadedTitle = intent.getStringExtra("title")
                sourceType = intent.getStringExtra("sourceType")
                fieldKey = intent.getStringExtra("fieldKey")
                tabKey = intent.getStringExtra("tabKey")
                val sourceKey = intent.getStringExtra("sourceKey")
                if (!sourceKey.isNullOrBlank()) {
                    when (sourceType) {
                        CodeFieldCatalog.BOOK_SOURCE -> appDb.bookSourceDao.getBookSource(sourceKey)?.let {
                            sourceJson = GSON.toJson(it)
                        }

                        CodeFieldCatalog.RSS_SOURCE -> appDb.rssSourceDao.getByKey(sourceKey)?.let {
                            sourceJson = GSON.toJson(it)
                        }
                    }
                } else {
                    sourceJson = intent.getStringExtra("sourceJson")
                }
            }
            initialLanguageName = languageName
            language = TextMateLanguage.create(languageName, AppConfig.editAutoComplete)
            cursorPosition = intent.getIntExtra("cursorPosition", 0)
        }.onSuccess {
            _uiState.update {
                it.copy(
                    loaded = true,
                    title = loadedTitle,
                    writable = writable,
                    autoWrap = AppConfig.editAutoWrap,
                    sourceType = sourceType,
                    hasSourceJson = !sourceJson.isNullOrEmpty(),
                    isJsSource = !jsSourceUrl.isNullOrBlank(),
                    languageName = languageName,
                    findText = findText,
                    replaceText = replaceText,
                    isRegex = isRegex,
                    switchTabKey = tabKey
                        ?: CodeFieldCatalog.tabs(sourceType).firstOrNull()?.key
                        ?: "base",
                )
            }
        }.onError {
            context.toastOnUi("error\n${it.localizedMessage}")
            it.printOnDebug()
        }
    }

    private fun isHtmlStr(text: String): Boolean {
        val trimmedText = text.trim()
        val htmlRegex = Regex("""^(?:\[[\s\d.]])?<(?:html|!DOCTYPE)""", RegexOption.IGNORE_CASE)
        return htmlRegex.containsMatchIn(trimmedText) && trimmedText.endsWith(">")
    }

    fun loadTextMateThemes(index: Int) {
        val theme = themeFileNames.getOrElse(index) { "d_monokai" }
        val themeModel = themeRegistry.findThemeByFileName(theme)
        if (themeModel == null) {
            val themeAssetsPath = "textmate/$theme.json"
            val themeSource = IThemeSource.fromInputStream(
                FileProviderRegistry.getInstance().tryGetInputStream(themeAssetsPath),
                themeAssetsPath,
                null,
            )
            themeRegistry.loadTheme(
                ThemeModel(themeSource, theme).apply {
                    isDark = theme.startsWith("d_")
                },
            )
        } else {
            themeRegistry.setTheme(themeModel)
        }
    }

    // ── 声明式弹窗与搜索面板状态 ──────────────────────────────────────────

    fun showDialog(dialog: CodeEditDialog) {
        _uiState.update { it.copy(dialog = dialog) }
    }

    fun dismissDialog() {
        _uiState.update { it.copy(dialog = null) }
    }

    fun openSearch() {
        _uiState.update { it.copy(searchVisible = true) }
    }

    fun closeSearch() {
        _uiState.update {
            it.copy(searchVisible = false, replaceExpanded = false, searchResult = "0")
        }
    }

    fun setFindText(text: String) {
        findText = text
        _uiState.update { it.copy(findText = text) }
    }

    fun setReplaceText(text: String) {
        replaceText = text
        _uiState.update { it.copy(replaceText = text) }
    }

    fun setRegex(checked: Boolean) {
        isRegex = checked
        _uiState.update { it.copy(isRegex = checked) }
    }

    fun setReplaceExpanded(expanded: Boolean) {
        _uiState.update { it.copy(replaceExpanded = expanded) }
    }

    fun setSearchResult(text: String) {
        _uiState.update { it.copy(searchResult = text) }
    }

    fun setAutoWrap(checked: Boolean) {
        _uiState.update { it.copy(autoWrap = checked) }
    }

    fun setSwitchTab(tabKey: String) {
        _uiState.update { it.copy(switchTabKey = tabKey) }
    }

    /**
     * 语法高亮切换。返回选中项文案供宿主 toast；只有真的换了语言才发
     * [CodeEditEvent.LanguageChanged] 让宿主重设编辑器的 language。
     */
    fun setGrammar(index: Int): String? {
        val option = CodeFieldCatalog.grammars.getOrNull(index) ?: return null
        val label = option.label(context)
        val name = option.value.ifEmpty { initialLanguageName }
        if (name != languageName) {
            languageName = name
            language = TextMateLanguage.create(name, AppConfig.editAutoComplete)
            _uiState.update { it.copy(languageName = name) }
            _events.tryEmit(CodeEditEvent.LanguageChanged(label))
        }
        return label
    }

    /**
     * 切换规则字段：从源 JSON 取出该字段的值，更新判脏基线与标题，再让宿主把文本写进
     * 编辑器并定位光标。取值规则与 [getFieldValue]（规则搜索弹窗）共用一份实现，
     * 避免两处对 `ruleXxx` 子对象的解析漂移。
     */
    fun selectField(tabKey: String, fieldKey: String, cursorPosition: Int = 0) {
        val json = sourceJson ?: return
        val value = try {
            val jsonObj = JsonParser.parseString(json).asJsonObject
            getFieldValue(jsonObj, sourceType.orEmpty(), tabKey, fieldKey).orEmpty()
        } catch (e: Exception) {
            e.printOnDebug()
            return
        }
        initialText = value
        this.fieldKey = fieldKey
        this.tabKey = tabKey
        val option = CodeFieldCatalog.label(sourceType, tabKey, fieldKey)
        _uiState.update { it.copy(title = option?.label(context) ?: fieldKey) }
        _events.tryEmit(CodeEditEvent.SwitchField(value, cursorPosition))
    }

    // ── 代码格式化 ───────────────────────────────────────────────────────

    /**
     * 格式化当前正文。宿主把编辑器文本传进来，结果通过 [CodeEditEvent.Formatted]
     * 回传，由宿主写回编辑器——ViewModel 不持有 [io.github.rosemoe.sora.widget.CodeEditor]。
     */
    fun formatCode(text: String) {
        execute {
            if (languageName.contains("markdown")) {
                context.toastOnUi("markdown不需要格式化")
                return@execute text
            }
            if (languageName.contains("html")) {
                return@execute formatCodeHtml(text)
            }
            var result = ""
            var start = 0
            val indexS = text.indexOf("<js>")
            if (indexS >= 0) {
                if (indexS > 0) {
                    result += text.substring(start, indexS).trim()
                }
                val indexE = text.indexOf("</js>", indexS)
                val jsCode = text.substring(indexS + 4, indexE)
                result += "<js>\n"
                result += webFormatCode(jsCode)
                result += "\n</js>"
                start = indexE + 5
            }
            val indexS2 = text.indexOf("@js:")
            if (indexS2 >= 0) {
                if (indexS2 > start) {
                    result += text.substring(start, indexS2).trim()
                }
                val jsCode = text.substring(indexS2 + 4)
                result += "@js:\n"
                result += webFormatCode(jsCode)
                start = text.length
            } else {
                val webJs = text.indexOf("@webjs:")
                if (webJs >= 0) {
                    if (webJs > start) {
                        result += text.substring(start, webJs).trim()
                    }
                    val jsCode = text.substring(webJs + 7)
                    result += "@webjs:\n"
                    result += webFormatCode(jsCode)
                    start = text.length
                }
            }
            if (start == 0) {
                result += webFormatCode(text)
                start = text.length
            }
            if (text.length > start) {
                result += text.substring(start).trim()
            }
            result
        }.onSuccess {
            // WebView 格式化失败时可能给 null，别把编辑器清空
            _events.tryEmit(CodeEditEvent.Formatted(it ?: text))
        }.onError {
            AppLog.put("格式化失败", it, true)
        }
    }

    private suspend fun webFormatCode(jsCode: String): String? {
        CacheManager.putMemory("web_format_code", jsCode)
        return BackstageWebView(
            url = null,
            html = """<html><body><script src="https://cdnjs.cloudflare.com/ajax/libs/js-beautify/1.15.4/beautify.min.js"></script>
                <script>
                window.re = js_beautify($nameCache.getFromMemory('web_format_code'), {
                indent_size: 4,
                indent_char: ' ',
                preserve_newlines: true,
                max_preserve_newlines: 5,
                brace_style: 'collapse',
                space_before_conditional: true,
                unescape_strings: false,
                jslint_happy: false,
                end_with_newline: false,
                wrap_line_length: 0,
                comma_first: false
                });
                </script></body></html>
            """.trimIndent(),
            javaScript = "window.re",
            cacheFirst = true,
            timeout = 5000,
            isRule = true,
        ).getStrResponse().body
    }

    private fun formatCodeHtml(html: String): String? {
        val doc = Jsoup.parse(html)
        doc.outputSettings()
            .indentAmount(4)
            .prettyPrint(true)
        return doc.outerHtml()
    }
}
