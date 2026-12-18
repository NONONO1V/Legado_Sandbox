package io.legado.app.help.webView

import android.annotation.SuppressLint
import android.content.Context
import android.content.MutableContextWrapper
import android.os.Build
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import io.legado.app.R
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.rss.read.VisibleWebView
import io.legado.app.utils.setDarkeningAllowed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import splitties.init.appCtx
import java.util.Stack
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * WebView 池作用域
 *
 * 不同作用域的 WebView 互不复用，避免跨场景污染。
 * 例如书籍详情页的 useWeb 内联渲染与浏览器/后台请求隔离。
 */
enum class Scope {
    /** 全局池：浏览器、后台请求、RSS 阅读、登录等 */
    GLOBAL,

    /** 内联池：书籍详情页、视频播放页、发现页的 useWeb 内联渲染 */
    INLINE,
}

/**
 * WebView 对象池
 *
 * 管理 WebView 的创建、复用和销毁，优化内存使用和性能。
 * 采用池化设计，避免频繁创建和销毁 WebView 带来的性能开销。
 *
 * 通过 [Scope] 将闲置池隔离，防止不同场景的 WebView 互相复用导致污染
 * （如书籍详情页 useWeb 渲染的 WebView 被浏览器页面复用后残留 JS 注入和设置）。
 *
 * 主要功能：
 * 1. WebView 对象池管理（获取、释放、清理），按 Scope 隔离闲置池
 * 2. 内联内容高度测量和平滑过渡
 * 3. 触摸事件后高度重新测量（处理懒加载图片）
 *
 * 使用场景：
 * - 发现页 useWeb 内容显示（INLINE）
 * - 书籍详情页 useWeb 内容显示（INLINE）
 * - 视频播放页 useWeb 内容显示（INLINE）
 * - 浏览器页面显示（GLOBAL）
 * - 后台 WebView 请求（GLOBAL）
 * - RSS 阅读（GLOBAL）
 */
object WebViewPool {
    // 空白页面 URL，用于重置 WebView
    const val BLANK_HTML = "about:blank"

    // Base64 编码的 HTML 数据前缀
    const val DATA_HTML = "data:text/html;charset=utf-8;base64,"

    /**
     * 获取页面内容高度的 JavaScript 脚本
     * 通过比较 documentElement 和 body 的各种高度属性，获取最准确的页面高度
     *
     * 下外边距必须单独补：[getBoundingClientRect] 只到盒边（不含 margin），
     * 而块级子元素的 margin-bottom 会与 body 的下外边距折叠、一起从所有
     * scrollHeight/offsetHeight 口径里消失（`wrapUseWebHtml` 不注入任何 CSS，
     * 页面带着 WebKit 默认 `body{margin:8px}` 与书源 HTML 自带的块级边距）。
     * 少这一笔，视图就比内容矮一截，差值即内部滚动余量——手指落在简介区
     * 能滑出那一小段。补的方向宁多勿少：视图偏高只是底部多一段透明背景
     * （[prepareForInlineContent] 已把 WebView 背景设透明），偏低才出滑动。
     */
    private val inlineHeightScript = """
        (function() {
            var doc = document.documentElement;
            var body = document.body;
            var bottom = 0;
            if (body) {
                var range = document.createRange ? document.createRange() : null;
                function hidden(el) {
                    var style = window.getComputedStyle ? window.getComputedStyle(el) : null;
                    return !!style && (style.display === 'none' || style.visibility === 'hidden');
                }
                Array.prototype.forEach.call(body.childNodes || [], function(node) {
                    if (node.nodeType === 1) {
                        // 元素：rect.bottom + margin-bottom——rect 到盒边不含 margin，
                        // 块级子元素 margin-bottom 与 body 下边距折叠后从所有
                        // scrollHeight 口径里一起消失
                        if (hidden(node)) return;
                        var rect = node.getBoundingClientRect ? node.getBoundingClientRect() : null;
                        if (!rect) return;
                        var mb = 0;
                        if (window.getComputedStyle) {
                            mb = parseFloat(window.getComputedStyle(node).marginBottom);
                            if (isNaN(mb)) mb = 0;
                        }
                        bottom = Math.max(bottom, rect.bottom + mb + window.pageYOffset);
                    } else if (node.nodeType === 3 && range && node.nodeValue && node.nodeValue.trim()) {
                        // 文本节点：元素遍历覆盖不到 body 直属裸文本（块级子元素之间的
                        // 尾巴文本），用 Range 量其行盒底部，否则尾部一两行漏测、
                        // 拟合高度仍差一截、内部照样留滚动余量
                        if (node.parentElement && hidden(node.parentElement)) return;
                        try {
                            range.selectNodeContents(node);
                            var textRect = range.getBoundingClientRect();
                            if (textRect) bottom = Math.max(bottom, textRect.bottom + window.pageYOffset);
                        } catch (e) {}
                    }
                });
                // body 自身 margin-bottom（宁多勿少：多算只是底部多一段透明背景，
                // WebView 背景已由 prepareForInlineContent 设透明；偏低才出滑动）
                var bodyStyle = window.getComputedStyle ? window.getComputedStyle(body) : null;
                var bodyRect = body.getBoundingClientRect ? body.getBoundingClientRect() : null;
                if (bodyStyle && bodyRect) {
                    var bodyMb = parseFloat(bodyStyle.marginBottom);
                    if (isNaN(bodyMb)) bodyMb = 0;
                    bottom = Math.max(bottom, bodyRect.bottom + bodyMb + window.pageYOffset);
                }
            }
            var documentHeight = Math.max(
                doc ? doc.scrollHeight : 0,
                doc ? doc.offsetHeight : 0,
                body ? body.scrollHeight : 0,
                body ? body.offsetHeight : 0
            );
            return bottom > 1 ? bottom : documentHeight;
        })();
    """.trimIndent()

