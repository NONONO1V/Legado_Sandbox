package io.legado.app.ui.book.read.config

import android.content.DialogInterface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import androidx.annotation.ArrayRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.constant.EventBus
import io.legado.app.constant.PreferKey
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.model.ReadBook
import io.legado.app.ui.book.read.ReadBookActivity
import io.legado.app.ui.book.read.TextMenuConfigDialog
import io.legado.app.ui.book.read.page.provider.ChapterProvider
import io.legado.app.ui.config.compose.ConfigRow
import io.legado.app.ui.config.compose.ConfigRowKind
import io.legado.app.ui.config.compose.ConfigSection
import io.legado.app.ui.config.compose.ConfigSettingsScreen
import io.legado.app.ui.widget.components.M3Select
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.widget.number.InputNumberDialog
import io.legado.app.utils.canvasrecorder.CanvasRecorderFactory
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.getPrefString
import io.legado.app.utils.postEvent
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.putPrefString
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PlaylistAddCheck
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SpaceDashboard
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material.icons.outlined.VisibilityOff

/** 这三个不是偏好键，只是本面板上的跳转入口（沿用旧 XML 的 key） */
private const val CustomPageKey = "customPageKey"
private const val ClickRegionalConfigKey = "clickRegionalConfig"
private const val TextMenuConfigKey = "textMenuConfig"

/** 列表型配置项：文案数组、取值数组、默认值 */
private data class ListPrefSpec(
    @StringRes val titleRes: Int,
    @ArrayRes val entriesRes: Int,
    @ArrayRes val valuesRes: Int,
    val defaultValue: String,
)

/**
 * 阅读界面「更多设置」底部面板。
 *
 * UI 从零用 Compose 写（原来是一个 `PreferenceFragment` + `res/xml/pref_config_read.xml`），
 * **逻辑层完全复用**：配置项仍按 [PreferKey] 读写 SharedPreferences，改完之后的副作用
 * （重建 Activity、刷新排版、通知阅读栏等）仍走原样的一套 [applySideEffect]，
 * 数值选择仍用 `InputNumberDialog`，「自定义翻页按键」仍是 `PageKeyDialog`，
 * 「点击区域配置」仍走 `ReadBookActivity.showClickRegionalConfig()`，但要先关本面板：
 * 那是一整屏半透明浮层，留着这里就会从底下透出来（见 [ClickActionConfigDialog]）。
 *
 * [switchDefaults] 照搬旧 XML 的 `android:defaultValue`——这些默认值各不相
 * （多数是 false，排版那几个是 true），读偏好时必须用同一份，否则未设置过的键会读反。
 */
class MoreConfigDialog : BaseComposeDialogFragment() {

    /** 行尾下拉的展开项，按 key 记一份；null 表示没展开（同一时刻只允许一个） */
    private var expandedChoice: String? by mutableStateOf(null)

    /** 值变化后 +1，让面板重读偏好（开关状态、列表行尾的当前值都要跟着变） */
    private var version by mutableIntStateOf(0)

