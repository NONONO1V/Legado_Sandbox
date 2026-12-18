package io.legado.app.ui.rss.subscription

import android.os.Bundle
import android.view.ViewGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.data.appDb
import io.legado.app.data.entities.RuleSub
import io.legado.app.lib.theme.eInkGrayscale
import io.legado.app.ui.widget.components.M3Select
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.utils.setLayout
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.RadioButton
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.padding

/**
 * 规则订阅的新增 / 编辑弹窗（Compose）。
 *
 * 旧版是 `alert` + 一份 `dialog_rule_sub_edit.xml`：类型 Spinner、名称与地址两个输入框、
 * 「自动更新 / 静默更新」两个 CheckBox、一个数字输入框，靠 `CheckBox.setOnCheckedChangeListener`
 * 与 `TextWatcher` 互相联动。Compose 侧把联动收到两个事件函数里（`onAutoUpdateChange` /
 * `onIntervalChange`），行为按旧版对齐：
 * - 关掉自动更新 → 间隔归 0、静默更新一起退掉
 * - 间隔为 0 → 自动更新与静默更新都退掉，间隔框置灰
 * - 静默更新只在「开了自动更新且间隔 > 0」时可点
 *
 * 与旧版的一处差别：旧版把间隔框清 0 用的是**实体字段**（`ruleSub.updateInterval == 0`），
 * 于是先填 48 再关掉自动更新、再打开，会被重置成 24；这里用输入框里的当前值判断，
 * 48 会保留。
 *
 * 实体不是 Parcelable，所以走 [RuleSub.toBundle] 逐字段带过来——[RuleSub] 里还有
 * `js` / `showRule` / `sourceUrl` 这类本表单不展示的字段，落库要靠它们原样带回去，
 * 否则 REPLACE 写入会把它们清空。
 */
class RuleSubEditDialog() : BaseComposeDialogFragment() {

    constructor(ruleSub: RuleSub) : this() {
        arguments = ruleSub.toBundle()
    }

    override fun onStart() {
        super.onStart()
        // 面板自己画圆角：窗口与根 ComposeView 都得透明，否则圆角外会露出一层主题底色
        dialog?.window?.setBackgroundDrawableResource(R.color.transparent)
        view?.setBackgroundColor(android.graphics.Color.TRANSPARENT)
        setLayout(0.9f, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    @Composable
    override fun ComposeDialogContent() {
        val typeLabels = stringArrayResource(R.array.rule_type)
        // 只在首帧解析一次：recomposition 不该把用户已经改过的输入顶掉
        val original = remember { requireArguments().toRuleSub() }

        var typeIndex by remember {
            mutableStateOf(original.type.coerceIn(0, typeLabels.lastIndex))
        }
        var name by remember { mutableStateOf(original.name) }
        var url by remember { mutableStateOf(original.url) }
        var autoUpdate by remember { mutableStateOf(original.autoUpdate) }
        var silentUpdate by remember { mutableStateOf(original.silentUpdate) }
        var intervalText by remember { mutableStateOf(original.updateInterval.toString()) }
        var typeExpanded by remember { mutableStateOf(false) }
        var saving by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()

        // 旧版两个 View 监听器写成一处的等价实现
        val interval = intervalText.toIntOrNull() ?: 0
        val silentEnabled = autoUpdate && interval > 0

        fun onAutoUpdateChange(checked: Boolean) {
            autoUpdate = checked
            if (checked) {
                if (interval <= 0) intervalText = "24"
            } else {
                intervalText = "0"
                silentUpdate = false
            }
        }

        fun onIntervalChange(text: String) {
            // 旧版 EditText 给的是 digits="0123456789"，这里同口径过滤，另加 4 位上限
            val digits = text.filter { it in '0'..'9' }.take(4)
            intervalText = digits
            if (digits.toIntOrNull() == 0) {
                silentUpdate = false
                autoUpdate = false
            }
        }

        fun save() {
            if (saving) return
            val targetUrl = url.trim()
            if (targetUrl.isEmpty()) {
                toastOnUi(R.string.null_url)
                return
            }
            saving = true
            scope.launch {
                val duplicated = withContext(IO) { appDb.ruleSubDao.findByUrl(targetUrl) }
                if (duplicated != null && duplicated.id != original.id) {
                    saving = false
                    toastOnUi("${getString(R.string.url_already)}(${duplicated.name})")
                    return@launch
                }
                val edited = original.copy(
                    type = typeIndex,
                    name = name,
                    url = targetUrl,
                    autoUpdate = autoUpdate,
                    silentUpdate = silentUpdate,
                    updateInterval = interval,
                )
                withContext(IO) { appDb.ruleSubDao.insert(edited) }
                dismiss()
            }
        }

                Surface(
            modifier = Modifier
                .fillMaxWidth()
                .eInkGrayscale(),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = MaterialTheme.shapes.small,
            border = if (1.dp > 0.dp) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
        ) {
            Column(modifier = Modifier.padding(PaddingValues(AppSpacing.lg))) {

                                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.rule_subscription),
                                        style = MaterialTheme.typography.titleLarge.copy(color = MaterialTheme.colorScheme.primary),
                                        maxLines = 2,
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(AppSpacing.md))
                            M3Select(
                                value = typeLabels.getOrElse(typeIndex) { typeLabels[0] },
                                expanded = typeExpanded,
                                onExpandedChange = { typeExpanded = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { FieldLabel(stringResource(R.string.rule_sub_type)) },
                            ) {
                                typeLabels.forEachIndexed { index, label ->
                                    DropdownMenuItem(text = { Text(label) }, leadingIcon = { RadioButton(selected = index == typeIndex, onClick = {}) }, onClick = {
                                            typeIndex = index
                                            typeExpanded = false
                                        })
                                }
                            }
                            Spacer(modifier = Modifier.height(AppSpacing.sm))
                            OutlinedTextField(value = name, onValueChange = { name = it }, modifier = Modifier.fillMaxWidth(), placeholder = { Text(text = stringResource(R.string.name)) })
                            Spacer(modifier = Modifier.height(AppSpacing.sm))
                            OutlinedTextField(value = url, onValueChange = { url = it }, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), placeholder = { Text(text = stringResource(R.string.rule_sub_url)) })
                            Spacer(modifier = Modifier.height(AppSpacing.md))
                            ListItem(
                                headlineContent = {
                                    Text(
                                        text = stringResource(R.string.auto_update),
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
                                    Switch(checked = autoUpdate, onCheckedChange = { onAutoUpdateChange(it) })

                                    }
                                },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                modifier = Modifier,
                            )
                            ListItem(
                                headlineContent = {
                                    Text(
                                        text = stringResource(R.string.silent_update),
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            color = if (!(silentEnabled)) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                trailingContent = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                    Switch(checked = silentUpdate, onCheckedChange = { silentUpdate = it }, enabled = silentEnabled)

                                    }
                                },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                modifier = Modifier,
                            )
                            ListItem(
                                headlineContent = {
                                    Text(
                                        text = stringResource(R.string.update_interval),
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
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        OutlinedTextField(value = intervalText, onValueChange = { onIntervalChange(it) }, modifier = Modifier.width(64.dp), enabled = autoUpdate, keyboardOptions = KeyboardOptions(
                                                keyboardType = KeyboardType.Number,
                                            ))
                                        Spacer(modifier = Modifier.width(AppSpacing.xs))
                                        Text(
                                            text = stringResource(R.string.time_hour),
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontFamily = LocalAppFonts.current.body,
                                            ),
                                        )
                                    }

                                    }
                                },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                modifier = Modifier,
                            )
                            Spacer(modifier = Modifier.height(AppSpacing.md))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                                TextButton(onClick = { dismiss() }) {
                                    Text(text = stringResource(R.string.cancel))
                                }
                                Spacer(modifier = Modifier.width(AppSpacing.sm))
                                Button(onClick = { save() }, enabled = !saving) {
                                    Text(text = stringResource(R.string.confirm))
                                }
                            }

            }
        }
    }
}

