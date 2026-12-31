@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.legado.app.ui.book.search

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.BookSourcePart
import androidx.compose.material3.ripple
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.ui.theme.AppSpacing
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Checkbox
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import io.legado.app.ui.widget.components.AppSearchBar
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Button

/**
 * 搜索范围（临时分组 / 临时书源）选择弹窗。
 *
 * 旧版是 `BaseDialogFragment(dialog_search_scope.xml)` + Toolbar 里的 SearchView +
 * RadioGroup + `RecyclerAdapter(ItemCheckBoxBinding)`，全 View 体系。现在收口到
 * [BaseComposeDialogFragment] + [FragmentDialogSurface]：二选一走标签栏（等宽分段，
 * 固定两项），书源模式的筛选从菜单 SearchView 换成常驻输入框，列表走
 * [LazyColumn] + 复选框，底部「全选 / 取消全选 + 取消 + 确认」按
 * NumberPickerDialog 的三动作口径拼在 `buttons` 槽里。
 *
 * 数据层按 Compose 原生写法重写：分组用 [produceState] 在 IO 线程读一次
 * `allGroups()`；书源用 Room DAO 的 Flow（`flowAll()` / `flowSearch()`）直接
 * [collectAsState]，表变更由 Room 自己重发，不再用 View 时代的
 * `flowWithLifecycleAndDatabaseChange` + `notifyDataSetChanged()` + `delay(500)` 节流。
 * 勾选状态从 `ArrayList.contains()` 改成不可变 [Set]，每次增删都赋新集合。
 *
 * 确认口径不变：分组模式把选中分组展开成临时书源，空结果回传 `SearchScope("")`；
 * [Callback.onSearchScopeOk] 与无参构造都不动，宿主 `SearchActivity` 零改动。
 */
class SearchScopeDialog : BaseComposeDialogFragment() {

    val callback: Callback get() = parentFragment as? Callback ?: activity as Callback

    override fun onStart() {
        super.onStart()
        setupFragmentDialogWindow()
    }

