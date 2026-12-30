package io.legado.app.ui.book.read.readaloud

import io.legado.app.ui.theme.appRadius
import androidx.compose.material3.MaterialTheme

import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.lib.theme.bottomBackground
import io.legado.app.lib.theme.getPrimaryTextColor
import io.legado.app.ui.book.read.menu.readMenuColorScheme
import io.legado.app.ui.widget.components.M3Sheet
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LegadoTheme
import androidx.compose.material3.ripple
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.utils.ColorUtils
import kotlin.math.roundToInt
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Headset
import androidx.compose.material.icons.outlined.List
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow

/**
 * 阅读页朗读面板（原 `ReadAloudDialog` + `dialog_read_aloud.xml`）。
 *
 * 结构照旧版的六块，自上而下：
 * ```
 * ┌ 把手（底部面板自带，可下拉收起）
 * │ ① 引擎行：耳机 + 引擎名 + 下拉箭头
 * │ ② 走带行：上一章 / 上一段·播放暂停·停止·下一段 / 下一章
 * │ ③ 定时行：定时图标（存默认值）+ 滑块 + 剩余时间（点开选定时模式）
 * │ ④ 语速区：朗读速度 + 数值 + 跟随系统开关；下一行是 减 / 滑块 / 加
 * └ ⑤ 四宫格：目录 / 主菜单 / 退到后台 / 设置
 * ```
 *
 * 这一层只做「画」，读 [ReadAloudPanelState]，把点击翻译成 [ReadAloudPanelAction]；
 * 调服务、弹子弹窗、改 `AppConfig` 全在 `ReadBookActivity`。
 *
 * 配色不用应用主题：底色是阅读页底部菜单背景（`Context.bottomBackground`），
 * 文字是与它对比的那一支，与阅读菜单共用 `readMenuColorScheme`。
 *
 * 面板形态：底部面板 + `scrimColor = null`——旧版 `dimAmount = 0`，正文必须透出来；
 * 遮罩不画但点击层保留，点正文 / 返回键 / 下拉过阈值都能收起。
 */
@Composable
fun ReadAloudPanelRoute(
    state: ReadAloudPanelState,
    onAction: (ReadAloudPanelAction) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val context = LocalContext.current
    // 面板一次性打开、关闭即销毁，主题/背景变了下次打开自然重算，不必观察变化
    val bg = remember(context) { context.bottomBackground }
    val textColor = remember(context, bg) {
        context.getPrimaryTextColor(ColorUtils.isColorLight(bg))
    }
    val menuScheme = readMenuColorScheme(bgColor = bg, textColor = textColor)
    LegadoTheme(colorScheme = menuScheme) {
        M3Sheet(
            show = true,
            onDismissRequest = onDismissRequest,
            scrimColor = null,
        ) {
            ReadAloudPanelContent(state = state, onAction = onAction)
        }
    }
}

/** 六块主体。拖动中的临时值（定时分钟、语速）也收在这一层，抬手才落盘 */
@Composable
private fun ReadAloudPanelContent(
    state: ReadAloudPanelState,
    onAction: (ReadAloudPanelAction) -> Unit,
) {
    // 拖动中不跟随后台事件回写，否则手指还在拖就被改回原值
    var timerValue by remember { mutableIntStateOf(state.timerSliderValue) }
    var timerDragging by remember { mutableStateOf(false) }
    LaunchedEffect(state.timerSliderValue) {
        if (!timerDragging) timerValue = state.timerSliderValue
    }
    var speedValue by remember { mutableIntStateOf(state.speed) }
    var speedDragging by remember { mutableStateOf(false) }
    LaunchedEffect(state.speed) {
        if (!speedDragging) speedValue = state.speed
    }
    var timerDialog by remember { mutableStateOf(ReadAloudTimerDialog.None) }

    Column(modifier = Modifier.fillMaxWidth()) {
        SpeakEngineRow(state = state, onAction = onAction)
        TransportRow(state = state, onAction = onAction)
        TimerRow(
            state = state,
            value = timerValue,
            onValueChange = {
                timerDragging = true
                timerValue = it
            },
            onValueChangeFinished = {
                timerDragging = false
                onAction(ReadAloudPanelAction.TimerCommitted(timerValue))
            },
            onOpenTimerMode = { timerDialog = ReadAloudTimerDialog.Mode },
            onAction = onAction,
        )
        SpeedSection(
            state = state,
            value = speedValue,
            onValueChange = {
                speedDragging = true
                speedValue = it
            },
            onValueChangeFinished = {
                speedDragging = false
                onAction(ReadAloudPanelAction.SpeedCommitted(speedValue))
            },
            onAction = onAction,
        )
        ActionGrid(onAction = onAction)
    }

    ReadAloudTimerDialogs(
        state = state,
        dialog = timerDialog,
        onDialogChange = { timerDialog = it },
        onAction = onAction,
    )
}

