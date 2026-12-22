package io.legado.app.ui.config

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.legado.app.R
import io.legado.app.constant.AppLog
import io.legado.app.constant.PreferKey
import io.legado.app.exception.NoStackTraceException
import io.legado.app.help.AppWebDav
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.LocalConfig
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.help.storage.Backup
import io.legado.app.help.storage.BackupConfig
import io.legado.app.help.storage.BookCacheSelectorConfig
import io.legado.app.help.storage.ImportOldData
import io.legado.app.help.storage.Restore
import io.legado.app.help.storage.RestorePolicy
import io.legado.app.lib.permission.Permissions
import io.legado.app.lib.permission.PermissionsCompat
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.ui.book.cacheSelector.BookCacheSelectorActivity
import io.legado.app.ui.config.backup.RestoreFileSelectorDialogFragment
import io.legado.app.ui.config.compose.ConfigPageScaffold
import io.legado.app.ui.config.compose.ConfigRow
import io.legado.app.ui.config.compose.ConfigRowKind
import io.legado.app.ui.config.compose.ConfigSection
import io.legado.app.ui.config.compose.ConfigSettingsScreen
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.widget.components.M3Input
import io.legado.app.ui.shwidget.ConfirmDialog
import io.legado.app.ui.shwidget.MultiChoiceDialog
import io.legado.app.ui.shwidget.SearchableChoiceDialog
import io.legado.app.ui.widget.dialog.BackupInfoDialog
import io.legado.app.ui.widget.dialog.BackupSelectorDialog
import io.legado.app.ui.widget.dialog.WaitDialog
import io.legado.app.utils.FileDoc
import io.legado.app.utils.FileUtils
import io.legado.app.utils.checkWrite
import io.legado.app.utils.compress.ZipUtils
import io.legado.app.utils.defaultSharedPreferences
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.getPrefInt
import io.legado.app.utils.getPrefString
import io.legado.app.utils.isContentScheme
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.putPrefInt
import io.legado.app.utils.putPrefString
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.showHelp
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Dispatchers.Main
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import splitties.init.appCtx
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Help

/**
 * 备份与恢复页状态。
 *
 * 只放**动态**部分：静态的行定义见 [backupConfigSections]，
 * 避免每次状态变化都重建整棵列表结构（与「我的」页 `MySettingsUiState` 同一口径）。
 */
data class BackupConfigUiState(
    val webDavUrl: String = "",
    val webDavAccount: String = "",
    val webDavPassword: String = "",
    /** WebDAV 子目录；同时是输入框初值（旧版用 `AppConfig.webDavDir` 预填完整路径） */
    val webDavDir: String = "",
    /** WebDAV 设备名；同时是输入框初值 */
    val webDavDeviceName: String = "",
    /** 备份路径，为 `backupUri` 偏好 */
    val backupPath: String = "",
    val syncBookProgress: Boolean = true,
    val syncBookProgressPlus: Boolean = false,
    val restoreShowSelector: Boolean = true,
    val onlyLatestBackup: Boolean = false,
    val autoBackup: Boolean = true,
    /** 自动备份是否包含本地备份（总开关 [autoBackup] 下的子开关） */
    val autoBackupLocal: Boolean = true,
    /** 自动备份是否包含 WebDAV 云备份（总开关 [autoBackup] 下的子开关） */
    val autoBackupCloud: Boolean = true,
    val autoCheckNewBackup: Boolean = true,
    /** 备份忽略项的选项文案，与 [BackupConfigDialog.BackupIgnore] 的下标一一对应 */
    val ignoreLabels: List<String> = emptyList(),
    /** 备份忽略项当前已勾选的下标 */
    val ignoreChecked: Set<Int> = emptySet(),
    /** 恢复方式：`merge`（只补不删）/ `replace`（覆盖） */
    val restorePolicy: String = "merge",
    /** 恢复前是否自动快照 */
    val preRestoreSnapshot: Boolean = true,
    /** 备份包是否整包加密（仅对上传到 WebDAV 的包生效） */
    val backupEncrypt: Boolean = false,
    /**
     * 备份密码的副标题文案：`null` 表示未设置（显示「未设置」），非空为打码后的星号串。
     *
     * 只传摘要不传明文——密码真值留在 `LocalConfig`，不进 Compose 状态。
     */
    val backupPasswordSummary: String? = null,
    /** 云端/本地每台设备保留的备份份数，0 = 不限制 */
    val backupKeepCount: Int = 0,
    val dialog: BackupConfigDialog? = null,
)

/**
 * 本页需要 Compose 渲染的弹窗。
 *
 * 备份选择器 / 书籍缓存选择器 / 备份信息 / 恢复信息 / 恢复文件选择器都是独立的
 * DialogFragment 或 Activity，由本页直接拉起，不需要在这里登记。
 */
sealed interface BackupConfigDialog {

    /** 文本输入（WebDAV 地址/账号/密码/子目录/设备名），[key] 为偏好键 */
    data class TextInput(val key: String) : BackupConfigDialog

    /** WebDAV 备份文件单选，[names] 可能达数百项，需要可搜索 */
    data class RestoreChoice(val names: List<String>) : BackupConfigDialog

    /** WebDAV 拉取失败，提示并可改走本地文件恢复 */
    data class WebDavError(val message: String) : BackupConfigDialog

