@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.book.source.manage
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.material3.Scaffold
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import io.legado.app.ui.theme.appRadius
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.zIndex
import io.legado.app.R
import io.legado.app.model.Debug
import androidx.compose.material3.ripple
import io.legado.app.ui.shwidget.SelectActionBar
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.widget.components.AppSearchBar
import io.legado.app.ui.widget.components.dragSelect
import io.legado.app.ui.widget.components.navigationBarBottomInset
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material.icons.outlined.SortByAlpha
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults

/**
 * 搜索框里「按分组筛选」的关键字前缀。
 * 旧版是 `searchView.setQuery("group:${item.title}")`，这里保持一致。
 */
private const val GROUP_PREFIX = "group:"

/**
 * 一行书源要显示的内容。
 *
 * **不能直接把 `BookSourcePart` 当列表元素传进来**：它覆写了 `equals` 只比 `bookSourceUrl`
 * （注释里写得很清楚：equals 只表达"同一个源"的同一性），于是改了启用状态后
 * 数据库重发的列表与当前列表**逐元素相等**，`collectAsState` 认为值没变、item 的参数
 * 也没变 → 不重组 → 开关点了不动（与字典规则页那个 bug 是同一类）。
 * 这里换成全字段参与 equals 的普通 data class，只带界面需要的字段。
 */
data class BookSourceRow(
    val url: String,
    /** 名称，不含分组（分组单独占一行小字） */
    val name: String,
    /** 分组展示文案，[io.legado.app.utils.toGroupText] 的结果；空串表示没有分组、不占行 */
    val group: String,
    val enabled: Boolean,
    val enabledExplore: Boolean,
    val hasExploreUrl: Boolean,
    val hasLoginUrl: Boolean,
)

