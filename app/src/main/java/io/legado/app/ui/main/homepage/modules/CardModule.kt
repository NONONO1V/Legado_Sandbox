package io.legado.app.ui.main.homepage.modules
import androidx.compose.material3.ripple

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.data.entities.SearchBook
import io.legado.app.ui.main.homepage.HomepageBookItemUi
import io.legado.app.ui.main.homepage.HomepageShelfStateDot
import io.legado.app.ui.main.homepage.HomepageShelfStateIcon
import io.legado.app.ui.theme.AppSpacing
import androidx.compose.material3.MaterialTheme

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CardModule(
    books: List<HomepageBookItemUi>,
    onClick: (SearchBook, String?) -> Unit,
    onLongClick: ((SearchBook, String?) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    if (books.isEmpty()) return
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(books, key = { index, item -> "${item.book.bookUrl}:$index" }) { index, item ->
            val book = item.book
            Column(
                modifier = Modifier
                    .width(120.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .combinedClickable(
                        interactionSource = null,
                        indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                        onClick = { onClick(book, null) },
                        onLongClick = onLongClick?.let { cb -> { cb(book, null) } },
                    ),
            ) {
                Box {
                    HomepageBookCover(
                        name = book.name,
                        author = book.author,
                        coverUrl = book.coverUrl,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(5f / 7f),
                        cornerRadius = 0.dp,
                        identity = book.bookUrl,
                    )
                    // 新版样式：书架状态角标图标
                    HomepageShelfStateIcon(
                        shelfState = item.shelfState,
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                    )
                }
                // 书名区域
                Row(
                    modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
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
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                        maxLines = 2,
                        minLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
                // 简介，有内容时显示（无内容时收缩布局不占位）
                val intro = book.intro?.takeIf { it.isNotBlank() }?.replace("\\s+".toRegex(), " ")
                if (!intro.isNullOrBlank()) {
                    Text(
                        text = intro,
                        style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 12.dp),
                    )
                }
            }
        }
    }
}