    /** 备份忽略项多选，[labels] 与 `BackupConfig.ignoreKeys` 同序 */
    data class BackupIgnore(val labels: List<String>) : BackupConfigDialog

    /** 自动备份目标多选：本地 / 云，对应 `AppConfig.autoBackupLocal` / `autoBackupCloud` */
    data class AutoBackupTargets(val labels: List<String>) : BackupConfigDialog

    /** 备份密码输入，[initial] 为已存密码的回显（明文） */
    data class BackupPassword(val initial: String) : BackupConfigDialog
}

/**
 * 行定义：与旧版 `pref_config_backup.xml` 逐项对应，key 沿用原偏好键。
 *
 * 旧 XML 里所有项都没有配图标，这里保持一致（行首图标留 `null` 不占位）。
 */
private val backupConfigSections = listOf(
    ConfigSection(
        titleRes = R.string.web_dav_set,
        rows = listOf(
            ConfigRow(
                key = PreferKey.webDavUrl,
                titleRes = R.string.web_dav_url,
                summaryRes = R.string.web_dav_url_s,
            ),
            ConfigRow(
                key = PreferKey.webDavAccount,
                titleRes = R.string.web_dav_account,
                summaryRes = R.string.web_dav_account_s,
            ),
            ConfigRow(
                key = PreferKey.webDavPassword,
                titleRes = R.string.web_dav_pw,
                summaryRes = R.string.web_dav_pw_s,
            ),
            ConfigRow(
                key = PreferKey.webDavDir,
                titleRes = R.string.sub_dir,
            ),
            ConfigRow(
                key = PreferKey.webDavDeviceName,
                titleRes = R.string.webdav_device_name,
            ),
            ConfigRow(
                key = PreferKey.syncBookProgress,
                titleRes = R.string.sync_book_progress_t,
                summaryRes = R.string.sync_book_progress_s,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.syncBookProgressPlus,
                titleRes = R.string.sync_book_progress_plus_t,
                summaryRes = R.string.sync_book_progress_plus_s,
                kind = ConfigRowKind.Switch,
            ),
        ),
    ),
    ConfigSection(
        titleRes = R.string.backup_restore,
        rows = listOf(
            ConfigRow(
                key = PreferKey.backupPath,
                titleRes = R.string.backup_path,
                summaryRes = R.string.select_backup_path,
            ),
            ConfigRow(
                key = "web_dav_backup",
                titleRes = R.string.backup,
                summaryRes = R.string.backup_summary,
            ),
            ConfigRow(
                key = "backup_selector",
                titleRes = R.string.backup_selector,
                summaryRes = R.string.backup_selector_summary,
            ),
            ConfigRow(
                key = "book_cache_selector",
                titleRes = R.string.book_cache_selector,
                summaryRes = R.string.book_cache_selector_summary,
            ),
            ConfigRow(
                key = "web_dav_restore",
                titleRes = R.string.restore,
                summaryRes = R.string.restore_summary,
            ),
            ConfigRow(
                key = PreferKey.restoreIgnore,
                titleRes = R.string.restore_ignore,
                summaryRes = R.string.restore_ignore_summary,
            ),
            ConfigRow(
                key = PreferKey.restorePolicy,
                titleRes = R.string.restore_policy_t,
                summaryRes = R.string.restore_policy_s,
                kind = ConfigRowKind.Select,
            ),
            ConfigRow(
                key = PreferKey.restoreShowSelector,
                titleRes = R.string.restore_show_selector,
                summaryRes = R.string.restore_show_selector_summary,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = "import_old",
                titleRes = R.string.menu_import_old_version,
                summaryRes = R.string.import_old_summary,
            ),
            ConfigRow(
                key = PreferKey.onlyLatestBackup,
                titleRes = R.string.only_latest_backup_t,
                summaryRes = R.string.only_latest_backup_s,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.autoBackup,
                titleRes = R.string.auto_backup_title,
                summaryRes = R.string.auto_backup_summary,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.autoBackupTargets,
                titleRes = R.string.auto_backup_targets_title,
                summaryRes = R.string.auto_backup_targets_summary,
            ),
            ConfigRow(
                key = PreferKey.preRestoreSnapshot,
                titleRes = R.string.pre_restore_snapshot_t,
                summaryRes = R.string.pre_restore_snapshot_s,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.backupPassword,
                titleRes = R.string.backup_password_t,
                summaryRes = R.string.backup_password_s,
            ),
            ConfigRow(
                key = PreferKey.backupEncrypt,
                titleRes = R.string.backup_encrypt_t,
                summaryRes = R.string.backup_encrypt_s,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.backupKeepCount,
                titleRes = R.string.backup_keep_count_t,
                summaryRes = R.string.backup_keep_count_s,
                kind = ConfigRowKind.Select,
            ),
            ConfigRow(
                key = PreferKey.autoCheckNewBackup,
                titleRes = R.string.auto_check_new_backup_t,
                summaryRes = R.string.auto_check_new_backup_s,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = "viewBackupInfo",
                titleRes = R.string.view_backup_info_t,
                summaryRes = R.string.view_backup_info_s,
            ),
            ConfigRow(
                key = "viewRestoreInfo",
                titleRes = R.string.view_restore_info_t,
                summaryRes = R.string.view_restore_info_s,
            ),
        ),
    ),
)

