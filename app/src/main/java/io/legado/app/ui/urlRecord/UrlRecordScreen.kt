@file:OptIn(ExperimentalMaterial3Api::class)
/**
 * URL访问记录界面 - Jetpack Compose实现
 *
 * 功能特性：
 * 1. 多条件筛选：域名、来源、方法、状态
 * 2. 日期分组显示：今天、昨天、本周、更早
 * 3. 详情对话框：显示完整请求/响应信息
 * 4. 相对时间显示：如几分钟前
 * 5. 标签片显示当前筛选条件
 */
package io.legado.app.ui.urlRecord
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.ExperimentalMaterial3Api

// ==================== 导入部分 ====================
// 动画相关
import androidx.compose.animation.AnimatedVisibility

// 基础布局和交互
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll

// 原生组件
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Scaffold
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ripple
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.theme.pageInfoColor
import io.legado.app.ui.theme.pageSpecialColor
import io.legado.app.ui.theme.pageSuccessColor
import io.legado.app.ui.theme.pageWarningColor
import io.legado.app.ui.theme.iconTintForeground

// Compose核心
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope

// UI相关工具
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.content.res.Resources
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.legado.app.R
import io.legado.app.data.entities.UrlRecord
import io.legado.app.ui.widget.components.AppSearchBar
import io.legado.app.ui.widget.components.navigationBarBottomInset
import io.legado.app.ui.shwidget.ConfirmDialog
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.FormatClear
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ToggleOff
import androidx.compose.material.icons.outlined.ToggleOn
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults

