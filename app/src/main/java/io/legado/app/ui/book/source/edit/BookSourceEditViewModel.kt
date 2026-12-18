package io.legado.app.ui.book.source.edit

import android.app.Application
import android.content.Intent
import io.legado.app.R
import io.legado.app.base.BaseViewModel
import io.legado.app.constant.BookSourceType
import io.legado.app.data.appDb
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.rule.BookInfoRule
import io.legado.app.data.entities.rule.ContentRule
import io.legado.app.data.entities.rule.ExploreRule
import io.legado.app.data.entities.rule.SearchRule
import io.legado.app.data.entities.rule.TocRule
import io.legado.app.exception.NoStackTraceException
import io.legado.app.help.ConcurrentRateLimiter.Companion.concurrentRecordMap
import io.legado.app.help.RuleComplete
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.SourceConfig
import io.legado.app.help.http.CookieStore
import io.legado.app.help.http.newCallStrResponse
import io.legado.app.help.http.okHttpClient
import io.legado.app.help.source.SourceHelp
import io.legado.app.help.source.SourceRecycleBinHelp
import io.legado.app.help.source.clearExploreKindsCache
import io.legado.app.help.storage.ImportOldData
import io.legado.app.model.SharedJsScope
import io.legado.app.model.debug.ToastContext
import io.legado.app.model.debug.ToastRuleType
import io.legado.app.model.debug.ToastSourceType
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonArrayOrObject
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.getClipText
import io.legado.app.utils.isAbsUrl
import io.legado.app.utils.isJsonArray
import io.legado.app.utils.isJsonObject
import io.legado.app.utils.jsonPath
import io.legado.app.utils.printOnDebug
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * 书源编辑页的状态真源。
 *
 * 旧版是「Activity 持有六个 `ArrayList<EditEntity>`，Adapter 的 TextWatcher 就地改 value，
 * 保存时 `getSource()` 反读一遍」；VM 只负责读写库和回调界面。现在表单文本全部收到
 * [uiState] 的 `values` 里，[currentSource] 是唯一的解析出口，保存/复制/分享/源信息共用。
 *
 * 保存有六个入口（保存 / 调试 / 登录 / 搜索 / 源所用 API / 设置源变量），统一过
 * [requestSave] 这道闸门：改了源地址且命中另一条已存在书源时先弹覆盖警告。
 * [BookSavePurpose] 存的是「成功后做什么」的枚举而不是回调，避免 Activity 引用进 VM；
 * 真正的结果由一次性事件 [events] 发回宿主。
 */
class BookSourceEditViewModel(application: Application) : BaseViewModel(application) {

    private val _uiState = MutableStateFlow(BookSourceEditUiState())
    val uiState: StateFlow<BookSourceEditUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<BookEditEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<BookEditEvent> = _events.asSharedFlow()

    /** 本次编辑的原始实体；[currentSource] 以它为底 `copy`，保留表单里没有的字段。 */
    private var entity: BookSource? = null

    /** 进页时加载到的对象引用，用来区分「确实保存过」与「没改直接返回」。 */
    private var initialSource: BookSource? = null

    /** 本次编辑对象的原始地址，同步取自 intent，判「是否原地更新」不依赖异步加载。 */
    private var originalUrl: String? = null

    private var started = false
    private var savedOnce = false

    /** 进行中的保存数量：多个入口并发时，先完成的一次不能提前解除退出守卫。 */
    private var pendingSaveCount = 0

    /** 覆盖警告挂起期间暂存的待保存数据。 */
    private var pendingSource: BookSource? = null
    private var pendingPurpose: BookSavePurpose? = null

    /**
     * 加载待编辑的书源。
     *
     * 与旧版 `initData` 的 `executeLazy + start` 等价：即便查库失败也要把 `loaded` 放开，
     * 否则页面会一直停在加载圈，退出时也拿不到表单数据判脏。
     */
    fun start(intent: Intent) {
        if (started) return
        started = true
        originalUrl = intent.getStringExtra("sourceUrl")
        execute {
            val key = originalUrl
            if (key != null) appDb.bookSourceDao.getBookSource(key) else null
        }.onSuccess { source ->
            entity = source
            initialSource = source
            _uiState.update { it.copy(loaded = true).withSource(source) }
            locateFromIntent(intent)
        }.onError {
            _uiState.update { it.copy(loaded = true) }
        }
    }

