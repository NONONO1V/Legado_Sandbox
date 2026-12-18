package io.legado.app.ui.book.read.menu

import android.app.Application
import androidx.annotation.StringRes
import androidx.core.graphics.toColorInt
import androidx.lifecycle.viewModelScope
import io.legado.app.R
import io.legado.app.base.BaseViewModel
import io.legado.app.constant.PreferKey
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.help.AppWebDav
import io.legado.app.help.book.isEpub
import io.legado.app.help.book.isLocal
import io.legado.app.help.book.isLocalTxt
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.LocalConfig
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.help.config.ThemeConfig
import io.legado.app.model.ReadBook
import io.legado.app.service.BaseReadAloudService
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.putPrefBoolean
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 阅读菜单的业务逻辑。
 *
 * 旧版 `ReadMenu`（FrameLayout）把状态、菜单模型、亮度、进度、动画全揉在一起，还绑着
 * ActionBar 的菜单对象。这里按职责拆开：
 *
 * - **数据**：书名/作者、章节信息（含数据库查询）、进度、亮度、菜单条目
 * - **事件**：点击后做什么、先收菜单再开界面、跳章确认的时序
 * - **状态**：一份不可变的 [ReadMenuUiState]，Compose 只读
 *
 * 宿主（Activity）只收 [ReadMenuEvent] 做「只有它才能做的事」：开界面、弹窗、
 * 改窗口亮度、切系统栏。ViewModel 不持有任何 View。
 */
class ReadMenuViewModel(application: Application) : BaseViewModel(application) {

    private val _state = MutableStateFlow(ReadMenuUiState())
    val state = _state.asStateFlow()

    private val _events = MutableSharedFlow<ReadMenuEvent>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    /** 菜单键是否已消费，语义同旧版 `ReadMenu.canShowMenu` */
    var canShowMenu: Boolean = false

    private var autoPageRunning = false
    private var confirmSkipToChapter = false
    private var isHiding = false
    private var pendingEvent: ReadMenuEvent? = null

    /** WebDav 那两项（拉取/上传进度）的可见性，只有书架内且配置好 WebDav 才显示 */
    private var webDavMenuAvailable = false

    private val showBrightnessView
        get() = context.getPrefBoolean(PreferKey.showBrightnessView, true)

    init {
        loadWebDavMenuState()
    }

    // ---------------------------------------------------------------- 宿主调用

    fun show() {
        isHiding = false
        pendingEvent = null
        // WebDav 的「拉取/上传进度」依赖书架状态与账号，展开前再算一次
        loadWebDavMenuState()
        refresh()
        syncChapterInfo()
        _state.update { it.copy(visible = true, animate = !AppConfig.isEInkMode) }
        emit(ReadMenuEvent.MenuShown)
        if (!LocalConfig.readMenuHelpVersionIsLast) {
            viewModelScope.launch {
                delay(MenuAnimDuration)
                if (_state.value.visible) {
                    emit(ReadMenuEvent.ShowHelp)
                }
            }
        }
    }

    /**
     * 收起菜单。
     *
     * @param then 收场动画结束后要抛给宿主的事件（开目录、搜索等），
     *   保证「菜单先消失，界面再出现」
     */
    fun hide(then: ReadMenuEvent? = null) {
        if (isHiding || !_state.value.visible) return
        isHiding = true
        pendingEvent = then
        _state.update { it.copy(visible = false, animate = !AppConfig.isEInkMode) }
    }

    /** 书籍/章节/配置变化后整体刷新（旧版 `upBookView`） */
    fun refresh() {
        val book = ReadBook.book
        val chapter = ReadBook.curTextChapter
        val immersive = AppConfig.readBarStyleFollowPage &&
            ReadBookConfig.durConfig.curBgType() == 0
        _state.update {
            it.copy(
                bookName = book?.name.orEmpty(),
                // 第二行（章节名/链接/书源胶囊）的显隐，旧版是 titleBarAddition 的 visible/gone
                showTitleBarAddition = AppConfig.showReadTitleBarAddition,
                chapterTitle = chapter?.title.orEmpty(),
                chapterUrl = when {
                    chapter == null -> null
                    ReadBook.isLocalBook -> book?.bookUrl
                    else -> chapter.chapter.getAbsoluteURL()
                },
                sourceName = ReadBook.bookSource?.bookSourceName,
                isLocalBook = ReadBook.isLocalBook,
                showCustomButton = ReadBook.bookSource?.customButton == true,
                showBrightness = showBrightnessView,
                brightness = AppConfig.readBrightness,
                autoBrightness = brightnessAuto(),
                brightnessVwPos = AppConfig.brightnessVwPos,
                autoPageRunning = autoPageRunning,
                isNight = AppConfig.isNightTheme,
                readAloudRunning = BaseReadAloudService.isRun && !BaseReadAloudService.pause,
                previousChapterEnabled = ReadBook.durChapterIndex > 0,
                nextChapterEnabled = ReadBook.durChapterIndex < ReadBook.simulatedChapterSize - 1,
                menuItems = buildMenuItems(),
                sourceMenuItems = buildSourceMenuItems(),
                immersive = immersive,
                backgroundColor = if (immersive) immersiveBgColor() else 0,
                textColor = if (immersive) ReadBookConfig.durConfig.curTextColor() else 0,
            )
        }
        syncSeekBar()
    }

