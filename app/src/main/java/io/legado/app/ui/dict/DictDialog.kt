@file:OptIn(ExperimentalMaterial3Api::class)

package io.legado.app.ui.dict

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.text.method.LinkMovementMethod
import android.view.ViewGroup
import android.view.textclassifier.TextClassifier
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.bumptech.glide.Glide
import com.bumptech.glide.request.RequestOptions
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.data.entities.DictRule
import io.legado.app.help.GlideImageGetter
import io.legado.app.help.InnerBrowserLinkResolver
import io.legado.app.help.TextViewTagHandler
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import io.legado.app.ui.widget.components.ScrollArea
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.widget.dialog.PhotoDialog
import io.legado.app.ui.widget.text.ScrollTextView
import io.legado.app.utils.GSON
import io.legado.app.utils.dpToPx
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.setHtml
import io.legado.app.utils.setMarkdown
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.toastOnUi
import io.noties.markwon.AbstractMarkwonPlugin
import io.noties.markwon.Markwon
import io.noties.markwon.MarkwonConfiguration
import io.noties.markwon.ext.tables.TablePlugin
import io.noties.markwon.html.HtmlPlugin
import io.noties.markwon.image.glide.GlideImagesPlugin
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.withContext
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.CircularProgressIndicator

private const val DictImageQuality = 88
private const val DictTextPaddingDp = 16

/** 面板宽度占窗口比与上限：手机按比例收缩，平板/横屏停在 560dp，与书签弹窗同档 */
private const val DictWidthRatio = 0.9f
private val DictMaxWidth = 560.dp

/**
 * 词典弹窗（Compose）。
 *
 * 旧版是 View 弹窗 + TabLayout + `ScrollTextView`：多词典按启用顺序排 tab，
 * 选中后查词，正文按 `<md>` 前缀分 Markdown / HTML 两路渲染。本版收口到
 * [BaseComposeDialogFragment] + [FragmentDialogSurface]，TabLayout 换成可横滚的
 * 可横滚的下划线标签栏（词典名数量不定且长短不一，等宽标签栏会截断），加载圈用原生进度指示器。
 *
 * **富文本仍走 `AndroidView` + [ScrollTextView]**：HTML 要靠 [GlideImageGetter]、
 * [TextViewTagHandler] 与自定义 `button` / 图片点击，Markdown 要靠 Markwon 的
 * `GlideImagesPlugin` + 长按图片跳 [PhotoDialog]；`shwidget` 的 Markdown 组件没有
 * 图片回调，也不处理 `<md>` 标记，直接替换会丢掉「长按看图」与书源按钮回调。
 * 这套 View 富文本工具链在书籍简介、发现页、视频页仍有消费方，口径与
 * `BookInfoIntroSection` 一致：TextView 由 `remember` 持有，`GlideImageGetter` 的
 * 启停/清理交给 [DisposableEffect]，文本更新交给 [LaunchedEffect]。
 *
 * 数据层保留 [DictViewModel]：切 tab 时 `dictJob?.cancel()` 取消防串、书源按钮
 * 点击回调都带状态，且它的 `onSuccess` / `onError` 回调本来就跑在主线程。
 */
class DictDialog() : BaseComposeDialogFragment() {

    constructor(word: String) : this() {
        arguments = Bundle().apply {
            putString("word", word)
        }
    }

    constructor(word: String, dictRule: DictRule) : this() {
        arguments = Bundle().apply {
            putString("word", word)
            putString("dictRule", GSON.toJson(dictRule))
        }
    }

    private val viewModel by viewModels<DictViewModel>()

    override fun onStart() {
        super.onStart()
        // 全屏透明窗口；面板按内容高居中、宽 0.9 屏且不超过 560dp，
        // 长正文最多吃 0.85 屏高
        setupFragmentDialogWindow()
    }