/**
 * 备份与恢复页。
 *
 * 配置各子页里第六个也是最后一个搬出 `ConfigActivity` 的（前五个是精准管理、
 * 启动界面样式、封面设置、主题设置、其它设置）。与那几页同一口径：平台操作
 * （读写偏好、选文件、弹对话框、拉起备份/恢复流程）**全部内聚在 Screen 里**，
 * `BackupConfigActivity` 只负责 `finish()`，因此旧版那套「Screen 抛
 * `BackupConfigAction` → Fragment 执行」的命令式管道也随之去掉。
 *
 * 本页是六页里唯一有**长任务**的（备份/恢复要跑几分钟），迁移时保留了三样原样：
 * - `WaitDialog`：等待框是 View 体系的 `Dialog`，但只吃 `Context`、没有宿主依赖，
 *   沿用 `AboutPreferenceSection` 的口径 `remember(context) { WaitDialog(context) }`，
 *   组合销毁时 `dismiss()` 兜底（对齐旧版 `onDestroyView`）
 * - `Coroutine.async`：链式回调（onSuccess/onError/onFinally + 可 `cancel()`）没有
 *   Compose 等价物，直接沿用；它的默认作用域是全局 `MainScope`，与旧版一致
 * - `PermissionsCompat`：静态 `RequestManager`，不需要 Activity/Fragment
 *
 * 四处仍需要 `AppCompatActivity` 的扩展统一走 `LocalContext.current as? AppCompatActivity`：
 * `showHelp`、`showDialogFragment`（`AppLogDialog` / `BackupSelectorDialog` /
 * `BackupInfoDialog` / `RestoreFileSelectorDialogFragment`）。
 *
 * @param onBack 返回键：finish 宿主 Activity
 */
