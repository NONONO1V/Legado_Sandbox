package io.legado.app.ui.book.read.config.highlight

import io.legado.app.ui.theme.appRadius
import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.book.read.config.ReadConfigDialogSurface
import io.legado.app.ui.widget.components.ScrollArea
import io.legado.app.ui.widget.components.M3Select
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Slider
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults

/**
 * 编辑弹窗里各输入框的**原始文本**。
 *
 * 为什么要跟 [HighlightRule] 分开存：数值与颜色允许「中间态」——用户敲 `0.` 时
 * `toFloatOrNull()` 是 null，敲 `#F` 时 `Color.parseColor()` 会抛异常。若输入框直接
 * 绑定解析后的值，键盘刚打一半就会被归一化结果顶掉（`0.` 变 `1`、`#F` 被清空）。
 * 因此文本原样留在本对象里，解析归一化后的结果写到规则上，两不相干。
 *
 * 旧版靠「EditText 文本 + `editingRule` 两个载体」实现同一件事，这里把它显式化成
 * 一个数据类，解析逻辑只留在 Fragment 的 `applyTexts()` 一处。
 */
internal data class RuleFieldTexts(
    val name: String = "",
    val pattern: String = "",
    val textColor: String = "",
    val underlineColor: String = "",
    val underlineWidth: String = "",
    val underlineOffset: String = "",
    val svgPath: String = "",
    val bgImage: String = "",
    val scope: String = "",
    val excludeScope: String = "",
    val sampleText: String = "",
    val letterSpacingBefore: String = "",
    val letterSpacingAfter: String = "",
    val lineSpacingTop: String = "",
    val lineSpacingBottom: String = "",
)

/** 三块取色区的归属，取色回调按它落到对应字段 */
internal enum class HighlightRuleColorTarget { Text, Underline, Background }

/** 弹窗里几个下拉的展开态，同一时刻只可能开一个 */
private enum class SelectKey { Group, Target, UnderlineMode, BgFit, ThemeScope }

/** 背景图缩略图解码队列：整份文件共享一个单线程 IO，与 `BgTextConfigDialog` 同口径 */
private val HighlightPreviewDecodeDispatcher = Dispatchers.IO.limitedParallelism(1)

/**
 * 高亮规则编辑面板（[HighlightRuleEditDialog] 的内容层）。
 *
 * 五张卡片的划分沿用旧布局：基本信息 / 样式 / 命中字距 / 命中行距 / 预览。
 * 与旧版的两处结构差异：
 *
 * - **下拉不再是 `Spinner`**，统一走下拉选择框（触发框 + 弹出菜单），选项文字仍是
 *   资源字符串，索引与规则字段一一对应；
 * - **预览卡是滚动内容的最后一项**，滑不到底时底部会浮一份同步预览（[FloatingPreview]），
 *   判定靠滚动位置与预览卡在内容里的固定偏移，不再用 `offsetDescendantRectToMyCoords`
 *   那套 View 坐标换算。
 *
 * 面板不持规则副本：文本态由 [texts] 给、解析结果由 [rule] 给，改动一律回调出去。
 */
