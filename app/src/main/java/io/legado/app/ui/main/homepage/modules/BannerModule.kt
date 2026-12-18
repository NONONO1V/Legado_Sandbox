package io.legado.app.ui.main.homepage.modules

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import io.legado.app.data.entities.SearchBook
import io.legado.app.ui.main.homepage.HomepageBookItemUi
import io.legado.app.ui.main.homepage.HomepageShelfStateIcon
import androidx.compose.material3.ripple
import androidx.compose.material3.MaterialTheme

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BannerModule(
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
            Box {
                HomepageBookCover(
                    name = book.name,
                    author = book.author,
                    coverUrl = book.coverUrl,
                    modifier = Modifier
                        .width(96.dp)
                        .aspectRatio(5f / 7f)
                        .clip(RoundedCornerShape(12.dp))
                        .combinedClickable(
                            interactionSource = null,
                            indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                            onClick = { onClick(book, null) },
                            onLongClick = onLongClick?.let { cb -> { cb(book, null) } },
                        ),
                    cornerRadius = 12.dp,
                    identity = book.bookUrl,
                )
                // 新版样式：书架状态角标图标
                HomepageShelfStateIcon(
                    shelfState = item.shelfState,
                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
                )
            }
        }
    }
}
