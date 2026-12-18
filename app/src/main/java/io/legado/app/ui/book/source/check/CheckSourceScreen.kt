@file:OptIn(ExperimentalMaterial3Api::class)
/**
 * 书源检测界面 - Jetpack Compose实现
 *
 * 功能说明：
 * 提供书源检测的完整UI界面
 * 包括检测控制、进度显示、结果列表、统计信息
 * 支持结果过滤和排序
 *
 * 架构说明：
 * 使用原生 Scaffold 构建页面骨架
 * 使用LazyColumn展示检测结果列表
 * 使用 M3 原生组件体系
 * 添加动画效果和渐变色设计
 * 观察CheckSourceUIState并根据状态渲染UI
 */
package io.legado.app.ui.book.source.check
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.legado.app.R
import io.legado.app.data.entities.BookSource
import androidx.compose.foundation.BorderStroke
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.theme.pageAccentColor
import io.legado.app.ui.theme.pageMutedIconTint
import io.legado.app.ui.theme.pageSecondaryTextColor
import io.legado.app.ui.theme.pageSurfaceVariantColor
import io.legado.app.ui.widget.components.navigationBarBottomInset
import io.legado.app.utils.sendToClip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FormatClear
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.List
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PlaylistAddCheck
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults

/**
 * 书源检测主界面
 *
 * @param viewModel ViewModel实例
 * @param onBackClick 返回按钮点击回调
 * @param onSelectSources 选择书源回调
 * @param onOpenConfig 打开配置回调
 */
@Composable
fun CheckSourceScreen(
    viewModel: CheckSourceViewModel,
    onBackClick: () -> Unit,
    onSelectSources: () -> Unit = {},
    onOpenConfig: () -> Unit = {},
    onEditSource: (String) -> Unit = {},
    onDebugSource: (String) -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var detailResult by remember { mutableStateOf<CheckResult?>(null) }
    var showSourcePicker by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            CheckSourceTopBar(
                uiState = uiState,
                onBackClick = onBackClick,
                onStopClick = { viewModel.stopCheck() },
                onClearClick = { viewModel.clearResults() },
                onConfigClick = onOpenConfig,
            )
        },
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
        ) {
            when (val state = uiState) {
                is CheckSourceUIState.Idle -> {
                    IdleContent(
                        statistics = state.statistics,
                        resultFilter = viewModel.resultFilter,
                        filteredResults = viewModel.filteredResults,
                        onStartCheck = { viewModel.startCheckSelectedSources() },
                        onSelectSources = {
                            onSelectSources()
                            showSourcePicker = true
                        },
                        onFilterChange = { viewModel.applyResultFilter(it) },
                        onResultClick = { detailResult = it },
                        onReCheckSource = { viewModel.reCheck(it.sourceUrl) },
                        onEditSource = { onEditSource(it.sourceUrl) },
                        onDebugSource = { onDebugSource(it.sourceUrl) },
                    )
                }
                is CheckSourceUIState.Checking -> {
                    CheckingContent(
                        progress = state.progress,
                        currentMessage = state.currentMessage,
                        statistics = state.statistics,
                        resultFilter = viewModel.resultFilter,
                        filteredResults = viewModel.filteredResults,
                        onPauseCheck = { viewModel.pauseCheck() },
                        onFilterChange = { viewModel.applyResultFilter(it) },
                        onResultClick = { detailResult = it },
                        onReCheckSource = { viewModel.reCheck(it.sourceUrl) },
                        onEditSource = { onEditSource(it.sourceUrl) },
                        onDebugSource = { onDebugSource(it.sourceUrl) },
                    )
                }
                is CheckSourceUIState.Paused -> {
                    PausedContent(
                        progress = state.progress,
                        statistics = state.statistics,
                        resultFilter = viewModel.resultFilter,
                        filteredResults = viewModel.filteredResults,
                        onResumeCheck = { viewModel.resumeCheck() },
                        onFilterChange = { viewModel.applyResultFilter(it) },
                        onResultClick = { detailResult = it },
                        onReCheckSource = { viewModel.reCheck(it.sourceUrl) },
                        onEditSource = { onEditSource(it.sourceUrl) },
                        onDebugSource = { onDebugSource(it.sourceUrl) },
                    )
                }
                is CheckSourceUIState.Completed -> {
                    CompletedContent(
                        statistics = state.statistics,
                        resultFilter = viewModel.resultFilter,
                        filteredResults = viewModel.filteredResults,
                        onStartCheck = { viewModel.startCheckSelectedSources() },
                        onReCheck = { viewModel.reCheck() },
                        onFilterChange = { viewModel.applyResultFilter(it) },
                        onResultClick = { detailResult = it },
                        onReCheckSource = { viewModel.reCheck(it.sourceUrl) },
                        onEditSource = { onEditSource(it.sourceUrl) },
                        onDebugSource = { onDebugSource(it.sourceUrl) },
                    )
                }
            }
        }
    }

    detailResult?.let { result ->
        ResultDetailDialog(
            result = result,
            onDismiss = { detailResult = null },
            onCopy = { context.sendToClip(result.toDetailText(context.resources)) },
            onReCheck = {
                detailResult = null
                viewModel.reCheck(result.sourceUrl)
            },
            onEdit = {
                detailResult = null
                onEditSource(result.sourceUrl)
            },
            onDebug = {
                detailResult = null
                onDebugSource(result.sourceUrl)
            },
        )
    }

    if (showSourcePicker) {
        SourcePickerDialog(
            sources = viewModel.availableSources,
            selectedUrls = viewModel.selectedSourceUrls,
            onDismiss = { showSourcePicker = false },
            onToggleSource = { viewModel.toggleSourceSelection(it) },
            onSelectAll = { viewModel.selectAllSources() },
            onClear = { viewModel.clearSourceSelection() },
            onStart = {
                showSourcePicker = false
                viewModel.startCheckSelectedSources()
            },
        )
    }
}

