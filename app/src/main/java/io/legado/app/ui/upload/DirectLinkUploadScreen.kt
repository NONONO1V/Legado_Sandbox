/**
 * 直链上传配置界面
 *
 * 该文件实现了直链上传功能的配置界面,包括:
 * - 上传规则的管理(添加、编辑、删除、测试)
 * - 上传历史的查看和管理
 * - 规则的导入导出功能
 *
 * 主要组件:
 * - DirectLinkUploadScreen: 主界面,包含规则管理和上传历史两个标签页
 * - RuleListTab: 规则列表标签页
 * - HistoryListTab: 上传历史标签页
 * - RuleCard: 单个规则卡片
 * - HistoryCard: 单条历史记录卡片
 * - RuleEditDialog: 规则编辑对话框
 */
@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package io.legado.app.ui.upload

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.Scaffold
import androidx.compose.ui.graphics.Color
import io.legado.app.ui.theme.appRadius
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.legado.app.R
import io.legado.app.data.entities.DirectLinkUploadRule
import io.legado.app.data.entities.UploadHistoryWithRule
import io.legado.app.ui.upload.DirectLinkUploadViewModel.*
import io.legado.app.ui.widget.components.navigationBarBottomInset
import io.legado.app.ui.shwidget.ConfirmDialog
import io.legado.app.ui.theme.LocalAppFonts
import java.text.SimpleDateFormat
import java.util.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import io.legado.app.ui.theme.AppSpacing
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults

/**
 * 直链上传配置主界面
 *
 * 该 Composable 是直链上传功能的入口界面,提供:
 * - 顶部应用栏,包含返回按钮、添加规则按钮和更多操作菜单
 * - 标签页布局,切换规则管理和上传历史
 * - 各种对话框(添加/编辑规则、清除历史、导入默认规则、测试结果)
 *
 * @param viewModel 直链上传的 ViewModel,负责业务逻辑和状态管理
 * @param onBackClick 返回按钮点击回调
 */
