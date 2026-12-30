package io.legado.app.ui.book.read.config

import io.legado.app.ui.theme.appRadius
import android.content.DialogInterface
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import androidx.lifecycle.lifecycleScope
import com.jaredrummler.android.colorpicker.ColorPickerDialog
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.constant.AppLog
import io.legado.app.constant.EventBus
import io.legado.app.help.DefaultData
import io.legado.app.help.book.isImage
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.help.http.addHeaders
import io.legado.app.help.http.newCallResponse
import io.legado.app.help.http.newCallResponseBody
import io.legado.app.help.http.okHttpClient
import io.legado.app.lib.dialogs.SelectItem
import io.legado.app.model.ReadBook
import io.legado.app.model.analyzeRule.AnalyzeUrl
import io.legado.app.ui.book.read.ReadBookActivity
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.widget.components.M3RadioGroup
import io.legado.app.ui.widget.components.M3Sheet
import io.legado.app.ui.widget.components.ScrollArea
import io.legado.app.ui.widget.components.setupSheetWindow
import io.legado.app.ui.shwidget.DetailSlider
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import androidx.compose.material3.ripple
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.utils.ColorUtils
import io.legado.app.utils.FileDoc
import io.legado.app.utils.FileUtils
import io.legado.app.utils.GSON
import io.legado.app.utils.MD5Utils
import io.legado.app.utils.compress.ZipUtils
import io.legado.app.utils.createFileIfNotExist
import io.legado.app.utils.createFileReplace
import io.legado.app.utils.createFolderReplace
import io.legado.app.utils.delete
import io.legado.app.utils.externalCache
import io.legado.app.utils.externalFiles
import io.legado.app.utils.find
import io.legado.app.utils.getFile
import io.legado.app.utils.inputStream
import io.legado.app.utils.longToast
import io.legado.app.utils.observeEvent
import io.legado.app.utils.openInputStream
import io.legado.app.utils.openOutputStream
import io.legado.app.utils.outputStream
import io.legado.app.utils.postEvent
import io.legado.app.utils.printOnDebug
import io.legado.app.utils.readBytes
import io.legado.app.utils.readUri
import io.legado.app.utils.stackTraceStr
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import splitties.init.appCtx
import java.io.File
import java.io.FileOutputStream
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.IconButton
import io.legado.app.ui.widget.components.M3Input
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton

/** 取色器背景色初始值：导入/恢复的背景色串非法时回落到默认蓝。 */
private val DefaultBgPickerColor = "#015A86".toColorInt()

/** 下划线样式选项，顺序与 Config.underlineMode 的取值一致。 */
private val UnderlineModeNames = listOf("关闭", "实线", "虚线", "波浪", "点线")

/** 当前内容区展示的子面板；`null` 表示停在主设置页。 */
private enum class BgPanel { RestoreLayout, UnderlineMode, NameEditor, NetImport }

/**
 * 背景缩略图解码队列：整份文件共享一个单线程 IO，避免多个 produceState 各自建队列
 * 导致并发解码同一批 asset 时抢占资源。
 */
private val BgThumbDecodeDispatcher = Dispatchers.IO.limitedParallelism(1)

/**
 * 阅读页背景/文字配色编辑。
 *
 * 配色预览、下划线色块、背景缩略图都由 [version] 驱动的 [readBgValues] 快照渲染；
 * 四处取色仍走第三方 [ColorPickerDialog]，Fragment 侧只按 dialogId 拉起，回调由宿主
 * Activity 落到单例并回发 [EventBus.UP_CONFIG]，这里订阅后 bump [version] 刷新预览。
 * 配置导入导出、背景选图等对外契约全部保留在 Fragment 侧。
 *
 * 取值、样式名编辑、网络地址输入一律以同一窗口内的内联子面板呈现（[panel] 状态切换）：
 * Fragment 窗口本身已是弹窗，单一窗口内只铺一层内容，避免另开 Dialog 造成双遮罩。
 */
class BgTextConfigDialog : BaseComposeDialogFragment() {

    companion object {
        const val TEXT_COLOR = 121
        const val BG_COLOR = 122
        const val TEXT_ACCENT_COLOR = 123
        const val UNDERLINE_COLOR = 124
    }

    private val configFileName = "readConfig.zip"
    private val importFormNet = "网络导入"

    /** 值变化后 +1，让面板重读配置（不持副本，见类注释） */
    private var version by mutableIntStateOf(0)