@Composable
internal fun HighlightRuleEditPanel(
    texts: RuleFieldTexts,
    rule: HighlightRule,
    isRegexMode: Boolean,
    isNewRule: Boolean,
    groups: List<String>,
    onTextsChange: (RuleFieldTexts) -> Unit,
    onRuleChange: (HighlightRule) -> Unit,
    onToggleRegex: () -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    onPickColor: (HighlightRuleColorTarget, Int) -> Unit,
    onPickFont: () -> Unit,
    onPickBgImage: () -> Unit,
    onOpenNineSlice: () -> Unit,
    onPickLayoutScope: () -> Unit,
) {
    // 正则模式下才校验；关键词模式 pattern 是字面量，没有编译失败一说
    val patternError = remember(texts.pattern, isRegexMode) {
        if (!isRegexMode || texts.pattern.isBlank()) {
            null
        } else {
            runCatching { Regex(texts.pattern) }.exceptionOrNull()?.localizedMessage
        }
    }

    ReadConfigDialogSurface(
        title = stringResource(
            if (isNewRule) R.string.highlight_rule_add else R.string.highlight_rule_edit,
        ),
        onDismiss = onDismiss,
        actions = {
            Button(onClick = onSave, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.action_save)) }
        },
    ) {
        val scrollState = rememberScrollState()
        var viewportHeight by remember { mutableIntStateOf(0) }
        // 预览卡底边在**滚动内容坐标系**里的偏移：滚动时它与 scrollState 同步变化，结果恒定，
        // 所以只在布局变化时算一次也不会过期
        var previewBottomInContent by remember { mutableIntStateOf(0) }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .onSizeChanged { viewportHeight = it.height },
        ) {
            ScrollArea(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = AppSpacing.md, vertical = AppSpacing.md),
                state = scrollState,
            ) {
                InfoCard(
                    texts = texts,
                    rule = rule,
                    isRegexMode = isRegexMode,
                    groups = groups,
                    patternError = patternError,
                    onTextsChange = onTextsChange,
                    onRuleChange = onRuleChange,
                    onToggleRegex = onToggleRegex,
                    onPickLayoutScope = onPickLayoutScope,
                )
                Spacer(modifier = Modifier.height(AppSpacing.sm))
                CssCard(rule = rule, onRuleChange = onRuleChange)
                Spacer(modifier = Modifier.height(AppSpacing.sm))
                // 样式控件常驻：CSS 只接管它写到的属性，字体、命中字距/行距、九宫格比例
                // 这些 CSS 表达不了的字段仍要靠它们维护，收起会让这些能力无路可走
                StyleCard(
                    texts = texts,
                    rule = rule,
                    onTextsChange = onTextsChange,
                    onRuleChange = onRuleChange,
                    onPickColor = onPickColor,
                    onPickFont = onPickFont,
                    onPickBgImage = onPickBgImage,
                    onOpenNineSlice = onOpenNineSlice,
                )
                Spacer(modifier = Modifier.height(AppSpacing.sm))
                SpacingCard(
                    texts = texts,
                    onTextsChange = onTextsChange,
                )
                Spacer(modifier = Modifier.height(AppSpacing.sm))
                LineSpacingCard(
                    texts = texts,
                    rule = rule,
                    onTextsChange = onTextsChange,
                    onRuleChange = onRuleChange,
                )
                Spacer(modifier = Modifier.height(AppSpacing.sm))
                PreviewCard(
                    texts = texts,
                    rule = rule,
                    onTextsChange = onTextsChange,
                    onBottomInContent = { viewportBottom ->
                        // positionInParent 已含滚动偏移，加上已滚距离才是稳定的内容内偏移：
                        // 滚动时两者同步变、和恒定，量一次就不会过期
                        previewBottomInContent = viewportBottom.roundToInt() + scrollState.value
                    },
                )
            }

            val showFloating = viewportHeight > 0 &&
                previewBottomInContent - scrollState.value > viewportHeight
            FloatingPreviewHost(visible = showFloating, rule = rule)
        }
    }
}

/**
 * 悬浮预览的显隐容器。
 *
 * 单独抽成 `BoxScope` 扩展而不就地写 `AnimatedVisibility`：本片段同时处在面板的
 * `ColumnScope` 与内层 `Box` 的 `BoxScope` 里，两个都是 `@LayoutScopeMarker`，
 * 就地调用会解析到 `ColumnScope.AnimatedVisibility` 这个扩展重载并报
 * 「不能以隐式接收者调用」；换到这个函数里只剩 `BoxScope`，解析回落到无接收者的顶层重载。
 */
@Composable
private fun BoxScope.FloatingPreviewHost(visible: Boolean, rule: HighlightRule) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.align(Alignment.BottomCenter),
    ) {
        FloatingPreview(rule = rule)
    }
}

/** 卡片里的一行字段标签 */
@Composable
private fun FieldLabel(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface))
}