@Composable
private fun ColumnScope.IdleContent(
    statistics: CheckStatistics,
    resultFilter: ResultFilter,
    filteredResults: List<CheckResult>,
    onStartCheck: () -> Unit,
    onSelectSources: () -> Unit,
    onFilterChange: (ResultFilter) -> Unit,
    onResultClick: (CheckResult) -> Unit,
    onReCheckSource: (CheckResult) -> Unit,
    onEditSource: (CheckResult) -> Unit,
    onDebugSource: (CheckResult) -> Unit,
) {
    ProgressCard(
        checkState = CheckState.IDLE,
        progress = CheckProgress(),
        currentMessage = "",
        onStartCheck = onStartCheck,
        onPauseCheck = {},
        onResumeCheck = {},
        onSelectSources = onSelectSources,
        onReCheck = {},
    )

    if (statistics.totalCount > 0) {
        Spacer(modifier = Modifier.height(8.dp))
        StatisticsCard(statistics = statistics)
    }

    if (filteredResults.isNotEmpty()) {
        ResultFilterChips(
            currentFilter = resultFilter,
            onFilterChange = onFilterChange,
        )
    }

    ResultList(
        results = filteredResults,
        checkState = CheckState.IDLE,
        onResultClick = onResultClick,
        onReCheckSource = onReCheckSource,
        onEditSource = onEditSource,
        onDebugSource = onDebugSource,
        modifier = Modifier.weight(1f),
    )
}

@Composable
private fun ColumnScope.CheckingContent(
    progress: CheckProgress,
    currentMessage: String,
    statistics: CheckStatistics,
    resultFilter: ResultFilter,
    filteredResults: List<CheckResult>,
    onPauseCheck: () -> Unit,
    onFilterChange: (ResultFilter) -> Unit,
    onResultClick: (CheckResult) -> Unit,
    onReCheckSource: (CheckResult) -> Unit,
    onEditSource: (CheckResult) -> Unit,
    onDebugSource: (CheckResult) -> Unit,
) {
    ProgressCard(
        checkState = CheckState.CHECKING,
        progress = progress,
        currentMessage = currentMessage,
        onStartCheck = {},
        onPauseCheck = onPauseCheck,
        onResumeCheck = {},
        onSelectSources = {},
        onReCheck = {},
    )

    if (statistics.totalCount > 0) {
        Spacer(modifier = Modifier.height(8.dp))
        StatisticsCard(statistics = statistics)
    }

    if (filteredResults.isNotEmpty()) {
        ResultFilterChips(
            currentFilter = resultFilter,
            onFilterChange = onFilterChange,
        )
    }

    ResultList(
        results = filteredResults,
        checkState = CheckState.CHECKING,
        onResultClick = onResultClick,
        onReCheckSource = onReCheckSource,
        onEditSource = onEditSource,
        onDebugSource = onDebugSource,
        modifier = Modifier.weight(1f),
    )
}

