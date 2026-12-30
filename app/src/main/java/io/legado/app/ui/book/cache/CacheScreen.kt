@file:OptIn(ExperimentalMaterial3Api::class)

package io.legado.app.ui.book.cache
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.widget.components.M3RadioGroup
import io.legado.app.ui.widget.components.ScrollArea
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.widget.components.AppBookCover
import io.legado.app.ui.widget.components.AppSearchBar
import io.legado.app.ui.widget.components.navigationBarBottomInset
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import io.legado.app.ui.widget.components.M3Input
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Checkbox
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ripple
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import io.legado.app.ui.theme.appRadius
/**
 * 缓存 / 下载 / 导出页。
 *
 * 旧版是 `activity_cache_book.xml`（TitleBar 内嵌 SearchView + RecyclerView）+ `CacheAdapter`
 * + 两份菜单 XML + 三份命令式弹窗布局。这里换成一整屏声明式骨架：
 *
 * - 顶栏动作按语义拆成「批量下载（长按出两项范围）/ 分组 / 清空 / 溢出」四组下拉；
 * - 溢出菜单里的 6 个开关与 3 处摘要跟着 [CacheMenuState] 重组，不再在 `onMenuOpened`
 *   里手动改 `MenuItem.isChecked` / `title`；
 * - 7 类弹窗挂在 [CacheUiState.dialog] 上，`onConfirm` 不自动关窗，宿主校验通过才收口；
 * - 行只带画得出来的字段，实体回查与平台动作全在宿主。
 */
@Composable
fun CacheScreen(
    state: CacheUiState,
    actions: CacheActions,
    modifier: Modifier = Modifier,
) {
    CacheDialogs(state = state, actions = actions)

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
                    title = {
                        Column {
                            Text(text = stringResource(R.string.offline_cache), style = MaterialTheme.typography.titleLarge, maxLines = 1)
                            Text(text = state.subtitle, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = actions.onBack) {
                            Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                        }
                    },
                    actions = { CacheTopBarActions(state = state, actions = actions) },
                )
                AppSearchBar(
                    query = state.query,
                    onQueryChange = actions.onQueryChange,
                    hint = stringResource(R.string.action_search),
                )
            }
        },
    ) { paddingValues ->
        Box(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = navigationBarBottomInset),
            ) {
                items(state.rows, key = { it.bookUrl }) { row ->
                    CacheBookItem(row = row, actions = actions)
                }
            }
            if (state.rows.isEmpty()) {
                run {
                    val emptyModifier: Modifier = Modifier.align(Alignment.Center)
                    val emptyIcon: (@Composable () -> Unit)? = null
                    val emptyTitle: String? = stringResource(R.string.no_book)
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
    }
}

