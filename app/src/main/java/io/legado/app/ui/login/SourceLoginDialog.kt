package io.legado.app.ui.login

import androidx.compose.ui.graphics.Color
import io.legado.app.ui.theme.appRadius
import android.content.DialogInterface
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import com.script.rhino.runScriptWithContext
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.constant.AppLog
import io.legado.app.data.entities.BaseSource
import io.legado.app.data.entities.rule.FlexChildStyle
import io.legado.app.data.entities.rule.RowUi
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.ui.widget.components.ScrollArea
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonArray
import io.legado.app.utils.isAbsUrl
import io.legado.app.utils.openUrl
import io.legado.app.utils.printOnDebug
import io.legado.app.utils.sendToClip
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.toastOnUi
import io.legado.app.model.login.LoginUiV2
import io.legado.app.model.login.evalLoginActionV2
import io.legado.app.model.login.evalLoginUiV2
import io.legado.app.model.login.isLoginUiV2
import io.legado.app.utils.fromJsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton

/**
 * 源登录弹窗（`loginUi` 表单）。
 *
 * 数据层零改动：[SourceLoginViewModel] 仍是真源，[SourceLoginJsExtensions] 的
 * `upLoginData` / `reLoginView` 仍通过 [Callback] 回调进来。旧实现用
 * `FlexboxLayout` + 逐行 inflate 三个 item 布局，`reLoginView(deltaUp = true)` 时
 * 靠挪动子 View 做增量更新；Compose 版把行定义提成状态（[rows]），重组自己做差分，
 * 那套 `insertIndex` / `childCount` 挪位逻辑整块删掉，`deltaUp` 收敛成
 * 「是否保留输入框现值」（见 [applyRows] 的 `preserveInput`）。
 *
 * 行语义逐条保留：`text` / `password` 是输入框（带 `action` 时按 600ms 防抖回跑 JS）、
 * `select` 是候选单选、`toggle` 点击在 `chars` 里轮转、`button` 点击/长按跑 `action`
 * （`isLongClick` 传给 JS）。`viewName` 是 `'字面量'` 时直接当显示名，否则当 JS 表达式
 * 求值，失败沿用旧版的 `null` / `err` 占位。
 *
 * 界面按表单重排：顶栏只留标题与「⋯」菜单，字段统一「标签在上、控件在下」的 40dp 栅格，
 * 主操作（登录）落到弹窗按钮行，密码框带显隐切换，跑 JS 期间整表禁用并显示进度条。
 * 登录响应头从二级弹窗改成表单顶部的可折叠面板，不再压第二层遮罩。
 *
 * 关闭语义也不动：点确认清 `oKToClose`，未确认但已经改过（[hasChange]）时把
 * `loginInfo` 回写源，最后关掉宿主 `SourceLoginActivity`。
 */