@Composable
private fun ColumnScope.PausedContent(
    progress: CheckProgress,
    statistics: CheckStatistics,
    resultFilter: ResultFilter,
    filteredResults: List<CheckResult>,
    onResumeCheck: () -> Unit,
    onFilterChange: (ResultFilter) -> Unit,
    onResultClick: (CheckResult) -> Unit,
    onReCheckSource: (CheckResult) -> Unit,
    onEditSource: (CheckResult) -> Unit,
    onDebugSource: (CheckResult) -> Unit,
) {
    ProgressCard(
        checkState = CheckState.PAUSED,
        progress = progress,
        currentMessage = "",
        onStartCheck = {},
        onPauseCheck = {},
        onResumeCheck = onResumeCheck,
        onSelectSources = {},
        onReCheck = {},
    )

    if (statistics.totalCount > 0) {
        Spacer(modifier = Modifier.height(8.dp))
        StatisticsCard(statistics = statistics)
    }

    if (filteredResults.isNotEmpty()) {
        ResultFilterChips(
            currentFilter = resultFilter,
            onFilterChange = onFilterChange,
        )
    }

    ResultList(
        results = filteredResults,
        checkState = CheckState.PAUSED,
        onResultClick = onResultClick,
        onReCheckSource = onReCheckSource,
        onEditSource = onEditSource,
        onDebugSource = onDebugSource,
        modifier = Modifier.weight(1f),
    )
}

@Composable
private fun ColumnScope.CompletedContent(
    statistics: CheckStatistics,
    resultFilter: ResultFilter,
    filteredResults: List<CheckResult>,
    onStartCheck: () -> Unit,
    onReCheck: () -> Unit,
    onFilterChange: (ResultFilter) -> Unit,
    onResultClick: (CheckResult) -> Unit,
    onReCheckSource: (CheckResult) -> Unit,
    onEditSource: (CheckResult) -> Unit,
    onDebugSource: (CheckResult) -> Unit,
) {
    ProgressCard(
        checkState = CheckState.COMPLETED,
        progress = CheckProgress(),
        currentMessage = "",
        onStartCheck = onStartCheck,
        onPauseCheck = {},
        onResumeCheck = {},
        onSelectSources = {},
        onReCheck = onReCheck,
    )

    if (statistics.totalCount > 0) {
        Spacer(modifier = Modifier.height(8.dp))
        StatisticsCard(statistics = statistics)
    }

    if (filteredResults.isNotEmpty()) {
        ResultFilterChips(
            currentFilter = resultFilter,
            onFilterChange = onFilterChange,
        )
    }

    ResultList(
        results = filteredResults,
        checkState = CheckState.COMPLETED,
        onResultClick = onResultClick,
        onReCheckSource = onReCheckSource,
        onEditSource = onEditSource,
        onDebugSource = onDebugSource,
        modifier = Modifier.weight(1f),
    )
}

/**
 * 顶部应用栏
 *
 * @param uiState 检测状态
 * @param onBackClick 返回按钮点击回调
 * @param onStopClick 停止按钮点击回调
 * @param onClearClick 清空按钮点击回调
 * @param onConfigClick 配置按钮点击回调
 */
@Composable
fun CheckSourceTopBar(
    uiState: CheckSourceUIState,
    onBackClick: () -> Unit,
    onStopClick: () -> Unit,
    onClearClick: () -> Unit,
    onConfigClick: () -> Unit,
) {
    val subtitleText = when (uiState) {
        is CheckSourceUIState.Idle -> stringResource(R.string.check_source_status_idle)
        is CheckSourceUIState.Checking -> stringResource(R.string.check_source_status_checking)
        is CheckSourceUIState.Paused -> stringResource(R.string.check_source_status_paused)
        is CheckSourceUIState.Completed -> stringResource(R.string.check_source_status_completed)
    }

    TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
            title = { Column {
                        Text(text = stringResource(R.string.check_book_source), style = MaterialTheme.typography.titleLarge, maxLines = 1)
                        Text(text = subtitleText, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    } },
            navigationIcon = {
                IconButton(onClick = onBackClick) {
                    Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                }
            },
            actions = {
                IconButton(onClick = onConfigClick) {
                    Icon(imageVector = Icons.Outlined.Settings, contentDescription = stringResource(R.string.setting))
                }
                if (uiState is CheckSourceUIState.Checking) {
                    IconButton(onClick = onStopClick) {
                        Icon(imageVector = Icons.Outlined.CheckBoxOutlineBlank, contentDescription = stringResource(R.string.cancel))
                    }
                }
                if (uiState is CheckSourceUIState.Completed) {
                    IconButton(onClick = onClearClick) {
                        Icon(imageVector = Icons.Outlined.FormatClear, contentDescription = stringResource(R.string.clear))
                    }
                }
            },
        )
}

/**
 * 进度卡片
 *
 * @param checkState 检测状态
 * @param progress 检测进度
 * @param currentMessage 当前消息
 * @param onStartCheck 开始检测回调
 * @param onPauseCheck 暂停检测回调
 * @param onResumeCheck 恢复检测回调
 * @param onSelectSources 选择书源回调
 * @param onReCheck 重新检测回调
 */
