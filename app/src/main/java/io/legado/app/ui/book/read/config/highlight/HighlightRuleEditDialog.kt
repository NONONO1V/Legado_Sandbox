package io.legado.app.ui.book.read.config.highlight

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text

import android.os.Bundle
import android.view.WindowManager
import androidx.annotation.ColorInt
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.viewModels
import com.jaredrummler.android.colorpicker.ColorPickerDialog
import com.jaredrummler.android.colorpicker.ColorPickerDialogListener
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.constant.EventBus
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.font.FontSelectDialog
import io.legado.app.ui.widget.components.M3ChoiceDialog
import io.legado.app.ui.widget.components.ScrollArea
import io.legado.app.ui.widget.components.setupSheetWindow
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.utils.RealPathUtil
import io.legado.app.utils.observeEvent
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.toastOnUi
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.foundation.clickable
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.ripple
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import io.legado.app.ui.theme.appRadius

/**
 * 高亮规则单条编辑弹窗。
 *
 * 旧版是 `BaseDialogFragment(R.layout.dialog_highlight_rule_edit)` + 1056 行 XML +
 * 一堆窗口魔改（手动改 window 高度与 y、`ViewTreeObserver` 三件套、`requestRectangleOnScreen`
 * 把焦点输入框顶回可视区、`offsetDescendantRectToMyCoords` 算悬浮预览）。
 * 本版换成 [BaseComposeDialogFragment] + [HighlightRuleEditPanel]：
 *
 * - 窗口是全屏透明壳（[setupSheetWindow]），贴底/圆角/遮罩/下拉手势交给 M3 原生
 *   `ModalBottomSheet`，墨水屏灰阶仍由基类挂在窗口 content 上；
 * - 表单五张卡片由面板声明式铺开，下拉从 `Spinner` 换成下拉选择框；
 * - 悬浮预览的显隐改成「预览卡在滚动内容里的固定偏移 − 已滚距离 > 视口高度」，
 *   滚动量直接读 `ScrollState`，不再做 View 坐标换算，也不必再手动上移窗口躲键盘
 *   （窗口已按 `SOFT_INPUT_ADJUST_RESIZE` 随键盘收缩）。
 *
 * **状态分层**：输入框文本存 [texts]（允许 `0.`、`#F` 这类中间态），解析归一化后的值
 * 存 [rule]；两者每次文本变动一起更新，解析逻辑只在 [applyTexts] 一处。
 * [HighlightRuleEditViewModel] 仍是真源——每次改动都回写它，进程重建后据此恢复。
 *
 * **回调契约变更**：旧版把 `onSave` 作为构造参数 lambda，Fragment 被系统重建后 lambda
 * 必然丢失，保存会静默失效。本版改成 [Callback] 接口，从 parentFragment 链 / Activity
 * 解析。构造参数（源规则、默认分组、默认作用范围）保留——重建后由 ViewModel 兜底，
 * 不会退回空规则。
 */
