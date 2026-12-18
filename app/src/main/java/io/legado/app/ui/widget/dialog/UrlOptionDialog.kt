@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.widget.dialog
import androidx.compose.material3.ExperimentalMaterial3Api

import android.content.Context
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.ComponentDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.constant.AppConst
import io.legado.app.model.analyzeRule.AnalyzeUrl
import io.legado.app.ui.widget.components.ScrollArea
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.utils.GSON
import io.legado.app.utils.setLayout
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.TopAppBar
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.padding

/**
 * 单条 URL 的请求参数编辑框（书源调试里的「urlOption」）。
 *
 * 整屏弹窗：窗口占满宽高，内容区里是顶栏 + 可滚动的字段列表，确认后把参数序列化成
 * `AnalyzeUrl.UrlOption` 的 JSON 交回调用方。外壳用 `ComponentDialog`——普通 `Dialog`
 * 的窗口不带 `ViewTreeLifecycleOwner`，`ComposeView` 附着时直接抛异常。调用点都在 View
 * 体系里，直接 `UrlOptionDialog(context) { ... }.show()`，内容层换成 Compose。
 *
 * `method` / `charset` 用下拉组合框保留原 AutoCompleteTextView 的候选列表：
 * `POST`/`GET` 与 [AppConst.charsets]。
 */
class UrlOptionDialog(context: Context, private val success: (String) -> Unit) : ComponentDialog(context) {

    private var form by mutableStateOf(UrlOptionForm())

    private val contentView = ComposeView(context).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent {
            LegadoTheme {
                UrlOptionContent(
                    form = form,
                    onFormChange = { form = it },
                    onDismiss = { dismiss() },
                    onConfirm = {
                        success.invoke(GSON.toJson(getUrlOption()))
                        dismiss()
                    },
                )
            }
        }
    }

    init {
        // 面板自己画底色，窗口留透明，免得整屏浮一层主题底
        window?.setBackgroundDrawableResource(R.color.transparent)
        setContentView(contentView)
    }

    override fun onStart() {
        super.onStart()
        setLayout(1f, ViewGroup.LayoutParams.MATCH_PARENT)
        // 表单是长列表，键盘弹起时窗口跟着缩，否则眼前这个输入框会被顶到屏幕外
        window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    }

    private fun getUrlOption(): AnalyzeUrl.UrlOption {
        val urlOption = AnalyzeUrl.UrlOption()
        urlOption.useWebView(form.useWebView)
        urlOption.setMethod(form.method)
        urlOption.setCharset(form.charset)
        urlOption.setHeaders(form.headers)
        urlOption.setBody(form.body)
        urlOption.setRetry(form.retry)
        urlOption.setType(form.type)
        urlOption.setWebJs(form.webJs)
        urlOption.setJs(form.js)
        urlOption.setBodyJs(form.bodyJs)
        urlOption.setDnsIp(form.dnsIp)
        return urlOption
    }
}

/** 表单态：字段与 `AnalyzeUrl.UrlOption` 一一对应，只在取值时转成模型 */
private data class UrlOptionForm(
    val useWebView: Boolean = false,
    val method: String = "",
    val charset: String = "",
    val headers: String = "",
    val body: String = "",
    val type: String = "",
    val retry: String = "",
    val webJs: String = "",
    val js: String = "",
    val bodyJs: String = "",
    val dnsIp: String = "",
)

@Composable
private fun UrlOptionContent(
    form: UrlOptionForm,
    onFormChange: (UrlOptionForm) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {

        Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        shape = RectangleShape,
        border = if (1.dp > 0.dp) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
    ) {
        Column(modifier = Modifier.padding(PaddingValues(0.dp))) {

                    TopAppBar(
                            title = { Text(text = stringResource(R.string.url_option), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                            navigationIcon = {
                                    IconButton(onClick = onDismiss) {
                                        Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.close))
                                    }
                                },
                            actions = {
                                    Button(onClick = onConfirm, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.confirm)) }
                                },
                        )
                    ScrollArea(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(
                            horizontal = AppSpacing.lg,
                            vertical = AppSpacing.md,
                        ),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                            UseWebViewRow(
                                checked = form.useWebView,
                                onCheckedChange = { onFormChange(form.copy(useWebView = it)) },
                            )
                            OptionDropdown(
                                value = form.method,
                                options = listOf("POST", "GET"),
                                onSelect = { onFormChange(form.copy(method = it)) },
                                modifier = Modifier.fillMaxWidth(),
                                label = "method",
                            )
                            OptionDropdown(
                                value = form.charset,
                                options = AppConst.charsets.toList(),
                                onSelect = { onFormChange(form.copy(charset = it)) },
                                modifier = Modifier.fillMaxWidth(),
                                label = "charset",
                            )
                            Field(
                                value = form.headers,
                                placeholder = "headers",
                                onValueChange = { onFormChange(form.copy(headers = it)) },
                            )
                            Field(
                                value = form.body,
                                placeholder = "body",
                                onValueChange = { onFormChange(form.copy(body = it)) },
                            )
                            Field(
                                value = form.type,
                                placeholder = "type",
                                onValueChange = { onFormChange(form.copy(type = it)) },
                            )
                            Field(
                                value = form.retry,
                                placeholder = "retry",
                                keyboardType = KeyboardType.Number,
                                onValueChange = { onFormChange(form.copy(retry = it)) },
                            )
                            Field(
                                value = form.webJs,
                                placeholder = "webJs",
                                onValueChange = { onFormChange(form.copy(webJs = it)) },
                            )
                            Field(
                                value = form.js,
                                placeholder = "js",
                                onValueChange = { onFormChange(form.copy(js = it)) },
                            )
                            Field(
                                value = form.bodyJs,
                                placeholder = "bodyJs",
                                onValueChange = { onFormChange(form.copy(bodyJs = it)) },
                            )
                            Field(
                                value = form.dnsIp,
                                placeholder = "dnsIp",
                                onValueChange = { onFormChange(form.copy(dnsIp = it)) },
                            )
                        }
                    }

        }
    }
}

/**
 * 单个参数输入框。
 *
 * 占位提示就是字段名（`method` / `headers` …）：这些是写进源里的 JSON 键名，
 * 不翻译，与旧布局里的 `hint` 同口径。
 */
@Composable
private fun Field(
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    OutlinedTextField(value = value, onValueChange = onValueChange, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = keyboardType), placeholder = { Text(text = placeholder) })
}

@Composable
private fun UseWebViewRow(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Spacer(modifier = Modifier.width(AppSpacing.sm))
        Text(
            text = "useWebView",
            style = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = LocalAppFonts.current.body,
            ),
        )
    }
}


/**
 * 固定选项下拉：只读输入框展示当前值，点开从 [options] 里选一项。
 *
 * method / charset 这两处本就是从固定列表里选，不需要自由输入与实时过滤，
 * 用 M3 原生 [DropdownMenu] 组装即可。
 */
@Composable
private fun OptionDropdown(
    value: String,
    options: List<String>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = if (label != null) { { Text(text = label) } } else null,
            trailingIcon = {
                IconButton(onClick = { expanded = true }) {
                    Icon(imageVector = Icons.Outlined.ExpandMore, contentDescription = null)
                }
            },
            modifier = Modifier.fillMaxWidth().clickable { expanded = true },
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.fillMaxWidth(),
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(text = option) },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}
