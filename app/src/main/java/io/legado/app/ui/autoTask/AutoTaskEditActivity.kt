@file:OptIn(ExperimentalMaterial3Api::class)

package io.legado.app.ui.autoTask

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import androidx.activity.addCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.model.AutoTask
import io.legado.app.model.AutoTaskRule
import io.legado.app.ui.code.CodeEditActivity
import io.legado.app.ui.code.CodeEditLauncher
import io.legado.app.ui.login.SourceLoginActivity
import io.legado.app.ui.shwidget.legadoJsSyntaxPatterns
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.widget.code.CodeView
import io.legado.app.ui.widget.components.VerticalScrollbar
import io.legado.app.utils.CronSchedule
import io.legado.app.utils.GSON
import io.legado.app.utils.sendToClip
import io.legado.app.utils.showHelp
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi
import java.util.regex.Pattern
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Save

/**
 * 定时任务编辑页。
 *
 * UI 直用 Material 3：顶栏 [TopAppBar]、输入框 [OutlinedTextField]、设置行
 * [Switch]、菜单 [DropdownMenu]、确认框 [AlertDialog]。配色与排版全部取
 * `MaterialTheme`，自定义字体经 `rememberAppTypography()` 注入 M3 排版档位。
 * 代码框沿用上游做法：[CodeView] 通过 `AndroidView` 挂进组合，复用仓库既有的
 * 正则高亮与光标管理；全屏编辑交给 Sora 的 [CodeEditActivity]。
 *
 * 字段值用组合外的 [fields] 持有（全屏编辑回传要写），[AutoTaskEditViewModel] 的
 * 初始化 / 保存 / 粘贴链路原样复用。对外契约不变：[startIntent] 签名与 `id` extra 保持原样。
 */
class AutoTaskEditActivity : BaseComposeActivity() {

    companion object {
        fun startIntent(context: Context, id: String? = null): Intent = Intent(context, AutoTaskEditActivity::class.java).apply {
            if (!id.isNullOrBlank()) {
                putExtra("id", id)
            }
        }
    }

    private val viewModel by viewModels<AutoTaskEditViewModel>()

    /** 字段文本真源（组合外持有，全屏编辑回传从这里写回并触发重组）。 */
    private val fields = mutableStateMapOf<String, String>()
    private var enable by mutableStateOf(true)
    private var cookieJar by mutableStateOf(true)
    private var task by mutableStateOf<AutoTaskRule?>(null)
    private var originTask: AutoTaskRule? = null

    private var exitConfirm by mutableStateOf(false)
    private var message by mutableStateOf<String?>(null)