/**
 * 原生 M3 外露下拉：只读 [TextField] 做 anchor + [ExposedDropdownMenuBox] 浮层。
 *
 * 这里直接用原生 M3 API，并把 [matchAnchorWidth] 暴露出来——
 * 备份页选项是「合并（保留本地独有数据）」这类长文案，trigger 被行尾空间限到 160dp，
 * 若菜单强制等于 anchor 宽度就会把文字挤成竖排，故调用点传 false 让菜单按内容自适应。
 *
 * `content` 的 `dismiss` 由内部注入（收起菜单），调用点写完偏好后调它即可。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NativeExposedSelect(
    value: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    matchAnchorWidth: Boolean = true,
    content: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit,
) {
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = onExpandedChange,
        modifier = modifier,
    ) {
        TextField(
            value = value,
            onValueChange = {},
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
            readOnly = true,
            singleLine = true,
            trailingIcon = {
                Icon(
                    imageVector = Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandedChange(false) },
            matchAnchorWidth = matchAnchorWidth,
        ) {
            content { onExpandedChange(false) }
        }
    }
}

@Composable
fun BackupConfigScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? AppCompatActivity
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val configViewModel: ConfigViewModel = viewModel()

    // 等待框：View 体系的 Dialog，只吃 Context，随宿主销毁即可
    val waitDialog = remember(context) { WaitDialog(context) }
    var backupJob by remember { mutableStateOf<Job?>(null) }
    var restoreJob by remember { mutableStateOf<Job?>(null) }

    /** 发起备份时是否为「仅本地」：长按备份行走 true（旧版是 Fragment 字段） */
    var backupLocalOnly by remember { mutableStateOf(false) }

    var uiState by remember(context) {
        mutableStateOf(BackupConfigUiState().refreshed(context))
    }
    // 行尾下拉的展开态提到这里：下拉选择框展开的是 Popup，留在 rowTrailing 的局部
    // remember 里会在重组时被丢掉，菜单闪一下就消失
    var expandedChoice by remember { mutableStateOf<String?>(null) }

    /** 把偏好/配置里的真实值对齐进 Compose 状态 */
    val syncUiState: () -> Unit = { uiState = uiState.refreshed(context) }

    /** 主线程 Handler：把 IO 线程上的进度回调转回主线程再碰 View */
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    /**
     * 刷新等待框文案。
     *
     * 进度回调**不在主线程**：`Backup.backupLocked` 内部 `withContext(IO)` 之后才调
     * `onProgress`，`Coroutine.async` 的 block 默认也是 IO。直接 `setText` 会抛
     * `CalledFromWrongThreadException`（旧版 Fragment 的 `view?.post` 就是为这个，
     * 迁移时不能丢）。回主线程用 Handler 而非 `scope.launch`：备份中快速连续上报时
     * 两者都是 FIFO，但 Handler 不依赖 Composable 还在 composition 里。
     */
    val updateWaitDialog: (String, String) -> Unit = { prefix, itemName ->
        mainHandler.post { waitDialog.setText("$prefix：$itemName") }
    }

    DisposableEffect(context) {
        onDispose { waitDialog.dismiss() }
    }

    // 首次进页面自动弹一次 WebDAV 帮助（旧版在 onViewCreated 里做一次）
    LaunchedEffect(context) {
        if (!LocalConfig.backupHelpVersionIsLast) {
            activity?.showHelp("webDavHelp")
        }
    }

    LaunchedEffect(lifecycleOwner, context) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            // 备份路径可能被"选择路径"的那次返回改掉，回到本页时对齐一次
            syncUiState()
        }
    }

    DisposableEffect(context) {
        val prefs = context.defaultSharedPreferences
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            when (key) {
                PreferKey.backupPath,
                PreferKey.webDavDeviceName,
                PreferKey.restorePolicy,
                PreferKey.preRestoreSnapshot,
                PreferKey.backupEncrypt,
                PreferKey.backupKeepCount,
                -> syncUiState()

                // WebDAV 连接参数：刷新展示后还要重新算一次配置（旧版同此）
                PreferKey.webDavUrl,
                PreferKey.webDavAccount,
                PreferKey.webDavPassword,
                PreferKey.webDavDir,
                -> {
                    syncUiState()
                    configViewModel.upWebDavConfig()
                }
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    /** 真正执行备份：路径已确定、可写性已确认 */
    val doBackup: (String) -> Unit = { backupPath ->
        waitDialog.setText(context.getString(R.string.fvd_restoring))
        waitDialog.setOnCancelListener { backupJob?.cancel() }
        waitDialog.show()
        backupJob?.cancel()
        val localOnly = backupLocalOnly
        backupJob = scope.launch {
            try {
                Backup.backupLocked(context, backupPath, localOnly = localOnly) { itemName ->
                    updateWaitDialog(context.getString(R.string.backup), itemName)
                }
                appCtx.toastOnUi(R.string.backup_success)
            } catch (e: Throwable) {
                ensureActive()
                AppLog.put("备份出错\n${e.localizedMessage}", e)
                appCtx.toastOnUi(
                    appCtx.getString(R.string.backup_fail, e.localizedMessage),
                )
            } finally {
                ensureActive()
                waitDialog.dismiss()
            }
        }
    }

    /** 文件型路径走权限申请，授权后再备份 */
    val backupUsePermission: (String) -> Unit = { path ->
        PermissionsCompat.Builder()
            .addPermissions(*Permissions.Group.STORAGE)
            .rationale(R.string.tip_perm_request_storage)
            .onGranted { doBackup(path) }
            .request()
    }

    val backupDir = rememberLauncherForActivityResult(HandleFileContract()) { result ->
        result.uri?.let { uri ->
            if (uri.isContentScheme()) {
                AppConfig.backupPath = uri.toString()
                doBackup(uri.toString())
            } else {
                uri.path?.let { path ->
                    AppConfig.backupPath = path
                    doBackup(path)
                }
            }
        }
    }

    /** 备份入口：没配路径 / 路径不可写时先让用户选目录 */
    val startBackup: (Boolean) -> Unit = { localOnly ->
        backupLocalOnly = localOnly
        val backupPath = AppConfig.backupPath
        if (backupPath.isNullOrEmpty()) {
            backupDir.launch { mode = HandleFileContract.DIR }
        } else if (backupPath.isContentScheme()) {
            scope.launch {
                val canWrite = withContext(IO) {
                    FileDoc.fromDir(backupPath).checkWrite()
                }
                if (canWrite) {
                    doBackup(backupPath)
                } else {
                    backupDir.launch { mode = HandleFileContract.DIR }
                }
            }
        } else {
            backupUsePermission(backupPath)
        }
    }

    /** 从已解压的目录显示恢复文件选择器 */
    val showRestoreSelectorFromPath: (String) -> Unit = { tempPath ->
        // 选择器自身有独立的进度弹窗，这里必须收起等待框，
        // 否则用户取消选择器后「读取备份文件…」会一直留在屏幕上
        waitDialog.dismiss()
        activity?.showDialogFragment(
            RestoreFileSelectorDialogFragment.newInstance(tempPath),
        )
    }

    /** 拉取 WebDAV 上的某个备份包并解压恢复 */
    val restoreWebDav: (String) -> Unit = { name ->
        waitDialog.setText(context.getString(R.string.fvd_downloading))
        waitDialog.show()
        val task = Coroutine.async {
            AppWebDav.downloadAndUnzipBackup(name)
        }.onSuccess {
            if (AppConfig.restoreShowSelector) {
                showRestoreSelectorFromPath(Backup.backupPath)
            } else {
                waitDialog.setText(context.getString(R.string.fvd_restoring))
                val restoreTask = Coroutine.async {
                    Restore.restoreLocked(
                        Backup.backupPath,
                        policy = currentRestorePolicy(),
                    ) { itemName ->
                        updateWaitDialog(context.getString(R.string.restore), itemName)
                    }
                }.onFinally {
                    waitDialog.dismiss()
                }
                waitDialog.setOnCancelListener {
                    restoreTask.cancel()
                }
            }
        }.onError {
            AppLog.put("WebDav恢复出错\n${it.localizedMessage}", it)
            appCtx.toastOnUi(
                context.getString(R.string.fvd_webdav_restore_error, it.localizedMessage),
            )
            waitDialog.dismiss()
        }
        waitDialog.setOnCancelListener {
            task.cancel()
        }
    }

    /** WebDAV 恢复：先拉文件列表再让用户选包 */
    val startRestore: () -> Unit = {
        waitDialog.setText(R.string.loading)
        waitDialog.setOnCancelListener { restoreJob?.cancel() }
        waitDialog.show()
        Coroutine.async {
            restoreJob = coroutineContext[Job]
            val names = withContext(IO) { AppWebDav.getBackupNames() }
            if (AppWebDav.isJianGuoYun && names.size > 700) {
                context.toastOnUi(context.getString(R.string.fvd_jianguoyun_limit))
            }
            if (names.isEmpty()) {
                throw NoStackTraceException("Web dav no back up file")
            }
            currentCoroutineContext().ensureActive()
            withContext(Main) {
                // 名单可能达数百项，改用可搜索的单选弹窗；`onFinally` 会收起等待框
                uiState = uiState.copy(dialog = BackupConfigDialog.RestoreChoice(names))
            }
        }.onError {
            AppLog.put("恢复备份出错WebDavError\n${it.localizedMessage}", it)
            if (activity == null) {
                return@onError
            }
            uiState = uiState.copy(
                dialog = BackupConfigDialog.WebDavError(
                    context.getString(R.string.fvd_webdav_error, it.localizedMessage),
                ),
            )
        }.onFinally {
            waitDialog.dismiss()
        }
    }

    /** 解压本地 zip 到临时目录再列文件供选择 */
    val showRestoreFileSelector: (Uri) -> Unit = { uri ->
        waitDialog.setText(context.getString(R.string.fvd_reading_backup))
        waitDialog.show()
        scope.launch {
            try {
                val tempPath = Backup.backupPath
                FileUtils.delete(tempPath)
                withContext(IO) {
                    context.contentResolver.openInputStream(uri)?.use {
                        ZipUtils.unZipToPath(it, tempPath)
                    }
                }
                showRestoreSelectorFromPath(tempPath)
            } catch (e: Exception) {
                waitDialog.dismiss()
                AppLog.put("读取备份文件出错\n${e.localizedMessage}", e)
                appCtx.toastOnUi(
                    context.getString(R.string.fvd_read_backup_error, e.localizedMessage),
                )
            }
        }
    }

    val restoreDoc = rememberLauncherForActivityResult(HandleFileContract()) { result ->
        result.uri?.let { uri ->
            if (AppConfig.restoreShowSelector) {
                showRestoreFileSelector(uri)
            } else {
                waitDialog.setText(context.getString(R.string.fvd_restoring))
                waitDialog.show()
                val task = Coroutine.async {
                    Restore.restore(appCtx, uri, currentRestorePolicy()) { itemName ->
                        updateWaitDialog(context.getString(R.string.restore), itemName)
                    }
                }.onFinally {
                    waitDialog.dismiss()
                }
                waitDialog.setOnCancelListener {
                    task.cancel()
                }
            }
        }
    }

    /** 本地文件恢复 */
    val restoreFromLocal: () -> Unit = {
        restoreDoc.launch {
            title = context.getString(R.string.select_restore_file)
            mode = HandleFileContract.FILE
            allowExtensions = arrayOf("zip")
        }
    }

    val selectBackupPath = rememberLauncherForActivityResult(HandleFileContract()) { result ->
        result.uri?.let { uri ->
            AppConfig.backupPath = if (uri.isContentScheme()) uri.toString() else uri.path
            syncUiState()
        }
    }

    val restoreOld = rememberLauncherForActivityResult(HandleFileContract()) { result ->
        result.uri?.let { uri ->
            ImportOldData.importUri(appCtx, uri)
        }
    }

    val openRow: (String) -> Unit = { key ->
        when (key) {
            PreferKey.webDavUrl,
            PreferKey.webDavAccount,
            PreferKey.webDavPassword,
            PreferKey.webDavDir,
            PreferKey.webDavDeviceName,
            -> uiState = uiState.copy(dialog = BackupConfigDialog.TextInput(key))

            // 密码明文回显（遮罩显示），与 WebDAV 密码同口径
            PreferKey.backupPassword -> uiState = uiState.copy(
                dialog = BackupConfigDialog.BackupPassword(LocalConfig.password.orEmpty()),
            )

            PreferKey.backupPath -> selectBackupPath.launch { mode = HandleFileContract.DIR }

            PreferKey.restoreIgnore -> {
                syncUiState()
                uiState = uiState.copy(
                    dialog = BackupConfigDialog.BackupIgnore(uiState.ignoreLabels),
                )
            }

            PreferKey.autoBackupTargets -> {
                val labels = listOf(
                    context.getString(R.string.backup_scope_local),
                    context.getString(R.string.backup_scope_webdav),
                )
                uiState = uiState.copy(dialog = BackupConfigDialog.AutoBackupTargets(labels))
            }

            "backup_selector" -> activity?.showDialogFragment(BackupSelectorDialog())

            "book_cache_selector" -> {
                if (!BookCacheSelectorConfig.hasBooksWithCache()) {
                    appCtx.toastOnUi(R.string.no_book_cache)
                } else {
                    BookCacheSelectorActivity.start(context)
                }
            }

            "web_dav_backup" -> startBackup(false)
            "web_dav_restore" -> startRestore()

            "import_old" -> restoreOld.launch { mode = HandleFileContract.DIR }

            "viewBackupInfo" -> activity?.showDialogFragment(
                BackupInfoDialog.newInstance(BackupInfoDialog.Mode.Backup),
            )

            "viewRestoreInfo" -> activity?.showDialogFragment(
                BackupInfoDialog.newInstance(BackupInfoDialog.Mode.Restore),
            )
        }
    }

    /**
     * 长按：备份行 = 仅本地备份；恢复行 = 从本地文件恢复。
     * 旧版是给这两个 preference 挂 `onLongClick`。
     */
    val longClickRow: (String) -> Unit = { key ->
        when (key) {
            "web_dav_backup" -> {
                appCtx.toastOnUi(R.string.backup_local_only)
                startBackup(true)
            }

            "web_dav_restore" -> restoreFromLocal()
        }
    }

    val restorePolicyEntries = stringArrayResource(R.array.restore_policy_entries).toList()
    val restorePolicyValues = stringArrayResource(R.array.restore_policy_values).toList()
    val keepCountEntries = stringArrayResource(R.array.backup_keep_count_entries).toList()
    val keepCountValues = stringArrayResource(R.array.backup_keep_count_values).toList()
    // summaryOverride 不是 @Composable 作用域（它是普通回调），文案必须在这里先解析好
    val passwordUnset = stringResource(R.string.backup_password_unset)
    val scopeLocalLabel = stringResource(R.string.backup_scope_local)
    val scopeCloudLabel = stringResource(R.string.backup_scope_webdav)
    val targetsMasterOff = stringResource(R.string.auto_backup_targets_master_off)
    val targetsNone = stringResource(R.string.auto_backup_targets_none)

    ConfigPageScaffold(
        title = stringResource(R.string.backup_restore),
        onBack = onBack,
        actions = {
            IconButton(onClick = { activity?.showHelp("webDavHelp") }) {
                Icon(imageVector = Icons.Outlined.Help, contentDescription = stringResource(R.string.help))
            }
            IconButton(onClick = { activity?.showDialogFragment<AppLogDialog>() }) {
                Icon(imageVector = Icons.Outlined.Article, contentDescription = stringResource(R.string.log))
            }
        },
    ) {
        ConfigSettingsScreen(
            sections = backupConfigSections,
            onRowClick = openRow,
            onRowLongClick = longClickRow,
            switchChecked = { key ->
                when (key) {
                    PreferKey.syncBookProgress -> uiState.syncBookProgress
                    PreferKey.syncBookProgressPlus -> uiState.syncBookProgressPlus
                    PreferKey.restoreShowSelector -> uiState.restoreShowSelector
                    PreferKey.onlyLatestBackup -> uiState.onlyLatestBackup
                    PreferKey.autoBackup -> uiState.autoBackup
                    PreferKey.preRestoreSnapshot -> uiState.preRestoreSnapshot
                    PreferKey.backupEncrypt -> uiState.backupEncrypt
                    PreferKey.autoCheckNewBackup -> uiState.autoCheckNewBackup
                    else -> false
                }
            },
            onSwitchChange = { key, enabled ->
                // 加密依赖密码：没密码时拒绝开启（行本身已被 rowEnabled 置灰，
                // 这里是防状态过期时的兜底），避免「以为加密了其实是明文上传」
                val canEnable = key != PreferKey.backupEncrypt ||
                    !LocalConfig.password.isNullOrBlank()
                if (canEnable) {
                    context.putPrefBoolean(key, enabled)
                }
                syncUiState()
            },
            // 旧版把当前值写进 summary（地址/账号直接显示，密码显示等长星号）
            summaryOverride = { key ->
                when (key) {
                    PreferKey.webDavUrl ->
                        uiState.webDavUrl.takeIf { it.isNotBlank() }

                    PreferKey.webDavAccount ->
                        uiState.webDavAccount.takeIf { it.isNotBlank() }

                    // 与旧版一致：只按长度打码，不显示明文
                    PreferKey.webDavPassword ->
                        uiState.webDavPassword.takeIf { it.isNotEmpty() }
                            ?.let { "*".repeat(it.length) }

                    PreferKey.webDavDir ->
                        uiState.webDavDir.ifBlank { WebDavDirFallback }

                    PreferKey.webDavDeviceName ->
                        uiState.webDavDeviceName.takeIf { it.isNotBlank() }

                    // 未选备份路径时回落到 XML 里写的说明文案
                    PreferKey.backupPath -> uiState.backupPath.takeIf { it.isNotBlank() }

                    // 备份密码只打码，不回显明文；长度钳到 12 颗星（与上游一致）
                    PreferKey.backupPassword ->
                        uiState.backupPasswordSummary ?: passwordUnset

                    // 自动备份目标：按两个子开关拼出当前实际会备份的目标，避免误以为仍在全量备份
                    PreferKey.autoBackupTargets -> when {
                        !uiState.autoBackup -> targetsMasterOff
                        uiState.autoBackupLocal && uiState.autoBackupCloud ->
                            "$scopeLocalLabel、$scopeCloudLabel"
                        uiState.autoBackupLocal -> scopeLocalLabel
                        uiState.autoBackupCloud -> scopeCloudLabel
                        else -> targetsNone
                    }

                    else -> null
                }
            },
            // 旧 XML 里 syncBookProgressPlus 带 android:dependency="syncBookProgress"；
            // 备份加密同理依赖密码，没密码时上游是「按明文上传」，这里把行置灰避免误解
            rowEnabled = { key ->
                when (key) {
                    PreferKey.syncBookProgressPlus -> uiState.syncBookProgress
                    PreferKey.backupEncrypt -> uiState.backupPasswordSummary != null
                    else -> true
                }
            },
            rowTrailing = { key ->
                when (key) {
                    PreferKey.restorePolicy -> NativeExposedSelect(
                        value = restorePolicyEntries
                            .getOrNull(restorePolicyValues.indexOf(uiState.restorePolicy))
                            .orEmpty(),
                        expanded = expandedChoice == key,
                        onExpandedChange = { expandedChoice = if (it) key else null },
                        modifier = Modifier.widthIn(max = 160.dp),
                        matchAnchorWidth = false,
                    ) { dismiss ->
                        restorePolicyEntries.forEachIndexed { index, label ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                leadingIcon = {
                                    RadioButton(
                                        selected = restorePolicyValues.getOrNull(index) == uiState.restorePolicy,
                                        onClick = null,
                                    )
                                },
                                onClick = {
                                    context.putPrefString(
                                        PreferKey.restorePolicy,
                                        restorePolicyValues.getOrNull(index).orEmpty(),
                                    )
                                    dismiss()
                                    syncUiState()
                                },
                            )
                        }
                    }

                    PreferKey.backupKeepCount -> {
                        // 历史遗留的非法值回落到「不限制」，与 AppConfig 的默认值一致
                        val current = uiState.backupKeepCount.toString()
                        NativeExposedSelect(
                            value = keepCountEntries
                                .getOrNull(keepCountValues.indexOf(current))
                                ?: keepCountEntries.firstOrNull().orEmpty(),
                            expanded = expandedChoice == key,
                            onExpandedChange = { expandedChoice = if (it) key else null },
                            modifier = Modifier.widthIn(max = 160.dp),
                            matchAnchorWidth = false,
                        ) { dismiss ->
                            keepCountEntries.forEachIndexed { index, label ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    leadingIcon = {
                                        RadioButton(
                                            selected = keepCountValues.getOrNull(index) == current,
                                            onClick = null,
                                        )
                                    },
                                    onClick = {
                                        context.putPrefInt(
                                            PreferKey.backupKeepCount,
                                            keepCountValues.getOrNull(index)?.toIntOrNull() ?: 0,
                                        )
                                        dismiss()
                                        syncUiState()
                                    },
                                )
                            }
                        }
                    }
                }
            },
        )
    }

    when (val dialog = uiState.dialog) {
        is BackupConfigDialog.TextInput -> TextInputDialog(
            title = stringResource(textInputTitleRes(dialog.key)),
            initialValue = textInputInitialValue(uiState, dialog.key),
            isPassword = dialog.key == PreferKey.webDavPassword,
            onConfirm = { value ->
                context.putPrefString(dialog.key, value)
                uiState = uiState.copy(dialog = null)
                // 子目录/设备名的展示值来自 AppConfig，写完要重新读一次
                syncUiState()
            },
            onDismissRequest = { uiState = uiState.copy(dialog = null) },
        )

        is BackupConfigDialog.RestoreChoice -> SearchableChoiceDialog(
            title = stringResource(R.string.select_restore_file),
            options = dialog.names,
            // 备份文件名是时间戳，没有「当前选中」的概念
            selectedIndex = -1,
            onSelect = { index ->
                val name = dialog.names.getOrNull(index).orEmpty()
                uiState = uiState.copy(dialog = null)
                if (name.isNotEmpty()) {
                    restoreWebDav(name)
                }
            },
            onDismissRequest = { uiState = uiState.copy(dialog = null) },
        )

        is BackupConfigDialog.WebDavError -> ConfirmDialog(
            title = stringResource(R.string.restore),
            text = dialog.message,
            confirmText = stringResource(R.string.select_file),
            onConfirm = {
                uiState = uiState.copy(dialog = null)
                restoreFromLocal()
            },
            onDismissRequest = { uiState = uiState.copy(dialog = null) },
        )

        is BackupConfigDialog.BackupIgnore -> MultiChoiceDialog(
            title = stringResource(R.string.restore_ignore),
            options = dialog.labels,
            checkedIndices = uiState.ignoreChecked,
            onConfirm = { indices ->
                uiState = uiState.copy(dialog = null)
                BackupConfig.ignoreKeys.indices.forEach { index ->
                    BackupConfig.ignoreConfig[BackupConfig.ignoreKeys[index]] =
                        index in indices
                }
                BackupConfig.saveIgnoreConfig()
            },
            onDismissRequest = { uiState = uiState.copy(dialog = null) },
        )

        // 自动备份目标多选：勾选即时写回两个子开关，摘要随状态刷新
        is BackupConfigDialog.AutoBackupTargets -> MultiChoiceDialog(
            title = stringResource(R.string.auto_backup_targets_title),
            options = dialog.labels,
            checkedIndices = buildSet {
                if (uiState.autoBackupLocal) add(0)
                if (uiState.autoBackupCloud) add(1)
            },
            onConfirm = { indices ->
                context.putPrefBoolean(PreferKey.autoBackupLocal, 0 in indices)
                context.putPrefBoolean(PreferKey.autoBackupCloud, 1 in indices)
                uiState = uiState.copy(dialog = null)
                syncUiState()
            },
            onDismissRequest = { uiState = uiState.copy(dialog = null) },
        )

        // 密码框遮罩回显；留空提交即清除密码
        is BackupConfigDialog.BackupPassword -> TextInputDialog(
            title = stringResource(R.string.backup_password_t),
            initialValue = dialog.initial,
            isPassword = true,
            onConfirm = { value ->
                uiState = uiState.copy(dialog = null)
                // 存 LocalConfig 而非 SharedPreferences：密码不该进 config.xml 备份
                // （BackupConfig.ignorePrefKeys 已把它排除），换机器时重新设即可
                LocalConfig.password = value.ifBlank { null }
                // 清除密码时连带关掉加密开关，否则留一个「已加密」但实际明文上传的死配置
                if (value.isBlank() && context.getPrefBoolean(PreferKey.backupEncrypt)) {
                    context.putPrefBoolean(PreferKey.backupEncrypt, false)
                }
                syncUiState()
            },
            onDismissRequest = { uiState = uiState.copy(dialog = null) },
        )

        null -> Unit
    }
}

