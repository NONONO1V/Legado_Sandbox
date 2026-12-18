@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.rss.read
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.ExperimentalMaterial3Api

import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.legado.app.R
import androidx.compose.material3.LocalContentColor
import io.legado.app.ui.widget.components.M3Input
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults

/** 进度线高度：进度条默认 4dp 对阅读页太重，压到 2dp 当细线用 */
private val ProgressLineHeight = 2.dp

/**
 * 订阅文章阅读页（`ReadRssActivity`）的 Compose 骨架。
 *
 * 内容区是宿主传进来的稳定 `FrameLayout`（内含 WebView 与网页全屏视频两个容器）：
 * Compose 不碰 WebView 实例，也不参与它的前进后退历史——与内置浏览器
 * [io.legado.app.ui.browser.WebScreen] 同一套路。
 *
 * 顶栏按旧版菜单（`menu/rss_read.xml`）的 `showAsAction` 拆分：刷新 / 页内查找 / 收藏
 * 三个常驻按钮，其余进溢出菜单；收藏按钮取色跟随状态（已收藏用主色），
 * 朗读项文案随播放态切换（对齐旧版 `setIcon`/`setTitle` 的两态更新）。
 *
 * @param state 顶栏、进度线、查找栏的可画状态
 * @param actions 写操作（一律回宿主）
 * @param webContentRoot 宿主构造的 WebView 与全屏视频容器根
 */
@Composable
fun ReadRssScreen(
    state: ReadRssUiState,
    actions: ReadRssActions,
    webContentRoot: View,
    modifier: Modifier = Modifier,
) {
    // 系统返回要先退查找栏、再退全屏、再退网页历史，最后才关页；这些判断要读 WebView，
    // 因此整棵树留在宿主，这里只透传（顶栏返回是另一条路：直接关页）
    BackHandler { actions.onSystemBack() }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = modifier,
        topBar = {
            // 网页全屏视频播放时收起顶栏，内容区才能铺满整屏（旧版把 ll_view 置 INVISIBLE）
            if (state.topBarVisible) {
                Column {
                    ReadRssTopBar(state = state, actions = actions)
                    // 旧版进度条是自绘 View，进度 0 时宽度为 0（看不见）；进度条带底色轨道，
                    // 0 进度也画会多出一条横线，所以等第一个进度事件到了再出
                    if (state.progressVisible && state.progress > 0) {
                        // 进度是 0-100 的整数跳变，直接画会一格一格地窜
                        val fraction by animateFloatAsState(
                            targetValue = state.progress / 100f,
                            animationSpec = tween(durationMillis = 220),
                            label = "rssReadProgress",
                        )
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(ProgressLineHeight),
                        )
                    }
                }
            }
        },
    ) { paddingValues ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(paddingValues)
                // 旧版给根布局补的是「系统栏与输入法里更大的那个底边距」：导航条要留白，
                // 输入法弹出时整块内容上移，查找栏才不会被键盘盖住
                .navigationBarsPadding()
                .imePadding(),
        ) {
            AndroidView(
                factory = { webContentRoot },
                modifier = Modifier.fillMaxSize(),
            )
            if (state.findBarVisible) {
                ReadRssFindBar(
                    state = state,
                    actions = actions,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }
}

@Composable
private fun ReadRssTopBar(
    state: ReadRssUiState,
    actions: ReadRssActions,
) {

    var menuOpen by remember { mutableStateOf(false) }

    TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
            title = { Text(text = state.title.ifBlank { stringResource(R.string.loading) }, style = MaterialTheme.typography.titleLarge, maxLines = 1) },
            navigationIcon = {
                IconButton(onClick = actions.onBack) {
                    Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back), modifier = Modifier.size(AppIcons.lg))
                }
            },
            actions = {
                IconButton(onClick = actions.onRefresh) {
                    Icon(imageVector = Icons.Outlined.Refresh, contentDescription = stringResource(R.string.refresh), modifier = Modifier.size(AppIcons.lg))
                }
                IconButton(onClick = actions.onOpenFind) {
                    Icon(imageVector = Icons.Outlined.Search, contentDescription = stringResource(R.string.query_content), modifier = Modifier.size(AppIcons.lg))
                }
                IconButton(onClick = actions.onFavorite) {
                    Icon(
                        imageVector = Icons.Outlined.Star,
                        contentDescription = stringResource(R.string.favorite),
                        // 已收藏用主色，未收藏跟随顶栏前景色（Lucide 只有描边星，靠取色区分两态）
                        tint = if (state.isFavorite) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            LocalContentColor.current
                        },
                        modifier = Modifier.size(AppIcons.lg),
                    )
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more_menu), modifier = Modifier.size(AppIcons.lg))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(onClick = {
                                menuOpen = false
                                actions.onShare()
                            }, text = { Text(text = stringResource(R.string.share)) })
                        DropdownMenuItem(onClick = {
                                menuOpen = false
                                actions.onReadAloud()
                            }, text = { Text(text = stringResource(
                                if (state.ttsPlaying) R.string.aloud_stop else R.string.read_aloud,
                            )) })
                        if (state.canLogin) {
                            DropdownMenuItem(onClick = {
                                    menuOpen = false
                                    actions.onLogin()
                                }, text = { Text(text = stringResource(R.string.login)) })
                        }
                        HorizontalDivider()
                        DropdownMenuItem(onClick = {
                                menuOpen = false
                                actions.onOpenInBrowser()
                            }, text = { Text(text = stringResource(R.string.open_in_browser)) })
                        DropdownMenuItem(onClick = {
                                menuOpen = false
                                actions.onReadRecord()
                            }, text = { Text(text = stringResource(R.string.read_record)) })
                        DropdownMenuItem(onClick = {
                                menuOpen = false
                                actions.onEditSource()
                            }, text = { Text(text = stringResource(R.string.edit_source)) })
                        DropdownMenuItem(onClick = {
                                menuOpen = false
                                actions.onViewCookie()
                            }, text = { Text(text = stringResource(R.string.view_cookie)) })
                        DropdownMenuItem(onClick = {
                                menuOpen = false
                                actions.onShowLog()
                            }, text = { Text(text = stringResource(R.string.log)) })
                        DropdownMenuItem(onClick = {
                                menuOpen = false
                                actions.onToggleWebDebug()
                            }, text = { Text(text = stringResource(R.string.web_debug)) })
                    }
                }
            },
        )
}