    /** 从书源内容查询页跳来的定位请求；`onNewIntent` 复用实例时也走这里。 */
    fun locateFromIntent(intent: Intent) {
        val tab = BookEditTab.byKey(intent.getStringExtra("tabKey"))
        val field = BookEditField.byKey(intent.getStringExtra("fieldKey"), tab)
        if (field != null) locate(field, tab)
    }

    fun onFieldChange(field: BookEditField, value: String) = _uiState.update {
        it.copy(values = it.values + (field to value))
    }

    /**
     * 顶部开关。
     *
     * 「下一页懒加载」有一道业务校验：正文下一页规则为空时旧版会提示并把勾选撤回。
     * Compose 侧复选框由 state 驱动，这里只要不改 state 就会自动回弹，不需要反向操作控件。
     */
    fun onFlagChange(flag: BookEditFlag, value: Boolean) {
        if (flag == BookEditFlag.NextPageLazyLoad && value &&
            _uiState.value.values[BookEditField.ContentNextContentUrl].isNullOrBlank()
        ) {
            context.toastOnUi(
                "未填正文下一页规则",
                ToastContext(
                    activityName = "BookSourceEditActivity",
                    sourceName = entity?.bookSourceName,
                    sourceType = ToastSourceType.BOOK,
                    ruleType = ToastRuleType.CONTENT,
                ),
            )
            return
        }
        _uiState.update {
            when (flag) {
                BookEditFlag.Enabled -> it.copy(enabled = value)
                BookEditFlag.EnabledExplore -> it.copy(enabledExplore = value)
                BookEditFlag.EnabledCookieJar -> it.copy(enabledCookieJar = value)
                BookEditFlag.EventListener -> it.copy(eventListener = value)
                BookEditFlag.CustomButton -> it.copy(customButton = value)
                BookEditFlag.NextPageLazyLoad -> it.copy(nextPageLazyLoad = value)
            }
        }
    }

    fun onTypeIndexChange(index: Int) = _uiState.update { it.copy(typeIndex = index) }

    fun onAutoCompleteChange(value: Boolean) = _uiState.update { it.copy(autoComplete = value) }

    fun onTabSelected(index: Int) = _uiState.update { it.copy(tabIndex = index) }

    /** 切 Tab / 全屏编辑回来 / 内容查询跳转，都要换到目标板块并滚到该字段。 */
    fun locate(field: BookEditField, tab: BookEditTab? = null) = _uiState.update {
        it.copy(
            tabIndex = (tab ?: field.tab).ordinal,
            locate = BookLocateRequest(field, (it.locate?.tick ?: 0L) + 1),
        )
    }

    fun onLocateConsumed() = _uiState.update { it.copy(locate = null) }

    fun showExitConfirm() = _uiState.update {
        it.copy(dialog = BookEditDialog.ExitConfirm)
    }

    fun dismissDialog() {
        pendingSource = null
        pendingPurpose = null
        _uiState.update { it.copy(dialog = null) }
    }

    fun confirmOverwrite() {
        val source = pendingSource ?: return
        val purpose = pendingPurpose ?: return
        pendingSource = null
        pendingPurpose = null
        _uiState.update { it.copy(dialog = null) }
        performSave(source, purpose)
    }

    /** 退出守卫：保存协程还在写库时不能销毁 Activity。 */
    fun isSaving(): Boolean = pendingSaveCount > 0

    /** 表单与当前实体是否不同（用实体的全字段 `equal`，不能用只比主键的 `equals`）。 */
    fun isDirty(): Boolean = !currentSource().equal(entity ?: BookSource())

    /**
     * 兜底补设 RESULT_OK：保存成功但结果没能送达调用方时（如保存后界面被系统回收），
     * 未修改直接返回时保持 CANCELED，避免误触发调用方刷新。
     */
    fun wasSaved(): Boolean = savedOnce && entity !== initialSource

    /** 兜底补设结果时用的源地址，取自已落库实体而不是重新解析表单。 */
    fun resultOrigin(): String = entity?.bookSourceUrl.orEmpty()

