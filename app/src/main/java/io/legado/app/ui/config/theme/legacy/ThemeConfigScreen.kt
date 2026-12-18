@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.legado.app.ui.config.theme.legacy

import androidx.compose.foundation.layout.Column

import android.content.Context
import android.content.SharedPreferences
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import io.legado.app.R
import io.legado.app.constant.PreferKey
import io.legado.app.help.LauncherIconHelp
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ThemeConfig
import io.legado.app.help.http.addHeaders
import io.legado.app.help.http.newCallResponse
import io.legado.app.help.http.okHttpClient
import io.legado.app.lib.theme.ThemeStateStore
import io.legado.app.model.analyzeRule.AnalyzeUrl
import io.legado.app.ui.config.BottomNavItemsDialog
import io.legado.app.ui.config.BubbleManageActivity
import io.legado.app.ui.config.CoverConfigActivity
import io.legado.app.ui.config.ShareNoteTemplateManageActivity
import io.legado.app.ui.config.WelcomeConfigActivity
import io.legado.app.ui.config.compose.ConfigPageScaffold
import io.legado.app.ui.config.compose.ConfigRow
import io.legado.app.ui.config.compose.ConfigRowKind
import io.legado.app.ui.config.compose.ConfigSection
import io.legado.app.ui.config.compose.ConfigSettingsScreen
import io.legado.app.ui.config.navbar.appearance.NavBarAppearanceSheet
import io.legado.app.ui.config.theme.palette.ThemePaletteActivity
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.widget.number.InputNumberDialog
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.UiFontConfig
import io.legado.app.ui.theme.UiFontLoader
import io.legado.app.ui.theme.UiFontRole
import io.legado.app.ui.widget.components.AppDrawablePainter
import io.legado.app.utils.FileUtils
import io.legado.app.utils.MD5Utils
import io.legado.app.utils.defaultSharedPreferences
import io.legado.app.utils.externalFiles
import io.legado.app.utils.getCompatDrawable
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.getPrefInt
import io.legado.app.utils.getPrefString
import io.legado.app.utils.inputStream
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.putPrefInt
import io.legado.app.utils.putPrefString
import io.legado.app.utils.readUri
import io.legado.app.utils.removePref
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import splitties.init.appCtx
import java.io.File
import java.io.FileOutputStream
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.LightMode

/** 行尾当前启动器图标的预览尺寸 */
private val LauncherIconPreviewSize = 28.dp

/** 图标选择弹窗里每个候选图标的尺寸 */
private val IconChoicePreviewSize = 32.dp

/**
 * 主题设置页状态。
 *
 * 只放**动态**部分：静态的行定义见 [buildSections]，
 * 避免每次状态变化都重建整棵列表结构（与「我的」页 `MySettingsUiState` 同一口径）。
 */
data class ThemeConfigUiState(
    /** 当前启动器图标（`R.array/icons` 里的值），行尾预览用 */
    val launcherIcon: String = "",
    /** 当前书架图标风格（`R.array/bookshelf_icon_style_values` 里的值） */
    val bookshelfIconStyle: String = "",
    /** 界面字号，同时是 `fontScale` 行的副标题 */
    val fontScale: Int = 10,
    /**
     * 三个字体角色各自选了哪个字体文件（仅文件名，展示用）；空串表示用默认字体。
     *
     * 每个角色只选一个文件，导入时固定落在 Normal 档，其余字重由 `fontSynthesis` 合成。
     * 这样设置页不再暴露字重概念，底层 [UiFontConfig] 的多字重结构保持不变——旧配置
     * 仍然读得到，清掉或重选时才收敛成单文件。
     */
    val uiFonts: Map<UiFontRole, String> = emptyMap(),
    /** 全局圆角覆盖档位（-1 表示跟随主题自身的 themeRadius） */
    val themeRadius: Int = -1,
    /** 搜索框是否跟随全局圆角（设置页开关；关闭时使用固定 20dp 胶囊形） */
    val searchFieldFollowRadius: Boolean = false,
    val transparentStatusBar: Boolean = true,
    val immNavigationBar: Boolean = true,
    val enableEInk: Boolean = false,
    /** 启动器图标行是否可见：Android 8.0 以下不支持切换图标，旧版直接把该偏好项摘掉 */
    val showLauncherIcon: Boolean = true,
    val dialog: ThemeConfigDialog? = null,
)

/**
 * 本页的声明式弹窗。
 *
 * 旧实现里「背景图操作」是命令式的 View 弹窗（`context.selector{}`），
 * 迁移后与其它配置页同一口径，全部由 [ThemeConfigUiState.dialog] 持有。
 *
 * 「背景图片虚化」已删除：虚化只由主题槽位 `backgroundImageBlur` 承载，
 * 在「编辑配色 → 壁纸·模糊」里配置，本页不再提供第二个写入口。
 */
