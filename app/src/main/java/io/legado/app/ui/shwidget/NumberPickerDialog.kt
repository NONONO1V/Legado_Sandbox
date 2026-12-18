package io.legado.app.ui.shwidget

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import io.legado.app.R
import io.legado.app.ui.widget.components.M3Input
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove

/**
 * 数值选择弹窗（按 shwidget 组装层自建）。
 *
 * 中间为可直接输入数字的输入框，左右各一个 ± 步进按钮，底部显示取值范围。
 * 取代旧 View 体系的 `NumberPickerDialog`（`android.widget.NumberPicker` + `AlertDialog`）——
 * 后者的转轮在Compose 布局里既接不住主题也放不进原生弹窗，且它有 20 处调用点，
 * 逐个替换成本高，因此这里只提供 Compose 版本供新代码使用，旧类保持原样。
 *
 * 与 `InputNumberDialog` 的区别：那个是包在 `ComponentDialog` + `ComposeView` 里的**命令式**
 * 入口（给还没 Compose 化的页面用），本组件是**声明式**的——由调用方控制显隐，
 * 与本页其他弹窗统一走 `uiState.dialog`。
 *
 * 范围提示用弱化色（onSurfaceVariant），输入值用 mono 族（数字按项目口径归 mono，见
 * `ui/theme/AppFonts.kt` 的分族判据）。
 *
 * @param title 标题
 * @param value 当前值，超出范围时会被夹到 [minValue]~[maxValue]
 * @param minValue 最小值
 * @param maxValue 最大值
 * @param step ± 按钮的步进值
 * @param onConfirm 确认回调，回调新值
 * @param onDismissRequest 取消 / 点外部关闭
 * @param onReset 「恢复默认」回调；非 null 时按钮行左侧多一个「默认」按钮
 *   （对应旧 View 版 `NumberPickerDialog.setCustomButton`）
 */
@Composable
fun NumberPickerDialog(
    title: String,
    value: Int,
    minValue: Int,
    maxValue: Int,
    onConfirm: (Int) -> Unit,
    onDismissRequest: () -> Unit,
    step: Int = 1,
    onReset: (() -> Unit)? = null,
) {
    var currentValue by remember { mutableIntStateOf(value.coerceIn(minValue, maxValue)) }
    // 输入框与步进按钮双向同步：手输时按钮跟着走，步进时输入框跟着改
    var inputText by remember { mutableStateOf(currentValue.toString()) }

    AlertDialog(
    onDismissRequest = onDismissRequest,
    title = {
        Text(text = title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {

                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    ) {
                        StepButton(
                            icon = Icons.Outlined.Remove,
                            enabled = currentValue > minValue,
                            onClick = {
                                currentValue = (currentValue - step).coerceAtLeast(minValue)
                                inputText = currentValue.toString()
                            },
                        )
                        M3Input(
                            value = inputText,
                            onValueChange = { input ->
                                inputText = input
                                input.toIntOrNull()?.let { parsed ->
                                    currentValue = parsed.coerceIn(minValue, maxValue)
                                }
                            },
                            modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            textStyle = MaterialTheme.typography.titleLarge.copy(
                                textAlign = TextAlign.Center,
                                fontFamily = LocalAppFonts.current.mono,
                            ),
                        )
                        StepButton(
                            icon = Icons.Outlined.Add,
                            enabled = currentValue < maxValue,
                            onClick = {
                                currentValue = (currentValue + step).coerceAtMost(maxValue)
                                inputText = currentValue.toString()
                            },
                        )
                    }
                    Spacer(modifier = Modifier.height(AppSpacing.sm))
                    Text(
                        text = "$minValue - $maxValue",
                        style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
    },
    dismissButton = {
        TextButton(
                        onClick = onDismissRequest,
                    ) {
                        Text(text = stringResource(R.string.cancel))
                    }
    },
    confirmButton = {
        Row(verticalAlignment = Alignment.CenterVertically) {
                Button(
                        onClick = { onConfirm(currentValue) },
                    ) {
                        Text(text = stringResource(R.string.confirm))
                    }
                if (onReset != null) {
                        // 「默认」靠左：旧 View 版的自定义按钮就在这个位置
                        TextButton(
                            onClick = onReset,
                        ) {
                            Text(text = stringResource(R.string.btn_default_s))
                        }
                        Spacer(modifier = Modifier.weight(1f))
                    }
            }
    },
)
}
