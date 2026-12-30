@file:OptIn(ExperimentalMaterial3Api::class)

package io.legado.app.ui.source
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.material3.FilterChip
import androidx.compose.ui.text.style.TextAlign
import io.legado.app.ui.theme.appRadius
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.DialogFragment
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.ui.book.source.manage.SourceContentSearchDialog
import io.legado.app.ui.book.toc.rule.TxtTocRuleContentSearchDialog
import io.legado.app.ui.dict.rule.DictRuleContentSearchDialog
import io.legado.app.ui.replace.ReplaceRuleContentSearchDialog
import io.legado.app.ui.rss.source.manage.RssSourceContentSearchDialog
import io.legado.app.ui.widget.components.M3ChoiceDialog
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ripple
import io.legado.app.ui.shwidget.ShHighlightBackground
import io.legado.app.ui.shwidget.highlightQuery
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.utils.getPrefString
import io.legado.app.utils.putPrefString
import io.legado.app.utils.sendToClip
import io.legado.app.utils.setLayout
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults

/**
 * 内容查询对话窗基类：在「一批源的所有规则字段」里搜关键词，命中后跳转到对应源的编辑界面。
 *
 * 六个子类（书源 / 订阅源 / TXT 目录 / 替换净化 / 字典 / 朗读引擎）只提供数据与导航，
 * 不碰任何 UI——所以本类从 `BaseDialogFragment + RecyclerView 双类型 Adapter` 换成
 * [BaseComposeDialogFragment] 后，**子类一行不用改**：抽象的
 * [loadSourceItems] / [performSearch] / [navigateToEdit] / [getTabNames] /
 * [exportSources] / [getDialogTitle] / [getSearchHint] 签名全部保留。
 *
 * 与旧实现的口径差异（都是 Compose 化带来的必然结果，不是需求变更）：
 *
 * - 工具栏换原生顶栏，`Toolbar` 的五个菜单项改走下拉菜单；
 * - 模式 / 范围 / 分类三行标签旧版是**代码 new 出来的 LinearLayout**（用
 *   `ConstraintLayout.LayoutParams` 插进 XML 已排好的位置），现在就是三个标签片行；
 * - 搜索历史旧版是往根布局里 `addView` 一块自绘面板，现在是与初始态同列的一张卡片，
 *   输入为空且有历史时出现；
 * - 结果行/分组头不再用 `SpannableString + BackgroundColorSpan`，改
 *   [highlightQuery]（`AnnotatedString`）；
 * - 预览弹窗、选源/选分组、切换查询类型三处提示弹窗统一为原生 `AlertDialog` /
 *   选择对话框。
 */
abstract class BaseContentSearchDialog : BaseComposeDialogFragment() {

    // ========== 子类实现 ==========

    /** 对话窗标题 */
    abstract fun getDialogTitle(): String

    /** 搜索输入框 hint */
    abstract fun getSearchHint(): String

    /** 加载所有源的可搜索字段，按 [allSources] 决定范围，结果经 callback 回填 */
    abstract fun loadSourceItems(allSources: Boolean, callback: (List<SourceFieldItem>) -> Unit)

    abstract suspend fun performSearch(
        query: String,
        allItems: List<SourceFieldItem>,
    ): List<SourceFieldItem>

    /** 点击「跳转」后导航到对应的源编辑界面 */
    abstract fun navigateToEdit(sourceUrl: String, tabKey: String? = null, fieldKey: String? = null)

    abstract fun getTabNames(): Map<String, String>

    abstract fun exportSources(sourceUrls: List<String>)

    open fun getContentSearchType(): ContentSearchType? = null

    /**
     * 搜索模式：`true` = 只搜规则字段，`false` = 搜源 JSON 全文。
     *
     * 由界面上的「模式」一行切换，子类在 [performSearch] 里读它决定检索范围——
     * 六个子类都依赖这个属性，名字与类型不能改。
     */
    protected var searchByRuleField by mutableStateOf(true)

    /** [loadSourceItems] 回填的全部可搜索字段 */
    private var sourceItems by mutableStateOf<List<SourceFieldItem>>(emptyList())

    /** 源字段是否已加载完（加载中是转圈态） */
    private var sourcesLoaded by mutableStateOf(false)