class HighlightRuleEditDialog @JvmOverloads constructor(
    private val sourceRule: HighlightRule? = null,
    private val defaultGroup: String? = null,
    private val defaultScope: String? = null,
) : BaseComposeDialogFragment(),
    ColorPickerDialogListener,
    FontSelectDialog.CallBack {

    /** 保存回调。宿主（[HighlightRuleConfigDialog]）实现，重建后仍能取到 */
    interface Callback {
        fun onHighlightRuleSaved(rule: HighlightRule)
    }

    init {
        // 新增/编辑决定标题文案。构造参数在系统重建后是默认值（null），必须落到 arguments
        // 才不会把「编辑规则」显示成「添加规则」；重建时系统会用保存的 Bundle 覆盖这里
        if (arguments == null) {
            arguments = Bundle().apply { putBoolean(ARG_IS_NEW, sourceRule == null) }
        }
    }

    private val viewModel: HighlightRuleEditViewModel by viewModels()

    private var rule by mutableStateOf(HighlightRule())
    private var isRegexMode by mutableStateOf(false)
    private var texts by mutableStateOf(RuleFieldTexts())

    /** 配色变更计数：主题换色后要重取 token，`key()` 重建面板即完成 */
    private var themeVersion by mutableIntStateOf(0)

    private var pendingDialog by mutableStateOf<PendingDialog?>(null)

    private val callback: Callback?
        get() = (parentFragment as? Callback) ?: (activity as? Callback)

    private val selectImageResult = registerForActivityResult(HandleFileContract()) { result ->
        result.uri?.let { uri ->
            val rawPath = RealPathUtil.getPath(requireContext(), uri) ?: uri.toString()
            // 外部图片先迁到应用内部目录，规则里只存内路径；迁移失败退回原始地址
            val savedPath = HighlightRuleBackgroundManager.copyToInternal(requireContext(), rawPath)
                ?: rawPath
            // 选图即清掉背景色：两者只能有一个生效（旧版同款）
            updateTexts { it.copy(bgImage = savedPath) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        viewModel.initialize(sourceRule, defaultGroup, defaultScope)
        rule = viewModel.editingRule
        isRegexMode = viewModel.isRegexMode
        texts = rule.toFieldTexts()
    }

    override fun onStart() {
        super.onStart()
        // 表单里有十几个输入框，键盘弹出时窗口必须跟着缩短，否则底部字段落到键盘后面
        dialog?.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        // M3 原生抽屉：窗口退成全屏透明壳，遮罩/圆角/下拉手势由 ModalBottomSheet 独占
        setupSheetWindow()
    }

    override fun observeLiveBus() {
        // 换配色只会改 token，预览与色块跟着重组即可
        observeEvent<ArrayList<Int>>(EventBus.UP_CONFIG) {
            if (it.contains(1) || it.contains(2)) {
                themeVersion++
            }
        }
    }

    @Composable
    override fun ComposeDialogContent() {
        key(themeVersion) {
            HighlightRuleEditPanel(
                texts = texts,
                rule = rule,
                isRegexMode = isRegexMode,
                isNewRule = arguments?.getBoolean(ARG_IS_NEW) ?: (sourceRule == null),
                groups = viewModel.groupItems,
                onTextsChange = { next ->
                    texts = next
                    applyTexts()
                },
                onRuleChange = { next -> updateRule { next } },
                onToggleRegex = {
                    isRegexMode = !isRegexMode
                    viewModel.isRegexMode = isRegexMode
                    updateRule { it.copy(isRegex = isRegexMode) }
                },
                onSave = ::saveRule,
                onDismiss = { dismissAllowingStateLoss() },
                onPickColor = ::showColorPicker,
                onPickFont = { showFontSelect() },
                onPickBgImage = { showBgImagePicker() },
                onOpenNineSlice = { pendingDialog = PendingDialog.NineSlice },
                onPickLayoutScope = { pendingDialog = PendingDialog.LayoutScope },
            )
            PendingDialogLayer()
        }
    }

    // ---------- 状态 ----------

    /** 文本变了：先落文本态，再把整份文本重新解析成规则值 */
    private fun updateTexts(transform: (RuleFieldTexts) -> RuleFieldTexts) {
        texts = transform(texts)
        applyTexts()
    }

    private fun updateRule(transform: (HighlightRule) -> HighlightRule) {
        val next = transform(rule)
        rule = next
        viewModel.editingRule = next
    }

    /**
     * 文本 → 规则值。容错口径与旧版各 `doAfterTextChanged` 一致：
     * 数值解析失败退回各自的默认值并夹在合法区间，颜色解析失败视为「未设置」，
     * 背景输入按「能解析成颜色就是颜色，否则当路径」分派。
     */
    private fun applyTexts() {
        val current = texts
        updateRule {
            it.copy(
                name = current.name,
                pattern = current.pattern,
                textColor = parseColorOrNull(current.textColor),
                underlineColor = parseColorOrNull(current.underlineColor),
                underlineWidth = current.underlineWidth.toFloatOrNull()?.coerceIn(0.1f, 10f) ?: 1f,
                underlineOffset = current.underlineOffset.toFloatOrNull()?.coerceIn(0f, 20f) ?: 2f,
                underlineSvgPath = current.svgPath,
                bgColor = parseColorOrNull(current.bgImage),
                bgImage = current.bgImage.takeIf {
                    it.isNotBlank() && parseColorOrNull(it) == null
                },
                scope = current.scope.takeIf { it.isNotBlank() },
                excludeScope = current.excludeScope.takeIf { it.isNotBlank() },
                sampleText = current.sampleText,
                letterSpacingBefore = spacingValue(current.letterSpacingBefore),
                letterSpacingAfter = spacingValue(current.letterSpacingAfter),
                lineSpacingTop = spacingValue(current.lineSpacingTop),
                lineSpacingBottom = spacingValue(current.lineSpacingBottom),
            )
        }
    }

    // ---------- 保存 ----------

    private fun saveRule() {
        val pattern = rule.pattern.trim()
        if (pattern.isBlank()) {
            toastOnUi(R.string.highlight_rule_pattern_required)
            return
        }
        // 正则语法错误面板已实时标红，这里只负责拦下保存
        if (isRegexMode && runCatching { Regex(pattern) }.isFailure) {
            return
        }
        val saved = rule.copy(
            id = rule.id.ifBlank { System.currentTimeMillis().toString() },
            name = rule.name.trim().ifBlank { pattern },
            pattern = pattern,
            isRegex = isRegexMode,
            // SVG 只在「自定义 SVG」档生效，其余档一律清空（旧版保存口径）
            underlineSvgPath = rule.underlineSvgPath.orEmpty()
                .takeIf { rule.underlineMode == 5 }
                .orEmpty(),
            layoutScope = rule.layoutScope?.takeIf { it.isNotBlank() },
        )
        callback?.onHighlightRuleSaved(saved)
        dismissAllowingStateLoss()
    }

    // ---------- 取色 ----------

    private fun showColorPicker(target: HighlightRuleColorTarget, currentColor: Int) {
        val dialog = ColorPickerDialog.newBuilder()
            .setDialogType(ColorPickerDialog.TYPE_CUSTOM)
            .setColor(currentColor)
            .setShowAlphaSlider(false)
            .setAllowPresets(true)
            .setAllowCustom(true)
            .setDialogId(target.ordinal)
            .create()
        dialog.setColorPickerDialogListener(this)
        requireActivity().supportFragmentManager
            .beginTransaction()
            .add(dialog, "color_picker_${target.ordinal}")
            .commitAllowingStateLoss()
    }

    override fun onColorSelected(dialogId: Int, @ColorInt color: Int) {
        when (HighlightRuleColorTarget.entries.getOrNull(dialogId)) {
            HighlightRuleColorTarget.Text -> {
                updateRule { it.copy(textColor = color) }
                texts = texts.copy(textColor = color.toHexColor())
            }

            HighlightRuleColorTarget.Underline -> {
                updateRule { it.copy(underlineColor = color) }
                texts = texts.copy(underlineColor = color.toHexColor())
            }

            HighlightRuleColorTarget.Background -> {
                // 选背景色即清掉背景图，两者互斥
                updateRule { it.copy(bgColor = color, bgImage = null) }
                texts = texts.copy(bgImage = color.toHexColor())
            }

            null -> Unit
        }
    }

    override fun onDialogDismissed(dialogId: Int) = Unit

    // ---------- 字体 ----------

    private fun showFontSelect() {
        showDialogFragment<FontSelectDialog> {
            putBoolean(FontSelectDialog.ARG_FOR_RULE, true)
        }
    }

    override val curFontPath: String
        get() = rule.font.orEmpty()

    override fun selectFont(path: String) {
        updateRule { it.copy(font = path.takeIf { it.isNotBlank() }) }
    }

    // ---------- 背景图 ----------

    private fun showBgImagePicker() {
        val assets = runCatching {
            requireContext().assets.list("bg")?.toList().orEmpty()
        }.getOrDefault(emptyList())
        pendingDialog = PendingDialog.BgImageChooser(assets)
    }

    // ---------- 二级弹窗 ----------

    /** 二级弹窗统一在这里按状态渲染；面板本身已是弹窗窗口，这里再开一层是刻意的 */
    @Composable
    private fun PendingDialogLayer() {
        when (val dialog = pendingDialog) {
            PendingDialog.NineSlice -> NineSliceAdjustDialog(
                rule = rule,
                onDismiss = { pendingDialog = null },
                onConfirm = { next ->
                    updateRule { next }
                    pendingDialog = null
                },
            )

            PendingDialog.LayoutScope -> {
                // 配置列表读一次就够：勾选项与「是否全选」的判断要基于同一份快照
                val layoutNames = ReadBookConfig.configList.map { it.name }
                LayoutScopePickerDialog(
                    allNames = layoutNames,
                    selected = rule.layoutScope
                        ?.split(";")
                        ?.map { it.trim() }
                        ?.filter { it.isNotBlank() }
                        ?.toSet()
                        .orEmpty(),
                    onDismiss = { pendingDialog = null },
                    onConfirm = { picked ->
                        // 全选与空选都归一到 null（「所有排版」），与旧版一致
                        updateRule {
                            it.copy(
                                layoutScope = picked
                                    .takeIf { names -> names.isNotEmpty() && names.size < layoutNames.size }
                                    ?.joinToString(";"),
                            )
                        }
                        pendingDialog = null
                    },
                )
            }

            is PendingDialog.BgImageChooser -> M3ChoiceDialog(
                title = stringResource(R.string.highlight_rule_bg_pick_title),
                options = listOf(stringResource(R.string.highlight_rule_bg_pick_device)) + dialog.assets,
                selectedIndex = -1,
                onSelect = { index ->
                    pendingDialog = null
                    if (index == 0) {
                        selectImageResult.launch {
                            mode = HandleFileContract.IMAGE
                            title = getString(R.string.highlight_rule_bg_pick_title)
                        }
                    } else {
                        dialog.assets.getOrNull(index - 1)?.let { name ->
                            updateTexts { it.copy(bgImage = "assets://bg/$name") }
                        }
                    }
                },
                onDismissRequest = { pendingDialog = null },
            )

            null -> Unit
        }
    }

    private sealed class PendingDialog {
        object NineSlice : PendingDialog()
        object LayoutScope : PendingDialog()
        class BgImageChooser(val assets: List<String>) : PendingDialog()
    }

    private companion object {
        /** 新增/编辑标记，落 arguments 以便系统重建后标题不跑偏 */
        const val ARG_IS_NEW = "isNewRule"
    }
}

/**
 * 排版作用范围多选。
 *
 * 旧版用 `android.app.AlertDialog.setMultiChoiceItems`，勾选态放在一个 `BooleanArray` 里，
 * 确认时才合成 `;` 分隔串。这里保留同一语义：本弹窗内的勾选只是草稿，点确认才写回规则。
 */
@Composable
private fun LayoutScopePickerDialog(
    allNames: List<String>,
    selected: Set<String>,
    onDismiss: () -> Unit,
    onConfirm: (Set<String>) -> Unit,
) {
    var checked by remember { mutableStateOf(selected) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = stringResource(R.string.highlight_rule_layout_scope), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
        },
        text = {
            if (allNames.isEmpty()) {
                ListItem(
                    headlineContent = {
                        Text(
                            text = stringResource(R.string.highlight_rule_layout_scope_all),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Medium,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier,
                )
            } else {
                // 只在这一层滚动：再套一层 verticalScroll 会和 ScrollArea 抢手势
                // scrollbarOutset：面板内边距 16dp，滚动条要顶到面板边缘，否则压在条目行的右端
                ScrollArea(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    scrollbarOutset = AppSpacing.lg,
                ) {
                    allNames.forEach { name ->
                        ListItem(
                            headlineContent = {
                                Text(
                                    text = name,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            leadingContent = {
                                Checkbox(checked = name in checked, onCheckedChange = { isChecked ->
                                    checked = if (isChecked) checked + name else checked - name
                                })
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(
                                interactionSource = null,
                                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                                onClick = {
                                    checked = if (name in checked) checked - name else checked + name
                                }
                            ),
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.cancel))
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(checked) },
            ) {
                Text(text = stringResource(R.string.confirm))
            }
        },
    )
}