@Composable
fun ProgressCard(
    checkState: CheckState,
    progress: CheckProgress,
    currentMessage: String,
    onStartCheck: () -> Unit,
    onPauseCheck: () -> Unit,
    onResumeCheck: () -> Unit,
    onSelectSources: () -> Unit,
    onReCheck: () -> Unit,
) {
    val containerColor = checkSourceCardContainerColor()
    val borderColor = checkSourceCardBorderColor()
    val isDarkBackground = MaterialTheme.colorScheme.background.luminance() < 0.18f
    val outlinedButtonContainerColor = if (isDarkBackground) {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
    } else {
        Color.Transparent
    }
    val outlinedButtonBorderColor = if (isDarkBackground) {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.24f)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(modifier = Modifier.padding(AppSpacing.lg)) {

                    Box(
                        modifier = Modifier
                            .fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    StatusIcon(
                                        checkState = checkState,
                                        modifier = Modifier.size(32.dp),
                                    )

                                    Spacer(modifier = Modifier.width(12.dp))

                                    Text(
                                        text = when (checkState) {
                                            CheckState.IDLE -> stringResource(R.string.check_source_status_idle)
                                            CheckState.CHECKING ->
                                                stringResource(R.string.check_source_status_checking)
                                            CheckState.PAUSED -> stringResource(R.string.check_source_status_paused)
                                            CheckState.COMPLETED ->
                                                stringResource(R.string.check_source_status_completed)
                                        },
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontFamily = LocalAppFonts.current.body,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                    )
                                }

                                if (checkState == CheckState.CHECKING || checkState == CheckState.PAUSED) {
                                    Text(
                                        text = progress.progressText,
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            color = MaterialTheme.colorScheme.primary,
                                            fontFamily = LocalAppFonts.current.body,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                    )
                                }
                            }

                            if (checkState == CheckState.CHECKING || checkState == CheckState.PAUSED) {
                                Spacer(modifier = Modifier.height(16.dp))

                                AnimatedProgressIndicator(
                                    progress = progress.progress,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp),
                                )

                                Spacer(modifier = Modifier.height(12.dp))

                                if (progress.currentSourceName.isNotEmpty()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(imageVector = Icons.Outlined.LibraryBooks, contentDescription = null, modifier = Modifier.size(AppIcons.sm), tint = pageMutedIconTint())
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = progress.currentSourceName,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                color = pageSecondaryTextColor(),
                                                fontFamily = LocalAppFonts.current.body,
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                if (currentMessage.isNotEmpty()) {
                                    Text(
                                        text = currentMessage,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = pageSecondaryTextColor(),
                                            fontFamily = LocalAppFonts.current.body,
                                        ),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                when (checkState) {
                                    CheckState.IDLE -> {
                                        OutlinedButton(
                                            onClick = onSelectSources,
                                            modifier = Modifier.weight(1f),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = outlinedButtonContainerColor,
                                                contentColor = MaterialTheme.colorScheme.onSurface,
                                            ),
                                            border = BorderStroke(1.dp, outlinedButtonBorderColor),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.List,
                                                contentDescription = null,
                                                modifier = Modifier.size(AppIcons.md),
                                                tint = LocalContentColor.current,
                                            )
                                            Spacer(modifier = Modifier.width(AppSpacing.xs))
                                            Text(stringResource(R.string.check_source_select_book_source), maxLines = 1)
                                        }

                                        Button(
                                            onClick = onStartCheck,
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.PlayArrow,
                                                contentDescription = null,
                                                modifier = Modifier.size(AppIcons.md),
                                                tint = LocalContentColor.current,
                                            )
                                            Spacer(modifier = Modifier.width(AppSpacing.xs))
                                            Text(stringResource(R.string.check_source_start), maxLines = 1)
                                        }
                                    }
                                    CheckState.CHECKING -> {
                                        OutlinedButton(
                                            onClick = onPauseCheck,
                                            modifier = Modifier.weight(1f),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = outlinedButtonContainerColor,
                                                contentColor = MaterialTheme.colorScheme.onSurface,
                                            ),
                                            border = BorderStroke(1.dp, outlinedButtonBorderColor),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Pause,
                                                contentDescription = null,
                                                modifier = Modifier.size(AppIcons.md),
                                                tint = LocalContentColor.current,
                                            )
                                            Spacer(modifier = Modifier.width(AppSpacing.xs))
                                            Text(stringResource(R.string.pause), maxLines = 1)
                                        }
                                    }
                                    CheckState.PAUSED -> {
                                        Button(
                                            onClick = onResumeCheck,
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.PlayArrow,
                                                contentDescription = null,
                                                modifier = Modifier.size(AppIcons.md),
                                                tint = LocalContentColor.current,
                                            )
                                            Spacer(modifier = Modifier.width(AppSpacing.xs))
                                            Text(stringResource(R.string.resume), maxLines = 1)
                                        }
                                    }
                                    CheckState.COMPLETED -> {
                                        OutlinedButton(
                                            onClick = onReCheck,
                                            modifier = Modifier.weight(1f),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = outlinedButtonContainerColor,
                                                contentColor = MaterialTheme.colorScheme.onSurface,
                                            ),
                                            border = BorderStroke(1.dp, outlinedButtonBorderColor),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Refresh,
                                                contentDescription = null,
                                                modifier = Modifier.size(AppIcons.md),
                                                tint = LocalContentColor.current,
                                            )
                                            Spacer(modifier = Modifier.width(AppSpacing.xs))
                                            Text(stringResource(R.string.check_source_restart), maxLines = 1)
                                        }

                                        Button(
                                            onClick = onStartCheck,
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.PlayArrow,
                                                contentDescription = null,
                                                modifier = Modifier.size(AppIcons.md),
                                                tint = LocalContentColor.current,
                                            )
                                            Spacer(modifier = Modifier.width(AppSpacing.xs))
                                            Text(stringResource(R.string.check_source_new), maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }

        }
    }
}

