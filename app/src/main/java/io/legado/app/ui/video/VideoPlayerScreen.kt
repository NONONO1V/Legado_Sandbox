@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.video
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.material3.Scaffold
import androidx.compose.ui.graphics.Color
import io.legado.app.ui.theme.appRadius
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import io.legado.app.R
import io.legado.app.data.entities.BookChapter
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ripple
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.video.player.VideoPlayer
import io.legado.app.ui.widget.components.AppBookCover
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.List
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults

/** 章节 chip 尺寸（对齐旧 `item_video_chapter.xml`：100×50dp） */
private val EpisodeChipWidth = 100.dp
private val EpisodeChipHeight = 50.dp

/** 卷 chip 尺寸（对齐旧 `item_video_chapter_volume.xml`：80×40dp） */
private val VolumeChipWidth = 80.dp
private val VolumeChipHeight = 40.dp

/**
 * 视频播放页（`VideoPlayerActivity`）的 Compose 骨架。
 *
 * 播放器本身是 gsy 的长命 View（`VideoPlayer` 里是 ExoPlayer、弹幕、自绘控制条、全屏克隆），
 * Compose 不接管它：宿主把实例与简介容器传进来，这里只用 [AndroidView] 摆放。
 * 与内置浏览器（[io.legado.app.ui.browser.WebScreen]）、订阅文章阅读页同一套路。
 *
 * 顶栏按旧版 `menu/video_play.xml` 拆分：`showAsAction` 为 `always` / `ifRoom` 的四项
 * （自定义按钮、收藏、悬浮窗、缓存）留常驻图标位，其余六项进溢出菜单。
 * 旧版靠 `onPrepareOptionsMenu` / `onMenuOpened` 现算的可见性，这里改由
 * [VideoPlayerUiState] 上的布尔字段驱动——快照在宿主每次改完 `VideoPlay` 后统一刷新。
 *
 * @param state 顶栏、播放器高度、信息区与章节条的可画状态
 * @param actions 写操作（一律回宿主）
 * @param playerView 宿主持有的 gsy 播放器实例
 * @param introContainer 宿主持有的简介容器（内含 `ScrollTextView` 或内联 WebView）
 */
@Composable
fun VideoPlayerScreen(
    state: VideoPlayerUiState,
    actions: VideoPlayerActions,
    playerView: VideoPlayer,
    introContainer: View,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = modifier,
        topBar = {
            // 全屏时收起顶栏：旧版是 supportActionBar?.hide()，全屏画面由 gsy 自己的
            // 窗口层克隆实例铺满，Compose 这边只要不占位
            if (!state.fullScreen) {
                VideoPlayerTopBar(state = state, actions = actions)
            }
        },
    ) { paddingValues ->
        Column(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
            // 高度由状态驱动：AndroidView 会用自己的父约束覆盖 View 的 layoutParams，
            // 旧版那种「直接改 playerView.layoutParams.height」在 Compose 里不生效
            AndroidView(
                factory = { playerView },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(state.playerHeight),
            )
            // 全屏画面由 gsy 在自己的窗口层挂克隆实例铺满，Compose 这边只收起附属区
            if (!state.fullScreen) {
                if (state.quickJumpVisible) {
                    QuickJumpButtons(
                        modifier = Modifier.padding(
                            horizontal = AppSpacing.md,
                            vertical = AppSpacing.xs,
                        ),
                        enabled = true,
                        minutesA = state.quickJumpMinutesA,
                        minutesB = state.quickJumpMinutesB,
                        onBackA = { actions.onQuickJump(-state.quickJumpMinutesA) },
                        onBackB = { actions.onQuickJump(-state.quickJumpMinutesB) },
                        onForwardB = { actions.onQuickJump(state.quickJumpMinutesB) },
                        onForwardA = { actions.onQuickJump(state.quickJumpMinutesA) },
                    )
                }
                if (state.hasBook) {
                    VideoBookInfo(
                        state = state,
                        introContainer = introContainer,
                        modifier = Modifier.weight(1f),
                    )
                    VideoEpisodeBar(state = state, actions = actions)
                }
            }
        }
    }
}

