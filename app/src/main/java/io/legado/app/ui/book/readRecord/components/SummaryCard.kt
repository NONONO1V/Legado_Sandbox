package io.legado.app.ui.book.readRecord.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import io.legado.app.R
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults

/**
 * 阅读统计总览卡片。
 *
 * 容器交给原生卡片（底色 / 圆角 / 描边 / 阴影全部跟主题槽位走），
 * 内容只排数据——旧实现里按背景亮度挑底色、自己加阴影的逻辑由此去掉。
 */
@Composable
fun SummaryCard(
    totalReadTime: Long,
    todayReadTime: Long,
    monthReadTime: Long,
    activeDays: Int,
    currentStreak: Int,
    longestStreak: Int,
    bookCount: Int,
) {

    val context = LocalContext.current

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(AppSpacing.lg)) {

                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.rr_total_read_achievement),
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontFamily = LocalAppFonts.current.body,
                                fontWeight = FontWeight.Medium,
                            ),
                        )

                        Spacer(modifier = Modifier.height(AppSpacing.md))

                        // ===== 主指标：累计时长是核心成就，大字独占一行，避免长数值在网格中折行 =====
                        StatItem(
                            label = stringResource(R.string.rr_total_read_time_label),
                            value = formatDuration(context, totalReadTime),
                            valueStyle = MaterialTheme.typography.headlineMedium,
                        )

                        Spacer(modifier = Modifier.height(AppSpacing.md))

                        HorizontalDivider()

                        Spacer(modifier = Modifier.height(AppSpacing.md))

                        // ===== 累计成就：值均为「x天/x本」短格式，4 列均分 =====
                        Row(modifier = Modifier.fillMaxWidth()) {
                            StatItem(
                                label = stringResource(R.string.rr_active_days),
                                value = stringResource(
                                    if (activeDays == 1) {
                                        R.string.rr_active_days_value_single
                                    } else {
                                        R.string.rr_active_days_value
                                    },
                                    activeDays,
                                ),
                                modifier = Modifier.weight(1f),
                                valueStyle = MaterialTheme.typography.titleMedium,
                            )
                            StatItem(
                                label = stringResource(R.string.rr_books_read),
                                value = stringResource(
                                    if (bookCount == 1) {
                                        R.string.rr_book_count_value_single
                                    } else {
                                        R.string.rr_book_count_value
                                    },
                                    bookCount,
                                ),
                                modifier = Modifier.weight(1f),
                                valueStyle = MaterialTheme.typography.titleMedium,
                            )
                            StatItem(
                                label = stringResource(R.string.rr_current_streak),
                                value = stringResource(
                                    if (currentStreak == 1) {
                                        R.string.rr_streak_value_single
                                    } else {
                                        R.string.rr_streak_value
                                    },
                                    currentStreak,
                                ),
                                modifier = Modifier.weight(1f),
                                valueStyle = MaterialTheme.typography.titleMedium,
                            )
                            StatItem(
                                label = stringResource(R.string.rr_longest_streak),
                                value = stringResource(
                                    if (longestStreak == 1) {
                                        R.string.rr_streak_value_single
                                    } else {
                                        R.string.rr_streak_value
                                    },
                                    longestStreak,
                                ),
                                modifier = Modifier.weight(1f),
                                valueStyle = MaterialTheme.typography.titleMedium,
                            )
                        }

                        Spacer(modifier = Modifier.height(AppSpacing.md))

                        // ===== 近期时长：值可能达「xx小时xx分钟」，2 列布局预留宽度防止折行 =====
                        Row(modifier = Modifier.fillMaxWidth()) {
                            StatItem(
                                label = stringResource(R.string.rr_today_read_time),
                                value = formatDuration(context, todayReadTime),
                                modifier = Modifier.weight(1f),
                                valueStyle = MaterialTheme.typography.titleMedium,
                            )
                            StatItem(
                                label = stringResource(R.string.rr_month_read_time),
                                value = formatDuration(context, monthReadTime),
                                modifier = Modifier.weight(1f),
                                valueStyle = MaterialTheme.typography.titleMedium,
                            )
                        }
                    }

        }
    }
}

@Composable
private fun StatItem(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    // 默认 TextStyle.Default：MaterialTheme.typography 是 @Composable 读取，不能放进默认参数，
    // 由 7 个调用点在 composable 上下文显式传入 M3 档位。
    valueStyle: TextStyle = TextStyle.Default,
) {

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.Start,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = LocalAppFonts.current.body,
            ),
        )
        Spacer(modifier = Modifier.height(AppSpacing.xxs))
        Text(
            text = value,
            style = valueStyle.copy(
                color = MaterialTheme.colorScheme.primary,
                fontFamily = LocalAppFonts.current.body,
                fontWeight = FontWeight.Bold,
            ),
        )
    }
}

/**
 * 时长格式化：x小时x分钟 / x小时 / x分钟 / x秒。
 * 小时不折算为天，累计阅读时长以总小时数展示（如 104小时30分钟），
 * 让「总时长」与「今日/本月时长」保持同一度量口径。
 */
private fun formatDuration(context: android.content.Context, mss: Long): String {
    val totalSeconds = mss / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return when {
        hours > 0 -> {
            val hourStr = context.getString(if (hours == 1L) R.string.rr_hour else R.string.rr_hours)
            if (minutes > 0) {
                val minStr = context.getString(if (minutes == 1L) R.string.rr_minute else R.string.rr_minutes)
                "$hours$hourStr$minutes$minStr"
            } else {
                "$hours$hourStr"
            }
        }
        minutes > 0 -> {
            val minStr = context.getString(if (minutes == 1L) R.string.rr_minute else R.string.rr_minutes)
            "$minutes$minStr"
        }
        else -> {
            val secStr = context.getString(if (seconds == 1L) R.string.rr_second else R.string.rr_seconds)
            "$seconds$secStr"
        }
    }
}