/**
 * 状态图标
 *
 * @param checkState 检测状态
 * @param modifier 修饰符
 */
@Composable
fun StatusIcon(
    checkState: CheckState,
    modifier: Modifier = Modifier,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "status")

    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "rotation",
    )

    val scale by infiniteTransition.animateFloat(
        initialValue = 0.9f,
        targetValue = 1.1f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "scale",
    )

    val (icon, tint) = when (checkState) {
        CheckState.IDLE -> Icons.Outlined.CheckCircle to pageAccentColor()
        CheckState.CHECKING -> Icons.Outlined.Refresh to pageAccentColor()
        CheckState.PAUSED -> Icons.Outlined.PauseCircle to MaterialTheme.colorScheme.secondaryContainer
        CheckState.COMPLETED -> Icons.Outlined.CheckCircle to pageAccentColor()
    }

    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(tint.copy(alpha = 0.15f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = icon, contentDescription = null, modifier = Modifier
                .then(
                    if (checkState == CheckState.CHECKING) {
                        Modifier.graphicsLayer { rotationZ = rotation }
                    } else {
                        Modifier
                    },
                ).size(AppIcons.md), tint = tint)
    }
}

/**
 * 动画进度指示器
 *
 * 原生 M3 [LinearProgressIndicator]：active 走 colorScheme.primary、轨道走主题 token，随日夜/动态色联动。
 * 保留 [animateFloatAsState] 的 300ms 平滑动画（真实行为，非外观定制），进度值变化不再跳变。
 * 调用方通过 modifier 控制高度（当前 8.dp：1.4.0 线性条的 strokeWidth 取 modifier 高度）。
 *
 * @param progress 进度值 (0-1)
 * @param modifier 修饰符
 */
@Composable
fun AnimatedProgressIndicator(
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(300, easing = FastOutSlowInEasing),
        label = "progress",
    )
    LinearProgressIndicator(
        progress = { animatedProgress },
        modifier = modifier,
    )
}

/**
 * 统计信息卡片
 *
 * @param statistics 统计数据
 */
@Composable
fun StatisticsCard(
    statistics: CheckStatistics,
) {
    val containerColor = checkSourceCardContainerColor()
    val borderColor = checkSourceCardBorderColor()

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(modifier = Modifier.padding(AppSpacing.lg)) {

                    Row(
                        modifier = Modifier
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        StatisticItem(
                            icon = Icons.Outlined.PlaylistAddCheck,
                            label = stringResource(R.string.check_source_total),
                            value = statistics.totalCount.toString(),
                            color = MaterialTheme.colorScheme.primary,
                        )

                        StatisticItem(
                            icon = Icons.Outlined.CheckCircle,
                            label = stringResource(R.string.success),
                            value = statistics.successCount.toString(),
                            color = pageAccentColor(),
                        )

                        StatisticItem(
                            icon = Icons.Outlined.ErrorOutline,
                            label = stringResource(R.string.check_source_failed),
                            value = statistics.failedCount.toString(),
                            color = MaterialTheme.colorScheme.error,
                        )

                        StatisticItem(
                            icon = Icons.Outlined.TrendingUp,
                            label = stringResource(R.string.check_source_success_rate),
                            value = statistics.successRateText,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        )
                    }

        }
    }
}

/**
 * 统计项
 *
 * @param icon 图标
 * @param label 标签
 * @param value 值
 * @param color 颜色
 */