/** 卡片里的说明文字（旧版 11sp 灰色小字） */
@Composable
private fun FieldTip(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** 卡片统一内边距：左右取主题卡片口径，上下用 12dp（旧版 12/14dp） */
@Composable
private fun cardPadding(): PaddingValues {

    return PaddingValues(horizontal = AppSpacing.lg, vertical = AppSpacing.md)
}

// ---------- 基本信息 ----------

@Composable
private fun InfoCard(
    texts: RuleFieldTexts,
    rule: HighlightRule,
    isRegexMode: Boolean,
    groups: List<String>,
    patternError: String?,
    onTextsChange: (RuleFieldTexts) -> Unit,
    onRuleChange: (HighlightRule) -> Unit,
    onToggleRegex: () -> Unit,
    onPickLayoutScope: () -> Unit,
) {
    var openSelect by remember { mutableStateOf<SelectKey?>(null) }
    val targetOptions = listOf(
        stringResource(R.string.highlight_rule_target_all),
        stringResource(R.string.highlight_rule_target_title),
        stringResource(R.string.highlight_rule_target_body),
    )
    val themeOptions = listOf(
        stringResource(R.string.highlight_rule_theme_scope_all),
        stringResource(R.string.highlight_rule_theme_scope_light),
        stringResource(R.string.highlight_rule_theme_scope_dark),
    )

    Card(
        modifier = Modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(AppSpacing.lg)) {

                    Column(modifier = Modifier.fillMaxWidth()) {
                        FieldLabel(stringResource(R.string.highlight_rule_keyword_label))
                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(value = texts.pattern, onValueChange = { onTextsChange(texts.copy(pattern = it)) }, modifier = Modifier.weight(1f), isError = patternError != null, placeholder = { Text(text = stringResource(R.string.highlight_rule_keyword_hint)) })
                            Spacer(modifier = Modifier.width(AppSpacing.sm))
                            // 正则开关：按下即切模式，文字随模式变（旧版是同一个 TextView 换文案换色）
                            if (isRegexMode) {
                                Button(onClick = onToggleRegex) {
                                    Text(text = stringResource(R.string.explore_block_rule_regex_mode))
                                }
                            } else {
                                OutlinedButton(onClick = onToggleRegex) {
                                    Text(text = stringResource(R.string.explore_block_rule_keyword_mode))
                                }
                            }
                        }
                        if (patternError != null) {
                            Spacer(modifier = Modifier.height(AppSpacing.xs))
                            Text(
                                text = patternError,
                                style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant).copy(
                                    color = MaterialTheme.colorScheme.error,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        Spacer(modifier = Modifier.height(AppSpacing.md))
                        FieldLabel(stringResource(R.string.highlight_rule_name))
                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                        OutlinedTextField(value = texts.name, onValueChange = { onTextsChange(texts.copy(name = it)) }, modifier = Modifier.fillMaxWidth(), placeholder = { Text(text = stringResource(R.string.highlight_rule_name_hint)) })

                        Spacer(modifier = Modifier.height(AppSpacing.md))
                        FieldLabel(stringResource(R.string.highlight_rule_group_label))
                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                        M3Select(
                            value = rule.group,
                            expanded = openSelect == SelectKey.Group,
                            onExpandedChange = { openSelect = if (it) SelectKey.Group else null },
                            modifier = Modifier.fillMaxWidth(),
                        ) { dismiss ->
                            groups.forEach { group ->
                                DropdownMenuItem(onClick = {
                                        dismiss()
                                        onRuleChange(rule.copy(group = group))
                                    }, text = { Text(text = group) })
                            }
                        }

                        Spacer(modifier = Modifier.height(AppSpacing.md))
                        FieldLabel(stringResource(R.string.highlight_rule_target_label))
                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                        M3Select(
                            value = targetOptions[rule.targetScope.coerceIn(0, 2)],
                            expanded = openSelect == SelectKey.Target,
                            onExpandedChange = { openSelect = if (it) SelectKey.Target else null },
                            modifier = Modifier.fillMaxWidth(),
                        ) { dismiss ->
                            targetOptions.forEachIndexed { index, label ->
                                DropdownMenuItem(onClick = {
                                        dismiss()
                                        onRuleChange(rule.copy(targetScope = index))
                                    }, text = { Text(text = label) })
                            }
                        }

                        Spacer(modifier = Modifier.height(AppSpacing.md))
                        FieldLabel(stringResource(R.string.highlight_rule_scope))
                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                        OutlinedTextField(value = texts.scope, onValueChange = { onTextsChange(texts.copy(scope = it)) }, modifier = Modifier.fillMaxWidth(), placeholder = { Text(text = stringResource(R.string.highlight_rule_scope_hint)) })

                        Spacer(modifier = Modifier.height(AppSpacing.md))
                        FieldLabel(stringResource(R.string.highlight_rule_exclude_scope))
                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                        OutlinedTextField(value = texts.excludeScope, onValueChange = { onTextsChange(texts.copy(excludeScope = it)) }, modifier = Modifier.fillMaxWidth(), placeholder = { Text(text = stringResource(R.string.highlight_rule_exclude_scope_hint)) })

                        Spacer(modifier = Modifier.height(AppSpacing.md))
                        FieldLabel(stringResource(R.string.highlight_rule_layout_scope))
                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                        // 旧版是个 focusable=false 的 EditText，点开多选对话框；这里换成只读触发框
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(appRadius()))
                                .border(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.outline,
                                    shape = RoundedCornerShape(appRadius()),
                                )
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .clickable { onPickLayoutScope() }
                                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                        ) {
                            Text(
                                text = layoutScopeLabel(rule.layoutScope),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontFamily = LocalAppFonts.current.body,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Spacer(modifier = Modifier.height(AppSpacing.md))
                        FieldLabel(stringResource(R.string.highlight_rule_theme_scope))
                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                        M3Select(
                            value = themeOptions[themeScopeIndex(rule.themeScope)],
                            expanded = openSelect == SelectKey.ThemeScope,
                            onExpandedChange = { openSelect = if (it) SelectKey.ThemeScope else null },
                            modifier = Modifier.fillMaxWidth(),
                        ) { dismiss ->
                            themeOptions.forEachIndexed { index, label ->
                                DropdownMenuItem(onClick = {
                                        dismiss()
                                        onRuleChange(rule.copy(themeScope = themeScopeOf(index)))
                                    }, text = { Text(text = label) })
                            }
                        }

                        Spacer(modifier = Modifier.height(AppSpacing.md))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.highlight_rule_enable),
                                style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                                modifier = Modifier.weight(1f),
                            )
                            Switch(checked = rule.enabled, onCheckedChange = { onRuleChange(rule.copy(enabled = it)) })
                        }
                    }

        }
    }
}

/** 排版作用范围的展示文本：空 = 所有排版，单项显示名字，多项显示数量 */
@Composable
private fun layoutScopeLabel(layoutScope: String?): String {
    if (layoutScope.isNullOrBlank()) {
        return stringResource(R.string.highlight_rule_layout_scope_all)
    }
    val names = layoutScope.split(";").map { it.trim() }.filter { it.isNotBlank() }
    return if (names.size == 1) {
        names[0]
    } else {
        stringResource(R.string.highlight_rule_layout_scope_count, names.size)
    }
}

