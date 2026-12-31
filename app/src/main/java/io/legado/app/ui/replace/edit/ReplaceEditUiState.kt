package io.legado.app.ui.replace.edit

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import io.legado.app.R

/**
 * 替换规则表单里的输入项。
 *
 * 存在的意义是给「当前在编辑哪个框」一个标识：键盘工具栏要在光标处插字、
 * 全屏编辑要把结果写回同一个框，都得先知道焦点落在哪（见
 * [io.legado.app.ui.widget.keyboard.ComposeEditTarget]）。View 版不需要它——
 * 那边直接 `decorView.findFocus()` 拿到 `EditText` 本身。
 *
 * [labelRes] 是该框的标题：既做页面上方的字段标签，也做全屏编辑页的标题
 * （旧版取的是 `TextInputLayout.hint`，等价）。
 */
enum class ReplaceEditField(@StringRes val labelRes: Int) {
    Name(R.string.replace_rule_summary),
    Group(R.string.group),
    Pattern(R.string.replace_rule),
    Replacement(R.string.replace_to),
    Scope(R.string.replace_scope),
    ExcludeScope(R.string.replace_exclude_scope),
    Timeout(R.string.timeout_millisecond),
}

/**
 * 替换规则编辑页的状态真源。
 *
 * 与旧版的差别：九个输入框的原文全部收进这里（旧版散在 `ActivityReplaceEditBinding` 的各控件里，
 * `getReplaceRule()` 才一次性读控件）。收进来的直接好处是「全屏编辑回写」「粘贴规则覆盖」
 * 都变成改一个 StateFlow，而不是去 `findViewById` 一个个 `setText`。
 *
 * 超时时间仍是字符串（[timeout]）：输入中间态（空串、只打了个 `3`）必须原样保留，
 * 解析只在保存时发生，见 [ReplaceEditViewModel.currentRule]。
 */
@Immutable
data class ReplaceEditUiState(
    val loaded: Boolean = false,
    val name: String = "",
    val group: String = "",
    val pattern: String = "",
    val replacement: String = "",
    val isRegex: Boolean = false,
    val scopeTitle: Boolean = false,
    val scopeContent: Boolean = true,
    // 仅朗读（听书）时生效：勾选后只替换朗读文本，阅读正文与标题保持原样
    val readAloudOnly: Boolean = false,
    val scope: String = "",
    val excludeScope: String = "",
    val timeout: String = "3000",
)
