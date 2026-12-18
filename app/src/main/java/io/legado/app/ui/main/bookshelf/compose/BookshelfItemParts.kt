package io.legado.app.ui.main.bookshelf.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.help.book.BookTagMatcher
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.LocalAppFonts

/** 条目文字字号：对齐原 item_bookshelf_* 布局，避免换风格时观感漂移 */
internal const val SHELF_TITLE_TEXT_SIZE = 16
internal const val SHELF_META_TEXT_SIZE = 13
internal const val SHELF_INTRO_TEXT_SIZE = 12
internal const val SHELF_CHIP_TEXT_SIZE = 11

/** 未读角标字号：对齐 archive-main 的 10sp，比原 BadgeView 的 11sp 再小一档 */
internal const val SHELF_BADGE_TEXT_SIZE = 10

/**
 * 各档文字的行高（sp）。
 *
 * Compose 的 Text 默认行高会继承 MaterialTheme 的 bodyLarge（24sp），13sp 的文字每行自带
 * 约 5dp 上下空隙，行与行之间看起来隔了一大截；这里逐档压紧到字号 + 3sp 左右，
 * 观感对齐 includeFontPadding=false 的 TextView。
 */
internal const val SHELF_TITLE_LINE_HEIGHT = 20
internal const val SHELF_META_LINE_HEIGHT = 16
internal const val SHELF_INTRO_LINE_HEIGHT = 16
internal const val SHELF_CHIP_LINE_HEIGHT = 14
internal const val SHELF_BADGE_LINE_HEIGHT = 12

/**
 * metadata 行首图标的下移量。
 *
 * 行盒（[SHELF_META_LINE_HEIGHT] 16dp）比字号（[SHELF_META_TEXT_SIZE] 13sp）大，字形并不落在
 * 行盒的几何中心，图标按 `CenterVertically` 装配会比文字略微偏高；补这一点点下移两者才同线。
 */
private val MetaIconVerticalOffset = 1.dp

/**
 * 条目的文本样式出口。
 *
 * 取色一律走 [MaterialTheme.colorScheme]（由应用主题 M3 角色色生成），字体统一从
 * [io.legado.app.ui.theme.LocalAppFonts] 取：条目层保留对齐 View 版的固定字号档位，
 * 但颜色与主题同源，避免同一档文字在不同页面长出不同颜色。
 */
@Composable
internal fun shelfTitleStyle(): TextStyle = TextStyle(
    color = MaterialTheme.colorScheme.onSurface,
    fontFamily = LocalAppFonts.current.body,
    fontSize = SHELF_TITLE_TEXT_SIZE.sp,
    lineHeight = SHELF_TITLE_LINE_HEIGHT.sp,
    fontWeight = FontWeight.Medium,
)

@Composable
internal fun shelfMetaStyle(): TextStyle = TextStyle(
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    fontFamily = LocalAppFonts.current.body,
    fontSize = SHELF_META_TEXT_SIZE.sp,
    lineHeight = SHELF_META_LINE_HEIGHT.sp,
)

@Composable
internal fun shelfIntroStyle(): TextStyle = TextStyle(
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    fontFamily = LocalAppFonts.current.body,
    fontSize = SHELF_INTRO_TEXT_SIZE.sp,
    lineHeight = SHELF_INTRO_LINE_HEIGHT.sp,
)

@Composable
internal fun shelfChipStyle(): TextStyle = TextStyle(
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    fontFamily = LocalAppFonts.current.body,
    fontSize = SHELF_CHIP_TEXT_SIZE.sp,
    lineHeight = SHELF_CHIP_LINE_HEIGHT.sp,
)

/**
 * 未读角标 / 更新中转圈。
 *
 * 更新中优先显示转圈（与 View 版一致）；数量为 0 或开关关闭时整体隐藏。
 *
 * 取色成对使用 M3 色槽，**不在渲染端算亮度**：
 * - 有新章节 → `primary` 底 + `onPrimary` 字（M3 色槽成对，对比度由 colorScheme 保证）；
 * - 无新章节 → `secondaryContainer` 底 + `onSecondaryContainer` 字，与同文件
 *   [BookshelfChips] 同一对槽位。
 *
 * 曾按 `badgeColor.luminance() > 0.5f` 在两色之间二选一——`luminance()` 是渲染期启发式：
 * 主题把 primary 换成中间亮度时两个分支都对比不足，而 background 当文字色也不属于
 * 任何语义配对。改用成对的 on* 色槽后不再需要这类启发式。
 */
