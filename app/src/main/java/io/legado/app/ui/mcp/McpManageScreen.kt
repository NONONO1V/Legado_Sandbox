package io.legado.app.ui.mcp

import androidx.compose.foundation.layout.heightIn

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.config.compose.ConfigPageScaffold
import io.legado.app.ui.widget.components.ScrollArea
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Help
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults

/**
 * MCP 服务管理页的 Compose 实现。
 *
 * 全部落在本地体系里（原生 `Card` / 开关 / 输入框 / `Button` / 分隔线，
 * 文字一律 [BasicText] + 字号标度，图标一律 Lucide），不引 Material3 组件；
 * 页面骨架用 [ConfigPageScaffold]，系统栏 inset 由它统一承担，列表不再自己补导航条留白。
 *
 * 本文件只读 [McpManageUiState]、只抛 [McpManageAction]：启停服务、剪贴板、浏览器、
 * 改端口后的"先停再起"全部由 [McpManageActivity] 执行（与「我的」页的分工一致）。
 *
 * @param state 页面状态，运行态一律以服务真实状态为准
 * @param onAction 用户动作出口
 */
@Composable
fun McpManageScreen(
    state: McpManageUiState,
    onAction: (McpManageAction) -> Unit,
) {
    ConfigPageScaffold(
        title = stringResource(R.string.mcp_manage),
        onBack = { onAction(McpManageAction.Back) },
        actions = {
            IconButton(onClick = { onAction(McpManageAction.ShowHelp) }) {
                Icon(imageVector = Icons.Outlined.Help, contentDescription = stringResource(R.string.help))
            }
        },
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = AppDimens.cardSpacing,
                bottom = AppDimens.screenPadding,
                start = AppDimens.screenPadding,
                end = AppDimens.screenPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(AppDimens.cardSpacing),
        ) {
            item { McpManageServiceCard(state, onAction) }
            item { McpManageKeepAliveCard(state, onAction) }
            item { McpManagePortCard(state, onAction) }
            item { McpManageModuleCard(state, onAction) }
            item { McpManageClientConfigCard(state, onAction) }
            item { McpManageNoteCard() }
        }
    }
    McpKeepAlivePermissionDialog(state, onAction)
}

/** 服务区块：开关、真实运行状态、全部访问地址（点地址复制，右侧按钮打开浏览器） */
@Composable
private fun McpManageServiceCard(
    state: McpManageUiState,
    onAction: (McpManageAction) -> Unit,
) {

    McpManageCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                CardTitle(stringResource(R.string.mcp_service))
                CardDesc(stringResource(R.string.mcp_service_desc))
            }
            Spacer(Modifier.width(AppDimens.manageActionSpacing))
            Switch(checked = state.running, onCheckedChange = { onAction(McpManageAction.SetServiceEnabled(it)) })
        }
        Spacer(Modifier.height(AppDimens.manageRowSpacing))
        // 状态文案只跟服务真实状态走，不看偏好：偏好可能残留在进程被回收前
        Text(
            text = stringResource(
                if (state.running) R.string.mcp_status_running else R.string.mcp_status_stopped,
            ),
            style = MaterialTheme.typography.bodyMedium.copy(
                color = if (state.running) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = LocalAppFonts.current.body,
            ),
        )
        if (state.addresses.isNotEmpty()) {
            RowDivider()
            state.addresses.forEach { address ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onAction(McpManageAction.CopyAddress(address)) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = address,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontFamily = LocalAppFonts.current.mono,
                        ),
                    )
                    TextButton(onClick = { onAction(McpManageAction.OpenAddress(address)) }, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.open)) }
                }
            }
        }
    }
}

/**
 * 后台保活悬浮球区块：开关 + 权限清单。
 *
 * 权限状态每行直显"已授予/去授予"，缺必需项时整块转为错误色提示——用户不必点开系统设置
 * 才发现少哪一项。开启开关的提醒弹窗由 [McpKeepAlivePermissionDialog] 承担。
 */
@Composable
private fun McpManageKeepAliveCard(
    state: McpManageUiState,
    onAction: (McpManageAction) -> Unit,
) {

    McpManageCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                CardTitle(stringResource(R.string.mcp_keepalive_ball_title))
                CardDesc(stringResource(R.string.mcp_keepalive_ball_desc))
            }
            Spacer(Modifier.width(AppDimens.manageActionSpacing))
            Switch(checked = state.keepAliveBall, onCheckedChange = { onAction(McpManageAction.SetKeepAliveBall(it)) })
        }
        if (!state.keepAliveBall) return@McpManageCard
        RowDivider()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.mcp_keepalive_permission_title),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontFamily = LocalAppFonts.current.body,
                ),
            )
            Text(
                text = stringResource(
                    R.string.mcp_keepalive_permission_count,
                    state.grantedPermissionCount,
                    state.keepAlivePermissions.size,
                ),
                style = MaterialTheme.typography.bodySmall.copy(
                    color = if (state.missingRequiredPermissionCount > 0) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    fontFamily = LocalAppFonts.current.body,
                ),
            )
            TextButton(onClick = { onAction(McpManageAction.ShowPermissionDialog) }, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.mcp_keepalive_permission_check)) }
        }
        state.keepAlivePermissions.forEach { item ->
            PermissionRow(item = item, onGrant = {
                onAction(McpManageAction.GrantPermission(item.permission))
            })
        }
        if (state.missingRequiredPermissionCount > 0) {
            Spacer(Modifier.height(AppDimens.manageRowSpacing))
            CardDescError(stringResource(R.string.mcp_keepalive_missing_warning))
        }
    }
}

