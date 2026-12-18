package io.legado.app.ui.dict.rule

import io.legado.app.ui.theme.appRadius
import android.app.Activity.RESULT_OK
import android.content.Intent
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.data.appDb
import io.legado.app.data.entities.DictRule
import io.legado.app.lib.dialogs.alert
import io.legado.app.ui.code.CodeEditActivity
import io.legado.app.ui.code.CodeEditLauncher
import io.legado.app.ui.widget.components.M3CodeInput
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.legadoJsSyntaxPatterns
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.getClipText
import io.legado.app.utils.sendToClip
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Save

private const val DialogWidthFraction = 0.95f
private const val DialogMaxHeightFraction = 0.9f
private val DialogMaxWidth = 960.dp

private enum class FieldKey(val labelRes: Int) {
    Name(R.string.name),
    UrlRule(R.string.url_rule),
    ShowRule(R.string.show_rule),
}

/**
 * 字典规则编辑。
 *
 * 旧版是 `BaseDialogFragment(dialog_dict_rule_edit.xml, true)` + 5 项 Toolbar 菜单
 * （调试 / 全屏编辑 / 保存 / 复制 / 粘贴），显示规则框用 `CodeView` 的三套高亮；
 * 本版统一到 [BaseComposeDialogFragment] + [FragmentDialogSurface]
 * （0.95 宽 / 最高 0.9 高 / 960dp 上限，按内容收缩），菜单按 规则编辑弹窗 的口径换成
 * 3 个常显图标 + 溢出菜单，显示规则框换代码编辑框的 [TextFieldValue] 重载并沿用
 * [legadoJsSyntaxPatterns] 的同一份高亮规则——这样既保留语法高亮，又能把
 * [CodeEditActivity] 回传的正文与光标写回对应输入框。
 *
 * 旧版 `focusedEditText: EditText?` + `decorView.findFocus()` 换成
 * `focusedField` / `editingField` 两个字段键（照 `CoverRuleConfigDialog` /
 * 规则编辑弹窗）：每个输入框 `onFocusChanged` 记录键，全屏编辑启动时快照到
 * `editingField`，回传时按 `TextFieldValue(text, TextRange(cursor))` 写回。
 * [registerForActivityResult] 仍在 Fragment 构造期注册，与 View 版写法一致。
 *
 * 去内部 `ViewModel`，规则在 [LaunchedEffect] 里 IO 读取，保存 / 调试 / 粘贴走协程；
 * 覆写 [dismiss] 的未保存确认沿用 规则编辑弹窗，`onDismiss` 指向覆写版。
 * 硬编码中文「剪贴板没有内容 / 格式不对」换成既有字符串资源。
 */
class DictRuleEditDialog() : BaseComposeDialogFragment() {

    constructor(name: String) : this() {
        arguments = Bundle().apply {
            putString("name", name)
        }
    }

    private val fields = mutableStateMapOf<FieldKey, TextFieldValue>().apply {
        FieldKey.entries.forEach { put(it, TextFieldValue("")) }
    }
    private var focusedField: FieldKey? = null
    private var editingField: FieldKey? = null
    private var originalRule: DictRule? = null
    private var loaded = false

