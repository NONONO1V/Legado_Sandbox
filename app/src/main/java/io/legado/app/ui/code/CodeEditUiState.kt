package io.legado.app.ui.code

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import io.legado.app.R
import io.legado.app.lib.dialogs.SelectItem
import io.legado.app.ui.book.source.edit.BookEditField
import io.legado.app.ui.book.source.edit.BookEditTab
import io.legado.app.ui.rss.source.edit.RssEditField
import io.legado.app.ui.rss.source.edit.RssEditTab

/**
 * 代码编辑页的 UI 状态。
 *
 * 文本真源不在这里：正文整篇留在 Sora `CodeEditor` 这个 View 实例里（语法高亮、撤销栈、
 * 搜索器都绑在它身上），[io.legado.app.ui.code.CodeEditActivity] 用「稳定容器字段 +
 * `AndroidView(factory = { container })`」持有它。这里只存 Compose 能画出来的东西：
 * 顶栏/菜单、搜索面板、声明式弹窗，以及跨重组要保住的几个标识。
 *
 * [hasSourceJson] 单独留一个布尔，不要把整份源 JSON 放进 state：它可能有几十 KB，
 * 每次输入框改动都会连带复制一遍。真值留在 [CodeEditViewModel]，弹窗只按需取。
 */
@Immutable
data class CodeEditUiState(
    val loaded: Boolean = false,
    val title: String? = null,
    val writable: Boolean = true,
    val autoWrap: Boolean = true,
    val sourceType: String? = null,
    val hasSourceJson: Boolean = false,
    val isJsSource: Boolean = false,
    val searchVisible: Boolean = false,
    val findText: String = "",
    val replaceText: String = "",
    val isRegex: Boolean = true,
    val replaceExpanded: Boolean = false,
    val searchResult: String = "0",
    val languageName: String = "source.js",
    val switchTabKey: String = "base",
    val dialog: CodeEditDialog? = null,
)

/** 本页四组声明式弹窗。Fragment 弹窗（主题、设置、日志、规则搜索等）不在这里。 */
sealed interface CodeEditDialog {
    data object ExitConfirm : CodeEditDialog

    data object Grammar : CodeEditDialog

    data object Help : CodeEditDialog

    /** 切换规则：一个弹窗里同时给板块与字段，取代旧版两级 selector + 取消回退。 */
    data object SwitchRule : CodeEditDialog
}

/** 一次性事件：要落到 [io.github.rosemoe.sora.widget.CodeEditor] 上的动作。 */
sealed interface CodeEditEvent {
    data class Formatted(val text: String) : CodeEditEvent

    data class SwitchField(val text: String, val cursorPosition: Int) : CodeEditEvent

    data class LanguageChanged(val label: String) : CodeEditEvent
}

/** 搜索面板里两个输入框的标识，给 [io.legado.app.ui.widget.keyboard.ComposeEditTarget] 用。 */
enum class CodeEditInputField {
    Find,
    Replace,
}

/**
 * 页面动作集合。
 *
 * 搜索会话、格式化、语法切换都要碰到 `CodeEditor` 实例，所以这些回调的实现全在
 * Activity；ViewModel 只负责改 UI 状态。收成数据类是为了让 Screen 形参不超过 5 个。
 */
data class CodeEditActions(
    val onBack: () -> Unit,
    val onEditorReady: () -> Unit,
    val onSave: () -> Unit,
    val onDebug: () -> Unit,
    val onOpenSearch: () -> Unit,
    val onCloseSearch: () -> Unit,
    val onFindChange: (String) -> Unit,
    val onReplaceChange: (String) -> Unit,
    val onRegexChange: (Boolean) -> Unit,
    val onPrevious: () -> Unit,
    val onNext: () -> Unit,
    val onReplaceCurrent: () -> Unit,
    val onReplaceAll: () -> Unit,
    val onToggleReplace: () -> Unit,
    val onCloseReplace: () -> Unit,
    val onChangeTheme: () -> Unit,
    val onGrammar: () -> Unit,
    val onGrammarSelected: (Int) -> Unit,
    val onFormatCode: () -> Unit,
    val onSettings: () -> Unit,
    val onAutoWrapChange: (Boolean) -> Unit,
    val onSwitchRule: () -> Unit,
    val onSwitchTab: (String) -> Unit,
    val onSwitchField: (String, String) -> Unit,
    val onSearchRule: () -> Unit,
    val onSourceContentQuery: () -> Unit,
    val onHelp: () -> Unit,
    val onHelpSelected: (Int) -> Unit,
    val onLog: () -> Unit,
    val onExitConfirm: () -> Unit,
    val onDismissDialog: () -> Unit,
)