class SourceLoginDialog :
    BaseComposeDialogFragment(),
    SourceLoginJsExtensions.Callback {

    private val viewModel by activityViewModels<SourceLoginViewModel>()

    /** 行定义；JS 调 `java.reLoginView()` 时整批替换 */
    private val rows = mutableStateOf<List<RowUi>>(emptyList())

    /** 输入框当前值（key = `RowUi.name`），确认时并进 `loginInfo` */
    private val inputs = mutableStateOf<Map<String, String>>(emptyMap())

    /** `viewName` 是 JS 表达式时算出来的显示名 / 占位符 */
    private val labels = mutableStateOf<Map<String, String>>(emptyMap())

    private var loginUrl: String? = null
    private var hasChange = false
    private var oKToClose = false

    /** 正在跑登录 JS：期间禁用输入与确认，避免连点重入 */
    private val submitting = mutableStateOf(false)

    // 登录界面 v2（loginUi(state)/loginAction(...)）状态
    private var isV2 = false
    private var stateJson = "{}"
    private var v2ActionRunning = false
    private val v2Countdowns = hashMapOf<String, Int>()

    private val sourceLoginJsExtensions by lazy {
        SourceLoginJsExtensions(
            requireActivity() as AppCompatActivity,
            viewModel.source,
            viewModel.bookType,
            this,
        )
    }

    override fun onStart() {
        super.onStart()
        // 满屏透明窗口：基类会给根视图刷一层主题底色（不覆盖就是整屏一块实色，
        // 卡片圆角外全被它填满）；面板自带 16dp 外边距，遮罩交给 FLAG_DIM_BEHIND
        setupFragmentDialogWindow(dismissOnClickOutside = false)
    }

    @Composable
    override fun ComposeDialogContent() {
        val host = this@SourceLoginDialog
        val source = host.viewModel.source
        LaunchedEffect(source) {
            if (source != null) {
                host.isV2 = source.isLoginUiV2()
                host.loginUrl = source.getLoginJs()
                host.loadRows(markChanged = false)
            }
        }
        if (source == null) return
        SourceLoginContent(
            source = source,
            rows = host.rows.value,
            inputs = host.inputs.value,
            labels = host.labels.value,
            submitting = host.submitting.value,
            onInputChange = host::onInputChange,
            onRowValueChange = host::onRowValueChange,
            onRowAction = host::onRowAction,
            onConfirm = host::confirm,
            onDeleteHeader = { source.removeLoginHeader() },
            onOpenLog = { host.showDialogFragment<AppLogDialog>() },
            onDismiss = { host.dismissAllowingStateLoss() },
        )
    }

    // ---------------------------------------------------------------- 数据

    override fun upUiData(data: Map<String, Any?>?) {
        activity?.runOnUiThread {
            try {
                applyUpUiData(data)
            } catch (e: Exception) {
                AppLog.put("upLoginData Error: " + e.localizedMessage, e)
            }
        }
    }

    /**
     * `java.reLoginView(deltaUp)` 的落点。
     *
     * 注意这个回调只在**行的 `action`** 与 `login()` 里拿到的 `java` 上有效——那两处
     * `evalJS` 把 `java` 覆盖成了 [SourceLoginJsExtensions]。`loginUi` 的 `@js:` 脚本与
     * `viewName` 表达式走 [evalUiJs]，那里 `java` 仍是源对象本身（要留给 `java.ajax`
     * 这些 `BaseSource` 方法），所以它们里面调不到本方法，`upLoginData` 同理。
     *
     * `deltaUp = true` 是旧版的「增量补丁」：只重建结构、保留各输入框的现值；
     * 不传时按 `loginInfo` / `default` 整表重置。两种语义都要留着——源里
     * `java.upLoginData(...) + java.reLoginView()` 与 `java.reLoginView(true)` 是不同用法。
     */
    override fun reUiView(deltaUp: Boolean) {
        activity?.runOnUiThread {
            lifecycleScope.launch { loadRows(markChanged = true, preserveInput = deltaUp) }
        }
    }

    private suspend fun loadRows(markChanged: Boolean, preserveInput: Boolean = false) {
        val source = viewModel.source ?: return
        if (isV2) {
            renderV2(stateJson)
            return
        }
        if (loginUrl == null) loginUrl = source.getLoginJs()
        val loginUiStr = source.loginUi ?: return
        if (markChanged) hasChange = true
        val codeStr = loginUiStr.toJsCode()
        val list = if (codeStr != null) {
            val json = withContext(Dispatchers.IO) { evalUiJs(codeStr) }
            // 求值失败（脚本报错、被正在跑的上级 eval 挤掉）时保留现有表单：
            // 早期这里会拿 null 去 parse，整表被清成空态，看起来就是「点了按钮，表单没了」
            if (json == null && rows.value.isNotEmpty()) return
            parseRows(json)
        } else {
            parseRows(loginUiStr)
        }
        applyRows(list, preserveInput)
    }

    /** `@js:` / `<js>…</js>` 包起来的 loginUi 取里面的脚本，普通 JSON 返回 null */
    private fun String.toJsCode(): String? = when {
        startsWith("@js:") -> substring(4)
        startsWith("<js>") -> substring(4, lastIndexOf("<"))
        else -> null
    }

    private fun parseRows(json: String?): List<RowUi> {
        if (json.isNullOrEmpty()) return emptyList()
        return GSON.fromJsonArray<RowUi>(json).onFailure {
            AppLog.put("loginUi json parse err:" + it.localizedMessage, it)
        }.getOrNull().orEmpty()
    }

    /**
     * 行定义落地：把 `loginInfo` / 默认值灌进输入状态，顺带把字面量显示名记下来。
     *
     * [preserveInput] 对应 `java.reLoginView(deltaUp = true)`：保留用户已经敲进去的内容，
     * 只给新出现的行补默认值；否则每行都回到 `loginInfo` / `default`（旧版整表重建同款）。
     * 两种模式都按当前行名过滤旧状态——`reLoginView` 之后行没了，值不该继续留着。
     */
    private fun applyRows(list: List<RowUi>, preserveInput: Boolean) {
        rows.value = list
        val names = list.mapTo(HashSet()) { it.name }
        val values: MutableMap<String, String> = if (preserveInput) {
            inputs.value.filterKeys { it in names }.toMutableMap()
        } else {
            mutableMapOf()
        }
        val newLabels = labels.value.filterKeys { it in names }.toMutableMap()
        val info = viewModel.loginInfo
        if (isV2) {
            list.forEach { newLabels[it.name] = it.viewName ?: it.name }
        }
        list.forEach { row ->
            when (row.type) {
                RowUi.Type.text, RowUi.Type.password -> {
                    if (!values.containsKey(row.name)) {
                        values[row.name] = info[row.name] ?: row.default ?: ""
                    }
                }

                RowUi.Type.select, RowUi.Type.toggle -> {
                    val chars = row.chars?.filterNotNull().orEmpty()
                    val char = info[row.name]?.takeIf { it.isNotEmpty() }
                        ?: row.default?.takeIf { it.isNotEmpty() }
                        ?: chars.firstOrNull().orEmpty()
                    info[row.name] = char
                    values[row.name] = char
                }

                else -> Unit
            }
            literalLabel(row.viewName)?.let { newLabels[row.name] = it }
        }
        inputs.value = values
        labels.value = newLabels
        if (!isV2) {
            resolveDynamicLabels(list)
        }
    }

    /** `viewName` 是 `'字面量'` 时返回内容，是 JS 表达式时返回 null */
    private fun literalLabel(viewName: String?): String? {
        if (viewName == null) return null
        if (viewName.length in 3..19 && viewName.first() == '\'' && viewName.last() == '\'') {
            return viewName.substring(1, viewName.length - 1)
        }
        return null
    }

    /** 动态显示名：`viewName` 当 JS 跑一遍，失败沿用旧版的 `null` / `err` 占位 */
    private fun resolveDynamicLabels(list: List<RowUi>) {
        val dynamic = list.filter { row ->
            val viewName = row.viewName
            !viewName.isNullOrEmpty() && literalLabel(viewName) == null
        }
        if (dynamic.isEmpty()) return
        lifecycleScope.launch {
            val resolved = withContext(Dispatchers.IO) {
                dynamic.map { row ->
                    val value = evalUiJs(row.viewName!!)
                    row.name to when {
                        value.isNullOrEmpty() -> "null"
                        else -> value
                    }
                }
            }
            labels.value = labels.value + resolved
        }
    }

    /**
     * JS 拿到的当前表单数据：文本行取输入框现值（没文本时按旧口径存空串，
     * 而不是删掉这个 key），其余行来自 `loginInfo`。
     */
    private fun getLoginData(): MutableMap<String, String> {
        val loginData = hashMapOf<String, String>()
        val values = inputs.value
        rows.value.forEach { row ->
            if (row.type == RowUi.Type.text || row.type == RowUi.Type.password) {
                loginData[row.name] = values[row.name] ?: row.default ?: ""
            }
        }
        return viewModel.loginInfo.toMutableMap().apply { putAll(loginData) }
    }

    private suspend fun evalUiJs(jsStr: String): String? {
        val source = viewModel.source ?: return null
        val loginJS = loginUrl ?: ""
        val result = getLoginData()
        return try {
            runScriptWithContext {
                source.evalJS("$loginJS\n$jsStr") {
                    put("result", result)
                    put("book", viewModel.book)
                    put("chapter", viewModel.chapter)
                }.toString()
            }
        } catch (e: Exception) {
            AppLog.put(source.getTag() + " loginUi err:" + (e.localizedMessage ?: e.toString()), e)
            null
        }
    }

    private fun applyUpUiData(data: Map<String, Any?>?) {
        hasChange = true
        if (data == null) {
            // 整表重置：所有行回到默认值，`loginInfo` 整体替换（旧版同款）
            val values = inputs.value.toMutableMap()
            val newLoginInfo = mutableMapOf<String, String>()
            rows.value.forEach { row ->
                when (row.type) {
                    RowUi.Type.text, RowUi.Type.password -> {
                        val value = row.default ?: ""
                        values[row.name] = value
                        newLoginInfo[row.name] = value
                    }

                    RowUi.Type.select, RowUi.Type.toggle -> {
                        val chars = row.chars?.filterNotNull().orEmpty()
                        val value = row.default ?: chars.firstOrNull().orEmpty()
                        values[row.name] = value
                        newLoginInfo[row.name] = value
                    }

                    else -> Unit
                }
            }
            inputs.value = values
            viewModel.loginInfo = newLoginInfo
            return
        }
        val info = viewModel.loginInfo
        val values = inputs.value.toMutableMap()
        val byName = rows.value.associateBy { it.name }
        data.forEach { (key, raw) ->
            val value = raw?.toString()
            val row = byName[key]
            if (row == null) {
                info[key] = value ?: ""
                return@forEach
            }
            when (row.type) {
                RowUi.Type.text, RowUi.Type.password -> {
                    val text = value ?: ""
                    values[row.name] = text
                    info[row.name] = text
                }

                RowUi.Type.select, RowUi.Type.toggle -> {
                    val chars = row.chars?.filterNotNull().orEmpty()
                    val char = value ?: row.default ?: chars.firstOrNull().orEmpty()
                    values[row.name] = char
                    info[row.name] = char
                }

                else -> Unit
            }
        }
        inputs.value = values
    }

    // ---------------------------------------------------------------- 交互

    private fun onInputChange(name: String, value: String) {
        inputs.value = inputs.value + (name to value)
    }

    /** `select` 选中新候选后立刻回写 `loginInfo` 并跑 `action`（旧版 spinner 回调同款） */
    private fun onRowValueChange(row: RowUi, value: String) {
        hasChange = true
        inputs.value = inputs.value + (row.name to value)
        viewModel.loginInfo[row.name] = value
        handleButtonClick(row.action, row.name, false)
    }

    /** 按钮点击 / 长按；`toggle` 先把候选轮转一格再跑 `action` */
    private fun onRowAction(row: RowUi, isLongClick: Boolean) {
        if (row.type == RowUi.Type.toggle) {
            val chars = row.chars?.filterNotNull().orEmpty()
            if (chars.isNotEmpty()) {
                val current = inputs.value[row.name] ?: row.default ?: chars.first()
                val next = chars.getOrNull((chars.indexOf(current) + 1) % chars.size)
                    ?: chars.first()
                hasChange = true
                inputs.value = inputs.value + (row.name to next)
                viewModel.loginInfo[row.name] = next
            }
        }
        handleButtonClick(row.action, row.name, isLongClick)
    }

    private fun renderV2(candidateState: String = stateJson) {
        val source = viewModel.source ?: return
        lifecycleScope.launch {
            val result = withContext(IO) {
                runCatching {
                    LoginUiV2.parseRender(source.evalLoginUiV2(candidateState))
                        ?: error("loginUi(state) 返回值不是 {rows:[...]}")
                }
            }
            val newRows = result.getOrNull()
            if (newRows == null) {
                AppLog.put("登录 UI v2 渲染失败", result.exceptionOrNull())
                if (rows.value.isEmpty()) {
                    viewModel.loginInfo.clear()
                    applyRows(
                        listOf(
                            RowUi(
                                name = getString(R.string.login_ui_v2_render_error),
                                type = RowUi.Type.label,
                            ),
                        ),
                        preserveInput = false,
                    )
                } else {
                    context?.toastOnUi(R.string.login_ui_v2_render_error)
                }
                return@launch
            }
            stateJson = candidateState
            val stored = storedLoginInfo()
            viewModel.loginInfo.clear()
            newRows.forEach { row ->
                val key = row.key ?: return@forEach
                if (row.type == RowUi.Type.text ||
                    row.type == RowUi.Type.password ||
                    row.type == RowUi.Type.select ||
                    row.type == RowUi.Type.toggle
                ) {
                    val choices = row.choices()
                    val resolved = LoginUiV2.resolveFieldValue(row.value, null, stored[key])
                        ?: row.default
                        ?: choices.firstOrNull()
                        ?: ""
                    viewModel.loginInfo[key] = if (row.type == RowUi.Type.toggle && choices.isNotEmpty()) {
                        resolved.takeIf { it in choices } ?: choices.first()
                    } else {
                        resolved
                    }
                }
            }
            applyRows(newRows.map(::normalizeV2Row), preserveInput = false)
        }
    }

    private fun normalizeV2Row(row: RowUi): RowUi {
        val key = row.key
        if (key.isNullOrBlank()) return row
        return row.copy(
            name = key,
            viewName = row.viewName ?: row.name,
            chars = row.chars ?: row.options,
        )
    }

    private fun storedLoginInfo(): Map<String, String> = viewModel.source?.getLoginInfo()
        ?.let { GSON.fromJsonObject<Map<String, String>>(it).getOrNull() }
        .orEmpty()

    private fun dispatchV2(action: String, countdownSeconds: Int? = null) {
        if (v2ActionRunning) return
        if ((v2Countdowns[action] ?: 0) > 0) return
        val source = viewModel.source ?: return
        val formJson = GSON.toJson(getLoginData())
        v2ActionRunning = true
        lifecycleScope.launch {
            val result = withContext(IO) {
                runCatching { source.evalLoginActionV2(action, stateJson, formJson) }
            }
            v2ActionRunning = false
            result.exceptionOrNull()?.let { error ->
                AppLog.put("登录 UI v2 动作 $action 执行出错", error)
                context?.toastOnUi(
                    getString(
                        R.string.login_ui_v2_action_error,
                        error.localizedMessage ?: error.toString(),
                    ),
                )
                return@launch
            }
            val command = LoginUiV2.parseActionResult(result.getOrNull())
            if (command.malformed) {
                AppLog.put("登录 UI v2 动作 $action 返回无效命令")
                context?.toastOnUi(R.string.login_ui_v2_invalid_action)
                return@launch
            }
            command.unknownKeys.forEach {
                AppLog.put("登录 UI v2 动作 $action 返回未知命令 $it，已忽略")
            }
            command.loginJson?.let { loginJson ->
                if (!withContext(IO) { source.putLoginInfo(loginJson) }) {
                    context?.toastOnUi(R.string.login_ui_v2_save_error)
                    return@launch
                }
            }
            if (command.close) {
                oKToClose = true
                dismissAllowingStateLoss()
                return@launch
            }
            command.error?.values?.firstOrNull()?.let { message ->
                context?.toastOnUi(getString(R.string.login_ui_v2_action_error, message))
            }
            if (command.error.isNullOrEmpty()) {
                countdownSeconds?.let { startCountdown(action, it) }
            }
            command.stateJson?.let { renderV2(it) }
        }
    }

    private fun startCountdown(action: String, seconds: Int) {
        if (seconds <= 0) return
        v2Countdowns[action] = seconds
        lifecycleScope.launch {
            for (left in seconds downTo 1) {
                v2Countdowns[action] = left
                delay(1000L)
            }
            v2Countdowns.remove(action)
        }
    }

    private fun handleButtonClick(action: String?, name: String, isLongClick: Boolean) {
        if (isV2) {
            if (action != null) {
                val countdown = rows.value.firstOrNull { it.name == name }?.countdown
                dispatchV2(action, countdown)
            }
            return
        }
        if (action.isNullOrEmpty()) return
        if (action.isAbsUrl()) {
            context?.openUrl(action)
            return
        }
        lifecycleScope.launch {
            val loginJS = loginUrl ?: return@launch
            runCatching {
                withContext(Dispatchers.IO) {
                    runScriptWithContext {
                        viewModel.source?.evalJS("$loginJS\n$action") {
                            put("java", sourceLoginJsExtensions)
                            put("result", getLoginData())
                            put("book", viewModel.book)
                            put("chapter", viewModel.chapter)
                            put("isLongClick", isLongClick)
                        }
                    }
                }
            }.onFailure { e ->
                AppLog.put("LoginUI Button $name JavaScript error", e)
            }
        }
    }

    private fun confirm() {
        val source = viewModel.source ?: return
        // 登录要等 JS 跑完（多半是一次网络请求），期间再点会重复提交
        if (submitting.value) return
        oKToClose = true
        submitting.value = true
        lifecycleScope.launch {
            try {
                val loginData = getLoginData()
                if (loginData.isEmpty()) {
                    source.removeLoginInfo()
                    dismissAllowingStateLoss()
                    return@launch
                }
                if (!source.putLoginInfo(GSON.toJson(loginData))) return@launch
                val loginJS = loginUrl ?: return@launch
                try {
                    withContext(Dispatchers.IO) {
                        runScriptWithContext {
                            source.evalJS("$loginJS\n$BUTTON_LOGIN_JS") {
                                put("java", sourceLoginJsExtensions)
                                put("result", loginData)
                                put("book", viewModel.book)
                                put("chapter", viewModel.chapter)
                                put("isLongClick", false)
                            }
                        }
                    }
                    context?.toastOnUi(R.string.success)
                    dismissAllowingStateLoss()
                } catch (e: Exception) {
                    AppLog.put("登录出错\n${e.localizedMessage}", e)
                    context?.toastOnUi(getString(R.string.login_failed, e.localizedMessage.orEmpty()))
                    e.printOnDebug()
                }
            } finally {
                submitting.value = false
            }
        }
    }

    override fun onDismiss(dialog: DialogInterface) {
        if (!oKToClose && hasChange) {
            val loginInfo = viewModel.loginInfo
            if (loginInfo.isEmpty()) {
                viewModel.source?.removeLoginInfo()
            } else {
                viewModel.source?.putLoginInfo(GSON.toJson(loginInfo))
            }
        }
        super.onDismiss(dialog)
        activity?.finish()
    }

    companion object {
        private const val BUTTON_LOGIN_JS =
            "if (typeof login=='function'){ login.apply(this); } else { throw('Function login not implements!!!') }"
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SourceLoginContent(
    source: BaseSource,
    rows: List<RowUi>,
    inputs: Map<String, String>,
    labels: Map<String, String>,
    submitting: Boolean,
    onInputChange: (String, String) -> Unit,
    onRowValueChange: (RowUi, String) -> Unit,
    onRowAction: (RowUi, Boolean) -> Unit,
    onConfirm: () -> Unit,
    onDeleteHeader: () -> Unit,
    onOpenLog: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var menuExpanded by remember { mutableStateOf(false) }
    var header by remember { mutableStateOf<String?>(null) }

    FragmentDialogSurface(
        onDismiss = onDismiss,
        dismissOnClickOutside = false,
        // 宽度交给外壳的 widthFraction + maxWidth（与其余居中弹窗同口径），
        // 这里只留键盘避让：键盘弹出时面板整体上移，别盖住最后一行输入框
        modifier = Modifier.imePadding(),
        widthFraction = DialogWidthRatio,
        maxWidth = DialogMaxWidth,
        maxHeightFraction = 0.92f,
        title = stringResource(R.string.login),
        subtitle = source.getTag(),
        titleActions = {
            Box {
                IconButton(onClick = { menuExpanded = true }, enabled = !submitting) {
                    Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more))
                }
                if (menuExpanded) {
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(onClick = {
                            menuExpanded = false
                            header = source.getLoginHeader()
                        }, text = { Text(text = stringResource(R.string.show_login_header)) })
                        DropdownMenuItem(onClick = {
                            menuExpanded = false
                            onDeleteHeader()
                        }, text = { Text(text = stringResource(R.string.del_login_header)) })
                        DropdownMenuItem(onClick = {
                            menuExpanded = false
                            onOpenLog()
                        }, text = { Text(text = stringResource(R.string.log)) })
                    }
                }
            }
        },
        buttons = {
            // 提交期间不要置 confirmEnabled = false：按钮的按下反馈走
            // 按压反馈，而 enabled 翻 false 会让 Compose 取消进行中的
            // interaction——按下动画在同一帧被掐断，看起来就是「按了没反应」。
            // 重入已经由 confirm() 里的 `if (submitting.value) return` 挡住，禁用只是视觉上的，
            // 进度由文案（登录中…）和下方那行 spinner 表达
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.cancel))
            }
            Spacer(modifier = Modifier.width(AppSpacing.sm))
            Button(onClick = onConfirm) {
                Text(
                    text = if (submitting) {
                        stringResource(R.string.logging_in)
                    } else {
                        stringResource(R.string.login)
                    },
                )
            }
        },
    ) {
        if (rows.isEmpty()) {
            run {
                val emptyModifier: Modifier = Modifier.fillMaxWidth()
                val emptyIcon: (@Composable () -> Unit)? = null
                val emptyTitle: String? = stringResource(R.string.login_no_form)
                val emptyDescription: String? = stringResource(R.string.login_no_form_tip)
                val emptyTitleColor: Color? = null
                val emptyActions: (@Composable () -> Unit)? = null
                Column(
                    modifier = emptyModifier.padding(horizontal = AppSpacing.xxl, vertical = AppSpacing.xxl),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    if (emptyIcon != null) {
                        Box(modifier = Modifier.padding(bottom = AppSpacing.lg)) {
                            emptyIcon()
                        }
                    }
                    if (emptyTitle != null) {
                        Text(
                            text = emptyTitle,
                            style = MaterialTheme.typography.titleMedium.copy(textAlign = TextAlign.Center),
                            color = emptyTitleColor ?: MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    if (emptyTitle != null && emptyDescription != null) {
                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                    }
                    if (emptyDescription != null) {
                        Text(
                            text = emptyDescription,
                            style = MaterialTheme.typography.bodyMedium.copy(textAlign = TextAlign.Center),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (emptyActions != null) {
                        Spacer(modifier = Modifier.height(AppSpacing.lg))
                        emptyActions()
                    }
                }
            }
        } else {
            ScrollArea(
                modifier = Modifier.fillMaxWidth(),
                // 面板内边距 16dp：滚动条外推到面板边缘后，表单输入框那圈 1dp 描边不必再让位
                scrollbarOutset = AppSpacing.lg,
                contentPadding = PaddingValues(bottom = AppSpacing.xs),
            ) {
                header?.let { text ->
                    LoginHeaderPanel(
                        text = text,
                        onCopy = {
                            context.sendToClip(text)
                            header = null
                        },
                        onClose = { header = null },
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.md))
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    // 同行 chip 走 8dp 紧凑间距；纵向是输入框/行的呼吸空间，保留 12dp
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
                ) {
                    rows.forEach { row ->
                        LoginRow(
                            row = row,
                            value = inputs[row.name].orEmpty(),
                            label = row.displayLabel(labels),
                            enabled = !submitting,
                            onInputChange = onInputChange,
                            onRowValueChange = onRowValueChange,
                            onRowAction = onRowAction,
                        )
                    }
                }
            }
        }
        if (submitting) {
            Spacer(modifier = Modifier.height(AppSpacing.sm))
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(AppIcons.sm))
                Spacer(modifier = Modifier.width(AppSpacing.xs))
                Text(
                    text = stringResource(R.string.logging_in),
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = LocalAppFonts.current.body,
                    ),
                )
            }
        }
    }
}