    /** 进度条位置（旧版 `upSeekBar`） */
    fun syncSeekBar() {
        when (AppConfig.progressBarBehavior) {
            "page" -> ReadBook.curTextChapter?.let {
                val progress = ReadBook.durPageIndex
                _state.update { state ->
                    state.copy(
                        pageMax = (it.pageSize - 1).coerceAtLeast(0),
                        pageProgress = progress,
                        pageText = seekText(progress),
                    )
                }
            }

            "chapter" -> {
                val progress = ReadBook.durChapterIndex
                _state.update { state ->
                    state.copy(
                        pageMax = (ReadBook.simulatedChapterSize - 1).coerceAtLeast(0),
                        pageProgress = progress,
                        pageText = seekText(progress),
                    )
                }
            }
        }
    }

    /** 只挪滑块位置，不触发跳转（旧版 `setSeekPage`） */
    fun setSeekPage(progress: Int) {
        _state.update { it.copy(pageProgress = progress, pageText = seekText(progress)) }
    }

    fun setAutoPage(running: Boolean) {
        autoPageRunning = running
        _state.update { it.copy(autoPageRunning = running) }
    }

    /** 亮度状态（旧版 `upBrightnessState`），同时让宿主把值应用到窗口 */
    fun syncBrightness() {
        _state.update {
            it.copy(
                brightness = AppConfig.readBrightness,
                autoBrightness = brightnessAuto(),
                showBrightness = showBrightnessView,
            )
        }
        emit(ReadMenuEvent.ApplyBrightness(AppConfig.readBrightness.toFloat()))
    }

    /** 颜色/主题变化（旧版 `reset`） */
    fun reset() = refresh()

    /** 宿主弹完「跳章确认」并点了确定 */
    fun confirmSkipToChapter(index: Int) {
        confirmSkipToChapter = true
        emit(ReadMenuEvent.SkipToChapter(index))
    }

    /** 宿主取消了跳章确认：滑块回到真实位置 */
    fun cancelSkipToChapter() = syncSeekBar()

    // ---------------------------------------------------------------- UI 意图

    fun onAction(action: ReadMenuAction) {
        when (action) {
            ReadMenuAction.Dismiss -> hide()

            ReadMenuAction.OpenBookInfo -> emit(ReadMenuEvent.OpenBookInfo)

            ReadMenuAction.OpenChapterLink -> emit(ReadMenuEvent.OpenChapterLink)

            ReadMenuAction.LongClickChapterLink -> emit(ReadMenuEvent.LongClickChapterLink)

            ReadMenuAction.CustomButton -> emit(ReadMenuEvent.CustomButton(longClick = false))

            ReadMenuAction.LongClickCustomButton ->
                emit(ReadMenuEvent.CustomButton(longClick = true))

            is ReadMenuAction.BrightnessChange -> onBrightnessChanged(action.value)

            ReadMenuAction.BrightnessCommit -> commitBrightness()

            ReadMenuAction.ToggleAutoBrightness -> toggleAutoBrightness()

            ReadMenuAction.ToggleBrightnessPosition -> toggleBrightnessPosition()

            ReadMenuAction.Back -> emit(ReadMenuEvent.Back)

            is ReadMenuAction.SeekPage -> setSeekPage(action.progress)

            ReadMenuAction.SeekPageCommit -> commitSeekPage()

            ReadMenuAction.PreviousChapter ->
                ReadBook.moveToPrevChapter(upContent = true, toLast = false)

            ReadMenuAction.NextChapter -> ReadBook.moveToNextChapter(true)

            ReadMenuAction.OpenChapterList -> hide(ReadMenuEvent.OpenChapterList)

            ReadMenuAction.ToggleReadAloud -> hide(ReadMenuEvent.ToggleReadAloud)

            ReadMenuAction.ShowReadAloudSetting -> hide(ReadMenuEvent.ShowReadAloudSetting)

            ReadMenuAction.OpenReadStyle -> hide(ReadMenuEvent.OpenReadStyle)

            ReadMenuAction.OpenMoreSetting -> hide(ReadMenuEvent.OpenMoreSetting)

            ReadMenuAction.OpenSearch -> hide(ReadMenuEvent.OpenSearch)

            ReadMenuAction.ToggleAutoPage -> hide(ReadMenuEvent.AutoPage)

            ReadMenuAction.OpenReplaceRule -> {
                emit(ReadMenuEvent.OpenReplaceRule)
                refresh()
            }

            ReadMenuAction.ToggleNightTheme -> toggleNightTheme()

            is ReadMenuAction.MenuItemClick -> {
                emit(ReadMenuEvent.MenuItemAction(action.itemId))
            }

            ReadMenuAction.ExitAnimationFinished -> finishHide()
        }
    }

