package io.legado.app.ui.config

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.annotation.ArrayRes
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
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import io.legado.app.R
import io.legado.app.constant.EventBus
import io.legado.app.constant.PreferKey
import io.legado.app.data.repository.CoverGalleryRepository
import io.legado.app.model.BookCover
import io.legado.app.ui.config.compose.ConfigPageScaffold
import io.legado.app.ui.config.compose.ConfigRow
import io.legado.app.ui.config.compose.ConfigRowKind
import io.legado.app.ui.config.compose.ConfigSection
import io.legado.app.ui.config.compose.ConfigSettingsScreen
import io.legado.app.ui.config.covergallery.CoverGalleryActivity
import io.legado.app.ui.config.coverhtml.CoverHtmlActivity
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.widget.components.M3ChoiceDialog
import io.legado.app.ui.widget.components.M3Select
import io.legado.app.ui.widget.image.CoverImageView
import io.legado.app.utils.FileUtils
import io.legado.app.utils.MD5Utils
import io.legado.app.utils.defaultSharedPreferences
import io.legado.app.utils.externalFiles
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.getPrefString
import io.legado.app.utils.inputStream
import io.legado.app.utils.postEvent
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.putPrefString
import io.legado.app.utils.readUri
import io.legado.app.utils.removePref
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.showHelp
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import splitties.init.appCtx
import java.io.FileOutputStream
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Help

/**
 * 「封面设置」页状态。
 *
 * 与其它设置页同一口径：逐项的东西收成三张表（开关选中集、动态副标题、列表项当前值）。
 * 静态的行定义见 [buildCoverSections]。
 *
 * 行的可见性/可交互性不从单独的状态字段读，而是从 [enabledSwitches] 推导——
 * 它们本来就是某个开关的函数，另存一份副本会和真实值脱节。
 */
data class CoverConfigUiState(
    /** 处于开启状态的开关行 key 集合；不在集合里即视为关闭 */
    val enabledSwitches: Set<String> = emptySet(),
    /** 动态副标题，按 key 索引（图集名、封面模式、默认封面路径） */
    val summaries: Map<String, String> = emptyMap(),
    /** 列表型偏好的当前值，按 key 索引，用来算弹窗里的选中项 */
    val selectedValues: Map<String, String> = emptyMap(),
    /** 白天/夜间封面图集当前选中的图集 id，按 `PreferKey.coverCollectionDay/Night` 索引 */
    val selectedCollectionIds: Map<String, Long?> = emptyMap(),
    val dialog: CoverConfigDialog? = null,
)

/**
 * 本页需要 Compose 渲染的弹窗。
 *
 * 封面规则配置、HTML 封面模板、图集管理都是独立的 DialogFragment / Activity，
 * 由本 Screen 直接拉起；封面模式已改为行尾下拉选择框。
 */
sealed interface CoverConfigDialog {

    /**
     * 已设置默认封面时的动作菜单（「删除 / 选择图片」）。
     *
     * 未设置时直接拉起图片选择器，不经过本弹窗。
     */
    data class CoverImageAction(val preferenceKey: String) : CoverConfigDialog

    /**
     * 选择白天/夜间使用的封面图集。
     *
     * @param isNight 是否夜间（决定写哪个偏好键）
     * @param labels 选项文案，第 0 项固定是「不使用」
     * @param groupIds 与 [labels] 平行的图集 id；第 0 项为 null（不使用）
     */
    data class CollectionChoice(
        val isNight: Boolean,
        val labels: List<String>,
        val groupIds: List<Long?>,
    ) : CoverConfigDialog
}

/** 列表型偏好的候选项来源（标题 + 两个平行数组） */
private data class CoverListChoiceSpec(
    @ArrayRes val entriesRes: Int,
    @ArrayRes val valuesRes: Int,
)

private val coverListChoiceSpecs = mapOf(
    PreferKey.coverCollectionModeDay to CoverListChoiceSpec(
        entriesRes = R.array.cover_collection_mode_entries,
        valuesRes = R.array.cover_collection_mode_values,
    ),
    PreferKey.coverCollectionModeNight to CoverListChoiceSpec(
        entriesRes = R.array.cover_collection_mode_entries,
        valuesRes = R.array.cover_collection_mode_values,
    ),
)

/**
 * 行定义：与旧版 `pref_config_cover.xml` 逐项对应，key 沿用原偏好键。
 *
 * 旧 XML 里所有项都是 `iconSpaceReserved="false"`（不配图标），这里保持一致。
 *
 * @param coverHtmlCodeVisible 「自动生成封面代码」只在 HTML 封面开关打开时出现
 *        （旧版用 `isVisible` 控制）
 */
