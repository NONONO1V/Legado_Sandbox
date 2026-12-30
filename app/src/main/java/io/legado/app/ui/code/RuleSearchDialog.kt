@file:OptIn(ExperimentalMaterial3Api::class)

package io.legado.app.ui.code
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.ui.text.style.TextAlign
import io.legado.app.ui.theme.appRadius
import android.os.Bundle
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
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
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.ui.graphics.Color

/**
 * 规则搜索对话框：搜当前源 JSON 里所有规则字段的内容，命中后跳到编辑器对应字段。
 *
 * 旧版是 `BaseDialogFragment` + `Toolbar` + `SearchView` 式 `EditText` +
 * `RecyclerView` 双类型 Adapter（分组头 + 结果行），命中词用 `SpannableString` +
 * `BackgroundColorSpan` 上色，展开状态靠 `mutableSetOf` + `notifyDataSetChanged`
 * 整体重建。本版换 [BaseComposeDialogFragment]：
 *
 * - 顶栏 / 搜索框 / 空态 / 分组头 / 结果行全部走原生组件，命中高亮用
 *   [highlightQuery]（`AnnotatedString`），不再碰 `Spannable`；
 * - 搜索防抖与检索和 [io.legado.app.ui.widget.dialog.HelpSearchDialog] 同口径：
 *   `LaunchedEffect(query)` + `delay(DEBOUNCE_DELAY)` + `Dispatchers.Default`，
 *   不再持有可取消的 `Job`，输入变化时旧组合自然作废；
 * - 版面仍是满宽 × 0.9 屏高（对应旧 `setLayout(MATCH_PARENT, 0.9f)`）。
 *
 * **回调契约变更**：旧版把 `onFieldSelected` 作为构造参数 lambda 传入，
 * Fragment 被系统用无参构造重建后 lambda 必然丢失，点结果会静默失效。本版改成
 * [Callback] 接口，按项目统一口径从 parentFragment 链 / Activity 解析；源 JSON 与
 * 源类型改走 `arguments`，重建后也能拿到。
 *
 * 版面与检索逻辑都是本对话框自己的，与 [io.legado.app.ui.source.BaseContentSearchDialog]
 * 的「跨源字段查询」互不复用：那边查的是一批源的规则字段，这边只查当前源 JSON。
 */
class RuleSearchDialog() : BaseComposeDialogFragment() {

    constructor(sourceJson: String, sourceType: String) : this() {
        arguments = Bundle().apply {
            putString(ARG_SOURCE_JSON, sourceJson)
            putString(ARG_SOURCE_TYPE, sourceType)
        }
    }

    interface Callback {
        fun onRuleFieldSelected(tabKey: String, fieldKey: String, cursorPosition: Int)
    }

    private val callback: Callback?
        get() = (parentFragment as? Callback) ?: (activity as? Callback)

    override fun onStart() {
        super.onStart()
        // 满宽 + 0.9 屏高，对应旧 setLayout(MATCH_PARENT, 0.9f)
        setLayout(ViewGroup.LayoutParams.MATCH_PARENT, 0.9f)
    }

    @Composable
    override fun ComposeDialogContent() {
        val host = this@RuleSearchDialog
        val args = host.arguments
        RuleSearchContent(
            sourceJson = args?.getString(ARG_SOURCE_JSON).orEmpty(),
            sourceType = args?.getString(ARG_SOURCE_TYPE).orEmpty(),
            onDismiss = { host.dismissAllowingStateLoss() },
            onFieldSelected = { tabKey, fieldKey, cursorPosition ->
                host.callback?.onRuleFieldSelected(tabKey, fieldKey, cursorPosition)
                host.dismissAllowingStateLoss()
            },
        )
    }

    companion object {
        private const val ARG_SOURCE_JSON = "sourceJson"
        private const val ARG_SOURCE_TYPE = "sourceType"
    }
}

