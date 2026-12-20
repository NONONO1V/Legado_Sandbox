package io.legado.app.ui.book.toc.rule

import android.os.Bundle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.TxtTocRule
import io.legado.app.lib.dialogs.alert
import io.legado.app.ui.widget.components.M3Input
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.jsSyntaxPatterns
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.getClipText
import io.legado.app.utils.sendToClip
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.regex.Pattern
import java.util.regex.PatternSyntaxException
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Save

private const val DialogWidthFraction = 0.95f
private const val DialogMaxHeightFraction = 0.9f
private val DialogMaxWidth = 960.dp

/** 替换规则框的最大行数：横线形态的多行输入框，语法高亮由 M3Input 的 syntaxPatterns 提供 */
private const val TxtTocCodeMaxLines = 12

/**
 * TXT 目录规则编辑。
 *
 * 旧版是 `BaseDialogFragment(dialog_toc_regex_edit.xml, true)` + Toolbar 菜单里的
 * 保存 / 复制 / 粘贴，替换框用 `CodeView.addJsonPattern()` + `addJsPattern()` 上色；
 * 本版统一到 [BaseComposeDialogFragment] + [FragmentDialogSurface]
 * （0.95 宽 / 最高 0.9 高 / 960dp 上限，按内容收缩，对应旧 `setLayout(MATCH_PARENT, MATCH_PARENT)`），
 * 菜单换成 `titleActions` 的常显保存 + 溢出菜单，替换框换代码编辑框并沿用
 * [jsSyntaxPatterns] 的同一份高亮规则，视觉与旧版一致。
 *
 * 数据层按 Compose 原生写法：去掉内部 `ViewModel`，规则在 [LaunchedEffect] 里 IO 读取，
 * 保存 / 粘贴用协程；`loaded` 保证规则回填只发生一次，不会盖掉用户已改的内容。
 * 覆写 [dismiss] 的「未保存离开」确认沿用 规则编辑弹窗 的口径——
 * `onDismiss` 必须指向覆写版 `dismiss()`（不能用 `dismissAllowingStateLoss()`），
 * 这样返回键、点遮罩、X 按钮三条路径都会走确认；保存成功才用
 * `dismissAllowingStateLoss()` 直接关窗。硬编码中文「名称不能为空 / 剪贴板为空 /
 * 格式不对」全部换成既有字符串资源。
 */
class TxtTocRuleEditDialog() : BaseComposeDialogFragment() {

    constructor(id: Long?) : this() {
        id ?: return
        arguments = Bundle().apply {
            putLong("id", id)
        }
    }

    // 编辑弹窗可能挂在 Activity 上，也可能嵌在选择弹窗 / 内容查询弹窗里；
    // 逐级向上找实现方，最后落到 Activity，避免任一层漏接导致保存静默失效。
    private val callback: Callback?
        get() {
            var fragment = parentFragment
            while (fragment != null) {
                if (fragment is Callback) return fragment
                fragment = fragment.parentFragment
            }
            return activity as? Callback
        }

    // 字段状态放在 Fragment 上，dismiss() 里的 isSame() 才读得到；与 规则编辑弹窗 同口径
    private var ruleName by mutableStateOf("")
    private var ruleRegex by mutableStateOf("")
    private var ruleReplacement by mutableStateOf("")
    private var ruleExample by mutableStateOf("")
    private var loaded = false
    private var originalRule: TxtTocRule? = null

    override fun onStart() {
        super.onStart()
        setupFragmentDialogWindow()
    }

    @Composable
    override fun ComposeDialogContent() {
        val host = this@TxtTocRuleEditDialog
        val scope = rememberCoroutineScope()
        val ruleId = remember { host.arguments?.getLong("id") }
        val patterns = remember { jsSyntaxPatterns() }

        LaunchedEffect(ruleId) {
            val rule = withContext(IO) {
                ruleId?.let { appDb.txtTocRuleDao.get(it) }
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
            title = stringResource(R.string.txt_toc_rule),
            titleActions = {
                IconButton(onClick = { host.save() }) {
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
                FieldLabel(stringResource(R.string.name))
                M3Input(
                    value = host.ruleName,
                    onValueChange = { host.ruleName = it },
                    modifier = Modifier.fillMaxWidth(),
                )
                FieldLabel(stringResource(R.string.regex))
                M3Input(
                    value = host.ruleRegex,
                    onValueChange = { host.ruleRegex = it },
                    modifier = Modifier.fillMaxWidth(),
                )
                FieldLabel(stringResource(R.string.replace_to_js))
                // 横线形态的规则框：语法高亮走 M3Input 的 syntaxPatterns，与书源编辑页同口径
                M3Input(
                    value = host.ruleReplacement,
                    onValueChange = { host.ruleReplacement = it },
                    singleLine = false,
                    maxLines = TxtTocCodeMaxLines,
                    syntaxPatterns = patterns,
                    modifier = Modifier.fillMaxWidth(),
                )
                FieldLabel(stringResource(R.string.example))
                M3Input(
                    value = host.ruleExample,
                    onValueChange = { host.ruleExample = it },
                    modifier = Modifier.fillMaxWidth(),
                )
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

    private fun loadIntoFields(rule: TxtTocRule) {
        ruleName = rule.name
        ruleRegex = rule.rule
        ruleReplacement = rule.replacement
        ruleExample = rule.example.orEmpty()
    }

    private fun buildRule(): TxtTocRule = (originalRule ?: TxtTocRule()).apply {
        name = this@TxtTocRuleEditDialog.ruleName
        rule = this@TxtTocRuleEditDialog.ruleRegex
        replacement = this@TxtTocRuleEditDialog.ruleReplacement
        example = this@TxtTocRuleEditDialog.ruleExample
    }

    private fun isSame(): Boolean {
        val rule = originalRule ?: return ruleName.isEmpty()
        return rule.name == ruleName &&
            rule.rule == ruleRegex &&
            rule.replacement == ruleReplacement &&
            rule.example.orEmpty() == ruleExample
    }

    private fun checkValid(tocRule: TxtTocRule): Boolean {
        if (tocRule.name.isEmpty()) {
            toastOnUi(R.string.cannot_empty)
            return false
        }
        return try {
            Pattern.compile(tocRule.rule, Pattern.MULTILINE)
            true
        } catch (ex: PatternSyntaxException) {
            AppLog.put("正则语法错误或不支持(txt)：${ex.localizedMessage}", ex, true)
            false
        }
    }

    private fun save() {
        val tocRule = buildRule()
        if (!checkValid(tocRule)) return
        callback?.saveTxtTocRule(tocRule)
        dismissAllowingStateLoss()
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
                GSON.fromJsonObject<TxtTocRule>(text).getOrNull()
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

    interface Callback {
        fun saveTxtTocRule(txtTocRule: TxtTocRule)
    }
}
