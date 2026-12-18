package io.legado.app.ui.config

import io.legado.app.ui.theme.appRadius
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.constant.PreferKey
import io.legado.app.model.CheckSource
import androidx.compose.material3.ripple
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.utils.putPrefString
import io.legado.app.utils.toastOnUi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.width

private const val DialogWidthFraction = 0.9f
private const val DialogMaxHeightFraction = 0.85f
private val DialogMaxWidth = 560.dp
private const val MinTimeoutSeconds = 0L

/**
 * 书源校验配置（Compose）。
 *
 * 原来是 `BaseDialogFragment(dialog_check_source_config.xml)` + Flexbox 里的七个 CheckBox，
 * 现在外壳换成 [FragmentDialogSurface]，表单走输入框 / 复选框。
 *
 * 保存口径不变：超时（秒）转毫秒写回 [CheckSource]、七个开关一次性 `putConfig()`，
 * 再把 [CheckSource.summary] 写进 `PreferKey.checkSource` 供设置页显示。
 *
 * 联动规则按需求重写，不再照抄旧 View 的 `isEnabled` 命令式切换：
 * 「搜索 / 发现」全关时详情区整体不可用且清空下级勾选；详情关则目录、正文关；
 * 目录关则正文关。启用态由当前勾选直接派生，避免旧版重新勾选后忘记恢复 enabled 的死角。
 */
class CheckSourceConfig() : BaseComposeDialogFragment() {

    override fun onStart() {
        super.onStart()
        setupFragmentDialogWindow()
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    override fun ComposeDialogContent() {
        var timeoutText by rememberSaveable {
            mutableStateOf((CheckSource.timeout / 1000).toString())
        }
        var wSourceComment by rememberSaveable { mutableStateOf(CheckSource.wSourceComment) }
        var domain by rememberSaveable { mutableStateOf(CheckSource.checkDomain) }
        var search by rememberSaveable { mutableStateOf(CheckSource.checkSearch) }
        var discovery by rememberSaveable { mutableStateOf(CheckSource.checkDiscovery) }
        var info by rememberSaveable { mutableStateOf(CheckSource.checkInfo) }
        var category by rememberSaveable { mutableStateOf(CheckSource.checkCategory) }
        var content by rememberSaveable { mutableStateOf(CheckSource.checkContent) }

        // 校验范围按层级派生：没有搜索/发现就没有详情页，没有目录就没有正文
        val infoEnabled = search || discovery
        val categoryEnabled = infoEnabled && info
        val contentEnabled = categoryEnabled && category

        fun clearInfoSection() {
            info = false
            category = false
            content = false
        }

        val dismiss = { this@CheckSourceConfig.dismiss() }

        FragmentDialogSurface(
            onDismiss = dismiss,
            widthFraction = DialogWidthFraction,
            maxWidth = DialogMaxWidth,
            maxHeightFraction = DialogMaxHeightFraction,
            title = stringResource(R.string.check_source_config),
            buttons = {
                                TextButton(onClick = dismiss) {
                    Text(text = stringResource(R.string.cancel))
                }
                Spacer(modifier = Modifier.width(AppSpacing.sm))
                Button(onClick = {
                        val host = this@CheckSourceConfig
                        val seconds = timeoutText.toLongOrNull()
                        when {
                            timeoutText.isBlank() -> {
                                host.toastOnUi(
                                    "${host.getString(R.string.timeout)}" +
                                        host.getString(R.string.cannot_empty)
                                )
                            }
                            seconds == null || seconds <= MinTimeoutSeconds -> {
                                host.toastOnUi(
                                    "${host.getString(R.string.timeout)}" +
                                        host.getString(R.string.less_than) +
                                        "$MinTimeoutSeconds${host.getString(R.string.seconds)}"
                                )
                            }
                            else -> {
                                CheckSource.timeout = seconds * 1000
                                CheckSource.wSourceComment = wSourceComment
                                CheckSource.checkDomain = domain
                                CheckSource.checkSearch = search
                                CheckSource.checkDiscovery = discovery
                                CheckSource.checkInfo = info
                                CheckSource.checkCategory = category
                                CheckSource.checkContent = content
                                CheckSource.putConfig()
                                host.putPrefString(PreferKey.checkSource, CheckSource.summary)
                                dismiss()
                            }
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
                OutlinedTextField(value = timeoutText, onValueChange = { input -> timeoutText = input.filter { it in '0'..'9' } },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(text = stringResource(R.string.check_source_timeout)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),)
                CheckItem(
                    label = stringResource(R.string.write_source_comment),
                    checked = wSourceComment,
                    onCheckedChange = { wSourceComment = it },
                )
                Text(
                    text = stringResource(R.string.check_source_item),
                    style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                ) {
                    CheckItem(
                        label = stringResource(R.string.domain),
                        checked = domain,
                        onCheckedChange = { checked ->
                            domain = checked
                            if (!search && !discovery && !domain) {
                                search = true
                            }
                        },
                    )
                    CheckItem(
                        label = stringResource(R.string.search),
                        checked = search,
                        onCheckedChange = { checked ->
                            search = checked
                            if (!search && !discovery) {
                                clearInfoSection()
                                if (!domain) discovery = true
                            }
                        },
                    )
                    CheckItem(
                        label = stringResource(R.string.discovery),
                        checked = discovery,
                        onCheckedChange = { checked ->
                            discovery = checked
                            if (!search && !discovery) {
                                clearInfoSection()
                                if (!domain) search = true
                            }
                        },
                    )
                    CheckItem(
                        label = stringResource(R.string.source_tab_info),
                        checked = info,
                        enabled = infoEnabled,
                        onCheckedChange = { checked ->
                            info = checked
                            if (!info) {
                                category = false
                                content = false
                            }
                        },
                    )
                    CheckItem(
                        label = stringResource(R.string.chapter_list),
                        checked = category,
                        enabled = categoryEnabled,
                        onCheckedChange = { checked ->
                            category = checked
                            if (!category) content = false
                        },
                    )
                    CheckItem(
                        label = stringResource(R.string.main_body),
                        checked = content,
                        enabled = contentEnabled,
                        onCheckedChange = { content = it },
                    )
                }
                Spacer(modifier = Modifier.height(AppSpacing.xs))
            }
        }
    }

    @Composable
    private fun CheckItem(
        label: String,
        checked: Boolean,
        onCheckedChange: (Boolean) -> Unit,
        enabled: Boolean = true,
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(appRadius()))
                .clickable(
                    interactionSource = null,
                    indication = ripple(color = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface),
                    enabled = enabled,
                ) { onCheckedChange(!checked) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        ) {
            Checkbox(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface).copy(
                    color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    }
}
