package io.legado.app.ui.blockrule

import android.view.ViewGroup
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material3.FilterChip
import io.legado.app.ui.widget.components.M3Sheet
import io.legado.app.ui.widget.components.M3Select
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.constant.PreferKey
import io.legado.app.data.appDb
import io.legado.app.data.entities.BookSourcePart
import io.legado.app.data.entities.RssSourceLite
import io.legado.app.data.entities.RssArticle
import io.legado.app.data.entities.SearchBook
import io.legado.app.ui.theme.pageSecondaryTextColor
import io.legado.app.ui.theme.pageAccentColor
import io.legado.app.ui.shwidget.ConfirmDialog
import io.legado.app.model.blockrule.BlockRule
import io.legado.app.model.blockrule.BlockRuleGroupStore
import io.legado.app.model.blockrule.BlockRuleStore
import io.legado.app.ui.widget.components.VerticalScrollbar
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonArray
import io.legado.app.utils.getClipText
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.sendToClip
import io.legado.app.utils.setLayout
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.IconButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.MoreVert

/**
 * 屏蔽规则配置弹窗
 *
 * 内容层是一个底部面板。窗口本身就是面板窗口（`inWindow = true`），
 * 不再套第二层 compose `Dialog`：旧实现是 `DialogFragment` 里再开一个 compose Dialog，
 * 两层窗口叠着，遮罩也得画两遍。
 * 包含规则列表、编辑弹窗、分组管理、起效规则查看等功能。
 */
class BlockRuleConfigDialog : BaseComposeDialogFragment() {

    var sourceUrl: String = ""
    var allBooks: List<SearchBook> = emptyList()
    var allRssArticles: List<RssArticle> = emptyList()
    var onRulesChanged: (() -> Unit)? = null
    var onShowProgressChanged: ((Boolean) -> Unit)? = null

    override fun onStart() {
        super.onStart()
        // 遮罩与圆角都由面板自绘：窗口底色、根视图底色都得透明，且窗口要满屏——
        // 否则遮罩下面垫着一层主题底色，点外部时也只盖住窗口那一块。
        // 关掉 decor 拟合系统栏，让面板按 WindowInsets 自己避让（与 compose Dialog 内的行为一致）。
        dialog?.window?.let { window ->
            window.setBackgroundDrawableResource(R.color.transparent)
            window.setDimAmount(0f)
            WindowCompat.setDecorFitsSystemWindows(window, false)
        }
        view?.setBackgroundColor(android.graphics.Color.TRANSPARENT)
        setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    }

    @Composable
    override fun ComposeDialogContent() {
        BlockRuleConfigContent(
            sourceUrl = sourceUrl,
            allBooks = allBooks,
            allRssArticles = allRssArticles,
            onDismiss = { dismissAllowingStateLoss() },
            onRulesChanged = {
                onRulesChanged?.invoke()
            },
            onShowProgressChanged = { show ->
                onShowProgressChanged?.invoke(show)
            },
        )
    }
}

/**
 * 屏蔽规则配置主界面
 * 包含规则列表、分组筛选、屏蔽进度开关、起效规则查看等功能
 */
