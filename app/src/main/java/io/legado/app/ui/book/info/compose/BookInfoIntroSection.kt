package io.legado.app.ui.book.info.compose

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import android.view.textclassifier.TextClassifier
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.bumptech.glide.Glide
import com.bumptech.glide.request.RequestOptions
import io.legado.app.R
import io.legado.app.data.entities.BaseSource
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookSource
import io.legado.app.help.GlideImageGetter
import io.legado.app.help.InnerBrowserLinkResolver
import io.legado.app.help.TextViewTagHandler
import io.legado.app.help.WebCacheManager
import io.legado.app.help.webView.PooledWebView
import io.legado.app.help.webView.Scope
import io.legado.app.help.webView.WebJsExtensions
import io.legado.app.help.webView.WebJsExtensions.Companion.buildUseWebInjection
import io.legado.app.help.webView.WebJsExtensions.Companion.nameCache
import io.legado.app.help.webView.WebJsExtensions.Companion.nameJava
import io.legado.app.help.webView.WebJsExtensions.Companion.nameSource
import io.legado.app.help.webView.WebJsExtensions.Companion.wrapUseWebHtml
import io.legado.app.help.webView.WebViewPool
import io.legado.app.help.webView.WebViewPool.installInlineContentRefitOnTouch
import io.legado.app.help.webView.WebViewPool.prepareForInlineContent
import io.legado.app.help.webView.WebViewPool.registerInlineContentFitBridge
import io.legado.app.help.webView.WebViewPool.scheduleInlineContentFit
import io.legado.app.help.webView.WebViewPool.startInlineContentFitObserver
import io.legado.app.ui.widget.text.ScrollTextView
import io.legado.app.utils.dpToPx
import io.legado.app.utils.setHtml
import io.legado.app.utils.setMarkdown
import io.noties.markwon.AbstractMarkwonPlugin
import io.noties.markwon.Markwon
import io.noties.markwon.MarkwonConfiguration
import io.noties.markwon.ext.tables.TablePlugin
import io.noties.markwon.html.HtmlPlugin
import io.noties.markwon.image.glide.GlideImagesPlugin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 旧 `view_book_intro.xml` ScrollTextView 的 `layout_marginTop`（dp） */
private const val IntroTopMarginDp = 8

/** 旧 `android:minHeight`（dp） */
private const val IntroMinHeightDp = 48

/**
 * useweb 形态的首帧占位高度（dp），与 [IntroMinHeightDp] 同口径。
 *
 * `prepareForInlineContent` 的默认占位是 35% 屏高（1080p ≈ 378dp）：首帧到 JS 首测
 * （页面加载完 + 300ms）之间，简介卡一直按占位高度撑开，首测收紧时下方「目录 /
 * 分组·标签 / 来源」三行会被整段上移——短简介（实际高几十 dp）时位移达 300dp 级，
 * 观感即「面板往上跳」。改按一两行文字估高：短简介占位≈实际，零跳动；长简介是
 * 「内容到位后自然撑开、面板让位」的下移，与正常页面加载的心智一致。
 *
 * 只覆盖本页：`WebViewPool` 的默认 35% 是共享口径（发现页 inline content 在列表流里、
 * 视频页无首屏焦点），不随之改动。
 */
private const val IntroInitialPlaceholderDp = 48

/** 旧 `android:paddingStart`（dp） */
private const val IntroPaddingStartDp = 8

/** 旧 `android:paddingBottom`（dp） */
private const val IntroPaddingBottomDp = 8

/** 旧 `android:textSize`（sp） */
private const val IntroTextSizeSp = 14f

/**
 * usehtml/md 分支图片的可用宽扣减值（dp）。
 *
 * 旧口径 `introTextView.width - paddingLeft - paddingRight - 8.dpToPx()` 是 lazy 首用，
 * 发生在 setHtml/setMarkdown 时视图常未测量（width=0 → 负值，GlideImageGetter 退化为
 * 按图片原始宽）；这里统一取发现页先例（ExploreHtmlContent）的恒正口径：
 * `displayMetrics.widthPixels - 16dp`（8dp paddingStart + 8dp 文字对齐）。
 */
private const val IntroImageMarginDp = 16