private fun buildCoverSections(coverHtmlCodeVisible: Boolean) = listOf(
    ConfigSection(
        titleRes = null,
        rows = listOfNotNull(
            ConfigRow(
                key = PreferKey.loadCoverOnlyWifi,
                titleRes = R.string.only_wifi,
                summaryRes = R.string.only_wifi_summary,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.loadCoverHighQuality,
                titleRes = R.string.load_cover_high_quality,
                summaryRes = R.string.load_cover_high_quality_summary,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.bookCoverShadow,
                titleRes = R.string.book_cover_shadow,
                summaryRes = R.string.book_cover_shadow_summary,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = "coverRule",
                titleRes = R.string.cover_rule,
                summaryRes = R.string.cover_rule_summary,
            ),
            ConfigRow(
                key = PreferKey.coverHtmlEnable,
                titleRes = R.string.cover_html_enable,
                summaryRes = R.string.cover_html_enable_summary,
                kind = ConfigRowKind.Switch,
            ),
            if (coverHtmlCodeVisible) {
                ConfigRow(
                    key = "coverHtmlCode",
                    titleRes = R.string.cover_html_code,
                    summaryRes = R.string.cover_html_code_summary,
                )
            } else {
                null
            },
            ConfigRow(
                key = "coverGallery",
                titleRes = R.string.cover_gallery_manage,
                summaryRes = R.string.cover_gallery_manage_summary,
            ),
            ConfigRow(
                key = PreferKey.useDefaultCover,
                titleRes = R.string.use_default_cover,
                summaryRes = R.string.use_default_cover_s,
                kind = ConfigRowKind.Switch,
            ),
        ),
    ),
    ConfigSection(
        titleRes = R.string.day,
        rows = listOf(
            // 副标题是查询出来的图集名，只能由 `summaries` 表提供
            ConfigRow(
                key = PreferKey.coverCollectionDay,
                titleRes = R.string.cover_collection_select,
            ),
            ConfigRow(
                key = PreferKey.coverCollectionModeDay,
                titleRes = R.string.cover_collection_mode,
                kind = ConfigRowKind.Select,
            ),
            ConfigRow(
                key = PreferKey.defaultCover,
                titleRes = R.string.default_cover,
            ),
            ConfigRow(
                key = PreferKey.coverShowName,
                titleRes = R.string.cover_show_name,
                summaryRes = R.string.cover_show_name_summary,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.coverShowAuthor,
                titleRes = R.string.cover_show_author,
                summaryRes = R.string.cover_show_author_summary,
                kind = ConfigRowKind.Switch,
            ),
        ),
    ),
    ConfigSection(
        titleRes = R.string.night,
        rows = listOf(
            ConfigRow(
                key = PreferKey.coverCollectionNight,
                titleRes = R.string.cover_collection_select,
            ),
            ConfigRow(
                key = PreferKey.coverCollectionModeNight,
                titleRes = R.string.cover_collection_mode,
                kind = ConfigRowKind.Select,
            ),
            ConfigRow(
                key = PreferKey.defaultCoverDark,
                titleRes = R.string.default_cover,
            ),
            ConfigRow(
                key = PreferKey.coverShowNameN,
                titleRes = R.string.cover_show_name,
                summaryRes = R.string.cover_show_name_summary,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.coverShowAuthorN,
                titleRes = R.string.cover_show_author,
                summaryRes = R.string.cover_show_author_summary,
                kind = ConfigRowKind.Switch,
            ),
        ),
    ),
)

/**
 * 「封面设置」页。
 *
 * 配置各子页里第三个搬出 `ConfigActivity` 的（前两个是精准管理、启动界面样式）。
 * 与那两页同一口径：平台操作（读写偏好、选图、查图集、弹对话框、跳转）**全部内聚在
 * Screen 里**，`CoverConfigActivity` 只负责 `finish()`，不再需要 Fragment 中转，
 * 因此旧版那套「Screen 抛 Action → Fragment 执行」的命令式管道也随之去掉。
 *
 * 平台侧的四处适配：
 * - 偏好监听用 [DisposableEffect] 注册：值可能被别处改写（恢复备份、Web 服务），
 *   与旧版 Fragment 的 `onSharedPreferenceChanged` 同一目的
 * - 从子页面（图集管理、HTML 封面模板）回来要重读一次——图集名来自数据库查询，
 *   子页面改了库却不一定动偏好，监听补不全；这里用
 *   `repeatOnLifecycle(RESUMED)` 对齐旧版 Fragment 的 `onResume`
 * - 选图用 `rememberLauncherForActivityResult`：必须在组合里注册，
 *   日/夜两个封面各用 [pendingImageKey] 区分，不再靠旧版的 requestCode 回传
 * - `readUri` / `showDialogFragment` / `showHelp` 都只提供 `AppCompatActivity`
 *   与 `Fragment` 两个版本，宿主是 `BaseComposeActivity`（继承 AppCompatActivity），
 *   直接取 `LocalContext` 转型即可
 *
 * @param onBack 返回键：finish 宿主 Activity
 */
