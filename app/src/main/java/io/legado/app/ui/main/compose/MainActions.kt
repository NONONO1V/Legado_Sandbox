package io.legado.app.ui.main.compose

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.lifecycle.lifecycleScope
import io.legado.app.R
import io.legado.app.ai.AiSourceAssistantActivity
import io.legado.app.constant.PreferKey
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookGroup
import io.legado.app.data.entities.BookSourcePart
import io.legado.app.data.entities.RssArticle
import io.legado.app.data.entities.RssSource
import io.legado.app.data.entities.SearchBook
import io.legado.app.help.ExportResultHandler
import io.legado.app.help.config.ThemeConfig
import io.legado.app.service.WebService
import io.legado.app.ui.about.AboutActivity
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.ui.blockrule.BlockRuleConfigDialog
import io.legado.app.ui.book.bookmark.AllBookmarkActivity
import io.legado.app.ui.book.cache.CacheActivity
import io.legado.app.ui.book.explore.ExploreShowActivity
import io.legado.app.ui.book.group.GroupEditDialog
import io.legado.app.ui.book.group.GroupManageDialog
import io.legado.app.ui.book.group.GroupSelectDialog
import io.legado.app.ui.book.import.local.ImportBookActivity
import io.legado.app.ui.book.import.remote.RemoteBookActivity
import io.legado.app.ui.book.info.BookInfoActivity
import io.legado.app.ui.book.manage.BookshelfManageActivity
import io.legado.app.ui.book.read.config.ScriptTtsEngineDialog
import io.legado.app.ui.book.readRecord.ReadRecordActivity
import io.legado.app.ui.book.search.SearchActivity
import io.legado.app.ui.book.source.edit.BookSourceEditActivity
import io.legado.app.ui.book.source.manage.BookSourceActivity
import io.legado.app.ui.book.toc.rule.TxtTocRuleActivity
import io.legado.app.ui.config.BackupConfigActivity
import io.legado.app.ui.config.OtherConfigActivity
import io.legado.app.ui.config.PreciseManageActivity
import io.legado.app.ui.config.theme.legacy.ThemeConfigActivity
import io.legado.app.ui.debug.DebugToolsActivity
import io.legado.app.ui.dict.rule.DictRuleActivity
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.login.SourceLoginActivity
import io.legado.app.ui.main.MainActivity
import io.legado.app.ui.main.bookshelf.BookshelfTagManageActivity
import io.legado.app.ui.main.explore.ExploreKindQueryDialog
import io.legado.app.ui.main.rss.RssViewModel
import io.legado.app.ui.replace.ReplaceRuleActivity
import io.legado.app.ui.rss.article.ReadRecordDialog
import io.legado.app.ui.rss.article.RssSortActivity
import io.legado.app.ui.rss.favorites.RssFavoritesActivity
import io.legado.app.ui.rss.read.ReadRss
import io.legado.app.ui.rss.read.ReadRssActivity
import io.legado.app.ui.rss.source.edit.RssSourceEditActivity
import io.legado.app.ui.rss.source.manage.RssSourceActivity
import io.legado.app.ui.rss.subscription.RuleSubActivity
import io.legado.app.ui.widget.dialog.PhotoDialog
import io.legado.app.ui.widget.dialog.VariableDialog
import io.legado.app.ui.widget.dialog.WaitDialog
import io.legado.app.ui.widget.number.InputNumberDialog
import io.legado.app.utils.StartActivityContract
import io.legado.app.utils.openUrl
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.putPrefString
import io.legado.app.utils.readText
import io.legado.app.utils.sendToClip
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.showHelp
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 主界面各页「宿主级操作」的集合，由 [MainActivity] 独占创建并下发。
 *
 * **为什么要有这一层**：阶段 2 之后 5 个 Tab 直接挂进 `HorizontalPager`，没有 Fragment
 * 可以 `startActivity` / `showDialogFragment` / `registerForActivityResult`。把这类操作提前
 * 收进宿主，页面侧只拿到一组 lambda——与 `BookInfoActions` / `TocActions` 同口径：
 * Compose 只描述「要点什么」，开哪个弹窗、跳哪个 Activity、启停哪个服务由宿主决定。
 * 页面因此不需要 `activity as MainActivity` 强转（§4 风险台账里那条）。
 *
 * **按页分组而不是平铺**：同名动作在不同页语义不同（「编辑分组」在书架页弹
 * `GroupEditDialog`、在订阅页跳 `RssSourceEditActivity`），分组后调用点自带上下文，
 * 也让每页的动作清单能独立 review。
 *
 * **边界**：只收「页面不该自己决定的目标」——跳转、共享弹窗、文件选择器、服务启停、
 * 退出。纯配置读写与页面内 UI 状态留在页面：那些在 Compose 里用 `LocalContext` 就能做，
 * 搬进来只是换个地方写同样的代码。
 *
 * **当前已接入**：`bookshelf` / `explore` / `homepage` / `rss` / `my` 五组，阶段 1 全部归位。
 * 各组里凡是没搬的页内状态，都在自己的 KDoc 里写明原因（不留在代码里当隐性债）。
 *
 * **创建时机是构造期，不是懒加载**：`BookshelfMainActions` 在属性初始化里注册两个
 * ActivityResult，而 `registerForActivityResult` 必须在宿主进入 `STARTED` 之前调用。
 * 改成 `by lazy` 后第一次访问会落到宿主已进入 `STARTED` 之后，
 * 直接抛 `is attempting to register while current state is STARTED`。
 *
 * **命名**：分组类统一叫 `XxxMainActions`（而不是 `XxxActions`），与各页自带的
 * `BookshelfActions` / `ExploreSourceActions` / `RssSourceActions`（Screen 的交互接口，
 * 由页面组装）区分开——换容器后两者会同时出现在一个 Screen 的签名里，同名前缀会读错层。
 */
