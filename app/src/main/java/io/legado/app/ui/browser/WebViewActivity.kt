package io.legado.app.ui.browser

import android.annotation.SuppressLint
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Bundle
import android.view.View
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebChromeClient.FileChooserParams
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.addCallback
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.constant.AppConst
import io.legado.app.constant.AppConst.imagePathKey
import io.legado.app.constant.AppLog
import io.legado.app.exception.NoStackTraceException
import io.legado.app.help.WebCacheManager
import io.legado.app.help.http.CookieStore
import io.legado.app.lib.dialogs.SelectItem
import io.legado.app.help.source.SourceVerificationHelp
import io.legado.app.help.webView.PooledWebView
import io.legado.app.help.webView.WebFileChooserHelper
import io.legado.app.help.webView.WebJsExtensions
import io.legado.app.help.webView.WebJsExtensions.Companion.basicJs
import io.legado.app.help.webView.WebJsExtensions.Companion.nameBasic
import io.legado.app.help.webView.WebJsExtensions.Companion.nameCache
import io.legado.app.help.webView.WebJsExtensions.Companion.nameJava
import io.legado.app.help.webView.WebViewPool
import io.legado.app.help.webView.WebViewPool.BLANK_HTML
import io.legado.app.help.webView.WebViewPool.DATA_HTML
import io.legado.app.model.Download
import io.legado.app.ui.association.OnLineImportActivity
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.widget.dialog.CookieViewerDialog
import io.legado.app.utils.ACache
import io.legado.app.utils.keepScreenOn
import io.legado.app.utils.openUrl
import io.legado.app.utils.sendToClip
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.toggleSystemBar
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import splitties.systemservices.powerManager
import java.lang.ref.WeakReference
import java.net.URLDecoder
import io.legado.app.help.http.CookieManager as AppCookieManager

/**
 * WebView 浏览器活动。
 *
 * 第 46 批：宿主换 [BaseComposeActivity]，顶栏 / 进度条 / 菜单 / 六类弹窗全部声明式。
 * `WebViewPool` 取出的 WebView 与网页全屏视频 View 没有 Compose 等价物，按
 * 「长命 View 用稳定容器字段 + `AndroidView(factory = { container })`」保留在
 * [webContentRoot] 里：主内容容器、全屏视频容器的显隐与 addView 仍在宿主操作，
 * Compose 不参与 WebView 的生命周期与前进后退历史。
 */
class WebViewActivity : BaseComposeActivity() {
    companion object {
        /** 是否输出网页控制台日志，进程内跨实例共享。 */
        var sessionShowWebLog = false

        private val MATCH_PARENT = FrameLayout.LayoutParams.MATCH_PARENT
    }

    private val viewModel by viewModels<WebViewModel>()
    private val uiState = MutableStateFlow(WebUiState(showWebLog = sessionShowWebLog))
    private lateinit var pooledWebView: PooledWebView
    private lateinit var currentWebView: WebView

    /** 稳定容器：一次创建，组合重建时不重新 inflate，也不丢 WebView 实例。 */
    private lateinit var webContentRoot: FrameLayout
    private lateinit var webViewContainer: FrameLayout
    private lateinit var customWebViewContainer: FrameLayout

    private var customWebViewCallback: WebChromeClient.CustomViewCallback? = null
    private var webPic: String? = null
    private var isCloudflareChallenge = false
    private var isFullScreen = false
    private var isfullscreen = false
    private var wasScreenOff = false
    private var needClearHistory = true

    // 网页 <input type="file"> 上传统一处理，与订阅源阅读页共用同一份实现
    private val fileChooserHelper = WebFileChooserHelper(this)

