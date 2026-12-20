package io.legado.app.ui.rss.article

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.constant.PreferKey
import io.legado.app.ui.blockrule.BlockRuleConfigDialog
import io.legado.app.ui.login.SourceLoginActivity
import io.legado.app.ui.rss.article.compose.RssArticleController
import io.legado.app.ui.rss.read.ReadRss
import io.legado.app.ui.rss.source.edit.RssSourceEditActivity
import io.legado.app.ui.widget.dialog.VariableDialog
import io.legado.app.ui.widget.number.InputNumberDialog
import io.legado.app.utils.StartActivityContract
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 订阅分类页（一个源下的分类列表 + 文章列表）。
 *
 * 状态与数据全在 [RssArticleController] 里（与订阅主页共用同一份实现）：分类解析、文章库流、
 * 屏蔽过滤、分页、布局五态都由它管，本类只负责 Intent、弹窗与跳转。
 *
 * 与旧版的差别：
 * - 多分类并存（ViewPager + 每页一个 Fragment）改成「标签条 + 单分类内容」，切分类重新加载；
 * - 旧版那套 `RssArticlesFragment` / 5 个 Adapter / 手写多行标签全部删除。
 */
class RssSortActivity :
    BaseComposeActivity(),
    VariableDialog.Callback {

    private val viewModel by viewModels<RssSortViewModel>()
    private val articlesViewModel by viewModels<RssArticlesViewModel>()

    /** 协程挂 ViewModel 作用域：配置变更重建后控制器任务不会静默失效 */
    private val controller by lazy {
        RssArticleController(
            articlesViewModel = articlesViewModel,
            sortViewModel = viewModel,
            scope = viewModel.viewModelScope,
        )
    }

    /** 是否显示屏蔽进度芯片（偏好项，屏蔽规则弹窗里可改） */
    private var showBlockProgress by mutableStateOf(false)

    /** 页面自绘的弹窗（屏蔽 / 阅读记录 / 源变量走各自 Fragment） */
    private var dialog by mutableStateOf<RssSortDialog>(RssSortDialog.None)

    private val editSourceResult = registerForActivityResult(
        StartActivityContract(RssSourceEditActivity::class.java),
    ) {
        if (it.resultCode == RESULT_OK) {
            reload()
        }
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        showBlockProgress = getPrefBoolean(PreferKey.blockRuleShowProgress, false)
        // 文章加载的三条信号桥接进控制器；Activity 作 LifecycleOwner，重建后自动重注册
        articlesViewModel.pageLiveData.observe(this) { controller.onPageChanged(it) }
        articlesViewModel.loadFinallyLiveData.observe(this) { controller.onFinally(it) }
        articlesViewModel.loadErrorLiveData.observe(this) { controller.onError(it) }
        reload()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // 页码/关键词可能变了，后续读取必须以新 Intent 为准
        setIntent(intent)
        reload()
    }

    override fun onPause() {
        super.onPause()
        // 配置变更重建时靠它把用户停在哪一类还原回来
        viewModel.selectedSortIndex = controller.selectedSortIndex
    }

    @Composable
    override fun ComposeContent() {
        val actions = remember(controller) { buildActions() }
        RssSortScreen(
            controller = controller,
            showBlockProgress = showBlockProgress,
            dialog = dialog,
            actions = actions,
        )
    }

    private fun buildActions() = RssSortActions(
        onBack = { finish() },
        onExitSearch = { controller.exitSearch() },
        onSearch = { dialog = RssSortDialog.Search },
        onSubmitSearch = { submitSearch(it) },
        onDismissDialog = { dialog = RssSortDialog.None },
        onPagePicker = { showPagePicker() },
        onLogin = { openLogin() },
        onRefreshSort = { controller.refreshSorts() },
        onSourceVariable = { showSourceVariable() },
        onEditSource = { editSource() },
        onClearArticles = { controller.clearArticles() },
        onSwitchLayout = { controller.toggleLayout() },
        onBlockRule = { showBlockRuleConfig() },
        onReadRecord = { showReadRecord() },
        onSelectSort = { index ->
            viewModel.selectedSortIndex = index
            controller.selectSort(index)
        },
        onRefresh = { controller.refreshCurrentSort() },
        onReadArticle = { article ->
            controller.source?.let { ReadRss.readRss(this, article, it) }
        },
    )

    /**
     * 按当前 Intent 重新初始化。
     *
     * `sortUrl` 缺省时沿用 ViewModel 里上一次的值：分类页内搜索走 `start(..., sortUrl = null)`
     * 复用本页，退出搜索后仍要落回进入搜索前的那套分类地址（旧版 `upFragments` 同口径，
     * 停在第一个分类）。
     */
    private fun reload() {
        val launchIntent = intent
        viewModel.initData(
            sourceUrl = launchIntent.getStringExtra("sourceUrl"),
            onFinally = {
                val source = viewModel.rssSource ?: return@initData
                controller.openFromIntent(
                    source = source,
                    sortUrl = viewModel.sortUrl,
                    searchKey = viewModel.searchKey,
                    sortName = launchIntent.getStringExtra("sortName"),
                    restoreIndex = viewModel.selectedSortIndex,
                )
            },
            sortUrl = launchIntent.getStringExtra("sortUrl") ?: viewModel.sortUrl,
            searchKey = launchIntent.getStringExtra("key"),
        )
    }

    private fun submitSearch(rawKey: String) {
        val key = rawKey.trim()
        val sourceUrl = controller.source?.sourceUrl ?: return
        dialog = RssSortDialog.None
        if (key.isEmpty()) return
        // 与本页同一个 singleTop 实例：走 onNewIntent 换关键词重载，不叠新页面
        start(this, null, sourceUrl, key)
    }

    private fun showPagePicker() {
        val currentPage = controller.currentPage
        InputNumberDialog(this)
            .setTitle(getString(R.string.change_page))
            .setMinValue(1)
            .setMaxValue(999)
            .setValue(currentPage)
            .show { targetPage ->
                controller.skipPageTo(targetPage)
            }
    }

    private fun openLogin() {
        val source = controller.source ?: return
        startActivity<SourceLoginActivity> {
            putExtra("type", "rssSource")
            putExtra("key", source.sourceUrl)
        }
    }

    private fun showSourceVariable() {
        lifecycleScope.launch {
            val source = controller.source
            if (source == null) {
                toastOnUi(R.string.source_not_exist)
                return@launch
            }
            val comment =
                source.getDisplayVariableComment("源变量可在js中通过source.getVariable()获取")
            // 取变量要读库/解析 js，旧版在主线程直接调，这里挪到 IO
            val variable = withContext(Dispatchers.IO) { source.getVariable() }
            showDialogFragment(
                VariableDialog(
                    getString(R.string.set_source_variable),
                    source.getKey(),
                    variable,
                    comment,
                ),
            )
        }
    }

    private fun editSource() {
        val source = controller.source ?: return
        editSourceResult.launch {
            putExtra("sourceUrl", source.sourceUrl)
        }
    }

    private fun showBlockRuleConfig() {
        val configDialog = BlockRuleConfigDialog()
        configDialog.sourceUrl = controller.source?.sourceUrl.orEmpty()
        configDialog.allBooks = emptyList()
        configDialog.allRssArticles = controller.rawArticlesForRules()
        configDialog.onRulesChanged = {
            controller.applyBlockRules()
        }
        configDialog.onShowProgressChanged = { enabled ->
            showBlockProgress = enabled
            putPrefBoolean(PreferKey.blockRuleShowProgress, enabled)
        }
        configDialog.show(supportFragmentManager, "rssBlockRuleConfig")
    }

    private fun showReadRecord() {
        showDialogFragment(ReadRecordDialog(controller.source?.sourceUrl))
    }

    override fun setVariable(key: String, variable: String?) {
        controller.source?.setVariable(variable)
    }

    companion object {
        fun start(context: Context, sortUrl: String?, sourceUrl: String, key: String? = null) {
            context.startActivity<RssSortActivity> {
                putExtra("sortUrl", sortUrl)
                putExtra("sourceUrl", sourceUrl)
                putExtra("key", key)
            }
        }
    }
}