private fun themeScopeIndex(themeScope: Int): Int = when (themeScope) {
    HighlightRule.THEME_LIGHT -> 1
    HighlightRule.THEME_DARK -> 2
    else -> 0
}

private fun themeScopeOf(index: Int): Int = when (index) {
    1 -> HighlightRule.THEME_LIGHT
    2 -> HighlightRule.THEME_DARK
    else -> HighlightRule.THEME_ALL
}

// ---------- 样式 ----------

/**
 * CSS 样式卡：高亮规则的样式真源。
 *
 * 输入框**始终有内容**——没有手写过 CSS 时显示由 [toCssText] 生成的等价样式，
 * 用户打开一条老规则就能直接在现有写法上改，而不是面对一个空框。
 * 一旦改动，这段文本就落进 [HighlightRule.css] 成为真源；清空表示「不使用 CSS」，
 * 样式完全由下方控件决定，点「重置为当前规则样式」可回到自动生成的投影。
 *
 * CSS 只接管它写到的属性，没写的仍读规则原字段，所以下方控件不会被收起。
 */
@Composable
private fun CssCard(
    rule: HighlightRule,
    onRuleChange: (HighlightRule) -> Unit,
) {
    val hasCss = rule.css != null
    Card(
        modifier = Modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(AppSpacing.lg)) {

                    Column(modifier = Modifier.fillMaxWidth()) {
                        FieldLabel(stringResource(R.string.highlight_rule_css_label))
                        Spacer(modifier = Modifier.height(4.dp))
                        FieldTip(
                            stringResource(
                                if (hasCss) {
                                    R.string.highlight_rule_css_active_tip
                                } else {
                                    R.string.highlight_rule_css_tip
                                },
                            ),
                        )
                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                        OutlinedTextField(
                            value = rule.css ?: rule.toCssText(),
                            // 空串也写回：它表示"显式不用 CSS"，与 null（显示投影）是两种状态
                            onValueChange = { text -> onRuleChange(rule.copy(css = text)) },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text(stringResource(R.string.highlight_rule_css_hint)) },
                            minLines = 5,
                            maxLines = 10,
                        )
                        if (hasCss) {
                            Spacer(modifier = Modifier.height(AppSpacing.sm))
                            // 从「已接管」退回「投影」的唯一入口：清空只是不用 CSS，重置才是回到自动生成的文本
                            OutlinedButton(onClick = { onRuleChange(rule.copy(css = null)) }, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.highlight_rule_css_reset)) }
                        }
                    }

        }
    }
}

