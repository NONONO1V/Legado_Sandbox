@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.rss.subscription
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Badge
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.lifecycleScope
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.RuleSub
import io.legado.app.ui.association.ImportBookSourceDialog
import io.legado.app.ui.association.ImportReplaceRuleDialog
import io.legado.app.ui.association.ImportRssSourceDialog
import androidx.compose.material3.ripple
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.widget.components.navigationBarBottomInset
import io.legado.app.utils.showDialogFragment
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material.icons.outlined.RssFeed
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.draw.clip

/**
 * 规则订阅（书源 / 订阅源 / 替换规则的导入地址）。
 *
 * 旧实现是 `BaseActivity` + `RecyclerView` + `RuleSubAdapter`，编辑弹窗还在 Activity 里用
 * 系统 `alert` 塞一份 `dialog_rule_sub_edit.xml`。Compose 侧只剩两层：
 * 本类管数据与导航，[RuleSubScreen] 管列表与拖拽，表单拆到 [RuleSubEditDialog]。
 *
 * 旧 Adapter 里的三件事都上移了：类型标签的取数组、拖拽交换 `customOrder`、
 * 长按「更多」里的删除。拖拽改成松手后按当前顺序整体重排（旧版是交换两条，
 * 两条 `customOrder` 相等时才整体重排一次），结果一致但少一次全表扫描。
 *
 * 列表元素不直接用 [RuleSub]：它重写了 `equals` 只比 `id`，Room 重发的新列表跟当前列表
 * 逐元素「相等」，状态更新就不触发重组（改名后行还是旧名字）。所以走 [RuleSubRow]，
 * 实体另存一份 [entityMap] 供增删改使用——与 `RssSourceActivity` 的 `sourceMap` 同一套路。
 */
class RuleSubActivity : BaseComposeActivity() {

    /** id → 实体。列表里只有展示字段，删除 / 编辑 / 排序都要拿到完整实体才能写库 */
    private val entityMap = hashMapOf<Long, RuleSub>()

    @Composable
    override fun ComposeContent() {
        var rows by remember { mutableStateOf(emptyList<RuleSubRow>()) }

        LaunchedEffect(Unit) {
            appDb.ruleSubDao.flowAll().catch {
                AppLog.put("规则订阅界面获取数据失败\n${it.localizedMessage}", it)
            }.flowOn(IO).conflate().collect { list ->
                entityMap.clear()
                list.forEach { entityMap[it.id] = it }
                rows = list.map { it.toRow() }
            }
        }

        RuleSubScreen(
            rows = rows,
            onItemClick = { row -> entityMap[row.id]?.let(::openSubscription) },
            // 传副本进去：弹窗里改的是副本，写入成功才落库，中途放弃不会污染 entityMap
            onEdit = { row -> entityMap[row.id]?.let { editSubscription(it.copy()) } },
            onDelete = { row -> entityMap[row.id]?.let(::delSubscription) },
            onReorder = ::reorder,
            onAddClick = ::addSubscription,
            onBackClick = { finish() },
        )
    }

    /** 点条目 = 导入这个地址。三种类型对应三个已 Compose 的导入弹窗，与旧版一致 */
    private fun openSubscription(ruleSub: RuleSub) {
        when (ruleSub.type) {
            0 -> showDialogFragment(
                ImportBookSourceDialog(ruleSub.url),
            )

            1 -> showDialogFragment(
                ImportRssSourceDialog(ruleSub.url),
            )

            2 -> showDialogFragment(
                ImportReplaceRuleDialog(ruleSub.url),
            )
        }
    }

    private fun editSubscription(ruleSub: RuleSub) {
        showDialogFragment(RuleSubEditDialog(ruleSub))
    }

    /**
     * 新增：`customOrder` 取现有最小值 + 1（`maxOrder` 这条查询名义叫 max，实际
     * `order by customOrder limit 0,1` 拿到的是最小的那条，旧版就这么传，这里没有改）。
     * 旧版在主线程同步读，这里挪到 IO。
     */
    private fun addSubscription() {
        lifecycleScope.launch {
            val order = withContext(IO) { appDb.ruleSubDao.maxOrder } + 1
            editSubscription(RuleSub(customOrder = order))
        }
    }

    /** 删除不弹确认框：旧版「更多 → 删除」也是直接删 */
    private fun delSubscription(ruleSub: RuleSub) {
        lifecycleScope.launch(IO) {
            appDb.ruleSubDao.delete(ruleSub)
        }
    }

    /** 拖拽松手后按新的可见顺序重排 `customOrder`（从 1 开始） */
    private fun reorder(ordered: List<RuleSubRow>) {
        lifecycleScope.launch(IO) {
            val changed = ArrayList<RuleSub>(ordered.size)
            ordered.forEachIndexed { index, row ->
                val entity = entityMap[row.id] ?: return@forEachIndexed
                val newOrder = index + 1
                if (entity.customOrder != newOrder) {
                    entity.customOrder = newOrder
                }
                changed += entity
            }
            if (changed.isNotEmpty()) {
                appDb.ruleSubDao.update(*changed.toTypedArray())
            }
        }
    }
}

/**
 * 列表行模型：**所有字段都参与 equals**（普通 data class）。
 *
 * 不能直接拿 [RuleSub] 当列表元素或行参数——它覆写了 `equals` 只比 `id`，见本页类注释。
 */
private data class RuleSubRow(
    val id: Long,
    val name: String,
    val url: String,
    val type: Int,
    val customOrder: Int,
    val autoUpdate: Boolean,
    val silentUpdate: Boolean,
    val updateInterval: Int,
)

