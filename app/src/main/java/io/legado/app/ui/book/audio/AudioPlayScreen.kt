@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.book.audio
import androidx.compose.material3.ExperimentalMaterial3Api

import io.legado.app.ui.theme.appRadius
import android.content.res.Configuration
import android.view.View
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import io.legado.app.R
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ripple
import io.legado.app.ui.book.read.menu.readMenuDarkColorScheme
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.widget.components.AppBookCover
import io.legado.app.utils.toDurationTime
import java.util.Locale
import kotlin.math.roundToInt
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.Checkbox
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.List
import androidx.compose.material.icons.outlined.Loop
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults

/** 中央播放按钮直径，与旧版 FAB 一致。 */
private val PlayButtonSize = 56.dp

/** 封面边长，与旧版 `iv_cover` 的 260dp 一致。 */
private val CoverSize = 260.dp

/** 横屏封面：屏高有限，缩到 200dp 免得挤压歌词区。 */
private val LandscapeCoverSize = 200.dp

/**
 * 音频播放页的 Compose 骨架。
 *
 * 底色不是主题色而是「模糊封面 + 黑色遮罩」，所以整页固定包一层深色 tokens：
 * 前景、次要文字、描边都从这一份槽位取，深浅主题下观感一致（旧版同样写死白色前景）。
 *
 * 两处内容仍是宿主创建的 View：
 * - [backgroundRoot]：模糊封面 ImageView + 遮罩，图片加载留在宿主；
 * - [lyricRoot]：`LyricViewX` 是第三方自绘 View，没有 Compose 等价物。
 *
 * 歌词区高度用 weight 分配而不是固定 dp，小屏上封面与歌词一起压缩。
 */
@Composable
fun AudioPlayScreen(
    state: AudioPlayUiState,
    actions: AudioPlayActions,
    backgroundRoot: View,
    lyricRoot: View,
    modifier: Modifier = Modifier,
) {
    val darkScheme = remember { readMenuDarkColorScheme() }
    LegadoTheme(colorScheme = darkScheme) {
        AudioPlayContent(
            state = state,
            actions = actions,
            backgroundRoot = backgroundRoot,
            lyricRoot = lyricRoot,
            modifier = modifier,
        )
    }
}

@Composable
private fun AudioPlayContent(
    state: AudioPlayUiState,
    actions: AudioPlayActions,
    backgroundRoot: View,
    lyricRoot: View,
    modifier: Modifier = Modifier,
) {
    val fonts = LocalAppFonts.current
    val isLandscape =
        LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            factory = { backgroundRoot },
            modifier = Modifier.fillMaxSize(),
        )
        Column(modifier = Modifier.fillMaxSize()) {
            AudioTopBar(state = state, actions = actions)
            if (state.timerMinute > 0 || state.speed != 1f) {
                AudioBadgeRow(state = state)
            }
            if (isLandscape) {
                // 横屏与旧版 layout-land 一致：封面在左、歌词在右
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        AudioCover(state = state, size = LandscapeCoverSize)
                    }
                    if (state.hasLyric) {
                        AndroidView(
                            factory = { lyricRoot },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(if (state.hasLyric) 0.55f else 1f),
                    contentAlignment = Alignment.Center,
                ) {
                    AudioCover(state = state, size = CoverSize)
                }
                if (state.hasLyric) {
                    AndroidView(
                        factory = { lyricRoot },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(0.45f),
                    )
                }
            }
            Text(
                text = state.subtitle,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontFamily = fonts.body,
                    textAlign = TextAlign.Center,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            AudioProgressRow(state = state, actions = actions)
            AudioControlBar(state = state, actions = actions)
        }
    }
    AudioDialogs(state = state, actions = actions)
    AudioSliderPanel(state = state, actions = actions)
}