@Composable
private fun FlowRowScope.LoginRow(
    row: RowUi,
    value: String,
    label: String,
    enabled: Boolean,
    onInputChange: (String, String) -> Unit,
    onRowValueChange: (RowUi, String) -> Unit,
    onRowAction: (RowUi, Boolean) -> Unit,
) {
    // alignSelf 是交叉轴对齐，FlowRow 的交叉轴是垂直方向；auto/未声明时不设置，
    // 维持 FlowRow 默认的顶部对齐，行为与接入前一致。
    val crossAxis = row.style().crossAxisAlign()?.let { Modifier.align(it) } ?: Modifier
    when (row.type) {
        RowUi.Type.text, RowUi.Type.password -> LoginInput(
            row = row,
            value = value,
            label = label,
            enabled = enabled,
            modifier = row.widthModifier().then(crossAxis),
            align = row.style().contentAlign(),
            onValueChange = onInputChange,
            onAction = onRowAction,
        )

        RowUi.Type.select -> LoginSelect(
            row = row,
            value = value,
            label = label,
            enabled = enabled,
            modifier = row.widthModifier().then(crossAxis),
            onSelect = onRowValueChange,
        )

        // chip 类行同样读书源 style 的百分比/整行宽度（layout_flexBasisPercent / flexGrow），
        // 与 text/select 同口径；对齐读 justifySelf，未声明时沿用格内居中，避免拉宽后 label 挤到一侧。
        RowUi.Type.toggle -> LoginToggle(
            row = row,
            value = value,
            label = label,
            enabled = enabled,
            modifier = row.widthModifier().then(crossAxis),
            align = row.style().contentAlign(fallback = TextAlign.Center),
            onTap = onRowAction,
        )

        else -> LoginAction(
            text = label,
            enabled = enabled,
            modifier = row.widthModifier().then(crossAxis),
            align = row.style().contentAlign(fallback = TextAlign.Center),
            onTap = { onRowAction(row, false) },
            onLongTap = { onRowAction(row, true) },
        )
    }
}

