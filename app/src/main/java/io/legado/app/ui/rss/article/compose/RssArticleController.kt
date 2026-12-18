package io.legado.app.ui.rss.article.compose

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.RssArticle
import io.legado.app.data.entities.RssSource
import io.legado.app.help.source.opensInWebPopup
import io.legado.app.help.source.removeSortCache
import io.legado.app.help.source.sortUrls
import io.legado.app.model.blockrule.BlockRuleStore
import io.legado.app.ui.rss.article.RssArticlesViewModel
import io.legado.app.ui.rss.article.RssSortViewModel
import io.legado.app.utils.GSONStrict
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.isJsonObject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import splitties.init.appCtx

/** 订阅文章列表的加载 footer 状态（语义对齐旧版 LoadMoreView） */
data class RssLoadMoreState(
    val isLoading: Boolean = false,
    val hasMore: Boolean = true,
    val message: String? = null,
    val isError: Boolean = false,
)

/**
 * 订阅文章列表的状态持有者：源 + 分类 + 文章 + 分页 + 布局五态。
 *
 * 订阅主页（`ui/main/rss`）与分类页（[io.legado.app.ui.rss.article.RssSortActivity]）共用这一份：
 * 抓取结果由 [RssArticlesViewModel] 写库，UI 收集 `rssArticleDao` 的 flow 并做屏蔽规则过滤；
 * 分页靠 `ruleNextPage` 的 nextUrl 递增页码。两者的差别只在入口——主页一次显示一个源、
 * 切换时重新解析分类；分类页从 Intent 进来，分类与搜索词由外部指定。
 *
 * @param articlesViewModel 文章加载（两页共用同一个 ViewModel 实现）
 * @param sortViewModel 源级操作（清除文章缓存 / 清除分类缓存）
 * @param scope 生命周期作用域（主页挂宿主 ViewModel，分类页挂自己的 ViewModel）
 */
