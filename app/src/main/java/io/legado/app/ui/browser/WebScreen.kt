@file:OptIn(ExperimentalMaterial3Api::class)

package io.legado.app.ui.browser
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Scaffold
import androidx.compose.ui.graphics.Color
import io.legado.app.ui.theme.AppSpacing

import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import io.legado.app.R
import io.legado.app.ui.widget.components.M3ChoiceDialog
import io.legado.app.ui.widget.components.M3Input
import io.legado.app.ui.theme.LocalAppFonts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Checkbox
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults

/**
 * 内置浏览器页的 Compose 骨架：顶栏 + 溢出菜单 + 进度条 + 六类声明式弹窗。
 *
 * 内容区是宿主传进来的稳定 `FrameLayout`（内含 WebView 容器与全屏视频容器），
 * Compose 不碰 WebView 实例，也不参与它的 forward/back 历史。
 */
@Composable
fun WebScreen(
    state: WebUiState,
    actions: WebActions,
    webContentRoot: View,
    modifier: Modifier = Modifier,
) {
    WebDialogs(state = state, actions = actions)

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = modifier,
        topBar = {
            if (state.topBarVisible) {
                Column {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        ),
                        title = {
                            Column {
                                Text(text = state.title.ifBlank { stringResource(R.string.loading) }, style = MaterialTheme.typography.titleLarge, maxLines = 1)
                                Text(text = state.subtitle.orEmpty(), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                        },
                        navigationIcon = {
                            IconButton(onClick = actions.onBack) {
                                Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                            }
                        },
                        actions = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                WebTopBarActions(state = state, actions = actions)
                            }
                        },
                    )
                    if (state.progressVisible) {
                        LinearProgressIndicator(
                            progress = { state.progress / 100f },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        },
    ) { paddingValues ->
        Box(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
            AndroidView(
                factory = { webContentRoot },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** 顶栏常驻三项 + 溢出菜单；旧版十项 XML 菜单按语义拆成常驻按钮与下拉项。 */
@Composable
private fun WebTopBarActions(
    state: WebUiState,
    actions: WebActions,
) {
    var overflowExpanded by remember { mutableStateOf(false) }
    IconButton(onClick = actions.onRefresh) {
        Icon(imageVector = Icons.Outlined.Refresh, contentDescription = stringResource(R.string.refresh))
    }
    IconButton(onClick = actions.onQueryContent) {
        Icon(imageVector = Icons.Outlined.Search, contentDescription = stringResource(R.string.query_content))
    }
    IconButton(onClick = actions.onConfirm) {
        Icon(imageVector = Icons.Outlined.Check, contentDescription = stringResource(R.string.confirm))
    }
    Box {
        IconButton(onClick = { overflowExpanded = true }) {
            Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more_menu))
        }
        DropdownMenu(expanded = overflowExpanded, onDismissRequest = { overflowExpanded = false }) {
            DropdownMenuItem(onClick = actions.onOpenInBrowser, text = { Text(text = stringResource(R.string.open_in_browser)) })
            DropdownMenuItem(onClick = actions.onCopyUrl, text = { Text(text = stringResource(R.string.copy_url)) })
            DropdownMenuItem(onClick = actions.onViewCookie, text = { Text(text = stringResource(R.string.view_cookie)) })
            DropdownMenuItem(text = { Text(stringResource(R.string.show_web_log)) }, leadingIcon = { Checkbox(checked = state.showWebLog, onCheckedChange = null) }, onClick = { actions.onShowWebLogChange(!state.showWebLog) })
            DropdownMenuItem(onClick = actions.onToggleFullScreen, text = { Text(text = stringResource(R.string.full_screen)) })
            if (state.hasSource) {
                HorizontalDivider()
                DropdownMenuItem(onClick = actions.onDisableSource, text = { Text(text = stringResource(R.string.disable_source)) })
                DropdownMenuItem(onClick = actions.onDeleteSource, text = { Text(text = stringResource(R.string.delete_source)) })
            }
        }
    }
}

@Composable
private fun WebDialogs(
    state: WebUiState,
    actions: WebActions,
) {
    val bodyStyle = MaterialTheme.typography.bodyMedium.copy(
        color = MaterialTheme.colorScheme.onSurface,
        fontFamily = LocalAppFonts.current.body,
    )
    when (val dialog = state.dialog) {
        null -> Unit

        is WebDialog.QueryContent -> {
            var query by remember { mutableStateOf("") }
            val focusRequester = remember { FocusRequester() }
            LaunchedEffect(Unit) { focusRequester.requestFocus() }
            AlertDialog(
                onDismissRequest = actions.onDismissDialog,
                title = {
                    Text(text = stringResource(R.string.query_content), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
                },
                text = {
                    M3Input(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = stringResource(R.string.query_hint),
                        focusRequester = focusRequester,
                    )
                },
                dismissButton = {
                    TextButton(onClick = actions.onDismissDialog) {
                        Text(text = stringResource(R.string.cancel))
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { actions.onSearchInPage(query.trim()) },
                    ) {
                        Text(text = stringResource(R.string.confirm))
                    }
                },
            )
        }

        is WebDialog.DeleteSource -> {
            AlertDialog(
                onDismissRequest = actions.onDismissDialog,
                title = {
                    Text(text = stringResource(R.string.draw), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
                },
                text = {
                    Text(
                        text = stringResource(R.string.sure_del) + "\n" + state.sourceName,
                        style = bodyStyle,
                    )
                },
                dismissButton = {
                    TextButton(onClick = actions.onDismissDialog) {
                        Text(text = stringResource(R.string.cancel))
                    }
                },
                confirmButton = {
                    Button(
                        onClick = actions.onDeleteSourceConfirm,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                    ) {
                        Text(text = stringResource(R.string.delete))
                    }
                },
            )
        }

        is WebDialog.OpenExternal -> {
            AlertDialog(
                onDismissRequest = actions.onDismissDialog,
                title = {
                    Text(text = stringResource(R.string.jump_to_another_app), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
                },
                text = {
                    Text(text = dialog.url.toString(), style = bodyStyle)
                },
                dismissButton = {
                    TextButton(onClick = actions.onDismissDialog) {
                        Text(text = stringResource(R.string.cancel))
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { actions.onOpenExternal(dialog.url) },
                    ) {
                        Text(text = stringResource(R.string.confirm))
                    }
                },
            )
        }

        is WebDialog.DownloadFile -> {
            AlertDialog(
                onDismissRequest = actions.onDismissDialog,
                title = {
                    Column {
                        Text(text = dialog.fileName, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
                        Spacer(Modifier.height(AppSpacing.xxs))
                        Text(text = stringResource(R.string.action_download), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                    }
                },
                text = {
                    Text(text = dialog.url, style = bodyStyle)
                },
                dismissButton = {
                    TextButton(onClick = actions.onDismissDialog) {
                        Text(text = stringResource(R.string.cancel))
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            actions.onDownloadFile(dialog.url, dialog.fileName)
                        },
                    ) {
                        Text(text = stringResource(R.string.action_download))
                    }
                },
            )
        }

        is WebDialog.SaveImage -> {
            M3ChoiceDialog(
                title = stringResource(R.string.action_save),
                options = listOf(
                    stringResource(R.string.action_save),
                    stringResource(R.string.select_folder),
                ),
                selectedIndex = -1,
                onSelect = { index ->
                    if (index == 0) {
                        actions.onSaveImage(dialog.webPic)
                    } else {
                        actions.onSelectSaveFolder()
                    }
                },
                onDismissRequest = actions.onDismissDialog,
            )
        }
    }
}
