package io.legado.app.ui.book.changesource

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.os.bundleOf
import androidx.fragment.app.viewModels
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.constant.AppLog
import io.legado.app.constant.EventBus
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.SearchBook
import io.legado.app.help.book.SourceChangeCacheMigrator
import io.legado.app.help.book.isWebFile
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.book.read.ReadBookActivity
import io.legado.app.ui.book.source.edit.BookSourceEditActivity
import io.legado.app.ui.book.source.manage.BookSourceActivity
import io.legado.app.ui.shwidget.ConfirmDialog
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.widget.dialog.WaitDialog
import io.legado.app.utils.StartActivityContract
import io.legado.app.utils.observeEvent
import io.legado.app.utils.startActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ripple
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import io.legado.app.ui.theme.appRadius

/**
 * 整书换源弹窗（Compose）。
 *
 * 旧版是 `BaseDialogFragment(dialog_book_change_source.xml)` + Toolbar 菜单 +
 * `ChangeBookSourceAdapter`（DiffRecyclerAdapter + PopupMenu + 手写 tint），全屏
 * `setLayout(1f, MATCH_PARENT)`。本版收口到 [BaseComposeDialogFragment] +
 * [FragmentDialogSurface]：0.9 高居中、0.95 宽且上限 960dp，**数据层零改动**：[ChangeBookSourceViewModel]
 * 的 `searchDataFlow` / `searchStateData` / `changeSourceProgress` / `bookMap` /
 * `getToc()` 仍是真源；`CallBack` 接口、6 个宿主的 `show()` 调用点、编辑书源的
 * `StartActivityContract` 回传都保留原样。
 *
 * 差异只在形态与交互实现：
 * - Toolbar 的 SearchView / checkable 菜单 / 动态分组子菜单换成输入框 +
 *   菜单勾选项 / 菜单单选勾选项，`eInkGrayscale()`
 *   不再手工套到分组名上（下拉菜单整体已挂灰阶）；
 * - 当前源单独渲染成 [ChangeSourceCurrentCard] 锚点磁贴，其余结果行换 [ChangeSourceItem]，
 *   长按与三点入口共用一份声明式菜单，评分按钮的
 *   Drawable tint 换成 `destructiveText` / `info` / `mutedForeground`；
 * - `alert` 的三处确认（书源类型不同、删除书源、分组空结果）全换 [ConfirmDialog]；
 * - `SOURCE_CHANGED` 仍走基类 `observeLiveBus()`，只 bump 一个 Compose 版本号
 *   让当前源勾选与评分色重算。
 *
 * `WaitDialog` 是只吃 Context 的宿主级等待框（与 `AboutPreferenceSection` /
 * `BackupConfigScreen` 同口径），保留它的取消即中断 `getToc()` 的能力。
 */
class ChangeBookSourceDialog() : BaseComposeDialogFragment() {

    constructor(name: String, author: String) : this() {
        arguments = bundleOf("name" to name, "author" to author)
    }

    interface CallBack {
        val oldBook: Book?
        fun changeTo(source: BookSource, book: Book, toc: List<BookChapter>)
    }

    private val callBack: CallBack? get() = activity as? CallBack
    private val viewModel by viewModels<ChangeBookSourceViewModel>()
    private val waitDialog by lazy { WaitDialog(requireContext()) }

    /** 书源编辑后由 LiveBus 触发，逼列表重读当前源与评分 */
    private var upCurSourceVersion by mutableIntStateOf(0)

    /** 分组内搜索结果为空时，由 ViewModel 回调拉起的「切到全部分组」确认 */
    private var switchGroupPrompt by mutableStateOf(false)

    /** 书源类型不同的换源确认、删除书源确认，由列表回调从 Fragment 侧写入 */
    private var pendingTypeConfirm by mutableStateOf<SearchBook?>(null)
    private var pendingDelete by mutableStateOf<SearchBook?>(null)

