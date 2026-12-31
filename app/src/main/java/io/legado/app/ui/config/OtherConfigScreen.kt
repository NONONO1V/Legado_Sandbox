package io.legado.app.ui.config

import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.annotation.ArrayRes
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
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
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jeremyliao.liveeventbus.LiveEventBus
import io.legado.app.R
import io.legado.app.constant.EventBus
import io.legado.app.constant.PreferKey
import io.legado.app.help.AppFreezeMonitor
import io.legado.app.help.DispatchersMonitor
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.LocalConfig
import io.legado.app.model.CheckSource
import io.legado.app.model.ImageProvider
import io.legado.app.service.WebService
import io.legado.app.ui.blockrule.BlockRuleConfigDialog
import io.legado.app.ui.config.compose.ConfigPageScaffold
import io.legado.app.ui.config.compose.ConfigRow
import io.legado.app.ui.config.compose.ConfigRowKind
import io.legado.app.ui.config.compose.ConfigSection
import io.legado.app.ui.config.compose.ConfigSettingsScreen
import io.legado.app.ui.debuglog.DebugFloatingBallManager
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.shared.SharedReceiverActivity
import io.legado.app.ui.widget.components.M3MenuChoiceIcon
import io.legado.app.ui.widget.components.M3Select
import io.legado.app.ui.shwidget.CodeInputDialog
import io.legado.app.ui.shwidget.ConfirmDialog
import io.legado.app.ui.shwidget.NumberPickerDialog
import io.legado.app.ui.shwidget.TextInputDialog
import io.legado.app.ui.upload.DirectLinkUploadActivity
import io.legado.app.ui.video.config.SettingsDialog
import io.legado.app.utils.LogUtils
import io.legado.app.utils.defaultSharedPreferences
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.getPrefString
import io.legado.app.utils.isJsonObject
import io.legado.app.utils.postEvent
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.putPrefString
import io.legado.app.utils.removePref
import io.legado.app.utils.restart
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import splitties.init.appCtx
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text

/**
 * 「其它设置」页状态。
 *
 * 这一页有 50+ 项，逐项列状态字段会把 `copy` 写成一堵墙，所以把"逐项"的东西收成三张表：
 * 开关的选中集、动态副标题、列表项的当前值。静态的行定义见 [buildSections]。
 */
data class OtherConfigUiState(
    /** 处于开启状态的开关行 key 集合；不在集合里即视为关闭 */
    val enabledSwitches: Set<String> = emptySet(),
    /** 动态副标题，按 key 索引（数值项要显示"当前 = N"，token 要打码） */
    val summaries: Map<String, String> = emptyMap(),
    /** 列表型偏好的当前值，按 key 索引，用来算弹窗里的选中项 */
    val selectedValues: Map<String, String> = emptyMap(),
    /** 「仅更新已读」只在自动刷新书架的开关打开时才出现（旧版用 `isVisible` 控制） */
    val onlyUpdateReadVisible: Boolean = false,
    /** 页内搜索关键词；由 `ConfigPageScaffold` 顶栏下的搜索框驱动 */
    val filterQuery: String = "",
    val dialog: OtherConfigDialog? = null,
)

/**
 * 本页需要 Compose 渲染的弹窗。
 *
 * 全部走 `uiState.dialog` 声明式显隐——旧版这些都是宿主直接 `alert { }` / `selector { }`
 * 拉起的 View 弹窗（`DialogEditTextBinding` / `DialogEditCodeBinding` / `NumberPickerDialog`），
 * 样式接不住主题，现已统一改用 shwidget 层的 [TextInputDialog] / [CodeInputDialog] /
 * [NumberPickerDialog]。
 *
 * 剩下这几类仍是独立 DialogFragment、由本页直接拉起，不需要在这里登记：
 * 视频设置（`SettingsDialog`）、屏蔽规则（`BlockRuleConfigDialog`）、
 * 检查书源（`CheckSourceConfig`）、目录选择（`HandleFileContract`）。
 */
sealed interface OtherConfigDialog {

    /**
     * 文本输入：用户代理 / Web 服务 token / 本地密码。
     *
     * [multiline] 为 true 时走多行输入框（[TextInputDialog] 内部换多行输入框）：
     * 用户代理是一串很长的值，单行框里看不全、也不好改，故该行传 true；
     * token / 本地密码保持单行。
     */
    data class TextInput(
        val key: String,
        val title: String,
        val initialValue: String,
        val placeholder: String? = null,
        val isPassword: Boolean = false,
        val multiline: Boolean = false,
    ) : OtherConfigDialog

    /** JSON 代码编辑：自定义 hosts */
    data object CustomHosts : OtherConfigDialog

    /** 数值选择，[key] 为对应偏好键 */
    data class NumberPicker(
        val key: String,
        val title: String,
        val value: Int,
        val minValue: Int,
        val maxValue: Int,
    ) : OtherConfigDialog

