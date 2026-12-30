@file:OptIn(ExperimentalMaterial3Api::class)

package io.legado.app.ui.widget.dialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign
import io.legado.app.ui.theme.appRadius
import android.os.Bundle
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.setFragmentResult
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.help.HelpDocManager
import androidx.compose.material3.ripple
import io.legado.app.ui.shwidget.highlightQuery
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.utils.setLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow

/**
 * 帮助文档搜索弹窗（Compose 版）。
 *
 * 取代原来的 `BaseDialogFragment(R.layout.dialog_help_search)` + Toolbar + RecyclerView +
 * 两个 XML 空态页：搜索框、分组折叠、结果行全部换成原生组件，命中词高亮走
 * [highlightQuery]（Compose 的 `AnnotatedString`），不再用 `SpannableString`。
 *
 * **对外的 Fragment Result 协议完全不变**——[HelpDocDialog] 靠 [REQUEST_KEY]
 * 收回选中结果，常量名与被回传的字段全部保留。
 */
class HelpSearchDialog : BaseComposeDialogFragment() {

    override fun onStart() {
        super.onStart()
        setLayout(ViewGroup.LayoutParams.MATCH_PARENT, 0.9f)
    }

    @Composable
    override fun ComposeDialogContent() {
        HelpSearchContent(
            onDismiss = { dismissAllowingStateLoss() },
            onResultClick = { result, item, content ->
                setFragmentResult(
                    REQUEST_KEY,
                    Bundle().apply {
                        putString(RESULT_DOC_NAME, result.docName)
                        putString(RESULT_FILE_NAME, result.fileName)
                        putString(RESULT_CONTENT, content)
                        putInt(RESULT_LINE_NUMBER, item.lineNumber)
                        putString(RESULT_HIGHLIGHT_TERM, item.searchTerm)
                        putString(RESULT_LINE_CONTENT, item.lineContent)
                    },
                )
                dismissAllowingStateLoss()
            },
        )
    }

    companion object {
        const val REQUEST_KEY = "help_search_result"
        const val RESULT_DOC_NAME = "docName"
        const val RESULT_FILE_NAME = "fileName"
        const val RESULT_CONTENT = "content"
        const val RESULT_LINE_NUMBER = "lineNumber"
        const val RESULT_HIGHLIGHT_TERM = "highlightTerm"
        const val RESULT_LINE_CONTENT = "lineContent"
    }
}

@Composable
private fun HelpSearchContent(
    onDismiss: () -> Unit,
    onResultClick: (DocSearchResult, SearchResultItem, String) -> Unit,
) {
    val context = LocalContext.current

    var query by remember { mutableStateOf("") }

    /** null = 还在读全部文档 */
    var docs by remember { mutableStateOf<Map<String, String>?>(null) }
    var results by remember { mutableStateOf<List<DocSearchResult>>(emptyList()) }
    var expanded by remember { mutableStateOf<Set<String>>(emptySet()) }

    // 全部帮助文档一次性读进内存（几十篇 md，与旧实现同口径）
    LaunchedEffect(Unit) {
        docs = withContext(Dispatchers.IO) {
            HelpDocManager.allDocs.associate { doc ->
                doc.fileName to runCatching {
                    HelpDocManager.loadDoc(context.assets, doc.fileName)
                }.getOrDefault("")
            }
        }
    }

    // 输入防抖 + 搜索
    LaunchedEffect(query, docs) {
        val allDocs = docs ?: return@LaunchedEffect
        val key = query.trim()
        if (key.isEmpty()) {
            results = emptyList()
            return@LaunchedEffect
        }
        delay(DEBOUNCE_DELAY)
        val found = withContext(Dispatchers.Default) { searchDocs(allDocs, key) }
        results = found
        // 有结果时默认全展开，和旧实现一致
        expanded = found.map { it.fileName }.toSet()
    }

    val rows = remember(results, expanded) { buildRows(results, expanded) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        TopAppBar(
            title = { Text(text = stringResource(R.string.help_search), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
            navigationIcon = {
                IconButton(onClick = onDismiss) {
                    Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.close))
                }
            },
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = AppSpacing.md,
                    end = AppSpacing.md,
                    top = AppSpacing.xs,
                    bottom = AppSpacing.xs,
                ),
            leadingIcon = {
                Icon(imageVector = Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(16.dp))
            },
            placeholder = { Text(text = stringResource(R.string.search_help_hint)) },
        )
        when {
            // 文档还没读完，或用户还没输入：都算初始态
            docs == null || query.isBlank() -> EmptyHint(
                title = stringResource(R.string.search_help_title),
                desc = stringResource(R.string.search_help_desc),
                icon = Icons.Outlined.Search,
                modifier = Modifier.weight(1f),
            )

            rows.isEmpty() -> EmptyHint(
                title = stringResource(R.string.search_empty_title),
                desc = stringResource(R.string.search_empty_desc),
                icon = Icons.Outlined.SearchOff,
                modifier = Modifier.weight(1f),
            )

            // 顶栏 + 搜索框已占高度，列表吃剩下的
            else -> LazyColumn(modifier = Modifier.weight(1f)) {
                item(key = "count") {
                    Text(
                        text = stringResource(
                            R.string.search_result_count,
                            results.sumOf { it.items.size },
                        ),
                        style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                        modifier = Modifier.padding(
                            // 与列表项的行内边距对齐，别一行 12 一行 16
                            start = AppSpacing.lg,
                            end = AppSpacing.lg,
                            top = AppSpacing.xs,
                            bottom = AppSpacing.xs,
                        ),
                    )
                }
                items(rows, key = { it.key }) { row ->
                    when (row) {
                        is SearchRow.Header -> GroupHeader(
                            header = row,
                            expanded = row.result.fileName in expanded,
                            onClick = {
                                val id = row.result.fileName
                                expanded = if (id in expanded) expanded - id else expanded + id
                            },
                        )

                        is SearchRow.Item -> ResultRow(
                            row = row,
                            onClick = {
                                val content = docs?.get(row.result.fileName).orEmpty()
                                onResultClick(row.result, row.item, content)
                            },
                        )
                    }
                }
            }
        }
    }
}