@Composable
private fun VideoPlayerTopBar(
    state: VideoPlayerUiState,
    actions: VideoPlayerActions,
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
                if (state.customButtonVisible) {
                    IconButton(onClick = { actions.onMenuAction(VideoMenuAction.CustomButton) }) {
                        Icon(imageVector = Icons.Outlined.AutoAwesome, contentDescription = stringResource(R.string.custom_button), modifier = Modifier.size(AppIcons.lg))
                    }
                }
                if (state.favoriteVisible) {
                    IconButton(onClick = { actions.onMenuAction(VideoMenuAction.Favorite) }) {
                        Icon(
                            imageVector = Icons.Outlined.Star,
                            contentDescription = stringResource(
                                if (state.isFavorite) R.string.in_favorites else R.string.out_favorites,
                            ),
                            // Lucide 只有描边星，两态靠取色区分：已收藏用主色，未收藏跟随顶栏前景色
                            tint = if (state.isFavorite) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                LocalContentColor.current
                            },
                            modifier = Modifier.size(AppIcons.lg),
                        )
                    }
                }
                IconButton(onClick = { actions.onMenuAction(VideoMenuAction.FloatWindow) }) {
                    Icon(imageVector = Icons.Outlined.OpenInNew, contentDescription = stringResource(R.string.float_window), modifier = Modifier.size(AppIcons.lg))
                }
                if (state.cacheVisible) {
                    IconButton(onClick = { actions.onMenuAction(VideoMenuAction.VideoCache) }) {
                        Icon(imageVector = Icons.Outlined.SaveAlt, contentDescription = stringResource(R.string.offline_cache), modifier = Modifier.size(AppIcons.lg))
                    }
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more_menu), modifier = Modifier.size(AppIcons.lg))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(onClick = {
                                menuOpen = false
                                actions.onMenuAction(VideoMenuAction.Settings)
                            }, text = { Text(text = stringResource(R.string.config_settings)) })
                        if (state.loginVisible) {
                            DropdownMenuItem(onClick = {
                                    menuOpen = false
                                    actions.onMenuAction(VideoMenuAction.Login)
                                }, text = { Text(text = stringResource(R.string.login)) })
                        }
                        HorizontalDivider()
                        DropdownMenuItem(onClick = {
                                menuOpen = false
                                actions.onMenuAction(VideoMenuAction.CopyUrl)
                            }, text = { Text(text = stringResource(R.string.copy_play_url)) })
                        DropdownMenuItem(onClick = {
                                menuOpen = false
                                actions.onMenuAction(VideoMenuAction.OpenOtherPlayer)
                            }, text = { Text(text = stringResource(R.string.open_other_video_player)) })
                        DropdownMenuItem(onClick = {
                                menuOpen = false
                                actions.onMenuAction(VideoMenuAction.EditSource)
                            }, text = { Text(text = stringResource(R.string.edit_book_source)) })
                        DropdownMenuItem(onClick = {
                                menuOpen = false
                                actions.onMenuAction(VideoMenuAction.Log)
                            }, text = { Text(text = stringResource(R.string.log)) })
                    }
                }
            },
        )
}

/**
 * 封面 + 书名 + 作者 + 简介（旧版布局里的 `data` 区）。
 *
 * 简介容器整块留给宿主：内容可能是 `ScrollTextView`（自己带惯性滚动），也可能是内联 WebView
 * （`<useweb>` 简介），两者都没法用 Compose 重画，只能把它摆进 `weight` 里。
 */
@Composable
private fun VideoBookInfo(
    state: VideoPlayerUiState,
    introContainer: View,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = AppSpacing.sm, end = AppSpacing.sm, top = AppSpacing.sm)
            .padding(bottom = AppSpacing.md),
    ) {
        AppBookCover(
            modifier = Modifier
                .width(110.dp)
                .height(160.dp),
            name = state.bookName,
            author = state.bookAuthor,
            coverPath = state.bookCover,
            galleryIdentity = state.bookUrl,
            sourceOrigin = state.bookOrigin,
            contentDescription = stringResource(R.string.img_cover),
        )
        Column(
            modifier = Modifier
                .padding(start = AppSpacing.sm)
                .fillMaxSize(),
        ) {
            // 旧版是 HorizontalScrollView 包一个 singleLine TextView：长书名横向滚，不省略
            Text(
                text = state.bookName,
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = AppSpacing.md),
                style = MaterialTheme.typography.titleLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontFamily = LocalAppFonts.current.heading,
                ),
                maxLines = 1,
            )
            if (state.bookAuthor.isNotEmpty()) {
                Text(
                    text = state.bookAuthor,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = AppSpacing.xs),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = LocalAppFonts.current.body,
                    ),
                    maxLines = 1,
                )
            }
            AndroidView(
                factory = { introContainer },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )
        }
    }
}