    // ---------------------------------------------------------------- 内部实现

    private fun emit(event: ReadMenuEvent) {
        _events.tryEmit(event)
    }

    private fun finishHide() {
        if (!isHiding) return
        isHiding = false
        canShowMenu = false
        emit(ReadMenuEvent.MenuHidden)
        pendingEvent?.let(::emit)
        pendingEvent = null
    }

    private fun onBrightnessChanged(value: Int) {
        _state.update { it.copy(brightness = value) }
        emit(ReadMenuEvent.ApplyBrightness(value.toFloat()))
    }

    private fun commitBrightness() {
        AppConfig.readBrightness = _state.value.brightness
    }

    private fun toggleAutoBrightness() {
        context.putPrefBoolean(PreferKeyBrightnessAuto, !brightnessAuto())
        syncBrightness()
    }

    /**
     * 切换竖亮度条的位置（左 ↔ 右），旧版 `vw_brightness_pos_adjust` 的点击。
     *
     * 值落在 `AppConfig.brightnessVwPos`（全局偏好，漫画页共用同一个键），
     * 所以这里不写死默认值，切完只把新位置同步进状态。
     */
    private fun toggleBrightnessPosition() {
        AppConfig.brightnessVwPos = !AppConfig.brightnessVwPos
        _state.update { it.copy(brightnessVwPos = AppConfig.brightnessVwPos) }
    }

    private fun commitSeekPage() {
        val progress = _state.value.pageProgress
        when (AppConfig.progressBarBehavior) {
            "page" -> ReadBook.skipToPage(progress)

            "chapter" -> if (confirmSkipToChapter) {
                emit(ReadMenuEvent.SkipToChapter(progress))
            } else {
                emit(ReadMenuEvent.ConfirmSkipChapter(progress))
            }
        }
    }

    private fun toggleNightTheme() {
        AppConfig.isNightTheme = !AppConfig.isNightTheme
        ThemeConfig.applyDayNight(context)
        // 主题切换会触发 Activity 重建，这里先就地重排一次，减少重建前的闪烁
        ReadBook.loadContent(resetPageOffset = false, forceReload = true)
    }

    private fun brightnessAuto(): Boolean = context.getPrefBoolean(PreferKeyBrightnessAuto, true) || !showBrightnessView

    private fun immersiveBgColor(): Int = runCatching { ReadBookConfig.durConfig.curBgStr().toColorInt() }
        .getOrDefault(ReadBookConfig.bgMeanColor)

    /**
     * 进度条下面的数字：页码模式给「第 x/y 页」，章节模式给「第 x/y 章」。
     *
     * 页码模式的分母用 `pageSize`（和滑块 `max = pageSize - 1` 对齐）；
     * 正文还没排版好时退化成「x/x」，先不显示越界的分母。
     */
    private fun seekText(progress: Int): String = when (AppConfig.progressBarBehavior) {
        "page" -> context.getString(
            R.string.read_menu_page_progress,
            progress + 1,
            ReadBook.curTextChapter?.pageSize ?: (progress + 1),
        )

        "chapter" -> context.getString(
            R.string.read_menu_chapter_progress,
            progress + 1,
            ReadBook.simulatedChapterSize,
        )

        else -> ""
    }

    /**
     * 菜单显示时立即从数据库取当前章节标题/链接，不等正文加载完成（旧版行为）。
     */
    private fun syncChapterInfo() {
        val book = ReadBook.book ?: return
        if (ReadBook.isLocalBook) {
            execute {
                appDb.bookChapterDao.getChapter(book.bookUrl, ReadBook.durChapterIndex)
            }.onSuccess { chapter ->
                _state.update {
                    it.copy(
                        chapterTitle = chapter?.title ?: book.name,
                        chapterUrl = book.bookUrl,
                    )
                }
            }
            return
        }
        execute {
            appDb.bookChapterDao.getChapter(book.bookUrl, ReadBook.durChapterIndex)
        }.onSuccess { chapter ->
            _state.update {
                it.copy(
                    chapterTitle = chapter?.title.orEmpty(),
                    chapterUrl = chapter?.getAbsoluteURL(),
                )
            }
        }
    }

