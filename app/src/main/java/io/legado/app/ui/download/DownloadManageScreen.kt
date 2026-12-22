@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.legado.app.ui.download

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.legado.app.R
import io.legado.app.service.DownloadStatus
import io.legado.app.service.isInProgress
import io.legado.app.ui.download.components.DownloadTaskCard
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.widget.components.navigationBarBottomInset
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults

/**
 * 下载管理主界面
 * 显示下载任务列表，支持取消、重试、清除等操作
 *
 * M3 → Sh* 迁移（2026-10-16）：原顶栏 + `TabRow` + `Badge` + `MaterialTheme`
 * 全部换成 M3 原生组件；顶栏自画背景，Tab 行用原生标签栏自己的灰槽底，两者不再共连体背景。
 */
@Composable
fun DownloadManageScreen(
    viewModel: DownloadManageViewModel,
    onBackClick: () -> Unit,
) {
    val allTasks by viewModel.tasks.collectAsStateWithLifecycle()
    val filteredTasks by viewModel.filteredTasks.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val downloadsDirPath by viewModel.downloadsDirPath.collectAsStateWithLifecycle()

    val activeCount = allTasks.count { it.status.isInProgress }
    val completedCount = allTasks.count { it.status == DownloadStatus.SUCCESSFUL }
    val failedCount = allTasks.count { it.status == DownloadStatus.FAILED }

    val tabs = DownloadTab.values()
    val tabLabels = tabs.map { stringResource(it.labelRes) }
    val tabCounts = tabs.map { tab ->
        when (tab) {
            DownloadTab.IN_PROGRESS -> activeCount
            DownloadTab.COMPLETED -> completedCount
            DownloadTab.FAILED -> failedCount
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            // 顶栏自画背景（原生顶栏默认），Tab 行用标签栏自己的灰槽底，不再共连体背景
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    title = {
                        Column {
                            Text(text = stringResource(R.string.download_manage_title), style = MaterialTheme.typography.titleLarge, maxLines = 1)
                            Text(
                                text = if (allTasks.isNotEmpty()) {
                                    stringResource(
                                        R.string.download_manage_stats,
                                        activeCount,
                                        completedCount,
                                        failedCount,
                                    )
                                } else {
                                    ""
                                },
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBackClick) {
                            Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                        }
                    },
                    actions = {
                        IconButton(onClick = { viewModel.clearCompletedTasks() }) {
                            Icon(imageVector = Icons.Outlined.Delete, contentDescription = stringResource(R.string.download_manage_clear_completed))
                        }
                    },
                )
                PrimaryScrollableTabRow(
                    selectedTabIndex = tabs.indexOf(selectedTab),
                    // 与存储管理 / 编辑配色页同口径：Tab 上下各留 manageTabTopPadding(10dp)；
                    // 水平仍跟本页卡片走 screenPadding(16dp)。Tab 在 topBar 里，补 bottom
                    // 会撑高 topBar，列表的 top 就归 0，避免叠成 10+12dp。
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = AppDimens.screenPadding,
                            vertical = AppDimens.manageTabTopPadding,
                        ),
                    edgePadding = 0.dp,
                ) {
                    tabLabels.forEachIndexed { index, label ->
                        val count = tabCounts[index]
                        Tab(
                            selected = index == tabs.indexOf(selectedTab),
                            onClick = { viewModel.selectTab(tabs[index]) },
                            text = {
                                Text(
                                    text = if (count > 0) "$label ($count)" else label,
                                    maxLines = 1,
                                )
                            },
                        )
                    }
                }
            }
        },
    ) { paddingValues ->
        Column(modifier = Modifier.padding(paddingValues)) {
            // 任务列表或空状态
            if (filteredTasks.isEmpty()) {
                val (emptyTitleRes, emptySubtitleRes) = when (selectedTab) {
                    DownloadTab.IN_PROGRESS -> R.string.download_empty_in_progress_title to R.string.download_empty_in_progress_subtitle
                    DownloadTab.COMPLETED -> R.string.download_empty_completed_title to R.string.download_empty_completed_subtitle
                    DownloadTab.FAILED -> R.string.download_empty_failed_title to R.string.download_empty_failed_subtitle
                }
                // 空态只保留图标 + 标题 + 描述 + 操作区（theme-styles.md §7.12.2）：图标统一 48dp，
                // 不再自搓「64dp 图标 + 两行 BasicText」
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    run {
                        val emptyModifier: Modifier = Modifier
                        val emptyIcon: (@Composable () -> Unit)? = {
                            Icon(imageVector = Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(AppDimens.emptyStateIconSize), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        val emptyTitle: String? = stringResource(emptyTitleRes)
                        val emptyDescription: String? = stringResource(emptySubtitleRes)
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
                            // 空状态展示下载目录路径，方便用户定位文件（上游功能）
                            Spacer(modifier = Modifier.height(AppSpacing.sm))
                            Text(
                                text = stringResource(R.string.download_path_display, downloadsDirPath),
                                style = MaterialTheme.typography.bodySmall.copy(textAlign = TextAlign.Center),
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            )
                            if (emptyActions != null) {
                                Spacer(modifier = Modifier.height(AppSpacing.lg))
                                emptyActions()
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(
                        // Tab 的 bottom(10dp) 已承担与首卡的区段间隔，列表 top 归 0；
                        // 底部只加导航栏 inset，不再叠 screenPadding + inset 的双份留白。
                        bottom = navigationBarBottomInset,
                        start = AppDimens.screenPadding,
                        end = AppDimens.screenPadding,
                    ),
                    verticalArrangement = Arrangement.spacedBy(AppDimens.cardSpacing),
                ) {
                    items(filteredTasks, key = { it.id }) { task ->
                        DownloadTaskCard(
                            task = task,
                            onCancelClick = { viewModel.cancelDownload(task.id) },
                            onRetryClick = { viewModel.retryDownload(task.id) },
                            onOpenFileClick = { viewModel.openFile(task.id) },
                            onOpenFolderClick = { viewModel.openFolder() },
                            onCopyPathClick = { viewModel.copyPath(task.id) },
                        )
                    }
                    // 尾部不再补 Spacer：底部留白由列表 contentPadding 的 navigationBarBottomInset 承担
                }
            }
        }
    }
}