    /** 搜索历史：存在偏好里，key 按对话窗标题区分 */
    private var searchHistory by mutableStateOf<List<String>>(emptyList())

    /**
     * 最近一次检索结果。
     *
     * 放在类上而不是组合里：顶栏菜单的「复制源 URL / 导出源」要读它，而菜单回调不在
     * 组合作用域内；`mutableStateOf` 同时保证检索完成时列表会自动重组。
     */
    private var lastResults by mutableStateOf<List<SourceFieldItem>>(emptyList())

    override fun onStart() {
        super.onStart()
        // 满宽 + 0.9 屏高，对应旧 setLayout(MATCH_PARENT, 0.9f)
        setLayout(ViewGroup.LayoutParams.MATCH_PARENT, 0.9f)
    }

    @Composable
    override fun ComposeDialogContent() {
        val title = remember { getDialogTitle() }
        val hint = remember { getSearchHint() }
        val tabNames = remember { getTabNames() }
        val currentType = getContentSearchType()

        var query by rememberSaveable { mutableStateOf("") }
        var allSources by remember { mutableStateOf(true) }
        var scopeMode by remember { mutableStateOf(SearchScopeMode.ALL) }
        var singleSourceUrl by remember { mutableStateOf<String?>(null) }
        var selectedGroup by remember { mutableStateOf<String?>(null) }
        var selectedTab by remember { mutableStateOf(ALL_TAB) }
        var expanded by remember { mutableStateOf<Set<String>>(emptySet()) }

        /** 已经出过结果的关键词：防抖窗口里还没搜完时，别急着报「没有匹配」 */
        var resultKey by remember { mutableStateOf("") }

        var menuExpanded by remember { mutableStateOf(false) }
        var previewItem by remember { mutableStateOf<SourceFieldItem?>(null) }
        var pickerMode by remember { mutableStateOf<SearchScopeMode?>(null) }
        var typeSwitcherVisible by remember { mutableStateOf(false) }

        // 范围切到「所有源 / 仅启用」时重新拉一遍字段；单个源与分组只在本地过滤，不重拉
        LaunchedEffect(allSources) {
            sourcesLoaded = false
            loadSourceItems(allSources) { items ->
                // 回调可能来自数据库线程：挪回主线程再写 Compose 状态
                view?.post {
                    sourceItems = items
                    sourcesLoaded = true
                }
            }
        }

        LaunchedEffect(Unit) {
            searchHistory = readSearchHistory()
        }

        // 防抖 + 检索：query / 模式 / 范围 / 分类任一变化都重搜，旧组合自然作废
        LaunchedEffect(
            query,
            searchByRuleField,
            scopeMode,
            singleSourceUrl,
            selectedGroup,
            selectedTab,
            sourcesLoaded,
        ) {
            val keyword = query.trim()
            if (keyword.isEmpty() || !sourcesLoaded) {
                lastResults = emptyList()
                resultKey = ""
                return@LaunchedEffect
            }
            delay(DEBOUNCE_DELAY)
            val scoped = filterByScope(
                items = sourceItems,
                mode = scopeMode,
                sourceUrl = singleSourceUrl,
                group = selectedGroup,
            ).let { items ->
                if (selectedTab == ALL_TAB) items else items.filter { it.tabKey == selectedTab }
            }
            val found = withContext(Dispatchers.Default) {
                performSearch(keyword, scoped)
            }
            lastResults = found
            resultKey = keyword
            // 出结果后默认全展开，和旧实现一致
            expanded = found.map { it.sourceName }.toSet()
        }

        val grouped = remember(lastResults) { lastResults.groupBy { it.sourceName } }
        val rows = remember(grouped, expanded) {
            buildList {
                grouped.forEach { (sourceName, fieldItems) ->
                    add(ContentSearchRow.Header(sourceName, fieldItems.size))
                    if (sourceName in expanded) {
                        fieldItems.forEach { add(ContentSearchRow.Field(it)) }
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            TopAppBar(
                title = { Text(text = title, style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = { dismissAllowingStateLoss() }) {
                        Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.close))
                    }
                },
                actions = {
                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more))
                        }
                        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                            DropdownMenuItem(onClick = { expanded = grouped.keys.toSet() }, text = { Text(text = stringResource(R.string.expand_all)) })
                            DropdownMenuItem(onClick = { expanded = emptySet() }, text = { Text(text = stringResource(R.string.collapse_all)) })
                            DropdownMenuItem(onClick = { copyMatchedSourceUrls() }, enabled = lastResults.isNotEmpty(), text = { Text(text = stringResource(R.string.copy_matched_source_urls)) })
                            DropdownMenuItem(onClick = { exportMatchedSources() }, enabled = lastResults.isNotEmpty(), text = { Text(text = stringResource(R.string.export_matched_sources)) })
                            DropdownMenuItem(onClick = { typeSwitcherVisible = true }, text = { Text(text = stringResource(R.string.switch_rule)) })
                        }
                    }
                },
            )
            OutlinedTextField(
                value = query,
                // 键盘上的「搜索」键：把关键词记进历史（旧版就是只在这一步落历史）
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = AppSpacing.md,
                        end = AppSpacing.md,
                        top = AppSpacing.xs,
                        bottom = AppSpacing.xs,
                    ),
                keyboardActions = KeyboardActions(
                    onSearch = { recordSearchHistory(query) },
                ),
                leadingIcon = {
                    Icon(imageVector = Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                },
                trailingIcon = {
                    // 槽位恒定，只在有输入时画清除按钮，避免输入框宽度跳动
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.close), modifier = Modifier.size(14.dp))
                        }
                    }
                },
                placeholder = { Text(text = hint) },
            )

            FilterRow(label = stringResource(R.string.content_search_mode)) {
                FilterChip(
                    selected = searchByRuleField,
                    onClick = { searchByRuleField = true },
                    border = null,
                    label = { Text(text = stringResource(R.string.content_search_mode_rule_field), style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                )
                FilterChip(
                    selected = !searchByRuleField,
                    onClick = { searchByRuleField = false },
                    border = null,
                    label = { Text(text = stringResource(R.string.content_search_mode_json), style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                )
            }

            val singleName = singleSourceUrl?.let { url ->
                sourceItems.firstOrNull { it.sourceUrl == url }?.sourceName
            }
            FilterRow(label = stringResource(R.string.content_search_scope)) {
                FilterChip(
                    selected = scopeMode == SearchScopeMode.ALL,
                    onClick = {
                        scopeMode = SearchScopeMode.ALL
                        allSources = true
                        singleSourceUrl = null
                        selectedGroup = null
                    },
                    border = null,
                    label = { Text(text = stringResource(R.string.content_search_scope_all), style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                )
                FilterChip(
                    selected = scopeMode == SearchScopeMode.ENABLED,
                    onClick = {
                        scopeMode = SearchScopeMode.ENABLED
                        allSources = false
                        singleSourceUrl = null
                        selectedGroup = null
                    },
                    border = null,
                    label = { Text(text = stringResource(R.string.content_search_scope_enabled), style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                )
                FilterChip(
                    selected = scopeMode == SearchScopeMode.SINGLE_SOURCE,
                    onClick = {
                        val options = sourceItems
                            .distinctBy { it.sourceUrl }
                            .sortedBy { it.sourceName }
                            .map { ScopeOption(it.sourceName, it.sourceUrl) }
                        if (options.isEmpty()) {
                            requireContext().toastOnUi(R.string.content_search_no_source)
                        } else {
                            pickerMode = SearchScopeMode.SINGLE_SOURCE
                        }
                    },
                    border = null,
                    label = {
                        Text(
                            text = singleName?.let {
                                stringResource(R.string.content_search_scope_single_named, it)
                            } ?: stringResource(R.string.content_search_scope_single),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                        )
                    },
                )
                FilterChip(
                    selected = scopeMode == SearchScopeMode.GROUP,
                    onClick = {
                        val hasGroup = sourceItems.any { !it.sourceGroup.isNullOrBlank() }
                        if (!hasGroup) {
                            requireContext().toastOnUi(R.string.content_search_no_group)
                        } else {
                            pickerMode = SearchScopeMode.GROUP
                        }
                    },
                    border = null,
                    label = {
                        Text(
                            text = selectedGroup?.let {
                                stringResource(R.string.content_search_scope_group_named, it)
                            } ?: stringResource(R.string.content_search_scope_group),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                        )
                    },
                )
            }

            if (tabNames.isNotEmpty()) {
                FilterRow(label = stringResource(R.string.content_search_tab)) {
                    FilterChip(
                        selected = selectedTab == ALL_TAB,
                        onClick = { selectedTab = ALL_TAB },
                        border = null,
                        label = { Text(text = stringResource(R.string.content_search_tab_all), style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                    )
                    tabNames.forEach { (tabKey, tabName) ->
                        FilterChip(
                            selected = selectedTab == tabKey,
                            onClick = { selectedTab = tabKey },
                            border = null,
                            label = { Text(text = tabName, style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                        )
                    }
                }
            }

            if (searchHistory.isNotEmpty()) {
                HistoryCard(
                    history = searchHistory,
                    onPick = { query = it },
                    onDelete = { item ->
                        val next = searchHistory - item
                        searchHistory = next
                        writeSearchHistory(next)
                    },
                    onClear = {
                        searchHistory = emptyList()
                        writeSearchHistory(emptyList())
                    },
                )
            }

            when {
                // 源字段还没加载完：转圈，不显示「没有匹配」
                !sourcesLoaded -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }

                query.isBlank() -> EmptyHint(
                    title = stringResource(R.string.content_search_initial_title),
                    desc = stringResource(R.string.content_search_initial_desc),
                    icon = Icons.Outlined.Search,
                    modifier = Modifier.weight(1f),
                )

                // 防抖窗口里还没搜完：留白，不要闪一下空态
                rows.isEmpty() && resultKey != query.trim() -> Spacer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                )

                rows.isEmpty() -> EmptyHint(
                    title = stringResource(R.string.search_empty_title),
                    desc = stringResource(R.string.search_empty_desc),
                    icon = Icons.Outlined.SearchOff,
                    modifier = Modifier.weight(1f),
                )

                else -> LazyColumn(modifier = Modifier.weight(1f)) {
                    item(key = "count") {
                        Text(
                            text = stringResource(
                                R.string.content_search_count,
                                grouped.size,
                                lastResults.size,
                            ),
                            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                            modifier = Modifier.padding(
                                // 与列表项的行内边距对齐
                                start = AppSpacing.lg,
                                end = AppSpacing.lg,
                                top = AppSpacing.xs,
                                bottom = AppSpacing.xs,
                            ),
                        )
                    }
                    items(rows, key = { row ->
                        when (row) {
                            is ContentSearchRow.Header -> "header:${row.sourceName}"
                            is ContentSearchRow.Field -> "field:${row.item.sourceUrl}:${row.item.fieldKey}"
                        }
                    }) { row ->
                        when (row) {
                            is ContentSearchRow.Header -> GroupHeader(
                                header = row,
                                expanded = row.sourceName in expanded,
                                onClick = {
                                    expanded = if (row.sourceName in expanded) {
                                        expanded - row.sourceName
                                    } else {
                                        expanded + row.sourceName
                                    }
                                },
                            )

                            is ContentSearchRow.Field -> ResultRow(
                                item = row.item,
                                searchTerm = resultKey,
                                onClick = { previewItem = row.item },
                            )
                        }
                    }
                }
            }
        }

        previewItem?.let { item ->
            SourceFieldPreviewDialog(
                item = item,
                searchTerm = resultKey,
                onDismiss = { previewItem = null },
                onCopy = { requireContext().sendToClip(item.fullValue) },
                onNavigate = {
                    previewItem = null
                    dismissAllowingStateLoss()
                    navigateToEdit(item.sourceUrl, item.tabKey, item.fieldKey)
                },
            )
        }

        pickerMode?.let { mode ->
            val options = if (mode == SearchScopeMode.GROUP) {
                sourceItems
                    .mapNotNull { it.sourceGroup?.takeIf(String::isNotBlank) }
                    .distinct()
                    .sorted()
                    .map { ScopeOption(it, it) }
            } else {
                sourceItems
                    .distinctBy { it.sourceUrl }
                    .sortedBy { it.sourceName }
                    .map { ScopeOption(it.sourceName, it.sourceUrl) }
            }
            ScopePickerDialog(
                title = if (mode == SearchScopeMode.GROUP) {
                    stringResource(R.string.content_search_scope_group)
                } else {
                    stringResource(R.string.content_search_scope_single)
                },
                options = options,
                onDismiss = { pickerMode = null },
                onPick = { option ->
                    if (mode == SearchScopeMode.GROUP) {
                        selectedGroup = option.value
                        singleSourceUrl = null
                    } else {
                        singleSourceUrl = option.value
                        selectedGroup = null
                    }
                    scopeMode = mode
                    pickerMode = null
                },
            )
        }

        if (typeSwitcherVisible && currentType != null) {
            M3ChoiceDialog(
                title = stringResource(R.string.switch_rule),
                options = ContentSearchType.entries.map { it.title },
                selectedIndex = ContentSearchType.entries.indexOf(currentType),
                onSelect = { index ->
                    typeSwitcherVisible = false
                    val target = ContentSearchType.entries[index]
                    if (target != currentType) {
                        val fragmentManager = parentFragmentManager
                        dismissAllowingStateLoss()
                        target.createDialog().show(fragmentManager, target.tag)
                    }
                },
                onDismissRequest = { typeSwitcherVisible = false },
            )
        }
    }

    // ========== 历史 ==========

    private fun historyKey(): String = "content_search_history_${getDialogTitle()}"

    private fun readSearchHistory(): List<String> {
        val json = getPrefString(historyKey(), "")
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(json)
            (0 until arr.length()).map { arr.getString(it) }
        }.getOrDefault(emptyList())
    }

    /** 把关键词插到历史最前面（去重、截断到上限），与旧实现一致 */
    private fun recordSearchHistory(query: String) {
        val keyword = query.trim()
        if (keyword.isEmpty()) return
        val next = (listOf(keyword) + searchHistory.filter { it != keyword })
            .take(MAX_HISTORY_SIZE)
        searchHistory = next
        writeSearchHistory(next)
    }

    private fun writeSearchHistory(history: List<String>) {
        val arr = org.json.JSONArray()
        history.forEach { arr.put(it) }
        putPrefString(historyKey(), arr.toString())
    }

    // ========== 动作 ==========

    private fun copyMatchedSourceUrls() {
        val urls = lastResults.map { it.sourceUrl }.distinct()
        if (urls.isEmpty()) return
        requireContext().sendToClip(urls.joinToString("\n"))
    }

    private fun exportMatchedSources() {
        val urls = lastResults.map { it.sourceUrl }.distinct()
        if (urls.isEmpty()) return
        exportSources(urls)
    }

    companion object {
        /** 输入防抖：连续输入时只在停顿后搜一次，与旧实现一致 */
        private const val DEBOUNCE_DELAY = 300L

        /** 分类筛选里「全部」的哨兵值 */
        private const val ALL_TAB = "__ALL__"

        /** 搜索历史上限 */
        private const val MAX_HISTORY_SIZE = 10
    }
}

private enum class SearchScopeMode {
    ALL,
    ENABLED,
    SINGLE_SOURCE,
    GROUP,
}

private data class ScopeOption(
    val label: String,
    val value: String,
)

/**
 * 结果列表的扁平结构（分组头 + 其下的命中行），便于 LazyColumn 复用。
 *
 * 不给 LazyColumn 传 key：同一字段里同一段文本可能命中多次，拼出来的 key 会重复，
 * 而重复 key 会直接崩；默认的位置 key 在这里足够用。
 */
private sealed interface ContentSearchRow {
    data class Header(val sourceName: String, val matchCount: Int) : ContentSearchRow

    data class Field(val item: SourceFieldItem) : ContentSearchRow
}

/** 一行筛选标签 + 若干 Chip，横向可滚（分类多的源一屏放不下） */
@Composable
private fun FilterRow(
    label: String,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
        Spacer(modifier = Modifier.width(AppSpacing.xs))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/** 搜索历史卡片：一行历史一条，右侧删，右上角清空 */
@Composable
private fun HistoryCard(
    history: List<String>,
    onPick: (String) -> Unit,
    onDelete: (String) -> Unit,
    onClear: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.xxs)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(vertical = AppSpacing.xxs),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = AppSpacing.md, end = AppSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.content_search_history),
                style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onClear, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.clear)) }
        }
        history.forEach { item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPick(item) }
                    .padding(
                        start = AppSpacing.md,
                        end = AppSpacing.xs,
                        top = AppSpacing.xs,
                        bottom = AppSpacing.xs,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = item,
                    style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { onDelete(item) }) {
                    Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.delete), modifier = Modifier.size(14.dp))
                }
            }
        }
    }
}