    /** 系统默认触摸灵敏度阈值：「触摸灵敏度」那行的副标题要显示它 */
    private val slopSquare by lazy { ViewConfiguration.get(requireContext()).scaledTouchSlop }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        (activity as? ReadBookActivity)?.let { it.bottomDialog++ }
        return super.onCreateView(inflater, container, savedInstanceState)
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        (activity as? ReadBookActivity)?.let { it.bottomDialog-- }
    }

    override fun onStart() {
        super.onStart()
        setupFragmentDialogWindow()
    }

    @Composable
    override fun ComposeDialogContent() {
        MoreConfigDialogContent(
            // 「优化渲染」依赖设备的 Canvas 录制能力，不支持时整行不出现（旧版是 removePref）
            sections = buildSections(CanvasRecorderFactory.isSupport),
            onDismiss = { dismiss() },
            onRowClick = ::onRowClick,
            // 下面两个 lambda 都读一次 version 建立订阅：值变化后只有对应行重组，
            // 列表本身不重建，滚动位置得以保留
            switchChecked = { key -> version.let { readSwitch(key) } },
            onSwitchChange = ::writeSwitch,
            summaryOverride = ::summaryOf,
            rowTrailing = { key ->
                val spec = listPrefSpec(key)
                if (spec != null) {
                    val entries = version.let { resources.getStringArray(spec.entriesRes).toList() }
                    val values = version.let { resources.getStringArray(spec.valuesRes).toList() }
                    val current = version.let { getPrefString(key, spec.defaultValue) }
                    val selected = values.indexOf(current)
                    M3Select(
                        value = entries.getOrNull(selected) ?: current.orEmpty(),
                        expanded = expandedChoice == key,
                        onExpandedChange = { expandedChoice = if (it) key else null },
                        modifier = Modifier.widthIn(max = 160.dp),
                    ) {
                        entries.forEachIndexed { index, label ->
                            DropdownMenuItem(text = { Text(label) }, leadingIcon = { RadioButton(selected = index == selected, onClick = {}) }, onClick = { selectListValue(key, index) })
                        }
                    }
                }
            },
        )
    }

    // ---------- 逻辑层：全部沿用旧版 PreferenceFragment 的行为 ----------

    private fun onRowClick(key: String) {
        when (key) {
            CustomPageKey -> PageKeyDialog(requireContext()).show()
            ClickRegionalConfigKey -> {
                // 点击区域设置是整屏半透明浮层，透出来的必须是正文而不是本设置面板：
                // 先关自己再开新窗口，两个窗口不叠（与「界面」页 → 「信息」页同款串联）。
                val host = activity as? ReadBookActivity
                dismissAllowingStateLoss()
                host?.showClickRegionalConfig(returnToMoreConfig = true)
            }
            TextMenuConfigKey ->
                TextMenuConfigDialog().show(childFragmentManager, "textMenuConfig")

            PreferKey.pageTouchSlop -> pickNumber(
                titleRes = R.string.page_touch_slop_dialog_title,
                min = 0,
                max = 9999,
                current = AppConfig.pageTouchSlop,
            ) {
                AppConfig.pageTouchSlop = it
                postEvent(EventBus.UP_CONFIG, arrayListOf(4))
            }

            PreferKey.pageTouchClick -> pickNumber(
                titleRes = R.string.page_touch_click_dialog_title,
                min = 0,
                max = 399,
                current = AppConfig.pageTouchClick,
            ) {
                AppConfig.pageTouchClick = it
                postEvent(EventBus.UP_CONFIG, arrayListOf(12))
            }

            // 触摸翻页速度 50~1000ms，默认 300ms
            PreferKey.touchPageAnimSpeed -> pickNumber(
                titleRes = R.string.touch_page_anim_speed_dialog_title,
                min = 50,
                max = 1000,
                current = AppConfig.touchPageAnimSpeed,
            ) { AppConfig.touchPageAnimSpeed = it }

            // 按键翻页速度 30~500ms，默认 100ms
            PreferKey.keyPageAnimSpeed -> pickNumber(
                titleRes = R.string.key_page_anim_speed_dialog_title,
                min = 30,
                max = 500,
                current = AppConfig.keyPageAnimSpeed,
            ) { AppConfig.keyPageAnimSpeed = it }

            // 列表单选：点整行等价于点行尾选择框，直接展开/收起下拉
            else -> if (listPrefSpec(key) != null) {
                expandedChoice = if (expandedChoice == key) null else key
            }
        }
    }

    /** 数值选择：沿用旧版的取值范围，弹窗换 InputNumberDialog */
    private fun pickNumber(
        @StringRes titleRes: Int,
        min: Int,
        max: Int,
        current: Int,
        onPick: (Int) -> Unit,
    ) {
        InputNumberDialog(requireContext())
            .setTitle(getString(titleRes))
            .setMaxValue(max)
            .setMinValue(min)
            .setValue(current)
            .show {
                onPick(it)
                version++
            }
    }

    /** 行尾下拉选定值：写偏好 + 收起下拉 + 走与其他行一致的副作用 */
    private fun selectListValue(key: String, index: Int) {
        val spec = listPrefSpec(key) ?: return
        val value = resources.getStringArray(spec.valuesRes).getOrNull(index) ?: return
        putPrefString(key, value)
        expandedChoice = null
        applySideEffect(key)
        version++
    }

    private fun readSwitch(key: String): Boolean = getPrefBoolean(key, switchDefaults[key] ?: false)

    private fun writeSwitch(key: String, value: Boolean) {
        putPrefBoolean(key, value)
        applySideEffect(key)
        version++
    }

    /** 行尾显示的当前取值；不是列表型配置则返回 null（不显示） */
    private fun listValueText(key: String): String? {
        val spec = listPrefSpec(key) ?: return null
        val values = resources.getStringArray(spec.valuesRes).toList()
        val entries = resources.getStringArray(spec.entriesRes).toList()
        val current = getPrefString(key, spec.defaultValue)
        val index = values.indexOf(current)
        return entries.getOrNull(index) ?: current
    }

    /** 动态副标题：只有「触摸灵敏度」显示系统默认阈值 */
    private fun summaryOf(key: String): String? = when (key) {
        PreferKey.pageTouchSlop -> getString(R.string.page_touch_slop_summary, slopSquare)
        else -> null
    }

    /**
     * 配置变更后的副作用，与旧版 `onSharedPreferenceChanged` 逐条一致。
     */
    private fun applySideEffect(key: String) {
        when (key) {
            PreferKey.readBodyToLh -> activity?.recreate()

            PreferKey.hideStatusBar -> {
                ReadBookConfig.hideStatusBar = getPrefBoolean(key)
                postEvent(EventBus.UP_CONFIG, arrayListOf(0, 2))
            }

            PreferKey.hideNavigationBar -> {
                ReadBookConfig.hideNavigationBar = getPrefBoolean(key)
                postEvent(EventBus.UP_CONFIG, arrayListOf(0, 2))
            }

            PreferKey.keepLight -> postEvent(key, true)

            PreferKey.textSelectAble -> postEvent(key, getPrefBoolean(key))

            PreferKey.screenOrientation -> (activity as? ReadBookActivity)?.setOrientation()

            PreferKey.textFullJustify,
            PreferKey.textBottomJustify,
            PreferKey.useZhLayout,
            PreferKey.allowPunctAtLineStart,
            PreferKey.adaptSpecialStyle,
            PreferKey.keepBlankLine,
            -> postEvent(EventBus.UP_CONFIG, arrayListOf(5))

            PreferKey.showBrightnessView -> postEvent(key, "")

            PreferKey.expandTextMenu ->
                // 原实现是命令式 `textActionMenu.upMenu()`（跨模块硬转型拿 Activity）。
                // 菜单迁 Compose 后改为状态驱动：宿主读配置决定初始展开态，
                // 并在弹层消隐时复位，故这里只需把配置回传，由宿主重建菜单项。
                // ADR-0006 §3.3；ADR-0005 特征 A+C（硬转型）随之消除。
                (activity as? ReadBookActivity)?.onTextMenuConfigChanged()

            PreferKey.doublePageHorizontal -> {
                ChapterProvider.upLayout()
                ReadBook.loadContent(false)
            }

            PreferKey.showReadTitleAddition,
            PreferKey.readBarStyleFollowPage,
            -> postEvent(EventBus.UPDATE_READ_ACTION_BAR, true)

            PreferKey.progressBarBehavior -> postEvent(EventBus.UP_SEEK_BAR, true)

            PreferKey.noAnimScrollPage -> ReadBook.callBack?.upPageAnim()

            PreferKey.optimizeRender -> {
                ChapterProvider.upStyle()
                ReadBook.callBack?.upPageAnim(true)
                ReadBook.loadContent(false)
            }

            PreferKey.paddingDisplayCutouts -> postEvent(EventBus.UP_CONFIG, arrayListOf(2))
        }
    }

    private companion object {

        /** 列表型配置的定义 */
        fun listPrefSpec(key: String): ListPrefSpec? = when (key) {
            PreferKey.screenOrientation -> ListPrefSpec(
                R.string.screen_direction,
                R.array.screen_direction_title,
                R.array.screen_direction_value,
                "0",
            )

            PreferKey.keepLight -> ListPrefSpec(
                R.string.keep_light,
                R.array.screen_time_out,
                R.array.screen_time_out_value,
                "0",
            )

            PreferKey.doublePageHorizontal -> ListPrefSpec(
                R.string.double_page_horizontal,
                R.array.double_page_title,
                R.array.double_page_value,
                "0",
            )

            PreferKey.progressBarBehavior -> ListPrefSpec(
                R.string.progress_bar_behavior,
                R.array.progress_bar_behavior_title,
                R.array.progress_bar_behavior_value,
                "page",
            )

            PreferKey.clickImgWay -> ListPrefSpec(
                R.string.click_image_way,
                R.array.click_image_way_title,
                R.array.click_image_way_value,
                "0",
            )

            else -> null
        }

        /** 旧 XML 里每个开关的 `android:defaultValue` */
        val switchDefaults: Map<String, Boolean> = mapOf(
            PreferKey.hideStatusBar to false,
            PreferKey.hideNavigationBar to false,
            PreferKey.readBodyToLh to true,
            PreferKey.paddingDisplayCutouts to false,
            PreferKey.useZhLayout to false,
            PreferKey.allowPunctAtLineStart to false,
            PreferKey.textFullJustify to true,
            PreferKey.textBottomJustify to true,
            PreferKey.adaptSpecialStyle to true,
            PreferKey.keepBlankLine to false,
            PreferKey.mouseWheelPage to true,
            PreferKey.volumeKeyPage to true,
            PreferKey.volumeKeyPageOnPlay to false,
            PreferKey.keyPageOnLongPress to false,
            PreferKey.autoChangeSource to true,
            PreferKey.textSelectAble to true,
            PreferKey.expandTextMenu to false,
            PreferKey.showBrightnessView to true,
            PreferKey.noAnimScrollPage to false,
            PreferKey.optimizeRender to false,
            PreferKey.disableReturnKey to false,
            PreferKey.showReadTitleAddition to true,
            PreferKey.readBarStyleFollowPage to false,
        )

        /**
         * 面板内容：按「做什么」切成 5 组，与「我的」页的分组卡片同款
         * （标准分组标题小标题 + 每行行首 Lucide 图标）。
         *
         * 组内顺序沿用旧 XML，跨组重排只改视觉层级；点击与副作用一律按
         * [ConfigRow.key] 分发，与位置无关，所以重排不动逻辑。
         *
         * @param supportOptimizeRender `CanvasRecorderFactory.isSupport`；不支持时不给「优化渲染」行
         */
        fun buildSections(supportOptimizeRender: Boolean): List<ConfigSection> = listOf(
            ConfigSection(
                titleRes = R.string.read_config_group_display,
                rows = listOf(
                    selectRow(PreferKey.screenOrientation, R.string.screen_direction, Icons.Outlined.DesktopWindows),
                    selectRow(PreferKey.keepLight, R.string.keep_light, Icons.Outlined.Schedule),
                    switchRow(PreferKey.hideStatusBar, R.string.pt_hide_status_bar, Icons.Outlined.VisibilityOff),
                    switchRow(PreferKey.hideNavigationBar, R.string.pt_hide_navigation_bar, Icons.Outlined.VisibilityOff),
                    switchRow(PreferKey.readBodyToLh, R.string.read_body_to_lh, Icons.Outlined.GridView),
                    switchRow(
                        PreferKey.paddingDisplayCutouts,
                        R.string.padding_display_cutouts,
                        Icons.Outlined.GridView,
                    ),
                    switchRow(PreferKey.showBrightnessView, R.string.show_brightness_view, Icons.Outlined.LightMode),
                ),
            ),
            ConfigSection(
                titleRes = R.string.read_config_group_layout,
                rows = listOf(
                    selectRow(
                        PreferKey.doublePageHorizontal,
                        R.string.double_page_horizontal,
                        Icons.Outlined.MenuBook,
                    ),
                    selectRow(
                        PreferKey.progressBarBehavior,
                        R.string.progress_bar_behavior,
                        Icons.Outlined.TrendingUp,
                    ),
                    switchRow(PreferKey.useZhLayout, R.string.use_zh_layout, Icons.Outlined.Language),
                    switchRow(
                        PreferKey.allowPunctAtLineStart,
                        R.string.allow_punct_at_line_start,
                        Icons.Outlined.TextFields,
                    ),
                    switchRow(PreferKey.textFullJustify, R.string.text_full_justify, Icons.Outlined.TextFields),
                    switchRow(
                        PreferKey.textBottomJustify,
                        R.string.text_bottom_justify,
                        Icons.Outlined.Download,
                    ),
                    switchRow(PreferKey.adaptSpecialStyle, R.string.adapt_special_style, Icons.Outlined.AutoAwesome),
                    switchRow(PreferKey.keepBlankLine, R.string.keep_blank_line, Icons.Outlined.Article),
                ),
            ),
            ConfigSection(
                titleRes = R.string.read_config_group_page,
                rows = listOf(
                    switchRow(PreferKey.mouseWheelPage, R.string.mouse_wheel_page, Icons.Outlined.SwapVert),
                    switchRow(PreferKey.volumeKeyPage, R.string.volume_key_page, Icons.Outlined.ChevronRight),
                    switchRow(
                        PreferKey.volumeKeyPageOnPlay,
                        R.string.volume_key_page_on_play,
                        Icons.Outlined.PlayArrow,
                    ),
                    switchRow(PreferKey.keyPageOnLongPress, R.string.key_page_on_long_press, Icons.Outlined.Timer),
                    actionRow(
                        PreferKey.pageTouchSlop,
                        R.string.page_touch_slop_title,
                        Icons.Outlined.GpsFixed,
                        R.string.page_touch_slop_summary,
                    ),
                    actionRow(
                        PreferKey.pageTouchClick,
                        R.string.page_touch_click_title,
                        Icons.Outlined.GpsFixed,
                        R.string.page_touch_click_summary,
                    ),
                    actionRow(
                        PreferKey.touchPageAnimSpeed,
                        R.string.touch_page_anim_speed_title,
                        Icons.Outlined.Timer,
                        R.string.page_anim_speed_summary,
                    ),
                    actionRow(
                        PreferKey.keyPageAnimSpeed,
                        R.string.key_page_anim_speed_title,
                        Icons.Outlined.Timer,
                        R.string.page_anim_speed_summary,
                    ),
                    switchRow(
                        PreferKey.noAnimScrollPage,
                        R.string.no_anim_scroll_page,
                        Icons.Outlined.Download,
                    ),
                    selectRow(PreferKey.clickImgWay, R.string.click_image_way, Icons.Outlined.AddPhotoAlternate),
                    actionRow(
                        ClickRegionalConfigKey,
                        R.string.click_regional_config,
                        Icons.Outlined.SpaceDashboard,
                    ),
                    switchRow(PreferKey.disableReturnKey, R.string.disable_return_key, Icons.Outlined.Lock),
                    actionRow(CustomPageKey, R.string.custom_page_key, Icons.Outlined.Settings),
                ),
            ),
            ConfigSection(
                titleRes = R.string.read_config_group_text,
                rows = listOf(
                    switchRow(PreferKey.textSelectAble, R.string.selectText, Icons.Outlined.TextFields),
                    switchRow(PreferKey.expandTextMenu, R.string.expand_text_menu, Icons.Outlined.Checklist),
                    actionRow(TextMenuConfigKey, R.string.text_menu_config, Icons.Outlined.PlaylistAddCheck),
                ),
            ),
            ConfigSection(
                titleRes = R.string.read_config_group_read_bar,
                rows = buildList {
                    add(
                        switchRow(
                            PreferKey.autoChangeSource,
                            R.string.auto_change_source,
                            Icons.Outlined.Refresh,
                        ),
                    )
                    if (supportOptimizeRender) {
                        add(
                            switchRow(
                                PreferKey.optimizeRender,
                                R.string.enable_optimize_render,
                                Icons.Outlined.AutoAwesome,
                            ),
                        )
                    }
                    add(
                        switchRow(
                            PreferKey.showReadTitleAddition,
                            R.string.show_read_title_addition,
                            Icons.Outlined.MenuBook,
                        ),
                    )
                    add(
                        switchRow(
                            PreferKey.readBarStyleFollowPage,
                            R.string.read_bar_style_follow_page,
                            Icons.Outlined.Palette,
                        ),
                    )
                },
            ),
        )

        private fun selectRow(key: String, @StringRes titleRes: Int, icon: ImageVector) = ConfigRow(
            key = key,
            titleRes = titleRes,
            icon = icon,
            kind = ConfigRowKind.Select,
        )

        private fun actionRow(
            key: String,
            @StringRes titleRes: Int,
            icon: ImageVector,
            @StringRes summaryRes: Int? = null,
        ) = ConfigRow(
            key = key,
            titleRes = titleRes,
            icon = icon,
            summaryRes = summaryRes,
        )

        private fun switchRow(key: String, @StringRes titleRes: Int, icon: ImageVector) = ConfigRow(
            key = key,
            titleRes = titleRes,
            icon = icon,
            kind = ConfigRowKind.Switch,
        )
    }
}

