package io.legado.app.ui.config

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.legado.app.R
import io.legado.app.constant.PreferKey
import io.legado.app.help.http.addHeaders
import io.legado.app.help.http.newCallResponse
import io.legado.app.help.http.okHttpClient
import io.legado.app.model.BookCover
import io.legado.app.model.analyzeRule.AnalyzeUrl
import io.legado.app.ui.config.compose.ConfigPageScaffold
import io.legado.app.ui.config.compose.ConfigRow
import io.legado.app.ui.config.compose.ConfigRowKind
import io.legado.app.ui.config.compose.ConfigSection
import io.legado.app.ui.config.compose.ConfigSettingsScreen
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.widget.components.M3ChoiceDialog
import io.legado.app.ui.shwidget.NumberPickerDialog
import io.legado.app.utils.FileUtils
import io.legado.app.utils.MD5Utils
import io.legado.app.utils.defaultSharedPreferences
import io.legado.app.utils.externalFiles
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.getPrefInt
import io.legado.app.utils.getPrefString
import io.legado.app.utils.inputStream
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.putPrefInt
import io.legado.app.utils.putPrefString
import io.legado.app.utils.readUri
import io.legado.app.utils.removePref
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import splitties.init.appCtx
import java.io.FileOutputStream

/**
 * 「启动界面样式」页状态。
 *
 * 逐项的东西收成两张表（与其它设置页同一口径）：开关的选中集、动态副标题；
 * 弹窗按声明式持有（见 [WelcomeConfigDialog]）。行定义是静态的，见 [welcomeSections]。
 */
data class WelcomeConfigUiState(
    /** 处于开启状态的开关行 key 集合；不在集合里即视为关闭 */
    val enabledSwitches: Set<String> = emptySet(),
    /** 动态副标题，按 key 索引（背景图行显示当前图片路径） */
    val summaries: Map<String, String> = emptyMap(),
    /** 当前弹窗，null 表示无 */
    val dialog: WelcomeConfigDialog? = null,
)

/**
 * 本页的声明式弹窗。
 *
 * 旧实现是宿主 Fragment 里命令式地 `NumberPickerDialog(context).show{}` / `selector{}`，
 * 迁移后改成状态驱动，与其它配置页（`OtherConfigDialog` 等）同一口径。
 */
sealed interface WelcomeConfigDialog {

    /** 欢迎页显示时间：旧版行内 SeekBar，Compose 化后统一为数值弹窗 */
    data class ShowTime(val value: Int) : WelcomeConfigDialog

    /** 已设置背景图时的「删除 / 选择图片」二选一 */
    data class ImageOptions(val key: String) : WelcomeConfigDialog
}

/**
 * 行定义：与旧版 `pref_config_welcome.xml` 逐项对应，key 沿用原偏好键。
 *
 * 旧 XML 里所有项都是 `iconSpaceReserved="false"`（不配图标），这里保持一致。
 *
 * 「欢迎页显示时间」旧版是 `SeekBarPreference`（行内拖动条、整行不可点击），
 * Compose 化后与其它设置页的数值项统一：整行可点，点击弹数值选择器。
 */
private val welcomeSections = listOf(
    ConfigSection(
        titleRes = null,
        rows = listOf(
            ConfigRow(
                key = PreferKey.welcomeShowTime,
                titleRes = R.string.welcome_show_time,
                summaryRes = R.string.welcome_show_time_summary,
            ),
            ConfigRow(
                key = PreferKey.customWelcome,
                titleRes = R.string.custom_welcome,
                summaryRes = R.string.custom_welcome_summary,
                kind = ConfigRowKind.Switch,
            ),
        ),
    ),
    ConfigSection(
        titleRes = R.string.day,
        rows = listOf(
            ConfigRow(
                key = PreferKey.welcomeImage,
                titleRes = R.string.background_image,
            ),
            ConfigRow(
                key = PreferKey.welcomeShowText,
                titleRes = R.string.show_welcome_text,
                summaryRes = R.string.welcome_text,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.welcomeShowIcon,
                titleRes = R.string.show_icon,
                summaryRes = R.string.show_default_book_icon,
                kind = ConfigRowKind.Switch,
            ),
        ),
    ),
    ConfigSection(
        titleRes = R.string.night,
        rows = listOf(
            ConfigRow(
                key = PreferKey.welcomeImageDark,
                titleRes = R.string.background_image,
            ),
            ConfigRow(
                key = PreferKey.welcomeShowTextDark,
                titleRes = R.string.show_welcome_text,
                summaryRes = R.string.welcome_text,
                kind = ConfigRowKind.Switch,
            ),
            ConfigRow(
                key = PreferKey.welcomeShowIconDark,
                titleRes = R.string.show_icon,
                summaryRes = R.string.show_default_book_icon,
                kind = ConfigRowKind.Switch,
            ),
        ),
    ),
)

