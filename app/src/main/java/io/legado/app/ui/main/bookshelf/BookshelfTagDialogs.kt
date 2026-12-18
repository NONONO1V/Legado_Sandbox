package io.legado.app.ui.main.bookshelf

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.data.dao.BookTagInfo
import io.legado.app.help.book.BookTagHelper
import io.legado.app.help.book.BookTagManagement
import io.legado.app.ui.main.bookshelf.compose.M3LargePanelDialog
import io.legado.app.ui.theme.AppSpacing

private enum class BookSelectionFilter { All, Selected, Unselected }

/**
 * 添加标签对话框。
 *
 * 上半部分是"新建标签 + 勾选已有标签"，下半部分是可选标签列表；
 * 逻辑（解析、去重、合并）仍在 [BookTagHelper] / [BookTagManagement] 里，本文件只管呈现。
 */
@Composable
internal fun BookTagAddDialog(
    group: BookshelfTagGroupUi,
    reusableTags: List<String>,
    onDismiss: () -> Unit,
    onAdd: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
) {
    var newTagInput by rememberSaveable(group.groupId) { mutableStateOf("") }
    var query by rememberSaveable(group.groupId) { mutableStateOf("") }
    var selectedTags by remember(group.groupId, reusableTags) {
        mutableStateOf(emptySet<String>())
    }
    val visibleTags = remember(reusableTags, query) {
        val normalizedQuery = query.trim()
        reusableTags.filter {
            normalizedQuery.isEmpty() || it.contains(normalizedQuery, ignoreCase = true)
        }
    }
    val newTags = remember(newTagInput) { BookTagHelper.parse(newTagInput) }
    val tagsToAdd = remember(reusableTags, selectedTags, newTags) {
        BookTagManagement.mergeTags(
            configured = reusableTags.filter { it in selectedTags },
            existing = newTags,
        )
    }

    M3LargePanelDialog(
        onDismiss = onDismiss,
        widthRatio = 0.94f,
        heightRatio = 0.82f,
        maxWidth = 620.dp,
        modifier = modifier,
        title = stringResource(R.string.bookshelf_tag_add_title),
        subtitle = stringResource(R.string.bookshelf_tag_add_group, group.groupName),
    ) {
        Text(
            text = stringResource(R.string.bookshelf_tag_new_label),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(AppSpacing.xs))
        OutlinedTextField(
            value = newTagInput,
            onValueChange = { newTagInput = it },
            placeholder = { Text(stringResource(R.string.bookshelf_tag_new_hint)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (reusableTags.isNotEmpty()) {
            Spacer(modifier = Modifier.height(AppSpacing.md))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.bookshelf_tag_search_existing)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(AppSpacing.sm))
            Text(
                text = stringResource(
                    R.string.bookshelf_tag_reusable_summary,
                    reusableTags.size,
                    selectedTags.size,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.height(AppSpacing.sm))
        when {
            reusableTags.isEmpty() -> {
                PanelCenterHint(stringResource(R.string.bookshelf_tag_no_reusable))
            }
            visibleTags.isEmpty() -> {
                PanelCenterHint(stringResource(R.string.bookshelf_tag_no_matching_existing))
            }
            else -> {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .heightIn(min = 120.dp),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
                ) {
                    items(visibleTags, key = { it.lowercase() }) { tag ->
                        val selected = tag in selectedTags
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = AppSpacing.xxs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = selected,
                                onCheckedChange = {
                                    selectedTags = if (selected) {
                                        selectedTags - tag
                                    } else {
                                        selectedTags + tag
                                    }
                                },
                            )
                            Spacer(modifier = Modifier.width(AppSpacing.sm))
                            Text(
                                text = tag,
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(AppSpacing.md))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
            Spacer(modifier = Modifier.width(AppSpacing.sm))
            TextButton(
                onClick = { if (tagsToAdd.isNotEmpty()) onAdd(tagsToAdd) },
                enabled = tagsToAdd.isNotEmpty(),
            ) {
                Text(stringResource(R.string.add))
            }
        }
    }
}

/**
 * 管理书籍对话框，支持搜索、筛选、勾选书籍来分配标签。
 *
 * 勾选集合 [selectedUrls] 是勾选动作的唯一真源，筛选与搜索只影响列表可见性，
 * 不会清掉已勾选的书籍——与旧版行为一致。
 */
@Composable
internal fun BookTagAssignmentDialog(
    assignment: BookTagAssignmentUi,
    onDismiss: () -> Unit,
    onSave: (Set<String>) -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by rememberSaveable(assignment.groupId, assignment.tag) { mutableStateOf("") }
    var filter by rememberSaveable(assignment.groupId, assignment.tag) {
        mutableStateOf(BookSelectionFilter.All)
    }
    var selectedUrls by remember(assignment.groupId, assignment.tag, assignment.books) {
        mutableStateOf(assignment.initiallySelectedUrls)
    }
    val visibleBooks = remember(assignment.books, selectedUrls, query, filter) {
        assignment.books.asSequence()
            .filter { book ->
                query.isBlank() ||
                    book.name.contains(query, ignoreCase = true) ||
                    book.author.contains(query, ignoreCase = true)
            }
            .filter { book ->
                when (filter) {
                    BookSelectionFilter.All -> true
                    BookSelectionFilter.Selected -> book.bookUrl in selectedUrls
                    BookSelectionFilter.Unselected -> book.bookUrl !in selectedUrls
                }
            }
            .sortedWith(
                compareByDescending<BookTagInfo> { it.bookUrl in selectedUrls }
                    .thenBy { it.name.lowercase() },
            )
            .toList()
    }
    M3LargePanelDialog(
        onDismiss = onDismiss,
        widthRatio = 0.96f,
        heightRatio = 0.90f,
        maxWidth = 700.dp,
        modifier = modifier,
        // 「分组 · 标签」是这一屏的身份，不是可编辑文案，所以拼在这里而不是做成资源
        title = "${assignment.groupName} · ${assignment.tag}",
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(stringResource(R.string.bookshelf_tag_search_book)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(AppSpacing.sm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            FilterChip(
                selected = filter == BookSelectionFilter.All,
                onClick = { filter = BookSelectionFilter.All },
                label = { Text(stringResource(R.string.bookshelf_tag_filter_all)) },
                modifier = Modifier.weight(1f),
            )
            FilterChip(
                selected = filter == BookSelectionFilter.Selected,
                onClick = { filter = BookSelectionFilter.Selected },
                label = { Text(stringResource(R.string.bookshelf_tag_filter_selected)) },
                modifier = Modifier.weight(1f),
            )
            FilterChip(
                selected = filter == BookSelectionFilter.Unselected,
                onClick = { filter = BookSelectionFilter.Unselected },
                label = { Text(stringResource(R.string.bookshelf_tag_filter_unselected)) },
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(modifier = Modifier.height(AppSpacing.sm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(
                    R.string.bookshelf_tag_selected_count,
                    selectedUrls.size,
                    assignment.books.size,
                ),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(
                onClick = { selectedUrls = selectedUrls + visibleBooks.map { it.bookUrl } },
            ) {
                Text(stringResource(R.string.bookshelf_tag_select_results))
            }
            TextButton(
                onClick = {
                    selectedUrls = selectedUrls - visibleBooks.map { it.bookUrl }.toSet()
                },
            ) {
                Text(stringResource(R.string.bookshelf_tag_clear_results))
            }
        }
        Spacer(modifier = Modifier.height(AppSpacing.sm))
        if (visibleBooks.isEmpty()) {
            PanelCenterHint(stringResource(R.string.bookshelf_tag_no_matching_books))
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
            ) {
                items(visibleBooks, key = { it.bookUrl }) { book ->
                    val selected = book.bookUrl in selectedUrls
                    val tags = BookTagHelper.parse(book.customTag)
                    val description = listOfNotNull(
                        book.author.takeIf { it.isNotBlank() },
                        tags.takeIf { it.isNotEmpty() }?.joinToString(" · "),
                    ).joinToString("  ·  ")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = AppSpacing.xxs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = selected,
                            onCheckedChange = {
                                selectedUrls = if (selected) {
                                    selectedUrls - book.bookUrl
                                } else {
                                    selectedUrls + book.bookUrl
                                }
                            },
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.sm))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = book.name,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (description.isNotEmpty()) {
                                Text(
                                    text = description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(AppSpacing.md))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
            Spacer(modifier = Modifier.width(AppSpacing.sm))
            TextButton(onClick = { onSave(selectedUrls) }) {
                Text(stringResource(R.string.bookshelf_tag_save))
            }
        }
    }
}

/**
 * 重命名标签对话框。
 *
 * 新旧名字相同或为空时确定按钮不可用（旧版是给输入框标红，这里改用按钮状态表达）。
 */
@Composable
internal fun BookTagRenameDialog(
    oldTag: String,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var newName by rememberSaveable(oldTag) { mutableStateOf(oldTag) }
    val canRename = newName.trim().isNotBlank() &&
        !newName.trim().equals(oldTag, ignoreCase = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = { Text(stringResource(R.string.bookshelf_tag_rename_title)) },
        text = {
            Column {
                Text(
                    text = stringResource(R.string.bookshelf_tag_rename_scope, oldTag),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(AppSpacing.md))
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(stringResource(R.string.bookshelf_tag_rename_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (canRename) onRename(newName.trim()) },
                enabled = canRename,
            ) {
                Text(stringResource(R.string.confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

/** 弹窗内的居中提示（无内容 / 无匹配），撑满剩余高度 */
@Composable
private fun ColumnScope.PanelCenterHint(text: String) {
    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