@Composable
internal fun BookshelfItemStatus(
    modifier: Modifier = Modifier,
    bookItem: BookshelfBookItem,
    showUnread: Boolean,
    loadingSize: Dp,
) {
    val colorScheme = MaterialTheme.colorScheme
    if (bookItem.isUpdating) {
        CircularProgressIndicator(
            modifier = modifier.size(loadingSize),
            color = colorScheme.primary,
            strokeWidth = 2.dp,
        )
        return
    }
    if (!showUnread || bookItem.unreadCount <= 0) return
    val badgeBackground: Color
    val badgeTextColor: Color
    if (bookItem.hasNewChapter) {
        badgeBackground = colorScheme.primary
        badgeTextColor = colorScheme.onPrimary
    } else {
        badgeBackground = colorScheme.secondaryContainer
        badgeTextColor = colorScheme.onSecondaryContainer
    }
    Box(
        modifier = modifier
            .defaultMinSize(
                minWidth = AppDimens.shelfBadgeMinSize,
                minHeight = AppDimens.shelfBadgeMinSize,
            )
            // 胶囊形：方形圆角在小尺寸角标上观感生硬
            .clip(CircleShape)
            .background(badgeBackground)
            .padding(
                horizontal = AppDimens.shelfBadgePaddingHorizontal,
                vertical = AppDimens.shelfBadgePaddingVertical,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = bookItem.unreadCount.toString(),
            style = TextStyle(
                color = badgeTextColor,
                fontFamily = LocalAppFonts.current.mono,
                fontSize = SHELF_BADGE_TEXT_SIZE.sp,
                lineHeight = SHELF_BADGE_LINE_HEIGHT.sp,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
        )
    }
}

/** 带图标的 metadata 行（作者 / 阅读进度 / 最新章节），可选在行尾追加最后更新时间 */
@Composable
internal fun BookshelfMetaLine(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    contentDescription: String,
    text: String?,
    spacing: Dp,
    trailing: String? = null,
) {
    val metaStyle = shelfMetaStyle()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = spacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BookshelfMetaIcon(imageVector = icon, contentDescription = contentDescription)
        Spacer(modifier = Modifier.width(AppDimens.shelfMetaIconSpacing))
        Text(
            text = text.orEmpty(),
            modifier = Modifier.weight(1f),
            style = metaStyle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        trailing?.takeIf { it.isNotBlank() }?.let {
            Text(
                text = it,
                style = metaStyle,
                maxLines = 1,
            )
        }
    }
}

/** metadata 行首图标：Lucide 矢量图，着色取次要文字色 */
@Composable
internal fun BookshelfMetaIcon(
    modifier: Modifier = Modifier,
    imageVector: ImageVector,
    contentDescription: String,
) {
    Icon(
        imageVector = imageVector,
        contentDescription = contentDescription,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            .size(AppDimens.shelfMetaIconSize)
            // offset 只改绘制位置、不参与测量，所以不会把行高撑起来
            .offset(y = MetaIconVerticalOffset),
    )
}

/** 阅读进度条与百分比：进度为 null（未读或开关关闭）时整行隐藏 */
@Composable
internal fun BookshelfReadProgress(
    modifier: Modifier = Modifier,
    progress: Float?,
) {
    if (progress == null) return
    val accent = MaterialTheme.colorScheme.primary
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                top = AppDimens.shelfProgressSpacing,
                bottom = AppDimens.shelfProgressVerticalPadding,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            modifier = Modifier
                .weight(1f)
                .height(AppDimens.shelfProgressThickness),
            color = accent,
            trackColor = accent.copy(alpha = AppDimens.SHELF_PROGRESS_TRACK_ALPHA),
        )
        Text(
            text = "${(progress * 100).toInt()}%",
            style = shelfChipStyle(),
            maxLines = 1,
        )
    }
}

/** 标签 / 字数 / 分类胶囊，自动换行 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BookshelfChips(
    modifier: Modifier = Modifier,
    chips: List<BookshelfChip>,
    showBorder: Boolean,
) {
    if (chips.isEmpty()) return
    val colorScheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(AppDimens.shelfTagChipCornerRadius)
    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = AppDimens.shelfTagRowsSpacing),
        horizontalArrangement = Arrangement.spacedBy(AppDimens.shelfTagChipSpacing),
        verticalArrangement = Arrangement.spacedBy(AppDimens.shelfTagChipVerticalSpacing),
    ) {
        chips.forEach { chip ->
            val chipModifier = if (showBorder) {
                Modifier
                    .clip(shape)
                    .background(colorScheme.secondaryContainer)
                    .border(
                        width = AppDimens.shelfTagChipBorderWidth,
                        color = colorScheme.outlineVariant,
                        shape = shape,
                    )
            } else {
                Modifier
                    .clip(shape)
                    .background(colorScheme.secondaryContainer)
            }
            Box(
                modifier = chipModifier.padding(
                    horizontal = AppDimens.shelfTagChipPaddingHorizontal,
                    vertical = AppDimens.shelfTagChipPaddingVertical,
                ),
            ) {
                Text(
                    text = chip.label(),
                    style = shelfChipStyle(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 书籍标签带菱形前缀，前缀字号按 [BookTagMatcher.TAG_MARKER_SCALE] 缩小 */
private fun BookshelfChip.label(): AnnotatedString = if (bookTag) {
    buildAnnotatedString {
        withStyle(
            SpanStyle(fontSize = SHELF_CHIP_TEXT_SIZE.sp * BookTagMatcher.TAG_MARKER_SCALE),
        ) {
            append(BookTagMatcher.TAG_MARKER)
        }
        append(text)
    }
} else {
    AnnotatedString(text)
}