@Composable
fun UrlRecordScreen(
    viewModel: UrlRecordViewModel = viewModel(),
    onBackClick: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val domains by viewModel.domains.collectAsStateWithLifecycle()
    val sourceNames by viewModel.sourceNames.collectAsStateWithLifecycle()
    val methods by viewModel.methods.collectAsStateWithLifecycle()
    val recordCount by viewModel.recordCount.collectAsStateWithLifecycle()
    val isRecordEnabled by viewModel.isRecordEnabled.collectAsStateWithLifecycle()

    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showFilterPanel by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf<Int?>(null) }
    var showMenu by remember { mutableStateOf(false) }
    var selectedRecord by remember { mutableStateOf<UrlRecord?>(null) }

    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    LaunchedEffect(searchQuery) {
        viewModel.setSearchQuery(searchQuery.ifBlank { null })
    }

    if (showClearDialog != null) {
        val days = showClearDialog!!
        ConfirmDialog(
            title = if (days == 0) {
                stringResource(R.string.clear_all_records)
            } else {
                stringResource(R.string.url_record_clear_old_days, days)
            },
            text = if (days == 0) {
                stringResource(R.string.url_record_clear_all_message)
            } else {
                stringResource(R.string.url_record_clear_old_message, days)
            },
            confirmText = stringResource(R.string.confirm),
            destructive = true,
            onConfirm = {
                coroutineScope.launch {
                    if (days == 0) {
                        viewModel.clearAll()
                    } else {
                        viewModel.deleteOldRecords(days)
                    }
                }
                showClearDialog = null
            },
            onDismissRequest = { showClearDialog = null },
        )
    }

    selectedRecord?.let { record ->
        RecordDetailDialog(
            record = record,
            onDismiss = { selectedRecord = null },
        )
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    title = { Column {
                                Text(text = stringResource(R.string.url_record), style = MaterialTheme.typography.titleLarge, maxLines = 1)
                                Text(text = if (recordCount > 0) stringResource(R.string.url_record_count, recordCount) else "", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            } },
                    navigationIcon = {
                        IconButton(onClick = onBackClick) {
                            Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                        }
                    },
                    actions = {
                                IconButton(onClick = { showSearch = !showSearch }) {
                                    Icon(imageVector = Icons.Outlined.Search, contentDescription = stringResource(R.string.search))
                                }
                                IconButton(onClick = { showFilterPanel = !showFilterPanel }) {
                                    val hasFilters = viewModel.hasActiveFilters()
                                    Box {
                                        Icon(imageVector = Icons.Outlined.FilterList, contentDescription = stringResource(R.string.filter))
                                        // 有筛选条件时在图标右上角画一个主色小圆点（取代 M3 Badge），
                                        // 与书源管理页的发现状态点同款：8dp 圆
                                        if (hasFilters) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .size(AppDimens.statusDotSize)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.primary),
                                            )
                                        }
                                    }
                                }
                                Box {
                                    IconButton(onClick = { showMenu = true }) {
                                        Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more))
                                    }
                                    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                        DropdownMenuItem(text = { Text(stringResource(R.string.url_record_enable)) }, leadingIcon = { Checkbox(checked = isRecordEnabled, onCheckedChange = null) }, onClick = {
                                                val newEnabled = !isRecordEnabled
                                                viewModel.setRecordUrl(newEnabled)
                                                Toast.makeText(
                                                    context,
                                                    context.getString(
                                                        if (newEnabled) R.string.url_record_enabled
                                                        else R.string.url_record_disabled,
                                                    ),
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                            })
                                        HorizontalDivider()
                                        DropdownMenuItem(text = { Text(stringResource(R.string.clear_old_7_days)) }, leadingIcon = { Icon(imageVector = Icons.Outlined.FormatClear, contentDescription = null, tint = iconTintForeground()) }, onClick = { showClearDialog = 7 })
                                        DropdownMenuItem(text = { Text(stringResource(R.string.clear_old_30_days)) }, leadingIcon = { Icon(imageVector = Icons.Outlined.FormatClear, contentDescription = null, tint = iconTintForeground()) }, onClick = { showClearDialog = 30 })
                                        DropdownMenuItem(text = { Text(stringResource(R.string.clear_all_records)) }, leadingIcon = { Icon(imageVector = Icons.Outlined.Delete, contentDescription = null, tint = iconTintForeground()) }, onClick = { showClearDialog = 0 })
                                    }
                                }
                            },
                )
        },
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
        ) {
            AnimatedVisibility(visible = showSearch) {
                // 搜索框统一走 AppSearchBar：底色/描边/圆角跟随主题的搜索框槽位，
                // 与回收站 / 存储管理 / 文件管理同口径（原来这页是唯一自拼输入框的）
                AppSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    hint = stringResource(R.string.search_url_record_hint),
                )
            }

            AnimatedVisibility(visible = showFilterPanel) {
                FilterPanel(
                    viewModel = viewModel,
                    domains = domains,
                    sourceNames = sourceNames,
                    methods = methods,
                )
            }

            ActiveFilterChips(viewModel = viewModel)

            when (val state = uiState) {
                is UrlRecordUIState.Loading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }
                is UrlRecordUIState.Empty -> {
                    run {
                        val emptyModifier: Modifier = Modifier.fillMaxSize()
                        val emptyIcon: (@Composable () -> Unit)? = {
                            Icon(imageVector = Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(AppDimens.emptyStateIconSize), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        val emptyTitle: String? = stringResource(R.string.url_record_empty)
                        val emptyDescription: String? = stringResource(R.string.url_record_empty_hint)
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
                is UrlRecordUIState.Error -> {
                    run {
                        val emptyModifier: Modifier = Modifier.fillMaxSize()
                        val emptyIcon: (@Composable () -> Unit)? = {
                            Icon(imageVector = Icons.Outlined.ErrorOutline, contentDescription = null, modifier = Modifier.size(AppDimens.emptyStateIconSize), tint = MaterialTheme.colorScheme.error)
                        }
                        val emptyTitle: String? = state.message
                        val emptyDescription: String? = null
                        val emptyTitleColor: Color? = MaterialTheme.colorScheme.error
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
                is UrlRecordUIState.Success -> {
                    val resources = context.resources
                    val groupedRecords = remember(state.records, resources) {
                        groupRecordsByDate(state.records, resources)
                    }
                    GroupedRecordList(
                        groupedRecords = groupedRecords,
                        onRecordClick = { selectedRecord = it },
                    )
                }
            }
        }
    }
}

/**
 * 按日期分组记录
 *
 * 分组标题是资源文案，由 [res] 按当前 locale 取，避免在纯函数里硬编码中文。
 */
private fun groupRecordsByDate(records: List<UrlRecord>, res: Resources): Map<String, List<UrlRecord>> {
    val calendar = Calendar.getInstance()
    calendar.set(Calendar.HOUR_OF_DAY, 0)
    calendar.set(Calendar.MINUTE, 0)
    calendar.set(Calendar.SECOND, 0)
    calendar.set(Calendar.MILLISECOND, 0)
    val todayStart = calendar.timeInMillis

    calendar.add(Calendar.DAY_OF_YEAR, -1)
    val yesterdayStart = calendar.timeInMillis

    calendar.add(Calendar.DAY_OF_YEAR, -5)
    val weekStart = calendar.timeInMillis

    val today = res.getString(R.string.url_record_group_today)
    val yesterday = res.getString(R.string.url_record_group_yesterday)
    val thisWeek = res.getString(R.string.url_record_group_week)
    val datePattern = res.getString(R.string.url_record_date_pattern)
    return records.groupBy { record ->
        when {
            record.timestamp >= todayStart -> today
            record.timestamp >= yesterdayStart -> yesterday
            record.timestamp >= weekStart -> thisWeek
            else -> SimpleDateFormat(datePattern, Locale.getDefault()).format(Date(record.timestamp))
        }
    }
}

/**
 * 计算相对时间
 */
private fun getRelativeTime(timestamp: Long, res: Resources): String {
    val now = System.currentTimeMillis()
    val diff = now - timestamp

    return when {
        diff < 60_000 -> res.getString(R.string.url_record_just_now)
        diff < 3_600_000 -> res.getString(R.string.url_record_minutes_ago, diff / 60_000)
        diff < 86_400_000 -> res.getString(R.string.url_record_hours_ago, diff / 3_600_000)
        diff < 604_800_000 -> res.getString(R.string.url_record_days_ago, diff / 86_400_000)
        else -> SimpleDateFormat(
            res.getString(R.string.url_record_time_pattern),
            Locale.getDefault(),
        ).format(Date(timestamp))
    }
}

/**
 * 筛选面板
 */
@Composable
private fun FilterPanel(
    viewModel: UrlRecordViewModel,
    domains: List<String>,
    sourceNames: List<String>,
    methods: List<String>,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
    ) {
        Column(
            modifier = Modifier.padding(AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            if (domains.isNotEmpty()) {
                FilterSection(
                    title = stringResource(R.string.domain),
                    items = domains,
                    selectedItem = viewModel.currentDomain,
                    onSelect = { viewModel.filterByDomain(it) },
                )
            }

            if (sourceNames.isNotEmpty()) {
                FilterSection(
                    title = stringResource(R.string.url_record_source_label),
                    items = sourceNames,
                    selectedItem = viewModel.currentSourceName,
                    onSelect = { viewModel.filterBySourceName(it) },
                )
            }

            if (methods.isNotEmpty()) {
                FilterSection(
                    title = stringResource(R.string.url_record_method_label),
                    items = methods,
                    selectedItem = viewModel.currentMethod,
                    onSelect = { viewModel.filterByMethod(it) },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.url_record_status_label),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = LocalAppFonts.current.body,
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    modifier = Modifier.width(AppDimens.urlRecordFilterLabelWidth),
                )
                FilterChip(
                    selected = viewModel.currentSuccess == true,
                    onClick = { viewModel.filterByStatus(if (viewModel.currentSuccess == true) null else true) },
                    modifier = Modifier.padding(end = AppSpacing.xs),
                    border = null,
                    label = { Text(text = stringResource(R.string.success), style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                )
                FilterChip(
                    selected = viewModel.currentSuccess == false,
                    onClick = { viewModel.filterByStatus(if (viewModel.currentSuccess == false) null else false) },
                    border = null,
                    label = { Text(text = stringResource(R.string.url_record_failed), style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                )
            }
        }
    }
}

/**
 * 筛选区域
 */
@Composable
private fun FilterSection(
    title: String,
    items: List<String>,
    selectedItem: String?,
    onSelect: (String?) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = LocalAppFonts.current.body,
                color = MaterialTheme.colorScheme.onSurface,
            ),
            modifier = Modifier.width(AppDimens.urlRecordFilterLabelWidth),
        )
        val scrollState = rememberScrollState()
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(scrollState),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        ) {
            FilterChip(
                selected = selectedItem == null,
                onClick = { onSelect(null) },
                border = null,
                label = { Text(text = stringResource(R.string.all), style = MaterialTheme.typography.labelMedium, maxLines = 1) },
            )
            items.take(10).forEach { item ->
                FilterChip(
                    selected = selectedItem == item,
                    onClick = { onSelect(if (selectedItem == item) null else item) },
                    border = null,
                    label = { Text(text = item.take(15) + if (item.length > 15) "..." else "", style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                )
            }
            if (items.size > 10) {
                Text(
                    text = "+${items.size - 10}",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = LocalAppFonts.current.body,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
            }
        }
    }
}

/**
 * 激活的筛选条件标签
 */
@Composable
private fun ActiveFilterChips(viewModel: UrlRecordViewModel) {
    val hasFilters = viewModel.hasActiveFilters()

    if (hasFilters) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)),
        ) {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                viewModel.currentDomain?.let { domain ->
                    FilterChip(
                        selected = true,
                        onClick = { viewModel.filterByDomain(null) },
                        border = null,
                        label = { Text(text = stringResource(R.string.url_record_filter_domain, domain.take(20)), style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                        trailingIcon = {
                            Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.clear), modifier = Modifier.size(AppIcons.sm), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                        },
                    )
                }
                viewModel.currentSourceName?.let { source ->
                    FilterChip(
                        selected = true,
                        onClick = { viewModel.filterBySourceName(null) },
                        border = null,
                        label = { Text(text = stringResource(R.string.url_record_filter_source, source.take(15)), style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                        trailingIcon = {
                            Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.clear), modifier = Modifier.size(AppIcons.sm), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                        },
                    )
                }
                viewModel.currentMethod?.let { method ->
                    FilterChip(
                        selected = true,
                        onClick = { viewModel.filterByMethod(null) },
                        border = null,
                        label = { Text(text = stringResource(R.string.url_record_filter_method, method), style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                        trailingIcon = {
                            Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.clear), modifier = Modifier.size(AppIcons.sm), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                        },
                    )
                }
                viewModel.currentSuccess?.let { success ->
                    FilterChip(
                        selected = true,
                        onClick = { viewModel.filterByStatus(null) },
                        border = null,
                        label = {
                            Text(
                                text = stringResource(
                                    R.string.url_record_filter_status,
                                    stringResource(if (success) R.string.success else R.string.url_record_failed),
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                            )
                        },
                        trailingIcon = {
                            Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.clear), modifier = Modifier.size(AppIcons.sm), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                        },
                    )
                }
                viewModel.searchViewQuery?.let { query ->
                    if (query.isNotBlank()) {
                        FilterChip(
                            selected = true,
                            onClick = { viewModel.setSearchQuery(null) },
                            border = null,
                            label = { Text(text = stringResource(R.string.url_record_filter_search, query.take(10)), style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                            trailingIcon = {
                                Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.clear), modifier = Modifier.size(AppIcons.sm), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                            },
                        )
                    }
                }
                TextButton(onClick = { viewModel.clearAllFilters() }, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.url_record_clear_filters)) }
            }
        }
    }
}

/**
 * 分组记录列表
 */
@Composable
private fun GroupedRecordList(
    groupedRecords: Map<String, List<UrlRecord>>,
    onRecordClick: (UrlRecord) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        // 富卡片列表容器（theme-styles.md §7.12.1）：左右边距与卡间距由列表统一给，
        // 底部只加导航栏 inset，不再叠 top / 双份 bottom 留白
        contentPadding = PaddingValues(
            start = AppDimens.screenPadding,
            end = AppDimens.screenPadding,
            bottom = navigationBarBottomInset,
        ),
        verticalArrangement = Arrangement.spacedBy(AppDimens.cardSpacing),
    ) {
        groupedRecords.forEach { (dateGroup, records) ->
            item(key = "header_$dateGroup") {
                Text(
                    text = dateGroup,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = LocalAppFonts.current.body,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    ),
                    // 左右由列表 contentPadding 承担，这里只留上下呼吸
                    modifier = Modifier.padding(vertical = AppSpacing.sm),
                )
            }
            items(records, key = { it.id }) { record ->
                UrlRecordItem(
                    record = record,
                    onClick = { onRecordClick(record) },
                )
            }
        }
    }
}

