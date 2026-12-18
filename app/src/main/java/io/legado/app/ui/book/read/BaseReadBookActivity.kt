package io.legado.app.ui.book.read

import android.annotation.SuppressLint
import android.app.DatePickerDialog
import android.content.pm.ActivityInfo
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.activity.viewModels
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import android.app.AlertDialog
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.constant.AppConst.charsets
import io.legado.app.constant.PreferKey
import io.legado.app.databinding.DialogDownloadChoiceBinding
import io.legado.app.databinding.DialogEditTextBinding
import io.legado.app.databinding.DialogSimulatedReadingBinding
import io.legado.app.help.ConcurrentRateLimiter
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ApplicationThemeManager
import io.legado.app.help.config.LocalConfig
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.lib.dialogs.alert
import io.legado.app.lib.dialogs.selector
import io.legado.app.lib.theme.ThemeStore
import io.legado.app.lib.theme.bottomBackground
import io.legado.app.model.CacheBook
import io.legado.app.model.ReadBook
import io.legado.app.ui.book.read.config.BgTextConfigDialog
import io.legado.app.ui.book.read.menu.ReadMenuViewModel
import io.legado.app.ui.book.read.page.ReadView
import io.legado.app.ui.book.read.page.SelectionMagnifierView
import io.legado.app.ui.theme.initLegadoComposeTheme
import io.legado.app.ui.book.read.config.ClickActionConfigDialog
import io.legado.app.ui.book.read.config.PaddingConfigDialog
import io.legado.app.ui.book.read.config.PageKeyDialog
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.utils.ColorUtils
import io.legado.app.utils.FileDoc
import io.legado.app.utils.find
import io.legado.app.utils.getPrefString
import io.legado.app.utils.gone
import io.legado.app.utils.isTv
import io.legado.app.utils.setLightStatusBar
import io.legado.app.utils.setNavigationBarColorAuto
import io.legado.app.utils.setOnApplyWindowInsetsListenerCompat
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.toastOnUi
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * 阅读界面
 */
abstract class BaseReadBookActivity : BaseComposeActivity() {

    protected val viewModel by viewModels<ReadBookViewModel>()
    protected val readMenuViewModel by viewModels<ReadMenuViewModel>()

    /** 阅读页自绘不透明底，根 composition 不必再解码 / 画一层主题壁纸。 */
    override val renderPageBackground: Boolean get() = false

    /**
     * 与 `BaseActivity.isInMultiWindow` 同义；`BaseComposeActivity` 没有这个属性。
     * 必须保持 public：`PageView.upStatusBar()` 等外部 View 会经 `readBookActivity` 读取。
     */
    val isInMultiWindow: Boolean
        @SuppressLint("ObsoleteSdkInt")
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInMultiWindowMode

    protected val menuLayoutIsVisible
        get() = bottomDialog > 0 ||
            readMenuViewModel.state.value.visible ||
            searchMenu.bottomMenuVisible

    // ---------- 长命 View 树（原 activity_book_read.xml） ----------
    // 九个子 View 按「绘制顺序 = 命中顺序」手工搭成一棵稳定的树，交给
    // ReadBookActivity.ComposeContent() 的 AndroidView(factory = { root })。
    // 这几块都带自绘引擎或命令式 API（ReadView 的翻页 / 选区、放大镜 Canvas、
    // 两个面板的 WebView 与 RecyclerView），按 theme-styles.md §7.16 的口径保留 View。
    protected lateinit var root: FrameLayout
        private set
    protected lateinit var readView: ReadView
        private set
    protected lateinit var textMenuPosition: View
        private set
    protected lateinit var cursorLeft: ImageView
        private set
    protected lateinit var cursorRight: ImageView
        private set
    protected lateinit var selectionMagnifier: SelectionMagnifierView
        private set
    protected lateinit var readMenu: ComposeView
        private set
    protected lateinit var searchMenu: SearchMenu
        private set
    protected lateinit var webSearchPanel: ReadWebSearchPanel
        private set
    protected lateinit var navigationBar: View
        private set

