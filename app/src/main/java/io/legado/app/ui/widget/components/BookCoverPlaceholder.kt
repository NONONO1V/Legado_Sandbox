package io.legado.app.ui.widget.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.LocalAppFonts
import androidx.compose.material3.MaterialTheme

/**
 * 封面衬底色：卡片色与柔和色之间取中。
 *
 * 只用于「正在加载」和「不显示书名」这类无内容场景，以及排版占位封面自身；
 * 真实封面图片一律不铺底色，透明区域直接透出所在卡片/页面。
 */
@Composable
internal fun bookCoverSurfaceColor() = lerp(
    MaterialTheme.colorScheme.surfaceContainerLow,
    MaterialTheme.colorScheme.surfaceVariant,
    0.45f,
)

/**
 * 书名块里「书名之外的固定高度」：8dp 间隔 + 1dp 分隔线。
 *
 * 算书名还剩几行时先扣掉它，否则最后一行会把分隔线顶出可用高度、画到作者名上。
 */
private val TitleBlockReserve = 9.dp

/**
 * 无封面或封面加载失败时的排版式占位封面。
 *
 * 取代旧版「灰蓝插画 + 竖排描边书名」：底色随主题、书名横排、无描边，
 * 顶部一小段主题色竖条与细分隔线作为唯一装饰。窄于 72dp 时自动切到首字变体，
 * 避免列表小封面上挤成一团。
 *
 * **版面分配顺序**：装饰条与作者名先按自身高度落位，书名只吃剩下的空间，行数按剩余高度
 * 现算（最多 3 行，放不下就减行、末尾省略）。早期书名固定 3 行，长书名或系统字号放大时
 * 会把作者名顶出封面、只在底部露出一半。
 *
 * 颜色全部读 M3 主题角色色，字体读 [LocalAppFonts]，不写死色值与字体族。
 */
@Composable
fun BookCoverPlaceholder(
    name: String,
    author: String?,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = AppDimens.bookCoverCornerRadius,
    drawAuthor: Boolean = true,
) {
    val shape = RoundedCornerShape(cornerRadius)
    BoxWithConstraints(
        modifier = modifier
            .clip(shape)
            .background(bookCoverSurfaceColor()),
    ) {
        if (maxWidth < 72.dp) {
            BookCoverInitial(
                name = name,
                accent = MaterialTheme.colorScheme.primary,
                foreground = MaterialTheme.colorScheme.onSurface,
            )
        } else {
            val titleSize = (maxWidth.value * 0.13f).coerceIn(11f, 22f)
            // 书名行高（dp）：sp 转 dp 会吃到系统字体缩放，算「还放得下几行」必须用它而不是 sp 数
            val titleLineHeight = with(LocalDensity.current) {
                (titleSize * 1.35f).sp.toDp()
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        horizontal = maxWidth * 0.12f,
                        vertical = maxHeight * 0.10f,
                    ),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    Modifier
                        .width(3.dp)
                        .height(18.dp)
                        .clip(RoundedCornerShape(1.5.dp))
                        .background(MaterialTheme.colorScheme.primary),
                )
                // 书名块带 weight：装饰条与作者名先按自身高度落位，书名只吃剩下的空间。
                // fill = false 让短书名仍按内容收起来，SpaceBetween 照旧把它居中。
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                ) {
                    // 这里的 maxHeight 是书名块分到的高度，要先扣掉书名下方「间隔 + 分隔线」
                    val titleSpace = maxHeight - TitleBlockReserve
                    // 连一行都放不下时干脆不画书名（只留装饰条与作者名），别让它压到作者名上
                    if (titleSpace >= titleLineHeight) {
                        val maxTitleLines =
                            (titleSpace.value / titleLineHeight.value).toInt().coerceIn(1, 3)
                        Column {
                            Text(
                                text = name.trim(),
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = titleSize.sp,
                                    lineHeight = (titleSize * 1.35f).sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontFamily = LocalAppFonts.current.heading,
                                ),
                                maxLines = maxTitleLines,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(TitleBlockReserve - 1.dp))
                            Box(Modifier.width(24.dp).height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
                        }
                    }
                }
                if (drawAuthor && !author.isNullOrBlank()) {
                    Text(
                        text = author.trim(),
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = LocalAppFonts.current.body,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun BookCoverInitial(
    name: String,
    accent: Color,
    foreground: Color,
) {
    Box(Modifier.fillMaxSize()) {
        Text(
            text = name.trim().firstOrNull()?.toString() ?: "?",
            style = MaterialTheme.typography.headlineSmall.copy(
                color = foreground,
                fontFamily = LocalAppFonts.current.heading,
            ),
            modifier = Modifier.align(Alignment.Center),
        )
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = 8.dp, bottom = 8.dp)
                .width(16.dp)
                .height(2.dp)
                .clip(RoundedCornerShape(1.dp))
                .background(accent),
        )
    }
}