    private val textEditLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode != RESULT_OK) {
                editingField = null
                return@registerForActivityResult
            }
            val field = editingField
            if (field == null) {
                toastOnUi(R.string.focus_lost_on_textbox)
                return@registerForActivityResult
            }
            val text = CodeEditLauncher.readText(result.data)
            if (text == null) {
                editingField = null
                return@registerForActivityResult
            }
            val cursor = result.data?.getIntExtra("cursorPosition", -1) ?: -1
            fields[field] = TextFieldValue(text, TextRange(cursor.coerceIn(0, text.length)))
            editingField = null
        }

    override fun onStart() {
        super.onStart()
        setupFragmentDialogWindow()
    }

    @Composable
    override fun ComposeDialogContent() {
        val host = this@DictRuleEditDialog
        val scope = rememberCoroutineScope()
        val ruleName = remember { host.arguments?.getString("name") }
        val patterns = remember { legadoJsSyntaxPatterns() }

        LaunchedEffect(ruleName) {
            val rule = withContext(IO) {
                ruleName?.let { appDb.dictRuleDao.getByName(it) }
            }
            host.originalRule = rule
            if (!host.loaded) {
                host.loaded = true
                rule?.let { host.loadIntoFields(it) }
            }
        }

        FragmentDialogSurface(
            onDismiss = { host.dismiss() },
            widthFraction = DialogWidthFraction,
            maxHeightFraction = DialogMaxHeightFraction,
            maxWidth = DialogMaxWidth,
            title = stringResource(R.string.dict_rule),
            titleActions = {
                IconButton(onClick = { host.onDebugClicked(scope) }) {
                    Icon(imageVector = Icons.Outlined.BugReport, contentDescription = stringResource(R.string.debug))
                }
                IconButton(onClick = { host.onFullEditClicked() }) {
                    Icon(imageVector = Icons.Outlined.Code, contentDescription = stringResource(R.string.edit_content))
                }
                IconButton(onClick = { host.save(scope) { host.dismissAllowingStateLoss() } }) {
                    Icon(imageVector = Icons.Outlined.Save, contentDescription = stringResource(R.string.action_save))
                }
                Box {
                    var menuExpanded by remember { mutableStateOf(false) }
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.menu))
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(text = { Text(text = stringResource(R.string.copy_rule)) }, onClick = {
                            menuExpanded = false
                            host.copyRule()
                        })
                        DropdownMenuItem(text = { Text(text = stringResource(R.string.paste_rule)) }, onClick = {
                            menuExpanded = false
                            host.pasteRule(scope)
                        })
                    }
                }
            },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
            ) {
                DictRuleField(FieldKey.Name, stringResource(R.string.name))
                DictRuleField(FieldKey.UrlRule, stringResource(R.string.url_rule))
                Column {
                    FieldLabel(stringResource(R.string.show_rule))
                    Spacer(modifier = Modifier.height(AppSpacing.xs))
                    M3CodeInput(
                        value = host.fields[FieldKey.ShowRule]?.text.orEmpty(),
                        onValueChange = {
                            host.fields[FieldKey.ShowRule] = TextFieldValue(it)
                        },
                        patterns = patterns,
                        minHeight = 200,
                        // 外层表单滚动会以无限高度测子项，代码框内部自带 verticalScroll；
                        // 夹出有界上限，否则 Compose 直接抛无限高度约束异常。
                        // 焦点回调移到 modifier：M3CodeInput 只收 String，光标/选区由它内部维护。
                        modifier = Modifier
                            .heightIn(max = 200.dp)
                            .onFocusChanged { if (it.hasFocus) host.focusedField = FieldKey.ShowRule },
                    )
                }
            }
        }
    }

    @Composable
    private fun FieldLabel(text: String) {

        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = LocalAppFonts.current.body,
            ),
        )
    }

    @Composable
    private fun DictRuleField(key: FieldKey, label: String) {

        val fonts = LocalAppFonts.current
        val shape = RoundedCornerShape(appRadius())
        val value = fields[key] ?: TextFieldValue("")
        Column {
            FieldLabel(label)
            Spacer(modifier = Modifier.height(AppSpacing.xs))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 40.dp)
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(1.dp, MaterialTheme.colorScheme.outline, shape)
                    .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                contentAlignment = Alignment.TopStart,
            ) {
                BasicTextField(
                    value = value,
                    onValueChange = { fields[key] = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { if (it.hasFocus) focusedField = key },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontFamily = fonts.mono,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                )
            }
        }
    }

    private fun fieldText(key: FieldKey): String = fields[key]?.text.orEmpty()

    private fun loadIntoFields(rule: DictRule) {
        fields[FieldKey.Name] = TextFieldValue(rule.name)
        fields[FieldKey.UrlRule] = TextFieldValue(rule.urlRule)
        fields[FieldKey.ShowRule] = TextFieldValue(rule.showRule)
    }

    private fun buildRule(): DictRule = (originalRule?.copy() ?: DictRule()).apply {
        name = fieldText(FieldKey.Name)
        urlRule = fieldText(FieldKey.UrlRule)
        showRule = fieldText(FieldKey.ShowRule)
    }

    private fun isSame(): Boolean {
        val rule = originalRule ?: return fieldText(FieldKey.Name).isEmpty()
        return rule.name == fieldText(FieldKey.Name) &&
            rule.urlRule == fieldText(FieldKey.UrlRule) &&
            rule.showRule == fieldText(FieldKey.ShowRule)
    }

    private fun save(scope: CoroutineScope, onDone: () -> Unit) {
        val rule = buildRule()
        scope.launch {
            withContext(IO) {
                originalRule?.let { appDb.dictRuleDao.delete(it) }
                appDb.dictRuleDao.insert(rule)
            }
            originalRule = rule
            onDone()
        }
    }

    private fun onDebugClicked(scope: CoroutineScope) {
        val rule = buildRule()
        if (rule.name.isBlank()) {
            toastOnUi(R.string.cannot_empty)
            return
        }
        save(scope) { showDebugDialog(rule) }
    }

    private fun showDebugDialog(rule: DictRule) {
        startActivity<DictRuleDebugActivity> {
            putExtra("name", rule.name)
            putExtra("urlRule", rule.urlRule)
            putExtra("showRule", rule.showRule)
        }
    }

    private fun onFullEditClicked() {
        val field = focusedField
        if (field == null) {
            toastOnUi(R.string.please_focus_cursor_on_textbox)
            return
        }
        val current = fields[field] ?: TextFieldValue("")
        editingField = field
        val intent = Intent(requireActivity(), CodeEditActivity::class.java).apply {
            CodeEditLauncher.putText(this, current.text)
            putExtra("title", getString(field.labelRes))
            putExtra("cursorPosition", current.selection.start)
        }
        textEditLauncher.launch(intent)
    }

    private fun copyRule() {
        context?.sendToClip(GSON.toJson(buildRule()))
    }

    private fun pasteRule(scope: CoroutineScope) {
        val text = context?.getClipText()
        if (text.isNullOrBlank()) {
            toastOnUi(R.string.clipboard_empty)
            return
        }
        scope.launch {
            val rule = withContext(IO) {
                GSON.fromJsonObject<DictRule>(text).getOrNull()
            }
            if (rule == null) {
                toastOnUi(R.string.wrong_format)
                return@launch
            }
            loadIntoFields(rule)
        }
    }

    override fun dismiss() {
        if (!isSame()) {
            alert(R.string.exit) {
                setMessage(R.string.exit_no_save)
                positiveButton(R.string.yes)
                negativeButton(R.string.no) {
                    super.dismiss()
                }
            }
        } else {
            super.dismiss()
        }
    }
}