/** 分组头：源名 + 命中数 + 展开箭头，走标准列表行 */
@Composable
private fun GroupHeader(
    header: ContentSearchRow.Header,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    ListItem(
        headlineContent = {
            Text(
                text = header.sourceName,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = (stringResource(R.string.content_search_match_count, header.matchCount))?.takeIf { it.isNotBlank() }?.let { sub ->
            {
                Text(
                    text = sub,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        leadingContent = {
            Icon(imageVector = Icons.Outlined.Folder, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
        },
        trailingContent = {
            Icon(imageVector = Icons.Outlined.ExpandMore, contentDescription = null, modifier = Modifier.rotate(if (expanded) 180f else 0f).size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(interactionSource = null, indication = ripple(color = MaterialTheme.colorScheme.onSurface), onClick = onClick),
    )
}

/** 单条命中：字段名（小字加粗）+ 带上下文的片段（命中词高亮，等宽、最多三行） */
@Composable
private fun ResultRow(
    item: SourceFieldItem,
    searchTerm: String,
    onClick: () -> Unit,
) {
    val fonts = LocalAppFonts.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(appRadius()))
            .clickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = onClick,
            )
            // 与列表项的行内边距对齐
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(imageVector = Icons.Outlined.Code, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.width(AppSpacing.xs))
            Text(
                text = "[${item.tabName}] ${item.fieldName}",
                style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface).copy(fontWeight = FontWeight.SemiBold),
            )
        }
        Text(
            text = highlightQuery(item.value, searchTerm),
            style = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = fonts.mono,
            ),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = AppSpacing.xxs),
        )
    }
}

/** 初始态 / 空态：标题 + 说明，居中 */
@Composable
private fun EmptyHint(
    title: String,
    desc: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    run {
        val emptyModifier: Modifier = modifier.fillMaxSize()
        val emptyIcon: (@Composable () -> Unit)? = {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(32.dp))
        }
        val emptyTitle: String? = title
        val emptyDescription: String? = desc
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
}

/**
 * 字段全文预览：等宽字体 + 命中词底色 + 规则语法（`@css:` / `@get:` / `{{ }}` 等）上强调色，
 * 打开后滚到第一处命中。
 */
@Composable
private fun SourceFieldPreviewDialog(
    item: SourceFieldItem,
    searchTerm: String,
    onDismiss: () -> Unit,
    onCopy: () -> Unit,
    onNavigate: () -> Unit,
) {
    val fonts = LocalAppFonts.current
    val accentColor = MaterialTheme.colorScheme.primary
    val text = remember(item, searchTerm, accentColor) {
        highlightRuleSyntax(item.fullValue, searchTerm, accentColor)
    }
    val scrollState = rememberScrollState()
    var scrollTarget by remember(item) { mutableStateOf(-1) }
    LaunchedEffect(scrollTarget) {
        if (scrollTarget >= 0) scrollState.scrollTo(scrollTarget)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = "${item.sourceName} · ${item.tabName} · ${item.fieldName}", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
        },
        text = {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontFamily = fonts.mono,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(scrollState),
                onTextLayout = { layout ->
                    if (scrollTarget < 0 && searchTerm.isNotBlank()) {
                        val hit = text.text.indexOf(searchTerm, ignoreCase = true)
                        if (hit >= 0) {
                            // getLineTop 返回 Float，ScrollState 要的是像素 Int
                            scrollTarget = layout.getLineTop(layout.getLineForOffset(hit)).toInt()
                        }
                    }
                },
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.confirm)) }
        },
    )
}

