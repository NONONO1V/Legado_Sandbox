package io.legado.app.ui.book.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import io.legado.app.ui.theme.pageWarningColor
import io.legado.app.ui.theme.pageSuccessColor
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.data.appDb
import io.legado.app.model.webBook.SourceSearchRecord
import androidx.compose.material3.ripple
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.book.source.edit.BookSourceEditLauncher
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.unit.dp

/**
 * 各书源的搜索状态清单（等待 / 运行中 / 成功 / 空结果 / 失败 + 耗时 + 报错详情）。
 *
 * 旧版是 `BottomSheetDialogFragment` + 两个布局 + `RecyclerView.Adapter`，还自己补了
 * 墨水屏灰阶与 BottomSheet 底色——因为不走 [BaseComposeDialogFragment] 那套统一窗口处理。
 * 现在收口到 [FragmentDialogSurface] 的 `bottomAligned` 形态：直接画在全屏透明窗口里，
 * 不再套底部面板（会多一层窗口与遮罩），灰阶/底色/遮罩全部由基类与面板接管。
 * 代价是失去 BottomSheet 的下拉收起手势与收起动画，关闭走点遮罩 / 返回键；本弹窗没有
 * 依赖 Behavior 拖拽参数或书源 JS `upConfig` 的对外契约，形态可以收敛。
 *
 * 书源状态记录来自宿主 ViewModel 的 `uiState.records`（第 49 批起五份 LiveData 合成一份
 * `StateFlow`，弹窗与页面共用同一份数据，不再单独观察 LiveData）。点击书源名仍先查库再跳
 * [BookSourceEditLauncher]，`sourceUrl` extra 的名字不变。
 *
 * 旧版那些硬编码中文状态文案与 `R.color.md_*` 状态色分别换成两套 strings 与
 * M3 语义色档；失败用 `destructiveText`（不是按钮底色 `destructive`）。
 */
class SearchSourceStatusDialog : BaseComposeDialogFragment() {

    private val viewModel: SearchViewModel by activityViewModels()

    override fun onStart() {
        super.onStart()
        setupFragmentDialogWindow()
    }

    @Composable
    override fun ComposeDialogContent() {
        val host = this@SearchSourceStatusDialog
        val dismiss = { host.dismissAllowingStateLoss() }
        val state by host.viewModel.uiState.collectAsStateWithLifecycle()
        val sorted = remember(state.records) { state.records.sortedByDescending { it.duration } }

        FragmentDialogSurface(
            onDismiss = dismiss,
            bottomAligned = true,
            heightFraction = SheetHeightFraction,
            title = stringResource(R.string.search_source_status_title),
        ) {
            if (sorted.isEmpty()) {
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
                // 列表必须吃确定高度：贴底面板靠 heightFraction 撑开，
                // 直接在 ColumnScope 里放无限高 LazyColumn 会在测量阶段拿不到边界。
                LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    itemsIndexed(sorted, key = { index, _ -> index }) { index, record ->
                        if (index > 0) {
                            HorizontalDivider(modifier = Modifier.padding(start = AppSpacing.lg))
                        }
                        StatusRow(
                            record = record,
                            onOpenSource = { host.openBookSourceEdit(record.sourceUrl) },
                        )
                    }
                }
            }
        }
    }

    /** 书源名点击：书源可能已被删除，先查库再决定跳转还是提示。 */
    private fun openBookSourceEdit(sourceUrl: String) {
        val context = context ?: return
        lifecycleScope.launch {
            val exists = withContext(Dispatchers.IO) {
                appDb.bookSourceDao.getBookSource(sourceUrl) != null
            }
            if (exists) {
                BookSourceEditLauncher.open(context, sourceUrl)
            } else {
                requireContext().toastOnUi(getString(R.string.search_source_deleted))
            }
        }
    }
}

/** 一行状态：书源名（可点）+ 状态文字 + 耗时；失败且带报错时另起一行显示详情。 */
@Composable
private fun StatusRow(
    record: SourceSearchRecord,
    onOpenSource: () -> Unit,
) {
    val fonts = LocalAppFonts.current
    val status = record.status
    val slow = record.duration > SlowThresholdMs
    val statusText = stringResource(
        when (status) {
            SourceSearchRecord.Status.PENDING -> R.string.search_status_pending
            SourceSearchRecord.Status.RUNNING -> if (slow) {
                R.string.search_status_running_slow
            } else {
                R.string.module_status_running
            }
            SourceSearchRecord.Status.SUCCESS -> R.string.success
            SourceSearchRecord.Status.EMPTY -> R.string.search_status_empty
            SourceSearchRecord.Status.FAILED -> R.string.search_status_failed
        },
    )
    val statusColor = when (status) {
        SourceSearchRecord.Status.PENDING -> MaterialTheme.colorScheme.onSurfaceVariant
        SourceSearchRecord.Status.RUNNING -> if (slow) pageWarningColor() else pageSuccessColor()
        SourceSearchRecord.Status.SUCCESS -> pageSuccessColor()
        SourceSearchRecord.Status.EMPTY -> MaterialTheme.colorScheme.onSurfaceVariant
        SourceSearchRecord.Status.FAILED -> MaterialTheme.colorScheme.error
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = record.sourceName,
                style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(
                        interactionSource = null,
                        indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                        onClick = onOpenSource,
                    )
                    .padding(horizontal = AppSpacing.xs),
            )
            Spacer(modifier = Modifier.width(AppSpacing.sm))
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = statusColor,
                    fontFamily = fonts.body,
                ),
            )
            Spacer(modifier = Modifier.width(AppSpacing.sm))
            Text(
                text = stringResource(
                    R.string.search_duration_seconds,
                    (record.duration / 1000).toInt(),
                ),
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = fonts.mono,
                ),
            )
        }
        if (status == SourceSearchRecord.Status.FAILED && !record.errorMsg.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(AppSpacing.xxs))
            Text(
                text = record.errorMsg.orEmpty(),
                style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant).copy(color = MaterialTheme.colorScheme.error),
            )
        }
    }
}

private const val SheetHeightFraction = 0.6f
private const val SlowThresholdMs = 10_000L
