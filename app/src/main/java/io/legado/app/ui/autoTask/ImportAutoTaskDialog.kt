package io.legado.app.ui.autoTask

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import android.content.DialogInterface
import android.os.Bundle
import android.view.ViewGroup
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.core.os.bundleOf
import androidx.fragment.app.viewModels
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.model.AutoTaskRule
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.widget.dialog.CodeDialog
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.setLayout
import io.legado.app.utils.showDialogFragment
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.Checkbox
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Surface

/**
 * 定时任务导入弹窗。
 *
 * 上游是 `BaseDialogFragment(dialog_recycler_view)` + `RecyclerAdapter(ItemSourceImportBinding)`，
 * 这两个 View 依赖本地都已删除（那个通用布局与 `FastScrollRecyclerView` 一并清理）。这里整页
 * Compose 化：面板 + [LazyColumn] + 复选框，[ImportAutoTaskViewModel]
 * 的数据与解析链路原样复用。
 *
 * 构造形式与 [RESULT_KEY] 保持不变：三个调用点（本地文件 / 在线 URL / 二维码）都按
 * `ImportAutoTaskDialog(source, finishOnDismiss)` 起 Fragment，导入完成后回传
 * `setFragmentResult(RESULT_KEY, …)` 让列表页刷新。
 */
class ImportAutoTaskDialog() : BaseComposeDialogFragment(), CodeDialog.Callback {

    constructor(source: String, finishOnDismiss: Boolean = false) : this() {
        arguments = Bundle().apply {
            putString("source", source)
            putBoolean("finishOnDismiss", finishOnDismiss)
        }
    }

    companion object {
        const val RESULT_KEY = "auto_task_imported"
    }

    private val viewModel by viewModels<ImportAutoTaskViewModel>()

    /** ViewModel 内部用 ArrayList，改状态后自加计数触发 Compose 重取。 */
    private var revision by mutableIntStateOf(0)
    private var importing by mutableStateOf(false)

    override fun onStart() {
        super.onStart()
        clearWindowBackdrop()
        setLayout(ViewGroup.LayoutParams.MATCH_PARENT, 0.85f)
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        if (arguments?.getBoolean("finishOnDismiss") == true) {
            activity?.finish()
        }
    }

    @Composable
    override fun ComposeDialogContent() {

        val lifecycleOwner = LocalLifecycleOwner.current
        // 项目没引 runtime-livedata，LiveData 用 Observer 桥成 Compose 状态
        var error by remember { mutableStateOf<String?>(null) }
        var success by remember { mutableStateOf<Int?>(null) }

        DisposableEffect(viewModel, lifecycleOwner) {
            val errorObserver = Observer<String> { error = it }
            val successObserver = Observer<Int> { success = it }
            viewModel.errorLiveData.observe(lifecycleOwner, errorObserver)
            viewModel.successLiveData.observe(lifecycleOwner, successObserver)
            onDispose {
                viewModel.errorLiveData.removeObserver(errorObserver)
                viewModel.successLiveData.removeObserver(successObserver)
            }
        }
        // revision 只是重组触发器，读它的值保证状态被订阅
        val rev = revision

        val hasError = !error.isNullOrEmpty()
        // success 非 null 表示解析回来了；数量为 0 也要走「格式不对」的空态，不能一直转圈
        val parsed = success != null
        val hasResult = (success ?: 0) > 0

                Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = MaterialTheme.shapes.small,
            border = if (1.dp > 0.dp) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
        ) {
            Column(modifier = Modifier.padding(PaddingValues(AppSpacing.lg))) {

                                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.import_auto_task),
                                        style = MaterialTheme.typography.titleLarge.copy(color = MaterialTheme.colorScheme.primary),
                                        maxLines = 2,
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(AppSpacing.md))

