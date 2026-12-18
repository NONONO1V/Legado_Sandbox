package io.legado.app.ui.rss.source.edit

import android.os.Bundle
import com.google.gson.Gson
import com.google.gson.JsonParser
import io.legado.app.R
import io.legado.app.help.IntentData
import io.legado.app.ui.shwidget.jsonSyntaxPatterns
import io.legado.app.ui.widget.dialog.BaseContentEditDialog
import java.util.regex.Pattern

/**
 * 订阅源 JSON 编辑弹窗。
 *
 * 口径与 [io.legado.app.ui.book.source.edit.SourceJsonEditDialog] 一致：源文本存 `arguments`、
 * 保存回传走 [Callback]、校验失败在弹窗内提示。高亮只要 JSON 一条规则（订阅源里没有
 * 阅读规则语法）。
 */
class RssSourceJsonEditDialog() : BaseContentEditDialog() {

    constructor(sourceJson: String) : this() {
        arguments = Bundle().apply {
            putString(ARG_JSON, IntentData.put(sourceJson))
        }
    }

    /** 保存回传。宿主实现 */
    interface Callback {
        fun onRssSourceJsonSaved(json: String)
    }

    private val patterns: Map<Pattern, Int> = jsonSyntaxPatterns()

    override fun getTitle(): CharSequence = getString(R.string.edit_content)

    override fun getSourceType(): String = "rssSourceJson"

    override val syntaxPatterns: Map<Pattern, Int> get() = patterns

    override fun onContentReady() {
        loadJson()
    }

    override fun onSave(content: String): Boolean {
        return try {
            JsonParser.parseString(content)
            (activity as? Callback)?.onRssSourceJsonSaved(content)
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