sealed interface ThemeConfigDialog {

    /** 启动器图标选择（带图标预览的列表） */
    data object LauncherIcon : ThemeConfigDialog

    /**
     * 界面字体设置：标题 / 正文 / 等宽三个角色收拢到一个弹窗里。
     *
     * 一个角色仍只选一个文件（不再逐字重指定），各角色的选择/清除在弹窗内独立操作。
     */
    data object FontSettings : ThemeConfigDialog

    /**
     * 背景图操作菜单，取代旧版 `context.selector(items)`。
     *
     * [options] 顺序固定：**0 选择图片 / 1 删除**——
     * 删除项只在当前已设置背景图时才拼进去，所以 `options.size == 2` 即代表可删。
     */
    data class BgAction(
        val isNight: Boolean,
        val options: List<String>,
    ) : ThemeConfigDialog
}

/**
 * 行定义：与旧版 `pref_config_theme.xml` 逐项对应，key 沿用原偏好键。
 *
 * 旧 XML 只给 `launcherIcon` 配了图标（且是行尾预览，不是行首图标），
 * 其余项都没有图标，这里保持一致——行首图标留 `null` 不占位。
 */
private fun buildSections(showLauncherIcon: Boolean) = listOf(
    ConfigSection(
        titleRes = R.string.general_settings,
        rows = listOfNotNull(
            if (showLauncherIcon) {
                ConfigRow(
                    key = PreferKey.launcherIcon,
                    titleRes = R.string.change_icon,
                    summaryRes = R.string.change_icon_summary,
                )
            } else {
                null
            },
            ConfigRow(
                key = "welcomeStyle",
                titleRes = R.string.welcome_style,
                summaryRes = R.string.welcome_style_summary,
            ),
            ConfigRow(
                key = PreferKey.transparentStatusBar,
                titleRes = R.string.immersion_status_bar,
                summaryRes = R.string.status_bar_immersion,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.immNavigationBar,
                titleRes = R.string.imm_navigation_bar,
                summaryRes = R.string.imm_navigation_bar_s,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.enableEInk,
                titleRes = R.string.enable_eink_render,
                summaryRes = R.string.enable_eink_render_summary,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.fontScale,
                titleRes = R.string.font_scale,
                summaryRes = R.string.font_scale_summary,
            ),
            ConfigRow(
                key = "uiFontSettings",
                titleRes = R.string.ui_font_settings,
                summaryRes = R.string.ui_font_settings_summary,
            ),
            ConfigRow(
                key = PreferKey.themeRadius,
                titleRes = R.string.theme_radius,
                summaryRes = R.string.theme_radius_s,
                kind = ConfigRowKind.Select,
            ),
            ConfigRow(
                key = PreferKey.searchFieldFollowRadius,
                titleRes = R.string.theme_search_follow_radius,
                summaryRes = R.string.theme_search_follow_radius_s,
                kind = ConfigRowKind.Switch,
            ),
        ),
    ),
    ConfigSection(
        titleRes = R.string.interface_manage,
        rows = listOf(
            ConfigRow(
                key = "applicationThemeManage",
                titleRes = R.string.application_theme_manage,
                summaryRes = R.string.application_theme_summary,
            ),
            ConfigRow(
                key = "bottomNavItems",
                titleRes = R.string.bottom_nav_items,
                summaryRes = R.string.bottom_nav_items_summary,
            ),
            ConfigRow(
                key = "navigationBarManage",
                titleRes = R.string.nav_bar_appearance,
                summaryRes = R.string.nav_bar_appearance_summary,
            ),
            ConfigRow(
                key = "bubbleManage",
                titleRes = R.string.bubble_manage,
                summaryRes = R.string.bubble_manage_summary,
            ),
        ),
    ),
    ConfigSection(
        titleRes = R.string.other_settings,
        rows = listOf(
            ConfigRow(
                key = "coverConfig",
                titleRes = R.string.cover_config,
                summaryRes = R.string.cover_config_summary,
            ),
            ConfigRow(
                key = "shareNoteTemplateManage",
                titleRes = R.string.share_note_template_manage,
                summaryRes = R.string.share_note_template_manage_summary,
            ),
            ConfigRow(
                key = PreferKey.bookshelfIconStyle,
                titleRes = R.string.bookshelf_icon_style,
                summaryRes = R.string.bookshelf_icon_style_summary,
                kind = ConfigRowKind.Select,
            ),
        ),
    ),
)