/** 分组标题：文档名 + 命中数 + 展开箭头，走标准列表行 */
@Composable
private fun GroupHeader(
    header: SearchRow.Header,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    ListItem(
        headlineContent = {
            Text(
                text = header.result.docName,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = (
            stringResource(
                R.string.search_doc_result_count,
                header.result.items.size,
            )
            )?.takeIf { it.isNotBlank() }?.let { sub ->
            {
                Text(
                    text = sub,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        trailingContent = {
            Icon(imageVector = Icons.Outlined.ExpandMore, contentDescription = null, modifier = Modifier.rotate(if (expanded) 180f else 0f).size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(interactionSource = null, indication = ripple(color = MaterialTheme.colorScheme.onSurface), onClick = onClick),
    )
}

/** 单条命中：行号（等宽小字）+ 带上下文的片段（命中词高亮） */
@Composable
private fun ResultRow(
    row: SearchRow.Item,
    onClick: () -> Unit,
) {
    val fonts = LocalAppFonts.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(appRadius()))
            .clickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = onClick,
            )
            // 与列表项的行内边距对齐
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs),
    ) {
        Text(
            text = stringResource(R.string.line_number, row.item.lineNumber),
            style = MaterialTheme.typography.bodySmall.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = fonts.mono,
            ),
        )
        Text(
            text = highlightQuery(row.item.matchedText, row.item.searchTerm),
            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface).copy(fontFamily = fonts.mono),
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

/** 初始态 / 空态：标题 + 说明，居中（用统一空态布局，不自己拼一套） */
@Composable
private fun EmptyHint(
    title: String,
    desc: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    run {
        val emptyModifier: Modifier = modifier.fillMaxSize()
        val emptyIcon: (@Composable () -> Unit)? = {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(32.dp))
        }
        val emptyTitle: String? = title
        val emptyDescription: String? = desc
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
}

/** 结果列表的扁平结构（分组头 + 其下的命中行），便于 LazyColumn 复用 */
private sealed interface SearchRow {
    val key: String

    data class Header(val result: DocSearchResult) : SearchRow {
        override val key: String = "header_${result.fileName}"
    }

    data class Item(val result: DocSearchResult, val item: SearchResultItem) : SearchRow {
        override val key: String = "item_${result.fileName}_${item.lineNumber}"
    }
}

private fun buildRows(
    results: List<DocSearchResult>,
    expanded: Set<String>,
): List<SearchRow> = buildList {
    results.forEach { result ->
        add(SearchRow.Header(result))
        if (result.fileName in expanded) {
            result.items.forEach { add(SearchRow.Item(result, it)) }
        }
    }
}

/**
 * 全文检索：按行匹配，命中行保留前后 [CONTEXT_CHARS] 个字符做上下文。
 *
 * 逻辑与旧实现逐行一致（含大小写不敏感、行号从 1 开始、上下文超长时加省略号），
 * 只是把结果收进 Compose 侧的数据类。
 */
private fun searchDocs(docs: Map<String, String>, query: String): List<DocSearchResult> {
    val queryLower = query.lowercase()
    val results = mutableListOf<DocSearchResult>()
    for (doc in HelpDocManager.allDocs) {
        val content = docs[doc.fileName] ?: continue
        val matched = mutableListOf<SearchResultItem>()
        content.lineSequence().forEachIndexed { index, line ->
            if (line.lowercase().contains(queryLower)) {
                val matchIndex = line.lowercase().indexOf(queryLower)
                val start = maxOf(0, matchIndex - CONTEXT_CHARS)
                val end = minOf(line.length, matchIndex + query.length + CONTEXT_CHARS)
                val contextText = buildString {
                    if (start > 0) append("...")
                    append(line.substring(start, end))
                    if (end < line.length) append("...")
                }
                matched.add(
                    SearchResultItem(
                        lineNumber = index + 1,
                        matchedText = contextText,
                        searchTerm = query,
                        lineContent = line,
                    ),
                )
            }
        }
        if (matched.isNotEmpty()) {
            results.add(
                DocSearchResult(
                    docName = doc.displayName,
                    fileName = doc.fileName,
                    items = matched,
                ),
            )
        }
    }
    return results
}

/** 输入防抖时长：连续输入时只在停顿后搜一次，与旧实现一致 */
private const val DEBOUNCE_DELAY = 300L

/** 每行命中片段前后保留的上下文字符数（与旧实现一致） */
private const val CONTEXT_CHARS = 80

private data class DocSearchResult(
    val docName: String,
    val fileName: String,
    val items: List<SearchResultItem>,
)

private data class SearchResultItem(
    val lineNumber: Int,
    val matchedText: String,
    /** 触发这次搜索的关键词，用于行内高亮 */
    val searchTerm: String,
    /** 匹配行的完整内容（保留给后续按内容定位） */
    val lineContent: String,
)