/** ① 引擎行：整行可点，行尾箭头跟随主题色（旧版 42dp → 48dp，无障碍命中区变大） */
@Composable
private fun SpeakEngineRow(
    state: ReadAloudPanelState,
    onAction: (ReadAloudPanelAction) -> Unit,
) {
    val engineDesc = stringResource(R.string.speak_engine)
    ListItem(
        headlineContent = {
            Text(
                text = state.engineSummary,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingContent = {
            Icon(imageVector = Icons.Outlined.Headset, contentDescription = engineDesc, tint = MaterialTheme.colorScheme.onBackground)
        },
        trailingContent = {
            Icon(imageVector = Icons.Outlined.ExpandMore, contentDescription = engineDesc, tint = MaterialTheme.colorScheme.onBackground)
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(interactionSource = null, indication = ripple(color = MaterialTheme.colorScheme.onSurface), onClick = { onAction(ReadAloudPanelAction.OpenSpeakEngine) }),
    )
}

/** ② 走带行：两端是翻章节文本，中间四个图标按钮；两个 weight 空位把图标挤在正中 */
@Composable
private fun TransportRow(
    state: ReadAloudPanelState,
    onAction: (ReadAloudPanelAction) -> Unit,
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
            .padding(horizontal = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PanelTextButton(
            text = stringResource(R.string.previous_chapter),
            onClick = { onAction(ReadAloudPanelAction.PreviousChapter) },
        )
        Spacer(modifier = Modifier.weight(1f))
        IconButton(onClick = { onAction(ReadAloudPanelAction.PrevParagraph) }, modifier = Modifier.size(TransportButtonSize)) {
            Icon(imageVector = Icons.Outlined.ChevronLeft, contentDescription = prevDesc, modifier = Modifier.size(AppIcons.lg), tint = MaterialTheme.colorScheme.onBackground)
        }
        IconButton(onClick = { onAction(ReadAloudPanelAction.PlayPause) }, modifier = Modifier.size(TransportButtonSize)) {
            // 暂停中（含未开播）画播放键，播放中画暂停键——旧版只看 pause 一个字段
            Icon(
                imageVector = if (state.paused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                contentDescription = stringResource(
                    if (state.paused) R.string.audio_play else R.string.pause,
                ),
                modifier = Modifier.size(AppIcons.lg),
                tint = MaterialTheme.colorScheme.onBackground,
            )
        }
        IconButton(onClick = { onAction(ReadAloudPanelAction.Stop) }, modifier = Modifier.size(TransportButtonSize)) {
            Icon(imageVector = Icons.Outlined.CheckBoxOutlineBlank, contentDescription = stringResource(R.string.stop), modifier = Modifier.size(AppIcons.lg), tint = MaterialTheme.colorScheme.onBackground)
        }
        IconButton(onClick = { onAction(ReadAloudPanelAction.NextParagraph) }, modifier = Modifier.size(TransportButtonSize)) {
            Icon(imageVector = Icons.Outlined.ChevronRight, contentDescription = nextDesc, modifier = Modifier.size(AppIcons.lg), tint = MaterialTheme.colorScheme.onBackground)
        }
        Spacer(modifier = Modifier.weight(1f))
        PanelTextButton(
            text = stringResource(R.string.next_chapter),
            onClick = { onAction(ReadAloudPanelAction.NextChapter) },
        )
    }
}

/**
 * ③ 定时行：图标点「存默认值」，滑块抬手生效，右侧文本点开定时模式。
 *
 * 章节定时生效时（`timerByChapter > 0`）文本显示剩余章数，滑块仍可拖——与旧版一致。
 */
@Composable
private fun TimerRow(
    state: ReadAloudPanelState,
    value: Int,
    onValueChange: (Int) -> Unit,
    onValueChangeFinished: () -> Unit,
    onOpenTimerMode: () -> Unit,
    onAction: (ReadAloudPanelAction) -> Unit,
) {
    val timerText = if (state.timerByChapter > 0) {
        stringResource(R.string.timer_chapter, state.timerByChapter)
    } else {
        stringResource(R.string.timer_m, value.coerceAtLeast(0))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { onAction(ReadAloudPanelAction.SaveTimerDefault) }) {
            Icon(imageVector = Icons.Outlined.Timer, contentDescription = stringResource(R.string.set_timer), tint = MaterialTheme.colorScheme.onBackground)
        }
        Slider(
            value = value.coerceIn(0, READ_ALOUD_TIMER_MAX).toFloat(),
            onValueChange = { onValueChange(it.roundToInt()) },
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = AppSpacing.xs),
            valueRange = 0f..READ_ALOUD_TIMER_MAX.toFloat(),
            onValueChangeFinished = onValueChangeFinished,
        )
        PanelTextButton(
            text = timerText,
            onClick = onOpenTimerMode,
        )
    }
}

/** ④ 语速区：首行「朗读速度 + 数值 + 跟随系统」，次行 减 / 滑块 / 加 */
@Composable
private fun SpeedSection(
    state: ReadAloudPanelState,
    value: Int,
    onValueChange: (Int) -> Unit,
    onValueChangeFinished: () -> Unit,
    onAction: (ReadAloudPanelAction) -> Unit,
) {
    val fonts = LocalAppFonts.current
    val labelStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onBackground, fontFamily = fonts.body)
    val enabled = !state.followSystem
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = stringResource(R.string.read_aloud_speed), style = labelStyle)
            // 跟随系统时数值无意义，旧版直接把这块隐藏
            if (enabled) {
                Text(
                    text = speedText(value),
                    style = labelStyle,
                    modifier = Modifier.padding(horizontal = AppSpacing.xs),
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(text = stringResource(R.string.flow_sys), style = labelStyle)
            Spacer(modifier = Modifier.width(AppSpacing.sm))
            Switch(checked = state.followSystem, onCheckedChange = { onAction(ReadAloudPanelAction.ToggleFollowSystem(it)) })
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SpeedStepButton(
                icon = Icons.Outlined.Remove,
                contentDescription = stringResource(R.string.tts_speech_reduce),
                enabled = enabled,
                onClick = { onAction(ReadAloudPanelAction.SpeedCommitted(value - 1)) },
            )
            Slider(
                value = value.coerceIn(0, READ_ALOUD_SPEED_MAX).toFloat(),
                onValueChange = { onValueChange(it.roundToInt()) },
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = AppSpacing.xs),
                valueRange = 0f..READ_ALOUD_SPEED_MAX.toFloat(),
                enabled = enabled,
                onValueChangeFinished = onValueChangeFinished,
            )
            SpeedStepButton(
                icon = Icons.Outlined.Add,
                contentDescription = stringResource(R.string.tts_speech_add),
                enabled = enabled,
                onClick = { onAction(ReadAloudPanelAction.SpeedCommitted(value + 1)) },
            )
        }
    }
}

