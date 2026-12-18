package io.legado.app.ui.rss.source.edit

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
import io.legado.app.data.entities.RssSource
import io.legado.app.help.config.LocalConfig
import io.legado.app.lib.dialogs.SelectItem
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.ui.code.CodeEditActivity
import io.legado.app.ui.code.CodeEditLauncher
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.login.SourceLoginActivity
import io.legado.app.ui.qrcode.QrCodeResult
import io.legado.app.ui.rss.source.debug.RssSourceDebugActivity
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
import io.legado.app.utils.hideSoftInput
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.launch

/**
 * 编辑订阅源。
 *
 * 已迁到 Compose：36 个字段分四组 Tab 在 [RssSourceEditScreen]，文本真源在
 * [RssSourceEditViewModel] 的 `StateFlow<RssSourceEditUiState>`。旧版 913 行里约 500 行是
 * RecyclerView 的机械代码（三种 notify、双层 post 定位、itemAnimator 置 null、
 * SpanSizeLookup 半宽），Compose 版整体消失。这里只剩六件必须 Activity 出面的事：
 *
 * 1. **键盘工具栏**（[KeyboardToolPop]）的宿主与回调——`PopupWindow` 外壳不能换；
 * 2. **全屏编辑**（[CodeEditActivity]）去程带文本/光标/字段标识，回程写回同一框并定位；
 * 3. 文件选择、二维码导入、分享、复制这些平台能力；
 * 4. 六个 Fragment / Dialog 弹窗（JSON 编辑、变量、URL 参数、源信息、日志）；
 * 5. [finish] 的「保存中禁止退出」与「未保存确认」；
 * 6. 首次进页的规则帮助提示。
 *
 * 「当前在编辑哪个框」由 [ComposeEditTarget] 回答：旧版靠
 * `window.decorView.findFocus() as? EditText`，Compose 页上没有 `EditText`，
 * 工具栏的插字 / 撤销 / 重做会整条断掉。
 */