/**
 * 卷条 + 章节条 + 目录入口（旧版布局里的 `chapters_container`）。
 *
 * 旧版是两个横向 RecyclerView（`ChapterAdapter`）+ 一个 46dp 目录按钮。换 LazyRow 后
 * 选中态由 [VideoPlayerUiState.episodeIndex] / [VideoPlayerUiState.volumeIndex] 驱动，
 * `ChapterAdapter.updateSelectedPosition` 那套手动 `notifyItemChanged` 不再需要。
 */
@Composable
private fun VideoEpisodeBar(
    state: VideoPlayerUiState,
    actions: VideoPlayerActions,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            // 旧版 chapters_container 的 layout_marginBottom=20dp
            .padding(bottom = 20.dp),
    ) {
        if (state.volumes.isNotEmpty()) {
            VideoChapterRow(
                chapters = state.volumes,
                selectedIndex = state.volumeIndex,
                onSelect = actions.onSelectVolume,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.sm),
                chipWidth = VolumeChipWidth,
                chipHeight = VolumeChipHeight,
                fontSize = 11.sp,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 无章节时旧版把 chapters 置 GONE，只剩目录按钮
            if (state.episodes.isNotEmpty()) {
                VideoChapterRow(
                    chapters = state.episodes,
                    selectedIndex = state.episodeIndex,
                    onSelect = actions.onSelectEpisode,
                    modifier = Modifier.weight(1f),
                    chipWidth = EpisodeChipWidth,
                    chipHeight = EpisodeChipHeight,
                    fontSize = 12.sp,
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            IconButton(onClick = actions.onOpenToc, modifier = Modifier.padding(start = AppSpacing.xs).size(46.dp)) {
                Icon(imageVector = Icons.Outlined.List, contentDescription = stringResource(R.string.chapter_list), modifier = Modifier.size(AppIcons.lg))
            }
        }
    }
}

/**
 * 横向章节条。
 *
 * 选中项变化时平滑滚到可视区（旧版 `scrollToDurChapter` 用 `LinearSmoothScroller`
 * 加 200ms `postDelayed`；LazyRow 组合完成即可滚动，不需要那个延迟）。
 */
@Composable
private fun VideoChapterRow(
    chapters: List<BookChapter>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    chipWidth: Dp,
    chipHeight: Dp,
    fontSize: TextUnit,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(chapters, selectedIndex) {
        if (selectedIndex in chapters.indices) {
            listState.animateScrollToItem(selectedIndex)
        }
    }
    LazyRow(
        state = listState,
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
        itemsIndexed(chapters, key = { _, chapter -> chapter.url }) { index, chapter ->
            VideoChapterChip(
                title = chapter.title,
                selected = index == selectedIndex,
                onClick = { onSelect(index) },
                width = chipWidth,
                height = chipHeight,
                fontSize = fontSize,
            )
        }
    }
}

@Composable
private fun VideoChapterChip(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    width: Dp,
    height: Dp,
    fontSize: TextUnit,
) {

    val shape = RoundedCornerShape(appRadius())
    Box(
        modifier = Modifier
            .size(width = width, height = height)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = title,
            modifier = Modifier.padding(horizontal = AppSpacing.xs),
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = fontSize,
                fontWeight = FontWeight.Bold,
                // 旧版选中态只换文字色（accentColor），底色与边框不变
                color = if (selected) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.onSurface,
                fontFamily = LocalAppFonts.current.body,
                textAlign = TextAlign.Center,
            ),
            maxLines = 2,
        )
    }
}