@Composable
fun DirectLinkUploadScreen(
    viewModel: DirectLinkUploadViewModel = viewModel(),
    onBackClick: () -> Unit,
) {
    // 获取上下文和剪贴板管理器
    val context = LocalContext.current
    val clipboardManager = remember {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    }

    // 从 ViewModel 收集状态
    val rules by viewModel.rules.collectAsStateWithLifecycle(emptyList()) // 上传规则列表
    val histories by viewModel.histories.collectAsStateWithLifecycle(emptyList()) // 上传历史列表
    val uiState by viewModel.uiState.collectAsStateWithLifecycle() // UI 状态
    val uploadState by viewModel.uploadState.collectAsStateWithLifecycle() // 上传/测试状态

    // 本地 UI 状态
    var selectedTab by remember { mutableStateOf(0) } // 当前选中的标签页索引
    var showAddDialog by remember { mutableStateOf(false) } // 是否显示添加规则对话框
    var editingRule by remember { mutableStateOf<DirectLinkUploadRule?>(null) } // 正在编辑的规则
    var showClearDialog by remember { mutableStateOf(false) } // 是否显示清除历史确认对话框
    var showImportDialog by remember { mutableStateOf(false) } // 是否显示导入默认规则对话框
    var testingRule by remember { mutableStateOf<DirectLinkUploadRule?>(null) } // 正在测试的规则
    var testResult by remember { mutableStateOf<String?>(null) } // 测试结果

    // 标签页标题
    val tabs = listOf(
        stringResource(R.string.direct_link_tab_rules),
        stringResource(R.string.direct_link_tab_history),
    )

    // 主界面布局
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        // 顶部应用栏
        topBar = {
            TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    title = { Text(text = stringResource(R.string.direct_link_upload_config), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                    navigationIcon = {
                        IconButton(onClick = onBackClick) {
                            Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                        }
                    },
                    // 右侧操作区：迁移自旧顶栏，菜单项与状态沿用本页既有变量
                    actions = {
                        // 添加规则
                        IconButton(onClick = { showAddDialog = true }) {
                            Icon(imageVector = Icons.Outlined.Add, contentDescription = stringResource(R.string.add))
                        }
                        Box {
                            var showMenu by remember { mutableStateOf(false) }
                            IconButton(onClick = { showMenu = true }) {
                                Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more))
                            }
                            DropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.paste_rule)) },
                                    leadingIcon = {
                                        Icon(imageVector = Icons.Outlined.ContentCopy, contentDescription = null, tint = LocalContentColor.current)
                                    },
                                    onClick = {
                                        val clip = clipboardManager.primaryClip
                                        if (clip != null && clip.itemCount > 0) {
                                            val json = clip.getItemAt(0).text?.toString() ?: ""
                                            if (json.isNotBlank()) {
                                                viewModel.pasteRule(json)
                                            }
                                        }
                                        showMenu = false
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.import_default_rule)) },
                                    leadingIcon = {
                                        Icon(imageVector = Icons.Outlined.Download, contentDescription = null, tint = LocalContentColor.current)
                                    },
                                    onClick = {
                                        showImportDialog = true
                                        showMenu = false
                                    },
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.direct_link_clear_history)) },
                                    leadingIcon = {
                                        Icon(imageVector = Icons.Outlined.DeleteSweep, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                    },
                                    colors = MenuDefaults.itemColors(
                                        textColor = MaterialTheme.colorScheme.error,
                                        leadingIconColor = MaterialTheme.colorScheme.error,
                                    ),
                                    onClick = {
                                        showClearDialog = true
                                        showMenu = false
                                    },
                                )
                            }
                        }
                    },
                )
        },
    ) { paddingValues ->
        // 主内容区域
        Column(modifier = Modifier.padding(paddingValues)) {
            // 标签页布局
            PrimaryScrollableTabRow(
                selectedTabIndex = selectedTab,
                edgePadding = 0.dp,
            ) {
                tabs.forEachIndexed { index, label ->
                    Tab(
                        selected = index == selectedTab,
                        onClick = { selectedTab = index },
                        text = { Text(text = label, maxLines = 1) },
                    )
                }
            }

            // 根据选中的标签页显示不同内容
            when (selectedTab) {
                // 规则管理标签页
                0 -> RuleListTab(
                    rules = rules,
                    onEdit = { editingRule = it },
                    onDelete = { viewModel.deleteRule(it) },
                    onSetDefault = { viewModel.setDefaultRule(it.id) },
                    onTest = { rule ->
                        testingRule = rule
                        viewModel.testRule(rule)
                    },
                    onCopy = { rule ->
                        val json = viewModel.copyRule(rule)
                        val clip = ClipData.newPlainText(context.getString(R.string.direct_link_clip_rule), json)
                        clipboardManager.setPrimaryClip(clip)
                    },
                )
                // 上传历史标签页
                1 -> HistoryListTab(
                    histories = histories,
                    onDelete = { historyWithRule ->
                        viewModel.deleteHistory(historyWithRule.toUploadHistory())
                        Toast.makeText(context, R.string.direct_link_history_deleted, Toast.LENGTH_SHORT).show()
                    },
                    onCopy = { historyWithRule ->
                        if (historyWithRule.downloadUrl.isNotBlank()) {
                            val clip = ClipData.newPlainText(
                                context.getString(R.string.direct_link_clip_download_url),
                                historyWithRule.downloadUrl,
                            )
                            clipboardManager.setPrimaryClip(clip)
                            Toast.makeText(context, R.string.direct_link_link_copied, Toast.LENGTH_SHORT).show()
                        }
                    },
                )
            }
        }

        // 添加规则对话框
        if (showAddDialog) {
            RuleEditDialog(
                onDismiss = { showAddDialog = false },
                onSave = {
                    viewModel.addRule(it)
                    showAddDialog = false
                },
            )
        }

        // 编辑规则对话框(当 editingRule 不为 null 时显示)
        editingRule?.let { rule ->
            RuleEditDialog(
                rule = rule,
                onDismiss = { editingRule = null },
                onSave = {
                    viewModel.updateRule(it)
                    editingRule = null
                },
            )
        }

        // 清除历史确认对话框
        if (showClearDialog) {
            ConfirmDialog(
                title = stringResource(R.string.direct_link_clear_history),
                text = stringResource(R.string.direct_link_clear_history_message),
                confirmText = stringResource(R.string.confirm),
                destructive = true,
                onConfirm = {
                    viewModel.clearAllHistories()
                    showClearDialog = false
                },
                onDismissRequest = { showClearDialog = false },
            )
        }

        // 导入默认规则确认对话框
        if (showImportDialog) {
            ConfirmDialog(
                title = stringResource(R.string.import_default_rule),
                text = stringResource(R.string.direct_link_import_default_message),
                confirmText = stringResource(R.string.direct_link_import),
                onConfirm = {
                    viewModel.importDefaultRules()
                    showImportDialog = false
                },
                onDismissRequest = { showImportDialog = false },
            )
        }

        // 上传/测试状态对话框
        uploadState.let { state ->
            when (state) {
                // 测试中状态
                is UploadState.Testing -> {
                    AlertDialog(
    onDismissRequest = { },
    title = {
        Text(text = stringResource(R.string.direct_link_testing), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {
    },
    confirmButton = {
        TextButton(onClick = { }) { Text(text = stringResource(R.string.confirm)) }
    },
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
)
                }
                // 测试成功状态
                is UploadState.TestSuccess -> {
                    AlertDialog(
    onDismissRequest = {
                            testingRule = null
                            viewModel.resetUploadState()
                        },
    title = {
        Text(text = stringResource(R.string.direct_link_test_success), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {
    },
    confirmButton = {
        TextButton(
                                        onClick = {
                                            testingRule = null
                                            viewModel.resetUploadState()
                                        },
                                        colors = ButtonDefaults.textButtonColors(
                                            contentColor = MaterialTheme.colorScheme.primary,
                                        ),
                                    ) {
                                        Text(text = stringResource(R.string.confirm))
                                    }
    },
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
)
                }
                // 测试失败状态
                is UploadState.TestError -> {
                    AlertDialog(
    onDismissRequest = {
                            testingRule = null
                            viewModel.resetUploadState()
                        },
    title = {
        Text(text = stringResource(R.string.direct_link_test_failed), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {
    },
    confirmButton = {
        TextButton(
                                        onClick = {
                                            testingRule = null
                                            viewModel.resetUploadState()
                                        },
                                        colors = ButtonDefaults.textButtonColors(
                                            contentColor = MaterialTheme.colorScheme.primary,
                                        ),
                                    ) {
                                        Text(text = stringResource(R.string.confirm))
                                    }
    },
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
)
                }
                // 其他状态(空闲等)
                else -> {}
            }
        }
    }
}

/**
 * 规则列表标签页
 *
 * 显示所有上传规则的列表,支持编辑、删除、设为默认、测试和拷贝操作
 *
 * @param rules 上传规则列表
 * @param onEdit 编辑规则回调
 * @param onDelete 删除规则回调
 * @param onSetDefault 设为默认规则回调
 * @param onTest 测试规则回调
 * @param onCopy 拷贝规则回调
 */
@Composable
fun RuleListTab(
    rules: List<DirectLinkUploadRule>,
    onEdit: (DirectLinkUploadRule) -> Unit,
    onDelete: (DirectLinkUploadRule) -> Unit,
    onSetDefault: (DirectLinkUploadRule) -> Unit,
    onTest: (DirectLinkUploadRule) -> Unit,
    onCopy: (DirectLinkUploadRule) -> Unit,
) {
    // 空状态显示
    if (rules.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(imageVector = Icons.Outlined.Cloud, contentDescription = null, modifier = Modifier.size(64.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.direct_link_no_rules),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = LocalAppFonts.current.body,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.direct_link_add_rule_hint),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = LocalAppFonts.current.body,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
            }
        }
    } else {
        // 规则列表
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 8.dp, bottom = 8.dp + navigationBarBottomInset),
        ) {
            items(rules, key = { it.id }) { rule ->
                RuleCard(
                    rule = rule,
                    onEdit = { onEdit(rule) },
                    onDelete = { onDelete(rule) },
                    onSetDefault = { onSetDefault(rule) },
                    onTest = { onTest(rule) },
                    onCopy = { onCopy(rule) },
                )
            }
        }
    }
}

/**
 * 规则卡片
 *
 * 动态高度，最小约 40dp（无统计信息），有统计信息时约 64dp。
 * 上下内边距 8dp，左右 12dp，紧凑但统计信息完整保留。
 *
 * @param rule 上传规则数据
 * @param onEdit 编辑回调
 * @param onDelete 删除回调
 * @param onSetDefault 设为默认回调
 * @param onTest 测试回调
 * @param onCopy 拷贝回调
 */
@Composable
fun RuleCard(
    rule: DirectLinkUploadRule,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onSetDefault: () -> Unit,
    onTest: () -> Unit,
    onCopy: () -> Unit,
) {
    var showMenu by remember { mutableStateOf(false) }
    val resources = LocalContext.current.resources

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(modifier = Modifier.padding(AppSpacing.lg)) {

                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        // 第一行:规则名称和操作按钮
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // 规则名称（默认规则使用强调色+加粗，截断显示）
                            Text(
                                text = rule.summary,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = LocalAppFonts.current.body,
                                    fontWeight = if (rule.isDefault) FontWeight.Bold else FontWeight.Normal,
                                    color = if (rule.isDefault) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )

                            // 操作菜单（Box 包裹确保 DropdownMenu 锚点正确对齐按钮）
                            Box {
                                IconButton(onClick = { showMenu = true }, modifier = Modifier.size(40.dp)) {
                                    Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more), modifier = Modifier.size(24.dp))
                                }

                                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                    DropdownMenuItem(text = { Text(stringResource(R.string.direct_link_set_default)) }, leadingIcon = {
                                            Icon(imageVector = Icons.Outlined.Star, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurface)
                                        }, onClick = { onSetDefault() })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.edit)) }, leadingIcon = {
                                            Icon(imageVector = Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurface)
                                        }, onClick = { onEdit() })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.test)) }, leadingIcon = {
                                            Icon(imageVector = Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurface)
                                        }, onClick = { onTest() })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.direct_link_copy_rule)) }, leadingIcon = {
                                            Icon(imageVector = Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurface)
                                        }, onClick = { onCopy() })
                                    HorizontalDivider()
                                    DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, leadingIcon = {
                                            Icon(imageVector = Icons.Outlined.DeleteSweep, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.error)
                                        }, onClick = { onDelete() }, colors = MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.error, leadingIconColor = MaterialTheme.colorScheme.error, trailingIconColor = MaterialTheme.colorScheme.error))
                                }
                            }
                        }

                        // 第二行:上传统计信息(如果有上传记录)
                        if (rule.uploadCount > 0) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.direct_link_upload_count, rule.uploadCount),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = LocalAppFonts.current.body,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                )
                                if (rule.lastUsedTime > 0) {
                                    Text(
                                        text = formatTime(rule.lastUsedTime, resources),
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = LocalAppFonts.current.body,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        ),
                                    )
                                }
                            }
                        }
                    }

        }
    }
}