    /**
     * 当前表单解析出的书源。
     *
     * 五个规则对象每次重新构造、逐字段按旧版顺序赋值：`bookList` / `init` / `chapterList`
     * 必须先落，后面几条规则以它为 `preRule` 喂给 [RuleComplete.autoComplete]。
     * 旧版靠 `EditEntity` 在 ArrayList 里的顺序隐式保证这一点，这里按固定书写顺序显式保证。
     */
    fun currentSource(): BookSource {
        val state = _uiState.value
        val source = entity?.copy() ?: BookSource()
        source.enabled = state.enabled
        source.enabledExplore = state.enabledExplore
        source.enabledCookieJar = state.enabledCookieJar
        source.eventListener = state.eventListener
        source.customButton = state.customButton
        source.nextPageLazyLoad = state.nextPageLazyLoad
        source.bookSourceType = when (state.typeIndex) {
            4 -> BookSourceType.video
            3 -> BookSourceType.file
            2 -> BookSourceType.image
            1 -> BookSourceType.audio
            else -> BookSourceType.default
        }

        fun text(field: BookEditField): String? =
            state.values[field].takeIf { !it.isNullOrBlank() }

        fun complete(field: BookEditField, preRule: String? = null, type: Int = 1): String? {
            val value = text(field)
            return if (state.autoComplete) RuleComplete.autoComplete(value, preRule, type) else value
        }

        source.bookSourceUrl = text(BookEditField.BaseSourceUrl) ?: ""
        source.bookSourceName = text(BookEditField.BaseSourceName) ?: ""
        source.bookSourceGroup = text(BookEditField.BaseSourceGroup)
        source.bookSourceComment = text(BookEditField.BaseSourceComment)
        source.loginUrl = text(BookEditField.BaseLoginUrl)
        source.loginUi = text(BookEditField.BaseLoginUi)
        source.loginCheckJs = text(BookEditField.BaseLoginCheckJs)
        source.coverDecodeJs = text(BookEditField.BaseCoverDecodeJs)
        source.bookUrlPattern = text(BookEditField.BaseBookUrlPattern)
        source.header = text(BookEditField.BaseHeader)
        source.variableComment = text(BookEditField.BaseVariableComment)
        source.concurrentRate = text(BookEditField.BaseConcurrentRate)
        source.jsLib = text(BookEditField.BaseJsLib)

        val searchRule = SearchRule()
        source.searchUrl = text(BookEditField.SearchUrl)
        searchRule.checkKeyWord = text(BookEditField.SearchCheckKeyWord)
        searchRule.bookList = text(BookEditField.SearchBookList)
        searchRule.name = complete(BookEditField.SearchName, searchRule.bookList)
        searchRule.author = complete(BookEditField.SearchAuthor, searchRule.bookList)
        searchRule.kind = complete(BookEditField.SearchKind, searchRule.bookList)
        searchRule.intro = complete(BookEditField.SearchIntro, searchRule.bookList)
        searchRule.wordCount = complete(BookEditField.SearchWordCount, searchRule.bookList)
        searchRule.lastChapter = complete(BookEditField.SearchLastChapter, searchRule.bookList)
        searchRule.coverUrl = complete(BookEditField.SearchCoverUrl, searchRule.bookList, 3)
        searchRule.bookUrl = complete(BookEditField.SearchBookUrl, searchRule.bookList, 2)

        val exploreRule = ExploreRule()
        source.exploreUrl = text(BookEditField.ExploreUrl)
        exploreRule.bookList = text(BookEditField.ExploreBookList)
        exploreRule.name = complete(BookEditField.ExploreName, exploreRule.bookList)
        exploreRule.author = complete(BookEditField.ExploreAuthor, exploreRule.bookList)
        exploreRule.kind = complete(BookEditField.ExploreKind, exploreRule.bookList)
        exploreRule.intro = complete(BookEditField.ExploreIntro, exploreRule.bookList)
        exploreRule.wordCount = complete(BookEditField.ExploreWordCount, exploreRule.bookList)
        exploreRule.lastChapter = complete(BookEditField.ExploreLastChapter, exploreRule.bookList)
        exploreRule.coverUrl = complete(BookEditField.ExploreCoverUrl, exploreRule.bookList, 3)
        exploreRule.bookUrl = complete(BookEditField.ExploreBookUrl, exploreRule.bookList, 2)

        val bookInfoRule = BookInfoRule()
        bookInfoRule.init = text(BookEditField.InfoInit)
        bookInfoRule.name = complete(BookEditField.InfoName, bookInfoRule.init)
        bookInfoRule.author = complete(BookEditField.InfoAuthor, bookInfoRule.init)
        bookInfoRule.kind = complete(BookEditField.InfoKind, bookInfoRule.init)
        bookInfoRule.intro = complete(BookEditField.InfoIntro, bookInfoRule.init)
        bookInfoRule.wordCount = complete(BookEditField.InfoWordCount, bookInfoRule.init)
        bookInfoRule.lastChapter = complete(BookEditField.InfoLastChapter, bookInfoRule.init)
        bookInfoRule.coverUrl = complete(BookEditField.InfoCoverUrl, bookInfoRule.init, 3)
        bookInfoRule.tocUrl = complete(BookEditField.InfoTocUrl, bookInfoRule.init, 2)
        bookInfoRule.canReName = text(BookEditField.InfoCanReName)
        bookInfoRule.downloadUrls = complete(BookEditField.InfoDownloadUrls, bookInfoRule.init)

        val tocRule = TocRule()
        tocRule.preUpdateJs = text(BookEditField.TocPreUpdateJs)
        tocRule.chapterList = text(BookEditField.TocChapterList)
        tocRule.chapterName = complete(BookEditField.TocChapterName, tocRule.chapterList)
        tocRule.chapterUrl = complete(BookEditField.TocChapterUrl, tocRule.chapterList, 2)
        tocRule.formatJs = text(BookEditField.TocFormatJs)
        tocRule.isVolume = text(BookEditField.TocIsVolume)
        tocRule.updateTime = text(BookEditField.TocUpdateTime)
        tocRule.isVip = text(BookEditField.TocIsVip)
        tocRule.isPay = text(BookEditField.TocIsPay)
        tocRule.nextTocUrl = complete(BookEditField.TocNextTocUrl, tocRule.chapterList, 2)

        val contentRule = ContentRule()
        contentRule.content = complete(BookEditField.ContentContent)
        contentRule.nextContentUrl = complete(BookEditField.ContentNextContentUrl, type = 2)
        contentRule.subContent = complete(BookEditField.ContentSubContent)
        contentRule.title = complete(BookEditField.ContentTitle)
        contentRule.replaceRegex = text(BookEditField.ContentReplaceRegex)
        contentRule.sourceRegex = text(BookEditField.ContentSourceRegex)
        contentRule.imageStyle = text(BookEditField.ContentImageStyle)
        contentRule.imageDecode = text(BookEditField.ContentImageDecode)
        contentRule.webJs = text(BookEditField.ContentWebJs)
        contentRule.payAction = text(BookEditField.ContentPayAction)
        contentRule.callBackJs = text(BookEditField.ContentCallBackJs)

        source.ruleSearch = searchRule
        source.ruleExplore = exploreRule
        source.ruleBookInfo = bookInfoRule
        source.ruleToc = tocRule
        source.ruleContent = contentRule
        return source
    }

