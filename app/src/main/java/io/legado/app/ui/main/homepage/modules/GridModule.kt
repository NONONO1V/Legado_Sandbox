package io.legado.app.ui.main.homepage.modules
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material3.ripple

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
fun GridModule(
    books: List<HomepageBookItemUi>,
    onClick: (SearchBook, String?) -> Unit,
    onLongClick: ((SearchBook, String?) -> Unit)? = null,
    modifier: Modifier = Modifier,
    columns: Int = 3,
    maxRows: Int? = null,
) {
    if (books.isEmpty()) return
    var rows = books.chunked(columns)
    if (maxRows != null) rows = rows.take(maxRows)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        for (row in rows) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                for (item in row) {
                    val book = item.book
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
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
                                cornerRadius = 4.dp,
                                identity = book.bookUrl,
                            )
                            // 新版样式：书架状态角标图标
                            HomepageShelfStateIcon(
                                shelfState = item.shelfState,
                                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
                            )
                        }
                        // 书名区域
                        Row(
                            modifier = Modifier.padding(top = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // 经典样式：显示小绿点（共享组件，见 HomepageShelfStateDot）
                            HomepageShelfStateDot(
                                shelfState = item.shelfState,
                                modifier = Modifier.padding(end = AppSpacing.xs),
                            )
                            Text(
                                text = book.name,
                                style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant).copy(color = MaterialTheme.colorScheme.onSurface),
                                maxLines = 2,
                                minLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