/**
 * 主题设置页。
 *
 * 配置各子页里第四个搬出 `ConfigActivity` 的（前三个是精准管理、启动界面样式、封面设置）。
 * 与那三页同一口径：平台操作（读写偏好、选图/选字体、弹对话框、跳转、重建界面）
 * **全部内聚在 Screen 里**，宿主 `ThemeConfigActivity` 只负责 `finish()`，
 * 因此旧版那套「Screen 抛 `ThemeConfigAction` → Fragment 执行」的管道去掉了。
 *
 * 平台侧的五处适配：
 * - 偏好监听用 [DisposableEffect] 注册。**副作用只挂在这里**，动作里不再写一遍——
 *   写入偏好本身就会回调监听，两边都写会让界面重建跑两次
 * - 从子页面（主题管理、图标画廊等）回来要重读一次：用 `repeatOnLifecycle(RESUMED)`
 *   对齐旧版 Fragment 的 `onResume`
 * - 两个文件选择器用 `rememberLauncherForActivityResult`：旧版靠 requestCode 区分日夜背景图
 *   与字体角色，改用 [pendingBgIsNight] / [pendingFontRole]
 * - `readUri` / `showDialogFragment` 只提供 `AppCompatActivity` / `Fragment` 两个版本，
 *   宿主是 `BaseComposeActivity`，取 `LocalContext` 转型即可
 * - 底栏抽屉的开关状态用 `rememberSaveable` 而不是 `remember`：旧版放在 Fragment 字段上
 *   就是为了扛配置变更，这里靠 Bundle 恢复，同样不会被重建无声收起
 *
 * @param onBack 返回键：finish 宿主 Activity
 */