    /**
     * 保存闸门：所有会写库的入口统一走这里。
     *
     * 地址没变时不查库（命中的就是本条源自身）；地址变了才查「另一条」是否已存在，
     * 命中先弹覆盖警告。查询本身出异常不能阻断保存，[onError] 照常放行。
     */
    fun requestSave(purpose: BookSavePurpose) {
        val source = currentSource()
        val url = source.bookSourceUrl
        if (url.isBlank() || url == entity?.bookSourceUrl) {
            performSave(source, purpose)
            return
        }
        execute {
            appDb.bookSourceDao.getBookSource(url)
        }.onSuccess { existing ->
            if (existing != null) {
                pendingSource = source
                pendingPurpose = purpose
                _uiState.update {
                    it.copy(
                        dialog = BookEditDialog.OverwriteConfirm(
                            name = existing.bookSourceName.ifBlank { url },
                            irrecoverable = !AppConfig.sourceRecycleBinEnabled,
                        ),
                    )
                }
            } else {
                performSave(source, purpose)
            }
        }.onError {
            performSave(source, purpose)
        }
    }

    /**
     * 真正写库。[pendingSaveCount] 全程大于 0（阻止退出导致协程被取消），
     * 成功回调与 `onFinally` 只结算一次；成功回调先扣减再发事件，保证宿主里的
     * `finish()` 不被守卫拦下（`Coroutine.onFinally` 不带结果参数）。
     *
     * 写库主体与旧 `BookSourceEditViewModel.save()` 一致：删旧源、回收被覆盖源、
     * 清探索分类缓存与 JS 作用域、书籍随源地址迁移。迁移单独 `runCatching` 兜底，
     * 它失败不能连累「书源已保存」这个结果。
     */
    private fun performSave(source: BookSource, purpose: BookSavePurpose) {
        pendingSaveCount++
        var settled = false
        fun settle(saved: BookSource?) {
            if (settled) return
            settled = true
            pendingSaveCount--
            if (saved != null) {
                savedOnce = true
                _events.tryEmit(BookEditEvent.Saved(saved, purpose))
            }
        }
        var migrated = false
        executeLazy {
            if (source.bookSourceUrl.isBlank() || source.bookSourceName.isBlank()) {
                throw NoStackTraceException(context.getString(R.string.non_null_name_url))
            }
            val oldSource = entity ?: BookSource()
            if (!source.equal(oldSource)) {
                source.lastUpdateTime = System.currentTimeMillis()
                if (oldSource.exploreUrl != source.exploreUrl) {
                    oldSource.clearExploreKindsCache()
                }
                if (oldSource.jsLib != source.jsLib) {
                    SharedJsScope.remove(oldSource.jsLib)
                }
            }
            entity?.let { old ->
                if (old.bookSourceUrl != source.bookSourceUrl) {
                    SourceHelp.deleteBookSource(old.bookSourceUrl)
                } else {
                    appDb.bookSourceDao.delete(old)
                    SourceConfig.removeSource(old.bookSourceUrl)
                }
            }
            // 目标地址命中「另一条」已存在书源时，先把被覆盖的送进回收站再 REPLACE 写入；
            // 以同步取自 intent 的原始地址判定是否原地更新，避免误回收自身。
            if (source.bookSourceUrl != originalUrl) {
                appDb.bookSourceDao.getBookSource(source.bookSourceUrl)?.let { overwritten ->
                    SourceRecycleBinHelp.recycleBookSources(listOf(overwritten))
                }
            }
            appDb.bookSourceDao.insert(source)
            entity = source
            concurrentRecordMap.remove(source.bookSourceUrl)
            val oldUrl = oldSource.bookSourceUrl
            if (oldUrl.isNotBlank() && oldUrl != source.bookSourceUrl) {
                runCatching {
                    if (appDb.bookDao.hasBookByOrigin(oldUrl)) {
                        appDb.bookDao.updateOrigin(oldUrl, source.bookSourceUrl)
                        migrated = true
                    }
                }.onFailure { it.printOnDebug() }
            }
            source
        }.onSuccess { saved ->
            if (migrated) {
                context.toastOnUi(R.string.migrate_book_origin_done)
            }
            settle(saved)
        }.onError {
            context.toastOnUi(it.localizedMessage)
            it.printOnDebug()
            settle(null)
        }.onFinally {
            settle(null)
        }.start()
    }