    /** 换源前的缓存迁移三选一；null 表示不弹，非 null 时携带缓存章节数与待换书源 */
    private var pendingMigrate by mutableStateOf<MigratePrompt?>(null)

    private data class MigratePrompt(val cachedCount: Int, val book: SearchBook)

    private val editSourceResult =
        registerForActivityResult(StartActivityContract(BookSourceEditActivity::class.java)) {
            val origin = it.data?.getStringExtra("origin") ?: return@registerForActivityResult
            viewModel.startSearch(origin)
        }

    override fun onStart() {
        super.onStart()
        setupFragmentDialogWindow()
        // 必须在组合开始前就 initData：searchDataFlow 一收集就可能自动 startSearch()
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
        val host = this@ChangeBookSourceDialog
        val dismiss = { host.dismissAllowingStateLoss() }
        val context = LocalContext.current
        val lifecycleOwner = LocalLifecycleOwner.current
        val vm = host.viewModel

        val scope = rememberCoroutineScope()
        val listState = rememberLazyListState()

        var searching by remember { mutableStateOf(false) }
        var query by remember { mutableStateOf("") }
        var optionsMenuExpanded by remember { mutableStateOf(false) }
        var itemMenuUrl by remember { mutableStateOf<String?>(null) }
        var checkAuthor by remember { mutableStateOf(AppConfig.changeSourceCheckAuthor) }
        var loadInfo by remember { mutableStateOf(AppConfig.changeSourceLoadInfo) }
        var loadToc by remember { mutableStateOf(AppConfig.changeSourceLoadToc) }
        var loadWordCount by remember { mutableStateOf(AppConfig.changeSourceLoadWordCount) }
        var showScore by remember { mutableStateOf(AppConfig.changeSourceShowScore) }
        var searchGroup by remember { mutableStateOf(AppConfig.searchGroup) }
        var isLoading by remember { mutableStateOf(false) }
        var scoreVersion by remember { mutableIntStateOf(0) }
        var progressText by remember { mutableStateOf<String?>(null) }

        // 旧版在 lifecycleScope 里 conflate + delay(1000) 节流，这里原样保留，
        // 只是把 adapter.setItems() 换成 Compose state。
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

        LaunchedEffect(progress, searchBooks.size) {
            val (count, name) = progress
            if (count > 0 || name.isNotEmpty()) {
                progressText = context.getString(
                    R.string.change_source_progress,
                    searchBooks.size,
                    count,
                    vm.totalSourceCount,
                    name,
                )
                delay(500)
            }
        }

        // 读取版本号让 SOURCE_CHANGED 触发重组（并进入列表 key 强制可见项重绘）
        val currentVersion = host.upCurSourceVersion
        val oldBookUrl = host.callBack?.oldBook?.bookUrl
        val originName = host.callBack?.oldBook?.originName.orEmpty()
        // 当前源单独渲染成锚点磁贴，结果卡片不再重复它；点击它本就没有换源语义
        val currentBook = searchBooks.firstOrNull { it.bookUrl == oldBookUrl }
        val otherBooks = searchBooks.filter { it.bookUrl != oldBookUrl }

        /** 切分组：写配置后停搜、重建源列表、重新开搜，与旧菜单分支一致。 */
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
            // 与同族 SourcePickerDialog 同档位：不再铺满整宽整高，宽屏由 960dp 兜住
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
                title = vm.name,
                subtitle = vm.author,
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
                DropdownMenuItem(onClick = {
                    vm.startRefreshList()
                    optionsMenuExpanded = false
                }, text = { Text(text = stringResource(R.string.refresh_list)) })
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
                DropdownMenuItem(text = { Text(stringResource(R.string.show_score)) }, leadingIcon = { Checkbox(checked = showScore, onCheckedChange = null) }, onClick = {
                    showScore = (!showScore)
                    AppConfig.changeSourceShowScore = (!showScore)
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

            if (searchBooks.isEmpty()) {
                run {
                    val emptyModifier: Modifier = Modifier.weight(1f)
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
                        .weight(1f)
                        .padding(horizontal = AppSpacing.md),
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
                ) {
                    if (currentBook != null) {
                        item(key = "current#$currentVersion#$scoreVersion") {
                            ChangeSourceCurrentCard(
                                item = currentBook,
                                onClick = { },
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
                                DropdownMenuItem(onClick = { host.pendingDelete = currentBook }, text = { Text(text = stringResource(R.string.delete_source)) })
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
                            showScoreButtons = showScore,
                            score = vm.getBookScore(book),
                            showWordCount = loadWordCount,
                            onClick = { host.changeTo(book) },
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
                            DropdownMenuItem(onClick = { host.pendingDelete = book }, text = { Text(text = stringResource(R.string.delete_source)) })
                        }
                    }
                }
            }

            ChangeSourceBottomBar(
                label = progressText ?: originName,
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

        val typeTarget = host.pendingTypeConfirm
        if (typeTarget != null) {
            ConfirmDialog(
                title = stringResource(R.string.book_type_different),
                text = stringResource(R.string.soure_change_source),
                confirmText = stringResource(R.string.confirm),
                onConfirm = {
                    host.pendingTypeConfirm = null
                    host.askMigrateModeThenChange(typeTarget)
                },
                onDismissRequest = { host.pendingTypeConfirm = null },
            )
        }

        val deleteTarget = host.pendingDelete
        if (deleteTarget != null) {
            ConfirmDialog(
                title = stringResource(R.string.draw),
                text = stringResource(R.string.sure_del) + "\n" + deleteTarget.originName,
                confirmText = stringResource(R.string.delete),
                destructive = true,
                onConfirm = {
                    host.pendingDelete = null
                    host.deleteSource(deleteTarget)
                },
                onDismissRequest = { host.pendingDelete = null },
            )
        }

        val migrate = host.pendingMigrate
        if (migrate != null) {
            MigrateModeDialog(
                cachedCount = migrate.cachedCount,
                onConfirm = { mode ->
                    AppConfig.changeSourceMigrateMode = mode
                    host.pendingMigrate = null
                    host.changeSource(migrate.book) { dismiss() }
                },
                onDismissRequest = { host.pendingMigrate = null },
            )
        }
    }

    private fun changeTo(searchBook: SearchBook) {
        val oldBookType = callBack?.oldBook?.type ?: 0
        if (searchBook.sameBookTypeLocal(oldBookType)) {
            askMigrateModeThenChange(searchBook)
        } else {
            pendingTypeConfirm = searchBook
        }
    }

    /**
     * 换源前先问一句旧缓存怎么办。
     *
     * 选完书源才知道要换哪本、也才知道旧缓存要不要迁；没有可迁的缓存（没缓存过、漫画/音视频/本地书）
     * 就直接换，不拿这个弹窗打扰用户。上游是 View 版 AlertBuilder，这里改成 Compose 声明式状态。
     */
    private fun askMigrateModeThenChange(searchBook: SearchBook) {
        val oldBook = callBack?.oldBook
        if (oldBook == null) {
            changeSource(searchBook) { dismissAllowingStateLoss() }
            return
        }
        lifecycleScope.launch {
            val cachedCount = withContext(Dispatchers.IO) {
                SourceChangeCacheMigrator.cachedChapters(oldBook).size
            }
            if (!isAdded) return@launch
            if (cachedCount <= 0) {
                changeSource(searchBook) { dismissAllowingStateLoss() }
            } else {
                pendingMigrate = MigratePrompt(cachedCount, searchBook)
            }
        }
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

    private fun changeSource(searchBook: SearchBook, onSuccess: (() -> Unit)? = null) {
        waitDialog.setText(R.string.load_toc)
        waitDialog.show()
        val book = viewModel.bookMap[searchBook.primaryStr()] ?: searchBook.toBook()
        if (book.isWebFile) {
            val source = appDb.bookSourceDao.getBookSource(book.origin)
            if (source == null) {
                AppLog.put("书源不存在", null, true)
                waitDialog.dismiss()
                return
            }
            waitDialog.dismiss()
            callBack?.changeTo(source, book, emptyList())
            onSuccess?.invoke()
            return
        }
        val coroutine = viewModel.getToc(book, { toc, source ->
            waitDialog.dismiss()
            callBack?.changeTo(source, book, toc)
            onSuccess?.invoke()
        }, {
            waitDialog.dismiss()
            AppLog.put("换源获取目录出错\n$it", it, true)
        })
        waitDialog.setOnCancelListener {
            coroutine.cancel()
        }
    }
}

/**
 * 换源前的缓存迁移三选一。
 *
 * 上游是 `dialog_change_source_migrate.xml` + AlertBuilder；本地已 Compose 化，
 * 改为原生 AlertDialog + 三个带说明的单选项。选中态存 AppConfig，下次进入默认选中上次的选择。
 */
@Composable
private fun MigrateModeDialog(
    cachedCount: Int,
    onConfirm: (Int) -> Unit,
    onDismissRequest: () -> Unit,
) {
    var selected by remember {
        mutableIntStateOf(
            AppConfig.changeSourceMigrateMode.coerceIn(
                SourceChangeCacheMigrator.MODE_NONE,
                SourceChangeCacheMigrator.MODE_TITLE,
            ),
        )
    }

    val fonts = LocalAppFonts.current
    val labelStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = fonts.body, color = MaterialTheme.colorScheme.onSurface)

    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = {
            Text(text = stringResource(R.string.change_source_migrate_dialog_title), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
        },
        text = {
            // text 槽不是 Column 作用域，多个直接子组件会重叠；套 Column 纵向排布
            Column {
                Text(
                    text = stringResource(R.string.change_source_migrate_summary, cachedCount),
                    style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                )
                Spacer(Modifier.height(AppSpacing.md))
                MigrateOption(
                    title = stringResource(R.string.change_source_migrate_none),
                    desc = stringResource(R.string.change_source_migrate_none_desc),
                    checked = selected == SourceChangeCacheMigrator.MODE_NONE,
                    labelStyle = labelStyle,
                    onClick = { selected = SourceChangeCacheMigrator.MODE_NONE },
                )
                MigrateOption(
                    title = stringResource(R.string.change_source_migrate_index),
                    desc = stringResource(R.string.change_source_migrate_index_desc),
                    checked = selected == SourceChangeCacheMigrator.MODE_INDEX,
                    labelStyle = labelStyle,
                    onClick = { selected = SourceChangeCacheMigrator.MODE_INDEX },
                )
                MigrateOption(
                    title = stringResource(R.string.change_source_migrate_title),
                    desc = stringResource(R.string.change_source_migrate_title_desc),
                    checked = selected == SourceChangeCacheMigrator.MODE_TITLE,
                    labelStyle = labelStyle,
                    onClick = { selected = SourceChangeCacheMigrator.MODE_TITLE },
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(text = stringResource(R.string.cancel))
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selected) },
            ) {
                Text(text = stringResource(R.string.confirm))
            }
        },
    )
}

@Composable
private fun MigrateOption(
    title: String,
    desc: String,
    checked: Boolean,
    labelStyle: androidx.compose.ui.text.TextStyle,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(appRadius()))
            .clickable(interactionSource = null, indication = ripple(color = MaterialTheme.colorScheme.onSurface), onClick = onClick)
            .padding(vertical = AppSpacing.xs),
        verticalAlignment = Alignment.Top,
    ) {
        RadioButton(selected = checked, onClick = onClick)
        Spacer(Modifier.width(AppSpacing.sm))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = labelStyle)
            Spacer(Modifier.height(AppSpacing.xxs))
            Text(text = desc, style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
        }
    }
}