class MainActions(
    val bookshelf: BookshelfMainActions,
    val explore: ExploreMainActions,
    val homepage: HomepageMainActions,
    val rss: RssMainActions,
    val my: MyMainActions,
) {
    companion object {
        fun create(host: MainActivity): MainActions = MainActions(
            bookshelf = BookshelfMainActions(host),
            explore = ExploreMainActions(host),
            homepage = HomepageMainActions.create(host),
            rss = RssMainActions(host),
            my = MyMainActions.create(host),
        )
    }
}

/**
 * 书架页的宿主操作。
 *
 * 这页要靠宿主做的事最多：两个文件选择器（导入 / 导出书单）、两个共享 View 弹窗
 * （分组管理 / 日志）、六个跳转，以及三条挂在 `BookshelfViewModel` 上的异步任务
 * （URL 加书 / 导入书单 / 导出书单）。
 *
 * **成员是 `val` 属性而不是构造参数**，与另两组不同：它要自己注册两个 ActivityResult，
 * 属性初始化即注册（原因见 [MainActions] 的 KDoc）。等待框也因此跟着这组走——
 * 它服务的正是这里的两条任务，放到宿主字段上反而要多开三个对外方法。
 *
 * **带参数的三项**（更新目录 / 导出书单 / 导入到指定分组）：要用的书籍列表与分组 id 是
 * `BookshelfPageBridge` 的字段，属于当前可见分组页的状态。搬进宿主就得跟着切分组同步写，
 * 多一路真源；调用方（现在是 `BookshelfPageState`）手上本来就有 bridge。
 *
 * **没搬的两项**：布局配置弹窗，以及三个 Compose 弹窗（布局配置 / URL 加书 / 导入书单）的
 * 开关状态——纯页内 UI 状态，宿主不该知道"哪个弹窗开着"（与「我的」页 `uiState.dialog` 同口径）。
 */