                            when {
                                importing -> {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = AppSpacing.xxxl * 3),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        CircularProgressIndicator()
                                    }
                                }

                                hasError -> {
                                    Text(
                                        // ViewModel 给 errorLiveData 带了 "ImportError:" 前缀（旧版日志口径），展示时去掉
                                        text = error.orEmpty().removePrefix("ImportError:"),
                                        style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface).copy(color = MaterialTheme.colorScheme.error),
                                    )
                                }

                                !parsed -> {
                                    // 解析还没回来：首次解析由下面的 LaunchedEffect 触发
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = AppSpacing.xxxl * 3),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        CircularProgressIndicator()
                                    }
                                }

                                viewModel.allTasks.isEmpty() -> {
                                    run {
                                        val emptyModifier: Modifier = Modifier.fillMaxWidth()
                                        val emptyIcon: (@Composable () -> Unit)? = null
                                        val emptyTitle: String? = stringResource(R.string.wrong_format)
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
                                }

                                else -> {
                                    ImportTaskList(rev)
                                }
                            }

                            Spacer(modifier = Modifier.height(AppSpacing.md))
                            Row(modifier = Modifier.fillMaxWidth()) {
                                                TextButton(onClick = { dismissAllowingStateLoss() }) {
                                    Text(text = stringResource(R.string.cancel))
                                }
                                Spacer(modifier = Modifier.width(AppSpacing.sm))
                                Button(onClick = {
                                        importing = true
                                        viewModel.importSelect {
                                            importing = false
                                            parentFragmentManager.setFragmentResult(
                                                RESULT_KEY,
                                                bundleOf("refresh" to true),
                                            )
                                            dismissAllowingStateLoss()
                                        }
                                    }, enabled = hasResult && !importing) {
                                    Text(text = stringResource(R.string.import_str))
                                }
                            }

            }
        }

        LaunchedEffect(Unit) {
            val source = arguments?.getString("source")
            if (source.isNullOrEmpty()) {
                dismissAllowingStateLoss()
            } else {
                viewModel.importSource(source)
            }
        }
    }

    @Composable
    private fun ImportTaskList(rev: Int) {

        val fonts = LocalAppFonts.current
        // rev 参与重组：ViewModel 的 ArrayList 状态变化靠它驱动
        @Suppress("UNUSED_VARIABLE") val revisionTick = rev
        val selectAll = viewModel.isSelectAll
        val count = viewModel.selectCount
        val total = viewModel.allTasks.size
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    val target = !selectAll
                    for (i in viewModel.selectStatus.indices) {
                        viewModel.selectStatus[i] = target
                    }
                    revision++
                }
                .padding(vertical = AppSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = selectAll, onCheckedChange = {}, enabled = false)
            Spacer(modifier = Modifier.width(AppSpacing.sm))
            Text(
                text = stringResource(
                    if (selectAll) R.string.select_cancel_count else R.string.select_all_count,
                    count,
                    total,
                ),
                style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface, fontFamily = fonts.body),
            )
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = AppSpacing.xxxl * 12),
        ) {
            itemsIndexed(viewModel.allTasks) { index, task ->
                ImportTaskRow(
                    task = task,
                    checked = viewModel.selectStatus.getOrElse(index) { false },
                    stateText = importStateText(index, task),
                    onCheckedChange = { checked ->
                        if (index < viewModel.selectStatus.size) {
                            viewModel.selectStatus[index] = checked
                        }
                        revision++
                    },
                    onViewSource = {
                        showDialogFragment(
                            CodeDialog(
                                GSON.toJson(task),
                                disableEdit = false,
                                requestId = index.toString(),
                            ),
                        )
                    },
                )
            }
        }
    }

    @Composable
    private fun importStateText(index: Int, task: AutoTaskRule): String {
        val local = viewModel.checkTasks.getOrNull(index)
        return stringResource(
            when {
                local == null -> R.string.auto_task_import_new
                task != local -> R.string.auto_task_import_update
                else -> R.string.auto_task_import_existing
            },
        )
    }

    override fun onCodeSave(code: String, requestId: String?) {
        val index = requestId?.toIntOrNull() ?: return
        val task = GSON.fromJsonObject<AutoTaskRule>(code).getOrNull() ?: return
        viewModel.updateTaskAt(index, task)
        revision++
    }
}

@Composable
private fun ImportTaskRow(
    task: AutoTaskRule,
    checked: Boolean,
    stateText: String,
    onCheckedChange: (Boolean) -> Unit,
    onViewSource: () -> Unit,
) {

    val fonts = LocalAppFonts.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Spacer(modifier = Modifier.width(AppSpacing.sm))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = task.name.ifBlank { task.id },
                style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface, fontFamily = fonts.body),
                maxLines = 1,
            )
            Text(
                text = stateText,
                style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = fonts.body),
            )
        }
        IconButton(onClick = onViewSource) {
            Icon(imageVector = Icons.Outlined.Code, contentDescription = stringResource(R.string.view_code))
        }
    }
}
