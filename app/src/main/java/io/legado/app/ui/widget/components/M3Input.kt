package io.legado.app.ui.widget.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActionScope
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.VisualTransformation
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import java.util.regex.Pattern

/** 语法高亮字符上限：超过后跳过着色，避免长文本把 SpanStyle 循环拖垮 */
private const val M3_SYNTAX_HIGHLIGHT_MAX_CHARS = 4000

/** 把旧版按动作分的 [KeyboardActions] 回调桥接成 [TextFieldState] 用的 [KeyboardActionHandler] */
private fun m3KeyboardActionHandler(
    keyboardOptions: KeyboardOptions,
    keyboardActions: KeyboardActions,
) = KeyboardActionHandler { performDefaultAction ->
    val handler = when (keyboardOptions.imeAction) {
        ImeAction.Done -> keyboardActions.onDone
        ImeAction.Go -> keyboardActions.onGo
        ImeAction.Next -> keyboardActions.onNext
        ImeAction.Previous -> keyboardActions.onPrevious
        ImeAction.Search -> keyboardActions.onSearch
        ImeAction.Send -> keyboardActions.onSend
        else -> null
    } ?: return@KeyboardActionHandler
    handler.invoke(ForwardingKeyboardActionScope(performDefaultAction))
}

/** 桥接旧 [KeyboardActionScope]，把 defaultKeyboardAction 转发成新接口的默认动作 */
private class ForwardingKeyboardActionScope(
    private val performDefaultAction: () -> Unit,
) : KeyboardActionScope {
    override fun defaultKeyboardAction(imeAction: ImeAction) {
        performDefaultAction()
    }
}