@Composable
private fun StyleCard(
    texts: RuleFieldTexts,
    rule: HighlightRule,
    onTextsChange: (RuleFieldTexts) -> Unit,
    onRuleChange: (HighlightRule) -> Unit,
    onPickColor: (HighlightRuleColorTarget, Int) -> Unit,
    onPickFont: () -> Unit,
    onPickBgImage: () -> Unit,
    onOpenNineSlice: () -> Unit,
) {
    var openSelect by remember { mutableStateOf<SelectKey?>(null) }
    val underlineOptions = listOf(
        stringResource(R.string.highlight_rule_underline_none),
        stringResource(R.string.highlight_rule_underline_solid),
        stringResource(R.string.highlight_rule_underline_dashed),
        stringResource(R.string.highlight_rule_underline_wavy),
        stringResource(R.string.highlight_rule_underline_double),
        stringResource(R.string.highlight_rule_underline_svg),
        stringResource(R.string.highlight_rule_underline_strike),
        stringResource(R.string.highlight_rule_underline_italic),
        stringResource(R.string.highlight_rule_underline_box),
    )
    val fitOptions = listOf(
        stringResource(R.string.highlight_rule_bg_fit_tile),
        stringResource(R.string.highlight_rule_bg_fit_stretch),
        stringResource(R.string.highlight_rule_bg_fit_crop),
        stringResource(R.string.highlight_rule_bg_fit_nine),
    )

    Card(
        modifier = Modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(AppSpacing.lg)) {

                    Column(modifier = Modifier.fillMaxWidth()) {
                        FieldLabel(stringResource(R.string.highlight_rule_font_label))
                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            // 只读展示字体文件名，点一下或点「选择」都拉起字体选择弹窗
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(appRadius()))
                                    .border(
                                        width = 1.dp,
                                        color = MaterialTheme.colorScheme.outline,
                                        shape = RoundedCornerShape(appRadius()),
                                    )
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .clickable { onPickFont() }
                                    .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                            ) {
                                Text(
                                    text = rule.fontDisplayName().ifBlank {
                                        stringResource(R.string.highlight_rule_font_hint)
                                    },
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = LocalAppFonts.current.body,
                                        color = if (rule.font.isNullOrBlank()) {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(modifier = Modifier.width(AppSpacing.sm))
                            OutlinedButton(onClick = onPickFont, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.highlight_rule_pick)) }
                        }
                        Spacer(modifier = Modifier.height(AppSpacing.xs))
                        FieldTip(stringResource(R.string.highlight_rule_font_tip))

                        Spacer(modifier = Modifier.height(AppSpacing.md))
                        FieldLabel(stringResource(R.string.highlight_rule_text_color))
                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                        ColorField(
                            color = rule.textColor,
                            text = texts.textColor,
                            onTextChange = { onTextsChange(texts.copy(textColor = it)) },
                            onPick = { onPickColor(HighlightRuleColorTarget.Text, rule.textColor ?: Color.Black.toArgb()) },
                        )

                        Spacer(modifier = Modifier.height(AppSpacing.md))
                        FieldLabel(stringResource(R.string.highlight_rule_underline_color))
                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                        ColorField(
                            color = rule.underlineColor,
                            text = texts.underlineColor,
                            onTextChange = { onTextsChange(texts.copy(underlineColor = it)) },
                            onPick = {
                                onPickColor(
                                    HighlightRuleColorTarget.Underline,
                                    rule.underlineColor ?: Color.Black.toArgb(),
                                )
                            },
                        )

                        Spacer(modifier = Modifier.height(AppSpacing.md))
                        FieldLabel(stringResource(R.string.highlight_rule_underline_mode))
                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                        M3Select(
                            value = underlineOptions[rule.underlineMode.coerceIn(0, 8)],
                            expanded = openSelect == SelectKey.UnderlineMode,
                            onExpandedChange = { openSelect = if (it) SelectKey.UnderlineMode else null },
                            modifier = Modifier.fillMaxWidth(),
                        ) { dismiss ->
                            underlineOptions.forEachIndexed { index, label ->
                                DropdownMenuItem(onClick = {
                                        dismiss()
                                        onRuleChange(rule.copy(underlineMode = index))
                                    }, text = { Text(text = label) })
                            }
                        }

                        Spacer(modifier = Modifier.height(AppSpacing.md))
                        FieldLabel(stringResource(R.string.highlight_rule_underline_width_label))
                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                        StepperField(
                            text = texts.underlineWidth,
                            placeholder = "1.0",
                            unit = "dp",
                            step = 0.5f,
                            range = 0.1f..10f,
                            fallback = 1f,
                            fractionDigits = 1,
                            onTextChange = { onTextsChange(texts.copy(underlineWidth = it)) },
                        )

                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                        FieldLabel(stringResource(R.string.highlight_rule_underline_offset_label))
                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                        StepperField(
                            text = texts.underlineOffset,
                            placeholder = "2",
                            unit = "dp",
                            step = 1f,
                            range = 0f..20f,
                            fallback = 2f,
                            fractionDigits = 0,
                            onTextChange = { onTextsChange(texts.copy(underlineOffset = it)) },
                        )

                        // SVG 路径只在「自定义 SVG」这一档出现，与旧版 ll_svg_path 的显隐口径一致
                        if (rule.underlineMode == 5) {
                            Spacer(modifier = Modifier.height(AppSpacing.md))
                            FieldLabel(stringResource(R.string.highlight_rule_svg_path_label))
                            Spacer(modifier = Modifier.height(AppSpacing.sm))
                            OutlinedTextField(value = texts.svgPath, onValueChange = { onTextsChange(texts.copy(svgPath = it)) }, modifier = Modifier.fillMaxWidth(), singleLine = false, maxLines = 3, placeholder = { Text(text = stringResource(R.string.highlight_rule_svg_path_hint)) })
                            Spacer(modifier = Modifier.height(AppSpacing.xs))
                            FieldTip(stringResource(R.string.highlight_rule_svg_path_tip))
                        }

                        Spacer(modifier = Modifier.height(AppSpacing.md))
                        FieldLabel(stringResource(R.string.highlight_rule_bg_label))
                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            BgSwatch(
                                bgImage = rule.bgImage,
                                bgColor = rule.bgColor,
                                onPick = {
                                    onPickColor(
                                        HighlightRuleColorTarget.Background,
                                        rule.bgColor ?: Color.Black.toArgb(),
                                    )
                                },
                            )
                            Spacer(modifier = Modifier.width(AppSpacing.sm))
                            OutlinedTextField(value = texts.bgImage, onValueChange = { onTextsChange(texts.copy(bgImage = it)) }, modifier = Modifier.weight(1f), placeholder = { Text(text = stringResource(R.string.highlight_rule_bg_hint)) })
                            Spacer(modifier = Modifier.width(AppSpacing.sm))
                            OutlinedButton(onClick = onPickBgImage, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.highlight_rule_pick)) }
                        }
                        Spacer(modifier = Modifier.height(AppSpacing.xs))
                        FieldTip(stringResource(R.string.highlight_rule_bg_tip))

                        Spacer(modifier = Modifier.height(AppSpacing.md))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FieldLabel(stringResource(R.string.highlight_rule_bg_fit_label))
                            Spacer(modifier = Modifier.width(AppSpacing.md))
                            M3Select(
                                value = fitOptions[rule.bgImageFit.coerceIn(0, 3)],
                                expanded = openSelect == SelectKey.BgFit,
                                onExpandedChange = { openSelect = if (it) SelectKey.BgFit else null },
                                modifier = Modifier.weight(1f),
                            ) { dismiss ->
                                fitOptions.forEachIndexed { index, label ->
                                    DropdownMenuItem(onClick = {
                                            dismiss()
                                            onRuleChange(rule.copy(bgImageFit = index))
                                        }, text = { Text(text = label) })
                                }
                            }
                        }

                        // 九宫格调整入口：适配方式为九宫格且已设背景图时才出现
                        if (rule.bgImageFit == 3 && !rule.bgImage.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(AppSpacing.sm))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(appRadius()))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .clickable { onOpenNineSlice() }
                                    .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                FieldLabel(stringResource(R.string.highlight_rule_np_title))
                                Spacer(modifier = Modifier.width(AppSpacing.sm))
                                Text(
                                    text = nineSliceSummary(rule),
                                    style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = stringResource(R.string.highlight_rule_np_adjust),
                                    style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface).copy(
                                        color = MaterialTheme.colorScheme.primary,
                                    ),
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(AppSpacing.md))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FieldLabel(stringResource(R.string.highlight_rule_bg_scale_label))
                            Spacer(modifier = Modifier.width(AppSpacing.md))
                            Slider(
                                value = rule.bgImageScale.coerceIn(0.1f, 5f),
                                // 旧版 SeekBar 是 50 格 = 0.1 倍一格，连续拖动也按 0.1 取整
                                onValueChange = {
                                    onRuleChange(
                                        rule.copy(bgImageScale = ((it * 10f).roundToInt() / 10f).coerceIn(0.1f, 5f)),
                                    )
                                },
                                modifier = Modifier.weight(1f),
                                valueRange = 0.1f..5f,
                            )
                            Spacer(modifier = Modifier.width(AppSpacing.sm))
                            Text(
                                text = "${rule.bgImageScale.coerceIn(0.1f, 5f).formatNumber()}x",
                                style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface).copy(textAlign = TextAlign.Center),
                                modifier = Modifier.width(40.dp),
                            )
                        }
                    }

        }
    }
}