    /** 「设置源变量」保存成功后取变量草稿，交给宿主弹 `VariableDialog`。 */
    fun prepareVariable(source: BookSource) {
        execute {
            val comment = source.getDisplayVariableComment("源变量可在js中通过source.getVariable()获取")
            val variable = source.getVariable()
            Triple(context.getString(R.string.set_source_variable), variable, comment)
        }.onSuccess { (title, variable, comment) ->
            _events.tryEmit(
                BookEditEvent.ShowVariable(
                    title = title,
                    key = source.getKey(),
                    variable = variable,
                    comment = comment,
                ),
            )
        }.onError {
            context.toastOnUi(it.localizedMessage)
        }
    }

    /** `VariableDialog.Callback`：变量落到当前实体上。 */
    fun setVariable(key: String, variable: String?) {
        entity?.setVariable(variable)
    }

    /** JSON 编辑弹窗保存回传；解析失败返回 false，由宿主提示。 */
    fun applyJson(json: String): Boolean {
        val parsed = runCatching {
            GSON.fromJsonObject<BookSource>(json).getOrThrow()
        }.getOrNull() ?: return false
        _uiState.update { it.withSource(parsed) }
        return true
    }

    fun pasteSource() {
        execute(context = Dispatchers.Main) {
            context.getClipText()
        }.onSuccess { text ->
            if (text.isNullOrBlank()) {
                context.toastOnUi("格式不对")
            } else {
                importSource(text)
            }
        }.onError {
            context.toastOnUi(it.localizedMessage)
        }
    }