@Composable
private fun AudioTopBar(
    state: AudioPlayUiState,
    actions: AudioPlayActions,
) {
    var overflowExpanded by remember { mutableStateOf(false) }
    TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
            title = { Text(text = state.title, style = MaterialTheme.typography.titleLarge, maxLines = 1) },
            navigationIcon = {
                IconButton(onClick = actions.onBack) {
                    Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                }
            },
            actions = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (state.customBtnVisible) {
                        TopBarIconButton(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = stringResource(R.string.custom_button),
                            onClick = actions.onCustomBtn,
                        )
                    }
                    TopBarIconButton(
                        imageVector = Icons.Outlined.Loop,
                        contentDescription = stringResource(R.string.change_origin),
                        onClick = actions.onChangeSource,
                    )
                    TopBarIconButton(
                        imageVector = Icons.Outlined.SaveAlt,
                        contentDescription = stringResource(R.string.offline_cache),
                        onClick = actions.onAudioCache,
                    )
                    Box {
                        IconButton(onClick = { overflowExpanded = true }) {
                            Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more_menu))
                        }
                        DropdownMenu(expanded = overflowExpanded, onDismissRequest = { overflowExpanded = false }) {
                            if (state.loginVisible) {
                                DropdownMenuItem(onClick = actions.onLogin, text = { Text(text = stringResource(R.string.login)) })
                            }
                            DropdownMenuItem(onClick = actions.onCopyUrl, text = { Text(text = stringResource(R.string.copy_play_url)) })
                            DropdownMenuItem(onClick = actions.onEditSource, text = { Text(text = stringResource(R.string.edit_book_source)) })
                            DropdownMenuItem(text = { Text(stringResource(R.string.audio_play_wake_lock)) }, leadingIcon = { Checkbox(checked = state.wakeLock, onCheckedChange = null) }, onClick = {  actions.onToggleWakeLock() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.audio_play_cache)) }, leadingIcon = { Checkbox(checked = state.cacheEnabled, onCheckedChange = null) }, onClick = {  actions.onToggleCacheEnabled() })
                            DropdownMenuItem(onClick = actions.onSkipCredits, text = { Text(text = stringResource(R.string.skip_book_credits)) })
                            DropdownMenuItem(onClick = actions.onLog, text = { Text(text = stringResource(R.string.log)) })
                        }
                    }
                }
            },
        )
}

/** 圆形封面：旧版用 `CircleImageView` + 2dp 强调色描边。 */
@Composable
private fun AudioCover(
    state: AudioPlayUiState,
    size: Dp,
) {
    Box(
        modifier = Modifier
            .size(size)
            .border(2.dp, MaterialTheme.colorScheme.tertiaryContainer, CircleShape),
    ) {
        AppBookCover(
            modifier = Modifier.fillMaxSize(),
            name = state.coverName,
            author = state.coverAuthor,
            coverPath = state.coverPath,
            galleryIdentity = state.coverIdentity,
            contentDescription = stringResource(R.string.img_cover),
            sourceOrigin = state.coverSourceOrigin,
            cornerRadius = size / 2,
        )
    }
}

/** 顶栏图标按钮（换源 / 缓存 / 书源自定义），尺寸取 [AppIcons.md]。 */
@Composable
private fun TopBarIconButton(
    imageVector: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val tint = LocalContentColor.current
    IconButton(onClick = onClick) {
        Icon(imageVector = imageVector, contentDescription = contentDescription, modifier = Modifier.size(AppIcons.md), tint = tint)
    }
}

/** 顶栏下方的定时 / 倍速状态胶囊，与旧版两个 TextView 胶囊同位置。 */
@Composable
private fun AudioBadgeRow(state: AudioPlayUiState) {
    val fonts = LocalAppFonts.current
    val style = MaterialTheme.typography.bodySmall.copy(
        color = MaterialTheme.colorScheme.onSurface,
        fontFamily = fonts.mono,
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (state.timerMinute > 0) {
            AudioBadge(
                text = stringResource(R.string.timer_m, state.timerMinute),
                style = style,
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        if (state.speed != 1f) {
            AudioBadge(
                text = String.format(Locale.ROOT, "%.1fX", state.speed),
                style = style,
            )
        }
    }
}

@Composable
private fun AudioBadge(
    text: String,
    style: TextStyle,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = AppSpacing.sm, vertical = 2.dp),
    ) {
        Text(text = text, style = style)
    }
}

