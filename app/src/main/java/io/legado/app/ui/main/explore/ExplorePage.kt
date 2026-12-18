package io.legado.app.ui.main.explore

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import io.legado.app.R
import io.legado.app.constant.AppLog
import io.legado.app.constant.PreferKey
import io.legado.app.data.AppDatabase
import io.legado.app.data.appDb
import io.legado.app.data.entities.BookSourcePart
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.book.explore.compose.ExploreShowActions
import io.legado.app.ui.book.explore.compose.ExploreShowController
import io.legado.app.ui.book.explore.compose.ExploreShowInitArgs
import io.legado.app.ui.book.source.manage.BookSourceSort
import io.legado.app.ui.main.MainActivity
import io.legado.app.ui.main.LocalMainHost
import io.legado.app.ui.main.MainHost
import io.legado.app.ui.main.MainNavState
import io.legado.app.ui.main.explore.compose.ExploreKindsController
import io.legado.app.ui.main.explore.compose.ExploreSourceActions
import io.legado.app.ui.main.explore.compose.ExploreSourceItem
import io.legado.app.ui.main.explore.compose.ExploreSourceMenuAction
import io.legado.app.ui.main.explore.compose.LegacyExploreContent
import io.legado.app.ui.main.explore.compose.ModernExploreContent
import io.legado.app.ui.main.explore.compose.toExploreSourceItems
import io.legado.app.utils.cnCompare
import io.legado.app.utils.flowWithLifecycleAndDatabaseChange
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.getPrefInt
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.putPrefInt
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton

/**
 * 发现界面。
 *
 * 整体 Compose 化：页面作为主界面 HorizontalPager 的一页挂在 MainScreen 里，
 * 顶栏、搜索框、列表与空态全部由 [ExplorePage] 渲染——新版为 [ModernExploreContent]
 * （源名 + 切换下拉 + 圆钮），旧版为 [LegacyExploreContent]
 * （固定标题「发现」 + 三点菜单 + 一行搜索框 + 空态）。
 *
 * 本状态类只留**页内**该做的事：搜索词、排序、分组名、展开态、两个控制器（新版发现的
 * 数据桥 / 分类区的 JS 求值），以及一次性的错误提示。
 *
 * 宿主级能力（进发现列表页、编辑 / 登录 / 搜索书源、图片查看、全部加入书架、
 * 屏蔽规则配置、两个数量选择弹窗、删除书源的二次确认）已随阶段 1 批次 C 迁到
 * [MainActivity] 的 `ExploreMainActions`；两个 ViewModel 也随之抬到宿主作用域。
 *
 * 两个 ViewModel 的所有权都在宿主（见 [MainActivity.exploreViewModel] /
 * [MainActivity.exploreShowViewModel]）：[ExplorePageState] 经宿主取用同一个实例，
 * 页面重建不再清掉已加载的源列表与首屏数据，加书 / 屏蔽规则的结果也不会丢。
 *
 * **11 条 LiveData 到控制器的桥接留在 [initExploreShowBridge]**：控制器是页内对象，
 * 观察统一挂宿主生命周期（[MainActivity] 作为 LifecycleOwner），页面滑出再滑回
 * 不会重复注册，也不必再开一路「宿主 → 页面」的下发。
 */
@Stable
class ExplorePageState(private val host: MainActivity) {

    /** 宿主侧操作（跳转 / 共享弹窗 / VM 任务），由 [MainActivity] 通过 `ExploreMainActions` 提供 */
    private val hostActions get() = host.mainActions.explore

    /** Compose 侧直接读这些快照状态，写入即触发重组 */
    var sourceItems by mutableStateOf<List<BookSourcePart>>(emptyList())

    /** 条目 UI 模型：排序过滤后的结果转一次，列表重组时不再逐项加工 */
    var displayItems by mutableStateOf<List<ExploreSourceItem>>(emptyList())
    var expandedSourceUrl by mutableStateOf<String?>(null)
    var scrollToTopTick by mutableIntStateOf(0)

    /** 搜索框内容。分组筛选复用同一字段（`group:分组名`），与原 `SearchView.setQuery` 口径一致 */
    var searchKey by mutableStateOf("")