/** 一个板块：跨页面传参用的字面 [key] + 文案资源（少数板块旧版就是硬编码字面量）。 */
data class CodeTabOption(
    val key: String,
    @StringRes val labelRes: Int,
    val literalLabel: String = "",
) {
    fun label(context: Context): String =
        if (labelRes != 0) context.getString(labelRes) else literalLabel
}

/** 一个规则字段：值与 [CodeTabOption] 同构。 */
data class CodeFieldOption(
    val key: String,
    @StringRes val labelRes: Int,
    val literalLabel: String = "",
) {
    fun label(context: Context): String =
        if (labelRes != 0) context.getString(labelRes) else literalLabel
}

/**
 * 语法与帮助的候选项。技术名词（JavaScript / HTML / Markdown）沿用旧版字面量，
 * 其余文案都走资源；[value] 是 `showHelp` / TextMate 的 grammar 标识。
 */
data class CodeOption(
    @StringRes val labelRes: Int,
    val value: String,
    val literalLabel: String = "",
) {
    fun label(context: Context): String =
        if (labelRes != 0) context.getString(labelRes) else literalLabel
}

/**
 * 「切换规则」与「规则搜索」共用的字段表。
 *
 * 不再像旧版那样在 Activity 里维护 120 行硬编码中文 map + 两级 selector 列表：
 * 书源与订阅源各自的 66 / 36 个字段在第 41、42 批已经落成 [BookEditField] / [RssEditField]
 * 枚举（带 `@StringRes`），这里直接投影成列表。好处是字段 key 与编辑页表单、全屏编辑回程
 * 的 `tabKey` + `fieldKey` 三处天然一致，不会再出现旧版 selector 里 `ruleNextArticles`
 * 这种实体上根本不存在的 key。
 */
object CodeFieldCatalog {

    const val BOOK_SOURCE = "bookSource"
    const val RSS_SOURCE = "rssSource"

    /** 语法选择；空 [CodeOption.value] 表示「恢复本页初始语言」。 */
    val grammars = listOf(
        CodeOption(R.string.grammar_default, ""),
        CodeOption(0, "source.js", "JavaScript"),
        CodeOption(0, "text.html.basic", "HTML"),
        CodeOption(0, "text.html.markdown", "Markdown"),
    )

    /** 帮助菜单；[CodeOption.value] 与 `showHelp` 的资源名一致。 */
    val helps = listOf(
        CodeOption(R.string.help_rule_source, "ruleHelp"),
        CodeOption(R.string.help_rule_rss, "rssRuleHelp"),
        CodeOption(R.string.help_rule_js, "jsHelp"),
        CodeOption(R.string.help_rule_regex, "regexHelp"),
    )

    fun helpActions(context: Context): List<SelectItem<String>> =
        helps.map { SelectItem(it.label(context), it.value) }

    fun tabs(sourceType: String?): List<CodeTabOption> = when (sourceType) {
        BOOK_SOURCE -> BookEditTab.entries.map { CodeTabOption(it.key, it.labelRes) }
        RSS_SOURCE -> RssEditTab.entries.map {
            CodeTabOption(it.key, it.labelRes, it.literalLabel)
        }
        else -> emptyList()
    }

    fun fields(sourceType: String?, tabKey: String): List<CodeFieldOption> = when (sourceType) {
        BOOK_SOURCE -> {
            val tab = BookEditTab.byKey(tabKey) ?: return emptyList()
            BookEditField.entries.filter { it.tab == tab }.map {
                CodeFieldOption(it.key, it.labelRes, it.literalLabel)
            }
        }

        RSS_SOURCE -> {
            val tab = RssEditTab.byKey(tabKey) ?: return emptyList()
            RssEditField.entries.filter { it.tab == tab }.map {
                CodeFieldOption(it.key, it.labelRes, it.literalLabel)
            }
        }

        else -> emptyList()
    }

    /**
     * 按 [tabKey] 优先定位字段；没带板块时按板块顺序找第一个同名 key，兼容只回传
     * `fieldKey` 的旧数据。六个书源板块之间存在重复 key，必须先看板块。
     */
    fun label(sourceType: String?, tabKey: String?, fieldKey: String?): CodeFieldOption? {
        if (fieldKey.isNullOrBlank()) return null
        val candidates = if (tabKey.isNullOrBlank()) {
            tabs(sourceType).map { it.key }
        } else {
            listOf(tabKey)
        }
        return candidates.firstNotNullOfOrNull { key ->
            fields(sourceType, key).firstOrNull { it.key == fieldKey }
        }
    }
}