/**
 * 书源管理。
 *
 * 照旧的 View 实现迁移，行为保持一致：
 * - 搜索框**常驻**顶栏下方（旧版是 TitleBar 的 `contentLayout=@layout/view_search`）
 * - 每行 = 拖拽手柄 + 勾选框 + 名称 + 启用开关 + 编辑 + 更多（置顶/置底/登录/搜索/调试/删除/发现）
 * - 顶栏四个入口：排序（降序 + 手动/权重/名称/URL/时间/响应/启用）、分组（分组管理 + 六种筛选 +
 *   动态分组列表）、新建、溢出（导入/按域名分组/内容查询/帮助）
 * - 开「按域名分组」时，每组第一条上方显示域名标题，与旧版 `tv_host_text` 的位置一致
 * - 校验中的消息与转圈显示在行下方，与旧版 `iv_debug_text` / `iv_progressBar` 的位置一致
 * - 发现状态的小圆点在「更多」按钮右上角：无发现不显示，启用/禁用两色（旧版是绿/红）
 * - 底部多选操作栏走 shwidget 的 [io.legado.app.ui.shwidget.SelectActionBar]（纯 Compose）
 * - 滑动框选：旧版 `setSlideArea(16, 50)` 限定只能从行左侧这一条起手，
 *   这里用 `dragSelect` 的同名参数还原
 *
 * 与旧实现的差别：
 * - 旧版选中集合是 `Set<BookSourcePart>`，按 equals 只比 url，实际等同按 url 去重，
 *   这里直接存 `Set<String>`（主键 bookSourceUrl）
 * - 旧版拖拽是交换两条的 `customOrder`（相等时先整体重排一次），这里是松手后按当前
 *   可见顺序整体重排一次；且**只在手动排序 + 未开域名分组 + 没有搜索时可用**
 *   （旧版只判前两个，搜索态下可见的只是子集，按它重排会把被过滤掉那些的顺序写乱）
 *
 * @param sources 当前书源（Activity 侧已按排序规则排好序）
 * @param groups 全部分组名，给顶栏的分组菜单用
 * @param query 搜索框文本
 * @param selectedUrls 选中的书源主键
 * @param sort 当前排序方式
 * @param sortAscending 升序 / 降序
 * @param groupByDomain 是否按域名分组
 * @param hostOf 取书源域名，开域名分组时用来算组标题
 * @param checkTick 校验消息刷新计数，Activity 侧每 300ms 自增一次（旧版是
 *   `notifyItemRangeChanged` 带 `checkSourceMessage` payload 触发重绘）
 * @param locateUrl 需要定位到的书源 url（从别处跳转过来时用），null 表示不定位
 * @param locateName 定位的兜底名称
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BookSourceScreen(
    sources: List<BookSourceRow>,
    groups: List<String>,
    query: String,
    onQueryChange: (String) -> Unit,
    selectedUrls: Set<String>,
    onSelectionChange: (Set<String>) -> Unit,
    sort: BookSourceSort,
    sortAscending: Boolean,
    groupByDomain: Boolean,
    onSortChange: (BookSourceSort) -> Unit,
    onSortAscendingChange: (Boolean) -> Unit,
    onGroupByDomainChange: (Boolean) -> Unit,
    hostOf: (String) -> String,
    checkTick: Int,
    onEnabledChange: (BookSourceRow, Boolean) -> Unit,
    onEdit: (BookSourceRow) -> Unit,
    onDelete: (BookSourceRow) -> Unit,
    onToTop: (BookSourceRow) -> Unit,
    onToBottom: (BookSourceRow) -> Unit,
    onReorder: (List<BookSourceRow>) -> Unit,
    onSearchBook: (BookSourceRow) -> Unit,
    onDebug: (BookSourceRow) -> Unit,
    onLogin: (BookSourceRow) -> Unit,
    onEnableExplore: (BookSourceRow, Boolean) -> Unit,
    onAddClick: () -> Unit,
    onAddJsSourceClick: () -> Unit,
    onGroupManageClick: () -> Unit,
    onImportLocalClick: () -> Unit,
    onImportOnlineClick: () -> Unit,
    onImportQrClick: () -> Unit,
    onContentQueryClick: () -> Unit,
    onHelpClick: () -> Unit,
    onDeleteSelection: () -> Unit,
    onEnableSelection: () -> Unit,
    onDisableSelection: () -> Unit,
    onEnableExploreSelection: () -> Unit,
    onDisableExploreSelection: () -> Unit,
    onAddToGroupClick: () -> Unit,
    onRemoveFromGroupClick: () -> Unit,
    onTopSelection: () -> Unit,
    onBottomSelection: () -> Unit,
    onExportSelection: () -> Unit,
    onShareSelection: () -> Unit,
    onCheckSourceClick: () -> Unit,
    onCheckSourceComposeClick: () -> Unit,
    locateUrl: String?,
    locateName: String?,
    onLocated: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var groupMenuExpanded by remember { mutableStateOf(false) }
    var sortMenuExpanded by remember { mutableStateOf(false) }

    var localSources by remember(sources) { mutableStateOf(sources) }
    val lazyListState = rememberLazyListState()
    val reorderableState = rememberReorderableLazyListState(lazyListState) { from, to ->
        localSources = localSources.toMutableList().apply {
            if (isEmpty()) return@apply
            val fromIndex = from.index.coerceIn(0, lastIndex)
            val toIndex = to.index.coerceIn(0, lastIndex)
            if (fromIndex in indices && toIndex in indices) {
                add(toIndex, removeAt(fromIndex))
            }
        }
    }
    LaunchedEffect(reorderableState.isAnyItemDragging) {
        if (!reorderableState.isAnyItemDragging) {
            if (localSources.map { it.url } != sources.map { it.url }) {
                onReorder(localSources)
            }
        }
    }
    // 旧版 itemTouchCallback.isCanDrag = sort == Default && !groupByDomain；
    // 这里再补一条搜索态禁用，理由同替换规则页
    val canDrag = sort == BookSourceSort.Default && !groupByDomain && query.isBlank()

    var dragSelecting by remember { mutableStateOf(false) }

    // 定位：从别处带着 locateSourceUrl 跳进来时滚到那一条并选中它（旧版 tryLocateSource）
    LaunchedEffect(locateUrl) {
        val url = locateUrl ?: return@LaunchedEffect
        val index = localSources.indexOfFirst { it.url == url }
            .takeIf { it >= 0 }
            ?: localSources.indexOfFirst { locateName != null && it.name == locateName }
        if (index >= 0) {
            lazyListState.scrollToItem(index)
            onSelectionChange(selectedUrls + localSources[index].url)
        }
        onLocated()
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = modifier,
        topBar = {
            Column {
                TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        ),
                        title = { Text(text = stringResource(R.string.book_source), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                        navigationIcon = {
                                        IconButton(onClick = onBackClick) {
                                            Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                                        }
                                    },
                        actions = {
                                        Box {
                                            IconButton(onClick = { sortMenuExpanded = true }) {
                                                Icon(imageVector = Icons.Outlined.SortByAlpha, contentDescription = stringResource(R.string.sort))
                                            }
                                            SortMenu(
                                                expanded = sortMenuExpanded,
                                                sort = sort,
                                                sortAscending = sortAscending,
                                                onDismissRequest = { sortMenuExpanded = false },
                                                onSortChange = {
                                                    sortMenuExpanded = false
                                                    onSortChange(it)
                                                },
                                                onSortAscendingChange = onSortAscendingChange,
                                            )
                                        }
                                        Box {
                                            IconButton(onClick = { groupMenuExpanded = true }) {
                                                Icon(imageVector = Icons.Outlined.FilterList, contentDescription = stringResource(R.string.menu_action_group))
                                            }
                                            GroupMenu(
                                                expanded = groupMenuExpanded,
                                                groups = groups,
                                                enabledKey = stringResource(R.string.enabled),
                                                disabledKey = stringResource(R.string.disabled),
                                                loginKey = stringResource(R.string.need_login),
                                                noGroupKey = stringResource(R.string.no_group),
                                                enabledExploreKey = stringResource(R.string.enabled_explore),
                                                disabledExploreKey = stringResource(R.string.disabled_explore),
                                                notInBookshelfKey = stringResource(R.string.not_in_bookshelf),
                                                onDismissRequest = { groupMenuExpanded = false },
                                                onGroupManageClick = {
                                                    groupMenuExpanded = false
                                                    onGroupManageClick()
                                                },
                                                onFilterClick = { key ->
                                                    groupMenuExpanded = false
                                                    onQueryChange(key)
                                                },
                                            )
                                        }
                                        IconButton(onClick = onAddClick) {
                                            Icon(imageVector = Icons.Outlined.Add, contentDescription = stringResource(R.string.add_book_source))
                                        }
                                        IconButton(onClick = onAddJsSourceClick) {
                                            Icon(imageVector = Icons.Outlined.Code, contentDescription = stringResource(R.string.js_source_new))
                                        }
                                        Box {
                                            IconButton(onClick = { menuExpanded = true }) {
                                                Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more))
                                            }
                                            OverflowMenu(
                                                expanded = menuExpanded,
                                                groupByDomain = groupByDomain,
                                                onDismissRequest = { menuExpanded = false },
                                                onImportLocalClick = onImportLocalClick,
                                                onImportOnlineClick = onImportOnlineClick,
                                                onImportQrClick = onImportQrClick,
                                                onGroupByDomainChange = onGroupByDomainChange,
                                                onContentQueryClick = onContentQueryClick,
                                                onHelpClick = onHelpClick,
                                            )
                                        }
                                    },
                    )
                AppSearchBar(
                    query = query,
                    onQueryChange = onQueryChange,
                    hint = stringResource(R.string.search_book_source),
                )
            }
        },
        bottomBar = {
            BookSourceSelectActionBar(
                sources = sources,
                selectedUrls = selectedUrls,
                onSelectionChange = onSelectionChange,
                onDeleteSelection = onDeleteSelection,
                onEnableSelection = onEnableSelection,
                onDisableSelection = onDisableSelection,
                onEnableExploreSelection = onEnableExploreSelection,
                onDisableExploreSelection = onDisableExploreSelection,
                onAddToGroupClick = onAddToGroupClick,
                onRemoveFromGroupClick = onRemoveFromGroupClick,
                onTopSelection = onTopSelection,
                onBottomSelection = onBottomSelection,
                onExportSelection = onExportSelection,
                onShareSelection = onShareSelection,
                onCheckSourceClick = onCheckSourceClick,
                onCheckSourceComposeClick = onCheckSourceComposeClick,
            )
        },
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            // 空态列自身不带 fillMaxSize，靠外层 Box 把它摆到内容区正中
            contentAlignment = Alignment.Center,
        ) {
            if (localSources.isEmpty()) {
                run {
                    val emptyModifier: Modifier = Modifier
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
                    state = lazyListState,
                    modifier = Modifier
                        .fillMaxSize()
                        // 起手区限定在行左侧 16~50dp，与旧版 setSlideArea(16, 50) 一致：
                        // 行右侧是开关与按钮，从那儿拖动不该触发框选
                        .dragSelect(
                            state = lazyListState,
                            itemCount = { localSources.size },
                            isSelected = { index ->
                                val source = localSources.getOrNull(index)
                                source != null && source.url in selectedUrls
                            },
                            onSelectChange = { index, select ->
                                val source = localSources.getOrNull(index)
                                if (source != null) {
                                    onSelectionChange(
                                        if (select) {
                                            selectedUrls + source.url
                                        } else {
                                            selectedUrls - source.url
                                        },
                                    )
                                }
                            },
                            slideAreaStartDp = 16f,
                            slideAreaEndDp = 50f,
                            enabled = { !reorderableState.isAnyItemDragging },
                            onDragStateChange = { dragSelecting = it },
                        ),
                    contentPadding = PaddingValues(bottom = navigationBarBottomInset),
                ) {
                    items(localSources, key = { it.url }) { source ->
                        ReorderableItem(reorderableState, key = source.url) { isDragging ->
                            BookSourceItem(
                                source = source,
                                selected = source.url in selectedUrls,
                                canDrag = canDrag,
                                selectEnabled = !dragSelecting,
                                // 开域名分组时，每组第一条上方挂一行域名标题
                                hostText = if (groupByDomain && isGroupHeader(localSources, source, hostOf)) {
                                    hostOf(source.url)
                                } else {
                                    null
                                },
                                checkMessage = Debug.debugMessageMap[source.url] ?: "",
                                checking = Debug.isChecking,
                                // 只是为了让这一行跟着刷新计时重组：校验消息在 Debug 的
                                // HashMap 里，不走 Compose 的快照系统
                                checkTick = checkTick,
                                onSelectToggle = {
                                    onSelectionChange(
                                        if (source.url in selectedUrls) {
                                            selectedUrls - source.url
                                        } else {
                                            selectedUrls + source.url
                                        },
                                    )
                                },
                                onEnabledChange = { onEnabledChange(source, it) },
                                onEdit = { onEdit(source) },
                                onToTop = { onToTop(source) },
                                onToBottom = { onToBottom(source) },
                                onDelete = { onDelete(source) },
                                onSearchBook = { onSearchBook(source) },
                                onDebug = { onDebug(source) },
                                onLogin = { onLogin(source) },
                                onEnableExplore = { onEnableExplore(source, it) },
                                sort = sort,
                                dragModifier = Modifier
                                    .zIndex(if (isDragging) 1f else 0f)
                                    .then(
                                        if (canDrag) {
                                            Modifier.longPressDraggableHandle()
                                        } else {
                                            Modifier
                                        },
                                    ),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 开域名分组时判断这一条是不是该组的第一条：第一条或与上一条域名不同 */
