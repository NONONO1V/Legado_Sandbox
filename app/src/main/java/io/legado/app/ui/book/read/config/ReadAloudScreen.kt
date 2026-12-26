@file:OptIn(ExperimentalMaterial3Api::class)

package io.legado.app.ui.book.read.config
import androidx.compose.material3.ExperimentalMaterial3Api

import io.legado.app.ui.theme.appRadius
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import io.legado.app.R
import io.legado.app.ui.widget.components.M3ChoiceDialog
import io.legado.app.ui.shwidget.TextInputDialog
import io.legado.app.ui.book.read.menu.readMenuDarkColorScheme
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LegadoTheme
import androidx.compose.material3.ripple
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.widget.components.AppBookCover
import kotlin.math.roundToInt
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Slider
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.List
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults

/** 左右统一留白，旧版 `read_aloud_content` 的 20dp */
private val ContentPadding = 20.dp

/** 封面卡片：旧版 `hero_card` 268dp / 圆角 28dp */
private val HeroHeight = 268.dp
private val HeroCorner = 28.dp

/** 定时行右侧读数宽度，旧版 52dp 装不下「180 分钟」这类文本，放到 60dp */
private val TimerTextWidth = 60.dp

/** 两个胶囊的固定宽度，旧版 `timer_badge` / `tv_speed_value` 都是 104dp */
private val BadgeWidth = 104.dp

/** 走带键：旧版 66dp / 中央播放键 88dp */
private val TransportButtonSize = 66.dp
private val PlayButtonSize = 88.dp

/** 下滑关闭阈值，旧版 `dy > 110f.dpToPx()` */
private val CollapseThreshold = 110.dp

/** 胶囊底：旧版 `white @ 22/18` 透明度，放在深色封面上就是一层浅膜 */
private const val PillAlpha = 0.07f
private const val BadgeAlpha = 0.09f

/** 封面底部压暗，保证章节名 / 书名在浅色封面上可读（旧版 `cover_mask` 三段渐变） */
private val CoverScrim = Brush.verticalGradient(
    0f to Color.Transparent,
    0.55f to Color.Black.copy(alpha = 0.30f),
    1f to Color.Black.copy(alpha = 0.78f),
)

/**
 * 朗读页。
 *
 * 与音频播放页同型（§7.17）：整页固定深色 tokens，背景是模糊封面 + 主色渐变遮罩，
 * 那层由宿主用 `BookCover.loadBlur` + `GradientDrawable` 画好，这里只挂一个
 * `AndroidView(factory = { backgroundRoot })`。封面本身、章节名、控制键全是 Compose。
 *
 * 布局自上而下与旧版 `activity_read_aloud.xml` 一一对应：
 * ```
 * 顶栏（返回 / 朗读 / 更多）
 * 引擎胶囊（耳机 + 引擎名 + 箭头）
 * 封面卡（封面 + 底部压暗 + 章节名 / 书名）
 * 试听段（三行）
 * 定时行（定时 / 滑块 / 读数）
 * 胶囊行（定时 / 语速）
 * 走带行（上章 / 上一段 / 播放暂停 / 下一段 / 下章）
 * 四宫格（目录 / 语速 / 设置 / 退到后台）
 * ```
 */
@Composable
fun ReadAloudScreen(
    state: ReadAloudUiState,
    actions: ReadAloudActions,
    backgroundRoot: View,
    modifier: Modifier = Modifier,
) {
    val darkScheme = remember { readMenuDarkColorScheme() }
    LegadoTheme(colorScheme = darkScheme) {
        ReadAloudContent(
            state = state,
            actions = actions,
            backgroundRoot = backgroundRoot,
            modifier = modifier,
        )
    }
}

