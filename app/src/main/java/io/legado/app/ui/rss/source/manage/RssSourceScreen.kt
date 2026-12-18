@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.rss.source.manage
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.material3.Scaffold
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import io.legado.app.ui.theme.appRadius
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import io.legado.app.data.entities.RssSource
import androidx.compose.material3.ripple
import io.legado.app.ui.shwidget.SelectActionBar
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.widget.components.AppSearchBar
import io.legado.app.ui.widget.components.dragSelect
import io.legado.app.ui.widget.components.navigationBarBottomInset
import io.legado.app.utils.toGroupText
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Switch
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material.icons.outlined.SortByAlpha
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.background

/**
 * 搜索框里「按分组筛选」的关键字前缀。
 * 旧版是 `searchView.setQuery("group:${item.title}")`，这里保持一致。
 */
private const val GROUP_PREFIX = "group:"

/**
 * 列表行模型：**所有字段都参与 equals**（普通 data class）。
 *
 * 不能直接把 [RssSource] 当列表元素或行参数：它覆写了 `equals` 只比 `sourceUrl`，
 * 于是数据库重发的新列表跟当前列表逐元素“相等”，`collectAsState` 认为值没变 → 不重组
 * → 开关点了看不出变化，退出页面再进来才对。详见 `BookSourceRow` 的同名注释。
 *
 * @param sourceUrl 主键
 * @param sourceName 源名（行首显示，也用于定位时的兜底匹配）
 * @param enabled 启用状态，行尾开关绑定它
 * @param group 分组展示文案，[io.legado.app.utils.toGroupText] 的结果；空串表示没有分组、不占行
 */
data class RssSourceRow(
    val sourceUrl: String,
    val sourceName: String,
    val enabled: Boolean,
    val group: String,
)

fun RssSource.toRow() = RssSourceRow(
    sourceUrl = sourceUrl,
    sourceName = sourceName,
    enabled = enabled,
    group = sourceGroup.toGroupText(),
)

