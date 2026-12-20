package io.legado.app.ui.autoTask

import androidx.compose.material3.Button

import android.os.Bundle
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.constant.PreferKey
import io.legado.app.help.DirectLinkUpload
import io.legado.app.model.AutoTaskRule
import io.legado.app.service.AutoTaskService
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.utils.ACache
import io.legado.app.utils.CronSchedule
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.isAbsUrl
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.sendToClip
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.splitNotBlank
import io.legado.app.utils.toastOnUi
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton

/**
 * 定时任务列表页宿主。
 *
 * 上游是 `VMBaseActivity` + `ActivityAutoTaskBinding` + `AutoTaskAdapter` +
 * `SelectActionBar` + `DragSelectTouchHelper` + `ItemTouchCallback`，这些 View 组件本地
 * 都已删除。UI 全在 [AutoTaskScreen]，这里只留数据来源与必须 Activity 出面的事
 * （文件导入导出、ActivityResult、服务开关、各种对话框）。
 *
 * [AutoTaskViewModel] 的 API 与实体契约都不变。
 */
class AutoTaskActivity : BaseComposeActivity() {

    private val viewModel by viewModels<AutoTaskViewModel>()
    private val importRecordKey = "autoTaskRecordKey"

    /** 按 id 留一份实体：列表行的 equals 与数据库操作都靠它。 */
    private val entityMap = hashMapOf<String, AutoTaskRule>()

    private var deleteConfirm by mutableStateOf<AutoTaskRule?>(null)
    private var batchCron by mutableStateOf(false)
    private var importOnline by mutableStateOf(false)

