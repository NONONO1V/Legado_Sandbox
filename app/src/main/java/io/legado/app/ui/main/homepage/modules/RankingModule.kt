package io.legado.app.ui.main.homepage.modules

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import io.legado.app.R
import io.legado.app.data.entities.SearchBook
import io.legado.app.ui.main.homepage.HomepageBookItemUi
import io.legado.app.ui.main.homepage.HomepageShelfStateDot
import io.legado.app.ui.main.homepage.HomepageShelfStateIcon
import androidx.compose.material3.ripple
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.widget.components.card.GlassCard
import io.legado.app.utils.StringUtils
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore

private const val INITIAL_COUNT = 5
private const val MAX_COUNT = 20

@Composable
fun RankingModule(
    books: List<HomepageBookItemUi>,
    onClick: (SearchBook, String?) -> Unit,
    onLongClick: ((SearchBook, String?) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var visibleCount by rememberSaveable { mutableIntStateOf(INITIAL_COUNT) }
    val displayBooks = books.take(visibleCount)

    // 圆角走 GlassCard 默认 16dp（原显式 16dp，等价）：同页外卡统一一档
    GlassCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .padding(top = 12.dp)
                .animateContentSize(),
        ) {
            displayBooks.forEachIndexed { index, item ->
                RankingItem(
                    rank = index + 1,
                    item = item,
                    onClick = onClick,
                    onLongClick = onLongClick,
                )
            }
            if (books.size > INITIAL_COUNT) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            visibleCount = if (visibleCount == INITIAL_COUNT) MAX_COUNT else INITIAL_COUNT
                        }
                        .padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val isExpanded = visibleCount > INITIAL_COUNT
                    // 收起态用 mutedForeground 而非 border：border 是描边槽位，
                    // 拿来当前景色对比度不足
                    val expandTint = if (isExpanded) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                    Icon(imageVector = if (isExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, contentDescription = null, modifier = Modifier.size(20.dp), tint = expandTint)
                    Text(
                        text = if (isExpanded) stringResource(R.string.homepage_collapse) else stringResource(R.string.homepage_expand_all),
                        style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant).copy(
                            fontWeight = FontWeight.Medium,
                            color = expandTint,
                        ),
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RankingItem(
    rank: Int,
    item: HomepageBookItemUi,
    onClick: (SearchBook, String?) -> Unit,
    onLongClick: ((SearchBook, String?) -> Unit)? = null,
) {
    val book = item.book
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .combinedClickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = { onClick(book, null) },
                onLongClick = onLongClick?.let { cb -> { cb(book, null) } },
            )
            .padding(vertical = 4.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 字重上限 Bold：theme-styles.md §7.4 禁用 Black（原 M3 代码此处为 FontWeight.Black）
        Text(
            text = "$rank",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface).copy(
                fontWeight = FontWeight.Bold,
                fontStyle = if (rank <= 3) FontStyle.Italic else FontStyle.Normal,
                color = if (rank <= 3) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                // BasicText 没有 textAlign 参数，对齐写进 TextStyle
                textAlign = TextAlign.Center,
            ),
            modifier = Modifier
                .width(42.dp)
                .padding(start = 2.dp, end = 10.dp),
        )
        // 封面（带书架状态图标）
        Box {
            HomepageBookCover(
                name = book.name,
                author = book.author,
                coverUrl = book.coverUrl,
                modifier = Modifier
                    .width(52.dp)
                    .aspectRatio(5f / 7f),
                cornerRadius = 4.dp,
                identity = book.bookUrl,
            )
            // 新版样式：书架状态角标图标
            HomepageShelfStateIcon(
                shelfState = item.shelfState,
                modifier = Modifier.align(Alignment.TopEnd).padding(2.dp),
            )
        }
        Column(
            modifier = Modifier
                .padding(start = 8.dp)
                .weight(1f),
        ) {
            // 书名区域
            Row(
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 经典样式：显示小绿点（共享组件，见 HomepageShelfStateDot）
                HomepageShelfStateDot(
                    shelfState = item.shelfState,
                    modifier = Modifier.padding(end = AppSpacing.xs),
                )
                Text(
                    text = book.name,
                    style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface).copy(
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            // 字数和作者在同一行显示
            val authorLine = buildString {
                val wc = StringUtils.wordCountFormat(book.wordCount)
                if (wc.isNotEmpty()) append(wc)
                if (book.author.isNotBlank()) {
                    if (isNotEmpty()) append(" · ")
                    append(book.author)
                }
            }
            if (authorLine.isNotBlank()) {
                Text(
                    text = authorLine,
                    style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            // 分类单独一行显示
            val kind = book.kind?.split(",")?.firstOrNull()
            if (!kind.isNullOrBlank()) {
                Text(
                    text = kind,
                    style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            // 简介，最多两行显示，超出部分省略
            val intro = book.intro?.takeIf { it.isNotBlank() }?.replace("\\s+".toRegex(), " ")
            if (!intro.isNullOrBlank()) {
                Text(
                    text = intro,
                    style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}