/**
 * 文本 / 密码行：M3 原生 [TextField]（filled 形态），字段标签浮在框内。
 *
 * 字段宽度跟旧版一致按 `flexBasisPercent` 折算；单行输入——登录字段都是短标识，
 * 长值靠输入框横向滚动，换行只会把表单撑得忽高忽低。
 *
 * 密码遮罩走 M3 [PasswordVisualTransformation]，显隐切换只换 `visualTransformation`，
 * 底层 value 始终是明文——与旧版 `M3Input` 的 OutputTransformation 口径一致，JS 拿到的
 * 仍是原文。颜色/焦点指示条/浮动 label 由 `TextFieldDefaults` 按 colorScheme 驱动。
 */
@Composable
private fun LoginInput(
    row: RowUi,
    value: String,
    label: String,
    enabled: Boolean,
    modifier: Modifier,
    align: TextAlign,
    onValueChange: (String, String) -> Unit,
    onAction: (RowUi, Boolean) -> Unit,
) {
    // 带 action 的输入框按 600ms 防抖回跑 JS；首次组合只记初值，不触发
    var initial by remember(row.name) { mutableStateOf(true) }
    LaunchedEffect(value) {
        if (initial) {
            initial = false
            return@LaunchedEffect
        }
        if (row.action.isNullOrEmpty()) return@LaunchedEffect
        delay(INPUT_ACTION_DELAY)
        onAction(row, false)
    }
    val password = row.type == RowUi.Type.password
    var reveal by remember(row.name) { mutableStateOf(false) }
    val fieldLabel: (@Composable () -> Unit)? = if (label.isNotBlank()) {
        { Text(text = label) }
    } else {
        null
    }
    TextField(
        value = value,
        onValueChange = { onValueChange(row.name, it) },
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        singleLine = true,
        label = fieldLabel,
        textStyle = MaterialTheme.typography.bodyMedium.copy(textAlign = align),
        visualTransformation = if (password && !reveal) PasswordVisualTransformation() else VisualTransformation.None,
        trailingIcon = if (password) {
            {
                IconButton(onClick = { reveal = !reveal }, modifier = Modifier.size(28.dp), enabled = enabled) {
                    Icon(
                        imageVector = if (reveal) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        contentDescription = stringResource(
                            if (reveal) R.string.hide else R.string.show,
                        ),
                        modifier = Modifier.size(AppIcons.sm),
                    )
                }
            }
        } else {
            null
        },
    )
}