    /** 常驻监听回调桥的节流间隔（毫秒）：内容频繁变化时最多每这段一次 fit */
    private const val inlineFitThrottleMs = 100L

    /**
     * 高度拟合回调桥的接口名（进程内随机，与 `WebJsExtensions` 的 nameJava 同一做法）。
     *
     * 随机是为了第三方页面难以猜名直接调用——虽然本桥只有一个无参方法、也不接受
     * 外部传入的高度值，仍按既有安全口径处理。
     */
    private val inlineFitBridgeName by lazy {
        "inlineFit" + java.util.UUID.randomUUID().toString().replace("-", "")
    }

    /**
     * 常驻高度监听脚本：内容尺寸一变就回调 Kotlin 重新贴合高度。
     *
     * 解决 [scheduleInlineContentFit] 「只抓拍一次」的固有残差——图片懒加载、webfont、
     * 异步 JS 生成 DOM 都会让内容在测量之后继续变高，而视图高度固定在旧值，
     * 于是 WebView 内部留下「内容高 − 视图高」的滚动余量：手指落在简介区能滑出那一小段。
     *
     * 回调只通知「变了」，高度仍由 [inlineHeightScript] 在 Kotlin 侧求值——
     * **不接受 JS 传来的高度值**，避免第三方页面伪造。
     *
     * 每个 document 只装一次（`__legadoInlineFitInstalled` flag 幂等）；页面发生导航时
     * 监听会随旧 document 一起消失，新页面由 [startInlineContentFitObserver] 再装一次。
     */
    private val inlineFitObserverScript: String
        get() = """
        (function() {
            if (window.__legadoInlineFitInstalled) return 'already';
            var bridge = window.$inlineFitBridgeName;
            if (!bridge) return 'no-bridge';
            window.__legadoInlineFitInstalled = true;
            var lastHeight = -1;
            var timer = null;
            function currentHeight() {
                var doc = document.documentElement;
                var body = document.body;
                var bottom = 0;
                if (body) {
                    var range = document.createRange ? document.createRange() : null;
                    function hidden(el) {
                        var style = window.getComputedStyle ? window.getComputedStyle(el) : null;
                        return !!style && (style.display === 'none' || style.visibility === 'hidden');
                    }
                    Array.prototype.forEach.call(body.childNodes || [], function(node) {
                        if (node.nodeType === 1) {
                            // 元素：rect.bottom + margin-bottom（口径同 inlineHeightScript）
                            if (hidden(node)) return;
                            var rect = node.getBoundingClientRect ? node.getBoundingClientRect() : null;
                            if (!rect) return;
                            var mb = 0;
                            if (window.getComputedStyle) {
                                mb = parseFloat(window.getComputedStyle(node).marginBottom);
                                if (isNaN(mb)) mb = 0;
                            }
                            bottom = Math.max(bottom, rect.bottom + mb + window.pageYOffset);
                        } else if (node.nodeType === 3 && range && node.nodeValue && node.nodeValue.trim()) {
                            // 文本节点：Range 量行盒底，覆盖 body 直属裸文本
                            if (node.parentElement && hidden(node.parentElement)) return;
                            try {
                                range.selectNodeContents(node);
                                var textRect = range.getBoundingClientRect();
                                if (textRect) bottom = Math.max(bottom, textRect.bottom + window.pageYOffset);
                            } catch (e) {}
                        }
                    });
                    var bodyStyle = window.getComputedStyle ? window.getComputedStyle(body) : null;
                    var bodyRect = body.getBoundingClientRect ? body.getBoundingClientRect() : null;
                    if (bodyStyle && bodyRect) {
                        var bodyMb = parseFloat(bodyStyle.marginBottom);
                        if (isNaN(bodyMb)) bodyMb = 0;
                        bottom = Math.max(bottom, bodyRect.bottom + bodyMb + window.pageYOffset);
                    }
                }
                return Math.max(bottom, doc ? doc.scrollHeight : 0, body ? body.scrollHeight : 0);
            }
            function measure() {
                timer = null;
                var h = currentHeight();
                if (Math.abs(h - lastHeight) < 1) return;
                lastHeight = h;
                bridge.requestFit();
            }
            function schedule() {
                if (timer) return;
                timer = setTimeout(measure, 120);
            }
            if (window.ResizeObserver) {
                var ro = new ResizeObserver(schedule);
                if (document.documentElement) ro.observe(document.documentElement);
                if (document.body) ro.observe(document.body);
            }
            window.addEventListener('resize', schedule);
            // img 的 load 不冒泡，必须在 capture 阶段收集，否则图片撑高后不重测
            document.addEventListener('load', schedule, true);
            if (window.MutationObserver && document.body) {
                new MutationObserver(schedule).observe(document.body, {
                    childList: true,
                    subtree: true,
                    attributes: true,
                    attributeFilter: ['style', 'class', 'height']
                });
            }
            schedule();
            return 'ok';
        })();
        """.trimIndent()