    private fun loadWebDavMenuState() {
        val available = ReadBook.inBookshelf && AppWebDav.isOk
        if (available != webDavMenuAvailable) {
            webDavMenuAvailable = available
            refresh()
        }
    }

    private fun buildMenuItems(): List<ReadMenuEntry> {
        val book = ReadBook.book ?: return emptyList()
        val items = mutableListOf<ReadMenuEntry>()
        if (!book.isLocal) {
            items += entry(
                R.id.menu_change_source,
                R.string.change_origin,
                showAsAction = true,
                submenu = listOf(
                    entry(R.id.menu_chapter_change_source, R.string.chapter_change_source),
                    entry(R.id.menu_book_change_source, R.string.book_change_source),
                ),
            )
            items += entry(
                R.id.menu_refresh,
                R.string.refresh,
                showAsAction = true,
                submenu = listOf(
                    entry(R.id.menu_refresh_dur, R.string.menu_refresh_dur),
                    entry(R.id.menu_refresh_after, R.string.menu_refresh_after),
                    entry(R.id.menu_refresh_all, R.string.menu_refresh_all),
                ),
            )
            items += entry(R.id.menu_download, R.string.offline_cache, showAsAction = true)
        }
        if (book.isLocalTxt) {
            items += entry(R.id.menu_toc_regex, R.string.txt_toc_rule)
        }
        if (book.isLocal) {
            items += entry(R.id.menu_set_charset, R.string.set_charset, showAsAction = true)
        }
        items += entry(
            R.id.menu_add_bookmark,
            R.string.bookmark_add,
            separatorBefore = items.isNotEmpty(),
        )
        items += entry(R.id.menu_edit_content, R.string.edit_content)
        items += entry(R.id.menu_page_anim, R.string.book_page_anim)
        if (webDavMenuAvailable) {
            items += entry(R.id.menu_get_progress, R.string.get_book_progress)
            items += entry(R.id.menu_cover_progress, R.string.cover_book_progress)
        }
        if (!book.isLocal) {
            items += entry(R.id.menu_reverse_content, R.string.reverse_content)
        }
        items += entry(R.id.menu_simulated_reading, R.string.simulated_reading)
        items += entry(
            R.id.menu_enable_replace,
            R.string.replace_rule_title,
            checkable = true,
            checked = book.getUseReplaceRule(),
        )
        items += entry(
            R.id.menu_same_title_removed,
            R.string.same_title_removed,
            checkable = true,
            checked = ReadBook.curTextChapter?.sameTitleRemoved == true,
        )
        items += entry(
            R.id.menu_re_segment,
            R.string.re_segment,
            checkable = true,
            checked = book.getReSegment(),
        )
        if (book.isEpub) {
            items += entry(
                R.id.menu_del_ruby_tag,
                R.string.del_ruby_tag,
                checkable = true,
                checked = book.getDelTag(Book.rubyTag),
            )
            items += entry(
                R.id.menu_del_h_tag,
                R.string.del_h_tag,
                checkable = true,
                checked = book.getDelTag(Book.hTag),
            )
        }
        items += entry(R.id.menu_image_style, R.string.image_style)
        items += entry(R.id.menu_update_toc, R.string.update_toc)
        items += entry(R.id.menu_effective_replaces, R.string.effective_replaces)
        items += entry(R.id.menu_highlight_rule_config, R.string.highlight_rule_config)
        items += entry(R.id.menu_log, R.string.log)
        items += entry(R.id.menu_help, R.string.help)
        return items
    }

    private fun buildSourceMenuItems(): List<ReadMenuEntry> {
        val source = ReadBook.bookSource ?: return emptyList()
        val chapter = ReadBook.curTextChapter
        val items = mutableListOf<ReadMenuEntry>()
        if (!source.loginUrl.isNullOrEmpty()) {
            items += entry(R.id.menu_login, R.string.login)
            if (chapter?.isVip == true && chapter.isPay != true) {
                items += entry(R.id.menu_chapter_pay, R.string.chapter_pay)
            }
        }
        items += entry(R.id.menu_edit_source, R.string.edit_book_source)
        items += entry(R.id.menu_disable_source, R.string.disable_book_source)
        return items
    }

    private fun entry(
        id: Int,
        @StringRes titleRes: Int,
        checkable: Boolean = false,
        checked: Boolean = false,
        showAsAction: Boolean = false,
        separatorBefore: Boolean = false,
        submenu: List<ReadMenuEntry> = emptyList(),
    ) = ReadMenuEntry(
        id = id,
        title = context.getString(titleRes),
        checkable = checkable,
        checked = checked,
        showAsAction = showAsAction,
        separatorBefore = separatorBefore,
        submenu = submenu,
    )

    companion object {
        private const val MenuAnimDuration = 220L
        private const val PreferKeyBrightnessAuto = "brightnessAuto"
    }
}
