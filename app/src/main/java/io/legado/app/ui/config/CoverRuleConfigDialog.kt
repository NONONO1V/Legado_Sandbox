package io.legado.app.ui.config

import io.legado.app.ui.theme.appRadius
import android.app.Activity.RESULT_OK
import android.content.Intent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.model.BookCover
import io.legado.app.ui.code.CodeEditActivity
import io.legado.app.ui.code.CodeEditLauncher
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Code
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import io.legado.app.ui.theme.AppIcons
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button

private const val DialogWidthFraction = 0.9f
private const val DialogMaxHeightFraction = 0.85f
private val DialogMaxWidth = 560.dp

private enum class FieldKey { SearchUrl, CoverUrlRule }

/**
 * 封面规则配置（Compose）。
 *
 * 原来是 `BaseDialogFragment(dialog_cover_rule_config.xml)` + Toolbar 菜单里的全屏编辑，
 * 现在外壳换成 [FragmentDialogSurface]，全屏编辑改挂 `titleActions`。
 *
 * 两个规则字段沿用 规则编辑弹窗 的口径：文本与选区都由 [TextFieldValue] 持有，
 * 聚焦字段单独记录，[CodeEditActivity] 回传正文与 `cursorPosition` 后写回对应输入框；
 * 没有焦点时默认编辑封面规则字段，与旧 View 版一致。「默认」按钮仍直接删规则并关窗。
 *
 * 旧版 `initData` 里那条 `Log.e("coverRule", GSON.toJson(rule))` 是调试日志，未随迁。
 */
class CoverRuleConfigDialog() : BaseComposeDialogFragment() {

    private val fields = mutableStateMapOf<FieldKey, TextFieldValue>().apply {
        FieldKey.entries.forEach { put(it, TextFieldValue("")) }
    }
    private var focusedField: FieldKey? = null
    private var editingField: FieldKey? = null
    private var loaded = false

    private val textEditLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode != RESULT_OK) {
                editingField = null
                return@registerForActivityResult
            }
            val field = editingField ?: return@registerForActivityResult
            val text = CodeEditLauncher.readText(result.data)
                ?: return@registerForActivityResult
            val cursor = result.data?.getIntExtra("cursorPosition", -1) ?: -1
            fields[field] = TextFieldValue(text, TextRange(cursor.coerceIn(0, text.length)))
            editingField = null
        }

    override fun onStart() {
        super.onStart()
        setupFragmentDialogWindow()
    }

    @Composable
    override fun ComposeDialogContent() {
        val rule by produceState<BookCover.CoverRule?>(null) {
            value = withContext(Dispatchers.IO) { BookCover.getCoverRule() }
        }
        var enabled by rememberSaveable { mutableStateOf(false) }

        // 只回填一次：编辑过程中规则加载完成不该盖掉用户已输入的内容
        LaunchedEffect(rule) {
            val current = rule ?: return@LaunchedEffect
            if (loaded) return@LaunchedEffect
            loaded = true
            enabled = current.enable
            fields[FieldKey.SearchUrl] = TextFieldValue(current.searchUrl)
            fields[FieldKey.CoverUrlRule] = TextFieldValue(current.coverRule)
        }

        val dismiss = { this@CoverRuleConfigDialog.dismissAllowingStateLoss() }

        FragmentDialogSurface(
            onDismiss = dismiss,
            widthFraction = DialogWidthFraction,
            maxWidth = DialogMaxWidth,
            maxHeightFraction = DialogMaxHeightFraction,
            title = stringResource(R.string.cover_config),
            titleActions = {
                IconButton(onClick = ::onFullScreenEdit) {
                    Icon(imageVector = Icons.Outlined.Code, contentDescription = stringResource(R.string.edit_content))
                }
            },
            buttons = {
                TextButton(onClick = {
                        BookCover.delCoverRule()
                        dismiss()
                    }) { Text(text = stringResource(R.string.btn_default_s)) }
                Spacer(modifier = Modifier.weight(1f))
                                TextButton(onClick = dismiss) {
                    Text(text = stringResource(R.string.cancel))
                }
                Spacer(modifier = Modifier.width(AppSpacing.sm))
                Button(onClick = {
                        val host = this@CoverRuleConfigDialog
                        val searchUrl = fields[FieldKey.SearchUrl]?.text.orEmpty()
                        val coverRule = fields[FieldKey.CoverUrlRule]?.text.orEmpty()
                        if (searchUrl.isBlank() || coverRule.isBlank()) {
                            host.toastOnUi(host.getString(R.string.cover_rule_empty))
                        } else {
                            BookCover.saveCoverRule(
                                BookCover.CoverRule(enabled, searchUrl, coverRule)
                            )
                            dismiss()
                        }
                    }) {
                    Text(text = stringResource(R.string.confirm))
                }
            },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
            ) {
                ListItem(
                    headlineContent = {
                        Text(
                            text = stringResource(R.string.enable),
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
                        Switch(checked = enabled, onCheckedChange = { enabled = it })

                        }
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier,
                )
                RuleField(
                    key = FieldKey.SearchUrl,
                    label = stringResource(R.string.r_search_url),
                )
                RuleField(
                    key = FieldKey.CoverUrlRule,
                    label = stringResource(R.string.rule_cover_url),
                )
            }
        }
    }

    @Composable
    private fun RuleField(key: FieldKey, label: String) {

        val fonts = LocalAppFonts.current
        val shape = RoundedCornerShape(appRadius())
        val value = fields[key] ?: TextFieldValue("")
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = fonts.body,
            ),
        )
        Spacer(modifier = Modifier.height(AppSpacing.xs))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(1.dp, MaterialTheme.colorScheme.outline, shape)
                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
            contentAlignment = Alignment.TopStart,
        ) {
            if (value.text.isEmpty()) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = fonts.body,
                    ),
                )
            }
            BasicTextField(
                value = value,
                onValueChange = { fields[key] = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { if (it.hasFocus) focusedField = key },
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontFamily = fonts.mono,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
            )
        }
    }

    private fun onFullScreenEdit() {
        val field = focusedField ?: FieldKey.CoverUrlRule
        val current = fields[field] ?: TextFieldValue("")
        editingField = field
        val intent = Intent(requireActivity(), CodeEditActivity::class.java).apply {
            CodeEditLauncher.putText(this, current.text)
            putExtra("cursorPosition", current.selection.start)
        }
        textEditLauncher.launch(intent)
    }
}