    private val importDoc = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            showDialogFragment(ImportAutoTaskDialog(uri.toString()))
        }
    }
    private val exportResult = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            val url = uri.toString()
            val summary = if (url.isAbsUrl()) DirectLinkUpload.getSummary() else null
            toastOnUi(R.string.export_success)
            sendToClip(url)
            summary?.let { toastOnUi(it) }
        }
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        supportFragmentManager.setFragmentResultListener(
            ImportAutoTaskDialog.RESULT_KEY,
            this,
        ) { _, _ -> viewModel.refresh() }
        viewModel.refresh()
    }

    override fun onResume() {
        super.onResume()
        viewModel.refresh()
    }

    @Composable
    override fun ComposeContent() {
        val tasks by viewModel.rulesFlow.collectAsStateWithLifecycle()
        var query by rememberSaveable { mutableStateOf("") }
        var selectedIds by rememberSaveable(
            stateSaver = listSaver<Set<String>, String>(
                save = { it.toList() },
                restore = { it.toSet() },
            ),
        ) { mutableStateOf(emptySet<String>()) }
        var serviceEnabled by remember { mutableStateOf(getPrefBoolean(PreferKey.autoTaskService)) }

        // 实体按 id 缓存，写库操作取这里的最新实体（避免用旧快照覆盖）
        remember(tasks) {
            entityMap.clear()
            tasks.forEach { entityMap[it.id] = it }
        }

        val visibleTasks = remember(tasks, query) {
            val key = query.trim()
            if (key.isEmpty()) {
                tasks
            } else {
                tasks.filter { it.name.contains(key, ignoreCase = true) }
            }
        }

        AutoTaskScreen(
            tasks = visibleTasks,
            query = query,
            onQueryChange = { query = it },
            selectedIds = selectedIds,
            onSelectionChange = { selectedIds = it },
            serviceEnabled = serviceEnabled,
            onToggleService = {
                val enable = !serviceEnabled
                serviceEnabled = enable
                putPrefBoolean(PreferKey.autoTaskService, enable)
                if (enable) AutoTaskService.start(this) else AutoTaskService.stop(this)
            },
            onAdd = { startActivity(AutoTaskEditActivity.startIntent(this)) },
            onImportLocal = {
                importDoc.launch {
                    mode = HandleFileContract.FILE
                    allowExtensions = arrayOf("txt", "json")
                }
            },
            onImportOnline = { importOnline = true },
            onShowLog = { showDialogFragment<AppLogDialog>() },
            onEdit = { task -> startActivity(AutoTaskEditActivity.startIntent(this, task.id)) },
            onDelete = { task -> deleteConfirm = task },
            onToggleEnable = { task, enabled ->
                viewModel.save(task.copy(enable = enabled))
            },
            onShowTaskLog = { task ->
                showDialogFragment(
                    AutoTaskLogDialog().apply {
                        arguments = android.os.Bundle().apply {
                            putString("taskId", task.id)
                            putString("taskName", task.name)
                        }
                    },
                )
            },
            onReorder = { reordered ->
                // 用实体 map 还原，避免行模型缺字段导致写库丢数据
                viewModel.saveOrder(reordered.mapNotNull { entityMap[it.id] })
            },
            onDeleteSelection = {
                val ids = selectedIds.toList()
                if (ids.isNotEmpty()) {
                    viewModel.delete(ids)
                    selectedIds = emptySet()
                }
            },
            onEnableSelection = {
                viewModel.updateEnabled(selectedIds.toList(), true)
                selectedIds = emptySet()
            },
            onDisableSelection = {
                viewModel.updateEnabled(selectedIds.toList(), false)
                selectedIds = emptySet()
            },
            onExportSelection = {
                viewModel.exportSelection(selectedIds.toList()) { file ->
                    exportResult.launch {
                        mode = HandleFileContract.EXPORT
                        fileData = HandleFileContract.FileData(
                            "autoTaskSelection.json",
                            file,
                            "application/json",
                        )
                    }
                }
            },
            onBatchCron = { batchCron = true },
            onBack = { finish() },
        )

        deleteConfirm?.let { task ->
            AlertDialog(
                onDismissRequest = { deleteConfirm = null },
                title = { Text(text = stringResource(R.string.draw)) },
                text = { Text(text = stringResource(R.string.auto_task_delete) + "\n" + task.name) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            viewModel.delete(task)
                            deleteConfirm = null
                        },
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                    ) {
                        Text(text = stringResource(R.string.yes))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { deleteConfirm = null }) {
                        Text(text = stringResource(R.string.no))
                    }
                },
            )
        }
        if (batchCron) {
            BatchCronDialog(
                onDismiss = { batchCron = false },
                onConfirm = { cron ->
                    viewModel.updateCron(selectedIds.toList(), cron)
                    batchCron = false
                },
            )
        }
        if (importOnline) {
            ImportOnlineDialog(
                onDismiss = { importOnline = false },
                onConfirm = { url ->
                    showDialogFragment(ImportAutoTaskDialog(url))
                    importOnline = false
                },
            )
        }
    }

    @Composable
    private fun BatchCronDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
        var cron by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = onDismiss,
            title = {
                Text(text = stringResource(R.string.auto_task_batch_cron), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
            },
            text = {
                OutlinedTextField(value = cron, onValueChange = { cron = it }, modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.md), singleLine = true, placeholder = { Text(text = stringResource(R.string.auto_task_cron)) })
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(text = stringResource(R.string.cancel))
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (CronSchedule.parse(cron.trim()) != null) {
                            onConfirm(cron.trim())
                        } else {
                            toastOnUi(R.string.auto_task_cron_invalid)
                        }
                    },
                ) {
                    Text(text = stringResource(R.string.sure))
                }
            },
        )
    }

    @Composable
    private fun ImportOnlineDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
        val aCache = remember { ACache.get(cacheDir = false) }
        val cacheUrls = remember {
            aCache.getAsString(importRecordKey)
                ?.splitNotBlank(",")
                ?.toMutableList() ?: mutableListOf()
        }
        var url by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = onDismiss,
            title = {
                Text(text = stringResource(R.string.import_on_line), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
            },
            text = {
                Column(modifier = Modifier.padding(horizontal = AppSpacing.md)) {
                    OutlinedTextField(value = url, onValueChange = { url = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text(text = "url") })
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
                        val text = url.trim()
                        if (text.isAbsUrl()) {
                            if (!cacheUrls.contains(text)) {
                                cacheUrls.add(0, text)
                                aCache.put(importRecordKey, cacheUrls.joinToString(","))
                            }
                            onConfirm(text)
                        } else {
                            toastOnUi(R.string.wrong_format)
                        }
                    },
                ) {
                    Text(text = stringResource(R.string.sure))
                }
            },
        )
    }
}