/** 单选行：卡片按钮 + 下拉菜单，选中值直接显示在卡片上（对齐 legado-with-MD3 的卡片样式） */
@Composable
private fun LoginSelect(
    row: RowUi,
    value: String,
    label: String,
    enabled: Boolean,
    modifier: Modifier,
    onSelect: (RowUi, String) -> Unit,
) {
    val options = remember(row.chars) { row.chars?.filterNotNull().orEmpty() }
    var expanded by remember(row.name) { mutableStateOf(false) }
    // 标签靠左、选中值居中：两段分开渲染，避免整段居中把 label 也推到中间。
    // 选中值为空时仍传空串走两段布局，保证 label 恒定带 start 留白、不贴边。
    // Box 承载书源 style 折算出的宽度，Surface 填满 Box；下拉菜单锚在此 Box 上
    Box(modifier = modifier) {
        LoginCardButton(
            text = label,
            selected = false,
            enabled = enabled && options.isNotEmpty(),
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Start,
            centeredValue = value,
            trailingIcon = Icons.Outlined.ExpandMore,
            onLongTap = null,
            onClick = { expanded = true },
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    // 单选态用原生 RadioButton 只读展示，点击交回菜单项处理（规范 §9.2）
                    leadingIcon = { RadioButton(selected = option == value, onClick = null) },
                    onClick = {
                        expanded = false
                        onSelect(row, option)
                    },
                )
            }
        }
    }
}

