package io.legado.app.ui.book.read

import androidx.compose.material3.Button

import androidx.compose.material3.FilterChip
import io.legado.app.ui.theme.appRadius
import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.net.http.SslError
import android.util.AttributeSet
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.net.toUri
import io.legado.app.R
import io.legado.app.help.source.SourceRecycleBinHelp
import io.legado.app.help.webView.PooledWebView
import io.legado.app.help.webView.WebViewPool
import io.legado.app.ui.book.read.websearch.SearchEngine
import io.legado.app.ui.book.read.websearch.SearchEngineHelper
import io.legado.app.ui.widget.components.M3Sheet
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.utils.openUrl
import io.legado.app.utils.setDarkeningAllowed
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.visible
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import kotlin.math.roundToInt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextField
import io.legado.app.ui.widget.components.M3Input
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.DragIndicator

/**
 * 网页搜索面板：阅读界面长按选中文字后，用搜索引擎搜这一段。
 *
 * 宿主仍是 `FrameLayout`——它由 `activity_book_read.xml` 挂载，阅读页直接调
 * [open] / [close] / [canGoBack] / [goBack] / [onDestroy]，换成 Dialog 或 Fragment 会改掉
 * 这整套调用方式。内容层整块换成 Compose：
 *
 * - **面板高度**是 `mutableStateOf` 的像素值，拖动把手改它、松手按比例吸附，
 *   比旧版「改 `layoutParams.height` 再 `requestLayout`」少一次手工布局。
 * - **搜索引擎**列表、当前选中项、页面加载进度都是组合状态，管理面板改完直接重组，
 *   不再需要 `refreshEngineButtons()` 那种「逐个 child 改文字颜色与底色」。
 * - **WebView 仍是 View**：池里的实例挂进 [webViewHost]，再交给 `AndroidView`。
 *   面板只是 `GONE` 时不会重建 `WebView`，所以搜索页与历史都还在。
 */
class ReadWebSearchPanel @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {

    /** 搜索引擎列表与当前选中项 */
    private var engines by mutableStateOf(SearchEngineHelper.loadSearchEngines(context))
    private var selectedEngineIndex by mutableIntStateOf(0)

    /** 面板高度（像素）。0 表示还没打开过，组合里按 0 高处理 */
    private var sheetHeightPx by mutableIntStateOf(0)

    /** 页面加载进度 0..100，满 100 时进度条收起。别叫 progress，`WebView.apply` 作用域里会撞 `getProgress()` */
    private var pageProgress by mutableIntStateOf(0)

    /** 搜索框内容；提交搜索时以它为准 */
    private var query by mutableStateOf("")

    private var menuExpanded by mutableStateOf(false)
    private var engineSheetVisible by mutableStateOf(false)
    private var engineEditor by mutableStateOf<IndexedEngine?>(null)
    private var pendingDelete by mutableStateOf<IndexedEngine?>(null)

    private var isSwitchingEngine = false
    private var lastLoadedEngineUrl: String? = null

    /** 拖动中：起拖时的高度与累计位移 */
    private var dragStartHeight = 0
    private var dragAccum = 0f

    /** WebView 的容器（`AndroidView` 的 factory 返回它，池里的 WebView 按需挂进来） */
    private val webViewHost = FrameLayout(context)

    private var pooledWebView: PooledWebView? = null
    private val webView: WebView
        get() = pooledWebView!!.realWebView

    private val composeView = ComposeView(context).apply {
        // 面板只是隐藏时视图不移出窗口，组合不会重建；真正销毁（Activity 结束）时再释放
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent {
            LegadoTheme {
                PanelContent()
            }
        }
    }

