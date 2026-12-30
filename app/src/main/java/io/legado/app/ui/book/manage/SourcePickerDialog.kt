package io.legado.app.ui.book.manage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.BookSourcePart
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.NumberPickerDialog
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.ui.theme.AppSpacing
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.foundation.clickable
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.ripple
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import io.legado.app.ui.theme.appRadius

private const val DialogWidthFraction = 0.95f
private const val DialogHeightFraction = 0.9f
private val DialogMaxWidth = 960.dp
private const val DelayMin = 0
private const val DelayMax = 9999

/**
 * 书源选择。
 *
 * 旧版是 `BaseDialogFragment(dialog_source_picker.xml)` + TitleBar 里的
 * SearchView（`menu/source_picker.xml` 的换源间隔菜单）+ RecyclerView 适配器；本版统一到
 * [BaseComposeDialogFragment] + [FragmentDialogSurface]：搜索框换常驻输入框，
 * 菜单换标题栏图标按钮 + `Icons.Outlined.Timer`，二级数字选择器走
 * [io.legado.app.ui.shwidget.NumberPickerDialog]（不再调 View 版），列表换
 * [LazyColumn] + 列表项。旧版 `setLayout(1f, MATCH_PARENT)` 的近全屏形态改为
 * 0.95 宽 / 0.9 高 / 960dp 上限的居中面板，与第 13 批换封面弹窗同档位。
 *
 * 数据层按 Compose 原生写法：搜索词作 key 重建 Room Flow 并直接 `collectAsState`，
 * 表变更由 Room 自己重发，不再用 `lifecycleScope` + `Job.cancel()` + `adapter.setItems()`；
 * Flow 失败仍记 [AppLog] 并降级成空列表。点行时 `BookSourcePart.getBookSource()` 是
 * **同步查库**，必须在 IO 线程取到完整 [BookSource] 再回调，期间挡住重复点击，
 * 避免一次点击触发多次批量换源。
 */
class SourcePickerDialog : BaseComposeDialogFragment() {

    private val callback: Callback?
        get() = (parentFragment as? Callback) ?: (activity as? Callback)

    override fun onStart() {
        super.onStart()
        setupFragmentDialogWindow()
    }

    @Composable
    override fun ComposeDialogContent() {
        val host = this@SourcePickerDialog
        val dismiss = { host.dismissAllowingStateLoss() }
        val scope = rememberCoroutineScope()
        var query by rememberSaveable { mutableStateOf("") }
        var showDelayPicker by remember { mutableStateOf(false) }
        var picking by remember { mutableStateOf(false) }

        val sources: List<BookSourcePart> by remember(query) {
            val flow = if (query.isBlank()) {
                appDb.bookSourceDao.flowEnabled()
            } else {
                appDb.bookSourceDao.flowSearchEnabled(query)
            }
            flow.flowOn(IO).catch {
                AppLog.put("书源选择界面获取书源数据失败\n${it.localizedMessage}", it)
                emit(emptyList())
            }
        }.collectAsStateWithLifecycle(emptyList())

        if (showDelayPicker) {
            NumberPickerDialog(
                title = stringResource(R.string.change_source_delay),
                value = AppConfig.batchChangeSourceDelay,
                minValue = DelayMin,
                maxValue = DelayMax,
                onConfirm = {
                    AppConfig.batchChangeSourceDelay = it
                    showDelayPicker = false
                },
                onDismissRequest = { showDelayPicker = false },
            )
        }

        FragmentDialogSurface(
            onDismiss = dismiss,
            widthFraction = DialogWidthFraction,
            heightFraction = DialogHeightFraction,
            maxWidth = DialogMaxWidth,
            title = stringResource(R.string.check_source_select_book_source),
            titleActions = {
                IconButton(onClick = { showDelayPicker = true }) {
                    Icon(imageVector = Icons.Outlined.Timer, contentDescription = stringResource(R.string.change_source_delay))
                }
            },
        ) {
            OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(), leadingIcon = {
                Icon(imageVector = Icons.Outlined.Search, contentDescription = null)
            }, placeholder = { Text(text = stringResource(R.string.search_book_source)) })
            Spacer(modifier = Modifier.height(AppSpacing.sm))
            if (sources.isEmpty()) {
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
                LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    items(sources, key = { it.bookSourceUrl }) { part ->
                        ListItem(
                            headlineContent = {
                                Text(
                                    text = part.getDisPlayNameGroup(),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(
                                interactionSource = null,
                                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                                onClick = {
                                    if (!picking) {
                                        picking = true
                                        scope.launch {
                                            val source = withContext(IO) { part.getBookSource() }
                                            if (source != null) {
                                                host.callback?.sourceOnClick(source)
                                                host.dismissAllowingStateLoss()
                                            } else {
                                                picking = false
                                            }
                                        }
                                    }
                                }
                            ),
                        )
                        HorizontalDivider(modifier = Modifier.padding(start = AppSpacing.lg))
                    }
                }
            }
        }
    }

    interface Callback {
        fun sourceOnClick(source: BookSource)
    }
}