/** 顶栏四组动作；下载按钮长按出「从当前章节 / 全部章节」两个批量范围。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CacheTopBarActions(
    state: CacheUiState,
    actions: CacheActions,
) {
    var downloadRangeExpanded by remember { mutableStateOf(false) }
    var groupExpanded by remember { mutableStateOf(false) }
    var overflowExpanded by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(appRadius()))
                    .combinedClickable(
                        interactionSource = null,
                        indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                        onClick = actions.onToggleAllDownload,
                        onLongClick = { downloadRangeExpanded = true },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (state.downloadRunning) Icons.Outlined.CheckBoxOutlineBlank else Icons.Outlined.PlayArrow,
                    contentDescription = stringResource(
                        if (state.downloadRunning) R.string.stop else R.string.download_start,
                    ),
                )
            }
            DropdownMenu(expanded = downloadRangeExpanded, onDismissRequest = { downloadRangeExpanded = false }) {
                DropdownMenuItem(onClick = { actions.onDownloadRange(false) }, text = { Text(text = stringResource(R.string.menu_download_after)) })
                DropdownMenuItem(onClick = { actions.onDownloadRange(true) }, text = { Text(text = stringResource(R.string.menu_download_all)) })
            }
        }
        Box {
            IconButton(onClick = { groupExpanded = true }) {
                Icon(imageVector = Icons.Outlined.FolderOpen, contentDescription = stringResource(R.string.group))
            }
            DropdownMenu(expanded = groupExpanded, onDismissRequest = { groupExpanded = false }) {
                for (group in state.groups) {
                    DropdownMenuItem(onClick = { actions.onGroupSelect(group.id) }, text = { Text(text = group.name) })
                }
            }
        }
        IconButton(onClick = { actions.onMenuAction(CacheMenuAction.ClearAllCache) }) {
            Icon(imageVector = Icons.Outlined.Delete, contentDescription = stringResource(R.string.clear_cache))
        }
        Box {
            IconButton(onClick = { overflowExpanded = true }) {
                Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more_menu))
            }
            DropdownMenu(expanded = overflowExpanded, onDismissRequest = { overflowExpanded = false }) {
                DropdownMenuItem(onClick = { actions.onMenuAction(CacheMenuAction.ExportAll) }, text = { Text(text = stringResource(R.string.export_all)) })
                HorizontalDivider()
                DropdownMenuItem(text = { Text(stringResource(R.string.replace_purify)) }, leadingIcon = { Checkbox(checked = state.menu.exportUseReplace, onCheckedChange = null) }, onClick = { actions.onMenuAction(CacheMenuAction.ToggleReplace) })
                DropdownMenuItem(text = { Text(stringResource(R.string.custom_export_section)) }, leadingIcon = { Checkbox(checked = state.menu.enableCustomExport, onCheckedChange = null) }, onClick = { actions.onMenuAction(CacheMenuAction.ToggleCustomExport) })
                DropdownMenuItem(text = { Text(stringResource(R.string.export_to_web_dav)) }, leadingIcon = { Checkbox(checked = state.menu.exportToWebDav, onCheckedChange = null) }, onClick = { actions.onMenuAction(CacheMenuAction.ToggleWebDav) })
                DropdownMenuItem(text = { Text(stringResource(R.string.export_no_chapter_name)) }, leadingIcon = { Checkbox(checked = state.menu.exportNoChapterName, onCheckedChange = null) }, onClick = { actions.onMenuAction(CacheMenuAction.ToggleNoChapterName) })
                DropdownMenuItem(text = { Text(stringResource(R.string.export_pics_file)) }, leadingIcon = { Checkbox(checked = state.menu.exportPictureFile, onCheckedChange = null) }, onClick = { actions.onMenuAction(CacheMenuAction.TogglePicsFile) })
                DropdownMenuItem(text = { Text(stringResource(R.string.parallel_export_book)) }, leadingIcon = { Checkbox(checked = state.menu.parallelExportBook, onCheckedChange = null) }, onClick = { actions.onMenuAction(CacheMenuAction.ToggleParallelExport) })
                HorizontalDivider()
                DropdownMenuItem(onClick = { actions.onMenuAction(CacheMenuAction.ExportType) }, text = { Text(text = "${stringResource(R.string.export_type)}(${exportTypeName(state.menu.exportTypeIndex)})") })
                DropdownMenuItem(onClick = { actions.onMenuAction(CacheMenuAction.Charset) }, text = { Text(text = "${stringResource(R.string.export_charset)}(${state.menu.exportCharset})") })
                DropdownMenuItem(onClick = { actions.onMenuAction(CacheMenuAction.CacheRate) }, text = {
                    Text(
                        text = stringResource(R.string.cache_concurrent_rate) +
                            "(${state.menu.cacheRate ?: stringResource(R.string.text_default)})",
                    )
                })
                DropdownMenuItem(onClick = { actions.onMenuAction(CacheMenuAction.ExportFolder) }, text = { Text(text = stringResource(R.string.export_folder)) })
                DropdownMenuItem(onClick = { actions.onMenuAction(CacheMenuAction.ExportFileName) }, text = { Text(text = stringResource(R.string.export_file_name)) })
                DropdownMenuItem(onClick = { actions.onMenuAction(CacheMenuAction.Log) }, text = { Text(text = stringResource(R.string.log)) })
            }
        }
    }
}

private fun exportTypeName(index: Int): String = if (index == 1) "epub" else "txt"

/** 一行书：封面 + 书名/作者/缓存统计 + 下载、清缓存、导出 + 导出进度。 */
@Composable
private fun CacheBookItem(
    row: CacheBookRow,
    actions: CacheActions,
    modifier: Modifier = Modifier,
) {
    val fonts = LocalAppFonts.current
    val exportMsg = row.exportMsg
    val exportProgress = row.exportProgress
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
            verticalAlignment = Alignment.Top,
        ) {
            AppBookCover(
                modifier = Modifier.size(width = 44.dp, height = 60.dp),
                name = row.name,
                author = row.author,
                coverPath = row.coverPath,
                galleryIdentity = row.bookUrl,
                contentDescription = row.name,
                sourceOrigin = row.sourceOrigin,
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = AppSpacing.md),
            ) {
                Text(
                    text = row.name,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontFamily = fonts.body,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.author_show, row.author),
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = fonts.body,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = cacheSummary(row),
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = fonts.body,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (exportMsg != null) {
                    Text(
                        text = exportMsg,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = fonts.body,
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (exportProgress != null) {
                    LinearProgressIndicator(
                        progress = { exportProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = AppSpacing.sm),
                    )
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!row.isLocal) {
                        IconButton(onClick = { actions.onToggleDownload(row.bookUrl) }) {
                            Icon(imageVector = if (row.downloading) Icons.Outlined.CheckBoxOutlineBlank else Icons.Outlined.PlayArrow, contentDescription = stringResource(R.string.action_download), modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurface)
                        }
                        IconButton(onClick = { actions.onClearCache(row.bookUrl) }) {
                            Icon(imageVector = Icons.Outlined.Delete, contentDescription = stringResource(R.string.clear_cache), modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.error)
                        }
                    }
                    TextButton(onClick = { actions.onExport(row.bookUrl) }, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.export)) }
                }
            }
        }
        HorizontalDivider()
    }
}