@Composable
fun ThemeConfigScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? AppCompatActivity
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    var uiState by remember(context) {
        mutableStateOf(ThemeConfigUiState().refreshed(context))
    }

    /**
     * 「底栏外观」抽屉是否打开。
     *
     * 收起动画播完才置 false（由 [NavBarAppearanceSheet] 的 `onDismiss` 触发），
     * 否则看到的是瞬关没有动画——底部面板对调用方的硬要求。
     */
    var navBarSheetOpen by rememberSaveable { mutableStateOf(false) }

    /** 选背景图时是日间还是夜间（旧版用 requestCode 回传） */
    var pendingBgIsNight by remember { mutableStateOf<Boolean?>(null) }

    /** 字体文件选择器返回时，记下这次是给哪个角色选的 */
    var pendingFontRole by remember { mutableStateOf<UiFontRole?>(null) }

    /** 把偏好里的真实值对齐进 Compose 状态 */
    val syncUiState: () -> Unit = { uiState = uiState.refreshed(context) }

    LaunchedEffect(lifecycleOwner, context) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            syncUiState()
        }
    }

    DisposableEffect(context) {
        val prefs = context.defaultSharedPreferences
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            // 值也可能来自其它来源（恢复备份、Web 服务），统一先刷新一次展示；
            // 下面的 when 只负责副作用，且**只在监听里做**——动作里再写一遍会重建两次
            syncUiState()
            when (key) {
                PreferKey.launcherIcon -> LauncherIconHelp.changeIcon(context.getPrefString(key))
                PreferKey.transparentStatusBar,
                PreferKey.immNavigationBar,
                PreferKey.bookshelfIconStyle,
                PreferKey.themeRadius,
                PreferKey.searchFieldFollowRadius,
                -> recreateActivities()

                PreferKey.enableEInk -> {
                    // 墨水屏渲染开关：色板按当前日夜重新推导，随后重建界面生效。
                    // 旧版这里套了一层 `view?.post`，那只是为了等 Fragment 的 view 可用；
                    // 偏好回调本来就在主线程，直接执行即可
                    ThemeConfig.applyTheme(context)
                    recreateActivities()
                }
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    val selectImage = rememberLauncherForActivityResult(HandleFileContract()) { result ->
        val isNight = pendingBgIsNight ?: return@rememberLauncherForActivityResult
        val uri = result.uri ?: return@rememberLauncherForActivityResult
        pendingBgIsNight = null
        setBgFromUri(
            context = context,
            activity = activity,
            scope = scope,
            uri = uri,
            preferenceKey = if (isNight) PreferKey.bgImageN else PreferKey.bgImage,
        ) {
            upTheme(context, isNight)
        }
    }

    val selectFontFile = rememberLauncherForActivityResult(HandleFileContract()) { result ->
        val role = pendingFontRole
        pendingFontRole = null
        val uri = result.uri
        if (role != null && uri != null) {
            importFontFile(context, role, uri) { syncUiState() }
        }
    }

    /** 打开字体文件选择器，只允许 .ttf / .otf */
    val openFontPicker: (UiFontRole) -> Unit = { role ->
        pendingFontRole = role
        selectFontFile.launch {
            mode = HandleFileContract.FILE
            allowExtensions = arrayOf("ttf", "otf")
            title = context.getString(fontTitleRes(role))
        }
    }

    val launchSelectBgImage: (Boolean) -> Unit = { isNight ->
        pendingBgIsNight = isNight
        selectImage.launch {
            // 旧版靠 requestCode 区分日夜，现在由 pendingBgIsNight 承担，这里只选模式
            mode = HandleFileContract.IMAGE
        }
    }

    /**
     * 背景图操作菜单：虚化调节 / 选择图片 / 删除（仅在已设置时出现）。
     *
     * 取代旧版 `context.selector(items)`——那是个 View 弹窗，接不住主题。
     */
    val selectBgAction: (Boolean) -> Unit = { isNight ->
        val bgKey = if (isNight) PreferKey.bgImageN else PreferKey.bgImage
        val options = mutableListOf(
            context.getString(R.string.select_image),
        )
        if (!context.getPrefString(bgKey).isNullOrEmpty()) {
            options.add(context.getString(R.string.delete))
        }
        uiState = uiState.copy(dialog = ThemeConfigDialog.BgAction(isNight, options))
    }

    val openRow: (String) -> Unit = { key ->
        when (key) {
            PreferKey.launcherIcon ->
                uiState = uiState.copy(dialog = ThemeConfigDialog.LauncherIcon)

            "uiFontSettings" -> uiState = uiState.copy(dialog = ThemeConfigDialog.FontSettings)

            // 字号用 ± 步进 + 范围提示的数值输入弹窗（与视频设置等口径一致），
            // 并在数值下方显示默认值 10（100%）；恢复默认按钮直接写回 10
            PreferKey.fontScale -> InputNumberDialog(context)
                .setTitle(context.getString(R.string.font_scale))
                .setMinValue(8)
                .setMaxValue(16)
                .setValue(context.getPrefInt(PreferKey.fontScale, 10))
                .setCustomButton(R.string.restore_default) {
                    context.putPrefInt(PreferKey.fontScale, 10)
                    recreateActivities()
                }
                .show { value ->
                    context.putPrefInt(PreferKey.fontScale, value)
                    recreateActivities()
                }

            PreferKey.bgImage -> selectBgAction(false)
            PreferKey.bgImageN -> selectBgAction(true)

            else -> with(context) {
                when (key) {
                    "applicationThemeManage" -> startActivity<ThemePaletteActivity>()
                    "coverConfig" -> startActivity<CoverConfigActivity>()
                    "shareNoteTemplateManage" -> startActivity<ShareNoteTemplateManageActivity>()

                    // 【底栏项目】：显示哪些页面 + 排序 + 默认主页，一个弹窗搞定
                    "bottomNavItems" -> activity?.showDialogFragment(BottomNavItemsDialog())

                    // 底栏外观：原是独立 Activity 全屏页，现改为在本页内弹底部抽屉（底部面板）
                    "navigationBarManage" -> navBarSheetOpen = true

                    "bubbleManage" -> startActivity<BubbleManageActivity>()

                    "welcomeStyle" -> startActivity<WelcomeConfigActivity>()
                }
            }
        }
    }

    val iconValues = stringArrayResource(R.array.icons).toList()
    val iconNames = stringArrayResource(R.array.icon_names).toList()
    val styleEntries = stringArrayResource(R.array.bookshelf_icon_style_entries).toList()
    val styleValues = stringArrayResource(R.array.bookshelf_icon_style_values).toList()
    val radiusEntries = stringArrayResource(R.array.theme_radius_entries).toList()
    // 下拉菜单的展开状态提升到行级：点整行和点行尾控件都开同一个菜单
    var expandedChoice by remember { mutableStateOf<String?>(null) }

    val sections = remember(uiState.showLauncherIcon) {
        buildSections(uiState.showLauncherIcon)
    }

    // 抽屉是覆盖在整页之上的弹层，必须放在 Box 里与页面并列；
    // 放进 ConfigPageScaffold 会被它的 Column 参与布局
    Box(Modifier.fillMaxSize()) {
        ConfigPageScaffold(
            title = stringResource(R.string.theme_setting),
            onBack = onBack,
            actions = {
                // 日夜切换：夜间显示太阳（点了进日间），日间显示月亮，与旧版菜单项一致；
                // applyDayNight 会立即请求重建，图标随重组刷新
                val isNight = AppConfig.isNightTheme
                IconButton(
                    onClick = {
                        AppConfig.isNightTheme = !AppConfig.isNightTheme
                        ThemeConfig.applyDayNight(context)
                    },
                ) {
                    Icon(
                        imageVector = if (isNight) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                        contentDescription = stringResource(
                            if (isNight) R.string.day else R.string.night,
                        ),
                    )
                }
            },
        ) {
            ConfigSettingsScreen(
                sections = sections,
                onRowClick = { key ->
                    when (key) {
                        // 书架图标风格 / 全局圆角：行尾下拉单选，点整行直接展开下拉
                        PreferKey.bookshelfIconStyle,
                        PreferKey.themeRadius,
                        -> expandedChoice = key
                        else -> openRow(key)
                    }
                },
                switchChecked = { key ->
                    when (key) {
                        PreferKey.transparentStatusBar -> uiState.transparentStatusBar
                        PreferKey.immNavigationBar -> uiState.immNavigationBar
                        PreferKey.enableEInk -> uiState.enableEInk
                        PreferKey.searchFieldFollowRadius -> uiState.searchFieldFollowRadius
                        else -> false
                    }
                },
                onSwitchChange = { key, enabled ->
                    context.putPrefBoolean(key, enabled)
                    // 偏好回调是异步的（apply），这里同步刷一次，开关才不会先弹回去
                    syncUiState()
                },
                // 旧版把当前值写进 summary（字号），这里保持同样的展示
                summaryOverride = { key ->
                    when (key) {
                        PreferKey.fontScale ->
                            context.getString(R.string.font_scale_summary, uiState.fontScale)

                        // 合并行副标题：只列出真正配了自定义字体的角色名；全默认时回退到静态说明
                        "uiFontSettings" -> {
                            val names = UiFontRole.entries.mapNotNull { role ->
                                uiState.uiFonts[role]
                                    ?.takeIf { it.isNotBlank() }
                                    ?.let { context.getString(fontTitleRes(role)) }
                            }
                            names.takeIf { it.isNotEmpty() }?.let {
                                context.getString(R.string.ui_font_summary, it.joinToString("、"))
                            }
                        }

                        else -> null
                    }
                },
                rowTrailing = { key ->
                    when (key) {
                        // 旧版 IconListPreference 的 widget 就是行尾的图标预览
                        PreferKey.launcherIcon -> LauncherIconPreview(value = uiState.launcherIcon)

                        PreferKey.bookshelfIconStyle -> M3IndexSelect(
                            value = styleEntries
                                .getOrNull(styleValues.indexOf(uiState.bookshelfIconStyle))
                                .orEmpty(),
                            expanded = expandedChoice == key,
                            onExpandedChange = { expanded -> expandedChoice = if (expanded) key else null },
                            indices = styleEntries.indices.toList(),
                            label = { styleEntries.getOrNull(it).orEmpty() },
                            selected = { styleValues.getOrNull(it) == uiState.bookshelfIconStyle },
                            onSelect = { index ->
                                context.putPrefString(
                                    PreferKey.bookshelfIconStyle,
                                    styleValues.getOrNull(index).orEmpty(),
                                )
                                syncUiState()
                            },
                        )

                        PreferKey.themeRadius -> {
                            val radiusValues = radiusEntries.indices.map { it.toString() }
                            // 三档：0 方形 / 1 圆角 / 2 全圆。历史 -1 或越界值回落到默认档（圆角 → 下标 1）
                            val currentValue = if (uiState.themeRadius in radiusValues.indices) {
                                uiState.themeRadius.toString()
                            } else {
                                "1"
                            }
                            M3IndexSelect(
                                value = radiusEntries.getOrNull(radiusValues.indexOf(currentValue)).orEmpty(),
                                expanded = expandedChoice == key,
                                onExpandedChange = { expanded -> expandedChoice = if (expanded) key else null },
                                indices = radiusEntries.indices.toList(),
                                label = { radiusEntries.getOrNull(it).orEmpty() },
                                selected = { radiusValues.getOrNull(it) == currentValue },
                                onSelect = { index ->
                                    context.putPrefInt(
                                        PreferKey.themeRadius,
                                        radiusValues.getOrNull(index)?.toIntOrNull() ?: -1,
                                    )
                                    // 圆角只存偏好，不走 applyTheme，版本号不会自己变
                                    ThemeStateStore.notifyThemeChanged()
                                    syncUiState()
                                },
                            )
                        }

                        else -> Unit
                    }
                },
            )
        }

        if (navBarSheetOpen) {
            NavBarAppearanceSheet(onDismiss = { navBarSheetOpen = false })
        }
    }

    when (val dialog = uiState.dialog) {
        ThemeConfigDialog.LauncherIcon -> IconChoiceDialog(
            entries = iconNames,
            values = iconValues,
            selectedValue = uiState.launcherIcon,
            onSelect = {
                context.putPrefString(PreferKey.launcherIcon, it)
                // 偏好回调只刷新值，不会替本页关弹窗，这里显式收起来
                uiState = uiState.copy(dialog = null)
            },
            onDismissRequest = { uiState = uiState.copy(dialog = null) },
        )

        ThemeConfigDialog.FontSettings -> FontSettingsDialog(
            fonts = uiState.uiFonts,
            onPick = { role -> openFontPicker(role) },
            onClear = { role ->
                UiFontConfig.clear(role)
                syncUiState()
            },
            onDismissRequest = { uiState = uiState.copy(dialog = null) },
        )

        is ThemeConfigDialog.BgAction -> M3ChoiceDialog(
            title = stringResource(R.string.background_image),
            options = dialog.options,
            onSelect = { index ->
                uiState = uiState.copy(dialog = null)
                when (index) {
                    0 -> launchSelectBgImage(dialog.isNight)

                    1 -> {
                        context.removePref(
                            if (dialog.isNight) PreferKey.bgImageN else PreferKey.bgImage,
                        )
                        upTheme(context, dialog.isNight)
                        syncUiState()
                    }
                }
            },
            onDismissRequest = { uiState = uiState.copy(dialog = null) },
        )

        null -> Unit
    }
}

/** 把偏好里的真实值对齐进 Compose 状态 */
private fun ThemeConfigUiState.refreshed(context: Context): ThemeConfigUiState = copy(
    launcherIcon = context.getPrefString(PreferKey.launcherIcon, "ic_launcher").orEmpty(),
    bookshelfIconStyle = context.getPrefString(PreferKey.bookshelfIconStyle, "0").orEmpty(),
    fontScale = context.getPrefInt(PreferKey.fontScale, 10),
    themeRadius = context.getPrefInt(PreferKey.themeRadius, -1),
    searchFieldFollowRadius = context.getPrefBoolean(PreferKey.searchFieldFollowRadius, false),
    transparentStatusBar = context.getPrefBoolean(PreferKey.transparentStatusBar, true),
    immNavigationBar = context.getPrefBoolean(PreferKey.immNavigationBar, true),
    enableEInk = context.getPrefBoolean(PreferKey.enableEInk, false),
    showLauncherIcon = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O,
    // 展示用文件名，不含路径。每个角色只取一个代表文件：优先 Normal 档，
    // 兼容旧的多字重配置时至少能显示一个名字，不会空着。
    uiFonts = UiFontRole.entries.associateWith { role ->
        val weights = UiFontConfig.weightsOf(role)
        val path = weights[FontWeight.Normal] ?: weights.values.firstOrNull()
        path?.let { File(it).name }.orEmpty()
    },
)

/**
 * 更新主题配置。
 * 仅当变化的主题类型与当前模式匹配时才重建 Activity 刷新界面。
 *
 * @param isNightTheme 是否为夜间主题变化
 */
private fun upTheme(context: Context, isNightTheme: Boolean) {
    if (AppConfig.isNightTheme == isNightTheme) {
        ThemeConfig.applyTheme(context)
        recreateActivities()
    }
}

/** 发送重建事件以刷新所有 Activity */
private fun recreateActivities() {
    ThemeConfig.notifyRecreate()
}

/** 字体角色的对话框标题 */
private fun fontTitleRes(role: UiFontRole): Int = when (role) {
    UiFontRole.Heading -> R.string.ui_font_heading
    UiFontRole.Body -> R.string.ui_font_body
    UiFontRole.Mono -> R.string.ui_font_mono
}

/**
 * 把选中的字体文件复制进 `externalFiles/font/` 再登记到指定角色。
 *
 * **必须复制，不能存原始 URI**：`content://` 的持久化权限会被系统回收，重启后就读不到了。
 * 文件名带角色前缀，避免同一个文件被多个角色指向、清一个把另一个也弄坏。
 *
 * 设置页不再逐字重指定：先 [UiFontConfig.clear] 清掉该角色的旧配置（含历史多字重配置），
 * 再只写 Normal 档；其余字重交给 `fontSynthesis` 合成，见 [customFontFamily]。
 */
private fun importFontFile(
    context: Context,
    role: UiFontRole,
    uri: Uri,
    onDone: () -> Unit,
) {
    val displayName = DocumentFile.fromSingleUri(context, uri)?.name
        ?: uri.lastPathSegment?.substringAfterLast('/')
        ?: "font.ttf"
    val dir = File(appCtx.externalFiles, "font")
    if (!dir.exists()) dir.mkdirs()
    val target = File(dir, "${role.name}_$displayName")
    runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        }
    }
    // 复制完立刻解析一次：不是有效字体就别登记，否则错误会推迟到排版时才冒出来
    if (UiFontLoader.typeface(target.absolutePath) == null) {
        target.delete()
        context.toastOnUi(context.getString(R.string.ui_font_import_failed, displayName))
        onDone()
        return
    }
    UiFontConfig.clear(role)
    UiFontConfig.set(role, FontWeight.Normal, target.absolutePath)
    onDone()
}