@Composable
fun StatisticItem(
    icon: ImageVector,
    label: String,
    value: String,
    color: Color,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(color.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(AppIcons.md), tint = color)
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = color,
                fontFamily = LocalAppFonts.current.body,
                fontWeight = FontWeight.Medium,
            ),
        )

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(
                color = pageSecondaryTextColor(),
                fontFamily = LocalAppFonts.current.body,
            ),
        )
    }
}

/**
 * 结果过滤器芯片
 *
 * @param currentFilter 当前过滤器
 * @param onFilterChange 过滤器改变回调
 */
@Composable
fun ResultFilterChips(
    currentFilter: ResultFilter,
    onFilterChange: (ResultFilter) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ResultFilter.entries.forEach { filter ->
            FilterChip(
                selected = currentFilter == filter,
                onClick = { onFilterChange(filter) },
                border = null,
                label = {
                    Text(
                        text = when (filter) {
                            ResultFilter.ALL -> stringResource(R.string.check_source_filter_all)
                            ResultFilter.SUCCESS -> stringResource(R.string.success)
                            ResultFilter.FAILED -> stringResource(R.string.check_source_failed)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                    )
                },
                // 选中标记放行尾；用 trailingIcon 槽承载勾选图标
                trailingIcon = if (currentFilter == filter) {
                    {
                        Icon(imageVector = when (filter) {
                                ResultFilter.ALL -> Icons.Outlined.List
                                ResultFilter.SUCCESS -> Icons.Outlined.CheckCircle
                                ResultFilter.FAILED -> Icons.Outlined.Close
                            },
                            contentDescription = null,
                            modifier = Modifier.size(AppIcons.sm))
                    }
                } else {
                    null
                },
            )
        }
    }
}

/**
 * 结果列表
 *
 * @param results 结果列表
 * @param checkState 检测状态
 * @param modifier 修饰符
 */
@Composable
fun ResultList(
    results: List<CheckResult>,
    checkState: CheckState,
    onResultClick: (CheckResult) -> Unit,
    onReCheckSource: (CheckResult) -> Unit,
    onEditSource: (CheckResult) -> Unit,
    onDebugSource: (CheckResult) -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor = checkSourceCardContainerColor()

    AnimatedVisibility(
        visible = results.isNotEmpty(),
        enter = fadeIn() + slideInVertically(),
        exit = fadeOut() + slideOutVertically(),
    ) {
        LazyColumn(
            modifier = modifier,
            contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 8.dp + navigationBarBottomInset),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(
                items = results,
                key = { "${it.sourceUrl}_${it.sourceName}" },
            ) { result ->
                AnimatedVisibility(
                    visible = true,
                    enter = fadeIn() + slideInHorizontally(),
                    exit = fadeOut() + slideOutHorizontally(),
                ) {
                    ResultItem(
                        result = result,
                        containerColor = containerColor,
                        onClick = { onResultClick(result) },
                        onReCheck = { onReCheckSource(result) },
                        onEdit = { onEditSource(result) },
                        onDebug = { onDebugSource(result) },
                    )
                }
            }
        }
    }

    AnimatedVisibility(
        visible = results.isEmpty() && checkState != CheckState.CHECKING,
        enter = fadeIn(),
        exit = fadeOut(),
    ) {
        Box(
            modifier = modifier,
            contentAlignment = Alignment.Center,
        ) {
            EmptyStateView()
        }
    }
}

/**
 * 空状态视图
 */
@Composable
fun EmptyStateView() {
    val isDarkBackground = MaterialTheme.colorScheme.background.luminance() < 0.18f
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(80.dp)
                .clip(CircleShape)
                .background(
                    if (isDarkBackground) {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.62f)
                    } else {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(imageVector = Icons.Outlined.LibraryBooks, contentDescription = null, modifier = Modifier.size(40.dp), tint = if (isDarkBackground) {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f)
                } else {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                })
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = stringResource(R.string.check_source_no_result),
            style = MaterialTheme.typography.bodyLarge.copy(
                color = pageSecondaryTextColor(),
                fontFamily = LocalAppFonts.current.body,
                textAlign = TextAlign.Center,
            ),
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = stringResource(R.string.check_source_start_hint),
            style = MaterialTheme.typography.bodyMedium.copy(
                color = pageSecondaryTextColor().copy(alpha = 0.82f),
                fontFamily = LocalAppFonts.current.body,
                textAlign = TextAlign.Center,
            ),
        )
    }
}

/**
 * 结果项
 *
 * @param result 检测结果
 * @param containerColor 容器颜色
 */