@Composable
private fun AudioProgressRow(
    state: AudioPlayUiState,
    actions: AudioPlayActions,
) {
    val fonts = LocalAppFonts.current
    val timeStyle = MaterialTheme.typography.bodySmall.copy(
        color = MaterialTheme.colorScheme.onSurface,
        fontFamily = fonts.mono,
    )
    // 拖动中的位置只在本地维护：事件总线的高频进度不能覆盖手指位置
    var dragging by remember { mutableStateOf<Int?>(null) }
    val duration = state.duration.coerceAtLeast(0)
    val display = dragging ?: state.progress
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = display.toDurationTime(), style = timeStyle)
        Slider(value = display.toFloat(), onValueChange = { dragging = it.toInt() }, modifier = Modifier
                .weight(1f)
                .padding(horizontal = AppSpacing.sm), valueRange = 0f..(if (duration > 0) duration.toFloat() else 1f),
            enabled = duration > 0,
            onValueChangeFinished = {
                dragging?.let(actions.onSeek)
                dragging = null
            },)
        Text(text = duration.toDurationTime(), style = timeStyle)
    }
}

@Composable
private fun AudioControlBar(
    state: AudioPlayUiState,
    actions: AudioPlayActions,
) {
    // 七个按钮 + 中央播放键按权重均分宽度：旧版是固定 46dp + 弹性的 Spacer，
    // 在 360dp 以下的窄屏会挤出去，这里改成每格 1f、播放键略宽
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = AppSpacing.xs, vertical = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ControlSlot(modifier = Modifier.weight(1f)) {
            ControlIconButton(
                imageVector = Icons.Outlined.Timer,
                contentDescription = stringResource(R.string.set_timer),
                onClick = actions.onOpenTimer,
            )
        }
        ControlSlot(modifier = Modifier.weight(1f)) {
            ControlIconButton(
                imageVector = Icons.Outlined.Speed,
                contentDescription = stringResource(R.string.speed_control),
                onClick = actions.onOpenSpeed,
            )
        }
        ControlSlot(modifier = Modifier.weight(1f)) {
            ControlIconButton(
                imageVector = Icons.Outlined.SkipPrevious,
                contentDescription = stringResource(R.string.skip_previous),
                onClick = actions.onPrev,
                enabled = state.prevEnabled,
            )
        }
        ControlSlot(modifier = Modifier.weight(1.2f)) {
            PlayButton(state = state, actions = actions)
        }
        ControlSlot(modifier = Modifier.weight(1f)) {
            ControlIconButton(
                imageVector = Icons.Outlined.SkipNext,
                contentDescription = stringResource(R.string.skip_next),
                onClick = actions.onNext,
                enabled = state.nextEnabled,
            )
        }
        ControlSlot(modifier = Modifier.weight(1f)) {
            ControlIconButton(
                imageVector = state.playModeIcon,
                contentDescription = stringResource(R.string.play_mode),
                onClick = actions.onPlayMode,
            )
        }
        ControlSlot(modifier = Modifier.weight(1f)) {
            ControlIconButton(
                imageVector = Icons.Outlined.List,
                contentDescription = stringResource(R.string.chapter_list),
                onClick = actions.onChapterList,
            )
        }
    }
}

/** 底栏一格：均分宽度后把按钮居中，避免窄屏挤压。 */
@Composable
private fun ControlSlot(
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        content()
    }
}