    // 按 Scope 隔离的闲置 WebView 池 (使用栈结构，后进先出，复用缓存)
    private val idlePools = mutableMapOf<Scope, Stack<PooledWebView>>()

    // 正在使用的WebView集合（全局，按 id 索引）
    private val inUsePool = mutableMapOf<String, PooledWebView>()

    // 是否需要初始化清理定时器
    private var needInitialize = true

    // 池子总容量（闲置+使用），根据线程数动态计算，最小为 5
    private val CACHED_WEB_VIEW_MAX_NUM = max(AppConfig.threadCount / 10, 5)

    // 闲置5分钟后销毁
    private const val IDLE_TIME_OUT: Long = 5 * 60 * 1000

    // 最后一个闲置30分钟后销毁（保留一个备用）
    private const val IDLE_TIME_OUT_LAST: Long = 30 * 60 * 1000

    // 清理协程作用域
    private val cleanupScope by lazy { CoroutineScope(Dispatchers.IO + SupervisorJob()) }

    // 清理任务
    private var cleanupJob: Job? = null

    /**
     * 生成下一个内联内容代次标识
     * 用于防止过期的回调执行，每次调用都会递增代次
     *
     * @param webView 目标 WebView
     * @return 新的代次标识
     */
    private fun nextInlineContentGeneration(webView: WebView): Long {
        val generation = ((webView.getTag(R.id.inline_content_generation) as? Long) ?: 0L) + 1L
        webView.setTag(R.id.inline_content_generation, generation)
        return generation
    }

    /**
     * 获取当前内联内容代次标识
     *
     * @param webView 目标 WebView
     * @return 当前代次标识
     */
    fun currentInlineContentGeneration(webView: WebView): Long = (webView.getTag(R.id.inline_content_generation) as? Long) ?: 0L

    /**
     * 把内联内容 WebView 切到硬件层。
     *
     * 发现页的底栏玻璃会把页面内容记录进 Haze 的 source layer 供 `hazeBlur` 采样，
     * 没有稳定图层的 WebView 在这种重复记录下会频闪；硬件层让它复用同一份 GPU 纹理。
     * 归还池时由 [release] 复位为 [View.LAYER_TYPE_NONE]，避免影响复用它的其他场景。
     *
     * 须在主线程调用（[release] 中的复位同此要求）。
     */
    fun applyInlineContentHardwareLayer(webView: WebView) {
        if (webView.layerType != View.LAYER_TYPE_HARDWARE) {
            webView.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        }
    }

    /**
     * 从指定作用域的池中获取一个 WebView
     *
     * 获取策略：
     * 1. 优先从对应 Scope 的闲置池中复用
     * 2. 闲置池为空时创建新实例
     * 3. 首次获取时启动清理定时器
     *
     * @param context 上下文
     * @param scope 池作用域，默认 GLOBAL。INLINE 用于内联渲染场景，与浏览器/后台请求隔离
     * @return 包装后的 WebView 对象
     */
    // 获取一个WebView
    @Synchronized
    fun acquire(context: Context, scope: Scope = Scope.GLOBAL): PooledWebView {
        val idlePool = idlePools.getOrPut(scope) { Stack() }
        val pooledWebView = if (idlePool.isNotEmpty()) {
            idlePool.pop() // 复用闲置实例
        } else {
            if (needInitialize) {
                needInitialize = false
                startCleanupTimer()
            }
            createNewWebView(scope) // 创建新实例
        }
        pooledWebView.upContext(context).apply {
            (realWebView.parent as? ViewGroup)?.removeView(realWebView) // 从上层视图中移除
            realWebView.settings.setDarkeningAllowed(AppConfig.isNightTheme) // 设置是否夜间
            if (inUsePool.isEmpty()) {
                // 第一个 WebView 被获取时，恢复全局定时器
                realWebView.resumeTimers()
            }
            realWebView.onResume() // 恢复WebView状态
            isInUse = true
        }
        inUsePool[pooledWebView.id] = pooledWebView
        return pooledWebView
    }