@Composable
private fun ReadAloudContent(
    state: ReadAloudUiState,
    actions: ReadAloudActions,
    backgroundRoot: View,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    val collapseThreshold = with(LocalDensity.current) { CollapseThreshold.toPx() }
    val onCollapse by rememberUpdatedState(actions.onBack)
    // 旧版是 NestedScrollView 的 onTouchListener：滚到顶再往下拖过阈值就关页
    val collapseConnection = remember(scrollState, collapseThreshold) {
        object : NestedScrollConnection {
            private var accumulated = 0f

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                if (available.y > 0f && scrollState.value == 0) {
                    accumulated += available.y
                    if (accumulated > collapseThreshold) {
                        accumulated = 0f
                        onCollapse()
                    }
                } else if (available.y <= 0f) {
                    accumulated = 0f
                }
                return Offset.Zero
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            factory = { backgroundRoot },
            modifier = Modifier.fillMaxSize(),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .nestedScroll(collapseConnection)
                .verticalScroll(scrollState)
                .navigationBarsPadding(),
        ) {
            ReadAloudTopBar(actions = actions)
            SpeakEngineRow(state = state, actions = actions)
            HeroCard(state = state)
            PreviewText(state = state)
            TimerRow(state = state, actions = actions)
            BadgeRow(state = state, actions = actions)
            TransportRow(state = state, actions = actions)
            ActionRow(actions = actions)
        }
    }
    ReadAloudDialogs(state = state, actions = actions)
}

@Composable
private fun ReadAloudTopBar(actions: ReadAloudActions) {
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        title = { Text(text = stringResource(R.string.read_aloud), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
        navigationIcon = {
            IconButton(onClick = actions.onBack) {
                Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
            }
        },
        actions = {
            IconButton(onClick = actions.onOpenSettings) {
                Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.setting))
            }
        },
    )
}

/** 引擎胶囊：整行可点，行尾箭头跟随前景色 */
@Composable
private fun SpeakEngineRow(
    state: ReadAloudUiState,
    actions: ReadAloudActions,
) {
    val fonts = LocalAppFonts.current
    val engineDesc = stringResource(R.string.speak_engine)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ContentPadding)
            .padding(top = AppSpacing.lg)
            .height(AppSpacing.listItemMinHeight)
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = PillAlpha))
            .clickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = actions.onOpenSpeakEngine,
            )
            .padding(start = AppSpacing.lg, end = AppSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = Icons.Outlined.VolumeUp, contentDescription = engineDesc, modifier = Modifier.size(AppIcons.md), tint = MaterialTheme.colorScheme.onSurface)
        Text(
            text = state.engineTitle ?: stringResource(R.string.speak_engine),
            style = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = fonts.body,
                fontWeight = FontWeight.Bold,
            ),
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 10.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Icon(imageVector = Icons.Outlined.ExpandMore, contentDescription = engineDesc, modifier = Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurface)
    }
}