/**
 * 上传历史列表标签页
 *
 * 显示所有上传历史记录,支持删除和复制下载链接操作
 *
 * @param histories 上传历史列表(包含规则信息)
 * @param onDelete 删除历史记录回调
 * @param onCopy 复制下载链接回调
 */
@Composable
fun HistoryListTab(
    histories: List<UploadHistoryWithRule>,
    onDelete: (UploadHistoryWithRule) -> Unit,
    onCopy: (UploadHistoryWithRule) -> Unit,
) {
    // 空状态显示
    if (histories.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(imageVector = Icons.Outlined.History, contentDescription = null, modifier = Modifier.size(64.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.direct_link_no_history),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = LocalAppFonts.current.body,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
            }
        }
    } else {
        // 历史记录列表
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 8.dp, bottom = 8.dp + navigationBarBottomInset),
        ) {
            items(histories, key = { it.id }) { historyWithRule ->
                HistoryCard(
                    historyWithRule = historyWithRule,
                    onDelete = { onDelete(historyWithRule) },
                    onCopy = { onCopy(historyWithRule) },
                )
            }
        }
    }
}

/**
 * 历史记录卡片
 *
 * 显示单条上传历史记录的详细信息,包括:
 * - 文件名(长按可查看完整名称)
 * - 规则名称(长按可查看完整规则名)
 * - 上传状态(成功/失败)
 * - 文件大小、耗时、上传时间
 * - 下载链接(成功时显示)
 * - 错误信息(失败时显示)
 * - 操作按钮(复制链接、删除)
 *
 * @param historyWithRule 历史记录数据(包含规则信息)
 * @param onDelete 删除回调
 * @param onCopy 复制链接回调
 */