    /**
     * 将 WebView 释放回池中
     *
     * 释放流程：
     * 1. 从使用池中移除
     * 2. 重置 WebView 状态（清除监听器、重置设置等）
     * 3. 加载空白页面重置 JS 环境
     * 4. 加入闲置池或销毁（池满时）
     *
     * @param pooledWebView 要释放的 WebView 包装对象
     */
    // 释放WebView回池
    @Synchronized
    fun release(pooledWebView: PooledWebView) {
        if (inUsePool.remove(pooledWebView.id) == null) {
            // 不在使用池中，直接销毁
            pooledWebView.realWebView.destroy()
            return
        }
        // 重置WebView状态
        val realWebView = pooledWebView.realWebView
        // 递增内联内容代次，使归还前挂起的测量/注入回调全部失效
        nextInlineContentGeneration(realWebView)
        realWebView.run {
            // 从上层视图中移除
            (parent as? ViewGroup)?.removeView(this)
            // 重置布局参数
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            stopLoading()
            clearFocus() // 清除焦点
            setOnLongClickListener(null)
            // 移除常驻高度监听的回调桥：它持有 afterLayout（继而持有宿主页面
            // 的容器/Activity），不摘掉会让整棵页面在复用期被 WebView 一直挂着。
            // removeJavascriptInterface 只解绑名字，JS 桥那边的对象要等 document 换掉
            // 才松手，所以还要显式 detach()——否则闲置池里的 WebView 会攥着旧页面
            (getTag(R.id.inline_content_fit_bridge) as? InlineContentFitBridge)?.detach()
            setTag(R.id.inline_content_fit_bridge, null)
            removeJavascriptInterface(inlineFitBridgeName)
            // 清除触摸监听器，避免内存泄漏和错误回调
            setOnTouchListener(null)
            // 清掉 UP 补测回调：与上面的桥同病，持有宿主容器（Activity/页面），
            // 不摘掉会让整棵页面在 WebView 复用期一直被挂着
            setTag(R.id.inline_content_refit_callback, null)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                setOnScrollChangeListener(null)
            }
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            // 恢复捏合缩放（prepareForInlineContent 禁过，浏览器场景需要）
            settings.setSupportZoom(true)
            isHorizontalScrollBarEnabled = true
            isVerticalScrollBarEnabled = true
            setDownloadListener(null)
            outlineProvider = null
            clipToOutline = false
            webChromeClient = null
            // 清除仅发现页 useweb 使用的硬件层，避免污染复用它的其他场景（详情页 useweb 空白）
            setLayerType(View.LAYER_TYPE_NONE, null)
            clearFormData() // 清除表单数据
            clearMatches() // 清除查找匹配项
            clearDisappearingChildren() // 清除消失中的子视图
            clearAnimation() // 清除动画
            // 切换回应用上下文
            setTag(R.id.inline_content_lock_parent_scroll, false)
            isFocusable = true
            isFocusableInTouchMode = true
            pooledWebView.upContext(appCtx)
            val idlePool = idlePools.getOrPut(pooledWebView.scope) { Stack() }
            if (idlePool.size >= CACHED_WEB_VIEW_MAX_NUM) {
                // 该作用域池子已满，直接销毁
                pooledWebView.realWebView.destroy()
                return
            }
            // 设置 WebViewClient 在加载空白页完成后将 WebView 加入对应 Scope 的闲置池
            webViewClient = object : WebViewClient() {
                @SuppressLint("SetJavaScriptEnabled")
                override fun onPageFinished(view: WebView?, url: String?) {
                    if (url != BLANK_HTML) return
                    view?.let { webview ->
                        webview.settings.apply {
                            javaScriptEnabled = false
                            javaScriptEnabled = true // 禁用再启用来重置js环境，注意需要禁用的订阅源需要再次执行
                            blockNetworkImage = false // 确保允许加载网络图片
                            cacheMode = WebSettings.LOAD_DEFAULT // 重置缓存模式
                            useWideViewPort = false // 恢复默认关闭宽视模式
                            loadWithOverviewMode = false // 恢复默认
                            textZoom = 100
                        }
                        if (inUsePool.isEmpty()) {
                            // 所有 WebView 都已释放，暂停全局定时器节省资源
                            webview.pauseTimers() // 暂停定时器
                        }
                        webview.onPause() // 暂停WebView状态
                    }
                    pooledWebView.isInUse = false
                    pooledWebView.lastUseTime = System.currentTimeMillis()
                    idlePools.getOrPut(pooledWebView.scope) { Stack() }.push(pooledWebView)
                }
            }
            loadUrl(BLANK_HTML) // 加载空白页
        }
    }

    /**
     * 准备内联内容 WebView
     *
     * 初始化高度测量代次，设置透明背景和滚动属性，重置布局参数，装配统一触摸策略。
     * 用于 WebView 作为内联内容嵌入列表时的初始化。
     *
     * 触摸策略（inline 内容的语义是「视图高度 = 内容高度、内部零滚动」，
     * 见 [fitInlineContent]）：
     * - **ACTION_MOVE 消费**：WebView.onTouchEvent 收不到移动 → 内部永远不滚，
     *   也不会 requestDisallowInterceptTouchEvent → 外层滚动容器正常接管手势。
     *   掐掉的不只是测准后的残余残差，还有首次 fit 前 35% 屏高窗口期的可滚状态；
     * - **ACTION_DOWN / UP 放行**：DOWN+UP 无位移构成 tap，链接点击不受影响；
     * - **ACTION_UP / CANCEL** 触发 [installInlineContentRefitOnTouch] 登记的补测
     *   （回调存 `R.id.inline_content_refit_callback`——一个 View 只能有一个
     *   OnTouchListener，两处各自 set 会互相覆盖，故补测回调走 tag）。
     *
     * @param webView 目标 WebView
     * @param initialHeight 初始高度（像素），默认为屏幕高度的 35%
     */
    fun prepareForInlineContent(webView: WebView, initialHeight: Int = 0) {
        // 递增代次，使之前的回调失效
        nextInlineContentGeneration(webView)
        webView.setTag(R.id.inline_content_lock_parent_scroll, true)
        webView.isFocusable = false
        webView.isFocusableInTouchMode = false
        // 设置透明背景，让 HTML 中的背景色生效
        webView.setBackgroundColor(android.graphics.Color.TRANSPARENT)
        // 禁用过度滚动效果
        webView.overScrollMode = View.OVER_SCROLL_NEVER
        // 隐藏滚动条
        webView.isHorizontalScrollBarEnabled = false
        webView.isVerticalScrollBarEnabled = false
        // 计算默认高度：使用传入高度或屏幕高度的 35%
        val defaultHeight = if (initialHeight > 0) {
            initialHeight
        } else {
            (webView.context.resources.displayMetrics.heightPixels * 0.35f).roundToInt()
        }
        // 设置布局参数
        val layoutParams = (
            webView.layoutParams ?: ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            )
            ).also {
            it.width = ViewGroup.LayoutParams.MATCH_PARENT
            it.height = defaultHeight
        }
        webView.layoutParams = layoutParams
        // 滚动到顶部
        webView.scrollTo(0, 0)
        webView.requestLayout()
        // 禁捏合缩放：inline 高度拟合假定 scale=100%（Rect 的 CSS px × density 换算，
        // 缩放后拟合值失真），且双指 MOVE 被下面的触摸策略消费，缩放在本场景也用不了
        webView.settings.setSupportZoom(false)
        // 统一触摸策略：MOVE 消费掉，WebView 内部永不产生滚动偏移（窗口期与
        // 测量残差双兜底）；UP/CANCEL 读 tag 触发补测，DOWN/UP 放行保链接点击
        webView.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> true
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    (webView.getTag(R.id.inline_content_refit_callback) as? (() -> Unit))?.let { callback ->
                        scheduleInlineContentFit(webView, callback, longArrayOf(120L, 360L, 720L))
                    }
                    false
                }
                else -> false
            }
        }
    }

    /**
     * 调整 WebView 高度以适应内容（便捷方法）
     *
     * @param webView 目标 WebView
     * @param afterLayout 高度调整完成后的回调
     */
    fun fitInlineContent(webView: WebView, afterLayout: (() -> Unit)? = null) {
        fitInlineContent(webView, currentInlineContentGeneration(webView), afterLayout)
    }

    /**
     * 调整 WebView 高度以适应内容
     *
     * 通过 JavaScript 获取内容实际高度并更新布局参数。
     * 使用代次标识防止过期的回调执行。
     *
     * @param webView 目标 WebView
     * @param generation 代次标识，用于防止过期的回调执行
     * @param afterLayout 高度调整完成后的回调
     */
    fun fitInlineContent(
        webView: WebView,
        generation: Long,
        afterLayout: (() -> Unit)? = null,
    ) {
        webView.post {
            // 检查代次是否匹配，防止过期回调
            if (currentInlineContentGeneration(webView) != generation) return@post
            // 计算备用高度（基于 WebView 的 contentHeight）
            val fallbackHeight = (webView.contentHeight * webView.resources.displayMetrics.density)
                .roundToInt()
            // 执行 JS 获取精确高度
            webView.evaluateJavascript(inlineHeightScript) { result ->
                // 再次检查代次
                if (currentInlineContentGeneration(webView) != generation) return@evaluateJavascript
                // 解析 JS 返回的高度值
                val jsHeight = result
                    ?.trim('"')
                    ?.toFloatOrNull()
                    ?.times(webView.resources.displayMetrics.density)
                    ?.roundToInt()
                    ?: 0
                // 取 JS 高度和备用高度的最大值
                val targetHeight = jsHeight
                    .takeIf { it > 1 }
                    ?: fallbackHeight.takeIf { it > 1 }
                    ?: ViewGroup.LayoutParams.WRAP_CONTENT
                // 高度没变就跳过写布局参数：常驻监听下这步是必要的去重——
                // setLayoutParams + requestLayout 本身会触发 ResizeObserver 再回调回来，
                // 没有这道判断就会自激成「不断请求 fit」的死循环
                if (webView.layoutParams?.height == targetHeight) {
                    afterLayout?.invoke()
                    return@evaluateJavascript
                }
                // 更新布局参数
                val layoutParams = (
                    webView.layoutParams ?: ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        targetHeight,
                    )
                    ).also {
                    it.width = ViewGroup.LayoutParams.MATCH_PARENT
                    it.height = targetHeight
                }
                webView.layoutParams = layoutParams
                // 内滚归零：拟合的语义是「内容恰好装下、没有内部滚动余量」，
                // 若此前（如首次 fit 前的 35% 屏高窗口期）被手指滑出过偏移，
                // 高度贴合后偏移不回零会卡在内容中段，且余量已清零、滑不回去
                webView.scrollTo(0, 0)
                webView.requestLayout()
                afterLayout?.invoke()
            }
        }
    }

    /**
     * 平滑调整 WebView 高度
     *
     * 使用 ValueAnimator 实现高度变化的平滑过渡，避免视觉跳变。
     * 优化：动画过程中不调用 requestLayout，只在结束时调用一次，减少布局重绘。
     *
     * 高度变化策略：
     * 1. 高度变化 < 50px：直接设置，不使用动画
     * 2. 高度变化 >= 50px：使用 200ms 动画平滑过渡
     *
     * @param webView 目标 WebView
     * @param generation 代次标识，用于防止过期的回调执行
     * @param afterLayout 高度调整完成后的回调
     * @param duration 动画时长（毫秒），默认 200ms
     */
    fun fitInlineContentSmooth(
        webView: WebView,
        generation: Long,
        afterLayout: (() -> Unit)? = null,
        duration: Long = 200L,
    ) {
        webView.post {
            // 检查代次是否匹配，防止过期回调
            if (currentInlineContentGeneration(webView) != generation) return@post
            // 获取当前高度
            val currentHeight = webView.layoutParams?.height ?: 0
            // 计算备用高度（基于 WebView 的 contentHeight）
            val fallbackHeight = (webView.contentHeight * webView.resources.displayMetrics.density)
                .roundToInt()
            // 执行 JS 获取精确高度
            webView.evaluateJavascript(inlineHeightScript) { result ->
                // 再次检查代次
                if (currentInlineContentGeneration(webView) != generation) return@evaluateJavascript
                // 解析 JS 返回的高度值
                val jsHeight = result
                    ?.trim('"')
                    ?.toFloatOrNull()
                    ?.times(webView.resources.displayMetrics.density)
                    ?.roundToInt()
                    ?: 0
                // 取 JS 高度和备用高度的最大值作为目标高度
                val targetHeight = jsHeight
                    .takeIf { it > 1 }
                    ?: fallbackHeight.takeIf { it > 1 }
                    ?: ViewGroup.LayoutParams.WRAP_CONTENT
                // 目标高度无效时使用 WRAP_CONTENT
                val finalHeight = if (targetHeight <= 1) {
                    ViewGroup.LayoutParams.WRAP_CONTENT
                } else {
                    targetHeight
                }
                // 高度未变化时直接回调
                if (finalHeight == currentHeight) {
                    afterLayout?.invoke()
                    return@evaluateJavascript
                }
                // 计算高度差
                val heightDiff = kotlin.math.abs(
                    if (finalHeight == ViewGroup.LayoutParams.WRAP_CONTENT) 0 else finalHeight - currentHeight,
                )
                if (heightDiff < 50 || finalHeight == ViewGroup.LayoutParams.WRAP_CONTENT) {
                    // 高度变化较小或使用 WRAP_CONTENT，直接设置，不使用动画
                    val layoutParams = (
                        webView.layoutParams ?: ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            finalHeight,
                        )
                        ).also {
                        it.width = ViewGroup.LayoutParams.MATCH_PARENT
                        it.height = finalHeight
                    }
                    webView.layoutParams = layoutParams
                    webView.requestLayout()
                    afterLayout?.invoke()
                } else {
                    // 高度变化较大，使用动画平滑过渡
                    android.animation.ValueAnimator.ofInt(currentHeight, finalHeight).apply {
                        this.duration = duration
                        // 动画更新监听：只更新高度值，不调用 requestLayout
                        addUpdateListener { animator ->
                            // 检查代次，过期则取消动画
                            if (currentInlineContentGeneration(webView) != generation) {
                                cancel()
                                return@addUpdateListener
                            }
                            val height = animator.animatedValue as Int
                            // 只更新高度，不触发布局
                            webView.layoutParams?.height = height
                        }
                        // 动画结束监听：触发一次布局并执行回调
                        addListener(object : android.animation.AnimatorListenerAdapter() {
                            override fun onAnimationEnd(animation: android.animation.Animator) {
                                if (currentInlineContentGeneration(webView) == generation) {
                                    // 动画结束时才触发布局
                                    webView.requestLayout()
                                    afterLayout?.invoke()
                                }
                            }
                        })
                        start()
                    }
                }
            }
        }
    }

    /**
     * 调度高度测量
     *
     * 简化测量逻辑，只在内容加载完成后测量一次，避免反复重绘。
     * 支持多次延迟测量，用于处理内容加载时机不确定的情况。
     *
     * @param webView 目标 WebView
     * @param afterLayout 高度调整完成后的回调
     * @param delays 延迟时间数组（毫秒），默认 [300L]
     */
    fun scheduleInlineContentFit(
        webView: WebView,
        afterLayout: (() -> Unit)? = null,
        delays: LongArray = longArrayOf(300L),
    ) {
        val generation = currentInlineContentGeneration(webView)
        delays.forEach { delayMillis ->
            webView.postDelayed({
                // 检查 WebView 是否仍然有效
                if (webView.handler == null || !webView.isAttachedToWindow) return@postDelayed
                fitInlineContent(webView, generation, afterLayout)
            }, delayMillis)
        }
    }

    /**
     * 登记触摸结束后的补测回调（图片懒加载等动态内容的高度兜底）。
     *
     * 只写 tag、**不装监听器**：触摸监听器由 [prepareForInlineContent] 统一装配
     * （MOVE 消费 + UP 补测）——一个 View 只能有一个 OnTouchListener，这里再
     * setOnTouchListener 会把「MOVE 消费」那一套覆盖掉，内部滑动复发。
     *
     * 调用顺序：先 [prepareForInlineContent] 再本方法（listener 由前者装配，
     * 漏装则 UP 补测不触发）。
     *
     * @param webView 目标 WebView
     * @param afterLayout 高度调整完成后的回调
     */
    fun installInlineContentRefitOnTouch(
        webView: WebView,
        afterLayout: (() -> Unit)? = null,
    ) {
        webView.setTag(R.id.inline_content_refit_callback, afterLayout)
    }

    /**
     * 注册常驻高度监听的回调桥。
     *
     * **必须在 loadData/loadUrl 之前调用**：`addJavascriptInterface` 只注入到此后创建的
     * document（与 `nameJava` 那几个接口同一限制），页面加载完再补注册，桥会是 undefined。
     *
     * @param webView 目标 WebView
     * @param afterLayout 高度调整完成后的回调
     */
    fun registerInlineContentFitBridge(
        webView: WebView,
        afterLayout: (() -> Unit)? = null,
    ) {
        val bridge = InlineContentFitBridge(webView, afterLayout)
        // 记下实例，归还池时好让它先把宿主页面的回调摘掉（见 release）
        webView.setTag(R.id.inline_content_fit_bridge, bridge)
        webView.addJavascriptInterface(bridge, inlineFitBridgeName)
    }

    /**
     * 启动常驻高度监听：注入 [inlineFitObserverScript]，让此后每一次内容变化都回调拟合。
     *
     * 在页面加载完成后调用（通常挂在 `WebViewClient.onPageFinished`）。脚本自身幂等，
     * 同一个 document 重复调用只会返回 'already'。装配顺序见 [registerInlineContentFitBridge]。
     */
    fun startInlineContentFitObserver(webView: WebView) {
        webView.evaluateJavascript(inlineFitObserverScript, null)
    }

    /**
     * 高度拟合回调桥（对应 [inlineFitObserverScript] 里的 `bridge.requestFit()`）。
     *
     * 只接受「内容变了」这一通知，**不接受高度值**——高度仍在 [fitInlineContent] 里用
     * [inlineHeightScript] 求值，避免第三方页面伪造数值把视图撑坏。
     *
     * **对宿主页面的引用必须可摘掉**（[detach]）：`addJavascriptInterface` 注册的对象
     * 会一直被页面那边的 JavaBridge 握着，`removeJavascriptInterface` 也要等 document
     * 换掉才真正松手。若这里强引用着页面传进来的 [afterLayout]（闭包通常攥着容器 View），
     * 归还到闲置池的 WebView 就会连带把整棵页面和 Activity 一起挂住——LeakCanary 报的
     * `WebViewPool.idlePools` 泄漏就是这条链。[release] 会在入池前调 [detach]。
     *
     * 声明为嵌套 public 类而非 private：`addJavascriptInterface` 是在 WebKit 侧反射调用的，
     * 私有类上的 public 方法存在 IllegalAccessException 风险（业内常见坑），不做这类约束。
     */
    class InlineContentFitBridge(
        private val webView: WebView,
        afterLayout: (() -> Unit)?,
    ) {

        private var fitting = false

        /** 宿主页面的回调；[detach] 后置空 */
        @Volatile
        private var afterLayout: (() -> Unit)? = afterLayout

        /** 是否已从宿主页面摘除（归还池后同一个桥可能还在 JS 侧残留） */
        @Volatile
        private var detached = false

        /** 摘掉对宿主页面的一切引用，只留 WebView 自身；归还池时调用 */
        fun detach() {
            detached = true
            afterLayout = null
        }

        @JavascriptInterface
        fun requestFit() {
            if (detached) return
            // 回调在 Chromium 线程上，post 回主线程才能动 View
            webView.post {
                // 入池后残留的桥不再测量：页面已经换成了空白页
                if (detached) return@post
                // 节流：内容连续变化时最多每 [inlineFitThrottleMs] 走一次测量
                if (fitting) return@post
                fitting = true
                fitInlineContent(webView, afterLayout)
                webView.postDelayed({ fitting = false }, inlineFitThrottleMs)
            }
        }
    }

    /**
     * 创建新的 WebView 实例
     *
     * @param scope 所属池作用域
     * @return 包装后的 WebView 对象
     */
    private fun createNewWebView(scope: Scope = Scope.GLOBAL): PooledWebView {
        val webView = VisibleWebView(MutableContextWrapper(appCtx))
        preInitWebView(webView)
        return PooledWebView(webView, generateId(), scope)
    }

    /**
     * 生成唯一 ID
     *
     * @return 格式为 "web_时间戳_随机数" 的唯一标识
     */
    private fun generateId(): String = "web_${System.currentTimeMillis()}_${Random.nextLong()}"

    /**
     * 预初始化 WebView
     *
     * 设置 WebView 的基本参数，在创建时调用。
     *
     * @param webView 目标 WebView
     */
    // 初始化
    @SuppressLint("SetJavaScriptEnabled")
    private fun preInitWebView(webView: WebView) {
        webView.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        webView.settings.apply {
            // 启用 JavaScript
            javaScriptEnabled = true
            // 允许混合内容（HTTP 和 HTTPS）
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            // 启用 DOM 存储
            domStorageEnabled = true
            // 允许媒体自动播放
            mediaPlaybackRequiresUserGesture = false
            // 允许访问内容提供者
            allowContentAccess = true
            // 启用缩放控件但隐藏缩放按钮
            builtInZoomControls = true
            displayZoomControls = false
            // 固定文字缩放比例
            textZoom = 100
        }
    }

    /**
     * 启动清理定时器
     *
     * 定时清理闲置过久的 WebView，释放内存。
     * 清理策略：
     * - 每 30 秒检查一次
     * - 闲置超过 5 分钟的 WebView 被销毁
     * - 最后一个 WebView 闲置 30 分钟后才销毁（保留备用）
     * - 所有 WebView 都被清理后，停止定时器
     */
    // 定时清理闲置过久的WebView
    private fun startCleanupTimer() {
        if (cleanupJob?.isActive == true) return
        cleanupJob = cleanupScope.launch {
            while (true) {
                delay(30_000) // 每30秒执行一次清理
                val now = System.currentTimeMillis()
                val toRemove = mutableListOf<PooledWebView>()
                var shouldCancel = false
                synchronized(this@WebViewPool) {
                    idlePools.forEach { (scope, idlePool) ->
                        for ((index, pooled) in idlePool.withIndex()) {
                            // 每个 Scope 池中最后一个 WebView 使用更长的超时时间
                            val timeout = if (index == 0) {
                                IDLE_TIME_OUT_LAST
                            } else {
                                IDLE_TIME_OUT
                            }
                            if (now - pooled.lastUseTime > timeout) {
                                toRemove.add(pooled)
                            }
                        }
                    }
                    // 从对应池中移除并销毁
                    toRemove.forEach { pooled ->
                        idlePools[pooled.scope]?.remove(pooled)
                        try {
                            pooled.realWebView.destroy()
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }
                    // 所有闲置池都为空时停止定时器
                    if (idlePools.values.all { it.isEmpty() }) {
                        shouldCancel = true
                    }
                }
                if (shouldCancel) {
                    needInitialize = true
                    this@launch.cancel()
                }
            }
        }
    }
}