    /** 分组名列表：Compose 菜单按状态重组，不能用普通集合 */
    var groupNames by mutableStateOf<List<String>>(emptyList())

    /** 排序方式与方向：两版顶栏都在 Compose 里读写，改了要立刻重组 */
    var sort by mutableStateOf(BookSourceSort.Default)
    var sortAscending by mutableStateOf(true)

    // 发现数据流任务
    private var exploreFlowJob: Job? = null

    /**
     * 待展示的错误信息（分类区 / 内容区求值失败时由控制器回调塞进来）。
     *
     * 取代旧的 `TextDialog("ERROR", …)`：这两处都是「看一眼就好」的单按钮提示，
     * 用 [ExplorePage] 里的 确认弹窗 直接就地渲染，不占宿主的方法。
     */
    var errorMessage by mutableStateOf<String?>(null)

    // ── 新版发现 ──

    /** 是否显示新版发现，随三点菜单切换并持久化 */
    var modernExplore by mutableStateOf(AppConfig.exploreModernPage)
    private var modernExploreInited = false
    var modernExploreSourceUrl by mutableStateOf(AppConfig.modernExploreSourceUrl)

    /** 显示屏蔽进度开关，在 init 块里从偏好回填 */
    var modernShowBlockProgress by mutableStateOf(false)

    /** 新版发现复用发现列表页的 ViewModel：单源 + 分类 + 三布局 + 双向翻页 */
    val modernController by lazy {
        ExploreShowController(
            viewModel = host.exploreShowViewModel,
            actions = modernExploreActions,
            initialArgs = ExploreShowInitArgs(
                exploreName = host.getString(R.string.discovery),
                exploreUrl = "",
                // 布局与列数按书源记忆，与旧版发现列表页共用同一组 key
                layoutMode = host.getPrefInt("${PreferKey.exploreGridMode}_$modernExploreSourceUrl", 0),
                columnGrid = host.getPrefInt("${PreferKey.exploreShowColumn}_$modernExploreSourceUrl", 2),
                columnWaterfall = host.getPrefInt("${PreferKey.exploreShowColumnWaterfall}_$modernExploreSourceUrl", 2),
                showCategoryTab = true,
                preloadMode = 0,
                showBlockProgress = modernShowBlockProgress,
            ),
            scope = host.exploreShowViewModel.viewModelScope,
        )
    }

    val modernExploreActions by lazy {
        ExploreShowActions(
            onBackClick = {},
            onPagePick = { current, onPicked -> hostActions.onPickPage(current, onPicked) },
            onColumnPick = { current, onPicked -> hostActions.onPickColumn(current, onPicked) },
            onAddAllToShelfClick = { hostActions.onAddAllToShelf() },
            onShowBlockRuleClick = { showModernBlockRuleConfig() },
            onShowBookInfo = { book -> hostActions.onShowBookInfo(book) },
            addToShelf = { book -> hostActions.onAddToShelf(book) },
            onShowError = { message -> errorMessage = message },
            onShowPhoto = { url, sourceUrl -> hostActions.onShowPhoto(url, sourceUrl) },
            persistLayoutMode = { host.putPrefInt("${PreferKey.exploreGridMode}_$modernExploreSourceUrl", it) },
            persistColumnGrid = { host.putPrefInt("${PreferKey.exploreShowColumn}_$modernExploreSourceUrl", it) },
            persistColumnWaterfall = {
                host.putPrefInt("${PreferKey.exploreShowColumnWaterfall}_$modernExploreSourceUrl", it)
            },
            persistShowCategoryTab = {},
            persistPreloadMode = {},
            persistShowBlockProgress = {
                host.putPrefBoolean(PreferKey.blockRuleShowProgress, it)
                modernShowBlockProgress = it
            },
        )
    }

    /**
     * 书源分类区的控制器：JS 求值、infoMap 与内联 WebView 都挂在它的作用域上，
     * 作用域改用宿主 [MainActivity] 的 lifecycleScope；WebView 的暂停 / 释放由
     * [onHostPause] / [onHostDestroy] 驱动。
     */
    val kindsController by lazy {
        ExploreKindsController(
            activity = host,
            scope = host.lifecycleScope,
        )
    }

