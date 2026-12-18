package io.legado.app.ui.book.import.remote

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import android.content.DialogInterface
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.viewModels
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.constant.AppConst.DEFAULT_WEBDAV_ID
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.Server
import io.legado.app.help.config.AppConfig
import androidx.compose.material3.ripple
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.utils.showDialogFragment
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.RadioButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.draw.clip

private const val DialogWidthRatio = 0.9f
private const val DialogHeightRatio = 0.8f
private val DialogMaxWidth = 560.dp

/**
 * 远程服务器列表与选择（Compose）。
 *
 * 原来是 `BaseDialogFragment(dialog_recycler_view.xml)` + `RecyclerAdapter` +
 * Toolbar 菜单 + footer 三个文字按钮。UI 换成 [FragmentDialogSurface] + `LazyColumn`，
 * 逻辑层原样保留：[appDb] 的服务器 Flow、单选写入 [AppConfig.remoteServerId]、左下
 * 「默认」写入 [DEFAULT_WEBDAV_ID]、新增/编辑走 [ServerConfigDialog]、删除二次确认，
 * 关闭时回调 `Callback.onDialogDismiss("serversDialog")` 让宿主刷新远程书籍列表。
 *
 * 按 Compose 原生写法做了两处收敛：顶栏新增图标改为标题栏操作槽；单选从
 * `ThemeRadioButton` 改为单选按钮，整行可点选中（旧版仅圆钮可点）。
 * footer 仍是「默认 / 取消 / 确定」三个动作，故按钮行手写 `Spacer.weight` 把
 * 「默认」推到左侧，取消与确定仍走 标准操作按钮。
 */
class ServersDialog() : BaseComposeDialogFragment() {

    private val viewModel by viewModels<ServersViewModel>()

    private val callback: Callback? get() = activity as? Callback

    override fun onStart() {
        super.onStart()
        setupFragmentDialogWindow()
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        callback?.onDialogDismiss("serversDialog")
    }

    @Composable
    override fun ComposeDialogContent() {
        var servers by remember { mutableStateOf(emptyList<Server>()) }
        var selectedId by remember { mutableStateOf(AppConfig.remoteServerId) }
        var pendingDelete by remember { mutableStateOf<Server?>(null) }

        LaunchedEffect(Unit) {
            appDb.serverDao.observeAll().catch {
                AppLog.put("服务器配置界面获取数据失败\n${it.localizedMessage}", it)
            }.flowOn(IO).conflate().collect {
                servers = it
            }
        }

        FragmentDialogSurface(
            onDismiss = { this@ServersDialog.dismissAllowingStateLoss() },
            widthFraction = DialogWidthRatio,
            heightFraction = DialogHeightRatio,
            maxWidth = DialogMaxWidth,
            title = stringResource(R.string.server_config),
            titleActions = {
                IconButton(onClick = {
                        this@ServersDialog.showDialogFragment(ServerConfigDialog())
                    }) {
                    Icon(imageVector = Icons.Outlined.Add, contentDescription = stringResource(R.string.create))
                }
            },
            buttons = {
                TextButton(onClick = {
                        AppConfig.remoteServerId = DEFAULT_WEBDAV_ID
                        this@ServersDialog.dismissAllowingStateLoss()
                    }) { Text(text = stringResource(R.string.text_default)) }
                Spacer(modifier = Modifier.weight(1f))
                                TextButton(onClick = { this@ServersDialog.dismissAllowingStateLoss() }) {
                    Text(text = stringResource(R.string.cancel))
                }
                Spacer(modifier = Modifier.width(AppSpacing.sm))
                Button(onClick = {
                        AppConfig.remoteServerId = selectedId
                        this@ServersDialog.dismissAllowingStateLoss()
                    }) {
                    Text(text = stringResource(R.string.confirm))
                }
            },
        ) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (servers.isEmpty()) {
                    run {
                        val emptyModifier: Modifier = Modifier.fillMaxSize()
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
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        itemsIndexed(servers, key = { _, server -> server.id }) { _, server ->
                            ServerRow(
                                name = server.name,
                                selected = server.id == selectedId,
                                onSelect = { selectedId = server.id },
                                onEdit = {
                                    this@ServersDialog.showDialogFragment(
                                        ServerConfigDialog(server.id),
                                    )
                                },
                                onDelete = { pendingDelete = server },
                            )
                        }
                    }
                }
            }
        }

        pendingDelete?.let { server ->
                        AlertDialog(
                onDismissRequest = { pendingDelete = null },
                title = { Text(text = stringResource(R.string.draw)) },
                text = { Text(text = stringResource(R.string.sure_del)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                                this@ServersDialog.viewModel.delete(server)
                                pendingDelete = null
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

    interface Callback {

        fun onDialogDismiss(tag: String)

    }
}

/** 一行服务器：单选 + 名称 + 编辑 / 删除；整行可点选中 */
@Composable
private fun ServerRow(
    name: String,
    selected: Boolean,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 0.dp, vertical = AppSpacing.xs)
        .clip(MaterialTheme.shapes.small)
        .background(MaterialTheme.colorScheme.surfaceContainerLow)
        .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm)
            .clickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = onSelect,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onSelect)
        Spacer(modifier = Modifier.width(AppSpacing.sm))
        Text(
            text = name,
            style = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = LocalAppFonts.current.body,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onEdit) {
            Icon(imageVector = Icons.Outlined.Edit, contentDescription = stringResource(R.string.edit))
        }
        IconButton(onClick = onDelete) {
            Icon(imageVector = Icons.Outlined.Delete, contentDescription = stringResource(R.string.delete))
        }
    }
}