/** 选源 / 选分组：带关键词过滤的列表弹窗（旧版是 `AlertDialog` + `EditText` + `ListView`） */
@Composable
private fun ScopePickerDialog(
    title: String,
    options: List<ScopeOption>,
    onDismiss: () -> Unit,
    onPick: (ScopeOption) -> Unit,
) {
    var keyword by remember { mutableStateOf("") }
    val filtered = remember(options, keyword) {
        val key = keyword.trim()
        if (key.isEmpty()) {
            options
        } else {
            options.filter {
                it.label.contains(key, ignoreCase = true) ||
                    it.value.contains(key, ignoreCase = true)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
        },
        text = {
            Column {
                OutlinedTextField(
                    value = keyword,
                    onValueChange = { keyword = it },
                    modifier = Modifier.fillMaxWidth(),
                    leadingIcon = {
                        Icon(imageVector = Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    placeholder = { Text(text = stringResource(R.string.content_search_pick_hint)) },
                )
                Spacer(modifier = Modifier.height(AppSpacing.sm))
                if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 96.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.content_search_no_match),
                            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                        )
                    }
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                        items(items = filtered, key = { it.value }) { option ->
                            ListItem(
                                headlineContent = {
                                    Text(
                                        text = option.label,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(interactionSource = null, indication = ripple(color = MaterialTheme.colorScheme.onSurface), onClick = { onPick(option) }),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.cancel)) }
        },
    )
}

/**
 * 命中词底色 + 规则语法上色。
 *
 * 规则语法指的是一组固定前缀（`@css:` / `@get:` / `@json:` / `@xpath:` / `@js:` / `@put:` /
 * `@xhtml:`）与 JS 插值定界符 `{{` `}}`；旧实现用 `SpannableString` 逐个 `setSpan`，
 * 这里合成一个 `AnnotatedString`。
 */
private fun highlightRuleSyntax(text: String, searchTerm: String, accent: Color): AnnotatedString = buildAnnotatedString {
    append(text)
    if (searchTerm.isNotBlank()) {
        var cursor = 0
        while (true) {
            val hit = text.indexOf(searchTerm, cursor, ignoreCase = true)
            if (hit < 0) break
            addStyle(
                SpanStyle(background = ShHighlightBackground, fontWeight = FontWeight.SemiBold),
                hit,
                hit + searchTerm.length,
            )
            cursor = hit + searchTerm.length
        }
    }
    RULE_SYNTAX_TOKENS.forEach { token ->
        var cursor = 0
        while (true) {
            val hit = text.indexOf(token, cursor, ignoreCase = true)
            if (hit < 0) break
            addStyle(SpanStyle(color = accent), hit, hit + token.length)
            cursor = hit + token.length
        }
    }
}

/** 预览里单独上色的规则语法片段 */
private val RULE_SYNTAX_TOKENS = listOf(
    "@css:", "@get:", "@json:", "@xpath:", "@js:", "@put:", "@xhtml:", "{{", "}}",
)

/**
 * 按范围过滤；分组与单源都是在已加载字段上本地过滤，不重新拉数据。
 */
private fun filterByScope(
    items: List<SourceFieldItem>,
    mode: SearchScopeMode,
    sourceUrl: String?,
    group: String?,
): List<SourceFieldItem> = when (mode) {
    SearchScopeMode.SINGLE_SOURCE -> {
        val url = sourceUrl ?: return items
        items.filter { it.sourceUrl == url }
    }

    SearchScopeMode.GROUP -> {
        val name = group ?: return items
        items.filter { it.sourceGroup == name }
    }

    else -> items
}

enum class ContentSearchType(
    val title: String,
    val tag: String,
    private val dialogFactory: () -> BaseContentSearchDialog,
) {
    BOOK_SOURCE("书源内容查询", "SourceContentSearchDialog", { SourceContentSearchDialog() }),
    RSS_SOURCE("订阅源内容查询", "RssSourceContentSearchDialog", { RssSourceContentSearchDialog() }),
    TXT_TOC_RULE("TXT目录规则内容查询", "TxtTocRuleContentSearchDialog", { TxtTocRuleContentSearchDialog() }),
    REPLACE_RULE("替换净化规则内容查询", "ReplaceRuleContentSearchDialog", { ReplaceRuleContentSearchDialog() }),
    DICT_RULE("字典规则内容查询", "DictRuleContentSearchDialog", { DictRuleContentSearchDialog() }),
    ;

    fun createDialog(): DialogFragment = dialogFactory()
}

/**
 * 可搜索的源字段条目。
 * @param value     显示文本（可含上下文截断），用于列表展示和高亮
 * @param fullValue 完整字段文本，用于预览弹窗
 */
data class SourceFieldItem(
    val sourceName: String,
    val sourceUrl: String,
    val tabKey: String,
    val tabName: String,
    val fieldKey: String,
    val fieldName: String,
    val value: String,
    val fullValue: String = value,
    val sourceGroup: String? = null,
)