@Composable
fun HistoryCard(
    historyWithRule: UploadHistoryWithRule,
    onDelete: () -> Unit,
    onCopy: () -> Unit,
) {
    val history = historyWithRule.toUploadHistory()
    // 对话框状态
    var showFullFileNameDialog by remember { mutableStateOf(false) } // 显示完整文件名对话框
    var showFullRuleSummaryDialog by remember { mutableStateOf(false) } // 显示完整规则名对话框

    // 完整文件名对话框
    if (showFullFileNameDialog) {
        AlertDialog(
    onDismissRequest = { showFullFileNameDialog = false },
    title = {
        Text(text = stringResource(R.string.direct_link_full_name), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {
    },
    confirmButton = {
        TextButton(onClick = { showFullFileNameDialog = false }) { Text(text = stringResource(R.string.confirm)) }
    },
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
)
    }

    // 完整规则名对话框
    if (showFullRuleSummaryDialog) {
        AlertDialog(
    onDismissRequest = { showFullRuleSummaryDialog = false },
    title = {
        Text(text = stringResource(R.string.direct_link_full_rule), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {
    },
    confirmButton = {
        TextButton(onClick = { showFullRuleSummaryDialog = false }) { Text(text = stringResource(R.string.confirm)) }
    },
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(modifier = Modifier.padding(AppSpacing.lg)) {

                    Column {
                        // 第一行:文件名、规则名、状态标记
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // 文件名(长按查看完整名称)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .weight(1f)
                                    .pointerInput(history.fileName) {
                                        detectTapGestures(
                                            onLongPress = { showFullFileNameDialog = true },
                                        )
                                    },
                            ) {
                                // 成功/失败图标
                                Icon(imageVector = if (history.success) {
                                        Icons.Outlined.CheckCircle
                                    } else {
                                        Icons.Outlined.ErrorOutline
                                    }, contentDescription = null, modifier = Modifier.size(20.dp), tint = if (history.success) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.error
                                    })
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = history.fileName,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = LocalAppFonts.current.body,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }

                            // 右侧:规则名和状态标记
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                // 规则名称标签(长按查看完整名称)
                                val displayRuleSummary = historyWithRule.getDisplayRuleSummary()
                                if (displayRuleSummary.isNotBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(appRadius()))
                                            .background(MaterialTheme.colorScheme.primary)
                                            .pointerInput(history.ruleSummary) {
                                                detectTapGestures(
                                                    onLongPress = { showFullRuleSummaryDialog = true },
                                                )
                                            },
                                    ) {
                                        Text(
                                            text = displayRuleSummary,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = LocalAppFonts.current.body,
                                                color = MaterialTheme.colorScheme.onPrimary,
                                            ),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                }

                                // 失败标记
                                if (!history.success) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(appRadius()))
                                            .background(MaterialTheme.colorScheme.error),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.failed),
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = LocalAppFonts.current.body,
                                                color = MaterialTheme.colorScheme.error,
                                            ),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                            }
                        }

                        // 第二行:文件大小和耗时
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Text(
                                text = formatFileSize(history.fileSize),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = LocalAppFonts.current.body,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                            if (history.success) {
                                Text(
                                    text = stringResource(R.string.direct_link_duration, history.duration),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = LocalAppFonts.current.body,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                )
                            }
                        }

                        // 第三行:上传时间
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = formatDateTime(history.uploadTime),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = LocalAppFonts.current.body,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                        }

                        // 第四行:下载链接(成功时显示)
                        if (history.success && history.downloadUrl.isNotBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(appRadius()))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(imageVector = Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = history.downloadUrl,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = LocalAppFonts.current.body,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        ),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }

                        // 第五行:错误信息(失败时显示)
                        if (!history.success && !history.errorMsg.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(appRadius()))
                                    .background(MaterialTheme.colorScheme.error),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(imageVector = Icons.Outlined.Warning, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = history.errorMsg,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = LocalAppFonts.current.body,
                                            color = MaterialTheme.colorScheme.error,
                                        ),
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }

                        // 第六行:操作按钮
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            // 复制链接按钮(成功时显示)
                            if (history.success && history.downloadUrl.isNotBlank()) {
                                TextButton(
                                    onClick = onCopy,
                                    colors = ButtonDefaults.textButtonColors(
                                        contentColor = MaterialTheme.colorScheme.primary,
                                    ),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ContentCopy,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = LocalContentColor.current,
                                    )
                                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                                    Text(stringResource(R.string.direct_link_copy_link), maxLines = 1)
                                }
                            }
                            // 删除按钮
                            TextButton(
                                onClick = onDelete,
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error,
                                ),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteSweep,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = LocalContentColor.current,
                                )
                                Spacer(modifier = Modifier.width(AppSpacing.xs))
                                Text(stringResource(R.string.delete), maxLines = 1)
                            }
                        }
                    }

        }
    }
}

