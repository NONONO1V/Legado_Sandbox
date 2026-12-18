@file:OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
package io.legado.app.ui.book.changesource

import io.legado.app.ui.theme.pageInfoColor
import io.legado.app.ui.theme.appRadius
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.data.entities.SearchBook
import androidx.compose.material3.ripple
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults

/**
 * 换源两兄弟（整书 [ChangeBookSourceDialog] / 单章 [ChangeChapterSourceDialog]）共用的
 * 顶栏、当前源磁贴、结果卡片与底栏。
 *
 * 旧版两个弹窗各自持有一个 Toolbar + `item_change_source.xml` 的 `RecyclerAdapter`，
 * 手写 `getPrimaryTextColor` / `DrawableCompat.setTint` / `PopupMenu`。这里收敛到
 * 组件：取色走 MaterialTheme.colorScheme、字体走 [LocalAppFonts]、图标走 Lucide；菜单与
 * 确认框由调用方以声明式状态驱动，本文件不碰 ViewModel 与业务逻辑。
 *
 * 视觉上当前源单独做一张锚点磁贴，结果项首行是源名与操作，末行的最新章用 xs 裸文本，
 * 本章字数与响应时间用 muted 底色的徽标；
 * 评分按钮收进首行，不再占掉左侧一整列。书名、作者与总字数不在卡片内重复展示，
 * 两版都保留长按与三点菜单，避免为了好看丢掉入口。
 *
 * 菜单内容用 `@Composable ColumnScope.() -> Unit` 传进来，是因为两个弹窗的菜单项
 * 不完全一样（整书换源多「刷新列表 / 显示评分 / 关闭」，单章换源没有）。
 */

