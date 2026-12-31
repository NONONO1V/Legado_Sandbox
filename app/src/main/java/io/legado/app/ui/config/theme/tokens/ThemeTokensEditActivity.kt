package io.legado.app.ui.config.theme.tokens

import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import com.jaredrummler.android.colorpicker.ColorPickerDialog
import com.jaredrummler.android.colorpicker.ColorPickerDialogListener
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.constant.PreferKey
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.M3ThemeStore
import io.legado.app.help.config.ThemeConfig
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.theme.M3ThemeRoles
import io.legado.app.utils.externalFiles
import io.legado.app.utils.getFile
import io.legado.app.utils.getPrefString
import io.legado.app.utils.launch
import io.legado.app.utils.putPrefString
import io.legado.app.utils.readUri
import io.legado.app.utils.toastOnUi
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * 主题配色编辑页（M3 主题色 + 角色色微调）。
 *
 * 编辑的是全应用唯一一份主题配色的 `dayM3Roles` / `nightM3Roles` 两套 M3 角色色，
 * 保存时写回 [M3ThemeStore]。选一个「主题色」即按 M3 方案自动衍生昼夜整套角色色；
 * 下方角色色仍可逐项微调（显式值优先）。
 *
 * 分工：本类持状态、弹平台对话框（颜色选择器 / 选图）、落盘；
 * 展示与分组定义全在 [ThemeTokensEditScreen] 与 [themeTokenGroups]。
 */
