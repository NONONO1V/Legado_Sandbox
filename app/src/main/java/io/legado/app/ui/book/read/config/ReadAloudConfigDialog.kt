package io.legado.app.ui.book.read.config

import io.legado.app.help.tts.TtsEngineStore
import android.os.Bundle
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.constant.EventBus
import io.legado.app.constant.PreferKey
import io.legado.app.data.appDb
import io.legado.app.service.BaseReadAloudService
import io.legado.app.ui.config.compose.ConfigRow
import io.legado.app.ui.config.compose.ConfigRowKind
import io.legado.app.ui.config.compose.ConfigSection
import io.legado.app.ui.config.compose.ConfigSettingsScreen
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.postEvent
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.showDialogFragment

/** 弹窗高度上限：八行都带副标题，小屏上会顶出屏幕，超过这个比例就让内容区自己滚 */
private const val MaxHeightRatio = 0.8f

/**
 * 朗读配置弹窗。
 *
 * UI 从零用 Compose 写（原来是一个 `PreferenceFragment` + `res/xml/pref_config_aloud.xml`），
 * 逻辑层完全复用：开关值仍按 [PreferKey] 读写 SharedPreferences，「朗读引擎」仍由
 * [ScriptTtsEngineDialog] 选择。
 *
 * [ScriptTtsEngineDialog] 的回调查的是 `parentFragment as? CallBack`，本弹窗用
 * [showDialogFragment] 拉起它，所以 `parentFragment` 正好是这里——实现
 * [ScriptTtsEngineDialog.CallBack] 就能在选完引擎后刷新副标题，与旧版
 * `ReadAloudPreferenceFragment` 的接法一致。
 */
class ReadAloudConfigDialog :
    BaseComposeDialogFragment(),
    ScriptTtsEngineDialog.CallBack {

    /** 「朗读引擎」行的副标题；引擎切换后由 [upSpeakEngineSummary] 刷新 */
    private var ttsEngineSummary by mutableStateOf("")

    /** 值变化后 +1，让面板重读偏好（开关状态与「来电暂停」的置灰都要跟着变） */
    private var version by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ttsEngineSummary = readTtsEngineSummary()
    }

    override fun onStart() {
        super.onStart()
        setupFragmentDialogWindow()
    }

    @Composable
    override fun ComposeDialogContent() {
        ReadAloudConfigDialogContent(
            ttsEngineSummary = ttsEngineSummary,
            onDismiss = { dismiss() },
            onRowClick = { key ->
                when (key) {
                    PreferKey.ttsEngine -> showDialogFragment(ScriptTtsEngineDialog())
                }
            },
            switchChecked = { key ->
                // 读 version 建立订阅：值变化后只有这一行重组，列表滚动位置不变
                version.let { readSwitch(key) }
            },
            onSwitchChange = ::writeSwitch,
            rowEnabled = { key ->
                version.let {
                    // 「来电暂停」只在「忽略音频焦点」打开时才有意义
                    key != PreferKey.pauseReadAloudWhilePhoneCalls ||
                        readSwitch(PreferKey.ignoreAudioFocus)
                }
            },
        )
    }

    override fun upSpeakEngineSummary() {
        ttsEngineSummary = readTtsEngineSummary()
    }

    private fun readSwitch(key: String): Boolean = getPrefBoolean(key)

    private fun writeSwitch(key: String, value: Boolean) {
        putPrefBoolean(key, value)
        when (key) {
            // 这三项在朗读过程中改要立刻生效：重启媒体会话让服务重读配置
            PreferKey.readAloudByPage,
            PreferKey.streamReadAloudAudio,
            PreferKey.readAloudFloatingUi,
            -> if (BaseReadAloudService.isRun) {
                postEvent(EventBus.MEDIA_BUTTON, false)
            }
        }
        // 触发重组：开关值由 switchChecked 现读，不刷新的话 UI 会停在旧值
        version++
    }

    private fun readTtsEngineSummary(): String {
        return TtsEngineStore.activeEngineName() ?: getString(R.string.speak_engine)
    }
}