/** 颜色输入行：色块（点开取色器）+ 十六进制文本 */
@Composable
private fun ColorField(
    color: Int?,
    text: String,
    onTextChange: (String) -> Unit,
    onPick: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        ColorSwatch(color = color, modifier = Modifier.clickable { onPick() })
        Spacer(modifier = Modifier.width(AppSpacing.sm))
        OutlinedTextField(value = text, onValueChange = onTextChange, modifier = Modifier.weight(1f), placeholder = { Text(text = stringResource(R.string.highlight_rule_color_unset)) })
    }
}

/** 纯色块：无值时退到 muted 底 + border 描边，不写死灰度常量 */
@Composable
private fun ColorSwatch(color: Int?, modifier: Modifier = Modifier, size: Dp = 26.dp) {

    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(color?.let { Color(it) } ?: MaterialTheme.colorScheme.surfaceVariant)
            .border(width = 1.dp, color = MaterialTheme.colorScheme.outlineVariant, shape = shape),
    )
}

/** 背景预览块：有图显示图（异步解码），否则显示颜色块；点一下开取色器 */
@Composable
private fun BgSwatch(bgImage: String?, bgColor: Int?, onPick: () -> Unit) {
    val bitmap by produceState<Bitmap?>(initialValue = null, bgImage) {
        value = bgImage
            ?.takeIf { it.isNotBlank() }
            ?.let { path ->
                withContext(HighlightPreviewDecodeDispatcher) {
                    HighlightRuleBackgroundManager.getBitmap(path)
                }
            }
    }
    val image = bitmap
    if (image != null) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(RoundedCornerShape(8.dp))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                .clickable { onPick() },
        ) {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    } else {
        ColorSwatch(color = bgColor, modifier = Modifier.clickable { onPick() })
    }
}

/** −/+ 加减行：两个方块按钮夹一个数值输入框，末尾跟单位 */
@Composable
private fun StepperField(
    text: String,
    placeholder: String,
    unit: String,
    step: Float,
    range: ClosedFloatingPointRange<Float>,
    fallback: Float,
    /** 步进后的小数位：1 = 固定一位（下划线宽度），0 = 整数优先（远近） */
    fractionDigits: Int,
    onTextChange: (String) -> Unit,
) {
    fun stepped(delta: Float): String {
        val current = text.toFloatOrNull() ?: fallback
        val next = (current + delta).coerceIn(range.start, range.endInclusive)
        return if (fractionDigits == 1) {
            String.format(Locale.US, "%.1f", next)
        } else {
            next.formatNumber()
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = { onTextChange(stepped(-step)) }, modifier = Modifier.height(32.dp)) { Text(text = "−") }
        Spacer(modifier = Modifier.width(AppSpacing.sm))
        OutlinedTextField(value = text, onValueChange = onTextChange, modifier = Modifier.width(64.dp), textStyle = MaterialTheme.typography.bodyMedium.copy(textAlign = TextAlign.Center), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), placeholder = { Text(text = placeholder) })
        Spacer(modifier = Modifier.width(AppSpacing.sm))
        OutlinedButton(onClick = { onTextChange(stepped(step)) }, modifier = Modifier.height(32.dp)) { Text(text = "+") }
        Spacer(modifier = Modifier.width(AppSpacing.sm))
        Text(text = unit, style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
    }
}

