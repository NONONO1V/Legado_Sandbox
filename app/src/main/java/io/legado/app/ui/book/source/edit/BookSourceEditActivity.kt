package io.legado.app.ui.book.source.edit

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.data.appDb
import io.legado.app.data.entities.BookSource
import io.legado.app.help.config.LocalConfig
import io.legado.app.lib.dialogs.SelectItem
import io.legado.app.lib.dialogs.selector
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.ui.book.search.SearchActivity
import io.legado.app.ui.book.source.debug.BookSourceDebugActivity
import io.legado.app.ui.book.source.usedapi.SourceUsedApiActivity
import io.legado.app.ui.code.CodeEditActivity
import io.legado.app.ui.code.CodeEditLauncher
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.login.SourceLoginActivity
import io.legado.app.ui.qrcode.QrCodeResult
import io.legado.app.ui.widget.dialog.SourceInfoDialog
import io.legado.app.ui.widget.dialog.UrlOptionDialog
import io.legado.app.ui.widget.dialog.VariableDialog
import io.legado.app.ui.widget.keyboard.ComposeEditTarget
import io.legado.app.ui.widget.keyboard.KeyboardToolPop
import io.legado.app.utils.GSON
import io.legado.app.utils.imeHeight
import io.legado.app.utils.isContentScheme
import io.legado.app.utils.launch
import io.legado.app.utils.sendToClip
import io.legado.app.utils.setOnApplyWindowInsetsListenerCompat
import io.legado.app.utils.share
import io.legado.app.utils.shareWithQr
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.showHelp
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.StartActivityContract
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 编辑书源。
 *
 * 已迁到 Compose：66 个字段分六组 Tab 在 [BookSourceEditScreen]，文本真源在
 * [BookSourceEditViewModel] 的 `StateFlow<BookSourceEditUiState>`。旧版 1250 行里约 400 行是
 * RecyclerView 的机械代码（三种 notify、双层 post 定位、itemAnimator 置 null、预览态禁用），
 * Compose 版整体消失。这里只剩六件必须 Activity 出面的事：
 *
 * 1. **键盘工具栏**（[KeyboardToolPop]）的宿主与回调——`PopupWindow` 外壳不能换；
 * 2. **全屏编辑**（[CodeEditActivity]）去程带文本/光标/字段标识，回程写回同一框并定位；
 * 3. 文件选择、二维码导入、分享、复制这些平台能力；
 * 4. 五个 Fragment / Dialog 弹窗（JSON 编辑、变量、URL 参数、源信息、日志）；
 * 5. [finish] 的「保存中禁止退出」与「未保存确认」；
 * 6. 首次进页的规则帮助提示，以及 `onNewIntent` 的复用定位。
 *
 * 「当前在编辑哪个框」由 [ComposeEditTarget] 回答：旧版靠
 * `window.decorView.findFocus() as? EditText`，Compose 页上没有 `EditText`，
 * 工具栏的插字 / 撤销 / 重做会整条断掉。
 */
