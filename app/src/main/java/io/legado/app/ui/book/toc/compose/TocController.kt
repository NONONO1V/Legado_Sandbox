package io.legado.app.ui.book.toc.compose

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.setValue
import io.legado.app.R
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.Bookmark
import io.legado.app.help.book.BookHelp
import io.legado.app.help.book.ContentProcessor
import io.legado.app.help.book.isLocal
import io.legado.app.help.book.isLocalTxt
import io.legado.app.help.book.isNotShelf
import io.legado.app.help.book.isVideo
import io.legado.app.help.book.readSimulating
import io.legado.app.help.book.simulatedTotalChapterNum
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.book.toc.TocVolumeStateStore
import io.legado.app.ui.book.toc.TocViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers.Default
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import splitties.init.appCtx

/**
 * 目录页菜单的动态可见性 / 勾选态。
 *
 * 对应原 View 版 `onMenuOpened` 里那三组 `setGroupVisible` + 8 个 `isChecked`：
 * 展开菜单前必须按当前 book / 当前 tab / 配置重算一遍，否则残留上次的可见性。
 * Compose 侧由 Controller 在菜单展开前 [refreshMenu] 刷新，Screen 直接读。
 */
data class TocMenuState(
    /** 本地 txt 书：决定 `group_text`（目录规则 / 拆分长章节）是否可见 */
    val isLocalTxt: Boolean = false,
    val splitLongChapterChecked: Boolean = true,
    val useReplaceChecked: Boolean = false,
    val countWordsChecked: Boolean = false,
    val collapseVolumeChecked: Boolean = false,
    /** 当前目录是否存在可折叠的卷——「全部展开 / 全部折叠」两项只在这时有意义 */
    val hasVolumes: Boolean = false,
    val showFullChapterNameChecked: Boolean = false,
    val searchChapterNameChecked: Boolean = true,
    val searchBookTextChecked: Boolean = true,
    val searchContentChecked: Boolean = true,
)

/**
 * 目录页状态持有者。
 *
 * 收拢 View 版 `TocActivity`（菜单）与 `ChapterListFragment` / `BookmarkFragment`
 * （列表数据、卷折叠、缓存图标、底栏文案）里的 UI 状态与数据副作用。
 *
 * **ViewModel（154 行）只保留数据部分**：`bookData` / `searchKey` / 三个搜索开关 /
 * `initBook` / `upBookTocRule` / `reverseToc` / `saveBookmark(Md)`；原本给 Fragment
 * 反向注册用的 `chapterListCallBack` / `bookMarkCallBack` 两个回调桩连同两个接口一起删掉
 * ——Compose 侧由本类直接持有状态，不需要回调。
 *
 * **卷折叠状态在本类**（[collapsedVolumes]），按书持久化到 [TocVolumeStateStore]：
 * 旋转、退出重进、进程被杀后都按上次的结果还原。逐个卷存布尔值而不是只存折叠集合，
 * 是为了区分「用户全部展开」与「从无记录」——细节见 [TocVolumeStateStore] 的注释。
 * **持久化只针对在架书籍**：不在架的书按默认策略走，不读不写；书被删除
 * （含「移出书架」）时各删除入口同步清掉记录，目录页打开不在架的书也会自净清一次。
 * 分卷结构变化（换源 / 目录重建 / 追更加卷）时按默认策略补齐，规则见 [restoreCollapsedVolumes]。
 *
 * @param scope 数据查询协程的作用域（宿主 viewModelScope）
 */
