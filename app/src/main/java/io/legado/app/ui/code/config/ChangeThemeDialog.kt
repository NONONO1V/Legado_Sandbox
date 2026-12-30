package io.legado.app.ui.code.config

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.constant.PreferKey
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ThemeConfig
import androidx.compose.material3.ripple
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.putPrefInt
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.RadioButton
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.draw.clip
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.RoundedCornerShape
import io.legado.app.ui.theme.appRadius

private const val DialogWidthRatio = 0.9f
private const val DialogMaxHeightRatio = 0.85f
private val DialogMaxWidth = 560.dp

/** 左列：偶数索引 0/2/4/6 */
private val LeftThemes = listOf(
    R.string.edit_theme_monokai_dimmed,
    R.string.edit_theme_modern_dark,
    R.string.edit_theme_solarized_dark,
    R.string.edit_theme_abyss,
)

/** 右列：奇数索引 1/3/5/7 */
private val RightThemes = listOf(
    R.string.edit_theme_monokai,
    R.string.edit_theme_modern_light,
    R.string.edit_theme_solarized_light,
    R.string.edit_theme_quiet_light,
)

/**
 * 代码编辑器配色主题（Compose）。
 *
 * 原来是 `BaseDialogFragment(dialog_edit_change_theme.xml)` + 两个 RadioGroup 各四项 +
 * 一个跟随系统开关。现在外壳换成 [FragmentDialogSurface]，两列单选走单选按钮，
 * 跟随系统走设置行 + 开关。
 *
 * 主题索引口径沿用旧版：左列第 i 项是 `i * 2`，右列第 i 项是 `i * 2 + 1`；
 * 自动跟随打开且当前为深色时读写 `PreferKey.editThemeDark`，否则读写 `PreferKey.editTheme`；
 * 每次选中或切换开关都回调 [CallBack.upTheme]（宿主内部有去重，重复通知无副作用）。
 *
 * 旧版用 `isClick` 标志规避两个 RadioGroup 互相 `clearCheck()` 引起的递归回调，
 * 换成单一 `selectedIndex` 状态后这层保护不再需要。回调从 `onAttach(context)` 取改成
 * `activity as? CallBack`，避免 Fragment 持有宿主引用跨重建。
 */
class ChangeThemeDialog : BaseComposeDialogFragment() {

    private val callback: CallBack? get() = activity as? CallBack

    override fun onStart() {
        super.onStart()
        setupFragmentDialogWindow()
    }

    private fun themeIndexFor(auto: Boolean): Int {
        val dark = auto && ThemeConfig.isDarkTheme()
        return if (dark) AppConfig.editThemeDark else AppConfig.editTheme
    }

    @Composable
    override fun ComposeDialogContent() {
        var auto by remember { mutableStateOf(AppConfig.editTemeAuto) }
        var selectedIndex by remember { mutableIntStateOf(themeIndexFor(auto)) }

        fun setAuto(checked: Boolean) {
            auto = checked
            this@ChangeThemeDialog.putPrefBoolean(PreferKey.editTemeAuto, checked)
            selectedIndex = this@ChangeThemeDialog.themeIndexFor(checked)
        }

        fun selectTheme(themeIndex: Int) {
            selectedIndex = themeIndex
            if (auto && ThemeConfig.isDarkTheme()) {
                this@ChangeThemeDialog.putPrefInt(PreferKey.editThemeDark, themeIndex)
            } else {
                this@ChangeThemeDialog.putPrefInt(PreferKey.editTheme, themeIndex)
            }
        }

        LaunchedEffect(selectedIndex) {
            callback?.upTheme(selectedIndex)
        }

        FragmentDialogSurface(
            onDismiss = { this@ChangeThemeDialog.dismissAllowingStateLoss() },
            widthFraction = DialogWidthRatio,
            maxWidth = DialogMaxWidth,
            maxHeightFraction = DialogMaxHeightRatio,
            title = stringResource(R.string.change_theme),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                ListItem(
                    headlineContent = {
                        Text(
                            text = stringResource(R.string.system_auto),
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
                            Switch(checked = auto, onCheckedChange = { setAuto(it) })
                        }
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(
                        interactionSource = null,
                        indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                        enabled = true,
                        onClick = { setAuto(!auto) },
                    ),
                )
                Row(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        LeftThemes.forEachIndexed { index, label ->
                            val themeIndex = index * 2
                            ThemeOption(
                                label = stringResource(label),
                                checked = selectedIndex == themeIndex,
                                onSelect = { selectTheme(themeIndex) },
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(AppSpacing.md))
                    Column(modifier = Modifier.weight(1f)) {
                        RightThemes.forEachIndexed { index, label ->
                            val themeIndex = index * 2 + 1
                            ThemeOption(
                                label = stringResource(label),
                                checked = selectedIndex == themeIndex,
                                onSelect = { selectTheme(themeIndex) },
                            )
                        }
                    }
                }
            }
        }
    }

    /** 回调接口：通知编辑器切换配色主题 */
    interface CallBack {
        fun upTheme(index: Int)
    }
}

/** 一个主题选项：单选圆钮 + 名称，整行可点 */
@Composable
private fun ThemeOption(
    label: String,
    checked: Boolean,
    onSelect: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 0.dp, vertical = AppSpacing.xs)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm)
            .clickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = onSelect,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = checked, onClick = onSelect)
        Spacer(modifier = Modifier.width(AppSpacing.sm))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = LocalAppFonts.current.body,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}