/** 九宫格取值摘要：分割比例 + 外扩策略 + 四边间距 */
@Composable
private fun nineSliceSummary(rule: HighlightRule): String {
    fun Float.percent() = "${(this * 100).roundToInt()}%"
    val strategy = stringResource(
        when (HighlightRule.resolvedBleedMode(rule.bgBleedMode)) {
            HighlightRule.BLEED_STRICT -> R.string.highlight_rule_np_bleed_strict
            HighlightRule.BLEED_FORCE -> R.string.highlight_rule_np_bleed_force
            else -> R.string.highlight_rule_np_bleed_smart
        },
    )
    val split = stringResource(
        R.string.highlight_rule_np_summary_split,
        rule.npLeft.percent(),
        rule.npTop.percent(),
        rule.npRight.percent(),
        rule.npBottom.percent(),
    )
    return split + "\n" + stringResource(
        R.string.highlight_rule_np_summary_spacing,
        strategy,
        formatEm(rule.bgSpacingLeft),
        formatEm(rule.bgSpacingRight),
        formatEm(rule.bgSpacingTop),
        formatEm(rule.bgSpacingBottom),
    )
}

// ---------- 命中字距 ----------

@Composable
private fun SpacingCard(
    texts: RuleFieldTexts,
    onTextsChange: (RuleFieldTexts) -> Unit,
) {
    Card(
        modifier = Modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(AppSpacing.lg)) {

                    Column(modifier = Modifier.fillMaxWidth()) {
                        FieldLabel(stringResource(R.string.highlight_rule_letter_spacing_label))
                        Spacer(modifier = Modifier.height(AppSpacing.xs))
                        FieldTip(stringResource(R.string.highlight_rule_letter_spacing_tip))
                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                        SpacingRow(
                            label = stringResource(R.string.highlight_rule_letter_spacing_before),
                            text = texts.letterSpacingBefore,
                            onTextChange = { onTextsChange(texts.copy(letterSpacingBefore = it)) },
                        )
                        Spacer(modifier = Modifier.height(AppSpacing.xs))
                        SpacingRow(
                            label = stringResource(R.string.highlight_rule_letter_spacing_after),
                            text = texts.letterSpacingAfter,
                            onTextChange = { onTextsChange(texts.copy(letterSpacingAfter = it)) },
                        )
                    }

        }
    }
}

/** 命中字距的一行：标签 + 滑块 + 数值框，两个方向都由文本态驱动 */
@Composable
private fun SpacingRow(
    label: String,
    text: String,
    onTextChange: (String) -> Unit,
) {
    val value = spacingValue(text)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
            modifier = Modifier.width(52.dp),
        )
        Slider(
            value = value,
            onValueChange = { onTextChange(quantizeSpacing(it)) },
            modifier = Modifier.weight(1f),
            valueRange = HighlightRuleStore.MIN_MATCH_SPACING..HighlightRuleStore.MAX_MATCH_SPACING,
        )
        Spacer(modifier = Modifier.width(AppSpacing.sm))
        OutlinedTextField(value = text, onValueChange = onTextChange, modifier = Modifier.width(64.dp), textStyle = MaterialTheme.typography.bodyMedium.copy(textAlign = TextAlign.Center), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), placeholder = { Text(text = "0") })
    }
}

// ---------- 命中行距 ----------

@Composable
private fun LineSpacingCard(
    texts: RuleFieldTexts,
    rule: HighlightRule,
    onTextsChange: (RuleFieldTexts) -> Unit,
    onRuleChange: (HighlightRule) -> Unit,
) {
    Card(
        modifier = Modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(AppSpacing.lg)) {

                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.highlight_rule_line_spacing_label),
                                style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                                modifier = Modifier.weight(1f),
                            )
                            Switch(checked = rule.lineSpacingEnabled, onCheckedChange = { onRuleChange(rule.copy(lineSpacingEnabled = it)) })
                        }
                        Spacer(modifier = Modifier.height(AppSpacing.xs))
                        FieldTip(stringResource(R.string.highlight_rule_line_spacing_tip))
                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                        SpacingRow(
                            label = stringResource(R.string.highlight_rule_line_spacing_top),
                            text = texts.lineSpacingTop,
                            onTextChange = { onTextsChange(texts.copy(lineSpacingTop = it)) },
                        )
                        Spacer(modifier = Modifier.height(AppSpacing.xs))
                        SpacingRow(
                            label = stringResource(R.string.highlight_rule_line_spacing_bottom),
                            text = texts.lineSpacingBottom,
                            onTextChange = { onTextsChange(texts.copy(lineSpacingBottom = it)) },
                        )
                    }

        }
    }
}

// ---------- 预览 ----------