private fun RuleSub.toRow() = RuleSubRow(
    id = id,
    name = name,
    url = url,
    type = type,
    customOrder = customOrder,
    autoUpdate = autoUpdate,
    silentUpdate = silentUpdate,
    updateInterval = updateInterval,
)

/**
 * 列表页：顶栏（返回 + 新增）+ 可拖拽排序的订阅条目。
 *
 * 拖拽沿用 `RssSourceScreen` 的口径：`localRows` 在拖动过程中本地移动，松手后再整体回调，
 * 避免每移动一格就写一次库。
 */
@Composable
private fun RuleSubScreen(
    rows: List<RuleSubRow>,
    onItemClick: (RuleSubRow) -> Unit,
    onEdit: (RuleSubRow) -> Unit,
    onDelete: (RuleSubRow) -> Unit,
    onReorder: (List<RuleSubRow>) -> Unit,
    onAddClick: () -> Unit,
    onBackClick: () -> Unit,
) {
    val lazyListState = rememberLazyListState()
    var localRows by remember(rows) { mutableStateOf(rows) }
    val reorderableState = rememberReorderableLazyListState(lazyListState) { from, to ->
        localRows = localRows.toMutableList().apply {
            if (isEmpty()) return@apply
            val fromIndex = from.index.coerceIn(0, lastIndex)
            val toIndex = to.index.coerceIn(0, lastIndex)
            if (fromIndex in indices && toIndex in indices) {
                add(toIndex, removeAt(fromIndex))
            }
        }
    }
    LaunchedEffect(reorderableState.isAnyItemDragging) {
        if (!reorderableState.isAnyItemDragging && localRows.map { it.id } != rows.map { it.id }) {
            onReorder(localRows)
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    title = { Text(text = stringResource(R.string.rule_subscription), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                    navigationIcon = {
                                IconButton(onClick = onBackClick) {
                                    Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                                }
                            },
                    actions = {
                                IconButton(onClick = onAddClick) {
                                    Icon(imageVector = Icons.Outlined.Add, contentDescription = stringResource(R.string.add))
                                }
                            },
                )
        },
    ) { paddingValues ->
        Box(
            modifier = Modifier.fillMaxSize().padding(paddingValues),
            // 空态列自身不带 fillMaxSize，靠外层 Box 摆到内容区正中
            contentAlignment = Alignment.Center,
        ) {
            if (rows.isEmpty()) {
                run {
                    val emptyModifier: Modifier = Modifier
                    val emptyIcon: (@Composable () -> Unit)? = {
                        Icon(imageVector = Icons.Outlined.RssFeed, contentDescription = null, modifier = Modifier.size(32.dp))
                    }
                    val emptyTitle: String? = stringResource(R.string.rule_sub_empty_title)
                    val emptyDescription: String? = stringResource(R.string.rule_sub_empty_msg)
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
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = navigationBarBottomInset),
                ) {
                    items(localRows, key = { it.id }) { row ->
                        ReorderableItem(reorderableState, key = row.id) { isDragging ->
                            RuleSubItem(
                                row = row,
                                onItemClick = { onItemClick(row) },
                                onEdit = { onEdit(row) },
                                onDelete = { onDelete(row) },
                                dragModifier = Modifier
                                    .zIndex(if (isDragging) 1f else 0f)
                                    .longPressDraggableHandle(),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 一条订阅：拖拽把手 + 名称 + 类型徽标 + 地址 + 编辑 + 更多（删除）。
 *
 * 尺寸对齐旧 `item_rule_sub.xml`：名称 16sp、类型与地址 12sp、右侧两个 36dp 图标。
 * 地址旧版是 `ellipsize="middle"`；Compose 的 `TextOverflow.MiddleEllipsis` 在低版本
 * 不保证可用，这里退回尾部省略（地址前缀比尾部更有辨识度，够用）。
 */
@Composable
private fun RuleSubItem(
    row: RuleSubRow,
    onItemClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    dragModifier: Modifier,
) {
    val typeLabels = stringArrayResource(R.array.rule_type)
    var menuExpanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // 两行内容（名称 + 徽标/地址）比单行条目需要更多上下留白，走 shListCard 的参数
            // 而不是在外面再补一层 padding，否则点击涟漪画不到卡片留白上
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs)
        .clip(MaterialTheme.shapes.small)
        .background(MaterialTheme.colorScheme.surfaceContainerLow)
        .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm)
            .clickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = onItemClick,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = Icons.Outlined.DragIndicator, contentDescription = null, modifier = dragModifier.size(AppIcons.sm), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.width(AppSpacing.sm))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = row.name,
                style = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontFamily = LocalAppFonts.current.body,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(AppSpacing.xs))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Badge(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ) {
                    Text(text = typeLabels.getOrElse(row.type) { typeLabels[0] })
                }
                Spacer(modifier = Modifier.width(AppSpacing.sm))
                Text(
                    text = row.url,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = LocalAppFonts.current.body,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        IconButton(onClick = onEdit) {
            Icon(imageVector = Icons.Outlined.Edit, contentDescription = stringResource(R.string.edit))
        }
        // 纯菜单：不独立成类，随条目组合释放（旧版是每次点击 new 一个 PopupMenu）
        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more_menu))
            }
            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, onClick = {
                        menuExpanded = false
                        onDelete()
                    }, colors = MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.error, leadingIconColor = MaterialTheme.colorScheme.error, trailingIconColor = MaterialTheme.colorScheme.error))
            }
        }
    }
}
