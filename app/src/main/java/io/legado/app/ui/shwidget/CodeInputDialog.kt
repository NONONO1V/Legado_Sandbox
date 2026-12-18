package io.legado.app.ui.shwidget

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text

import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.widget.components.M3CodeInput
import io.legado.app.ui.widget.code.htmlAttrPattern
import io.legado.app.ui.widget.code.htmlCommentPattern
import io.legado.app.ui.widget.code.htmlTagPattern
import io.legado.app.ui.widget.code.htmlVariablePattern
import io.legado.app.ui.widget.code.jsPattern
import io.legado.app.ui.widget.code.jsonPattern
import io.legado.app.ui.widget.code.operationPattern
import io.legado.app.ui.widget.code.wrapPattern
import splitties.init.appCtx
import splitties.resources.color
import java.util.regex.Pattern

/** 代码编辑弹窗的默认最小高度，与旧版 `dialog_edit_code.xml` 的观感对齐 */
private val CodeDialogMinHeight = 200

/**
 * JSON 代码编辑弹窗。
 *
 * 旧版是 `alert { DialogEditCodeBinding.inflate(...) }`——`NestedScrollView` 里套一个
 * `CodeView`（旧 View 体系）。
 *
 * 现在**UI 从零用 Compose 写**：编辑区换成代码编辑框（`BasicTextField` +
 * `VisualTransformation`），**高亮规则复用原项目 `CodeViewExtensions` 的 [jsonPattern]**，
 * 不再 `AndroidView` 包旧 `CodeView`。
 *
 * 与本包 [TextInputDialog] 一样是**声明式**的，显隐由调用方控制。
 *
 * @param title 标题
 * @param initialValue JSON 文本初值
 * @param patterns 高亮规则；默认 JSON 规则，调用方可换成阅读规则 / HTML 规则
 * @param onConfirm 确认回调，回调编辑后的文本（不自动关窗，校验由调用方做）
 * @param onDismissRequest 取消 / 点外部关闭
 */
@Composable
fun CodeInputDialog(
    title: String,
    initialValue: String,
    onConfirm: (String) -> Unit,
    onDismissRequest: () -> Unit,
    patterns: Map<Pattern, Int> = jsonSyntaxPatterns(),
) {
    var value by remember { mutableStateOf(initialValue) }

    AlertDialog(
    onDismissRequest = onDismissRequest,
    title = {
        Text(text = title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {

                M3CodeInput(
                    value = value,
                    onValueChange = { value = it },
                    patterns = patterns,
                    minHeight = CodeDialogMinHeight,
                    modifier = Modifier.fillMaxWidth(),
                )
    },
    dismissButton = {
        TextButton(onClick = onDismissRequest) {
                Text(text = stringResource(R.string.cancel))
            }
    },
    confirmButton = {
        Button(
                onClick = { onConfirm(value) },
            ) {
                Text(text = stringResource(R.string.confirm))
            }
    },
)
}

/**
 * JSON 高亮规则。
 *
 * Pattern 与颜色都取自旧项目 `CodeViewExtensions.addJsonPattern()`，
 * 这里只把「加到 CodeView 上」的动作换成「返回规则表」，供 Compose 侧消费。
 *
 * 公开给需要自行拼规则表的调用方（如内容编辑弹窗的「阅读规则 + JSON」组合）。
 */
fun jsonSyntaxPatterns(): Map<Pattern, Int> = mapOf(
    jsonPattern to appCtx.color(R.color.md_blue_800),
)

/**
 * HTML 高亮规则（封面 HTML 模板编辑用）。
 *
 * 对应旧项目的 `addHtmlPattern()` + `addJsPattern()` 两次调用：
 * HTML 标签 / 属性 / 注释 / 模板变量，外加嵌在模板里的 JS 的运算符与关键字。
 * Pattern 与颜色一律取自 `CodeViewExtensions`，**不复制不重写**。
 */
fun htmlSyntaxPatterns(): Map<Pattern, Int> = mapOf(
    htmlTagPattern to appCtx.color(R.color.md_red_700),
    htmlAttrPattern to appCtx.color(R.color.md_orange_800),
    htmlCommentPattern to appCtx.color(R.color.md_grey_500),
    htmlVariablePattern to appCtx.color(R.color.md_green_700),
    // addJsPattern() 的三条
    wrapPattern to appCtx.color(R.color.md_blue_grey_500),
    operationPattern to appCtx.color(R.color.md_orange_900),
    jsPattern to appCtx.color(R.color.md_light_blue_600),
)

/**
 * 阅读规则高亮规则（`legadoPattern`：`||` / `&&` / `%%` / `@js:` 等）。
 *
 * 对应旧项目的 `addLegadoPattern()`。
 */
fun legadoSyntaxPatterns(): Map<Pattern, Int> = mapOf(
    io.legado.app.ui.widget.code.legadoPattern to appCtx.color(R.color.md_orange_900),
)

/**
 * 规则编辑框高亮（JSON + JS）。
 *
 * 对应旧 `CodeView.addJsonPattern()` + `addJsPattern()` 两次调用，
 * 用于 TXT 目录规则的替换脚本 / 字典规则里的 JSON 片段。
 */
fun jsSyntaxPatterns(): Map<Pattern, Int> = jsonSyntaxPatterns() + mapOf(
    wrapPattern to appCtx.color(R.color.md_blue_grey_500),
    operationPattern to appCtx.color(R.color.md_orange_900),
    jsPattern to appCtx.color(R.color.md_light_blue_600),
)

/**
 * 规则编辑框高亮（Legado + JSON + JS）。
 *
 * 对应旧 `CodeView.addLegadoPattern()` + `addJsonPattern()` + `addJsPattern()`，
 * 用于字典规则的显示规则等混写 Legado 语法的字段。
 */
fun legadoJsSyntaxPatterns(): Map<Pattern, Int> =
    jsSyntaxPatterns() + legadoSyntaxPatterns()