/**
 * 「启动界面样式」页。
 *
 * 配置各子页里第二个搬出 `ConfigActivity` 的（第一个是精准管理）。与精准管理不同，
 * 本页要读写偏好、选图、下载网络图片、弹对话框，所以这些逻辑**内聚在 Screen 里**，
 * 不再有宿主 Fragment 替它执行平台操作——`WelcomeConfigActivity` 只负责 `finish()`。
 *
 * 平台侧的三处适配：
 * - 偏好监听用 [DisposableEffect] 注册：值可能被别处改写（恢复备份、Web 服务），
 *   与旧版 Fragment 的 `onSharedPreferenceChanged` 同一目的
 * - 选图用 `rememberLauncherForActivityResult`：必须在组合里注册，
 *   日/夜两个目标用 [pendingImageKey] 区分，不再靠旧版的 requestCode 回传
 * - `readUri` 只提供 `AppCompatActivity` / `Fragment` 两个版本，宿主是
 *   `BaseComposeActivity`（继承 AppCompatActivity），直接取 `LocalContext` 转型即可
 *
 * @param onBack 返回键：finish 宿主 Activity
 */
@Composable
fun WelcomeConfigScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? AppCompatActivity
    val scope = rememberCoroutineScope()

    var uiState by remember(context) {
        mutableStateOf(WelcomeConfigUiState().refreshed(context))
    }

    /** 选图目标：日间 / 夜间背景图各一个偏好键 */
    var pendingImageKey by remember { mutableStateOf<String?>(null) }

    DisposableEffect(context) {
        val prefs = context.defaultSharedPreferences
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            uiState = uiState.refreshed(context)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    val selectImage = rememberLauncherForActivityResult(HandleFileContract()) { result ->
        val key = pendingImageKey ?: return@rememberLauncherForActivityResult
        val uri = result.uri ?: return@rememberLauncherForActivityResult
        pendingImageKey = null
        setCoverFromUri(context, activity, scope, key, uri) {
            uiState = uiState.refreshed(context)
        }
    }

    val launchSelectImage: (String) -> Unit = { key ->
        pendingImageKey = key
        selectImage.launch {
            // 旧版靠 requestCode 区分日夜，现在由 pendingImageKey 承担，这里只选模式
            mode = HandleFileContract.IMAGE
        }
    }

    ConfigPageScaffold(
        title = stringResource(R.string.welcome_style),
        onBack = onBack,
    ) {
        ConfigSettingsScreen(
            sections = welcomeSections,
            onRowClick = { key ->
                when (key) {
                    PreferKey.welcomeShowTime -> uiState = uiState.copy(
                        dialog = WelcomeConfigDialog.ShowTime(
                            context.getPrefInt(PreferKey.welcomeShowTime, 500),
                        ),
                    )

                    // 未设置时直接选图，已设置时给出「删除 / 选择图片」二选一
                    PreferKey.welcomeImage, PreferKey.welcomeImageDark -> {
                        if (context.getPrefString(key).isNullOrEmpty()) {
                            launchSelectImage(key)
                        } else {
                            uiState = uiState.copy(dialog = WelcomeConfigDialog.ImageOptions(key))
                        }
                    }
                }
            },
            switchChecked = { key -> key in uiState.enabledSwitches },
            onSwitchChange = { key, enabled ->
                context.putPrefBoolean(key, enabled)
                uiState = uiState.refreshed(context)
            },
            summaryOverride = { key -> uiState.summaries[key] },
        )
    }

    when (val dialog = uiState.dialog) {
        is WelcomeConfigDialog.ShowTime -> NumberPickerDialog(
            title = stringResource(R.string.welcome_show_time),
            value = dialog.value,
            minValue = 0,
            maxValue = 800,
            onConfirm = {
                context.putPrefInt(PreferKey.welcomeShowTime, it)
                uiState = uiState.copy(dialog = null).refreshed(context)
            },
            onDismissRequest = { uiState = uiState.copy(dialog = null) },
        )

        // 旧版是 `context.selector(items)` 的单选列表，这里用同一形态的选择对话框
        is WelcomeConfigDialog.ImageOptions -> M3ChoiceDialog(
            title = stringResource(R.string.background_image),
            options = listOf(
                stringResource(R.string.delete),
                stringResource(R.string.select_image),
            ),
            // 两项都是动作不是取值，所以没有选中项
            selectedIndex = -1,
            onSelect = { index ->
                uiState = uiState.copy(dialog = null)
                if (index == 0) {
                    context.removePref(dialog.key)
                    BookCover.upDefaultCover()
                    uiState = uiState.refreshed(context)
                } else {
                    launchSelectImage(dialog.key)
                }
            },
            onDismissRequest = { uiState = uiState.copy(dialog = null) },
        )

        null -> Unit
    }
}