@Composable
private fun BlockRuleConfigContent(
    sourceUrl: String,
    allBooks: List<SearchBook>,
    allRssArticles: List<RssArticle>,
    onDismiss: () -> Unit,
    onRulesChanged: () -> Unit,
    onShowProgressChanged: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    var rules by remember { mutableStateOf<List<BlockRule>>(BlockRuleStore.load(context)) }
    var currentGroup by remember { mutableStateOf<String?>(null) }
    var editingRule by remember { mutableStateOf<BlockRule?>(null) }
    var deletingRule by remember { mutableStateOf<BlockRule?>(null) }
    var showGroupManage by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showProgress by remember { mutableStateOf(context.getPrefBoolean(PreferKey.blockRuleShowProgress, false)) }
    var masterEnabled by remember { mutableStateOf(context.getPrefBoolean(PreferKey.blockRuleEnabled, true)) }
    var showActiveRules by remember { mutableStateOf(false) }
    var allSources by remember { mutableStateOf<List<BookSourcePart>>(emptyList()) }
    var allRssSources by remember { mutableStateOf<List<RssSourceLite>>(emptyList()) }

    // 加载所有书源和订阅源，用于规则列表中名称显示
    // 使用 BookSourcePart（轻量视图）替代全量 BookSource，避免大量书源时 OOM
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            allSources = appDb.bookSourceDao.allPart
            allRssSources = appDb.rssSourceDao.allLite
        }
    }

    fun refresh() {
        BlockRuleStore.invalidateCache()
        rules = BlockRuleStore.load(context)
        onRulesChanged()
    }

    fun saveRules(newRules: List<BlockRule>) {
        BlockRuleStore.save(context, newRules)
        rules = newRules
        onRulesChanged()
    }

    val filteredRules = when (currentGroup) {
        null -> rules
        BlockRuleGroupStore.BOOK_SOURCE_GROUP -> rules.filter { BlockRuleGroupStore.isInBookSourceGroup(it) }
        BlockRuleGroupStore.RSS_SOURCE_GROUP -> rules.filter { BlockRuleGroupStore.isInRssSourceGroup(it) }
        else -> rules.filter { it.group == currentGroup }
    }
    val groups = BlockRuleGroupStore.load(context)

    // Delete confirm dialog
    deletingRule?.let { rule ->
        AlertDialog(
    onDismissRequest = { deletingRule = null },
    title = {
        Text(text = stringResource(R.string.explore_block_rule_delete_confirm, rule.name.ifBlank { rule.pattern }), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {
    },
    dismissButton = {
        TextButton(onClick = { deletingRule = null }) {
                Text(text = stringResource(R.string.cancel))
            }
    },
    confirmButton = {
        Button(
                onClick = {
                                saveRules(rules.filterNot { it.id == rule.id })
                                deletingRule = null
                            },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) {
                Text(text = stringResource(R.string.confirm))
            }
    },
)
    }

    // Edit dialog
    editingRule?.let { rule ->
        BlockRuleEditContent(
            sourceRule = rule,
            groups = groups,
            onSave = { newRule ->
                val index = rules.indexOfFirst { it.id == newRule.id }
                val newRules = if (index >= 0) {
                    rules.toMutableList().also { it[index] = newRule }
                } else {
                    rules + newRule
                }
                saveRules(newRules)
                editingRule = null
            },
            onDismiss = { editingRule = null },
        )
    }

    // Group manage dialog
    if (showGroupManage) {
        val allGroupsForManage = remember(groups) {
            BlockRuleGroupStore.RESERVED_GROUPS.toList() + groups.filter { it !in BlockRuleGroupStore.RESERVED_GROUPS }
        }
        BlockRuleGroupManageContent(
            groups = allGroupsForManage,
            onAddGroup = { name ->
                val newGroups = (groups + name).distinct()
                BlockRuleGroupStore.save(context, newGroups)
                refresh()
            },
            onRenameGroup = { oldName, newName ->
                val newRules = rules.map {
                    if (it.group == oldName) it.copy(group = newName) else it
                }
                val newGroups = groups.map { if (it == oldName) newName else it }
                BlockRuleGroupStore.save(context, newGroups)
                saveRules(newRules)
                if (currentGroup == oldName) currentGroup = newName
            },
            onDeleteGroup = { name ->
                val newRules = rules.map {
                    if (it.group == name) it.copy(group = BlockRuleGroupStore.DEFAULT_GROUP) else it
                }
                val newGroups = groups.filterNot { it == name }
                BlockRuleGroupStore.save(context, newGroups)
                saveRules(newRules)
                if (currentGroup == name) currentGroup = null
            },
            onDismiss = { showGroupManage = false },
        )
    }

    M3Sheet(
        show = true,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.explore_block_rule_config),
        // 窗口已经是面板窗口（见 onStart），别再开一层 compose Dialog
        inWindow = true,
        startAction = {
            IconButton(onClick = onDismiss) {
                Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.close))
            }
        },
        endAction = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = {
                    editingRule = BlockRule(
                        group = currentGroup ?: BlockRuleGroupStore.DEFAULT_GROUP,
                    )
                }) {
                    Icon(imageVector = Icons.Outlined.Add, contentDescription = stringResource(R.string.explore_block_rule_add))
                }
                Box {
                    IconButton(onClick = { showMoreMenu = true }) {
                        Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more))
                    }
                    DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
                        DropdownMenuItem(onClick = { showGroupManage = true }, text = { Text(text = stringResource(R.string.explore_block_rule_group_manage)) })
                        DropdownMenuItem(onClick = { importFromClipboard(context) { refresh() } }, text = { Text(text = stringResource(R.string.explore_block_rule_import)) })
                        DropdownMenuItem(onClick = { exportToClipboard(context, filteredRules) }, text = { Text(text = stringResource(R.string.explore_block_rule_export)) })
                    }
                }
            }
        },
    ) {
        // 滚动、状态栏/导航栏避让、灰阶、限高均由底部面板负责；
        // 标题行自带 AppSpacing.lg 横向内边距，内容区这里自行补横向 16dp
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            // Group filter chips（含保留分组：书源、订阅源）
            val allFilterGroups = remember(groups, rules) {
                val result = mutableListOf<String>()
                // 保留分组
                if (rules.any { BlockRuleGroupStore.isInBookSourceGroup(it) }) {
                    result.add(BlockRuleGroupStore.BOOK_SOURCE_GROUP)
                }
                if (rules.any { BlockRuleGroupStore.isInRssSourceGroup(it) }) {
                    result.add(BlockRuleGroupStore.RSS_SOURCE_GROUP)
                }
                // 用户自定义分组
                result.addAll(groups)
                result
            }
            if (allFilterGroups.size > 1 || allFilterGroups.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = currentGroup == null,
                        onClick = { currentGroup = null },
                        border = null,
                        label = { Text(text = stringResource(R.string.explore_block_rule_scope_all), style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                    )
                    allFilterGroups.forEach { group ->
                        FilterChip(
                            selected = currentGroup == group,
                            onClick = { currentGroup = group },
                            border = null,
                            label = { Text(text = group, style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                        )
                    }
                }
            }

            // ===== 屏蔽规则总控开关 =====
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.explore_block_rule_enable_master),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = LocalAppFonts.current.body,
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                )
                Switch(checked = masterEnabled, onCheckedChange = { enabled ->
                        masterEnabled = enabled
                        context.putPrefBoolean(PreferKey.blockRuleEnabled, enabled)
                        BlockRuleStore.invalidateCache()
                        onRulesChanged()
                    },)
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 显示屏蔽进度开关 + 开启屏蔽规则后起效的规则按钮
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.explore_block_rule_show_progress),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = LocalAppFonts.current.body,
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                )
                Switch(checked = showProgress, onCheckedChange = {
                        showProgress = it
                        context.putPrefBoolean(PreferKey.blockRuleShowProgress, it)
                        onShowProgressChanged(it)
                    })
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showActiveRules = true }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.explore_block_rule_active_rules),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = LocalAppFonts.current.body,
                        color = pageAccentColor(),
                    ),
                )
                val currentMatchedRules = if (allRssArticles.isNotEmpty()) {
                    BlockRuleStore.getMatchedRssRules(context, allRssArticles, sourceUrl)
                } else {
                    BlockRuleStore.getMatchedRules(context, allBooks, sourceUrl)
                }
                Text(
                    text = "${currentMatchedRules.size}",
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = LocalAppFonts.current.body,
                        color = pageSecondaryTextColor(),
                    ),
                )
            }

            HorizontalDivider()

            // Rule list
            if (filteredRules.isEmpty()) {
                Text(
                    text = stringResource(R.string.explore_block_rule_empty),
                    modifier = Modifier.padding(18.dp),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = LocalAppFonts.current.body,
                        color = pageSecondaryTextColor(),
                    ),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 480.dp),
                ) {
                    items(filteredRules, key = { it.id }) { rule ->
                        BlockRuleItem(
                            rule = rule,
                            allSources = allSources,
                            allRssSources = allRssSources,
                            onToggleEnabled = {
                                val newRules = rules.map {
                                    if (it.id == rule.id) it.copy(enabled = !it.enabled) else it
                                }
                                saveRules(newRules)
                            },
                            onEdit = { editingRule = rule },
                            onDelete = { deletingRule = rule },
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }

    // 开启屏蔽规则后起效的规则弹窗：显示实际匹配到书籍/文章的规则，可展开查看匹配的内容
    if (showActiveRules) {
        val activeMatchedRules = if (allRssArticles.isNotEmpty()) {
            BlockRuleStore.getMatchedRssRules(context, allRssArticles, sourceUrl)
        } else {
            BlockRuleStore.getMatchedRules(context, allBooks, sourceUrl)
        }
        AlertDialog(
    onDismissRequest = { showActiveRules = false },
    title = {
        Text(text = stringResource(R.string.explore_block_rule_active_rules), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {

                    if (activeMatchedRules.isEmpty()) {
                        Text(
                            text = stringResource(R.string.explore_block_rule_active_rules_empty),
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = LocalAppFonts.current.body,
                                color = pageSecondaryTextColor(),
                            ),
                        )
                    } else if (allRssArticles.isNotEmpty()) {
                        LazyColumn(modifier = Modifier.heightIn(max = 400.dp)) {
                            items(activeMatchedRules, key = { it.id }) { rule ->
                                val compiled = rule.compile()
                                val matchedArticles = allRssArticles.filter { compiled.matchesRssArticle(it) }
                                ActiveRssRuleItem(rule = rule, matchedArticles = matchedArticles)
                                HorizontalDivider()
                            }
                        }
                    } else {
                        LazyColumn(modifier = Modifier.heightIn(max = 400.dp)) {
                            items(activeMatchedRules, key = { it.id }) { rule ->
                                val compiled = rule.compile()
                                val matchedBooks = allBooks.filter { compiled.matches(it) }
                                ActiveRuleItem(rule = rule, matchedBooks = matchedBooks)
                                HorizontalDivider()
                            }
                        }
                    }
    },
    confirmButton = {
        TextButton(onClick = { showActiveRules = false }) { Text(text = stringResource(R.string.confirm)) }
    },
)
    }
}

/** 起效规则项（书籍），可展开/收起查看匹配到的书籍，默认收起 */
@Composable
private fun ActiveRuleItem(
    rule: BlockRule,
    matchedBooks: List<SearchBook>,
) {
    var expanded by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        // 规则标题行，点击展开/收起
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = rule.name.ifBlank { rule.pattern },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = LocalAppFonts.current.body,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                )
                Text(
                    text = ruleSummary(
                        rule,
                        stringResource(R.string.explore_block_rule_match_books, matchedBooks.size),
                    ),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = LocalAppFonts.current.body,
                        color = pageSecondaryTextColor(),
                    ),
                )
            }
            Icon(imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, contentDescription = if (expanded) {
                    stringResource(R.string.collapse)
                } else {
                    stringResource(R.string.expand)
                }, modifier = Modifier.size(20.dp), tint = pageSecondaryTextColor())
        }

        // 展开后显示匹配的书籍列表
        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(start = 8.dp, bottom = 4.dp)) {
                matchedBooks.forEach { book ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "《${book.name}》",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = LocalAppFonts.current.body,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                        )
                        if (book.author.isNotBlank()) {
                            Text(
                                text = " ${book.author}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = LocalAppFonts.current.body,
                                    color = pageSecondaryTextColor(),
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 起效规则项（订阅源文章），可展开/收起查看匹配到的文章，默认收起 */
@Composable
private fun ActiveRssRuleItem(
    rule: BlockRule,
    matchedArticles: List<RssArticle>,
) {
    var expanded by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        // 规则标题行，点击展开/收起
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = rule.name.ifBlank { rule.pattern },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = LocalAppFonts.current.body,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                )
                Text(
                    text = ruleSummary(
                        rule,
                        stringResource(R.string.explore_block_rule_match_articles, matchedArticles.size),
                    ),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = LocalAppFonts.current.body,
                        color = pageSecondaryTextColor(),
                    ),
                )
            }
            Icon(imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, contentDescription = if (expanded) {
                    stringResource(R.string.collapse)
                } else {
                    stringResource(R.string.expand)
                }, modifier = Modifier.size(20.dp), tint = pageSecondaryTextColor())
        }

        // 展开后显示匹配的文章列表
        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(start = 8.dp, bottom = 4.dp)) {
                matchedArticles.forEach { article ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = article.title.ifBlank { article.link },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = LocalAppFonts.current.body,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                        )
                        if (!article.pubDate.isNullOrBlank()) {
                            Text(
                                text = " ${article.pubDate}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = LocalAppFonts.current.body,
                                    color = pageSecondaryTextColor(),
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 规则列表项，显示名称、模式、范围、分组，支持启用/编辑/删除 */
@Composable
private fun BlockRuleItem(
    rule: BlockRule,
    allSources: List<BookSourcePart>,
    allRssSources: List<RssSourceLite>,
    onToggleEnabled: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onEdit() }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = rule.name.ifBlank { rule.pattern },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = LocalAppFonts.current.body,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                ),
            )
            Text(
                text = ruleSummary(rule, rule.group),
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = LocalAppFonts.current.body,
                    color = pageSecondaryTextColor(),
                ),
            )
            if (rule.pattern.isNotBlank()) {
                Text(
                    text = rule.pattern,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = LocalAppFonts.current.body,
                        color = pageSecondaryTextColor(),
                    ),
                )
            }
            if (!rule.scope.isNullOrBlank()) {
                val scopeNames = rule.scope!!.split(";").map { it.trim() }.filter { it.isNotBlank() }.map { url ->
                    allSources.find { it.bookSourceUrl == url }?.bookSourceName ?: url
                }
                Text(
                    text = stringResource(
                        R.string.explore_block_rule_scope_book_sources,
                        scopeNames.joinToString(", "),
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = LocalAppFonts.current.body,
                        color = pageSecondaryTextColor(),
                    ),
                )
            }
            if (!rule.rssScope.isNullOrBlank()) {
                val rssScopeNames = rule.rssScope!!.split(";").map { it.trim() }.filter { it.isNotBlank() }.map { url ->
                    allRssSources.find { it.sourceUrl == url }?.sourceName ?: url
                }
                Text(
                    text = stringResource(
                        R.string.explore_block_rule_scope_rss_sources,
                        rssScopeNames.joinToString(", "),
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = LocalAppFonts.current.body,
                        color = pageSecondaryTextColor(),
                    ),
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = rule.enabled, onCheckedChange = { onToggleEnabled() })
            IconButton(onClick = onEdit, modifier = Modifier.width(32.dp)) {
                Icon(imageVector = Icons.Outlined.Edit, contentDescription = stringResource(R.string.edit), modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onDelete, modifier = Modifier.width(32.dp)) {
                Icon(imageVector = Icons.Outlined.Delete, contentDescription = stringResource(R.string.delete), modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** 规则编辑弹窗，支持新增和编辑屏蔽规则 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BlockRuleEditContent(
    sourceRule: BlockRule,
    groups: List<String>,
    onSave: (BlockRule) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(sourceRule.name) }
    var pattern by remember { mutableStateOf(sourceRule.pattern) }
    var isRegex by remember { mutableStateOf(sourceRule.isRegex) }
    var selectedGroup by remember { mutableStateOf(sourceRule.group.ifBlank { BlockRuleGroupStore.DEFAULT_GROUP }) }
    var targetScope by remember { mutableIntStateOf(sourceRule.targetScope) }
    var rssTargetScope by remember { mutableIntStateOf(sourceRule.rssTargetScope) }
    var scope by remember { mutableStateOf(sourceRule.scope.orEmpty()) }
    var rssScope by remember { mutableStateOf(sourceRule.rssScope.orEmpty()) }
    var enabled by remember { mutableStateOf(sourceRule.enabled) }
    var patternError by remember { mutableStateOf<String?>(null) }
    var bookScopeError by remember { mutableStateOf<String?>(null) }
    var rssScopeError by remember { mutableStateOf<String?>(null) }
    var noScopeError by remember { mutableStateOf<String?>(null) }
    var showBookScope by remember { mutableStateOf(sourceRule.targetScope != 0 || (sourceRule.targetScope == 0 && sourceRule.rssTargetScope == 0)) }
    var showRssScope by remember { mutableStateOf(sourceRule.rssTargetScope != 0 || (sourceRule.targetScope == 0 && sourceRule.rssTargetScope == 0)) }
    var showScopeSelector by remember { mutableStateOf(false) }
    var showRssScopeSelector by remember { mutableStateOf(false) }
    var totalSourceCount by remember { mutableIntStateOf(0) }
    var totalRssSourceCount by remember { mutableIntStateOf(0) }

    // 加载书源总数和订阅源总数，用于判断是否全选
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            totalSourceCount = appDb.bookSourceDao.allCount()
            totalRssSourceCount = appDb.rssSourceDao.size
        }
    }

    // 校验文案：onConfirm 的 lambda 不是组合上下文，先在这里取好再赋值
    val noScopeErrorText = stringResource(R.string.explore_block_rule_error_no_scope)
    val bookScopeErrorText = stringResource(R.string.explore_block_rule_error_book_scope)
    val rssScopeErrorText = stringResource(R.string.explore_block_rule_error_rss_scope)

    AlertDialog(
    onDismissRequest = onDismiss,
    title = {
        Text(text = if (sourceRule.id.isBlank() || sourceRule.name.isBlank() && sourceRule.pattern.isBlank()) {
            stringResource(R.string.explore_block_rule_add)
        } else {
            stringResource(R.string.explore_block_rule_edit)
        }, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Rule name
                    OutlinedTextField(value = name, onValueChange = { name = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text(text = stringResource(R.string.explore_block_rule_name_hint)) })

                    // Pattern + regex toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(value = pattern, onValueChange = {
                                pattern = it
                                patternError = if (it.isNotBlank() && isRegex) {
                                    runCatching { Regex(it) }.exceptionOrNull()?.localizedMessage
                                } else {
                                    null
                                }
                            }, modifier = Modifier.weight(1f), singleLine = true, isError = patternError != null, placeholder = { Text(text = stringResource(R.string.explore_block_rule_pattern_hint)) })
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Switch(checked = isRegex, onCheckedChange = {
                                isRegex = it
                                patternError = if (pattern.isNotBlank() && it) {
                                    runCatching { Regex(pattern) }.exceptionOrNull()?.localizedMessage
                                } else {
                                    null
                                }
                            })
                            Text(
                                text = if (isRegex) {
                                    stringResource(R.string.explore_block_rule_regex_mode)
                                } else {
                                    stringResource(R.string.explore_block_rule_keyword_mode)
                                },
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = LocalAppFonts.current.body,
                                    color = MaterialTheme.colorScheme.onSurface,
                                ),
                            )
                        }
                    }
                    patternError?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = LocalAppFonts.current.body,
                                color = MaterialTheme.colorScheme.error,
                            ),
                        )
                    }

                    // Group selection
                    var groupExpanded by remember { mutableStateOf(false) }
                    M3Select(
                        value = selectedGroup,
                        expanded = groupExpanded,
                        onExpandedChange = { groupExpanded = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = {
                            Text(
                                text = stringResource(R.string.explore_block_rule_group_default),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontFamily = LocalAppFonts.current.body,
                                ),
                            )
                        },
                    ) { dismiss ->
                        groups.forEach { group ->
                            DropdownMenuItem(onClick = {
                                    selectedGroup = group
                                    dismiss()
                                }, text = { Text(text = group) })
                        }
                    }

                    // ===== 作用范围主开关 =====
                    Text(
                        text = stringResource(R.string.explore_block_rule_target_scope),
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = LocalAppFonts.current.body,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = showBookScope,
                            onClick = {
                                showBookScope = !showBookScope
                                if (showBookScope) {
                                    noScopeError = null
                                } else {
                                    targetScope = 0
                                    scope = ""
                                    bookScopeError = null
                                }
                            },
                            border = null,
                            label = { Text(text = stringResource(R.string.book_source), style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                        )
                        FilterChip(
                            selected = showRssScope,
                            onClick = {
                                showRssScope = !showRssScope
                                if (showRssScope) {
                                    noScopeError = null
                                } else {
                                    rssTargetScope = 0
                                    rssScope = ""
                                    rssScopeError = null
                                }
                            },
                            border = null,
                            label = { Text(text = stringResource(R.string.rss_source), style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                        )
                    }

                    noScopeError?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = LocalAppFonts.current.body,
                                color = MaterialTheme.colorScheme.error,
                            ),
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    HorizontalDivider()

                    // ===== 书源作用范围子区域 =====
                    AnimatedVisibility(visible = showBookScope) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = stringResource(R.string.explore_block_rule_book_target_scope),
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontFamily = LocalAppFonts.current.body,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                ),
                            )
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                val bookScopeOptions = listOf(
                                    BlockRule.SCOPE_TITLE to stringResource(R.string.explore_block_rule_scope_title),
                                    BlockRule.SCOPE_AUTHOR to stringResource(R.string.explore_block_rule_scope_author),
                                    BlockRule.SCOPE_KIND to stringResource(R.string.explore_block_rule_scope_kind),
                                    BlockRule.SCOPE_INTRO to stringResource(R.string.explore_block_rule_scope_intro),
                                    BlockRule.SCOPE_WORD_COUNT to stringResource(R.string.explore_block_rule_scope_word_count),
                                )
                                bookScopeOptions.forEach { (flag, label) ->
                                    FilterChip(
                                        selected = (targetScope and flag) != 0,
                                        onClick = {
                                            targetScope = targetScope xor flag
                                            bookScopeError = null
                                        },
                                        border = null,
                                        label = { Text(text = label, style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                                    )
                                }
                            }
                            bookScopeError?.let {
                                Text(
                                    text = it,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = LocalAppFonts.current.body,
                                        color = MaterialTheme.colorScheme.error,
                                    ),
                                )
                            }

                            // 作用的指定书源选择器
                            M3Select(
                                value = if (scope.isBlank()) {
                                    stringResource(R.string.explore_block_rule_all_book_sources)
                                } else {
                                    val count = scope.split(";").map { it.trim() }.filter { it.isNotBlank() }.size
                                    stringResource(R.string.explore_block_rule_selected_book_sources, count)
                                },
                                expanded = false,
                                onExpandedChange = { if (it) showScopeSelector = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showScopeSelector = true },
                                label = {
                                    Text(
                                        text = stringResource(R.string.explore_block_rule_source_scope),
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontFamily = LocalAppFonts.current.body,
                                        ),
                                    )
                                },
                                content = {},
                            )
                        }
                    }

                    // ===== 订阅源作用范围子区域 =====
                    AnimatedVisibility(visible = showRssScope) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            HorizontalDivider(modifier = Modifier.padding(top = 4.dp))

                            Text(
                                text = stringResource(R.string.explore_block_rule_rss_target_scope),
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontFamily = LocalAppFonts.current.body,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                ),
                            )
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                val rssScopeOptions = listOf(
                                    BlockRule.SCOPE_RSS_TITLE to stringResource(R.string.explore_block_rule_scope_rss_title),
                                    BlockRule.SCOPE_RSS_TIME to stringResource(R.string.explore_block_rule_scope_rss_time),
                                )
                                rssScopeOptions.forEach { (flag, label) ->
                                    FilterChip(
                                        selected = (rssTargetScope and flag) != 0,
                                        onClick = {
                                            rssTargetScope = rssTargetScope xor flag
                                            rssScopeError = null
                                        },
                                        border = null,
                                        label = { Text(text = label, style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                                    )
                                }
                            }
                            rssScopeError?.let {
                                Text(
                                    text = it,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = LocalAppFonts.current.body,
                                        color = MaterialTheme.colorScheme.error,
                                    ),
                                )
                            }

                            // 作用的指定订阅源选择器
                            M3Select(
                                value = if (rssScope.isBlank()) {
                                    stringResource(R.string.explore_block_rule_all_rss_sources)
                                } else {
                                    val count = rssScope.split(";").map { it.trim() }.filter { it.isNotBlank() }.size
                                    stringResource(R.string.explore_block_rule_selected_rss_sources, count)
                                },
                                expanded = false,
                                onExpandedChange = { if (it) showRssScopeSelector = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showRssScopeSelector = true },
                                label = {
                                    Text(
                                        text = stringResource(R.string.explore_block_rule_rss_source_scope),
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontFamily = LocalAppFonts.current.body,
                                        ),
                                    )
                                },
                                content = {},
                            )
                        }
                    }

                    // Enabled
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.explore_block_rule_enabled),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = LocalAppFonts.current.body,
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                        )
                        Switch(checked = enabled, onCheckedChange = { enabled = it })
                    }
                }
    },
    dismissButton = {
        TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.cancel))
            }
    },
    confirmButton = {
        Button(
                onClick = {
                            // 前端安全验证：必须至少选择书源或订阅源之一
                            var hasError = false
                            if (!showBookScope && !showRssScope) {
                                noScopeError = noScopeErrorText
                                hasError = true
                            }
                            // 已启用的作用范围必须至少选择一个子字段
                            if (showBookScope && targetScope == 0) {
                                bookScopeError = bookScopeErrorText
                                hasError = true
                            }
                            if (showRssScope && rssTargetScope == 0) {
                                rssScopeError = rssScopeErrorText
                                hasError = true
                            }
                            if (hasError) {
                                return@Button
                            }

                            onSave(
                                sourceRule.copy(
                                    id = sourceRule.id.ifBlank { UUID.randomUUID().toString() },
                                    name = name.ifBlank { pattern },
                                    pattern = pattern,
                                    isRegex = isRegex,
                                    group = selectedGroup.ifBlank { BlockRuleGroupStore.DEFAULT_GROUP },
                                    targetScope = targetScope,
                                    rssTargetScope = rssTargetScope,
                                    enabled = enabled,
                                    scope = scope.takeIf { it.isNotBlank() },
                                    rssScope = rssScope.takeIf { it.isNotBlank() },
                                ),
                            )
                        },
                enabled = pattern.isNotBlank() && patternError == null,
            ) {
                Text(text = stringResource(R.string.confirm))
            }
    },
)

    // 作用的书源选择器弹窗
    if (showScopeSelector) {
        val currentScopeUrls = if (scope.isBlank()) {
            emptySet()
        } else {
            scope.split(";").map { it.trim() }.filter { it.isNotBlank() }.toSet()
        }
        BookSourceSelectorDialog(
            title = stringResource(R.string.explore_block_rule_source_scope),
            initialSelectedUrls = currentScopeUrls,
            defaultSelectAll = false,
            onConfirm = { selectedUrls ->
                // 如果全选了所有书源，保存为空（空=所有书源）
                scope = if (selectedUrls.isEmpty() || selectedUrls.size == totalSourceCount) {
                    ""
                } else {
                    selectedUrls.joinToString(";")
                }
                showScopeSelector = false
            },
            onDismiss = { showScopeSelector = false },
        )
    }

    // 作用的订阅源选择器弹窗
    if (showRssScopeSelector) {
        val currentRssScopeUrls = if (rssScope.isBlank()) {
            emptySet()
        } else {
            rssScope.split(";").map { it.trim() }.filter { it.isNotBlank() }.toSet()
        }
        RssSourceSelectorDialog(
            title = stringResource(R.string.explore_block_rule_rss_source_scope),
            initialSelectedUrls = currentRssScopeUrls,
            defaultSelectAll = false,
            onConfirm = { selectedUrls ->
                // 如果全选了所有订阅源，保存为空（空=所有订阅源）
                rssScope = if (selectedUrls.isEmpty() || selectedUrls.size == totalRssSourceCount) {
                    ""
                } else {
                    selectedUrls.joinToString(";")
                }
                showRssScopeSelector = false
            },
            onDismiss = { showRssScopeSelector = false },
        )
    }
}