/**
 * 阅读界面「更多设置」的内容：贴底面板 + 一屏配置。
 *
 * 外壳用 [FragmentDialogSurface] 的 `bottomAligned` 形态，直接画在 Fragment 窗口里，
 * 不再套底部面板（那会多开一层独立窗口、叠两层遮罩）。圆角、底色、标题行由面板统一，
 * 点遮罩关闭由外壳接管；墨水屏灰阶由弹窗基类挂在窗口 content 上，这里不再处理。
 * 代价是失去底部面板的下拉收起手势与收起动画，关闭走点遮罩 / 返回键。
 *
 * 开关的选中态由 [switchChecked] 每次从偏好里现读，本组件不持有副本。
 * 值变化后靠调用方的 lambda 读一次 State 让**对应行**重组；不要用 `key()` 包住列表，
 * 那会销毁重建整个 LazyColumn，滚动位置丢失（表现就是点一下开关列表跳回顶部）。
 */
@Composable
internal fun MoreConfigDialogContent(
    sections: List<ConfigSection>,
    onDismiss: () -> Unit,
    onRowClick: (String) -> Unit,
    switchChecked: (String) -> Boolean,
    onSwitchChange: (String, Boolean) -> Unit,
    summaryOverride: (String) -> String?,
    rowTrailing: @Composable (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 面板总高交给外壳的 heightFraction（统一 60% 屏高上限），标题行与外壳内边距
    // 都从这 60% 里扣，列表用 weight(1f) 吃掉剩余高度——LazyColumn 因此仍有确定边界。
    // 不能自己按屏比固定列表区高度：再叠外壳 padding 与标题行会超过 80%，被外壳的
    // clamp 裁掉底部一截。
    FragmentDialogSurface(
        onDismiss = onDismiss,
        modifier = modifier,
        bottomAligned = true,
        heightFraction = AppDimens.PANEL_MAX_HEIGHT_FRACTION,
        // 只留一层 12dp：外壳的水平内边距与「我的」页卡片对齐，卡片本身不再额外缩进，
        // 否则 16 + 12 = 28dp 的双重留白会让面板里的卡片明显偏窄。垂直沿用外壳默认档位。
        contentPadding = PaddingValues(
            horizontal = AppDimens.panelHorizontalPadding,
            vertical = AppSpacing.lg,
        ),
        title = stringResource(R.string.read_config),
    ) {
        ConfigSettingsScreen(
            sections = sections,
            onRowClick = onRowClick,
            switchChecked = switchChecked,
            onSwitchChange = onSwitchChange,
            summaryOverride = summaryOverride,
            rowTrailing = rowTrailing,
            modifier = Modifier.weight(1f),
            sectionCardHorizontalPadding = 0.dp,
        )
    }
}
