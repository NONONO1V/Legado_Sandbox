package io.legado.app.ui.main.rss

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import io.legado.app.R
import io.legado.app.constant.AppLog
import io.legado.app.constant.PreferKey
import io.legado.app.data.AppDatabase
import io.legado.app.data.appDb
import io.legado.app.data.entities.RssArticle
import io.legado.app.data.entities.RssSource
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.main.MainActivity
import io.legado.app.ui.main.LocalMainHost
import io.legado.app.ui.main.MainHost
import io.legado.app.ui.main.MainNavState
import io.legado.app.ui.main.rss.compose.LegacyRssContent
import io.legado.app.ui.main.rss.compose.ModernRssContent
import io.legado.app.ui.main.rss.compose.RssMoreMenuItem
import io.legado.app.ui.main.rss.compose.RssSourceActions
import io.legado.app.ui.main.rss.compose.RssSourceItem
import io.legado.app.ui.main.rss.compose.RssSourceMenuAction
import io.legado.app.ui.main.rss.compose.toRssSourceItems
import io.legado.app.ui.rss.article.compose.RssArticleController
import io.legado.app.ui.rss.source.manage.RssSourceSort
import io.legado.app.utils.cnCompare
import io.legado.app.utils.flowWithLifecycleAndDatabaseChange
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.getPrefInt
import splitties.init.appCtx
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * 订阅界面。
 *
 * 整体 Compose 化：页面作为主界面 HorizontalPager 的一页挂在 MainScreen 里，
 * 顶栏与搜索框全部由 [RssPage] 渲染——新版为 [ModernRssContent]
 * （源名 + 切换下拉 + 圆钮），旧版为 [LegacyRssContent]
 * （固定标题「订阅」 + 三点菜单 + 一行搜索框）。
 *
 * 本状态类持有搜索词、分组、页内控制器与新/旧版开关，把过滤排序后的订阅源列表交给
 * [RssPage] 渲染；底栏内边距由宿主 [MainNavState] 统一提供，在 [RssPage] 里直接读参数。
 *
 * 宿主级能力（进订阅文章页、编辑 / 登录 / 删除订阅源、阅读记录、源变量、屏蔽规则、
 * 跳页、三个跳转）已随阶段 1 批次 C 后半迁到 [MainActivity] 的 `RssMainActions`；
 * 三个 ViewModel 也随之抬到宿主作用域，页面状态类经宿主取用同一实例。
 */
@Stable
class RssPageState(private val host: MainActivity) {

    /** 宿主级操作：跳转 / 共享弹窗 / 编辑源 launcher / 源变量写回 */
    private val hostActions get() = host.mainActions.rss

    /** Compose 侧直接读这些快照状态，写入即触发重组 */
    var sourceItems by mutableStateOf<List<RssSource>>(emptyList())

    /** 条目 UI 模型：过滤排序后的结果转一次，网格重组时不再逐项加工 */
    var displayItems by mutableStateOf<List<RssSourceItem>>(emptyList())

    /** 搜索框内容。分组筛选复用同一字段（`group:分组名`），与原 `SearchView.setQuery` 口径一致 */
    var searchKey by mutableStateOf("")

    /** 分组名列表：Compose 菜单按状态重组，不能用普通集合 */
    var groupNames by mutableStateOf<List<String>>(emptyList())

    private var groupsFlowJob: Job? = null
    private var rssFlowJob: Job? = null

    internal val actions by lazy {
        RssSourceActions(
            onOpen = ::openRss,
            onMenuAction = ::onSourceMenuAction,
            onOpenRuleSub = { hostActions.onOpenRuleSub() },
        )
    }

    /**
     * 订阅源排序方式，从 SharedPreferences 读取，与订阅源管理页面同步
     */
    val sort: RssSourceSort
        get() = RssSourceSort.entries[appCtx.getPrefInt(PreferKey.rssSourceSort, 0)]

