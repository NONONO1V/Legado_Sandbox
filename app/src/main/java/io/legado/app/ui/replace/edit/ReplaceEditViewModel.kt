package io.legado.app.ui.replace.edit

import android.app.Application
import android.content.Intent
import io.legado.app.base.BaseViewModel
import io.legado.app.data.appDb
import io.legado.app.data.entities.ReplaceRule
import io.legado.app.exception.NoStackTraceException
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.getClipText
import io.legado.app.utils.printOnDebug
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * 替换规则编辑页的状态真源。
 *
 * 旧版的 `replaceRule` 是「视图读它、改它、再 insert 回去」的可变实体，界面文本的真源在
 * `ActivityReplaceEditBinding` 的各控件里。改成 [StateFlow] 之后只有两处碰实体：
 * [initData] 读库、[currentRule] 解析表单，中间所有编辑都只改文本。
 *
 * [currentRule] 用 `copy` 而不是就地改原实体：`id` / `order` / `isEnabled` 这些表单里没有的字段
 * 靠 `copy` 原样带过去；就地改会让「只是点开看一眼、没保存」也把内存里的实体改脏。
 */
class ReplaceEditViewModel(application: Application) : BaseViewModel(application) {

    private val _uiState = MutableStateFlow(ReplaceEditUiState())
    val uiState: StateFlow<ReplaceEditUiState> = _uiState.asStateFlow()

    /** 正在编辑的实体（新建时是一条刚构造的默认规则）；只有 [initData] 会写它。 */
    private var replaceRule: ReplaceRule? = null

    /**
     * 读入待编辑的规则。
     *
     * 两条来路，与旧版一致：`id > 0` 从库里取，否则按启动参数现造一条
     * （书源调试、正文替换菜单都会带 `pattern` / `isRegex` / `scope` 过来）。
     */
    fun initData(intent: Intent) {
        if (_uiState.value.loaded) return
        execute {
            val id = intent.getLongExtra("id", -1)
            if (id > 0) {
                appDb.replaceRuleDao.findById(id)
            } else {
                val pattern = intent.getStringExtra("pattern") ?: ""
                ReplaceRule(
                    name = pattern,
                    pattern = pattern,
                    isRegex = intent.getBooleanExtra("isRegex", false),
                    scope = intent.getStringExtra("scope"),
                )
            }
        }.onSuccess { rule ->
            replaceRule = rule
            // 取不到规则时也要把表单放出来，否则页面会一直停在加载态
            _uiState.update {
                if (rule == null) it.copy(loaded = true) else it.copy(loaded = true).withRule(rule)
            }
        }.onError {
            _uiState.update { it.copy(loaded = true) }
        }
    }

    fun onFieldChange(field: ReplaceEditField, value: String) = _uiState.update {
        when (field) {
            ReplaceEditField.Name -> it.copy(name = value)
            ReplaceEditField.Group -> it.copy(group = value)
            ReplaceEditField.Pattern -> it.copy(pattern = value)
            ReplaceEditField.Replacement -> it.copy(replacement = value)
            ReplaceEditField.Scope -> it.copy(scope = value)
            ReplaceEditField.ExcludeScope -> it.copy(excludeScope = value)
            ReplaceEditField.Timeout -> it.copy(timeout = value)
        }
    }

    fun onIsRegexChange(isRegex: Boolean) = _uiState.update { it.copy(isRegex = isRegex) }

    fun onScopeTitleChange(scopeTitle: Boolean) = _uiState.update {
        // 仅朗读规则只作用于正文，与「作用于标题」互斥
        it.copy(
            scopeTitle = scopeTitle,
            readAloudOnly = if (scopeTitle) false else it.readAloudOnly,
        )
    }

    fun onScopeContentChange(scopeContent: Boolean) = _uiState.update {
        // 仅朗读规则必须作用于正文
        it.copy(
            scopeContent = scopeContent,
            readAloudOnly = if (scopeContent) it.readAloudOnly else false,
        )
    }

    fun onReadAloudOnlyChange(readAloudOnly: Boolean) = _uiState.update {
        if (readAloudOnly) {
            it.copy(readAloudOnly = true, scopeTitle = false, scopeContent = true)
        } else {
            it.copy(readAloudOnly = false)
        }
    }

    /** 当前表单解析出的规则：保存、复制、正则测试三处共用。 */
    fun currentRule(): ReplaceRule {
        val texts = _uiState.value
        val base = replaceRule ?: ReplaceRule()
        return base.copy(
            name = texts.name,
            group = texts.group,
            pattern = texts.pattern,
            isRegex = texts.isRegex,
            replacement = texts.replacement,
            scopeTitle = texts.scopeTitle,
            scopeContent = texts.scopeContent,
            readAloudOnly = texts.readAloudOnly,
            scope = texts.scope,
            excludeScope = texts.excludeScope,
            // 旧版是 `ifEmpty { "3000" }.toLong()`，靠输入框的 number inputType 保证只有数字；
            // Compose 侧粘贴进来的非数字会直接抛 NumberFormatException，这里退化成默认值
            timeoutMillisecond = texts.timeout.toLongOrNull() ?: 3000L,
        )
    }

    fun save(onSaved: () -> Unit) {
        val rule = currentRule()
        execute {
            rule.checkValid()
            if (rule.order == Int.MIN_VALUE) {
                rule.order = appDb.replaceRuleDao.maxOrder + 1
            }
            appDb.replaceRuleDao.insert(rule)
        }.onSuccess {
            onSaved.invoke()
        }.onError {
            context.toastOnUi("save error, ${it.localizedMessage}")
        }
    }

    /**
     * 从剪贴板粘贴规则。
     *
     * 只覆盖表单里的可见字段，不动 `id`：旧版也是把解析结果喂给 `upReplaceView()`，
     * `replaceRule` 本身没换，于是「粘贴到一条已有规则上」是覆盖内容而不是换一条记录。
     */
    fun pasteRule() {
        execute(context = Dispatchers.Main) {
            val text = context.getClipText()
            if (text.isNullOrBlank()) {
                throw NoStackTraceException("剪贴板为空")
            }
            GSON.fromJsonObject<ReplaceRule>(text).getOrNull()
                ?: throw NoStackTraceException("格式不对")
        }.onSuccess { pasted ->
            _uiState.update { it.withRule(pasted) }
        }.onError {
            context.toastOnUi(it.localizedMessage ?: "Error")
            it.printOnDebug()
        }
    }
}

/** 把规则的可见字段铺进表单状态；`id` / `order` / `isEnabled` 不在表单里，留在实体上。 */
private fun ReplaceEditUiState.withRule(rule: ReplaceRule): ReplaceEditUiState = copy(
    name = rule.name,
    group = rule.group.orEmpty(),
    pattern = rule.pattern,
    replacement = rule.replacement,
    isRegex = rule.isRegex,
    scopeTitle = rule.scopeTitle,
    scopeContent = rule.scopeContent,
    readAloudOnly = rule.readAloudOnly,
    scope = rule.scope.orEmpty(),
    excludeScope = rule.excludeScope.orEmpty(),
    timeout = rule.timeoutMillisecond.toString(),
)