private fun isGroupHeader(
    sources: List<BookSourceRow>,
    source: BookSourceRow,
    hostOf: (String) -> String,
): Boolean {
    val index = sources.indexOfFirst { it.url == source.url }
    if (index <= 0) return true
    return hostOf(sources[index - 1].url) != hostOf(source.url)
}

/** 顶栏的排序菜单：降序是开关，其余六种排序方式单选 */
@Composable
private fun SortMenu(
    expanded: Boolean,
    sort: BookSourceSort,
    sortAscending: Boolean,
    onDismissRequest: () -> Unit,
    onSortChange: (BookSourceSort) -> Unit,
    onSortAscendingChange: (Boolean) -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismissRequest) {
        MenuItem(
            text = stringResource(R.string.sort_desc),
            checked = !sortAscending,
            onClick = { onSortAscendingChange(!sortAscending) },
        )
        HorizontalDivider()
        MenuItem(
            text = stringResource(R.string.sort_manual),
            checked = sort == BookSourceSort.Default,
            single = true,
            onClick = { onSortChange(BookSourceSort.Default) },
        )
        MenuItem(
            text = stringResource(R.string.sort_auto),
            checked = sort == BookSourceSort.Weight,
            single = true,
            onClick = { onSortChange(BookSourceSort.Weight) },
        )
        MenuItem(
            text = stringResource(R.string.sort_by_name),
            checked = sort == BookSourceSort.Name,
            single = true,
            onClick = { onSortChange(BookSourceSort.Name) },
        )
        MenuItem(
            text = stringResource(R.string.sort_by_url),
            checked = sort == BookSourceSort.Url,
            single = true,
            onClick = { onSortChange(BookSourceSort.Url) },
        )
        MenuItem(
            text = stringResource(R.string.sort_by_lastUpdateTime),
            checked = sort == BookSourceSort.Update,
            single = true,
            onClick = { onSortChange(BookSourceSort.Update) },
        )
        MenuItem(
            text = stringResource(R.string.sort_by_respondTime),
            checked = sort == BookSourceSort.Respond,
            single = true,
            onClick = { onSortChange(BookSourceSort.Respond) },
        )
        MenuItem(
            text = stringResource(R.string.is_enabled),
            checked = sort == BookSourceSort.Enable,
            single = true,
            onClick = { onSortChange(BookSourceSort.Enable) },
        )
    }
}