@Composable
fun ResultItem(
    result: CheckResult,
    containerColor: Color,
    onClick: () -> Unit,
    onReCheck: () -> Unit,
    onEdit: () -> Unit,
    onDebug: () -> Unit,
) {
    val successColor = pageAccentColor()
    val errorColor = MaterialTheme.colorScheme.error
    val borderColor = checkSourceCardBorderColor()
    val statusText = result.getStatusText(LocalContext.current.resources)

    Card(
        modifier = Modifier.fillMaxWidth()
        .clickable(onClick = { (onClick)?.invoke() }),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(modifier = Modifier.padding(AppSpacing.lg)) {

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(
                                    if (result.isSuccess) {
                                        successColor.copy(alpha = 0.15f)
                                    } else {
                                        errorColor.copy(alpha = 0.15f)
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(imageVector = if (result.isSuccess) {
                                    Icons.Outlined.CheckCircle
                                } else {
                                    Icons.Outlined.Close
                                }, contentDescription = null, modifier = Modifier.size(AppIcons.md), tint = if (result.isSuccess) successColor else errorColor)
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = result.sourceName,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontFamily = LocalAppFonts.current.body,
                                    fontWeight = FontWeight.Medium,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = if (result.isSuccess) successColor else errorColor,
                                    fontFamily = LocalAppFonts.current.body,
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(
                            horizontalAlignment = Alignment.End,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(pageSurfaceVariantColor())
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        text = result.getRespondTimeText(),
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = pageSecondaryTextColor(),
                                            fontFamily = LocalAppFonts.current.body,
                                        ),
                                    )
                                }

                                IconButton(onClick = onReCheck, modifier = Modifier.size(32.dp)) {
                                    Icon(imageVector = Icons.Outlined.Refresh, contentDescription = stringResource(R.string.check_source_recheck), modifier = Modifier.size(AppIcons.sm), tint = pageMutedIconTint())
                                }
                            }

                            if (result.errorType != ErrorType.NONE) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = getErrorTypeText(result.errorType),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = errorColor.copy(alpha = 0.8f),
                                        fontFamily = LocalAppFonts.current.body,
                                    ),
                                )
                            }

                            Row {
                                IconButton(onClick = onDebug, modifier = Modifier.size(32.dp)) {
                                    Icon(imageVector = Icons.Outlined.BugReport, contentDescription = stringResource(R.string.debug), modifier = Modifier.size(AppIcons.sm), tint = pageMutedIconTint())
                                }
                                IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
                                    Icon(imageVector = Icons.Outlined.Edit, contentDescription = stringResource(R.string.edit), modifier = Modifier.size(AppIcons.sm), tint = pageMutedIconTint())
                                }
                            }
                        }
                    }

        }
    }
}

@Composable
fun ResultDetailDialog(
    result: CheckResult,
    onDismiss: () -> Unit,
    onCopy: () -> Unit,
    onReCheck: () -> Unit,
    onEdit: () -> Unit,
    onDebug: () -> Unit,
) {
    val dialogContainerColor = checkSourceCardContainerColor()
    val statusText = result.getStatusText(LocalContext.current.resources)
    AlertDialog(
    onDismissRequest = onDismiss,
    title = {
        Text(text = result.sourceName, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {

                Column {
                    DetailLine(label = stringResource(R.string.check_source_status), value = statusText)
                    DetailLine(label = stringResource(R.string.check_source_response), value = result.getRespondTimeText())
                    if (result.errorType != ErrorType.NONE) {
                        DetailLine(label = stringResource(R.string.check_source_type), value = getErrorTypeText(result.errorType))
                    }
                    DetailLine(label = stringResource(R.string.check_source_address), value = result.sourceUrl)

                    Spacer(modifier = Modifier.height(AppSpacing.md))

                    // 复制/调试/编辑三个次级动作放内容区：五个按钮并排塞不进窄屏的按钮行
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    ) {
                        TextButton(onClick = onCopy, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.copy)) }
                        TextButton(onClick = onDebug, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.debug)) }
                        TextButton(onClick = onEdit, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.edit)) }
                    }
                }
    },
    dismissButton = {
        TextButton(onClick = onDismiss, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.close)) }
    },
    confirmButton = {
        TextButton(
                        onClick = onReCheck,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = pageAccentColor(),
                        ),
                    ) {
                        Text(text = stringResource(R.string.check_source_recheck))
                    }
    },
    containerColor = dialogContainerColor,
)
}