@Composable
fun CoverConfigScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? AppCompatActivity
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val coverGalleryRepository = remember { CoverGalleryRepository() }

    var uiState by remember(context) {
        mutableStateOf(CoverConfigUiState().refreshed(context))
    }

    /** 选图目标：日间 / 夜间默认封面各一个偏好键 */
    var pendingImageKey by remember { mutableStateOf<String?>(null) }

    /** 把偏好里的真实值对齐进 Compose 状态；图集名要查库，异步补进副标题 */
    val syncUiState: () -> Unit = {
        uiState = uiState.refreshed(context)
        scope.launch {
            val names = collectionNameSummaries(context, coverGalleryRepository)
            uiState = uiState.copy(summaries = uiState.summaries + names)
        }
    }

    LaunchedEffect(lifecycleOwner, context) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            syncUiState()
        }
    }

    DisposableEffect(context) {
        val prefs = context.defaultSharedPreferences
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            // 值也可能来自其它来源（恢复备份、Web 服务），统一先刷新一次展示；
            // 下面的 when 只负责副作用——同一个键不能出现在两个分支里，否则后一个永远不命中
            syncUiState()
            when (key) {
                PreferKey.coverHtmlEnable -> {
                    CoverImageView.clearHtmlCoverCache()
                    postEvent(EventBus.BOOKSHELF_REFRESH, "")
                    if (context.getPrefBoolean(PreferKey.coverHtmlEnable)) {
                        CoverHtmlActivity.startEditTemplate(context, isNew = false)
                    }
                }

                PreferKey.coverShowName,
                PreferKey.coverShowNameN,
                PreferKey.coverShowAuthor,
                PreferKey.coverShowAuthorN,
                PreferKey.coverCollectionModeDay,
                PreferKey.coverCollectionModeNight,
                PreferKey.bookCoverShadow,
                -> refreshCover()
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    val selectImage = rememberLauncherForActivityResult(HandleFileContract()) { result ->
        val key = pendingImageKey ?: return@rememberLauncherForActivityResult
        val uri = result.uri ?: return@rememberLauncherForActivityResult
        pendingImageKey = null
        setCoverFromUri(context, activity, key, uri) { syncUiState() }
    }

    val launchSelectImage: (String) -> Unit = { key ->
        pendingImageKey = key
        selectImage.launch {
            // 旧版靠 requestCode 区分日夜，现在由 pendingImageKey 承担，这里只选模式
            mode = HandleFileContract.IMAGE
        }
    }

    /** 未设置时直接选图，已设置时给出「删除 / 选择图片」二选一 */
    val selectOrClearImage: (String) -> Unit = { preferenceKey ->
        if (context.getPrefString(preferenceKey).isNullOrEmpty()) {
            launchSelectImage(preferenceKey)
        } else {
            uiState = uiState.copy(dialog = CoverConfigDialog.CoverImageAction(preferenceKey))
        }
    }

    /** 选择白天/夜间使用的封面图集 */
    val selectCoverCollection: (Boolean) -> Unit = { isNight ->
        scope.launch {
            val groups = withContext(IO) {
                coverGalleryRepository.allGroupsWithImages()
                    .filter { it.images.isNotEmpty() }
            }
            uiState = uiState.copy(
                dialog = CoverConfigDialog.CollectionChoice(
                    isNight = isNight,
                    labels = listOf(context.getString(R.string.cover_collection_none)) +
                        groups.map { "${it.group.name} (${it.images.size})" },
                    groupIds = listOf(null) + groups.map { it.group.id },
                ),
            )
        }
    }

    val openRow: (String) -> Unit = { key ->
        when (key) {
            "coverRule" -> activity?.showDialogFragment(CoverRuleConfigDialog())
            "coverHtmlCode" -> CoverHtmlActivity.startTemplateList(context)
            "coverGallery" -> CoverGalleryActivity.start(context)

            PreferKey.coverCollectionDay -> selectCoverCollection(false)
            PreferKey.coverCollectionNight -> selectCoverCollection(true)

            PreferKey.defaultCover -> selectOrClearImage(key)
            PreferKey.defaultCoverDark -> selectOrClearImage(key)
        }
    }

    val coverHtmlCodeVisible = PreferKey.coverHtmlEnable in uiState.enabledSwitches
    val sections = remember(coverHtmlCodeVisible) {
        buildCoverSections(coverHtmlCodeVisible)
    }
    // 下拉菜单展开状态提升到行级：点整行和点行尾控件都开同一个菜单
    var expandedChoice by remember { mutableStateOf<String?>(null) }

    ConfigPageScaffold(
        title = stringResource(R.string.cover_config),
        onBack = onBack,
        actions = {
            IconButton(onClick = { activity?.showHelp("coverConfigHelp") }) {
                Icon(imageVector = Icons.Outlined.Help, contentDescription = stringResource(R.string.help))
            }
        },
    ) {
        ConfigSettingsScreen(
            sections = sections,
            onRowClick = { key ->
                // 封面模式走行尾下拉，点整行直接展开下拉
                if (key in coverListChoiceSpecs) {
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
            rowEnabled = { key ->
                // 与旧版一致：作者行只在书名行打开时才可用
                when (key) {
                    PreferKey.coverShowAuthor ->
                        PreferKey.coverShowName in uiState.enabledSwitches

                    PreferKey.coverShowAuthorN ->
                        PreferKey.coverShowNameN in uiState.enabledSwitches

                    else -> true
                }
            },
            rowTrailing = { key ->
                val spec = coverListChoiceSpecs[key]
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
                            DropdownMenuItem(text = { Text(label) }, leadingIcon = { RadioButton(selected = values.getOrNull(index) == current, onClick = {}) }, onClick = {
                                    context.putPrefString(
                                        key,
                                        values.getOrNull(index).orEmpty(),
                                    )
                                })
                        }
                    }
                }
            },
        )
    }

    when (val dialog = uiState.dialog) {
        is CoverConfigDialog.CoverImageAction -> M3ChoiceDialog(
            title = stringResource(R.string.default_cover),
            options = listOf(
                stringResource(R.string.delete),
                stringResource(R.string.select_image),
            ),
            // 不是单选，只是借用它的动作列表外观
            selectedIndex = -1,
            onSelect = { index ->
                uiState = uiState.copy(dialog = null)
                if (index == 0) {
                    context.removePref(dialog.preferenceKey)
                    BookCover.upDefaultCover()
                    syncUiState()
                } else {
                    launchSelectImage(dialog.preferenceKey)
                }
            },
            onDismissRequest = { uiState = uiState.copy(dialog = null) },
        )

        is CoverConfigDialog.CollectionChoice -> M3ChoiceDialog(
            title = stringResource(R.string.cover_collection_select),
            options = dialog.labels,
            selectedIndex = dialog.groupIds.indexOf(
                if (dialog.isNight) {
                    uiState.selectedCollectionIds[PreferKey.coverCollectionNight]
                } else {
                    uiState.selectedCollectionIds[PreferKey.coverCollectionDay]
                },
            ),
            onSelect = { index ->
                uiState = uiState.copy(dialog = null)
                coverGalleryRepository.setSelectedGroup(
                    dialog.isNight,
                    dialog.groupIds.getOrNull(index),
                )
                refreshCover()
                syncUiState()
            },
            onDismissRequest = { uiState = uiState.copy(dialog = null) },
        )

        null -> Unit
    }
}