    var bottomDialog = 0
        set(value) {
            if (field != value) {
                field = value
                onBottomDialogChange()
            }
        }
    private val selectBookFolderResult = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            ReadBook.book?.let { book ->
                FileDoc.fromUri(uri, true).find(book.originName)?.let { doc ->
                    book.bookUrl = doc.uri.toString()
                    book.save()
                    viewModel.loadChapterList(book)
                } ?: ReadBook.upMsg(getString(R.string.file_not_found))
            }
        } ?: ReadBook.upMsg(getString(R.string.no_permission_access))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ReadBook.msg = null
        setOrientation()
        upLayoutInDisplayCutoutMode()
        // 旧版 View 由 BaseActivity 在 setContentView() 时 inflate，那时 initTheme() 已跑过；
        // 这里改成手工构造，主题必须先落好，否则 SearchMenu / ReadWebSearchPanel 构造期读的
        // bottomBackground 等主题属性会拿到 manifest 默认主题的值。基类 onCreate 还会再
        // setTheme 一次，同值重复无副作用。
        initLegadoComposeTheme()
        // 必须在 super.onCreate 之前：基类的 observeLiveBus() / onActivityCreated()
        // 都会读这些字段，而它们排在 super.onCreate 之后紧接着执行。
        initContentView()
        super.onCreate(savedInstanceState)
        navigationBar.setOnApplyWindowInsetsListenerCompat { view, windowInsets ->
            val insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.updateLayoutParams {
                height = insets.bottom
            }
            windowInsets
        }
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        navigationBar.setBackgroundColor(bottomBackground)
        viewModel.permissionDenialLiveData.observe(this) {
            selectBookFolderResult.launch {
                mode = HandleFileContract.DIR_SYS
                title = getString(R.string.select_book_folder)
            }
        }
        if (!LocalConfig.readHelpVersionIsLast) {
            if (isTv) {
                showCustomPageKeyConfig()
            } else {
                showClickRegionalConfig()
            }
        }
    }

    /** 照旧布局的顺序建树：内容 → 选区锚点 / 手柄 → 放大镜 → 三个浮层 → 底部导航占位。 */
    private fun initContentView() {
        readView = ReadView(this)
        textMenuPosition = View(this).apply { visibility = View.INVISIBLE }
        cursorLeft = ImageView(this).apply {
            setImageResource(R.drawable.ic_cursor_left)
            contentDescription = getString(R.string.select_start)
            visibility = View.INVISIBLE
        }
        cursorRight = ImageView(this).apply {
            setImageResource(R.drawable.ic_cursor_right)
            contentDescription = getString(R.string.select_end)
            visibility = View.INVISIBLE
        }
        selectionMagnifier = SelectionMagnifierView(this, null).apply {
            visibility = View.GONE
        }
        readMenu = ComposeView(this).apply { visibility = View.GONE }
        searchMenu = SearchMenu(this).apply { visibility = View.GONE }
        webSearchPanel = ReadWebSearchPanel(this).apply { visibility = View.GONE }
        navigationBar = View(this)
        root = FrameLayout(this).apply {
            addView(readView, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(textMenuPosition, FrameLayout.LayoutParams(0, 0))
            addView(cursorLeft, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
            addView(cursorRight, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
            addView(selectionMagnifier, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(readMenu, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(searchMenu, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(webSearchPanel, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(
                navigationBar,
                FrameLayout.LayoutParams(MATCH_PARENT, 0).apply {
                    gravity = Gravity.BOTTOM
                },
            )
        }
    }

    private fun onBottomDialogChange() {
        when (bottomDialog) {
            0 -> onMenuHide()
            1 -> onMenuShow()
        }
        upNavigationBarColor()
    }

    open fun onMenuShow() {
    }

    open fun onMenuHide() {
    }

    fun showPaddingConfig() {
        showDialogFragment<PaddingConfigDialog>()
    }

    fun showBgTextConfig() {
        showDialogFragment<BgTextConfigDialog>()
    }

    /**
     * 点击区域设置是整屏不压暗的浮层。从「更多设置」进来时 [returnToMoreConfig] 传 true，
     * 关闭后把来源面板弹回来（与「信息」页关闭后回到「界面」页同款互斥串联）；
     * 首次启动引导不带参数，关掉就直接回阅读页。
     */
    fun showClickRegionalConfig(returnToMoreConfig: Boolean = false) {
        showDialogFragment<ClickActionConfigDialog> {
            putBoolean(ClickActionConfigDialog.ARG_RETURN_TO_MORE_CONFIG, returnToMoreConfig)
        }
    }

    private fun showCustomPageKeyConfig() {
        PageKeyDialog(this).show()
    }

    /**
     * 屏幕方向
     */
    @SuppressLint("SourceLockedOrientationActivity")
    fun setOrientation() {
        when (AppConfig.screenOrientation) {
            "0" -> requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            "1" -> requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            "2" -> requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            "3" -> requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR
            "4" -> requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT
            "5" -> requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
        }
    }

    /**
     * 更新状态栏,导航栏
     */
    fun upSystemUiVisibility(
        isInMultiWindow: Boolean,
        toolBarHide: Boolean = true,
        useBgMeanColor: Boolean = false,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.run {
                if (toolBarHide && ReadBookConfig.hideNavigationBar) {
                    hide(WindowInsets.Type.navigationBars())
                } else {
                    show(WindowInsets.Type.navigationBars())
                }
                if (toolBarHide && ReadBookConfig.hideStatusBar) {
                    hide(WindowInsets.Type.statusBars())
                } else {
                    show(WindowInsets.Type.statusBars())
                }
            }
        }
        upSystemUiVisibilityO(isInMultiWindow, toolBarHide)
        if (toolBarHide) {
            // 正文模式：状态栏浮在阅读背景上，图标深浅按阅读背景的实际平均亮度判定，
            // 而不是只认阅读主题里那个手动开关——"浅色背景图 + 未勾选深色状态栏图标"这种组合
            // 会让时间与电量在浅色背景上看不见。均色算不出来（bgMeanColor == 0，见
            // ReadBookConfig.upBg）时再回退开关
            val bgMeanColor = ReadBookConfig.bgMeanColor
            setLightStatusBar(
                if (bgMeanColor == 0) {
                    ReadBookConfig.durConfig.curStatusIconDark()
                } else {
                    ColorUtils.isColorLight(bgMeanColor)
                },
            )
        } else {
            // 菜单显示时状态栏区域被阅读菜单顶栏的底色覆盖，按它判定图标深浅。规则与
            // ReadMenuViewModel 给菜单算的配色一致：沉浸式（跟随阅读背景）用阅读背景色，
            // 否则用**页面背景槽位**——阅读菜单顶栏铺的就是 tokens.background（见
            // ReadMenuTopBar），不是主题主色。原来按 primaryColor 判定，而浅色主题的
            // primaryColor 是近黑的 #18181B、页面背景是白的，于是白菜单顶栏配深色图标，
            // 状态栏的时间和电量直接看不见
            val menuTitleBgColor = if (useBgMeanColor ||
                (AppConfig.readBarStyleFollowPage && ReadBookConfig.durConfig.curBgType() == 0)
            ) {
                ReadBookConfig.bgMeanColor
            } else {
                ApplicationThemeManager.appColorScheme().background.toArgb()
            }
            setLightStatusBar(ColorUtils.isColorLight(menuTitleBgColor))
        }
    }

    @Suppress("DEPRECATION")
    private fun upSystemUiVisibilityO(
        isInMultiWindow: Boolean,
        toolBarHide: Boolean = true,
    ) {
        var flag = (
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_IMMERSIVE
                or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            )
        if (!isInMultiWindow) {
            flag = flag or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
        }
        if (ReadBookConfig.hideNavigationBar) {
            flag = flag or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            if (toolBarHide) {
                flag = flag or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            }
        }
        if (ReadBookConfig.hideStatusBar && toolBarHide) {
            flag = flag or View.SYSTEM_UI_FLAG_FULLSCREEN
        }
        window.decorView.systemUiVisibility = flag
    }

    /**
     * `BaseActivity` 会在 `setupSystemBar()` / 主题变化时回调这个覆写，Compose 基类没有那条链，
     * 因此去掉 `override`，改由 `onResume()`、`onBottomDialogChange()` 与
     * `ReadBookActivity.upSystemUiVisibility()` 主动调用；四个默认分支换成基类同款实现。
     */
    fun upNavigationBarColor() {
        upNavigationBar()
        when {
            readMenuViewModel.state.value.visible -> applyDefaultNavigationBarColor()
            searchMenu.bottomMenuVisible -> applyDefaultNavigationBarColor()
            bottomDialog > 0 -> applyDefaultNavigationBarColor()
            !AppConfig.immNavigationBar -> applyDefaultNavigationBarColor()
            else -> setNavigationBarColorAuto(ReadBookConfig.bgMeanColor, transparent = true)
        }
    }

    /** 与 `BaseActivity.upNavigationBarColor()` 的默认实现一致。 */
    private fun applyDefaultNavigationBarColor() {
        val nbColor = ThemeStore.navigationBarColor(this)
        if (AppConfig.immNavigationBar) {
            setNavigationBarColorAuto(nbColor, transparent = true)
        } else {
            setNavigationBarColorAuto(ColorUtils.darkenColor(nbColor))
        }
    }

    override fun onResume() {
        super.onResume()
        upNavigationBarColor()
    }

    @SuppressLint("RtlHardcoded")
    private fun upNavigationBar() {
        navigationBar.gone(!menuLayoutIsVisible)
    }

    /**
     * 保持亮屏
     */
    fun keepScreenOn(on: Boolean) {
        val isScreenOn =
            (window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0
        if (on == isScreenOn) return
        if (on) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    /**
     * 适配刘海
     */
    private fun upLayoutInDisplayCutoutMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = if (ReadBookConfig.readBodyToLh) {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                } else {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_NEVER
                }
            }
        }
    }

    /**
     * 显示离线缓存对话框，可选择章节范围与缓存并发率
     * 并发率输入校验：仅允许 "纯数字" 或 "次数/毫秒" 两种格式
     */
    @SuppressLint("InflateParams", "SetTextI18n")
    fun showDownloadDialog() {
        ReadBook.book?.let { book ->
            var rateEdit: android.widget.EditText? = null
            val alertDialog = alert(titleResource = R.string.offline_cache) {
                val alertBinding = DialogDownloadChoiceBinding.inflate(layoutInflater).apply {
                    editStart.setText((book.durChapterIndex + 1).toString())
                    editEnd.setText(book.totalChapterNum.toString())
                    AppConfig.cacheConcurrentRate?.let { editRate.setText(it) }
                }
                rateEdit = alertBinding.editRate
                customView { alertBinding.root }
                positiveButton(R.string.confirm)
                cancelButton()
            }
            alertDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val rate = rateEdit?.text?.toString() ?: ""
                if (rate.isNotBlank() && !ConcurrentRateLimiter.isValidRate(rate)) {
                    toastOnUi(R.string.cache_rate_invalid)
                    return@setOnClickListener
                }
                AppConfig.cacheConcurrentRate = if (rate.isBlank()) null else rate
                val start = alertDialog.findViewById<android.widget.EditText>(R.id.edit_start)
                    ?.text?.toString()?.let { if (it.isEmpty()) 0 else it.toInt() } ?: 0
                val end = alertDialog.findViewById<android.widget.EditText>(R.id.edit_end)
                    ?.text?.toString()?.let { if (it.isEmpty()) book.totalChapterNum else it.toInt() }
                    ?: book.totalChapterNum
                CacheBook.start(this@BaseReadBookActivity, book, start - 1, end - 1)
                alertDialog.hide()
            }
        }
    }

    fun showSimulatedReading() {
        val book = ReadBook.book ?: return
        val dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
        val alertBinding = DialogSimulatedReadingBinding.inflate(layoutInflater).apply {
            srEnabled.isChecked = book.getReadSimulating()
            editStart.setText(book.getStartChapter().toString())
            editNum.setText(book.getDailyChapters().toString())
            startDate.setText(book.getStartDate()?.format(dateFormatter))
            startDate.isFocusable = false // 设置为false，不允许获得焦点
            startDate.isCursorVisible = false // 不显示光标
            startDate.setOnClickListener {
                // 获取当前日期
                val localStartDate = LocalDate.parse(startDate.text)
                // 创建 DatePickerDialog
                val datePickerDialog = DatePickerDialog(
                    root.context,
                    { _, yy, mm, dayOfMonth ->
                        // 使用Java 8的日期和时间API来格式化日期
                        val date = LocalDate.of(yy, mm + 1, dayOfMonth) // Java 8的LocalDate，月份从1开始
                        val formattedDate = date.format(dateFormatter)
                        startDate.setText(formattedDate)
                    },
                    localStartDate.year,
                    localStartDate.monthValue - 1,
                    localStartDate.dayOfMonth,
                )
                datePickerDialog.show()
            }
        }
        alert(titleResource = R.string.simulated_reading) {
            customView { alertBinding.root }
            okButton {
                alertBinding.run {
                    val start = editStart.text!!.toString().let {
                        if (it.isEmpty()) 0 else it.toInt()
                    }
                    val num = editNum.text!!.toString().let {
                        if (it.isEmpty()) book.totalChapterNum else it.toInt()
                    }
                    val enabled = srEnabled.isChecked
                    val date = startDate.text!!.toString().let {
                        if (it.isEmpty()) {
                            LocalDate.now()
                        } else {
                            LocalDate.parse(it, dateFormatter)
                        }
                    }
                    book.setStartDate(date)
                    book.setDailyChapters(num)
                    book.setStartChapter(start)
                    book.setReadSimulating(enabled)
                    book.save()
                    ReadBook.clearTextChapter()
                    viewModel.initData(intent)
                }
            }
            cancelButton()
        }
    }

    fun showCharsetConfig() {
        alert(R.string.set_charset) {
            val alertBinding = DialogEditTextBinding.inflate(layoutInflater).apply {
                editView.hint = "charset"
                editView.setFilterValues(charsets)
                editView.setText(ReadBook.book?.charset)
            }
            customView { alertBinding.root }
            okButton {
                alertBinding.editView.text?.toString()?.let {
                    ReadBook.setCharset(it)
                }
            }
            cancelButton()
        }
    }

    fun showPageAnimConfig(success: () -> Unit) {
        val items = arrayListOf<String>()
        items.add(getString(R.string.btn_default_s))
        items.add(getString(R.string.page_anim_cover))
        items.add(getString(R.string.page_anim_slide))
        items.add(getString(R.string.page_anim_simulation))
        items.add(getString(R.string.page_anim_scroll))
        items.add(getString(R.string.page_anim_none))
        selector(R.string.page_anim, items) { _, i ->
            ReadBook.book?.setPageAnim(i - 1)
            success()
        }
    }

    fun isPrevKey(keyCode: Int): Boolean {
        if (keyCode == KeyEvent.KEYCODE_UNKNOWN) {
            return false
        }
        val prevKeysStr = getPrefString(PreferKey.prevKeys)
        return prevKeysStr?.split(",")?.contains(keyCode.toString()) ?: false
    }

    fun isNextKey(keyCode: Int): Boolean {
        if (keyCode == KeyEvent.KEYCODE_UNKNOWN) {
            return false
        }
        val nextKeysStr = getPrefString(PreferKey.nextKeys)
        return nextKeysStr?.split(",")?.contains(keyCode.toString()) ?: false
    }
}