/** 封面卡：封面铺满 + 底部压暗，左下压章节名与书名 */
@Composable
private fun HeroCard(state: ReadAloudUiState) {
    val fonts = LocalAppFonts.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ContentPadding)
            .padding(top = 22.dp)
            .height(HeroHeight)
            .clip(RoundedCornerShape(HeroCorner)),
    ) {
        AppBookCover(
            modifier = Modifier.fillMaxSize(),
            name = state.bookName,
            author = state.author,
            coverPath = state.coverPath,
            galleryIdentity = state.bookIdentity,
            contentDescription = stringResource(R.string.img_cover),
            sourceOrigin = state.coverOrigin,
            cornerRadius = HeroCorner,
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CoverScrim),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(start = 22.dp, end = 22.dp, bottom = 22.dp),
        ) {
            Text(
                text = state.chapterTitle,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 24.sp,
                    lineHeight = 32.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontFamily = fonts.heading,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = state.bookName,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontFamily = fonts.body,
                ),
                modifier = Modifier.padding(top = AppSpacing.sm),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 试听段：旧版固定 64dp、三行、超出省略 */
@Composable
private fun PreviewText(state: ReadAloudUiState) {
    Text(
        text = state.previewText,
        style = MaterialTheme.typography.bodyMedium.copy(
            color = MaterialTheme.colorScheme.onSurface,
            fontFamily = LocalAppFonts.current.body,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ContentPadding)
            .padding(top = AppSpacing.lg)
            .height(64.dp),
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * 定时行：滑块拖动中只改本地读数，抬手才提交。
 *
 * `READ_ALOUD_DS` 每跳一次都会推一帧分钟数，直接读 `state.timerMinutes` 会把手指位置弹回去。
 */
@Composable
private fun TimerRow(
    state: ReadAloudUiState,
    actions: ReadAloudActions,
) {
    val fonts = LocalAppFonts.current
    var value by remember { mutableIntStateOf(state.timerMinutes) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(state.timerMinutes) {
        if (!dragging) value = state.timerMinutes
    }
    val labelStyle = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurface, fontFamily = fonts.body)
    val timerText = if (state.timerByChapter > 0) {
        stringResource(R.string.timer_chapter, state.timerByChapter)
    } else {
        stringResource(R.string.timer_m, value.coerceAtLeast(0))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ContentPadding)
            .padding(top = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = stringResource(R.string.set_timer), style = labelStyle, maxLines = 1)
        Slider(
            value = value.coerceIn(0, ReadAloudTimerMax).toFloat(),
            onValueChange = {
                dragging = true
                value = it.roundToInt()
            },
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = AppSpacing.sm),
            valueRange = 0f..ReadAloudTimerMax.toFloat(),
            enabled = state.timerSliderEnabled,
            onValueChangeFinished = {
                dragging = false
                actions.onTimerCommit(value)
            },
        )
        Text(
            text = timerText,
            style = labelStyle.copy(textAlign = TextAlign.End),
            modifier = Modifier.width(TimerTextWidth),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 胶囊行：左定时（点开定时模式），右语速（纯展示） */
@Composable
private fun BadgeRow(
    state: ReadAloudUiState,
    actions: ReadAloudActions,
) {
    val fonts = LocalAppFonts.current
    val badgeStyle = MaterialTheme.typography.bodySmall.copy(
        color = MaterialTheme.colorScheme.onSurface,
        fontFamily = fonts.body,
        fontWeight = FontWeight.Bold,
    )
    val timerText = if (state.timerByChapter > 0) {
        stringResource(R.string.timer_chapter, state.timerByChapter)
    } else {
        stringResource(R.string.timer_m, state.timerMinutes.coerceAtLeast(0))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ContentPadding)
            .padding(top = AppSpacing.sm),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .width(BadgeWidth)
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = BadgeAlpha))
                .clickable(
                    interactionSource = null,
                    indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                    onClick = actions.onOpenTimerMode,
                )
                .padding(vertical = AppSpacing.sm),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(imageVector = Icons.Outlined.Timer, contentDescription = stringResource(R.string.set_timer), modifier = Modifier.size(AppIcons.sm), tint = MaterialTheme.colorScheme.onSurface)
            Text(
                text = timerText,
                style = badgeStyle,
                modifier = Modifier.padding(start = 6.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(AppSpacing.md))
        Box(
            modifier = Modifier
                .width(BadgeWidth)
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = PillAlpha))
                .padding(vertical = AppSpacing.sm),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = state.speedText, style = badgeStyle, maxLines = 1)
        }
    }
}

/**
 * 走带行：两端翻章节文本 + 上一段 / 播放暂停 / 下一段。
 *
 * 权重照旧版 `0.85 : 0.95 : 1.45 : 0.95 : 0.85`，中央键自然居中。
 */