    /** 二次确认：清缓存 / 压缩数据库 / 清 WebView 数据 / 需重启应用 */
    data class Confirm(
        val key: ConfirmKey,
        val title: String,
        val message: String?,
        val confirmText: String,
        val dismissText: String? = null,
        val destructive: Boolean = false,
    ) : OtherConfigDialog
}

/** 二次确认弹窗的语义分类，决定确认后执行什么副作用 */
enum class ConfirmKey {
    ClearCache,
    ShrinkDatabase,
    ClearWebViewData,
    RestartApp,
}

/**
 * 列表型偏好的候选项来源（标题 + 两个平行数组）。
 *
 * 旧 XML 用的是 `app:entries` / `app:entryValues` 自定义属性，数组本身是同一批，
 * 这里按普通 `string-array` 读取。
 */
private data class ListChoiceSpec(
    @StringRes val titleRes: Int,
    @ArrayRes val entriesRes: Int,
    @ArrayRes val valuesRes: Int,
)

private val listChoiceSpecs = mapOf(
    PreferKey.language to ListChoiceSpec(
        titleRes = R.string.language,
        entriesRes = R.array.language,
        valuesRes = R.array.language_value,
    ),
    PreferKey.clipboardImportMode to ListChoiceSpec(
        titleRes = R.string.clipboard_import_mode,
        entriesRes = R.array.clipboard_import_mode_entries,
        valuesRes = R.array.clipboard_import_mode_values,
    ),
)

/**
 * 行定义：key 沿用原偏好键，行为与旧版 `pref_config_other.xml` 一致；
 * 原先只有「主界面 / 增强功能 / 其它设置」三组，后两组分别塞了 9 项与 34 项，
 * 导入、调试、音频、网络、缓存混在一起。这里按功能重新分组并重排顺序：
 * 通用设置 → 主界面 → 阅读与显示 → 音频与视频 → 网络与连接 → Web 服务 →
 * 书源与规则 → 缓存与存储 → 调试与日志；只调整归属与排列，不增删任何项。
 *
 * 旧 XML 里所有项都没有配图标，这里保持一致（行首图标留 `null` 不占位）。
 *
 * @param onlyUpdateReadVisible 是否展示「仅更新已读」行
 */