    init {
        visibility = GONE
        setBackgroundColor(Color.TRANSPARENT)
        addView(composeView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    /**
     * 打开搜索面板
     *
     * @param query 搜索关键词
     */
    fun open(query: String) {
        val normalizedQuery = query.trim()
        if (normalizedQuery.isEmpty()) {
            return
        }
        ensureWebView()
        webView.resumeTimers()
        webView.onResume()
        selectedEngineIndex = SearchEngineHelper.defaultEngineIndex(context, engines)
        visible()
        bringToFront()
        setSheetHeight((resources.displayMetrics.heightPixels * COLLAPSED_RATIO).roundToInt())
        loadSearch(normalizedQuery)
    }

    /**
     * 关闭搜索面板
     */
    fun close() {
        pooledWebView?.realWebView?.stopLoading()
        visibility = GONE
    }

    /**
     * 销毁时释放 WebView
     */
    fun onDestroy() {
        pooledWebView?.let {
            // 先摘出视图树再回收，避免池里留着一个还挂在上一级节点上的实例
            webViewHost.removeAllViews()
            WebViewPool.release(it)
        }
        pooledWebView = null
    }

    /**
     * 是否可以返回上一页
     */
    fun canGoBack(): Boolean = isShown && pooledWebView != null && webView.canGoBack()

    /**
     * 返回上一页
     */
    fun goBack() {
        if (canGoBack()) {
            webView.goBack()
        }
    }

    // region Compose 内容

    @Composable
    private fun PanelContent() {
        val density = LocalDensity.current
        // 遮罩层：点空白处收起（旧版是面板根视图的 OnClickListener）
        val scrimInteraction = remember { MutableInteractionSource() }
        val sheetInteraction = remember { MutableInteractionSource() }
        val sheetHeight = with(density) { sheetHeightPx.coerceAtLeast(0).toDp() }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = scrimInteraction,
                    indication = null,
                    onClick = ::close,
                ),
        ) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(sheetHeight)
                    .clip(
                        RoundedCornerShape(
                            topStart = appRadius(),
                            topEnd = appRadius(),
                        ),
                    )
                    .background(MaterialTheme.colorScheme.background)
                    // 吃掉面板上的点击，别穿透到遮罩层
                    .clickable(
                        interactionSource = sheetInteraction,
                        indication = null,
                        onClick = {},
                    ),
            ) {
                DragHandle()
                SearchRow()
                EngineRow()
                if (pageProgress in 1..99) {
                    LinearProgressIndicator(
                        progress = { pageProgress / 100f },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                AndroidView(
                    factory = { webViewHost },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                )
            }

            EngineManageSheet()
            val editor = engineEditor
            if (editor != null) {
                EngineEditDialog(editor)
            }
            val deleting = pendingDelete
            if (deleting != null) {
                DeleteEngineDialog(deleting)
            }
        }
    }