@Composable
private fun RuleSearchContent(
    sourceJson: String,
    sourceType: String,
    onDismiss: () -> Unit,
    onFieldSelected: (tabKey: String, fieldKey: String, cursorPosition: Int) -> Unit,
) {
    val tabNames = remember(sourceType) { ruleTabNames(sourceType) }
    val tabFields = remember(sourceType) { ruleTabFields(sourceType) }
    val sourceObject = remember(sourceJson) { parseSourceObject(sourceJson) }

    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<TabSearchResult>>(emptyList()) }
    var expanded by remember { mutableStateOf<Set<String>>(emptySet()) }

    /** 已经出结果的关键词：防抖窗口里还没搜完时，别急着报「没有匹配」 */
    var resultKey by remember { mutableStateOf("") }

    // 输入防抖 + 检索：与 HelpSearchDialog 同口径，旧组合随 query 变化自动作废
    LaunchedEffect(query, sourceObject) {
        val key = query.trim()
        if (key.isEmpty() || sourceObject == null) {
            results = emptyList()
            expanded = emptySet()
            resultKey = ""
            return@LaunchedEffect
        }
        delay(DEBOUNCE_DELAY)
        val found = withContext(Dispatchers.Default) {
            searchAllFields(sourceObject, sourceType, tabNames, tabFields, key)
        }
        results = found
        // 有结果时默认全展开，和旧实现一致
        expanded = found.map { it.tabKey }.toSet()
        resultKey = key
    }

    val rows = remember(results, expanded) { buildRows(results, expanded) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        TopAppBar(
            title = { Text(text = stringResource(R.string.rule_search_title), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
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
            trailingIcon = {
                // 占用槽位恒定，只在有输入时画清除按钮，避免输入框宽度跳动
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.close), modifier = Modifier.size(14.dp))
                    }
                }
            },
            placeholder = { Text(text = stringResource(R.string.rule_search_hint)) },
        )
        when {
            // 输入为空 / 源 JSON 解析失败 / 防抖窗口里还没搜完：都停在初始态，
            // 免得刚敲第一个字就闪一下「没有匹配」
            query.isBlank() ||
                sourceObject == null ||
                (rows.isEmpty() && resultKey != query.trim()) -> EmptyHint(
                title = stringResource(R.string.rule_search_initial_title),
                desc = stringResource(R.string.rule_search_initial_desc),
                icon = Icons.Outlined.Search,
                modifier = Modifier.weight(1f),
            )

            rows.isEmpty() -> EmptyHint(
                title = stringResource(R.string.search_empty_title),
                desc = stringResource(R.string.search_empty_desc),
                icon = Icons.Outlined.SearchOff,
                modifier = Modifier.weight(1f),
            )

            else -> LazyColumn(modifier = Modifier.weight(1f)) {
                item(key = "count") {
                    Text(
                        text = stringResource(
                            R.string.search_result_count,
                            results.sumOf { it.fields.size },
                        ),
                        style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                        modifier = Modifier.padding(
                            // 与列表项的行内边距对齐
                            start = AppSpacing.lg,
                            end = AppSpacing.lg,
                            top = AppSpacing.xs,
                            bottom = AppSpacing.xs,
                        ),
                    )
                }
                items(rows, key = { it.key }) { row ->
                    when (row) {
                        is RuleSearchRow.Header -> GroupHeader(
                            header = row,
                            expanded = row.result.tabKey in expanded,
                            onClick = {
                                val tabKey = row.result.tabKey
                                expanded = if (tabKey in expanded) {
                                    expanded - tabKey
                                } else {
                                    expanded + tabKey
                                }
                            },
                        )

                        is RuleSearchRow.Item -> ResultRow(
                            row = row,
                            onClick = {
                                onFieldSelected(
                                    row.tabResult.tabKey,
                                    row.item.fieldKey,
                                    row.item.matchIndex,
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

/** 分组标题：板块名 + 命中数 + 展开箭头，走标准列表行 */
@Composable
private fun GroupHeader(
    header: RuleSearchRow.Header,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    ListItem(
        headlineContent = {
            Text(
                text = header.result.tabName,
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
                header.result.fields.size,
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
        leadingContent = {
            Icon(imageVector = Icons.Outlined.Folder, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
        },
        trailingContent = {
            Icon(imageVector = Icons.Outlined.ExpandMore, contentDescription = null, modifier = Modifier.rotate(if (expanded) 180f else 0f).size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(interactionSource = null, indication = ripple(color = MaterialTheme.colorScheme.onSurface), onClick = onClick),
    )
}

/** 单条命中：字段名（小字加粗）+ 带上下文的片段（命中词高亮，等宽、最多三行） */
@Composable
private fun ResultRow(
    row: RuleSearchRow.Item,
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
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(imageVector = Icons.Outlined.Code, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.width(AppSpacing.xs))
            Text(
                text = row.item.fieldName,
                style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface).copy(fontWeight = FontWeight.SemiBold),
            )
        }
        Text(
            text = highlightQuery(row.item.matchedText, row.item.searchTerm),
            style = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = fonts.mono,
            ),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = AppSpacing.xxs),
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
private sealed interface RuleSearchRow {
    val key: String

    data class Header(val result: TabSearchResult) : RuleSearchRow {
        override val key: String = "header_${result.tabKey}"
    }

    data class Item(val tabResult: TabSearchResult, val item: FieldSearchResult) : RuleSearchRow {
        override val key: String =
            "item_${tabResult.tabKey}_${item.fieldKey}_${item.matchIndex}"
    }
}

private fun buildRows(
    results: List<TabSearchResult>,
    expanded: Set<String>,
): List<RuleSearchRow> = buildList {
    results.forEach { result ->
        add(RuleSearchRow.Header(result))
        if (result.tabKey in expanded) {
            result.fields.forEach { add(RuleSearchRow.Item(result, it)) }
        }
    }
}

/** 源 JSON 解析失败（空串 / 非法 JSON）时返回 null，界面停在初始态 */
private fun parseSourceObject(sourceJson: String): JsonObject? = runCatching {
    JsonParser.parseString(sourceJson).asJsonObject
}.getOrNull()

/**
 * 检索所有板块的所有字段。
 *
 * 逻辑与旧实现逐条一致：大小写不敏感、同一字段可命中多处、命中片段前后各留
 * [CONTEXT_CHARS] 个字符并在超长时补省略号。结果收进 Compose 侧的数据类。
 */
private fun searchAllFields(
    jsonObj: JsonObject,
    sourceType: String,
    tabNames: Map<String, String>,
    tabFields: Map<String, List<Pair<String, String>>>,
    query: String,
): List<TabSearchResult> {
    val results = mutableListOf<TabSearchResult>()
    val queryLower = query.lowercase()

    for ((tabKey, fields) in tabFields) {
        val matchedFields = mutableListOf<FieldSearchResult>()
        for ((fieldKey, fieldName) in fields) {
            val value = getFieldValue(jsonObj, sourceType, tabKey, fieldKey) ?: continue
            val valueLower = value.lowercase()
            if (!valueLower.contains(queryLower)) continue

            // 同一字段里的每一处命中都单独出结果
            var startIndex = 0
            while (true) {
                val matchIndex = valueLower.indexOf(queryLower, startIndex)
                if (matchIndex == -1) break
                val start = maxOf(0, matchIndex - CONTEXT_CHARS)
                val end = minOf(value.length, matchIndex + query.length + CONTEXT_CHARS)
                val contextText = buildString {
                    if (start > 0) append("...")
                    append(value.substring(start, end))
                    if (end < value.length) append("...")
                }
                matchedFields.add(
                    FieldSearchResult(
                        fieldKey = fieldKey,
                        fieldName = fieldName,
                        matchedText = contextText,
                        searchTerm = query,
                        matchIndex = matchIndex,
                    ),
                )
                startIndex = matchIndex + 1
            }
        }
        if (matchedFields.isNotEmpty()) {
            results.add(
                TabSearchResult(
                    tabKey = tabKey,
                    tabName = tabNames[tabKey] ?: tabKey,
                    fields = matchedFields,
                ),
            )
        }
    }
    return results
}

/**
 * 按板块取出字段值：基本信息直接挂根对象，其余在 `ruleXxx` 子对象里；
 * `searchUrl` / `exploreUrl` 是入口字段，仍在根对象。订阅源（rssSource）所有字段
 * 都在根对象。
 */
internal fun getFieldValue(
    jsonObj: JsonObject,
    sourceType: String,
    tabKey: String,
    fieldKey: String,
): String? {
    if (sourceType == RSS_SOURCE_TYPE) return jsonObj.stringValue(fieldKey)
    if (tabKey == "search" && fieldKey == "searchUrl") return jsonObj.stringValue(fieldKey)
    if (tabKey == "explore" && fieldKey == "exploreUrl") return jsonObj.stringValue(fieldKey)
    val containerKey = when (tabKey) {
        "base" -> return jsonObj.stringValue(fieldKey)
        "search" -> "ruleSearch"
        "explore" -> "ruleExplore"
        "info" -> "ruleBookInfo"
        "toc" -> "ruleToc"
        "content" -> "ruleContent"
        else -> return null
    }
    return jsonObj.ruleContainer(containerKey)?.stringValue(fieldKey)
}

internal fun JsonObject.stringValue(key: String): String? {
    val element = get(key) ?: return null
    return when {
        element.isJsonNull -> null
        element.isJsonPrimitive -> element.asString
        else -> element.toString()
    }
}

internal fun JsonObject.ruleContainer(key: String): JsonObject? = get(key)?.takeIf { it.isJsonObject }?.asJsonObject

/** 板块标识 -> 板块名称（订阅源与书源板块不同） */
private fun ruleTabNames(sourceType: String): Map<String, String> = if (sourceType == RSS_SOURCE_TYPE) {
    mapOf(
        "base" to "基本",
        "start" to "启动",
        "list" to "列表",
        "webview" to "WEB_VIEW",
    )
} else {
    mapOf(
        "base" to "基本",
        "search" to "搜索",
        "explore" to "发现",
        "info" to "详情",
        "toc" to "目录",
        "content" to "正文",
    )
}

/** 板块标识 -> 字段列表（字段标识, 字段名称） */
private fun ruleTabFields(sourceType: String): Map<String, List<Pair<String, String>>> = if (sourceType == RSS_SOURCE_TYPE) {
    mapOf(
        "base" to listOf(
            "sourceName" to "源名称",
            "sourceUrl" to "源URL",
            "sourceIcon" to "图标",
            "sourceGroup" to "源分组",
            "sourceComment" to "源注释",
            "searchUrl" to "搜索地址",
            "sortUrl" to "分类URL",
            "loginUrl" to "登录URL",
            "loginUi" to "登录UI",
            "loginCheckJs" to "登录检查JS",
            "coverDecodeJs" to "封面解密",
            "header" to "请求头",
            "variableComment" to "变量说明",
            "concurrentRate" to "并发率",
            "jsLib" to "jsLib",
            "startHtml" to "起始页HTML",
            "startStyle" to "起始页样式",
            "startJs" to "起始页JS",
            "preloadJs" to "预加载JS",
            "ruleArticles" to "列表规则",
            "ruleNextArticles" to "列表下一页规则",
            "ruleTitle" to "标题规则",
            "rulePubDate" to "时间规则",
            "ruleDescription" to "描述规则",
            "ruleImage" to "图片URL规则",
            "ruleLink" to "链接规则",
            "ruleContent" to "内容规则",
            "style" to "样式",
            "injectJs" to "注入JS",
            "contentWhitelist" to "内容白名单",
            "contentBlacklist" to "内容黑名单",
            "shouldOverrideUrlLoading" to "URL跳转拦截",
        ),
    )
} else {
    mapOf(
        "base" to listOf(
            "bookSourceUrl" to "源地址",
            "bookSourceName" to "源名称",
            "bookSourceGroup" to "源分组",
            "bookSourceComment" to "源注释",
            "loginUrl" to "登录地址",
            "loginUi" to "登录界面",
            "loginCheckJs" to "登录检查JS",
            "coverDecodeJs" to "封面解密JS",
            "bookUrlPattern" to "书籍URL正则",
            "header" to "请求头",
            "variableComment" to "变量说明",
            "concurrentRate" to "并发率",
            "jsLib" to "jsLib",
        ),
        "search" to listOf(
            "searchUrl" to "搜索地址",
            "checkKeyWord" to "校验关键字",
            "bookList" to "书籍列表",
            "name" to "书名",
            "author" to "作者",
            "kind" to "分类",
            "wordCount" to "字数",
            "lastChapter" to "最新章节",
            "intro" to "简介规则",
            "coverUrl" to "封面规则",
            "bookUrl" to "书籍URL",
        ),
        "explore" to listOf(
            "exploreUrl" to "发现地址",
            "bookList" to "书籍列表",
            "name" to "书名",
            "author" to "作者",
            "kind" to "分类",
            "wordCount" to "字数",
            "lastChapter" to "最新章节",
            "intro" to "简介规则",
            "coverUrl" to "封面规则",
            "bookUrl" to "书籍URL",
        ),
        "info" to listOf(
            "init" to "初始化",
            "name" to "书名",
            "author" to "作者",
            "kind" to "分类",
            "wordCount" to "字数",
            "lastChapter" to "最新章节",
            "intro" to "简介规则",
            "coverUrl" to "封面规则",
            "tocUrl" to "目录URL",
            "canReName" to "允许修改书名作者",
            "downloadUrls" to "下载地址",
        ),
        "toc" to listOf(
            "preUpdateJs" to "更新之前JS",
            "chapterList" to "目录列表规则",
            "chapterName" to "章节名称",
            "chapterUrl" to "章节URL",
            "formatJs" to "格式化规则",
            "isVolume" to "Volume标识",
            "updateTime" to "更新时间",
            "isVip" to "是否VIP",
            "isPay" to "购买标识",
            "nextTocUrl" to "目录下一页规则",
        ),
        "content" to listOf(
            "content" to "正文内容",
            "nextContentUrl" to "正文下一页URL规则",
            "subContent" to "副文规则",
            "replaceRegex" to "替换正则",
            "ChapterName" to "章节名称规则",
            "sourceRegex" to "资源正则",
            "imageStyle" to "图片样式",
            "imageDecode" to "图片解密",
            "webJs" to "WebView JS",
            "payAction" to "购买操作",
            "callBackJs" to "回调操作",
        ),
    )
}

/** 输入防抖时长：连续输入时只在停顿后搜一次，与旧实现一致 */
private const val DEBOUNCE_DELAY = 300L

/** 命中片段前后保留的上下文字符数（与旧实现一致） */
private const val CONTEXT_CHARS = 50

/** 订阅源的类型标识（书源为 `bookSource`），决定板块与字段表 */
private const val RSS_SOURCE_TYPE = "rssSource"

private data class TabSearchResult(
    val tabKey: String,
    val tabName: String,
    val fields: List<FieldSearchResult>,
)

private data class FieldSearchResult(
    val fieldKey: String,
    val fieldName: String,
    val matchedText: String,
    /** 触发这次搜索的关键词，用于行内高亮 */
    val searchTerm: String,
    /** 命中位置在字段值里的下标，回传给编辑器定位光标 */
    val matchIndex: Int = 0,
)