class BookshelfMainActions(
    private val host: MainActivity,
) {

    /**
     * 两个 ViewModel 都**在动作被调用时才读**（[MainActivity.bookshelfViewModel] /
     * [MainActivity.mainViewModel]）。
     *
     * 这组对象在宿主构造期就创建（见 [MainActions] 关于 ActivityResult 注册的说明），
     * 而构造期 `getViewModelStore()` 还不可用（Activity 尚未 attach）；
     * 于是这里存宿主引用、用时再取，属性可以照常当字段用。
     */
    private val bookshelfViewModel get() = host.bookshelfViewModel
    private val mainViewModel get() = host.mainViewModel

    /**
     * 文件选择器回来时落到的分组。
     *
     * 不能在回调里读「当前分组」：文件选择器是另一个界面，用户完全可能先切分组再看结果；
     * 拉起时记下，回来就用这个值。
     */
    private var importTargetGroupId = 0L

    /** 「添加中」等待框，首次加书时才创建 */
    private var waitDialog: WaitDialog? = null

    /** 导入书单：选 txt / json 本地文件 */
    private val importFile = host.registerForActivityResult(HandleFileContract()) { result ->
        kotlin.runCatching {
            result.uri?.readText(host)?.let { text ->
                bookshelfViewModel.importBookshelf(text, importTargetGroupId)
            }
        }.onFailure {
            host.toastOnUi(it.localizedMessage ?: "ERROR")
        }
    }

    /** 导出书单：选保存位置（结果处理原样复用 [ExportResultHandler]） */
    private val exportFile = host.registerForActivityResult(HandleFileContract()) { result ->
        ExportResultHandler.handleExportResult(
            host,
            result,
            { text -> host.sendToClip(text) },
            null,
        )
    }

    val onSearch: () -> Unit = { host.startActivityTo<SearchActivity>() }

    val onUpdateToc: (books: List<Book>, onlyUpdateRead: Boolean) -> Unit =
        { books, onlyUpdateRead -> mainViewModel.upToc(books, onlyUpdateRead) }

    val onAddLocal: () -> Unit = { host.startActivityTo<ImportBookActivity>() }

    val onAddRemote: () -> Unit = { host.startActivityTo<RemoteBookActivity>() }

    /**
     * URL 加书：先亮等待框再起任务。
     *
     * 顺序不能反——`addBookProgressLiveData` 要等第一本书解析成功才发值，
     * 先起任务会出现"点了没反应"的空窗（网络慢时尤其明显）。
     */
    val onAddByUrl: (url: String) -> Unit = { url ->
        showWaitDialog("添加中...")
        bookshelfViewModel.addBookByUrl(url)
    }

    val onBookshelfManage: (groupId: Long) -> Unit = { groupId ->
        host.startActivityTo<BookshelfManageActivity> { putExtra("groupId", groupId) }
    }

    val onCacheExport: (groupId: Long) -> Unit = { groupId ->
        host.startActivityTo<CacheActivity> { putExtra("groupId", groupId) }
    }

    val onGroupManage: () -> Unit = { host.showDialogFragment<GroupManageDialog>() }

    val onTagManage: (groupId: Long) -> Unit = { groupId ->
        host.startActivityTo<BookshelfTagManageActivity> { putExtra("groupId", groupId) }
    }

    val onExport: (books: List<Book>) -> Unit = { books ->
        bookshelfViewModel.exportBookshelf(books) { file ->
            exportFile.launch {
                mode = HandleFileContract.EXPORT
                fileData = HandleFileContract.FileData("bookshelf.json", file, "application/json")
            }
        }
    }

    val onImportText: (text: String, groupId: Long) -> Unit = { text, groupId ->
        bookshelfViewModel.importBookshelf(text, groupId)
    }

    val onPickImportFile: (groupId: Long) -> Unit = { groupId ->
        importTargetGroupId = groupId
        importFile.launch {
            mode = HandleFileContract.FILE
            allowExtensions = arrayOf("txt", "json")
        }
    }

    val onLog: () -> Unit = { host.showDialogFragment<AppLogDialog>() }

    val onEditGroup: (group: BookGroup) -> Unit = { group ->
        host.showDialogFragment(GroupEditDialog(group))
    }

    /**
     * 加书进度：`-1` 是收尾信号，其余是已成功本数。
     *
     * 由宿主观察 `addBookProgressLiveData` 后转发（页面作用域已经不存在，
     * 而 LiveData 的观察者必须挂在生命周期上，落在这里反而要再造一个 owner）。
     */
    fun onAddBookProgress(count: Int) {
        if (count < 0) dismissWaitDialog() else showWaitDialog("添加中... ($count)")
    }

    private fun showWaitDialog(message: String) {
        val dialog = waitDialog ?: WaitDialog(host).apply {
            // 点外面取消 = 中止这一轮加书（与旧实现同口径，靠 cancel 掉 Job 而不是只关框）
            setOnCancelListener { bookshelfViewModel.addBookJob?.cancel() }
        }.also { waitDialog = it }
        dialog.setText(message)
        if (!dialog.isShowing) dialog.show()
    }

    private fun dismissWaitDialog() {
        waitDialog?.takeIf { it.isShowing }?.dismiss()
    }
}

