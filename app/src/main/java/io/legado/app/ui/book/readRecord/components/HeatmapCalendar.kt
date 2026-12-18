package io.legado.app.ui.book.readRecord.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.widget.components.M3Sheet
import androidx.compose.material3.ripple
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.utils.formatReadDuration
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close

enum class HeatmapMode {
    COUNT,
    TIME,
}

/** 阅读日历统计周期：日 / 周 / 月 / 年。 */
enum class HeatmapPeriod {
    DAY,
    WEEK,
    MONTH,
    YEAR,
}

private const val HEATMAP_COUNT_BASELINE = 6
private const val HEATMAP_TIME_BASELINE_MINUTES = 120

/**
 * 周期对应的日期闭区间。周边界固定为周一 → 周日，与日历网格的排布一致。
 */
private fun HeatmapPeriod.rangeOf(anchor: LocalDate): Pair<LocalDate, LocalDate> = when (this) {
    HeatmapPeriod.DAY -> anchor to anchor
    HeatmapPeriod.WEEK -> {
        val start = anchor.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        start to start.plusDays(6)
    }

    HeatmapPeriod.MONTH -> {
        val start = anchor.withDayOfMonth(1)
        start to anchor.with(TemporalAdjusters.lastDayOfMonth())
    }

    HeatmapPeriod.YEAR -> {
        val start = anchor.withDayOfYear(1)
        start to anchor.with(TemporalAdjusters.lastDayOfYear())
    }
}

/** 按周期步进锚点日期，供左右箭头翻页使用。 */
private fun HeatmapPeriod.shift(anchor: LocalDate, amount: Long): LocalDate = when (this) {
    HeatmapPeriod.DAY -> anchor.plusDays(amount)
    HeatmapPeriod.WEEK -> anchor.plusWeeks(amount)
    HeatmapPeriod.MONTH -> anchor.plusMonths(amount)
    HeatmapPeriod.YEAR -> anchor.plusYears(amount)
}

/**
 * 热力图顶栏左侧动作：阅读统计维度切换（按「次数」/ 按「时长」）。
 *
 * 用 M3 `FilterChip` 实现，选中态即当前 [currentMode]。
 *
 * @param currentMode 当前统计维度
 * @param onModeChanged 切换维度回调
 */
@Composable
fun HeatmapCalendarStartAction(
    currentMode: HeatmapMode,
    onModeChanged: (HeatmapMode) -> Unit,
) {
    Row {
        FilterChip(
            selected = currentMode == HeatmapMode.COUNT,
            onClick = { onModeChanged(HeatmapMode.COUNT) },
            modifier = Modifier.padding(end = 4.dp),
            border = null,
            label = { Text(text = stringResource(R.string.rr_heatmap_count), style = MaterialTheme.typography.labelMedium, maxLines = 1) },
        )
        FilterChip(
            selected = currentMode == HeatmapMode.TIME,
            onClick = { onModeChanged(HeatmapMode.TIME) },
            border = null,
            label = { Text(text = stringResource(R.string.rr_heatmap_duration), style = MaterialTheme.typography.labelMedium, maxLines = 1) },
        )
    }
}

/**
 * 热力图顶栏右侧动作：「清除筛选」（取消选中日期）。
 *
 * 用 M3 [TextButton] + 前置 Lucide `X` 图标实现。
 *
 * @param onClearDate 清除回调
 */
@Composable
fun HeatmapCalendarEndAction(
    onClearDate: () -> Unit,
) {
    TextButton(
        onClick = onClearDate,
    ) {
        Icon(
            imageVector = Icons.Outlined.Close,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = LocalContentColor.current,
        )
        Spacer(modifier = Modifier.width(AppSpacing.xs))
        Text(stringResource(R.string.rr_heatmap_clear_filter), maxLines = 1)
    }
}

/**
 * 统计周期选择器（日 / 周 / 月 / 年），切换后统计卡片与日历网格一起跟随。
 *
 * 用 M3 `FilterChip` 等分一行，选中态即当前 [period]。
 */
