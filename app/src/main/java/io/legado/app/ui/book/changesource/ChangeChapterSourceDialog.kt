package io.legado.app.ui.book.changesource

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.height
import androidx.compose.ui.text.style.TextAlign
import io.legado.app.ui.theme.pageSuccessColor
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.os.bundleOf
import androidx.fragment.app.viewModels
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.constant.AppLog
import io.legado.app.constant.EventBus
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.SearchBook
import io.legado.app.help.book.BookHelp
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.book.read.ReadBookActivity
import io.legado.app.ui.book.source.edit.BookSourceEditActivity
import io.legado.app.ui.book.source.manage.BookSourceActivity
import io.legado.app.ui.shwidget.ConfirmDialog
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.utils.StartActivityContract
import io.legado.app.utils.observeEvent
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.Checkbox
import androidx.compose.material3.RadioButton
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ripple
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import io.legado.app.ui.theme.appRadius

/**
 * 单章换源弹窗（Compose）。
 *
 * 旧版是 `BaseDialogFragment(dialog_chapter_change_source.xml)` + Toolbar +
 * `ChangeChapterSourceAdapter` / `ChangeChapterTocAdapter` 两条 RecyclerView，另用
 * `clToc` 整层盖住结果列表、由 `onBackPressedDispatcher` 收起。本版与
 * [ChangeBookSourceDialog] 共用 [ChangeSourceUi] 的顶栏 / 结果行 / 底栏，目录层改成
 * 同一个面板内的声明式浮层 + [BackHandler]；列表复用整书版的当前源磁贴与结果卡片，
 * 数据仍走 [ChangeChapterSourceViewModel]
 * （继承整书换源的 ViewModel，只多 `chapterIndex` / `chapterTitle` / `getContent()`）。
 *
 * 菜单按**实际生效**的项渲染：旧版两个弹窗共用 `menu/change_source.xml`，但单章版
 * 的 `onMenuItemClick` 没处理「刷新列表 / 显示评分」，点了没反应；Compose 版不再渲染
 * 这两项，评分按钮则照旧版章节 Adapter 的口径常驻显示。
 */
class ChangeChapterSourceDialog() : BaseComposeDialogFragment() {

    constructor(
        name: String,
        author: String,
        chapterIndex: Int,
        chapterTitle: String,
    ) : this() {
        arguments = bundleOf(
            "name" to name,
            "author" to author,
            "chapterIndex" to chapterIndex,
            "chapterTitle" to chapterTitle,
        )
    }

    interface CallBack {
        val oldBook: Book?
        fun changeTo(source: BookSource, book: Book, toc: List<BookChapter>)
        fun replaceContent(content: String)
    }

    private val callBack: CallBack? get() = activity as? CallBack
    private val viewModel by viewModels<ChangeChapterSourceViewModel>()

    private var upCurSourceVersion by mutableIntStateOf(0)
    private var switchGroupPrompt by mutableStateOf(false)

    /** 目录浮层状态放在 Fragment 侧，供 ViewModel 回调与返回键直接写 */
    private var showToc by mutableStateOf(false)
    private var tocLoading by mutableStateOf(false)
    private var chapters by mutableStateOf(emptyList<BookChapter>())
    private var durChapterIndex by mutableIntStateOf(0)
    private var selectedBook by mutableStateOf<SearchBook?>(null)

    private val editSourceResult =
        registerForActivityResult(StartActivityContract(BookSourceEditActivity::class.java)) {
            viewModel.startSearch()
        }