/**
 * 把偏好里的真实值对齐进 Compose 状态。
 *
 * 开关与副标题都从偏好重读；弹窗是纯 UI 状态，[copy] 会原样保留。
 */
private fun WelcomeConfigUiState.refreshed(context: Context): WelcomeConfigUiState = copy(
    enabledSwitches = allSwitchKeys.filterTo(mutableSetOf()) { key ->
        context.getPrefBoolean(key, switchDefaultOn.contains(key))
    },
    summaries = buildSummaries(context),
)

/** 动态副标题：背景图行显示当前图片路径，未设置时提示「选择图片」 */
private fun buildSummaries(context: Context): Map<String, String> {
    val summaries = mutableMapOf<String, String>()
    for (key in listOf(PreferKey.welcomeImage, PreferKey.welcomeImageDark)) {
        val path = context.getPrefString(key)
        summaries[key] = if (path.isNullOrBlank()) {
            context.getString(R.string.select_image)
        } else {
            path
        }
    }
    return summaries
}

/**
 * 把选中的图片落到 `externalFiles/covers`，再把路径写进偏好。
 *
 * 两种来源：网络链接先下载（[newCallResponse] 是 suspend，走 [scope]），
 * 本地 URI 用 `readUri`（只有 AppCompatActivity / Fragment 两个版本，故传 [activity]）。
 * 文件名取内容 MD5，与「书籍封面」「分组封面」等处的落地口径一致——同一张图重复设置不会堆多份。
 */
private fun setCoverFromUri(
    context: Context,
    activity: AppCompatActivity?,
    scope: CoroutineScope,
    preferenceKey: String,
    uri: Uri,
    onDone: () -> Unit,
) {
    if (uri.scheme?.lowercase() in listOf("http", "https")) {
        scope.launch {
            runCatching {
                appCtx.toastOnUi("下载图片中...")
                val analyzeUrl = AnalyzeUrl(uri.toString())
                val url = analyzeUrl.urlNoQuery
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
                    ".$imageType"
                }
                val fileName = MD5Utils.md5Encode(url) + suffix
                val file = FileUtils.createFileIfNotExist(context.externalFiles, "covers", fileName)
                res.body.byteStream().use { inputStream ->
                    FileOutputStream(file).use { outputStream ->
                        inputStream.copyTo(outputStream)
                    }
                }
                context.putPrefString(preferenceKey, file.absolutePath)
            }.onSuccess {
                appCtx.toastOnUi("设定成功")
            }.onFailure {
                appCtx.toastOnUi(it.localizedMessage)
            }
            onDone()
        }
        return
    }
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
        }.onFailure {
            appCtx.toastOnUi(it.localizedMessage)
        }
        onDone()
    }
}

/** 本页所有开关行的偏好键 */
private val allSwitchKeys = listOf(
    PreferKey.customWelcome,
    PreferKey.welcomeShowText,
    PreferKey.welcomeShowIcon,
    PreferKey.welcomeShowTextDark,
    PreferKey.welcomeShowIconDark,
)

/** 默认值为 true 的开关（与旧 XML 的 android:defaultValue 一致） */
private val switchDefaultOn = setOf(
    PreferKey.welcomeShowText,
    PreferKey.welcomeShowIcon,
    PreferKey.welcomeShowTextDark,
    PreferKey.welcomeShowIconDark,
)