@Composable
private fun HeatmapPeriodSelector(
    period: HeatmapPeriod,
    onPeriodChanged: (HeatmapPeriod) -> Unit,
) {
    val labels = listOf(
        stringResource(R.string.rr_heatmap_period_day),
        stringResource(R.string.rr_heatmap_period_week),
        stringResource(R.string.rr_heatmap_period_month),
        stringResource(R.string.rr_heatmap_period_year),
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        HeatmapPeriod.entries.forEachIndexed { index, item ->
            FilterChip(
                selected = period == item,
                onClick = { onPeriodChanged(item) },
                modifier = Modifier.weight(1f),
                border = null,
                label = { Text(text = labels[index], style = MaterialTheme.typography.labelMedium, maxLines = 1) },
            )
        }
    }
}

/**
 * 热力图主体：周期选择（日 / 周 / 月 / 年）+ 周期头部（前后翻页 + 区间统计 pill）
 * + 星期表头 + 月历网格 + 图例 + 选中日摘要。
 *
 * 全部自绘：原 M3 `Surface` 容器改为 `Box` + 语义令牌取色，`Text` 一律 [BasicText]，
 * 翻页按钮用 M3 `IconButton`，格子底色由 [heatmapCellColor] 按阅读强度插值。
 *
 * @param dailyReadCounts 日期 → 当日阅读次数
 * @param dailyReadTimes 日期 → 当日阅读时长（毫秒）
 * @param currentMode 统计维度（次数 / 时长）
 * @param selectedDate 当前选中日期，null 为未选中
 * @param onDateSelected 选中 / 取消选中日期回调
 */
