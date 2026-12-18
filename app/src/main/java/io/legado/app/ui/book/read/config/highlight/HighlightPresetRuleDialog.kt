package io.legado.app.ui.book.read.config.highlight

import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledIconButton

import android.os.Bundle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
/**
 * 预置规则选择弹窗：展示内置规则，点加号把选中那条加入当前分组。
 *
 * 旧版是 `BaseDialogFragment` + 三个 XML 布局 + `RecyclerAdapter`，自己用
 * `bottomBackground` / `ColorUtils.blendColors` 算 6 个色值并 `setTint`，
 * 还用 `BottomSheetBehavior` 提供下拉收起手势。本版统一到
 * [BaseComposeDialogFragment] + [FragmentDialogSurface] 的 `bottomAligned` 形态：
 *
 * - 颜色全部走 MaterialTheme.colorScheme（卡片 / 描边 / 预览框 / 强调按钮），
 *   手工取色与 `observeLiveBus()` 里针对 `UP_CONFIG` 的重算一并删除；
 * - 沿用第 14 批 `SearchSourceStatusDialog` 口径：项目里底部面板 / 抽屉
 *   都会另开一层窗口，与本基类「Fragment 本身就是弹窗」冲突，故不套用，
 *   代价是失去下拉收起手势，关闭走标题栏 X / 点遮罩 / 返回键；
 * - 预览口径：列表卡片直接复用编辑面板的 [HighlightRulePreviewBlock]（同一套自绘链路），
 *   只把底色换成卡片次级底、去掉描边、字号跟 `MaterialTheme.typography.bodyMedium`、限 3 行；
 *   这样九宫格背景图、SVG 波浪下划线、命中段逐字留白在列表里就已可见。
 *
 * **回调契约变更**：旧版把 `onAddRule` 作为构造参数 lambda 传入，Fragment 被系统
 * 用无参构造重建后 lambda 必然丢失，点击加号会静默失效。本版改成 [Callback]
 * 接口，按项目统一口径从 parentFragment 链 / Activity 解析，重建安全。
 */
class HighlightPresetRuleDialog() : BaseComposeDialogFragment() {

    constructor(defaultGroup: String?) : this() {
        arguments = Bundle().apply {
            putString("defaultGroup", defaultGroup)
        }
    }

    interface Callback {
        fun onAddPresetRule(rule: HighlightRule)
    }

    private val callback: Callback?
        get() = (parentFragment as? Callback) ?: (activity as? Callback)

    override fun onStart() {
        super.onStart()
        // 全屏透明窗口；贴底面板自己吃 60% 屏高（见 SheetHeightFraction）
        setupFragmentDialogWindow()
    }

    @Composable
    override fun ComposeDialogContent() {
        val host = this@HighlightPresetRuleDialog
        val dismiss = { host.dismissAllowingStateLoss() }
        val context = LocalContext.current
        val rules = remember(context) { HighlightRuleStore.defaultPresetRules(context) }
        val defaultGroup = host.arguments?.getString("defaultGroup")

        FragmentDialogSurface(
            onDismiss = dismiss,
            bottomAligned = true,
            heightFraction = SheetHeightFraction,
            title = stringResource(R.string.highlight_rule_preset),
            subtitle = stringResource(R.string.highlight_rule_preset_hint),
            titleActions = {
                IconButton(onClick = dismiss) {
                    Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.back))
                }
            },
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                itemsIndexed(rules, key = { index, _ -> index }) { _, item ->
                    PresetRuleCard(
                        item = item,
                        onAdd = {
                            val group = defaultGroup
                                ?: HighlightRuleGroupStore.DEFAULT_GROUP
                            host.callback?.onAddPresetRule(
                                item.copy(
                                    id = System.currentTimeMillis().toString(),
                                    group = group,
                                ),
                            )
                            dismiss()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun PresetRuleCard(
    item: HighlightRule,
    onAdd: () -> Unit,
) {
    val fonts = LocalAppFonts.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(AppSpacing.lg)) {

                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontFamily = fonts.heading,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = item.displayPattern(),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontFamily = fonts.body,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = AppSpacing.xxs),
                                )
                            }
                            FilledIconButton(
                                onClick = onAdd,
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(imageVector = Icons.Outlined.Add, contentDescription = stringResource(R.string.add), tint = MaterialTheme.colorScheme.onPrimary)
                            }
                        }
                        Text(
                            text = stringResource(R.string.preview),
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontFamily = fonts.body,
                            ),
                            modifier = Modifier.padding(top = AppSpacing.sm),
                        )
                        HighlightRulePreviewBlock(
                            rule = item,
                            modifier = Modifier.padding(top = AppSpacing.xxs),
                            minHeight = 0.dp,
                            textSize = MaterialTheme.typography.bodyMedium.fontSize,
                            contentPadding = AppSpacing.sm,
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            showBorder = false,
                            maxLines = 3,
                        )
                    }

        }
    }
}

/** 贴底面板期望高度 60% 屏高；全局上限见 AppDimens.PANEL_MAX_HEIGHT_FRACTION（现 80%） */
private const val SheetHeightFraction = 0.6f
