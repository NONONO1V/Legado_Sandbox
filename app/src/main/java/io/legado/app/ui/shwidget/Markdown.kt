package io.legado.app.ui.shwidget

import android.content.Context
import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.bumptech.glide.Glide
import com.bumptech.glide.request.target.CustomTarget
import com.bumptech.glide.request.transition.Transition
import com.mikepenz.markdown.compose.MarkdownElement
import com.mikepenz.markdown.m3.Markdown as LibraryMarkdown
import com.mikepenz.markdown.m3.markdownTypography
import com.mikepenz.markdown.model.ImageData
import com.mikepenz.markdown.model.ImageTransformer
import com.mikepenz.markdown.model.MarkdownTypography
import com.mikepenz.markdown.model.State
import com.mikepenz.markdown.model.markdownDimens
import com.mikepenz.markdown.model.rememberMarkdownState
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.widget.components.AppDrawablePainter
import io.legado.app.utils.openInInnerBrowser
import io.legado.app.utils.openUrl
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

/**
 * Markdown 正文（帮助文档 / 更新日志 / 说明类弹窗共用）。
 *
 * ## 渲染管线
 *
 * Compose 原生渲染（`multiplatform-markdown-renderer`）：JetBrains markdown 解析出 AST，
 * 每个节点映射到一个 `@Composable`。与旧的 `AndroidView + Markwon` 相比，结构性收益有两点：
 *
 * 1. **样式与 AST 分离**：颜色走库默认的 `markdownColor()`（读 `MaterialTheme`，而
 *    `LegadoTheme` 的 MaterialTheme 正是从主题角色色派生的），
 *    字号由 [compactMarkdownTypography] 固定压小一档（正文 14sp、标题最高 20sp），
 *    字体族仍从主题样式 copy 而来。换肤换字体只需要重组，**不再需要重新解析**——
 *    旧实现样式烧在 span 里，必须整份重建 Markwon。
 * 2. **行定位精确化**：旧实现按「原始行号 / 原始总行数」比例估算渲染行（表格 / 图片一多就漂），
 *    现在按 AST 节点的 `startOffset` 直接滚到对应节点，见 [scrollToLine]。
 *
 * ## 链接
 *
 * 库默认的 `LinkInteractionListener` 走 `LocalUriHandler.openUri`（即 `ACTION_VIEW` 外开）。
 * 这里在子树外层包一层 `LocalUriHandler`，接回旧 `InnerBrowserLinkResolver` 的口径：
 * 按 `AppConfig.mdLinkInnerBrowser` 决定内嵌浏览器还是外部打开。
 *
 * ## 图片
 *
 * 库官方只带 coil2/coil3 的 [ImageTransformer]，项目图片栈统一 Glide，所以这里自写
 * [GlideImageTransformer]：Drawable 链路（GIF/动画 WebP 不能走 `asBitmap()`，只有首帧），
 * painter 复用 `AppImage` 的 `AppDrawablePainter`（动图每帧驱动重绘）。
 *
 * ## 与统一设计口径的差异
 *
 * 正文内部一律库默认渲染：不覆写 `markdownComponents`、不套 Sh 组件、不注入 token 色板，
 * 表格 / 代码块 / 引用保持库默认形态。唯一的外挂是 [compactMarkdownTypography] 把固定
 * 字号压小一档——这是明确要求的产品口径，不视为偏差。
 *
 * 圆角同样清零：库默认给代码块与表格容器各 8dp 圆角（`MarkdownDimens.codeBackgroundCornerSize`
 * / `tableCornerSize`），经 `markdownDimens(… = 0.dp)` 显式关掉，只留背景色。行内代码的
 * 背景是 Compose 原生直角 span（`RoundedCornerSpanPainter` 默认未注册），图片 / 引用 /
 * alert 无圆角。
 *
 * ## 与 Markwon 的关系
 *
 * Markwon **没有从项目里删除**：View 侧的 `DictDialog` / 书籍简介区 /
 * `VideoPlayerActivity` 仍在用它。这里只把 Compose 侧的正文换成原生渲染，两条管线并存。
 *
 * @param markdown 原始 markdown 文本
 * @param scrollToLine 定位滚动到的行号（**1-based，原始 markdown 的行号**），0 表示不滚。
 *   换算成字符 offset 后找到第一个覆盖它的 AST 节点，`animateScrollToItem` 滚过去。
 *   换文档 / 换肤不会重复触发（LaunchedEffect 的 key 是「解析结果 + 行号」）。
 */