/**
 * 简介区：旧 `BookInfoActivity.showBookIntro` 的四形态渲染。
 *
 * 按形态分支部（而非旧版「一个容器手工 add/remove」）：分支离开组合即自动归还资源
 * （useweb 的池化 WebView 走 [AndroidView] 的 onRelease，天然复刻旧版「切形态时
 * destroyWeb」），每种形态各自 remember 自己的 TextView / getter / Markwon。
 *
 * 形态判定与退回条件逐条复刻旧版：
 * - `<useweb>`（前缀 8 字符）：`lastIndexOf("<") < 8` 视为无闭合标签，退回原文纯文本；
 *   否则 IO 线程 `wrapUseWebHtml` 后主线程装配 WebView；
 * - `<usehtml>`（前缀 9 字符）：`lastIndex < 9` 退回原文；否则 `setHtml` 富文本；
 * - `<md>`（前缀 4 字符）：`lastIndex < 4` 退回原文；否则 Markwon 渲染；
 * - 空简介：占位文案（旧 XML 默认 `text=@string/book_intro`）；
 * - 其余：纯文本。
 *
 * 与旧版的两处有意偏差：
 * 1. 旧版 `<useweb>` 无闭合标签时直接 `introTextView.text = intro` 后 return，
 *    跳过了前面的 destroyWeb + addView——若上一形态是 useweb，文本设了但不可见
 *    （容器里还是 WebView）。这里按纯文本分支正常渲染；
 * 2. 旧版空简介复用同一个 introTextView，从有简介的书切到空简介的书会残留上一本
 *    的文本（blank 分支只 addView 不 setText）。这里按形态重建 TextView，恒显占位文案。
 *
 * @param intro `book.getDisplayIntro()`（customIntro 优先）
 * @param book 当前书籍；null 表示尚未加载（旧版 showBookIntro 未执行，容器留空）
 * @param bookSource 书源快照（usehtml 图片源 / useweb JS 桥与注入；宿主 onBookLoaded 时已就绪）
 * @param actions 平台操作回调（图片查看 / 书源 js / useweb 链接拦截）
 * @param introTextViewState 当前简介 TextView 的提升状态，供根布局清选中态见
 *   [io.legado.app.ui.book.info.compose.BookInfoScreen]
 */
@Composable
internal fun BookInfoIntroSection(
    intro: String?,
    book: Book?,
    bookSource: BookSource?,
    actions: BookInfoActions,
    introTextViewState: MutableState<ScrollTextView?>,
    modifier: Modifier = Modifier,
) {
    // 书籍未加载：旧 showBookIntro 尚未执行，容器留空
    if (book == null) return
    // 空简介：占位文案（isNullOrBlank 的 returns(false) implies 非空契约，之后 intro 已智能转换）
    if (intro.isNullOrBlank()) {
        BookInfoBlankIntro(
            introTextViewState = introTextViewState,
            modifier = modifier,
        )
        return
    }
    when {
        intro.startsWith("<useweb>") -> {
            val lastIndex = intro.lastIndexOf("<")
            if (lastIndex < 8) {
                // 无闭合标签，退回原文（旧版同样处理）
                BookInfoPlainIntro(
                    text = intro,
                    introTextViewState = introTextViewState,
                    modifier = modifier,
                )
            } else {
                BookInfoUseWebIntro(
                    rawHtml = intro.substring(8, lastIndex),
                    book = book,
                    bookSource = bookSource,
                    actions = actions,
                    modifier = modifier,
                )
            }
        }

        intro.startsWith("<usehtml>") -> {
            val lastIndex = intro.lastIndexOf("<")
            if (lastIndex < 9) {
                BookInfoPlainIntro(
                    text = intro,
                    introTextViewState = introTextViewState,
                    modifier = modifier,
                )
            } else {
                BookInfoUseHtmlIntro(
                    html = intro.substring(9, lastIndex),
                    bookSourceUrl = bookSource?.bookSourceUrl,
                    actions = actions,
                    introTextViewState = introTextViewState,
                    modifier = modifier,
                )
            }
        }

        intro.startsWith("<md>") -> {
            val lastIndex = intro.lastIndexOf("<")
            if (lastIndex < 4) {
                BookInfoPlainIntro(
                    text = intro,
                    introTextViewState = introTextViewState,
                    modifier = modifier,
                )
            } else {
                BookInfoMdIntro(
                    mark = intro.substring(4, lastIndex),
                    bookSourceUrl = bookSource?.bookSourceUrl,
                    actions = actions,
                    introTextViewState = introTextViewState,
                    modifier = modifier,
                )
            }
        }

        else -> BookInfoPlainIntro(
            text = intro,
            introTextViewState = introTextViewState,
            modifier = modifier,
        )
    }
}