/**
 * 切换行：点一下在 `chars` 里轮转一格并回跑 `action`，长按只跑 `action`。
 *
 * 卡片形态对齐 legado-with-MD3：`selected = value.isNotBlank()` 决定填充
 * primaryContainer（选中）还是 surfaceContainer（未选中），`Refresh` 尾图标提示可轮转。
 * 长按由 [cardLongPress] 补：Surface 内部 clickable 会 `consume` down，
 * 常规 detector 拿不到，必须用 `requireUnconsumed = false`。回调取最新值的职责
 * 下沉到 [cardLongPress]，此处直接传捕获当次 row 的 lambda 即可。
 * 长按与短按互斥，旧版「200ms 连点吞掉 + 长按回跑 JS」语义逐条保留。
 */
@Composable
private fun LoginToggle(
    row: RowUi,
    value: String,
    label: String,
    enabled: Boolean,
    modifier: Modifier,
    align: TextAlign,
    onTap: (RowUi, Boolean) -> Unit,
) {
    var lastTap by remember(row.name) { mutableStateOf(0L) }
    val selected = value.isNotBlank()
    // 卡片文案：值 + 标签（该仓库 toggle：left 时 "$char${displayName}"）
    val displayText = if (value.isNotBlank()) "$value$label" else label
    LoginCardButton(
        text = displayText,
        selected = selected,
        enabled = enabled,
        modifier = modifier,
        textAlign = align,
        trailingIcon = Icons.Outlined.Refresh,
        onLongTap = if (enabled) ({ onTap(row, true) }) else null,
    ) {
        val now = System.currentTimeMillis()
        if (now - lastTap >= CLICK_DELAY) {
            lastTap = now
            onTap(row, false)
        }
    }
}

/** 动作行：整卡片可点（长按也回传 JS），右箭头尾图标提示可跳转 */
@Composable
private fun LoginAction(
    text: String,
    enabled: Boolean,
    modifier: Modifier,
    align: TextAlign,
    onTap: () -> Unit,
    onLongTap: () -> Unit,
) {
    var lastTap by remember { mutableStateOf(0L) }
    LoginCardButton(
        text = text,
        selected = false,
        enabled = enabled,
        modifier = modifier,
        textAlign = align,
        trailingIcon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
        onLongTap = if (enabled) onLongTap else null,
    ) {
        val now = System.currentTimeMillis()
        if (now - lastTap >= CLICK_DELAY) {
            lastTap = now
            onTap()
        }
    }
}