@Composable
fun SourcePickerDialog(
    sources: List<BookSource>,
    selectedUrls: Set<String>,
    onDismiss: () -> Unit,
    onToggleSource: (String) -> Unit,
    onSelectAll: () -> Unit,
    onClear: () -> Unit,
    onStart: () -> Unit,
) {
    val sourceDialogContainerColor = checkSourceCardContainerColor()
    val sourceDialogTextColor = MaterialTheme.colorScheme.onSurface
    val sourceDialogSecondaryTextColor = pageSecondaryTextColor()
    AlertDialog(
    onDismissRequest = onDismiss,
    title = {
        Text(text = stringResource(R.string.check_source_select_source), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.check_source_selected_count, selectedUrls.size, sources.size),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = sourceDialogSecondaryTextColor,
                                fontFamily = LocalAppFonts.current.body,
                            ),
                        )
                        Row {
                            TextButton(onClick = onSelectAll, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.select_all)) }
                            Spacer(modifier = Modifier.width(AppSpacing.xs))
                            TextButton(onClick = onClear, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.clear)) }
                        }
                    }

                    LazyColumn {
                        items(
                            items = sources,
                            key = { "${it.bookSourceUrl}_${it.bookSourceName}" },
                        ) { source ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onToggleSource(source.bookSourceUrl) }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(checked = selectedUrls.contains(source.bookSourceUrl), onCheckedChange = { onToggleSource(source.bookSourceUrl) })
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = source.bookSourceName,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            color = sourceDialogTextColor,
                                            fontFamily = LocalAppFonts.current.body,
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = source.bookSourceUrl,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = sourceDialogSecondaryTextColor,
                                            fontFamily = LocalAppFonts.current.body,
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
    },
    dismissButton = {
        TextButton(onClick = onDismiss, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.cancel)) }
    },
    confirmButton = {
        Button(onClick = onStart, modifier = Modifier.height(32.dp), enabled = selectedUrls.isNotEmpty()) { Text(text = stringResource(R.string.check_source_check)) }
    },
    containerColor = sourceDialogContainerColor,
)
}

@Composable
private fun DetailLine(label: String, value: String) {
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = label,
        style = MaterialTheme.typography.bodySmall.copy(
            color = pageSecondaryTextColor(),
            fontFamily = LocalAppFonts.current.body,
        ),
    )
    Text(
        text = value,
        style = MaterialTheme.typography.bodyMedium.copy(
            color = MaterialTheme.colorScheme.onSurface,
            fontFamily = LocalAppFonts.current.body,
        ),
    )
}

private fun CheckResult.toDetailText(resources: android.content.res.Resources): String = buildString {
    appendLine(sourceName)
    appendLine(sourceUrl)
    appendLine(getStatusText(resources))
    appendLine(getRespondTimeText())
    if (errorType != ErrorType.NONE) {
        appendLine(errorType.name)
    }
}

/**
 * 获取错误类型文本
 *
 * @param errorType 错误类型
 * @return 文本描述
 */
@Composable
fun getErrorTypeText(errorType: ErrorType): String = when (errorType) {
    ErrorType.NONE -> ""
    ErrorType.TIMEOUT -> stringResource(R.string.check_source_error_timeout)
    ErrorType.NETWORK_ERROR -> stringResource(R.string.check_source_error_network)
    ErrorType.PARSE_ERROR -> stringResource(R.string.check_source_error_parse)
    ErrorType.SCRIPT_ERROR -> stringResource(R.string.check_source_error_script)
    ErrorType.DOMAIN_ERROR -> stringResource(R.string.check_source_error_domain)
    ErrorType.SEARCH_ERROR -> stringResource(R.string.check_source_error_search)
    ErrorType.DISCOVERY_ERROR -> stringResource(R.string.check_source_error_discovery)
    ErrorType.INFO_ERROR -> stringResource(R.string.check_source_error_info)
    ErrorType.TOC_ERROR -> stringResource(R.string.check_source_error_toc)
    ErrorType.CONTENT_ERROR -> stringResource(R.string.check_source_error_content)
}

/**
 * 计算卡片背景色
 * 根据主题亮度自动调整透明度
 */
@Composable
fun checkSourceCardContainerColor(): Color {
    val background = MaterialTheme.colorScheme.background
    return if (background.luminance() < 0.18f) {
        lerp(
            MaterialTheme.colorScheme.surfaceContainerLow,
            MaterialTheme.colorScheme.surfaceVariant,
            0.72f,
        )
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.95f)
    }
}

/**
 * 计算卡片描边色。
 *
 * 浅色主题下返回 [Color.Transparent]（不画描边）而不是 null：卡片的
 * `borderColor = null` 表示用卡片默认描边色（outlineVariant），
 * 传 null 会凭空多出一条边。
 */
@Composable
fun checkSourceCardBorderColor(): Color {
    val background = MaterialTheme.colorScheme.background
    return if (background.luminance() < 0.18f) {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)
    } else {
        Color.Transparent
    }
}