    /** 二维码导入、剪贴板粘贴、URL 导入共用一条解析路径。 */
    fun importSource(text: String) {
        execute {
            parseSource(text)
        }.onSuccess { source ->
            _uiState.update { it.withSource(source) }
        }.onError {
            context.toastOnUi(it.localizedMessage)
            it.printOnDebug()
        }
    }

    /** 与旧 `suspend importSource` 等价：URL 下载、旧版书源格式转换、JSON 数组/对象三条分支。 */
    private suspend fun parseSource(text: String): BookSource = when {
        text.isAbsUrl() -> {
            val body = okHttpClient.newCallStrResponse { url(text) }.body
            parseSource(body!!)
        }

        text.isJsonArray() -> {
            if (text.contains("ruleSearchUrl") || text.contains("ruleFindUrl")) {
                val items: List<Map<String, Any>> = jsonPath.parse(text).read("$")
                ImportOldData.fromOldBookSource(jsonPath.parse(items[0]))
            } else {
                GSON.fromJsonArrayOrObject<BookSource>(text).getOrThrow()[0]
            }
        }

        text.isJsonObject() -> {
            if (text.contains("ruleSearchUrl") || text.contains("ruleFindUrl")) {
                ImportOldData.fromOldBookSource(jsonPath.parse(text))
            } else {
                GSON.fromJsonArrayOrObject<BookSource>(text).getOrThrow()[0]
            }
        }

        else -> throw NoStackTraceException("格式不对")
    }

    fun clearCookie(url: String) {
        execute {
            CookieStore.removeCookie(url)
        }
    }
}

/** 把实体铺进表单；[BookSource] 的 `equals` 只比主键，这里必须逐字段读。 */
private fun BookSourceEditUiState.withSource(source: BookSource?): BookSourceEditUiState {
    val bs = source ?: BookSource()
    val values = HashMap<BookEditField, String>(BookEditField.entries.size)
    BookEditField.entries.forEach { field -> values[field] = bs.valueFor(field) }
    return copy(
        values = values,
        enabled = bs.enabled,
        enabledExplore = bs.enabledExplore,
        enabledCookieJar = bs.enabledCookieJar == true,
        eventListener = bs.eventListener,
        customButton = bs.customButton,
        nextPageLazyLoad = bs.nextPageLazyLoad,
        // 旧版是「下标越界归零」而不是夹到边界，这里保持一致
        typeIndex = if (bs.bookSourceType in 0..4) bs.bookSourceType else 0,
    )
}

