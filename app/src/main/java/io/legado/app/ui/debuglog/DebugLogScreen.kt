@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.debuglog
import androidx.compose.material3.ExperimentalMaterial3Api

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.theme.iconTintForeground
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.constant.PreferKey
import io.legado.app.model.debug.DebugCategory
import io.legado.app.model.debug.DebugEvent
import io.legado.app.model.debug.SourceSubCategory
import io.legado.app.ui.config.OtherConfigActivity
import io.legado.app.ui.config.PreciseManageActivity
import io.legado.app.ui.debug.DebugToolsActivity
import io.legado.app.ui.debuglog.DebugFloatingBallManager
import io.legado.app.ui.debuglog.components.DebugCategoryTabs
import io.legado.app.ui.debuglog.components.DebugCategoryVisibilityDialog
import io.legado.app.ui.debuglog.components.DebugLogItem
import io.legado.app.ui.debuglog.components.DebugLogDetailDialog
import io.legado.app.ui.debuglog.components.FlowLogDetailDialog
import io.legado.app.ui.debuglog.components.EntityDisplay
import io.legado.app.ui.debuglog.components.RssSourceEntityDisplay
import io.legado.app.ui.debuglog.components.RssExecutionStatus
import io.legado.app.ui.debuglog.components.FlowLogList
import io.legado.app.ui.debuglog.components.FlowStageFilter
import io.legado.app.ui.debuglog.viewmodel.DebugLogViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.share
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.TopAppBarDefaults

/**
 * 调试日志主界面
 *
 * 显示应用运行过程中的各类调试日志，支持分类筛选、搜索、导出等功能。
 * 主要包含以下分类：
 * - 全部：显示所有日志
 * - 应用：来自 AppLog 的一般性日志
 * - 网络：来自 OkHttp 拦截器的网络访问记录
 * - 书源：与书源相关的操作（包含子分类）
 * - RSS：与 RSS 源相关的操作
 * - Toast：应用内所有 Toast 消息记录
 * - 校验：来自 CheckSource 的校验结果
 * - 崩溃：来自 CrashHandler 的崩溃信息
 *
 * @param viewModel 调试日志 ViewModel，默认使用 viewModel() 创建
 * @param onDismiss 关闭界面的回调
 * @param modifier 修饰符
 */