/**
 * 把偏好里的真实值对齐进 Compose 状态。
 *
 * 开关、副标题、列表当前值都从偏好重读；弹窗是纯 UI 状态，[copy] 会原样保留。
 * 图集名要查库，不在这里做（见 [collectionNameSummaries]）。
 */
private fun CoverConfigUiState.refreshed(context: Context): CoverConfigUiState = copy(
    enabledSwitches = allSwitchKeys.filterTo(mutableSetOf()) { key ->
        context.getPrefBoolean(key, switchDefaultOn.contains(key))
    },
    summaries = buildSummaries(context),
    selectedValues = mapOf(
        PreferKey.coverCollectionModeDay to
            context.getPrefString(PreferKey.coverCollectionModeDay, "random").orEmpty(),
        PreferKey.coverCollectionModeNight to
            context.getPrefString(PreferKey.coverCollectionModeNight, "random").orEmpty(),
    ),
    selectedCollectionIds = mapOf(
        PreferKey.coverCollectionDay to
            context.getPrefString(PreferKey.coverCollectionDay)?.toLongOrNull(),
        PreferKey.coverCollectionNight to
            context.getPrefString(PreferKey.coverCollectionNight)?.toLongOrNull(),
    ),
)

/** 动态副标题：封面路径、封面模式的当前名称 */
private fun buildSummaries(context: Context): Map<String, String> {
    val summaries = mutableMapOf<String, String>()
    for (key in listOf(PreferKey.defaultCover, PreferKey.defaultCoverDark)) {
        val path = context.getPrefString(key)
        summaries[key] = if (path.isNullOrBlank()) {
            context.getString(R.string.select_image)
        } else {
            path
        }
    }
    val modeEntries = context.resources.getStringArray(R.array.cover_collection_mode_entries)
    val modeValues = context.resources.getStringArray(R.array.cover_collection_mode_values)
    for (key in listOf(
        PreferKey.coverCollectionModeDay,
        PreferKey.coverCollectionModeNight,
    )) {
        val value = context.getPrefString(key, "random").orEmpty()
        summaries[key] = modeEntries.getOrNull(modeValues.indexOf(value)).orEmpty()
    }
    return summaries
}