    private val saveImage = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            ACache.get().put(imagePathKey, uri.toString())
            viewModel.saveImage(webPic, uri.toString())
        }
    }

    /** 平台动作唯一出口，Compose 侧只发意图。 */
    private val webActions = WebActions(
        onBack = { onBackPressedDispatcher.onBackPressed() },
        onRefresh = { currentWebView.reload() },
        onConfirm = { confirmAndClose() },
        onOpenInBrowser = { openUrl(viewModel.baseUrl) },
        onCopyUrl = { sendToClip(viewModel.baseUrl) },
        onViewCookie = {
            val url = currentWebView.url
            if (url != null) {
                showDialogFragment(CookieViewerDialog(url))
            } else {
                toastOnUi(R.string.web_url_null)
            }
            Unit
        },
        onToggleFullScreen = { toggleFullScreen() },
        onShowWebLogChange = { value ->
            sessionShowWebLog = value
            uiState.update { it.copy(showWebLog = value) }
        },
        onQueryContent = { showDialog(WebDialog.QueryContent) },
        onDisableSource = { viewModel.disableSource { finish() } },
        onDeleteSource = { showDialog(WebDialog.DeleteSource) },
        onDeleteSourceConfirm = {
            dismissDialog()
            viewModel.deleteSource { finish() }
        },
        onSearchInPage = { query ->
            dismissDialog()
            if (query.isNotEmpty()) {
                searchInPage(query)
            }
            Unit
        },
        onOpenExternal = { url ->
            dismissDialog()
            openUrl(url)
            Unit
        },
        onDownloadFile = { url, fileName ->
            dismissDialog()
            Download.start(this, url, fileName, currentWebView.url)
            Unit
        },
        onSaveImage = { pic ->
            dismissDialog()
            saveImage(pic)
        },
        onSelectSaveFolder = {
            dismissDialog()
            selectSaveFolder()
        },
        onDismissDialog = { dismissDialog() },
    )

    private fun showDialog(dialog: WebDialog) {
        uiState.update { it.copy(dialog = dialog) }
    }

    private fun dismissDialog() {
        uiState.update { it.copy(dialog = null) }
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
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
        currentWebView.post { currentWebView.clearHistory() }
        uiState.update {
            it.copy(
                title = intent.getStringExtra("title").orEmpty(),
                subtitle = intent.getStringExtra("sourceName"),
            )
        }
        viewModel.initData(intent) {
            val url = viewModel.baseUrl
            val headerMap = viewModel.headerMap
            initWebView(url, headerMap)
            val html = viewModel.html
            if (html.isNullOrEmpty()) {
                currentWebView.loadUrl(url, headerMap)
            } else {
                if (viewModel.localHtml) {
                    viewModel.source?.let {
                        val webJsExtensions = WebJsExtensions(it, this, currentWebView)
                        currentWebView.addJavascriptInterface(webJsExtensions, nameJava)
                    }
                    currentWebView.addJavascriptInterface(WebCacheManager, nameCache)
                }
                currentWebView.loadDataWithBaseURL(url, html, "text/html", "utf-8", url)
            }
            uiState.update {
                it.copy(
                    hasSource = viewModel.sourceOrigin.isNotEmpty(),
                    sourceName = viewModel.sourceName,
                )
            }
        }
        currentWebView.clearHistory()
        onBackPressedDispatcher.addCallback(this) {
            if (customWebViewContainer.childCount > 0) { // 网页全屏
                customWebViewCallback?.onCustomViewHidden()
                return@addCallback
            }
            if (isFullScreen) { // 按钮全屏
                toggleFullScreen()
                return@addCallback
            }
            if (currentWebView.canGoBack()) {
                val list = currentWebView.copyBackForwardList()
                val size = list.size
                if (size == 1) {
                    finish()
                    return@addCallback
                }
                val currentIndex = list.currentIndex
                val currentItem = list.currentItem
                val currentUrl = currentItem?.originalUrl ?: BLANK_HTML
                val currentTitle = currentItem?.title
                var steps = 1
                for (i in currentIndex - 1 downTo 0) {
                    val item = list.getItemAtIndex(i)
                    val itemUrl = item.originalUrl
                    if (itemUrl == BLANK_HTML) {
                        finish()
                        return@addCallback
                    }
                    if (itemUrl != currentUrl || currentTitle != item.title) {
                        break
                    }
                    if (currentUrl == DATA_HTML) {
                        break
                    }
                    steps++
                }
                if (steps == size) {
                    finish()
                    return@addCallback
                }
                currentWebView.goBackOrForward(-steps)
                return@addCallback
            }
            finish()
        }
    }

    @Composable
    override fun ComposeContent() {
        val state by uiState.collectAsStateWithLifecycle()
        WebScreen(
            state = state,
            actions = webActions,
            webContentRoot = webContentRoot,
        )
    }

    /** 切换按钮全屏：系统栏显隐是平台动作，顶栏显隐走 uiState。 */
    private fun toggleFullScreen() {
        isFullScreen = !isFullScreen
        toggleSystemBar(!isFullScreen)
        uiState.update { it.copy(topBarVisible = !isFullScreen) }
    }

    /** 页内查找：JS 高亮逻辑原样保留，只把输入框换成 Compose 的输入框。 */
    private fun searchInPage(query: String) {
        val escapedQuery = query
            .replace("\\", "\\\\")
            .replace("'", "\\'")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("$", "\\$")
        val jsCode = """
            (function() {
                var count = 0;
                var searchText = '$escapedQuery';
                
                // 移除之前的高亮
                var prevHighlight = document.querySelectorAll('.legado-search-highlight');
                prevHighlight.forEach(function(el) {
                    el.outerHTML = el.innerHTML;
                });
                
                if (window.find && window.getSelection) {
                    // 使用浏览器原生搜索
                    window.find(searchText, false, false, true, false, true, false);
                    count = 1;
                } else {
                    // 手动高亮搜索
                    var regex = new RegExp(searchText.replace(/[.*+?^${'$'}{}()|[\\]\\\\]/g, '\\\\$&'), 'gi');
                    function highlight(node) {
                        if (node.nodeType === Node.TEXT_NODE) {
                            var text = node.textContent;
                            if (regex.test(text)) {
                                var span = document.createElement('span');
                                span.className = 'legado-search-highlight';
                                span.style.backgroundColor = '#ffff00';
                                span.style.color = '#000';
                                span.innerHTML = text.replace(regex, '<mark style="background-color: #ffff00; color: #000;">$&</mark>');
                                node.parentNode.replaceChild(span, node);
                                count++;
                            }
                            regex.lastIndex = 0;
                        } else if (node.nodeType === Node.ELEMENT_NODE && node.nodeName !== 'SCRIPT' && node.nodeName !== 'STYLE') {
                            var children = Array.from(node.childNodes);
                            children.forEach(highlight);
                        }
                    }
                    highlight(document.body);
                }
                
                // 返回匹配数量
                if (count === 0) {
                    // 重新计数
                    var marks = document.querySelectorAll('mark');
                    count = marks.length;
                }
                return count;
            })()
        """.trimIndent()
        currentWebView.evaluateJavascript(jsCode) { result ->
            val matchCount = result.toIntOrNull() ?: 0
            if (matchCount > 0) {
                toastOnUi(getString(R.string.query_result, matchCount))
            } else {
                toastOnUi(R.string.query_no_result)
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun initWebView(url: String, headerMap: HashMap<String, String>) {
        currentWebView.webChromeClient = CustomWebChromeClient()
        currentWebView.addJavascriptInterface(JSInterface(this), nameBasic)
        currentWebView.webViewClient = CustomWebViewClient()
        currentWebView.settings.apply {
            useWideViewPort = true
            loadWithOverviewMode = true
            headerMap[AppConst.UA_NAME]?.let {
                userAgentString = it
            }
        }
        AppCookieManager.applyToWebView(url)
        currentWebView.setOnLongClickListener {
            val hitTestResult = currentWebView.hitTestResult
            if (hitTestResult.type == WebView.HitTestResult.IMAGE_TYPE ||
                hitTestResult.type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE
            ) {
                hitTestResult.extra?.let { pic ->
                    showDialog(WebDialog.SaveImage(pic))
                    return@setOnLongClickListener true
                }
            }
            return@setOnLongClickListener false
        }
        currentWebView.setDownloadListener { downloadUrl, _, contentDisposition, _, _ ->
            var fileName = URLUtil.guessFileName(downloadUrl, contentDisposition, null)
            fileName = URLDecoder.decode(fileName, "UTF-8")
            showDialog(WebDialog.DownloadFile(downloadUrl, fileName))
        }
    }

    private fun saveImage(pic: String) {
        webPic = pic
        val path = ACache.get().getAsString(imagePathKey)
        if (path.isNullOrEmpty()) {
            selectSaveFolder()
        } else {
            viewModel.saveImage(pic, path)
        }
    }

    private fun selectSaveFolder() {
        val default = arrayListOf<SelectItem<Int>>()
        val path = ACache.get().getAsString(imagePathKey)
        if (!path.isNullOrEmpty()) {
            default.add(SelectItem(path, -1))
        }
        saveImage.launch {
            otherActions = default
        }
    }

    private fun confirmAndClose() {
        if (viewModel.sourceVerificationEnable) {
            viewModel.saveVerificationResult(currentWebView) { finish() }
        } else {
            finish()
        }
    }

    private fun close() {
        if (!isCloudflareChallenge) {
            confirmAndClose()
        }
    }

    override fun finish() {
        SourceVerificationHelp.checkResult(viewModel.sourceOrigin)
        super.finish()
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

    /**
     * JavaScript 接口类：网页与原生代码交互，支持锁定屏幕方向和关闭页面。
     */
    private class JSInterface(activity: WebViewActivity) {
        private val activityRef: WeakReference<WebViewActivity> = WeakReference(activity)

        @JavascriptInterface
        fun lockOrientation(orientation: String) {
            val ctx = activityRef.get()
            if (ctx != null && ctx.isfullscreen && !ctx.isFinishing && !ctx.isDestroyed) {
                ctx.runOnUiThread {
                    ctx.requestedOrientation = when (orientation) {
                        "portrait", "portrait-primary" -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        "portrait-secondary" -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT
                        "landscape" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                        "landscape-primary" -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                        "landscape-secondary" -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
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
                ctx.runOnUiThread { ctx.close() }
            }
        }
    }

    /** 网页进度、全屏视频播放、控制台日志。 */
    inner class CustomWebChromeClient : WebChromeClient() {
        override fun getDefaultVideoPoster(): Bitmap {
            return super.getDefaultVideoPoster() ?: createBitmap(100, 100)
        }

        override fun onProgressChanged(view: WebView?, newProgress: Int) {
            super.onProgressChanged(view, newProgress)
            uiState.update {
                it.copy(progress = newProgress, progressVisible = newProgress != 100)
            }
        }

        override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
            isfullscreen = true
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
            uiState.update { it.copy(topBarVisible = false) }
        }

        override fun onHideCustomView() {
            isfullscreen = false
            customWebViewContainer.removeAllViews()
            webViewContainer.visibility = View.VISIBLE
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            keepScreenOn(false)
            toggleSystemBar(true)
            uiState.update { it.copy(topBarVisible = true) }
        }

        /* 处理网页 <input type="file"> 文件上传 */
        override fun onShowFileChooser(
            webView: WebView?,
            filePathCallback: ValueCallback<Array<Uri>>?,
            fileChooserParams: FileChooserParams?,
        ): Boolean {
            return fileChooserHelper.onShowFileChooser(filePathCallback, fileChooserParams)
        }

        /* 覆盖 window.close() */
        override fun onCloseWindow(window: WebView?) {
            close()
        }

        /* 监听网页日志 */
        override fun onConsoleMessage(consoleMessage: ConsoleMessage): Boolean {
            viewModel.source?.let { source ->
                if (sessionShowWebLog) {
                    val messageLevel = consoleMessage.messageLevel().name
                    val message = consoleMessage.message()
                    AppLog.put(
                        "${source.getTag()}${messageLevel}: $message",
                        NoStackTraceException(
                            "\n${message}\n- Line ${consoleMessage.lineNumber()} of ${consoleMessage.sourceId()}",
                        ),
                    )
                    return true
                }
            }
            return false
        }
    }

    /** 页面加载、URL 跳转、SSL 错误。 */
    inner class CustomWebViewClient : WebViewClient() {
        override fun shouldOverrideUrlLoading(
            view: WebView?,
            request: WebResourceRequest?,
        ): Boolean {
            request?.let {
                return shouldOverrideUrlLoading(it.url)
            }
            return true
        }

        @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION", "KotlinRedundantDiagnosticSuppress")
        override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
            url?.let {
                return shouldOverrideUrlLoading(it.toUri())
            }
            return true
        }

        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
            if (needClearHistory) {
                needClearHistory = false
                currentWebView.clearHistory() // 清除历史
            }
            // 每次进入新页面都复位，否则上次挑战标记残留会导致 window.close() 永久失效
            isCloudflareChallenge = false
            super.onPageStarted(view, url, favicon)
            currentWebView.evaluateJavascript(basicJs, null)
        }

        override fun onPageFinished(view: WebView?, url: String?) {
            super.onPageFinished(view, url)
            val cookieManager = CookieManager.getInstance()
            url?.let {
                CookieStore.setCookie(it, cookieManager.getCookie(it))
            }
            val webView = view ?: return
            webView.title?.let { title ->
                val newTitle = if (title != url && title != webView.url && title.isNotBlank()) {
                    title
                } else {
                    intent.getStringExtra("title").orEmpty()
                }
                uiState.update { it.copy(title = newTitle) }
                webView.evaluateJavascript("!!window._cf_chl_opt") {
                    if (it == "true") {
                        isCloudflareChallenge = true
                    } else if (isCloudflareChallenge && viewModel.sourceVerificationEnable) {
                        viewModel.saveVerificationResult(currentWebView) {
                            finish()
                        }
                    }
                }
            }
        }

        private fun shouldOverrideUrlLoading(url: Uri): Boolean {
            return when (url.scheme) {
                "http", "https" -> false
                "legado", "yuedu" -> {
                    startActivity<OnLineImportActivity> {
                        data = url
                    }
                    true
                }

                else -> {
                    showDialog(WebDialog.OpenExternal(url))
                    true
                }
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

}