/**
 * URL记录列表项
 */
@Composable
private fun UrlRecordItem(
    record: UrlRecord,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = onClick,
            ),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(AppSpacing.lg)) {

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppSpacing.md),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MethodBadge(method = record.method)
                            Spacer(modifier = Modifier.width(AppSpacing.sm))
                            StatusBadge(
                                responseCode = record.responseCode,
                                errorMsg = record.errorMsg,
                            )
                            Spacer(modifier = Modifier.width(AppSpacing.sm))
                            Text(
                                text = "${record.duration}ms",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = LocalAppFonts.current.body,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            Text(
                                text = getRelativeTime(record.timestamp, LocalContext.current.resources),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = LocalAppFonts.current.body,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                        }

                        Spacer(modifier = Modifier.height(AppSpacing.sm))

                        Text(
                            text = record.domain,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = LocalAppFonts.current.body,
                                fontWeight = FontWeight.Medium,
                                // 域名是这一行的「链接」主体，取主题强调色（token 注释即含链接语义），
                                // 不再写死 teal——换主题时这行是唯一不变的一块
                                color = MaterialTheme.colorScheme.primary,
                            ),
                        )

                        Spacer(modifier = Modifier.height(AppSpacing.xxs))

                        Text(
                            text = record.url,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = LocalAppFonts.current.body,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )

                        record.sourceName?.let { source ->
                            Spacer(modifier = Modifier.height(AppSpacing.sm))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(AppSpacing.xs))
                                    // 次要信息用 chip 档容器色（与标签片未选中态同口径），
                                    // 不再写死橙色底 + 橙字
                                    .background(MaterialTheme.colorScheme.secondaryContainer)
                                    .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xxs),
                            ) {
                                Text(
                                    text = source,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = LocalAppFonts.current.body,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    ),
                                )
                            }
                        }
                    }

        }
    }
}