    internal val actions by lazy {
        ExploreSourceActions(
            onToggleExpand = { item ->
                expandedSourceUrl = if (expandedSourceUrl == item.sourceUrl) null else item.sourceUrl
            },
            onMenuAction = ::onSourceMenuAction,
            onOpenExplore = { sourceUrl, title, exploreUrl ->
                hostActions.onOpenExplore(sourceUrl, title, exploreUrl)
            },
            onShowError = { message -> errorMessage = message },
            onShowPhoto = { url, sourceUrl -> hostActions.onShowPhoto(url, sourceUrl) },
        )
    }

    init {
        modernShowBlockProgress = host.getPrefBoolean(PreferKey.blockRuleShowProgress, false)
        initGroupData()
        initBookSourceInvalidation()
        initExploreShowBridge()
        upExploreData()
    }

    /** 新版发现的数据桥接：ViewModel LiveData → Compose 控制器（与发现列表页一致） */
    private fun initExploreShowBridge() {
        host.exploreShowViewModel.booksData.observe(host) { modernController.upData(it) }
        host.exploreShowViewModel.addBooksData.observe(host) { modernController.upDataTop(it) }
        host.exploreShowViewModel.blockRulesRefreshData.observe(host) {
            modernController.refreshAfterBlock(it)
        }
        host.exploreShowViewModel.blockedCountData.observe(host) {
            modernController.onBlockedCountChanged(it)
        }
        host.exploreShowViewModel.exploreKindsData.observe(host) { modernController.onKindsLoaded(it) }
        host.exploreShowViewModel.errorLiveData.observe(host) { modernController.onFooterError(it) }
        host.exploreShowViewModel.errorTopLiveData.observe(host) { modernController.onTopFooterError(it) }
        host.exploreShowViewModel.upAdapterLiveData.observe(host) { modernController.onShelfStateChanged() }
        host.exploreShowViewModel.pageLiveData.observe(host) { modernController.onPageChanged(it) }
        host.exploreShowViewModel.addAllToShelfResult.observe(host) { count ->
            if (count == 0) {
                host.toastOnUi(R.string.all_books_in_shelf)
            } else {
                host.toastOnUi(host.getString(R.string.add_books_success, count))
            }
        }
    }

    /** 搜索框输入：与旧版 `onQueryTextChange` 同口径，逐字刷新书源列表 */
    fun onSearchKeyChanged(key: String) {
        searchKey = key
        upExploreData()
    }

    fun onSortChanged(value: BookSourceSort) {
        sort = value
        upExploreData()
    }

    fun onToggleSortAscending() {
        sortAscending = !sortAscending
        upExploreData()
    }

    /** 点分组：沿用旧版把分组塞进搜索框的做法（`group:分组名`），筛选逻辑不用重写 */
    fun onGroupSelected(name: String) {
        searchKey = "group:$name"
        upExploreData()
    }

    /** 当前生效的分组名：搜索框为 `group:` 前缀时才有值，供分组菜单打勾 */
    fun selectedGroupName(): String? = searchKey.removePrefix("group:").takeIf { searchKey.startsWith("group:") }

    private fun initGroupData() {
        host.lifecycleScope.launch {
            appDb.bookSourceDao.flowExploreGroups()
                .flowWithLifecycleAndDatabaseChange(
                    host.lifecycle,
                    Lifecycle.State.RESUMED,
                    AppDatabase.BOOK_SOURCE_TABLE_NAME,
                )
                .conflate()
                .distinctUntilChanged()
                .collect { groupNames = it }
        }
    }

