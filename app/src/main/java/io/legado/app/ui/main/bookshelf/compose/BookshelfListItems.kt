package io.legado.app.ui.main.bookshelf.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import io.legado.app.R
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.widget.components.AppBookCover
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.MenuBook

/**
 * 书架列表条目（标准列表 / 紧凑列表）。
 *
 * 与 View 版两个列表适配器渲染同样的内容：封面、未读角标或更新中转圈、书名、作者、
 * 阅读进度、最新章节、最后更新时间、标签与简介，全部由 [displayConfig] 控制显隐。
 *
 * 形态走 M3：条目是一张卡片（`MaterialTheme.colorScheme` 的 `surfaceContainerLow` 底），
 * 描边按用户开的「显示外边框」用 `outlineVariant`。点击反馈走 M3 默认 state layer（ripple）。
 *
 * ## 交互分工
 *
 * - 点整行 → 继续阅读（[onClick]）
 * - **点封面 → 书籍详情页**（[onCoverClick]）
 *
 * 「进详情」原本挂在长按上：长按没有任何视觉提示，用户发现不了（评审列为隐藏交互）。
 * 封面是条目里唯一有明确边界、且天然指代「这本书」的图形，点它进详情符合直觉；
 * 封面 75dp 宽 × 7:5（紧凑态 48dp），满足最小触摸目标。内层 `clickable` 会消费掉事件，
 * 所以点封面不会连带触发整行的继续阅读。
 */
@Composable
fun BookshelfListItem(
    modifier: Modifier = Modifier,
    bookItem: BookshelfBookItem,
    displayConfig: BookshelfDisplayConfig,
    onClick: (BookshelfBookItem) -> Unit,
    onCoverClick: (BookshelfBookItem) -> Unit,
) {
    if (displayConfig.isCompactList) {
        BookshelfCompactListItem(modifier, bookItem, displayConfig, onClick, onCoverClick)
    } else {
        BookshelfStandardListItem(modifier, bookItem, displayConfig, onClick, onCoverClick)
    }
}