/**
 * 页内查找栏（旧版 `find_bar`）。
 *
 * 只在 [ReadRssUiState.findBarVisible] 时出现，浮在内容区底部：打开即抢焦点并拉起输入法，
 * 输入法动作键是「搜索」（旧版 `imeOptions=actionSearch`），命中数由宿主的 JS 回调写入
 * [ReadRssUiState.findCountText]。
 */
@Composable
private fun ReadRssFindBar(
    state: ReadRssUiState,
    actions: ReadRssActions,
    modifier: Modifier = Modifier,
) {

    val focusRequester = remember { FocusRequester() }

    // 输入框拿到焦点就会自己拉起输入法（旧版是 showSoftInput），无需再手动 show
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    Column(modifier.fillMaxWidth()) {
        HorizontalDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            M3Input(
                value = state.findQuery,
                onValueChange = actions.onFindQueryChange,
                modifier = Modifier.weight(1f),
                placeholder = stringResource(R.string.query_hint),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { actions.onFindSubmit() }),
                focusRequester = focusRequester,
            )
            Text(
                text = state.findCountText,
                modifier = Modifier
                    .widthIn(min = 40.dp)
                    .padding(horizontal = AppSpacing.xs),
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = LocalAppFonts.current.body,
                ),
                maxLines = 1,
            )
            IconButton(onClick = actions.onFindPrev) {
                Icon(imageVector = Icons.Outlined.ExpandLess, contentDescription = stringResource(R.string.find_prev_match), modifier = Modifier.size(AppIcons.md))
            }
            IconButton(onClick = actions.onFindNext) {
                Icon(imageVector = Icons.Outlined.ExpandMore, contentDescription = stringResource(R.string.find_next_match), modifier = Modifier.size(AppIcons.md))
            }
            IconButton(onClick = actions.onCloseFind) {
                Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.close), modifier = Modifier.size(AppIcons.md))
            }
        }
    }
}