/**
 * 卡片式按钮行：对齐 legado-with-MD3 登录表单的 ExploreKindItem 视觉——
 * 12dp 圆角 surfaceContainer 容器、选中态 primaryContainer + onPrimaryContainer，
 * 文字居中加粗、最小高度 44dp、右侧 14dp 尾图标。
 *
 * 用 M3 原生 [Surface] 实现（不引入 shadcn 自绘层），点击/长按状态层由 M3 提供。
 * [onLongTap] 为 null 时不装长按 detector；非 null 时与短按互斥。
 */
@Composable
private fun LoginCardButton(
    text: String,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier,
    textAlign: TextAlign,
    centeredValue: String? = null,
    trailingIcon: ImageVector,
    onLongTap: (() -> Unit)?,
    onClick: () -> Unit,
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val iconTint = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    // Surface 的 clickable 与 Chip 不同：长按后抬手仍会回调 onClick，一次按住会跑两次 JS。
    // 这里由长按置位、短按检查后清位跳过；新 down 到来也会清位，避免长按后抬手落在
    // 边界外（onClick 不触发）导致标志残留、吞掉下一次正常短按。
    val longPressHandled = remember { mutableStateOf(false) }
    val pressModifier = if (onLongTap != null) {
        Modifier.cardLongPress(longPressHandled, onLongTap)
    } else {
        Modifier
    }
    Surface(
        onClick = {
            if (longPressHandled.value) {
                longPressHandled.value = false
            } else {
                onClick()
            }
        },
        modifier = modifier
            .heightIn(min = LoginCardMinHeight)
            .then(pressModifier),
        enabled = enabled,
        shape = RoundedCornerShape(LoginCardCornerRadius),
        color = containerColor,
        contentColor = contentColor,
    ) {
        if (centeredValue != null) {
            // select 行：标签靠左留边、选中值居中，两段独立渲染，
            // 避免整段文字一起居中把 label 也推到中间。
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = AppSpacing.sm),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = text,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = LoginCardTrailingPadding),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = centeredValue,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = LoginCardTrailingPadding),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(
                    imageVector = trailingIcon,
                    contentDescription = null,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = AppSpacing.sm)
                        .height(LoginCardIconHeight),
                    tint = iconTint,
                )
            }
        } else {
            // 文字与尾图标不能叠放：旧写法把图标绝对定位在 Box 右侧，文字只留 18dp 尾距，
            // 图标盒反压文字区右侧 4dp；书源按百分比并排分配宽度的窄卡片（如「书架操作」
            // 「查看书单」）里文字被挤到贴左缘、箭头紧贴文字、左右留白失衡。
            // 宽行保持「文字居中 + 图标贴右」；窄卡片放不下侧边留白时改为
            // 「文字 + 图标」整体居中，图标不再侵占文字区域。
            LoginCardTextWithIcon(
                text = text,
                contentColor = contentColor,
                textAlign = textAlign,
                trailingIcon = trailingIcon,
                iconTint = iconTint,
            )
        }
    }
}

/**
 * 卡片文字 + 尾图标的自适应排布。
 *
 * - 宽行（文字居中后两侧仍有至少 8dp 留白）：沿用原视觉，文字居中、图标贴右 8dp；
 * - 窄行：文字与图标作为一组整体居中，左右留白对称；
 * - 文字长到放不下时按可用宽度省略，图标始终留在右侧不被挤压。
 */
@Composable
private fun LoginCardTextWithIcon(
    text: String,
    contentColor: Color,
    textAlign: TextAlign,
    trailingIcon: ImageVector,
    iconTint: Color,
) {
    Layout(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = AppSpacing.sm),
        content = {
            Text(
                text = text,
                textAlign = textAlign,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                imageVector = trailingIcon,
                contentDescription = null,
                modifier = Modifier.height(LoginCardIconHeight),
                tint = iconTint,
            )
        },
    ) { measurables, constraints ->
        val textMeasurable = measurables[0]
        val icon = measurables[1].measure(Constraints())
        val maxWidth = constraints.maxWidth
        val trailingArea = LoginCardTrailingPadding.roundToPx()
        val iconEndPadding = AppSpacing.sm.roundToPx()
        val minSideMargin = AppSpacing.sm.roundToPx()
        val intrinsicTextWidth = textMeasurable.maxIntrinsicWidth(Constraints.Infinity)

        var textPlaceable: Placeable
        var textX: Int
        var iconX: Int
        val layoutWidth: Int
        when {
            maxWidth == Constraints.Infinity -> {
                // 无界约束（理论上不会出现，FlowRow 会传入行宽）：按自然宽度顺排
                textPlaceable = textMeasurable.measure(Constraints())
                textX = 0
                iconX = textPlaceable.width
                layoutWidth = textPlaceable.width + icon.width
            }

            maxWidth - trailingArea - intrinsicTextWidth >= minSideMargin * 2 -> {
                // 宽行：文字在扣除尾图标预留后的区域内居中，图标贴右
                val textArea = (maxWidth - trailingArea).coerceAtLeast(0)
                textPlaceable = textMeasurable.measure(Constraints(maxWidth = textArea))
                textX = alignedTextX(textAlign, textArea, textPlaceable.width)
                iconX = maxWidth - iconEndPadding - icon.width
                layoutWidth = maxWidth
            }

            intrinsicTextWidth + icon.width <= maxWidth -> {
                // 窄行：文字与图标整体居中，左右留白对称
                textPlaceable = textMeasurable.measure(Constraints())
                val start = when (textAlign) {
                    TextAlign.End, TextAlign.Right -> maxWidth - textPlaceable.width - icon.width
                    TextAlign.Center -> (maxWidth - textPlaceable.width - icon.width) / 2
                    else -> 0
                }
                textX = start
                iconX = start + textPlaceable.width
                layoutWidth = maxWidth
            }

            else -> {
                // 文字比卡片还宽：压缩文字并在末尾省略，图标固定靠右
                val textArea = (maxWidth - icon.width - iconEndPadding).coerceAtLeast(0)
                textPlaceable = textMeasurable.measure(Constraints(maxWidth = textArea))
                textX = alignedTextX(textAlign, textArea, textPlaceable.width)
                iconX = maxWidth - iconEndPadding - icon.width
                layoutWidth = maxWidth
            }
        }
        val height = maxOf(textPlaceable.height, icon.height)
        layout(layoutWidth, height) {
            textPlaceable.placeRelative(textX, (height - textPlaceable.height) / 2)
            icon.placeRelative(iconX, (height - icon.height) / 2)
        }
    }
}