private fun buildSections(onlyUpdateReadVisible: Boolean) = listOf(
    ConfigSection(
        titleRes = R.string.general_settings,
        rows = listOf(
            ConfigRow(
                key = PreferKey.language,
                titleRes = R.string.language,
                kind = ConfigRowKind.Select,
            ),
            ConfigRow(
                key = PreferKey.autoUpdateVariant,
                titleRes = R.string.auto_update,
                summaryRes = R.string.auto_update_summary,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.clipboardImportMode,
                titleRes = R.string.clipboard_import_mode,
                summaryRes = R.string.clipboard_import_mode_summary,
                kind = ConfigRowKind.Select,
            ),
            ConfigRow(
                key = PreferKey.processText,
                titleRes = R.string.add_to_text_context_menu_t,
                summaryRes = R.string.add_to_text_context_menu_s,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.mdLinkInnerBrowser,
                titleRes = R.string.md_link_inner_browser,
                summaryRes = R.string.md_link_inner_browser_summary,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.autoClearExpired,
                titleRes = R.string.auto_clear_expired,
                summaryRes = R.string.auto_clear_expired_summary,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = "localPassword",
                titleRes = R.string.set_local_password,
                summaryRes = R.string.set_local_password_summary,
            ),
        ),
    ),
    ConfigSection(
        titleRes = R.string.main_activity,
        rows = listOfNotNull(
            ConfigRow(
                key = PreferKey.autoRefresh,
                titleRes = R.string.pt_auto_refresh,
                summaryRes = R.string.ps_auto_refresh,
                kind = ConfigRowKind.Switch,
            ),
            if (onlyUpdateReadVisible) {
                ConfigRow(
                    key = PreferKey.onlyUpdateRead,
                    titleRes = R.string.only_update_read,
                    summaryRes = R.string.ps_only_update_read,
                    kind = ConfigRowKind.Switch,
                ),
            } else {
                null
            },
            ConfigRow(
                key = PreferKey.defaultToRead,
                titleRes = R.string.pt_default_read,
                summaryRes = R.string.ps_default_read,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.showAddToShelfAlert,
                titleRes = R.string.show_add_to_shelf_alert_title,
                summaryRes = R.string.show_add_to_shelf_alert_summary,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.showMangaUi,
                titleRes = R.string.show_manga_ui,
                kind = ConfigRowKind.Switch,
            ),
        ),
    ),
    ConfigSection(
        titleRes = R.string.other_config_section_reading,
        rows = listOf(
            ConfigRow(
                key = PreferKey.tocPartialLoad,
                titleRes = R.string.pt_toc_partial_load,
                summaryRes = R.string.ps_toc_partial_load,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.tocPartialLoadInterval,
                titleRes = R.string.pt_toc_partial_load_interval,
            ),
            ConfigRow(
                key = PreferKey.replaceEnableDefault,
                titleRes = R.string.replace_enable_default_t,
                summaryRes = R.string.replace_enable_default_s,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.antiAlias,
                titleRes = R.string.anti_alias,
                summaryRes = R.string.pref_anti_alias_summary,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.preDownloadNum,
                titleRes = R.string.pre_download,
            ),
            ConfigRow(
                key = PreferKey.backwardPreDownloadNum,
                titleRes = R.string.backward_pre_download,
            ),
        ),
    ),
    ConfigSection(
        titleRes = R.string.other_config_section_media,
        rows = listOf(
            ConfigRow(
                key = "mediaButtonOnExit",
                titleRes = R.string.media_button_on_exit_title,
                summaryRes = R.string.media_button_on_exit_summary,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.readAloudByMediaButton,
                titleRes = R.string.read_aloud_by_media_button_title,
                summaryRes = R.string.read_aloud_by_media_button_summary,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.ignoreAudioFocus,
                titleRes = R.string.ignore_audio_focus_title,
                summaryRes = R.string.ignore_audio_focus_summary,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.videoSetting,
                titleRes = R.string.video_setting,
                summaryRes = R.string.video_setting_summary,
            ),
        ),
    ),
    ConfigSection(
        titleRes = R.string.other_config_section_network,
        rows = listOf(
            ConfigRow(
                key = PreferKey.userAgent,
                titleRes = R.string.user_agent,
            ),
            ConfigRow(
                key = PreferKey.customHosts,
                titleRes = R.string.custom_hosts,
                summaryRes = R.string.custom_hosts_summary,
            ),
            ConfigRow(
                key = PreferKey.cronet,
                titleRes = R.string.cronet,
                summaryRes = R.string.pref_cronet_summary,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.unsafeSsl,
                titleRes = R.string.unsafe_ssl_title,
                summaryRes = R.string.unsafe_ssl_summary,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.threadCount,
                titleRes = R.string.threads_num_title,
            ),
        ),
    ),
    ConfigSection(
        titleRes = R.string.web_service,
        rows = listOf(
            ConfigRow(
                key = PreferKey.webPort,
                titleRes = R.string.web_port_title,
            ),
            ConfigRow(
                key = PreferKey.webServiceWakeLock,
                titleRes = R.string.web_service_wake_lock,
                summaryRes = R.string.web_service_wake_lock_summary,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.webServiceAuthEnabled,
                titleRes = R.string.web_service_auth_title,
                summaryRes = R.string.web_service_auth_summary,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.webServiceToken,
                titleRes = R.string.web_service_token_title,
                summaryRes = R.string.web_service_token_summary,
            ),
        ),
    ),
    ConfigSection(
        titleRes = R.string.other_config_section_source,
        rows = listOf(
            ConfigRow(
                key = "blockRuleManage",
                titleRes = R.string.block_rule_manage,
                summaryRes = R.string.block_rule_manage_summary,
            ),
            ConfigRow(
                key = PreferKey.checkSource,
                titleRes = R.string.check_source_config,
            ),
            ConfigRow(
                key = PreferKey.uploadRule,
                titleRes = R.string.direct_link_upload_rule,
                summaryRes = R.string.direct_link_upload_rule_summary,
            ),
            ConfigRow(
                key = PreferKey.sourceEditMaxLine,
                titleRes = R.string.source_edit_text_max_line,
            ),
        ),
    ),
    ConfigSection(
        titleRes = R.string.other_config_section_storage,
        rows = listOf(
            ConfigRow(
                key = PreferKey.defaultBookTreeUri,
                titleRes = R.string.book_tree_uri_t,
                summaryRes = R.string.book_tree_uri_s,
            ),
            ConfigRow(
                key = PreferKey.bitmapCacheSize,
                titleRes = R.string.bitmap_cache_size,
            ),
            ConfigRow(
                key = PreferKey.imageRetainNum,
                titleRes = R.string.image_retain_number,
            ),
            ConfigRow(
                key = PreferKey.cleanCache,
                titleRes = R.string.clear_cache,
                summaryRes = R.string.clear_cache_summary,
            ),
            ConfigRow(
                key = PreferKey.clearWebViewData,
                titleRes = R.string.clear_webview_data,
                summaryRes = R.string.clear_webview_data_summary,
            ),
            ConfigRow(
                key = PreferKey.shrinkDatabase,
                titleRes = R.string.shrink_database,
                summaryRes = R.string.shrink_database_summary,
            ),
        ),
    ),
    ConfigSection(
        titleRes = R.string.other_config_section_debug,
        rows = listOf(
            ConfigRow(
                key = PreferKey.debugMode,
                titleRes = R.string.debug_mode,
                summaryRes = R.string.debug_mode_summary,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.debugLogFloatingBall,
                titleRes = R.string.debug_log_floating_ball,
                summaryRes = R.string.debug_log_floating_ball_summary,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.verboseUpdateLog,
                titleRes = R.string.verbose_update_log,
                summaryRes = R.string.verbose_update_log_summary,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.copyCrashLog,
                titleRes = R.string.copy_crash_log_title,
                summaryRes = R.string.copy_crash_log_summary,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.recordLog,
                titleRes = R.string.record_log,
                summaryRes = R.string.record_debug_log,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.recordHeapDump,
                titleRes = R.string.record_heap_dump_t,
                summaryRes = R.string.record_heap_dump_s,
                kind = ConfigRowKind.Switch,
            ),
        ),
    ),
)

