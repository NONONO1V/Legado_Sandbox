package io.legado.app.ui.config.backup

import android.os.Bundle
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.help.storage.BackupInfoHelper
import io.legado.app.help.storage.RestorePolicy
import io.legado.app.help.storage.ValidationResult
import io.legado.app.help.storage.ValidationState
import io.legado.app.ui.config.ValidationErrorDetailDialog
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.pageSuccessColor
import io.legado.app.ui.theme.pageWarningColor
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.widget.components.dialog.MultiSelectDialogContent
import io.legado.app.ui.widget.components.dialog.MultiSelectGroup
import io.legado.app.ui.widget.components.dialog.MultiSelectItem
import io.legado.app.utils.toastOnUi
import splitties.init.appCtx
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.QuestionMark
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.FilledTonalButton
import androidx.compose.foundation.layout.width

/**
 * 恢复文件选择器 DialogFragment。
 *
 * 复用通用多选弹窗 [MultiSelectDialogContent] 渲染文件列表 + 验证状态，
 * 所有业务逻辑委托给 [RestoreFileSelectorViewModel]。
 * 生命周期由系统管理，配置变更时自动重建。
 *
 * 需要在 arguments 中传入：
 * - "backupPath": String — 已解压的备份目录路径
 */
class RestoreFileSelectorDialogFragment : BaseComposeDialogFragment() {

    private val viewModel by viewModels<RestoreFileSelectorViewModel>()

    // 基类的 onFragmentCreated 是 final（Compose 弹窗不该再碰 View 层），
    // 参数校验与 loadFiles 改挂在 onViewCreated：与旧版 onFragmentCreated 的触发时机相同，
    // 都是在 BaseDialogFragment.onViewCreated 完成窗口底色/事件订阅之后。
    override fun onViewCreated(view: android.view.View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val backupPath = arguments?.getString(ARG_BACKUP_PATH)
        if (backupPath.isNullOrEmpty()) {
            dismiss()
            return
        }
        viewModel.loadFiles(backupPath, arguments?.getString(ARG_POLICY))
    }

    override fun onStart() {
        super.onStart()
        setupFragmentDialogWindow()
    }

