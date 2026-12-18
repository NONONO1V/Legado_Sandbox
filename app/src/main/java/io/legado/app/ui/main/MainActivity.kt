@file:Suppress("DEPRECATION")

package io.legado.app.ui.main

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.text.format.DateUtils
import android.graphics.drawable.Drawable
import android.view.MotionEvent
import androidx.activity.addCallback
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.core.view.postDelayed
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import io.legado.app.BuildConfig
import io.legado.app.R
import io.legado.app.base.AppContextWrapper
import io.legado.app.base.BaseComposeActivity
import io.legado.app.constant.AppConst.appInfo
import io.legado.app.constant.ClipboardImportMode
import io.legado.app.constant.EventBus
import io.legado.app.constant.PreferKey
import io.legado.app.help.AppWebDav
import io.legado.app.help.LifecycleHelp
import io.legado.app.help.book.BookHelp
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.NavigationBarConfig
import io.legado.app.help.config.LocalConfig
import io.legado.app.help.config.ApplicationThemeManager
import io.legado.app.help.config.ThemeConfig
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.help.storage.Backup
import io.legado.app.lib.theme.accentColor
import io.legado.app.lib.theme.bottomBackground
import io.legado.app.lib.theme.getSecondaryTextColor
import io.legado.app.lib.theme.ThemeTransition
import io.legado.app.service.BaseReadAloudService
import io.legado.app.ui.about.CrashLogsDialog
import io.legado.app.ui.association.ImportBookSourceDialog
import io.legado.app.ui.association.ImportDictRuleDialog
import io.legado.app.ui.association.ImportReplaceRuleDialog
import io.legado.app.ui.association.ImportRssSourceDialog
import io.legado.app.ui.association.ImportTxtTocRuleDialog
import io.legado.app.ui.book.explore.ExploreShowViewModel
import io.legado.app.ui.book.group.GroupSelectDialog
import io.legado.app.ui.main.bookshelf.BookshelfViewModel
import io.legado.app.ui.main.bookshelf.style1.BookshelfPageState
import io.legado.app.ui.main.compose.BottomBarLayout
import io.legado.app.ui.main.compose.MainActions
import io.legado.app.ui.main.compose.MainBottomBarAppearance
import io.legado.app.ui.main.compose.MainHostDialog
import io.legado.app.ui.main.compose.MainRoot
import io.legado.app.ui.main.compose.MainWallpaper
import io.legado.app.ui.main.compose.asMainWallpaper
import io.legado.app.ui.main.compose.asBottomBarEffect
import io.legado.app.ui.main.compose.asBottomBarLayout
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import io.legado.app.ui.main.explore.ExploreKindQueryDialog
import io.legado.app.ui.main.explore.ExplorePageState
import io.legado.app.ui.main.explore.ExploreViewModel
import io.legado.app.ui.main.homepage.HomepageViewModel
import io.legado.app.ui.main.my.MyPageState
import io.legado.app.ui.main.rss.RssPageState
import io.legado.app.ui.main.rss.RssViewModel
import io.legado.app.ui.rss.article.RssArticlesViewModel
import io.legado.app.ui.rss.article.RssSortViewModel
import io.legado.app.ui.widget.dialog.VariableDialog
import io.legado.app.ui.help.HelpDocDialog
import io.legado.app.utils.observeEvent
import io.legado.app.utils.observeEventSticky
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.hideSoftInput
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.printOnDebug
import io.legado.app.utils.ColorUtils
import io.legado.app.utils.getPrefString
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import io.legado.app.help.update.AppUpdate
import io.legado.app.ui.about.UpdateDialog
import io.legado.app.utils.StringUtils
import io.legado.app.utils.clearClip
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.legado.app.ui.theme.appThemeColors
import io.legado.app.ui.theme.setupLegadoComposeSystemBar
import io.legado.app.utils.getClipText
import kotlin.time.Duration.Companion.hours

/**
 * 主界面宿主：5 个 Tab 由 `MainScreen` 的 `HorizontalPager` 承载，导航真源在 [MainNavState]，
 * 各页的状态与业务逻辑由宿主持有的 `XxxPageState` 保存，页面本身只负责渲染。
 *
 * **宿主已是 `BaseComposeActivity`**：[MainRoot] 作为 `ComposeContent()` 直接挂进
 * `setLegadoContent`，`activity_main.xml` 与 `ActivityMainBinding` 随之删除。壁纸、5 个 Tab、
 * 底栏 Haze 材质层仍在同一棵 composition，`hazeSource` 因此能同时采到壁纸与页面内容；
 * `selfManagedBackground` 让根不再画第二份背景，窗口层只留不透明纯色兜底（背景不能置 null）。
 *
 * **重建一律走 `restartFresh`（清任务 + 全新启动）**：原地重建的新窗口里 Compose 首帧
 * 组合后会冻结重组调度；旧版还会让系统恢复的页面视图与新容器打架，切到靠后的 Tab
 * 时整页空白。因此不依赖 savedInstanceState，页位改由进程级 `lastPage` 加显式
 * `initialPageIndex` 恢复，页内状态靠宿主持有的 `PageState`（见 `onCreate`）。
 */