/** 分组管理弹窗，支持新增/重命名/删除分组 */
@Composable
private fun BlockRuleGroupManageContent(
    groups: List<String>,
    onAddGroup: (String) -> Unit,
    onRenameGroup: (oldName: String, newName: String) -> Unit,
    onDeleteGroup: (name: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var localGroups by remember { mutableStateOf(groups) }
    var inputDialog by remember { mutableStateOf<GroupInput?>(null) }
    var deleteDialog by remember { mutableStateOf<String?>(null) }

    // 输入弹窗的标题在 onClick 里用到（非组合上下文），先取好
    val addGroupTitle = stringResource(R.string.explore_block_rule_add_group)
    val renameGroupTitle = stringResource(R.string.explore_block_rule_rename_group)

    // Input dialog for add/rename
    inputDialog?.let { dialog ->
        var inputName by remember { mutableStateOf(dialog.initialName) }
        AlertDialog(
    onDismissRequest = { inputDialog = null },
    title = {
        Text(text = dialog.title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {
                    OutlinedTextField(value = inputName, onValueChange = { inputName = it }, modifier = Modifier.fillMaxWidth(), singleLine = true)
    },
    dismissButton = {
        TextButton(onClick = { inputDialog = null }) {
                Text(text = stringResource(R.string.cancel))
            }
    },
    confirmButton = {
        Button(
                onClick = {
                                dialog.onConfirm(inputName.trim())
                                inputDialog = null
                            },
                enabled = inputName.isNotBlank(),
            ) {
                Text(text = stringResource(R.string.confirm))
            }
    },
)
    }

    // Delete confirm dialog
    deleteDialog?.let { groupName ->
        ConfirmDialog(
            title = stringResource(R.string.explore_block_rule_group_manage),
            text = stringResource(R.string.explore_block_rule_group_delete_confirm, groupName),
            confirmText = stringResource(R.string.confirm),
            destructive = true,
            onConfirm = {
                onDeleteGroup(groupName)
                localGroups = localGroups.filterNot { it == groupName }
                deleteDialog = null
            },
            onDismissRequest = { deleteDialog = null },
        )
    }

    AlertDialog(
    onDismissRequest = onDismiss,
    title = {
        Text(text = stringResource(R.string.explore_block_rule_group_manage), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {

                LazyColumn(modifier = Modifier.heightIn(max = 400.dp)) {
                    items(localGroups, key = { it }) { group ->
                        val isReserved = BlockRuleGroupStore.isReservedGroup(group)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(imageVector = Icons.Outlined.Folder, contentDescription = null, tint = if (isReserved) pageSecondaryTextColor() else MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = group,
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontFamily = LocalAppFonts.current.body,
                                    color = if (isReserved) pageSecondaryTextColor() else MaterialTheme.colorScheme.onSurface,
                                ),
                            )
                            if (!isReserved) {
                                Row {
                                    IconButton(onClick = {
                                        inputDialog = GroupInput(renameGroupTitle, group) { newName ->
                                            onRenameGroup(group, newName)
                                            localGroups = localGroups.map { if (it == group) newName else it }
                                        }
                                    }) {
                                        Icon(imageVector = Icons.Outlined.Edit, contentDescription = stringResource(R.string.explore_block_rule_rename))
                                    }
                                    IconButton(onClick = { deleteDialog = group }) {
                                        Icon(imageVector = Icons.Outlined.Delete, contentDescription = stringResource(R.string.delete))
                                    }
                                }
                            }
                        }
                        HorizontalDivider()
                    }
                }
    },
    dismissButton = {
        TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.cancel)) }
    },
    confirmButton = {
        TextButton(onClick = {
                            inputDialog = GroupInput(addGroupTitle) { name ->
                                onAddGroup(name)
                                localGroups = (localGroups + name).distinct()
                            }
                        }) { Text(text = stringResource(R.string.add)) }
    },
)
}

