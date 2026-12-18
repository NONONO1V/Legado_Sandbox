package io.legado.app.ui.widget.dialog

import android.os.Bundle
import io.legado.app.R
import io.legado.app.help.IntentData
import io.legado.app.ui.shwidget.legadoJsSyntaxPatterns
import java.util.regex.Pattern

/**
 * 代码查看/编辑对话框
 *
 * 用于导入书源、订阅源、替换规则、TTS、字典规则、主题等时查看和编辑 JSON 内容。
 *
 * - 只读模式（disableEdit = true）：仅查看，隐藏保存/重置按钮，禁用编辑
 * - 编辑模式（disableEdit = false）：可编辑，通过 [Callback] 回调保存
 *
 * 继承 [BaseContentEditDialog]，拥有搜索、全屏编辑器、复制全部等功能。
 *
 * 注意：本类目前**没有调用点**——导入来源、规则编辑那批页面早已改用
 * `ui/shwidget/CodeInputDialog`（声明式弹窗）与 `M3CodeInput`。
 * 保留是为了不破坏「整屏代码查看」这条形态，迁移到新基类后与其它内容编辑弹窗同口径；
 * 若后续确认无人使用，可以整文件删除。
 */
class CodeDialog() : BaseContentEditDialog() {

    constructor(code: String, disableEdit: Boolean = true, requestId: String? = null) : this() {
        arguments = Bundle().apply {
            putBoolean(ARG_DISABLE_EDIT, disableEdit)
            putString(ARG_CODE, IntentData.put(code))
            putString(ARG_REQUEST_ID, requestId)
        }
    }

    private val patterns: Map<Pattern, Int> = legadoJsSyntaxPatterns()

    override fun getTitle(): CharSequence {
        return if (isReadOnly) "code view" else getString(R.string.edit_content)
    }

    override val isReadOnly: Boolean
        get() = arguments?.getBoolean(ARG_DISABLE_EDIT) == true

    override fun getSourceType(): String = "codeDialog"

    override val syntaxPatterns: Map<Pattern, Int> get() = patterns

    override fun onContentReady() {
        loadContent()
    }

    override fun onSave(content: String): Boolean {
        val requestId = arguments?.getString(ARG_REQUEST_ID)
        (parentFragment as? Callback)?.onCodeSave(content, requestId)
            ?: (activity as? Callback)?.onCodeSave(content, requestId)
        return true
    }

    override fun onReset() {
        // 恢复为原始内容
        loadContent()
    }

    private fun loadContent() {
        arguments?.getString(ARG_CODE)?.let { key ->
            // IntentData.get 是泛型函数，这里的结果只喂给 setContentText(String)，
            // 作为语句调用时没有目标类型可推断，必须显式给 String
            IntentData.get<String>(key)?.let { setContentText(it) }
        }
    }

    interface Callback {
        fun onCodeSave(code: String, requestId: String?)
    }

    companion object {
        private const val ARG_DISABLE_EDIT = "disableEdit"
        private const val ARG_CODE = "code"
        private const val ARG_REQUEST_ID = "requestId"
    }
}
