@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.autoTask
import androidx.compose.material3.ExperimentalMaterial3Api

import android.os.Bundle
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.model.AutoTask
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.utils.LogUtils
import io.legado.app.utils.setLayout
import java.util.Date
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FormatClear
import androidx.compose.material3.TopAppBar

/**
 * 定时任务运行日志弹窗。
 *
 * 上游是 `BaseDialogFragment(R.layout.dialog_recycler_view)` + Toolbar + RecyclerAdapter，
 * 本地早已删除这套 View 组件（见 [io.legado.app.ui.about.AppLogDialog] 的同类改造）。
 * 这里按同一口径整页 Compose 化，不复活已删的 `FastScrollRecyclerView` / 那个布局。
 */
class AutoTaskLogDialog : BaseComposeDialogFragment() {

    override fun onStart() {
        super.onStart()
        setLayout(0.9f, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    @Composable
    override fun ComposeDialogContent() {
        val taskId = arguments?.getString("taskId").orEmpty()
        val taskName = arguments?.getString("taskName").orEmpty()
        AutoTaskLogContent(
            title = taskName.ifBlank { stringResource(R.string.log) },
            taskId = taskId,
            onDismiss = { dismissAllowingStateLoss() },
        )
    }
}

@Composable
private fun AutoTaskLogContent(
    title: String,
    taskId: String,
    onDismiss: () -> Unit,
) {
    val fonts = LocalAppFonts.current
    val task = remember(taskId) { AutoTask.getRules().firstOrNull { it.id == taskId } }
    var message by remember(taskId) {
        mutableStateOf(
            task?.lastLog ?: task?.lastError ?: task?.lastResult
                ?: "",
        )
    }
    var lastRunAt by remember(taskId) { mutableStateOf(task?.lastRunAt ?: 0L) }
    val notRunText = stringResource(R.string.auto_task_not_run)
    if (message.isEmpty()) message = notRunText

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TopAppBar(
                title = { Text(text = title, style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.close))
                        }
                    },
                actions = {
                        IconButton(onClick = {
                            AutoTask.update(taskId) {
                                it.copy(lastLog = null, lastError = null, lastResult = null)
                            }
                            message = notRunText
                            lastRunAt = 0L
                        }) {
                            Icon(imageVector = Icons.Outlined.FormatClear, contentDescription = stringResource(R.string.clear))
                        }
                    },
            )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
        ) {
            Text(
                text = LogUtils.logTimeFormat.format(
                    Date(if (lastRunAt > 0L) lastRunAt else System.currentTimeMillis()),
                ),
                style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface).copy(fontFamily = fonts.mono),
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                modifier = Modifier.padding(top = AppSpacing.sm),
            )
        }
    }
}