@Composable
fun DebugLogScreen(
    viewModel: DebugLogViewModel = viewModel(),
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    // 收集 ViewModel 中的状态
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val selectedSubCategory by viewModel.selectedSubCategory.collectAsStateWithLifecycle()
    val selectedFlowStage by viewModel.selectedFlowStage.collectAsStateWithLifecycle()
    val isPaused by viewModel.isPaused.collectAsStateWithLifecycle()
    val filteredLogs by viewModel.filteredLogs.collectAsStateWithLifecycle()
    val filteredFlowLogs by viewModel.filteredFlowLogs.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val categoryCounts by viewModel.categoryCounts.collectAsStateWithLifecycle()
    val bookSources by viewModel.bookSources.collectAsStateWithLifecycle()
    val selectedBookSource by viewModel.selectedBookSource.collectAsStateWithLifecycle()
    val selectedBookSourceUrl by viewModel.selectedBookSourceUrl.collectAsStateWithLifecycle()
    val rssSources by viewModel.rssSources.collectAsStateWithLifecycle()
    val selectedRssSource by viewModel.selectedRssSource.collectAsStateWithLifecycle()
    val selectedRssSourceUrl by viewModel.selectedRssSourceUrl.collectAsStateWithLifecycle()
    val rssExecutionRecords by viewModel.rssExecutionRecords.collectAsStateWithLifecycle()
    val rssRuleRecords by viewModel.rssRuleRecords.collectAsStateWithLifecycle()

    // 搜索框显示状态
    var showSearch by remember { mutableStateOf(false) }
    // 订阅源执行情况显示状态
    var showExecutionStatus by remember { mutableStateOf(false) }
    var showCategoryVisibilityDialog by remember { mutableStateOf(false) }

    // 进入界面时刷新日志，确保显示最新数据
    LaunchedEffect(Unit) {
        viewModel.refreshLogs()
        viewModel.refreshFlowLogs()
        viewModel.refreshRssExecutionRecords()
        viewModel.refreshRssRuleRecords()
    }

    // 页面骨架：顶栏 + 内容区，顶栏自身处理状态栏 inset
    Column(modifier = modifier.fillMaxSize()) {
        // 顶部工具栏
        Column {
            TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    title = { Text(text = stringResource(R.string.debug_log), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.close))
                        }
                    },
                    actions = {
                                // 刷新按钮：手动刷新日志列表
                                IconButton(onClick = {
                                    viewModel.refreshLogs()
                                    viewModel.refreshFlowLogs()
                                    viewModel.refreshRssExecutionRecords()
                                }) {
                                    Icon(imageVector = Icons.Outlined.Refresh, contentDescription = stringResource(R.string.refresh))
                                }
                                // 搜索按钮：切换搜索框显示
                                IconButton(onClick = { showSearch = !showSearch }) {
                                    Icon(imageVector = Icons.Outlined.Search, contentDescription = stringResource(R.string.search))
                                }
                                // 暂停/继续按钮：控制日志采集
                                IconButton(onClick = { viewModel.togglePause() }) {
                                    Icon(imageVector = if (isPaused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause, contentDescription = if (isPaused) stringResource(R.string.resume) else stringResource(R.string.pause))
                                }

                                // 清空按钮：清除所有日志
                                IconButton(onClick = { viewModel.clearLogs() }) {
                                    Icon(imageVector = Icons.Outlined.Delete, contentDescription = stringResource(R.string.clear), tint = MaterialTheme.colorScheme.error)
                                }

                                // 溢出菜单：包含导出操作
                                var showOverflowMenu by remember { mutableStateOf(false) }
                                Box {
                                    IconButton(onClick = { showOverflowMenu = true }) {
                                        Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more))
                                    }
                                    DropdownMenu(expanded = showOverflowMenu, onDismissRequest = { showOverflowMenu = false }) {
                                        DropdownMenuItem(text = { Text(stringResource(R.string.export_log)) }, leadingIcon = { Icon(imageVector = Icons.Outlined.Save, contentDescription = null, tint = iconTintForeground()) }, onClick = {
                                                val exportedText = viewModel.exportFilteredLogs()
                                                context.share(exportedText, "导出调试日志")
                                            })
                                        DropdownMenuItem(text = { Text(stringResource(R.string.debug_tools)) }, leadingIcon = { Icon(imageVector = Icons.Outlined.BugReport, contentDescription = null, tint = iconTintForeground()) }, onClick = {
                                                context.startActivity(Intent(context, DebugToolsActivity::class.java))
                                            })
                                        DropdownMenuItem(text = { Text(stringResource(R.string.precise_manage)) }, leadingIcon = { Icon(imageVector = Icons.Outlined.Settings, contentDescription = null, tint = iconTintForeground()) }, onClick = {
                                                context.startActivity(
                                                    Intent(context, PreciseManageActivity::class.java),
                                                )
                                            })
                                        DropdownMenuItem(text = { Text(stringResource(R.string.other_settings)) }, leadingIcon = { Icon(imageVector = Icons.Outlined.Tune, contentDescription = null, tint = iconTintForeground()) }, onClick = {
                                                context.startActivity(
                                                    Intent(context, OtherConfigActivity::class.java),
                                                )
                                            })
                                        DropdownMenuItem(text = { Text("调试专属日志") }, leadingIcon = { Icon(imageVector = Icons.Outlined.Visibility, contentDescription = null, tint = iconTintForeground()) }, onClick = { showCategoryVisibilityDialog = true })
                                        HorizontalDivider()
                                        DropdownMenuItem(text = { Text("关闭调试球") }, leadingIcon = { Icon(imageVector = Icons.Outlined.Cancel, contentDescription = null, tint = iconTintForeground()) }, onClick = {
                                                context.putPrefBoolean(PreferKey.debugLogFloatingBall, false)
                                                DebugFloatingBallManager.updateFloatingBallState(false)
                                                onDismiss()
                                            })
                                    }
                                }
                            },
                )

            // 搜索框（可展开/收起）
            AnimatedVisibility(
                visible = showSearch,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                OutlinedTextField(value = searchQuery ?: "", onValueChange = { viewModel.setSearchQuery(it.ifBlank { null }) }, modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp), singleLine = true, keyboardOptions = KeyboardOptions(
                        imeAction = ImeAction.Search,
                    ), keyboardActions = KeyboardActions(
                        onSearch = {
                            viewModel.setSearchQuery(searchQuery)
                        },
                    ), leadingIcon = {
                        Icon(imageVector = Icons.Outlined.Search, contentDescription = null)
                    }, trailingIcon = {
                        if (!searchQuery.isNullOrBlank()) {
                            IconButton(onClick = { viewModel.setSearchQuery(null) }) {
                                Icon(imageVector = Icons.Outlined.Close, contentDescription = "清除")
                            }
                        }
                    }, placeholder = { Text(text = "搜索日志内容...") })
            }
        }

        if (showCategoryVisibilityDialog) {
            DebugCategoryVisibilityDialog(
                onDismiss = { showCategoryVisibilityDialog = false },
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            // 分类标签页（排除 RULE，因为它作为 SOURCE 的子分类显示）
            DebugCategoryTabs(
                selectedCategory = selectedCategory,
                categories = DebugCategory.entries.filter {
                    it != DebugCategory.RULE
                },
                categoryCounts = categoryCounts,
                onCategorySelected = viewModel::selectCategory,
            )

            // 书源/订阅源分类的子分类选择器
            if (selectedCategory == DebugCategory.SOURCE || selectedCategory == DebugCategory.RSS) {
                SourceSubCategoryTabs(
                    selectedSubCategory = selectedSubCategory,
                    onSubCategorySelected = viewModel::selectSubCategory,
                )

                // 当切换到 FLOW 子分类时自动刷新流程日志
                LaunchedEffect(selectedSubCategory) {
                    if (selectedSubCategory == SourceSubCategory.FLOW) {
                        viewModel.refreshFlowLogs()
                    }
                }

                // 流程日志的阶段筛选器
                if (selectedSubCategory == SourceSubCategory.FLOW) {
                    FlowStageFilter(
                        selectedStage = selectedFlowStage,
                        onStageSelected = viewModel::selectFlowStage,
                        showExecutionStatus = if (selectedCategory == DebugCategory.RSS) showExecutionStatus else false,
                        onToggleExecutionStatus = if (selectedCategory == DebugCategory.RSS) {
                            { showExecutionStatus = !showExecutionStatus }
                        } else {
                            null
                        },
                    )
                }
            }

            HorizontalDivider()

            // 日志内容区域
            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    // 加载中状态
                    uiState.isLoading -> {
                        LoadingIndicator()
                    }
                    // 书源实体显示视图
                    selectedCategory == DebugCategory.SOURCE && selectedSubCategory == SourceSubCategory.ENTITY -> {
                        EntityDisplay(
                            bookSources = bookSources,
                            selectedBookSource = selectedBookSource,
                            selectedBookSourceUrl = selectedBookSourceUrl,
                            onBookSourceSelected = viewModel::selectBookSource,
                        )
                    }
                    // 书源流程日志视图
                    selectedCategory == DebugCategory.SOURCE && selectedSubCategory == SourceSubCategory.FLOW -> {
                        if (filteredFlowLogs.isEmpty()) {
                            EmptyState(
                                message = if (searchQuery.isNullOrBlank()) {
                                    "暂无流程日志"
                                } else {
                                    "未找到匹配的日志"
                                },
                            )
                        } else {
                            FlowLogList(
                                logs = filteredFlowLogs,
                                onLogClick = viewModel::selectFlowLog,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    // 订阅源实体显示视图
                    selectedCategory == DebugCategory.RSS && selectedSubCategory == SourceSubCategory.ENTITY -> {
                        RssSourceEntityDisplay(
                            rssSources = rssSources,
                            selectedRssSource = selectedRssSource,
                            selectedRssSourceUrl = selectedRssSourceUrl,
                            onRssSourceSelected = viewModel::selectRssSource,
                        )
                    }
                    // 订阅源流程日志视图
                    selectedCategory == DebugCategory.RSS && selectedSubCategory == SourceSubCategory.FLOW -> {
                        if (showExecutionStatus) {
                            RssExecutionStatus(
                                records = rssExecutionRecords,
                                ruleRecords = rssRuleRecords,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else if (filteredFlowLogs.isEmpty()) {
                            EmptyState(
                                message = if (searchQuery.isNullOrBlank()) {
                                    "暂无流程日志"
                                } else {
                                    "未找到匹配的日志"
                                },
                            )
                        } else {
                            FlowLogList(
                                logs = filteredFlowLogs,
                                onLogClick = viewModel::selectFlowLog,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    // 空状态
                    uiState.isEmpty || filteredLogs.isEmpty() -> {
                        EmptyState(
                            message = if (searchQuery.isNullOrBlank()) {
                                "暂无调试日志"
                            } else {
                                "未找到匹配的日志"
                            },
                        )
                    }
                    // 普通日志列表
                    else -> {
                        DebugLogList(
                            logs = filteredLogs,
                            onLogClick = viewModel::selectLog,
                            onCopyLog = viewModel::copyLogDetail,
                        )
                    }
                }

                // 日志详情弹窗
                uiState.selectedLog?.let { log ->
                    DebugLogDetailDialog(
                        log = log,
                        onDismiss = { viewModel.clearSelection() },
                        onCopy = { viewModel.copyLogDetail(log) },
                    )
                }

                // 流程日志详情弹窗
                uiState.selectedFlowLog?.let { flowLog ->
                    FlowLogDetailDialog(
                        log = flowLog,
                        onDismiss = { viewModel.clearSelection() },
                        onCopy = { viewModel.copyFlowLogDetail(flowLog) },
                    )
                }
            }
        }
    }
}

/**
 * 加载指示器
 */
@Composable
private fun LoadingIndicator() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
    }
}

/**
 * 空状态提示
 *
 * @param message 提示消息
 */
@Composable
private fun EmptyState(message: String) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = LocalAppFonts.current.body,
                ),
            )
        }
    }
}

