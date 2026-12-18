@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.book.bookmark
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.material3.Scaffold
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import io.legado.app.ui.theme.appRadius
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import io.legado.app.R
import io.legado.app.data.entities.Bookmark
import androidx.compose.material3.ripple
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.widget.components.AppSearchBar
import io.legado.app.ui.widget.components.navigationBarBottomInset
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults

/**
 * 所有书签。
 *
 * 形态说明（照旧的 View 实现迁移，行为保持一致）：
 * - 按「书名 + 作者」分组，**组头吸顶**；点组头折叠/展开该组
 * - 顶栏的箭头按钮是「折叠全部 / 展开全部」的**切换**：当前全折叠时它代表展开
 * - 搜索框藏顶栏的溢出菜单里（对齐旧版 SearchView 展开），输入变化即重查数据库
 *
 * 旧实现把分组与折叠状态塞在 Adapter 里、组头靠 ItemDecoration
 * 在 Canvas 上手绘（连命中判定都要自己算 Rect）。Compose 侧这两处都消失了：
 * 分组是 [BookmarkGroup]，吸顶是 [stickyHeader]，折叠只是一份 Set。
 *
 * @param bookmarks 全量书签（DAO 已按 书名/作者/章节 排好序）
 * @param query 搜索框当前文本
 * @param onQueryChange 输入变化（含启动/关闭搜索）
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AllBookmarkScreen(
    bookmarks: List<Bookmark>,
    query: String,
    onQueryChange: (String) -> Unit,
    onExportClick: () -> Unit,
    onExportMdClick: () -> Unit,
    onItemClick: (Bookmark) -> Unit,
    onItemLongClick: (Bookmark) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 折叠了的分组 key（"书名_作者"）。Set 不是 Bundle 能装的类型，
    // 必须自带 Saver，否则 Config 变更后会崩
    var collapsedGroups by rememberSaveable(
        stateSaver = listSaver<Set<String>, String>(
            save = { it.toList() },
            restore = { it.toSet() },
        ),
    ) { mutableStateOf(emptySet<String>()) }
    var searchVisible by rememberSaveable { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }

    val groups = remember(bookmarks) {
        val list = ArrayList<BookmarkGroup>()
        var current: BookmarkGroup? = null
        for (bookmark in bookmarks) {
            val key = groupKey(bookmark)
            if (current == null || current.key != key) {
                current = BookmarkGroup(key, bookmark.bookName, bookmark.bookAuthor)
                list.add(current)
            }
            current.items.add(bookmark)
        }
        list
    }
    // 只统计当前存在的分组：搜索后旧分组的 key 可能还留在折叠集合里
    val groupKeys = remember(groups) { groups.mapTo(HashSet()) { it.key } }
    val allCollapsed = groups.isNotEmpty() && collapsedGroups.containsAll(groupKeys)

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = modifier,
        topBar = {
            Column {
                TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        ),
                        title = { Text(text = stringResource(R.string.all_bookmark), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                        navigationIcon = {
                                        IconButton(onClick = onBackClick) {
                                            Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                                        }
                                    },
                        actions = {
                                        IconButton(onClick = {
                                                collapsedGroups = if (allCollapsed) emptySet() else groupKeys
                                            }) {
                                            Icon(imageVector = if (allCollapsed) {
                                                    Icons.Outlined.ExpandLess
                                                } else {
                                                    Icons.Outlined.ExpandMore
                                                }, contentDescription = stringResource(
                                                    if (allCollapsed) R.string.expand_all else R.string.collapse_all,
                                                ))
                                        }
                                        Box {
                                            IconButton(onClick = { menuExpanded = true }) {
                                                Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more))
                                            }
                                            BookmarkOverflowMenu(
                                                expanded = menuExpanded,
                                                onDismissRequest = { menuExpanded = false },
                                                onSearchClick = { searchVisible = true },
                                                onExportClick = onExportClick,
                                                onExportMdClick = onExportMdClick,
                                            )
                                        }
                                    },
                    )
                if (searchVisible) {
                    AppSearchBar(
                        query = query,
                        onQueryChange = onQueryChange,
                        hint = stringResource(R.string.search),
                    )
                }
            }
        },
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            // 空态列自身不带 fillMaxSize，靠外层 Box 把它摆到内容区正中
            contentAlignment = Alignment.Center,
        ) {
            if (groups.isEmpty()) {
                run {
                    val emptyModifier: Modifier = Modifier
                    val emptyIcon: (@Composable () -> Unit)? = null
                    val emptyTitle: String? = stringResource(R.string.empty)
                    val emptyDescription: String? = null
                    val emptyTitleColor: Color? = null
                    val emptyActions: (@Composable () -> Unit)? = null
                    Column(
                        modifier = emptyModifier.padding(horizontal = AppSpacing.xxl, vertical = AppSpacing.xxl),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        if (emptyIcon != null) {
                            Box(modifier = Modifier.padding(bottom = AppSpacing.lg)) {
                                emptyIcon()
                            }
                        }
                        if (emptyTitle != null) {
                            Text(
                                text = emptyTitle,
                                style = MaterialTheme.typography.titleMedium.copy(textAlign = TextAlign.Center),
                                color = emptyTitleColor ?: MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        if (emptyTitle != null && emptyDescription != null) {
                            Spacer(modifier = Modifier.height(AppSpacing.sm))
                        }
                        if (emptyDescription != null) {
                            Text(
                                text = emptyDescription,
                                style = MaterialTheme.typography.bodyMedium.copy(textAlign = TextAlign.Center),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (emptyActions != null) {
                            Spacer(modifier = Modifier.height(AppSpacing.lg))
                            emptyActions()
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = navigationBarBottomInset),
                ) {
                    groups.forEach { group ->
                        stickyHeader(key = group.key) {
                            BookmarkGroupHeader(
                                title = "${group.bookName}(${group.bookAuthor})",
                                collapsed = group.key in collapsedGroups,
                                onClick = {
                                    collapsedGroups = if (group.key in collapsedGroups) {
                                        collapsedGroups - group.key
                                    } else {
                                        collapsedGroups + group.key
                                    }
                                },
                            )
                        }
                        if (group.key !in collapsedGroups) {
                            items(group.items, key = { it.time }) { bookmark ->
                                BookmarkItem(
                                    bookmark = bookmark,
                                    onClick = { onItemClick(bookmark) },
                                    onLongClick = { onItemLongClick(bookmark) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 一组书签：同一本书（书名 + 作者相同） */
