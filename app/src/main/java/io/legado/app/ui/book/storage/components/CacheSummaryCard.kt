package io.legado.app.ui.book.storage.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.utils.ConvertUtils
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults

/**
 * 缓存总量汇总卡。
 *
 * 旧实现是「主色 → 三级色」的渐变横幅；卡片是同一套描边卡片，
 * 所以这里改用原生卡片，把总量做成主色大字，弱信息降到 mutedForeground。
 */
@Composable
fun CacheSummaryCard(
    totalSize: Long,
    itemCount: Int,
) {

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            // 无障碍：合并汇总卡片内文本节点（accessibility.md §15.2）
            .semantics(mergeDescendants = true) {},
    ) {
        val compactWidth = maxWidth < 360.dp
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Column(modifier = Modifier.padding(AppSpacing.lg)) {

                            if (compactWidth) {
                                Column {
                                    TotalSizeLabel()
                                    TotalSizeValue(totalSize = totalSize)
                                    Spacer(modifier = Modifier.height(AppSpacing.md))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(imageVector = Icons.Outlined.Storage, contentDescription = null, modifier = Modifier.size(AppIcons.sm), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Spacer(modifier = Modifier.width(AppSpacing.sm))
                                        Text(
                                            text = stringResource(R.string.storage_cache_item_count, itemCount),
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontFamily = LocalAppFonts.current.body,
                                            ),
                                        )
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        TotalSizeLabel()
                                        TotalSizeValue(totalSize = totalSize)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Icon(imageVector = Icons.Outlined.Storage, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Spacer(modifier = Modifier.height(AppSpacing.xs))
                                        Text(
                                            text = stringResource(R.string.storage_cache_item_count, itemCount),
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontFamily = LocalAppFonts.current.body,
                                            ),
                                        )
                                    }
                                }
                            }

            }
        }
    }
}

@Composable
private fun TotalSizeLabel() {
    Text(
        text = stringResource(R.string.storage_total_size),
        style = MaterialTheme.typography.bodySmall.copy(
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontFamily = LocalAppFonts.current.body,
        ),
    )
}

@Composable
private fun TotalSizeValue(totalSize: Long) {
    Text(
        text = ConvertUtils.formatFileSize(totalSize),
        style = MaterialTheme.typography.headlineSmall.copy(
            color = MaterialTheme.colorScheme.primary,
            fontFamily = LocalAppFonts.current.mono,
            fontWeight = FontWeight.Bold,
        ),
        modifier = Modifier.padding(top = AppSpacing.xxs),
    )
}