/**
 * 「其它设置」页。
 *
 * 配置各子页里第五个搬出 `ConfigActivity` 的（前四个是精准管理、启动界面样式、封面设置、
 * 主题设置）。与那几页同一口径：平台操作（读写偏好、选目录、弹对话框、跳转、重启）
 * **全部内聚在 Screen 里**，`OtherConfigActivity` 只负责 `finish()`，
 * 因此旧版那套「Screen 抛 `OtherConfigAction` → Fragment 执行」的命令式管道也随之去掉。
 *
 * 平台侧的四处适配：
 * - 偏好监听用 [DisposableEffect] 注册：值可能被别处改写（恢复备份、Web 服务）
 * - 从子页面（检查书源、目录选择）回来要重读一次——`CheckSource.summary` 是从缓存读的，
 *   子页面改了不一定动偏好；用 `repeatOnLifecycle(RESUMED)` 对齐旧版 Fragment 的 `onResume`
 * - 选目录用 `rememberLauncherForActivityResult`：必须在组合里注册，不再靠 requestCode
 * - `showDialogFragment` / `startActivity` 只提供 `AppCompatActivity` 与 `Fragment` 两版，
 *   宿主是 `BaseComposeActivity`（继承 AppCompatActivity），直接取 `LocalContext` 转型；
 *   `viewModel()` 取到的 [ConfigViewModel] 与旧版 `activityViewModels` 是同一个作用域实例
 *
 * @param onBack 返回键：finish 宿主 Activity
 */