@Composable
fun ChangeSourceTopBar(
    title: String,
    subtitle: String?,
    searching: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    onSearchToggle: () -> Unit,
    onBack: () -> Unit,
    isLoading: Boolean,
    progressFraction: Float,
    menuExpanded: Boolean,
    onMenuToggle: () -> Unit,
    onMenuDismiss: () -> Unit,
    menuContent: @Composable ColumnScope.() -> Unit,
) {

    val fonts = LocalAppFonts.current
    Column(modifier = Modifier.fillMaxWidth()) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface,
            ),
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                    )
                }
            },
            title = {
                if (searching) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        placeholder = { Text(text = stringResource(R.string.screen)) },
                    )
                } else {
                    Column {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = fonts.heading,
                                fontWeight = FontWeight.Medium,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = fonts.body,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            },
            actions = {
                IconButton(onClick = onSearchToggle) {
                    Icon(
                        imageVector = if (searching) Icons.Outlined.Close else Icons.Outlined.Search,
                        contentDescription = stringResource(R.string.screen),
                    )
                }
                Box {
                    IconButton(onClick = onMenuToggle) {
                        Icon(
                            imageVector = Icons.Outlined.MoreVert,
                            contentDescription = stringResource(R.string.more),
                        )
                    }
                    if (menuExpanded) {
                        DropdownMenu(expanded = true, onDismissRequest = onMenuDismiss, content = menuContent)
                    }
                }
            },
        )
        // 顶栏下的进度条按「已搜索源数 / 总源数」推进，替换旧的固定满格横条；
        // 总数为 0 时停在 0，等搜索真正开始后再推进。
        if (isLoading) {
            LinearProgressIndicator(
                progress = { progressFraction.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * 当前源锚点磁贴。选中态用 M3 `secondaryContainer` 容器 + `onSecondaryContainer` 内容色，
 * 与 FilterChip/ListItem 的 selected 口径一致；单层 Card，不叠加嵌套底色与描边。
 */
@Composable
fun ChangeSourceCurrentCard(
    item: SearchBook,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    menuExpanded: Boolean,
    onMenuToggle: () -> Unit,
    onMenuDismiss: () -> Unit,
    menuContent: @Composable ColumnScope.() -> Unit,
) {
    val fonts = LocalAppFonts.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                enabled = true,
                onClick = { (onClick)?.invoke() },
                onLongClick = onLongClick,
            ),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
        ),
    ) {
        Column(modifier = Modifier.padding(AppSpacing.lg)) {
            Text(
                text = stringResource(R.string.change_source_current),
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    fontFamily = fonts.body,
                ),
            )
            Spacer(modifier = Modifier.height(AppSpacing.xxs))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = item.originName,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        fontFamily = fonts.heading,
                        fontWeight = FontWeight.Medium,
                    ),
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.width(AppSpacing.xs))
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = stringResource(R.string.change_source_current),
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Spacer(modifier = Modifier.width(AppSpacing.xs))
                Box {
                    IconButton(onClick = onMenuToggle, modifier = Modifier.size(28.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.MoreVert,
                            contentDescription = stringResource(R.string.more),
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                    if (menuExpanded) {
                        DropdownMenu(
                            expanded = true,
                            onDismissRequest = onMenuDismiss,
                            content = menuContent,
                        )
                    }
                }
            }
            // 两版顶栏都已给出书名信息，这里只补当前源自己的最新章
            val summary = item.getDisplayLastChapterTitle()
            if (summary.isNotBlank()) {
                Spacer(modifier = Modifier.height(AppSpacing.xxs))
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        fontFamily = fonts.body,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun ChangeSourceItem(
    item: SearchBook,
    isCurrent: Boolean,
    showScoreButtons: Boolean,
    score: Int,
    showWordCount: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onScoreChange: (Int) -> Unit,
    menuExpanded: Boolean,
    onMenuToggle: () -> Unit,
    onMenuDismiss: () -> Unit,
    menuContent: @Composable ColumnScope.() -> Unit,
) {

    val fonts = LocalAppFonts.current
    Card(
        modifier = Modifier.fillMaxWidth()
        .combinedClickable(
            enabled = true,
            onClick = { (onClick)?.invoke() },
            onLongClick = onLongClick,
        ),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(AppSpacing.lg)) {

                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = item.originName,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontFamily = fonts.heading,
                                    fontWeight = FontWeight.Medium,
                                ),
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (showScoreButtons) {
                                Spacer(modifier = Modifier.width(AppSpacing.xs))
                                IconButton(onClick = { onScoreChange(if (score > 0) 0 else 1) },
                                    modifier = Modifier.size(24.dp)) {
                                    Icon(imageVector = Icons.Outlined.ExpandLess, contentDescription = stringResource(R.string.like_source), tint = if (score > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp))
                                }
                                IconButton(onClick = { onScoreChange(if (score < 0) 0 else -1) },
                                    modifier = Modifier.size(24.dp)) {
                                    Icon(imageVector = Icons.Outlined.ExpandMore, contentDescription = stringResource(R.string.not_like_source), tint = if (score < 0) pageInfoColor() else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp))
                                }
                            }
                            if (isCurrent) {
                                Spacer(modifier = Modifier.width(AppSpacing.xs))
                                Icon(imageVector = Icons.Outlined.Check, contentDescription = stringResource(R.string.change_source_current), modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                            } else {
                                Spacer(modifier = Modifier.width(AppSpacing.xs))
                                OutlinedButton(onClick = onClick, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.change_source_switch)) }
                            }
                            Spacer(modifier = Modifier.width(AppSpacing.xs))
                            Box {
                                IconButton(onClick = onMenuToggle, modifier = Modifier.size(28.dp)) {
                                    Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more), modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (menuExpanded) {
                                    DropdownMenu(expanded = true, onDismissRequest = onMenuDismiss, content = menuContent)
                                }
                            }
                        }
                        val respondTimeText = if (showWordCount && item.respondTime >= 0) {
                            stringResource(R.string.respondTime, item.respondTime)
                        } else {
                            null
                        }
                        val chapterWordsText = if (showWordCount && item.chapterWordCount >= 0) {
                            stringResource(R.string.change_source_chapter_words, item.chapterWordCount)
                        } else {
                            null
                        }
                        val lastChapterText = item.getDisplayLastChapterTitle().takeIf { it.isNotBlank() }
                        val badges = buildList {
                            chapterWordsText?.let { add(it) }
                            respondTimeText?.let { add(it) }
                        }
                        if (lastChapterText != null || badges.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(AppSpacing.xxs))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (lastChapterText != null) {
                                    // 与当前源卡片同一口径：最新章用 xs / mutedForeground 裸文本
                                    Text(
                                        text = lastChapterText,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontFamily = fonts.body,
                                        ),
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                badges.forEachIndexed { index, text ->
                                    if (index > 0 || lastChapterText != null) {
                                        Spacer(modifier = Modifier.width(AppSpacing.xs))
                                    }
                                    Badge(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = MaterialTheme.colorScheme.onSurface,
                                    ) {
                                        Text(text = text)
                                    }
                                }
                            }
                        }
                    }

        }
    }
}

@Composable
fun ChangeSourceBottomBar(
    label: String,
    onLabelClick: () -> Unit,
    onTop: () -> Unit,
    onBottom: () -> Unit,
) {

    val fonts = LocalAppFonts.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 固定 36.dp 的点击区由 Box 承载，文字在区内双向居中；
        // Text 自身的 textAlign 只控制横向，纵向需要 Box 的 contentAlignment。
        Box(
            modifier = Modifier
                .weight(1f)
                .height(36.dp)
                .padding(horizontal = AppSpacing.sm)
                .clip(RoundedCornerShape(appRadius()))
                .clickable(
                    interactionSource = null,
                    indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                    onClick = onLabelClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontFamily = fonts.body,
                    textAlign = TextAlign.Center,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onTop) {
            Icon(imageVector = Icons.Outlined.ExpandLess, contentDescription = stringResource(R.string.go_to_top), modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurface)
        }
        IconButton(onClick = onBottom) {
            Icon(imageVector = Icons.Outlined.ExpandMore, contentDescription = stringResource(R.string.go_to_bottom), modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurface)
        }
    }
}
