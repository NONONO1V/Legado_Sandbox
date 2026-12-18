package io.legado.app.ui.book.source.edit

import android.os.Bundle
import com.google.gson.Gson
import com.google.gson.JsonParser
import io.legado.app.R
import io.legado.app.help.IntentData
import io.legado.app.ui.shwidget.jsonSyntaxPatterns
import io.legado.app.ui.shwidget.legadoSyntaxPatterns
import io.legado.app.ui.widget.dialog.BaseContentEditDialog
import java.util.regex.Pattern

/**
 * 书源 JSON 编辑弹窗。
 *
 * 与旧版的差别：
 * - 源文本改存 `arguments`（大 JSON 经 [IntentData] 暂存），构造时传的字段在
 *   Fragment 被系统重建后会丢，这里不再依赖它；
 * - 保存回调改成 [Callback]，由宿主 `BookSourceEditActivity` 实现，重建后仍然接得上；
 * - 校验失败的提示不再弹旧 `alert`，走 [showError] 在弹窗内显示。
 */
class SourceJsonEditDialog() : BaseContentEditDialog() {

    constructor(sourceJson: String) : this() {
        arguments = Bundle().apply {
            putString(ARG_JSON, IntentData.put(sourceJson))
        }
    }

    /** 保存回传。宿主实现 */
    interface Callback {
        fun onSourceJsonSaved(json: String)
    }

    private val patterns: Map<Pattern, Int> = jsonSyntaxPatterns() + legadoSyntaxPatterns()

    override fun getTitle(): CharSequence = getString(R.string.edit_content)

    override fun getSourceType(): String = "bookSourceJson"

    override val syntaxPatterns: Map<Pattern, Int> get() = patterns

    override fun onContentReady() {
        loadJson()
    }

    override fun onSave(content: String): Boolean {
        return try {
            JsonParser.parseString(content)
            (activity as? Callback)?.onSourceJsonSaved(content)
            true
        } catch (e: Exception) {
            showError("${getString(R.string.json_format)}\n${e.message}")
            false
        }
    }

    override fun onReset() {
        loadJson()
    }

    /** 把源 JSON 格式化后铺进编辑区；解析不了就原样显示 */
    private fun loadJson() {
        val sourceJson = arguments?.getString(ARG_JSON)
            ?.let { IntentData.get(it) }
            ?: return
        val formatted = try {
            Gson().toJson(JsonParser.parseString(sourceJson))
        } catch (e: Exception) {
            sourceJson
        }
        setContentText(formatted)
    }

    companion object {
        private const val ARG_JSON = "sourceJson"
    }
}
