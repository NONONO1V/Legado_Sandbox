@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.book.toc.rule
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.legado.app.R
import io.legado.app.data.entities.TxtTocRule
import androidx.compose.material3.ripple
import io.legado.app.ui.shwidget.SelectActionBar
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
import androidx.compose.material3.Switch
import androidx.compose.material3.IconButton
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
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.background

/**
 * 列表行模型：**所有字段都参与 equals**（普通 data class）。
 *
 * 不能直接把 [TxtTocRule] 当列表元素或行参数：它覆写了 `equals` **只比 id**，
 * 于是数据库重发的新列表跟当前列表逐元素“相等”，`collectAsState` 认为值没变 → 不重组
 * → 开关点了看不出变化，退出页面再进来才对。详见 `ReplaceRuleRow` 的同名注释。
 *
 * @param id 主键
 * @param name 名称
 * @param enable 启用状态，行尾开关绑定它
 * @param example 示例文本，作为副标题展示
 */
data class TxtTocRuleRow(
    val id: Long,
    val name: String,
    val enable: Boolean,
    val example: String?,
)

fun TxtTocRule.toRow() = TxtTocRuleRow(
    id = id,
    name = name,
    enable = enable,
    example = example,
)

/**
 * TXT 目录规则管理。
 *
 * 照旧的 View 实现迁移，行为保持一致：
 * - 搜索框**常驻**顶栏下方（旧版是 TitleBar 的 `contentLayout=@layout/view_search`）
 * - 每行 = 勾选框 + 名称 + 示例（副标题）+ 启用开关 + 编辑 + 更多（置顶/置底/删除）
 * - 顶栏右侧溢出菜单：导入本地 / 在线导入 / 扫码导入 / 导入默认 / 内容查询 / 帮助
 * - 底部多选操作栏走 shwidget 的 [io.legado.app.ui.shwidget.SelectActionBar]（纯 Compose）
 * - 滑动框选：旧版 `setSlideArea(16, 50)` 限定只能从行左侧这一条起手，
 *   `dragSelect` 用同名参数还原；旧版还会 `activeSlideSelect()` 让页面一进来就处于框选态，
 *   而 `dragSelect` 本来就是常开的，行为等价
 *
 * 与旧实现的差别：
 * - 旧版选中集合是 `Set<TxtTocRule>`，按整个对象比较——改了启用状态后对象内容变了，
 *   选中项就对不上了（旧版这里其实是有 bug 的）。这里改成存 `Set<Long>`（主键 id）
 * - 旧版拖拽是交换两条的 `serialNumber`（相等时先整体重排一次），这里是松手后按当前
 *   可见顺序整体重排一次，并且**只在没有搜索时可用**（搜索态可见的只是子集，
 *   按它重排会把被过滤掉那些的顺序写乱）
 * - 行卡片用默认列表卡片（左右外边距与内容内边距各 16dp）：首列是拖拽抓手，
 *   需要内边距做起手留白，归零会让图标贴到卡片边缘、与搜索框图标错位。
 *   页面外层 `setLegadoContent` 已提供正确的主题 MaterialTheme，这里只需覆盖布局槽位。
 *
 * @param rules 当前规则（DAO 已按 serialNumber 排好序）
 * @param query 搜索框文本
 * @param selectedIds 选中的规则 id
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TxtTocRuleScreen(
    rules: List<TxtTocRuleRow>,
    query: String,
    onQueryChange: (String) -> Unit,
    selectedIds: Set<Long>,
    onSelectionChange: (Set<Long>) -> Unit,
    onEnabledChange: (TxtTocRuleRow, Boolean) -> Unit,
    onEdit: (TxtTocRuleRow) -> Unit,
    onDelete: (TxtTocRuleRow) -> Unit,
    onToTop: (TxtTocRuleRow) -> Unit,
    onToBottom: (TxtTocRuleRow) -> Unit,
    onReorder: (List<TxtTocRuleRow>) -> Unit,
    onAddClick: () -> Unit,
    onImportLocalClick: () -> Unit,
    onImportOnlineClick: () -> Unit,
    onImportQrClick: () -> Unit,
    onImportDefaultClick: () -> Unit,
    onContentQueryClick: () -> Unit,
    onHelpClick: () -> Unit,
    onDeleteSelection: () -> Unit,
    onEnableSelection: () -> Unit,
    onDisableSelection: () -> Unit,
    onExportSelection: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }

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

    // 本页按旧版口径贴边：shListCard 的左右外边距（默认 16dp）保留，作卡片描边距屏幕边的距离；
    // 卡片内容内边距归零。卡片默认 AppSpacing.lg(16dp) 的内缩会让整列比旧版
    // （match_parent + padding 16dp）窄一圈；归零后内容距屏幕边 16dp，与旧版等价。
    // 只覆盖布局槽位，配色仍走外层 setLegadoContent 提供的 M3 角色色。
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
                            title = { Text(text = stringResource(R.string.txt_toc_rule), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                            navigationIcon = {
                                                IconButton(onClick = onBackClick) {
                                                    Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                                                }
                                            },
                            actions = {
                                                IconButton(onClick = onAddClick) {
                                                    Icon(imageVector = Icons.Outlined.Add, contentDescription = stringResource(R.string.add))
                                                }
                                                Box {
                                                    IconButton(onClick = { menuExpanded = true }) {
                                                        Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more))
                                                    }
                                                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                                        DropdownMenuItem(text = { Text(text = stringResource(R.string.import_local)) }, onClick = {
                                                            menuExpanded = false
                                                            onImportLocalClick()
                                                        })
                                                        DropdownMenuItem(text = { Text(text = stringResource(R.string.import_on_line)) }, onClick = {
                                                            menuExpanded = false
                                                            onImportOnlineClick()
                                                        })
                                                        DropdownMenuItem(text = { Text(text = stringResource(R.string.import_by_qr_code)) }, onClick = {
                                                            menuExpanded = false
                                                            onImportQrClick()
                                                        })
                                                        DropdownMenuItem(text = { Text(text = stringResource(R.string.import_default_rule)) }, onClick = {
                                                            menuExpanded = false
                                                            onImportDefaultClick()
                                                        })
                                                        DropdownMenuItem(text = { Text(text = stringResource(R.string.content_query)) }, onClick = {
                                                            menuExpanded = false
                                                            onContentQueryClick()
                                                        })
                                                        DropdownMenuItem(text = { Text(text = stringResource(R.string.help)) }, onClick = {
                                                            menuExpanded = false
                                                            onHelpClick()
                                                        })
                                                    }
                                                }
                                            },
                        )
                    AppSearchBar(
                        query = query,
                        onQueryChange = onQueryChange,
                        hint = stringResource(R.string.txt_toc_rule_search),
                    )
                }
            },
            bottomBar = {
                TxtTocRuleSelectActionBar(
                    rules = rules,
                    selectedIds = selectedIds,
                    onSelectionChange = onSelectionChange,
                    onDeleteSelection = onDeleteSelection,
                    onEnableSelection = onEnableSelection,
                    onDisableSelection = onDisableSelection,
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
                                TxtTocRuleItem(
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

/** 一条规则：勾选框 + 名称 + 示例 + 启用开关 + 编辑 + 更多 */
@Composable
private fun TxtTocRuleItem(
    rule: TxtTocRuleRow,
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
            // 用默认列表卡片（左右外边距 + 内容内边距各 16dp）：
            // 抓手图标作为首个子元素需要有起手留白，归零内边距会让它贴到卡片边缘、
            // 比搜索框图标靠左一圈，视觉上错位。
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
            Column(modifier = Modifier.fillMaxWidth()) {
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
                if (!rule.example.isNullOrBlank()) {
                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                    Text(
                        text = rule.example,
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
        Switch(checked = rule.enable, onCheckedChange = onEnabledChange)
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

/**
 * 底部多选操作栏，走 shwidget 的 [io.legado.app.ui.shwidget.SelectActionBar]。
 */
@Composable
private fun TxtTocRuleSelectActionBar(
    rules: List<TxtTocRuleRow>,
    selectedIds: Set<Long>,
    onSelectionChange: (Set<Long>) -> Unit,
    onDeleteSelection: () -> Unit,
    onEnableSelection: () -> Unit,
    onDisableSelection: () -> Unit,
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
                    LinkedHashSet<Long>().apply {
                        rules.forEach { add(it.id) }
                    }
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
        DropdownMenuItem(text = { Text(text = stringResource(R.string.export_selection)) }, onClick = { onExportSelection() })
    }
}