/**
 * 规则编辑对话框
 *
 * 用于添加或编辑上传规则,包含以下字段:
 * - 上传URL: 文件上传的目标地址
 * - 下载URL规则: 从上传响应中提取下载链接的规则
 * - 注释说明: 规则的描述信息
 * - 自动压缩: 是否在上传前自动压缩文件
 *
 * @param rule 要编辑的规则(null 表示添加新规则)
 * @param onDismiss 取消回调
 * @param onSave 保存回调
 */
@Composable
fun RuleEditDialog(
    rule: DirectLinkUploadRule? = null,
    onDismiss: () -> Unit,
    onSave: (DirectLinkUploadRule) -> Unit,
) {
    // 表单字段状态
    var uploadUrl by remember { mutableStateOf(rule?.uploadUrl ?: "") }
    var downloadUrlRule by remember { mutableStateOf(rule?.downloadUrlRule ?: "") }
    var summary by remember { mutableStateOf(rule?.summary ?: "") }
    var compress by remember { mutableStateOf(rule?.compress ?: false) }

    AlertDialog(
    onDismissRequest = onDismiss,
    title = {
        Text(text = stringResource(
            if (rule == null) R.string.direct_link_add_rule else R.string.direct_link_edit_rule,
        ), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {
    },
    dismissButton = {
        TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.cancel)) }
    },
    confirmButton = {
        Button(
                        onClick = {
                            // 创建新的规则对象
                            val newRule = DirectLinkUploadRule(
                                id = rule?.id ?: 0,
                                uploadUrl = uploadUrl,
                                downloadUrlRule = downloadUrlRule,
                                summary = summary,
                                compress = compress,
                                isDefault = rule?.isDefault ?: false,
                                sortOrder = rule?.sortOrder ?: 0,
                            )
                            onSave(newRule)
                        },
                        // 只有必填字段都填写后才能保存
                        enabled = uploadUrl.isNotBlank() &&
                            downloadUrlRule.isNotBlank() &&
                            summary.isNotBlank(),
                    ) { Text(text = stringResource(R.string.save)) }
    },
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
)
}