/**
 * 日志列表容器
 *
 * 使用 LazyColumn 实现高性能的日志列表滚动
 *
 * @param logs 日志列表
 * @param onLogClick 日志点击回调
 * @param onCopyLog 日志长按复制回调
 */
@Composable
private fun DebugLogList(
    logs: List<DebugEvent>,
    onLogClick: (DebugEvent) -> Unit,
    onCopyLog: (DebugEvent) -> Unit,
) {
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    // Box 包裹 LazyColumn + 可拖拽滚动条，滚动条对齐右侧
    Box(modifier = Modifier.fillMaxSize()) {
        androidx.compose.foundation.lazy.LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp),
        ) {
            items(
                count = logs.size,
                key = { index -> logs[index].id },
            ) { index ->
                val log = logs[index]
                DebugLogItem(
                    log = log,
                    onClick = onLogClick,
                    onLongClick = onCopyLog,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
        }
        io.legado.app.ui.widget.components.VerticalScrollbar(
            state = listState,
            modifier = Modifier.align(Alignment.CenterEnd),
        )
    }
}

/**
 * 源日志子分类选择器
 *
 * 用于书源分类下的子分类筛选：
 * - 全部：显示所有书源相关日志
 * - 更新：书源更新相关
 * - 规则：规则调试相关
 * - 流程：书源操作流程日志
 *
 * 支持水平滚动，确保在手机上也能看到所有选项。
 *
 * @param selectedSubCategory 当前选中的子分类
 * @param onSubCategorySelected 子分类选择回调
 */
@Composable
private fun SourceSubCategoryTabs(
    selectedSubCategory: SourceSubCategory?,
    onSubCategorySelected: (SourceSubCategory?) -> Unit,
) {
    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // "全部"选项
            FilterChip(
                selected = selectedSubCategory == null,
                onClick = { onSubCategorySelected(null) },
                border = null,
                label = { Text(text = "全部", style = MaterialTheme.typography.labelMedium, maxLines = 1) },
            )
            // 各子分类选项
            SourceSubCategory.entries.forEach { subCategory ->
                FilterChip(
                    selected = selectedSubCategory == subCategory,
                    onClick = { onSubCategorySelected(subCategory) },
                    border = null,
                    label = { Text(text = subCategory.displayName, style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                )
            }
        }
    }
}