/**
 * 书源选择器弹窗
 *
 * 显示所有书源供用户勾选，支持搜索过滤、全选和反选操作。
 * 用于"作用的书源"字段的可视化选择。
 *
 * @param title 弹窗标题
 * @param initialSelectedUrls 初始选中的书源URL集合
 * @param defaultSelectAll 初始未选任何书源时是否默认全选
 * @param onConfirm 确认回调，参数为选中的书源URL集合
 * @param onDismiss 取消回调
 */
@Composable
private fun BookSourceSelectorDialog(
    title: String,
    initialSelectedUrls: Set<String>,
    defaultSelectAll: Boolean = false,
    onConfirm: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    var allSources by remember { mutableStateOf<List<BookSourcePart>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedUrls by remember { mutableStateOf(initialSelectedUrls) }
    var defaultSelectAllPending by remember { mutableStateOf(defaultSelectAll && initialSelectedUrls.isEmpty()) }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            val sources = appDb.bookSourceDao.allPart
            withContext(Dispatchers.Main) {
                allSources = sources
                if (defaultSelectAllPending) {
                    selectedUrls = sources.map { it.bookSourceUrl }.toSet()
                    defaultSelectAllPending = false
                }
                isLoading = false
            }
        }
    }

    val filteredSources = remember(allSources, searchQuery) {
        if (searchQuery.isBlank()) {
            allSources
        } else {
            allSources.filter {
                it.bookSourceName.contains(searchQuery, ignoreCase = true) ||
                    it.bookSourceUrl.contains(searchQuery, ignoreCase = true)
            }
        }
    }

    AlertDialog(
    onDismissRequest = onDismiss,
    title = {
        Text(text = title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {

                if (isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                } else if (allSources.isEmpty()) {
                    Text(
                        text = stringResource(R.string.explore_block_rule_no_book_sources),
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = LocalAppFonts.current.body,
                            color = pageSecondaryTextColor(),
                        ),
                    )
                } else {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // 搜索框
                        OutlinedTextField(value = searchQuery, onValueChange = { searchQuery = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text(text = stringResource(R.string.explore_block_rule_search_book_source_hint)) })

                        Spacer(modifier = Modifier.height(8.dp))

                        // 全选 / 反选按钮 + 已选计数
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(onClick = {
                                    selectedUrls = filteredSources.map { it.bookSourceUrl }.toSet()
                                }, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.select_all)) }
                            TextButton(onClick = {
                                    val filteredUrls = filteredSources.map { it.bookSourceUrl }.toSet()
                                    val newSelected = selectedUrls.toMutableSet()
                                    filteredUrls.forEach { url ->
                                        if (url in newSelected) newSelected.remove(url) else newSelected.add(url)
                                    }
                                    selectedUrls = newSelected
                                }) { Text(text = stringResource(R.string.explore_block_rule_invert_select)) }
                            Spacer(modifier = Modifier.weight(1f))
                            Text(
                                text = "${selectedUrls.size}/${allSources.size}",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = LocalAppFonts.current.body,
                                    color = pageSecondaryTextColor(),
                                ),
                            )
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        // 书源列表 + 滚动条
                        val listState = rememberLazyListState()
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 400.dp),
                        ) {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.CenterStart),
                            ) {
                                items(filteredSources, key = { it.bookSourceUrl }) { source ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                selectedUrls = if (source.bookSourceUrl in selectedUrls) {
                                                    selectedUrls - source.bookSourceUrl
                                                } else {
                                                    selectedUrls + source.bookSourceUrl
                                                }
                                            }
                                            .padding(vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Checkbox(checked = source.bookSourceUrl in selectedUrls, onCheckedChange = { checked ->
                                                selectedUrls = if (checked) {
                                                    selectedUrls + source.bookSourceUrl
                                                } else {
                                                    selectedUrls - source.bookSourceUrl
                                                }
                                            },)
                                        Spacer(modifier = Modifier.width(AppSpacing.sm))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = source.bookSourceName.ifBlank { source.bookSourceUrl },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = MaterialTheme.typography.bodyLarge.copy(
                                                    fontFamily = LocalAppFonts.current.body,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                ),
                                            )
                                            if (source.bookSourceName.isNotBlank()) {
                                                Text(
                                                    text = source.bookSourceUrl,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        fontFamily = LocalAppFonts.current.body,
                                                        color = pageSecondaryTextColor(),
                                                    ),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            VerticalScrollbar(
                                state = listState,
                                modifier = Modifier.align(Alignment.CenterEnd),
                            )
                        }
                    }
                }
    },
    dismissButton = {
        TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.cancel))
            }
    },
    confirmButton = {
        Button(
                onClick = { onConfirm(selectedUrls) },
            ) {
                Text(text = stringResource(R.string.confirm))
            }
    },
)
}