@Composable
fun HeatmapCalendarSection(
    dailyReadCounts: Map<LocalDate, Int>,
    dailyReadTimes: Map<LocalDate, Long>,
    currentMode: HeatmapMode,
    selectedDate: LocalDate?,
    onDateSelected: (LocalDate?) -> Unit,
) {
    val context = LocalContext.current

    val today = LocalDate.now()
    // 统计周期与锚点日期：锚点决定统计区间，也决定下方日历网格显示哪个月
    var period by remember { mutableStateOf(HeatmapPeriod.MONTH) }
    var anchorDate by remember { mutableStateOf(selectedDate ?: today) }
    // 在日历里点选某天后，统计区间跟随到该天所在的日 / 周 / 月 / 年
    LaunchedEffect(selectedDate) {
        selectedDate?.let { anchorDate = it }
    }
    val yearMonth = remember(anchorDate) { YearMonth.from(anchorDate) }
    val range = remember(anchorDate, period) { period.rangeOf(anchorDate) }
    val timesStr = stringResource(R.string.rr_heatmap_times)
    val dayUnitStr = stringResource(R.string.rr_heatmap_day_unit)
    val prevMonthStr = stringResource(R.string.rr_heatmap_prev_month)
    val nextMonthStr = stringResource(R.string.rr_heatmap_next_month)
    val prevPeriodStr = stringResource(R.string.rr_heatmap_prev_period)
    val nextPeriodStr = stringResource(R.string.rr_heatmap_next_period)
    val showByCountStr = stringResource(R.string.rr_heatmap_show_by_count)
    val showByDurationStr = stringResource(R.string.rr_heatmap_show_by_duration)
    val dateFormatStr = stringResource(R.string.rr_heatmap_date_format)
    val shortDateFormatStr = stringResource(R.string.rr_heatmap_short_date_format)

    val maxValue = remember(dailyReadCounts, dailyReadTimes, currentMode) {
        if (currentMode == HeatmapMode.COUNT) {
            (dailyReadCounts.values.maxOrNull() ?: 1).coerceAtLeast(HEATMAP_COUNT_BASELINE)
        } else {
            val maxTime = dailyReadTimes.values.maxOrNull() ?: 1L
            ((maxTime / 60000).toInt()).coerceAtLeast(HEATMAP_TIME_BASELINE_MINUTES)
        }
    }

    val periodDays = remember(range) {
        generateSequence(range.first) { it.plusDays(1) }
            .takeWhile { !it.isAfter(range.second) }
            .toList()
    }
    val periodReadCount = remember(periodDays, dailyReadCounts) {
        periodDays.sumOf { dailyReadCounts[it] ?: 0 }
    }
    val periodReadTime = remember(periodDays, dailyReadTimes) {
        periodDays.sumOf { dailyReadTimes[it] ?: 0L }
    }
    val activeDays = remember(periodDays, dailyReadCounts, dailyReadTimes) {
        periodDays.count { (dailyReadCounts[it] ?: 0) > 0 || (dailyReadTimes[it] ?: 0L) > 0L }
    }

    val periodTitle = when (period) {
        HeatmapPeriod.DAY -> anchorDate.format(DateTimeFormatter.ofPattern(dateFormatStr, Locale.CHINA))
        HeatmapPeriod.WEEK -> stringResource(
            R.string.rr_heatmap_date_range,
            range.first.format(DateTimeFormatter.ofPattern(shortDateFormatStr, Locale.CHINA)),
            range.second.format(DateTimeFormatter.ofPattern(shortDateFormatStr, Locale.CHINA)),
        )
        HeatmapPeriod.MONTH -> stringResource(R.string.rr_heatmap_year_month, yearMonth.year, yearMonth.monthValue)
        HeatmapPeriod.YEAR -> stringResource(R.string.rr_heatmap_year, anchorDate.year)
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        HeatmapPeriodSelector(
            period = period,
            onPeriodChanged = { period = it },
        )

        // 周期头部容器（原 M3 Surface）
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { anchorDate = period.shift(anchorDate, -1) }) {
                        Icon(imageVector = Icons.Outlined.ChevronLeft, contentDescription = if (period == HeatmapPeriod.MONTH) prevMonthStr else prevPeriodStr, tint = MaterialTheme.colorScheme.onSurface)
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = periodTitle,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontFamily = LocalAppFonts.current.body,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        Text(
                            text = if (currentMode == HeatmapMode.COUNT) showByCountStr else showByDurationStr,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontFamily = LocalAppFonts.current.mono,
                            ),
                        )
                    }
                    IconButton(onClick = { anchorDate = period.shift(anchorDate, 1) }) {
                        Icon(imageVector = Icons.Outlined.ChevronRight, contentDescription = if (period == HeatmapPeriod.MONTH) nextMonthStr else nextPeriodStr, tint = MaterialTheme.colorScheme.onSurface)
                    }
                }

                // 时长文案可能换行，用固有高度让三格等高、底边对齐
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MonthStatPill(
                        label = stringResource(R.string.rr_heatmap_read),
                        value = "$periodReadCount$timesStr",
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    MonthStatPill(
                        label = stringResource(R.string.rr_heatmap_duration),
                        value = formatReadDuration(context, periodReadTime),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    // 单日统计下「活跃天数」恒为 0/1，没有信息量，只在周/月/年展示
                    if (period != HeatmapPeriod.DAY) {
                        MonthStatPill(
                            label = stringResource(R.string.rr_heatmap_days),
                            value = "$activeDays$dayUnitStr",
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                    }
                }
            }
        }

        // 星期表头
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            listOf(
                stringResource(R.string.rr_heatmap_mon),
                stringResource(R.string.rr_heatmap_tue),
                stringResource(R.string.rr_heatmap_wed),
                stringResource(R.string.rr_heatmap_thu),
                stringResource(R.string.rr_heatmap_fri),
                stringResource(R.string.rr_heatmap_sat),
                stringResource(R.string.rr_heatmap_sun),
            ).forEach { day ->
                Text(
                    text = day,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = LocalAppFonts.current.body,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    ),
                    modifier = Modifier.weight(1f),
                )
            }
        }

        MonthCalendarGrid(
            yearMonth = yearMonth,
            dailyReadCounts = dailyReadCounts,
            dailyReadTimes = dailyReadTimes,
            mode = currentMode,
            maxValue = maxValue,
            selectedDate = selectedDate,
            focusedDate = anchorDate,
            onDateSelected = onDateSelected,
        )

        HeatmapLegend()

        if (selectedDate != null) {
            SelectedDateSummary(
                date = selectedDate,
                readCount = dailyReadCounts[selectedDate] ?: 0,
                readTime = dailyReadTimes[selectedDate] ?: 0L,
                onClearDate = { onDateSelected(null) },
            )
        }
    }
}