/**
 * 发现页的宿主操作。
 *
 * 这页的形态是「两层发现」：旧版列表（书源条目 + 展开内容）与新版发现（单源 + 分类 + 三布局）。
 * 两版共用的宿主能力收在这里：进发现列表页、编辑 / 登录 / 搜索书源、图片查看、
 * 全部加入书架、屏蔽规则配置；再加两个「选择数量」弹窗（跳页 / 列数）。
 *
 * **分类查询弹窗的回调落在宿主而不是页面**：[ExploreKindQueryDialog] 靠
 * `activity as? OnKindSelected` / `parentFragment as?` 派发，宿主拉起时上级 Fragment 为空，
 * 因此由 [MainActivity] 实现 `OnKindSelected` 并转到 [onOpenExplore]。
 * 同理「全部加入书架」的 `GroupSelectDialog.CallBack` 也落在宿主（[MainActivity.upGroup]）。
 *
 * **没搬的部分**：搜索词 / 排序 / 展开态 / 分组名、两个控制器（`ExploreShowController` /
 * `ExploreKindsController`）、11 条 LiveData 到控制器的桥接。它们是页内状态，
 * 且控制器的生命周期绑在页面上；按计划文档「与阶段 2 第 5 条合并做」的结论，
 * 等页面整体挂进 pager 时再把这些桥接改成宿主写状态，避免同一段代码改两遍。
 */
class ExploreMainActions(
    private val host: MainActivity,
) {

    /**
     * 两个 ViewModel 都在动作被调用时才读（同 [BookshelfMainActions] 的理由：
     * 宿主构造期 `getViewModelStore()` 还不可用）。
     *
     * 页面侧直接读宿主字段，拿到的是**同一个实例**（同一个 ViewModelStore、同一个 key），
     * 所以页面仍是这两个 VM 的正常读者，只是所有权归宿主。
     */
    private val exploreViewModel get() = host.exploreViewModel
    private val exploreShowViewModel get() = host.exploreShowViewModel

    /**
     * 进发现列表页。同时也是 [ExploreKindQueryDialog.OnKindSelected] 的落点，
     * 所以 `exploreUrl` 为空时直接忽略（分类没配地址就没有可打开的内容）。
     */
    val onOpenExplore: (sourceUrl: String, title: String, exploreUrl: String?) -> Unit =
        { sourceUrl, title, exploreUrl ->
            if (!exploreUrl.isNullOrBlank()) {
                host.startActivityTo<ExploreShowActivity> {
                    putExtra("exploreName", title)
                    putExtra("sourceUrl", sourceUrl)
                    putExtra("exploreUrl", exploreUrl)
                }
            }
        }

    val onEditSource: (sourceUrl: String) -> Unit = { sourceUrl ->
        host.startActivityTo<BookSourceEditActivity> { putExtra("sourceUrl", sourceUrl) }
    }

    /** 书源登录：与书源条目长按菜单、新版发现三点菜单同一入口 */
    val onLogin: (sourceUrl: String) -> Unit = { sourceUrl ->
        host.startActivityTo<SourceLoginActivity> {
            putExtra("type", "bookSource")
            putExtra("key", sourceUrl)
        }
    }

    val onSearchBook: (BookSourcePart) -> Unit = { source ->
        SearchActivity.start(host, source)
    }

    val onShowBookInfo: (SearchBook) -> Unit = { book ->
        host.startActivityTo<BookInfoActivity> {
            putExtra("name", book.name)
            putExtra("author", book.author)
            putExtra("bookUrl", book.bookUrl)
            putExtra("origin", book.origin)
        }
    }

    /** 跳页（发现列表页底部翻页栏）：页码上限 999 与旧实现一致 */
    val onPickPage: (current: Int, onPicked: (Int) -> Unit) -> Unit = { current, onPicked ->
        InputNumberDialog(host)
            .setTitle(host.getString(R.string.change_page))
            .setMaxValue(999)
            .setMinValue(1)
            .setValue(current)
            .show(onPicked)
    }

    /** 列数（网格 / 瀑布流布局） */
    val onPickColumn: (current: Int, onPicked: (Int) -> Unit) -> Unit = { current, onPicked ->
        InputNumberDialog(host)
            .setTitle(host.getString(R.string.select_column_count))
            .setMaxValue(10)
            .setMinValue(1)
            .setValue(current)
            .show(onPicked)
    }

    /** 书源分类查询弹窗；选中分类后由宿主的 [MainActivity.openExplore] 接住 */
    val onShowKindQuery: (BookSourcePart) -> Unit = { source ->
        host.showDialogFragment(ExploreKindQueryDialog(source.bookSourceUrl, source.bookSourceName))
    }

    /** 图片查看（usehtml 内容里长按图片） */
    val onShowPhoto: (url: String, sourceUrl: String) -> Unit = { url, sourceUrl ->
        host.showDialogFragment(PhotoDialog(url, sourceUrl))
    }

    /** 「全部加入书架」：先选分组，结果经宿主 [MainActivity.upGroup] 回到 [upAddAllToShelf] */
    val onAddAllToShelf: () -> Unit = {
        host.showDialogFragment(GroupSelectDialog(0, REQUEST_CODE_ADD_ALL_TO_SHELF))
    }

    /**
     * 屏蔽规则配置。
     *
     * `onShowProgressChanged` 由调用方传进来：这个开关要落到页面（控制器的
     * `updateShowBlockProgress` 是页内状态），宿主不该知道页面里谁在画加载进度。
     */
    val onShowBlockRule: (onShowProgressChanged: (Boolean) -> Unit) -> Unit = { onProgressChanged ->
        val dialog = BlockRuleConfigDialog()
        dialog.sourceUrl = exploreShowViewModel.currentSourceUrl
        dialog.allBooks = exploreShowViewModel.allBooksList
        dialog.onRulesChanged = {
            exploreShowViewModel.applyBlockRules(exploreShowViewModel.currentSourceUrl)
        }
        dialog.onShowProgressChanged = onProgressChanged
        dialog.show(host.supportFragmentManager, "exploreBlockRuleConfig")
    }

    val onAddToShelf: (SearchBook) -> Unit = { book -> exploreShowViewModel.addToShelf(book) }

    /** 删除书源：二次确认走宿主声明式弹窗，确认后才动 ViewModel */
    val onDeleteSource: (BookSourcePart) -> Unit = { source ->
        host.hostDialog = MainHostDialog.DeleteConfirm(
            description = host.getString(R.string.sure_del) + "\n" + source.bookSourceName,
            onConfirm = {
                host.hostDialog = null
                exploreViewModel.deleteSource(source)
            },
            onDismiss = { host.hostDialog = null },
        )
    }

    /**
     * 分组选中的落点（由 [MainActivity.upGroup] 转过来）。
     *
     * 请求码不匹配就忽略：宿主以后可能为别的页拉起同一个分组弹窗。
     */
    fun upAddAllToShelf(requestCode: Int, groupId: Long) {
        if (requestCode != REQUEST_CODE_ADD_ALL_TO_SHELF) return
        host.toastOnUi(host.getString(R.string.adding_books, exploreShowViewModel.booksCount))
        exploreShowViewModel.addAllToShelf(groupId)
    }

    companion object {
        /** 与旧发现页同码，`GroupSelectDialog` 会原样回传 */
        const val REQUEST_CODE_ADD_ALL_TO_SHELF = 2001
    }
}