/**
 * 订阅源选择器弹窗
 *
 * 显示所有订阅源供用户勾选，支持搜索过滤、全选和反选操作。
 * 用于"作用的订阅源"字段的可视化选择。
 *
 * @param title 弹窗标题
 * @param initialSelectedUrls 初始选中的订阅源URL集合
 * @param defaultSelectAll 初始未选任何订阅源时是否默认全选
 * @param onConfirm 确认回调，参数为选中的订阅源URL集合
 * @param onDismiss 取消回调
 */
@Composable
private fun RssSourceSelectorDialog(
    title: String,
    initialSelectedUrls: Set<String>,
    defaultSelectAll: Boolean = false,
    onConfirm: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    var allSources by remember { mutableStateOf<List<RssSourceLite>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedUrls by remember { mutableStateOf(initialSelectedUrls) }
    var defaultSelectAllPending by remember { mutableStateOf(defaultSelectAll && initialSelectedUrls.isEmpty()) }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            val sources = appDb.rssSourceDao.allLite
            withContext(Dispatchers.Main) {
                allSources = sources
                if (defaultSelectAllPending) {
                    selectedUrls = sources.map { it.sourceUrl }.toSet()
                    defaultSelectAllPending = false
                }
                isLoading = false
            }
        }
    }

    val filteredSources = remember(allSources, searchQuery) {
        if (searchQuery.isBlank()) {
            allSources
        } else {
            allSources.filter {
                it.sourceName.contains(searchQuery, ignoreCase = true) ||
                    it.sourceUrl.contains(searchQuery, ignoreCase = true)
            }
        }
    }

    AlertDialog(
    onDismissRequest = onDismiss,
    title = {
        Text(text = title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {

                if (isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                } else if (allSources.isEmpty()) {
                    Text(
                        text = stringResource(R.string.explore_block_rule_no_rss_sources),
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = LocalAppFonts.current.body,
                            color = pageSecondaryTextColor(),
                        ),
                    )
                } else {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // 搜索框
                        OutlinedTextField(value = searchQuery, onValueChange = { searchQuery = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text(text = stringResource(R.string.explore_block_rule_search_rss_source_hint)) })

                        Spacer(modifier = Modifier.height(8.dp))

                        // 全选 / 反选按钮 + 已选计数
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(onClick = {
                                    selectedUrls = filteredSources.map { it.sourceUrl }.toSet()
                                }, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.select_all)) }
                            TextButton(onClick = {
                                    val filteredUrls = filteredSources.map { it.sourceUrl }.toSet()
                                    val newSelected = selectedUrls.toMutableSet()
                                    filteredUrls.forEach { url ->
                                        if (url in newSelected) newSelected.remove(url) else newSelected.add(url)
                                    }
                                    selectedUrls = newSelected
                                }) { Text(text = stringResource(R.string.explore_block_rule_invert_select)) }
                            Spacer(modifier = Modifier.weight(1f))
                            Text(
                                text = "${selectedUrls.size}/${allSources.size}",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = LocalAppFonts.current.body,
                                    color = pageSecondaryTextColor(),
                                ),
                            )
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        // 订阅源列表 + 滚动条
                        val listState = rememberLazyListState()
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 400.dp),
                        ) {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.CenterStart),
                            ) {
                                items(filteredSources, key = { it.sourceUrl }) { source ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                selectedUrls = if (source.sourceUrl in selectedUrls) {
                                                    selectedUrls - source.sourceUrl
                                                } else {
                                                    selectedUrls + source.sourceUrl
                                                }
                                            }
                                            .padding(vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Checkbox(checked = source.sourceUrl in selectedUrls, onCheckedChange = { checked ->
                                                selectedUrls = if (checked) {
                                                    selectedUrls + source.sourceUrl
                                                } else {
                                                    selectedUrls - source.sourceUrl
                                                }
                                            },)
                                        Spacer(modifier = Modifier.width(AppSpacing.sm))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = source.sourceName.ifBlank { source.sourceUrl },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = MaterialTheme.typography.bodyLarge.copy(
                                                    fontFamily = LocalAppFonts.current.body,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                ),
                                            )
                                            if (source.sourceName.isNotBlank()) {
                                                Text(
                                                    text = source.sourceUrl,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        fontFamily = LocalAppFonts.current.body,
                                                        color = pageSecondaryTextColor(),
                                                    ),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            VerticalScrollbar(
                                state = listState,
                                modifier = Modifier.align(Alignment.CenterEnd),
                            )
                        }
                    }
                }
    },
    dismissButton = {
        TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.cancel))
            }
    },
    confirmButton = {
        Button(
                onClick = { onConfirm(selectedUrls) },
            ) {
                Text(text = stringResource(R.string.confirm))
            }
    },
)
}