/**
 * 空简介：占位文案（旧 XML 默认 `text=@string/book_intro`，颜色 secondaryText）。
 */
@Composable
private fun BookInfoBlankIntro(
    introTextViewState: MutableState<ScrollTextView?>,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val textView = remember { buildBookIntroTextView(context) }
    RegisterIntroTextView(textView = textView, state = introTextViewState)
    BookIntroAndroidView(textView = textView, modifier = modifier)
}

/**
 * 纯文本形态（旧 `else -> tvIntro.text = intro`）。
 *
 * 文本经 [LaunchedEffect] 刷： TextView 实例按形态 remember，同一形态内换书
 * （刷新简介）走这里更新，不重建视图。
 */
@Composable
private fun BookInfoPlainIntro(
    text: String,
    introTextViewState: MutableState<ScrollTextView?>,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val textView = remember { buildBookIntroTextView(context) }
    RegisterIntroTextView(textView = textView, state = introTextViewState)
    LaunchedEffect(text, textView) {
        textView.text = text
    }
    BookIntroAndroidView(textView = textView, modifier = modifier)
}

/**
 * `<usehtml>` 富文本形态（旧 `tvIntro.setHtml(...)` 四参重载）。
 *
 * GlideImageGetter 的 GIF 启停对应旧宿主 onStart/onStop 的
 * `glideImageGetter.start()/stop()`，销毁对应 onDestroy 的 `clear()`。
 */
@Composable
private fun BookInfoUseHtmlIntro(
    html: String,
    bookSourceUrl: String?,
    actions: BookInfoActions,
    introTextViewState: MutableState<ScrollTextView?>,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val imageWidthPx = remember {
        context.resources.displayMetrics.widthPixels - IntroImageMarginDp.dpToPx()
    }
    val textView = remember { buildBookIntroTextView(context) }
    val imageGetter = remember(textView, imageWidthPx) {
        GlideImageGetter(context, textView, lifecycle, imageWidthPx, bookSourceUrl)
    }
    val tagHandler = remember {
        TextViewTagHandler(object : TextViewTagHandler.OnButtonClickListener {
            override fun onButtonClick(name: String, click: String) {
                actions.onInfoButtonClick(name, click)
            }
        })
    }
    RegisterIntroTextView(textView = textView, state = introTextViewState)
    DisposableEffect(imageGetter, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> imageGetter.start()
                Lifecycle.Event.ON_STOP -> imageGetter.stop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            imageGetter.clear()
        }
    }
    LaunchedEffect(html, imageGetter, tagHandler) {
        textView.setHtml(
            html,
            imageGetter,
            tagHandler,
            imgOnLongClickListener = { source ->
                actions.onShowPhoto(source, bookSourceUrl)
            },
            imgOnClickListener = { click ->
                actions.onInfoImageClick(click)
            },
        )
    }
    BookIntroAndroidView(textView = textView, modifier = modifier)
}

/**
 * `<md>` Markdown 形态（旧 `<md>` 分支）。
 *
 * Markwon 构建搬进 remember（旧版每次渲染都重建一整个实例）；样式收口见
 * [BookInfoMarkwonTheme]。解析走 IO（`toMarkdown` 非挂起同步调用）。
 */
@Composable
private fun BookInfoMdIntro(
    mark: String,
    bookSourceUrl: String?,
    actions: BookInfoActions,
    introTextViewState: MutableState<ScrollTextView?>,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val imageWidthPx = remember {
        context.resources.displayMetrics.widthPixels - IntroImageMarginDp.dpToPx()
    }
    // 同宽复用同一实例（等价计划口径的 remember(style)）
    val markwon = remember(imageWidthPx) { buildIntroMarkwon(context, imageWidthPx) }
    val textView = remember { buildBookIntroTextView(context) }
    RegisterIntroTextView(textView = textView, state = introTextViewState)
    LaunchedEffect(mark, markwon, textView) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            textView.setTextClassifier(TextClassifier.NO_OP)
        }
        val spanned = withContext(Dispatchers.IO) { markwon.toMarkdown(mark) }
        textView.setMarkdown(markwon, spanned) { source ->
            actions.onShowPhoto(source, bookSourceUrl)
        }
    }
    BookIntroAndroidView(textView = textView, modifier = modifier)
}