/** ⑤ 四宫格：目录 / 主菜单 / 退到后台 / 设置，等宽四列 */
@Composable
private fun ActionGrid(onAction: (ReadAloudPanelAction) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
        PanelActionButton(
            icon = Icons.Outlined.List,
            label = stringResource(R.string.chapter_list),
            modifier = Modifier.weight(1f),
            onClick = { onAction(ReadAloudPanelAction.OpenChapterList) },
        )
        PanelActionButton(
            icon = Icons.Outlined.MoreVert,
            label = stringResource(R.string.main_menu),
            modifier = Modifier.weight(1f),
            onClick = { onAction(ReadAloudPanelAction.OpenMainMenu) },
        )
        PanelActionButton(
            icon = Icons.Outlined.VisibilityOff,
            label = stringResource(R.string.to_backstage),
            modifier = Modifier.weight(1f),
            onClick = { onAction(ReadAloudPanelAction.ToBackstage) },
        )
        PanelActionButton(
            icon = Icons.Outlined.Settings,
            label = stringResource(R.string.setting),
            modifier = Modifier.weight(1f),
            onClick = { onAction(ReadAloudPanelAction.OpenSettings) },
        )
    }
}

/** 可点的纯文本按钮：旧版 `tv_pre` / `tv_next` / `tv_timer` 都是无边框 14sp 文本 */
@Composable
private fun PanelTextButton(
    text: String,
    onClick: () -> Unit,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium.copy(
            color = MaterialTheme.colorScheme.onBackground,
            fontFamily = LocalAppFonts.current.body,
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(appRadius()))
            .clickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onBackground),
                onClick = onClick,
            )
            .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.sm),
    )
}

/** 语速 ± 按钮：禁用时整体压透明（图标按钮只挡点击，不改观感） */
@Composable
private fun SpeedStepButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(imageVector = icon, contentDescription = contentDescription, tint = if (enabled) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * 四宫格单项：图标 + 12sp 标签，等宽。
 *
 * 有业务语义（图标与文案成对），不做成通用原语。
 */
@Composable
private fun PanelActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(appRadius()))
            .clickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onBackground),
                onClick = onClick,
            )
            .padding(vertical = AppSpacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(imageVector = icon, contentDescription = label, modifier = Modifier.size(AppIcons.md), tint = MaterialTheme.colorScheme.onBackground)
        Spacer(modifier = Modifier.height(AppSpacing.xs))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(
                color = MaterialTheme.colorScheme.onBackground,
                fontFamily = LocalAppFonts.current.body,
            ),
            maxLines = 1,
        )
    }
}

/**
 * 语速显示值 `(v + 5) / 10`：5 → 1.0、6 → 1.1。
 *
 * 用入参而不是 state 里的派生值——拖动中后台值还没变，必须显示手指当前的值。
 */
private fun speedText(value: Int): String = ((value + 5) / 10f).toString()

/** 走带行图标按钮的边长：旧版图标 30dp 裸放，这里给足 44dp 命中区 */
private val TransportButtonSize = 44.dp