/**
 * 订阅源管理。
 *
 * 照旧的 View 实现迁移，行为保持一致：
 * - 搜索框**常驻**顶栏下方（旧版是 TitleBar 的 `contentLayout=@layout/view_search`）
 * - 每行 = 勾选框 + 名称（带分组）+ 启用开关 + 编辑 + 更多（置顶/置底/删除）
 * - 顶栏四个入口：排序（降序 + 手动/名称/URL/时间/启用）、分组（分组管理 + 四种筛选 +
 *   动态分组列表）、新建、溢出（导入/按域名分组/内容查询/帮助）
 * - 开「按域名分组」时，每组第一条上方显示域名标题，与旧版 `tv_host_text` 的位置一致
 * - 底部多选操作栏走 shwidget 的 [io.legado.app.ui.shwidget.SelectActionBar]（纯 Compose）
 * - 滑动框选：旧版 `setSlideArea(16, 50)` 限定只能从行左侧这一条起手，
 *   这里用 `dragSelect` 的同名参数还原；旧版还会 `activeSlideSelect()` 让页面一进来
 *   就处于框选态，而 `dragSelect` 本来就是常开的，行为等价
 *
 * 与旧实现的差别：
 * - 旧版选中集合是 `Set<RssSource>`，按整个对象比较——改了启用状态后对象内容变了，
 *   选中项就对不上了（旧版这里其实是有 bug 的）。这里改成存 `Set<String>`（主键 sourceUrl）
 * - 旧版拖拽是交换两条的 `customOrder`（相等时先整体重排一次），这里是松手后按当前
 *   可见顺序整体重排一次；且**只在手动排序 + 未开域名分组 + 没有搜索时可用**
 *   （旧版只判前两个，搜索态下可见的只是子集，按它重排会把被过滤掉那些的顺序写乱）
 *
 * @param sources 当前订阅源（Activity 侧已按排序规则排好序）
 * @param groups 全部分组名，给顶栏的分组菜单用
 * @param query 搜索框文本
 * @param selectedUrls 选中的订阅源主键
 * @param sort 当前排序方式
 * @param sortAscending 升序 / 降序
 * @param groupByDomain 是否按域名分组
 * @param hostOf 取订阅源域名，开域名分组时用来算组标题
 * @param locateUrl 需要定位到的订阅源 url（从别处跳转过来时用），null 表示不定位
 * @param locateName 定位的兜底名称
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RssSourceScreen(
    sources: List<RssSourceRow>,
    groups: List<String>,
    query: String,
    onQueryChange: (String) -> Unit,
    selectedUrls: Set<String>,
    onSelectionChange: (Set<String>) -> Unit,
    sort: RssSourceSort,
    sortAscending: Boolean,
    groupByDomain: Boolean,
    onSortChange: (RssSourceSort) -> Unit,
    onSortAscendingChange: (Boolean) -> Unit,
    onGroupByDomainChange: (Boolean) -> Unit,
    hostOf: (String) -> String,
    onEnabledChange: (RssSourceRow, Boolean) -> Unit,
    onEdit: (RssSourceRow) -> Unit,
    onDelete: (RssSourceRow) -> Unit,
    onToTop: (RssSourceRow) -> Unit,
    onToBottom: (RssSourceRow) -> Unit,
    onReorder: (List<RssSourceRow>) -> Unit,
    onAddClick: () -> Unit,
    onGroupManageClick: () -> Unit,
    onImportLocalClick: () -> Unit,
    onImportOnlineClick: () -> Unit,
    onImportQrClick: () -> Unit,
    onContentQueryClick: () -> Unit,
    onHelpClick: () -> Unit,
    onDeleteSelection: () -> Unit,
    onEnableSelection: () -> Unit,
    onDisableSelection: () -> Unit,
    onAddToGroupClick: () -> Unit,
    onRemoveFromGroupClick: () -> Unit,
    onTopSelection: () -> Unit,
    onBottomSelection: () -> Unit,
    onExportSelection: () -> Unit,
    onShareSelection: () -> Unit,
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
            if (localSources.map { it.sourceUrl } != sources.map { it.sourceUrl }) {
                onReorder(localSources)
            }
        }
    }
    // 旧版 itemTouchCallback.isCanDrag = sort == Default && !groupByDomain；
    // 这里再补一条搜索态禁用，理由同替换规则页
    val canDrag = sort == RssSourceSort.Default && !groupByDomain && query.isBlank()

    var dragSelecting by remember { mutableStateOf(false) }

    // 定位：从别处带着 locateSourceUrl 跳进来时滚到那一条并选中它（旧版 tryLocateSource）
    LaunchedEffect(locateUrl) {
        val url = locateUrl ?: return@LaunchedEffect
        val index = localSources.indexOfFirst { it.sourceUrl == url }
            .takeIf { it >= 0 }
            ?: localSources.indexOfFirst { locateName != null && it.sourceName == locateName }
        if (index >= 0) {
            lazyListState.scrollToItem(index)
            onSelectionChange(selectedUrls + localSources[index].sourceUrl)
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
                        title = { Text(text = stringResource(R.string.rss_source), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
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
                                            Icon(imageVector = Icons.Outlined.Add, contentDescription = stringResource(R.string.add_rss_source))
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
                    hint = stringResource(R.string.search_rss_source),
                )
            }
        },
        bottomBar = {
            RssSourceSelectActionBar(
                sources = sources,
                selectedUrls = selectedUrls,
                onSelectionChange = onSelectionChange,
                onDeleteSelection = onDeleteSelection,
                onEnableSelection = onEnableSelection,
                onDisableSelection = onDisableSelection,
                onAddToGroupClick = onAddToGroupClick,
                onRemoveFromGroupClick = onRemoveFromGroupClick,
                onTopSelection = onTopSelection,
                onBottomSelection = onBottomSelection,
                onExportSelection = onExportSelection,
                onShareSelection = onShareSelection,
            )
        },
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
        ) {
            if (localSources.isEmpty()) {
                run {
                    val emptyModifier: Modifier = Modifier.fillMaxSize()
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
                                source != null && source.sourceUrl in selectedUrls
                            },
                            onSelectChange = { index, select ->
                                val source = localSources.getOrNull(index)
                                if (source != null) {
                                    onSelectionChange(
                                        if (select) {
                                            selectedUrls + source.sourceUrl
                                        } else {
                                            selectedUrls - source.sourceUrl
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
                    items(localSources, key = { it.sourceUrl }) { source ->
                        ReorderableItem(reorderableState, key = source.sourceUrl) { isDragging ->
                            RssSourceItem(
                                source = source,
                                selected = source.sourceUrl in selectedUrls,
                                canDrag = canDrag,
                                selectEnabled = !dragSelecting,
                                // 开域名分组时，每组第一条上方挂一行域名标题
                                hostText = if (groupByDomain && isGroupHeader(localSources, source, hostOf)) {
                                    hostOf(source.sourceUrl)
                                } else {
                                    null
                                },
                                onSelectToggle = {
                                    onSelectionChange(
                                        if (source.sourceUrl in selectedUrls) {
                                            selectedUrls - source.sourceUrl
                                        } else {
                                            selectedUrls + source.sourceUrl
                                        },
                                    )
                                },
                                onEnabledChange = { onEnabledChange(source, it) },
                                onEdit = { onEdit(source) },
                                onToTop = { onToTop(source) },
                                onToBottom = { onToBottom(source) },
                                onDelete = { onDelete(source) },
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
    sources: List<RssSourceRow>,
    source: RssSourceRow,
    hostOf: (String) -> String,
): Boolean {
    val index = sources.indexOfFirst { it.sourceUrl == source.sourceUrl }
    if (index <= 0) return true
    return hostOf(sources[index - 1].sourceUrl) != hostOf(source.sourceUrl)
}

/** 顶栏的排序菜单：降序是开关，其余五种排序方式单选 */
@Composable
private fun SortMenu(
    expanded: Boolean,
    sort: RssSourceSort,
    sortAscending: Boolean,
    onDismissRequest: () -> Unit,
    onSortChange: (RssSourceSort) -> Unit,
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
            checked = sort == RssSourceSort.Default,
            single = true,
            onClick = { onSortChange(RssSourceSort.Default) },
        )
        MenuItem(
            text = stringResource(R.string.sort_by_name),
            checked = sort == RssSourceSort.Name,
            single = true,
            onClick = { onSortChange(RssSourceSort.Name) },
        )
        MenuItem(
            text = stringResource(R.string.sort_by_url),
            checked = sort == RssSourceSort.Url,
            single = true,
            onClick = { onSortChange(RssSourceSort.Url) },
        )
        MenuItem(
            text = stringResource(R.string.sort_by_lastUpdateTime),
            checked = sort == RssSourceSort.Update,
            single = true,
            onClick = { onSortChange(RssSourceSort.Update) },
        )
        MenuItem(
            text = stringResource(R.string.is_enabled),
            checked = sort == RssSourceSort.Enable,
            single = true,
            onClick = { onSortChange(RssSourceSort.Enable) },
        )
    }
}