/** 顶栏的分组菜单：前七项是写死的筛选，后面跟动态的分组列表 */
@Composable
private fun GroupMenu(
    expanded: Boolean,
    groups: List<String>,
    enabledKey: String,
    disabledKey: String,
    loginKey: String,
    noGroupKey: String,
    enabledExploreKey: String,
    disabledExploreKey: String,
    notInBookshelfKey: String,
    onDismissRequest: () -> Unit,
    onGroupManageClick: () -> Unit,
    onFilterClick: (String) -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismissRequest) {
        MenuItem(stringResource(R.string.group_manage), onClick = onGroupManageClick)
        MenuItem(enabledKey, onClick = { onFilterClick(enabledKey) })
        MenuItem(disabledKey, onClick = { onFilterClick(disabledKey) })
        MenuItem(loginKey, onClick = { onFilterClick(loginKey) })
        MenuItem(noGroupKey, onClick = { onFilterClick(noGroupKey) })
        MenuItem(enabledExploreKey, onClick = { onFilterClick(enabledExploreKey) })
        MenuItem(disabledExploreKey, onClick = { onFilterClick(disabledExploreKey) })
        MenuItem(notInBookshelfKey, onClick = { onFilterClick(notInBookshelfKey) })
        if (groups.isNotEmpty()) {
            HorizontalDivider()
            groups.forEach { group ->
                MenuItem(group, onClick = { onFilterClick(GROUP_PREFIX + group) })
            }
        }
    }
}