/** 文字在给定区域宽度内的起始 x，对齐语义与旧版 `Text(textAlign)` 一致 */
private fun alignedTextX(textAlign: TextAlign, areaWidth: Int, textWidth: Int): Int = when (textAlign) {
    TextAlign.Center -> (areaWidth - textWidth) / 2
    TextAlign.End, TextAlign.Right -> areaWidth - textWidth
    else -> 0
}

/**
 * 登录响应头：展开在表单顶部，不再弹第二层对话框（那会再压一层遮罩）。
 *
 * 长文本跟着表单一起滚动，右键是复制与收起。
 */
@Composable
private fun LoginHeaderPanel(
    text: String,
    onCopy: () -> Unit,
    onClose: () -> Unit,
) {
    val shape = RoundedCornerShape(appRadius())
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(start = AppSpacing.md, end = AppSpacing.xs, top = AppSpacing.xs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.login_header),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = LocalAppFonts.current.body,
                ),
            )
            IconButton(onClick = onCopy, modifier = Modifier.size(32.dp)) {
                Icon(imageVector = Icons.Outlined.ContentCopy, contentDescription = stringResource(R.string.copy_text), modifier = Modifier.size(AppIcons.sm))
            }
            IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
                Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.close), modifier = Modifier.size(AppIcons.sm))
            }
        }
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = AppSpacing.xs),
            style = MaterialTheme.typography.bodySmall.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = LocalAppFonts.current.mono,
            ),
        )
        Spacer(modifier = Modifier.height(AppSpacing.xs))
    }
}

/**
 * 卡片的长按补充手势——短按由 Surface 内置 onClick 处理，这里只判长按。
 *
 * Surface 的 clickable 会 `consume` down，常规 detector 拿不到，故用
 * [awaitFirstDown] `requireUnconsumed = false` 抢先拿到 down（与 clickable
 * 并存、互不消费）。拿到后计时：超过长按阈值仍未抬手即触发 [onLongTap]
 * （回跑 JS `isLongClick=true`），阈值内抬手则什么都不做，交回 Surface 的
 * onClick 判短按。
 *
 * 回调必须经 [rememberUpdatedState] 取最新值：登录表单的 rows 是动态的，
 * 重组后同一位置的 row 会变；若把 lambda 直接交给 key 为 Unit 的 [pointerInput]，
 * 协程会一直持有首次组合捕获的 row，长按就会跑错行的 JS。
 * key 保持 Unit 是必要的——重组换 key 会打断正在按下的手势。
 *
 * [handled] 供短按侧判断互斥：新 down 到来时清位，长按成功时置位。
 */
@Composable
private fun Modifier.cardLongPress(
    handled: MutableState<Boolean>,
    onLongTap: () -> Unit,
): Modifier {
    val latestLongTap by rememberUpdatedState(onLongTap)
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            handled.value = false
            // 只等待「是否超时」这一个信号：阈值内抬手/取消返回 true，超时返回 null
            val releasedInTime = withTimeoutOrNull(LONG_PRESS_TIMEOUT) {
                do {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id }
                    if (change == null || !change.pressed) break
                } while (true)
                true
            }
            if (releasedInTime == null) {
                handled.value = true
                latestLongTap()
            }
        }
    }
}

/** 行宽：`wrapBefore` 与 `flexGrow` 都按整行处理，`flexBasisPercent` 直接换算成宽度占比 */
private fun RowUi.widthModifier(): Modifier {
    val style = style()
    return when {
        style.layout_flexBasisPercent in 0.01f..1f ->
            Modifier.fillMaxWidth(style.layout_flexBasisPercent)

        style.layout_wrapBefore || style.layout_flexGrow >= 1f -> Modifier.fillMaxWidth()
        else -> Modifier
    }
}

/** `justifySelf` → 文本对齐；auto/未声明时由调用方给定兜底（输入框左对齐、chip 居中） */
private fun FlexChildStyle.contentAlign(fallback: TextAlign = TextAlign.Start): TextAlign = when (layout_justifySelf) {
    "center" -> TextAlign.Center
    "flex_end", "right" -> TextAlign.End
    "flex_start", "left" -> TextAlign.Start
    else -> fallback
}

/** `alignSelf` → FlowRow 交叉轴（垂直）对齐；auto/baseline/stretch 无对应，返回 null 维持默认 */
private fun FlexChildStyle.crossAxisAlign(): Alignment.Vertical? = when (layout_alignSelf) {
    "flex_start" -> Alignment.Top
    "flex_end" -> Alignment.Bottom
    "center" -> Alignment.CenterVertically
    else -> null
}

private fun RowUi.displayLabel(labels: Map<String, String>): String = labels[name] ?: name

private const val INPUT_ACTION_DELAY = 600L
private const val CLICK_DELAY = 200L

/** 长按判定阈值：与 Android [android.view.ViewConfiguration.getLongPressTimeout] 默认值一致 */
private const val LONG_PRESS_TIMEOUT = 400L

/** 面板宽度口径：与 [io.legado.app.ui.book.bookmark.BookmarkDialog] 同档，窄屏占九成、宽屏封顶 560dp */
private const val DialogWidthRatio = 0.9f
private val DialogMaxWidth = 560.dp

// 卡片按钮尺寸口径：对齐 legado-with-MD3 的 ExploreKindItem（圆角 12dp、最小高 44dp、尾图标 14dp）
private val LoginCardCornerRadius = 12.dp
private val LoginCardMinHeight = 44.dp
private val LoginCardIconHeight = 14.dp

/** 卡片文字右侧给尾图标让位的宽度，对齐该仓库 KindText 的 18dp */
private val LoginCardTrailingPadding = 18.dp
