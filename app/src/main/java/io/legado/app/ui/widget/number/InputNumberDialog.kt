package io.legado.app.ui.widget.number

import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.view.Window
import android.view.WindowManager
import androidx.activity.ComponentDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import io.legado.app.R
import io.legado.app.ui.shwidget.StepButton
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.theme.MsIcons
import io.legado.app.utils.dpToPx
import io.legado.app.utils.windowSize
import splitties.systemservices.windowManager
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextField
import kotlin.math.roundToInt

/**
 * 可输入数值的 Compose 对话框（M3 原生外观）。
 *
 * 中间为可直接输入数字的输入框，左右各一个 ± 步进按钮，底部显示取值范围；
 * 已取代旧 View 体系 [NumberPickerDialog] 的转轮——后者在 Compose 里既接不住主题，
 * 观感也与 M3 不一致。
 *
 * API 与旧转轮保持一致（构造参数 + setTitle/setMaxValue/setMinValue/setValue/
 * setCustomButton/show），因此 17 处旧调用只需替换 import 与类名即可迁移，业务代码不动。
 *
 * @param context 上下文
 * @param isDecimalMode 小数显示模式：内部仍按整数存取，显示/输入时除以 10
 *   （对应旧转轮的 displayedValues），回调仍返回整数
 */
class InputNumberDialog(
    private val context: Context,
    private val isDecimalMode: Boolean = false,
) {
    private var title: String = ""
    private var maxValue: Int = Int.MAX_VALUE
    private var minValue: Int = 0
    private var step: Int = 1
    private var value: Int = minValue
    private var customButtonTextId: Int? = null
    private var customButtonListener: (() -> Unit)? = null

    fun setTitle(title: String): InputNumberDialog {
        this.title = title
        return this
    }

    fun setMaxValue(value: Int): InputNumberDialog {
        this.maxValue = value
        return this
    }

    fun setMinValue(value: Int): InputNumberDialog {
        this.minValue = value
        return this
    }

    fun setStep(value: Int): InputNumberDialog {
        this.step = value
        return this
    }

    fun setValue(value: Int): InputNumberDialog {
        this.value = value
        return this
    }

    /**
     * 对应旧转轮的 setCustomButton：确认行左侧多一个 Neutral 按钮（通常是「恢复默认」）。
     *
     * 点击后的行为与旧版 `AlertDialog` 的中性按钮一致：先关闭弹窗，再执行 [listener]，
     * 避免弹窗停留在界面最上层、看起来像按钮没生效。
     */
    fun setCustomButton(textId: Int, listener: (() -> Unit)?): InputNumberDialog {
        customButtonTextId = textId
        customButtonListener = listener
        return this
    }

    /**
     * 弹出对话框，确认时回调当前值。
     */
    fun show(callBack: ((value: Int) -> Unit)?) {
        val safeMin = minValue
        val safeMax = if (maxValue > minValue) maxValue else minValue + 1
        val dialog = ComponentDialog(context).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            window?.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
            window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        dialog.setContentView(
            ComposeView(context).apply {
                setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
                setContent {
                    LegadoTheme {
                        InputNumberDialogContent(
                            title = title,
                            minValue = safeMin,
                            maxValue = safeMax,
                            initialValue = value.coerceIn(safeMin, safeMax),
                            step = step.coerceAtLeast(1),
                            isDecimalMode = isDecimalMode,
                            customButtonTextId = customButtonTextId,
                            onCustomButton = customButtonListener?.let { listener ->
                                {
                                    // 先关弹窗再执行回调：回调里可能触发 Activity 重建，
                                    // 弹窗还挂着会带着旧窗口一起被销毁
                                    dialog.dismiss()
                                    listener()
                                }
                            },
                            onCancel = { dialog.dismiss() },
                            onConfirm = {
                                callBack?.invoke(it)
                                dialog.dismiss()
                            },
                        )
                    }
                }
            },
        )
        dialog.setOnShowListener {
            val width = minOf(
                (context.windowManager.windowSize.widthPixels * 0.92f).toInt(),
                420.dpToPx(),
            )
            dialog.window?.setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT)
        }
        dialog.show()
    }
}

@Composable
private fun InputNumberDialogContent(
    title: String,
    minValue: Int,
    maxValue: Int,
    initialValue: Int,
    step: Int,
    isDecimalMode: Boolean,
    customButtonTextId: Int?,
    onCustomButton: (() -> Unit)?,
    onCancel: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    // 小数模式只在显示层除以 10，内部值与回调仍是整数（与旧转轮 displayedValues 同口径）。
    fun formatValue(value: Int): String = if (isDecimalMode) (value / 10.0).toString() else value.toString()

    // 输入框文本是唯一可编辑状态，编辑过程中不回写归一化后的数值，
    // 避免每敲一位就 coerce 导致打字被中途改写（如 20 → 2 → 夹到 10 → 补 0 变 100）。
    var inputText by remember {
        mutableStateOf(formatValue(initialValue.coerceIn(minValue, maxValue)))
    }
    // 最近一次合法值：输入框为空或暂时超出范围时，供 ± 按钮与确认回退。
    var lastValidValue by remember {
        mutableIntStateOf(initialValue.coerceIn(minValue, maxValue))
    }

    // 解析并夹到合法区间；空串/非法字符/超出范围均返回 null，回退到最近合法值。
    fun parseInRange(text: String): Int? {
        val raw = if (isDecimalMode) {
            text.toFloatOrNull()?.let { (it * 10).roundToInt() }
        } else {
            text.toLongOrNull()?.toInt()
        }
        return raw?.coerceIn(minValue, maxValue)
    }

    fun updateInput(text: String) {
        val filtered = text.filterIndexed { index, c ->
            c.isDigit() ||
                (isDecimalMode && c == '.') ||
                (c == '-' && minValue < 0 && index == 0)
        }
        inputText = filtered
        parseInRange(filtered)?.let { lastValidValue = it }
    }

    AlertDialog(
        onDismissRequest = onCancel,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 2,
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                ) {
                    StepButton(
                        icon = MsIcons.Remove,
                        enabled = lastValidValue > minValue,
                        onClick = {
                            lastValidValue = (lastValidValue - step).coerceAtLeast(minValue)
                            inputText = formatValue(lastValidValue)
                        },
                    )
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { updateInput(it) },
                        modifier = Modifier.weight(1f),
                        textStyle = MaterialTheme.typography.titleLarge.copy(textAlign = TextAlign.Center),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = if (isDecimalMode) KeyboardType.Decimal else KeyboardType.Number,
                        ),
                    )
                    StepButton(
                        icon = MsIcons.Add,
                        enabled = lastValidValue < maxValue,
                        onClick = {
                            lastValidValue = (lastValidValue + step).coerceAtMost(maxValue)
                            inputText = formatValue(lastValidValue)
                        },
                    )
                }
                Spacer(modifier = Modifier.height(AppSpacing.sm))
                Text(
                    text = "${formatValue(minValue)} - ${formatValue(maxValue)}",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = LocalAppFonts.current.body,
                        textAlign = TextAlign.Center,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        dismissButton = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                customButtonTextId?.let { textId ->
                    TextButton(onClick = { onCustomButton?.invoke() }) {
                        Text(text = stringResource(textId))
                    }
                }
                TextButton(onClick = onCancel) {
                    Text(text = stringResource(R.string.cancel))
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(parseInRange(inputText) ?: lastValidValue) }) {
                Text(text = stringResource(R.string.confirm))
            }
        },
    )
}