@Composable
fun OtherConfigScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? AppCompatActivity
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val configViewModel: ConfigViewModel = viewModel()

    var uiState by remember(context) {
        mutableStateOf(OtherConfigUiState().refreshed(context))
    }
    // 下拉菜单展开状态提升到行级：点整行和点行尾控件都开同一个菜单
    var expandedChoice by remember { mutableStateOf<String?>(null) }

    /** 把偏好/配置里的真实值对齐进 Compose 状态 */
    val syncUiState: () -> Unit = { uiState = uiState.refreshed(context) }

    // 组件是否启用是系统状态，不是偏好；先把真实状态同步进偏好，界面上才不会是假的
    LaunchedEffect(context) {
        context.putPrefBoolean(PreferKey.processText, isProcessTextEnabled(context))
    }

    LaunchedEffect(lifecycleOwner, context) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            syncUiState()
        }
    }

    DisposableEffect(context) {
        val prefs = context.defaultSharedPreferences
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { sharedPreferences, key ->
            // 本页的值也可能来自其它来源（Web 服务、恢复备份、子页面），统一先刷新一次展示；
            // 下面的 when 只负责副作用——同一个键不能出现在两个分支里，否则后一个永远不命中
            syncUiState()
            when (key) {
                PreferKey.threadCount -> postEvent(PreferKey.threadCount, "")

                PreferKey.webPort,
                PreferKey.webServiceAuthEnabled,
                PreferKey.webServiceToken,
                -> {
                    if (WebService.isRun) {
                        WebService.stop(context)
                        WebService.start(context)
                    }
                }

                PreferKey.recordLog -> {
                    AppConfig.recordLog = appCtx.getPrefBoolean(PreferKey.recordLog)
                    LogUtils.upLevel()
                    LogUtils.logDeviceInfo()
                    LiveEventBus.config().enableLogger(AppConfig.recordLog)
                    AppFreezeMonitor.init(appCtx)
                    DispatchersMonitor.init()
                }

                PreferKey.processText -> sharedPreferences?.let {
                    setProcessTextEnable(context, it.getBoolean(key, true))
                }

                // 调试模式变化时发送事件，通知"我的"页面更新调试工具入口显示
                PreferKey.debugMode -> postEvent(EventBus.DEBUG_MODE_CHANGED, true)

                // 调试日志悬浮球开关变化，更新悬浮球显示状态
                PreferKey.debugLogFloatingBall -> {
                    val enabled = sharedPreferences?.getBoolean(key, false) ?: false
                    DebugFloatingBallManager.updateFloatingBallState(enabled)
                }

                // 语言切换要等偏好真正落盘再重启，旧版用 `view?.postDelayed(1000)`，
                // 这里换成协程延时——重启是整个进程的事，与组合是否还在无关
                PreferKey.language -> scope.launch {
                    delay(1000)
                    appCtx.restart()
                }

                // 不安全证书要重启才生效，弹窗走本页统一的 Compose 二次确认
                PreferKey.unsafeSsl -> uiState = uiState.copy(
                    dialog = OtherConfigDialog.Confirm(
                        key = ConfirmKey.RestartApp,
                        title = context.getString(R.string.sure),
                        message = context.getString(R.string.need_restart_app),
                        confirmText = context.getString(R.string.sure),
                    ),
                )
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    val localBookTreeSelect = rememberLauncherForActivityResult(HandleFileContract()) { result ->
        result.uri?.let { treeUri ->
            AppConfig.defaultBookTreeUri = treeUri.toString()
        }
    }

    /** 写文本类设置；留空等于不设（本地密码例外，空串是合法值） */
    val confirmTextValue: (String, String) -> Unit = { key, value ->
        writeTextValue(context, key, value, syncUiState)
        uiState = uiState.copy(dialog = null)
    }

    /** 写数值类设置 */
    val confirmNumberValue: (String, Int) -> Unit = { key, value ->
        writeNumberValue(context, key, value, syncUiState)
        uiState = uiState.copy(dialog = null)
    }

    val openRow: (String) -> Unit = { key ->
        when (key) {
            PreferKey.userAgent -> uiState = uiState.copy(
                dialog = OtherConfigDialog.TextInput(
                    key = key,
                    title = context.getString(R.string.user_agent),
                    initialValue = AppConfig.userAgent,
                    placeholder = context.getString(R.string.user_agent),
                    // 用户代理改用多行输入框：值很长，单行框里看不全、不便编辑
                    multiline = true,
                ),
            )

            PreferKey.customHosts -> uiState = uiState.copy(
                dialog = OtherConfigDialog.CustomHosts,
            )

            PreferKey.videoSetting -> activity?.showDialogFragment(SettingsDialog(context))

            PreferKey.defaultBookTreeUri -> localBookTreeSelect.launch {
                title = context.getString(R.string.select_book_folder)
                mode = HandleFileContract.DIR_SYS
            }

            PreferKey.preDownloadNum -> uiState = uiState.copy(
                dialog = OtherConfigDialog.NumberPicker(
                    key = key,
                    title = context.getString(R.string.pre_download),
                    value = AppConfig.preDownloadNum,
                    minValue = 0,
                    maxValue = 9999,
                ),
            )

            PreferKey.backwardPreDownloadNum -> uiState = uiState.copy(
                dialog = OtherConfigDialog.NumberPicker(
                    key = key,
                    title = context.getString(R.string.backward_pre_download),
                    value = AppConfig.backwardPreDownloadNum,
                    minValue = 0,
                    maxValue = 9999,
                ),
            )

            PreferKey.tocPartialLoadInterval -> uiState = uiState.copy(
                dialog = OtherConfigDialog.NumberPicker(
                    key = key,
                    title = context.getString(R.string.pt_toc_partial_load_interval),
                    value = AppConfig.tocPartialLoadInterval,
                    minValue = 0,
                    maxValue = 60,
                ),
            )

            PreferKey.threadCount -> uiState = uiState.copy(
                dialog = OtherConfigDialog.NumberPicker(
                    key = key,
                    title = context.getString(R.string.threads_num_title),
                    value = AppConfig.threadCount,
                    minValue = 1,
                    maxValue = 999,
                ),
            )

            PreferKey.webPort -> uiState = uiState.copy(
                dialog = OtherConfigDialog.NumberPicker(
                    key = key,
                    title = context.getString(R.string.web_port_title),
                    value = AppConfig.webPort,
                    minValue = 1024,
                    maxValue = 60000,
                ),
            )

            PreferKey.bitmapCacheSize -> uiState = uiState.copy(
                dialog = OtherConfigDialog.NumberPicker(
                    key = key,
                    title = context.getString(R.string.bitmap_cache_size),
                    value = AppConfig.bitmapCacheSize,
                    minValue = 1,
                    maxValue = 1024,
                ),
            )

            PreferKey.imageRetainNum -> uiState = uiState.copy(
                dialog = OtherConfigDialog.NumberPicker(
                    key = key,
                    title = context.getString(R.string.image_retain_number),
                    value = AppConfig.imageRetainNum,
                    minValue = 0,
                    maxValue = 999,
                ),
            )

            PreferKey.sourceEditMaxLine -> uiState = uiState.copy(
                dialog = OtherConfigDialog.NumberPicker(
                    key = key,
                    title = context.getString(R.string.source_edit_text_max_line),
                    value = AppConfig.sourceEditMaxLine,
                    minValue = 10,
                    maxValue = Int.MAX_VALUE,
                ),
            )

            PreferKey.webServiceToken -> uiState = uiState.copy(
                dialog = OtherConfigDialog.TextInput(
                    key = key,
                    title = context.getString(R.string.web_service_token_title),
                    initialValue = AppConfig.webServiceToken,
                    placeholder = context.getString(R.string.web_service_token_title),
                ),
            )

            PreferKey.cleanCache -> uiState = uiState.copy(
                dialog = OtherConfigDialog.Confirm(
                    key = ConfirmKey.ClearCache,
                    title = context.getString(R.string.clear_cache),
                    message = context.getString(R.string.sure_del),
                    confirmText = context.getString(R.string.sure),
                    destructive = true,
                ),
            )

            PreferKey.uploadRule -> with(context) {
                startActivity<DirectLinkUploadActivity>()
            }

            PreferKey.checkSource -> activity?.showDialogFragment<CheckSourceConfig>()

            "blockRuleManage" -> activity?.let {
                val dialog = BlockRuleConfigDialog()
                dialog.sourceUrl = ""
                dialog.allBooks = emptyList()
                it.showDialogFragment(dialog)
            }

            "localPassword" -> uiState = uiState.copy(
                dialog = OtherConfigDialog.TextInput(
                    key = key,
                    title = context.getString(R.string.set_local_password),
                    initialValue = LocalConfig.password.orEmpty(),
                    placeholder = "password",
                    isPassword = true,
                ),
            )

            PreferKey.shrinkDatabase -> uiState = uiState.copy(
                dialog = OtherConfigDialog.Confirm(
                    key = ConfirmKey.ShrinkDatabase,
                    title = context.getString(R.string.shrink_database),
                    // 标题已经说明动作，描述再写一遍「确定」是冗余，这里留空由弹窗省掉 text 槽位
                    message = null,
                    confirmText = context.getString(R.string.sure),
                    destructive = true,
                ),
            )

            PreferKey.clearWebViewData -> uiState = uiState.copy(
                dialog = OtherConfigDialog.Confirm(
                    key = ConfirmKey.ClearWebViewData,
                    title = context.getString(R.string.clear_webview_data),
                    message = context.getString(R.string.sure_del),
                    confirmText = context.getString(R.string.sure),
                    destructive = true,
                ),
            )
        }
    }

    ConfigPageScaffold(
        title = stringResource(R.string.other_setting),
        onBack = onBack,
        searchQuery = uiState.filterQuery,
        onSearchQueryChange = { uiState = uiState.copy(filterQuery = it) },
    ) {
        val sections = remember(uiState.onlyUpdateReadVisible) {
            buildSections(uiState.onlyUpdateReadVisible)
        }

        ConfigSettingsScreen(
            sections = sections,
            onRowClick = { key ->
                // 列表单选走行尾下拉，点整行直接展开下拉
                if (key in listChoiceSpecs) {
                    expandedChoice = key
                } else {
                    openRow(key)
                }
            },
            switchChecked = { key -> key in uiState.enabledSwitches },
            onSwitchChange = { key, enabled ->
                context.putPrefBoolean(key, enabled)
                syncUiState()
            },
            summaryOverride = { key -> uiState.summaries[key] },
            rowTrailing = { key ->
                val spec = listChoiceSpecs[key]
                if (spec != null) {
                    val entries = stringArrayResource(spec.entriesRes).toList()
                    val values = stringArrayResource(spec.valuesRes).toList()
                    val current = uiState.selectedValues[key].orEmpty()
                    M3Select(
                        value = entries.getOrNull(values.indexOf(current)).orEmpty(),
                        expanded = expandedChoice == key,
                        onExpandedChange = { expandedChoice = if (it) key else null },
                        modifier = Modifier.widthIn(max = 160.dp),
                    ) {
                        entries.forEachIndexed { index, label ->
                            DropdownMenuItem(text = { Text(label) }, leadingIcon = { M3MenuChoiceIcon(checked = values.getOrNull(index) == current) }, onClick = {
                                context.putPrefString(key, values.getOrNull(index).orEmpty())
                                expandedChoice = null
                                uiState = uiState.copy(dialog = null)
                                syncUiState()
                            })
                        }
                    }
                }
            },
            filterQuery = uiState.filterQuery,
        )
    }

    when (val dialog = uiState.dialog) {
        is OtherConfigDialog.TextInput -> TextInputDialog(
            title = dialog.title,
            initialValue = dialog.initialValue,
            placeholder = dialog.placeholder,
            isPassword = dialog.isPassword,
            multiline = dialog.multiline,
            onConfirm = { confirmTextValue(dialog.key, it) },
            onDismissRequest = { uiState = uiState.copy(dialog = null) },
        )

        OtherConfigDialog.CustomHosts -> CodeInputDialog(
            title = stringResource(R.string.custom_hosts),
            initialValue = AppConfig.customHosts.orEmpty(),
            onConfirm = { value ->
                // 与旧版一致：不是合法 JSON 就当「没配」而不是报错拦下
                if (value.isJsonObject()) {
                    context.putPrefString(PreferKey.customHosts, value)
                } else {
                    context.removePref(PreferKey.customHosts)
                }
                uiState = uiState.copy(dialog = null)
                syncUiState()
            },
            onDismissRequest = { uiState = uiState.copy(dialog = null) },
        )

        is OtherConfigDialog.NumberPicker -> NumberPickerDialog(
            title = dialog.title,
            value = dialog.value,
            minValue = dialog.minValue,
            maxValue = dialog.maxValue,
            onConfirm = { confirmNumberValue(dialog.key, it) },
            onDismissRequest = { uiState = uiState.copy(dialog = null) },
        )

        is OtherConfigDialog.Confirm -> ConfirmDialog(
            title = dialog.title,
            text = dialog.message,
            confirmText = dialog.confirmText,
            destructive = dialog.destructive,
            dismissText = dialog.dismissText ?: stringResource(R.string.cancel),
            onConfirm = {
                uiState = uiState.copy(dialog = null)
                when (dialog.key) {
                    ConfirmKey.ClearCache -> configViewModel.clearCache()
                    ConfirmKey.ShrinkDatabase -> configViewModel.shrinkDatabase()
                    ConfirmKey.ClearWebViewData -> configViewModel.clearWebViewData()
                    ConfirmKey.RestartApp -> appCtx.restart()
                }
            },
            onDismissRequest = { uiState = uiState.copy(dialog = null) },
        )

        null -> Unit
    }
}

/** 把偏好/配置里的真实值对齐进 Compose 状态 */
private fun OtherConfigUiState.refreshed(context: Context): OtherConfigUiState = copy(
    enabledSwitches = allSwitchKeys.filterTo(mutableSetOf()) { key ->
        context.getPrefBoolean(key, switchDefaultOn.contains(key))
    },
    summaries = buildSummaries(context),
    selectedValues = mapOf(
        PreferKey.language to context.getPrefString(PreferKey.language, "auto").orEmpty(),
        PreferKey.clipboardImportMode to
            context.getPrefString(PreferKey.clipboardImportMode, "ask").orEmpty(),
    ),
    onlyUpdateReadVisible = context.getPrefBoolean(PreferKey.autoRefresh, false),
)

/** 动态副标题：数值项显示「当前 = N」，token 打码，其余取配置值 */
private fun buildSummaries(context: Context): Map<String, String> {
    val summaries = mutableMapOf<String, String>()
    AppConfig.userAgent.takeIf { it.isNotBlank() }?.let {
        summaries[PreferKey.userAgent] = it
    }
    summaries[PreferKey.preDownloadNum] =
        context.getString(R.string.pre_download_s, AppConfig.preDownloadNum.toString())
    summaries[PreferKey.backwardPreDownloadNum] =
        context.getString(
            R.string.backward_pre_download_s,
            AppConfig.backwardPreDownloadNum.toString(),
        )
    summaries[PreferKey.tocPartialLoadInterval] =
        context.getString(
            R.string.ps_toc_partial_load_interval,
            AppConfig.tocPartialLoadInterval.toString(),
        )
    summaries[PreferKey.threadCount] =
        context.getString(R.string.threads_num, AppConfig.threadCount.toString())
    summaries[PreferKey.webPort] =
        context.getString(R.string.web_port_summary, AppConfig.webPort.toString())
    summaries[PreferKey.bitmapCacheSize] =
        context.getString(R.string.bitmap_cache_size_summary, AppConfig.bitmapCacheSize.toString())
    summaries[PreferKey.imageRetainNum] =
        context.getString(R.string.image_retain_number_summary, AppConfig.imageRetainNum.toString())
    summaries[PreferKey.sourceEditMaxLine] =
        context.getString(R.string.source_edit_max_line_summary, AppConfig.sourceEditMaxLine.toString())
    AppConfig.defaultBookTreeUri?.takeIf { it.isNotBlank() }?.let {
        summaries[PreferKey.defaultBookTreeUri] = it
    }
    summaries[PreferKey.checkSource] = CheckSource.summary
    // 与旧版一致：token 只露头尾各 4 位，短的直接全码
    val token = AppConfig.webServiceToken
    summaries[PreferKey.webServiceToken] = if (token.length > 8) {
        "${token.take(4)}****${token.takeLast(4)}"
    } else {
        "****"
    }
    return summaries
}

/**
 * 写文本类设置。
 *
 * 三个输入弹窗的旧行为一致：**留空等于不设**（删掉偏好键而不是写空串），
 * 只有本地密码例外——空串是合法值，且它存在 LocalConfig 而不是 SharedPreferences。
 */
private fun writeTextValue(
    context: Context,
    key: String,
    value: String,
    syncUiState: () -> Unit,
) {
    when (key) {
        PreferKey.userAgent -> {
            if (value.isBlank()) {
                context.removePref(PreferKey.userAgent)
            } else {
                context.putPrefString(PreferKey.userAgent, value)
            }
            syncUiState()
        }

        PreferKey.webServiceToken -> {
            if (value.isBlank()) {
                context.removePref(PreferKey.webServiceToken)
            } else {
                AppConfig.webServiceToken = value
            }
            syncUiState()
        }

        "localPassword" -> LocalConfig.password = value
    }
}

/** 写数值类设置；每个键的落点与副作用都不同，故按 key 分派 */
private fun writeNumberValue(
    context: Context,
    key: String,
    value: Int,
    syncUiState: () -> Unit,
) {
    when (key) {
        PreferKey.preDownloadNum -> AppConfig.preDownloadNum = value
        PreferKey.backwardPreDownloadNum -> AppConfig.backwardPreDownloadNum = value
        PreferKey.tocPartialLoadInterval -> AppConfig.tocPartialLoadInterval = value
        PreferKey.threadCount -> AppConfig.threadCount = value
        PreferKey.webPort -> AppConfig.webPort = value
        PreferKey.imageRetainNum -> AppConfig.imageRetainNum = value
        PreferKey.sourceEditMaxLine -> AppConfig.sourceEditMaxLine = value

        PreferKey.bitmapCacheSize -> {
            AppConfig.bitmapCacheSize = value
            // 缓存尺寸改了要立刻重算 LRU，否则要等下次进阅读页才生效
            ImageProvider.bitmapLruCache.resize(ImageProvider.cacheSize)
        }
    }
    syncUiState()
}

/**
 * 系统「处理文本」入口是否启用。
 *
 * 这是 `PackageManager` 的组件状态而不是偏好值，所以只能问系统要；
 * 首次进页面时用它反写一次偏好（[PreferKey.processText]），界面上才不会显示假的开关。
 */
private fun isProcessTextEnabled(context: Context): Boolean {
    val componentName = ComponentName(context, SharedReceiverActivity::class.java.name)
    return context.packageManager.getComponentEnabledSetting(componentName) !=
        PackageManager.COMPONENT_ENABLED_STATE_DISABLED
}

private fun setProcessTextEnable(context: Context, enable: Boolean) {
    val componentName = ComponentName(context, SharedReceiverActivity::class.java.name)
    context.packageManager.setComponentEnabledSetting(
        componentName,
        if (enable) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        },
        PackageManager.DONT_KILL_APP,
    )
}

/** 本页所有开关行的偏好键 */
private val allSwitchKeys = listOf(
    PreferKey.autoRefresh,
    PreferKey.onlyUpdateRead,
    PreferKey.defaultToRead,
    PreferKey.tocPartialLoad,
    PreferKey.debugMode,
    PreferKey.debugLogFloatingBall,
    PreferKey.verboseUpdateLog,
    PreferKey.copyCrashLog,
    PreferKey.mdLinkInnerBrowser,
    PreferKey.webServiceWakeLock,
    PreferKey.webServiceAuthEnabled,
    PreferKey.cronet,
    PreferKey.unsafeSsl,
    PreferKey.antiAlias,
    PreferKey.replaceEnableDefault,
    "mediaButtonOnExit",
    PreferKey.readAloudByMediaButton,
    PreferKey.ignoreAudioFocus,
    PreferKey.autoClearExpired,
    PreferKey.showAddToShelfAlert,
    PreferKey.autoUpdateVariant,
    PreferKey.showMangaUi,
    PreferKey.processText,
    PreferKey.recordLog,
    PreferKey.recordHeapDump,
)

/** 默认值为 true 的开关（与旧 XML 的 android:defaultValue 一致；autoUpdateVariant 由分叉改为默认关，除外） */
private val switchDefaultOn = setOf(
    PreferKey.copyCrashLog,
    PreferKey.replaceEnableDefault,
    "mediaButtonOnExit",
    PreferKey.autoClearExpired,
    PreferKey.showAddToShelfAlert,
    PreferKey.showMangaUi,
    PreferKey.processText,
)