@Suppress("PrivatePropertyName")
class MainActivity :
    BaseComposeActivity(),
    MainViewModel.CallBack,
    ExploreKindQueryDialog.OnKindSelected,
    GroupSelectDialog.CallBack,
    VariableDialog.Callback,
    MainHost {

    private val viewModel by viewModels<MainViewModel>()
    override fun showReadAloudMiniBar(): Boolean = true

    /** 可见壁纸由 [MainRoot] 自绘并参与 Haze 采样；根不再画第二份背景 */
    override val selfManagedBackground: Boolean get() = true

    /** 保持 View 宿主时期的应用内语言 / 字号包装；只补本页，不改全局 Compose 基类行为 */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppContextWrapper.wrap(newBase))
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        setupLegadoComposeSystemBar()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean = try {
        super.dispatchTouchEvent(ev)
    } catch (e: IllegalArgumentException) {
        e.printStackTrace()
        false
    }

    override fun finish() {
        currentFocus?.hideSoftInput()
        super.finish()
    }

    /**
     * 宿主作用域的主界面 ViewModel 别名，供 [MainActions] 取用。
     *
     * `viewModel` 是宿主私有字段，`ui.main.compose` 包里的 [MainActions] 读不到。
     * 只开一个只读别名，不复制实例。
     */
    override val mainViewModel: MainViewModel get() = viewModel

    /**
     * 书架页的 ViewModel，**作用域从书架 Fragment 抬到宿主**。
     *
     * 它承载三条异步任务（URL 加书 / 导入书单 / 导出书单）和加书进度 `LiveData`。
     * 换容器后页面不再有自己的生命周期所有者，任务挂在页面作用域会随页面销毁被取消
     * ——加书进行到一半切 Tab 就断；而这三个任务的发起与进度框都归宿主管
     * （见 [io.legado.app.ui.main.compose.BookshelfMainActions]）。
     */
    val bookshelfViewModel: BookshelfViewModel by viewModels()

    /**
     * 发现页的两个 ViewModel，同样**从 Fragment 作用域抬到宿主**。
     *
     * - [ExploreViewModel]：书源置顶 / 删除（后者要宿主先弹二次确认）。
     * - [ExploreShowViewModel]：新版发现的单源数据（分类、分页、加书、屏蔽规则）。
     *   页面的 `ExploreShowController` 绑在它的 `viewModelScope` 上，因此换 Tab 后
     *   已加载的首屏不会因为重建页面而重拉。
     *
     * 页面侧直接读宿主字段，拿到的是同一个实例（同一 ViewModelStore、同一 key）。
     */
    val exploreViewModel: ExploreViewModel by viewModels()
    val exploreShowViewModel: ExploreShowViewModel by viewModels()

    /**
     * 订阅页的三个 ViewModel，同样从 Fragment 作用域抬到宿主。
     *
     * - [RssViewModel]：置顶 / 禁用 / 删除、单 URL 解析与 `startHtml` 加载。
     * - [RssSortViewModel]：新版订阅的源级操作（清缓存 / 刷分类），`RssArticleController`
     *   的协程就挂在它的 `viewModelScope` 上。
     * - [RssArticlesViewModel]：新版订阅的文章分页与加载状态。
     *
     * 三者都归宿主后，切 Tab 重组页面不会重拉首屏；页面侧直接读宿主字段取同一实例。
     */
    val rssViewModel: RssViewModel by viewModels()
    val rssSortViewModel: RssSortViewModel by viewModels()
    val rssArticlesViewModel: RssArticlesViewModel by viewModels()

    /**
     * 导航状态：页面列表 / 当前页 / 底栏选中项 / 底栏高度。
     * 宿主独占写入，各 Tab 只读（见 [MainNavState]）。
     */
    override val navState = MainNavState()

    /**
     * 跨页的宿主操作集合（跳转 / 共享弹窗 / 文件选择器 / 服务启停 / 退出）。
     *
     * 各 Tab 只读它、不自己 `startActivity`：阶段 2 之后页面直接挂在 pager 里，
     * 没有 Fragment 可用，这类能力必须有个宿主侧的落点（见 [MainActions]）。
     *
     * **构造期就创建，不能改成 `by lazy`**：书架那组在属性初始化里注册两个
     * `ActivityResult`，而注册必须在宿主进入 `STARTED` 之前完成；改成懒加载后首次访问
     * 会落到宿主已进入 `STARTED` 之后，直接抛
     * `is attempting to register while current state is STARTED`。
     * 这里只建 lambda 与注册，不碰任何 View，构造期执行是安全的。
     */
    override val mainActions: MainActions = MainActions.create(this)

    /**
     * 宿主启动流程弹窗的声明式状态。
     *
     * 旧版 privacyPolicy / setLocalPassword / notifyAppCrash / backupSync /
     * showClipboardImportConfirm 各自 `alert { ... }` 弹 View 弹窗，其中两处还 inflate
     * 了自定义布局；现在统一由 [MainRoot] 里的 `MainHostDialogs` 渲染。各回调自行把
     * 状态置回 null，并 resume 等待中的启动协程。
     */
    override var hostDialog by mutableStateOf<MainHostDialog?>(null)

    private var exitTime: Long = 0
    private var bookshelfReselected: Long = 0
    private var exploreReselected: Long = 0
    private val EXIT_INTERVAL = 2000L
    private var bottomNavigationConfigSignature: String? = null

    /**
     * 首屏 pager 的起始下标，在 [onActivityCreated] 里按进程级 `lastPage` 或默认主页算好。
     *
     * 主界面重建走 `restartFresh`，新实例没有 savedInstanceState，所以页位不能靠
     * `rememberSaveable`；由宿主显式传给 [MainScreen]，它再喂给 `rememberPagerState`。
     */
    private var initialPageIndex = 0

    /** `pageStates()` 是否已跑过；restartFresh 的旧实例可能没走到 onActivityCreated 就 finish */
    private var pageStatesReady = false

    /**
     * 各 Tab 的页内状态与业务逻辑，**由宿主持有**，`HorizontalPager` 的页面只负责渲染。
     *
     * 这是 `offscreenPageLimit = 4` +「首帧 1→4 分步放开」那套管道能整体删掉的前提：
     * 页面滑出视口被销毁时状态不丢、数据流不重挂、控制器不重建，切回来只是重画 UI。
     *
     * 用 `by lazy` 而不是构造期创建：这些状态的 `init` 会读偏好、注册 LiveData 观察者，
     * 而 Activity 在属性初始化阶段还没 attach；懒加载的首次访问最早发生在 `observeLiveBus`
     * 或 `setContent` 组合时，两者都在 onCreate 之后。
     */
    override val homepageViewModel: HomepageViewModel by viewModels()

    override val bookshelfPageState: BookshelfPageState by lazy { BookshelfPageState(this) }
    override val explorePageState: ExplorePageState by lazy { ExplorePageState(this) }
    override val rssPageState: RssPageState by lazy { RssPageState(this) }
    override val myPageState: MyPageState by lazy { MyPageState(this) }

    /**
     * 底栏的呈现状态：导航项由 [MainBottomBar] 绘制，Shell 由 [MainRoot] 的 Haze
     * 材质层绘制，这里只留一份状态，不持有任何 View。
     *
     * `selectedId` 不再是这里的真源：选中项由 [MainNavState.selectedMenuId] 承载，
     * 绘制时用 `copy(selectedId = …)` 合并进来，避免两处各写一份。
     */
    override var bottomBarState by mutableStateOf(
        BottomBarState(
            items = NavigationBarConfig.items,
            selectedId = R.id.menu_bookshelf,
            selectedColor = 0,
            unselectedColor = 0,
            badgeCount = 0,
        ),
    )

    /**
     * 主界面壁纸：[onBackgroundDrawableLoaded] 接住基类的异步解码结果，交给 [MainRoot]
     * 画进挂了 `hazeSource` 的 Compose 层。Drawable 在边界转成 [MainWallpaper]，
     * 取一份独立副本，不与进程级缓存共用可变实例。
     */
    override var mainWallpaper by mutableStateOf<MainWallpaper?>(null)

    /** 无壁纸时页面底的纯色（与顶栏同色） */
    override var mainSolidBackground by mutableStateOf(Color.Transparent)

    /** 底栏外观：布局模式 / 效果模式 / 底色，由 [syncBottomBarAppearance] 下发 */
    override var bottomBarAppearance by mutableStateOf(MainBottomBarAppearance.Initial)

    /**
     * 把 pager 稳定后的下标同步进 [navState]：当前页、底栏选中项、重建记忆。
     *
     * 由 [MainScreen] 的 `onPageSettled` 回调进来；初始组合时也要显式补一次，
     * 因为首屏停在下标 0 时 `settledPage` 不会发生变化。
     */
    private fun syncNavState(position: Int) {
        val page = navState.pageAt(position) ?: return
        navState.currentPage = page
        navState.selectedMenuId = page.menuId
        lastPage = page
    }

    /**
     * 接住基类的异步壁纸解码结果，转成 Compose 可观察状态。
     *
     * 本页把 [drawWallpaperOnDecorView] 覆写为 false，基类因此只设不透明纯色兜底，
     * 不再把同一张壁纸画到窗口层；可见壁纸由 [MainRoot] 在挂了 `hazeSource` 的层里
     * 画一份，没有双份绘制也没有采样盲区。兜底逻辑收在基类，子类正常调用 `super` 即可。
     *
     * 首帧不会闪纯色：缓存命中时基类在 `onCreate`（`setContent` 之前）同步回调，
     * [mainWallpaper] 在 Compose 首次组合时就已有值；异步解码未命中缓存时回调 null，
     * 窗口与 Compose 都停在纯色，解码完成后只有 Compose 换图。
     *
     * 日夜切换的过渡不在这里做：切换会清任务重建窗口，新窗口的 state 一开始就是新主题，
     * 由 [MainRoot] 读 `ThemeTransition` 递过来的起点，用单一 progress 把页面背景与底栏
     * 一起交叉淡化（见 `MainThemeFade`）。
     */
    override val drawWallpaperOnDecorView: Boolean get() = false

    override fun onBackgroundDrawableLoaded(drawable: Drawable?) {
        super.onBackgroundDrawableLoaded(drawable)
        val tokens = appThemeColors(AppConfig.isNightTheme)
        mainWallpaper = drawable?.asMainWallpaper(ThemeConfig.getBackgroundSignature(this))
        mainSolidBackground = Color(tokens.topBar)
        syncBottomBarAppearance()
    }

    /**
     * 系统原地 relaunch（字体/显示大小等配置变化）或低内存恢复时，系统会带着
     * savedInstanceState 重建本实例。旧版恢复出来的是上一次的 Tab Fragment 与 ViewPager 状态，
     * 它们会和本页新建的 adapter 打架：ViewPager 容器里同时存在恢复的旧页面 view 与新创建的
     * 页面 view，而它按 child 顺序布局，靠后的 Tab 就被挤出可视区——表现为切到那些 Tab 时
     * 整页空白（只剩背景与底栏，连 View 顶栏都看不到）。
     *
     * 阶段 2 换成 `HorizontalPager` 后 Fragment / adapter 已不存在，但这条路径**不能撤**：
     * 原地重建的新窗口里 Compose 首帧组合后会冻结重组调度（见 [recreate] 的 KDoc），
     * 而页位恢复靠进程级 `lastPage` + 显式 `initialPage`，本来也不依赖 savedInstanceState。
     *
     * 主界面重建一律走「清任务 + 全新启动」（见 [recreate]，theme-styles.md §7.8.1）；
     * 这里把系统送来的恢复态也纳入同一条路径：先以 null 走完基础初始化（不恢复任何状态），
     * 再换一个全新启动的实例。[freshRestartPending] 保证新实例不再重复重启。
     *
     * 拦截条件只看 `savedInstanceState != null`：一次「全新启动」建出的新实例本身不带恢复态，
     * 所以它不会误触发重启；而它**之后**被系统带恢复态重建时（改字体/显示大小、低内存回收），
     * 恢复出来的页面照样会与后建的 adapter 打架，必须再次拦截。
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        // 一次性标记读到即消费：重启刚拉起的新实例放行一次，其余一律按恢复态处理。
        // 标记存在进程级字段而不是 Intent extra 上——Intent 的修改只作用于应用侧副本，
        // 系统 ActivityRecord 里那份不会被改，重建时又会把 extra 原样送回来（2026-12-03 实测：
        // 若用 extra 判定，重启过的实例再被系统重建就永远跳过拦截，症状原样回归）。
        val freshRestart = freshRestartPending
        freshRestartPending = false
        if (savedInstanceState != null && !freshRestart) {
            super.onCreate(null)
            restartFresh()
            return
        }
        super.onCreate(savedInstanceState)
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        upBottomMenu()
        // 本页重建走「清任务 + 全新启动」（见 recreate()），不带 savedInstanceState，
        // 重建前所在的 Tab 只能记在进程级 lastPage 里；冷启动（null）才落回默认主页。
        // 记页面身份而不是下标：导航项的显隐与顺序可被用户改，下标会错位。
        val restoredIndex = lastPage?.let { navState.indexOf(it) } ?: -1
        initialPageIndex = if (restoredIndex in navState.pages.indices) {
            restoredIndex
        } else {
            defaultHomeIndex()
        }
        // 先让导航状态与首屏页位对齐：pager 组合时会按 currentPage 做一次身份对齐，
        // 若这里仍是默认的「书架」，recreate 后停在订阅页的记忆就会被拉回去。
        syncNavState(initialPageIndex)
        // 4 个 PageState 用 by lazy，首次访问在这里统一触发。事件订阅与首屏数据流
        // 不能等用户第一次切到那一页才起来——旧版 offscreenPageLimit 常驻就是这个语义。
        pageStates()
        // 首屏 force 一次，保证壁纸解码回调之前的初始组合也有可用的底栏配色
        refreshBottomNavigationConfig(force = true)
        onBackPressedDispatcher.addCallback(this) {
            if (navState.currentPage != MainPage.Bookshelf) {
                navState.requestPage(MainPage.Bookshelf)
                return@addCallback
            }
            if (System.currentTimeMillis() - exitTime > EXIT_INTERVAL) {
                toastOnUi(R.string.double_click_exit)
                exitTime = System.currentTimeMillis()
            } else {
                if (BaseReadAloudService.pause) {
                    finish()
                } else {
                    moveTaskToBack(true)
                }
            }
        }
    }

    /**
     * 触发 4 个 `PageState` 的懒加载初始化。
     *
     * 只被 [onActivityCreated] 调用一次；单独抽出来是为了让「首屏就把所有页的数据流起来」
     * 这件事在调用点可读，而不是在生命周期方法里留一串没有接收者的属性访问。
     */
    private fun pageStates(): List<Any> = listOf(
        bookshelfPageState,
        explorePageState,
        rssPageState,
        myPageState,
    ).also { pageStatesReady = true }

    /** 默认主页在当前可见页里的下标；配置失效或该页被关掉时落回第一项 */
    private fun defaultHomeIndex(): Int = MainPage.fromOrderKey(AppConfig.defaultHomePage)
        ?.let { navState.indexOf(it) }
        ?.takeIf { it >= 0 }
        ?: 0

    override fun onPostCreate(savedInstanceState: Bundle?) {
        super.onPostCreate(savedInstanceState)
        lifecycleScope.launch {
            // 隐私协议
            if (!privacyPolicy()) return@launch
            // 版本更新
            upVersion()
            // 设置本地密码
            setLocalPassword()
            notifyAppCrash()
            // 备份同步
            backupSync()
            // 设置回调
            viewModel.setActivityCallback(this@MainActivity)
            // 自动更新书源
            window.decorView.postDelayed(1000) {
                viewModel.ruleSubsUp()
            }
            // 自动更新书籍（recreate 走重启路径时标记通过 intent 传递，见 recreate()）
            val isAutoRefreshedBook = savedInstanceState?.getBoolean("isAutoRefreshedBook")
                ?: intent.getBooleanExtra("isAutoRefreshedBook", false)
            if (AppConfig.autoRefreshBook && !isAutoRefreshedBook) {
                // 每次进入书架后5秒自动更新书籍目录
                window.decorView.postDelayed(5000) {
                    viewModel.upAllBookToc()
                }
            }
        }
    }

    override fun onNavItemSelected(menuId: Int) {
        // 宿主拿不到 Compose 里的 PagerState，只发一个切页请求由 MainScreen 消费
        MainPage.fromMenuId(menuId)?.let(navState::requestPage)
    }

    override fun onNavItemReselected(menuId: Int) {
        // 「300ms 内第二次点击」判定留在宿主：底栏是另一个 ComposeView 的 composition，
        // 与 MainScreen 不共享 remember 状态，搬进 MainScreen 反而要再开一路跨 composition
        // 的信号。执行仍是发 navState 的 tick，页面自己读。
        when (menuId) {
            R.id.menu_bookshelf -> {
                if (System.currentTimeMillis() - bookshelfReselected > 300) {
                    bookshelfReselected = System.currentTimeMillis()
                } else {
                    navState.requestBookshelfGotoTop()
                }
            }

            R.id.menu_discovery -> {
                if (System.currentTimeMillis() - exploreReselected > 300) {
                    exploreReselected = System.currentTimeMillis()
                } else {
                    navState.requestExploreCompress()
                }
            }
        }
    }

    @Composable
    override fun ComposeContent() {
        MainRoot(
            host = this@MainActivity,
            initialPage = initialPageIndex,
            onPageSettled = { index -> syncNavState(index) },
        )
    }

    /**
     * 用户隐私与协议
     */
    private suspend fun privacyPolicy(): Boolean = suspendCancellableCoroutine sc@{ block ->
        if (LocalConfig.privacyPolicyOk) {
            block.resume(true)
            return@sc
        }
        val privacyPolicy = String(assets.open("privacyPolicy.md").readBytes())
        hostDialog = MainHostDialog.PrivacyPolicy(
            content = privacyPolicy,
            onAgree = {
                LocalConfig.privacyPolicyOk = true
                hostDialog = null
                // isActive 同时挡掉重复点击与取消后的迟到回调，避免二次 resume
                if (block.isActive) block.resume(true)
            },
            onRefuse = {
                hostDialog = null
                finish()
                if (block.isActive) block.resume(false)
            },
        )
    }

    /**
     * 版本更新日志
     */
    private suspend fun upVersion() = suspendCancellableCoroutine sc@{ block ->
        if (LocalConfig.versionCode == appInfo.versionCode) {
            if (AppConfig.autoUpdateVariant) {
                if (LocalConfig.lastCheckUpdate + 24.hours.inWholeMilliseconds < System.currentTimeMillis()) {
                    AppUpdate.gitHubUpdate.check(lifecycleScope)
                        .onSuccess {
                            showDialogFragment(
                                UpdateDialog(it),
                            )
                        }
                    LocalConfig.lastCheckUpdate = System.currentTimeMillis()
                }
            }
            block.resume(null)
            return@sc
        }
        LocalConfig.versionCode = appInfo.versionCode
        if (LocalConfig.isFirstOpenApp) {
            val help = String(assets.open("web/help/md/appHelp.md").readBytes())
            // helpDoc 传 "appHelp"：没有选择栏，标题由弹窗按文档登记表解析成
            // 「帮助文档」，比泛泛的「帮助」看得出在读哪篇
            val dialog = HelpDocDialog.newInstance(getString(R.string.help), help, "appHelp")
            dialog.setOnDismissListener {
                block.resume(null)
            }
            showDialogFragment(dialog)
        } else if (!BuildConfig.DEBUG) {
            val log = String(assets.open("web/help/md/updateLog.md").readBytes())
            val dialog = HelpDocDialog.newInstance(
                getString(R.string.update_log),
                log,
                "updateLog",
            )
            dialog.setOnDismissListener {
                block.resume(null)
            }
            showDialogFragment(dialog)
        } else {
            block.resume(null)
        }
    }

    /**
     * 设置本地密码
     */
    private suspend fun setLocalPassword() = suspendCancellableCoroutine sc@{ block ->
        if (LocalConfig.password != null) {
            block.resume(null)
            return@sc
        }
        hostDialog = MainHostDialog.LocalPassword(
            onConfirm = { value ->
                LocalConfig.password = value
                hostDialog = null
                if (block.isActive) block.resume(null)
            },
            onCancel = {
                LocalConfig.password = ""
                hostDialog = null
                if (block.isActive) block.resume(null)
            },
            onDismiss = {
                hostDialog = null
                if (block.isActive) block.resume(null)
            },
        )
    }

    private fun notifyAppCrash() {
        if (!LocalConfig.appCrash || BuildConfig.DEBUG) {
            return
        }
        LocalConfig.appCrash = false
        hostDialog = MainHostDialog.AppCrash(
            onConfirm = {
                hostDialog = null
                showDialogFragment<CrashLogsDialog>()
            },
            onDismiss = { hostDialog = null },
        )
    }

    /**
     * 备份同步
     */
    private fun backupSync() {
        if (!AppConfig.autoCheckNewBackup) {
            return
        }
        lifecycleScope.launch {
            val lastBackupFile =
                withContext(IO) { AppWebDav.lastBackUp().getOrNull() } ?: return@launch
            if (lastBackupFile.lastModify - LocalConfig.lastBackup > DateUtils.MINUTE_IN_MILLIS) {
                LocalConfig.lastBackup = lastBackupFile.lastModify
                hostDialog = MainHostDialog.WebDavRestore(
                    onConfirm = {
                        hostDialog = null
                        viewModel.restoreWebDav(lastBackupFile.displayName)
                    },
                    onDismiss = { hostDialog = null },
                )
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (AppConfig.autoRefreshBook) {
            outState.putBoolean("isAutoRefreshedBook", true)
        }
    }

    override fun onDestroy() {
        // 释放发现页内联 WebView 并落盘 infoMap（旧版在 Fragment.onDestroyView）。
        // restartFresh 的旧实例可能没走到 onActivityCreated，此时不该反过来初始化 PageState
        if (pageStatesReady) {
            explorePageState.onHostDestroy()
        }
        super.onDestroy()
        Coroutine.async {
            BookHelp.clearInvalidCache()
        }
        if (!BuildConfig.DEBUG) {
            Backup.autoBack(this)
        }
    }

    /**
     * App 已在前台时，外部应用通过 intent 跳入本界面（singleTask）只回调此处，
     * 不经过 onStart，需显式标记为"从外部进入"，确保外部分享的口令能被识别。
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        LifecycleHelp.markEnteredFromExternal()
    }

    override fun onResume() {
        super.onResume()
        // 口令识别只在从 App 外部进入主界面时进行（冷启动、后台切回、外部应用跳入），
        // 应用内子界面返回不再读取剪贴板，避免每次回到主界面都弹窗打扰。
        if (LifecycleHelp.consumeEnteredFromExternal()) {
            readShibboleth()
        }
        // 用户从设置页返回时，RECREATE 事件可能未送达后台的 Activity，
        // 或 recreate() 可能被 upSort() 异常阻断。
        // 在 onResume 中直接刷新背景图片，确保主题背景变更立即生效。
        upBackgroundImage()
        // 后台期间积压的 RECREATE 在此重建，保证只在本页回到前台时发生一次
        if (recreateOnResume) {
            recreateOnResume = false
            recreate()
        }
        // 签名缓存已修复内置配置时间戳问题，无需 force = true；
        // 若配置确实变更，签名不同会自动触发刷新；若未变更则跳过，避免重复重建。
        refreshBottomNavigationConfig(force = false)
        // 从设置页回来时调试模式 / 主题索引可能被外部改掉；发现页内联 WebView 也要恢复
        myPageState.onHostResume()
        explorePageState.onHostResume()
    }

    override fun onPause() {
        // 内联 WebView 只暂停不释放，回来时内容还在；infoMap 里标记为待保存的先落盘
        explorePageState.onHostPause()
        super.onPause()
    }

    /**
     * 后台收到 RECREATE 时置位，回到前台 onResume 时再重建。
     * 避免应用主题时本页与前台页面在同一主线程并发重建窗口（见 docs/archive/主题列表应用主题后UI卡死根因分析）。
     */
    private var recreateOnResume = false

    /** 一次重建只放行一个请求，避免同一实例周期内多次触发叠加 */
    private var recreatePending = false

    /**
     * 判断这条 RECREATE 是否只是「本窗口所依据的那次主题变更」的迟到回声。
     *
     * 一次主题变更可能广播两次：触发重建的即时广播，以及 [ThemeConfig] 合并窗口后的防抖广播。
     * 后者到达时新窗口往往刚建立，放行会与窗口过渡对撞，需要丢弃。
     *
     * 判据是**主题状态有没有变**，而不是单纯的时间：紧接在重建之后的第二次真实切换同样落在
     * 宽限窗内，只按时间丢弃会把「配置已改、窗口还是旧主题」的请求一起吞掉——回到主界面后底栏与
     * 背景被 onResume 刷新成新主题，内容区（Compose 页）却停在旧主题，正是「底栏切换了、界面没切换」。
     *
     * 状态与本窗口建立时完全一致 → 是回声；只要有一项不同（见 [ThemeState] 的比对范围）→ 是新请求。
     * 取不到基线时按「已变化」处理：宁可多重建一次，也不吞真实切换。
     *
     * 比对的是偏好值本身，因此 [ThemeConfig.applyTheme] 的纠正写入（如背景色明度与日夜不匹配时就地改写）
     * 同样算作状态变化，会多放行一次重建——一次性开销，不成环。
     */
    private fun isLateRecreateEcho(): Boolean {
        if (System.currentTimeMillis() - instanceCreateTime >= RECREATE_IGNORE_MS) {
            return false
        }
        val atRestart = themeStateAtRestart ?: return false
        return currentThemeState() == atRestart
    }

    /**
     * 当前生效的主题状态快照，与 [ThemeState] 的字段一一对应。
     *
     * 主题那一维取**当前应用主题对象本身**（含日/夜两套槽位与更新时间戳）：
     * 就地改配色、`apply()` 后切主题、导入覆盖同名主题，都会让这个对象不相等；
     * 口径与原生主题包时代「比对当前模式的主题配置」一致，只是换了个载体。
     * 壁纸另算：用户在主题设置里单独换背景图只写偏好、不动主题对象，
     * 所以两条 `bgImage` 偏好也进快照。
     */
    private fun currentThemeState() = ThemeState(
        AppConfig.themeMode,
        AppConfig.isEInkMode,
        ApplicationThemeManager.find(ApplicationThemeManager.currentId(this)),
        getPrefString(PreferKey.bgImage),
        getPrefString(PreferKey.bgImageN),
    )

    /**
     * 主界面重建统一走「清任务 + 全新启动」（theme-styles.md §7.8.1 强制）。
     *
     * 原地 `super.recreate()` 建立的新窗口里，Compose 实例首帧组合后重组/重绘调度即冻结
     * （证据链见 docs/archive/主题列表应用主题后UI卡死根因分析.md §15）：书架与首页列表
     * 现在都是 Compose，切书架布局配置后列表停在空态就是该缺陷的变现；View 侧不受影响，
     * 所以书架还是 RecyclerView 时问题一直不可见。全新 startActivity 建立的窗口全链路健康。
     *
     * 本页是 singleTask，实例还在任务栈里时直接 startActivity 只会回调本实例的
     * onNewIntent，必须带 FLAG_ACTIVITY_CLEAR_TASK 才能真正建出新窗口。
     */
    override fun recreate() = restartFresh()

    /**
     * 以「清任务 + 全新启动」路径换一个本页实例，见 [recreate] 与 [onCreate] 的 relaunch 拦截。
     */
    private fun restartFresh() {
        if (recreatePending || isFinishing || isDestroyed) return
        recreatePending = true
        instanceCreateTime = System.currentTimeMillis()
        // 放行即将拉起的新实例一次（见 onCreate 的拦截条件）
        freshRestartPending = true
        // 记下新窗口将依据的主题状态，供 isLateRecreateEcho() 识别这次变更的迟到回声
        themeStateAtRestart = currentThemeState()
        startActivity(
            Intent(this, MainActivity::class.java)
                // 旧实例已做过自动更新目录，重启后不再重复（等价于原来 recreate 保留的
                // savedInstanceState 标记，见 onPostCreate）
                .putExtra("isAutoRefreshedBook", true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION),
        )
        finish()
    }

    override fun observeLiveBus() {
        viewModel.onUpBooksLiveData.observe(this) {
            bottomBarState = bottomBarState.copy(badgeCount = it)
        }
        // 书架「URL 加书 / 导入书单」的进度：等待框本体在 [MainActions] 里，
        // 这里只做转发——LiveData 的观察者必须挂在生命周期上，页面作用域已不存在
        bookshelfViewModel.addBookProgressLiveData.observe(this) { count ->
            mainActions.bookshelf.onAddBookProgress(count)
        }
        // 「我的」页的两条 LiveBus 订阅随 Fragment 退场一并上提：写进宿主持有的
        // MyPageState，页面滑出视口被销毁时也不会漏掉服务地址与调试开关的变化。
        observeEventSticky<String>(EventBus.WEB_SERVICE) { hostAddress ->
            myPageState.onWebServiceEvent(hostAddress)
        }
        observeEvent<Boolean>(EventBus.DEBUG_MODE_CHANGED) {
            myPageState.syncUiState()
        }
        observeEvent<String>(EventBus.RECREATE) {
            // 只丢弃「同一次主题变更的迟到回声」，窗口内主题状态已变的请求必须放行（见 isLateRecreateEcho）
            if (isLateRecreateEcho()) {
                return@observeEvent
            }
            if (lifecycle.currentState == Lifecycle.State.RESUMED) {
                // 前台：直接刷新背景并重建（即使 recreate 失败或被跳过也能生效）
                upBackgroundImage()
                recreate()
            } else {
                // 后台：延后到 onResume 重建，避免与前台页面并发重建窗口
                recreateOnResume = true
            }
        }
        observeEvent<Boolean>(EventBus.NOTIFY_MAIN) {
            upBottomMenu()
            if (it) {
                upHomePage()
            }
        }
        observeEvent<String>(PreferKey.threadCount) {
            viewModel.upPool()
        }
        // 底栏配置变更时，重新应用底栏配置
        observeEvent<Boolean>(EventBus.NAVIGATION_BAR_CHANGED) { isNightMode ->
            if (isNightMode == AppConfig.isNightTheme) {
                refreshBottomNavigationConfig(force = true)
            }
        }
    }

    private fun upBottomMenu() {
        val showHomepage = AppConfig.showHomepage
        val showDiscovery = AppConfig.showDiscovery
        val showRss = AppConfig.showRSS
        val navOrder = AppConfig.navItemOrder

        // 导航项直接沿用 NavigationBarConfig 里的定义：key / 标题 / 页面 id
        // 与底栏配置包共用同一份，避免"两处各写一份、改了这边忘了那边"
        val pages = mutableListOf<MainPage>()
        val items = mutableListOf<NavigationBarConfig.NavItem>()
        for (itemKey in navOrder) {
            // 顺序偏好里可能出现已废弃的 key，认不出就跳过（与旧版 when 无 else 同口径）
            val page = MainPage.fromOrderKey(itemKey) ?: continue
            val visible = when (page) {
                MainPage.Homepage -> showHomepage
                MainPage.Explore -> showDiscovery
                MainPage.Rss -> showRss
                // 书架与「我的」不可隐藏，与旧版一致
                MainPage.Bookshelf, MainPage.My -> true
            }
            if (!visible) continue
            pages.add(page)
            items.add(NavigationBarConfig.items.first { it.key == page.barKey })
        }
        navState.pages = pages

        // 底栏顺序 / 显隐变了以后当前页可能已被关掉，落回底栏第一项（书架不可隐藏，正常情况就是它）
        if (navState.currentPage !in pages) {
            navState.currentPage = pages.firstOrNull() ?: MainPage.Bookshelf
        }
        navState.selectedMenuId = navState.currentPage.menuId

        bottomBarState = bottomBarState.copy(items = items)

        // 应用底栏导航栏配置（布局模式、效果、背景色、透明度、自定义图标）
        syncBottomBarAppearance()

        // pages 重排后由 MainPagerState 按 currentPage 的页面身份重新查下标对齐；
        // pager 的 key 就是 MainPage，顺序变化不会把 A 页的状态错放到新下标上。
        // 这里刻意不发 requestPage：首屏页位由 initialPageIndex 决定，
        // 无条件请求会把 recreate 后记住的那一页拉回默认的「书架」。
    }

    /**
     * 落回默认主页。
     *
     * 默认主页只能落在底栏**显示中**的页面上（设置弹窗写入前已归一化，见
     * `BottomNavItemsDialog.resolveDefaultHome`），这里再兜一层：旧数据、旧版只存默认主页
     * 不校验显隐、备份恢复都可能带着已关闭的 key，此时落回底栏第一项（书架不可隐藏，
     * `pages` 不会为空），而不是让 pager 停在"碰巧的第 0 项"——页序可被用户改，两种结果
     * 未必等价，写明确更可控。
     */
    private fun upHomePage() {
        val fallback = navState.pages.firstOrNull() ?: return
        val page = MainPage.fromOrderKey(AppConfig.defaultHomePage)
            ?.takeIf { navState.indexOf(it) >= 0 }
            ?: fallback
        navState.requestPage(page)
    }

    // 阶段 2 已删除：PageChangeCallback / TabFragmentPageAdapter / offscreenPageLimit 阶梯。
    // 切页双向同步在 MainPagerState，页面「常驻」改由宿主持有的 PageState 保证，
    // ViewPager 的双 id 特判与 POSITION_NONE 整包重建随之归零。

    override fun openImportUi(type: Int, source: String) {
        when (type) {
            0 -> showDialogFragment(
                ImportBookSourceDialog(source),
            )
            1 -> showDialogFragment(
                ImportRssSourceDialog(source),
            )
            2 -> showDialogFragment(
                ImportReplaceRuleDialog(source),
            )
        }
    }

    // ── 共享弹窗的回调落点（宿主拉起，回调也跟着落宿主） ──

    /**
     * [ExploreKindQueryDialog] 选中分类后回调。
     *
     * 弹窗按 `parentFragment as? OnKindSelected` → `activity as? OnKindSelected` 的顺序找接收方，
     * 宿主拉起时上级 Fragment 为空，所以落在这里；实际动作仍归 [MainActions.explore]。
     */
    override fun openExplore(sourceUrl: String, title: String, exploreUrl: String?) {
        mainActions.explore.onOpenExplore(sourceUrl, title, exploreUrl)
    }

    /**
     * [GroupSelectDialog] 选完分组后回调（目前只有发现页的「全部加入书架」用它）。
     *
     * 请求码由 [io.legado.app.ui.main.compose.ExploreMainActions.upAddAllToShelf] 自己校验，
     * 宿主只做转交，不为某一页的请求码在这里长 `when`。
     */
    override fun upGroup(requestCode: Int, groupId: Long) {
        mainActions.explore.upAddAllToShelf(requestCode, groupId)
    }

    /**
     * [VariableDialog] 保存后的回调（订阅页「设置源变量」）。
     *
     * 弹窗由 [io.legado.app.ui.main.compose.RssMainActions] 拉起，上级 Fragment 为空，
     * 派发只能落到 Activity 上；宿主只做转交，key 校验与写回在动作组里。
     */
    override fun setVariable(key: String, variable: String?) {
        mainActions.rss.onVariableChanged(key, variable)
    }

    /**
     * 刷新底栏配置（带签名缓存，避免重复刷新）。
     *
     * 落地不再是操作 View，而是把外观写进 [bottomBarAppearance] / [bottomBarState]，
     * 由 [MainRoot] 的单一 composition 消费。
     */
    private fun refreshBottomNavigationConfig(force: Boolean = false) {
        val signature = NavigationBarConfig.currentSignature(this)
        if (!force && bottomNavigationConfigSignature == signature) return
        bottomNavigationConfigSignature = signature
        syncBottomBarAppearance()
    }

    /**
     * 把当前底栏配置解析成 Compose 侧的呈现状态。
     *
     * prefs 里的字符串在这里一次性转成 [BottomBarLayout] / `BottomBarEffect` 枚举，
     * 之后整棵 composition 只用类型；文字标签与选中色走 [bottomBarState]，
     * 布局 / 效果 / 底色走 [bottomBarAppearance]。
     */
    private fun syncBottomBarAppearance() {
        val config = NavigationBarConfig.activeConfig(this)
        val bgColor = NavigationBarConfig.resolveBottomColor(bottomBackground, config)
        val textIsDark = ColorUtils.isColorLight(bgColor)
        val layout = config.layoutMode.asBottomBarLayout()
        bottomBarState = bottomBarState.copy(
            selectedColor = accentColor,
            unselectedColor = getSecondaryTextColor(textIsDark),
        )
        bottomBarAppearance = MainBottomBarAppearance(
            layoutMode = layout,
            effectMode = config.effectMode.asBottomBarEffect(),
            backgroundColor = Color(bgColor),
            solidSurface = Color(bottomBackground),
            isLight = !AppConfig.isNightTheme,
            isEInk = AppConfig.isEInkMode,
        )
        // 记下本次落地。日夜切换会清任务重建窗口，新窗口的 state 一开始就是新主题，
        // 只能靠这份进程级快照把「切换前长什么样」递过去，供 MainThemeFade 交叉淡化。
        ThemeTransition.rememberLanded(
            wallpaperSignature = mainWallpaper?.signature,
            solidColor = mainSolidBackground.toArgb(),
            bottomBarColor = bgColor,
        )
    }

    /**
     * 读取剪贴板中的导入口令。
     *
     * 触发时机由 [onResume] 收敛为「从 App 外部进入主界面」，应用内子界面返回不再打扰用户。
     *
     * 采用先探测后询问：先在本地判断剪贴板是否真含 `#L:` 口令，确认有才继续，
     * 否则静默返回。绝大多数情况下剪贴板内容与导入无关，这样可避免无谓弹窗。
     * 前台读取剪贴板无需权限，探测过程也不联网、不落库。
     *
     * 探测到口令后的行为由设置项 [PreferKey.clipboardImportMode] 决定：
     * - ASK：弹窗询问，可勾选「记住我的选择」把决定固化为 ALWAYS / NEVER
     * - ALWAYS：直接导入并 Toast 提示
     * - NEVER：不读取剪贴板
     */
    private fun readShibboleth() {
        window.decorView.postDelayed(500) {
            val mode = AppConfig.clipboardImportMode
            if (mode == ClipboardImportMode.NEVER) return@postDelayed
            val text = try {
                this@MainActivity.getClipText()
            } catch (e: Exception) {
                e.printOnDebug()
                null
            }
            if (text.isNullOrBlank() || "#L:" !in text) return@postDelayed
            if (mode == ClipboardImportMode.ALWAYS) {
                // 自动导入是用户「记住此选择」后的静默行为，导入对话框会毫无预兆地弹出，
                // 用 Toast 说明来源，避免用户困惑于这个框从哪来
                toastOnUi(R.string.clipboard_import_auto_toast)
                importShibboleth(text)
            } else {
                showClipboardImportConfirm(text)
            }
        }
    }

    /**
     * 询问是否导入剪贴板中探测到的口令。
     *
     * 勾选「记住我的选择」后把本次决定写入 [PreferKey.clipboardImportMode] 长期生效；
     * 未勾选则只对本次生效。
     */
    private fun showClipboardImportConfirm(text: String) {
        hostDialog = MainHostDialog.ClipboardImport(
            onConfirm = { rememberChoice ->
                if (rememberChoice) {
                    AppConfig.clipboardImportMode = ClipboardImportMode.ALWAYS
                }
                hostDialog = null
                importShibboleth(text)
            },
            onCancel = { rememberChoice ->
                if (rememberChoice) {
                    AppConfig.clipboardImportMode = ClipboardImportMode.NEVER
                }
                hostDialog = null
            },
            onDismiss = { hostDialog = null },
        )
    }

    /**
     * 解析剪贴板中的 #L: 导入口令并弹出对应的导入对话框
     */
    private fun importShibboleth(text: String) {
        try {
            this@MainActivity.clearClip() // 清理一下防重复
            val (url, type, customWord) = StringUtils.unShibboleth(text)
            when (type) {
                StringUtils.BOOK_SOURCE ->
                    showDialogFragment(ImportBookSourceDialog(url))
                StringUtils.RSS_SOURCE ->
                    showDialogFragment(ImportRssSourceDialog(url))
                StringUtils.DICT_RULE ->
                    showDialogFragment(ImportDictRuleDialog(url))
                StringUtils.REPLACE_RULE ->
                    showDialogFragment(ImportReplaceRuleDialog(url))
                StringUtils.TOC_RULE ->
                    showDialogFragment(ImportTxtTocRuleDialog(url))
                else -> Unit
            }
        } catch (e: Exception) {
            e.printOnDebug()
        }
    }

    companion object {

        /**
         * 重启后迟到的 RECREATE 广播宽限窗。
         *
         * 一次主题变更可能同时由即时广播与 [ThemeConfig] 合并窗口（`recreateEditDelay`）后的
         * 防抖广播两条路送达，窗口远大于防抖延迟即可兜住迟到广播。
         *
         * 窗口**只对主题状态未变的请求生效**（见 [isLateRecreateEcho]）：窗口内主题状态已变的
         * 请求是用户新的一次切换，必须放行，否则界面会停在旧主题。
         */
        private const val RECREATE_IGNORE_MS = 2000L

        /**
         * 「刚由 [MainActivity.restartFresh] 拉起一个新实例」的一次性标记，见 [MainActivity.onCreate]。
         *
         * 系统原地 relaunch / 低内存恢复送来的 savedInstanceState 会触发一次「全新启动」重启；
         * 新实例本身是全新启动（不带恢复态），该标记用于兜底，避免任何情况下重复重启。
         *
         * **不能**放在 Intent extra 上：应用侧对 Intent 的改动不会回写到系统的 ActivityRecord，
         * 系统之后带恢复态重建本页时会再送一份带 extra 的 Intent，标记于是永远消费不掉，
         * 拦截对新实例的后续重建永久失效——恢复态页面与后建 adapter 打架、整页空白就此回归。
         * 进程级字段天然只在本进程内有效，新实例读一次即清空，语义才真的是一次性。
         */
        @Volatile
        private var freshRestartPending = false

        /**
         * 触发本次重启时生效的主题状态，见 [isLateRecreateEcho]。
         *
         * 必须是静态值：读取它的是重启后的**新**实例，实例字段无法跨实例传递；
         * 在 [recreate] 里随 [instanceCreateTime] 一同刷新、配对使用，只在主线程读写。
         */
        private var themeStateAtRestart: ThemeState? = null

        /**
         * 一次重建所依据的主题状态：**模式 + 墨水屏开关 + 当前应用主题 + 两条壁纸偏好**。
         *
         * 墨水屏开关必须单列：它只改由 `applyTheme` 重推导的色板，
         * 不改日夜偏好，只比主题对象会把「开关墨水屏渲染」当成没变化而吞掉。
         * 主题对象是 `ApplicationThemeManager.Config`（data class，含 updatedAt），
         * 就地改配色、切主题、导入覆盖都会让它不等；壁纸单独换时只动偏好，故一并纳入。
         */
        private data class ThemeState(
            val themeMode: String?,
            val isEInkMode: Boolean,
            val theme: ApplicationThemeManager.Config?,
            val bgImage: String?,
            val bgImageN: String?,
        )

        /**
         * 最近一次由重启建立的主界面实例时刻。
         *
         * 必须是静态值：读取它的是重启后的**新**实例，实例字段无法跨实例传递。
         */
        @Volatile
        private var instanceCreateTime = 0L

        /**
         * 重建前所在的页面。
         *
         * 必须是静态值：[recreate] 走「清任务 + 全新启动」，新实例拿不到 savedInstanceState，
         * 重建前的选中页只能放在进程级；`null` 表示本进程尚未进过主界面，落回默认首页。
         * 记页面身份而非下标：导航项显隐与顺序可被用户改动，下标会错位。
         */
        private var lastPage: MainPage? = null
    }
}
