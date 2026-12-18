package io.legado.app.ui.rss.source.edit

import android.app.Application
import android.content.Intent
import io.legado.app.R
import io.legado.app.base.BaseViewModel
import io.legado.app.data.appDb
import io.legado.app.data.entities.RssSource
import io.legado.app.exception.NoStackTraceException
import io.legado.app.help.AppCacheManager
import io.legado.app.help.ConcurrentRateLimiter.Companion.concurrentRecordMap
import io.legado.app.help.RuleComplete
import io.legado.app.help.config.AppConfig
import io.legado.app.help.http.CookieStore
import io.legado.app.help.source.SourceRecycleBinHelp
import io.legado.app.help.source.removeSortCache
import io.legado.app.model.SharedJsScope
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonArrayOrObject
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.getClipText
import io.legado.app.utils.isTrue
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
 * 订阅源编辑页的状态真源。
 *
 * 旧版是「Activity 持有四个 `ArrayList<EditEntity>`，Adapter 的 TextWatcher 就地改 value，
 * 保存时 `getRssSource()` 反读一遍」；VM 只负责读写库和回调界面。现在表单文本全部收到
 * [uiState] 的 `values` 里，[currentSource] 是唯一的解析出口，保存/复制/分享/源信息共用。
 *
 * 保存有四个入口（保存 / 调试 / 登录 / 设置源变量），统一过 [requestSave] 这道闸门：
 * 改了源地址且命中另一条已存在订阅源时先弹覆盖警告。[SavePurpose] 存的是「成功后做什么」
 * 的枚举而不是回调，避免 Activity 引用进 VM；真正的结果由一次性事件 [events] 发回宿主。
 */
class RssSourceEditViewModel(application: Application) : BaseViewModel(application) {

    private val _uiState = MutableStateFlow(RssSourceEditUiState())
    val uiState: StateFlow<RssSourceEditUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<RssEditEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<RssEditEvent> = _events.asSharedFlow()

    /** 本次编辑的原始实体；[currentSource] 以它为底 `copy`，保留表单里没有的字段。 */
    private var entity: RssSource? = null

    /** 进页时加载到的对象引用，用来区分「确实保存过」与「没改直接返回」。 */
    private var initialSource: RssSource? = null

    /** 本次编辑对象的原始地址，同步取自 intent，判「是否原地更新」不依赖异步加载。 */
    private var originalUrl: String? = null

    private var started = false
    private var savedOnce = false

    /** 进行中的保存数量：多个入口并发时，先完成的一次不能提前解除退出守卫。 */
    private var pendingSaveCount = 0

    /** 覆盖警告挂起期间暂存的待保存数据。 */
    private var pendingSource: RssSource? = null
    private var pendingPurpose: SavePurpose? = null

    /**
     * 加载待编辑的订阅源。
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
            if (key != null) appDb.rssSourceDao.getByKey(key) else null
        }.onSuccess { source ->
            entity = source
            initialSource = source
            _uiState.update { it.copy(loaded = true).withSource(source) }
            // 从订阅源内容查询页跳来的定位请求
            val field = RssEditField.byKey(intent.getStringExtra("fieldKey"))
            val tab = RssEditTab.byKey(intent.getStringExtra("tabKey"))
            if (field != null) locate(field, tab)
        }.onError {
            _uiState.update { it.copy(loaded = true) }
        }
    }

    fun onFieldChange(field: RssEditField, value: String) = _uiState.update {
        it.copy(values = it.values + (field to value))
    }

    fun onFlagChange(flag: RssEditFlag, value: Boolean) = _uiState.update {
        when (flag) {
            RssEditFlag.Enabled -> it.copy(enabled = value)
            RssEditFlag.SingleUrl -> it.copy(singleUrl = value)
            RssEditFlag.CookieJar -> it.copy(enabledCookieJar = value)
            RssEditFlag.Preload -> it.copy(preload = value)
        }
    }

    fun onTypeIndexChange(index: Int) = _uiState.update { it.copy(typeIndex = index) }

    fun onArticleStyleIndexChange(index: Int) = _uiState.update { it.copy(articleStyleIndex = index) }

    fun onAutoCompleteChange(value: Boolean) = _uiState.update { it.copy(autoComplete = value) }

    fun onTabSelected(index: Int) = _uiState.update { it.copy(tabIndex = index) }

    /** 切 Tab / 全屏编辑回来 / 内容查询跳转，都要换到目标板块并滚到该字段。 */
    fun locate(field: RssEditField, tab: RssEditTab? = null) = _uiState.update {
        it.copy(
            tabIndex = (tab ?: field.tab).ordinal,
            locate = RssLocateRequest(field, (it.locate?.tick ?: 0L) + 1),
        )
    }