/**
 * 规则一行摘要：模式 / 作用范围 / 附加信息（匹配数量、分组名）。
 *
 * 文案拼装放在 UI 层：模型 [BlockRule] 原本自带 `modeLabel()` / `scopeSummary()`，
 * 里面硬编码中文，英文界面下会直接露馅，已从模型里移除。
 */
@Composable
private fun ruleSummary(rule: BlockRule, extra: String? = null): String {
    val mode = stringResource(
        if (rule.isRegex) {
            R.string.explore_block_rule_regex_mode
        } else {
            R.string.explore_block_rule_keyword_mode
        },
    )
    val parts = mutableListOf(mode, ruleScopeSummary(rule))
    if (!extra.isNullOrBlank()) parts.add(extra)
    return parts.joinToString(" / ")
}

/** 作用范围摘要：书源与订阅源各一段，都没勾选时显示「无」 */
@Composable
private fun ruleScopeSummary(rule: BlockRule): String {
    val bookParts = mutableListOf<String>()
    if (rule.hasScope(BlockRule.SCOPE_TITLE)) {
        bookParts.add(stringResource(R.string.explore_block_rule_scope_title))
    }
    if (rule.hasScope(BlockRule.SCOPE_AUTHOR)) {
        bookParts.add(stringResource(R.string.explore_block_rule_scope_author))
    }
    if (rule.hasScope(BlockRule.SCOPE_KIND)) {
        bookParts.add(stringResource(R.string.explore_block_rule_scope_kind))
    }
    if (rule.hasScope(BlockRule.SCOPE_INTRO)) {
        bookParts.add(stringResource(R.string.explore_block_rule_scope_intro))
    }
    if (rule.hasScope(BlockRule.SCOPE_WORD_COUNT)) {
        bookParts.add(stringResource(R.string.explore_block_rule_scope_word_count))
    }

    val rssParts = mutableListOf<String>()
    if (rule.hasRssScope(BlockRule.SCOPE_RSS_TITLE)) {
        rssParts.add(stringResource(R.string.explore_block_rule_scope_rss_title))
    }
    if (rule.hasRssScope(BlockRule.SCOPE_RSS_TIME)) {
        rssParts.add(stringResource(R.string.explore_block_rule_scope_rss_time))
    }

    val parts = mutableListOf<String>()
    if (bookParts.isNotEmpty()) {
        parts.add(
            stringResource(
                R.string.explore_block_rule_scope_book_sources,
                bookParts.joinToString(", "),
            ),
        )
    }
    if (rssParts.isNotEmpty()) {
        parts.add(
            stringResource(
                R.string.explore_block_rule_scope_rss_sources,
                rssParts.joinToString(", "),
            ),
        )
    }
    return if (parts.isEmpty()) {
        stringResource(R.string.explore_block_rule_scope_none)
    } else {
        parts.joinToString(" | ")
    }
}