    /** 当前内联子面板；`null` = 停在主设置页 */
    private var panel by mutableStateOf<BgPanel?>(null)

    private val selectBgImage = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            setBgFromUri(uri)
        }
    }
    private val selectExportDir = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            exportConfig(uri)
        }
    }
    private val selectImportDoc = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            if (uri.path == "/$importFormNet") {
                importNetConfigAlert()
            } else {
                importConfig(uri)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // M3 原生抽屉：窗口退成全屏透明壳，遮罩/圆角/下拉手势由 ModalBottomSheet 独占。
        // 遮罩走透明色，保持"不压暗正文"，改配色时可当场看到阅读页重绘。
        setupSheetWindow()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        // 0 → 1 会让宿主 onMenuShow()：暂停自动翻页 + 隐藏朗读迷你条
        (activity as? ReadBookActivity)?.let { it.bottomDialog++ }
        return super.onCreateView(inflater, container, savedInstanceState)
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        // 颜色、字重这些存在 Config 对象里（内存），不 save 的话退出即丢
        ReadBookConfig.save()
        (activity as? ReadBookActivity)?.let { it.bottomDialog-- }
    }

    override fun observeLiveBus() {
        // 宿主 Activity 处理完取色器回调后回发此事件，重读配色与下划线预览
        observeEvent<ArrayList<Int>>(EventBus.UP_CONFIG) { updateUnderlineColorPreview() }
    }

    @Composable
    override fun ComposeDialogContent() {
        val context = LocalContext.current
        val values = remember(version) { readBgValues() }
        val bgAssets = remember(context) {
            context.assets.list("bg")?.toList() ?: emptyList()
        }

        val toggleDarkStatusIcon: (Boolean) -> Unit = { checked ->
            ReadBookConfig.durConfig.setCurStatusIconDark(checked)
            (activity as? ReadBookActivity)?.upSystemUiVisibility()
            version++
        }

        val activePanel = panel

        M3Sheet(
            show = true,
            onDismissRequest = { dismissAllowingStateLoss() },
            title = stringResource(R.string.text_bg_style),
            // 透明遮罩：不压暗正文，改配色时能当场看到阅读页重绘
            scrimColor = Color.Transparent,
            maxHeightFraction = 0.6f,
            endAction = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        selectImportDoc.launch {
                            mode = HandleFileContract.FILE
                            title = getString(R.string.import_str)
                            allowExtensions = arrayOf("zip")
                            otherActions = arrayListOf(SelectItem(importFormNet, -1))
                        }
                    }) {
                        Icon(imageVector = Icons.Outlined.Download, contentDescription = stringResource(R.string.import_str))
                    }
                    IconButton(onClick = {
                        selectExportDir.launch {
                            title = getString(R.string.export_str)
                        }
                    }) {
                        Icon(imageVector = Icons.Outlined.Upload, contentDescription = stringResource(R.string.export_str))
                    }
                    IconButton(onClick = { deleteStyle() }) {
                        Icon(imageVector = Icons.Outlined.Delete, contentDescription = stringResource(R.string.delete))
                    }
                }
            },
        ) {
            val contentModifier = Modifier.fillMaxWidth().weight(1f)
            when (activePanel) {
                BgPanel.RestoreLayout -> BgInlineChoicePanel(
                    title = stringResource(R.string.restore),
                    options = DefaultData.readConfigs.map { it.name },
                    selectedIndex = -1,
                    modifier = contentModifier,
                    onSelect = { i ->
                        panel = null
                        if (i >= 0) {
                            ReadBookConfig.durConfig = DefaultData.readConfigs[i].copy()
                            postEvent(EventBus.UP_CONFIG, arrayListOf(1, 2, 5, 13))
                            version++
                        }
                    },
                )

                BgPanel.UnderlineMode -> BgInlineChoicePanel(
                    title = stringResource(R.string.text_underline),
                    options = UnderlineModeNames,
                    selectedIndex = values.underlineMode.coerceIn(UnderlineModeNames.indices),
                    modifier = contentModifier,
                    onSelect = { i ->
                        panel = null
                        ReadBookConfig.durConfig.underlineMode = i
                        postEvent(EventBus.UP_CONFIG, arrayListOf(6, 9, 11))
                        version++
                    },
                )

                BgPanel.NameEditor -> BgInlineTextInputPanel(
                    title = stringResource(R.string.style_name),
                    initialText = values.name,
                    placeholder = "name",
                    modifier = contentModifier,
                    onConfirm = {
                        ReadBookConfig.durConfig.name = it
                        version++
                    },
                    onClose = { panel = null },
                )

                BgPanel.NetImport -> BgInlineTextInputPanel(
                    title = "输入地址",
                    initialText = "",
                    placeholder = null,
                    modifier = contentModifier,
                    onConfirm = { importNetConfig(it) },
                    onClose = { panel = null },
                )

                null -> ScrollArea(
                    modifier = contentModifier,
                    contentPadding = PaddingValues(horizontal = AppSpacing.lg),
                ) {
                    ListItem(
                        headlineContent = {
                            Text(
                                text = stringResource(R.string.style_name),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Medium,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        supportingContent = (values.name)?.takeIf { it.isNotBlank() }?.let { sub ->
                            {
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { panel = BgPanel.NameEditor }) {
                                    Icon(imageVector = Icons.Outlined.Edit, contentDescription = stringResource(R.string.edit))
                                }
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(
                            interactionSource = null,
                            indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                            enabled = true,
                            onClick = { panel = BgPanel.NameEditor },
                        ),
                    )
                    ListItem(
                        headlineContent = {
                            Text(
                                text = stringResource(R.string.restore),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Medium,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Outlined.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(AppIcons.sm),
                                )
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(
                            interactionSource = null,
                            indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                            enabled = true,
                            onClick = { panel = BgPanel.RestoreLayout },
                        ),
                    )
                    ListItem(
                        headlineContent = {
                            Text(
                                text = stringResource(R.string.dark_status_icon),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Medium,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Switch(checked = values.darkStatusIcon, onCheckedChange = toggleDarkStatusIcon)
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(
                            interactionSource = null,
                            indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                            enabled = true,
                            onClick = { toggleDarkStatusIcon(!values.darkStatusIcon) },
                        ),
                    )
                    ListItem(
                        headlineContent = {
                            Text(
                                text = stringResource(R.string.text_underline),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Medium,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        supportingContent = (
                            if (values.isImage) {
                                null
                            } else {
                                UnderlineModeNames.getOrElse(values.underlineMode) { "" }
                            }
                            )?.takeIf { it.isNotBlank() }?.let { sub ->
                            {
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    ColorSwatch(
                                        color = values.underlineColor,
                                        label = "A",
                                        onClick = {
                                            showColorPicker(
                                                UNDERLINE_COLOR,
                                                ReadBookConfig.durConfig.curUnderlineColor(),
                                            )
                                        },
                                    )
                                    Spacer(Modifier.width(AppSpacing.sm))
                                    IconButton(onClick = {
                                        UnderlineWidthDialog().show(
                                            childFragmentManager,
                                            "underlineWidthDialog",
                                        )
                                    }) {
                                        Icon(imageVector = Icons.Outlined.Tune, contentDescription = stringResource(R.string.underline_width_setting))
                                    }
                                }

                                Spacer(modifier = Modifier.width(AppSpacing.sm))
                                Icon(
                                    imageVector = Icons.Outlined.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(AppIcons.sm),
                                )
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(
                            interactionSource = null,
                            indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                            enabled = true,
                            onClick = {
                                if (!values.isImage) panel = BgPanel.UnderlineMode
                            },
                        ),
                    )
                    ListItem(
                        headlineContent = {
                            Text(
                                text = stringResource(R.string.text_color),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Medium,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ColorSwatch(color = values.textColor)
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(
                            interactionSource = null,
                            indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                            enabled = true,
                            onClick = {
                                showColorPicker(TEXT_COLOR, ReadBookConfig.durConfig.curTextColor())
                            },
                        ),
                    )
                    ListItem(
                        headlineContent = {
                            Text(
                                text = stringResource(R.string.bg_color),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Medium,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ColorSwatch(color = values.bgColorPreview)
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(
                            interactionSource = null,
                            indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                            enabled = true,
                            onClick = { showColorPicker(BG_COLOR, currentBgPickerColor()) },
                        ),
                    )
                    ListItem(
                        headlineContent = {
                            Text(
                                text = stringResource(R.string.text_accent_color),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Medium,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ColorSwatch(color = values.textAccentColor)
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(
                            interactionSource = null,
                            indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                            enabled = true,
                            onClick = {
                                showColorPicker(
                                    TEXT_ACCENT_COLOR,
                                    ReadBookConfig.durConfig.curTextAccentColor(),
                                )
                            },
                        ),
                    )
                    DetailSlider(
                        title = stringResource(R.string.bg_alpha),
                        value = values.bgAlpha.coerceIn(0, 100),
                        valueRange = 0..100,
                        valueFormat = { it.toString() },
                        onValueChange = {
                            ReadBookConfig.bgAlpha = it
                            postEvent(EventBus.UP_CONFIG, arrayListOf(3))
                            version++
                        },
                    )

                    BgSectionLabel(stringResource(R.string.bg_image))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    ) {
                        BgImageItem(name = null) {
                            selectBgImage.launch {
                                mode = HandleFileContract.IMAGE
                            }
                        }
                        bgAssets.forEach { name ->
                            BgImageItem(name = name) {
                                ReadBookConfig.durConfig.setCurBg(1, name)
                                postEvent(EventBus.UP_CONFIG, arrayListOf(1))
                                version++
                            }
                        }
                    }
                }
            }
        }
    }

    /** 面板展示用的不可变配置快照，只在 [version] 变化时重建。 */
    private fun readBgValues(): BgValues {
        val config = ReadBookConfig.durConfig
        return BgValues(
            name = config.name.ifBlank { "文字" },
            darkStatusIcon = config.curStatusIconDark(),
            underlineMode = config.underlineMode,
            bgAlpha = ReadBookConfig.bgAlpha,
            textColor = config.curTextColor(),
            textAccentColor = config.curTextAccentColor(),
            underlineColor = config.curUnderlineColor(),
            bgColorPreview = currentBgPickerColor(),
            isImage = ReadBook.book?.isImage == true,
        )
    }

    /** 取色器背景色初始值：颜色型背景直接解析色串，其余回落到默认蓝。 */
    private fun currentBgPickerColor(): Int {
        val config = ReadBookConfig.durConfig
        return if (config.curBgType() == 0) {
            runCatching { config.curBgStr().toColorInt() }.getOrDefault(DefaultBgPickerColor)
        } else {
            DefaultBgPickerColor
        }
    }

    /** 四处取色统一由宿主 Activity 的 `onColorSelected` 落库，这里只负责按 dialogId 拉起。 */
    private fun showColorPicker(dialogId: Int, initialColor: Int) {
        ColorPickerDialog.newBuilder()
            .setColor(initialColor)
            .setShowAlphaSlider(false)
            .setDialogType(ColorPickerDialog.TYPE_CUSTOM)
            .setDialogId(dialogId)
            .show(requireActivity())
    }

    /** 删除当前样式；已经是最后一份时提示并留在面板。 */
    private fun deleteStyle() {
        if (ReadBookConfig.deleteDur()) {
            postEvent(EventBus.UP_CONFIG, arrayListOf(1, 2, 12, 5))
            dismissAllowingStateLoss()
        } else {
            toastOnUi("数量已是最少,不能删除.")
        }
    }

    /** UP_CONFIG 回发时重读配色与下划线色块。 */
    private fun updateUnderlineColorPreview() {
        version++
    }

    private fun exportConfig(uri: Uri) {
        val exportFileName = if (ReadBookConfig.config.name.isBlank()) {
            configFileName
        } else {
            "${ReadBookConfig.config.name}.zip"
        }
        execute {
            val exportFiles = arrayListOf<File>()
            val configDir = requireContext().externalCache.getFile("readConfig")
            configDir.createFolderReplace()
            val configFile = configDir.getFile("readConfig.json")
            configFile.createFileReplace()
            val config = ReadBookConfig.getExportConfig()
            val fontPath = ReadBookConfig.textFont
            if (fontPath.isNotEmpty()) {
                val fontDoc = FileDoc.fromFile(fontPath)
                val fontName = fontDoc.name
                val fontInputStream = fontDoc.openInputStream().getOrNull()
                fontInputStream?.use {
                    val fontExportFile = FileUtils.createFileIfNotExist(configDir, fontName)
                    fontExportFile.outputStream().use { out ->
                        it.copyTo(out)
                    }
                    config.textFont = fontName
                    exportFiles.add(fontExportFile)
                }
            }
            configFile.writeText(GSON.toJson(config))
            exportFiles.add(configFile)
            repeat(2) {
                val path = ReadBookConfig.durConfig.getBgPath(it) ?: return@repeat
                val bgExportFile = copyBgImage(path, configDir) ?: return@repeat
                exportFiles.add(bgExportFile)
            }
            val configZipPath = FileUtils.getPath(requireContext().externalCache, configFileName)
            if (ZipUtils.zipFiles(exportFiles, File(configZipPath))) {
                val exportDir = FileDoc.fromDir(uri)
                exportDir.find(exportFileName)?.delete()
                val exportFileDoc = exportDir.createFileIfNotExist(exportFileName)
                exportFileDoc.openOutputStream().getOrThrow().use { out ->
                    File(configZipPath).inputStream().use {
                        it.copyTo(out)
                    }
                }
            }
        }.onSuccess {
            toastOnUi("导出成功, 文件名为 $exportFileName")
        }.onError {
            it.printOnDebug()
            AppLog.put("导出失败:${it.localizedMessage}", it)
            longToast("导出失败:${it.localizedMessage}")
        }
    }

    private fun copyBgImage(path: String, configDir: File): File? {
        val bgName = FileUtils.getName(path)
        val bgFile = File(path)
        if (bgFile.exists()) {
            val bgExportFile = File(FileUtils.getPath(configDir, bgName))
            if (!bgExportFile.exists()) {
                bgFile.copyTo(bgExportFile)
                return bgExportFile
            }
        }
        return null
    }

    /** 网络导入：切到地址输入子面板，确定后由 Compose 侧调用 [importNetConfig]。 */
    private fun importNetConfigAlert() {
        panel = BgPanel.NetImport
    }

    private fun importNetConfig(url: String) {
        execute {
            okHttpClient.newCallResponseBody {
                url(url)
            }.bytes().let {
                importConfig(it)
            }
        }.onError {
            longToast(it.stackTraceStr)
        }
    }

    private fun importConfig(uri: Uri) {
        execute {
            importConfig(uri.readBytes(requireContext()))
        }.onError {
            it.printOnDebug()
            longToast("导入失败:${it.localizedMessage}")
        }
    }

    private fun importConfig(byteArray: ByteArray) {
        execute {
            ReadBookConfig.import(byteArray)
        }.onSuccess {
            ReadBookConfig.durConfig = it
            postEvent(EventBus.UP_CONFIG, arrayListOf(1, 2, 5))
            toastOnUi("导入成功")
        }.onError {
            it.printOnDebug()
            longToast("导入失败:${it.localizedMessage}")
        }
    }

    private fun setBgFromUri(uri: Uri) {
        if (uri.scheme?.lowercase() in listOf("http", "https")) {
            lifecycleScope.launch {
                kotlin.runCatching {
                    appCtx.toastOnUi("下载图片中...")
                    val analyzeUrl = AnalyzeUrl(uri.toString())
                    val url = analyzeUrl.urlNoQuery
                    var file = requireContext().externalFiles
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
                    file = FileUtils.createFileIfNotExist(file, "bg", fileName)
                    res.body.byteStream().use { inputStream ->
                        FileOutputStream(file).use { outputStream ->
                            inputStream.copyTo(outputStream)
                        }
                    }
                    ReadBookConfig.durConfig.setCurBg(2, fileName)
                    postEvent(EventBus.UP_CONFIG, arrayListOf(1))
                }.onSuccess {
                    appCtx.toastOnUi("设定成功")
                }.onFailure {
                    appCtx.toastOnUi(it.localizedMessage)
                }
            }
            return
        }
        readUri(uri) { fileDoc, inputStream ->
            kotlin.runCatching {
                var file = requireContext().externalFiles
                val suffix = if (fileDoc.name.contains(".9.png", true)) {
                    ".9.png"
                } else {
                    "." + fileDoc.name.substringAfterLast(".")
                }
                val fileName = uri.inputStream(requireContext()).getOrThrow().use {
                    MD5Utils.md5Encode(it) + suffix
                }
                file = FileUtils.createFileIfNotExist(file, "bg", fileName)
                FileOutputStream(file).use { outputStream ->
                    inputStream.copyTo(outputStream)
                }
                ReadBookConfig.durConfig.setCurBg(2, fileName)
                postEvent(EventBus.UP_CONFIG, arrayListOf(1))
            }.onFailure {
                appCtx.toastOnUi(it.localizedMessage)
            }
        }
    }
}

/** 面板展示用的不可变配置快照，只在 `version` 变化时重建。 */
private data class BgValues(
    val name: String,
    val darkStatusIcon: Boolean,
    val underlineMode: Int,
    val bgAlpha: Int,
    val textColor: Int,
    val textAccentColor: Int,
    val underlineColor: Int,
    val bgColorPreview: Int,
    val isImage: Boolean,
)

/** 小节标题：强调色 + 标题字号，随阅读菜单配色走。 */
@Composable
private fun BgSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium.copy(
            color = MaterialTheme.colorScheme.primary,
            fontFamily = LocalAppFonts.current.heading,
        ),
        modifier = Modifier.padding(top = AppSpacing.lg, bottom = AppSpacing.xs),
    )
}

/**
 * 内联取值面板：单选项铺在同一窗口的内容区，点选即生效并收起。
 * [modifier] 由外层 `ColumnScope` 传入并已带 `weight(1f)`。
 */
@Composable
private fun BgInlineChoicePanel(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit,
) {
    ScrollArea(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(
            horizontal = AppSpacing.lg,
            vertical = AppSpacing.md,
        ),
    ) {
        BgSectionLabel(title)
        M3RadioGroup(
            options = options,
            selectedIndex = selectedIndex,
            onSelect = onSelect,
        )
    }
}

/**
 * 内联单行文本输入面板：底部自带取消/确认，确认后由 [onConfirm] 落库、[onClose] 收起。
 */
@Composable
private fun BgInlineTextInputPanel(
    title: String,
    initialText: String,
    placeholder: String?,
    modifier: Modifier = Modifier,
    onConfirm: (String) -> Unit,
    onClose: () -> Unit,
) {
    var text by remember(initialText) { mutableStateOf(initialText) }
    ScrollArea(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(
            horizontal = AppSpacing.lg,
            vertical = AppSpacing.md,
        ),
    ) {
        BgSectionLabel(title)
        M3Input(value = text, onValueChange = { text = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, placeholder = placeholder.orEmpty())
        Spacer(Modifier.height(AppSpacing.lg))
        Row(
            horizontalArrangement = Arrangement.End,
            modifier = Modifier.fillMaxWidth(),
        ) {
            TextButton(onClick = onClose) {
                Text(text = stringResource(R.string.cancel))
            }
            Spacer(modifier = Modifier.width(AppSpacing.sm))
            Button(onClick = {
                onConfirm(text)
                onClose()
            }) {
                Text(text = stringResource(R.string.confirm))
            }
        }
    }
}

/** 取色预览色块：可选的 `label` 用于下划线色块上的「A」。 */
@Composable
private fun ColorSwatch(
    color: Int,
    label: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(appRadius())
    val textColor = if (ColorUtils.isColorLight(color)) Color.Black else Color.White
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(shape)
            .background(Color(color))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = null,
                        indication = ripple(color = textColor),
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (label != null) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = textColor,
                    fontFamily = LocalAppFonts.current.body,
                ),
            )
        }
    }
}

/**
 * 背景缩略图条目：`name == null` 是「选图」入口，否则是 assets/bg 下的一张内置背景。
 * 位图解码走文件级共享的单线程 IO（见 [BgThumbDecodeDispatcher]）。
 */
@Composable
private fun BgImageItem(
    name: String?,
    onClick: () -> Unit,
) {
    val context = LocalContext.current

    val shape = RoundedCornerShape(appRadius())
    val bitmap by produceState<ImageBitmap?>(null, name) {
        value = if (name == null) {
            null
        } else {
            withContext(BgThumbDecodeDispatcher) {
                runCatching {
                    context.assets.open("bg/$name").use { stream ->
                        BitmapFactory.decodeStream(stream)?.asImageBitmap()
                    }
                }.getOrNull()
            }
        }
    }
    Box(
        modifier = Modifier
            .width(72.dp)
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = onClick,
            )
            .padding(AppSpacing.xs),
    ) {
        Box(
            modifier = Modifier
                .size(width = 64.dp, height = 72.dp)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (name == null) {
                Icon(imageVector = Icons.Outlined.AddPhotoAlternate, contentDescription = stringResource(R.string.select_image), modifier = Modifier.size(AppIcons.lg), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                bitmap?.let {
                    Image(
                        bitmap = it,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
            }
        }
    }
}