/**
 * 从 URI 设置背景图。
 * 支持 HTTP(S) 远程下载和本地文件两种来源，
 * 下载/复制到外部文件目录后保存绝对路径到 SharedPreferences。
 *
 * @param uri 图片 URI（远程 URL 或本地 content URI）
 * @param preferenceKey 背景图的偏好键名
 * @param success 设置成功后的回调
 */
private fun setBgFromUri(
    context: Context,
    activity: AppCompatActivity?,
    scope: CoroutineScope,
    uri: Uri,
    preferenceKey: String,
    success: () -> Unit,
) {
    if (uri.scheme?.lowercase() in listOf("http", "https")) {
        scope.launch {
            runCatching {
                appCtx.toastOnUi("下载背景图片中...")
                val analyzeUrl = AnalyzeUrl(uri.toString())
                val url = analyzeUrl.urlNoQuery
                var file = context.externalFiles
                val res = okHttpClient.newCallResponse(0) {
                    addHeaders(analyzeUrl.headerMap)
                    url(url)
                }
                val contentType = res.header("Content-Type") ?: "image/jpeg"
                val imageType = when {
                    contentType.contains("png", ignoreCase = true) -> "png"
                    contentType.contains("gif", ignoreCase = true) -> "gif"
                    contentType.contains("webp", ignoreCase = true) -> "webp"
                    else -> "jpg"
                }
                val suffix = if (url.contains(".9.png", true)) {
                    ".9.png"
                } else {
                    "." + imageType
                }
                val fileName = MD5Utils.md5Encode(url) + suffix
                file = FileUtils.createFileIfNotExist(file, preferenceKey, fileName)
                res.body.byteStream().use { inputStream ->
                    FileOutputStream(file).use { outputStream ->
                        inputStream.copyTo(outputStream)
                    }
                }
                context.putPrefString(preferenceKey, file.absolutePath)
                success()
            }.onSuccess {
                appCtx.toastOnUi("设定成功")
            }.onFailure {
                appCtx.toastOnUi(it.localizedMessage)
            }
        }
        return
    }
    if (activity == null) {
        // 宿主必然是 AppCompatActivity（BaseComposeActivity），走到这里说明取上下文失败了，
        // 静默跳过会让"选了背景图没反应"变得难查
        appCtx.toastOnUi("未获取到页面上下文")
        return
    }
    activity.readUri(uri) { fileDoc, inputStream ->
        runCatching {
            var file = context.externalFiles
            val suffix = if (fileDoc.name.contains(".9.png", true)) {
                ".9.png"
            } else {
                "." + fileDoc.name.substringAfterLast(".")
            }
            val fileName = uri.inputStream(context).getOrThrow().use {
                MD5Utils.md5Encode(it) + suffix
            }
            file = FileUtils.createFileIfNotExist(file, preferenceKey, fileName)
            FileOutputStream(file).use {
                inputStream.copyTo(it)
            }
            context.putPrefString(preferenceKey, file.absolutePath)
            success()
        }.onFailure {
            appCtx.toastOnUi(it.localizedMessage)
        }
    }
}

