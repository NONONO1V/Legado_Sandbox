package io.legado.app.ui.book.cacheSelector.components


import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bumptech.glide.integration.compose.ExperimentalGlideComposeApi
import com.bumptech.glide.integration.compose.GlideImage
import io.legado.app.ui.book.cacheSelector.BookCacheItem
import io.legado.app.ui.book.cacheSelector.cacheSelectorTintContainerColor
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.model.BookCover
import io.legado.app.ui.widget.components.BookCoverPlaceholder
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Checkbox
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import io.legado.app.ui.theme.AppSpacing

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
fun BookCacheItemCard(
    item: BookCacheItem,
    onToggleSelect: () -> Unit,
    accentColor: Color,
) {
    val borderColor = if (item.isSelected) {
        accentColor.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f)
    }

    // 选中态换 tint 底 + accent 描边，两者都走 Card 的 colors / border 参数
    Card(
        // 与搜索框、汇总条同一水平边距；padding 放在 clickable 之前，点击区仍是整张卡片
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clickable(onClick = { onToggleSelect() }),
        colors = CardDefaults.cardColors(containerColor = if (item.isSelected) {
            cacheSelectorTintContainerColor(accentColor)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        }),
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(modifier = Modifier.padding(AppSpacing.lg)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // 封面
                        Box(
                            modifier = Modifier
                                .size(48.dp, 68.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            val coverUrl = BookCover.getDisplayCover(item.book)
                            if (!coverUrl.isNullOrEmpty()) {
                                GlideImage(
                                    model = coverUrl,
                                    contentDescription = item.book.name,
                                    modifier = Modifier
                                        .size(48.dp, 68.dp)
                                        .clip(RoundedCornerShape(6.dp)),
                                    contentScale = ContentScale.Crop,
                                ) {
                                    it.load(coverUrl)
                                        .placeholder(BookCover.defaultDrawable)
                                        .error(BookCover.defaultDrawable)
                                }
                            } else {
                                BookCoverPlaceholder(
                                    name = item.book.name,
                                    author = item.book.author,
                                    modifier = Modifier.fillMaxSize(),
                                    cornerRadius = 6.dp,
                                )
                            }
                        }

                        Spacer(Modifier.width(12.dp))

                        // 书名 + 作者
                        Column(
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = item.book.name,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontFamily = LocalAppFonts.current.body,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = item.book.getRealAuthor(),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontFamily = LocalAppFonts.current.body,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Spacer(Modifier.width(8.dp))

                        // 缓存大小
                        Text(
                            text = item.formattedSize,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = accentColor,
                                fontFamily = LocalAppFonts.current.body,
                                fontWeight = FontWeight.Medium,
                            ),
                        )

                        Spacer(Modifier.width(4.dp))

                        // 选择框
                        Checkbox(checked = item.isSelected, onCheckedChange = { onToggleSelect() })
                    }

        }
    }
}