/** 字段上方的小标签，与下拉选择框的 `label` 槽位同一口径 */
@Composable
private fun FieldLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall.copy(
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontFamily = LocalAppFonts.current.body,
        ),
    )
}

/**
 * 把 [RuleSub] 的每个字段搬进 [Bundle]。
 *
 * 逐字段而不是 `putSerializable`：它不是 `Serializable` 也不是 `Parcelable`，
 * 而这些字段一个都不能丢（见类注释）。
 */
private fun RuleSub.toBundle(): Bundle = Bundle().apply {
    putLong(KEY_ID, id)
    putString(KEY_NAME, name)
    putString(KEY_URL, url)
    putInt(KEY_TYPE, type)
    putInt(KEY_CUSTOM_ORDER, customOrder)
    putBoolean(KEY_AUTO_UPDATE, autoUpdate)
    putLong(KEY_UPDATE, update)
    putInt(KEY_UPDATE_INTERVAL, updateInterval)
    putBoolean(KEY_SILENT_UPDATE, silentUpdate)
    putString(KEY_JS, js)
    putString(KEY_SHOW_RULE, showRule)
    putString(KEY_SOURCE_URL, sourceUrl)
}

private fun Bundle.toRuleSub(): RuleSub = RuleSub(
    id = getLong(KEY_ID),
    name = getString(KEY_NAME).orEmpty(),
    url = getString(KEY_URL).orEmpty(),
    type = getInt(KEY_TYPE),
    customOrder = getInt(KEY_CUSTOM_ORDER),
    autoUpdate = getBoolean(KEY_AUTO_UPDATE),
    update = getLong(KEY_UPDATE),
    updateInterval = getInt(KEY_UPDATE_INTERVAL),
    silentUpdate = getBoolean(KEY_SILENT_UPDATE),
    js = getString(KEY_JS),
    showRule = getString(KEY_SHOW_RULE),
    sourceUrl = getString(KEY_SOURCE_URL),
)

// Bundle 键。放在文件级而不是 companion 里：两个转换函数是顶层私有的，够不着伴生对象
private const val KEY_ID = "id"
private const val KEY_NAME = "name"
private const val KEY_URL = "url"
private const val KEY_TYPE = "type"
private const val KEY_CUSTOM_ORDER = "customOrder"
private const val KEY_AUTO_UPDATE = "autoUpdate"
private const val KEY_UPDATE = "update"
private const val KEY_UPDATE_INTERVAL = "updateInterval"
private const val KEY_SILENT_UPDATE = "silentUpdate"
private const val KEY_JS = "js"
private const val KEY_SHOW_RULE = "showRule"
private const val KEY_SOURCE_URL = "sourceUrl"