/** 单项权限行：名称（含必需/建议）+ 用途 + 状态或「去授予」 */
@Composable
private fun PermissionRow(
    item: McpManagePermission,
    onGrant: () -> Unit,
) {

    RowDivider()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(
                    R.string.mcp_permission_title_format,
                    stringResource(item.permission.titleRes),
                    stringResource(
                        if (item.required) {
                            R.string.mcp_permission_required
                        } else {
                            R.string.mcp_permission_optional
                        },
                    ),
                ),
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontFamily = LocalAppFonts.current.body,
                ),
            )
            Text(
                text = stringResource(item.permission.descRes),
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = LocalAppFonts.current.body,
                ),
            )
        }
        if (item.granted) {
            Text(
                text = stringResource(R.string.mcp_permission_granted),
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.primary,
                    fontFamily = LocalAppFonts.current.body,
                ),
            )
        } else {
            TextButton(onClick = onGrant, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.mcp_permission_grant)) }
        }
    }
}

/**
 * 开启开关后的权限清单提醒。
 *
 * 交互约定：一次列全 → 「一键授权」按清单顺序逐个申请 → 「以后再说」只关闭弹窗，
 * 不回滚开关（卡片里的清单会持续标红，随时可单独补授权）。
 */
@Composable
private fun McpKeepAlivePermissionDialog(
    state: McpManageUiState,
    onAction: (McpManageAction) -> Unit,
) {
    if (!state.keepAlivePermissionDialogVisible) return

    val hasMissing = state.keepAlivePermissions.any { !it.granted }
    AlertDialog(
    onDismissRequest = { onAction(McpManageAction.DismissPermissionDialog) },
    title = {
        Text(text = stringResource(R.string.mcp_keepalive_dialog_title), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {

                // 四项权限的用途说明在小屏上会超过弹窗高度，交给 ScrollArea 滚动，
                // 底部按钮行始终可见（弹窗内容区自身不滚动）
                ScrollArea(modifier = Modifier.heightIn(max = 320.dp)) {
                    CardDesc(stringResource(R.string.mcp_keepalive_dialog_message))
                    state.keepAlivePermissions.forEach { item ->
                        Spacer(Modifier.height(AppDimens.manageRowSpacing))
                        Text(
                            text = stringResource(
                                R.string.mcp_permission_title_format,
                                stringResource(item.permission.titleRes),
                                stringResource(
                                    if (item.required) {
                                        R.string.mcp_permission_required
                                    } else {
                                        R.string.mcp_permission_optional
                                    },
                                ),
                            ),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontFamily = LocalAppFonts.current.body,
                            ),
                        )
                        Text(
                            text = stringResource(item.permission.descRes) + " · " + stringResource(
                                if (item.granted) {
                                    R.string.mcp_permission_granted
                                } else {
                                    R.string.mcp_permission_missing
                                },
                            ),
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = if (item.granted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                                fontFamily = LocalAppFonts.current.body,
                            ),
                        )
                    }
                }
    },
    dismissButton = {
        if (hasMissing) {
                        TextButton(onClick = { onAction(McpManageAction.DismissPermissionDialog) }) { Text(text = stringResource(R.string.mcp_keepalive_later)) }
                        Spacer(Modifier.width(AppSpacing.sm))
                    }
    },
    confirmButton = {
        Button(onClick = {
                            if (hasMissing) {
                                onAction(McpManageAction.GrantMissingPermissions)
                            } else {
                                onAction(McpManageAction.DismissPermissionDialog)
                            }
                        }) { Text(text = stringResource(
                            if (hasMissing) R.string.mcp_keepalive_grant_all else R.string.sure,
                        )) }
    },
)
}

/** 端口区块：当前端口 + 数字输入 + 校验失败提示；提交动作交给 Activity 处理重启 */
@Composable
private fun McpManagePortCard(
    state: McpManageUiState,
    onAction: (McpManageAction) -> Unit,
) {

    McpManageCard {
        CardTitle(stringResource(R.string.mcp_port_title))
        CardDesc(stringResource(R.string.mcp_port_summary, state.port))
        Spacer(Modifier.height(AppDimens.manageRowSpacing))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = state.portDraft, onValueChange = { onAction(McpManageAction.EditPort(it)) }, modifier = Modifier.weight(1f), singleLine = true, isError = state.portError, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            Spacer(Modifier.width(AppDimens.manageActionSpacing))
            TextButton(onClick = { onAction(McpManageAction.ConfirmPort) }, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.sure)) }
        }
        if (state.portError) {
            Spacer(Modifier.height(AppDimens.manageRowSpacing))
            Text(
                text = stringResource(R.string.mcp_port_invalid),
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.error,
                    fontFamily = LocalAppFonts.current.body,
                ),
            )
        }
    }
}