    private val textEditLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                val data = result.data
                val text = CodeEditLauncher.readText(data)
                val fieldKey = data?.getStringExtra("fieldKey")
                if (text != null && !fieldKey.isNullOrEmpty()) {
                    fields[fieldKey] = text
                }
            }
        }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        viewModel.initData(intent) { rule ->
            applyRule(rule)
            originTask = rule.copy()
        }
        // 返回键走 dispatcher，与项目其它 Compose 页一致；有未保存改动先弹确认
        onBackPressedDispatcher.addCallback(this) {
            if (currentDraft() != (originTask ?: task)) {
                exitConfirm = true
            } else {
                isEnabled = false
                onBackPressedDispatcher.onBackPressed()
            }
        }
    }

    /** 把实体灌进字段状态（初始化与粘贴共用）。 */
    private fun applyRule(rule: AutoTaskRule, keepOrigin: Boolean = false) {
        task = rule
        if (!keepOrigin) originTask = null
        fields.clear()
        fields["name"] = rule.name
        fields["cron"] = rule.cron?.ifBlank { AutoTask.DEFAULT_CRON } ?: AutoTask.DEFAULT_CRON
        fields["comment"] = rule.comment.orEmpty()
        fields["script"] = rule.script
        fields["header"] = rule.header.orEmpty()
        fields["jsLib"] = rule.jsLib.orEmpty()
        fields["concurrentRate"] = rule.concurrentRate.orEmpty()
        fields["loginUrl"] = rule.loginUrl.orEmpty()
        fields["loginUi"] = rule.loginUi.orEmpty()
        fields["loginCheckJs"] = rule.loginCheckJs.orEmpty()
        enable = rule.enable
        cookieJar = rule.enabledCookieJar
    }

    private fun field(key: String): String = fields[key].orEmpty().trim()

    /** 校验并构造待保存实体；校验不过就地弹提示并返回 null。 */
    private fun buildTask(): AutoTaskRule? {
        val name = field("name")
        if (name.isBlank()) {
            message = getString(R.string.auto_task_name_required)
            return null
        }
        val cron = field("cron").ifBlank { AutoTask.DEFAULT_CRON }
        if (CronSchedule.parse(cron) == null) {
            message = getString(R.string.auto_task_cron_invalid)
            return null
        }
        val script = field("script")
        if (script.isBlank()) {
            message = getString(R.string.auto_task_script_empty)
            return null
        }
        return currentDraft().copy(name = name, cron = cron, script = script)
    }

    /** 草稿快照（不校验，用于「退出未保存」判断与复制源）。 */
    private fun currentDraft(): AutoTaskRule {
        val base = originTask ?: task ?: AutoTaskRule()
        return base.copy(
            name = field("name"),
            cron = field("cron").ifBlank { AutoTask.DEFAULT_CRON },
            comment = field("comment").ifBlank { null },
            script = field("script"),
            header = field("header").ifBlank { null },
            jsLib = field("jsLib").ifBlank { null },
            concurrentRate = field("concurrentRate").ifBlank { null },
            loginUrl = field("loginUrl").ifBlank { null },
            loginUi = field("loginUi").ifBlank { null },
            loginCheckJs = field("loginCheckJs").ifBlank { null },
            enable = enable,
            enabledCookieJar = cookieJar,
        )
    }

    private fun openFullEdit(key: String, label: String) {
        val intent = Intent(this, CodeEditActivity::class.java).apply {
            CodeEditLauncher.putText(this, fields[key].orEmpty())
            putExtra("title", label)
            putExtra("cursorPosition", 0)
            putExtra("fieldKey", key)
        }
        textEditLauncher.launch(intent)
    }

    private fun doSave(then: (AutoTaskRule) -> Unit) {
        val rule = buildTask() ?: return
        viewModel.save(rule) {
            originTask = rule.copy()
            task = rule
            then(rule)
        }
    }

    private fun openLogin(rule: AutoTaskRule) {
        if (rule.loginUrl.isNullOrBlank() && rule.loginUi.isNullOrBlank()) {
            toastOnUi(R.string.source_no_login)
            return
        }
        viewModel.save(rule) {
            startActivity<SourceLoginActivity> {
                putExtra("type", "autoTask")
                putExtra("key", rule.id)
            }
        }
    }

    @Composable
    override fun ComposeContent() {
        val syntaxPatterns = remember { legadoJsSyntaxPatterns() }
        var menuExpanded by remember { mutableStateOf(false) }
        val scrollState = rememberScrollState()

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.auto_task_edit),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = {
                            if (currentDraft() != (originTask ?: task)) {
                                exitConfirm = true
                            } else {
                                finish()
                            }
                        }) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back))
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            doSave {
                                setResult(Activity.RESULT_OK)
                                finish()
                            }
                        }) {
                            Icon(Icons.Outlined.Save, stringResource(R.string.action_save))
                        }
                        IconButton(onClick = {
                            doSave { rule ->
                                startActivity(
                                    AutoTaskDebugActivity.startIntent(this@AutoTaskEditActivity, rule.id),
                                )
                            }
                        }) {
                            Icon(Icons.Outlined.BugReport, stringResource(R.string.debug))
                        }
                        Box {
                            IconButton(onClick = { menuExpanded = true }) {
                                Icon(Icons.Outlined.MoreVert, stringResource(R.string.more_menu))
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false },
                                shape = MaterialTheme.shapes.medium,
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.login)) },
                                    enabled = field("loginUrl").isNotBlank() || field("loginUi").isNotBlank(),
                                    onClick = {
                                        menuExpanded = false
                                        buildTask()?.let(::openLogin)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.copy_source)) },
                                    onClick = {
                                        menuExpanded = false
                                        sendToClip(GSON.toJson(currentDraft()))
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.paste_source)) },
                                    onClick = {
                                        menuExpanded = false
                                        viewModel.pasteSource { rule ->
                                            applyRule(rule, keepOrigin = true)
                                        }
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.help)) },
                                    onClick = {
                                        menuExpanded = false
                                        showHelp("autoTaskHelp")
                                    },
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                )
            },
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .navigationBarsPadding()
                        .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
                ) {
                    SectionLabel(stringResource(R.string.auto_task_basic_info))
                    FieldInput("name", stringResource(R.string.name), singleLine = true)
                    FieldInput("cron", stringResource(R.string.auto_task_cron), singleLine = true)
                    FieldInput("comment", stringResource(R.string.auto_task_comment), singleLine = true)
                    Spacer(modifier = Modifier.height(AppSpacing.md))

                    SectionLabel(stringResource(R.string.auto_task_script_section))
                    CodeField("script", stringResource(R.string.auto_task_script), syntaxPatterns)
                    CodeField("header", stringResource(R.string.auto_task_header), syntaxPatterns)
                    CodeField("jsLib", stringResource(R.string.auto_task_jslib), syntaxPatterns)
                    FieldInput("concurrentRate", stringResource(R.string.auto_task_concurrent_rate), singleLine = true)
                    Spacer(modifier = Modifier.height(AppSpacing.md))

                    SectionLabel(stringResource(R.string.login))
                    FieldInput("loginUrl", stringResource(R.string.login_url), singleLine = true)
                    CodeField("loginUi", stringResource(R.string.login_ui), syntaxPatterns)
                    CodeField("loginCheckJs", stringResource(R.string.login_check_js), syntaxPatterns)
                    Spacer(modifier = Modifier.height(AppSpacing.md))

                    SwitchRow(
                        title = stringResource(R.string.enable),
                        checked = enable,
                        onCheckedChange = { enable = it },
                        showDivider = true,
                    )
                    SwitchRow(
                        title = stringResource(R.string.auto_task_cookie_jar),
                        checked = cookieJar,
                        onCheckedChange = { cookieJar = it },
                        showDivider = false,
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.xxl))
                }
                VerticalScrollbar(
                    state = scrollState,
                    modifier = Modifier.align(Alignment.CenterEnd),
                )
            }
        }

        if (exitConfirm) {
            AlertDialog(
                onDismissRequest = { exitConfirm = false },
                title = { Text(stringResource(R.string.exit)) },
                text = { Text(stringResource(R.string.exit_no_save)) },
                confirmButton = {
                    TextButton(onClick = { finish() }) {
                        Text(stringResource(R.string.yes))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { exitConfirm = false }) {
                        Text(stringResource(R.string.no))
                    }
                },
            )
        }
        message?.let { text ->
            AlertDialog(
                onDismissRequest = { message = null },
                title = { Text(stringResource(R.string.auto_task_edit)) },
                text = { Text(text) },
                confirmButton = {
                    TextButton(onClick = { message = null }) {
                        Text(stringResource(R.string.yes))
                    }
                },
            )
        }
    }

    @Composable
    private fun SectionLabel(text: String) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(vertical = AppSpacing.sm),
        )
    }

    @Composable
    private fun FieldInput(key: String, label: String, singleLine: Boolean) {
        OutlinedTextField(
            value = fields[key].orEmpty(),
            onValueChange = { fields[key] = it },
            label = { Text(label) },
            singleLine = singleLine,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = AppSpacing.xs),
        )
    }

    @Composable
    private fun SwitchRow(
        title: String,
        checked: Boolean,
        onCheckedChange: (Boolean) -> Unit,
        showDivider: Boolean,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
        if (showDivider) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }

    @Composable
    private fun CodeField(key: String, label: String, patterns: Map<Pattern, Int>) {
        val codeTextColor = MaterialTheme.colorScheme.onSurface.toArgb()
        val fieldPadding = with(LocalDensity.current) { AppSpacing.sm.toPx().toInt() }
        Column(modifier = Modifier.fillMaxWidth().padding(vertical = AppSpacing.xs)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { openFullEdit(key, label) }) {
                    Text(stringResource(R.string.full_screen_edit))
                }
            }
            // 上游做法：仓库既有 CodeView 经 AndroidView 挂进组合，高亮与光标管理都在
            // View 侧。factory 只建一次（长命实例），逐字输入走 TextWatcher 回写字段，
            // update 仅在外部整体替换（初始化 / 粘贴 / 全屏回传）时才 setText，
            // 否则每次重组都 setText 会把光标钉回末尾。
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth().height(180.dp),
            ) {
                AndroidView(
                    factory = { ctx ->
                        CodeView(ctx).apply {
                            setSyntaxPatternsMap(patterns)
                            setBackgroundColor(android.graphics.Color.TRANSPARENT)
                            setPadding(fieldPadding, fieldPadding, fieldPadding, fieldPadding)
                            addTextChangedListener(object : TextWatcher {
                                override fun beforeTextChanged(
                                    s: CharSequence?,
                                    start: Int,
                                    count: Int,
                                    after: Int,
                                ) = Unit

                                override fun onTextChanged(
                                    s: CharSequence?,
                                    start: Int,
                                    before: Int,
                                    count: Int,
                                ) = Unit

                                override fun afterTextChanged(s: Editable?) {
                                    val text = s?.toString().orEmpty()
                                    if (fields[key] != text) fields[key] = text
                                }
                            })
                            setText(fields[key].orEmpty())
                        }
                    },
                    update = { view ->
                        view.setTextColor(codeTextColor)
                        val text = fields[key].orEmpty()
                        if (view.text.toString() != text) view.setText(text)
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}