@Composable
private fun OverflowMenu(
    expanded: Boolean,
    groupByDomain: Boolean,
    onDismissRequest: () -> Unit,
    onImportLocalClick: () -> Unit,
    onImportOnlineClick: () -> Unit,
    onImportQrClick: () -> Unit,
    onGroupByDomainChange: (Boolean) -> Unit,
    onContentQueryClick: () -> Unit,
    onHelpClick: () -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismissRequest) {
        MenuItem(stringResource(R.string.import_local), onClick = onImportLocalClick)
        MenuItem(stringResource(R.string.import_on_line), onClick = onImportOnlineClick)
        MenuItem(stringResource(R.string.import_by_qr_code), onClick = onImportQrClick)
        MenuItem(
            text = stringResource(R.string.group_sources_by_domain),
            checked = groupByDomain,
            onClick = { onGroupByDomainChange(!groupByDomain) },
        )
        MenuItem(stringResource(R.string.content_query), onClick = onContentQueryClick)
        MenuItem(stringResource(R.string.help), onClick = onHelpClick)
    }
}

/**
 * 菜单项。
 *
 * [checked] 为 null 时是普通动作项，不显示选择控件；非 null 时在 [leadingIcon] 显示选择控件。
 * [single] 为 true 时用 `RadioButton` 表示互斥选择（如排序项），false 时用 `Checkbox` 表示可切换开关。
 * [onClick] 必须留在最后一个参数位，否则外面写尾随 lambda 会匹配错。
 */
