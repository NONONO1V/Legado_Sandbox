package io.legado.app.ui.book.storage.components

import io.legado.app.ui.theme.appRadius
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.help.storage.CacheDetail
import io.legado.app.ui.book.storage.CacheItem
import androidx.compose.material3.ripple
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FolderOpen

@Composable
fun CacheItemCard(
    item: CacheItem,
    onExpandClick: () -> Unit,
    onClearClick: () -> Unit,
    onDetailClearClick: (String) -> Unit,
    onOpenPathClick: (String) -> Unit,
) {

    val shape = RoundedCornerShape(appRadius())
    // 展开态用主色描边标出当前项，其余用主题边框
    val borderColor = if (item.isExpanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant

    Column(
        modifier = Modifier
            .fillMaxWidth()
            // 无障碍：合并卡片内文本节点（accessibility.md §15.2）
            .semantics(mergeDescendants = true) {}
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(1.dp, borderColor, shape),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = null,
                    indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                    enabled = item.canExpand,
                ) { onExpandClick() }
                .padding(AppSpacing.lg),
        ) {
            val compactWidth = maxWidth < 360.dp
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(Color(item.iconColor), RoundedCornerShape(appRadius())),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(imageVector = item.icon, contentDescription = null, modifier = Modifier.size(AppIcons.lg), tint = Color.White)
                }

                Spacer(Modifier.width(AppSpacing.md))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = AppSpacing.xxs),
                ) {
                    Row(verticalAlignment = Alignment.Top) {
                        Text(
                            text = item.name,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontFamily = LocalAppFonts.current.body,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )

                        if (item.canExpand) {
                            Spacer(Modifier.width(AppSpacing.xs))
                            val rotation by animateFloatAsState(
                                targetValue = if (item.isExpanded) 180f else 0f,
                                label = "arrowRotation",
                            )
                            Icon(imageVector = Icons.Outlined.ExpandMore, contentDescription = null, modifier = Modifier.rotate(rotation).size(AppIcons.sm), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    Spacer(Modifier.height(AppSpacing.xs))

                    Text(
                        text = item.description,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = LocalAppFonts.current.body,
                        ),
                        maxLines = if (compactWidth) 3 else 2,
                        overflow = TextOverflow.Ellipsis,
                    )

                    item.path?.let { path ->
                        Spacer(Modifier.height(AppSpacing.xs))
                        Text(
                            text = path,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontFamily = LocalAppFonts.current.body,
                            ),
                            maxLines = if (compactWidth) 3 else 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (item.canExpand) {
                        item.expandBadge?.let { badge ->
                            Spacer(Modifier.height(AppSpacing.sm))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(appRadius()))
                                    .background(MaterialTheme.colorScheme.secondaryContainer)
                                    .padding(horizontal = AppSpacing.sm, vertical = 3.dp),
                            ) {
                                Text(
                                    text = badge,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        fontFamily = LocalAppFonts.current.body,
                                    ),
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.width(AppSpacing.md))

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                ) {
                    Text(
                        text = item.formattedSize,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.primary,
                            fontFamily = LocalAppFonts.current.body,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        maxLines = 2,
                    )
                    IconButton(onClick = onClearClick) {
                        Icon(imageVector = Icons.Outlined.Delete, contentDescription = stringResource(R.string.storage_clear_action))
                    }

                    item.path?.lineSequence()?.firstOrNull()?.let { path ->
                        IconButton(onClick = { onOpenPathClick(path) }) {
                            Icon(imageVector = Icons.Outlined.FolderOpen, contentDescription = stringResource(R.string.storage_open_path))
                        }
                    }
                }
            }
        }

        if (item.isExpanded && item.details != null && item.details.isNotEmpty()) {
            HorizontalDivider()

            Column(
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(AppSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                item.details.forEach { detail ->
                    CacheDetailItem(
                        detail = detail,
                        iconColor = Color(item.iconColor),
                        onClearClick = { onDetailClearClick(detail.id) },
                        onOpenPathClick = { path -> onOpenPathClick(path) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CacheDetailItem(
    detail: CacheDetail,
    iconColor: Color,
    onClearClick: () -> Unit,
    onOpenPathClick: (String) -> Unit,
) {

    val shape = RoundedCornerShape(appRadius())
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(iconColor, RoundedCornerShape(4.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(imageVector = Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(AppIcons.sm), tint = Color.White)
        }

        Spacer(Modifier.width(AppSpacing.md))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = detail.name,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontFamily = LocalAppFonts.current.body,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(AppSpacing.xxs))
            Text(
                text = detail.meta,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = LocalAppFonts.current.body,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            detail.path?.let { path ->
                Spacer(Modifier.height(AppSpacing.xxs))
                Text(
                    text = path,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = LocalAppFonts.current.body,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(Modifier.width(AppSpacing.sm))

        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
        ) {
            Text(
                text = detail.formattedSize,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.primary,
                    fontFamily = LocalAppFonts.current.body,
                    fontWeight = FontWeight.SemiBold,
                ),
                maxLines = 2,
            )
            IconButton(onClick = onClearClick) {
                Icon(imageVector = Icons.Outlined.Delete, contentDescription = stringResource(R.string.storage_clear_action), modifier = Modifier.size(AppIcons.sm))
            }
            detail.openPath?.let { path ->
                IconButton(onClick = { onOpenPathClick(path) }) {
                    Icon(imageVector = Icons.Outlined.FolderOpen, contentDescription = stringResource(R.string.storage_open_path), modifier = Modifier.size(AppIcons.sm))
                }
            }
        }
    }
}