    @Composable
    override fun ComposeDialogContent() {
        val host = this@SearchScopeDialog
        val dismiss = { host.dismissAllowingStateLoss() }
        val scope = rememberCoroutineScope()
        var tab by remember { mutableIntStateOf(TabGroup) }
        var query by remember { mutableStateOf("") }
        var selectedGroups by remember { mutableStateOf(emptySet<String>()) }
        var selectedSourceUrls by remember { mutableStateOf(emptySet<String>()) }

        val groups by produceState(emptyList<String>()) {
            value = withContext(IO) { appDb.bookSourceDao.allGroups() }
        }

        // 只在书源模式订阅：分组模式不查书源表。Room Flow 自带表变更重发，
        // 不需要旧版那套 lifecycle + invalidationTracker 包装与 500ms 节流。
        val sources by remember(tab, query) {
            if (tab == TabSource) {
                (
                    if (query.isBlank()) {
                        appDb.bookSourceDao.flowAll()
                    } else {
                        appDb.bookSourceDao.flowSearch(query)
                    }
                    ).flowOn(IO).catch {
                    AppLog.put("搜索范围界面获取书源失败\n${it.localizedMessage}", it)
                    emit(emptyList())
                }.conflate()
            } else {
                flowOf(emptyList<BookSourcePart>())
            }
        }.collectAsStateWithLifecycle(emptyList())

        val rowCount = if (tab == TabGroup) groups.size else sources.size
        val allSelected = rowCount > 0 &&
            if (tab == TabGroup) {
                groups.all { it in selectedGroups }
            } else {
                sources.all { it.bookSourceUrl in selectedSourceUrls }
            }

        FragmentDialogSurface(
            onDismiss = dismiss,
            widthFraction = DialogWidthFraction,
            heightFraction = DialogHeightFraction,
            maxWidth = DialogMaxWidth,
            title = stringResource(R.string.search_scope),
            buttons = {
                TextButton(onClick = {
                    if (tab == TabGroup) {
                        selectedGroups = if (allSelected) emptySet() else groups.toSet()
                    } else {
                        selectedSourceUrls = if (allSelected) {
                            emptySet()
                        } else {
                            sources.mapTo(HashSet()) { it.bookSourceUrl }
                        }
                    }
                }) {
                    Text(
                        text = stringResource(
                            if (allSelected) R.string.un_select_all else R.string.select_all,
                        ),
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = dismiss) {
                    Text(text = stringResource(R.string.cancel))
                }
                Spacer(modifier = Modifier.width(AppSpacing.sm))
                Button(onClick = {
                    scope.launch {
                        val parts = withContext(IO) {
                            if (tab == TabGroup) {
                                groups
                                    .filter { it in selectedGroups }
                                    .flatMap { appDb.bookSourceDao.getPartByGroup(it) }
                            } else {
                                sources.filter { it.bookSourceUrl in selectedSourceUrls }
                            }
                        }
                        host.callback.onSearchScopeOk(
                            if (parts.isEmpty()) {
                                SearchScope("")
                            } else {
                                SearchScope.fromSources(parts)
                            },
                        )
                        dismiss()
                    }
                }) {
                    Text(text = stringResource(R.string.confirm))
                }
            },
        ) {
            PrimaryScrollableTabRow(
                selectedTabIndex = tab,
                modifier = Modifier.fillMaxWidth(),
                edgePadding = 0.dp,
            ) {
                listOf(
                    stringResource(R.string.group),
                    stringResource(R.string.book_source),
                ).forEachIndexed { index, label ->
                    Tab(
                        selected = index == tab,
                        onClick = { tab = index },
                        text = { Text(text = label, maxLines = 1) },
                    )
                }
            }
            Spacer(modifier = Modifier.height(AppSpacing.md))
            if (tab == TabSource) {
                AppSearchBar(
                    query = query,
                    onQueryChange = { query = it },
                    hint = stringResource(R.string.screen),
                    contentPadding = PaddingValues(vertical = AppSpacing.sm),
                )
            }
            if (rowCount == 0) {
                run {
                    val emptyModifier: Modifier = Modifier.weight(1f)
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
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
                ) {
                    if (tab == TabGroup) {
                        items(groups, key = { it }) { group ->
                            ScopeCheckRow(
                                label = group,
                                checked = group in selectedGroups,
                                dimmed = false,
                                onToggle = {
                                    selectedGroups = if (group in selectedGroups) {
                                        selectedGroups - group
                                    } else {
                                        selectedGroups + group
                                    }
                                },
                            )
                        }
                    } else {
                        items(sources, key = { it.bookSourceUrl }) { source ->
                            ScopeCheckRow(
                                label = source.bookSourceName,
                                checked = source.bookSourceUrl in selectedSourceUrls,
                                dimmed = !source.enabled,
                                onToggle = {
                                    selectedSourceUrls = if (source.bookSourceUrl in selectedSourceUrls) {
                                        selectedSourceUrls - source.bookSourceUrl
                                    } else {
                                        selectedSourceUrls + source.bookSourceUrl
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    interface Callback {
        fun onSearchScopeOk(searchScope: SearchScope)
    }
}

/**
 * 一行复选项：整行可点，未启用书源只弱化文字（旧版是整行 alpha 0.5），
 * 勾选能力保留——旧版 `setSourceAlpha()` 也只是改透明度，没有禁用 CheckBox。
 */
@Composable
private fun ScopeCheckRow(
    label: String,
    checked: Boolean,
    dimmed: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = onToggle,
            )
            .padding(horizontal = AppSpacing.xs, vertical = AppSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = { onToggle() })
        Spacer(modifier = Modifier.width(AppSpacing.sm))
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface).copy(
                color = if (dimmed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            ),
        )
    }
}

private const val DialogWidthFraction = 0.9f
private const val DialogHeightFraction = 0.8f
private val DialogMaxWidth = 560.dp
private const val TabGroup = 0
private const val TabSource = 1