/**
 * `<useweb>` 网页形态（旧 `bindUseWebIntro`）。
 *
 * 装配序复刻旧版：`WebViewPool.acquire` → onResume → prepareForInlineContent →
 * installInlineContentRefitOnTouch → CustomWebViewClient（平移为
 * [BookInfoIntroWebViewClient]）→ JS 接口三件套 → addView → loadDataWithBaseURL。
 *
 * 两个口径不变：
 * - `wrapUseWebHtml` 的 IO 切线程（内部 runBlocking 是历史坑，主线程碰不得）；
 * - 高度拟合仍走 View 侧 `requestLayout` 链：`AndroidViewsHandler.requestLayout()`
 *   会把子 View 的 layout 请求转成 Compose 侧 `node.requestRemeasure()`，
 *   container.requestLayout() 足以让 AndroidView 按 WebView 新高度重测。
 *
 * 资源管理：分支离开组合 → onRelease 归还 WebView（旧版切形态时 destroyWeb）；
 * 同一分支内换书 → [LaunchedEffect] 重启时先归还再重新 acquire。
 *
 * 首帧占位走 [IntroInitialPlaceholderDp] 而非 `prepareForInlineContent` 默认的 35%
 * 屏高：默认值在首测窗口期会把信息面板推到屏外，收紧时整段上移（短简介 300dp 级）。
 */
@Composable
private fun BookInfoUseWebIntro(
    rawHtml: String,
    book: Book,
    bookSource: BookSource?,
    actions: BookInfoActions,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val activity = context as? AppCompatActivity
    val bookUrl = remember(book.bookUrl) {
        book.bookUrl.takeIf { it.startsWith("http", true) }?.substringBefore(",")
    }
    val container = remember {
        FrameLayout(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            )
        }
    }
    var pooledWebView by remember { mutableStateOf<PooledWebView?>(null) }

    // 归还池化 WebView（置空后重复调用不会再 release）
    fun releasePooled() {
        pooledWebView?.let { WebViewPool.release(it) }
        pooledWebView = null
    }

    LaunchedEffect(rawHtml, bookSource, bookUrl) {
        val html = withContext(Dispatchers.IO) { wrapUseWebHtml(rawHtml, bookSource) }
        releasePooled()
        container.removeAllViews()
        val pooled = WebViewPool.acquire(context, Scope.INLINE)
        val webView = pooled.realWebView
        webView.onResume()
        prepareForInlineContent(webView, IntroInitialPlaceholderDp.dpToPx())
        installInlineContentRefitOnTouch(webView) {
            container.requestLayout()
        }
        webView.webViewClient = BookInfoIntroWebViewClient(
            source = bookSource,
            onWebLinkClick = actions.onIntroWebLinkClick,
            onContentLaidOut = { container.requestLayout() },
        )
        // 常驻高度监听的回调桥必须在 loadData **之前**注册（addJavascriptInterface 只注入
        // 此后创建的 document）；监听脚本本身由 client 在页面加载完成后注入
        registerInlineContentFitBridge(webView) { container.requestLayout() }
        webView.addJavascriptInterface(WebCacheManager, nameCache)
        bookSource?.let {
            webView.addJavascriptInterface(it as BaseSource, nameSource)
            webView.addJavascriptInterface(WebJsExtensions(it, activity, webView), nameJava)
        }
        (webView.parent as? ViewGroup)?.removeView(webView)
        container.addView(webView)
        webView.loadDataWithBaseURL(bookUrl, html, "text/html", "utf-8", bookUrl)
        pooledWebView = pooled
    }
    DisposableEffect(Unit) {
        onDispose { releasePooled() }
    }
    AndroidView(
        modifier = modifier.fillMaxWidth(),
        factory = { container },
        onRelease = { releasePooled() },
    )
}

/**
 * useweb 简介的 WebViewClient（旧 `BookInfoActivity.CustomWebViewClient` 平移）。
 *
 * 与原版的差异：URL 拦截里的宿主行为（legado/yuedu 跳 [io.legado.app.ui.association.OnLineImportActivity]、
 * 其他 scheme 的 snackbar）经 [BookInfoActions.onIntroWebLinkClick] 交回宿主，
 * client 自身不持 Activity 引用；http/https 仍在 client 内返回 false 自载。
 */