@Composable
private fun TransportRow(
    state: ReadAloudUiState,
    actions: ReadAloudActions,
) {
    val prevDesc = stringResource(
        if (state.skipByChapter) R.string.previous_chapter else R.string.read_aloud_prev_paragraph,
    )
    val nextDesc = stringResource(
        if (state.skipByChapter) R.string.next_chapter else R.string.read_aloud_next_paragraph,
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ContentPadding)
            .padding(top = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChapterTextButton(
            text = stringResource(R.string.previous_chapter),
            weight = 0.85f,
            enabled = state.prevChapterEnabled,
            onClick = actions.onPrevChapter,
        )
        TransportSlot(weight = 0.95f) {
            IconButton(onClick = actions.onPrev, modifier = Modifier.size(TransportButtonSize)) {
                Icon(imageVector = Icons.Outlined.SkipPrevious, contentDescription = prevDesc, modifier = Modifier.size(AppIcons.lg), tint = MaterialTheme.colorScheme.onSurface)
            }
        }
        TransportSlot(weight = 1.45f) {
            IconButton(onClick = actions.onPlayPause, modifier = Modifier.size(PlayButtonSize)) {
                Icon(
                    imageVector = state.playIcon,
                    contentDescription = stringResource(
                        if (state.paused) R.string.audio_play else R.string.pause,
                    ),
                    modifier = Modifier.size(38.dp),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        TransportSlot(weight = 0.95f) {
            IconButton(onClick = actions.onNext, modifier = Modifier.size(TransportButtonSize)) {
                Icon(imageVector = Icons.Outlined.SkipNext, contentDescription = nextDesc, modifier = Modifier.size(AppIcons.lg), tint = MaterialTheme.colorScheme.onSurface)
            }
        }
        ChapterTextButton(
            text = stringResource(R.string.next_chapter),
            weight = 0.85f,
            enabled = state.nextChapterEnabled,
            onClick = actions.onNextChapter,
        )
    }
}

@Composable
private fun RowScope.TransportSlot(
    weight: Float,
    content: @Composable () -> Unit,
) {
    Box(modifier = Modifier.weight(weight), contentAlignment = Alignment.Center) {
        content()
    }
}

/** 翻章本文本键：禁用时整体压透明（与旧版 `alpha = 0.38f` 一致） */
@Composable
private fun RowScope.ChapterTextButton(
    text: String,
    weight: Float,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .weight(weight)
            .height(AppSpacing.listItemMinHeight)
            .alpha(if (enabled) 1f else 0.38f)
            .clip(RoundedCornerShape(appRadius()))
            .clickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                enabled = enabled,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = LocalAppFonts.current.body,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 四宫格：目录 / 语速 / 设置 / 退到后台 */
@Composable
private fun ActionRow(actions: ReadAloudActions) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ContentPadding)
            .padding(top = 22.dp, bottom = 32.dp),
    ) {
        ActionCell(
            imageVector = Icons.Outlined.List,
            label = stringResource(R.string.chapter_list),
            modifier = Modifier.weight(1f),
            onClick = actions.onOpenChapterList,
        )
        ActionCell(
            imageVector = Icons.Outlined.Speed,
            label = stringResource(R.string.read_aloud_speed),
            modifier = Modifier.weight(1f),
            onClick = actions.onOpenSpeed,
        )
        ActionCell(
            imageVector = Icons.Outlined.Settings,
            label = stringResource(R.string.setting),
            modifier = Modifier.weight(1f),
            onClick = actions.onOpenSettings,
        )
        ActionCell(
            imageVector = Icons.Outlined.PictureInPictureAlt,
            label = stringResource(R.string.to_backstage),
            modifier = Modifier.weight(1f),
            onClick = actions.onStop,
        )
    }
}

@Composable
private fun ActionCell(
    imageVector: ImageVector,
    label: String,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(appRadius()))
            .clickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = onClick,
            )
            .padding(vertical = AppSpacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(modifier = Modifier.height(40.dp), contentAlignment = Alignment.Center) {
            Icon(imageVector = imageVector, contentDescription = label, modifier = Modifier.size(AppIcons.lg), tint = MaterialTheme.colorScheme.onSurface)
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = LocalAppFonts.current.body,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ReadAloudDialogs(
    state: ReadAloudUiState,
    actions: ReadAloudActions,
) {
    when (state.dialog) {
        ReadAloudDialog.None -> Unit
        ReadAloudDialog.Speed -> SpeedDialog(state = state, actions = actions)
        ReadAloudDialog.TimerMode -> M3ChoiceDialog(
            title = stringResource(R.string.set_timer),
            options = listOf(
                stringResource(R.string.set_timer_by_time),
                stringResource(R.string.set_timer_by_chapter),
            ),
            // 模式选择没有「当前值」，-1 表示都不勾
            selectedIndex = -1,
            onSelect = actions.onTimerModeSelected,
            onDismissRequest = actions.onDismissDialog,
        )

        ReadAloudDialog.TimerTime -> {
            // 标签要在组合外用 Context 拼，`stringResource` 进不了 map
            val context = LocalContext.current
            val labels = ReadAloudTimerMinutes.map {
                if (it == 0) {
                    context.getString(R.string.cancel)
                } else {
                    context.getString(R.string.timer_m, it)
                }
            }
            M3ChoiceDialog(
                title = stringResource(R.string.set_timer_by_time),
                options = labels,
                selectedIndex = ReadAloudTimerMinutes.indexOf(state.timerMinutes),
                onSelect = { actions.onTimerMinutesSelected(ReadAloudTimerMinutes[it]) },
                onDismissRequest = actions.onDismissDialog,
            )
        }

        ReadAloudDialog.TimerChapter -> TextInputDialog(
            title = stringResource(R.string.set_timer_by_chapter),
            initialValue = "",
            placeholder = stringResource(
                R.string.read_aloud_chapter_timer_hint,
                state.chapterIndex + 1,
                state.chapterTotal,
                state.remainingChapters,
            ),
            onConfirm = actions.onChapterTimerConfirm,
            onDismissRequest = actions.onDismissDialog,
        )
    }
}

/**
 * 语速弹窗：旧版是 `AlertDialog` + 复选框 + 自绘 `SeekBar`。
 *
 * 旧版勾选「跟随系统」会立刻改配置并重读，确认时再落一次语速；这里把两次写入合并到
 * 确认一次完成——关掉弹窗不留半截状态。
 */
@Composable
private fun SpeedDialog(
    state: ReadAloudUiState,
    actions: ReadAloudActions,
) {
    var followSystem by remember { mutableStateOf(state.followSystem) }
    var value by remember { mutableIntStateOf(if (state.followSystem) state.defaultSpeed else state.speed) }
    AlertDialog(
        onDismissRequest = actions.onDismissDialog,
        title = {
            Text(text = stringResource(R.string.read_aloud_speed), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
        },
        text = {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = followSystem, onCheckedChange = {
                        followSystem = it
                        if (it) value = state.defaultSpeed
                    })
                    Text(
                        text = stringResource(R.string.flow_sys),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontFamily = LocalAppFonts.current.body,
                        ),
                        modifier = Modifier.padding(start = AppSpacing.sm),
                    )
                }
                Text(
                    text = "${(value + 5) / 10f}x",
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontFamily = LocalAppFonts.current.body,
                        textAlign = TextAlign.Center,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = AppSpacing.md),
                )
                Slider(
                    value = value.coerceIn(0, ReadAloudSpeedMax).toFloat(),
                    onValueChange = { value = it.roundToInt() },
                    valueRange = 0f..ReadAloudSpeedMax.toFloat(),
                    enabled = !followSystem,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = actions.onDismissDialog) {
                Text(text = stringResource(R.string.cancel))
            }
        },
        confirmButton = {
            Button(
                onClick = { actions.onSpeedConfirm(followSystem, value) },
            ) {
                Text(text = stringResource(R.string.confirm))
            }
        },
    )
}