/**
 * 界面字体设置弹窗：标题 / 正文 / 等宽三个角色放在同一个弹窗里。
 *
 * 每个角色仍只选一个文件；选完不自动关窗，回来后立刻看到该角色的新文件名，
 * 可直接继续设置下一个角色。三个角色的选择/清除都回调宿主，本组件不写偏好。
 */
@Composable
private fun FontSettingsDialog(
    fonts: Map<UiFontRole, String>,
    onPick: (UiFontRole) -> Unit,
    onClear: (UiFontRole) -> Unit,
    onDismissRequest: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(R.string.ui_font_settings)) },
        text = {
            Column {
                UiFontRole.entries.forEachIndexed { index, role ->
                    if (index > 0) {
                        Spacer(modifier = Modifier.height(AppSpacing.md))
                    }
                    Text(
                        text = stringResource(fontTitleRes(role)),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.xs))
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val fileName = fonts[role].orEmpty()
                            Text(
                                text = fileName.ifEmpty { stringResource(R.string.ui_font_builtin) },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (fileName.isEmpty()) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                modifier = Modifier.weight(1f),
                            )
                            if (fileName.isNotEmpty()) {
                                Spacer(modifier = Modifier.width(AppSpacing.xs))
                                TextButton(onClick = { onClear(role) }) {
                                    Text(stringResource(R.string.ui_font_clear))
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(AppSpacing.xs))
                    FilledTonalButton(onClick = { onPick(role) }) {
                        Text(stringResource(R.string.ui_font_pick))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismissRequest) {
                Text(stringResource(R.string.close))
            }
        },
    )
}