    override fun onStart() {
        super.onStart()
        setupFragmentDialogWindow()
        viewModel.initData(arguments, callBack?.oldBook, activity is ReadBookActivity)
        viewModel.searchFinishCallback = { isEmpty ->
            if (isEmpty && AppConfig.searchGroup.isNotEmpty()) {
                switchGroupPrompt = true
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        viewModel.searchFinishCallback = null
    }

    override fun observeLiveBus() {
        observeEvent<String>(EventBus.SOURCE_CHANGED) { upCurSourceVersion++ }
    }

    @Composable
    override fun ComposeDialogContent() {
        val host = this@ChangeChapterSourceDialog
        val dismiss = { host.dismissAllowingStateLoss() }
        val lifecycleOwner = LocalLifecycleOwner.current
        val vm = host.viewModel

        val scope = rememberCoroutineScope()
        val listState = rememberLazyListState()
        val tocListState = rememberLazyListState()

        var searching by remember { mutableStateOf(false) }
        var query by remember { mutableStateOf("") }
        var optionsMenuExpanded by remember { mutableStateOf(false) }
        var itemMenuUrl by remember { mutableStateOf<String?>(null) }
        var checkAuthor by remember { mutableStateOf(AppConfig.changeSourceCheckAuthor) }
        var loadInfo by remember { mutableStateOf(AppConfig.changeSourceLoadInfo) }
        var loadToc by remember { mutableStateOf(AppConfig.changeSourceLoadToc) }
        var loadWordCount by remember { mutableStateOf(AppConfig.changeSourceLoadWordCount) }
        var searchGroup by remember { mutableStateOf(AppConfig.searchGroup) }
        var isLoading by remember { mutableStateOf(false) }
        var scoreVersion by remember { mutableIntStateOf(0) }

        val searchBooks by produceState<List<SearchBook>>(emptyList(), vm) {
            vm.searchDataFlow.conflate().collect { list ->
                value = list
                delay(1000)
            }
        }
        val groups by appDb.bookSourceDao.flowEnabledGroups()
            .conflate()
            .collectAsStateWithLifecycle(emptyList())
        val progress by vm.changeSourceProgress.collectAsStateWithLifecycle()

        DisposableEffect(vm, lifecycleOwner) {
            val observer = Observer<Boolean> { isLoading = it }
            vm.searchStateData.observe(lifecycleOwner, observer)
            onDispose { vm.searchStateData.removeObserver(observer) }
        }

        val showTocState = host.showToc
        val chapterList = host.chapters
        LaunchedEffect(chapterList, host.durChapterIndex, showTocState) {
            if (showTocState && chapterList.isNotEmpty()) {
                tocListState.scrollToItem((host.durChapterIndex - 5).coerceAtLeast(0))
            }
        }
        BackHandler(enabled = showTocState) { host.showToc = false }

        val currentVersion = host.upCurSourceVersion
        val oldBookUrl = host.callBack?.oldBook?.bookUrl
        val originName = host.callBack?.oldBook?.originName.orEmpty()
        // 当前源单独渲染成锚点磁贴；单章版点它仍是打开该源的目录
        val currentBook = searchBooks.firstOrNull { it.bookUrl == oldBookUrl }
        val otherBooks = searchBooks.filter { it.bookUrl != oldBookUrl }

        fun selectGroup(group: String) {
            AppConfig.searchGroup = group
            searchGroup = group
            optionsMenuExpanded = false
            scope.launch(Dispatchers.IO) {
                vm.stopSearch()
                if (vm.refresh()) {
                    vm.startSearch()
                }
            }
        }

        FragmentDialogSurface(
            onDismiss = dismiss,
            // 与整书换源、SourcePickerDialog 同档位：不再铺满整宽整高，宽屏由 960dp 兜住
            widthFraction = 0.95f,
            maxWidth = 960.dp,
            // 0.9 高居中，底栏不贴屏幕底边
            heightFraction = 0.9f,
            contentPadding = PaddingValues(0.dp),
            borderWidth = 0.dp,
            containerColor = MaterialTheme.colorScheme.background,
            title = null,
        ) {
            ChangeSourceTopBar(
                title = vm.chapterTitle,
                subtitle = null,
                searching = searching,
                query = query,
                onQueryChange = {
                    query = it
                    vm.screen(it)
                },
                onSearchToggle = {
                    searching = !searching
                    if (!searching) {
                        query = ""
                        vm.screen("")
                    }
                },
                onBack = dismiss,
                isLoading = isLoading,
                progressFraction = if (vm.totalSourceCount > 0) {
                    progress.first.toFloat() / vm.totalSourceCount
                } else {
                    0f
                },
                menuExpanded = optionsMenuExpanded,
                onMenuToggle = { optionsMenuExpanded = !optionsMenuExpanded },
                onMenuDismiss = { optionsMenuExpanded = false },
            ) {
                DropdownMenuItem(onClick = {
                    vm.startOrStopSearch()
                    optionsMenuExpanded = false
                }, text = {
                    Text(
                        text = stringResource(
                            if (isLoading) R.string.stop else R.string.refresh,
                        ),
                    )
                })
                DropdownMenuItem(onClick = {
                    host.startActivity<BookSourceActivity>()
                    optionsMenuExpanded = false
                }, text = { Text(text = stringResource(R.string.book_source_manage)) })
                DropdownMenuItem(text = { Text(stringResource(R.string.checkAuthor)) }, leadingIcon = { Checkbox(checked = checkAuthor, onCheckedChange = null) }, onClick = {
                    checkAuthor = (!checkAuthor)
                    AppConfig.changeSourceCheckAuthor = (!checkAuthor)
                    vm.refresh()
                })
                DropdownMenuItem(text = { Text(stringResource(R.string.load_info)) }, leadingIcon = { Checkbox(checked = loadInfo, onCheckedChange = null) }, onClick = {
                    loadInfo = (!loadInfo)
                    AppConfig.changeSourceLoadInfo = (!loadInfo)
                })
                DropdownMenuItem(text = { Text(stringResource(R.string.load_toc)) }, leadingIcon = { Checkbox(checked = loadToc, onCheckedChange = null) }, onClick = {
                    loadToc = (!loadToc)
                    AppConfig.changeSourceLoadToc = (!loadToc)
                })
                DropdownMenuItem(text = { Text(stringResource(R.string.load_word_count)) }, leadingIcon = { Checkbox(checked = loadWordCount, onCheckedChange = null) }, onClick = {
                    loadWordCount = (!loadWordCount)
                    AppConfig.changeSourceLoadWordCount = (!loadWordCount)
                    vm.onLoadWordCountChecked((!loadWordCount))
                })
                DropdownMenuItem(text = { Text(stringResource(R.string.group)) }, enabled = false, onClick = {})
                Column {
                    DropdownMenuItem(text = { Text(stringResource(R.string.all_source)) }, leadingIcon = { RadioButton(selected = searchGroup.isEmpty(), onClick = {}) }, onClick = { selectGroup("") })
                    groups.forEach { group ->
                        DropdownMenuItem(text = { Text(group) }, leadingIcon = { RadioButton(selected = searchGroup == group, onClick = {}) }, onClick = { selectGroup(group) })
                    }
                }
                DropdownMenuItem(onClick = {
                    optionsMenuExpanded = false
                    dismiss()
                }, text = { Text(text = stringResource(R.string.close)) })
            }

            Box(modifier = Modifier.weight(1f)) {
                if (searchBooks.isEmpty()) {
                    run {
                        val emptyModifier: Modifier = Modifier.fillMaxSize()
                        val emptyIcon: (@Composable () -> Unit)? = null
                        val emptyTitle: String? = null
                        val emptyDescription: String? = null
                        val emptyTitleColor: Color? = null
                        val emptyActions: (@Composable () -> Unit)? = null
                        Column(
                            modifier = emptyModifier.padding(horizontal = AppSpacing.xxl, vertical = AppSpacing.xxl),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            if (emptyIcon != null) {
                                Box(modifier = Modifier.padding(bottom = AppSpacing.lg)) {
                                    emptyIcon()
                                }
                            }
                            if (emptyTitle != null) {
                                Text(
                                    text = emptyTitle,
                                    style = MaterialTheme.typography.titleMedium.copy(textAlign = TextAlign.Center),
                                    color = emptyTitleColor ?: MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            if (emptyTitle != null && emptyDescription != null) {
                                Spacer(modifier = Modifier.height(AppSpacing.sm))
                            }
                            if (emptyDescription != null) {
                                Text(
                                    text = emptyDescription,
                                    style = MaterialTheme.typography.bodyMedium.copy(textAlign = TextAlign.Center),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (emptyActions != null) {
                                Spacer(modifier = Modifier.height(AppSpacing.lg))
                                emptyActions()
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = AppSpacing.md),
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
                    ) {
                        if (currentBook != null) {
                            item(key = "current#$currentVersion#$scoreVersion") {
                                ChangeSourceCurrentCard(
                                    item = currentBook,
                                    onClick = { host.openToc(currentBook) },
                                    onLongClick = { itemMenuUrl = currentBook.bookUrl },
                                    menuExpanded = itemMenuUrl == currentBook.bookUrl,
                                    onMenuToggle = {
                                        itemMenuUrl = if (itemMenuUrl == currentBook.bookUrl) {
                                            null
                                        } else {
                                            currentBook.bookUrl
                                        }
                                    },
                                    onMenuDismiss = { itemMenuUrl = null },
                                ) {
                                    DropdownMenuItem(onClick = { vm.topSource(currentBook) }, text = { Text(text = stringResource(R.string.to_top)) })
                                    DropdownMenuItem(onClick = { vm.bottomSource(currentBook) }, text = { Text(text = stringResource(R.string.to_bottom)) })
                                    DropdownMenuItem(onClick = { host.editSource(currentBook) }, text = { Text(text = stringResource(R.string.edit_source)) })
                                    DropdownMenuItem(onClick = { vm.disableSource(currentBook) }, text = { Text(text = stringResource(R.string.disable_source)) })
                                    DropdownMenuItem(onClick = { host.deleteSource(currentBook) }, text = { Text(text = stringResource(R.string.delete_source)) })
                                }
                            }
                        }
                        items(
                            items = otherBooks,
                            key = { "${it.bookUrl}#$currentVersion#$scoreVersion" },
                        ) { book ->
                            ChangeSourceItem(
                                item = book,
                                isCurrent = false,
                                showScoreButtons = true,
                                score = vm.getBookScore(book),
                                showWordCount = loadWordCount,
                                onClick = { host.openToc(book) },
                                onLongClick = { itemMenuUrl = book.bookUrl },
                                onScoreChange = {
                                    vm.setBookScore(book, it)
                                    scoreVersion++
                                },
                                menuExpanded = itemMenuUrl == book.bookUrl,
                                onMenuToggle = {
                                    itemMenuUrl = if (itemMenuUrl == book.bookUrl) {
                                        null
                                    } else {
                                        book.bookUrl
                                    }
                                },
                                onMenuDismiss = { itemMenuUrl = null },
                            ) {
                                DropdownMenuItem(onClick = { vm.topSource(book) }, text = { Text(text = stringResource(R.string.to_top)) })
                                DropdownMenuItem(onClick = { vm.bottomSource(book) }, text = { Text(text = stringResource(R.string.to_bottom)) })
                                DropdownMenuItem(onClick = { host.editSource(book) }, text = { Text(text = stringResource(R.string.edit_source)) })
                                DropdownMenuItem(onClick = { vm.disableSource(book) }, text = { Text(text = stringResource(R.string.disable_source)) })
                                DropdownMenuItem(onClick = { host.deleteSource(book) }, text = { Text(text = stringResource(R.string.delete_source)) })
                            }
                        }
                    }
                }

                if (showTocState) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = { host.showToc = false }) {
                                Icon(imageVector = Icons.Outlined.ExpandMore, contentDescription = stringResource(R.string.back), tint = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                        if (chapterList.isEmpty()) {
                            run {
                                val emptyModifier: Modifier = Modifier.weight(1f)
                                val emptyIcon: (@Composable () -> Unit)? = null
                                val emptyTitle: String? = stringResource(R.string.empty)
                                val emptyDescription: String? = null
                                val emptyTitleColor: Color? = null
                                val emptyActions: (@Composable () -> Unit)? = null
                                Column(
                                    modifier = emptyModifier.padding(horizontal = AppSpacing.xxl, vertical = AppSpacing.xxl),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    if (emptyIcon != null) {
                                        Box(modifier = Modifier.padding(bottom = AppSpacing.lg)) {
                                            emptyIcon()
                                        }
                                    }
                                    if (emptyTitle != null) {
                                        Text(
                                            text = emptyTitle,
                                            style = MaterialTheme.typography.titleMedium.copy(textAlign = TextAlign.Center),
                                            color = emptyTitleColor ?: MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                    if (emptyTitle != null && emptyDescription != null) {
                                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                                    }
                                    if (emptyDescription != null) {
                                        Text(
                                            text = emptyDescription,
                                            style = MaterialTheme.typography.bodyMedium.copy(textAlign = TextAlign.Center),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (emptyActions != null) {
                                        Spacer(modifier = Modifier.height(AppSpacing.lg))
                                        emptyActions()
                                    }
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.weight(1f),
                                state = tocListState,
                            ) {
                                itemsIndexed(chapterList) { index, chapter ->
                                    ChapterRow(
                                        chapter = chapter,
                                        isCurrent = chapter.index == host.durChapterIndex,
                                        onClick = {
                                            host.clickChapter(
                                                chapter,
                                                chapterList.getOrNull(index + 1)?.url,
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
                if (showTocState && host.tocLoading) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }

            ChangeSourceBottomBar(
                label = originName,
                onLabelClick = {
                    if (currentBook != null) {
                        scope.launch { listState.scrollToItem(0) }
                    }
                },
                onTop = { scope.launch { listState.scrollToItem(0) } },
                onBottom = {
                    val last = otherBooks.lastIndex + if (currentBook != null) 1 else 0
                    if (last >= 0) scope.launch { listState.scrollToItem(last) }
                },
            )
        }

        if (host.switchGroupPrompt) {
            ConfirmDialog(
                title = stringResource(R.string.search_status_empty),
                text = stringResource(R.string.switch_to_all_group, AppConfig.searchGroup),
                confirmText = stringResource(R.string.confirm),
                onConfirm = {
                    AppConfig.searchGroup = ""
                    searchGroup = ""
                    vm.startSearch()
                    host.switchGroupPrompt = false
                },
                onDismissRequest = { host.switchGroupPrompt = false },
            )
        }
    }

    private fun openToc(searchBook: SearchBook) {
        selectedBook = searchBook
        chapters = emptyList()
        showToc = true
        tocLoading = true
        viewModel.getToc(searchBook.toBook(), { toc: List<BookChapter>, _: BookSource ->
            durChapterIndex = BookHelp.getDurChapter(
                viewModel.chapterIndex,
                viewModel.chapterTitle,
                toc,
            )
            chapters = toc
            tocLoading = false
        }, {
            showToc = false
            tocLoading = false
            AppLog.put("单章换源获取目录出错\n$it", it, true)
        })
    }

    private fun clickChapter(bookChapter: BookChapter, nextChapterUrl: String?) {
        val book = selectedBook ?: return
        tocLoading = true
        viewModel.getContent(book.toBook(), bookChapter, nextChapterUrl, { content ->
            tocLoading = false
            showToc = false
            callBack?.replaceContent(content)
            dismissAllowingStateLoss()
        }, { msg ->
            tocLoading = false
            showToc = false
            context?.toastOnUi(msg)
        })
    }

    private fun editSource(searchBook: SearchBook) {
        editSourceResult.launch {
            putExtra("sourceUrl", searchBook.origin)
        }
    }

    private fun deleteSource(searchBook: SearchBook) {
        viewModel.del(searchBook)
        if (callBack?.oldBook?.bookUrl == searchBook.bookUrl) {
            viewModel.autoChangeSource(callBack?.oldBook?.type) { book, toc, source ->
                callBack?.changeTo(source, book, toc)
            }
        }
    }
}

@Composable
private fun ChapterRow(
    chapter: BookChapter,
    isCurrent: Boolean,
    onClick: () -> Unit,
) {
    val fonts = LocalAppFonts.current
    Card(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(appRadius()))
            .clickable(interactionSource = null, indication = ripple(color = MaterialTheme.colorScheme.onSurface), onClick = { (onClick)?.invoke() }),
        colors = CardDefaults.cardColors(containerColor = if (chapter.isVolume) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent),
        border = BorderStroke(0.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(AppSpacing.lg)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = chapter.title,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            fontFamily = fonts.body,
                            fontWeight = if (chapter.isVolume) FontWeight.Medium else FontWeight.Normal,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!chapter.tag.isNullOrEmpty() && !chapter.isVolume) {
                        Text(
                            text = chapter.tag.orEmpty(),
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontFamily = fonts.body,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (isCurrent) {
                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                    Icon(imageVector = Icons.Outlined.Check, contentDescription = stringResource(R.string.success), modifier = Modifier.size(20.dp), tint = pageSuccessColor())
                }
            }
        }
    }
}
