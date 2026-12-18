package io.legado.app.ui.rss.read

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Bundle
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebChromeClient.FileChooserParams
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.script.rhino.runScriptWithContext
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.constant.AppConst
import io.legado.app.constant.AppConst.imagePathKey
import io.legado.app.constant.AppLog
import io.legado.app.exception.NoStackTraceException
import io.legado.app.help.WebCacheManager
import io.legado.app.help.config.AppConfig
import io.legado.app.help.http.CookieManager
import io.legado.app.help.http.newCallResponse
import io.legado.app.help.http.okHttpClient
import io.legado.app.help.http.text
import io.legado.app.help.webView.PooledWebView
import io.legado.app.help.webView.WebFileChooserHelper
import io.legado.app.help.webView.WebJsExtensions
import io.legado.app.help.webView.WebJsExtensions.Companion.JS_INJECTION
import io.legado.app.help.webView.WebJsExtensions.Companion.JS_URL
import io.legado.app.help.webView.WebJsExtensions.Companion.basicJs
import io.legado.app.help.webView.WebJsExtensions.Companion.nameBasic
import io.legado.app.help.webView.WebJsExtensions.Companion.nameCache
import io.legado.app.help.webView.WebJsExtensions.Companion.nameJava
import io.legado.app.help.webView.WebJsExtensions.Companion.nameSource
import io.legado.app.help.webView.WebJsExtensions.Companion.nameUrl
import io.legado.app.help.webView.WebViewPool
import io.legado.app.help.webView.WebViewPool.BLANK_HTML
import io.legado.app.help.webView.WebViewPool.DATA_HTML
import io.legado.app.lib.dialogs.SelectItem
import io.legado.app.lib.dialogs.selector
import io.legado.app.model.Download
import io.legado.app.model.VideoPlay
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.ui.association.OnLineImportActivity
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.login.SourceLoginActivity
import io.legado.app.ui.rss.article.ReadRecordDialog
import io.legado.app.ui.rss.favorites.RssFavoritesDialog
import io.legado.app.ui.rss.source.edit.RssSourceEditActivity
import io.legado.app.ui.widget.dialog.CookieViewerDialog
import io.legado.app.utils.ACache
import io.legado.app.utils.NetworkUtils
import io.legado.app.utils.StartActivityContract
import io.legado.app.utils.hideSoftInput
import io.legado.app.utils.isTrue
import io.legado.app.utils.keepScreenOn
import io.legado.app.utils.longSnackbar
import io.legado.app.utils.openUrl
import io.legado.app.utils.share
import io.legado.app.utils.shouldHideSoftInput
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.splitNotBlank
import io.legado.app.utils.startActivity
import io.legado.app.utils.textArray
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.toggleSystemBar
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.apache.commons.text.StringEscapeUtils
import org.jsoup.Jsoup
import splitties.systemservices.powerManager
import java.io.ByteArrayInputStream
import java.lang.ref.WeakReference
import java.net.URLDecoder
import java.util.regex.PatternSyntaxException
import androidx.core.graphics.createBitmap

/**
 * 订阅文章阅读页。
 *
 * 页面壳是 Compose（[ReadRssScreen]：顶栏 / 进度线 / 页内查找栏），内容仍是 WebView：
 * 宿主在 [onActivityCreated] 里先搭好 `webContentRoot` 的两层容器（WebView 层与网页全屏
 * 视频层），再交给 `AndroidView` 承载——JS 桥、前进后退、拦截规则、文件上传全部留在本类，
 * Compose 侧不碰 WebView 实例（与内置浏览器 `WebViewActivity` 同一套路）。
 *
 * 三种加载方式（正文 / 详情页 URL / 启动页 HTML）由 [ReadRssViewModel] 在三个 LiveData 上
 * 各发一次，本类只负责把它落到 WebView 上。
 */
