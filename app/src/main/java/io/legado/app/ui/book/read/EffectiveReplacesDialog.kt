package io.legado.app.ui.book.read

import android.content.DialogInterface
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.activityViewModels
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.data.appDb
import io.legado.app.data.entities.ReplaceRule
import io.legado.app.help.config.AppConfig
import io.legado.app.model.ReadBook
import io.legado.app.ui.replace.edit.ReplaceEditActivity
import io.legado.app.ui.widget.components.M3ChoiceDialog
import androidx.compose.material3.ripple
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.draw.clip

private const val DialogWidthRatio = 0.9f
private const val DialogHeightRatio = 0.8f
private val DialogMaxWidth = 560.dp

/**
 * 当前章节起效的替换规则（Compose）。
 *
 * 原来是 `BaseDialogFragment(dialog_recycler_view.xml)` + `RecyclerAdapter` +
 * `alert` 选择器。UI 换成 [FragmentDialogSurface] + `LazyColumn`，逻辑层原样保留：
 * 规则列表取自 [ReadBook.curTextChapter] 的快照、繁简转换按
 * [AppConfig.chineseConverterType] 追加一条伪规则、点关闭把规则禁用后写回 DAO，
 * 编辑走 [ReplaceEditActivity] 的 ActivityResult，关闭时统一
 * [ReadBookViewModel.replaceRuleChanged] 刷新正文。
 *
 * 伪规则原先硬编码「繁简转换」，现改读 `R.string.chinese_converter`，与其它
 * Compose 弹窗的文案口径一致。
 */
class EffectiveReplacesDialog : BaseComposeDialogFragment() {

    private val viewModel by activityViewModels<ReadBookViewModel>()

    /** 是否发生过编辑，关闭时据此通知阅读页重刷替换结果 */
    private var isEdit = false

    private val editActivity =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (it.resultCode == AppCompatActivity.RESULT_OK) {
                isEdit = true
            }
        }

    override fun onStart() {
        super.onStart()
        setupFragmentDialogWindow()
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        if (isEdit) {
            viewModel.replaceRuleChanged()
        }
    }

    @Composable
    override fun ComposeDialogContent() {
        val chineseConvertLabel = stringResource(R.string.chinese_converter)
        val chineseConvert = remember(chineseConvertLabel) {
            ReplaceRule(0, chineseConvertLabel)
        }
        var rules by remember(chineseConvert) {
            val effective = ReadBook.curTextChapter?.effectiveReplaceRules ?: emptyList()
            mutableStateOf(
                if (AppConfig.chineseConverterType > 0) {
                    effective + chineseConvert
                } else {
                    effective
                },
            )
        }
        var showChineseConverter by remember { mutableStateOf(false) }

        FragmentDialogSurface(
            onDismiss = { this@EffectiveReplacesDialog.dismissAllowingStateLoss() },
            widthFraction = DialogWidthRatio,
            heightFraction = DialogHeightRatio,
            maxWidth = DialogMaxWidth,
            title = stringResource(R.string.effective_replaces),
        ) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (rules.isEmpty()) {
                    run {
                        val emptyModifier: Modifier = Modifier.fillMaxSize()
                        val emptyIcon: (@Composable () -> Unit)? = null
                        val emptyTitle: String? = stringResource(R.string.empty)
                        val emptyDescription: String? = null
                        val emptyTitleColor: Color? = null
                        val emptyActions: (@Composable () -> Unit)? = null
                        Column(
                            modifier = emptyModifier.padding(horizontal = AppSpacing.xxl, vertical = AppSpacing.xxl),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            if (emptyIcon != null) {
                                Box(modifier = Modifier.padding(bottom = AppSpacing.lg)) {
                                    emptyIcon()
                                }
                            }
                            if (emptyTitle != null) {
                                Text(
                                    text = emptyTitle,
                                    style = MaterialTheme.typography.titleMedium.copy(textAlign = TextAlign.Center),
                                    color = emptyTitleColor ?: MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            if (emptyTitle != null && emptyDescription != null) {
                                Spacer(modifier = Modifier.height(AppSpacing.sm))
                            }
                            if (emptyDescription != null) {
                                Text(
                                    text = emptyDescription,
                                    style = MaterialTheme.typography.bodyMedium.copy(textAlign = TextAlign.Center),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (emptyActions != null) {
                                Spacer(modifier = Modifier.height(AppSpacing.lg))
                                emptyActions()
                            }
                        }
                    }
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        itemsIndexed(rules, key = { _, rule -> rule.id }) { _, rule ->
                            EffectiveReplaceRow(
                                name = rule.name,
                                onOpen = {
                                    if (rule == chineseConvert) {
                                        showChineseConverter = true
                                    } else {
                                        this@EffectiveReplacesDialog.openRuleEdit(rule.id)
                                    }
                                },
                                onRemove = {
                                    this@EffectiveReplacesDialog.isEdit = true
                                    rules = rules - rule
                                    if (rule == chineseConvert) {
                                        AppConfig.chineseConverterType = 0
                                    } else {
                                        rule.isEnabled = false
                                        appDb.replaceRuleDao.insert(rule)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }

        if (showChineseConverter) {
            M3ChoiceDialog(
                title = chineseConvertLabel,
                options = stringArrayResource(R.array.chinese_mode).toList(),
                selectedIndex = AppConfig.chineseConverterType,
                onSelect = { index ->
                    if (AppConfig.chineseConverterType != index) {
                        AppConfig.chineseConverterType = index
                        this@EffectiveReplacesDialog.isEdit = true
                    }
                    showChineseConverter = false
                },
                onDismissRequest = { showChineseConverter = false },
            )
        }
    }

    private fun openRuleEdit(ruleId: Long) {
        editActivity.launch(ReplaceEditActivity.startIntent(requireContext(), ruleId))
    }
}

/** 一行起效规则：名称（点击打开编辑 / 繁简转换）+ 关闭（禁用该规则） */
@Composable
private fun EffectiveReplaceRow(
    name: String,
    onOpen: () -> Unit,
    onRemove: () -> Unit,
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
                onClick = onOpen,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = LocalAppFonts.current.body,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onRemove) {
            Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.delete))
        }
    }
}