/**
 * 订阅页的宿主操作。
 *
 * 这页的形态与发现页对称：旧版（订阅源网格 + 三点菜单）与新版（单源 + 分类 + 文章列表）。
 * 两版共用的宿主能力收在这里：进订阅文章页、订阅源编辑 / 登录 / 删除、阅读记录、
 * 源变量、屏蔽规则、跳页，以及旧版顶栏的三个跳转。
 *
 * **编辑订阅源有两条路径**：旧版条目菜单直接 `startActivity`（不需要回结果），新版三点菜单
 * 走 `ActivityResult`（保存返回后要重载当前源的分类与文章）。两条不能合并——后者要记账
 * 一个「编辑完成」回调，见 [onEditSourceWithResult]。
 *
 * **`VariableDialog` 的回调落在宿主**：它靠 `parentFragment as? Callback` →
 * `activity as? Callback` 派发，宿主拉起时上级 Fragment 为空，所以由 [MainActivity] 实现
 * `VariableDialog.Callback` 并转到 [onVariableChanged]。
 *
 * **没搬的部分**（与发现页同口径）：`RssArticleController`、3 条 LiveData 桥接、菜单项的
 * 动态可见性、搜索词 / 分组 / 新旧版开关、置顶与禁用（纯 ViewModel 调用）。控制器绑在页面上，
 * 搬观察就要多开一路「宿主 → 页面」下发；按计划文档，与阶段 2 第 5 条合并做。
 */