class TocController(
    private val viewModel: TocViewModel,
    private val actions: TocActions,
    private val scope: CoroutineScope,
) {
    // ── 书籍 ──

    var book by mutableStateOf<Book?>(null)
        private set

    /**
     * 当前章节下标。
     *
     * 旧版在每次 `upChapterList` 开头从 book 同步一次——目录反转等操作会改
     * `book.durChapterIndex`，漏了同步则列表刷新后高亮会指向旧位置。
     */
    var durChapterIndex by mutableStateOf(0)
        private set

    // ── 章节列表 ──

    /** 当前查询结果（**未**应用卷折叠过滤） */
    var chapters by mutableStateOf<List<BookChapter>>(emptyList())
        private set

    /**
     * 最近一次**全量**（搜索词为空）查询结果。
     *
     * 与旧 `ChapterListFragment.chapterList` 完全同口径：只有全量分支才赋值，
     * 搜索态保留上次全量结果——`openChapter` 反查当前卷靠的就是它。
     */
    var fullChapters by mutableStateOf<List<BookChapter>>(emptyList())
        private set

    /**
     * 当前折叠的卷（元素是卷的章节索引 `BookChapter.index`）。
     *
     * 在架书籍持久化在 [TocVolumeStateStore]，按 `bookUrl` 存；由 [restoreCollapsedVolumes] 还原、
     * [toggleVolume] / [setAllVolumesCollapsed] 变更并立即写回。不在架的书籍只按默认策略
     * 算当次状态，不落记录；书被删除时记录随之清除。
     */
    var collapsedVolumes by mutableStateOf<Set<Int>>(emptySet())
        private set

    /**
     * 章节「重新查询」请求令牌：开关（替换规则 / 折叠卷名）切换时递增，
     * pane 用 `LaunchedEffect(book, searchKey, chaptersReloadToken)` 触发重查。
     *
     * **注意**：查询函数内部**不能**递增它——那会让监听它的 `LaunchedEffect`
     * 立刻重启，形成「查询 → 令牌变化 → 再查询」的死循环。它只由开关切换递增。
     */
    var chaptersReloadToken by mutableStateOf(0)
        private set

    /** 已缓存章节文件名集合（`BookHelp.getChapterFiles` 一次扫描 + `SAVE_CONTENT` 增量） */
    val cacheFileNames = mutableStateSetOf<String>()

    /**
     * 章节标题 → 显示标题（应用了替换规则）。
     *
     * 旧 `ChapterListAdapter` 用 `ConcurrentHashMap` + 后台 `Coroutine.async` 逐项算、
     * 批量 `notifyItemRangeChanged` 防闪烁；Compose 侧换成可观察的 snapshot map，
     * 后台填充即自动重组，列表项读不到就退回原 title（见 [getDisplayTitle]）。
     */
    val displayTitles = mutableStateMapOf<String, String>()

    // ── 书签列表 ──

    var bookmarks by mutableStateOf<List<Bookmark>>(emptyList())
        private set

    /** 书签数据版本号：三个搜索范围开关切换时递增 */
    var bookmarksVersion by mutableStateOf(0)
        private set

    // ── 搜索 / 菜单 ──

    /**
     * 搜索词：全局一份（与旧 `TocViewModel.searchKey` 同口径）。
     *
     * 与旧版唯一的**故意不同**：切 tab 后按当前 tab **重新查询**——旧版是切 tab 不重查，
     * 于是「搜索框里留着关键词、另一 tab 却显示未过滤数据」。
     */
    var searchKey by mutableStateOf("")
        private set

    var menuState by mutableStateOf(TocMenuState())
        private set

    // ── 底栏 ──

    /** 底栏「当前章节」文案（含卷名 · 章节名 · 进度三种拼法，见 [updateCurrentChapterInfo]） */
    var currentChapterInfo by mutableStateOf("")
        private set

    /** 渐进加载提示（旧 `tv_toc_loading`）是否可见 */
    var tocLoadingVisible by mutableStateOf(false)
        private set

    // ── 列表绘制辅助（原 Adapter 逻辑平移）──

    private var displayTitleJob: Job? = null
    private var cacheScanJob: Job? = null

    /** 章节是否已缓存：本地书 / 卷恒视为已缓存（旧 `convert` 同口径） */
    fun isChapterCached(chapter: BookChapter): Boolean {
        val book = book ?: return false
        return book.isLocal || chapter.isVolume || cacheFileNames.contains(chapter.getFileName())
    }

    /** 顺序取显示标题，没算出来就先显示原标题（不等后台） */
    fun getDisplayTitle(chapter: BookChapter): String = displayTitles[chapter.title] ?: chapter.title

    /** 当前章是否落在该卷内（旧 `isCurrentVolume`） */
    fun isCurrentVolume(volumeIndex: Int): Boolean {
        var inVolume = false
        for (item in fullChapters) {
            if (item.isVolume) {
                inVolume = item.index == volumeIndex
            }
            if (item.index == durChapterIndex) {
                return inVolume
            }
        }
        return false
    }

    /** 该卷下是否还有章节（旧 `volumeHasChapters`，决定要不要画折叠箭头） */
    fun volumeHasChapters(volumeIndex: Int): Boolean {
        var found = false
        for (item in fullChapters) {
            if (item.index == volumeIndex) {
                found = true
                continue
            }
            if (found) {
                if (item.isVolume) return false
                return true
            }
        }
        return false
    }

    /**
     * **默认**折叠集合：开了「折叠卷名」时，所有「是卷且下一项非卷」的卷默认折叠，
     * 但当前章所在卷不折叠（旧 `resetCollapsedVolumes` + `autoExpandVolumeForChapter`）。
     *
     * 注意它只是「没有记录时的初值 / 新出现卷的初值」，**不再**每次刷新都覆盖用户状态：
     * 旧实现每轮 `setChapterItems(applyCollapse = true)` 都重置一遍，手动展开的卷刷新后
     * 会弹回折叠；现在改为 [restoreCollapsedVolumes] 优先取持久化记录。
     * 只有切「折叠卷名」开关（[toggleCollapseVolume]）才按本策略整体重算。
     */
    fun initialCollapsedVolumes(): Set<Int> {
        if (!AppConfig.tocCollapseVolumeName) return emptySet()
        val items = fullChapters
        val collapsed = HashSet<Int>()
        items.forEachIndexed { index, item ->
            if (item.isVolume && index < items.lastIndex && !items[index + 1].isVolume) {
                collapsed.add(item.index)
            }
        }
        var volumeIndex = -1
        for (item in items) {
            if (item.isVolume) {
                volumeIndex = item.index
            }
            if (item.index == durChapterIndex) {
                break
            }
        }
        if (volumeIndex >= 0) {
            collapsed.remove(volumeIndex)
        }
        return collapsed
    }

    // ── 卷折叠状态（持久化）──

    /**
     * 当前目录里**可折叠**的卷（卷下有章节、条目上会画折叠箭头的那些）。
     *
     * 判定与 `ChapterListPane` 里 `volumesWithChapters` 完全同口径，这样记录里不会
     * 出现「不可折叠的卷」这种永远点不到的垃圾项。一次遍历 O(n)，与 `volumeHasChapters`
     * 的逐个 O(n) 扫描等价但只扫一遍。
     */
    fun currentVolumeIndexes(): List<Int> {
        val result = ArrayList<Int>()
        var pending: Int? = null
        for (item in fullChapters) {
            if (item.isVolume) {
                pending = item.index
                continue
            }
            if (pending != null) {
                result.add(pending)
                pending = null
            }
        }
        return result
    }

    /**
     * 还原折叠状态：优先用持久化记录，缺失或结构变化时按默认策略补齐。
     *
     * 三种情况：
     * - **无记录**（这本书第一次打开）→ 全按 [initialCollapsedVolumes] 的默认策略，
     *   并立刻落一条记录——这样「用户随后把所有卷都展开」有记录可覆盖，
     *   不会被下次加载当成「从无记录」再折叠一遍；
     * - **有记录** → 逐卷取记录值；记录里没有的卷（追更加卷 / 换源重建）按默认策略补；
     * - **记录里有、当前目录里没有** → 卷已消失，忽略；卷集合与记录不一致时整表重写一次，
     *   顺手把过期项清掉、把新卷的判定固化下来。
     *
     * **只对在架书籍读写记录**（`Book.isNotShelf` 为 false）：不在架的书（书源直达 /
     * 发现页临时打开）折叠状态是当次的，按默认策略走即可，不读也不写——否则按
     * `bookUrl` 累积的存储会混进一堆再也不会打开的临时书记录。不在架时顺手把旧记录
     * 删掉：书被移出书架（删除）的那一刻各删除入口已清过一次，这里是自净兜底
     * （换源前遗留 / 手改数据等非常规路径），正常情况下清到的是空。
     *
     * 只在**全量**章节加载完成后调用（见 [loadChapters] 的 `key.isBlank()` 分支）：
     * 搜索态本来就不折叠，且搜索结果里的卷是残缺的，拿它校正会误删记录。
     */
    fun restoreCollapsedVolumes() {
        val bookUrl = book?.bookUrl ?: return
        if (fullChapters.isEmpty()) return
        val volumeIndexes = currentVolumeIndexes()
        if (volumeIndexes.isEmpty()) {
            // 这本书没有分卷（或换源后从分卷书变成单本）：状态置空即可，
            // 记录留着不影响——下次真出现分卷时会按「无记录卷」走默认策略
            collapsedVolumes = emptySet()
            return
        }
        val inBookshelf = book?.isNotShelf == false
        if (!inBookshelf) {
            // 不在架：记录不属于这本书，删掉自净；折叠状态按默认策略算当次值
            TocVolumeStateStore.clear(bookUrl)
            collapsedVolumes = initialCollapsedVolumes()
            return
        }
        val stored = TocVolumeStateStore.load(bookUrl)
        val defaults = initialCollapsedVolumes()
        if (stored == null) {
            collapsedVolumes = defaults
            persistCollapsedVolumes()
            return
        }
        val states = volumeIndexes.associateWith { stored[it] ?: (it in defaults) }
        collapsedVolumes = states.filterValues { it }.keys
        // 只在出现「记录里没有的卷」时补写，并把新卷的初值固化下来；
        // **不删**记录里已不存在的卷——渐进加载时卷是分批到达的，中途清理会把
        // 后续批次才出现的卷的记录删掉，回头它们就变默认值了。
        if (!stored.keys.containsAll(states.keys)) {
            TocVolumeStateStore.save(bookUrl, stored + states)
        }
    }

    /** 点卷头：展开/折叠单个卷，并立即写回 */
    fun toggleVolume(volumeIndex: Int) {
        collapsedVolumes = if (volumeIndex in collapsedVolumes) {
            collapsedVolumes - volumeIndex
        } else {
            collapsedVolumes + volumeIndex
        }
        persistCollapsedVolumes()
    }

    /**
     * 批量操作：全部展开 / 全部折叠。
     *
     * 与逐个 [toggleVolume] 写同一份完整卷表，所以「先全部展开、再单独折叠某一个卷」
     * 不会互相覆盖。没有可折叠的卷时直接返回，不写空记录。
     */
    fun setAllVolumesCollapsed(collapsed: Boolean) {
        val volumeIndexes = currentVolumeIndexes()
        if (volumeIndexes.isEmpty()) return
        collapsedVolumes = if (collapsed) volumeIndexes.toSet() else emptySet()
        persistCollapsedVolumes()
    }

    /**
     * 把当前折叠状态按**当前目录的卷集合**整表写回。
     *
     * 用户操作时看到的卷就是这批，所以以它为准覆盖：没见过的卷（渐进加载还没到货）
     * 不写记录，等它们出现时按默认值补（见 [restoreCollapsedVolumes]）。
     * 卷集合为空时直接返回——不能写空表，那等于说「这本书所有卷都展开」。
     *
     * **只写在架书籍**：不在架时折叠是按默认策略算的当次状态，写进按书累积的存储
     * 没有意义（那本书下次打开多半还是不在架），详见 [restoreCollapsedVolumes]。
     */
    private fun persistCollapsedVolumes() {
        val book = book ?: return
        if (book.isNotShelf) return
        val bookUrl = book.bookUrl
        val volumeIndexes = currentVolumeIndexes()
        if (volumeIndexes.isEmpty()) return
        val states = volumeIndexes.associateWith { it in collapsedVolumes }
        TocVolumeStateStore.save(bookUrl, states)
    }

    /** 搜索态不做折叠，直接显示查询结果（旧 `applyCollapse = searchKey.isNullOrBlank()`） */
    fun visibleChapters(collapsedVolumes: Set<Int>): List<BookChapter> {
        if (searchKey.isNotBlank() || collapsedVolumes.isEmpty()) return chapters
        val filtered = ArrayList<BookChapter>(chapters.size)
        var skipUntilNextVolume = false
        for (item in chapters) {
            if (item.isVolume) {
                skipUntilNextVolume = item.index in collapsedVolumes
                filtered.add(item)
            } else if (!skipUntilNextVolume) {
                filtered.add(item)
            }
        }
        return filtered
    }

    // ── 数据加载 ──

    /**
     * 查询章节（对应旧 `upChapterList`）。
     *
     * `end` 的两个分支原样保留：渐进加载中的网络书取 `Int.MAX_VALUE`（已加载多少显示多少），
     * 否则按 `simulatedTotalChapterNum() - 1` 截断（模拟阅读 / 本地书不用全量）。
     */
    suspend fun loadChapters(key: String) {
        val book = book ?: return
        durChapterIndex = book.durChapterIndex
        val isPartialLoadingBook = AppConfig.isTocPartialLoad &&
            !book.isLocal &&
            !book.readSimulating()
        val end = if (isPartialLoadingBook) {
            Int.MAX_VALUE
        } else {
            book.simulatedTotalChapterNum() - 1
        }
        AppLog.putReaderDebug(
            "[TOC] loadChapters: bookUrl=${viewModel.bookUrl}, " +
                "totalChapterNum=${book.totalChapterNum}, end=$end",
        )
        val result = withContext(IO) {
            if (key.isBlank()) {
                appDb.bookChapterDao.getChapterList(viewModel.bookUrl, 0, end)
            } else {
                appDb.bookChapterDao.search(viewModel.bookUrl, key, 0, end)
            }
        }
        chapters = result
        if (key.isBlank()) {
            fullChapters = result
            // 目录（重新）加载完才还原折叠：这时卷集合才是完整的，能判断出
            // 记录里的卷是否还存在、新出现的卷该用默认值还是记录值。
            // 放在 fullChapters 赋值之后、pane 的 LaunchedEffect 之前，滚动落点才按新集合算。
            restoreCollapsedVolumes()
            updateCurrentChapterInfo()
            loadCacheFiles()
        } else {
            upCurrentChapterInfo(result)
        }
        // 不要在这里自增 chaptersReloadToken——pane 的 LaunchedEffect 正在监听它，
        // 自增会把刚结束的 effect 立刻重启成新一轮查询（死循环）
        fillDisplayTitles(startIndex = 0)
    }

    /** 扫描已缓存章节文件名（旧 `initCacheFileNames`，只在全量刷新时跑一次） */
    private fun loadCacheFiles() {
        val book = book ?: return
        cacheScanJob?.cancel()
        cacheScanJob = scope.launch {
            val fileNames = withContext(IO) { BookHelp.getChapterFiles(book) }
            synchronized(cacheFileNames) {
                cacheFileNames.clear()
                cacheFileNames.addAll(fileNames)
            }
        }
    }

    /** 章节内容保存完成（旧 `SAVE_CONTENT` 事件）：增量登记缓存文件名 */
    fun onContentSaved(book: Book, chapter: BookChapter) {
        if (book.bookUrl != viewModel.bookUrl) return
        cacheFileNames.add(chapter.getFileName())
    }

    /**
     * 后台增量填充 [displayTitles]（对应旧 `upDisplayTitles`）。
     *
     * 旧版从 `startIndex` 起**同时向两侧**扫（先可见区域、再往两头），这里同口径：
     * 正序与倒序各起一个子协程，每批 64 项 `yield()` 一次让出，避免大目录长时间占满
     * Default 线程。写入 snapshot map 会触发重组，但同帧多次写入只重组一次。
     */
    fun fillDisplayTitles(startIndex: Int) {
        displayTitleJob?.cancel()
        displayTitleJob = scope.launch {
            val book = book ?: return@launch
            val items = chapters
            if (items.isEmpty()) return@launch
            val replaceRules = withContext(IO) {
                ContentProcessor.get(book.name, book.origin).getTitleReplaceRules()
            }
            val replaceBook = book.toReplaceBook()
            val useReplace = AppConfig.tocUiUseReplace && book.getUseReplaceRule()
            suspend fun fill(range: IntProgression) {
                var count = 0
                for (i in range) {
                    val item = items.getOrNull(i) ?: continue
                    if (!displayTitles.containsKey(item.title)) {
                        displayTitles[item.title] =
                            item.getDisplayTitle(replaceRules, useReplace, replaceBook = replaceBook)
                        // 每 64 项让出一次，避免大目录长时间占满 Default 线程
                        if (++count % 64 == 0) yield()
                    }
                }
            }
            withContext(Default) {
                launch { fill(startIndex until items.size) }
                launch { fill(startIndex downTo 0) }
            }
        }
    }

    /** 切换「使用替换规则」：清空缓存后重查（对应旧 `menu_use_replace` 分支） */
    fun toggleUseReplace() {
        AppConfig.tocUiUseReplace = !AppConfig.tocUiUseReplace
        displayTitles.clear()
        refreshMenu()
        chaptersReloadToken++
    }

    /** 切换「显示字数」：只影响条目绘制，无需重查 */
    fun toggleCountWords() {
        AppConfig.tocCountWords = !AppConfig.tocCountWords
        refreshMenu()
    }

    /**
     * 切换「折叠卷名」。
     *
     * 这是**批量语义**：按新配置整体重算一遍默认折叠集合，并立即落盘覆盖上一次的
     * 逐卷记录。不覆盖的话，持久化记录会把手动调过的状态一直粘住，开关看着点了没反应。
     */
    fun toggleCollapseVolume() {
        AppConfig.tocCollapseVolumeName = !AppConfig.tocCollapseVolumeName
        refreshMenu()
        collapsedVolumes = initialCollapsedVolumes()
        persistCollapsedVolumes()
        chaptersReloadToken++
    }

    /** 切换「显示完整章节名」：只影响条目绘制 */
    fun toggleShowFullChapterName() {
        AppConfig.tocShowFullChapterName = !AppConfig.tocShowFullChapterName
        refreshMenu()
    }

    /** 搜索词变化：写回 ViewModel（旧 `onQueryTextChange` 只赋值，查询由 pane 的 effect 触发） */
    fun updateSearchKey(key: String) {
        searchKey = key
        viewModel.searchKey = key
    }

    /**
     * 书签查询（对应旧 `upBookmark`）。
     *
     * 四个分支由三个搜索范围开关组合而成，全关时退回「按书全量」——与旧 `when` 完全一致。
     * flow 常驻收集（Room flow 不结束），故本函数是 suspend 且由 pane 的 `LaunchedEffect` 调用。
     */
    suspend fun loadBookmarks(key: String) {
        val book = book ?: return
        val flow = if (key.isBlank()) {
            appDb.bookmarkDao.flowByBook(book.name, book.author)
        } else {
            val hasChapter = viewModel.searchChapterName
            val hasBookText = viewModel.searchBookText
            val hasContent = viewModel.searchContent
            when {
                hasChapter && hasBookText && hasContent ->
                    appDb.bookmarkDao.flowSearch(book.name, book.author, key)

                hasChapter -> appDb.bookmarkDao.flowSearchChapter(book.name, book.author, key)
                hasBookText -> appDb.bookmarkDao.flowSearchBookText(book.name, book.author, key)
                hasContent -> appDb.bookmarkDao.flowSearchContent(book.name, book.author, key)
                else -> appDb.bookmarkDao.flowByBook(book.name, book.author)
            }
        }
        flow.catch {
            AppLog.put("目录界面获取书签数据失败\n${it.localizedMessage}", it)
            emit(emptyList())
        }.flowOn(IO).collect {
            bookmarks = it
        }
    }

    fun updateSearchChapterName(checked: Boolean) {
        viewModel.searchChapterName = checked
        refreshMenu()
        bookmarksVersion++
    }

    fun updateSearchBookText(checked: Boolean) {
        viewModel.searchBookText = checked
        refreshMenu()
        bookmarksVersion++
    }

    fun updateSearchContent(checked: Boolean) {
        viewModel.searchContent = checked
        refreshMenu()
        bookmarksVersion++
    }

    // ── 底栏文案 ──

    /**
     * 全量刷新后的底栏文案（旧 `updateCurrentChapterInfo`）：
     * 带卷名 → `卷名·章节名·(进度)`；章节名与卷名同名 → `卷名·(进度)`；
     * 查不到（章节列表空 / 当前章不在列表 / 不在任何卷内）→ `章节名(进度)`。
     */
    private fun updateCurrentChapterInfo() {
        val book = book ?: return
        val chapters = fullChapters
        val fallback = appCtx.getString(
            R.string.toc_s,
            "${book.durChapterTitle}(${book.durChapterIndex + 1}/${book.simulatedTotalChapterNum()})",
        )
        if (chapters.isEmpty()) {
            currentChapterInfo = fallback
            return
        }
        val chapterPosition = chapters.indexOfFirst { it.index == book.durChapterIndex }
        if (chapterPosition < 0) {
            currentChapterInfo = fallback
            return
        }
        val volumes = chapters.withIndex().filter { it.value.isVolume }
        val currentVolume = volumes.lastOrNull { it.index <= chapterPosition }
        if (currentVolume == null) {
            currentChapterInfo = fallback
            return
        }
        // 旧版这里还算了「卷内序号」和「本卷章节数」，但拼串分支用不到（死代码），
        // 迁移时直接删掉，不保留无用计算
        val volumeTitle = currentVolume.value.title
        val totalProgress = "${book.durChapterIndex + 1}/${book.simulatedTotalChapterNum()}"
        val chapterTitle = book.durChapterTitle
        currentChapterInfo = if (chapterTitle == currentVolume.value.title) {
            "$volumeTitle·$totalProgress"
        } else {
            "$volumeTitle·$chapterTitle·$totalProgress"
        }
    }

    /** 搜索态的底栏文案（旧 `upCurrentChapterInfo`）：章节名(进度)，总数按渐进加载口径取 */
    private fun upCurrentChapterInfo(chapters: List<BookChapter>) {
        val book = book ?: return
        val title = book.durChapterTitle
            ?.takeIf { it.isNotBlank() }
            ?: chapters.getOrNull(book.durChapterIndex)?.title
            ?: chapters.firstOrNull()?.title
            ?: appCtx.getString(R.string.loading)
        val total = if (AppConfig.isTocPartialLoad && !book.isLocal && !book.readSimulating()) {
            chapters.size.takeIf { it > 0 } ?: book.simulatedTotalChapterNum()
        } else {
            book.simulatedTotalChapterNum()
        }
        currentChapterInfo = "$title(${book.durChapterIndex + 1}/$total)"
    }

    // ── 菜单（展开前刷新）──

    /** 菜单展开前刷新动态可见性 / 勾选态（对应原 `onMenuOpened`） */
    fun refreshMenu() {
        menuState = TocMenuState(
            isLocalTxt = book?.isLocalTxt ?: false,
            splitLongChapterChecked = book?.getSplitLongChapter() ?: true,
            useReplaceChecked = AppConfig.tocUiUseReplace,
            countWordsChecked = AppConfig.tocCountWords,
            collapseVolumeChecked = AppConfig.tocCollapseVolumeName,
            hasVolumes = currentVolumeIndexes().isNotEmpty(),
            showFullChapterNameChecked = AppConfig.tocShowFullChapterName,
            searchChapterNameChecked = viewModel.searchChapterName,
            searchBookTextChecked = viewModel.searchBookText,
            searchContentChecked = viewModel.searchContent,
        )
    }

    // ── LiveData 桥接入口（宿主 observe 后调用）──

    fun onBookLoaded(book: Book) {
        this.book = book
        durChapterIndex = book.durChapterIndex
        refreshMenu()
    }

    /** 渐进加载中：显示提示并刷新一次列表（旧 `TOC_PARTIAL_LOADED`） */
    fun onTocPartialLoaded(bookUrl: String) {
        if (viewModel.bookUrl != bookUrl) return
        tocLoadingVisible = true
        chaptersReloadToken++
    }

    /** 渐进加载完成：隐藏提示（旧 `TOC_LOAD_COMPLETE`） */
    fun onTocLoadComplete(bookUrl: String) {
        if (viewModel.bookUrl != bookUrl) return
        tocLoadingVisible = false
    }

    // ── 跳章（原 `ChapterListFragment.openChapter` 原样搬迁）──

    /**
     * 点击章节。
     *
     * ⚠️ 视频书分支里那段「按 [fullChapters] 反查当前卷下标与卷内序号」是**原样搬迁**的：
     * 它在列表被搜索/折叠过滤后仍按全量列表算卷内序号，看着别扭但正是旧行为——
     * 视频页靠 `durVolumeIndex` / `chapterInVolumeIndex` 定位，改错就是静默跳错卷。
     */
    fun openChapter(bookChapter: BookChapter) {
        val book = book ?: return
        if (book.isVideo) {
            val volumes = arrayListOf<BookChapter>()
            fullChapters.forEach { chapter ->
                if (chapter.isVolume) {
                    volumes.add(chapter)
                }
            }
            var chapterInVolumeIndex = 0
            var durVolumeIndex = 0
            val chapters = fullChapters
            val chapterPosition = chapters.indexOfFirst { it.index == bookChapter.index }
            if (volumes.isNotEmpty() && chapterPosition >= 0) {
                for ((index, volume) in volumes.withIndex()) {
                    val volumePosition =
                        chapters.indexOfFirst { it.isVolume && it.index == volume.index }
                    if (volumePosition < 0 || volumePosition > chapterPosition) {
                        continue
                    }
                    val nextVolumePosition = volumes.getOrNull(index + 1)
                        ?.let { nextVolume ->
                            chapters.indexOfFirst {
                                it.isVolume && it.index == nextVolume.index
                            }
                        }
                        ?.takeIf { it > volumePosition }
                        ?: chapters.size
                    if (chapterPosition < nextVolumePosition) {
                        durVolumeIndex = index
                        chapterInVolumeIndex = chapters
                            .subList(volumePosition + 1, chapterPosition + 1)
                            .count { !it.isVolume } - 1
                        if (chapterInVolumeIndex < 0) {
                            chapterInVolumeIndex = 0
                        }
                        break
                    }
                }
            } else {
                chapterInVolumeIndex = bookChapter.index
            }
            actions.onOpenVideoChapter(
                bookChapter.index,
                bookChapter.index != durChapterIndex,
                durVolumeIndex,
                chapterInVolumeIndex,
            )
        } else {
            actions.onOpenChapter(
                bookChapter.index,
                bookChapter.index != durChapterIndex,
            )
        }
    }

    fun onBookmarkClick(bookmark: Bookmark) {
        actions.onOpenBookmark(
            bookmark.chapterIndex,
            bookmark.chapterPos,
        )
    }

    // ── 滚动定位（原 `onListChanged` 自动滚当前章）──

    /**
     * 当前章在列表中的落点（旧 `onListChanged` 里的 `targetPos` 计算）。
     *
     * 取**最后一个 `index < durChapterIndex` 的项**——这样当前章正好落在列表顶部，
     * 与旧版 `scrollToPositionWithOffset(targetPos, 0)` 的观感一致。
     */
    fun currentChapterPosition(items: List<BookChapter>): Int {
        if (items.isEmpty()) return 0
        val pos = items.indexOfLast { it.index < durChapterIndex }
        // indexOfLast 无命中返回 -1：当前章就是首项，落回 0
        return pos.coerceAtLeast(0)
    }

    /** 书签列表的落点（旧 `upBookmark` 里的 `scrollPos`）：最后一个 `chapterIndex < durChapterIndex` 的项 */
    fun currentBookmarkPosition(items: List<Bookmark>): Int {
        if (items.isEmpty()) return 0
        return items.indexOfLast { it.chapterIndex < durChapterIndex }.coerceAtLeast(0)
    }

    /** 宿主销毁时取消后台任务 */
    fun clear() {
        displayTitleJob?.cancel()
        displayTitleJob = null
        cacheScanJob?.cancel()
        cacheScanJob = null
    }
}