/** 实体字段 → 表单文本。五个规则对象走懒 getter，空规则时返回空串而不是 null。 */
private fun BookSource.valueFor(field: BookEditField): String = when (field) {
    BookEditField.BaseSourceUrl -> bookSourceUrl
    BookEditField.BaseSourceName -> bookSourceName
    BookEditField.BaseSourceGroup -> bookSourceGroup.orEmpty()
    BookEditField.BaseSourceComment -> bookSourceComment.orEmpty()
    BookEditField.BaseLoginUrl -> loginUrl.orEmpty()
    BookEditField.BaseLoginUi -> loginUi.orEmpty()
    BookEditField.BaseLoginCheckJs -> loginCheckJs.orEmpty()
    BookEditField.BaseCoverDecodeJs -> coverDecodeJs.orEmpty()
    BookEditField.BaseBookUrlPattern -> bookUrlPattern.orEmpty()
    BookEditField.BaseHeader -> header.orEmpty()
    BookEditField.BaseVariableComment -> variableComment.orEmpty()
    BookEditField.BaseConcurrentRate -> concurrentRate.orEmpty()
    BookEditField.BaseJsLib -> jsLib.orEmpty()

    BookEditField.SearchUrl -> searchUrl.orEmpty()
    BookEditField.SearchCheckKeyWord -> getSearchRule().checkKeyWord.orEmpty()
    BookEditField.SearchBookList -> getSearchRule().bookList.orEmpty()
    BookEditField.SearchName -> getSearchRule().name.orEmpty()
    BookEditField.SearchAuthor -> getSearchRule().author.orEmpty()
    BookEditField.SearchKind -> getSearchRule().kind.orEmpty()
    BookEditField.SearchWordCount -> getSearchRule().wordCount.orEmpty()
    BookEditField.SearchLastChapter -> getSearchRule().lastChapter.orEmpty()
    BookEditField.SearchIntro -> getSearchRule().intro.orEmpty()
    BookEditField.SearchCoverUrl -> getSearchRule().coverUrl.orEmpty()
    BookEditField.SearchBookUrl -> getSearchRule().bookUrl.orEmpty()

    BookEditField.ExploreUrl -> exploreUrl.orEmpty()
    BookEditField.ExploreBookList -> getExploreRule().bookList.orEmpty()
    BookEditField.ExploreName -> getExploreRule().name.orEmpty()
    BookEditField.ExploreAuthor -> getExploreRule().author.orEmpty()
    BookEditField.ExploreKind -> getExploreRule().kind.orEmpty()
    BookEditField.ExploreWordCount -> getExploreRule().wordCount.orEmpty()
    BookEditField.ExploreLastChapter -> getExploreRule().lastChapter.orEmpty()
    BookEditField.ExploreIntro -> getExploreRule().intro.orEmpty()
    BookEditField.ExploreCoverUrl -> getExploreRule().coverUrl.orEmpty()
    BookEditField.ExploreBookUrl -> getExploreRule().bookUrl.orEmpty()

    BookEditField.InfoInit -> getBookInfoRule().init.orEmpty()
    BookEditField.InfoName -> getBookInfoRule().name.orEmpty()
    BookEditField.InfoAuthor -> getBookInfoRule().author.orEmpty()
    BookEditField.InfoKind -> getBookInfoRule().kind.orEmpty()
    BookEditField.InfoWordCount -> getBookInfoRule().wordCount.orEmpty()
    BookEditField.InfoLastChapter -> getBookInfoRule().lastChapter.orEmpty()
    BookEditField.InfoIntro -> getBookInfoRule().intro.orEmpty()
    BookEditField.InfoCoverUrl -> getBookInfoRule().coverUrl.orEmpty()
    BookEditField.InfoTocUrl -> getBookInfoRule().tocUrl.orEmpty()
    BookEditField.InfoCanReName -> getBookInfoRule().canReName.orEmpty()
    BookEditField.InfoDownloadUrls -> getBookInfoRule().downloadUrls.orEmpty()

    BookEditField.TocPreUpdateJs -> getTocRule().preUpdateJs.orEmpty()
    BookEditField.TocChapterList -> getTocRule().chapterList.orEmpty()
    BookEditField.TocChapterName -> getTocRule().chapterName.orEmpty()
    BookEditField.TocChapterUrl -> getTocRule().chapterUrl.orEmpty()
    BookEditField.TocFormatJs -> getTocRule().formatJs.orEmpty()
    BookEditField.TocIsVolume -> getTocRule().isVolume.orEmpty()
    BookEditField.TocUpdateTime -> getTocRule().updateTime.orEmpty()
    BookEditField.TocIsVip -> getTocRule().isVip.orEmpty()
    BookEditField.TocIsPay -> getTocRule().isPay.orEmpty()
    BookEditField.TocNextTocUrl -> getTocRule().nextTocUrl.orEmpty()

    BookEditField.ContentContent -> getContentRule().content.orEmpty()
    BookEditField.ContentNextContentUrl -> getContentRule().nextContentUrl.orEmpty()
    BookEditField.ContentSubContent -> getContentRule().subContent.orEmpty()
    BookEditField.ContentReplaceRegex -> getContentRule().replaceRegex.orEmpty()
    BookEditField.ContentTitle -> getContentRule().title.orEmpty()
    BookEditField.ContentSourceRegex -> getContentRule().sourceRegex.orEmpty()
    BookEditField.ContentImageStyle -> getContentRule().imageStyle.orEmpty()
    BookEditField.ContentImageDecode -> getContentRule().imageDecode.orEmpty()
    BookEditField.ContentWebJs -> getContentRule().webJs.orEmpty()
    BookEditField.ContentPayAction -> getContentRule().payAction.orEmpty()
    BookEditField.ContentCallBackJs -> getContentRule().callBackJs.orEmpty()
}
