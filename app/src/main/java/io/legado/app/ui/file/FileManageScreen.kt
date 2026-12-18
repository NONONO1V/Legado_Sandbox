@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.file
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.legado.app.R
import io.legado.app.ui.file.components.FileList
import io.legado.app.ui.file.components.PathBreadcrumb
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.pageTopBarBackground
import io.legado.app.ui.theme.pageTopBarColors
import io.legado.app.ui.widget.components.AppSearchBar
import io.legado.app.ui.shwidget.ConfirmDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.Text
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.TopAppBarDefaults

/**
 * 文件管理主界面 (Compose 版本)
 *
 * 功能：
 * - 显示文件和文件夹列表
 * - 支持进入子目录、返回上级目录
 * - 路径导航条可点击跳转
 * - 搜索过滤文件
 * - 点击文件可打开，长按可删除
 */
@Composable
fun FileManageScreen(
    viewModel: FileManageViewModel,
    initialPath: String? = null,
    onBackClick: () -> Unit,
) {
    // 从 ViewModel 收集状态
    val files by viewModel.files.collectAsStateWithLifecycle()
    val subDocs by viewModel.subDocsFlow.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()

    // UI 状态（承载删除确认 Dialog 显隐，state-events.md §4.5）
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val topBarColors = pageTopBarColors()

    LaunchedEffect(initialPath) {
        initialPath?.let { viewModel.openPath(it) }
    }

    // 返回键拦截：有 Dialog 时先关闭 Dialog，无则正常返回（§4.5）
    val hasDialog = uiState.dialog != null
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    DisposableEffect(hasDialog, backDispatcher) {
        val callback = object : OnBackPressedCallback(hasDialog) {
            override fun handleOnBackPressed() = viewModel.dismissDialog()
        }
        backDispatcher?.addCallback(callback)
        onDispose { callback.remove() }
    }

    // 删除确认对话框（UiState 条件渲染）
    when (val dialog = uiState.dialog) {
        is FileDialogState.DeleteConfirm -> DeleteConfirmDialog(
            fileName = dialog.file.name,
            onConfirm = { viewModel.confirmDelete(dialog.file) },
            onDismiss = { viewModel.dismissDialog() },
        )
        null -> Unit
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            // 顶栏与搜索栏连体渲染，背景由外层容器统一承载（theme-styles.md §14.2）
            Column(modifier = Modifier.pageTopBarBackground(topBarColors)) {
                TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        ),
                        title = { Text(text = stringResource(R.string.file_manage), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                        navigationIcon = {
                            IconButton(onClick = onBackClick) {
                                Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                            }
                        },
                        actions = {
                                        IconButton(onClick = { viewModel.copyCurrentPath() }) {
                                            Icon(imageVector = Icons.Outlined.ContentCopy, contentDescription = stringResource(R.string.copy_current_path))
                                        }
                                    },
                    )
                // 搜索栏
                AppSearchBar(
                    query = searchQuery,
                    onQueryChange = { viewModel.updateSearchQuery(it) },
                    hint = "${stringResource(R.string.screen)} • ${stringResource(R.string.file_manage)}",
                    showClearButton = false,
                )
            }
        },
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            // 底部导航栏 inset 由 FileList 的 contentPadding 承担，
            // 这里不再叠一层 navigationBarsPadding()（会变成双份留白）
        ) {
            // 路径导航条
            PathBreadcrumb(
                subDocs = subDocs,
                onRootClick = { viewModel.goToRoot() },
                onPathClick = { index -> viewModel.goToPath(index) },
            )

            // 文件列表或空提示
            if (files.isEmpty()) {
                EmptyMessage()
            } else {
                FileList(
                    files = files,
                    currentDir = viewModel.currentDir,
                    onFileClick = { file ->
                        when {
                            file == viewModel.currentDir -> viewModel.gotoParentDir() // 点击 ".." 返回上级
                            file.isDirectory -> viewModel.enterDir(file) // 进入文件夹
                            else -> viewModel.openFile(file) // 打开文件
                        }
                    },
                    onFileLongClick = { file ->
                        if (file != viewModel.currentDir) {
                            viewModel.requestDelete(file)
                        }
                    },
                )
            }
        }
    }
}

/**
 * 空提示
 * 当文件列表为空时显示
 *
 * 空态只保留图标 + 标题 + 描述 + 操作区（theme-styles.md §7.12.2）：原来这页是一行居中灰字，
 * 与其它管理页的 48dp 插图空态不是一套。
 */
@Composable
private fun EmptyMessage() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        run {
            val emptyModifier: Modifier = Modifier
            val emptyIcon: (@Composable () -> Unit)? = {
                Icon(imageVector = Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(AppDimens.emptyStateIconSize), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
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
    }
}

/**
 * 删除确认对话框
 */
@Composable
private fun DeleteConfirmDialog(
    fileName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    ConfirmDialog(
        title = stringResource(R.string.delete),
        text = stringResource(R.string.file_delete_confirm, fileName),
        confirmText = stringResource(R.string.delete),
        destructive = true,
        onConfirm = onConfirm,
        onDismissRequest = onDismiss,
    )
}
