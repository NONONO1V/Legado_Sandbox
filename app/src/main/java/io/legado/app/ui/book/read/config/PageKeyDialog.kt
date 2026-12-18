package io.legado.app.ui.book.read.config

import io.legado.app.ui.theme.appRadius
import android.content.Context
import android.view.KeyEvent
import android.view.ViewGroup
import androidx.activity.ComponentDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.constant.PreferKey
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.utils.getPrefString
import io.legado.app.utils.hideSoftInput
import io.legado.app.utils.putPrefString
import io.legado.app.utils.setLayout
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Surface

/**
 * 自定义翻页按键。
 *
 * 两个输入框里存的是逗号分隔的**按键码**（不是字符），所以要把硬件按键拦在输入框之前、
 * 直接把 keyCode 追加进去：软键盘照常往框里写字，硬件键一律不落成字符。
 * 这套拦截靠输入框本体的 `onPreviewKeyEvent` 完成——挂在字段自己身上才能分清"当前聚焦的是哪个框"，
 * 挂在面板上则拿不到焦点归属。
 *
 * 外壳用 `ComponentDialog`（普通 `Dialog` 窗口不带 `ViewTreeLifecycleOwner`，`ComposeView`
 * 附着即崩）：调用方 Activity / 配置弹窗都是直接 `PageKeyDialog(context).show()`，
 * 内容层换成 Compose；按键串存在组合之外，旋转或重建视图都不丢。
 */
class PageKeyDialog(context: Context) : ComponentDialog(context) {

    private var prevKeys by mutableStateOf(context.getPrefString(PreferKey.prevKeys).orEmpty())

    private var nextKeys by mutableStateOf(context.getPrefString(PreferKey.nextKeys).orEmpty())

    private val contentView = ComposeView(context).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent {
            LegadoTheme {
                PageKeyContent(
                    prevKeys = prevKeys,
                    nextKeys = nextKeys,
                    onPrevChange = { prevKeys = it },
                    onNextChange = { nextKeys = it },
                    onReset = {
                        prevKeys = ""
                        nextKeys = ""
                    },
                    onConfirm = {
                        context.putPrefString(PreferKey.prevKeys, prevKeys)
                        context.putPrefString(PreferKey.nextKeys, nextKeys)
                        dismiss()
                    },
                )
            }
        }
    }

    init {
        // 面板自己画底色与圆角，窗口留透明，免得圆角外露出一圈方形底
        window?.setBackgroundDrawableResource(R.color.transparent)
        setContentView(contentView)
    }

    override fun onStart() {
        super.onStart()
        setLayout(0.9f, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    override fun dismiss() {
        super.dismiss()
        currentFocus?.hideSoftInput()
    }
}

@Composable
private fun PageKeyContent(
    prevKeys: String,
    nextKeys: String,
    onPrevChange: (String) -> Unit,
    onNextChange: (String) -> Unit,
    onReset: () -> Unit,
    onConfirm: () -> Unit,
) {

        Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.small,
        border = if (1.dp > 0.dp) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
    ) {
        Column(modifier = Modifier.padding(PaddingValues(AppSpacing.lg))) {

                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.custom_page_key),
                                style = MaterialTheme.typography.titleLarge.copy(color = MaterialTheme.colorScheme.primary),
                                maxLines = 2,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(AppSpacing.md))
                    KeyCaptureField(
                        value = prevKeys,
                        placeholder = stringResource(R.string.prev_page_key),
                        onValueChange = onPrevChange,
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.sm))
                    KeyCaptureField(
                        value = nextKeys,
                        placeholder = stringResource(R.string.next_page_key),
                        onValueChange = onNextChange,
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.md))
                    Text(
                        text = stringResource(R.string.page_key_set_help),
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = LocalAppFonts.current.body,
                        ),
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.lg))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // 「重置」是辅助动作、不是取消，所以不走对话框按钮行（它把左侧 Ghost 当取消）：
                        // 排版仍是 Ghost 左 → Primary 右，与「默认」按钮那类弹窗同一处理
                        TextButton(onClick = onReset) { Text(text = stringResource(R.string.reset)) }
                        Spacer(modifier = Modifier.width(AppSpacing.sm))
                        Button(onClick = onConfirm) { Text(text = stringResource(R.string.confirm)) }
                    }

        }
    }
}

/**
 * 只收按键码的输入框。
 *
 * 视觉沿用输入框的口径（40dp、圆角、`input` 底色 + `inputBorder` 描边），但不用它本身：
 * 按键拦截必须挂在这个 BasicTextField 上，输入框不暴露输入框的修饰符。
 */
@Composable
private fun KeyCaptureField(
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
) {

    val shape = RoundedCornerShape(appRadius())
    val textStyle = MaterialTheme.typography.bodyMedium.copy(
        color = MaterialTheme.colorScheme.onSurface,
        fontFamily = LocalAppFonts.current.body,
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(1.dp, MaterialTheme.colorScheme.outline, shape)
            .padding(horizontal = AppSpacing.md),
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .onPreviewKeyEvent { event ->
                    // 用原生 action 判按下，不引 KeyEvent.type 扩展：只认按下、忽略抬起
                    val native = event.nativeKeyEvent
                    if (native.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                    val keyCode = native.keyCode
                    // 返回键交给弹窗关闭，删除键留给输入框自己删字符
                    if (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_DEL) {
                        return@onPreviewKeyEvent false
                    }
                    val appended = if (value.isEmpty() || value.endsWith(",")) {
                        value + keyCode
                    } else {
                        "$value,$keyCode"
                    }
                    onValueChange(appended)
                    true
                },
            textStyle = textStyle,
            singleLine = true,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            decorationBox = { innerTextField ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = textStyle.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                        )
                    }
                    innerTextField()
                }
            },
        )
    }
}