    /**
     * 订阅书源表的失效事件，真写库时才作废控制器缓存的书源对象（否则改了发现配置只会读到旧对象）。
     *
     * 不能挂在 `upExploreData` 的数据流上：那条流每次回到本页都会重发一次数据
     * （[flowWithLifecycleAndDatabaseChange] 的初始信号会随生命周期重启再发），
     * 在那里作废会递增重建信号、让已展开书源重新求值——`@js:` 书源（如"起点中文网(按钮筛选)"）
     * 于是在"进一次分类再返回"这种与数据无关的往返里重跑分类脚本，重复弹提示 / 重复发请求。
     *
     * 这里用 `emitInitialState = false`：订阅瞬间不补发，只收真实写入；并且**不挂**
     * `repeatOnLifecycle`——编辑书源期间本页处于 STOPPED，若按可见性收起订阅，
     * 保存产生的那次写入会落在订阅之外（Room 的失效流只对比订阅期间的版本号，不补发历史变更），
     * 缓存就再也追不上新数据了。订阅本身只跟踪版本号，不查库，常驻没有额外开销。
     */
    private fun initBookSourceInvalidation() {
        host.lifecycleScope.launch {
            appDb.invalidationTracker
                .createFlow(AppDatabase.BOOK_SOURCE_TABLE_NAME, emitInitialState = false)
                .collect { kindsController.invalidateBookSources() }
        }
    }

    /** 搜索词与分组筛选都取自 [searchKey]，与 Compose 搜索框同一个来源 */
    private fun upExploreData() {
        exploreFlowJob?.cancel()
        val key = searchKey
        exploreFlowJob = host.lifecycleScope.launch {
            when {
                key.isBlank() -> {
                    appDb.bookSourceDao.flowExplore()
                }

                key.startsWith("group:") -> {
                    appDb.bookSourceDao.flowGroupExplore(key.substringAfter("group:"))
                }

                else -> {
                    appDb.bookSourceDao.flowExplore(key)
                }
            }.map { data ->
                // 根据排序方式和排序方向对数据进行排序
                if (sortAscending) {
                    when (sort) {
                        BookSourceSort.Name -> data.sortedWith { o1, o2 ->
                            o1.bookSourceName.cnCompare(o2.bookSourceName)
                        }

                        BookSourceSort.Url -> data.sortedBy { it.bookSourceUrl }
                        BookSourceSort.Update -> data.sortedByDescending { it.lastUpdateTime }
                        BookSourceSort.Respond -> data.sortedBy { it.respondTime }
                        else -> data
                    }
                } else {
                    when (sort) {
                        BookSourceSort.Name -> data.sortedWith { o1, o2 ->
                            o2.bookSourceName.cnCompare(o1.bookSourceName)
                        }

                        BookSourceSort.Url -> data.sortedByDescending { it.bookSourceUrl }
                        BookSourceSort.Update -> data.sortedBy { it.lastUpdateTime }
                        BookSourceSort.Respond -> data.sortedByDescending { it.respondTime }
                        else -> data.reversed()
                    }
                }
            }.flowWithLifecycleAndDatabaseChange(
                host.lifecycle,
                Lifecycle.State.RESUMED,
                AppDatabase.BOOK_SOURCE_TABLE_NAME,
            ).catch {
                AppLog.put("发现界面更新数据出错", it)
            }.conflate().flowOn(IO).collect { data ->
                sourceItems = data
                displayItems = data.toExploreSourceItems()
                // 空态由 Compose 侧渲染（LegacyExploreContent）：列表空且搜索框为空时才出现，
                // 搜索中不显示空态——搜索框里的字还没清掉，列表空着是正常的
                if (modernExplore && !modernExploreInited) {
                    initModernExploreData()
                }
            }
        }
    }

    fun onHostResume() {
        kindsController.resumeWebViews()
        // 旧版列表页可能改过当前源的布局/列数（同一组按源 key），回来时同步进控制器
        if (modernExplore) {
            modernController.applyPerSourceLayout(
                layoutMode = host.getPrefInt("${PreferKey.exploreGridMode}_$modernExploreSourceUrl", 0),
                columnGrid = host.getPrefInt("${PreferKey.exploreShowColumn}_$modernExploreSourceUrl", 2),
                columnWaterfall = host.getPrefInt("${PreferKey.exploreShowColumnWaterfall}_$modernExploreSourceUrl", 2),
            )
        }
    }

    fun onHostPause() {
        // WebView 只暂停不释放，回来时内容还在；infoMap 里标记为待保存的先落盘
        kindsController.pauseWebViews()
    }

    fun onHostDestroy() {
        kindsController.releaseAllWebViews()
        kindsController.saveInfoMaps()
    }