private class BookInfoIntroWebViewClient(
    private val source: BaseSource?,
    private val onWebLinkClick: (Uri) -> Unit,
    private val onContentLaidOut: () -> Unit,
) : WebViewClient() {

    private val jsStr = buildUseWebInjection(source)

    override fun shouldOverrideUrlLoading(
        view: WebView?,
        request: WebResourceRequest?,
    ): Boolean {
        request?.let {
            val uri = it.url
            return when (uri.scheme) {
                "http", "https" -> false
                else -> {
                    onWebLinkClick(uri)
                    true
                }
            }
        }
        return true
    }

    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
        super.onPageStarted(view, url, favicon)
        view?.evaluateJavascript(jsStr, null)
    }

    override fun onPageFinished(view: WebView?, url: String?) {
        super.onPageFinished(view, url)
        view?.let {
            // 常驻监听：内容此后每变化一次都会回调起来重新贴合高度，
            // 消除「抓拍测量」之后图片/字体继续撑高留下的内部滑动余量
            startInlineContentFitObserver(it)
            // 兜底：监听万一没装上（无 bridge / 老 WebView），行为退回原来的单次抓拍
            scheduleInlineContentFit(it, afterLayout = onContentLaidOut)
        }
    }
}

/**
 * 简介 `<md>` 分支的 Markwon 样式收口（原 `showBookIntro` 内联构建那一坨）。
 *
 * 链接解析、图片质量、插件集都在这里；实例按图片可用宽 remember（同宽复用）。
 */
private object BookInfoMarkwonTheme {

    /** 链接走内置浏览器（与 usehtml 的 URLSpan 替换同口径） */
    val linkResolver = InnerBrowserLinkResolver

    /** 图片编码质量（原 `RequestOptions().encodeQuality(88)`） */
    const val imageEncodeQuality = 88
}

private fun buildIntroMarkwon(context: Context, imageWidthPx: Int): Markwon = Markwon.builder(context)
    .usePlugin(object : AbstractMarkwonPlugin() {
        override fun configureConfiguration(builder: MarkwonConfiguration.Builder) {
            builder.linkResolver(BookInfoMarkwonTheme.linkResolver)
        }
    })
    .usePlugin(
        GlideImagesPlugin.create(
            Glide.with(context)
                .applyDefaultRequestOptions(
                    RequestOptions()
                        .override(imageWidthPx)
                        .encodeQuality(BookInfoMarkwonTheme.imageEncodeQuality),
                ),
        ),
    )
    .usePlugin(HtmlPlugin.create())
    .usePlugin(TablePlugin.create(context))
    .build()

/**
 * 简介 TextView：逐值复刻 `view_book_intro.xml` 的 ScrollTextView。
 *
 * ScrollTextView 的自研内滚实为死代码（`dispatchTouchEvent`/`onTouchEvent` 的
 * `lineCount > maxLines` 在 maxLines=MAX_VALUE 时恒 false），实际就是带
 * LinkMovementMethod 的 TextView，由外层滚动容器滚——原样保留该类，不改行为。
 */
private fun buildBookIntroTextView(context: Context): ScrollTextView = ScrollTextView(context, null).apply {
    layoutParams = FrameLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT,
    )
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
        revealOnFocusHint = false
    }
    minHeight = IntroMinHeightDp.dpToPx()
    setPaddingRelative(
        IntroPaddingStartDp.dpToPx(),
        0,
        0,
        IntroPaddingBottomDp.dpToPx(),
    )
    textSize = IntroTextSizeSp
    setTextColor(ContextCompat.getColor(context, R.color.secondaryText))
    setTextIsSelectable(true)
    isClickable = true
    isFocusable = true
    // 空简介时的占位文案（旧 XML 的 android:text）
    setText(R.string.book_intro)
}

/**
 * 把当前形态的简介 TextView 注册进提升状态。
 *
 * 供根布局的 pointerInput 在 ACTION_DOWN 时清选中态（旧宿主
 * `dispatchTouchEvent`：currentFocus === introTextView && hasSelection() → clearFocus）。
 */
@Composable
private fun RegisterIntroTextView(
    textView: ScrollTextView,
    state: MutableState<ScrollTextView?>,
) {
    DisposableEffect(textView) {
        state.value = textView
        onDispose {
            if (state.value === textView) {
                state.value = null
            }
        }
    }
}

/**
 * 文本形态的 AndroidView 包装：fillMaxWidth + wrapContent 高 + 旧 XML 的 8dp 上边距。
 *
 * 高度变化（文本刷新、图片到位）由 View 侧 requestLayout 链驱动：
 * TextView.requestLayout() → AndroidViewsHandler.requestLayout() → node.requestRemeasure()。
 */
@Composable
private fun BookIntroAndroidView(
    textView: ScrollTextView,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = IntroTopMarginDp.dp),
        factory = { textView },
    )
}