@Composable
private fun ControlIconButton(
    imageVector: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    IconButton(onClick = onClick, modifier = Modifier.size(46.dp), enabled = enabled) {
        Icon(imageVector = imageVector, contentDescription = contentDescription, modifier = Modifier.size(AppIcons.lg), tint = MaterialTheme.colorScheme.onSurface)
    }
}

/**
 * 中央播放按钮：白底深色图标（深色 tokens 下 `primary` 即浅色），
 * 加载中把图标换成同尺寸转圈，位置与旧版 FAB 上的进度圈一致。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlayButton(
    state: AudioPlayUiState,
    actions: AudioPlayActions,
) {
    Box(
        modifier = Modifier
            .size(PlayButtonSize)
            .clip(CircleShape)
            .shadow(2.dp, CircleShape)
            .background(MaterialTheme.colorScheme.primary)
            .combinedClickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onPrimary),
                onClick = actions.onPlayPause,
                onLongClick = actions.onStop,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (state.loading) {
            CircularProgressIndicator(modifier = Modifier.size(AppIcons.md), color = MaterialTheme.colorScheme.onPrimary)
        } else {
            Image(
                imageVector = state.playIcon,
                contentDescription = stringResource(R.string.audio_play),
                colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onPrimary),
                modifier = Modifier.size(AppIcons.lg),
            )
        }
    }
}

@Composable
private fun AudioDialogs(
    state: AudioPlayUiState,
    actions: AudioPlayActions,
) {
    val bookName = state.addToShelfPrompt ?: return
    val fonts = LocalAppFonts.current
    AlertDialog(
    onDismissRequest = actions.onAddToShelfDismiss,
    title = {
        Text(text = stringResource(R.string.add_to_bookshelf), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {

                Text(
                    text = stringResource(R.string.check_add_bookshelf, bookName),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontFamily = fonts.body,
                    ),
                )
    },
    dismissButton = {
        TextButton(onClick = actions.onAddToShelfDismiss) {
                Text(text = stringResource(R.string.cancel))
            }
    },
    confirmButton = {
        Button(
                onClick = actions.onAddToShelfConfirm,
            ) {
                Text(text = stringResource(R.string.confirm))
            }
    },
)
}

/**
 * 定时 / 倍速滑块浮层。
 *
 * 旧版是 `SliderPopup`（`PopupWindow` + 自绘 `SeekBar`）的两个实例，锚在底栏图标上，拖动过程中
 * 每变化一格就 `setTimer` / `setSpeed`；Compose 侧改成同窗口的 [Popup]，拖动值只留在本地，
 * 松手才提交一次，避免拖动时反复重启播放器、反复重设定时器。
 */
@Composable
private fun AudioSliderPanel(
    state: AudioPlayUiState,
    actions: AudioPlayActions,
) {
    val kind = state.slider ?: return
    val fonts = LocalAppFonts.current
    val isTimer = kind == AudioSliderKind.Timer
    val initial = if (isTimer) state.timerMinute.toFloat() else state.speed
    var value by remember(kind) { mutableStateOf(initial) }
    val label = if (isTimer) {
        stringResource(R.string.timer_m, value.roundToInt())
    } else {
        String.format(Locale.ROOT, "%.1fX", value)
    }
    val offsetY = with(LocalDensity.current) { 96.dp.roundToPx() }
    Popup(
        alignment = Alignment.BottomCenter,
        offset = IntOffset(0, -offsetY),
        onDismissRequest = actions.onDismissSlider,
        properties = PopupProperties(focusable = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.md)
                .clip(RoundedCornerShape(appRadius()))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontFamily = fonts.mono,
                ),
            )
            Slider(
                value = value,
                onValueChange = { value = it },
                modifier = Modifier.fillMaxWidth(),
                valueRange = if (isTimer) 0f..180f else 0.5f..3f,
                steps = if (isTimer) 179 else 24,
                onValueChangeFinished = { actions.onSliderCommit(value) },
            )
        }
    }
}