/**
 * 记录详情对话框
 */
@Composable
private fun RecordDetailDialog(
    record: UrlRecord,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()) }

    AlertDialog(
    onDismissRequest = onDismiss,
    title = {
        Text(text = stringResource(R.string.url_record_detail), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
                ) {
                    DetailSection(title = stringResource(R.string.url_record_basic_info)) {
                        DetailRow(stringResource(R.string.url_record_method_label), record.method)
                        DetailRow(stringResource(R.string.url_record_status_code), record.responseCode.toString())
                        DetailRow(stringResource(R.string.url_record_duration), "${record.duration}ms")
                        DetailRow(stringResource(R.string.url_record_time), dateFormat.format(Date(record.timestamp)))
                        DetailRow(
                            stringResource(R.string.url_record_relative_time),
                            getRelativeTime(record.timestamp, context.resources),
                        )
                    }

                    DetailSection(title = stringResource(R.string.url_record_url_info)) {
                        SelectableText(
                            text = record.url,
                            label = stringResource(R.string.url_record_full_url),
                        )
                    }

                    record.sourceName?.let { source ->
                        DetailSection(title = stringResource(R.string.url_record_source_info)) {
                            DetailRow(stringResource(R.string.url_record_source_name), source)
                            record.sourceUrl?.let { url ->
                                DetailRow(stringResource(R.string.url_record_source_url), url)
                            }
                        }
                    }

                    record.requestBody?.let { body ->
                        if (body.isNotBlank()) {
                            DetailSection(title = stringResource(R.string.url_record_request_body)) {
                                SelectableText(
                                    text = body,
                                    label = "Body",
                                )
                            }
                        }
                    }

                    record.errorMsg?.let { error ->
                        if (error.isNotBlank()) {
                            DetailSection(title = stringResource(R.string.url_record_error_message), isError = true) {
                                Text(
                                    text = error,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = LocalAppFonts.current.body,
                                        color = MaterialTheme.colorScheme.error,
                                    ),
                                )
                            }
                        }
                    }
                }
    },
    dismissButton = {
        TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.close)) }
    },
    confirmButton = {
        TextButton(onClick = {
                            val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                                as android.content.ClipboardManager
                            val clip = android.content.ClipData.newPlainText("URL", record.url)
                            clipboard.setPrimaryClip(clip)
                            Toast.makeText(context, R.string.url_record_copied, Toast.LENGTH_SHORT).show()
                        }) { Text(text = stringResource(R.string.url_record_copy)) }
    },
)
}