/** 工具模块区块：模块名 + 工具数 + 开关，点击行展开具体工具清单，顶部展示已启用/总工具数 */
@Composable
private fun McpManageModuleCard(
    state: McpManageUiState,
    onAction: (McpManageAction) -> Unit,
) {

    // 展开状态是纯展示态：跨重组保留（rememberSaveable）即可，不必进 UiState 污染状态机
    var expandedIds by rememberSaveable { mutableStateOf(emptySet<String>()) }
    McpManageCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.mcp_tool_modules),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontFamily = LocalAppFonts.current.body,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            Text(
                text = stringResource(
                    R.string.mcp_enabled_tool_count,
                    state.enabledToolCount,
                    state.totalToolCount,
                ),
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = LocalAppFonts.current.body,
                ),
            )
        }
        state.modules.forEach { module ->
            RowDivider()
            val expanded = module.id in expandedIds
            // 整行点击切换展开；开关自身消费点击事件，不会误触展开
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        expandedIds = if (expanded) expandedIds - module.id else expandedIds + module.id
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(module.titleRes),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontFamily = LocalAppFonts.current.body,
                    ),
                )
                Text(
                    text = "(${module.toolCount})",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = LocalAppFonts.current.mono,
                    ),
                )
                Spacer(Modifier.width(AppSpacing.sm))
                Switch(checked = module.enabled, onCheckedChange = {
                        onAction(McpManageAction.SetModuleEnabled(module.id, it))
                    })
            }
            if (expanded) {
                // 工具名是 MCP 客户端实际调用的标识，保持原文不本地化；等宽排版更易读
                Text(
                    text = module.toolNames.joinToString("\n"),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = AppDimens.manageRowSpacing),
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = LocalAppFonts.current.mono,
                    ),
                )
            }
        }
    }
}

/** 客户端配置区块：一键复制可直接粘进 MCP 客户端的 JSON 片段 */
@Composable
private fun McpManageClientConfigCard(
    state: McpManageUiState,
    onAction: (McpManageAction) -> Unit,
) {
    McpManageCard {
        CardTitle(stringResource(R.string.mcp_client_config_title))
        state.addresses.firstOrNull()?.let { address ->
            CardDesc(address)
        }
        Spacer(Modifier.height(AppDimens.manageRowSpacing))
        Button(
            onClick = { onAction(McpManageAction.CopyClientConfig) },
            modifier = Modifier.fillMaxWidth(),
            enabled = state.canCopyConfig,
        ) {
            Icon(imageVector = Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(AppSpacing.xs))
            Text(text = stringResource(R.string.mcp_copy_config), maxLines = 1)
        }
    }
}

/** 静态说明：用途边界与"关闭后不监听端口"的承诺 */
@Composable
private fun McpManageNoteCard() {
    McpManageCard {
        CardDesc(stringResource(R.string.mcp_local_network_note))
    }
}

/** 卡片标题：与本地其它管理页同为 `base` + SemiBold */
@Composable
private fun CardTitle(text: String) {

    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge.copy(
            color = MaterialTheme.colorScheme.onSurface,
            fontFamily = LocalAppFonts.current.body,
            fontWeight = FontWeight.SemiBold,
        ),
    )
}

/** 卡片辅助说明：`xs` + 次要色 */
@Composable
private fun CardDesc(text: String) {

    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall.copy(
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontFamily = LocalAppFonts.current.body,
        ),
    )
}

/** 卡片错误说明：`xs` + 错误色 */
@Composable
private fun CardDescError(text: String) {

    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall.copy(
            color = MaterialTheme.colorScheme.error,
            fontFamily = LocalAppFonts.current.body,
        ),
    )
}

/** 行间分隔：上下各留 `manageRowSpacing` */
@Composable
private fun RowDivider() {
    HorizontalDivider(modifier = Modifier.padding(vertical = AppDimens.manageRowSpacing))
}

/** 统一卡片容器：内边距与其它管理页一致，背景图关闭（一屏多张卡，避免逐张解码位图） */
@Composable
private fun McpManageCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(AppSpacing.lg)) {

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        content = content,
                    )

        }
    }
}