/** 图集名来自数据库查询，只能在协程里补 */
private suspend fun collectionNameSummaries(
    context: Context,
    repository: CoverGalleryRepository,
): Map<String, String> {
    val dayId = context.getPrefString(PreferKey.coverCollectionDay)?.toLongOrNull()
    val nightId = context.getPrefString(PreferKey.coverCollectionNight)?.toLongOrNull()
    val dayName = withContext(IO) { repository.getGroupName(dayId) }
    val nightName = withContext(IO) { repository.getGroupName(nightId) }
    val none = context.getString(R.string.cover_collection_none)
    return mapOf(
        PreferKey.coverCollectionDay to (dayName ?: none),
        PreferKey.coverCollectionNight to (nightName ?: none),
    )
}

/** 封面外观相关的偏好变了：刷新默认封面并通知书架 / 书籍详情重绘 */
private fun refreshCover() {
    BookCover.upDefaultCover()
    postEvent(EventBus.BOOKSHELF_REFRESH, System.currentTimeMillis().toString())
    postEvent(EventBus.REFRESH_BOOK_INFO, false)
}

/**
 * 把选中的图片落到 `externalFiles/covers`，再把路径写进偏好。
 *
 * 文件名取内容 MD5，与「书籍封面」「分组封面」「启动界面背景图」等处的落地口径一致——
 * 同一张图重复设置不会堆多份。
 */
private fun setCoverFromUri(
    context: Context,
    activity: AppCompatActivity?,
    preferenceKey: String,
    uri: Uri,
    onDone: () -> Unit,
) {
    if (activity == null) {
        // 宿主必然是 AppCompatActivity（BaseComposeActivity），走到这里说明取上下文失败了，
        // 静默跳过会让"选了图没反应"变得难查
        appCtx.toastOnUi("未获取到页面上下文")
        onDone()
        return
    }
    activity.readUri(uri) { fileDoc, inputStream ->
        runCatching {
            val suffix = if (fileDoc.name.contains(".9.png", true)) {
                ".9.png"
            } else {
                "." + fileDoc.name.substringAfterLast(".")
            }
            val fileName = uri.inputStream(context).getOrThrow().use {
                MD5Utils.md5Encode(it) + suffix
            }
            val file = FileUtils.createFileIfNotExist(context.externalFiles, "covers", fileName)
            FileOutputStream(file).use {
                inputStream.copyTo(it)
            }
            context.putPrefString(preferenceKey, file.absolutePath)
            BookCover.upDefaultCover()
        }.onFailure {
            appCtx.toastOnUi(it.localizedMessage)
        }
        onDone()
    }
}

/** 本页所有开关行的偏好键 */
private val allSwitchKeys = listOf(
    PreferKey.loadCoverOnlyWifi,
    PreferKey.loadCoverHighQuality,
    PreferKey.bookCoverShadow,
    PreferKey.coverHtmlEnable,
    PreferKey.useDefaultCover,
    PreferKey.coverShowName,
    PreferKey.coverShowAuthor,
    PreferKey.coverShowNameN,
    PreferKey.coverShowAuthorN,
)

/** 默认值为 true 的开关（与旧 XML 的 android:defaultValue 一致） */
private val switchDefaultOn = setOf(
    PreferKey.bookCoverShadow,
    PreferKey.coverShowName,
    PreferKey.coverShowAuthor,
    PreferKey.coverShowNameN,
    PreferKey.coverShowAuthorN,
)
