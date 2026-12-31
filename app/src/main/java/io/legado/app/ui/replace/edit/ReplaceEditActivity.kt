package io.legado.app.ui.replace.edit

import android.content.Context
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
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.lib.dialogs.SelectItem
import io.legado.app.ui.code.CodeEditActivity
import io.legado.app.ui.code.CodeEditLauncher
import io.legado.app.ui.debug.RegexTestActivity
import io.legado.app.ui.widget.keyboard.ComposeEditTarget
import io.legado.app.ui.widget.keyboard.KeyboardToolPop
import io.legado.app.utils.GSON
import io.legado.app.utils.imeHeight
import io.legado.app.utils.sendToClip
import io.legado.app.utils.setOnApplyWindowInsetsListenerCompat
import io.legado.app.utils.showHelp
import io.legado.app.utils.toastOnUi

/**
 * 编辑替换规则。
 *
 * 已迁到 Compose：表单在 [ReplaceEditScreen]，文本真源在 [ReplaceEditViewModel] 的
 * `StateFlow<ReplaceEditUiState>`。这里只剩四件必须 Activity 出面的事：
 *
 * 1. **键盘工具栏**（[KeyboardToolPop]）的宿主与回调——它是个 `PopupWindow`，靠
 *    `INPUT_METHOD_NEEDED` 与输入法同层显示，换宿主会盖到输入法下面，所以外壳不动；
 * 2. **全屏编辑**（[CodeEditActivity]）的去程与回程：去程带当前框的文本与光标，
 *    回程把结果写回同一个框；
 * 3. 剪切板复制、正则测试页跳转；
 * 4. 保存成功后 `setResult` 并关闭。
 *
 * 迁到 Compose 最麻烦的一处是「当前在编辑哪个框」：旧版靠
 * `window.decorView.findFocus() as? EditText` 拿控件，Compose 页面上根本没有 `EditText`。
 * 现在由 [ComposeEditTarget] 在输入框获焦时登记自己的 `TextFieldState`，
 * 插字/撤销/重做/全屏编辑全部落到那份 state 上。顺带清掉的旧件：
 * `ActivityReplaceEditBinding`、`R.menu.replace_edit`、九个 `TextInputLayout`
 * 与手写的 `setOnApplyWindowInsetsListenerCompat` 根内边距。
 */
class ReplaceEditActivity :
    BaseComposeActivity(),
    KeyboardToolPop.CallBack {

    companion object {

        fun startIntent(
            context: Context,
            id: Long = -1,
            pattern: String? = null,
            isRegex: Boolean = false,
            scope: String? = null,
        ): Intent {
            val intent = Intent(context, ReplaceEditActivity::class.java)
            intent.putExtra("id", id)
            intent.putExtra("pattern", pattern)
            intent.putExtra("isRegex", isRegex)
            intent.putExtra("scope", scope)
            return intent
        }
    }

    private val viewModel by viewModels<ReplaceEditViewModel>()

    /** 输入框与键盘工具栏之间的桥：跨重组复用，不能 `remember` 在组合里 */
    private val editTarget = ComposeEditTarget<ReplaceEditField>()

    /** 去全屏编辑时记下目标框：回来时输入框可能已失焦，不能靠当前焦点反推 */
    private var editingField: ReplaceEditField? = null

    private val softKeyboardTool by lazy {
        KeyboardToolPop(this, lifecycleScope, findViewById<View>(android.R.id.content), this)
    }

    /**
     * 全屏编辑回程。
     *
     * 旧版把结果 `setText` 回 `decorView.findFocus()` 拿到的 `EditText`；这里按去程记下的
     * `editingField` 写回对应输入框的 state，光标位也一并恢复（越界时落到末尾）。
     */
    private val textEditLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val field = editingField
            editingField = null
            if (field == null || result.resultCode != RESULT_OK) {
                return@registerForActivityResult
            }
            val data = result.data
            val text = CodeEditLauncher.readText(data) ?: return@registerForActivityResult
            editTarget.setText(field, text, data?.getIntExtra("cursorPosition", -1) ?: -1)
        }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        softKeyboardTool.attachToWindow(window)
        // 工具栏浮在输入法上方，得让内容根给它让出「输入法高度 + 工具栏高度」。
        // 旧版挂在 binding.root 上，Compose 页没有那个根，挂到内容 FrameLayout 上等价；
        // 这里只负责喂输入法高度，工具栏高度由 KeyboardToolPop 自己量出来加上去
        findViewById<View>(android.R.id.content)?.setOnApplyWindowInsetsListenerCompat { _, insets ->
            softKeyboardTool.initialPadding = insets.imeHeight
            insets
        }
        viewModel.initData(intent)
    }

    override fun onDestroy() {
        super.onDestroy()
        softKeyboardTool.dismiss()
    }

    @Composable
    override fun ComposeContent() {
        val state by viewModel.uiState.collectAsStateWithLifecycle()

        ReplaceEditScreen(
            state = state,
            actions = remember(viewModel) {
                ReplaceEditActions(
                    onBack = { finish() },
                    onSave = {
                        viewModel.save {
                            setResult(RESULT_OK)
                            finish()
                        }
                    },
                    onFullEdit = ::onFullEditClick,
                    onCopyRule = { sendToClip(GSON.toJson(viewModel.currentRule())) },
                    onPasteRule = viewModel::pasteRule,
                    onRegexTest = {
                        val rule = viewModel.currentRule()
                        startActivity(
                            RegexTestActivity.startIntent(
                                context = this@ReplaceEditActivity,
                                pattern = rule.pattern,
                                replacement = rule.replacement,
                                isRegex = rule.isRegex,
                            ),
                        )
                    },
                    onHighlightRuleHelp = { showHelp("highlightRules") },
                    onRegexHelp = { showHelp("regexHelp") },
                    onFieldChange = viewModel::onFieldChange,
                    onIsRegexChange = viewModel::onIsRegexChange,
                    onScopeTitleChange = viewModel::onScopeTitleChange,
                    onScopeContentChange = viewModel::onScopeContentChange,
                    onReadAloudOnlyChange = viewModel::onReadAloudOnlyChange,
                )
            },
            editTarget = editTarget,
        )
    }

    /**
     * 全屏编辑当前聚焦的框：带上文本、光标位，标题取该框的字段名。
     *
     * 与旧版一致：没有输入框持有焦点时只提示、不打开编辑页。
     */
    private fun onFullEditClick() {
        val field = editTarget.activeKey
        if (field == null) {
            toastOnUi(R.string.please_focus_cursor_on_textbox)
            return
        }
        val state = editTarget.stateOf(field) ?: return
        editingField = field
        textEditLauncher.launch(
            Intent(this, CodeEditActivity::class.java).apply {
                CodeEditLauncher.putText(this, state.text.toString())
                putExtra("title", getString(field.labelRes))
                putExtra("cursorPosition", state.selection.start)
            },
        )
    }

    override fun helpActions(): List<SelectItem<String>> = arrayListOf(SelectItem("正则教程", "regexHelp"))

    override fun onHelpActionSelect(action: String) {
        when (action) {
            "regexHelp" -> showHelp("regexHelp")
        }
    }

    /** 工具栏自定义按键：插到当前框的光标处。没有聚焦的框时静默忽略（旧版同样什么都不做）。 */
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