    /**
     * 排序方向，从 SharedPreferences 读取
     */
    val sortAscending: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.rssSourceSortAscending, true)

    // ── 新版订阅 ──

    private companion object {
        private const val MENU_ID_PAGE = 1
        private const val MENU_ID_LOGIN = 2
        private const val MENU_ID_REFRESH_SORT = 3
        private const val MENU_ID_SET_VARIABLE = 4
        private const val MENU_ID_EDIT_SOURCE = 5
        private const val MENU_ID_SWITCH_LAYOUT = 6
        private const val MENU_ID_BLOCK_RULE = 7
        private const val MENU_ID_READ_RECORD = 8
        private const val MENU_ID_CLEAR = 9
        private const val MENU_ID_SWITCH_LEGACY = 10
    }

    /** 是否显示新版订阅，随三点菜单切换并持久化 */
    var modernRss by mutableStateOf(AppConfig.rssModernPage)
    private var modernRssInited = false
    var modernRssSourceUrl by mutableStateOf(AppConfig.modernRssSourceUrl)

    /** 显示屏蔽进度开关，在 init 块里从偏好回填 */
    var modernShowBlockProgress by mutableStateOf(false)

    /**
     * 新版订阅的控制器：源级操作（清除文章缓存 / 清除分类缓存）与文章加载（复用分类页
     * ViewModel）都取自宿主作用域，切 Tab 不丢状态。
     */
    val modernController by lazy {
        RssArticleController(
            articlesViewModel = host.rssArticlesViewModel,
            sortViewModel = host.rssSortViewModel,
            // 协程挂宿主 ViewModel 作用域：页面挂在 HorizontalPager 上滑出再滑回
            // 不重建 PageState，控制器任务不会随页面销毁静默失效
            scope = host.rssSortViewModel.viewModelScope,
        )
    }

    init {
        modernShowBlockProgress = host.getPrefBoolean(PreferKey.blockRuleShowProgress, false)
        initGroupData()
        initModernRssBridge()
        upRssFlowJob()
    }

    /**
     * 新版订阅的数据桥接：文章加载 ViewModel → Compose 控制器。
     *
     * 页面挂在 HorizontalPager 上、[RssPageState] 由宿主持有，三条观察统一挂宿主生命周期
     * （[MainActivity] 作为 LifecycleOwner），页面滑出再滑回不会重复注册，也不会因视图
     * 重建把粘滞的 `loadErrorLiveData` 旧错误再重发一次。
     */
    private fun initModernRssBridge() {
        host.rssArticlesViewModel.pageLiveData.observe(host) { modernController.onPageChanged(it) }
        host.rssArticlesViewModel.loadFinallyLiveData.observe(host) { modernController.onFinally(it) }
        host.rssArticlesViewModel.loadErrorLiveData.observe(host) { modernController.onError(it) }
    }

    /** 搜索框输入：与旧版 `onQueryTextChange` 同口径，逐字刷新订阅源列表 */
    fun onSearchKeyChanged(key: String) {
        searchKey = key
        upRssFlowJob()
    }

    /** 点分组：沿用旧版把分组塞进搜索框的做法（`group:分组名`），筛选逻辑不用重写 */
    fun onGroupSelected(name: String) {
        searchKey = "group:$name"
        upRssFlowJob()
    }

    /** 当前生效的分组名：搜索框为 `group:` 前缀时才有值，供分组菜单打勾 */
    fun selectedGroupName(): String? = searchKey.removePrefix("group:").takeIf { searchKey.startsWith("group:") }

    private fun initGroupData() {
        groupsFlowJob?.cancel()
        groupsFlowJob = host.lifecycleScope.launch {
            appDb.rssSourceDao.flowEnabledGroups().catch {
                AppLog.put("订阅界面获取分组数据失败\n${it.localizedMessage}", it)
            }.flowWithLifecycleAndDatabaseChange(
                host.lifecycle,
                Lifecycle.State.RESUMED,
                AppDatabase.RSS_SOURCE_TABLE_NAME,
            ).conflate().collect { groupNames = it }
        }
    }

    /** 搜索词与分组筛选都取自 [searchKey]，与 Compose 搜索框同一个来源 */
    private fun upRssFlowJob() {
        rssFlowJob?.cancel()
        val key = searchKey
        rssFlowJob = host.lifecycleScope.launch {
            when {
                key.isEmpty() -> appDb.rssSourceDao.flowEnabled()
                key.startsWith("group:") -> {
                    appDb.rssSourceDao.flowEnabledByGroup(key.substringAfter("group:"))
                }

                else -> appDb.rssSourceDao.flowEnabled(key)
            }.map { data ->
                // 应用排序逻辑，与订阅源管理页面保持一致
                when (sort) {
                    RssSourceSort.Name -> {
                        if (sortAscending) {
                            data.sortedWith { o1, o2 ->
                                o1.sourceName.cnCompare(o2.sourceName)
                            }
                        } else {
                            data.sortedWith { o1, o2 ->
                                o2.sourceName.cnCompare(o1.sourceName)
                            }
                        }
                    }
                    RssSourceSort.Url -> {
                        if (sortAscending) {
                            data.sortedBy { it.sourceUrl }
                        } else {
                            data.sortedByDescending { it.sourceUrl }
                        }
                    }
                    RssSourceSort.Update -> {
                        if (sortAscending) {
                            data.sortedBy { it.lastUpdateTime }
                        } else {
                            data.sortedByDescending { it.lastUpdateTime }
                        }
                    }
                    RssSourceSort.Enable -> {
                        if (sortAscending) {
                            data.sortedWith { o1, o2 ->
                                var sortNum = -o1.enabled.compareTo(o2.enabled)
                                if (sortNum == 0) sortNum = o1.sourceName.cnCompare(o2.sourceName)
                                sortNum
                            }
                        } else {
                            data.sortedWith { o1, o2 ->
                                var sortNum = o1.enabled.compareTo(o2.enabled)
                                if (sortNum == 0) sortNum = o1.sourceName.cnCompare(o2.sourceName)
                                sortNum
                            }
                        }
                    }
                    else -> data // 手动排序时，数据库已按 customOrder 排序
                }
            }.flowWithLifecycleAndDatabaseChange(
                host.lifecycle,
                Lifecycle.State.RESUMED,
                AppDatabase.RSS_SOURCE_TABLE_NAME,
            ).catch {
                AppLog.put("订阅界面更新数据出错", it)
            }.conflate().flowOn(IO).collect {
                sourceItems = it
                displayItems = it.toRssSourceItems()
                if (modernRss && !modernRssInited) {
                    initModernRssData()
                }
            }
        }
    }

    // ── 订阅源条目动作（由 Compose 侧回调） ──

    fun onSourceMenuAction(item: RssSourceItem, action: RssSourceMenuAction) {
        // 条目模型只带 url，置顶 / 删除 / 禁用要拿完整的 RssSource，从当前列表里反查
        val source = sourceItems.firstOrNull { it.sourceUrl == item.sourceUrl } ?: return
        when (action) {
            RssSourceMenuAction.Edit -> hostActions.onEditSource(source.sourceUrl)
            RssSourceMenuAction.ToTop -> host.rssViewModel.topSource(source)
            RssSourceMenuAction.Login -> hostActions.onLogin(source.sourceUrl)
            RssSourceMenuAction.Disable -> host.rssViewModel.disable(source)
            RssSourceMenuAction.Delete -> hostActions.onDeleteSource(source)
        }
    }

    /** 单 URL / `startHtml` / 分类页三种分流都在宿主侧（要读 [RssViewModel] 的异步任务） */
    fun openRss(item: RssSourceItem) {
        val rssSource = sourceItems.firstOrNull { it.sourceUrl == item.sourceUrl } ?: return
        hostActions.onOpenRss(rssSource)
    }

    // ── 新版订阅 ──

    /** 新版订阅头部三点菜单项（弹出时求值，携带动态可见性与页码标题） */
    fun buildModernRssMenuItems(): List<RssMoreMenuItem> {
        val source = modernController.source
        return listOf(
            RssMoreMenuItem(
                MENU_ID_PAGE,
                host.getString(R.string.menu_page, modernController.currentPage),
                visible = !source?.ruleNextPage.isNullOrEmpty(),
            ),
            RssMoreMenuItem(
                MENU_ID_LOGIN,
                host.getString(R.string.login),
                visible = !source?.loginUrl.isNullOrBlank(),
            ),
            RssMoreMenuItem(MENU_ID_REFRESH_SORT, host.getString(R.string.refresh_sort)),
            RssMoreMenuItem(MENU_ID_SET_VARIABLE, host.getString(R.string.set_source_variable)),
            RssMoreMenuItem(MENU_ID_EDIT_SOURCE, host.getString(R.string.edit_source)),
            RssMoreMenuItem(MENU_ID_SWITCH_LAYOUT, host.getString(R.string.switchLayout)),
            RssMoreMenuItem(MENU_ID_BLOCK_RULE, host.getString(R.string.explore_block_rule)),
            RssMoreMenuItem(MENU_ID_READ_RECORD, host.getString(R.string.read_record)),
            RssMoreMenuItem(MENU_ID_CLEAR, host.getString(R.string.clear)),
            RssMoreMenuItem(MENU_ID_SWITCH_LEGACY, host.getString(R.string.switch_to_old_rss), dividerBefore = true),
        )
    }

    fun handleModernRssMenu(itemId: Int) {
        when (itemId) {
            MENU_ID_PAGE -> {
                if (!modernController.source?.ruleNextPage.isNullOrEmpty()) {
                    hostActions.onPickPage(
                        modernController.currentPage,
                        { targetPage -> modernController.skipPageTo(targetPage) },
                    )
                }
            }

            MENU_ID_LOGIN -> modernController.source?.let {
                hostActions.onLogin(it.sourceUrl)
            }

            MENU_ID_REFRESH_SORT -> modernController.refreshSorts()
            MENU_ID_SET_VARIABLE -> hostActions.onSetVariable(modernController.source)
            MENU_ID_EDIT_SOURCE -> modernController.source?.let {
                hostActions.onEditSourceWithResult(
                    it.sourceUrl,
                    { modernController.source?.let(::selectModernRssSource) },
                )
            }

            MENU_ID_SWITCH_LAYOUT -> modernController.toggleLayout()
            MENU_ID_BLOCK_RULE -> showModernBlockRuleConfig()
            MENU_ID_READ_RECORD -> hostActions.onReadRecord(modernController.source?.sourceUrl)

            MENU_ID_CLEAR -> modernController.clearArticles()
            MENU_ID_SWITCH_LEGACY -> applyModernRss(false)
        }
    }

    /** 首次进入新版模式时选中上次的订阅源并加载数据；源列表未就绪时不置位，等数据流再触发 */
    fun initModernRssData() {
        val source = sourceItems.firstOrNull { it.sourceUrl == modernRssSourceUrl }
            ?: sourceItems.firstOrNull()
            ?: return
        modernRssInited = true
        selectModernRssSource(source)
    }

    /**
     * 新版订阅的"网页打开态"：单 URL 源 / 无文章列表规则的源解析不出分类，
     * 点按钮时按旧版流程打开（singleUrl 走网页，其余走 startHtml 或分类页）。
     */
    fun openModernRssInWeb(source: RssSource) {
        openRss(
            RssSourceItem(
                sourceUrl = source.sourceUrl,
                sourceName = source.sourceName,
                sourceIcon = source.sourceIcon,
                hasLoginUrl = !source.loginUrl.isNullOrBlank(),
            ),
        )
    }

    /** 切换新版订阅的订阅源：持久化后由控制器重建分类与文章列表 */
    fun selectModernRssSource(source: RssSource) {
        modernRssSourceUrl = source.sourceUrl
        AppConfig.modernRssSourceUrl = source.sourceUrl
        modernController.selectSource(source)
    }

    fun readModernArticle(article: RssArticle) {
        modernController.source?.let { hostActions.onReadArticle(article, it) }
    }

    /** 新版订阅的屏蔽规则配置：源地址与原始文章列表都在控制器里，由页面传给宿主拉起弹窗 */
    fun showModernBlockRuleConfig() {
        hostActions.onShowBlockRule(
            modernController.source?.sourceUrl.orEmpty(),
            modernController.rawArticlesForRules(),
            { modernController.applyBlockRules() },
        )
    }

    fun applyModernRss(value: Boolean) {
        modernRss = value
        AppConfig.rssModernPage = value
        if (value && !modernRssInited) {
            // 数据流处于 RESUMED 不会重发，就地初始化
            initModernRssData()
        }
    }
}

@Composable
fun RssPage(
    state: RssPageState,
    navState: MainNavState,
) {
    val host: MainHost = LocalMainHost.current
    if (state.modernRss) {
        ModernRssContent(
            controller = state.modernController,
            sources = state.sourceItems,
            showBlockProgress = state.modernShowBlockProgress,
            onReadArticle = state::readModernArticle,
            onSelectSource = state::selectModernRssSource,
            onOpenInWeb = state::openModernRssInWeb,
            onShowBlockRule = { state.showModernBlockRuleConfig() },
            moreMenuItems = state::buildModernRssMenuItems,
            onMenuItem = state::handleModernRssMenu,
        )
    } else {
        LegacyRssContent(
            sourceItems = state.displayItems,
            searchKey = state.searchKey,
            onSearchChange = state::onSearchKeyChanged,
            groupNames = state.groupNames,
            selectedGroup = state.selectedGroupName(),
            onGroupSelect = state::onGroupSelected,
            onReadRecord = { host.mainActions.rss.onReadRecord(null) },
            onFavorites = { host.mainActions.rss.onFavorites() },
            onSwitchModern = { state.applyModernRss(true) },
            actions = state.actions,
        )
    }
}