private data class GroupInput(
    val title: String,
    val initialName: String = "",
    val onConfirm: (String) -> Unit,
)

private fun importFromClipboard(context: android.content.Context, onRefresh: () -> Unit) {
    val clip = context.getClipText()
    if (clip.isNullOrBlank()) {
        context.toastOnUi(R.string.explore_block_rule_clipboard_empty)
        return
    }
    val imported = GSON.fromJsonArray<BlockRule>(clip).getOrNull()
    if (imported.isNullOrEmpty()) {
        context.toastOnUi(R.string.explore_block_rule_import_invalid)
        return
    }
    val existing = BlockRuleStore.load(context)
    val existingIds = existing.map { it.id }.toSet()
    val usedIds = mutableSetOf<String>()

    // 检查规则是否与现有规则内容相同（忽略 id）
    fun isDuplicate(rule: BlockRule): Boolean = existing.any { existingRule ->
        existingRule.name == rule.name &&
            existingRule.pattern == rule.pattern &&
            existingRule.group == rule.group &&
            existingRule.isRegex == rule.isRegex &&
            existingRule.targetScope == rule.targetScope &&
            existingRule.rssTargetScope == rule.rssTargetScope &&
            existingRule.scope == rule.scope &&
            existingRule.rssScope == rule.rssScope
    }

    val newRules = imported.mapNotNull { rule ->
        var normalized = BlockRuleStore.sanitizeRule(rule)

        // 检查规则内容是否与现有规则重复，如果重复则跳过
        if (isDuplicate(normalized)) {
            return@mapNotNull null
        }

        // 检查与现有规则的 id 冲突，以及导入列表内部的 id 冲突
        while (normalized.id in existingIds || normalized.id in usedIds) {
            normalized = normalized.copyWithNewId()
        }
        usedIds.add(normalized.id)
        normalized
    }

    if (newRules.isEmpty()) {
        context.toastOnUi(R.string.explore_block_rule_import_duplicate)
        return
    }

    BlockRuleStore.save(context, existing + newRules)
    context.toastOnUi(context.getString(R.string.explore_block_rule_import_count, newRules.size))
    onRefresh()
}

private fun exportToClipboard(context: android.content.Context, rules: List<BlockRule>) {
    if (rules.isEmpty()) {
        context.toastOnUi(R.string.explore_block_rule_empty)
        return
    }
    context.sendToClip(GSON.toJson(rules))
    context.toastOnUi(R.string.explore_block_rule_export_success)
}