@Composable
fun Markdown(
    markdown: String,
    modifier: Modifier = Modifier,
    scrollToLine: Int = 0,
) {
    val context = LocalContext.current

    // 异步解析；retainState 让重解析期间旧内容继续显示，不闪 loading
    val markdownState = rememberMarkdownState(content = markdown, retainState = true)
    val uiState by markdownState.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()

    CompositionLocalProvider(LocalUriHandler provides rememberMarkdownUriHandler(context)) {
        SelectionContainer {
            LibraryMarkdown(
                markdownState = markdownState,
                typography = compactMarkdownTypography(),
                dimens = sharedMarkdownDimens(),
                imageTransformer = remember(context) { GlideImageTransformer(context) },
                modifier = modifier,
                // 自搭 LazyColumn（库的 LazyMarkdownSuccess 不外传 LazyListState，
                // 而行定位需要自己的 scroll state）；key 用节点 startOffset 保证文档
                // 局部更新时列表项身份稳定
                success = { success, components, successModifier ->
                    LazyColumn(
                        modifier = successModifier,
                        state = listState,
                    ) {
                        items(
                            items = success.node.children,
                            key = { node -> node.startOffset },
                            contentType = { node -> node.type },
                        ) { node ->
                            MarkdownElement(node, components, success.content)
                        }
                    }
                },
            )
        }
    }

    // 定位滚动：解析完成（或行号变化）后按 AST 节点滚一次
    LaunchedEffect(uiState, scrollToLine) {
        val success = uiState as? State.Success ?: return@LaunchedEffect
        if (scrollToLine <= 0) return@LaunchedEffect
        val offset = lineToOffset(markdown, scrollToLine)
        val index = success.node.children.indexOfFirst { it.startOffset >= offset }
        if (index >= 0) {
            listState.animateScrollToItem(index)
        }
    }
}

/**
 * 嵌入外层滚动容器的 Markdown 正文（AI 对话消息）。
 *
 * 与 [Markdown] 共用同一套解析、M3 字阶、链接与图片管线，成功态改用 [Column] 铺开
 * AST 节点，不自带纵向滚动，避免与外层 LazyColumn 形成嵌套滚动冲突。
 */
@Composable
fun InlineMarkdown(
    markdown: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val markdownState = rememberMarkdownState(content = markdown, retainState = true)
    CompositionLocalProvider(LocalUriHandler provides rememberMarkdownUriHandler(context)) {
        SelectionContainer {
            LibraryMarkdown(
                markdownState = markdownState,
                typography = compactMarkdownTypography(),
                dimens = sharedMarkdownDimens(),
                imageTransformer = remember(context) { GlideImageTransformer(context) },
                modifier = modifier,
                success = { success, components, successModifier ->
                    Column(modifier = successModifier) {
                        for (node in success.node.children) {
                            key(node.startOffset) {
                                MarkdownElement(node, components, success.content)
                            }
                        }
                    }
                },
            )
        }
    }
}

/** 链接点击：包一层 UriHandler 把库的默认行为（ACTION_VIEW）换成应用内口径。 */
@Composable
private fun rememberMarkdownUriHandler(context: Context): UriHandler = remember(context) {
    object : UriHandler {
        override fun openUri(uri: String) {
            if (AppConfig.mdLinkInnerBrowser) {
                context.openInInnerBrowser(uri)
            } else {
                context.openUrl(uri)
            }
        }
    }
}

@Composable
private fun sharedMarkdownDimens() = markdownDimens(
    // 库默认给代码块/表格容器 8dp 圆角（MarkdownDimens 的两个 cornerSize），
    // 显式清零——直角更素，背景色保留
    codeBackgroundCornerSize = 0.dp,
    tableCornerSize = 0.dp,
    // 库的表格按「列数 × 单元格宽」算总宽，只有总宽超过容器才挂 horizontalScroll。
    // 默认 160dp 让两列表格（320dp）在手机上刚好放得下，被压成窄列且无法左右滑；
    // 提到 200dp 让窄表也超过内容宽度，列宽不再被挤压、可按住表格左右滑动。
    tableCellWidth = 200.dp,
)