class ThemeTokensEditActivity :
    BaseComposeActivity(),
    ColorPickerDialogListener {

    private var state by mutableStateOf(ThemeTokensEditUiState())

    /** 正在等颜色结果的字段 key；颜色选择器只回一个 dialogId + color，得自己对上是哪个字段 */
    private var pendingColorKey: String? = null

    /** 颜色选择器这次回传的是「主题色」（seed）而不是单个角色色 */
    private var pendingSeedPick = false

    /** 正在等选图结果的字段 key */
    private var pendingImageKey: String? = null

    /** 选图返回后的落盘目录 */
    private val themeImageDir = "themeImages"

    /** 被清除壁纸的旧路径，保存成功后统一清理；未保存就退出时不删，保证可撤销 */
    private val pendingClearImages = mutableListOf<String>()

    private val selectImage = registerForActivityResult(HandleFileContract()) { result ->
        val key = pendingImageKey
        pendingImageKey = null
        val uri = result.uri ?: return@registerForActivityResult
        if (key == null) return@registerForActivityResult
        readUri(uri) { fileDoc, inputStream ->
            runCatching {
                val dir = externalFiles.getFile(themeImageDir).apply { mkdirs() }
                val name = fileDoc.name.ifBlank { "theme_image.jpg" }
                val target = dir.getFile("${UUID.randomUUID()}_$name")
                inputStream.use { input ->
                    FileOutputStream(target).use { output -> input.copyTo(output) }
                }
                setField(key, target.absolutePath)
            }.onFailure { toastOnUi(it.localizedMessage) }
        }
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        val theme = M3ThemeStore.load()
        state = state.copy(
            day = theme.dayM3Roles?.copy() ?: M3ThemeRoles.baselineLight,
            night = theme.nightM3Roles?.copy() ?: M3ThemeRoles.baselineDark,
            // 进来先编当前生效的那一套，省得每次都要手动切 Tab
            isNight = AppConfig.isNightTheme,
        )
    }

    @Composable
    override fun ComposeContent() {
        ThemeTokensEditScreen(state = state, onAction = ::handleAction)
    }

    private fun handleAction(action: ThemeTokensEditAction) {
        when (action) {
            is ThemeTokensEditAction.SelectTab -> state = state.copy(isNight = action.isNight)

            is ThemeTokensEditAction.PickColor -> showColorPicker(action.key)

            is ThemeTokensEditAction.SetColor -> setField(action.key, action.hex)

            ThemeTokensEditAction.PickSeed -> showSeedColorPicker()

            is ThemeTokensEditAction.StepNumber -> stepNumber(action.key, action.delta)

            is ThemeTokensEditAction.PickNumber ->
                state = state.copy(dialog = ThemeTokensDialog.NumberInput(action.key))

            is ThemeTokensEditAction.SetNumber -> {
                val field = themeTokenGroups.asSequence()
                    .flatMap { it.fields.asSequence() }
                    .firstOrNull { it.key == action.key }
                if (field != null) {
                    setField(
                        action.key,
                        action.value.coerceIn(field.range.first, field.range.last),
                    )
                }
                state = state.copy(dialog = null)
            }

            is ThemeTokensEditAction.SetSwitch -> setField(action.key, action.on)

            is ThemeTokensEditAction.SetChoice -> setField(action.key, action.value)

            is ThemeTokensEditAction.PickImage -> {
                pendingImageKey = action.key
                selectImage.launch { mode = HandleFileContract.IMAGE }
            }

            is ThemeTokensEditAction.ClearImage -> clearImage(action.key)

            // Reset / Save 是页面事件抛过来的，到这里直接执行；
            // 点确认框本身由顶栏「重置」→ confirmReset 登记
            ThemeTokensEditAction.Reset -> resetDraft()

            ThemeTokensEditAction.Save -> save()

            ThemeTokensEditAction.Back -> finish()

            ThemeTokensEditAction.DismissDialog -> state = state.copy(dialog = null)
        }
    }

    /** 按 key 找到字段定义，并对**当前模式**的草稿做一次 copy 写回 */
    private fun setField(key: String, value: Any?) {
        val field = themeTokenGroups.asSequence()
            .flatMap { it.fields.asSequence() }
            .firstOrNull { it.key == key } ?: return
        state = if (state.isNight) {
            state.copy(night = field.set(state.night, value))
        } else {
            state.copy(day = field.set(state.day, value))
        }
    }

    /**
     * 清除当前模式的壁纸设置：只清草稿字段，图片文件留到保存成功后再删。
     *
     * 先把旧路径记入 [pendingClearImages]：用户清掉后若放弃保存，文件仍在，操作可撤销；
     * 只有点了保存且写盘成功，[cleanupClearedImages] 才会按引用检查删除。
     */
    private fun clearImage(key: String) {
        val roles = if (state.isNight) state.night else state.day
        val oldPath = roles.backgroundImagePath
        if (!oldPath.isNullOrBlank()) {
            pendingClearImages.add(oldPath)
        }
        setField(key, null)
    }

    /**
     * 保存成功后清理被移除的壁纸文件。
     *
     * 逐层拦截、宁可留文件也不误删：
     * - 只处理本应用选图落盘的拷贝（[themeImageDir] 目录下的绝对路径），其它路径一律不动；
     * - 仍被当前配色的日 / 夜角色、或当前偏好引用时保留。
     */
    private fun cleanupClearedImages() {
        if (pendingClearImages.isEmpty()) return
        val imageDir = externalFiles.getFile(themeImageDir).absolutePath
        val theme = M3ThemeStore.load()
        val prefPaths = listOf(
            getPrefString(PreferKey.bgImage),
            getPrefString(PreferKey.bgImageN),
        )
        pendingClearImages.distinct().forEach { path ->
            val file = File(path)
            // 只删本应用 themeImages 目录内的拷贝；用户从相册选的绝对路径不属主题资源
            if (file.parentFile?.absolutePath != imageDir) return@forEach
            val stillUsed = theme.dayM3Roles?.backgroundImagePath == path ||
                theme.nightM3Roles?.backgroundImagePath == path ||
                path in prefPaths
            if (stillUsed) return@forEach
            runCatching { file.delete() }
        }
        pendingClearImages.clear()
    }

    /**
     * 整数档位增减一步。
     *
     * 起点：字段没值时从 [ThemeTokenField.defaultValue] 开始（即「默认」值），
     * 而不是从 0 开始——内边距默认 16，从 0 起跳会很别扭。
     */
    private fun stepNumber(key: String, delta: Int) {
        val field = themeTokenGroups.asSequence()
            .flatMap { it.fields.asSequence() }
            .firstOrNull { it.key == key } ?: return
        val current = field.get(state.current) as? Int ?: field.defaultValue
        setField(key, (current + delta).coerceIn(field.range.first, field.range.last))
    }

    private fun showColorPicker(key: String) {
        val field = themeTokenGroups.asSequence()
            .flatMap { it.fields.asSequence() }
            .firstOrNull { it.key == key } ?: return
        pendingSeedPick = false
        pendingColorKey = key
        val current = M3ThemeRoles.parseColor(field.get(state.current) as? String)
        val dialog = ColorPickerDialog.newBuilder()
            .setDialogType(ColorPickerDialog.TYPE_CUSTOM)
            .setShowAlphaSlider(true)
            .setColor(current?.toArgb() ?: DEFAULT_PICK_COLOR)
            .setDialogId(COLOR_DIALOG_ID)
            .create()
        dialog.setColorPickerDialogListener(this)
        dialog.show(supportFragmentManager, "theme_token_color")
    }

    /**
     * 选「主题色」：选一个颜色作为 seed，按 M3 TonalSpot 方案自动衍生日 / 夜两套完整色板。
     * 主题色不透明，不显示 alpha 滑杆。
     */
    private fun showSeedColorPicker() {
        pendingColorKey = null
        pendingSeedPick = true
        val current = M3ThemeRoles.parseColor(state.current.seedColor)
        val dialog = ColorPickerDialog.newBuilder()
            .setDialogType(ColorPickerDialog.TYPE_CUSTOM)
            .setShowAlphaSlider(false)
            .setColor(current?.toArgb() ?: DEFAULT_PICK_COLOR)
            .setDialogId(COLOR_DIALOG_ID)
            .create()
        dialog.setColorPickerDialogListener(this)
        dialog.show(supportFragmentManager, "theme_seed_color")
    }

    /** 颜色选择器回调：把 ARGB 写回 `#AARRGGBB`（或应用到主题色自动衍生整套色板） */
    override fun onColorSelected(dialogId: Int, color: Int) {
        if (dialogId != COLOR_DIALOG_ID) return
        if (pendingSeedPick) {
            pendingSeedPick = false
            applySeedColor("#%08X".format(color))
            return
        }
        val key = pendingColorKey
        pendingColorKey = null
        if (key != null) setField(key, "#%08X".format(color))
    }

    /**
     * 用所选主题色生成日 / 夜两套完整角色色并替换草稿配色，
     * 保留各自已设置的壁纸字段（壁纸不属于配色生成范围）。
     */
    private fun applySeedColor(hex: String) {
        val day = M3ThemeRoles.fromSeed(hex, isDark = false) ?: return
        val night = M3ThemeRoles.fromSeed(hex, isDark = true) ?: return
        state = state.copy(
            day = day.copy(
                backgroundImagePath = state.day.backgroundImagePath,
                backgroundImageFit = state.day.backgroundImageFit,
                backgroundImageOpacity = state.day.backgroundImageOpacity,
                backgroundImageBlur = state.day.backgroundImageBlur,
            ),
            night = night.copy(
                backgroundImagePath = state.night.backgroundImagePath,
                backgroundImageFit = state.night.backgroundImageFit,
                backgroundImageOpacity = state.night.backgroundImageOpacity,
                backgroundImageBlur = state.night.backgroundImageBlur,
            ),
        )
    }

    /**
     * 颜色选择器被取消。
     *
     * 这里**不能**像其它页那样只写 no-op：[pendingColorKey] / [pendingSeedPick] 是实例字段，
     * 用户取消后不清理，残留值会让下一次颜色回调写到上一个字段或误当成主题色。
     */
    override fun onDialogDismissed(dialogId: Int) {
        if (dialogId == COLOR_DIALOG_ID) {
            pendingColorKey = null
            pendingSeedPick = false
        }
    }

    /**
     * 真正执行重置：把当前模式（日 / 夜）的草稿恢复为 M3 默认基线配色，而非清空。
     */
    private fun resetDraft() {
        state = state.copy(dialog = null).let {
            if (it.isNight) {
                it.copy(night = M3ThemeRoles.baselineDark)
            } else {
                it.copy(day = M3ThemeRoles.baselineLight)
            }
        }
    }

    private fun save() {
        runCatching {
            M3ThemeStore.save(state.day, state.night)
        }.onSuccess {
            // 补写壁纸偏好并重建：取图（ActivityBackgroundPipeline / ThemeConfig）
            // 只读 PreferKey.bgImage*，不同步的话编辑过的壁纸不会被加载；
            // 同时 appM3Roles() 也用偏好覆盖 backgroundImagePath，取色链路同样需要新值。
            putPrefString(PreferKey.bgImage, state.day.backgroundImagePath)
            putPrefString(PreferKey.bgImageN, state.night.backgroundImagePath)
            putPrefString(PreferKey.bgImageFit, state.day.backgroundImageFit ?: "")
            putPrefString(PreferKey.bgImageFitN, state.night.backgroundImageFit ?: "")
            ThemeConfig.notifyRecreate()
            // 配置与偏好都已落盘后再清理被移除的壁纸文件，引用检查才读得到最新状态
            cleanupClearedImages()
            toastOnUi(R.string.success)
            finish()
        }.onFailure {
            toastOnUi(it.localizedMessage ?: getString(R.string.error))
        }
    }

    companion object {
        /** 颜色选择器只有一个调用点，dialogId 给个固定值即可 */
        private const val COLOR_DIALOG_ID = 1

        /** 字段没值时的取色初值：不透明黑，避免 alpha=0 的色块看不清 */
        private val DEFAULT_PICK_COLOR = 0xFF000000.toInt()
    }
}