    @Composable
    private fun DragHandle() {
        val handleColor = MaterialTheme.colorScheme.onSurfaceVariant
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = {
                            dragStartHeight = sheetHeightPx
                            dragAccum = 0f
                        },
                        onDragEnd = { settleSheet() },
                        onDragCancel = { settleSheet() },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            dragAccum += dragAmount
                            // 面板贴底：往上拖（负值）增高
                            setSheetHeight(dragStartHeight - dragAccum.toInt())
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(width = 42.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(handleColor.copy(alpha = 0.35f)),
            )
        }
    }

    @Composable
    private fun SearchRow() {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .padding(start = AppSpacing.md, end = AppSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { if (canGoBack()) goBack() }) {
                Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back), tint = MaterialTheme.colorScheme.onSurface)
            }
            M3Input(value = query, onValueChange = { query = it }, modifier = Modifier.weight(1f), singleLine = true, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { loadSearch(query) }), placeholder = stringResource(R.string.web_search))
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more), tint = MaterialTheme.colorScheme.onSurface)
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(onClick = {
                        menuExpanded = false
                        pooledWebView?.realWebView?.reload()
                    }, text = { Text(text = stringResource(R.string.refresh)) })
                    DropdownMenuItem(onClick = {
                        menuExpanded = false
                        engineSheetVisible = true
                    }, text = { Text(text = stringResource(R.string.edit)) })
                }
            }
        }
    }

    @Composable
    private fun EngineRow() {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            engines.forEachIndexed { index, engine ->
                FilterChip(
                    selected = index == selectedEngineIndex,
                    onClick = { selectEngine(index) },
                    border = null,
                    label = { Text(text = engine.title, style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                )
            }
        }
    }

    /** 引擎管理：标题 + 长按拖动排序的列表 + 新增入口 */
    @Composable
    private fun EngineManageSheet() {
        if (!engineSheetVisible) {
            return
        }

        val newEngineTitle = stringResource(R.string.web_search_engine_new)
        // 拖拽期间的本地副本，松手才落盘（与旧版「拖完再 save」一致）
        var localEngines by remember(engines) { mutableStateOf(engines) }
        val listState = rememberLazyListState()
        val reorderableState = rememberReorderableLazyListState(listState) { from, to ->
            localEngines = localEngines.toMutableList().apply {
                if (isEmpty()) return@apply
                val fromIndex = from.index.coerceIn(0, lastIndex)
                val toIndex = to.index.coerceIn(0, lastIndex)
                if (fromIndex in indices && toIndex in indices) {
                    add(toIndex, removeAt(fromIndex))
                }
            }
        }
        LaunchedEffect(reorderableState.isAnyItemDragging) {
            if (!reorderableState.isAnyItemDragging && localEngines != engines) {
                persistEngines(localEngines)
            }
        }

        M3Sheet(
            show = true,
            onDismissRequest = { engineSheetVisible = false },
            title = stringResource(R.string.web_search_engines),
        ) {
            Text(
                text = stringResource(R.string.web_search_engines_tip),
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = LocalAppFonts.current.body,
                ),
            )
            Spacer(modifier = Modifier.height(AppSpacing.sm))
            // 列表要长按拖动排序，得是 LazyColumn；用 heightIn 给它一个有界高度，
            // 否则在抽屉的纵向滚动里量不出高度
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
            ) {
                itemsIndexed(
                    items = localEngines,
                    key = { _, engine -> engine.url },
                ) { index, engine ->
                    ReorderableItem(reorderableState, key = engine.url) { isDragging ->
                        EngineRowItem(
                            engine = engine,
                            isDefault = SearchEngineHelper.isDefaultEngine(context, index, engine),
                            onSetDefault = {
                                SearchEngineHelper.saveDefaultEngineUrl(context, engine.url)
                            },
                            onEdit = { engineEditor = IndexedEngine(index, engine) },
                            onDelete = { pendingDelete = IndexedEngine(index, engine) },
                            modifier = Modifier
                                .zIndex(if (isDragging) 1f else 0f)
                                .longPressDraggableHandle(),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(AppSpacing.sm))
            FilledTonalButton(onClick = { engineEditor = IndexedEngine(-1, SearchEngine(newEngineTitle, SearchEngine.BING_TEMPLATE.url)) }, modifier = Modifier.fillMaxWidth()) { Text(text = stringResource(R.string.web_search_engine_add)) }
        }
    }

    @Composable
    private fun EngineRowItem(
        engine: SearchEngine,
        isDefault: Boolean,
        onSetDefault: () -> Unit,
        onEdit: () -> Unit,
        onDelete: () -> Unit,
        modifier: Modifier = Modifier,
    ) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = AppSpacing.xs),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = engine.title,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontFamily = LocalAppFonts.current.body,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (isDefault) {
                    Text(
                        text = stringResource(R.string.text_default),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                            .padding(horizontal = AppSpacing.sm, vertical = 2.dp),
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.primary,
                            fontFamily = LocalAppFonts.current.body,
                        ),
                    )
                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                }
                Icon(imageVector = Icons.Outlined.DragIndicator, contentDescription = null, modifier = Modifier.size(AppIcons.sm))
            }
            Text(
                text = engine.url,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = LocalAppFonts.current.body,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onSetDefault, modifier = Modifier.height(32.dp), enabled = !isDefault) {
                    Text(
                        text = stringResource(
                            if (isDefault) R.string.text_default else R.string.engine_set_default,
                        ),
                    )
                }
                TextButton(onClick = onEdit, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.edit)) }
                TextButton(
                    onClick = onDelete,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Text(text = stringResource(R.string.delete))
                }
            }
        }
    }

    @Composable
    private fun EngineEditDialog(editor: IndexedEngine) {
        val bingTitle = stringResource(R.string.web_search_engine_bing_name)
        val baiduTitle = stringResource(R.string.web_search_engine_baidu_name)
        var name by remember(editor) { mutableStateOf(editor.engine.title) }
        var url by remember(editor) { mutableStateOf(editor.engine.url) }
        AlertDialog(
            onDismissRequest = { engineEditor = null },
            title = {
                Text(
                    text = stringResource(
                        if (editor.index >= 0) R.string.edit else R.string.web_search_engine_add,
                    ),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 2,
                )
            },
            text = {
                Column {
                    M3Input(value = name, onValueChange = { name = it }, placeholder = stringResource(R.string.web_search_engine_name))
                    Spacer(modifier = Modifier.height(AppSpacing.sm))
                    OutlinedTextField(value = url, onValueChange = { url = it }, singleLine = false, maxLines = 3, placeholder = { Text(text = stringResource(R.string.web_search_engine_url_hint)) })
                    Spacer(modifier = Modifier.height(AppSpacing.md))
                    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                        FilledTonalButton(onClick = {
                            name = bingTitle
                            url = SearchEngine.BING_TEMPLATE.url
                        }, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.web_search_engine_bing)) }
                        FilledTonalButton(onClick = {
                            name = baiduTitle
                            url = SearchEngine.BAIDU_TEMPLATE.url
                        }, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.web_search_engine_baidu)) }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { engineEditor = null }) {
                    Text(text = stringResource(R.string.cancel))
                }
            },
            confirmButton = {
                Button(
                    onClick = { saveEngine(editor.index, name, url) },
                ) {
                    Text(text = stringResource(R.string.action_save))
                }
            },
        )
    }

    @Composable
    private fun DeleteEngineDialog(target: IndexedEngine) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = {
                Text(text = stringResource(R.string.web_search_engine_delete_title), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
            },
            text = {
                Text(
                    text = stringResource(R.string.web_search_engine_delete_confirm, target.engine.title),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontFamily = LocalAppFonts.current.body,
                    ),
                )
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(text = stringResource(R.string.cancel))
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        deleteEngineAt(target.index)
                        pendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text(text = stringResource(R.string.delete))
                }
            },
        )
    }

    // endregion

    // region 搜索引擎数据

    /** 切换引擎：记下默认引擎并重新搜当前关键词（旧版还逐个改按钮配色，现在由选中态驱动） */
    private fun selectEngine(index: Int) {
        val engine = engines.getOrNull(index) ?: return
        selectedEngineIndex = index
        SearchEngineHelper.saveDefaultEngineUrl(context, engine.url)
        loadSearch(query)
    }

    /** 落盘整份引擎列表；[selectUrl] 非空时把选中项切到该引擎（新增后选中新引擎） */
    private fun persistEngines(list: List<SearchEngine>, selectUrl: String? = null) {
        engines = list
        SearchEngineHelper.ensureValidDefaultEngine(context, engines)
        SearchEngineHelper.saveSearchEngines(context, engines)
        selectedEngineIndex = if (selectUrl != null) {
            engines.indexOfFirst { it.url == selectUrl }.coerceAtLeast(0)
        } else {
            SearchEngineHelper.defaultEngineIndex(context, engines)
        }
        loadSearch(query)
    }

    /** 新增或编辑一条引擎；校验不过就 toast 并留在弹窗里（不清 `engineEditor`） */
    private fun saveEngine(index: Int, title: String, url: String) {
        val newEngine = SearchEngine(
            title = title.trim(),
            url = url.trim(),
        )
        if (newEngine.title.isBlank() || newEngine.url.isBlank()) {
            context.toastOnUi(R.string.non_null_name_url)
            return
        }
        if (!newEngine.url.contains(SearchEngine.QUERY_PLACEHOLDER)) {
            context.toastOnUi(
                context.getString(
                    R.string.web_search_engine_url_missing,
                    SearchEngine.QUERY_PLACEHOLDER,
                ),
            )
            return
        }
        if (index >= 0) {
            if (index !in engines.indices) {
                engineEditor = null
                return
            }
            val list = engines.toMutableList().apply { set(index, newEngine) }
            if (SearchEngineHelper.getDefaultEngineUrl(context).isNullOrBlank()) {
                SearchEngineHelper.saveDefaultEngineUrl(context, newEngine.url)
            }
            persistEngines(list)
        } else {
            persistEngines(engines + newEngine, selectUrl = newEngine.url)
        }
        engineEditor = null
    }

    /** 删除一条引擎：先进回收站再落盘（与旧版一致，可从回收站恢复） */
    private fun deleteEngineAt(index: Int) {
        val engine = engines.getOrNull(index) ?: return
        SourceRecycleBinHelp.recycleSearchEngines(listOf(engine))
        persistEngines(engines.toMutableList().apply { removeAt(index) })
    }

    // endregion

    // region WebView

    /**
     * 确保 WebView 已初始化：从池里取一个实例挂到 [webViewHost]，
     * `AndroidView` 直接复用这个容器，不再参与创建与销毁
     */
    private fun ensureWebView() {
        if (pooledWebView != null) {
            return
        }
        pooledWebView = WebViewPool.acquire(context)
        webView.apply {
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    if (isSwitchingEngine) {
                        webView.clearHistory()
                        isSwitchingEngine = false
                    }
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): Boolean = shouldOverrideUrlLoading(request?.url)

                @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
                override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean = shouldOverrideUrlLoading(url?.toUri())

                override fun onReceivedSslError(
                    view: WebView?,
                    handler: SslErrorHandler?,
                    error: SslError?,
                ) {
                    handler?.proceed()
                }

                private fun shouldOverrideUrlLoading(uri: Uri?): Boolean = when (uri?.scheme) {
                    "http", "https" -> false
                    null -> true
                    else -> {
                        context.openUrl(uri)
                        true
                    }
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    pageProgress = newProgress
                }
            }
            setBackgroundColor(Color.WHITE)
            settings.apply {
                useWideViewPort = true
                loadWithOverviewMode = true
                setDarkeningAllowed(false)
            }
        }
        webViewHost.addView(
            webView,
            FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )
    }

    /** 载入搜索结果：换引擎就标记一次，等 `onPageFinished` 清历史 */
    private fun loadSearch(keyword: String) {
        val normalizedQuery = keyword.trim()
        if (normalizedQuery.isEmpty()) {
            return
        }
        query = normalizedQuery
        val engine = engines.getOrNull(selectedEngineIndex) ?: return
        if (lastLoadedEngineUrl != engine.url) {
            isSwitchingEngine = true
            lastLoadedEngineUrl = engine.url
        }
        webView.loadUrl(engine.buildUrl(normalizedQuery))
    }

    // endregion

    // region 面板高度

    /** 松手后按当前高度吸附到「半开 / 全开」，低于阈值直接关掉 */
    private fun settleSheet() {
        val screenHeight = resources.displayMetrics.heightPixels
        val currentHeight = sheetHeightPx
        if (currentHeight < screenHeight * MIN_RATIO_BEFORE_DISMISS) {
            close()
            return
        }
        val targetRatio = if (currentHeight > screenHeight * 0.72f) {
            EXPANDED_RATIO
        } else {
            COLLAPSED_RATIO
        }
        setSheetHeight((screenHeight * targetRatio).roundToInt())
    }

    /** 设置面板高度（像素），夹在「不低于 18%」与「不高于全开」之间 */
    private fun setSheetHeight(height: Int) {
        val screenHeight = resources.displayMetrics.heightPixels
        val minHeight = (screenHeight * 0.18f).roundToInt()
        val maxHeight = (screenHeight * EXPANDED_RATIO).roundToInt()
        sheetHeightPx = height.coerceIn(minHeight, maxHeight)
    }

    // endregion

    /** 列表里的一条引擎 + 它在列表中的位置（新增时 index 为 -1） */
    private data class IndexedEngine(val index: Int, val engine: SearchEngine)

    private companion object {
        /** 打开时的默认高度比例 */
        const val COLLAPSED_RATIO = 0.58f

        /** 全开高度比例 */
        const val EXPANDED_RATIO = 0.92f

        /** 低于该比例松手即关闭 */
        const val MIN_RATIO_BEFORE_DISMISS = 0.35f
    }
}
