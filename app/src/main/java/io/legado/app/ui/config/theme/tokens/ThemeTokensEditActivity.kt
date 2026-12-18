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
import io.legado.app.help.config.ApplicationThemeManager
import io.legado.app.help.config.ThemeConfig
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.theme.M3ThemeRoles
import io.legado.app.utils.externalFiles
import io.legado.app.utils.getFile
import io.legado.app.utils.launch
import io.legado.app.utils.putPrefString
import io.legado.app.utils.readUri
import io.legado.app.utils.toastOnUi
import java.io.FileOutputStream
import java.util.UUID

/**
 * 配色样式编辑页（M3 角色色编辑器）。
 *
 * 编辑的是应用主题的 `dayM3Roles` / `nightM3Roles` 两份 M3 角色色，
 * 保存时整份写回 [ApplicationThemeManager]。
 *
 * 分工：本类持状态、弹平台对话框（颜色选择器 / 选图）、落盘；
 * 展示与分组定义全在 [ThemeTokensEditScreen] 与 [themeTokenGroups]。
 */
class ThemeTokensEditActivity :
    BaseComposeActivity(),
    ColorPickerDialogListener {

    private var state by mutableStateOf(ThemeTokensEditUiState())
    private var config: ApplicationThemeManager.Config? = null

    /** 正在等颜色结果的字段 key；颜色选择器只回一个 dialogId + color，得自己对上是哪个字段 */
    private var pendingColorKey: String? = null

    /** 正在等选图结果的字段 key */
    private var pendingImageKey: String? = null

    /** 选图返回后的落盘目录 */
    private val themeImageDir = "themeImages"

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
        val id = intent.getStringExtra(EXTRA_ID).orEmpty()
        config = runCatching { ApplicationThemeManager.find(id) }.getOrNull()
        if (config == null) {
            toastOnUi(R.string.error)
            finish()
            return
        }
        val item = config!!
        state = state.copy(
            name = item.name,
            author = item.author,
            day = item.dayM3Roles?.copy() ?: M3ThemeRoles(),
            night = item.nightM3Roles?.copy() ?: M3ThemeRoles(),
            // 进来先编当前生效的那一套，省得每次都要手动切 Tab
            isNight = AppConfig.isNightTheme,
            // 内置默认主题不可删除 → 顶栏不显示删除图标
            canDelete = item.id != ApplicationThemeManager.builtinThemeId,
        )
    }

    @Composable
    override fun ComposeContent() {
        ThemeTokensEditScreen(state = state, onAction = ::handleAction)
    }

    private fun handleAction(action: ThemeTokensEditAction) {
        when (action) {
            is ThemeTokensEditAction.SelectTab -> state = state.copy(isNight = action.isNight)

            is ThemeTokensEditAction.SetName -> state = state.copy(name = action.name)

            is ThemeTokensEditAction.SetAuthor -> state = state.copy(author = action.author)

            is ThemeTokensEditAction.PickColor -> showColorPicker(action.key)

            is ThemeTokensEditAction.SetColor -> setField(action.key, action.hex)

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

            is ThemeTokensEditAction.SetRadius -> setField(action.key, action.ratio)

            is ThemeTokensEditAction.SetChoice -> setField(action.key, action.value)

            is ThemeTokensEditAction.PickImage -> {
                pendingImageKey = action.key
                selectImage.launch { mode = HandleFileContract.IMAGE }
            }

            // Reset / Delete 是「用户在确认框点了确定」之后才抛过来的，
            // 到这里直接执行；点确认框本身由顶栏图标 → confirmReset/confirmDelete 登记
            ThemeTokensEditAction.Reset -> resetDraft()

            ThemeTokensEditAction.Delete -> deleteTheme()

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

    /** 颜色选择器回调：把 ARGB 写回 `#AARRGGBB` */
    override fun onColorSelected(dialogId: Int, color: Int) {
        if (dialogId != COLOR_DIALOG_ID) return
        val key = pendingColorKey
        pendingColorKey = null
        if (key != null) setField(key, "#%08X".format(color))
    }

    /**
     * 颜色选择器被取消。
     *
     * 这里**不能**像其它页那样只写 no-op：[pendingColorKey] 是实例字段，
     * 用户取消后不清理，残留的 key 会让下一次颜色回调写到上一个字段上。
     */
    override fun onDialogDismissed(dialogId: Int) {
        if (dialogId == COLOR_DIALOG_ID) pendingColorKey = null
    }

    /** 顶栏「恢复默认」图标：只登记确认框意图，不动草稿 */
    private fun confirmReset() {
        state = state.copy(dialog = ThemeTokensDialog.ConfirmReset)
    }

    /**
     * 顶栏删除图标：只登记确认框意图。
     *
     * 删除入口原在「编辑应用主题」页，那页删掉后落到本页顶栏——这里只删主题本身，
     * 不连带删除任何组件（组件引用已随那页一并移除）。内置默认主题没有这个入口。
     */
    private fun confirmDelete() {
        val item = config ?: return
        if (item.id == ApplicationThemeManager.builtinThemeId) return
        state = state.copy(dialog = ThemeTokensDialog.ConfirmDelete)
    }

    /**
     * 真正执行重置：把当前模式（日/夜）的草稿恢复为进入编辑器时的 M3 角色色，而非清空。
     * 主题没带对应模式时回落到空白角色集，由官方 M3 基线补齐未指定角色。
     */
    private fun resetDraft() {
        state = state.copy(dialog = null).let {
            if (it.isNight) {
                it.copy(night = config?.nightM3Roles?.copy() ?: M3ThemeRoles())
            } else {
                it.copy(day = config?.dayM3Roles?.copy() ?: M3ThemeRoles())
            }
        }
    }

    /** 真正执行删除主题 */
    private fun deleteTheme() {
        val item = config ?: return
        state = state.copy(dialog = null)
        ApplicationThemeManager.delete(this, item.id)
        toastOnUi(R.string.success)
        finish()
    }

    private fun save() {
        val item = config ?: return
        val name = state.name.trim()
        // 名称为空时直接提示：`replace` 内部 require 名称非空，抛出去只是个笼统的错误
        if (name.isBlank()) {
            toastOnUi(R.string.app_theme_name_invalid)
            return
        }
        runCatching {
            ApplicationThemeManager.replace(
                item.copy(
                    name = name,
                    author = state.author.trim(),
                    dayM3Roles = state.day,
                    nightM3Roles = state.night,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
        }.onSuccess {
            // 被编辑的正是当前应用主题时，补写壁纸偏好并重建：
            // replace() 只落主题配置，而取图（ActivityBackgroundPipeline / ThemeConfig）
            // 只读 PreferKey.bgImage*，不同步的话编辑过的壁纸不会被加载；
            // 同时 appM3Roles() 也用偏好覆盖 backgroundImagePath，取色链路同样需要新值。
            if (ApplicationThemeManager.currentId(this@ThemeTokensEditActivity) == item.id) {
                putPrefString(PreferKey.bgImage, state.day.backgroundImagePath)
                putPrefString(PreferKey.bgImageN, state.night.backgroundImagePath)
                putPrefString(PreferKey.bgImageFit, state.day.backgroundImageFit ?: "")
                putPrefString(PreferKey.bgImageFitN, state.night.backgroundImageFit ?: "")
                ThemeConfig.notifyRecreate()
            }
            toastOnUi(R.string.success)
            finish()
        }.onFailure {
            toastOnUi(it.localizedMessage ?: getString(R.string.error))
        }
    }

    companion object {
        /** 复用应用主题编辑页的 extra，两个页面跳转参数一致 */
        const val EXTRA_ID = "applicationThemeId"

        /** 颜色选择器只有一个调用点，dialogId 给个固定值即可 */
        private const val COLOR_DIALOG_ID = 1

        /** 字段没值时的取色初值：不透明黑，避免 alpha=0 的色块看不清 */
        private val DEFAULT_PICK_COLOR = 0xFF000000.toInt()
    }
}
