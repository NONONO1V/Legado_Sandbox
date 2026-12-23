package io.legado.app.ai

import io.legado.app.constant.PreferKey
import io.legado.app.utils.getPrefInt
import io.legado.app.utils.putPrefInt
import splitties.init.appCtx
import java.util.Locale
import kotlin.math.ceil

/**
 * AI 助手的上下文窗口与自动压缩设置。
 *
 * 窗口上限与压缩阈值都是助手级偏好，不随单个提供商切换；阈值 0 表示关闭自动压缩。
 */
object AiContextSettings {

    val WINDOWS: List<Int> = listOf(32_000, 64_000, 128_000, 256_000, 512_000, 1_000_000)

    const val DEFAULT_WINDOW = 32_000
    const val DEFAULT_THRESHOLD_PERCENT = 70

    /** 自动压缩阈值允许的最大百分比，留出至少 10% 给模型回复。 */
    const val MAX_THRESHOLD_PERCENT = 90

    fun window(): Int = appCtx.getPrefInt(PreferKey.aiContextWindow, DEFAULT_WINDOW)
        .takeIf { it > 0 } ?: DEFAULT_WINDOW

    fun thresholdPercent(): Int = appCtx.getPrefInt(
        PreferKey.aiContextCompactionThreshold,
        DEFAULT_THRESHOLD_PERCENT,
    ).coerceIn(0, MAX_THRESHOLD_PERCENT)

    fun setWindow(tokens: Int) {
        appCtx.putPrefInt(PreferKey.aiContextWindow, tokens.coerceIn(WINDOWS.first(), WINDOWS.last()))
    }

    fun setThresholdPercent(percent: Int) {
        appCtx.putPrefInt(PreferKey.aiContextCompactionThreshold, percent.coerceIn(0, MAX_THRESHOLD_PERCENT))
    }

    fun thresholdTokens(): Int = thresholdPercent().let { percent ->
        if (percent == 0) Int.MAX_VALUE.toLong() else window().toLong() * percent / 100
    }.toInt()

    /** 32K、128K、1M 这类档位标签。 */
    fun windowLabel(tokens: Int): String = when {
        tokens >= 1_000_000 -> "${tokens / 1_000_000}M"
        tokens >= 1_000 -> "${tokens / 1_000}K"
        else -> tokens.toString()
    }

    /** 当前占用量的展示文案，如 12.3K 或 980。 */
    fun formatTokens(tokens: Int): String = when {
        tokens >= 1_000 -> {
            val value = tokens / 1_000.0
            val text = if (value < 10) "%.1f".format(Locale.US, value) else "%.0f".format(Locale.US, value)
            "${text}K"
        }
        else -> tokens.toString()
    }

    /**
     * 粗略估算消息列表占用的 token 数。
     *
     * 中文按约 2/3 字符每 token、其余按 4 字符每 token，再加每条消息的结构开销；
     * 略偏高估以提前触发压缩，避免恰好顶满接口上限。
     */
    fun estimateTokens(messages: List<AiChatMessage>): Int {
        if (messages.isEmpty()) return 0
        var cjk = 0
        var other = 0
        fun count(text: String) {
            for (ch in text) {
                if (ch.code in 0x3000..0x9FFF || ch.code in 0xAC00..0xD7AF ||
                    ch.code in 0xF900..0xFAFF || ch.code in 0xFF00..0xFFEF
                ) {
                    cjk++
                } else {
                    other++
                }
            }
        }
        messages.forEach { message ->
            message.content?.let(::count)
            message.toolCalls.forEach { call ->
                count(call.name)
                count(call.arguments)
            }
        }
        val estimated = ceil(cjk * 2.0 / 3.0) + ceil(other / 4.0) + messages.size * 4
        return estimated.toInt().coerceAtLeast(1)
    }
}