/**
 * 行尾的启动器图标预览；取不到图标资源时整块不占位。
 *
 * `value` 来自 `R.array/icons`（如 `launcher2`），本身就是 mipmap 名，可直接查资源；
 * 不能拿 `R.array/icon_names` 里的显示名去查——mipmap 下没有 `icon2` 这类资源。
 */
@Composable
private fun LauncherIconPreview(value: String) {
    val context = LocalContext.current
    val drawable = remember(value) { loadMipmap(context, value) }
    if (drawable != null) {
        Image(
            painter = remember(drawable) { AppDrawablePainter(drawable) },
            contentDescription = null,
            modifier = Modifier.size(LauncherIconPreviewSize),
        )
    }
}

/** 启动器图标选择弹窗：图标 + 名称的竖排列表，选中项右侧打勾 */
@Composable
private fun IconChoiceDialog(
    entries: List<String>,
    values: List<String>,
    selectedValue: String,
    onSelect: (String) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(R.string.change_icon)) },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                itemsIndexed(entries) { index, entry ->
                    // 名称与值来自两个平行数组，长度不齐时以值数组为准
                    val value = values.getOrNull(index) ?: return@itemsIndexed
                    val drawable = remember(value) { loadMipmap(context, value) }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(value) }
                            .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.sm),
                    ) {
                        if (drawable != null) {
                            Image(
                                painter = remember(drawable) { AppDrawablePainter(drawable) },
                                contentDescription = null,
                                modifier = Modifier.size(IconChoicePreviewSize),
                            )
                        }
                        Spacer(modifier = Modifier.width(AppSpacing.md))
                        Text(
                            text = entry,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        if (value == selectedValue) {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

/**
 * 行尾下拉：M3 原生外露选择框 [ExposedDropdownMenuBox]——只读 [TextField] 做 anchor，
 * 菜单用作用域内的 `ExposedDropdownMenu` + 原生 [DropdownMenuItem] 单选。
 *
 * 不再用 `Box + OutlinedTextField + clickable + DropdownMenu` 的旧组合：
 * 那套 trigger 只是"看起来像下拉"，点击手势、菜单对齐、宽度与 elevation 都要自己兜；
 * 换成 menuAnchor 后展开/收起与浮层定位全走 M3 原生，跟着主题 shape/色阶走。
 * 索引式 API 不变——调用方直接把 `List.indices` 传进来，文字与选中态各按索引算。
 */
@Composable
private fun M3IndexSelect(
    value: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    indices: List<Int>,
    label: (Int) -> String,
    selected: (Int) -> Boolean,
    onSelect: (Int) -> Unit,
) {
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = onExpandedChange,
        modifier = Modifier.widthIn(max = 160.dp),
    ) {
        TextField(
            value = value,
            onValueChange = {},
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
            readOnly = true,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodySmall,
            trailingIcon = {
                Icon(imageVector = Icons.Outlined.ExpandMore, contentDescription = null)
            },
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandedChange(false) },
            // 菜单宽度脱离 trigger 的 160dp 上限，按内容自适应，避免长选项折行
            matchTextFieldWidth = false,
            modifier = Modifier.widthIn(min = 200.dp),
        ) {
            indices.forEach { index ->
                DropdownMenuItem(
                    text = { Text(label(index), maxLines = 1, softWrap = false) },
                    onClick = {
                        onExpandedChange(false)
                        onSelect(index)
                    },
                    leadingIcon = { RadioButton(selected = selected(index), onClick = {}) },
                )
            }
        }
    }
}

/** M3 动作列表弹窗：每一项都是动作，没有选中态 */
@Composable
private fun M3ChoiceDialog(
    title: String,
    options: List<String>,
    onSelect: (Int) -> Unit,
    onDismissRequest: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(title) },
        text = {
            Column {
                options.forEachIndexed { index, option ->
                    TextButton(
                        onClick = {
                            onDismissRequest()
                            onSelect(index)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            option,
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

/**
 * 按资源名取 mipmap。
 *
 * 图标名来自 `R.array/icons`，只能按名字动态查（`getIdentifier`）；查不到或解码失败都返回
 * `null`，由调用方跳过显示——旧版这里同样是 `runCatching` 兜底。
 */
private fun loadMipmap(context: Context, name: String): Drawable? {
    val resId = context.resources.getIdentifier(name, "mipmap", context.packageName)
    if (resId == 0) return null
    return runCatching { context.getCompatDrawable(resId) }.getOrNull()
}