/** 把偏好/配置里的真实值对齐进 Compose 状态 */
private fun BackupConfigUiState.refreshed(context: Context): BackupConfigUiState = copy(
    webDavUrl = context.getPrefString(PreferKey.webDavUrl).orEmpty(),
    webDavAccount = context.getPrefString(PreferKey.webDavAccount).orEmpty(),
    webDavPassword = context.getPrefString(PreferKey.webDavPassword).orEmpty(),
    webDavDir = AppConfig.webDavDir.orEmpty(),
    webDavDeviceName = AppConfig.webDavDeviceName.orEmpty(),
    backupPath = context.getPrefString(PreferKey.backupPath).orEmpty(),
    syncBookProgress = context.getPrefBoolean(PreferKey.syncBookProgress, true),
    syncBookProgressPlus = context.getPrefBoolean(PreferKey.syncBookProgressPlus, false),
    restoreShowSelector = context.getPrefBoolean(PreferKey.restoreShowSelector, true),
    onlyLatestBackup = context.getPrefBoolean(PreferKey.onlyLatestBackup, false),
    autoBackup = context.getPrefBoolean(PreferKey.autoBackup, true),
    autoBackupLocal = context.getPrefBoolean(PreferKey.autoBackupLocal, true),
    autoBackupCloud = context.getPrefBoolean(PreferKey.autoBackupCloud, true),
    autoCheckNewBackup = context.getPrefBoolean(PreferKey.autoCheckNewBackup, true),
    restorePolicy = AppConfig.restorePolicyKey,
    preRestoreSnapshot = context.getPrefBoolean(PreferKey.preRestoreSnapshot, true),
    backupEncrypt = context.getPrefBoolean(PreferKey.backupEncrypt, false),
    backupPasswordSummary = LocalConfig.password
        ?.takeIf { it.isNotBlank() }
        ?.let { "*".repeat(it.length.coerceIn(1, 12)) },
    backupKeepCount = context.getPrefInt(PreferKey.backupKeepCount, 0),
    ignoreLabels = BackupConfig.ignoreTitle.toList(),
    ignoreChecked = BackupConfig.ignoreKeys.indices.filter {
        BackupConfig.ignoreConfig[BackupConfig.ignoreKeys[it]] == true
    }.toSet(),
)