    @Composable
    override fun ComposeDialogContent() {
        val host = this@DictDialog

        val word = remember { host.arguments?.getString("word") }
        val previewRule = remember {
            GSON.fromJsonObject<DictRule>(host.arguments?.getString("dictRule")).getOrNull()
        }
        var rules by remember { mutableStateOf<List<DictRule>>(emptyList()) }
        var selectedIndex by rememberSaveable { mutableStateOf(0) }
        var content by remember { mutableStateOf<String?>(null) }
        var isLoading by remember { mutableStateOf(false) }

        LaunchedEffect(Unit) {
            if (word.isNullOrEmpty()) {
                host.toastOnUi(R.string.cannot_empty)
                host.dismiss()
                return@LaunchedEffect
            }
            if (previewRule != null) {
                rules = listOf(previewRule)
            } else {
                viewModel.initData { rules = it }
            }
        }
        // 旧版靠 TabLayout 添加首个 tab 触发 onTabSelected 发起查询；这里由
        // rules / selectedIndex 派生，重选同一个 tab 不会重复请求（key 未变）。
        LaunchedEffect(rules, selectedIndex, word) {
            val rule = rules.getOrNull(selectedIndex) ?: return@LaunchedEffect
            val query = word ?: return@LaunchedEffect
            isLoading = true
            content = null
            viewModel.dict(rule, query) { result ->
                isLoading = false
                content = result
            }
        }

        val currentRule = rules.getOrNull(selectedIndex)
        val onShowPhoto: (String) -> Unit = remember(host) {
            { source: String -> host.showDialogFragment(PhotoDialog(source)) }
        }
        // 显式约束成 (String, String) -> Unit：末尾若直接写 currentRule?.let { ... }，
        // lambda 会被推断成返回 Unit?，与 DictContent 的参数类型不匹配。
        val onButtonClick: (String, String) -> Unit = remember(host, currentRule) {
            { name: String, click: String ->
                val rule = currentRule
                if (rule != null) {
                    host.viewModel.onButtonClick(rule, name, click)
                }
            }
        }

        FragmentDialogSurface(
            onDismiss = { host.dismiss() },
            // 不传宽度时外壳默认 widthFraction = 1f，面板会直接贴到屏幕左右边；
            // 词典是居中对话框形态，按全项目口径收成 0.9 + 上限
            widthFraction = DictWidthRatio,
            maxWidth = DictMaxWidth,
            maxHeightFraction = 0.85f,
            title = stringResource(R.string.dict),
            contentPadding = PaddingValues(AppSpacing.lg),
        ) {
            if (rules.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            } else {
                PrimaryScrollableTabRow(
                    selectedTabIndex = selectedIndex,
                    // 面板自身已有 16dp 内边距；M3 默认 edgePadding 52dp 会把首个标签推到远离左侧，
                    // 只在少数字典时留下明显空白，与书架分组 Tab 行同口径改为 0
                    edgePadding = 0.dp,
                ) {
                    rules.forEachIndexed { index, rule ->
                        Tab(
                            selected = index == selectedIndex,
                            onClick = { selectedIndex = index },
                            text = { Text(text = rule.name) },
                        )
                    }
                }
                Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    // scrollbarOutset：面板内边距 16dp，滚动条要顶到面板边缘，否则悬在内容区右缘
                    ScrollArea(
                        modifier = Modifier.fillMaxSize(),
                        scrollbarOutset = AppSpacing.lg,
                    ) {
                        content?.let { raw ->
                            DictContent(
                                raw = raw,
                                onShowPhoto = onShowPhoto,
                                onButtonClick = onButtonClick,
                            )
                        }
                        if (content == null) {
                            Text(text = stringResource(R.string.loading), style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface))
                        }
                    }
                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    }
                }
            }
        }
    }
}