class RssMainActions(
    private val host: MainActivity,
) {

    /** 用时再取：构造期 `getViewModelStore()` 还不可用（同 [BookshelfMainActions]） */
    private val rssViewModel get() = host.rssViewModel

    /**
     * 编辑订阅源返回后要执行的重载动作。
     *
     * 由拉起方（页面）传入，因为「重载当前源」要碰页内控制器。它随宿主实例同生共死：
     * 编辑页返回前若发生 `restartFresh`，宿主与整个 [MainActions] 一起重建，旧回调自然丢弃；
     * 回调执行完立即清空，不会把页面控制器一直挂在宿主上。
     */
    private var pendingSourceEdited: (() -> Unit)? = null

    /** 源变量弹窗打开时的订阅源；回调用 `key` 校验，避免期间又拉起另一个源的弹窗时写错对象 */
    private var variableSource: RssSource? = null

    private val editSource = host.registerForActivityResult(
        StartActivityContract(RssSourceEditActivity::class.java),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) pendingSourceEdited?.invoke()
        pendingSourceEdited = null
    }

    /**
     * 点订阅源条目：单 URL 源解析后按协议分流，其余按有无 `startHtml` 决定进分类页还是网页阅读页。
     *
     * `getSingleUrl` / `launchRssWithHtml` 是 [RssViewModel] 上的异步任务，VM 已归宿主作用域。
     */
    val onOpenRss: (RssSource) -> Unit = { rssSource ->
        if (rssSource.singleUrl) {
            rssViewModel.getSingleUrl(rssSource) { url ->
                if (url.startsWith("http", true)) {
                    ReadRssActivity.start(host, true, rssSource.sourceUrl, rssSource.sourceName, url)
                } else {
                    host.openUrl(url)
                }
            }
        } else {
            rssViewModel.launchRssWithHtml(
                rssSource,
                {
                    host.startActivityTo<RssSortActivity> {
                        putExtra("sourceUrl", rssSource.sourceUrl)
                    }
                },
            ) { html ->
                ReadRssActivity.start(
                    host,
                    true,
                    rssSource.sourceUrl,
                    rssSource.sourceName,
                    startHtml = html,
                )
            }
        }
    }

    /** 读文章：宿主版 [ReadRss.readRss]，会写阅读记录并按文章类型分流 */
    val onReadArticle: (RssArticle, RssSource?) -> Unit = { article, source ->
        ReadRss.readRss(host, article, source)
    }

    val onLogin: (sourceUrl: String) -> Unit = { sourceUrl ->
        host.startActivityTo<SourceLoginActivity> {
            putExtra("type", "rssSource")
            putExtra("key", sourceUrl)
        }
    }

    /** 旧版条目菜单「编辑」：直接跳，不注册结果回调 */
    val onEditSource: (sourceUrl: String) -> Unit = { sourceUrl ->
        host.startActivityTo<RssSourceEditActivity> { putExtra("sourceUrl", sourceUrl) }
    }

    /** 新版三点菜单「编辑」：保存返回后回调 `onEdited` 重载当前源 */
    val onEditSourceWithResult: (sourceUrl: String, onEdited: () -> Unit) -> Unit =
        { sourceUrl, onEdited ->
            pendingSourceEdited = onEdited
            editSource.launch { putExtra("sourceUrl", sourceUrl) }
        }

    /** 删除订阅源：二次确认走宿主声明式弹窗，确认后才动 ViewModel */
    val onDeleteSource: (RssSource) -> Unit = { source ->
        host.hostDialog = MainHostDialog.DeleteConfirm(
            description = host.getString(R.string.sure_del) + "\n" + source.sourceName,
            onConfirm = {
                host.hostDialog = null
                rssViewModel.del(source)
            },
            onDismiss = { host.hostDialog = null },
        )
    }

    /** 阅读记录；`origin` 为当前源时只显示该源的记录，旧版订阅传 null（全部） */
    val onReadRecord: (String?) -> Unit = { origin ->
        host.showDialogFragment(ReadRecordDialog(origin))
    }

    val onFavorites: () -> Unit = { host.startActivityTo<RssFavoritesActivity>() }

    val onOpenRuleSub: () -> Unit = { host.startActivityTo<RuleSubActivity>() }

    /** 跳页：页码上限 999 与旧实现一致 */
    val onPickPage: (current: Int, onPicked: (Int) -> Unit) -> Unit = { current, onPicked ->
        InputNumberDialog(host)
            .setTitle(host.getString(R.string.change_page))
            .setMinValue(1)
            .setMaxValue(999)
            .setValue(current)
            .show(onPicked)
    }

    /**
     * 源变量：读变量与注释要碰订阅源对象，由页面把当前选中的源传进来。
     *
     * 源为 null 时只提示不弹窗（与旧实现一致）；读写都在 [host] 的 lifecycleScope 上，
     * 弹窗本身是宿主 `supportFragmentManager` 上的共享 View 弹窗。
     */
    val onSetVariable: (RssSource?) -> Unit = { source ->
        if (source == null) {
            host.toastOnUi(R.string.source_not_exist)
        } else {
            variableSource = source
            host.lifecycleScope.launch {
                val comment = source.getDisplayVariableComment(
                    "源变量可在js中通过source.getVariable()获取",
                )
                val variable = withContext(Dispatchers.IO) { source.getVariable() }
                host.showDialogFragment(
                    VariableDialog(
                        host.getString(R.string.set_source_variable),
                        source.getKey(),
                        variable,
                        comment,
                    ),
                )
            }
        }
    }

    /** [MainActivity.setVariable] 的落点：按弹窗自带的 key 校验后写回，然后松手 */
    fun onVariableChanged(key: String, variable: String?) {
        variableSource?.takeIf { it.getKey() == key }?.setVariable(variable)
        variableSource = null
    }

    /**
     * 屏蔽规则配置（新版订阅）。
     *
     * 源地址与原始文章列表都是 `RssArticleController` 的页内数据，规则改完的重载动作也要落到
     * 控制器，所以三项都由调用方传入；宿主只负责拉起共享弹窗。
     */
    val onShowBlockRule: (String, List<RssArticle>, () -> Unit) -> Unit =
        { sourceUrl, articles, onRulesChanged ->
            val dialog = BlockRuleConfigDialog()
            dialog.sourceUrl = sourceUrl
            dialog.allBooks = emptyList()
            dialog.allRssArticles = articles
            dialog.onRulesChanged = onRulesChanged
            dialog.show(host.supportFragmentManager, "rssModernBlockRuleConfig")
        }
}