/** 顶栏的分组菜单：前五项是写死的筛选，后面跟动态的分组列表 */
@Composable
private fun GroupMenu(
    expanded: Boolean,
    groups: List<String>,
    enabledKey: String,
    disabledKey: String,
    loginKey: String,
    noGroupKey: String,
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
            text = stringResource(R.string.group_by_domain),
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

/** 一条订阅源：域名标题（可选）+ 勾选框 + 名称（带分组）+ 启用开关 + 编辑 + 更多 */
@Composable
private fun RssSourceItem(
    source: RssSourceRow,
    selected: Boolean,
    canDrag: Boolean,
    selectEnabled: Boolean,
    hostText: String?,
    onSelectToggle: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onToTop: () -> Unit,
    onToBottom: () -> Unit,
    onDelete: () -> Unit,
    dragModifier: Modifier,
) {

    var itemMenuExpanded by remember { mutableStateOf(false) }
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
                        text = source.sourceName,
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
                DropdownMenu(expanded = itemMenuExpanded, onDismissRequest = { itemMenuExpanded = false }) {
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
    }
}

/**
 * 底部多选操作栏，走 shwidget 的 [io.legado.app.ui.shwidget.SelectActionBar]。
 */
@Composable
private fun RssSourceSelectActionBar(
    sources: List<RssSourceRow>,
    selectedUrls: Set<String>,
    onSelectionChange: (Set<String>) -> Unit,
    onDeleteSelection: () -> Unit,
    onEnableSelection: () -> Unit,
    onDisableSelection: () -> Unit,
    onAddToGroupClick: () -> Unit,
    onRemoveFromGroupClick: () -> Unit,
    onTopSelection: () -> Unit,
    onBottomSelection: () -> Unit,
    onExportSelection: () -> Unit,
    onShareSelection: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SelectActionBar(
        // 只数「还存在于列表里」的选中项：删除后集合里的 url 可能还没清干净，
        // 直接拿 selectedUrls.size 会把已经删掉的也算进去
        selectedCount = sources.count { it.sourceUrl in selectedUrls },
        totalCount = sources.size,
        onSelectAll = { selectAll ->
            onSelectionChange(
                if (selectAll) {
                    LinkedHashSet<String>().apply {
                        sources.forEach { add(it.sourceUrl) }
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
                        if (it.sourceUrl !in selectedUrls) add(it.sourceUrl)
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
        DropdownMenuItem(text = { Text(text = stringResource(R.string.selection_to_top)) }, onClick = { onTopSelection() })
        DropdownMenuItem(text = { Text(text = stringResource(R.string.selection_to_bottom)) }, onClick = { onBottomSelection() })
        DropdownMenuItem(text = { Text(text = stringResource(R.string.export_selection)) }, onClick = { onExportSelection() })
        DropdownMenuItem(text = { Text(text = stringResource(R.string.share_selected_source)) }, onClick = { onShareSelection() })
        DropdownMenuItem(text = { Text(text = stringResource(R.string.check_selected_interval)) }, onClick = {
            // 把选中项在列表里的最小/最大位置之间的全部补选上
            val positions = sources.mapIndexedNotNull { index, source ->
                index.takeIf { source.sourceUrl in selectedUrls }
            }
            if (positions.isNotEmpty()) {
                val range = positions.min()..positions.max()
                onSelectionChange(
                    LinkedHashSet<String>().apply {
                        range.forEach { add(sources[it].sourceUrl) }
                    },
                )
            }
        })
    }
}