    fun onLocateConsumed() = _uiState.update { it.copy(locate = null) }

    fun showExitConfirm() = _uiState.update {
        it.copy(dialog = RssEditDialog.ExitConfirm)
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
    fun isDirty(): Boolean = !currentSource().equal(entity ?: RssSource())

    /**
     * 兜底补设 RESULT_OK：保存成功但结果没能送达调用方时（如保存后界面被系统回收），
     * 未修改直接返回时保持 CANCELED，避免误触发调用方刷新。
     */
    fun wasSaved(): Boolean = savedOnce && entity !== initialSource

    /**
     * 当前表单解析出的订阅源。
     *
     * 规则补全的顺序不能打乱：`ruleArticles` 先落盘，后面几条规则以它为 `preRule`
     * 喂给 [RuleComplete.autoComplete]（旧版靠 Adapter 列表顺序隐式保证）。
     */
    fun currentSource(): RssSource {
        val state = _uiState.value
        val source = entity?.copy() ?: RssSource()
        source.enabled = state.enabled
        source.singleUrl = state.singleUrl
        source.enabledCookieJar = state.enabledCookieJar
        source.preload = state.preload
        source.type = state.typeIndex
        source.articleStyle = state.articleStyleIndex

        fun text(field: RssEditField): String? =
            state.values[field].takeIf { !it.isNullOrBlank() }

        fun complete(field: RssEditField, preRule: String?, type: Int = 1): String? {
            val value = text(field)
            return if (state.autoComplete) RuleComplete.autoComplete(value, preRule, type) else value
        }

        source.sourceName = text(RssEditField.SourceName) ?: ""
        source.sourceUrl = text(RssEditField.SourceUrl) ?: ""
        source.sourceIcon = text(RssEditField.SourceIcon) ?: ""
        source.sourceGroup = text(RssEditField.SourceGroup)
        source.sourceComment = text(RssEditField.SourceComment)
        source.searchUrl = text(RssEditField.SearchUrl)
        source.sortUrl = text(RssEditField.SortUrl)
        source.loginUrl = text(RssEditField.LoginUrl)
        source.loginUi = text(RssEditField.LoginUi)
        source.loginCheckJs = text(RssEditField.LoginCheckJs)
        source.coverDecodeJs = text(RssEditField.CoverDecodeJs)
        source.header = text(RssEditField.Header)
        source.variableComment = text(RssEditField.VariableComment)
        source.concurrentRate = text(RssEditField.ConcurrentRate)
        source.jsLib = text(RssEditField.JsLib)

        source.startHtml = text(RssEditField.StartHtml)
        source.startStyle = text(RssEditField.StartStyle)
        source.startJs = text(RssEditField.StartJs)
        source.preloadJs = text(RssEditField.PreloadJs)

        source.ruleArticles = text(RssEditField.RuleArticles)
        source.ruleNextPage = complete(RssEditField.RuleNextPage, source.ruleArticles, 2)
        source.ruleTitle = complete(RssEditField.RuleTitle, source.ruleArticles)
        source.rulePubDate = complete(RssEditField.RulePubDate, source.ruleArticles)
        source.ruleDescription = complete(RssEditField.RuleDescription, source.ruleArticles)
        source.ruleImage = complete(RssEditField.RuleImage, source.ruleArticles, 3)
        source.ruleLink = complete(RssEditField.RuleLink, source.ruleArticles)

        source.enableJs = state.values[RssEditField.EnableJs].isTrue()
        source.loadWithBaseUrl = state.values[RssEditField.LoadWithBaseUrl].isTrue()
        source.showWebLog = state.values[RssEditField.ShowWebLog].isTrue()
        source.cacheFirst = state.values[RssEditField.CacheFirst].isTrue()
        source.ruleContent = complete(RssEditField.RuleContent, source.ruleArticles)
        source.style = text(RssEditField.Style)
        source.injectJs = text(RssEditField.InjectJs)
        source.contentWhitelist = text(RssEditField.ContentWhitelist)
        source.contentBlacklist = text(RssEditField.ContentBlacklist)
        source.shouldOverrideUrlLoading = text(RssEditField.ShouldOverrideUrlLoading)
        return source
    }

    /**
     * 保存闸门：所有会写库的入口统一走这里。
     *
     * 地址没变时不查库（命中的就是本条源自身）；地址变了才查「另一条」是否已存在，
     * 命中先弹覆盖警告。查询本身出异常不能阻断保存，[onError] 照常放行。
     */
    fun requestSave(purpose: SavePurpose) {
        val source = currentSource()
        val url = source.sourceUrl
        if (url.isBlank() || url == entity?.sourceUrl) {
            performSave(source, purpose)
            return
        }
        execute {
            appDb.rssSourceDao.getByKey(url)
        }.onSuccess { existing ->
            if (existing != null) {
                pendingSource = source
                pendingPurpose = purpose
                _uiState.update {
                    it.copy(
                        dialog = RssEditDialog.OverwriteConfirm(
                            name = existing.sourceName.ifBlank { url },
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
     */
    private fun performSave(source: RssSource, purpose: SavePurpose) {
        pendingSaveCount++
        var settled = false
        fun settle(saved: RssSource?) {
            if (settled) return
            settled = true
            pendingSaveCount--
            if (saved != null) {
                savedOnce = true
                _events.tryEmit(RssEditEvent.Saved(saved, purpose))
            }
        }
        executeLazy {
            if (source.sourceUrl.isBlank() || source.sourceName.isBlank()) {
                throw NoStackTraceException(context.getString(R.string.non_null_name_url))
            }
            val oldSource = entity ?: RssSource()
            if (!source.equal(oldSource)) {
                source.lastUpdateTime = System.currentTimeMillis()
                if (oldSource.sortUrl != source.sortUrl) {
                    oldSource.removeSortCache()
                }
                if (oldSource.jsLib != source.jsLib) {
                    SharedJsScope.remove(oldSource.jsLib)
                }
            }
            val oldUrl = entity?.sourceUrl
            entity?.let { appDb.rssSourceDao.delete(it) }
            // 先落库再做附带迁移：迁移夹在 delete 与 insert 之间时，一旦抛异常
            // 新源写不进去而旧源已被删，源直接消失。
            // 目标地址命中「另一条」已存在订阅源时，先把被覆盖的送进回收站再 REPLACE 写入；
            // 以同步取自 intent 的原始地址判定是否原地更新，避免误回收自身。
            if (source.sourceUrl != originalUrl) {
                appDb.rssSourceDao.getByKey(source.sourceUrl)?.let { overwritten ->
                    SourceRecycleBinHelp.recycleRssSources(listOf(overwritten))
                }
            }
            appDb.rssSourceDao.insert(source)
            entity = source
            concurrentRecordMap.remove(source.sourceUrl)
            if (!oldUrl.isNullOrBlank() && oldUrl != source.sourceUrl) {
                runCatching {
                    appDb.rssStarDao.updateOrigin(source.sourceUrl, oldUrl)
                    appDb.rssArticleDao.updateOrigin(source.sourceUrl, oldUrl)
                    appDb.cacheDao.deleteSourceVariables(oldUrl)
                    AppCacheManager.clearSourceVariables()
                }.onFailure { it.printOnDebug() }
            }
            source
        }.onSuccess { saved ->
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
    fun prepareVariable(source: RssSource) {
        execute {
            val comment = source.getDisplayVariableComment("源变量可在js中通过source.getVariable()获取")
            val variable = source.getVariable()
            Triple(context.getString(R.string.set_source_variable), variable, comment)
        }.onSuccess { (title, variable, comment) ->
            _events.tryEmit(
                RssEditEvent.ShowVariable(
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
            GSON.fromJsonObject<RssSource>(json).getOrThrow()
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
                applySourceText(text)
            }
        }.onError {
            context.toastOnUi(it.localizedMessage)
        }
    }

    /** 二维码导入；与粘贴共用解析路径。 */
    fun importSource(text: String) = applySourceText(text)

    private fun applySourceText(text: String) {
        execute {
            GSON.fromJsonArrayOrObject<RssSource>(text.trim()).getOrThrow().firstOrNull()
                ?: throw NoStackTraceException("格式不对")
        }.onSuccess { source ->
            _uiState.update { it.withSource(source) }
        }.onError {
            context.toastOnUi(it.localizedMessage)
        }
    }

    fun clearCookie(url: String) {
        execute {
            CookieStore.removeCookie(url)
        }
    }
}

/** 把实体铺进表单；[RssSource] 的 `equals` 只比主键，这里必须逐字段读。 */
private fun RssSourceEditUiState.withSource(source: RssSource?): RssSourceEditUiState {
    val rs = source ?: RssSource()
    val values = HashMap<RssEditField, String>(RssEditField.entries.size)
    RssEditField.entries.forEach { field -> values[field] = rs.valueFor(field) }
    return copy(
        values = values,
        enabled = rs.enabled,
        singleUrl = rs.singleUrl,
        enabledCookieJar = rs.enabledCookieJar == true,
        preload = rs.preload,
        // 旧版是「下标越界归零」而不是夹到边界，这里保持一致
        typeIndex = if (rs.type in 0..2) rs.type else 0,
        articleStyleIndex = if (rs.articleStyle in 0..4) rs.articleStyle else 0,
    )
}

/** 实体字段 → 表单文本。复选框也转成字符串，与旧 `EditEntity.value` 同构。 */
private fun RssSource.valueFor(field: RssEditField): String = when (field) {
    RssEditField.SourceName -> sourceName
    RssEditField.SourceUrl -> sourceUrl
    RssEditField.SourceIcon -> sourceIcon
    RssEditField.SourceGroup -> sourceGroup.orEmpty()
    RssEditField.SourceComment -> sourceComment.orEmpty()
    RssEditField.SearchUrl -> searchUrl.orEmpty()
    RssEditField.SortUrl -> sortUrl.orEmpty()
    RssEditField.LoginUrl -> loginUrl.orEmpty()
    RssEditField.LoginUi -> loginUi.orEmpty()
    RssEditField.LoginCheckJs -> loginCheckJs.orEmpty()
    RssEditField.CoverDecodeJs -> coverDecodeJs.orEmpty()
    RssEditField.Header -> header.orEmpty()
    RssEditField.VariableComment -> variableComment.orEmpty()
    RssEditField.ConcurrentRate -> concurrentRate.orEmpty()
    RssEditField.JsLib -> jsLib.orEmpty()
    RssEditField.StartHtml -> startHtml.orEmpty()
    RssEditField.StartStyle -> startStyle.orEmpty()
    RssEditField.StartJs -> startJs.orEmpty()
    RssEditField.PreloadJs -> preloadJs.orEmpty()
    RssEditField.RuleArticles -> ruleArticles.orEmpty()
    RssEditField.RuleNextPage -> ruleNextPage.orEmpty()
    RssEditField.RuleTitle -> ruleTitle.orEmpty()
    RssEditField.RulePubDate -> rulePubDate.orEmpty()
    RssEditField.RuleDescription -> ruleDescription.orEmpty()
    RssEditField.RuleImage -> ruleImage.orEmpty()
    RssEditField.RuleLink -> ruleLink.orEmpty()
    RssEditField.EnableJs -> enableJs.toString()
    RssEditField.LoadWithBaseUrl -> loadWithBaseUrl.toString()
    RssEditField.ShowWebLog -> showWebLog.toString()
    RssEditField.CacheFirst -> cacheFirst.toString()
    RssEditField.RuleContent -> ruleContent.orEmpty()
    RssEditField.Style -> style.orEmpty()
    RssEditField.InjectJs -> injectJs.orEmpty()
    RssEditField.ContentWhitelist -> contentWhitelist.orEmpty()
    RssEditField.ContentBlacklist -> contentBlacklist.orEmpty()
    RssEditField.ShouldOverrideUrlLoading -> shouldOverrideUrlLoading.orEmpty()
}