/**
 * 格式化相对时间
 *
 * 将时间戳转换为相对时间描述,如刚刚、5分钟前、2小时前等
 *
 * @param timestamp 时间戳(毫秒)
 * @return 格式化后的时间字符串
 */
private fun formatTime(timestamp: Long, resources: android.content.res.Resources): String {
    val now = System.currentTimeMillis()
    val diff = now - timestamp

    return when {
        diff < 60_000 -> resources.getString(R.string.url_record_just_now) // 小于1分钟
        diff < 3600_000 -> resources.getString(R.string.url_record_minutes_ago, diff / 60_000) // 小于1小时
        diff < 86400_000 -> resources.getString(R.string.url_record_hours_ago, diff / 3600_000) // 小于1天
        diff < 2592000_000 -> resources.getString(R.string.url_record_days_ago, diff / 86400_000) // 小于30天
        else -> SimpleDateFormat("MM-dd", Locale.getDefault()).format(Date(timestamp)) // 超过30天显示日期
    }
}

/**
 * 格式化日期时间
 *
 * 将时间戳转换为"yyyy-MM-dd HH:mm"格式的字符串
 *
 * @param timestamp 时间戳(毫秒)
 * @return 格式化后的日期时间字符串
 */
private fun formatDateTime(timestamp: Long): String = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(timestamp))

/**
 * 格式化文件大小
 *
 * 将字节数转换为人类可读的文件大小格式,如"1.5 KB"、"2.3 MB"等
 *
 * @param size 文件大小(字节)
 * @return 格式化后的文件大小字符串
 */
private fun formatFileSize(size: Long): String = when {
    size < 1024 -> "$size B" // 小于1KB
    size < 1024 * 1024 -> String.format("%.1f KB", size / 1024.0) // 小于1MB
    size < 1024 * 1024 * 1024 -> String.format("%.1f MB", size / (1024.0 * 1024)) // 小于1GB
    else -> String.format("%.1f GB", size / (1024.0 * 1024 * 1024)) // 大于等于1GB
}
