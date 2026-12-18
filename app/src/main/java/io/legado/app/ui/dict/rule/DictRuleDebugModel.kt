package io.legado.app.ui.dict.rule

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.legado.app.data.entities.DictRule
import io.legado.app.model.analyzeRule.AnalyzeRule
import io.legado.app.model.analyzeRule.AnalyzeUrl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 一行调试输出。
 *
 * 旧 `BookSourceDebugAdapter` 只拿到 `String`，`observe` 的 `state` 参数除了停掉转圈没别的用处，
 * 日志一律同样式。Compose 侧把错误单独标出来，用 `destructiveText` 上色——调试页里
 * 一堆白字中间夹着堆栈，不标色很难一眼看出失败在哪。
 */
data class DictRuleDebugLog(
    val text: String,
    val isError: Boolean = false,
)

/** 字典规则调试页的全部 UI 状态，[DictRuleDebugModel.uiState] 唯一真源。 */
data class DictRuleDebugUiState(
    val logs: List<DictRuleDebugLog> = emptyList(),
    val loading: Boolean = false,
    val urlSrc: String = "",
    val resultSrc: String = "",
)

/**
 * 字典规则调试。
 *
 * 旧版是「`BaseViewModel.execute` + `observe((Int, String) -> Unit)` 回调」，Activity 再在
 * `lifecycleScope` 里把回调搬进 adapter。改成 [StateFlow] 之后：
 * - 日志、转圈、两份源码都在一个状态里，组合只管 `collectAsState`，不再有跨线程回调桥
 * - 任务跑在 `viewModelScope` 里，转屏不会把正在进行的查询打断
 * - `dictRule` 仍单独留一份完整实体，预览字典要的是它，不是三个字符串
 *
 * 日志正文沿用旧版字面量：那是**调试输出内容**，不是 UI 文案，翻译它反而会改掉用户
 * 拿来对照规则的信息。UI 上的标题、提示、按钮、toast 一律走 `R.string`。
 */
class DictRuleDebugModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(DictRuleDebugUiState())
    val uiState: StateFlow<DictRuleDebugUiState> = _uiState.asStateFlow()

    /** [io.legado.app.ui.dict.DictDialog] 要完整实体，所以这里存的不是拆开的三个字段。 */
    var dictRule: DictRule? = null
        private set

    fun init(rule: DictRule) {
        dictRule = rule
    }

    fun clearLogs() {
        _uiState.update { it.copy(logs = emptyList()) }
    }

    private fun log(text: String, isError: Boolean = false) {
        _uiState.update { it.copy(logs = it.logs + DictRuleDebugLog(text, isError)) }
    }

    /**
     * 跑一次查询。
     *
     * 源码不随「开新查询」清空：旧版 `urlSrc` / `resultSrc` 是模型字段，一直留到本次
     * 请求成功才被覆盖，所以查询失败时菜单里仍能看上一次的结果。
     */
    fun startDebug(word: String) {
        val rule = dictRule ?: return
        _uiState.update { it.copy(logs = emptyList(), loading = true) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                log("=== 开始查询字典 ===")
                log("规则名称: ${rule.name}")
                log("查询词: $word")
                log("URL规则: ${rule.urlRule}")

                val analyzeUrl = AnalyzeUrl(rule.urlRule, key = word)
                log("请求URL: ${analyzeUrl.url}")

                val response = analyzeUrl.getStrResponseAwait()
                val body = response.body ?: ""
                _uiState.update { it.copy(urlSrc = body) }
                log("响应状态码: ${response.code()}")
                log("响应长度: ${body.length} 字符")

                val result = if (rule.showRule.isBlank()) {
                    log("未设置显示规则，直接返回响应内容")
                    body
                } else {
                    log("显示规则: ${rule.showRule}")
                    val analyzeRule = AnalyzeRule()
                    analyzeRule.setRuleName(rule.name)
                    // getString 返回非空 String，旧版那个 `?: body` 是死代码，别照抄
                    analyzeRule.getString(rule.showRule, mContent = body)
                }
                _uiState.update { it.copy(resultSrc = result) }
                log("=== 查询结果 ===")
                log(result)
            } catch (e: CancellationException) {
                // 别把协程取消当成查询失败写进日志
                throw e
            } catch (e: Exception) {
                log("查询失败: ${e.message}", isError = true)
                log(e.stackTraceToString(), isError = true)
            } finally {
                _uiState.update { it.copy(loading = false) }
            }
        }
    }
}