class ReadRssActivity :
    BaseComposeActivity(),
    RssFavoritesDialog.Callback {

    private val viewModel by viewModels<ReadRssViewModel>()

    /** 顶栏 / 进度线 / 查找栏的可画状态，WebView 自身的状态不在这里 */
    private var state by mutableStateOf(ReadRssUiState())

    /** WebView 与网页全屏视频的稳定容器，`AndroidView(factory)` 只是把它们挂进组合 */
    private lateinit var webContentRoot: FrameLayout
    private lateinit var webViewContainer: FrameLayout
    private lateinit var customWebViewContainer: FrameLayout

    private lateinit var pooledWebView: PooledWebView
    private lateinit var currentWebView: WebView

    private var isFullscreen = false
    private var wasScreenOff = false
    private var customWebViewCallback: WebChromeClient.CustomViewCallback? = null
    private var interfaceInjected: String? = null
    private var needClearHistory = true
    private var erudaEnabled = false
    private var mutePlayToastShown = false
    private val selectImageDir = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            ACache.get().put(imagePathKey, uri.toString())
            viewModel.saveImage(it.value, uri)
        }
    }

    // 网页 <input type="file"> 上传统一处理，与内置浏览器 WebViewActivity 共用同一份实现
    // 单 URL 订阅源（singleUrl）是直接把网页加载进本页 WebView，同样需要支持上传
    private val fileChooserHelper = WebFileChooserHelper(this)

    /**
     * 当前是否加载的是本地 HTML（startHtml 启动页 / 文章详情），用于决定是否注入基础 JS 桥。
     * 本地 HTML 即便源没有 preloadJs 也要注入（对齐 WebViewActivity 的 localHtml 注入），
     * 真实网页（单 URL）仅在源配置了 preloadJs 时才注入，避免把 java 桥暴露给第三方站点。
     */
    private var localHtmlLoaded = false
    private val rssJsExtensions by lazy { RssJsExtensions(this, viewModel.rssSource) }

    private val refreshNameList: MutableList<String> by lazy { mutableListOf() }
    private var findCurrentIndex = 0
    private var findTotalCount = 0

    private val editSourceResult = registerForActivityResult(
        StartActivityContract(RssSourceEditActivity::class.java),
    ) {
        if (it.resultCode == RESULT_OK) {
            refresh()
        }
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        // 先把两层容器搭好：Compose 只负责把 webContentRoot 挂进组合，容器内的一切仍是 View
        webContentRoot = FrameLayout(this)
        webViewContainer = FrameLayout(this)
        customWebViewContainer = FrameLayout(this)
        webContentRoot.addView(
            webViewContainer,
            FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT),
        )
        webContentRoot.addView(
            customWebViewContainer,
            FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT),
        )
        pooledWebView = WebViewPool.acquire(this)
        currentWebView = pooledWebView.realWebView
        webViewContainer.addView(
            currentWebView,
            FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT),
        )

        viewModel.upStarMenuData.observe(this) { upStarMenu() }
        viewModel.upTtsMenuData.observe(this) { state = state.copy(ttsPlaying = it) }
        viewModel.upTitleData.observe(this) { state = state.copy(title = it) }
        initWebView()
        initLiveData()
        viewModel.initData(intent)
        currentWebView.clearHistory()
    }

    @Composable
    override fun ComposeContent() {
        ReadRssScreen(
            state = state,
            actions = remember { buildActions() },
            webContentRoot = webContentRoot,
        )
    }

    private fun buildActions() = ReadRssActions(
        // 顶栏返回沿用旧版 TitleBar 的 Up：直接关页，不退网页历史
        onBack = { supportFinishAfterTransition() },
        onSystemBack = { handleSystemBack() },
        onRefresh = { refresh() },
        onOpenFind = { state = state.copy(findBarVisible = true) },
        onFindQueryChange = { state = state.copy(findQuery = it) },
        onFindSubmit = { performSearch(state.findQuery.trim()) },
        onFindPrev = { if (findTotalCount > 0) navigateHighlight(findCurrentIndex - 2) },
        onFindNext = { if (findTotalCount > 0) navigateHighlight(findCurrentIndex) },
        onCloseFind = { hideFindBar() },
        onFavorite = { toggleFavorite() },
        onShare = { shareCurrent() },
        onReadAloud = { readAloud() },
        onLogin = { openLogin() },
        onOpenInBrowser = { openInBrowser() },
        onEditSource = { editSource() },
        onViewCookie = { viewCookie() },
        onShowLog = { showDialogFragment<AppLogDialog>() },
        onToggleWebDebug = { toggleEruda() },
        onReadRecord = { showDialogFragment(ReadRecordDialog(viewModel.rssSource?.sourceUrl)) },
    )

    private fun refresh() {
        if (viewModel.rssSource?.singleUrl == true) {
            // 刷新时强制走网络，避免 WebView 磁盘缓存命中旧资源（视频/图片等）
            currentWebView.settings.cacheMode = WebSettings.LOAD_NO_CACHE
            currentWebView.reload()
            return
        }
        currentWebView.title?.let {
            refreshNameList.add(it)
        }
        // 刷新时强制走网络，避免 WebView 磁盘缓存命中旧资源（视频/图片等）
        currentWebView.settings.cacheMode = WebSettings.LOAD_NO_CACHE
        viewModel.refresh {
            state = state.copy(progressVisible = true, progress = 30)
        }
    }

    private val clearHighlightJs = """
        (function(){
            document.querySelectorAll('.legado-hl').forEach(function(e){
                e.replaceWith(document.createTextNode(e.textContent || ''));
            });
            if(document.body) document.body.normalize();
            return 0;
        })()
    """.trimIndent()

    private fun performSearch(query: String) {
        if (query.isEmpty()) return
        val escaped = query
            .replace("\\", "\\\\")
            .replace("'", "\\'")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("$", "\\$")
        val js = """
            (function(){
                document.querySelectorAll('.legado-hl').forEach(function(e){
                    e.replaceWith(document.createTextNode(e.textContent || ''));
                });
                if(document.body) document.body.normalize();
                var q='$escaped', count=0;
                var re=new RegExp(q.replace(/[.*+?^${'$'}{}()|[\]\\]/g,'\\$&'),'gi');
                function walk(n){
                    if(n.nodeType===3){
                        var t=n.textContent;
                        re.lastIndex=0;
                        if(re.test(t)){
                            re.lastIndex=0;
                            var s=document.createElement('span');
                            s.className='legado-hl';
                            s.innerHTML=t.replace(re,'<mark style="background:#ffeb3b;color:#000">$&</mark>');
                            n.parentNode.replaceChild(s,n);
                            count++;
                        }
                        re.lastIndex=0;
                    }else if(n.nodeType===1&&n.nodeName!=='SCRIPT'&&n.nodeName!=='STYLE'&&n.nodeName!=='MARK'){
                        for(var i=0;i<n.childNodes.length;i++) walk(n.childNodes[i]);
                    }
                }
                walk(document.body);
                var marks=document.querySelectorAll('.legado-hl mark');
                return marks.length;
            })()
        """.trimIndent()
        currentWebView.evaluateJavascript(js) { result ->
            val count = result.toIntOrNull() ?: 0
            findTotalCount = count
            findCurrentIndex = if (count > 0) 1 else 0
            if (count > 0) {
                state = state.copy(findCountText = "$findCurrentIndex / $count")
                navigateHighlight(0)
            } else {
                state = state.copy(findCountText = getString(R.string.query_no_result))
            }
        }
    }

    private fun navigateHighlight(index: Int) {
        val js = """
            (function(){
                var marks=document.querySelectorAll('.legado-hl mark');
                if(marks.length===0) return 0;
                var i=$index % marks.length;
                if(i<0) i=marks.length+i;
                marks[i].scrollIntoView({block:'center'});
                marks.forEach(function(m){m.style.outline=''});
                marks[i].style.outline='2px solid #1976D2';
                return i+1;
            })()
        """.trimIndent()
        currentWebView.evaluateJavascript(js) { result ->
            val current = result.toIntOrNull() ?: 0
            if (current > 0) {
                findCurrentIndex = current
                state = state.copy(findCountText = "$findCurrentIndex / $findTotalCount")
            }
        }
    }

    private fun hideFindBar() {
        state = state.copy(findBarVisible = false, findQuery = "", findCountText = "")
        currentWebView.evaluateJavascript(clearHighlightJs, null)
    }

    /**
     * 系统返回：查找栏 → 网页全屏 → 网页历史 → 关页。
     *
     * 历史这段保留旧版「按标题/链接跳过刷新产生的重复记录」的算法：刷新会往历史里压一条
     * 同地址的新记录，直接 `goBack()` 会原地打转（表现为返回不灵）。
     */
    private fun handleSystemBack() {
        if (state.findBarVisible) {
            hideFindBar()
            return
        }
        if (customWebViewContainer.childCount > 0) {
            customWebViewCallback?.onCustomViewHidden()
            return
        }
        if (currentWebView.canGoBack()) {
            val list = currentWebView.copyBackForwardList()
            val size = list.size
            if (size == 1) {
                finish()
                return
            }
            val currentIndex = list.currentIndex
            val currentItem = list.currentItem
            val currentUrl = currentItem?.originalUrl ?: BLANK_HTML
            val currentTitle = currentItem?.title
            var steps = 1
            for (i in currentIndex - 1 downTo 0) {
                val item = list.getItemAtIndex(i)
                val itemTitle = item.title
                val index = refreshNameList.indexOf(itemTitle)
                if (index != -1) {
                    refreshNameList.removeAt(index)
                    steps++
                    continue
                }
                val itemUrl = item.originalUrl
                if (itemUrl == BLANK_HTML) {
                    finish()
                    return
                }
                if (itemUrl != currentUrl || itemTitle != currentTitle) {
                    break
                }
                if (currentUrl == DATA_HTML) {
                    break
                }
                steps++
            }
            if (steps == size) {
                finish()
                return
            }
            currentWebView.goBackOrForward(-steps)
            return
        }
        finish()
    }

    private fun toggleFavorite() {
        viewModel.addFavorite()
        viewModel.rssArticle?.let {
            showDialogFragment(RssFavoritesDialog(it))
        }
    }

    private fun shareCurrent() {
        currentWebView.url?.let {
            share(it)
        } ?: viewModel.rssArticle?.let {
            share(it.link)
        } ?: toastOnUi(R.string.null_url)
    }

    private fun openInBrowser() {
        currentWebView.url?.let {
            openUrl(it)
        } ?: toastOnUi(R.string.null_url)
    }

    private fun viewCookie() {
        currentWebView.url?.let {
            showDialogFragment(CookieViewerDialog(it))
        } ?: toastOnUi(R.string.null_url)
    }

    private fun openLogin() {
        startActivity<SourceLoginActivity> {
            putExtra("type", "rssSource")
            putExtra("key", viewModel.rssSource?.sourceUrl)
        }
    }

    private fun editSource() {
        viewModel.rssSource?.sourceUrl?.let {
            editSourceResult.launch {
                putExtra("sourceUrl", it)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        state = state.copy(progressVisible = true, progress = 30)
        setIntent(intent)
        viewModel.initData(intent)
    }

    /**
     * 点到输入框以外的地方就收起输入法（旧版同口径）。
     *
     * 页内查找栏是 Compose 画的，输入框失焦不会自动收键盘；这里在 Activity 层拦一次
     * ACTION_DOWN，仍然按「落点不在当前焦点视图内」来判断，和旧版行为一致。
     */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.action == MotionEvent.ACTION_DOWN) {
            currentFocus?.let {
                if (it.shouldHideSoftInput(ev)) {
                    it.hideSoftInput()
                }
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    @Suppress("DEPRECATION")
    @SuppressLint("SwitchIntDef")
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        when (newConfig.orientation) {
            Configuration.ORIENTATION_LANDSCAPE -> {
                window.clearFlags(WindowManager.LayoutParams.FLAG_FORCE_NOT_FULLSCREEN)
                window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            }

            Configuration.ORIENTATION_PORTRAIT -> {
                window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
                window.addFlags(WindowManager.LayoutParams.FLAG_FORCE_NOT_FULLSCREEN)
            }
        }
    }

    override fun updateFavorite(title: String?, group: String?) {
        viewModel.rssArticle?.let {
            if (title != null) {
                it.title = title
            }
            if (group != null) {
                it.group = group
            }
        }
        viewModel.updateFavorite()
    }

    override fun deleteFavorite() {
        viewModel.delFavorite()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun initWebView() {
        currentWebView.webChromeClient = CustomWebChromeClient()
        // 添加屏幕方向控制，网页关闭，openUI
        currentWebView.addJavascriptInterface(JSInterface(this), nameBasic)
        currentWebView.webViewClient = CustomWebViewClient()
        currentWebView.setOnLongClickListener {
            val hitTestResult = currentWebView.hitTestResult
            if (hitTestResult.type == WebView.HitTestResult.IMAGE_TYPE ||
                hitTestResult.type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE
            ) {
                hitTestResult.extra?.let { webPic ->
                    selector(
                        arrayListOf(
                            SelectItem(getString(R.string.action_save), "save"),
                            SelectItem(getString(R.string.select_folder), "selectFolder"),
                        ),
                    ) { _, charSequence, _ ->
                        when (charSequence.value) {
                            "save" -> saveImage(webPic)
                            "selectFolder" -> selectSaveFolder(null)
                        }
                    }
                    return@setOnLongClickListener true
                }
            }
            return@setOnLongClickListener false
        }
        currentWebView.setDownloadListener { url, _, contentDisposition, _, _ ->
            var fileName = URLUtil.guessFileName(url, contentDisposition, null)
            fileName = URLDecoder.decode(fileName, "UTF-8")
            currentWebView.longSnackbar(fileName, getString(R.string.action_download)) {
                Download.start(this, url, fileName, currentWebView.url)
            }
        }
    }

    private fun saveImage(webPic: String) {
        val path = ACache.get().getAsString(imagePathKey)
        if (path.isNullOrEmpty()) {
            selectSaveFolder(webPic)
        } else {
            viewModel.saveImage(webPic, path.toUri())
        }
    }

    private fun selectSaveFolder(webPic: String?) {
        val default = arrayListOf<SelectItem<Int>>()
        val path = ACache.get().getAsString(imagePathKey)
        if (!path.isNullOrEmpty()) {
            default.add(SelectItem(path, -1))
        }
        selectImageDir.launch {
            otherActions = default
            value = webPic
        }
    }

    /**
     * 初始化LiveData观察者
     * 订阅源加载有三种方式：
     * 1. contentLiveData - 直接加载正文内容（最常用）
     * 2. urlLiveData - 加载文章详情页URL
     * 3. htmlLiveData - 加载启动页HTML
     */
    @SuppressLint("SetJavaScriptEnabled")
    private fun initLiveData() {
        /**
         * 方式1: contentLiveData
         * 加载文章的正文内容，通过 clHtml 方法处理后直接加载到WebView
         * 适用于：订阅源有 ruleContent 规则的情况
         */
        viewModel.contentLiveData.observe(this) { content ->
            viewModel.rssArticle?.let {
                upWebviewSettings()
                localHtmlLoaded = viewModel.hasPreloadJs
                initJavascriptInterface()
                val rssSource = viewModel.rssSource
                val html = viewModel.clHtml(content, rssSource?.style)
                val url = NetworkUtils.getAbsoluteURL(it.origin, it.link).substringBefore("@js")
                val baseUrl = if (rssSource?.loadWithBaseUrl == false) null else url
                currentWebView.loadDataWithBaseURL(
                    baseUrl,
                    html,
                    "text/html",
                    "utf-8",
                    url,
                )
            }
        }
        /**
         * 方式2: urlLiveData
         * 直接加载文章详情页URL，WebView会请求真实网页
         * 适用于：订阅源没有 ruleContent 规则，需要直接展示原网页
         */
        viewModel.urlLiveData.observe(this) { urlState ->
            upWebviewSettings(urlState.getUserAgent())
            localHtmlLoaded = false
            initJavascriptInterface()
            CookieManager.applyToWebView(urlState.url)
            currentWebView.loadUrl(urlState.url, urlState.headerMap)
        }
        /**
         * 方式3: htmlLiveData
         * 加载自定义的启动页HTML（如分类导航页）
         * 适用于：订阅源设置了 startHtml 启动页
         */
        viewModel.htmlLiveData.observe(this) { html ->
            viewModel.rssSource?.let {
                upWebviewSettings()
                localHtmlLoaded = true
                initJavascriptInterface()
                // baseUrl 必须是合法 http(s) 地址：sourceUrl 常被用作自定义 key（并非 URL），
                // 非法 baseUrl 会让 Chromium 按 data: 方式加载，页面 origin 变为 opaque，
                // localStorage 被禁（SecurityError）导致页面脚本中断——表现为上传文件等交互无反应。
                // 此时回退到本地占位 origin，保证页面 JS 环境完整。
                val baseUrl = it.sourceUrl.takeIf { url ->
                    it.loadWithBaseUrl && (url.startsWith("http://") || url.startsWith("https://"))
                } ?: "https://localhost/"
                currentWebView.loadDataWithBaseURL(
                    baseUrl,
                    html,
                    "text/html",
                    "utf-8",
                    it.sourceUrl,
                )
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun upWebviewSettings(userAgent: String? = null) {
        viewModel.rssSource?.let { s ->
            currentWebView.settings.run {
                userAgentString = userAgent ?: viewModel.headerMap[AppConst.UA_NAME] ?: AppConfig.userAgent
                javaScriptEnabled = s.enableJs
                cacheMode = if (s.cacheFirst) WebSettings.LOAD_CACHE_ELSE_NETWORK else WebSettings.LOAD_DEFAULT
            }
        }
    }

    private fun initJavascriptInterface() {
        viewModel.rssSource?.let {
            if (interfaceInjected != it.sourceUrl) {
                interfaceInjected = it.sourceUrl
                // 本地 HTML（startHtml 启动页 / 文章详情）即便源没有 preloadJs 也要注入基础 JS 桥，
                // 否则页面依赖的 java/ajaxAwait 等缺失（如工具类网页上传后无反应）；
                // 真实网页（单 URL）仅在源配置了 preloadJs 时才注入，避免把桥暴露给第三方站点。
                if (!viewModel.hasPreloadJs && !localHtmlLoaded) return
                val webJsExtensions = WebJsExtensions(it, this, currentWebView)
                currentWebView.addJavascriptInterface(webJsExtensions, nameJava)
                currentWebView.addJavascriptInterface(it, nameSource)
                currentWebView.addJavascriptInterface(WebCacheManager, nameCache)
            }
        }
    }

    /** 收藏态与「登录」菜单项的可见性一起刷新：两者都要等源/文章读库完成才有值 */
    private fun upStarMenu() {
        state = state.copy(
            isFavorite = viewModel.rssStar != null,
            canLogin = !viewModel.rssSource?.loginUrl.isNullOrBlank(),
        )
    }

    private fun toggleEruda() {
        erudaEnabled = !erudaEnabled
        val erudaScript = if (erudaEnabled) {
            """
            (function() {
                var script = document.createElement('script');
                script.src = 'https://cdn.jsdelivr.net/npm/eruda@3.0.1/eruda.min.js';
                document.body.appendChild(script);
                script.onload = function() { eruda.init(); }
            })();
            """.trimIndent()
        } else {
            """
            (function() {
                var el = document.querySelector('div[data-eruda]');
                if (el) el.parentNode.removeChild(el);
                var el2 = document.querySelector('script[src*="eruda"]');
                if (el2) el2.parentNode.removeChild(el2);
                if (window.eruda) { eruda.destroy(); delete window.eruda; }
            })();
            """.trimIndent()
        }
        currentWebView.evaluateJavascript(erudaScript, null)
        if (erudaEnabled) {
            toastOnUi(R.string.eruda_enabled)
        } else {
            toastOnUi(R.string.eruda_disabled)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun readAloud() {
        if (viewModel.tts?.isSpeaking == true) {
            viewModel.tts?.stop()
            state = state.copy(ttsPlaying = false)
        } else {
            currentWebView.settings.javaScriptEnabled = true
            currentWebView.evaluateJavascript("document.documentElement.outerHTML") {
                val html = StringEscapeUtils.unescapeJson(it).replace("^\"|\"$".toRegex(), "")
                viewModel.readAloud(
                    Jsoup.parse(html).textArray().joinToString("\n"),
                )
            }
        }
    }

    override fun onPause() {
        super.onPause()
        if (powerManager.isInteractive) {
            wasScreenOff = false
            currentWebView.onPause()
        } else {
            wasScreenOff = true
        }
    }

    override fun onResume() {
        super.onResume()
        if (!wasScreenOff) {
            currentWebView.onResume()
        }
    }

    override fun onDestroy() {
        // 取消挂起的文件选择回调并清理拍照临时目录
        fileChooserHelper.onDestroy()
        WebViewPool.release(pooledWebView)
        super.onDestroy()
    }

    @Suppress("unused")
    private class JSInterface(activity: ReadRssActivity) {
        private val activityRef: WeakReference<ReadRssActivity> = WeakReference(activity)

        @JavascriptInterface
        fun lockOrientation(orientation: String) {
            val ctx = activityRef.get()
            if (ctx != null && ctx.isFullscreen && !ctx.isFinishing && !ctx.isDestroyed) {
                ctx.runOnUiThread {
                    ctx.requestedOrientation = when (orientation) {
                        "portrait", "portrait-primary" -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        "portrait-secondary" -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT
                        "landscape" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE // 横屏且受重力控制正反
                        "landscape-primary" -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE // 正向横屏
                        "landscape-secondary" -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE // 反向横屏
                        "any", "unspecified" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR
                        else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    }
                }
            }
        }

        @JavascriptInterface
        fun onCloseRequested() {
            val ctx = activityRef.get()
            if (ctx != null && !ctx.isFinishing && !ctx.isDestroyed) {
                ctx.runOnUiThread {
                    ctx.finish()
                }
            }
        }
    }

    inner class CustomWebChromeClient : WebChromeClient() {
        override fun getDefaultVideoPoster(): Bitmap = super.getDefaultVideoPoster() ?: createBitmap(100, 100)

        override fun onProgressChanged(view: WebView?, newProgress: Int) {
            super.onProgressChanged(view, newProgress)
            state = state.copy(progress = newProgress, progressVisible = newProgress != 100)
        }

        override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
            isFullscreen = true
            webViewContainer.visibility = View.INVISIBLE
            if (view != null) {
                customWebViewContainer.addView(
                    view,
                    FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT),
                )
            }
            customWebViewCallback = callback
            keepScreenOn(true)
            toggleSystemBar(false)
            // 顶栏收起：内容区铺满整屏，网页全屏视频才不会被顶栏切掉一截
            state = state.copy(topBarVisible = false)
            if (viewModel.rssSource?.enableJs == false) {
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR
            }
        }

        override fun onHideCustomView() {
            isFullscreen = false
            customWebViewContainer.removeAllViews()
            webViewContainer.visibility = View.VISIBLE
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            keepScreenOn(false)
            toggleSystemBar(true)
            state = state.copy(topBarVisible = true)
        }

        /* 处理网页 <input type="file"> 文件上传 */
        override fun onShowFileChooser(
            webView: WebView?,
            filePathCallback: ValueCallback<Array<Uri>>?,
            fileChooserParams: FileChooserParams?,
        ): Boolean {
            return fileChooserHelper.onShowFileChooser(filePathCallback, fileChooserParams)
        }

        /* 覆盖window.close() */
        override fun onCloseWindow(window: WebView?) {
            finish()
        }

        /* 监听网页日志 */
        override fun onConsoleMessage(consoleMessage: ConsoleMessage): Boolean {
            viewModel.rssSource?.let { source ->
                if (source.showWebLog) {
                    val messageLevel = consoleMessage.messageLevel().name
                    val message = consoleMessage.message()
                    AppLog.put(
                        "${source.getTag()}$messageLevel: $message",
                        NoStackTraceException("\n${message}\n- Line ${consoleMessage.lineNumber()} of ${consoleMessage.sourceId()}"),
                    )
                    return true
                }
            }
            return false
        }
    }

    inner class CustomWebViewClient : WebViewClient() {

        override fun shouldOverrideUrlLoading(
            view: WebView,
            request: WebResourceRequest,
        ): Boolean = shouldOverrideUrlLoading(request.url)

        @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION", "KotlinRedundantDiagnosticSuppress")
        override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean = shouldOverrideUrlLoading(url.toUri())

        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
            if (needClearHistory) {
                needClearHistory = false
                currentWebView.clearHistory() // 清除历史
            }
            super.onPageStarted(view, url, favicon)
            currentWebView.evaluateJavascript(basicJs, null)
        }

        private var jsInjected = false

        /**
         * * 如果有黑名单,黑名单匹配返回空白,
         * 没有黑名单再判断白名单,在白名单中的才通过,
         * 都没有不做处理
         * 拦截WebView的资源请求，处理以下逻辑：
         * 1. 主框架请求 + 有预注入JS → 通过OkHttp下载HTML并注入JS脚本
         * 2. JS注入请求 → 返回预注入的JS代码（包含Promise封装的异步函数）
         * 3. 黑名单匹配 → 返回空白资源
         * 4. 白名单不匹配 → 返回空白资源
         * 5. 其他请求 → 放行
         */
        override fun shouldInterceptRequest(
            view: WebView,
            request: WebResourceRequest,
        ): WebResourceResponse? {
            val url = request.url.toString()
            val source = viewModel.rssSource ?: return super.shouldInterceptRequest(view, request)

            // 1. 主框架请求 + 有预注入JS：通过OkHttp下载并注入JS
            if (request.isForMainFrame) {
                if (viewModel.hasPreloadJs) {
                    jsInjected = false
                    // data:text/html 和 POST 请求跳过处理
                    if (url.startsWith("data:text/html;") || request.method == "POST") {
                        return super.shouldInterceptRequest(view, request)
                    }
                    // 异步下载并修改HTML内容
                    return runBlocking(IO) {
                        getModifiedContentWithJs(url, request) ?: super.shouldInterceptRequest(view, request)
                    }
                }
            }
            // 2. JS注入请求：返回预注入的JS代码
            else if (!jsInjected && url == nameUrl) {
                jsInjected = true
                val preloadJs = source.preloadJs ?: ""
                // JS_INJECTION：包含ajaxAwait、downloadFileAwait等Promise封装的异步函数
                val injectionContent = "(() => {$JS_INJECTION\n$preloadJs\n})();"
                return WebResourceResponse(
                    "text/javascript",
                    "utf-8",
                    ByteArrayInputStream(injectionContent.toByteArray()),
                )
            }

            // 3. 黑名单检查：匹配则返回空白资源
            val blacklist = source.contentBlacklist?.splitNotBlank(",")
            if (!blacklist.isNullOrEmpty()) {
                blacklist.forEach {
                    try {
                        if (url.startsWith(it) || url.matches(it.toRegex())) {
                            return createEmptyResource()
                        }
                    } catch (e: PatternSyntaxException) {
                        AppLog.put("黑名单规则正则语法错误 源名称:${source.sourceName} 正则:$it", e)
                    }
                }
            } else {
                val whitelist = source.contentWhitelist?.splitNotBlank(",")
                if (!whitelist.isNullOrEmpty()) {
                    whitelist.forEach {
                        try {
                            if (url.startsWith(it) || url.matches(it.toRegex())) {
                                return super.shouldInterceptRequest(view, request)
                            }
                        } catch (e: PatternSyntaxException) {
                            val msg = "白名单规则正则语法错误 源名称:${source.sourceName} 正则:$it"
                            AppLog.put(msg, e)
                        }
                    }
                    return createEmptyResource()
                }
            }
            return super.shouldInterceptRequest(view, request)
        }

        /**
         * 通过OkHttp下载HTML并注入预注入JS脚本
         *
         * 流程：
         * 1. 通过OkHttp下载网页内容
         * 2. 解析HTML，找到<head>标签
         * 3. 在<head>标签后插入JS脚本标签（JS_URL）
         * 4. WebView加载时会拦截这个JS请求，返回预注入的JS代码
         *
         * @param url 网页URL
         * @param request 原始请求
         * @return 修改后的HTML响应
         */
        private suspend fun getModifiedContentWithJs(url: String, request: WebResourceRequest): WebResourceResponse? {
            try {
                // 发送OkHttp请求，携带Cookie和原始请求头
                val cookie = webCookieManager.getCookie(url)
                val res = okHttpClient.newCallResponse {
                    url(url)
                    method(request.method, null)
                    if (!cookie.isNullOrEmpty()) {
                        addHeader("Cookie", cookie)
                    }
                    request.requestHeaders?.forEach { (key, value) ->
                        addHeader(key, value)
                    }
                }

                // 保存Set-Cookie
                res.headers("Set-Cookie").forEach { setCookie ->
                    webCookieManager.setCookie(url, setCookie)
                }

                // 解析响应内容
                val body = res.body
                val contentType = body.contentType()
                val mimeType = contentType?.toString()?.substringBefore(";") ?: "text/html"
                val charset = contentType?.charset() ?: Charsets.UTF_8
                val charsetSre = charset.name()

                // 在HTML的<head>标签后插入JS脚本标签
                val bodyText = body.text().let { originalText ->
                    val headIndex = originalText.indexOf("<head", ignoreCase = true)
                    if (headIndex >= 0) {
                        val closingHeadIndex = originalText.indexOf('>', startIndex = headIndex)
                        if (closingHeadIndex >= 0) {
                            val insertPos = closingHeadIndex + 1
                            // JS_URL 是用于触发JS注入的假URL，格式：<script src="xxx"></script>
                            StringBuilder(originalText).insert(insertPos, JS_URL).toString()
                        } else {
                            originalText
                        }
                    } else {
                        originalText
                    }
                }

                return WebResourceResponse(
                    mimeType,
                    charsetSre,
                    ByteArrayInputStream(bodyText.toByteArray(charset)),
                )
            } catch (_: Exception) {
                return null
            }
        }

        /**
         * 页面加载完成回调
         * 更新标题栏
         */
        override fun onPageFinished(view: WebView, url: String) {
            super.onPageFinished(view, url)

            // 页面加载完成后恢复订阅源配置的缓存模式（刷新时临时设为 LOAD_NO_CACHE）
            viewModel.rssSource?.let {
                view.settings.cacheMode =
                    if (it.cacheFirst) WebSettings.LOAD_CACHE_ELSE_NETWORK else WebSettings.LOAD_DEFAULT
            }

            // 更新标题栏
            view.title?.let { title ->
                if (title != url &&
                    title != view.url &&
                    title.isNotBlank() &&
                    url != BLANK_HTML &&
                    !url.contains(title)
                ) {
                    state = state.copy(title = title)
                } else {
                    viewModel.upTitleData.value?.let { state = state.copy(title = it) }
                }
            }
            viewModel.rssSource?.injectJs?.let {
                if (it.isNotBlank()) {
                    view.evaluateJavascript(it, null)
                }
            }
            // 视频类型订阅源的h5 video标签静音播放
            // 仅对视频类型(type==2)的订阅源生效，网页类型(type==0)不受静音播放设置控制
            if (VideoPlay.mutePlay && viewModel.rssSource?.type == 2) {
                view.evaluateJavascript(
                    "(function(){return document.querySelectorAll('video,audio').length;})()",
                ) { result ->
                    val mediaCount = result.toIntOrNull() ?: 0
                    if (mediaCount > 0 && !mutePlayToastShown) {
                        mutePlayToastShown = true
                        toastOnUi(R.string.mute_play_enabled)
                    }
                }
                val muteJs = """
                    (function(){
                        document.querySelectorAll('video,audio').forEach(function(el){el.muted=true});
                        new MutationObserver(function(ms){
                            ms.forEach(function(m){
                                m.addedNodes.forEach(function(n){
                                    if(n.nodeType===1){
                                        if(n.tagName==='VIDEO'||n.tagName==='AUDIO') n.muted=true;
                                        if(n.querySelectorAll) n.querySelectorAll('video,audio').forEach(function(e){e.muted=true});
                                    }
                                });
                            });
                        }).observe(document.body,{childList:true,subtree:true});
                    })();
                """.trimIndent()
                view.evaluateJavascript(muteJs, null)
            }
        }

        private fun createEmptyResource(): WebResourceResponse = WebResourceResponse(
            "text/plain",
            "utf-8",
            ByteArrayInputStream("".toByteArray()),
        )

        private fun shouldOverrideUrlLoading(url: Uri): Boolean {
            viewModel.rssSource?.let { source ->
                source.shouldOverrideUrlLoading?.takeUnless(String::isNullOrBlank)?.let { js ->
                    val startTime = SystemClock.uptimeMillis()
                    val result = runCatching {
                        runScriptWithContext(lifecycleScope.coroutineContext) {
                            source.evalJS(js) {
                                put("java", rssJsExtensions)
                                put("url", url.toString())
                            }.toString()
                        }
                    }.onFailure {
                        AppLog.put("${source.getTag()}: url跳转拦截js出错", it)
                    }.getOrNull()
                    if (SystemClock.uptimeMillis() - startTime > 99) {
                        AppLog.put("${source.getTag()}: url跳转拦截js执行耗时过长")
                    }
                    if (result.isTrue()) return true
                }
            }
            return handleCommonSchemes(url)
        }

        private fun handleCommonSchemes(url: Uri): Boolean = when (url.scheme) {
            "http", "https" -> false
            "legado", "yuedu" -> {
                startActivity<OnLineImportActivity> { data = url }
                true
            }

            else -> {
                webContentRoot.longSnackbar(R.string.jump_to_another_app, R.string.confirm) {
                    openUrl(url)
                }
                true
            }
        }

        @SuppressLint("WebViewClientOnReceivedSslError")
        override fun onReceivedSslError(
            view: WebView?,
            handler: SslErrorHandler?,
            error: SslError?,
        ) {
            handler?.proceed()
        }
    }

    companion object {
        private const val MATCH_PARENT = FrameLayout.LayoutParams.MATCH_PARENT

        fun start(context: Context, singleTop: Boolean, origin: String, title: String? = null, url: String? = null, startHtml: String? = null) {
            context.startActivity<ReadRssActivity> {
                putExtra("origin", origin)
                putExtra("title", title)
                putExtra("openUrl", url)
                putExtra("startHtml", startHtml)
                if (singleTop) {
                    addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
            }
        }

        /**
         * 知晓rssArticle的打开
         */
        fun start(context: Context, origin: String, title: String?, link: String, sort: String) {
            context.startActivity<ReadRssActivity> {
                putExtra("origin", origin)
                putExtra("title", title)
                putExtra("link", link)
                putExtra("sort", sort)
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP) // 栈顶复用
            }
        }

        private val webCookieManager by lazy { android.webkit.CookieManager.getInstance() }
    }
}