@Composable
private fun cacheSummary(row: CacheBookRow): String = when {
    row.isLocal -> stringResource(R.string.local_book)
    !row.cacheLoaded -> stringResource(R.string.loading)
    else -> stringResource(R.string.download_count, row.cachedCount, row.totalChapterNum) +
        " · " + row.cacheSizeText
}

/** 7 类声明式弹窗；确认回调只交给宿主，是否收口由宿主决定。 */
@Composable
private fun CacheDialogs(
    state: CacheUiState,
    actions: CacheActions,
) {
    val fonts = LocalAppFonts.current
    when (val dialog = state.dialog) {
        null -> Unit

        is CacheDialog.ClearCache -> {
            AlertDialog(
                onDismissRequest = actions.onDismissDialog,
                title = {
                    Text(text = stringResource(R.string.clear_cache), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
                },
                text = {
                    Text(
                        text = stringResource(R.string.sure_clear_cache, dialog.name),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontFamily = fonts.body,
                        ),
                    )
                },
                dismissButton = {
                    TextButton(onClick = actions.onDismissDialog) {
                        Text(text = stringResource(R.string.cancel))
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { actions.onClearCacheConfirm(dialog.bookUrl) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                    ) {
                        Text(text = stringResource(R.string.confirm))
                    }
                },
            )
        }

        CacheDialog.ClearAllCache -> {
            AlertDialog(
                onDismissRequest = actions.onDismissDialog,
                title = {
                    Text(text = stringResource(R.string.clear_cache), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
                },
                text = {
                    Text(
                        text = stringResource(R.string.sure_clear_all_cache),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontFamily = fonts.body,
                        ),
                    )
                },
                dismissButton = {
                    TextButton(onClick = actions.onDismissDialog) {
                        Text(text = stringResource(R.string.cancel))
                    }
                },
                confirmButton = {
                    Button(
                        onClick = actions.onClearAllCacheConfirm,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                    ) {
                        Text(text = stringResource(R.string.confirm))
                    }
                },
            )
        }

        is CacheDialog.DownloadConfirm -> {
            AlertDialog(
                onDismissRequest = actions.onDismissDialog,
                title = {
                    Text(text = stringResource(R.string.draw), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
                },
                text = {
                    Text(
                        text = stringResource(R.string.sure_cache_book),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontFamily = fonts.body,
                        ),
                    )
                },
                dismissButton = {
                    TextButton(onClick = actions.onDismissDialog) {
                        Text(text = stringResource(R.string.cancel))
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { actions.onDownloadConfirm(dialog.all) },
                    ) {
                        Text(text = stringResource(R.string.confirm))
                    }
                },
            )
        }

        is CacheDialog.ExportFileName -> {
            CacheTextInputDialog(
                title = stringResource(R.string.export_file_name),
                message = stringResource(R.string.export_file_name_tip),
                initial = dialog.value,
                placeholder = "file name js",
                onConfirm = actions.onExportFileNameConfirm,
                onDismiss = actions.onDismissDialog,
            )
        }

        CacheDialog.ExportType -> {
            AlertDialog(
                onDismissRequest = actions.onDismissDialog,
                title = {
                    Text(text = stringResource(R.string.export_type), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
                },
                text = {
                    M3RadioGroup(
                        options = listOf("txt", "epub"),
                        selectedIndex = state.menu.exportTypeIndex,
                        onSelect = { index -> actions.onExportTypeConfirm(index) },
                    )
                },
                confirmButton = {
                    TextButton(onClick = actions.onDismissDialog) { Text(text = stringResource(R.string.confirm)) }
                },
            )
        }

        is CacheDialog.Charset -> {
            CacheTextInputDialog(
                title = stringResource(R.string.set_charset),
                message = null,
                initial = dialog.value,
                placeholder = "charset name",
                onConfirm = actions.onCharsetConfirm,
                onDismiss = actions.onDismissDialog,
            )
        }

        is CacheDialog.CacheRate -> {
            CacheTextInputDialog(
                title = stringResource(R.string.cache_concurrent_rate),
                message = stringResource(R.string.cache_rate_desc),
                initial = dialog.value,
                placeholder = stringResource(R.string.cache_rate_hint),
                onConfirm = actions.onCacheRateConfirm,
                onDismiss = actions.onDismissDialog,
            )
        }

        is CacheDialog.SectionExport -> {
            SectionExportDialog(dialog = dialog, actions = actions)
        }
    }
}

/** 文件名 JS / 字符集 / 并发率共用的单输入弹窗。 */
@Composable
private fun CacheTextInputDialog(
    title: String,
    message: String?,
    initial: String,
    placeholder: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val fonts = LocalAppFonts.current
    var text by remember(title, initial) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
        },
        text = {
            Column {
                if (message != null) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = fonts.body,
                        ),
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.md))
                }
                M3Input(value = text, onValueChange = { text = it }, placeholder = placeholder)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.cancel))
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(text) },
            ) {
                Text(text = stringResource(R.string.confirm))
            }
        },
    )
}