/**
 * 月历网格：按周分行的日期格子，格子底色 / 文字色随阅读强度变化（见 [heatmapCellColor] /
 * [heatmapTextColor]），今天与选中日有描边，非当月日期不可点。
 */
@Composable
fun MonthCalendarGrid(
    yearMonth: YearMonth,
    dailyReadCounts: Map<LocalDate, Int>,
    dailyReadTimes: Map<LocalDate, Long>,
    mode: HeatmapMode,
    maxValue: Int,
    selectedDate: LocalDate?,
    focusedDate: LocalDate,
    onDateSelected: (LocalDate?) -> Unit,
) {

    val firstDayOfMonth = yearMonth.atDay(1)
    val lastDayOfMonth = yearMonth.atEndOfMonth()
    val firstDayOfWeek = firstDayOfMonth.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    // 末行补齐到周日，保证每周都是整 7 格：否则月末不在周日时，最后一行只有 6 格，
    // 该行格子按 weight 平分整行 → 每个 1/6 宽，比上面 1/7 宽的格子大，参差不齐。
    // 补出来的次月日期走 isCurrentMonth=false 分支：淡显 + 不可点。
    val lastSunday = lastDayOfMonth.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))

    val days = remember(firstDayOfWeek, lastSunday) {
        generateSequence(firstDayOfWeek) { it.plusDays(1) }
            .takeWhile { !it.isAfter(lastSunday) }
            .toList()
    }

    val weeks = days.chunked(7)

    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        weeks.forEach { week ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                week.forEach { date ->
                    val isCurrentMonth = date.month == yearMonth.month

                    val value = if (mode == HeatmapMode.COUNT) {
                        dailyReadCounts[date] ?: 0
                    } else {
                        ((dailyReadTimes[date] ?: 0L) / 60000).toInt()
                    }

                    val isSelected = date == selectedDate
                    val isFocused = date == focusedDate
                    val backgroundColor = heatmapCellColor(
                        value = value,
                        maxValue = maxValue,
                        isCurrentMonth = isCurrentMonth,
                        isSelected = isSelected,
                    )
                    val textColor = heatmapTextColor(
                        value = value,
                        maxValue = maxValue,
                        isCurrentMonth = isCurrentMonth,
                        isSelected = isSelected,
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(backgroundColor)
                            .then(
                                if (isSelected) {
                                    Modifier.border(
                                        width = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.75f),
                                        shape = RoundedCornerShape(8.dp),
                                    )
                                } else if (isFocused) {
                                    Modifier.border(
                                        width = 2.dp,
                                        color = MaterialTheme.colorScheme.primary,
                                        shape = RoundedCornerShape(8.dp),
                                    )
                                } else {
                                    Modifier
                                },
                            )
                            .clickable(
                                interactionSource = null,
                                indication = ripple(color = textColor),
                                enabled = isCurrentMonth,
                            ) {
                                onDateSelected(if (isSelected) null else date)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = date.dayOfMonth.toString(),
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = textColor,
                                fontFamily = LocalAppFonts.current.mono,
                                fontWeight = if (isFocused || isSelected) FontWeight.Bold else FontWeight.Normal,
                            ),
                        )
                    }
                }
            }
        }
    }
}

/**
 * 周年视图的「周」列：一列 7 个 16dp 小色块，按阅读强度上色，今天有内描边。
 * 原 M3 `Surface`（带平台阴影）改为自绘 `Box`（去阴影，避免模拟器渲染瑕疵）。
 */