/**
 * 当前恢复策略。
 *
 * 旧版每次恢复都弹框问「合并还是覆盖」，上游改成持久化设置（[PreferKey.restorePolicy]），
 * 这里读持久化值；`Restore` 的默认参数也是它，显式传是为了让调用点自解释。
 */
private fun currentRestorePolicy(): RestorePolicy = RestorePolicy.fromKey(AppConfig.restorePolicyKey)

/** 子目录未设置时的兜底值，与旧版 `upPreferenceSummary` 里的 "legado" 一致 */
private const val WebDavDirFallback = "legado"

/** 文本输入弹窗的标题 */
private fun textInputTitleRes(key: String): Int = when (key) {
    PreferKey.webDavUrl -> R.string.web_dav_url
    PreferKey.webDavAccount -> R.string.web_dav_account
    PreferKey.webDavPassword -> R.string.web_dav_pw
    PreferKey.webDavDir -> R.string.sub_dir
    else -> R.string.webdav_device_name
}

/**
 * 文本输入弹窗的初值。
 *
 * 子目录与设备名沿用旧版的口径：预填的是 `AppConfig` 里那份（可能已是完整路径），
 * 而不是偏好里存的原始值——这两项旧版就是靠 `setOnBindEditTextListener` 覆盖初值的。
 */
private fun textInputInitialValue(state: BackupConfigUiState, key: String): String = when (key) {
    PreferKey.webDavUrl -> state.webDavUrl
    PreferKey.webDavAccount -> state.webDavAccount
    PreferKey.webDavPassword -> state.webDavPassword
    PreferKey.webDavDir -> state.webDavDir
    else -> state.webDavDeviceName
}

/**
 * 单行文本输入弹窗。
 *
 * 取代旧版 `EditTextPreference` 弹出的 `EditTextPreferenceDialog`：那是 preference 体系
 * 专用的 DialogFragment，Compose 化后没有 preference 对象可挂，因此用原生 AlertDialog + 输入框重做。
 * 密码框只遮罩显示，回传的仍是明文。
 */
@Composable
private fun TextInputDialog(
    title: String,
    initialValue: String,
    isPassword: Boolean,
    onConfirm: (String) -> Unit,
    onDismissRequest: () -> Unit,
) {
    var value by remember { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = {
            Text(text = title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
        },
        text = {
            M3Input(
                value = value,
                onValueChange = { value = it },
                isPassword = isPassword,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(text = stringResource(R.string.cancel))
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(value) },
            ) {
                Text(text = stringResource(R.string.confirm))
            }
        },
    )
}
