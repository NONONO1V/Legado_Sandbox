package io.legado.app.ui.config

import android.net.Uri
import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.graphics.toColorInt
import androidx.lifecycle.lifecycleScope
import com.jaredrummler.android.colorpicker.ColorPickerDialog
import com.jaredrummler.android.colorpicker.ColorPickerDialogListener
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.constant.EventBus
import io.legado.app.help.ExportResultHandler
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.BubblePackageManager
import io.legado.app.help.http.newCallResponseBody
import io.legado.app.help.http.okHttpClient
import io.legado.app.lib.dialogs.alert
import io.legado.app.lib.dialogs.selector
import io.legado.app.model.ImageProvider
import io.legado.app.ui.association.ImportUrlDialogHelper
import io.legado.app.ui.browser.WebViewActivity
import io.legado.app.ui.code.CodeEditActivity
import io.legado.app.ui.code.CodeEditLauncher
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.widget.number.InputNumberDialog
import io.legado.app.utils.ACache
import io.legado.app.utils.SvgUtils
import io.legado.app.utils.externalFiles
import io.legado.app.utils.getFile
import io.legado.app.utils.isAbsUrl
import io.legado.app.utils.postEvent
import io.legado.app.utils.sendToClip
import io.legado.app.utils.share
import io.legado.app.utils.showHelp
import io.legado.app.utils.splitNotBlank
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.FileOutputStream
import java.util.Locale

/** SVG 模板里的两个占位符（颜色 / 数字），用字符拼接避免 Kotlin 字符串模板转义 */
private val svgColorPlaceholder: String = '$' + "{color}"
private val svgNumPlaceholder: String = '$' + "{num}"

/**
 * 段评气泡管理 Activity（Compose）。
 *
 * UI 全在 [BubbleManageScreen]（Compose 从零写），本类只负责**逻辑层**：气泡包的增删改、
 * 应用、导入导出分享、置顶，以及复用原项目的平台选择器（`selector` / `alert` /
 * `ColorPickerDialog` / `InputNumberDialog` / `CodeEditActivity`）。与旧的
 * View + RecyclerView 版本能力一致。
 *
 * 入口：我的 → 主题设置 → 气泡管理。
 */