    /** 再次点击"发现"标签：先收起展开项，没有展开项时回到顶部 */
    fun compressExplore() {
        if (expandedSourceUrl != null) {
            expandedSourceUrl = null
        } else {
            scrollToTopTick += 1
        }
    }

    // ── 书源条目动作（由 Compose 侧回调） ──

    fun onSourceMenuAction(item: ExploreSourceItem, action: ExploreSourceMenuAction) {
        // 条目模型只带 url，置顶 / 删除 / 搜索要拿完整的 BookSourcePart，从当前列表里反查
        val source = sourceItems.firstOrNull { it.bookSourceUrl == item.sourceUrl }
        when (action) {
            ExploreSourceMenuAction.Edit -> hostActions.onEditSource(item.sourceUrl)
            // 置顶是纯 ViewModel 操作，不碰宿主能力，留在页面
            ExploreSourceMenuAction.ToTop -> source?.let { host.exploreViewModel.topSource(it) }
            ExploreSourceMenuAction.Query -> source?.let { hostActions.onShowKindQuery(it) }
            ExploreSourceMenuAction.Login -> hostActions.onLogin(item.sourceUrl)
            ExploreSourceMenuAction.Search -> source?.let { hostActions.onSearchBook(it) }
            // 已展开行的"刷新"由 Compose 侧就地转成重新求值，不会走到这里
            ExploreSourceMenuAction.Refresh -> Unit
            ExploreSourceMenuAction.Delete -> source?.let { hostActions.onDeleteSource(it) }
        }
    }

    // ── 新版发现 ──

    /** 首次进入新版模式时选中上次的书源并加载数据；源列表未就绪时不置位，等数据流再触发 */
    fun initModernExploreData() {
        val source = sourceItems.firstOrNull { it.bookSourceUrl == modernExploreSourceUrl }
            ?: sourceItems.firstOrNull()
            ?: return
        modernExploreInited = true
        selectModernExploreSource(source)
    }

    /** 切换新版发现的书源：复位列表状态后经 ViewModel 重新加载分类与首屏 */
    fun selectModernExploreSource(source: BookSourcePart) {
        modernExploreSourceUrl = source.bookSourceUrl
        AppConfig.modernExploreSourceUrl = source.bookSourceUrl
        modernController.resetForNewSource()
        // 布局与列数按源记忆：切源后同步为新源的值
        modernController.applyPerSourceLayout(
            layoutMode = host.getPrefInt("${PreferKey.exploreGridMode}_${source.bookSourceUrl}", 0),
            columnGrid = host.getPrefInt("${PreferKey.exploreShowColumn}_${source.bookSourceUrl}", 2),
            columnWaterfall = host.getPrefInt("${PreferKey.exploreShowColumnWaterfall}_${source.bookSourceUrl}", 2),
        )
        host.exploreShowViewModel.initData(source.bookSourceUrl, null)
    }

    /**
     * 新版发现三点菜单的「刷新」：清掉书源的发现分类缓存 → 分类区按新分类重建 → 复位并重拉当前分类。
     *
     * 顺序不能调换：`exploreKinds()` 有进程内 + ACache 两级缓存，且 ViewModel 与分类区
     * 共用同一份；先发重建信号（分类区会立刻求值）再清缓存，分类区拿到的仍是旧分类。
     * 内容区的复位重拉交给 [ExploreShowController.refreshCurrent]：
     * 只调 ViewModel 重拉而不复位，回填的数据会被 upData 的增量合并当成"无新增"丢掉。
     */
    fun refreshModernExploreSource() {
        val sourceUrl = modernExploreSourceUrl
        host.lifecycleScope.launch {
            if (!sourceUrl.isNullOrBlank()) {
                kindsController.clearKindsCache(sourceUrl)
                kindsController.requestRefresh(sourceUrl)
            }
            modernController.refreshCurrent()
        }
    }

    /** 新版发现当前选中源的书源地址；未选中或为空时返回 null */
    fun currentModernSourceUrl(): String? = modernExploreSourceUrl?.takeIf { it.isNotBlank() }