@Composable
fun HeatmapWeekColumn(
    week: List<LocalDate>,
    dailyReadCounts: Map<LocalDate, Int>,
    dailyReadTimes: Map<LocalDate, Long>,
    mode: HeatmapMode,
    maxValue: Int,
    selectedDate: LocalDate?,
    today: LocalDate,
    onDateSelected: (LocalDate?) -> Unit,
) {

    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerLow
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface

    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        week.forEach { date ->
            val value = if (mode == HeatmapMode.COUNT) {
                dailyReadCounts[date] ?: 0
            } else {
                ((dailyReadTimes[date] ?: 0L) / 60000).toInt()
            }

            val isSelected = date == selectedDate
            val isToday = date == today

            val color = when {
                isSelected -> MaterialTheme.colorScheme.primary
                value == 0 -> MaterialTheme.colorScheme.surfaceVariant
                else -> {
                    val intensity = (value.toFloat() / maxValue).coerceIn(0f, 1f)
                    Color(
                        red = onSurfaceColor.red * intensity + surfaceColor.red * (1 - intensity),
                        green = onSurfaceColor.green * intensity + surfaceColor.green * (1 - intensity),
                        blue = onSurfaceColor.blue * intensity + surfaceColor.blue * (1 - intensity),
                    )
                }
            }

            // 原 M3 Surface(带阴影) → 自绘 Box（去掉平台阴影）
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(color)
                    .clickable {
                        onDateSelected(
                            if (isSelected) null else date,
                        )
                    },
            ) {
                if (isToday && !isSelected) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(1.dp)
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.primary,
                                shape = RoundedCornerShape(2.dp),
                            ),
                    )
                }
            }
        }
    }
}

/** 图例：「少 → 多」文字 + 5 个强度渐变色块（第 0 格 `muted`，其余 secondary→primary 插值） */
@Composable
fun HeatmapLegend() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.rr_heatmap_less),
            style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = LocalAppFonts.current.body),
        )
        Spacer(modifier = Modifier.width(4.dp))
        repeat(5) { index ->
            val color = if (index == 0) {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f)
            } else {
                val ratio = index / 4f
                val intensity = ratio * ratio
                lerp(
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.42f),
                    MaterialTheme.colorScheme.primary,
                    intensity,
                )
            }
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .padding(1.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(color),
            ) {}
        }
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = stringResource(R.string.rr_heatmap_more),
            style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = LocalAppFonts.current.body),
        )
    }
}

@Composable
private fun MonthStatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.72f)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = LocalAppFonts.current.body,
                ),
                maxLines = 1,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontFamily = LocalAppFonts.current.body,
                    fontWeight = FontWeight.SemiBold,
                    // BasicText 没有 textAlign 参数，居中只能写进 style
                    textAlign = TextAlign.Center,
                ),
            )
        }
    }
}

@Composable
private fun SelectedDateSummary(
    date: LocalDate,
    readCount: Int,
    readTime: Long,
    onClearDate: () -> Unit,
) {
    val context = LocalContext.current

    val timesStr = stringResource(R.string.rr_heatmap_times)
    val dateFormatStr = stringResource(R.string.rr_heatmap_date_format)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = date.format(DateTimeFormatter.ofPattern(dateFormatStr, Locale.CHINA)),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontFamily = LocalAppFonts.current.body,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
                Text(
                    text = "${readCount}$timesStr · ${formatReadDuration(context, readTime)}",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = LocalAppFonts.current.mono,
                    ),
                )
            }

            HeatmapCalendarEndAction(onClearDate = onClearDate)
        }
    }
}

/**
 * 格子底色：选中→`primary`；非当月→`muted`(22%)；无记录→`muted`(38%)；
 * 有记录→`secondary`(42%) 到 `primary` 按强度**平方**插值（强度越高越偏 primary，低强度更淡）。
 */