/**
 * 首页（Homepage）的宿主操作。
 *
 * 首页自己没有弹窗、没有 launcher，只有两种点击要落到别的 Activity 上；
 * 两处都要先查一次 `rss_source` 表——同一个模块/条目既可能是订阅源也可能是书源，
 * 数据源是哪一个由 URL 归属决定，页面拿不到这个判断（也不该拿）。
 */
class HomepageMainActions(
    /** 点书籍卡片：订阅源文章进 [ReadRssActivity]，书源书籍进 [BookInfoActivity] */
    val onBookClick: (
        name: String?,
        author: String?,
        bookUrl: String,
        origin: String?,
        coverPath: String?,
    ) -> Unit,
    /** 点模块标题：订阅源模块进 [RssSortActivity] 分类列表，书源模块进 [ExploreShowActivity] */
    val onModuleHeaderClick: (title: String?, sourceUrl: String, exploreUrl: String?) -> Unit,
) {
    companion object {
        fun create(host: MainActivity): HomepageMainActions = HomepageMainActions(
            onBookClick = { name, author, bookUrl, origin, coverPath ->
                // RSS 订阅源文章 → 直接加载文章 URL（openUrl 路径，不依赖 DB 预存）
                if (origin != null && appDb.rssSourceDao.has(origin)) {
                    ReadRssActivity.start(
                        context = host,
                        singleTop = false,
                        origin = origin,
                        title = name,
                        url = bookUrl,
                    )
                } else {
                    host.startActivityTo<BookInfoActivity> {
                        putExtra("name", name)
                        putExtra("author", author)
                        putExtra("bookUrl", bookUrl)
                        origin?.let { putExtra("origin", it) }
                        coverPath?.let { putExtra("coverPath", it) }
                    }
                }
            },
            onModuleHeaderClick = { title, sourceUrl, exploreUrl ->
                if (appDb.rssSourceDao.has(sourceUrl)) {
                    host.startActivityTo<RssSortActivity> {
                        putExtra("sourceUrl", sourceUrl)
                        if (!title.isNullOrBlank()) putExtra("sortName", title)
                    }
                } else if (!exploreUrl.isNullOrBlank()) {
                    host.startActivityTo<ExploreShowActivity> {
                        putExtra("exploreName", title ?: "")
                        putExtra("sourceUrl", sourceUrl)
                        putExtra("exploreUrl", exploreUrl)
                    }
                }
            },
        )
    }
}

/**
 * 「我的」页的宿主操作。
 *
 * 这页一行一个跳转（12 项）、外加服务开关与两条系统交互（剪贴板 / 浏览器），
 * 全部是「页面点一下，宿主去做」，页面侧只需 `MySettingsAction` 的分发。
 *
 * 主题模式的写入也放这里：它改的是全局日夜（`ThemeConfig.applyDayNight`），
 * 会让宿主走一次重建，属宿主级副作用，不是页内状态。
 *
 * 旧 `MyFragment.openRow` 里还留着 `urlRecord` / `storageManage` 两个分支，但
 * `MySettingsCatalog` 里没有这两个 key（它们的入口在精准管理页 `PreciseManageScreen`），
 * 属死代码，搬过来时删掉——Actions 里不放"看起来有用但永远调不到"的项。
 */
