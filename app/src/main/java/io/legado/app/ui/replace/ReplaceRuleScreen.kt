@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.replace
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
import io.legado.app.data.entities.ReplaceRule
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
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.DragIndicator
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
 * 不能直接把 [ReplaceRule] 当列表元素或行参数：它覆写了 `equals` **只比 id**，
 * 于是数据库重发的新列表跟当前列表逐元素“相等”，`collectAsState` 认为值没变 → 不重组
 * → 开关点了看不出变化，退出页面再进来才对。详见 `BookSourceRow` 的同名注释。
 *
 * @param id 主键
 * @param isEnabled 启用状态，行尾开关绑定它
 * @param name 规则名，不含分组（分组单独占一行小字）
 * @param group 分组展示文案，[io.legado.app.utils.toGroupText] 的结果；空串表示没有分组、不占行
 */
data class ReplaceRuleRow(
    val id: Long,
    val isEnabled: Boolean,
    val name: String,
    val group: String,
)

fun ReplaceRule.toRow() = ReplaceRuleRow(
    id = id,
    isEnabled = isEnabled,
    name = name,
    group = group.toGroupText(),
)

/**
 * 替换规则。
 *
 * 照旧的 View 实现迁移，行为保持一致：
 * - 搜索框**常驻**顶栏下方（旧版是 TitleBar 的 `contentLayout=@layout/view_search`）
 * - 每行 = 勾选框 + 名称（带分组）+ 启用开关 + 编辑 + 更多（置顶/置底/删除）
 * - 顶栏的分组图标展开是动态分组列表（数据来自 `flowGroups`），
 *   分组管理/启用/禁用/未分组是写死在前头的四项，选中后都是往搜索框里填关键字
 *   （旧版是 `searchView.setQuery(...)`）
 * - 底部多选操作栏走 shwidget 的 [io.legado.app.ui.shwidget.SelectActionBar]（纯 Compose，
 *   旧的自定义 View 版只留给未 Compose 化的页面）
 * - 滑动框选：旧版 `setSlideArea(16, 50)` 限定只能从行左侧这一条起手，
 *   这里用 `dragSelect` 的同名参数还原；旧版还会 `activeSlideSelect()` 让页面一进来
 *   就处于框选态，而 `dragSelect` 本来就是常开的，行为等价
 *
 * 与旧实现的差别：
 * - 旧版选中集合是 `Set<ReplaceRule>`，按整个对象比较——改了启用状态后对象内容变了，
 *   选中项就对不上了（旧版这里其实是有 bug 的）。这里改成存 `Set<Long>`（主键 id）
 * - 旧版拖拽是交换两条的 `order`（相等时先整体重排一次），这里是松手后按当前可见
 *   顺序整体重排一次，并且**只在没有搜索时可用**（搜索态可见的只是子集，
 *   按它重排会把被过滤掉那些的顺序写乱）
 *
 * @param rules 当前规则（DAO 已按 order 排好序）
 * @param groups 全部分组名，给顶栏的分组菜单用
 * @param query 搜索框文本
 * @param selectedIds 选中的规则 id
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ReplaceRuleScreen(
    rules: List<ReplaceRuleRow>,
    groups: List<String>,
    query: String,
    onQueryChange: (String) -> Unit,
    selectedIds: Set<Long>,
    onSelectionChange: (Set<Long>) -> Unit,
    onEnabledChange: (ReplaceRuleRow, Boolean) -> Unit,
    onEdit: (ReplaceRuleRow) -> Unit,
    onDelete: (ReplaceRuleRow) -> Unit,
    onToTop: (ReplaceRuleRow) -> Unit,
    onToBottom: (ReplaceRuleRow) -> Unit,
    onReorder: (List<ReplaceRuleRow>) -> Unit,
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
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var groupMenuExpanded by remember { mutableStateOf(false) }

    var localRules by remember(rules) { mutableStateOf(rules) }
    val lazyListState = rememberLazyListState()
    val reorderableState = rememberReorderableLazyListState(lazyListState) { from, to ->
        localRules = localRules.toMutableList().apply {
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
            if (localRules.map { it.id } != rules.map { it.id }) {
                onReorder(localRules)
            }
        }
    }
    val canDrag = query.isEmpty()

    var dragSelecting by remember { mutableStateOf(false) }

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
                        title = { Text(text = stringResource(R.string.replace_purify), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                        navigationIcon = {
                                        IconButton(onClick = onBackClick) {
                                            Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                                        }
                                    },
                        actions = {
                                        Box {
                                            IconButton(onClick = { groupMenuExpanded = true }) {
                                                Icon(imageVector = Icons.Outlined.FilterList, contentDescription = stringResource(R.string.menu_action_group))
                                            }
                                            GroupMenu(
                                                expanded = groupMenuExpanded,
                                                groups = groups,
                                                enabledKey = stringResource(R.string.enabled),
                                                disabledKey = stringResource(R.string.disabled),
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
                                            Icon(imageVector = Icons.Outlined.Add, contentDescription = stringResource(R.string.add_replace_rule))
                                        }
                                        Box {
                                            IconButton(onClick = { menuExpanded = true }) {
                                                Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more))
                                            }
                                            OverflowMenu(
                                                expanded = menuExpanded,
                                                onDismissRequest = { menuExpanded = false },
                                                onImportLocalClick = onImportLocalClick,
                                                onImportOnlineClick = onImportOnlineClick,
                                                onImportQrClick = onImportQrClick,
                                                onContentQueryClick = onContentQueryClick,
                                                onHelpClick = onHelpClick,
                                            )
                                        }
                                    },
                    )
                AppSearchBar(
                    query = query,
                    onQueryChange = onQueryChange,
                    hint = stringResource(R.string.replace_purify_search),
                )
            }
        },
        bottomBar = {
            ReplaceRuleSelectActionBar(
                rules = rules,
                selectedIds = selectedIds,
                onSelectionChange = onSelectionChange,
                onDeleteSelection = onDeleteSelection,
                onEnableSelection = onEnableSelection,
                onDisableSelection = onDisableSelection,
                onAddToGroupClick = onAddToGroupClick,
                onRemoveFromGroupClick = onRemoveFromGroupClick,
                onTopSelection = onTopSelection,
                onBottomSelection = onBottomSelection,
                onExportSelection = onExportSelection,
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
            if (localRules.isEmpty()) {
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
                            itemCount = { localRules.size },
                            isSelected = { index ->
                                val rule = localRules.getOrNull(index)
                                rule != null && rule.id in selectedIds
                            },
                            onSelectChange = { index, select ->
                                val rule = localRules.getOrNull(index)
                                if (rule != null) {
                                    onSelectionChange(
                                        if (select) selectedIds + rule.id else selectedIds - rule.id,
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
                    items(localRules, key = { it.id }) { rule ->
                        ReorderableItem(reorderableState, key = rule.id) { isDragging ->
                            ReplaceRuleItem(
                                rule = rule,
                                selected = rule.id in selectedIds,
                                canDrag = canDrag,
                                selectEnabled = !dragSelecting,
                                onSelectToggle = {
                                    onSelectionChange(
                                        if (rule.id in selectedIds) {
                                            selectedIds - rule.id
                                        } else {
                                            selectedIds + rule.id
                                        },
                                    )
                                },
                                onEnabledChange = { onEnabledChange(rule, it) },
                                onEdit = { onEdit(rule) },
                                onToTop = { onToTop(rule) },
                                onToBottom = { onToBottom(rule) },
                                onDelete = { onDelete(rule) },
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

/** 顶栏的分组菜单：前四项是写死的筛选，后面跟动态的分组列表 */
@Composable
private fun GroupMenu(
    expanded: Boolean,
    groups: List<String>,
    enabledKey: String,
    disabledKey: String,
    noGroupKey: String,
    onDismissRequest: () -> Unit,
    onGroupManageClick: () -> Unit,
    onFilterClick: (String) -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismissRequest) {
        DropdownMenuItem(onClick = onGroupManageClick, text = { Text(text = stringResource(R.string.group_manage)) })
        DropdownMenuItem(text = { Text(text = enabledKey) }, onClick = { onFilterClick(enabledKey) })
        DropdownMenuItem(text = { Text(text = disabledKey) }, onClick = { onFilterClick(disabledKey) })
        DropdownMenuItem(text = { Text(text = noGroupKey) }, onClick = { onFilterClick(noGroupKey) })
        if (groups.isNotEmpty()) {
            HorizontalDivider()
            groups.forEach { group ->
                DropdownMenuItem(text = { Text(text = group) }, onClick = { onFilterClick(GROUP_PREFIX + group) })
            }
        }
    }
}