@Composable
private fun heatmapCellColor(
    value: Int,
    maxValue: Int,
    isCurrentMonth: Boolean,
    isSelected: Boolean,
): Color {

    if (isSelected) {
        return MaterialTheme.colorScheme.primary
    }
    if (!isCurrentMonth) {
        return MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f)
    }
    if (value <= 0) {
        return MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f)
    }
    val ratio = (value.toFloat() / maxValue).coerceIn(0f, 1f)
    val intensity = ratio * ratio
    return lerp(
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.42f),
        MaterialTheme.colorScheme.primary,
        intensity,
    )
}

/**
 * 格子文字色：选中→`onPrimary`；非当月→`mutedForeground`(35%)；无记录→`mutedForeground`；
 * 强度 > 72% → `onPrimary`（深底配亮字），否则 `foreground`。
 */
@Composable
private fun heatmapTextColor(
    value: Int,
    maxValue: Int,
    isCurrentMonth: Boolean,
    isSelected: Boolean,
): Color {

    if (isSelected) {
        return MaterialTheme.colorScheme.onPrimary
    }
    if (!isCurrentMonth) {
        return MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    }
    if (value <= 0) {
        return MaterialTheme.colorScheme.onSurfaceVariant
    }
    val ratio = (value.toFloat() / maxValue).coerceIn(0f, 1f)
    return if (ratio > 0.72f) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurface
    }
}

@Composable
fun rememberDateRange(weeksToShow: Int): Pair<LocalDate, LocalDate> {
    val today = LocalDate.now()
    val startDate = today.minusWeeks(weeksToShow.toLong()).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    return remember(weeksToShow) { startDate to today }
}

@Composable
fun rememberWeeks(startDate: LocalDate, weeksToShow: Int): List<List<LocalDate>> = remember(startDate, weeksToShow) {
    (0 until weeksToShow).map { weekIndex ->
        (0 until 7).map { dayIndex ->
            startDate.plusWeeks(weekIndex.toLong()).plusDays(dayIndex.toLong())
        }
    }
}

@Composable
fun rememberDaysInRange(startDate: LocalDate, endDate: LocalDate): List<LocalDate> = remember(startDate, endDate) {
    generateSequence(startDate) { it.plusDays(1) }
        .takeWhile { !it.isAfter(endDate) }
        .toList()
}

/** 「更早无数据」提示行（周年视图顶部），弱化小字 */
@Composable
fun NoEarlierDataIndicator(modifier: Modifier = Modifier) {

    Text(
        text = stringResource(R.string.rr_heatmap_no_earlier_data),
        style = MaterialTheme.typography.bodySmall.copy(
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontFamily = LocalAppFonts.current.body,
        ),
        modifier = modifier,
    )
}

/**
 * 热力图底部弹窗：标题 / 副标题 / 维度切换 + [HeatmapCalendarSection]。
 *
 * 用 M3 原生底部面板（自带滚动 / 状态栏·手势条避让 / 灰阶）；调用方通过
 * 是否组合本 composable 来控制显示隐藏。
 */
@Composable
fun HeatmapCalendarBottomSheet(
    dailyReadCounts: Map<LocalDate, Int>,
    dailyReadTimes: Map<LocalDate, Long>,
    currentMode: HeatmapMode,
    selectedDate: LocalDate?,
    onDateSelected: (LocalDate?) -> Unit,
    onModeChanged: (HeatmapMode) -> Unit,
    onDismiss: () -> Unit,
) {

    // 面板自带滚动 / 状态栏·手势条避让 / 灰阶；标题与维度切换交给组件的标题行
    M3Sheet(
        show = true,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.rr_heatmap_title),
        endAction = {
            HeatmapCalendarStartAction(
                currentMode = currentMode,
                onModeChanged = onModeChanged,
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        ) {
            Text(
                text = stringResource(R.string.rr_heatmap_subtitle),
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = LocalAppFonts.current.body,
                ),
            )

            Spacer(modifier = Modifier.height(16.dp))

            HeatmapCalendarSection(
                dailyReadCounts = dailyReadCounts,
                dailyReadTimes = dailyReadTimes,
                currentMode = currentMode,
                selectedDate = selectedDate,
                onDateSelected = { date ->
                    onDateSelected(date)
                },
            )
        }
    }
}