    /**
     * 新版发现当前选中源的完整书源。
     *
     * 列表条目模型只带 url，而编辑书源 / 搜索书籍需要完整的 [BookSourcePart]，
     * 因此从当前源列表里按 url 反查（与旧版长按菜单 `onSourceMenuAction` 的做法一致）。
     */
    fun currentModernSource(): BookSourcePart? = sourceItems.firstOrNull { it.bookSourceUrl == modernExploreSourceUrl }

    fun applyModernExplore(value: Boolean) {
        modernExplore = value
        AppConfig.exploreModernPage = value
        if (value) {
            // 切回新版时按当前源重读布局记忆：旧版列表页期间的修改要同步进来
            modernController.applyPerSourceLayout(
                layoutMode = host.getPrefInt("${PreferKey.exploreGridMode}_$modernExploreSourceUrl", 0),
                columnGrid = host.getPrefInt("${PreferKey.exploreShowColumn}_$modernExploreSourceUrl", 2),
                columnWaterfall = host.getPrefInt("${PreferKey.exploreShowColumnWaterfall}_$modernExploreSourceUrl", 2),
            )
            if (!modernExploreInited) {
                // 数据流处于 RESUMED 不会重发，就地初始化
                initModernExploreData()
            }
        }
    }

    /**
     * 新版发现的屏蔽规则配置。
     *
     * 弹窗本体由宿主拉起（它要读宿主持有的 `ExploreShowViewModel` 的当前源与全量书目）；
     * 「显示屏蔽进度」这个开关要落到页内——控制器的 `updateShowBlockProgress` 决定
     * 加载条画不画，偏好写入也跟当前源无关，所以回调交回页面。
     */
    fun showModernBlockRuleConfig() {
        hostActions.onShowBlockRule { showProgress ->
            modernExploreActions.persistShowBlockProgress(showProgress)
            modernController.updateShowBlockProgress(showProgress)
        }
    }
}

@Composable
fun ExplorePage(
    state: ExplorePageState,
    navState: MainNavState,
) {
    val host: MainHost = LocalMainHost.current
    // 重复点底栏「发现」：收起展开项，没有展开项时回顶。
    // 首次组合时 tick 为 0，靠守卫挡掉
    LaunchedEffect(navState.exploreCompressTick) {
        if (navState.exploreCompressTick > 0) state.compressExplore()
    }
    if (state.modernExplore) {
        ModernExploreContent(
            controller = state.modernController,
            actions = state.modernExploreActions,
            kindsController = state.kindsController,
            sources = state.sourceItems,
            selectedSourceUrl = state.modernExploreSourceUrl,
            onSelectSource = state::selectModernExploreSource,
            onSwitchLegacy = { state.applyModernExplore(false) },
            showBlockProgress = state.modernShowBlockProgress,
            onRefreshSource = state::refreshModernExploreSource,
            onLogin = { state.currentModernSourceUrl()?.let(host.mainActions.explore.onLogin) },
            onEditSource = { state.currentModernSourceUrl()?.let(host.mainActions.explore.onEditSource) },
            onSearchSource = { state.currentModernSource()?.let(host.mainActions.explore.onSearchBook) },
        )
    } else {
        LegacyExploreContent(
            sourceItems = state.displayItems,
            searchKey = state.searchKey,
            onSearchChange = state::onSearchKeyChanged,
            sort = state.sort,
            sortAscending = state.sortAscending,
            groupNames = state.groupNames,
            selectedGroup = state.selectedGroupName(),
            onSortChange = state::onSortChanged,
            onToggleSortAscending = state::onToggleSortAscending,
            onGroupSelect = state::onGroupSelected,
            onSwitchModern = { state.applyModernExplore(true) },
            expandedSourceUrl = state.expandedSourceUrl,
            scrollToTopTick = state.scrollToTopTick,
            controller = state.kindsController,
            actions = state.actions,
        )
    }
    // 求值失败的单按钮提示（旧版是宿主弹出的 TextDialog("ERROR", …)）
    state.errorMessage?.let { message ->
                AlertDialog(
            onDismissRequest = { state.errorMessage = null },
            title = { Text(text = stringResource(R.string.error)) },
            text = { Text(text = message) },
            confirmButton = {
                TextButton(onClick = { state.errorMessage = null }) {
                    Text(text = stringResource(R.string.confirm))
                }
            },
        )
    }
}