class BubbleManageActivity :
    BaseComposeActivity(),
    ColorPickerDialogListener {

    private var state by mutableStateOf(BubbleManageUiState())

    /** 正在编辑的本地条目；null 表示新建 */
    private var editingEntry: BubblePackageManager.Entry? = null
    private var svgCursorPosition: Int = 0

    private val importPackage = registerForActivityResult(HandleFileContract()) {
        it.uri?.let(::importZip)
    }

    private val exportPackage = registerForActivityResult(HandleFileContract()) {
        ExportResultHandler.handleExportResult(this, it, onCopy = { text ->
            sendToClip(text)
        })
    }

    private val svgEditLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            CodeEditLauncher.readText(result.data)?.let { text ->
                state = state.copy(editConfig = state.editConfig?.copy(svgTemplate = text))
                svgCursorPosition = result.data?.getIntExtra("cursorPosition", text.length) ?: text.length
            }
        }
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        // Android 13+ 预测性返回：多选态下返回键先退出多选
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (state.multiSelect) {
                        exitMultiSelectMode()
                    } else {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                        isEnabled = true
                    }
                }
            },
        )
        loadPackages()
    }

    override fun onResume() {
        super.onResume()
        loadPackages()
    }

    @Composable
    override fun ComposeContent() {
        BubbleManageScreen(state = state, onAction = ::handleAction)
    }

    private fun handleAction(action: BubbleManageAction) {
        when (action) {
            BubbleManageAction.Back -> finish()

            BubbleManageAction.Help -> showBubbleHelp()

            is BubbleManageAction.SetForceSoftware -> {
                AppConfig.forceSoftwareParagraphBubble = action.enabled
                state = state.copy(forceSoftwareBubble = action.enabled)
                notifyBubbleChanged()
            }

            BubbleManageAction.Add -> showAddActions()

            is BubbleManageAction.OpenEntryActions -> showActions(action.entry)

            is BubbleManageAction.Apply -> applyEntry(action.entry)

            is BubbleManageAction.Edit -> openEdit(action.entry)

            is BubbleManageAction.Export -> exportPackage(action.entry)

            is BubbleManageAction.Share -> sharePackage(action.entry)

            is BubbleManageAction.RequestDelete ->
                state = state.copy(confirmDeleteEntry = action.entry)

            is BubbleManageAction.DeleteEntryConfirmed -> {
                BubblePackageManager.deleteLocal(action.entry)
                notifyBubbleChanged()
                state = state.copy(confirmDeleteEntry = null)
                loadPackages()
            }

            BubbleManageAction.DeleteSelectedConfirmed -> {
                selectedEntries().forEach { BubblePackageManager.deleteLocal(it) }
                exitMultiSelectMode()
                notifyBubbleChanged()
                state = state.copy(confirmDeleteSelected = false)
                loadPackages()
            }

            BubbleManageAction.CancelDelete ->
                state = state.copy(confirmDeleteEntry = null, confirmDeleteSelected = false)

            is BubbleManageAction.LongPress -> enterMultiSelect(action.entry.dirName)

            is BubbleManageAction.ToggleSelect -> toggleSelection(action.dirName)

            BubbleManageAction.SelectAllOrClear -> selectAllOrClear()

            BubbleManageAction.ToTopSelected -> toTopSelected()

            BubbleManageAction.ExportSelected -> exportSelected()

            BubbleManageAction.RequestDeleteSelected ->
                state = state.copy(confirmDeleteSelected = true)

            BubbleManageAction.ExitMultiSelect -> exitMultiSelectMode()

            is BubbleManageAction.EditName ->
                state = state.copy(editConfig = state.editConfig?.copy(name = action.name))

            is BubbleManageAction.PickColor -> showColorPicker(action.target)

            BubbleManageAction.OpenSizePicker -> showSizeScalePicker()

            BubbleManageAction.OpenSvgEditor -> openSvgEditor()

            BubbleManageAction.SaveEdit -> saveEdit()

            BubbleManageAction.CancelEdit -> {
                state = state.copy(editing = false, editConfig = null)
                editingEntry = null
            }
        }
    }

    private fun loadPackages() {
        state = state.copy(
            entries = BubblePackageManager.loadEntries(),
            activeDirName = BubblePackageManager.activeDirName(),
            forceSoftwareBubble = AppConfig.forceSoftwareParagraphBubble,
        )
    }

    // ── 新增 / 导入 ───────────────────────────────────────────────

    private fun showAddActions() {
        selector(
            getString(R.string.add),
            listOf(
                getString(R.string.bubble_create_manual),
                getString(R.string.bubble_import_zip),
                getString(R.string.import_on_line),
            ),
        ) { _, index ->
            when (index) {
                0 -> openEditNew()
                1 -> importPackage.launch {
                    mode = HandleFileContract.FILE
                    title = getString(R.string.bubble_import_zip)
                    allowExtensions = arrayOf("zip")
                }
                2 -> showImportUrlDialog()
            }
        }
    }

    private fun showImportUrlDialog() {
        val aCache = ACache.get(cacheDir = false)
        val cacheUrls: MutableList<String> = aCache
            .getAsString("bubbleImportUrls")
            ?.splitNotBlank(",")
            ?.toMutableList() ?: mutableListOf()
        alert(titleResource = R.string.import_on_line) {
            val alertBinding = ImportUrlDialogHelper.createBinding(
                layoutInflater = layoutInflater,
                context = this@BubbleManageActivity,
                lifecycleOwner = this@BubbleManageActivity,
                cacheUrls = cacheUrls,
                onUrlsChanged = {
                    aCache.put("bubbleImportUrls", it.joinToString(","))
                },
                openBrowser = { url ->
                    startActivity<WebViewActivity> {
                        putExtra("url", url)
                    }
                },
            )
            customView { alertBinding.root }
            okButton {
                val text = alertBinding.editView.text?.toString()?.trim()
                if (text.isNullOrEmpty()) {
                    toastOnUi(R.string.please_input_url)
                    return@okButton
                }
                if (!text.isAbsUrl()) {
                    toastOnUi(R.string.url_format_error)
                    return@okButton
                }
                if (!cacheUrls.contains(text)) {
                    cacheUrls.add(0, text)
                    aCache.put("bubbleImportUrls", cacheUrls.joinToString(","))
                }
                importZipFromUrl(text)
            }
            cancelButton()
        }
    }

    private fun importZipFromUrl(url: String) {
        lifecycleScope.launch {
            kotlin.runCatching {
                withContext(Dispatchers.IO) {
                    val bytes = okHttpClient.newCallResponseBody { url(url) }.bytes()
                    val file = externalFiles.getFile("bubbleImports", "import_${System.currentTimeMillis()}.zip")
                    file.parentFile?.mkdirs()
                    FileOutputStream(file).use { it.write(bytes) }
                    BubblePackageManager.importZip(file)
                }
            }.onSuccess { entries ->
                val msg = if (entries.size > 1) {
                    getString(R.string.bubble_import_count_success, entries.size)
                } else {
                    getString(R.string.import_success)
                }
                toastOnUi(msg)
                loadPackages()
            }.onFailure {
                toastOnUi(it.localizedMessage)
            }
        }
    }

    private fun importZip(uri: Uri) {
        lifecycleScope.launch {
            kotlin.runCatching {
                val file = externalFiles.getFile("bubbleImports", "import_${System.currentTimeMillis()}.zip")
                file.parentFile?.mkdirs()
                contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(file).use { output -> input.copyTo(output) }
                } ?: throw IllegalArgumentException(getString(R.string.file_not_exist))
                withContext(Dispatchers.IO) { BubblePackageManager.importZip(file) }
            }.onSuccess { entries ->
                val msg = if (entries.size > 1) {
                    getString(R.string.bubble_import_count_success, entries.size)
                } else {
                    getString(R.string.import_success)
                }
                toastOnUi(msg)
                loadPackages()
            }.onFailure {
                toastOnUi(it.localizedMessage)
            }
        }
    }

    // ── 单项目操作 ────────────────────────────────────────────────

    private fun showActions(entry: BubblePackageManager.Entry) {
        val actions = if (entry.source == BubblePackageManager.Source.BUILTIN) {
            listOf(Action.APPLY)
        } else {
            buildList {
                add(Action.APPLY)
                add(Action.EDIT)
                add(Action.EXPORT)
                add(Action.SHARE)
                if (entry.dirName != BubblePackageManager.activeDirName()) {
                    add(Action.DELETE)
                }
            }
        }
        selector(entry.config.name, actions.map { getString(it.titleRes) }) { _, index ->
            when (actions[index]) {
                Action.APPLY -> applyEntry(entry)
                Action.EDIT -> openEdit(entry)
                Action.EXPORT -> exportPackage(entry)
                Action.SHARE -> sharePackage(entry)
                Action.DELETE -> state = state.copy(confirmDeleteEntry = entry)
            }
        }
    }

    private fun applyEntry(entry: BubblePackageManager.Entry) {
        BubblePackageManager.apply(entry)
        notifyBubbleChanged()
        loadPackages()
        toastOnUi(R.string.success)
    }

    private fun exportPackage(entry: BubblePackageManager.Entry) {
        lifecycleScope.launch {
            kotlin.runCatching {
                withContext(Dispatchers.IO) { BubblePackageManager.exportZip(entry) }
            }.onSuccess { zip ->
                exportPackage.launch {
                    mode = HandleFileContract.EXPORT
                    title = getString(R.string.export_str)
                    fileData = HandleFileContract.FileData(zip.name, zip, "application/zip")
                }
            }.onFailure {
                toastOnUi(it.localizedMessage)
            }
        }
    }

    private fun sharePackage(entry: BubblePackageManager.Entry) {
        lifecycleScope.launch {
            kotlin.runCatching {
                withContext(Dispatchers.IO) { BubblePackageManager.exportZip(entry) }
            }.onSuccess { zip ->
                share(zip, "application/zip")
            }.onFailure {
                toastOnUi(it.localizedMessage)
            }
        }
    }

    // ── 编辑表单 ──────────────────────────────────────────────────

    private fun openEditNew() {
        editingEntry = null
        val config = BubblePackageManager.builtinConfig().copy(
            name = getString(R.string.bubble_custom_name),
            dirName = "",
            updatedAt = System.currentTimeMillis(),
        )
        state = state.copy(editing = true, editIsNew = true, editConfig = config)
    }

    private fun openEdit(entry: BubblePackageManager.Entry) {
        if (entry.source == BubblePackageManager.Source.BUILTIN) return
        editingEntry = entry
        val config = entry.config.copy(dirName = entry.dirName)
        state = state.copy(editing = true, editIsNew = false, editConfig = config)
    }

    private fun saveEdit() {
        val config = state.editConfig ?: return
        val entry = editingEntry
        val next = config.copy(
            name = config.name,
            dirName = entry?.dirName.orEmpty(),
        )
        runCatching {
            requireValidSvg(next)
            BubblePackageManager.addOrUpdate(next, entry)
        }.onSuccess {
            if (entry?.dirName == BubblePackageManager.activeDirName()) {
                notifyBubbleChanged()
            }
            state = state.copy(editing = false, editConfig = null)
            editingEntry = null
            loadPackages()
        }.onFailure {
            toastOnUi(it.localizedMessage ?: getString(R.string.error))
        }
    }

    private fun showColorPicker(target: BubbleColorTarget) {
        val config = state.editConfig ?: return
        val current = when (target) {
            BubbleColorTarget.DAY_NORMAL -> colorOrDefault(config.dayNormalColor, false)
            BubbleColorTarget.DAY_EMPHASIS -> colorOrDefault(config.dayEmphasisColor, true)
            BubbleColorTarget.NIGHT_NORMAL -> colorOrDefault(config.nightNormalColor, false)
            BubbleColorTarget.NIGHT_EMPHASIS -> colorOrDefault(config.nightEmphasisColor, true)
        }
        ColorPickerDialog.newBuilder()
            .setColor(current.toColorInt())
            .setShowAlphaSlider(false)
            .setDialogType(ColorPickerDialog.TYPE_CUSTOM)
            .setDialogId(target.dialogId)
            .show(this)
    }

    override fun onColorSelected(dialogId: Int, color: Int) {
        val config = state.editConfig ?: return
        val hex = String.format(Locale.ROOT, "#%06X", color and 0x00FFFFFF)
        state = state.copy(
            editConfig = when (dialogId) {
                BubbleColorTarget.DAY_NORMAL.dialogId -> config.copy(dayNormalColor = hex)
                BubbleColorTarget.DAY_EMPHASIS.dialogId -> config.copy(dayEmphasisColor = hex)
                BubbleColorTarget.NIGHT_NORMAL.dialogId -> config.copy(nightNormalColor = hex)
                BubbleColorTarget.NIGHT_EMPHASIS.dialogId -> config.copy(nightEmphasisColor = hex)
                else -> config
            },
        )
    }

    override fun onDialogDismissed(dialogId: Int) = Unit

    private fun showSizeScalePicker() {
        val config = state.editConfig ?: return
        InputNumberDialog(this, isDecimalMode = true)
            .setTitle(getString(R.string.bubble_size_scale_title))
            .setMinValue((BubblePackageManager.MIN_SIZE_SCALE * 10).toInt())
            .setMaxValue((BubblePackageManager.MAX_SIZE_SCALE * 10).toInt())
            .setValue(
                (config.sizeScale.coerceIn(BubblePackageManager.MIN_SIZE_SCALE, BubblePackageManager.MAX_SIZE_SCALE) * 10).toInt(),
            )
            .show {
                val latest = state.editConfig ?: config
                state = state.copy(
                    editConfig = latest.copy(
                        sizeScale = (it / 10f).coerceIn(
                            BubblePackageManager.MIN_SIZE_SCALE,
                            BubblePackageManager.MAX_SIZE_SCALE,
                        ),
                    ),
                )
            }
    }

    private fun openSvgEditor() {
        val svg = state.editConfig?.svgTemplate.orEmpty()
        svgEditLauncher.launch(
            android.content.Intent(this, CodeEditActivity::class.java).apply {
                CodeEditLauncher.putText(this, svg)
                putExtra("title", getString(R.string.bubble_svg_template_title))
                putExtra("cursorPosition", svgCursorPosition.coerceIn(0, svg.length))
            },
        )
    }

    private fun requireValidSvg(config: BubblePackageManager.Config) {
        val color = config.dayNormalColor?.takeIf { it.isNotBlank() }
            ?: BubblePackageManager.DEFAULT_NORMAL_COLOR
        color.toColorInt()
        val svg = config.svgTemplate
            .replace(svgColorPlaceholder, color)
            .replace(svgNumPlaceholder, "1")
        require(
            SvgUtils.createBitmap(ByteArrayInputStream(svg.toByteArray()), 128, 128) != null,
        ) {
            getString(R.string.error_decode_bitmap)
        }
    }

    private fun colorOrDefault(value: String?, emphasis: Boolean): String {
        val fallback = if (emphasis) {
            BubblePackageManager.DEFAULT_EMPHASIS_COLOR
        } else {
            BubblePackageManager.DEFAULT_NORMAL_COLOR
        }
        val normalized = value?.trim()
            ?.takeIf { it.isNotBlank() }
            ?.let { if (it.startsWith("#")) it else "#$it" }
            ?: fallback
        return runCatching {
            normalized.toColorInt()
            normalized
        }.getOrDefault(fallback)
    }

    // ── 多选 ──────────────────────────────────────────────────────

    private fun selectedEntries(): List<BubblePackageManager.Entry> = state.entries.filter { it.dirName in state.selectedDirNames }

    private fun enterMultiSelect(dirName: String) {
        state = state.copy(multiSelect = true, selectedDirNames = setOf(dirName))
    }

    private fun exitMultiSelectMode() {
        if (!state.multiSelect) return
        state = state.copy(multiSelect = false, selectedDirNames = emptySet())
    }

    private fun toggleSelection(dirName: String) {
        val next = if (dirName in state.selectedDirNames) {
            state.selectedDirNames - dirName
        } else {
            state.selectedDirNames + dirName
        }
        state = if (next.isEmpty()) {
            state.copy(multiSelect = false, selectedDirNames = emptySet())
        } else {
            state.copy(selectedDirNames = next)
        }
    }

    private fun selectAllOrClear() {
        state = if (state.selectedDirNames.size == state.entries.size) {
            state.copy(multiSelect = false, selectedDirNames = emptySet())
        } else {
            state.copy(selectedDirNames = state.entries.map { it.dirName }.toSet())
        }
    }

    private fun toTopSelected() {
        val entries = selectedEntries()
        if (entries.isEmpty()) {
            toastOnUi(R.string.bubble_select_at_least_one)
            return
        }
        BubblePackageManager.toTop(entries)
        exitMultiSelectMode()
        loadPackages()
    }

    private fun exportSelected() {
        val entries = selectedEntries()
        if (entries.isEmpty()) {
            toastOnUi(R.string.bubble_select_at_least_one)
            return
        }
        lifecycleScope.launch {
            kotlin.runCatching {
                withContext(Dispatchers.IO) { BubblePackageManager.exportZip(entries) }
            }.onSuccess { zip ->
                exportPackage.launch {
                    mode = HandleFileContract.EXPORT
                    title = getString(R.string.export_str)
                    fileData = HandleFileContract.FileData(zip.name, zip, "application/zip")
                }
                exitMultiSelectMode()
            }.onFailure {
                toastOnUi(it.localizedMessage)
            }
        }
    }

    // ── 杂项 ──────────────────────────────────────────────────────

    private fun notifyBubbleChanged() {
        ImageProvider.clear()
        postEvent(EventBus.UP_CONFIG, arrayListOf(5))
    }

    private fun showBubbleHelp() {
        showHelp("bubbleHelp")
    }

    private enum class Action(@androidx.annotation.StringRes val titleRes: Int) {
        APPLY(R.string.apply),
        EDIT(R.string.edit),
        EXPORT(R.string.export_str),
        SHARE(R.string.share),
        DELETE(R.string.delete),
    }
}