/**
 * 详情区域
 */
@Composable
private fun DetailSection(
    title: String,
    isError: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = LocalAppFonts.current.body,
                fontWeight = FontWeight.Bold,
                color = if (isError) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                },
            ),
        )
        HorizontalDivider()
        content()
    }
}

/**
 * 详情行
 */
@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = LocalAppFonts.current.body,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
            modifier = Modifier.width(AppDimens.urlRecordDetailLabelWidth),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = LocalAppFonts.current.body,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.End,
            ),
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * 可选择文本
 */
@Composable
private fun SelectableText(text: String, label: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = LocalAppFonts.current.body,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = AppDimens.urlRecordSelectableMaxHeight)
                .clip(RoundedCornerShape(AppSpacing.xs))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
        ) {
            SelectionContainer {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = LocalAppFonts.current.body,
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    modifier = Modifier.padding(AppSpacing.sm),
                )
            }
        }
    }
}

/**
 * HTTP方法标签
 *
 * 颜色走 `ui/theme/` 的页面级语义档（theme-styles.md §7.12.6）：
 * GET/常规 → info、POST → special、PUT → warning、DELETE → destructive，
 * 不再写死 Material 原色。
 */
@Composable
private fun MethodBadge(method: String) {
    val isPost = method.equals("POST", ignoreCase = true)
    val isPut = method.equals("PUT", ignoreCase = true)
    val isDelete = method.equals("DELETE", ignoreCase = true)

    val methodColor = when {
        isPost -> pageSpecialColor()
        isPut -> pageWarningColor()
        isDelete -> MaterialTheme.colorScheme.error
        else -> pageInfoColor()
    }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(AppSpacing.xs))
            .background(methodColor.copy(alpha = 0.15f))
            .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xxs),
    ) {
        Text(
            text = method.uppercase(),
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = LocalAppFonts.current.body,
                fontWeight = FontWeight.Bold,
                color = methodColor,
            ),
        )
    }
}

/**
 * HTTP状态码标签
 *
 * 颜色走 `ui/theme/` 的页面级语义档：2xx → success、4xx → warning、
 * 5xx/错误 → destructive、未知 → mutedForeground。
 */
@Composable
private fun StatusBadge(responseCode: Int, errorMsg: String?) {
    val color = when {
        errorMsg != null -> MaterialTheme.colorScheme.error
        responseCode in 200..299 -> pageSuccessColor()
        responseCode in 400..499 -> pageWarningColor()
        responseCode in 500..599 -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val text = if (errorMsg != null) stringResource(R.string.error) else "$responseCode"
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium.copy(
            fontFamily = LocalAppFonts.current.body,
            fontWeight = FontWeight.Medium,
            color = color,
        ),
    )
}