/**
 * Markdown 正文专用字号标度：比库默认小一档。
 *
 * 库的 m3 默认直接读 `MaterialTheme.typography`，正文是 `bodyLarge`（base 16sp），
 * 帮助文档 / 更新日志这类长正文放在弹窗里偏大。这里正文与列表统一降到 `bodyMedium`
 * （sm 14sp），标题档同步收敛（h1 36sp → 20sp），引用斜体、行内代码等宽。
 *
 * 只改字号 / 行高 / 字重：字体族从主题样式 copy 而来（`LocalAppFonts` 三族经
 * MaterialTheme 反推），等宽族显式取 `mono`——库默认写死 `FontFamily.Monospace`，
 * 违反项目「组件不写死字体族」的口径。换自定义字体自动跟随，不需要重解析。
 */
@Composable
private fun compactMarkdownTypography(): MarkdownTypography {
    val typography = MaterialTheme.typography
    val text = typography.bodyMedium
    return markdownTypography(
        h1 = typography.headlineMedium,
        h2 = typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
        h3 = typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        h4 = typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
        h5 = typography.titleSmall,
        h6 = typography.titleSmall,
        text = text,
        code = text.copy(fontFamily = LocalAppFonts.current.mono),
        inlineCode = text.copy(
            fontFamily = LocalAppFonts.current.mono,
            fontSize = TextUnit.Unspecified,
        ),
        quote = text.copy(fontStyle = FontStyle.Italic),
        paragraph = text,
        ordered = text,
        bullet = text,
        list = text,
        textLink = TextLinkStyles(
            // 不用 TextStyle.toSpanStyle()：Compose 里那个是 internal，
            // 同包只有私有的 StyleSpan.toSpanStyle()，外部调用解析不到。
            // 只列要覆盖的两项，其余（字体族/字号/颜色）留给外层 text 继承。
            style = SpanStyle(
                fontWeight = FontWeight.Bold,
                textDecoration = TextDecoration.Underline,
            ),
        ),
        table = text,
        alertTitle = text.copy(fontWeight = FontWeight.Bold),
    )
}

/**
 * 原始行号（1-based）→ 字符 offset（该行第一个字符的位置）。
 *
 * AST 节点的 startOffset/endOffset 是字符 offset，与行号不是一回事；搜索回调传回来的是
 * 行号，先换算再比较。行号越界（超出总行数）时返回 content 末尾。
 */
private fun lineToOffset(content: String, lineNumber: Int): Int {
    if (lineNumber <= 1) return 0
    var line = 1
    var offset = 0
    while (line < lineNumber && offset < content.length) {
        val newline = content.indexOf('\n', offset)
        if (newline < 0) return content.length
        offset = newline + 1
        line++
    }
    return offset
}

/**
 * Glide 版 [ImageTransformer]。
 *
 * 加载不按控件尺寸 `override`：markdown 图片的显示大小由库的占位测量（
 * [ImageTransformer.placeholderConfig]）决定，请求时还不知道，让 Glide 按原图解码。
 */
private class GlideImageTransformer(private val context: Context) : ImageTransformer {

    @Composable
    override fun transform(link: String): ImageData? {
        var drawable by remember(link) { mutableStateOf<Drawable?>(null) }
        LaunchedEffect(link) {
            drawable = loadDrawable(link)
        }
        val loaded = drawable ?: return null
        return ImageData(painter = remember(loaded) { AppDrawablePainter(loaded) })
    }

    /**
     * 走 Drawable 而不是 Bitmap：`asBitmap()` 对 GIF / 动画 WebP 只解出第一帧。
     * `onResourceReady` 与 `onLoadFailed` 可能被先后调用（后台恢复时 Glide 重新调度），
     * 用 [AtomicBoolean] 保证只 resume 一次；协程取消时清掉 target。
     */
    private suspend fun loadDrawable(link: String): Drawable? = suspendCancellableCoroutine { cont ->
        val requestManager = Glide.with(context)
        val resumed = AtomicBoolean(false)
        val target = object : CustomTarget<Drawable>() {
            override fun onResourceReady(resource: Drawable, transition: Transition<in Drawable>?) {
                if (resumed.compareAndSet(false, true) && cont.isActive) {
                    // 动图显式开播：View 版由 ImageView 代劳，Compose 侧没有这一层
                    (resource as? Animatable)?.start()
                    cont.resume(resource)
                }
            }

            override fun onLoadCleared(placeholder: Drawable?) = Unit

            override fun onLoadFailed(errorDrawable: Drawable?) {
                if (resumed.compareAndSet(false, true) && cont.isActive) {
                    cont.resume(null)
                }
            }
        }
        cont.invokeOnCancellation {
            runCatching { requestManager.clear(target) }
        }
        requestManager.load(link).into(target)
    }
}