@Composable
private fun PreviewCard(
    texts: RuleFieldTexts,
    rule: HighlightRule,
    onTextsChange: (RuleFieldTexts) -> Unit,
    /** 卡片底边在视口内的位置（含滚动偏移），由调用方补上滚距离还原成内容坐标 */
    onBottomInContent: (Float) -> Unit,
) {
    Card(
        modifier = Modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(AppSpacing.lg)) {

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned {
                                onBottomInContent(it.positionInParent().y + it.size.height)
                            },
                    ) {
                        FieldLabel(stringResource(R.string.highlight_rule_preview_label))
                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                        OutlinedTextField(value = texts.sampleText, onValueChange = { onTextsChange(texts.copy(sampleText = it)) }, modifier = Modifier.fillMaxWidth(), singleLine = false, maxLines = 4, placeholder = { Text(text = stringResource(R.string.highlight_rule_preview_tip)) })
                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                        RulePreview(rule = rule)
                    }

        }
    }
}

/** 悬浮预览：原卡滑出视口时贴在滚动区底部，内容与卡片里那份同源 */
@Composable
private fun FloatingPreview(rule: HighlightRule) {

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.md)
            .pointerInput(Unit) { detectTapGestures { } },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(AppSpacing.lg)) {

                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.highlight_rule_preview_floating),
                            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                        )
                        Spacer(modifier = Modifier.height(AppSpacing.xs))
                        RulePreview(rule = rule, minHeight = 56.dp)
                    }

        }
    }
}

/**
 * 预览正文。
 *
 * 纯 Compose 绘制（[HighlightRulePreviewBlock]）：命中字距/行距会改变断行结果，
 * 排版在绘制前按当前可用宽算一次，不再把构建推迟到 `TextView.onMeasure`，
 * 也就没有 `AndroidView` 这一层。
 */
@Composable
private fun RulePreview(rule: HighlightRule, minHeight: Dp = 70.dp) {
    HighlightRulePreviewBlock(rule = rule, minHeight = minHeight)
}

// ---------- 取值换算 ----------

/** 命中字距/行距的文本 → 数值：非法与非有限值一律按 0 处理，并夹到合法区间 */
internal fun spacingValue(text: String): Float = text.toFloatOrNull()
    ?.takeIf { it.isFinite() }
    ?.coerceIn(HighlightRuleStore.MIN_MATCH_SPACING, HighlightRuleStore.MAX_MATCH_SPACING)
    ?: 0f

/** 滑块拖动结果按 0.1px 取整（旧版 SeekBar 1200 格 = 0.1px 一格） */
private fun quantizeSpacing(value: Float): String {
    val rounded = (value * 10f).roundToInt() / 10f
    return rounded.spacingInputText()
}

/** 间距数值的展示格式：整数不带小数点，其余按最少位数输出 */
internal fun Float.spacingInputText(): String {
    val value = takeIf { it.isFinite() }
        ?.coerceIn(HighlightRuleStore.MIN_MATCH_SPACING, HighlightRuleStore.MAX_MATCH_SPACING)
        ?: 0f
    return if (value % 1f == 0f) value.toInt().toString() else value.toString()
}

/** 无单位小数的展示格式：整数不带小数点，否则保留一位 */
internal fun Float.formatNumber(): String = if (this == this.toInt().toFloat()) {
    this.toInt().toString()
} else {
    String.format(Locale.US, "%.1f", this)
}

/** 间距的展示格式：固定两位小数并带 em 单位 */
internal fun formatEm(value: Float): String = String.format(Locale.US, "%.2fem", value)

/** 颜色整型的十六进制文本，与旧版 `String.format("#%08X", this)` 一致 */
internal fun Int.toHexColor(): String = String.format(Locale.US, "#%08X", this)

/** 宽松解析颜色：允许省略 `#`，非法值返回 null */
internal fun parseColorOrNull(value: String): Int? {
    val text = value.trim()
    if (text.isEmpty()) return null
    return runCatching {
        android.graphics.Color.parseColor(if (text.startsWith("#")) text else "#$text")
    }.getOrNull()
}

/** 规则 → 输入框文本，用于首次进入与重建后回填 */
internal fun HighlightRule.toFieldTexts(): RuleFieldTexts = RuleFieldTexts(
    name = name,
    pattern = pattern,
    textColor = textColor?.toHexColor().orEmpty(),
    underlineColor = underlineColor?.toHexColor().orEmpty(),
    underlineWidth = underlineWidth.formatNumber(),
    underlineOffset = underlineOffset.formatNumber(),
    svgPath = underlineSvgPath.orEmpty(),
    // 背景优先显示图片路径，其次颜色值（与旧版 bindData 分支一致）
    bgImage = bgImage ?: bgColor?.toHexColor().orEmpty(),
    scope = scope.orEmpty(),
    excludeScope = excludeScope.orEmpty(),
    sampleText = sampleText.ifBlank { normalizedSampleText() },
    letterSpacingBefore = letterSpacingBefore.spacingInputText(),
    letterSpacingAfter = letterSpacingAfter.spacingInputText(),
    lineSpacingTop = lineSpacingTop.spacingInputText(),
    lineSpacingBottom = lineSpacingBottom.spacingInputText(),
)
