package io.legado.app.ui.association

import androidx.compose.material3.Button
import android.content.Intent
import android.os.Bundle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.fragment.app.viewModels
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.constant.AppLog
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.utils.toastOnUi
import splitties.init.appCtx
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert

private const val DialogWidthRatio = 0.9f
private val DialogMaxWidth = 480.dp

/**
 * 外链跳转确认（Compose）。
 *
 * 逻辑层原样保留：[OpenUrlConfirmViewModel] 的记忆选择、禁用/删除源，以及
 * [openUrl] 的 Intent 解析与失败兜底。UI 由 `dialog_open_url_confirm.xml` 的
 * Toolbar + CheckBox + 两个文字按钮换成 [FragmentDialogSurface]：标题取
 * `jump_to_another_app`、源名作副标题，底部走 标准操作按钮。
 *
 * 两处按 Compose 口径收敛：
 * - 基类把 `onFragmentCreated` 收成了 final，「已记住就静默执行」的判断挪到组合首帧的
 *   [LaunchedEffect]，不画面板、不会闪一帧；
 * - 三个硬编码中文（标题、提示、复选框）改成 EN / 简中同名资源，英文环境不再显示中文。
 */
class OpenUrlConfirmDialog() : BaseComposeDialogFragment() {

    constructor(
        uri: String,
        mimeType: String?,
        sourceOrigin: String? = null,
        sourceName: String? = null,
        sourceType: Int,
    ) : this() {
        arguments = Bundle().apply {
            putString("uri", uri)
            putString("mimeType", mimeType)
            putString("sourceOrigin", sourceOrigin)
            putString("sourceName", sourceName)
            putInt("sourceType", sourceType)
        }
    }

    private val viewModel by viewModels<OpenUrlConfirmViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let { viewModel.initData(it) }
    }

    override fun onStart() {
        super.onStart()
        setupFragmentDialogWindow()
    }

    override fun onDestroy() {
        super.onDestroy()
        activity?.finish()
    }

    @Composable
    override fun ComposeDialogContent() {
        // 记住过选择（或参数为空）时不再画面板，直接在组合完成后执行并关闭。
        val remembered = remember {
            if (viewModel.uri.isBlank()) "deny" else viewModel.getRememberedAction()
        }
        if (remembered != null) {
            LaunchedEffect(Unit) {
                if (remembered == "allow") this@OpenUrlConfirmDialog.openUrl()
                this@OpenUrlConfirmDialog.dismissAllowingStateLoss()
            }
            return
        }

        var rememberChoice by rememberSaveable { mutableStateOf(false) }
        val dismiss = { dismissAllowingStateLoss() }

        FragmentDialogSurface(
            onDismiss = dismiss,
            widthFraction = DialogWidthRatio,
            maxWidth = DialogMaxWidth,
            title = stringResource(R.string.jump_to_another_app),
            subtitle = viewModel.sourceName.takeIf { it.isNotBlank() },
            titleActions = {
                SourceManageMenu(
                    sourceName = this@OpenUrlConfirmDialog.viewModel.sourceName,
                    onDisable = { this@OpenUrlConfirmDialog.viewModel.disableSource(dismiss) },
                    onDelete = { this@OpenUrlConfirmDialog.viewModel.deleteSource(dismiss) },
                )
            },
            buttons = {
                                TextButton(onClick = {
                        if (rememberChoice) {
                            this@OpenUrlConfirmDialog.viewModel.rememberChoice(false)
                        }
                        dismiss()
                    }) {
                    Text(text = stringResource(R.string.cancel))
                }
                Spacer(modifier = Modifier.width(AppSpacing.sm))
                Button(onClick = {
                        if (rememberChoice) {
                            this@OpenUrlConfirmDialog.viewModel.rememberChoice(true)
                        }
                        this@OpenUrlConfirmDialog.openUrl()
                        dismiss()
                    }) {
                    Text(text = stringResource(R.string.confirm))
                }
            },
        ) {
            Text(
                text = stringResource(R.string.open_url_confirm_message),
                style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(AppSpacing.md))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { rememberChoice = !rememberChoice },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = rememberChoice, onCheckedChange = { rememberChoice = it })
                Spacer(modifier = Modifier.width(AppSpacing.sm))
                Text(
                    text = stringResource(R.string.remember_choice),
                    style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                )
            }
        }
    }

    private fun openUrl() {
        try {
            val uri = viewModel.uri.toUri()
            val mimeType = viewModel.mimeType
            val targetIntent = Intent(Intent.ACTION_VIEW).apply {
                if (!mimeType.isNullOrBlank()) {
                    setDataAndType(uri, mimeType)
                } else {
                    data = uri
                }
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }

            if (targetIntent.resolveActivity(appCtx.packageManager) != null) {
                startActivity(targetIntent)
            } else {
                toastOnUi(R.string.can_not_open)
            }
        } catch (e: Exception) {
            AppLog.put("打开链接失败", e, true, dialogName = "打开链接确认")
        }
    }
}

/**
 * 「禁用源 / 删除源」溢出菜单，跳转确认与验证码两个弹窗共用。
 *
 * 旧版是各自 Toolbar 的 `menu/open_url_confirm.xml` / `menu/verification_code.xml`，
 * 菜单项与删除二次确认完全一致。删除确认改成声明式 确认弹窗，标题与文案
 * 仍取 `draw` / `sure_del`，`destructive` 让确认按钮走危险色。
 */
@Composable
internal fun SourceManageMenu(
    sourceName: String,
    onDisable: () -> Unit,
    onDelete: () -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(onClick = onDisable, text = { Text(text = stringResource(R.string.disable_source)) })
            DropdownMenuItem(onClick = { confirmDelete = true }, text = { Text(text = stringResource(R.string.delete_source)) })
        }
    }

    if (confirmDelete) {
                AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(text = stringResource(R.string.draw)) },
            text = { Text(text = stringResource(R.string.sure_del) + "\n" + sourceName) },
            confirmButton = {
                TextButton(
                    onClick = {
                            confirmDelete = false
                            onDelete()
                            },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Text(text = stringResource(R.string.confirm))
                }
            },
        )
    }
}