/**
 * 输入框（M3 Filled TextField 外观）。
 *
 * 装饰层走 M3 原生 [TextFieldDefaults.DecorationBox]——与 M3 `TextField` 同一个组件：
 * 容器底色、底部指示线、浮动 label、placeholder、leading/trailing 图标、supportingText、
 * 聚焦/错误态全部由 M3 state layer 驱动，颜色取自 `MaterialTheme.colorScheme`。
 *
 * **内核保持不变**（这套是规则编辑页赖以工作的能力，不能用 String 重载的 M3 TextField 替换）：
 * - 用 [TextFieldState] 重载而非废弃的 String 重载：文字超出边框后拖选择手柄能继续横向滚动；
 *   外部可拿同一个 state 做光标处插字、全屏编辑回写。
 * - [syntaxPatterns] 走 [OutputTransformation] 做语法高亮，底层 state 仍是纯文本；
 *   [isPassword] 也走它做圆点遮罩，撤销与插字照旧。
 *
 * 对外 `value` / `onValueChange` / [state] / [focusRequester] 签名不变，现有调用点零改动。
 * [label] / [supportingText] 是新增槽位，用于在框内表达字段名与辅助说明；不传则不渲染，
 * 旧调用点视觉与 M3 默认输入框一致。
 *
 * @param label 框内浮动标签，null 则不渲染（M3 TextField 的 `label` 槽）
 * @param supportingText 框底辅助说明，null 则不渲染（M3 TextField 的 `supportingText` 槽）
 * @param textStyle 输入文字样式，null 用 bodyMedium；颜色由 M3 colors 统一覆盖，勿在此传色
 * @param state 外部持有的 [TextFieldState]；键盘工具栏插字、全屏编辑定位光标时传
 * @param focusRequester 外部聚焦句柄；[modifier] 落在外层，单独开参数把焦点送进输入框
 * @param syntaxPatterns 语法高亮规则：正则 → 前景色。文本超过 [M3_SYNTAX_HIGHLIGHT_MAX_CHARS] 时不上色
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun M3Input(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    isPassword: Boolean = false,
    isError: Boolean = false,
    textStyle: TextStyle? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    state: TextFieldState? = null,
    focusRequester: FocusRequester? = null,
    syntaxPatterns: Map<Pattern, Int> = emptyMap(),
    label: (@Composable () -> Unit)? = null,
    supportingText: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val resolvedTextStyle = (textStyle ?: MaterialTheme.typography.bodyMedium).copy(
        // 文字色交给 M3 colors 按聚焦/禁用/错误态切换，这里只保留字号字重字体族
        color = Color.Unspecified,
    )

    // 对外仍是 String，内部换成状态对象：TextFieldState 才能做光标跟随的横向滚动
    val ownState = rememberTextFieldState(value)
    val fieldState = state ?: ownState
    // 外部 value 被替换（如清空、切换数据源）时回写 state，只在真不一致时写以免打断输入法组合
    val currentValue by rememberUpdatedState(value)
    LaunchedEffect(currentValue) {
        val target = currentValue
        if (fieldState.text.toString() != target) {
            fieldState.edit {
                replace(0, length, target)
                placeCursorAfterCharAt(length - 1)
            }
        }
    }
    // state 变化（用户输入/粘贴）时回调外部：新重载没有 onValueChange，用 snapshotFlow 观察。
    // drop(1) 丢掉收集时立刻发出的初值，避免挂载就多回调一次。
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    LaunchedEffect(fieldState) {
        snapshotFlow { fieldState.text.toString() }
            .drop(1)
            .distinctUntilChanged()
            .collect { text -> currentOnValueChange(text) }
    }

    // 密码遮罩与语法高亮都只改显示：底层 TextFieldState 仍是纯文本
    val outputTransformation = remember(isPassword, syntaxPatterns) {
        if (!isPassword && syntaxPatterns.isEmpty()) {
            null
        } else {
            OutputTransformation {
                if (isPassword) {
                    for (index in length - 1 downTo 0) {
                        replace(index, index + 1, "•")
                    }
                }
                if (syntaxPatterns.isNotEmpty() && length <= M3_SYNTAX_HIGHLIGHT_MAX_CHARS) {
                    val displayed = toString()
                    for ((pattern, colorInt) in syntaxPatterns) {
                        val matcher = pattern.matcher(displayed)
                        while (matcher.find()) {
                            addStyle(
                                SpanStyle(color = Color(colorInt)),
                                matcher.start(),
                                matcher.end(),
                            )
                        }
                    }
                }
            }
        }
    }

    // DecorationBox 需要 interactionSource 驱动聚焦态；remember 在外面，重组时保持稳定实例
    val interactionSource = remember { MutableInteractionSource() }
    val fieldColors = TextFieldDefaults.colors(
        focusedTextColor = colors.onSurface,
        unfocusedTextColor = colors.onSurface,
        disabledTextColor = colors.onSurfaceVariant,
        errorTextColor = colors.onSurface,
        focusedContainerColor = colors.surfaceVariant,
        unfocusedContainerColor = colors.surfaceVariant,
        disabledContainerColor = colors.surfaceContainerHigh,
        errorContainerColor = colors.surfaceVariant,
        cursorColor = colors.primary,
        errorCursorColor = colors.error,
        focusedIndicatorColor = colors.primary,
        unfocusedIndicatorColor = colors.outline,
        disabledIndicatorColor = colors.outlineVariant,
        errorIndicatorColor = colors.error,
        focusedLabelColor = colors.primary,
        unfocusedLabelColor = colors.onSurfaceVariant,
        disabledLabelColor = colors.onSurfaceVariant,
        errorLabelColor = colors.error,
        focusedPlaceholderColor = colors.onSurfaceVariant,
        unfocusedPlaceholderColor = colors.onSurfaceVariant,
        disabledPlaceholderColor = colors.onSurfaceVariant,
        errorPlaceholderColor = colors.onSurfaceVariant,
        focusedSupportingTextColor = colors.onSurfaceVariant,
        unfocusedSupportingTextColor = colors.onSurfaceVariant,
        disabledSupportingTextColor = colors.onSurfaceVariant,
        errorSupportingTextColor = colors.error,
        focusedLeadingIconColor = colors.onSurfaceVariant,
        unfocusedLeadingIconColor = colors.onSurfaceVariant,
        disabledLeadingIconColor = colors.onSurfaceVariant,
        errorLeadingIconColor = colors.error,
        focusedTrailingIconColor = colors.onSurfaceVariant,
        unfocusedTrailingIconColor = colors.onSurfaceVariant,
        disabledTrailingIconColor = colors.onSurfaceVariant,
        errorTrailingIconColor = colors.error,
    )

    BasicTextField(
        state = fieldState,
        modifier = modifier.then(
            if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier,
        ),
        textStyle = resolvedTextStyle,
        enabled = enabled,
        readOnly = readOnly,
        lineLimits = if (singleLine) {
            TextFieldLineLimits.SingleLine
        } else {
            TextFieldLineLimits.MultiLine(
                maxHeightInLines = maxLines.coerceAtLeast(1),
                minHeightInLines = 1,
            )
        },
        cursorBrush = SolidColor(if (isError) colors.error else colors.primary),
        keyboardOptions = keyboardOptions,
        onKeyboardAction = remember(keyboardOptions, keyboardActions) {
            m3KeyboardActionHandler(keyboardOptions, keyboardActions)
        },
        outputTransformation = outputTransformation,
        decorator = { innerTextField ->
            TextFieldDefaults.DecorationBox(
                value = fieldState.text.toString(),
                innerTextField = innerTextField,
                enabled = enabled,
                singleLine = singleLine,
                visualTransformation = VisualTransformation.None,
                interactionSource = interactionSource,
                isError = isError,
                label = label,
                placeholder = placeholder?.let { text -> { androidx.compose.material3.Text(text = text) } },
                leadingIcon = leadingIcon,
                trailingIcon = trailingIcon,
                supportingText = supportingText,
                colors = fieldColors,
            )
        },
    )
}