class RssArticleController(
    private val articlesViewModel: RssArticlesViewModel,
    private val sortViewModel: RssSortViewModel,
    private val scope: CoroutineScope,
) {
    var source by mutableStateOf<RssSource?>(null)
        private set
    var sorts by mutableStateOf<List<Pair<String, String>>>(emptyList())
        private set
    var selectedSortIndex by mutableIntStateOf(0)
        private set
    var articles by mutableStateOf<List<RssArticle>>(emptyList())
        private set
    var blockedCount by mutableIntStateOf(0)
        private set

    /** 文章布局：0=列表 1=单列大图 2=双列网格 3=瀑布流 4=三列网格（对齐旧版 articleStyle） */
    var articleStyle by mutableIntStateOf(0)
        private set

    /**
     * 网页打开态的源：`singleUrl` 或没有文章列表规则的源解析不出分类与文章，
     * 内容区只给一个"打开源"入口，由宿主按旧版流程打开（网页或分类页）。
     */
    var openInWebSource by mutableStateOf<RssSource?>(null)
        private set
    var footer by mutableStateOf(RssLoadMoreState(isLoading = true))
        private set

    /** 当前页码（顶栏跳页菜单显示用） */
    var currentPage by mutableIntStateOf(1)
        private set

    /**
     * 下拉刷新中。
     *
     * 与 [footer] 的 `isLoading` 分开：footer 的加载态默认就是 true（首屏还没到），
     * 直接拿它驱动下拉指示器会让指示器一进页面就常驻。
     */
    var refreshing by mutableStateOf(false)
        private set

    /** 搜索态的关键词：null 表示正常分类列表，非空时分类只有「搜索」一页 */
    var searchKey by mutableStateOf<String?>(null)
        private set

    private var rawArticles: List<RssArticle> = emptyList()
    private var dbFlowJob: Job? = null
    private var selectJob: Job? = null

    /** 屏蔽规则弹窗需要的原始未过滤文章列表（对齐旧版 rawArticles） */
    fun rawArticlesForRules(): List<RssArticle> = rawArticles

    /** 跳页/换分类后内容区滚动复位信号 */
    var scrollToTopTick by mutableIntStateOf(0)
        private set

    /** 切换订阅源：解析分类后加载第一个分类（保存 Job 取消旧任务，防快速连点串数据） */
    fun selectSource(source: RssSource) {
        this.source = source
        articleStyle = source.articleStyle.coerceIn(0, 4)
        searchKey = null
        // 供"清除文章缓存"等源级操作使用
        sortViewModel.initData(source.sourceUrl, {})
        selectJob?.cancel()
        // 单 URL / 无文章规则的源不下发任何解析，直接切成网页打开态
        if (source.opensInWebPopup()) {
            openInWebSource = source
            sorts = emptyList()
            selectedSortIndex = 0
            articles = emptyList()
            rawArticles = emptyList()
            blockedCount = 0
            footer = RssLoadMoreState(isLoading = false, hasMore = false)
            dbFlowJob?.cancel()
            return
        }
        openInWebSource = null
        footer = RssLoadMoreState(isLoading = true)
        selectJob = scope.launch {
            val loaded = runCatching {
                withContext(Dispatchers.IO) { source.sortUrls() }
            }.getOrElse {
                AppLog.put("新版订阅获取分类失败", it)
                emptyList()
            }.ifEmpty { listOf(Pair("", source.sourceUrl)) }
            if (this@RssArticleController.source?.sourceUrl != source.sourceUrl) {
                return@launch
            }
            sorts = loaded
            loadSort(0)
        }
    }

    /**
     * 分类页入口：按已解析好的源打开，可指定分类 / 搜索词 / 目标分类。
     *
     * 与 [selectSource] 的差别：分类页的分类可能由外部指定（`java.open("sort", sortUrl)`
     * 给的是 `sortUrl`，首页模块箭头给的是 `sortName`），也可能处在搜索态。
     *
     * @param sortUrl 源里写死的分类地址（JSON 映射或多 URL），null / 空走 `sortUrls()`
     * @param searchKey 搜索词，非空时分类只有「搜索」一页
     * @param sortName 目标分类名（首页模块箭头跳转用）
     * @param restoreIndex 配置变更重建时的回退下标（分类名对不上时用它）
     */
    fun openFromIntent(
        source: RssSource,
        sortUrl: String?,
        searchKey: String?,
        sortName: String? = null,
        restoreIndex: Int = 0,
    ) {
        this.source = source
        articleStyle = source.articleStyle.coerceIn(0, 4)
        this.searchKey = searchKey
        // 分类与搜索词一并回写给 ViewModel：它还要供"编辑源回来后重载"与旋转恢复使用，
        // 这里若只传 sourceUrl，会把刚读到的 sortUrl / searchKey 清成 null
        sortViewModel.initData(source.sourceUrl, {}, sortUrl, searchKey)
        selectJob?.cancel()
        openInWebSource = null
        footer = RssLoadMoreState(isLoading = true)
        selectJob = scope.launch {
            val loaded = when {
                !searchKey.isNullOrBlank() ->
                    listOf(Pair(SearchSortName, source.searchUrl.orEmpty()))

                !sortUrl.isNullOrBlank() -> parseSortUrl(sortUrl)
                else -> runCatching {
                    withContext(Dispatchers.IO) { source.sortUrls() }
                }.getOrElse {
                    AppLog.put("订阅分类页获取分类失败", it)
                    emptyList()
                }.ifEmpty { listOf(Pair("", source.sourceUrl)) }
            }
            if (this@RssArticleController.source?.sourceUrl != source.sourceUrl) {
                return@launch
            }
            sorts = loaded
            val named = sortName?.let { name -> loaded.indexOfFirst { it.first == name } }
            val index = named?.takeIf { it >= 0 }
                ?: restoreIndex.coerceIn(0, (loaded.size - 1).coerceAtLeast(0))
            loadSort(index)
        }
    }

    /** 切换分类 */
    fun selectSort(index: Int) {
        if (index !in sorts.indices || index == selectedSortIndex) return
        selectedSortIndex = index
        loadSort(index)
    }

    private fun loadSort(index: Int) {
        val source = source ?: return
        val sort = sorts.getOrNull(index) ?: return
        selectedSortIndex = index
        articles = emptyList()
        rawArticles = emptyList()
        blockedCount = 0
        footer = RssLoadMoreState(isLoading = true)
        scrollToTopTick++
        observeDbFlow(source.sourceUrl, sort.first)
        articlesViewModel.init(sort.first, sort.second, searchKey)
        articlesViewModel.loadArticles(source)
    }

    /** 收集当前分类的文章库流并应用屏蔽规则（对齐旧版 initData） */
    private fun observeDbFlow(origin: String, sortName: String) {
        dbFlowJob?.cancel()
        dbFlowJob = scope.launch {
            appDb.rssArticleDao.flowByOriginSort(origin, sortName)
                .flowOn(Dispatchers.IO)
                .collect { newList ->
                    rawArticles = newList
                    applyBlockRulesTo(newList)
                }
        }
    }

    private fun applyBlockRulesTo(loaded: List<RssArticle>) {
        val sourceUrl = source?.sourceUrl.orEmpty()
        val filtered = runCatching {
            BlockRuleStore.filterRssArticles(appCtx, loaded, sourceUrl)
        }.getOrDefault(loaded)
            // 批次内去重：LazyColumn 的 item key 含 link，重复会直接崩溃
            .distinctBy { "${it.origin}_${it.link}_${it.sort}" }
        blockedCount = loaded.size - filtered.size
        articles = filtered
    }

    /** 屏蔽规则变化后重新过滤当前文章列表 */
    fun applyBlockRules() {
        BlockRuleStore.invalidateCache()
        applyBlockRulesTo(rawArticles)
    }

    /** 滚动到底加载下一页（由视口触发，语义对齐旧版 onScrolled） */
    fun requestLoadMore(forceLoad: Boolean = false) {
        val source = source ?: return
        if (footer.isLoading) return
        if ((footer.hasMore && articles.isNotEmpty()) || forceLoad) {
            footer = RssLoadMoreState(isLoading = true)
            articlesViewModel.loadMore(source)
        }
    }

    /**
     * 下拉刷新当前分类（对齐旧版 SwipeRefreshLayout）。
     *
     * 与旧版一样重拉第一页：`loadArticles` 内部把页码复位、清掉 `nextPageUrl`，
     * 配了 `ruleNextPage` 的源还会顺带清掉多出来的旧记录。
     */
    fun refreshCurrentSort() {
        val source = source ?: return
        if (refreshing) return
        refreshing = true
        footer = RssLoadMoreState(isLoading = true)
        articlesViewModel.loadArticles(source)
    }

    /** 跳页菜单确认后调用（内容区随后滚动复位，避免停在底部触发自动续翻） */
    fun skipPageTo(page: Int) {
        val source = source ?: return
        if (page == currentPage) return
        footer = RssLoadMoreState(isLoading = true)
        scrollToTopTick++
        articlesViewModel.skipPage(page)
        articlesViewModel.loadArticles(source, page)
    }

    /** 文章布局切换：0→1→2→3→4 五态循环（对齐旧版 switchLayout），按源持久化 */
    fun toggleLayout() {
        val source = source ?: return
        source.articleStyle = (source.articleStyle + 1) % 5
        articleStyle = source.articleStyle
        scope.launch(Dispatchers.IO) {
            appDb.rssSourceDao.update(source)
        }
    }

    /**
     * 刷新分类：清除分类缓存后重新解析。
     *
     * 搜索态保持「搜索」单页（旧版 `upFragments` 先判 `searchKey` 也是如此），
     * 否则重新解析分类并回到原下标。
     */
    fun refreshSorts() {
        val source = source ?: return
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { source.removeSortCache() } }
                .onFailure { AppLog.put("订阅分类页清除分类缓存失败", it) }
            if (!searchKey.isNullOrBlank()) {
                if (this@RssArticleController.source?.sourceUrl == source.sourceUrl) {
                    loadSort(0)
                }
                return@launch
            }
            val loaded = runCatching {
                withContext(Dispatchers.IO) { source.sortUrls() }
            }.getOrElse {
                AppLog.put("订阅分类页刷新分类失败", it)
                emptyList()
            }.ifEmpty { listOf(Pair("", source.sourceUrl)) }
            if (this@RssArticleController.source?.sourceUrl != source.sourceUrl) {
                return@launch
            }
            sorts = loaded
            loadSort(selectedSortIndex.coerceIn(0, (loaded.size - 1).coerceAtLeast(0)))
        }
    }

    /** 清除当前源的文章缓存（对齐旧版 menu_clear） */
    fun clearArticles() {
        sortViewModel.clearArticles()
    }

    /** 退出搜索态：清掉关键词并回到首个分类（旧版返回键先退搜索） */
    fun exitSearch() {
        if (searchKey == null) return
        searchKey = null
        sorts = emptyList()
        selectedSortIndex = 0
        footer = RssLoadMoreState(isLoading = true)
        val source = source ?: return
        selectJob?.cancel()
        selectJob = scope.launch {
            val loaded = runCatching {
                withContext(Dispatchers.IO) { source.sortUrls() }
            }.getOrElse {
                AppLog.put("订阅分类页退出搜索失败", it)
                emptyList()
            }.ifEmpty { listOf(Pair("", source.sourceUrl)) }
            if (this@RssArticleController.source?.sourceUrl != source.sourceUrl) {
                return@launch
            }
            sorts = loaded
            loadSort(0)
        }
    }

    // ── Fragment LiveData 桥接 ──

    fun onPageChanged(page: Int) {
        currentPage = page
    }

    fun onFinally(hasMore: Boolean) {
        refreshing = false
        footer = footer.copy(isLoading = false, hasMore = hasMore)
    }

    fun onError(message: String) {
        refreshing = false
        footer = footer.copy(isLoading = false, hasMore = false, isError = true, message = message)
    }

    /** 解析源里写死的分类地址：JSON 对象走键值映射，其余当单 URL */
    private fun parseSortUrl(url: String): List<Pair<String, String>> = try {
        if (url.isJsonObject()) {
            GSONStrict.fromJsonObject<Map<String, String>>(url)
                .getOrThrow()
                .map { Pair(it.key, it.value) }
        } else {
            listOf(Pair("", url))
        }
    } catch (_: Exception) {
        listOf(Pair("", url))
    }

    companion object {
        /**
         * 搜索态的分类名。
         *
         * 它同时是 `RssArticle.sort` 的取值，旧版写库与查询都用这个字面量，
         * 改动会让历史搜索文章查不出来，所以不做本地化。
         */
        const val SearchSortName = "搜索"
    }
}