private class BookmarkGroup(
    val key: String,
    val bookName: String,
    val bookAuthor: String,
    val items: MutableList<Bookmark> = ArrayList(),
)

private fun groupKey(bookmark: Bookmark) = "${bookmark.bookName}_${bookmark.bookAuthor}"

/**
 * 溢出菜单：内容不多（搜索 / 导出 / 导出 MD）。
 */
@Composable
private fun BookmarkOverflowMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    onSearchClick: () -> Unit,
    onExportClick: () -> Unit,
    onExportMdClick: () -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismissRequest) {
        DropdownMenuItem(text = { Text(text = stringResource(R.string.search)) }, onClick = {
            onDismissRequest()
            onSearchClick()
        })
        DropdownMenuItem(text = { Text(text = stringResource(R.string.export)) }, onClick = {
            onDismissRequest()
            onExportClick()
        })
        DropdownMenuItem(text = { Text(text = stringResource(R.string.export_md)) }, onClick = {
            onDismissRequest()
            onExportMdClick()
        })
    }
}

/**
 * 吸顶组头：书名(作者) + 折叠箭头。
 *
 * 箭头方向沿用旧 drawArrow 的约定——**展开**画向下箭头（可以收起），
 * **折叠**画向右箭头（可以打开）。
 */
@Composable
private fun BookmarkGroupHeader(
    title: String,
    collapsed: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = if (collapsed) Icons.Outlined.ChevronRight else Icons.Outlined.ExpandMore, contentDescription = null, modifier = Modifier.size(AppIcons.sm), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.width(AppSpacing.sm))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = LocalAppFonts.current.body,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 书签条目：章节名 + 原文 + 摘要。
 *
 * 后两行内容为空时不占位（与旧 `item_bookmark.xml` 的 gone 处理一致），
 * 避免出现两条空行把条目撑高。
 *
 * **跨页复用**：目录页的书签 tab（[io.legado.app.ui.book.toc.compose.BookmarkPane]）
 * 用的就是这个条目——两处条目形态与旧 XML 完全同款，没有理由各写一份。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BookmarkItem(
    bookmark: Bookmark,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(appRadius()))
            .combinedClickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(AppSpacing.sm),
    ) {
        Text(
            text = bookmark.chapterName,
            style = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = LocalAppFonts.current.body,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (bookmark.bookText.isNotEmpty()) {
            BookmarkSecondaryText(bookmark.bookText)
        }
        if (bookmark.content.isNotEmpty()) {
            BookmarkSecondaryText(bookmark.content)
        }
    }
}

@Composable
private fun BookmarkSecondaryText(text: String) {

    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall.copy(
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontFamily = LocalAppFonts.current.body,
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = AppSpacing.xs),
    )
}