@Composable
private fun MenuItem(
    text: String,
    checked: Boolean? = null,
    single: Boolean = false,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(text) },
        leadingIcon = if (checked != null) {
            {
                if (single) {
                    RadioButton(selected = checked == true, onClick = {})
                } else {
                    Checkbox(checked = checked == true, onCheckedChange = null)
                }
            }
        } else null,
        onClick = onClick,
    )
}

/**
 * 一条书源：域名标题（可选）+ 拖拽手柄 + 勾选框 + 名称 + 启用开关 + 编辑 + 更多，
 * 下方是校验消息与转圈。
 */
@Composable
private fun BookSourceItem(
    source: BookSourceRow,
    selected: Boolean,
    canDrag: Boolean,
    selectEnabled: Boolean,
    hostText: String?,
    checkMessage: String,
    checking: Boolean,
    checkTick: Int,
    onSelectToggle: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onToTop: () -> Unit,
    onToBottom: () -> Unit,
    onDelete: () -> Unit,
    onSearchBook: () -> Unit,
    onDebug: () -> Unit,
    onLogin: () -> Unit,
    onEnableExplore: (Boolean) -> Unit,
    sort: BookSourceSort,
    dragModifier: Modifier,
) {

    var itemMenuExpanded by remember { mutableStateOf(false) }
    // 引用一次刷新计数：校验消息存在 Debug 的 HashMap 里，不走快照系统，
    // 只能靠 Activity 侧自增的这个计数触发重组（旧版是 300ms 一次 notifyItemRangeChanged）
    val message = remember(checkTick, source.url) { checkMessage }
    // 旧版 upCheckSourceMessage：消息里出现「成功/失败」就是终态，终态或没在校验就不转圈
    val isFinalMessage = message.contains(FINAL_MESSAGE_REGEX)
    Column(modifier = Modifier.fillMaxWidth()) {
        if (!hostText.isNullOrEmpty()) {
            Text(
                text = hostText,
                style = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.primary,
                    fontFamily = LocalAppFonts.current.body,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(
                    start = AppSpacing.lg,
                    end = AppSpacing.lg,
                    top = AppSpacing.sm,
                    bottom = AppSpacing.md,
                ),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs)
        .clip(MaterialTheme.shapes.small)
        .background(MaterialTheme.colorScheme.surfaceContainerLow)
        .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (canDrag) {
                Icon(imageVector = Icons.Outlined.DragIndicator, contentDescription = null, modifier = dragModifier.size(AppIcons.sm), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.width(AppSpacing.sm))
            }
            // 勾选框与名称同一片点击区：点哪都能切换选中。
            // 滑动框选进行中要停掉单击，不然抬手时会被当成一次点击把状态翻回去
            Row(
                modifier = Modifier
                    .weight(1f)
                    // 按下态走自绘反馈并裁成全局圆角：M3 默认 indication 是直角色块，
                    // 与 M3 圆角口径不符。选中态仍由左侧 Square/SquareCheck 表达
                    .clip(RoundedCornerShape(appRadius()))
                    .clickable(
                        interactionSource = null,
                        indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                        enabled = selectEnabled,
                        onClick = onSelectToggle,
                    )
                    .padding(vertical = AppSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(imageVector = if (selected) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank, contentDescription = null, tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.width(AppSpacing.sm))
                // 名称与分组分两行：分组从「名称 (分组)」里拆出来后，名称再长也挤不掉分组归属
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
                ) {
                    Text(
                        text = source.name,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontFamily = LocalAppFonts.current.body,
                            fontWeight = FontWeight.Medium,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    // 没有分组时不占行，单源条目高度保持不变
                    if (source.group.isNotEmpty()) {
                        Text(
                            text = source.group,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontFamily = LocalAppFonts.current.body,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Switch(checked = source.enabled, onCheckedChange = onEnabledChange)
            // 开关与编辑图标之间补一档间距：图标按钮是 36dp 盒子、图标居中，自带 6dp 内边距，
            // 紧挨着时开关到铅笔只有 6dp，比铅笔到「更多」的 12dp 明显更挤
            Spacer(modifier = Modifier.width(AppSpacing.sm))
            IconButton(onClick = onEdit) {
                Icon(imageVector = Icons.Outlined.Edit, contentDescription = stringResource(R.string.edit))
            }
            Box {
                IconButton(onClick = { itemMenuExpanded = true }) {
                    Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more_menu))
                }
                // 发现状态的小圆点，位置照旧版在「更多」的右上角；旧版是绿/红两色，
                // 这里取语义槽位：启用用 primary，禁用用 mutedForeground。
                // 直径走 AppDimens.statusDotSize（与网址记录页的筛选条件点同规格）
                if (source.hasExploreUrl) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(AppDimens.statusDotSize)
                            .clip(CircleShape)
                            .background(
                                if (source.enabledExplore) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            ),
                    )
                }
                DropdownMenu(expanded = itemMenuExpanded, onDismissRequest = { itemMenuExpanded = false }) {
                    if (sort == BookSourceSort.Default) {
                        MenuItem(
                            text = stringResource(R.string.to_top),
                            onClick = {
                                itemMenuExpanded = false
                                onToTop()
                            },
                        )
                        MenuItem(
                            text = stringResource(R.string.to_bottom),
                            onClick = {
                                itemMenuExpanded = false
                                onToBottom()
                            },
                        )
                    }
                    if (source.hasLoginUrl) {
                        MenuItem(
                            text = stringResource(R.string.login),
                            onClick = {
                                itemMenuExpanded = false
                                onLogin()
                            },
                        )
                    }
                    MenuItem(
                        text = stringResource(R.string.search),
                        onClick = {
                            itemMenuExpanded = false
                            onSearchBook()
                        },
                    )
                    MenuItem(
                        text = stringResource(R.string.debug),
                        onClick = {
                            itemMenuExpanded = false
                            onDebug()
                        },
                    )
                    if (source.hasExploreUrl) {
                        MenuItem(
                            text = stringResource(
                                if (source.enabledExplore) {
                                    R.string.disable_explore
                                } else {
                                    R.string.enable_explore
                                },
                            ),
                            onClick = {
                                itemMenuExpanded = false
                                onEnableExplore(!source.enabledExplore)
                            },
                        )
                    }
                    MenuItem(
                        text = stringResource(R.string.delete),
                        onClick = {
                            itemMenuExpanded = false
                            onDelete()
                        },
                    )
                }
            }
        }
        if (message.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = AppSpacing.lg,
                        end = AppSpacing.lg,
                        bottom = AppSpacing.sm,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = LocalAppFonts.current.body,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (checking && !isFinalMessage) {
                    CircularProgressIndicator(modifier = Modifier.size(AppIcons.sm))
                }
            }
        }
    }
}