/** 与旧版 `res/xml/pref_config_aloud.xml` 一一对应，顺序不变 */
private val aloudSections: List<ConfigSection> = listOf(
    ConfigSection(
        // 分组标题不重复：标题已经画在弹窗的标题行上
        titleRes = null,
        rows = listOf(
            ConfigRow(
                key = PreferKey.ignoreAudioFocus,
                titleRes = R.string.ignore_audio_focus_title,
                summaryRes = R.string.ignore_audio_focus_summary,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.pauseReadAloudWhilePhoneCalls,
                titleRes = R.string.pause_read_aloud_while_phone_calls_title,
                summaryRes = R.string.pause_read_aloud_while_phone_calls_summary,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.readAloudWakeLock,
                titleRes = R.string.read_aloud_wake_lock,
                summaryRes = R.string.read_aloud_wake_lock_summary,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.mediaButtonPerNext,
                titleRes = R.string.pref_media_button_per_next,
                summaryRes = R.string.pref_media_button_per_next_summary,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.readAloudByPage,
                titleRes = R.string.read_aloud_by_page,
                summaryRes = R.string.read_aloud_by_page_summary,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.streamReadAloudAudio,
                titleRes = R.string.stream_read_aloud_audio,
                summaryRes = R.string.stream_read_aloud_audio_summary,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.readAloudFloatingUi,
                titleRes = R.string.read_aloud_floating_ui,
                summaryRes = R.string.read_aloud_floating_ui_summary,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.ttsEngine,
                titleRes = R.string.speak_engine,
                // 占位用：真实值由 summaryOverride 给（引擎名会变，写不进资源）
                summaryRes = R.string.speak_engine,
            ),
        ),
    ),
)

/**
 * 朗读配置的内容：标题行 + 一屏开关。
 *
 * 外壳自己做而不是套通用大面板：后者是 `fillMaxHeight(ratio)` 的定高面板，
 * 而这里只有八行，按内容收缩更贴合（与旧版 `setLayout(0.9f, WRAP_CONTENT)` 一致），
 * 只在超过 [MaxHeightRatio] 屏高时才转为内部滚动。
 * 取色、形状、墨水屏灰阶仍与通用 M3 面板同源，在用户眼里是同一个弹窗。
 *
 * 开关的选中态由 [switchChecked] 每次从偏好里现读，本组件不持有副本——
 * 偏好可能在别处被改动（比如从「朗读引擎」子页返回），持副本会与真实值脱节。
 */
@Composable
fun ReadAloudConfigDialogContent(
    ttsEngineSummary: String,
    onDismiss: () -> Unit,
    onRowClick: (String) -> Unit,
    switchChecked: (String) -> Boolean,
    onSwitchChange: (String, Boolean) -> Unit,
    rowEnabled: (String) -> Boolean,
    modifier: Modifier = Modifier,
) {
    FragmentDialogSurface(
        onDismiss = onDismiss,
        modifier = modifier,
        widthFraction = 0.9f,
        maxHeightFraction = MaxHeightRatio,
        // 与「阅读界面设置」同口径：外壳只留一层 12dp，卡片不再额外缩进（原 16+12=28dp）
        contentPadding = PaddingValues(
            horizontal = AppDimens.panelHorizontalPadding,
            vertical = AppSpacing.lg,
        ),
        title = stringResource(R.string.aloud_config),
    ) {
        // ConfigSettingsScreen 内部就是 LazyColumn：自带滚动，不能再套
        // Column(verticalScroll())（无限高度约束会崩）。也别用 key(version) 包它——
        // 那会销毁重建整个列表、滚动状态丢失，「点一下开关跳回顶部」就是这么来的。
        // 要让行跟着值变，靠调用方 lambda 读 version 建立订阅即可（见 ComposeDialogContent）。
        ConfigSettingsScreen(
            sections = aloudSections,
            onRowClick = onRowClick,
            switchChecked = switchChecked,
            onSwitchChange = onSwitchChange,
            rowEnabled = rowEnabled,
            summaryOverride = { key ->
                if (key == PreferKey.ttsEngine) ttsEngineSummary else null
            },
            sectionCardHorizontalPadding = 0.dp,
        )
    }
}