    @Composable
    override fun ComposeDialogContent() {
        val backupPath = remember { arguments?.getString(ARG_BACKUP_PATH) ?: "" }
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()

        // 恢复中不让返回键关窗：拆壳前由内层 Dialog 的 dismissOnBackPress=false 兜住，
        // 现在窗口就是 Fragment 自己，得在窗口层动态切 setCancelable。
        LaunchedEffect(uiState.isRestoring) {
            dialog?.setCancelable(!uiState.isRestoring)
        }

        // 收集一次性事件
        LaunchedEffect(Unit) {
            viewModel.events.collect { event ->
                when (event) {
                    is RestoreFileSelectorEvent.Toast -> appCtx.toastOnUi(event.message)
                    RestoreFileSelectorEvent.Dismiss -> dismiss()
                }
            }
        }

        // 文件列表为空时不显示
        if (uiState.files.isEmpty() && !uiState.isRestoring) {
            return
        }

        // 恢复进行中，显示进度对话框
        if (uiState.isRestoring) {
            RestoreProgressDialog(
                progress = uiState.restoreProgress,
                onCancel = { dismiss() },
            )
            return
        }

        // 备份文件平铺为单个空名分组，复用多选弹窗样式但不渲染分组头
        val groups = remember(uiState.files) {
            listOf(
                MultiSelectGroup(
                    name = "",
                    items = uiState.files.map { file ->
                        MultiSelectItem(
                            key = file.fileName,
                            title = file.displayName,
                            size = BackupInfoHelper.formatSize(file.size),
                            rawSize = file.size,
                            group = "",
                        )
                    },
                ),
            )
        }

        MultiSelectDialogContent(
            title = uiState.manifestSummary ?: stringResource(R.string.fvd_title),
            groups = groups,
            selectedKeys = uiState.selectedKeys,
            totalSizeCalculator = viewModel::formatTotalSize,
            onSelectionChange = viewModel::onSelectionChange,
            onDismiss = { dismiss() },
            onSelectAll = viewModel::selectAll,
            onDeselectAll = viewModel::deselectAll,
            headerAction = {
                FilledTonalButton(
                    onClick = { viewModel.validateFiles(backupPath) },
                ) {
                    Icon(imageVector = Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                    Text(text = stringResource(R.string.fvd_detect_format), maxLines = 1)
                }
            },
            itemTrailing = { item ->
                ValidationStatusTrailing(
                    result = uiState.validationResults[item.key],
                    onInfoClick = { viewModel.showValidationDetail(item.key) },
                )
            },
            onConfirm = { viewModel.restoreSelected(backupPath) },
        )

        uiState.detailResult?.let { result ->
            ValidationErrorDetailDialog(
                result = result,
                onDismiss = { viewModel.hideValidationDetail() },
            )
        }
    }

    companion object {
        private const val ARG_BACKUP_PATH = "backupPath"
        private const val ARG_POLICY = "policy"

        fun newInstance(
            backupPath: String,
            policy: RestorePolicy = RestorePolicy.Merge,
        ): RestoreFileSelectorDialogFragment = RestoreFileSelectorDialogFragment().apply {
            arguments = Bundle().apply {
                putString(ARG_BACKUP_PATH, backupPath)
                putString(ARG_POLICY, policy.key)
            }
        }
    }
}

/**
 * 行尾验证状态图标。
 *
 * VALID 显示对勾，WARNING/ERROR 额外提供查看详情入口，VALIDATING 显示等待动画。
 */
@Composable
private fun ValidationStatusTrailing(
    result: ValidationResult?,
    onInfoClick: () -> Unit,
) {
    when (result?.state) {
        ValidationState.VALID -> Icon(imageVector = Icons.Outlined.CheckCircle, contentDescription = stringResource(R.string.fvd_valid), modifier = Modifier.size(24.dp), tint = pageSuccessColor())

        ValidationState.WARNING -> {
            IconButton(onClick = onInfoClick, modifier = Modifier.size(32.dp)) {
                Icon(imageVector = Icons.Outlined.QuestionMark, contentDescription = stringResource(R.string.fvd_view_details), modifier = Modifier.size(20.dp), tint = pageWarningColor())
            }
            Icon(imageVector = Icons.Outlined.Warning, contentDescription = stringResource(R.string.fvd_warning), modifier = Modifier.size(24.dp), tint = pageWarningColor())
        }

        ValidationState.ERROR -> {
            IconButton(onClick = onInfoClick, modifier = Modifier.size(32.dp)) {
                Icon(imageVector = Icons.Outlined.QuestionMark, contentDescription = stringResource(R.string.fvd_view_details), modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.error)
            }
            Icon(imageVector = Icons.Outlined.Cancel, contentDescription = stringResource(R.string.fvd_invalid), modifier = Modifier.size(24.dp), tint = MaterialTheme.colorScheme.error)
        }

        ValidationState.VALIDATING -> Icon(imageVector = Icons.Outlined.HourglassEmpty, contentDescription = stringResource(R.string.fvd_validating), modifier = Modifier.size(24.dp), tint = MaterialTheme.colorScheme.secondaryContainer)

        else -> {}
    }
}

/**
 * 恢复进度提示，简单的等待对话框。
 */
@Composable
private fun RestoreProgressDialog(
    progress: String,
    onCancel: () -> Unit,
) {
    FragmentDialogSurface(
        // 恢复中不允许点遮罩关闭；返回键由 Fragment 按 isRestoring 动态设 setCancelable
        onDismiss = {},
        dismissOnClickOutside = false,
        widthFraction = 0.9f,
        contentPadding = PaddingValues(0.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CircularProgressIndicator()
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = if (progress.isNotEmpty()) {
                    progress
                } else {
                    stringResource(R.string.fvd_restoring)
                },
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontFamily = LocalAppFonts.current.body,
                ),
            )
            Spacer(modifier = Modifier.height(12.dp))
            TextButton(onClick = onCancel) { Text(text = stringResource(R.string.cancel)) }
        }
    }
}