class MyMainActions(
    /** 行的跳转目标；未知 key 直接忽略（与旧版 `when` 无 `else` 同口径） */
    val onOpenRow: (String) -> Unit,
    /** 主题模式：跟随系统 / 亮 / 暗。写偏好后应用日夜，宿主重建由事件链处理 */
    val onThemeModeChanged: (Int) -> Unit,
    /** Web 服务开关：写偏好 + 启停前台服务 */
    val onWebServiceToggle: (Boolean) -> Unit,
    /** 复制 Web 服务地址 */
    val onCopy: (String) -> Unit,
    /** 浏览器打开 Web 服务地址 */
    val onOpenUrl: (String) -> Unit,
    /** 顶栏帮助按钮 */
    val onHelpClick: () -> Unit,
    /** 退出确认后的收尾 */
    val onExit: () -> Unit,
) {
    companion object {
        fun create(host: MainActivity): MyMainActions = MyMainActions(
            onOpenRow = { key ->
                when (key) {
                    "bookSourceManage" -> host.startActivityTo<BookSourceActivity>()
                    "rssSourceManage" -> host.startActivityTo<RssSourceActivity>()
                    "replaceManage" -> host.startActivityTo<ReplaceRuleActivity>()
                    "dictRuleManage" -> host.startActivityTo<DictRuleActivity>()
                    "txtTocRuleManage" -> host.startActivityTo<TxtTocRuleActivity>()
                    // 语音配置总入口：脚本引擎、API 参数与音色都在这一个弹窗里
                    "voiceConfig" -> host.showDialogFragment(ScriptTtsEngineDialog())
                    "aiSourceAssistant" -> host.startActivityTo<AiSourceAssistantActivity>()
                    "debugTools" -> host.startActivityTo<DebugToolsActivity>()
                    "bookmark" -> host.startActivityTo<AllBookmarkActivity>()
                    // 精准管理已迁到独立 Activity（不再经 ConfigActivity 分发）
                    "preciseManage" -> host.startActivityTo<PreciseManageActivity>()
                    // 其它设置已迁到独立 Activity，不再经 ConfigActivity 的 configTag 分派
                    "setting" -> host.startActivityTo<OtherConfigActivity>()
                    // 备份与恢复已迁到独立 Activity，ConfigActivity 随之删除
                    "web_dav_setting" -> host.startActivityTo<BackupConfigActivity>()
                    // 主题设置已迁到独立 Activity，不再经 ConfigActivity 的 configTag 分派
                    "theme_setting" -> host.startActivityTo<ThemeConfigActivity>()
                    "readRecord" -> host.startActivityTo<ReadRecordActivity>()
                    "about" -> host.startActivityTo<AboutActivity>()
                    // 退出不走这里：它在 Catalog 里的 kind 是 MySettingsRowKind.Exit，
                    // 点整行先弹二次确认（MySettingsAction.RequestExit），确认后调 [onExit]
                }
            },
            onThemeModeChanged = { index ->
                host.resources.getStringArray(R.array.theme_mode_v)
                    .getOrNull(index)
                    ?.let { value ->
                        host.putPrefString(PreferKey.themeMode, value)
                        // 日夜模式切换要同步 XML 主题资源（弹窗样式、系统栏），
                        // 因此仍走统一的日夜应用入口
                        ThemeConfig.applyDayNight(host)
                    }
            },
            onWebServiceToggle = { enabled ->
                host.putPrefBoolean(PreferKey.webService, enabled)
                if (enabled) WebService.start(host) else WebService.stop(host)
            },
            onCopy = { text -> host.sendToClip(text) },
            onOpenUrl = { url -> host.openUrl(url) },
            onHelpClick = { host.showHelp("appHelp") },
            onExit = { host.finish() },
        )
    }
}

/**
 * 宿主跳转的统一入口，等价于 `utils/ContextExtensions.kt` 的 `Context.startActivity<T> {}`。
 *
 * 独立命名而不是直接复用那个扩展：它与平台方法 `Context.startActivity(Intent)` 同名，
 * 又和 `utils/FragmentExtensions.kt` 的 `Fragment.startActivity<T>` 同名，混合调用时
 * 读代码分不清 receiver。`startActivityTo` 一眼表明「由宿主发起」，也让宿主侧
 * 二十多处跳转保持同一形态。语义与 Context 版一致（不额外加 FLAG，宿主自身就在任务栈里）。
 */
private inline fun <reified T : Activity> Context.startActivityTo(
    configIntent: Intent.() -> Unit = {},
) {
    startActivity(Intent(this, T::class.java).apply(configIntent))
}
