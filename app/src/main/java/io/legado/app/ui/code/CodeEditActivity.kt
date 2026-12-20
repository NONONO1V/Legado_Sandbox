package io.legado.app.ui.code

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import io.github.rosemoe.sora.event.PublishSearchResultEvent
import io.github.rosemoe.sora.event.SelectionChangeEvent
import io.github.rosemoe.sora.langs.textmate.registry.ThemeRegistry
import io.github.rosemoe.sora.util.regex.RegexBackrefGrammar
import io.github.rosemoe.sora.widget.CodeEditor
import io.github.rosemoe.sora.widget.EditorSearcher
import io.github.rosemoe.sora.widget.EditorSearcher.SearchOptions
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.constant.AppLog
import io.legado.app.constant.PreferKey
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ThemeConfig
import io.legado.app.lib.dialogs.SelectItem
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.ui.book.source.debug.BookSourceDebugActivity
import io.legado.app.ui.book.source.manage.SourceContentSearchDialog
import io.legado.app.ui.code.config.ChangeThemeDialog
import io.legado.app.ui.code.config.SettingsDialog
import io.legado.app.model.jsSource.JsSourceUpsert
import io.legado.app.ui.widget.keyboard.ComposeEditTarget
import io.legado.app.ui.widget.keyboard.KeyboardToolPop
import io.legado.app.utils.imeHeight
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.setOnApplyWindowInsetsListenerCompat
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.showHelp
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.launch

/**
 * 代码编辑页（Compose 宿主 + Sora Editor View）。
 *
 * 这一页和第 40~42 批不一样：正文控件是第三方 [CodeEditor]，语法高亮 / 搜索替换 /
 * TextMate 语言 / 撤销栈全绑在这个 View 实例上，Compose 没有等价物。所以按项目既定的
 * 「长命 View 用稳定容器字段 + `AndroidView(factory = { container })`」口径，
 * [editor] 由 Activity 持有，[CodeEditScreen] 只把它挂进组合；宿主、顶栏、搜索面板、
 * 13 项菜单、声明式弹窗全部迁到 Compose，旧整页布局与两个菜单 XML 删除。
 *
 * 文本真源仍在 [editor]：ViewModel 只在 [CodeEditViewModel.uiState] 里放画得出来的状态，
 * 需要落到编辑器的动作（格式化结果、切换字段、语言变更）走一次性事件回这里。
 *
 * 键盘工具栏仍是 [KeyboardToolPop]（`PopupWindow` 不能换宿主）。搜索面板的两个输入框是
 * Compose，靠 [ComposeEditTarget] 登记焦点；工具栏插字/撤销/重做优先落在当前聚焦的搜索框，
 * 没有搜索框持焦时才转发给 [editor]，与旧版 `findFocus() as? TextInputEditText` 的语义一致。
 */
