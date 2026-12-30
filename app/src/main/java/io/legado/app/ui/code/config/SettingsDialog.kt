package io.legado.app.ui.code.config
import androidx.compose.material3.MaterialTheme

import android.content.DialogInterface
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.rosemoe.sora.widget.CodeEditor.FLAG_DRAW_LINE_SEPARATOR
import io.github.rosemoe.sora.widget.CodeEditor.FLAG_DRAW_WHITESPACE_FOR_EMPTY_LINE
import io.github.rosemoe.sora.widget.CodeEditor.FLAG_DRAW_WHITESPACE_INNER
import io.github.rosemoe.sora.widget.CodeEditor.FLAG_DRAW_WHITESPACE_IN_SELECTION
import io.github.rosemoe.sora.widget.CodeEditor.FLAG_DRAW_WHITESPACE_LEADING
import io.github.rosemoe.sora.widget.CodeEditor.FLAG_DRAW_WHITESPACE_TRAILING
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.constant.PreferKey
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.NumberPickerDialog
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.putPrefInt
import androidx.compose.material3.Switch
import androidx.compose.material3.Checkbox
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import io.legado.app.ui.theme.AppIcons
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.material3.ripple
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import io.legado.app.ui.theme.appRadius

private const val DialogWidthRatio = 0.9f
private const val DialogMaxHeightRatio = 0.85f
private val DialogMaxWidth = 560.dp
private const val DefaultFontScale = 16

private data class FlagOption(val flag: Int, val label: Int)

/** 六个不可见字符标志，顺序沿用旧版两行三列布局的阅读顺序 */
private val FlagOptions = listOf(
    FlagOption(FLAG_DRAW_WHITESPACE_LEADING, R.string.whitespace_leading),
    FlagOption(FLAG_DRAW_WHITESPACE_INNER, R.string.whitespace_inner),
    FlagOption(FLAG_DRAW_WHITESPACE_TRAILING, R.string.whitespace_trailing),
    FlagOption(FLAG_DRAW_WHITESPACE_FOR_EMPTY_LINE, R.string.whitespace_empty),
    FlagOption(FLAG_DRAW_LINE_SEPARATOR, R.string.line_separator),
    FlagOption(FLAG_DRAW_WHITESPACE_IN_SELECTION, R.string.whitespace_selection),
)

/**
 * 编辑器设置（Compose）。
 *
 * 原来是 `BaseDialogFragment(dialog_edit_settings.xml)` + NestedScrollView + 六个 CheckBox，
 * 现在外壳换成 [FragmentDialogSurface]，表单走设置行 + 复选框 / 开关，
 * 字号选择从命令式 `NumberPickerDialog` 换成声明式 [NumberPickerDialog]。
 *
 * 行为保留：字号写 `PreferKey.editFontScale` 并回调 [CallBack.upEdit]、自动补全写
 * `PreferKey.editAutoComplete` 并回调；六个标志位**仍在弹窗关闭时**一次性按位或汇总写入
 * `PreferKey.editNonPrintable`，与打开时的值相同则不写库也不回调。
 *
 * 与旧版的两处收敛：构造函数不再持有 `Context` 与 `CallBack`（Fragment 不该跨重建持宿主引用），
 * 改由 `activity as? CallBack` 取；六个 checkbox 从横向两行三列改成纵向六行，避免窄屏挤压。
 */
class SettingsDialog : BaseComposeDialogFragment() {

    private val initialFlags = AppConfig.editNonPrintable
    private var pendingFlags by mutableIntStateOf(initialFlags)

    private val callback: CallBack? get() = activity as? CallBack

    override fun onStart() {
        super.onStart()
        setupFragmentDialogWindow()
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        if (pendingFlags != initialFlags) {
            putPrefInt(PreferKey.editNonPrintable, pendingFlags)
            callback?.upEdit(editNonPrintable = pendingFlags)
        }
    }

    @Composable
    override fun ComposeDialogContent() {
        var fontScale by remember { mutableIntStateOf(AppConfig.editFontScale) }
        var autoComplete by remember { mutableStateOf(AppConfig.editAutoComplete) }
        var showFontPicker by remember { mutableStateOf(false) }

        FragmentDialogSurface(
            onDismiss = { this@SettingsDialog.dismissAllowingStateLoss() },
            widthFraction = DialogWidthRatio,
            maxWidth = DialogMaxWidth,
            maxHeightFraction = DialogMaxHeightRatio,
            title = stringResource(R.string.config_settings),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                ListItem(
                    headlineContent = {
                        Text(
                            text = stringResource(R.string.font_scale),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Medium,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    supportingContent = (stringResource(R.string.font_size, fontScale))?.takeIf { it.isNotBlank() }?.let { sub ->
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
                        onClick = { showFontPicker = true },
                    ),
                )
                ListItem(
                    headlineContent = {
                        Text(
                            text = stringResource(R.string.auto_complete),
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
                            Switch(checked = autoComplete, onCheckedChange = { checked ->
                                autoComplete = checked
                                this@SettingsDialog.putPrefBoolean(
                                    PreferKey.editAutoComplete,
                                    checked,
                                )
                                callback?.upEdit(autoComplete = checked)
                            })
                        }
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(
                        interactionSource = null,
                        indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                        enabled = true,
                        onClick = {
                            val checked = !autoComplete
                            autoComplete = checked
                            this@SettingsDialog.putPrefBoolean(
                                PreferKey.editAutoComplete,
                                checked,
                            )
                            callback?.upEdit(autoComplete = checked)
                        },
                    ),
                )
                Spacer(modifier = Modifier.height(AppSpacing.sm))
                Text(
                    text = stringResource(R.string.non_printable_set),
                    style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                    modifier = Modifier.padding(
                        horizontal = AppSpacing.lg,
                        vertical = AppSpacing.sm,
                    ),
                )
                FlagOptions.forEach { option ->
                    val checked = pendingFlags and option.flag != 0
                    ListItem(
                        headlineContent = {
                            Text(
                                text = stringResource(option.label),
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
                                Checkbox(checked = checked, onCheckedChange = { toggleFlag(option.flag, it) })
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(
                            interactionSource = null,
                            indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                            enabled = true,
                            onClick = { toggleFlag(option.flag, !checked) },
                        ),
                    )
                }
            }
        }

        if (showFontPicker) {
            NumberPickerDialog(
                title = stringResource(R.string.font_scale),
                value = fontScale,
                minValue = 9,
                maxValue = 36,
                onConfirm = {
                    fontScale = it
                    this@SettingsDialog.applyFontScale(it)
                    showFontPicker = false
                },
                onDismissRequest = { showFontPicker = false },
                onReset = {
                    fontScale = DefaultFontScale
                    this@SettingsDialog.applyFontScale(DefaultFontScale)
                    showFontPicker = false
                },
            )
        }
    }

    private fun toggleFlag(flag: Int, checked: Boolean) {
        pendingFlags = if (checked) {
            pendingFlags or flag
        } else {
            pendingFlags and flag.inv()
        }
    }

    private fun applyFontScale(value: Int) {
        putPrefInt(PreferKey.editFontScale, value)
        callback?.upEdit(fontSize = value)
    }

    /** 回调接口：通知编辑器设置更改 */
    interface CallBack {
        fun upEdit(
            fontSize: Int? = null,
            autoComplete: Boolean? = null,
            autoWarp: Boolean? = null,
            editNonPrintable: Int? = null,
        )
    }
}