/**
 * 自定义章节导出。旧版 `dialog_select_section_export.xml` 里两套互斥勾选、
 * 三个输入框、JS 文件名预览都靠 View 监听器互改 enabled，这里改成单一声明式表单。
 */
@Composable
private fun SectionExportDialog(
    dialog: CacheDialog.SectionExport,
    actions: CacheActions,
) {
    val fonts = LocalAppFonts.current
    var allExport by remember(dialog) { mutableStateOf(false) }
    var fileName by remember(dialog) { mutableStateOf(dialog.fileName) }
    var size by remember(dialog) { mutableStateOf("1") }
    var scope by remember(dialog) { mutableStateOf("") }
    var preview by remember(dialog) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = actions.onDismissDialog,
        title = {
            Text(text = stringResource(R.string.select_section_export), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
        },
        text = {
            ScrollArea(
                modifier = Modifier.heightIn(max = 420.dp),
                // 面板内边距 16dp：把滚动条顶到面板边缘，输入框那圈 1dp 描边也不必再让位
                scrollbarOutset = AppSpacing.lg,
            ) {
                M3RadioGroup(
                    options = listOf(
                        stringResource(R.string.export_all),
                        stringResource(R.string.custom_export),
                    ),
                    selectedIndex = if (allExport) 0 else 1,
                    onSelect = { index -> allExport = index == 0 },
                )
                Spacer(modifier = Modifier.height(AppSpacing.md))
                Text(
                    text = stringResource(R.string.export_file_name),
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = fonts.body,
                    ),
                )
                M3Input(value = fileName, onValueChange = {
                    fileName = it
                    preview = null
                }, enabled = !allExport, placeholder = "js")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = {
                        preview = actions.onPreviewFileName(dialog.bookUrl, fileName)
                    }, modifier = Modifier.height(32.dp), enabled = !allExport) { Text(text = stringResource(R.string.result_analyzed)) }
                    if (preview != null) {
                        Spacer(modifier = Modifier.width(AppSpacing.sm))
                        Text(
                            text = preview.orEmpty(),
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontFamily = fonts.body,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(AppSpacing.sm))
                Text(
                    text = stringResource(R.string.file_contains_number),
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = fonts.body,
                    ),
                )
                M3Input(value = size, onValueChange = { size = it }, enabled = !allExport, placeholder = "1")
                Spacer(modifier = Modifier.height(AppSpacing.sm))
                Text(
                    text = stringResource(R.string.export_chapter_index),
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = fonts.body,
                    ),
                )
                M3Input(value = scope, onValueChange = { scope = it }, enabled = !allExport, placeholder = "1-5,8,10-18")
            }
        },
        dismissButton = {
            TextButton(onClick = actions.onDismissDialog) {
                Text(text = stringResource(R.string.cancel))
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    actions.onSectionExportConfirm(
                        dialog,
                        CacheSectionForm(allExport, fileName, size, scope),
                    )
                },
            ) {
                Text(text = stringResource(R.string.confirm))
            }
        },
    )
}