@Composable
private fun OverflowMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    onImportLocalClick: () -> Unit,
    onImportOnlineClick: () -> Unit,
    onImportQrClick: () -> Unit,
    onContentQueryClick: () -> Unit,
    onHelpClick: () -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismissRequest) {
        DropdownMenuItem(text = { Text(text = stringResource(R.string.import_local)) }, onClick = { onImportLocalClick() })
        DropdownMenuItem(text = { Text(text = stringResource(R.string.import_on_line)) }, onClick = { onImportOnlineClick() })
        DropdownMenuItem(text = { Text(text = stringResource(R.string.import_by_qr_code)) }, onClick = { onImportQrClick() })
        DropdownMenuItem(text = { Text(text = stringResource(R.string.content_query)) }, onClick = { onContentQueryClick() })
        DropdownMenuItem(text = { Text(text = stringResource(R.string.help)) }, onClick = { onHelpClick() })
    }
}

/** 一条规则：勾选框 + 名称（带分组）+ 启用开关 + 编辑 + 更多 */
@Composable
private fun ReplaceRuleItem(
    rule: ReplaceRuleRow,
    selected: Boolean,
    canDrag: Boolean,
    selectEnabled: Boolean,
    onSelectToggle: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onToTop: () -> Unit,
    onToBottom: () -> Unit,
    onDelete: () -> Unit,
    dragModifier: Modifier,
) {

    var itemMenuExpanded by remember { mutableStateOf(false) }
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
                    text = rule.name,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontFamily = LocalAppFonts.current.body,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                // 没有分组时不占行，单条规则高度保持不变
                if (rule.group.isNotEmpty()) {
                    Text(
                        text = rule.group,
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
        Switch(checked = rule.isEnabled, onCheckedChange = onEnabledChange)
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
                DropdownMenuItem(text = { Text(text = stringResource(R.string.to_top)) }, onClick = {
                    itemMenuExpanded = false
                    onToTop()
                })
                DropdownMenuItem(text = { Text(text = stringResource(R.string.to_bottom)) }, onClick = {
                    itemMenuExpanded = false
                    onToBottom()
                })
                DropdownMenuItem(text = { Text(text = stringResource(R.string.delete)) }, onClick = {
                    itemMenuExpanded = false
                    onDelete()
                })
            }
        }
    }
}

/** 底部多选操作栏 */
@Composable
private fun ReplaceRuleSelectActionBar(
    rules: List<ReplaceRuleRow>,
    selectedIds: Set<Long>,
    onSelectionChange: (Set<Long>) -> Unit,
    onDeleteSelection: () -> Unit,
    onEnableSelection: () -> Unit,
    onDisableSelection: () -> Unit,
    onAddToGroupClick: () -> Unit,
    onRemoveFromGroupClick: () -> Unit,
    onTopSelection: () -> Unit,
    onBottomSelection: () -> Unit,
    onExportSelection: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SelectActionBar(
        // 只数「还存在于列表里」的选中项：删除后集合里的 id 可能还没清干净，
        // 直接拿 selectedIds.size 会把已经删掉的也算进去
        selectedCount = rules.count { it.id in selectedIds },
        totalCount = rules.size,
        onSelectAll = { selectAll ->
            onSelectionChange(
                if (selectAll) {
                    LinkedHashSet<Long>().apply { rules.forEach { add(it.id) } }
                } else {
                    emptySet()
                },
            )
        },
        onRevertSelection = {
            onSelectionChange(
                LinkedHashSet<Long>().apply {
                    rules.forEach { if (it.id !in selectedIds) add(it.id) }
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
    }
}
