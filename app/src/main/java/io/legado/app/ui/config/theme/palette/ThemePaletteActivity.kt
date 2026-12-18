package io.legado.app.ui.config.theme.palette

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.help.config.ApplicationThemeManager
import io.legado.app.lib.dialogs.SelectItem
import io.legado.app.ui.config.theme.tokens.ThemeTokensEditActivity
import io.legado.app.ui.theme.M3ThemeRoles
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.utils.GSON
import io.legado.app.utils.launch
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 主题配色列表页（M3）的宿主。
 *
 * 列表数据、应用、编辑跳转、新建/重命名、原生导入导出、删除都收在这里；
 * 展示与卡片绘制全在 [ThemePaletteScreen]。
 */
class ThemePaletteActivity : BaseComposeActivity() {

    private var state by mutableStateOf(ThemePaletteUiState())

    private val importTheme = registerForActivityResult(HandleFileContract()) { result ->
        val uri = result.uri ?: return@registerForActivityResult
        lifecycleScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val file = cacheFileFrom(uri)
                    ApplicationThemeManager.importFile(
                        file,
                        ApplicationThemeManager.getImportOptions(this@ThemePaletteActivity),
                    )
                }
            }.onSuccess {
                toastOnUi(R.string.success)
                refresh()
            }.onFailure {
                toastOnUi(it.localizedMessage ?: getString(R.string.error))
            }
        }
    }

    private val exportTheme = registerForActivityResult(HandleFileContract()) {
        if (it.uri != null) toastOnUi(R.string.success)
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        refresh()
    }

    override fun onResume() {
        super.onResume()
        // 从编辑页回来可能改过名字或配色，对齐一次
        refresh()
    }

    @Composable
    override fun ComposeContent() {
        ThemePaletteScreen(state = state, onAction = ::handleAction)
    }

    private fun handleAction(action: ThemePaletteAction) {
        when (action) {
            is ThemePaletteAction.SetQuery -> state = state.copy(query = action.query)

            is ThemePaletteAction.Apply -> find(action.id)?.let { applyTheme(it) }

            is ThemePaletteAction.Edit -> startActivity<ThemeTokensEditActivity> {
                putExtra(ThemeTokensEditActivity.EXTRA_ID, action.id)
            }

            is ThemePaletteAction.UpdateCurrent -> updateCurrent(action.id)

            is ThemePaletteAction.Rename -> state = state.copy(
                dialog = ThemePaletteDialog.NameInput(action.id, action.name),
            )

            is ThemePaletteAction.Delete -> state = state.copy(
                dialog = ThemePaletteDialog.ConfirmDelete(action.id, action.name),
            )

            is ThemePaletteAction.Export -> find(action.id)?.let(::exportConfig)

            ThemePaletteAction.Create -> state = state.copy(
                dialog = ThemePaletteDialog.NameInput(null, ""),
            )

            ThemePaletteAction.Import -> launchImport()

            ThemePaletteAction.PasteImport -> state = state.copy(
                dialog = ThemePaletteDialog.PasteImport,
            )

            is ThemePaletteAction.ConfirmPasteImport -> importFromPaletteText(action.text)

            ThemePaletteAction.ExportCurrent -> exportCurrent()

            ThemePaletteAction.DismissDialog -> state = state.copy(dialog = null)

            is ThemePaletteAction.ConfirmName -> confirmName(action.id, action.name)

            is ThemePaletteAction.ConfirmDelete -> deleteTheme(action.id)

            ThemePaletteAction.Back -> finish()
        }
    }

    private fun find(id: String): ApplicationThemeManager.Config? = ApplicationThemeManager.load().firstOrNull { it.id == id }

    /** 重新读一遍主题列表，并算好各自的摘要与"是否当前" */
    private fun refresh() {
        lifecycleScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    ApplicationThemeManager.load().map { config ->
                        val isBuiltin = config.id == ApplicationThemeManager.builtinThemeId
                        ThemePaletteItem(
                            id = config.id,
                            name = config.name,
                            // 内置主题不显示作者；作者没填就留空，卡片只显示主题名
                            author = if (isBuiltin) "" else config.author,
                            summary = ApplicationThemeManager.summary(this@ThemePaletteActivity, config),
                            isCurrent = ApplicationThemeManager.isCurrent(this@ThemePaletteActivity, config),
                            isBuiltin = isBuiltin,
                            dayRoles = config.dayM3Roles,
                            nightRoles = config.nightM3Roles,
                        )
                    }
                }
            }.onSuccess { items ->
                state = state.copy(items = items, loading = false, error = null)
            }.onFailure {
                state = state.copy(items = emptyList(), loading = false, error = it.localizedMessage)
            }
        }
    }

    private fun applyTheme(config: ApplicationThemeManager.Config) {
        runCatching { ApplicationThemeManager.apply(this, config) }
            .onSuccess {
                toastOnUi(R.string.application_theme_applied)
                refresh()
            }
            .onFailure { toastOnUi(it.localizedMessage ?: getString(R.string.error)) }
    }

    /** 「更新为当前组合」：把当前生效的配色/组件覆盖回这套主题 */
    private fun updateCurrent(id: String) {
        val config = find(id) ?: return
        runCatching {
            ApplicationThemeManager.replace(
                ApplicationThemeManager.captureCurrent(this, config.name, config.id),
            )
        }.onSuccess {
            toastOnUi(R.string.success)
            refresh()
        }.onFailure { toastOnUi(it.localizedMessage ?: getString(R.string.error)) }
    }

    /**
     * 名称弹窗的确认：`id == null` 为新建，否则重命名。
     *
     * 与旧 View 版一致——校验不过（空名 / 重名）**不关窗**，只弹提示。
     */
    private fun confirmName(id: String?, rawName: String) {
        val name = rawName.trim()
        if (name.isBlank()) {
            toastOnUi(R.string.input_is_empty)
            return
        }
        runCatching {
            val created: ApplicationThemeManager.Config? = if (id == null) {
                val config = ApplicationThemeManager.captureCurrent(this@ThemePaletteActivity, name)
                ApplicationThemeManager.add(config)
                config
            } else {
                ApplicationThemeManager.rename(id, name)
                null
            }
            created
        }.onSuccess { created ->
            state = state.copy(dialog = null)
            refresh()
            // 新建后直接进编辑器，省得用户再点一次
            if (created != null) {
                startActivity<ThemeTokensEditActivity> {
                    putExtra(ThemeTokensEditActivity.EXTRA_ID, created.id)
                }
            }
        }.onFailure { toastOnUi(R.string.application_theme_name_exists) }
    }

    private fun deleteTheme(id: String) {
        // 沿用上次保存的删除范围，不再每次弹多选
        ApplicationThemeManager.delete(this, id)
        state = state.copy(dialog = null)
        refresh()
    }

    /**
     * 把粘贴的 Material Palette Kotlin 文本解析成日 / 夜角色色，落成一套新主题并进编辑器。
     * 名字用基础名 + 递增编号避开现有重名（管理器要求唯一）。
     */
    private fun importFromPaletteText(text: String) {
        val roles = M3ThemeRoles.parseMaterialPalette(text)
        if (roles == null) {
            toastOnUi(R.string.theme_palette_paste_invalid)
            return
        }
        val existing = ApplicationThemeManager.load().map { it.name }.toSet()
        val base = getString(R.string.theme_palette_paste_default_name)
        var name = base
        var n = 2
        while (name in existing) {
            name = "$base $n"
            n++
        }
        val config = ApplicationThemeManager.Config(
            name = name,
            dayM3Roles = roles.first,
            nightM3Roles = roles.second,
        )
        runCatching { ApplicationThemeManager.add(config) }
            .onSuccess {
                state = state.copy(dialog = null)
                refresh()
                toastOnUi(R.string.theme_palette_paste_created)
                startActivity<ThemeTokensEditActivity> {
                    putExtra(ThemeTokensEditActivity.EXTRA_ID, config.id)
                }
            }.onFailure { toastOnUi(it.localizedMessage ?: getString(R.string.error)) }
    }

    private fun exportConfig(config: ApplicationThemeManager.Config) {
        lifecycleScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    ApplicationThemeManager.exportConfig(this@ThemePaletteActivity, config)
                }
            }.onSuccess { launchExportFile(it) }
                .onFailure { toastOnUi(it.localizedMessage ?: getString(R.string.error)) }
        }
    }

    /** 导出当前生效主题；未选中主题时由管理器从当前状态快照生成 */
    private fun exportCurrent() {
        lifecycleScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    ApplicationThemeManager.exportCurrent(this@ThemePaletteActivity)
                }
            }.onSuccess { launchExportFile(it) }
                .onFailure { toastOnUi(it.localizedMessage ?: getString(R.string.error)) }
        }
    }

    private fun launchExportFile(file: File) {
        exportTheme.launch {
            mode = HandleFileContract.EXPORT
            title = getString(R.string.application_theme_export)
            fileData = HandleFileContract.FileData(file.name, file, "application/zip")
            onlyOtherActions = true
            otherActions = arrayListOf(
                SelectItem(getString(R.string.sys_folder_picker), HandleFileContract.DIR),
                SelectItem(getString(R.string.app_folder_picker), 10),
                SelectItem(getString(R.string.manual_input), 112),
            )
        }
    }

    private fun launchImport() {
        importTheme.launch {
            mode = HandleFileContract.FILE
            title = getString(R.string.application_theme_import)
            // 只接受本 App 导出的原生主题包
            allowExtensions = arrayOf("zip")
        }
    }

    /** 把选中的文件复制进缓存，交给导入器（导入器按文件后缀分辨 zip / gzip / json） */
    private fun cacheFileFrom(uri: android.net.Uri): File {
        val dir = cacheDir.resolve("themeImport").apply { mkdirs() }
        val name = uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "theme" } ?: "theme"
        val target = dir.resolve(name)
        contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        }
        return target
    }

    @Suppress("unused")
    private fun copyThemeJson(config: ApplicationThemeManager.Config) {
        runCatching {
            val json = GSON.toJson(config)
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("application_theme", json))
        }.onSuccess { toastOnUi(R.string.copy_complete) }
            .onFailure { toastOnUi(it.localizedMessage ?: getString(R.string.error)) }
    }
}
