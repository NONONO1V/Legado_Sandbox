package io.legado.app.ui.dict.rule

import android.os.Bundle
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.platform.LocalFocusManager
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.data.entities.DictRule
import io.legado.app.help.config.DictDebugConfig
import io.legado.app.ui.dict.DictDialog
import io.legado.app.ui.widget.dialog.TextDialog
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.showHelp
import io.legado.app.utils.toastOnUi

/**
 * 字典规则调试。
 *
 * 已迁到 Compose：页面本体在 [DictRuleDebugScreen]，查询过程与状态在
 * [DictRuleDebugModel] 的 `StateFlow` 里。这里只剩三件必须 Activity 出面的事：
 * 从 intent 拼出 [DictRule]、调 `showDialogFragment` 开源码/预览弹窗、`showHelp` 开帮助文档。
 *
 * 顺带清掉的旧件：`ActivityDictRuleDebugBinding`、`R.menu.dict_rule_debug`、
 * `SearchView`、`RotateLoading`、`BookSourceDebugAdapter`、`item_log.xml` 布局
 * （后两样当时还被书源 / 订阅源调试页共用，所以只从本页解绑；第 36 批把那两页
 * 也迁到 Compose 后，整套 View 日志组件已一并删除）。
 *
 * 与旧版的一处差别：提示面板不再跟着搜索框焦点显隐，改成信息按钮显式开关 + 提交后收起，
 * 理由见 [DictRuleDebugScreen] 的 KDoc。
 */
class DictRuleDebugActivity : BaseComposeActivity() {

    private val viewModel by viewModels<DictRuleDebugModel>()

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        // 调试页的入参是三个裸 extra，不是持久化的规则，所以每次创建都重新拼一份实体。
        // 保留完整实体是给「预览字典」用的，它要的不是这三根字符串
        viewModel.init(
            DictRule().apply {
                name = intent.getStringExtra(EXTRA_NAME).orEmpty()
                urlRule = intent.getStringExtra(EXTRA_URL_RULE).orEmpty()
                showRule = intent.getStringExtra(EXTRA_SHOW_RULE).orEmpty()
            },
        )
    }

    @Composable
    override fun ComposeContent() {
        val focusManager = LocalFocusManager.current
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        var query by rememberSaveable { mutableStateOf("") }
        var helpVisible by rememberSaveable { mutableStateOf(true) }

        fun startSearch(word: String) {
            if (word.isBlank()) {
                // 旧版这里写死了「关键词不能为空」，预览用的是 R.string.cannot_empty，
                // 两条其实同一件事；统一走资源
                toastOnUi(R.string.cannot_empty)
                return
            }
            DictDebugConfig.addSearchHistory(word)
            helpVisible = false
            focusManager.clearFocus()
            viewModel.startDebug(word)
        }

        DictRuleDebugScreen(
            state = state,
            query = query,
            helpVisible = helpVisible,
            onQueryChange = { query = it },
            onSubmit = { startSearch(query) },
            onToggleHelp = { helpVisible = !helpVisible },
            onWordClick = { word ->
                query = word
                startSearch(word)
            },
            onClearLogsClick = {
                viewModel.clearLogs()
                toastOnUi(R.string.dict_rule_debug_log_cleared)
            },
            onClearHistoryClick = {
                DictDebugConfig.clearSearchHistory()
                toastOnUi(R.string.dict_rule_debug_history_cleared)
            },
            onUrlSrcClick = { showSource(R.string.url_source_code, state.urlSrc) },
            onResultSrcClick = { showSource(R.string.result_source_code, state.resultSrc) },
            onPreviewClick = {
                if (query.isBlank()) {
                    toastOnUi(R.string.cannot_empty)
                } else {
                    viewModel.dictRule?.let {
                        showDialogFragment(DictDialog(query, it))
                    }
                }
            },
            onHelpClick = { showHelp("dictRuleHelp") },
            onBackClick = { finish() },
        )
    }

    /** 两份源码共用一条「还没搜过就别开空弹窗」的规则。 */
    private fun showSource(titleRes: Int, content: String) {
        if (content.isEmpty()) {
            toastOnUi(R.string.dict_rule_debug_no_result)
            return
        }
        showDialogFragment(TextDialog(getString(titleRes), content))
    }

    companion object {
        private const val EXTRA_NAME = "name"
        private const val EXTRA_URL_RULE = "urlRule"
        private const val EXTRA_SHOW_RULE = "showRule"
    }
}