@Composable
private fun BookshelfStandardListItem(
    modifier: Modifier,
    bookItem: BookshelfBookItem,
    displayConfig: BookshelfDisplayConfig,
    onClick: (BookshelfBookItem) -> Unit,
    onCoverClick: (BookshelfBookItem) -> Unit,
) {
    BookshelfItemContainer(
        modifier = modifier,
        displayConfig = displayConfig,
        onClick = { onClick(bookItem) },
    ) {
        BookshelfItemCover(
            bookItem = bookItem,
            width = AppDimens.shelfCoverWidth,
            onClick = { onCoverClick(bookItem) },
        )
        Spacer(modifier = Modifier.width(AppDimens.shelfCoverNameSpacing))
        Column(modifier = Modifier.weight(1f)) {
            BookshelfItemTitleRow(bookItem, displayConfig, AppDimens.shelfListLoadingSize)
            BookshelfMetaLine(
                icon = Icons.Outlined.AccountCircle,
                contentDescription = stringResource(R.string.author),
                text = bookItem.display.author,
                spacing = AppDimens.shelfMetaFirstSpacing,
                trailing = bookItem.lastUpdateText,
            )
            BookshelfMetaLine(
                icon = Icons.Outlined.Bookmark,
                contentDescription = stringResource(R.string.read_dur_progress),
                text = bookItem.display.durChapterTitle,
                spacing = AppDimens.shelfMetaSpacing,
            )
            BookshelfMetaLine(
                icon = Icons.Outlined.MenuBook,
                contentDescription = stringResource(R.string.lasted_show),
                text = bookItem.display.latestChapterTitle,
                spacing = AppDimens.shelfMetaSpacing,
            )
            BookshelfReadProgress(progress = bookItem.readProgress)
            BookshelfChips(chips = bookItem.chips, showBorder = displayConfig.showBookBorder)
            bookItem.intro?.takeIf { it.isNotBlank() }?.let {
                Text(
                    text = it,
                    modifier = Modifier.padding(top = AppDimens.shelfIntroSpacing),
                    style = shelfIntroStyle(),
                    maxLines = displayConfig.introLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun BookshelfCompactListItem(
    modifier: Modifier,
    bookItem: BookshelfBookItem,
    displayConfig: BookshelfDisplayConfig,
    onClick: (BookshelfBookItem) -> Unit,
    onCoverClick: (BookshelfBookItem) -> Unit,
) {
    val metaStyle = shelfMetaStyle()
    BookshelfItemContainer(
        modifier = modifier,
        displayConfig = displayConfig,
        onClick = { onClick(bookItem) },
    ) {
        BookshelfItemCover(
            bookItem = bookItem,
            width = AppDimens.shelfCoverWidthCompact,
            onClick = { onCoverClick(bookItem) },
        )
        Spacer(modifier = Modifier.width(AppDimens.shelfCoverNameSpacing))
        Column(modifier = Modifier.weight(1f)) {
            BookshelfItemTitleRow(bookItem, displayConfig, AppDimens.shelfListLoadingSize)
            // 紧凑列表把作者、阅读进度与更新时间并到一行
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = AppDimens.shelfMetaFirstSpacing),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BookshelfMetaIcon(
                    imageVector = Icons.Outlined.AccountCircle,
                    contentDescription = stringResource(R.string.author),
                )
                Spacer(modifier = Modifier.width(AppDimens.shelfMetaIconSpacing))
                Text(
                    text = bookItem.display.author.orEmpty(),
                    modifier = Modifier.weight(1f, fill = false),
                    style = metaStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "•",
                    modifier = Modifier.padding(horizontal = AppDimens.shelfMetaSpacing),
                    style = shelfChipStyle(),
                    maxLines = 1,
                )
                Text(
                    text = bookItem.display.durChapterTitle.orEmpty(),
                    modifier = Modifier.weight(1f),
                    style = metaStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                bookItem.lastUpdateText?.let {
                    Text(
                        text = it,
                        style = metaStyle,
                        maxLines = 1,
                    )
                }
            }
            BookshelfMetaLine(
                icon = Icons.Outlined.MenuBook,
                contentDescription = stringResource(R.string.lasted_show),
                text = bookItem.display.latestChapterTitle,
                spacing = AppDimens.shelfMetaSpacing,
            )
            BookshelfReadProgress(progress = bookItem.readProgress)
        }
    }
}

/**
 * 条目容器：卡片底 + 圆角 + 整行点击。
 *
 * 原来是"开外边框才画半透明底 + 描边，否则完全透明"——透明条目直接压在页面底上，
 * 页面底换成浅灰后，条目和页面之间没有任何分界，整屏糊成一片。
 * 改为一律铺 card 色：这正是分层方式（白卡片压灰底，不靠描边）。
 *
 * **列表项用固定描边**：卡片外观已统一为 M3 固定描边，不再有主题开关
 * （书详情、弹窗这类真正的卡片容器），书架列表项在实测截图里既没有描边也没有分隔线，
 * 相邻两条之间是纯空白。所以这里只有用户自己开的「显示外边框」才画线。
 *
 * 这里只管整行点击（继续阅读）。「进详情」已挪到封面自身上（见 [BookshelfListItem]），
 * 所以不再注册长按，也就退回普通 [clickable]、不再需要 `ExperimentalFoundationApi`。
 */
@Composable
private fun BookshelfItemContainer(
    modifier: Modifier,
    displayConfig: BookshelfDisplayConfig,
    onClick: () -> Unit,
    content: @Composable RowScope.() -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colorScheme.surfaceContainerLow)
            .then(
                if (displayConfig.showBookBorder) {
                    Modifier.border(
                        width = AppDimens.shelfItemBorderWidth,
                        color = colorScheme.outlineVariant,
                        shape = shape,
                    )
                } else {
                    Modifier
                },
            )
            .clickable(onClick = onClick)
            .padding(
                horizontal = if (displayConfig.showBookBorder) {
                    AppDimens.shelfItemBorderPadding
                } else {
                    AppDimens.shelfItemPaddingHorizontal
                },
                vertical = AppDimens.shelfItemPaddingVertical,
            ),
        verticalAlignment = Alignment.Top,
        content = content,
    )
}

/**
 * 封面：同时是「进书籍详情页」的点击目标（见 [BookshelfListItem] 的交互分工）。
 *
 * `clip` 必须排在 `clickable` 之前，ripple 才会被裁成封面圆角而不是一个方块；
 * 圆角值与 [AppBookCover] 内部裁剪的一致（[AppDimens.bookCoverCornerRadius]）。
 *
 * 封面原本只是图片，现在多了一个可点区域，必须补 `onClickLabel` + `Role.Button`——
 * 否则读屏只会读出书名图片，用户不知道它还能点。
 */
@Composable
private fun RowScope.BookshelfItemCover(
    bookItem: BookshelfBookItem,
    width: Dp,
    onClick: () -> Unit,
) {
    val detailLabel = stringResource(R.string.book_info)
    AppBookCover(
        modifier = Modifier
            .width(width)
            .aspectRatio(1f / AppDimens.SHELF_COVER_ASPECT)
            .clip(RoundedCornerShape(AppDimens.bookCoverCornerRadius))
            .clickable(
                onClickLabel = detailLabel,
                role = Role.Button,
                onClick = onClick,
            ),
        name = bookItem.display.name,
        author = bookItem.display.author,
        coverPath = bookItem.display.getDisplayCover(),
        galleryIdentity = bookItem.display.bookUrl,
        sourceOrigin = bookItem.display.origin,
        contentDescription = bookItem.display.name,
    )
}

/** 书名行：书名占满剩余宽度，右侧是未读角标或更新中转圈 */
@Composable
private fun BookshelfItemTitleRow(
    bookItem: BookshelfBookItem,
    displayConfig: BookshelfDisplayConfig,
    loadingSize: Dp,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = bookItem.display.name,
            modifier = Modifier
                .weight(1f)
                .padding(start = AppDimens.shelfTitleStartPadding),
            style = shelfTitleStyle(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        BookshelfItemStatus(
            modifier = Modifier.padding(start = AppDimens.shelfBadgeRowSpacing),
            bookItem = bookItem,
            showUnread = displayConfig.showUnread,
            loadingSize = loadingSize,
        )
    }
}