class BookSourceEditActivity :
    BaseComposeActivity(),
    KeyboardToolPop.CallBack,
    VariableDialog.Callback,
    SourceJsonEditDialog.Callback {

    private val viewModel by viewModels<BookSourceEditViewModel>()

    /** 输入框与键盘工具栏之间的桥：跨重组复用，不能 `remember` 在组合里。 */
    private val editTarget = ComposeEditTarget<BookEditField>()

    /** 去全屏编辑时记下目标框：回来时输入框可能已失焦，不能靠当前焦点反推。 */
    private var editingField: BookEditField? = null

    /**
     * JS 书源兜底重定向。
     *
     * 本页不渲染任何内容，只把代码编辑页的结果（RESULT_OK / 取消）原样转给调用方，
     * 保证详情页、阅读页、换源对话框等依赖 ActivityResult 的入口行为不变。
     */
    private val jsSourceEditRedirect = registerForActivityResult(
        StartActivityContract(CodeEditActivity::class.java),
    ) { result ->
        setResult(result.resultCode, result.data)
        finish()
    }

    private val softKeyboardTool by lazy {
        KeyboardToolPop(this, lifecycleScope, findViewById<View>(android.R.id.content), this)
    }

    private val selectDoc = registerForActivityResult(HandleFileContract()) { result ->
        result.uri?.let { uri ->
            sendText(if (uri.isContentScheme()) uri.toString() else uri.path.toString())
        }
    }

    private val qrCodeResult = registerForActivityResult(QrCodeResult()) { text ->
        if (!text.isNullOrBlank()) viewModel.importSource(text)
    }

    /**
     * 全屏编辑回程。
     *
     * 六个板块里有 8 个重复 `fieldKey`（`name` / `bookList` / `bookUrl` …），必须拿
     * `tabKey` 一起反查，否则会写到别的板块的同名字段上。`text == null` 表示内容没改、
     * 只回传定位参数；空串是「用户把字段清空了」，必须当一次修改回写。
     */
    private val textEditLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val data = result.data
            val tab = BookEditTab.byKey(data?.getStringExtra("tabKey"))
            val field = BookEditField.byKey(data?.getStringExtra("fieldKey"), tab)
                ?: editingField
            editingField = null
            if (result.resultCode != RESULT_OK) return@registerForActivityResult
            val text = CodeEditLauncher.readText(data)
            val cursor = data?.getIntExtra("cursorPosition", -1) ?: -1
            if (field == null) {
                if (text != null && !editTarget.insertText(text)) {
                    toastOnUi(R.string.focus_lost_on_textbox)
                }
                return@registerForActivityResult
            }
            if (text != null) {
                editTarget.setText(field, text, cursor)
                viewModel.onFieldChange(field, text)
            }
            // 全屏编辑内部可切换板块，按字段所属 Tab 定位，不能只滚当前 Tab
            viewModel.locate(field, tab)
        }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        softKeyboardTool.attachToWindow(window)
        // 工具栏浮在输入法上方，内容根由它补「输入法 + 工具栏」高度；这里只喂输入法高度。
        // 旧版还自己改了导航栏内边距，Compose 侧统一交给列表的 navigationBarBottomInset
        findViewById<View>(android.R.id.content)?.setOnApplyWindowInsetsListenerCompat { _, insets ->
            softKeyboardTool.initialPadding = insets.imeHeight
            insets
        }
        lifecycleScope.launch {
            viewModel.events.collect { event ->
                when (event) {
                    is BookEditEvent.Saved -> handleSaved(event.source, event.purpose)
                    is BookEditEvent.ShowVariable -> showDialogFragment(
                        VariableDialog(event.title, event.key, event.variable, event.comment),
                    )
                }
            }
        }
        viewModel.start(intent)
    }

    private fun redirectToJsEditorIfNeeded(sourceIntent: Intent): Boolean {
        val sourceUrl = sourceIntent.getStringExtra(BookSourceEditLauncher.EXTRA_SOURCE_URL)
            ?: return false
        if (sourceUrl.isBlank()) return false
        if (!BookSourceEditLauncher.isJsSource(sourceUrl)) return false
        jsSourceEditRedirect.launch {
            putExtra(CodeEditActivity.EXTRA_JS_SOURCE_URL, sourceUrl)
        }
        return true
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (redirectToJsEditorIfNeeded(intent)) return
        // singleTask 复用实例：书源内容查询页再次点结果时直接定位，不重建表单
        if (viewModel.uiState.value.loaded) viewModel.locateFromIntent(intent)
    }

    override fun onPostCreate(savedInstanceState: Bundle?) {
        super.onPostCreate(savedInstanceState)
        if (!LocalConfig.ruleHelpVersionIsLast) {
            showHelp("ruleHelp")
        }
    }

    /**
     * 退出守卫：保存协程还在写库时销毁 Activity 会取消协程导致数据丢失；
     * 表单与实体不同时先弹声明式确认，确认后走 [reallyFinish] 绕过守卫。
     */
    override fun finish() {
        if (viewModel.isSaving()) {
            toastOnUi(R.string.save_ing)
            return
        }
        if (viewModel.isDirty()) {
            viewModel.showExitConfirm()
        } else {
            if (viewModel.wasSaved()) {
                setResult(RESULT_OK, Intent().putExtra("origin", viewModel.resultOrigin()))
            }
            super.finish()
        }
    }

    /** 确认「不保存直接退出」：绕过 [finish] 的判脏，但仍保留系统返回键行为。 */
    private fun reallyFinish() {
        super.finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        softKeyboardTool.dismiss()
    }

    @Composable
    override fun ComposeContent() {
        val state by viewModel.uiState.collectAsStateWithLifecycle()

        BookSourceEditScreen(
            state = state,
            actions = remember(viewModel) {
                BookEditActions(
                    onBack = { finish() },
                    onSave = { viewModel.requestSave(BookSavePurpose.Finish) },
                    onDebug = { viewModel.requestSave(BookSavePurpose.Debug) },
                    onLogin = { viewModel.requestSave(BookSavePurpose.Login) },
                    onSearch = { viewModel.requestSave(BookSavePurpose.Search) },
                    onUsedApi = { viewModel.requestSave(BookSavePurpose.UsedApi) },
                    onFullEdit = ::onFullEditClick,
                    onEditJson = ::showSourceJsonEdit,
                    onAutoCompleteChange = viewModel::onAutoCompleteChange,
                    onCopySource = { sendToClip(GSON.toJson(viewModel.currentSource())) },
                    onPasteSource = viewModel::pasteSource,
                    onSetSourceVariable = { viewModel.requestSave(BookSavePurpose.Variable) },
                    onClearCookie = {
                        viewModel.clearCookie(viewModel.currentSource().bookSourceUrl)
                    },
                    onQrImport = { qrCodeResult.launch() },
                    onShareStr = { share(GSON.toJson(viewModel.currentSource())) },
                    onShareQr = {
                        shareWithQr(
                            GSON.toJson(viewModel.currentSource()),
                            getString(R.string.share_book_source),
                            ErrorCorrectionLevel.L,
                        )
                    },
                    onLog = { showDialogFragment<AppLogDialog>() },
                    onSourceInfo = ::showSourceInfo,
                    onHelp = { showHelp("ruleHelp") },
                    onFieldChange = viewModel::onFieldChange,
                    onFlagChange = viewModel::onFlagChange,
                    onTypeIndexChange = viewModel::onTypeIndexChange,
                    onTabSelected = viewModel::onTabSelected,
                    onOpenFullEdit = ::openFullEdit,
                    onExitConfirm = {
                        viewModel.dismissDialog()
                        reallyFinish()
                    },
                    onDismissDialog = viewModel::dismissDialog,
                    onOverwriteConfirm = viewModel::confirmOverwrite,
                    onLocateConsumed = viewModel::onLocateConsumed,
                )
            },
            editTarget = editTarget,
        )
    }

    /** 保存成功后的分派。六个入口共用一道闸门，结果由一次性事件送回。 */
    private fun handleSaved(source: BookSource, purpose: BookSavePurpose) {
        when (purpose) {
            BookSavePurpose.Finish -> {
                setResult(RESULT_OK, Intent().putExtra("origin", source.bookSourceUrl))
                // 保存成功就该直接退出。走 finish() 会再判一次脏，开着「规则自动补全」时
                // 二次补全可能让重新解析的表单与刚落库的实体不等，反而弹出「未保存」确认
                reallyFinish()
            }

            BookSavePurpose.Debug -> startActivity<BookSourceDebugActivity> {
                putExtra("key", source.bookSourceUrl)
            }

            BookSavePurpose.Login -> startActivity<SourceLoginActivity> {
                putExtra("type", "bookSource")
                putExtra("key", source.bookSourceUrl)
            }

            BookSavePurpose.Search -> SearchActivity.start(this, source)

            BookSavePurpose.UsedApi -> startActivity<SourceUsedApiActivity> {
                putExtra("sourceUrl", source.bookSourceUrl)
            }

            BookSavePurpose.Variable -> viewModel.prepareVariable(source)
        }
    }

    /**
     * 全屏编辑：优先当前聚焦的框，焦点已随滚动丢失时回退到最近编辑过的字段。
     *
     * 输入框在长列表里滚出视口就被回收，[ComposeEditTarget.activeKey] 随之清空；此时
     * 用户点「全屏编辑」显然还是想接着编辑刚才那个框，只认当前焦点只会得到一句
     * 「请先聚焦输入框」。回程按字段所属 Tab 定位，所以跨页签回退也不会滚错地方。
     */
    private fun onFullEditClick() {
        val field = editTarget.activeKey ?: editTarget.lastKey
        if (field == null) {
            toastOnUi(R.string.please_focus_cursor_on_textbox)
            return
        }
        val state = editTarget.stateOf(field) ?: return
        launchFullEdit(field, state.text.toString(), state.selection.start)
    }

    /** 超长字段的只读预览被点击：整篇文本进全屏编辑，光标从头开始。 */
    private fun openFullEdit(field: BookEditField) {
        val text = editTarget.stateOf(field)?.text?.toString()
            ?: viewModel.uiState.value.values[field].orEmpty()
        launchFullEdit(field, text, 0)
    }

    private fun launchFullEdit(field: BookEditField, text: String, cursor: Int) {
        editingField = field
        textEditLauncher.launch(
            Intent(this, CodeEditActivity::class.java).apply {
                CodeEditLauncher.putText(this, text)
                putExtra("title", fieldLabel(field))
                putExtra("cursorPosition", cursor)
                putExtra("sourceType", "bookSource")
                putExtra("sourceKey", viewModel.currentSource().bookSourceUrl)
                putExtra("fieldKey", field.key)
                putExtra("tabKey", field.tab.key)
            },
        )
    }

    private fun fieldLabel(field: BookEditField): String =
        if (field.labelRes != 0) getString(field.labelRes) else field.literalLabel

    /** 源信息：代码行数取 JSON 的实际行数，文件大小取序列化字节数。 */
    private fun showSourceInfo() {
        val source = viewModel.currentSource()
        val raw = GSON.toJson(source)
        showDialogFragment(
            SourceInfoDialog().apply {
                sourceName = source.bookSourceName
                customOrder = source.customOrder
                lastUpdateTime = source.lastUpdateTime
                codeLines = SourceInfoDialog.countSourceCodeLines(raw)
                fileSize = raw.toByteArray(Charsets.UTF_8).size.toLong()
            },
        )
    }

    private fun showSourceJsonEdit() {
        showDialogFragment(SourceJsonEditDialog(GSON.toJson(viewModel.currentSource())))
    }

    override fun onSourceJsonSaved(json: String) {
        if (!viewModel.applyJson(json)) {
            toastOnUi(R.string.json_format)
        }
    }

    override fun setVariable(key: String, variable: String?) {
        viewModel.setVariable(key, variable)
    }

    /** 分组框额外给「插入分组」，其它输入框给「选择文件」；无焦点时两项都不给。 */
    override fun helpActions(): List<SelectItem<String>> {
        val items = arrayListOf(
            SelectItem("插入URL参数", "urlOption"),
            SelectItem("书源教程", "ruleHelp"),
            SelectItem("js教程", "jsHelp"),
            SelectItem("正则教程", "regexHelp"),
        )
        when (editTarget.activeKey) {
            BookEditField.BaseSourceGroup -> items.add(SelectItem("插入分组", "addGroup"))
            null -> Unit
            else -> items.add(SelectItem("选择文件", "selectFile"))
        }
        return items
    }

    override fun onHelpActionSelect(action: String) {
        when (action) {
            "addGroup" -> alertGroups()
            "urlOption" -> UrlOptionDialog(this) { sendText(it) }.show()
            "ruleHelp" -> showHelp("ruleHelp")
            "jsHelp" -> showHelp("jsHelp")
            "regexHelp" -> showHelp("regexHelp")
            "selectFile" -> selectDoc.launch {
                mode = HandleFileContract.FILE
            }
        }
    }

    /** 插入已有分组名，查库放 IO；选择结果直接插到当前框的光标处。 */
    private fun alertGroups() {
        lifecycleScope.launch {
            val groups = withContext(IO) { appDb.bookSourceDao.allGroups() }
            selector(groups) { _, group, _ -> sendText(group) }
        }
    }

    /** 工具栏自定义按键：插到当前框的光标处。旧版那段 `smoothScrollBy` 光标跟随
     * 在 Compose 侧由输入框的 TextFieldState 重载内置，不需要再算屏幕坐标。 */
    override fun sendText(text: String) {
        editTarget.insertText(text)
    }

    override fun onUndoClicked() {
        editTarget.undo()
    }

    override fun onRedoClicked() {
        editTarget.redo()
    }
}