/** 校验消息的终态判定：出现「成功」或「失败」就不再转圈 */
private val FINAL_MESSAGE_REGEX = Regex("成功|失败")

/**
 * 底部多选操作栏，走 shwidget 的 [io.legado.app.ui.shwidget.SelectActionBar]。
 */
@Composable
private fun BookSourceSelectActionBar(
    sources: List<BookSourceRow>,
    selectedUrls: Set<String>,
    onSelectionChange: (Set<String>) -> Unit,
    onDeleteSelection: () -> Unit,
    onEnableSelection: () -> Unit,
    onDisableSelection: () -> Unit,
    onEnableExploreSelection: () -> Unit,
    onDisableExploreSelection: () -> Unit,
    onAddToGroupClick: () -> Unit,
    onRemoveFromGroupClick: () -> Unit,
    onTopSelection: () -> Unit,
    onBottomSelection: () -> Unit,
    onExportSelection: () -> Unit,
    onShareSelection: () -> Unit,
    onCheckSourceClick: () -> Unit,
    onCheckSourceComposeClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SelectActionBar(
        // 只数「还存在于列表里」的选中项：删除后集合里的 url 可能还没清干净，
        // 直接拿 selectedUrls.size 会把已经删掉的也算进去
        selectedCount = sources.count { it.url in selectedUrls },
        totalCount = sources.size,
        onSelectAll = { selectAll ->
            onSelectionChange(
                if (selectAll) {
                    LinkedHashSet<String>().apply {
                        sources.forEach { add(it.url) }
                    }
                } else {
                    emptySet()
                },
            )
        },
        onRevertSelection = {
            onSelectionChange(
                LinkedHashSet<String>().apply {
                    sources.forEach {
                        if (it.url !in selectedUrls) add(it.url)
                    }
                },
            )
        },
        destructiveMainAction = true,
        mainActionText = stringResource(R.string.delete),
        onMainAction = onDeleteSelection,
        modifier = modifier,
    ) {
        DropdownMenuItem(text = { Text(text = stringResource(R.string.enable_selection)) }, onClick = { onEnableSelection() })
        DropdownMenuItem(text = { Text(text = stringResource(R.string.disable_selection)) }, onClick = { onDisableSelection() })
        DropdownMenuItem(text = { Text(text = stringResource(R.string.add_group)) }, onClick = { onAddToGroupClick() })
        DropdownMenuItem(text = { Text(text = stringResource(R.string.remove_group)) }, onClick = { onRemoveFromGroupClick() })
        DropdownMenuItem(text = { Text(text = stringResource(R.string.enable_explore)) }, onClick = { onEnableExploreSelection() })
        DropdownMenuItem(text = { Text(text = stringResource(R.string.disable_explore)) }, onClick = { onDisableExploreSelection() })
        DropdownMenuItem(text = { Text(text = stringResource(R.string.selection_to_top)) }, onClick = { onTopSelection() })
        DropdownMenuItem(text = { Text(text = stringResource(R.string.selection_to_bottom)) }, onClick = { onBottomSelection() })
        DropdownMenuItem(text = { Text(text = stringResource(R.string.export_selection)) }, onClick = { onExportSelection() })
        DropdownMenuItem(text = { Text(text = stringResource(R.string.share_selected_source)) }, onClick = { onShareSelection() })
        DropdownMenuItem(text = { Text(text = stringResource(R.string.check_select_source)) }, onClick = { onCheckSourceClick() })
        DropdownMenuItem(text = { Text(text = stringResource(R.string.check_source_compose)) }, onClick = {
            onCheckSourceComposeClick()
        })
        DropdownMenuItem(text = { Text(text = stringResource(R.string.check_selected_interval)) }, onClick = {
            // 把选中项在列表里的最小/最大位置之间的全部补选上
            val positions = sources.mapIndexedNotNull { index, source ->
                index.takeIf { source.url in selectedUrls }
            }
            if (positions.isNotEmpty()) {
                val range = positions.min()..positions.max()
                onSelectionChange(
                    LinkedHashSet<String>().apply {
                        range.forEach { add(sources[it].url) }
                    },
                )
            }
        })
    }
}