class CodeEditActivity :
    BaseComposeActivity(),
    KeyboardToolPop.CallBack,
    ChangeThemeDialog.CallBack,
    SettingsDialog.CallBack,
    RuleSearchDialog.Callback {

    companion object {
        /**
         * 传入该 extra 表示「直接编辑某个 JS 书源的主脚本」：
         * 初始文本来自数据库，保存时由本页调用 JsSourceUpsert 写库并结束页面。
         */
        const val EXTRA_JS_SOURCE_URL = "jsSourceUrl"

        /** TextMate 语法/主题注册表是进程级单例，只初始化一次。 */
        private var isInitialized = false

        /** 长文本定位要等渲染完成，沿用旧版延时。 */
        private const val CURSOR_DELAY_MS = 360L
    }

    private val viewModel by viewModels<CodeEditViewModel>()

    /** 搜索面板两个输入框与键盘工具栏之间的桥：跨重组复用，不能 remember 在组合里。 */
    private val editTarget = ComposeEditTarget<CodeEditInputField>()

    /**
     * 稳定容器字段：AndroidView 的 factory 每次重建组合都会调用，返回同一个实例才不会
     * 丢掉正文、撤销栈与光标。构造用 `CodeEditor(Context)` —— 0.24.4 有这个公开构造。
     */
    private val editor: CodeEditor by lazy {
        CodeEditor(this).apply {
            colorScheme = TextMateColorScheme2.create(ThemeRegistry.getInstance())
        }
    }

    private val editorSearcher: EditorSearcher by lazy { editor.searcher }

    private val softKeyboardTool by lazy {
        KeyboardToolPop(this, lifecycleScope, findViewById<View>(android.R.id.content), this)
    }

    /** 搜索会话期间订阅的两个 Sora 事件，关闭面板时逐个退订。 */
    private val searchUnsubscribes = mutableListOf<() -> Unit>()

    private var themeIndex = -1
    private var editorInitialized = false
    private var searchSessionOpen = false

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        if (!isInitialized) {
            viewModel.initSora()
            isInitialized = true
        }
        // 先设颜色再挂进组合，避免编辑器出现的第一帧是白底
        editor.colorScheme = TextMateColorScheme2.create(ThemeRegistry.getInstance())
        softKeyboardTool.attachToWindow(window)
        findViewById<View>(android.R.id.content)?.setOnApplyWindowInsetsListenerCompat { _, insets ->
            softKeyboardTool.initialPadding = insets.imeHeight
            insets
        }
        lifecycleScope.launch {
            viewModel.events.collect { event ->
                when (event) {
                    is CodeEditEvent.Formatted -> editor.setText(event.text)
                    is CodeEditEvent.SwitchField -> applyFieldText(event.text, event.cursorPosition)
                    is CodeEditEvent.LanguageChanged -> editor.setEditorLanguage(viewModel.language)
                }
            }
        }
        // 旧版覆写 initTheme() 做这两件事；BaseComposeActivity 没有这个钩子，搬到组合前
        val index = if (AppConfig.editTemeAuto && ThemeConfig.isDarkTheme()) {
            AppConfig.editThemeDark
        } else {
            AppConfig.editTheme
        }
        upTheme(index)
        viewModel.start(intent)
    }

    override fun onDestroy() {
        super.onDestroy()
        editorSearcher.stopSearch()
        editor.release()
        softKeyboardTool.dismiss()
    }

    @Composable
    override fun ComposeContent() {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        CodeEditScreen(
            state = state,
            actions = remember(viewModel) { buildActions() },
            editor = editor,
            editTarget = editTarget,
        )
    }

    private fun buildActions() = CodeEditActions(
        onBack = { finish() },
        onEditorReady = ::initEditor,
        onSave = { save(check = false) },

        onDebug = ::debugJsSource,
        onOpenSearch = ::openSearch,
        onCloseSearch = ::closeSearch,
        onFindChange = ::onFindChange,
        onReplaceChange = viewModel::setReplaceText,
        onRegexChange = ::onRegexChange,
        onPrevious = { if (editorSearcher.hasQuery()) editorSearcher.gotoPrevious() },
        onNext = { if (editorSearcher.hasQuery()) editorSearcher.gotoNext() },
        onReplaceCurrent = ::onReplaceCurrent,
        onReplaceAll = {
            if (editorSearcher.hasQuery()) {
                editorSearcher.replaceAll(viewModel.uiState.value.replaceText)
            }
        },
        onToggleReplace = {
            viewModel.setReplaceExpanded(!viewModel.uiState.value.replaceExpanded)
        },
        onCloseReplace = {
            // 替换框离场不一定派发失焦，先清活动项，避免工具栏把字插进已离场的 state
            editTarget.clearFocus()
            viewModel.setReplaceExpanded(false)
        },
        onChangeTheme = { showDialogFragment(ChangeThemeDialog()) },
        onGrammar = { viewModel.showDialog(CodeEditDialog.Grammar) },
        onGrammarSelected = ::onGrammarSelected,
        onFormatCode = { viewModel.formatCode(editor.text.toString()) },
        onSettings = { showDialogFragment(SettingsDialog()) },
        onAutoWrapChange = ::onAutoWrapChange,
        onSwitchRule = ::showSwitchRule,
        onSwitchTab = viewModel::setSwitchTab,
        onSwitchField = { tabKey, fieldKey ->
            viewModel.dismissDialog()
            viewModel.selectField(tabKey, fieldKey)
        },
        onSearchRule = ::showRuleSearch,
        onSourceContentQuery = { showDialogFragment<SourceContentSearchDialog>() },
        onHelp = { viewModel.showDialog(CodeEditDialog.Help) },
        onHelpSelected = { index ->
            // 别在末尾写 `?.let { }`：外层回调要求 Unit，可空链会把 lambda 推断成 Unit?
            val action = CodeFieldCatalog.helps.getOrNull(index)?.value
            if (action != null) onHelpActionSelect(action)
        },
        onLog = { showDialogFragment<AppLogDialog>() },
        onExitConfirm = ::exitWithoutSaving,
        onDismissDialog = viewModel::dismissDialog,
    )

    // ── 编辑器装配 ───────────────────────────────────────────────────────

    /** state.loaded 翻转后由组合回调；只装配一次，避免重组把正文重新 setText。 */
    private fun initEditor() {
        if (editorInitialized) return
        editorInitialized = true
        editor.apply {
            nonPrintablePaintingFlags = AppConfig.editNonPrintable
            setEditorLanguage(viewModel.language)
            setTextSize(AppConfig.editFontScale.toFloat())
            isWordwrap = AppConfig.editAutoWrap
            setText(viewModel.initialText)
            editable = viewModel.writable
            requestFocus()
            postDelayed({
                val pos = cursor.indexer.getCharPosition(viewModel.cursorPosition)
                setSelection(pos.line, pos.column, true)
            }, CURSOR_DELAY_MS)
        }
    }

    /** SettingsDialog 的回调：设置弹窗改字号/自动补全/换行/不可见字符时实时生效。 */
    override fun upEdit(
        fontSize: Int?,
        autoComplete: Boolean?,
        autoWarp: Boolean?,
        editNonPrintable: Int?,
    ) {
        if (fontSize != null) editor.setTextSize(fontSize.toFloat())
        if (autoComplete != null) {
            viewModel.language?.isAutoCompleteEnabled = autoComplete
            editor.setEditorLanguage(viewModel.language)
        }
        if (autoWarp != null) editor.isWordwrap = autoWarp
        if (editNonPrintable != null) editor.nonPrintablePaintingFlags = editNonPrintable
    }

    /** ChangeThemeDialog 的回调：换主题后必须重设语言，否则高亮色不跟着走。 */
    override fun upTheme(index: Int) {
        if (themeIndex == index) return
        viewModel.loadTextMateThemes(index)
        editor.setEditorLanguage(viewModel.language)
        themeIndex = index
    }

    private fun applyFieldText(text: String, cursorPosition: Int) {
        editor.setText(text)
        if (cursorPosition <= 0) return
        editor.post {
            val pos = editor.cursor.indexer.getCharPosition(cursorPosition)
            editor.setSelection(pos.line, pos.column)
        }
    }

    // ── 搜索会话 ─────────────────────────────────────────────────────────

    private fun searchOptions(): SearchOptions {
        val regex = viewModel.uiState.value.isRegex
        return SearchOptions(
            if (regex) SearchOptions.TYPE_REGULAR_EXPRESSION else SearchOptions.TYPE_NORMAL,
            !regex,
            RegexBackrefGrammar.DEFAULT,
        )
    }

    private fun openSearch() {
        if (searchSessionOpen) return
        searchSessionOpen = true
        viewModel.openSearch()
        val receiptSearch = editor.subscribeEvent(PublishSearchResultEvent::class.java) { event, _ ->
            if (event.editor == editor) updateSearchResults()
        }
        val receiptChange = editor.subscribeEvent(SelectionChangeEvent::class.java) { event, _ ->
            if (event.cause == SelectionChangeEvent.CAUSE_SEARCH) updateSearchResults()
        }
        searchUnsubscribes.add { receiptSearch.unsubscribe() }
        searchUnsubscribes.add { receiptChange.unsubscribe() }
        searchTxt(viewModel.uiState.value.findText)
    }

    private fun closeSearch() {
        if (!searchSessionOpen) return
        searchSessionOpen = false
        // 搜索框从组合移除不一定派发失焦回调；不清活动项的话，回到编辑器后
        // 工具栏插字/撤销仍会写进那个已经离场的 TextFieldState
        editTarget.clearFocus()
        viewModel.closeSearch()
        editorSearcher.stopSearch()
        searchUnsubscribes.forEach { it.invoke() }
        searchUnsubscribes.clear()
        editor.requestFocus()
        editor.invalidate()
    }

    private fun onFindChange(text: String) {
        viewModel.setFindText(text)
        if (text.isEmpty()) {
            editorSearcher.stopSearch()
            editor.invalidate()
            viewModel.setSearchResult("0")
        } else {
            searchTxt(text)
        }
    }

    private fun onRegexChange(checked: Boolean) {
        viewModel.setRegex(checked)
        searchTxt(viewModel.uiState.value.findText)
    }

    private fun onReplaceCurrent() {
        if (!viewModel.uiState.value.replaceExpanded) {
            viewModel.setReplaceExpanded(true)
            return
        }
        if (editorSearcher.hasQuery()) {
            editorSearcher.replaceCurrentMatch(viewModel.uiState.value.replaceText)
        }
    }

    private fun searchTxt(txt: String) {
        if (txt.isEmpty()) return
        try {
            editorSearcher.search(txt, searchOptions())
        } catch (_: java.util.regex.PatternSyntaxException) {
            // 正则写到一半时不合法是常态，忽略即可
            editorSearcher.stopSearch()
            editor.invalidate()
        }
    }

    private fun updateSearchResults() {
        if (!editorSearcher.hasQuery()) return
        val totalResults = editorSearcher.matchedPositionCount
        val currentPosition = editorSearcher.currentMatchedPositionIndex + 1
        viewModel.setSearchResult(
            "${if (currentPosition > 0) "$currentPosition/" else ""}$totalResults",
        )
    }

    // ── 菜单与弹窗 ───────────────────────────────────────────────────────

    private fun onGrammarSelected(index: Int) {
        val label = viewModel.setGrammar(index) ?: return
        toastOnUi(label)
        viewModel.dismissDialog()
    }

    private fun onAutoWrapChange(checked: Boolean) {
        upEdit(autoWarp = checked)
        putPrefBoolean(PreferKey.editAutoWrap, checked)
        viewModel.setAutoWrap(checked)
    }

    /** 切换规则：只在带源 JSON 时可用，弹窗里板块与字段一次给全。 */
    private fun showSwitchRule() {
        if (viewModel.sourceJson.isNullOrEmpty() || viewModel.sourceType.isNullOrEmpty()) return
        viewModel.setSwitchTab(
            viewModel.tabKey ?: CodeFieldCatalog.tabs(viewModel.sourceType).firstOrNull()?.key
                ?: "base",
        )
        viewModel.showDialog(CodeEditDialog.SwitchRule)
    }

    private fun showRuleSearch() {
        val json = viewModel.sourceJson
        val type = viewModel.sourceType
        if (json.isNullOrEmpty() || type.isNullOrEmpty()) return
        showDialogFragment(RuleSearchDialog(json, type))
    }

    /** 规则搜索弹窗选中字段：切换正文并跳到命中位置。 */
    override fun onRuleFieldSelected(tabKey: String, fieldKey: String, cursorPosition: Int) {
        viewModel.selectField(tabKey, fieldKey, cursorPosition)
    }

    override fun helpActions(): List<SelectItem<String>> = CodeFieldCatalog.helpActions(this)

    override fun onHelpActionSelect(action: String) {
        when (action) {
            "ruleHelp", "rssRuleHelp", "jsHelp", "regexHelp" -> showHelp(action)
        }
    }

    // ── 保存与退出 ───────────────────────────────────────────────────────

    override fun finish() {
        save(check = true)
    }

    /**
     * 三个分支：没改动直接退（仍回传定位信息）；系统返回 / 顶栏返回时若有改动先声明式确认；
     * 菜单「保存」直接回传文本。回程文本走 [CodeEditLauncher.putText]，超阈值改内存中转。
     */
    private fun save(check: Boolean) {
        if (!viewModel.writable) {
            super.finish()
            return
        }
        val text = editor.text.toString()
        // JS 书源编辑模式：保存 = 写库，不把文本回传给调用方
        if (viewModel.jsSourceUrl != null) {
            saveJsSource(text, check)
            return
        }
        val cursorPos = editor.cursor?.left ?: 0
        when {
            text == viewModel.initialText -> {
                sendCursorResult(cursorPos)
                super.finish()
            }

            check -> viewModel.showDialog(CodeEditDialog.ExitConfirm)

            else -> {
                val result = resultIntent(cursorPos)
                CodeEditLauncher.putText(result, text)
                setResult(RESULT_OK, result)
                super.finish()
            }
        }
    }

    /**
     * 保存 JS 书源主脚本。
     *
     * 写库前会重新执行脚本提取 `config`（[JsSourceUpsert.save]），校验不过就留在编辑页并提示原因，
     * 避免把跑不起来的脚本存进书源列表；成功时把书源 URL 回传给列表页刷新。
     *
     * @param script 编辑器当前内容
     * @param check 是否为「返回键退出」路径（true 时先确认是否放弃修改）
     */
    private fun saveJsSource(script: String, check: Boolean) {
        if (script == viewModel.initialText) {
            super.finish()
            return
        }
        if (check) {
            // 与文本模式共用声明式退出确认；JS 模式不回传光标，直接结束
            viewModel.showDialog(CodeEditDialog.ExitConfirm)
            return
        }
        val sourceUrl = viewModel.jsSourceUrl ?: return
        lifecycleScope.launch {
            runCatching { JsSourceUpsert.save(script, sourceUrl) }
                .onSuccess {
                    viewModel.initialText = script
                    setResult(RESULT_OK, Intent().putExtra("origin", it.bookSourceUrl))
                    super.finish()
                }
                .onFailure {
                    toastOnUi(
                        getString(R.string.js_source_save_failed)
                            .format(it.localizedMessage.orEmpty()),
                    )
                    AppLog.put("JS书源保存失败:${it.localizedMessage}", it)
                }
        }
    }

    /**
     * 调试当前 JS 书源（仅 jsSourceUrl 模式下可见）。
     *
     * 先把编辑器当前内容写库（校验不过会提示原因并留在编辑页），再打开
     * [BookSourceDebugActivity]（与书源编辑页的调试入口同款流程）。
     * 调试读的是库里已保存的脚本，所以有未保存改动时必须先落库。
     */
    private fun debugJsSource() {
        val sourceUrl = viewModel.jsSourceUrl ?: return
        val script = editor.text.toString()
        lifecycleScope.launch {
            runCatching { JsSourceUpsert.save(script, sourceUrl) }
                .onSuccess {
                    viewModel.initialText = script
                    startActivity<BookSourceDebugActivity> {
                        putExtra("key", it.bookSourceUrl)
                    }
                }
                .onFailure {
                    toastOnUi(
                        getString(R.string.js_source_save_failed)
                            .format(it.localizedMessage.orEmpty()),
                    )
                    AppLog.put("JS书源调试保存失败:${it.localizedMessage}", it)
                }
        }
    }

    private fun resultIntent(cursorPos: Int): Intent = Intent().apply {
        putExtra("cursorPosition", cursorPos)
        putExtra("fieldKey", viewModel.fieldKey)
        putExtra("tabKey", viewModel.tabKey)
    }

    private fun sendCursorResult(cursorPos: Int) {
        val hasField = !viewModel.fieldKey.isNullOrEmpty() && !viewModel.tabKey.isNullOrEmpty()
        if (cursorPos > 0 || hasField) {
            setResult(RESULT_OK, resultIntent(cursorPos))
        }
    }

    /** 确认「不保存直接退出」：绕过 finish() 的判脏，但仍回传光标与字段定位。 */
    private fun exitWithoutSaving() {
        viewModel.dismissDialog()
        if (viewModel.jsSourceUrl == null) {
            sendCursorResult(editor.cursor?.left ?: 0)
        }
        super.finish()
    }

    // ── 键盘工具栏 ───────────────────────────────────────────────────────

    /** 搜索框持焦时插到 Compose 输入框，否则插进代码编辑器。 */
    override fun sendText(text: String) {
        if (text.isEmpty() || editTarget.insertText(text)) return
        editor.insertText(text, text.length)
    }

    override fun onUndoClicked() {
        if (!editTarget.undo()) editor.undo()
    }

    override fun onRedoClicked() {
        if (!editTarget.redo()) editor.redo()
    }
}