/** 按 `<md>` 前缀分流，逻辑与旧 `onTabSelected` 里的回调逐句对齐。 */
@Composable
private fun DictContent(
    raw: String,
    onShowPhoto: (String) -> Unit,
    onButtonClick: (String, String) -> Unit,
) {
    val contentTrimS = raw.trimStart()
    if (contentTrimS.startsWith("<md>")) {
        val lastIndex = contentTrimS.lastIndexOf("<")
        if (lastIndex < 4) {
            Text(
                text = contentTrimS,
                style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            DictMarkdown(
                mark = contentTrimS.substring(4, lastIndex),
                onShowPhoto = onShowPhoto,
            )
        }
    } else {
        DictHtml(
            html = raw,
            onShowPhoto = onShowPhoto,
            onButtonClick = onButtonClick,
        )
    }
}

@Composable
private fun DictHtml(
    html: String,
    onShowPhoto: (String) -> Unit,
    onButtonClick: (String, String) -> Unit,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    val textColor = MaterialTheme.colorScheme.onSurface.toArgb()
    val textSizeSp = MaterialTheme.typography.bodyMedium.fontSize.value
    // 图片可用宽取「面板实际内宽 − TextView 左右内边距」。面板自 2026-12 起有宽度上限，
    // 再按屏宽算会让平板 / 横屏下的图宽于面板，右侧被裁
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val imageWidthPx = with(LocalDensity.current) {
            (maxWidth - (DictTextPaddingDp * 2).dp).toPx().toInt()
        }.coerceAtLeast(1)
        val textView = remember { buildDictTextView(context, textColor, textSizeSp) }
        val imageGetter = remember(textView, imageWidthPx) {
            GlideImageGetter(context, textView, lifecycle, imageWidthPx)
        }
        val tagHandler = remember(onButtonClick) {
            TextViewTagHandler(object : TextViewTagHandler.OnButtonClickListener {
                override fun onButtonClick(name: String, click: String) {
                    onButtonClick("button $name", click)
                }
            })
        }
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
        LaunchedEffect(html, imageGetter, tagHandler, onShowPhoto, onButtonClick) {
            textView.setHtml(
                html,
                imageGetter,
                tagHandler,
                imgOnLongClickListener = { source -> onShowPhoto(source) },
                imgOnClickListener = { click -> onButtonClick("image", click) },
            )
        }
        AndroidView(factory = { textView }, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun DictMarkdown(
    mark: String,
    onShowPhoto: (String) -> Unit,
) {
    val context = LocalContext.current

    val textColor = MaterialTheme.colorScheme.onSurface.toArgb()
    val textSizeSp = MaterialTheme.typography.bodyMedium.fontSize.value
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        // 与 DictHtml 同口径：按面板实际内宽扣掉 TextView 左右内边距
        val imageWidthPx = with(LocalDensity.current) {
            (maxWidth - (DictTextPaddingDp * 2).dp).toPx().toInt()
        }.coerceAtLeast(1)
        // Markwon 实例按同宽复用（旧版每次渲染都重建一整个实例）
        val markwon = remember(imageWidthPx) { buildDictMarkwon(context, imageWidthPx) }
        val textView = remember { buildDictTextView(context, textColor, textSizeSp) }
        LaunchedEffect(mark, markwon, textView, onShowPhoto) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                textView.setTextClassifier(TextClassifier.NO_OP)
            }
            val spanned = withContext(IO) { markwon.toMarkdown(mark) }
            textView.setMarkdown(markwon, spanned) { source -> onShowPhoto(source) }
        }
        AndroidView(factory = { textView }, modifier = Modifier.fillMaxWidth())
    }
}

private fun buildDictMarkwon(context: Context, imageWidthPx: Int): Markwon = Markwon.builder(context)
    .usePlugin(object : AbstractMarkwonPlugin() {
        override fun configureConfiguration(builder: MarkwonConfiguration.Builder) {
            // Markdown 链接统一走内置浏览器
            builder.linkResolver(InnerBrowserLinkResolver)
        }
    })
    .usePlugin(
        GlideImagesPlugin.create(
            Glide.with(context)
                .applyDefaultRequestOptions(
                    RequestOptions()
                        .override(imageWidthPx)
                        .encodeQuality(DictImageQuality),
                ),
        ),
    )
    .usePlugin(HtmlPlugin.create())
    .usePlugin(TablePlugin.create(context))
    .build()

/**
 * 词典正文 TextView：复刻旧 `dialog_dict.xml` 的 `ScrollTextView`。
 *
 * 颜色走 token，字号取 Compose 字阶；`setHtml` / `setMarkdown` 内部会再挂
 * `LinkMovementMethod` 与图片点击处理，这里先给纯文本兜底。
 */
private fun buildDictTextView(
    context: Context,
    textColor: Int,
    textSizeSp: Float,
): ScrollTextView = ScrollTextView(context, null).apply {
    layoutParams = ViewGroup.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT,
    )
    val padding = DictTextPaddingDp.dpToPx()
    setPadding(padding, padding, padding, padding)
    textSize = textSizeSp
    setTextColor(textColor)
    movementMethod = LinkMovementMethod.getInstance()
    setTextIsSelectable(true)
    isClickable = true
    isFocusable = true
}