class RssSourceEditActivity :
    BaseComposeActivity(),
    KeyboardToolPop.CallBack,
    VariableDialog.Callback,
    RssSourceJsonEditDialog.Callback {

    private val viewModel by viewModels<RssSourceEditViewModel>()

    /** 输入框与键盘工具栏之间的桥：跨重组复用，不能 `remember` 在组合里。 */
    private val editTarget = ComposeEditTarget<RssEditField>()

    /** 去全屏编辑时记下目标框：回来时输入框可能已失焦，不能靠当前焦点反推。 */
    private var editingField: RssEditField? = null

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
     * `text == null` 表示内容没改、只回传定位参数；空串是「用户把字段清空了」，必须当一次
     * 修改回写。没有 `fieldKey` 时退回到去程记下的框（旧版这时用 `findFocus()` 找 EditText）。
     */
    private val textEditLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val data = result.data
            val field = data?.getStringExtra("fieldKey")?.let { RssEditField.byKey(it) }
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
            viewModel.locate(field)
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
                    is RssEditEvent.Saved -> handleSaved(event.source, event.purpose)
                    is RssEditEvent.ShowVariable -> showDialogFragment(
                        VariableDialog(event.title, event.key, event.variable, event.comment),
                    )
                }
            }
        }
        viewModel.start(intent)
    }

    override fun onPostCreate(savedInstanceState: Bundle?) {
        super.onPostCreate(savedInstanceState)
        if (!LocalConfig.ruleHelpVersionIsLast) {
            showHelp("rssRuleHelp")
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
            if (viewModel.wasSaved()) setResult(RESULT_OK)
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

        RssSourceEditScreen(
            state = state,
            actions = remember(viewModel) {
                RssEditActions(
                    onBack = { finish() },
                    onSave = { viewModel.requestSave(SavePurpose.Finish) },
                    onDebug = { viewModel.requestSave(SavePurpose.Debug) },
                    onLogin = { viewModel.requestSave(SavePurpose.Login) },
                    onFullEdit = ::onFullEditClick,
                    onEditJson = {
                        showDialogFragment(
                            RssSourceJsonEditDialog(GSON.toJson(viewModel.currentSource())),
                        )
                    },
                    onAutoCompleteChange = viewModel::onAutoCompleteChange,
                    onCopySource = { sendToClip(GSON.toJson(viewModel.currentSource())) },
                    onPasteSource = viewModel::pasteSource,
                    onSetSourceVariable = { viewModel.requestSave(SavePurpose.Variable) },
                    onClearCookie = { viewModel.clearCookie(viewModel.currentSource().sourceUrl) },
                    onQrImport = { qrCodeResult.launch() },
                    onShareStr = { share(GSON.toJson(viewModel.currentSource())) },
                    onShareQr = {
                        shareWithQr(
                            GSON.toJson(viewModel.currentSource()),
                            getString(R.string.share_rss_source),
                            ErrorCorrectionLevel.L,
                        )
                    },
                    onLog = { showDialogFragment<AppLogDialog>() },
                    onSourceInfo = ::showSourceInfo,
                    onHelp = { showHelp("rssRuleHelp") },
                    onFieldChange = viewModel::onFieldChange,
                    onFlagChange = viewModel::onFlagChange,
                    onTypeIndexChange = viewModel::onTypeIndexChange,
                    onArticleStyleIndexChange = viewModel::onArticleStyleIndexChange,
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

    /** 保存成功后的分派。四个入口共用一道闸门，结果由一次性事件送回。 */
    private fun handleSaved(source: RssSource, purpose: SavePurpose) {
        when (purpose) {
            SavePurpose.Finish -> {
                setResult(RESULT_OK)
                // 保存成功就该直接退出。走 finish() 会再判一次脏，开着「规则自动补全」时
                // 二次补全可能让重新解析的表单与刚落库的实体不等，反而弹出「未保存」确认
                reallyFinish()
            }

            SavePurpose.Debug -> startActivity<RssSourceDebugActivity> {
                putExtra("key", source.sourceUrl)
            }

            SavePurpose.Login -> startActivity<SourceLoginActivity> {
                putExtra("type", "rssSource")
                putExtra("key", source.sourceUrl)
            }

            SavePurpose.Variable -> viewModel.prepareVariable(source)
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
    private fun openFullEdit(field: RssEditField) {
        val text = editTarget.stateOf(field)?.text?.toString()
            ?: viewModel.uiState.value.values[field].orEmpty()
        launchFullEdit(field, text, 0)
    }

    private fun launchFullEdit(field: RssEditField, text: String, cursor: Int) {
        editingField = field
        textEditLauncher.launch(
            Intent(this, CodeEditActivity::class.java).apply {
                CodeEditLauncher.putText(this, text)
                putExtra("title", fieldLabel(field))
                putExtra("cursorPosition", cursor)
                putExtra("sourceType", "rssSource")
                putExtra("sourceKey", viewModel.currentSource().sourceUrl)
                putExtra("fieldKey", field.key)
                putExtra("tabKey", field.tab.key)
            },
        )
    }

    private fun fieldLabel(field: RssEditField): String =
        if (field.labelRes != 0) getString(field.labelRes) else field.literalLabel

    /** 源信息：代码行数取 JSON 的实际行数，文件大小取序列化字节数。 */
    private fun showSourceInfo() {
        val source = viewModel.currentSource()
        val raw = GSON.toJson(source)
        showDialogFragment(
            SourceInfoDialog().apply {
                sourceName = source.sourceName
                customOrder = source.customOrder
                lastUpdateTime = source.lastUpdateTime
                codeLines = SourceInfoDialog.countSourceCodeLines(raw)
                fileSize = raw.toByteArray(Charsets.UTF_8).size.toLong()
            },
        )
    }

    override fun onRssSourceJsonSaved(json: String) {
        if (!viewModel.applyJson(json)) {
            toastOnUi(R.string.json_format)
        }
    }

    override fun setVariable(key: String, variable: String?) {
        viewModel.setVariable(key, variable)
    }

    override fun helpActions(): List<SelectItem<String>> = arrayListOf(
        SelectItem("插入URL参数", "urlOption"),
        SelectItem("订阅源教程", "ruleHelp"),
        SelectItem("js教程", "jsHelp"),
        SelectItem("正则教程", "regexHelp"),
        SelectItem("选择文件", "selectFile"),
    )

    override fun onHelpActionSelect(action: String) {
        when (action) {
            "urlOption" -> UrlOptionDialog(this) { sendText(it) }.show()
            "ruleHelp" -> showHelp("rssRuleHelp")
            "jsHelp" -> showHelp("jsHelp")
            "regexHelp" -> showHelp("regexHelp")
            "selectFile" -> selectDoc.launch {
                mode = HandleFileContract.FILE
            }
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
