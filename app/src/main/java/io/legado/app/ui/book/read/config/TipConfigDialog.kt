@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.legado.app.ui.book.read.config
import androidx.compose.material3.FilterChip
import io.legado.app.ui.theme.appRadius
import androidx.compose.material3.Surface

import android.content.DialogInterface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jaredrummler.android.colorpicker.ColorPickerDialog
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.constant.EventBus
import io.legado.app.help.book.ChapterTitleSplitter
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.help.config.ReadTipConfig
import io.legado.app.help.config.ReaderInfoTemplate
import io.legado.app.help.config.titleCssSource
import io.legado.app.ui.book.read.ReadBookActivity
import io.legado.app.ui.widget.components.M3RadioGroup
import io.legado.app.ui.widget.components.ScrollArea
import io.legado.app.ui.shwidget.DetailSlider
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.AppSpacing
import androidx.compose.material3.ripple
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.utils.ColorUtils
import io.legado.app.utils.observeEvent
import io.legado.app.utils.postEvent
import kotlin.math.roundToInt
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import io.legado.app.ui.widget.components.M3Input
import androidx.compose.material3.Text
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import io.legado.app.ui.widget.components.M3Dialog
import io.legado.app.ui.widget.components.setupSheetWindow
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import io.legado.app.ui.theme.AppIcons
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton

/** 取值子面板的当前目标；`null` 表示停在主设置页。 */
private enum class TipPicker {
    TitleSplitMode,
    HeaderMode,
    FooterMode,
    TipColor,
    TipDividerColor,
}

/**
 * 文本编辑子面板的一次性参数。`placeholders` 为空时按单行输入渲染，非空时是多行模板编辑器
 * 并附带可一键插入的占位符标签。输入草稿由 Fragment 持有（[TipConfigDialog] 的 editorDraft），
 * 因为确认按钮固定在窗口底部、不在滚动内容里。
 */
private data class TipEditorState(
    val title: String,
    val text: String,
    val hint: String?,
    val placeholders: List<String>,
    val onSave: (String) -> Unit,
    /** 无占位符也要多行时置 true（如标题 CSS 编辑） */
    val multiline: Boolean = false,
    /** 多行编辑器的最大行数，CSS 源码较长时调大 */
    val maxLines: Int = 4,
)

/** 配色行尾部色块尺寸。 */
private val TipSwatchSize = 18.dp

/**
 * 阅读页「信息」配置弹窗。
 *
 * 形态：**M3 原生居中对话框**（[M3Dialog]，基于 BasicAlertDialog），不是贴底抽屉。
 * 与「界面」页互斥串联：界面页点「信息」先关自己再打开本页；本页关闭时由
 * [ReadBookActivity.showReadStyle] 把界面页弹回来，两个窗口从不叠在一起。
 *
 * 面板只读写 [ReadBookConfig] / [ReadTipConfig] 两个单例再 `postEvent`，不持有配置副本：
 * 用 [version] 计数器触发 [readTipValues] 重读，面板开着时别处改了同一批配置也能同步过来。
 * 取色仍由第三方 [ColorPickerDialog] 承担，Fragment 侧只负责 show；结果经宿主 Activity 的
 * `onColorSelected` 落到单例并回发 [EventBus.TIP_COLOR]，这里订阅后 bump [version] 刷新配色摘要。
 *
 * 取值、文本编辑一律以同一窗口内的内联子面板呈现（[picker] / [editor] 状态切换）：
 * Fragment 窗口本身已是弹窗，单一窗口内只铺一层内容，避免另开 Dialog 造成双遮罩。
 *
 * UI 走设置面板 / 分组标题 / 设置行分组卡片，
 * 弹窗内不铺主题卡片背景图；页眉页脚的六个模板位置收进一条可点的位置条，兼作内容预览。
 */
class TipConfigDialog : BaseComposeDialogFragment() {

    companion object {
        const val TIP_COLOR = 7897
        const val TIP_DIVIDER_COLOR = 7898

        /** 次行字号倍数的步进：40 档覆盖 0~2 倍 */
        private const val SUB_SCALE_STEP = 0.05f

        /** 展示用：每档 5%，避免浮点拼接出「0.35000002 倍」 */
        private const val SUB_SCALE_PERCENT = 5
    }

    private val callBack get() = activity as? ReadBookActivity

    /** 值变化后 +1，让面板重读配置（不持副本，见类注释） */
    private var version by mutableIntStateOf(0)

    /** 当前打开的内联取值面板；`null` = 停在主设置页 */
    private var picker by mutableStateOf<TipPicker?>(null)

    /** 当前打开的内联文本编辑面板；`null` = 停在主设置页 */
    private var editor by mutableStateOf<TipEditorState?>(null)

    /** 编辑子面板的输入草稿；确认按钮在窗口底部，草稿不能放在可重组的内容区里 */
    private var editorDraft by mutableStateOf("")

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        // 与 MoreConfigDialog / UnderlineWidthDialog 同口径：驱动 onMenuShow（暂停自动翻页、
        // 隐藏朗读迷你条）。信息页顶掉界面页期间计数不能掉到 0，否则正文会恢复自动翻页
        callBack?.let { it.bottomDialog++ }
        return super.onCreateView(inflater, container, savedInstanceState)
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        val host = callBack ?: return
        host.bottomDialog--
        // 信息页与界面页互斥串联：关掉信息页就把界面页弹回来（点关闭、点遮罩、返回键都走这里）
        if (!host.isFinishing && !host.isDestroyed) {
            host.showReadStyle()
        }
    }

    override fun onStart() {
        super.onStart()
        // M3 原生对话框：窗口退成全屏透明壳，遮罩/圆角/点外部关闭由 BasicAlertDialog 独占
        setupSheetWindow()
        // 导入/恢复的配置可能越界，回落到量程内，避免取模式名时下标越界
        val modes = requireContext().resources.getStringArray(R.array.title_split_modes)
        ReadBookConfig.titleSplitMode = ReadBookConfig.titleSplitMode.coerceIn(modes.indices)
        if (ReadBookConfig.titleMode !in 0..3) {
            ReadBookConfig.titleMode = 0
        }
    }

    override fun observeLiveBus() {
        // 宿主 Activity 处理完取色器回调后回发此事件，刷新两处配色摘要
        observeEvent<String>(EventBus.TIP_COLOR) { version++ }
    }

    @Composable
    override fun ComposeDialogContent() {
        val context = LocalContext.current
        val values = remember(version) { readTipValues() }
        val titleSplitModes = remember(context) {
            context.resources.getStringArray(R.array.title_split_modes).toList()
        }
        val tipColorNames = remember { ReadTipConfig.tipColorNames }
        val tipDividerColorNames = remember { ReadTipConfig.tipDividerColorNames }
        val headerModes = remember(context) { ReadTipConfig.getHeaderModes(context) }
        val footerModes = remember(context) { ReadTipConfig.getFooterModes(context) }
        val placeholders = remember { ReaderInfoTemplate.placeholders }

        val templateTitle = stringResource(R.string.reader_info_template)
        val templateHint = stringResource(R.string.reader_info_template_hint)
        val templateEmpty = stringResource(R.string.tip_template_empty)
        val splitValueTitle = stringResource(R.string.title_split_value)
        val titleCssTitle = stringResource(R.string.title_css)
        val titleCssHint = stringResource(R.string.title_css_hint)
        val titleCssAuto = stringResource(R.string.title_css_auto)
        // 没手写过 CSS 时显示按当前标题设置生成的等价样式：空框会让人以为"没在生效"。
        // 这份文本只在编辑器里当草稿，未改动就保存不会落库（见下方 onSave 的比较）
        val titleCssDraft = values.titleCss.ifEmpty { ReadBookConfig.titleCssSource() }
        val splitValueHintText = stringResource(splitValueHint(values.titleSplitMode))
        val splitEnabled = values.titleSplitMode != ChapterTitleSplitter.MODE_NONE
        val scaleFormat = stringResource(R.string.tip_sub_scale_percent)

        val tipColorLabel = if (values.tipColor == 0) {
            tipColorNames.first()
        } else {
            // intToString 固定补足 6 位：hexString 会丢掉前导零（0x0000FF → "ff"）
            ColorUtils.intToString(values.tipColor)
        }
        val tipDividerColorLabel = when (val c = values.tipDividerColor) {
            -1, 0 -> tipDividerColorNames[c + 1]
            else -> ColorUtils.intToString(c)
        }

        val activePicker = picker
        val activeEditor = editor
        val isSubPanel = activePicker != null || activeEditor != null

        val baseTitle = stringResource(R.string.information)
        val subTitle = when {
            activeEditor != null -> activeEditor.title
            activePicker == TipPicker.TitleSplitMode -> stringResource(R.string.title_split_mode)
            activePicker == TipPicker.HeaderMode -> stringResource(R.string.header)
            activePicker == TipPicker.FooterMode -> stringResource(R.string.footer)
            activePicker == TipPicker.TipColor -> stringResource(R.string.text_color)
            activePicker == TipPicker.TipDividerColor -> stringResource(R.string.tip_divider_color)
            else -> ""
        }
        // 显式标注，避免 if 分支（lambda / null）在 @Composable 函数类型上做类型推断
        val backAction: (() -> Unit)? = if (isSubPanel) {
            {
                picker = null
                editor = null
            }
        } else {
            null
        }
        // 子面板才显示返回箭头；显式标注类型，避免 if（lambda / null）在 @Composable 函数类型上推断歧义
        val backNavIcon: (@Composable () -> Unit)? = if (backAction != null) {
            {
                IconButton(onClick = backAction) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                    )
                }
            }
        } else {
            null
        }

        M3Dialog(
            show = true,
            onDismissRequest = { dismissAllowingStateLoss() },
            title = if (isSubPanel) "$baseTitle · $subTitle" else baseTitle,
            maxHeightFraction = 0.8f,
            fillHeight = true,
            startAction = backNavIcon,
            bottomBar = {
                // 常驻槽位，只在编辑子面板时画按钮；比 if/null 分支更好推断，
                // 也让按钮固定在不随内容滚动的窗口底部
                val ed = activeEditor
                if (ed != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(onClick = { editor = null }) {
                            Text(text = stringResource(R.string.cancel))
                        }
                        Spacer(modifier = Modifier.width(AppSpacing.sm))
                        Button(onClick = {
                            ed.onSave(editorDraft)
                            editor = null
                        }) {
                            Text(text = stringResource(R.string.confirm))
                        }
                    }
                }
            },
        ) {
            val contentModifier = Modifier.fillMaxWidth().weight(1f)
            when {
                activeEditor != null -> TipInlineEditor(
                    state = activeEditor,
                    text = editorDraft,
                    onTextChange = { editorDraft = it },
                    modifier = contentModifier,
                )

                activePicker == TipPicker.TitleSplitMode -> InlineChoicePanel(
                    title = stringResource(R.string.title_split_mode),
                    options = titleSplitModes,
                    selectedIndex = values.titleSplitMode.coerceIn(titleSplitModes.indices),
                    modifier = contentModifier,
                    onSelect = { i ->
                        picker = null
                        ReadBookConfig.titleSplitMode = i
                        postEvent(EventBus.UP_CONFIG, arrayListOf(5))
                        version++
                    },
                )

                activePicker == TipPicker.HeaderMode -> {
                    val keys = headerModes.keys.toList()
                    InlineChoicePanel(
                        title = stringResource(R.string.header),
                        options = headerModes.values.toList(),
                        selectedIndex = keys.indexOf(values.headerMode).coerceAtLeast(0),
                        modifier = contentModifier,
                        onSelect = { i ->
                            picker = null
                            ReadTipConfig.headerMode = keys[i]
                            postEvent(EventBus.UP_CONFIG, arrayListOf(2))
                            version++
                        },
                    )
                }

                activePicker == TipPicker.FooterMode -> {
                    val keys = footerModes.keys.toList()
                    InlineChoicePanel(
                        title = stringResource(R.string.footer),
                        options = footerModes.values.toList(),
                        selectedIndex = keys.indexOf(values.footerMode).coerceAtLeast(0),
                        modifier = contentModifier,
                        onSelect = { i ->
                            picker = null
                            ReadTipConfig.footerMode = keys[i]
                            postEvent(EventBus.UP_CONFIG, arrayListOf(2))
                            version++
                        },
                    )
                }

                activePicker == TipPicker.TipColor -> InlineChoicePanel(
                    title = stringResource(R.string.text_color),
                    options = tipColorNames,
                    selectedIndex = if (values.tipColor == 0) 0 else 1,
                    modifier = contentModifier,
                    onSelect = { i ->
                        picker = null
                        when (i) {
                            0 -> {
                                ReadTipConfig.tipColor = 0
                                postEvent(EventBus.UP_CONFIG, arrayListOf(2))
                                version++
                            }

                            1 -> showTipColorPicker(TIP_COLOR)
                        }
                    },
                )

                activePicker == TipPicker.TipDividerColor -> InlineChoicePanel(
                    title = stringResource(R.string.tip_divider_color),
                    options = tipDividerColorNames,
                    selectedIndex = when (val c = values.tipDividerColor) {
                        -1 -> 0
                        0 -> 1
                        else -> if (c > 0) 2 else 0
                    },
                    modifier = contentModifier,
                    onSelect = { i ->
                        picker = null
                        when (i) {
                            0, 1 -> {
                                ReadTipConfig.tipDividerColor = i - 1
                                postEvent(EventBus.UP_CONFIG, arrayListOf(2))
                                version++
                            }

                            2 -> showTipColorPicker(TIP_DIVIDER_COLOR)
                        }
                    },
                )

                else -> ScrollArea(
                    modifier = contentModifier,
                    contentPadding = PaddingValues(
                        horizontal = AppSpacing.lg,
                        vertical = AppSpacing.sm,
                    ),
                ) {
                    // ① 正文标题：对齐方式 + 尺寸 + 标题拆分
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Column {
                            Text(
                                text = stringResource(R.string.body_title),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Medium,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = AppSpacing.lg,
                                        top = AppSpacing.sm,
                                        end = AppSpacing.lg,
                                        bottom = AppSpacing.xxs,
                                    ),
                            )
                            Box(
                                modifier = Modifier.padding(
                                    horizontal = AppSpacing.lg,
                                    vertical = AppSpacing.sm,
                                ),
                            ) {
                                PrimaryScrollableTabRow(
                                    selectedTabIndex = values.titleMode,
                                    edgePadding = 0.dp,
                                ) {
                                    listOf(
                                        stringResource(R.string.title_left),
                                        stringResource(R.string.title_center),
                                        stringResource(R.string.title_hide),
                                        stringResource(R.string.title_right),
                                    ).forEachIndexed { index, label ->
                                        Tab(
                                            selected = index == values.titleMode,
                                            onClick = {
                                                ReadBookConfig.titleMode = index
                                                postEvent(EventBus.UP_CONFIG, arrayListOf(5))
                                                version++
                                            },
                                            text = { Text(text = label, maxLines = 1) },
                                        )
                                    }
                                }
                            }
                            TipSliderRow(
                                showDivider = false,
                                title = stringResource(R.string.title_font_size),
                                value = values.titleSize.coerceIn(0, 20),
                                valueRange = 0..20,
                                valueFormat = { it.toString() },
                                onValueChange = {
                                    ReadBookConfig.titleSize = it
                                    postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
                                    version++
                                },
                            )
                            TipSliderRow(
                                showDivider = false,
                                title = stringResource(R.string.title_margin_top),
                                value = values.titleTop.coerceIn(0, 100),
                                valueRange = 0..100,
                                valueFormat = { it.toString() },
                                onValueChange = {
                                    ReadBookConfig.titleTopSpacing = it
                                    postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
                                    version++
                                },
                            )
                            TipSliderRow(
                                showDivider = false,
                                title = stringResource(R.string.title_margin_bottom),
                                value = values.titleBottom.coerceIn(0, 100),
                                valueRange = 0..100,
                                valueFormat = { it.toString() },
                                onValueChange = {
                                    ReadBookConfig.titleBottomSpacing = it
                                    postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
                                    version++
                                },
                            )
                            ListItem(
                                headlineContent = {
                                    Text(
                                        text = stringResource(R.string.title_split_mode),
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                supportingContent = (titleSplitModes.getOrElse(values.titleSplitMode) { "" })?.takeIf { it.isNotBlank() }?.let { sub ->
                                    {
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            ),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                },
                                trailingContent = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Outlined.ChevronRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(AppIcons.sm),
                                        )
                                    }
                                },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(
                                    interactionSource = null,
                                    indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                                    enabled = true,
                                    onClick = { picker = TipPicker.TitleSplitMode },
                                ),
                            )
                            if (splitEnabled) {
                                ListItem(
                                    headlineContent = {
                                        Text(
                                            text = stringResource(R.string.title_split_value),
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                color = MaterialTheme.colorScheme.onSurface,
                                                fontWeight = FontWeight.Medium,
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    supportingContent = (values.titleSplitValue.ifEmpty { splitValueHintText })?.takeIf { it.isNotBlank() }?.let { sub ->
                                        {
                                            Text(
                                                text = sub,
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                ),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    },
                                    trailingContent = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Outlined.ChevronRight,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(AppIcons.sm),
                                            )
                                        }
                                    },
                                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                    modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(
                                        interactionSource = null,
                                        indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                                        enabled = true,
                                        onClick = {
                                            openEditor(
                                                TipEditorState(
                                                    title = splitValueTitle,
                                                    text = values.titleSplitValue,
                                                    hint = splitValueHintText,
                                                    placeholders = emptyList(),
                                                    onSave = {
                                                        ReadBookConfig.titleSplitValue = it
                                                        postEvent(EventBus.UP_CONFIG, arrayListOf(5))
                                                        version++
                                                    },
                                                ),
                                            )
                                        },
                                    ),
                                )
                                TipSliderRow(
                                    title = stringResource(R.string.title_sub_font_size),
                                    value = (values.titleSubScale / SUB_SCALE_STEP)
                                        .roundToInt().coerceIn(0, 40),
                                    valueRange = 0..40,
                                    valueFormat = { scaleFormat.format(it * SUB_SCALE_PERCENT) },
                                    onValueChange = {
                                        // 0.05 的倍数在 Float 里除不尽，取两位小数落库，避免精度漂移
                                        ReadBookConfig.titleSubScale =
                                            (it * SUB_SCALE_STEP * 100f).roundToInt() / 100f
                                        postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
                                        version++
                                    },
                                )
                                TipSliderRow(
                                    title = stringResource(R.string.title_line_spacing),
                                    value = values.titleLineSpacing.coerceIn(0, 20),
                                    valueRange = 0..20,
                                    valueFormat = { it.toString() },
                                    showDivider = false,
                                    onValueChange = {
                                        ReadBookConfig.titleLineSpacingExtra = it
                                        postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
                                        version++
                                    },
                                )
                            }
                            // 标题 CSS 子集：整体 / 章节序号 / 章名 三桶，各自可设常规样式、背景边框与边距；
                            // 序号与章名对应正文标题的分段结果（首段是序号、其余是章名），未写的项回落到整体
                            ListItem(
                                headlineContent = {
                                    Text(
                                        text = titleCssTitle,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                supportingContent = (values.titleCss.ifEmpty { titleCssAuto })?.takeIf { it.isNotBlank() }?.let { sub ->
                                    {
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            ),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                },
                                trailingContent = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Outlined.ChevronRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(AppIcons.sm),
                                        )
                                    }
                                },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(
                                    interactionSource = null,
                                    indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                                    enabled = true,
                                    onClick = {
                                        openEditor(
                                            TipEditorState(
                                                title = titleCssTitle,
                                                text = titleCssDraft,
                                                hint = titleCssHint,
                                                placeholders = emptyList(),
                                                multiline = true,
                                                maxLines = 12,
                                                onSave = { css ->
                                                    // 只看了眼投影就保存：保持「不用 CSS」，否则字号/颜色等滑块
                                                    // 会被这段固定值顶掉，改滑块看不到变化
                                                    if (css != titleCssDraft || values.titleCss.isNotEmpty()) {
                                                        ReadBookConfig.titleCss = css
                                                    }
                                                    postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
                                                    version++
                                                },
                                            ),
                                        )
                                    },
                                ),
                            )
                        }
                    }

                    Spacer(Modifier.height(AppSpacing.md))

                    // ② 页眉：六个模板行收成一条位置条（左/中/右既是预览也是编辑入口）
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Column {
                            Text(
                                text = stringResource(R.string.header),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Medium,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = AppSpacing.lg,
                                        top = AppSpacing.sm,
                                        end = AppSpacing.lg,
                                        bottom = AppSpacing.xxs,
                                    ),
                            )
                            TipPositionStrip(
                                labels = listOf(
                                    stringResource(R.string.left),
                                    stringResource(R.string.middle),
                                    stringResource(R.string.right),
                                ),
                                texts = listOf(
                                    values.headerLeft,
                                    values.headerMiddle,
                                    values.headerRight,
                                ),
                                emptyText = templateEmpty,
                                onSelect = { index ->
                                    val current = when (index) {
                                        0 -> values.headerLeft
                                        1 -> values.headerMiddle
                                        else -> values.headerRight
                                    }
                                    openEditor(
                                        templateEditor(
                                            templateTitle,
                                            templateHint,
                                            placeholders,
                                            current,
                                            templateSetter(isHeader = true, index = index),
                                        ),
                                    )
                                },
                            )
                            HorizontalDivider(modifier = Modifier.padding(start = AppSpacing.lg))
                            ListItem(
                                headlineContent = {
                                    Text(
                                        text = stringResource(R.string.show_hide),
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                supportingContent = (headerModes[values.headerMode].orEmpty())?.takeIf { it.isNotBlank() }?.let { sub ->
                                    {
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            ),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                },
                                trailingContent = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Outlined.ChevronRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(AppIcons.sm),
                                        )
                                    }
                                },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(
                                    interactionSource = null,
                                    indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                                    enabled = true,
                                    onClick = { picker = TipPicker.HeaderMode },
                                ),
                            )
                            TipSliderRow(
                                title = stringResource(R.string.header_font_size),
                                value = values.headerFontSize.coerceIn(8, 24),
                                valueRange = 8..24,
                                valueFormat = { it.toString() },
                                showDivider = false,
                                onValueChange = {
                                    ReadTipConfig.headerFontSize = it
                                    postEvent(EventBus.UP_CONFIG, arrayListOf(2))
                                    version++
                                },
                            )
                        }
                    }

                    Spacer(Modifier.height(AppSpacing.md))

                    // ③ 页脚
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Column {
                            Text(
                                text = stringResource(R.string.footer),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Medium,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = AppSpacing.lg,
                                        top = AppSpacing.sm,
                                        end = AppSpacing.lg,
                                        bottom = AppSpacing.xxs,
                                    ),
                            )
                            TipPositionStrip(
                                labels = listOf(
                                    stringResource(R.string.left),
                                    stringResource(R.string.middle),
                                    stringResource(R.string.right),
                                ),
                                texts = listOf(
                                    values.footerLeft,
                                    values.footerMiddle,
                                    values.footerRight,
                                ),
                                emptyText = templateEmpty,
                                onSelect = { index ->
                                    val current = when (index) {
                                        0 -> values.footerLeft
                                        1 -> values.footerMiddle
                                        else -> values.footerRight
                                    }
                                    openEditor(
                                        templateEditor(
                                            templateTitle,
                                            templateHint,
                                            placeholders,
                                            current,
                                            templateSetter(isHeader = false, index = index),
                                        ),
                                    )
                                },
                            )
                            HorizontalDivider(modifier = Modifier.padding(start = AppSpacing.lg))
                            ListItem(
                                headlineContent = {
                                    Text(
                                        text = stringResource(R.string.show_hide),
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                supportingContent = (footerModes[values.footerMode].orEmpty())?.takeIf { it.isNotBlank() }?.let { sub ->
                                    {
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            ),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                },
                                trailingContent = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Outlined.ChevronRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(AppIcons.sm),
                                        )
                                    }
                                },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(
                                    interactionSource = null,
                                    indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                                    enabled = true,
                                    onClick = { picker = TipPicker.FooterMode },
                                ),
                            )
                            TipSliderRow(
                                title = stringResource(R.string.footer_font_size),
                                value = values.footerFontSize.coerceIn(8, 24),
                                valueRange = 8..24,
                                valueFormat = { it.toString() },
                                showDivider = false,
                                onValueChange = {
                                    ReadTipConfig.footerFontSize = it
                                    postEvent(EventBus.UP_CONFIG, arrayListOf(2))
                                    version++
                                },
                            )
                        }
                    }

                    Spacer(Modifier.height(AppSpacing.md))

                    // ④ 页眉页脚配色：尾部色块让十六进制摘要有直观参照
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Column {
                            Text(
                                text = stringResource(R.string.header_footer),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Medium,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = AppSpacing.lg,
                                        top = AppSpacing.sm,
                                        end = AppSpacing.lg,
                                        bottom = AppSpacing.xxs,
                                    ),
                            )
                            ListItem(
                                headlineContent = {
                                    Text(
                                        text = stringResource(R.string.text_color),
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                supportingContent = (tipColorLabel)?.takeIf { it.isNotBlank() }?.let { sub ->
                                    {
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            ),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                },
                                trailingContent = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        TipColorSwatch(
                                            color = if (values.tipColor == 0) {
                                                null
                                            } else {
                                                userColor(values.tipColor)
                                            },
                                        )

                                        Spacer(modifier = Modifier.width(AppSpacing.sm))
                                        Icon(
                                            imageVector = Icons.Outlined.ChevronRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(AppIcons.sm),
                                        )
                                    }
                                },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(
                                    interactionSource = null,
                                    indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                                    enabled = true,
                                    onClick = { picker = TipPicker.TipColor },
                                ),
                            )
                            ListItem(
                                headlineContent = {
                                    Text(
                                        text = stringResource(R.string.tip_divider_color),
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                supportingContent = (tipDividerColorLabel)?.takeIf { it.isNotBlank() }?.let { sub ->
                                    {
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            ),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                },
                                trailingContent = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        TipColorSwatch(
                                            color = if (values.tipDividerColor > 0) {
                                                userColor(values.tipDividerColor)
                                            } else {
                                                null
                                            },
                                        )

                                        Spacer(modifier = Modifier.width(AppSpacing.sm))
                                        Icon(
                                            imageVector = Icons.Outlined.ChevronRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(AppIcons.sm),
                                        )
                                    }
                                },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(
                                    interactionSource = null,
                                    indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                                    enabled = true,
                                    onClick = { picker = TipPicker.TipDividerColor },
                                ),
                            )
                        }
                    }

                    Spacer(Modifier.height(AppSpacing.sm))
                }
            }
        }
    }

    /** 打开编辑子面板，同时把草稿初始化为当前值。 */
    private fun openEditor(state: TipEditorState) {
        editorDraft = state.text
        editor = state
    }

    /** 页眉/页脚六个位置共用的写回目标，按「是否页眉 + 位置索引」选。 */
    private fun templateSetter(isHeader: Boolean, index: Int): (String) -> Unit = if (isHeader) {
        when (index) {
            0 -> { value: String -> ReadTipConfig.tipHeaderLeftTemplate = value }
            1 -> { value: String -> ReadTipConfig.tipHeaderMiddleTemplate = value }
            else -> { value: String -> ReadTipConfig.tipHeaderRightTemplate = value }
        }
    } else {
        when (index) {
            0 -> { value: String -> ReadTipConfig.tipFooterLeftTemplate = value }
            1 -> { value: String -> ReadTipConfig.tipFooterMiddleTemplate = value }
            else -> { value: String -> ReadTipConfig.tipFooterRightTemplate = value }
        }
    }

    /** 六个位置共用的模板编辑参数：改完写回单例并重排正文。 */
    private fun templateEditor(
        title: String,
        hint: String,
        placeholders: List<String>,
        text: String,
        save: (String) -> Unit,
    ) = TipEditorState(
        title = title,
        text = text,
        hint = hint,
        placeholders = placeholders,
        onSave = {
            save(it)
            postEvent(EventBus.UP_CONFIG, arrayListOf(2, 6))
            version++
        },
    )

    /** 一次性读出面板要展示的所有配置值；配合 [version] 重建快照。 */
    private fun readTipValues(): TipValues = TipValues(
        titleMode = ReadBookConfig.titleMode,
        titleSize = ReadBookConfig.titleSize,
        titleTop = ReadBookConfig.titleTopSpacing,
        titleBottom = ReadBookConfig.titleBottomSpacing,
        titleCss = ReadBookConfig.titleCss,
        titleSubScale = ReadBookConfig.titleSubScale,
        titleLineSpacing = ReadBookConfig.titleLineSpacingExtra,
        titleSplitMode = ReadBookConfig.titleSplitMode,
        titleSplitValue = ReadBookConfig.titleSplitValue,
        headerMode = ReadTipConfig.headerMode,
        footerMode = ReadTipConfig.footerMode,
        headerFontSize = ReadTipConfig.headerFontSize,
        footerFontSize = ReadTipConfig.footerFontSize,
        headerLeft = ReadTipConfig.effectiveTemplate(
            ReadTipConfig.tipHeaderLeftTemplate,
            ReadTipConfig.tipHeaderLeft,
        ),
        headerMiddle = ReadTipConfig.effectiveTemplate(
            ReadTipConfig.tipHeaderMiddleTemplate,
            ReadTipConfig.tipHeaderMiddle,
        ),
        headerRight = ReadTipConfig.effectiveTemplate(
            ReadTipConfig.tipHeaderRightTemplate,
            ReadTipConfig.tipHeaderRight,
        ),
        footerLeft = ReadTipConfig.effectiveTemplate(
            ReadTipConfig.tipFooterLeftTemplate,
            ReadTipConfig.tipFooterLeft,
        ),
        footerMiddle = ReadTipConfig.effectiveTemplate(
            ReadTipConfig.tipFooterMiddleTemplate,
            ReadTipConfig.tipFooterMiddle,
        ),
        footerRight = ReadTipConfig.effectiveTemplate(
            ReadTipConfig.tipFooterRightTemplate,
            ReadTipConfig.tipFooterRight,
        ),
        tipColor = ReadTipConfig.tipColor,
        tipDividerColor = ReadTipConfig.tipDividerColor,
    )

    /** 未填分段依据时，按当前模式给出该填什么的提示。 */
    private fun splitValueHint(mode: Int) = when (mode) {
        ChapterTitleSplitter.MODE_POSITION -> R.string.title_split_hint_position
        ChapterTitleSplitter.MODE_MARK -> R.string.title_split_hint_mark
        ChapterTitleSplitter.MODE_REGEX -> R.string.title_split_hint_regex
        else -> R.string.title_split_hint_position
    }

    /** 取色器交给宿主 Activity 的 `onColorSelected` 处理，这里只负责按 dialogId 拉起。 */
    private fun showTipColorPicker(dialogId: Int) {
        ColorPickerDialog.newBuilder()
            .setShowAlphaSlider(false)
            .setDialogType(ColorPickerDialog.TYPE_CUSTOM)
            .setDialogId(dialogId)
            .show(requireActivity())
    }
}

/** 面板展示用的不可变配置快照，只在 `version` 变化时重建。 */
private data class TipValues(
    val titleMode: Int,
    val titleSize: Int,
    val titleTop: Int,
    val titleBottom: Int,
    val titleCss: String,
    val titleSubScale: Float,
    val titleLineSpacing: Int,
    val titleSplitMode: Int,
    val titleSplitValue: String,
    val headerMode: Int,
    val footerMode: Int,
    val headerFontSize: Int,
    val footerFontSize: Int,
    val headerLeft: String,
    val headerMiddle: String,
    val headerRight: String,
    val footerLeft: String,
    val footerMiddle: String,
    val footerRight: String,
    val tipColor: Int,
    val tipDividerColor: Int,
)

/** 用户自定义色是运行时 RGB 值，不是主题硬编码；补满不透明 alpha 后交给 Compose。 */
private fun userColor(rgb: Int): Color = Color(rgb).copy(alpha = 1f)

/**
 * 滑块行：包一层统一行高与左右内边距，让它和设置行在同一张分组卡里
 * 左对齐、等高，并补上同样缩进的分隔线（[DetailSlider] 自身不带分隔线）。
 */
@Composable
private fun TipSliderRow(
    title: String,
    value: Int,
    valueRange: IntRange,
    valueFormat: (Int) -> String,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    showDivider: Boolean = true,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        DetailSlider(
            title = title,
            value = value,
            valueRange = valueRange,
            valueFormat = valueFormat,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = AppDimens.settingsRowHeight)
                .padding(horizontal = AppSpacing.lg),
        )
        if (showDivider) {
            HorizontalDivider(modifier = Modifier.padding(start = AppSpacing.lg))
        }
    }
}

/**
 * 页眉/页脚的三个模板位置：左 / 中 / 右并排，既是当前模板的预览，也是各自的编辑入口。
 * 取代原来六行同标签的设置行，扫视时能直接看出哪一位配了什么。
 */
@Composable
private fun TipPositionStrip(
    labels: List<String>,
    texts: List<String>,
    emptyText: String,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
        texts.forEachIndexed { index, text ->
            TipPositionCell(
                label = labels[index],
                text = text,
                emptyText = emptyText,
                onClick = { onSelect(index) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun TipPositionCell(
    label: String,
    text: String,
    emptyText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(appRadius())
    Column(
        modifier = modifier
            .heightIn(min = AppDimens.settingsRowHeight + AppSpacing.md)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = onClick,
            )
            .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.md),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = LocalAppFonts.current.body,
            ),
        )
        Spacer(Modifier.height(AppSpacing.xxs))
        Text(
            text = text.ifBlank { emptyText },
            style = MaterialTheme.typography.bodySmall.copy(
                color = if (text.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                fontFamily = LocalAppFonts.current.mono,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 配色行尾部色块；`null` 表示「跟随正文 / 默认」，只画描边的空块而不编造一个颜色。 */
@Composable
private fun TipColorSwatch(color: Color?, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(AppSpacing.xs)
    Box(
        modifier = modifier
            .size(TipSwatchSize)
            .clip(shape)
            .background(color ?: MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
    )
}

/**
 * 内联取值子面板：单选项铺在同一窗口的内容区，点选即生效并收起。
 * [modifier] 由外层 `ColumnScope` 传入并已带 `weight(1f)`。
 */
@Composable
private fun InlineChoicePanel(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit,
) {
    ScrollArea(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(
            horizontal = AppSpacing.lg,
            vertical = AppSpacing.sm,
        ),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = MaterialTheme.shapes.medium,
        ) {
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = AppSpacing.lg,
                            top = AppSpacing.sm,
                            end = AppSpacing.lg,
                            bottom = AppSpacing.xxs,
                        ),
                )
                M3RadioGroup(
                    options = options,
                    selectedIndex = selectedIndex,
                    onSelect = onSelect,
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(
                        horizontal = AppSpacing.lg,
                        vertical = AppSpacing.sm,
                    ),
                )
            }
        }
    }
}

/**
 * 内联文本编辑子面板：单行输入或带占位符的多行模板编辑器。
 * 取消/确认由对话框底部的 [M3Dialog] bottomBar 承载，滚动时始终可见；
 * 草稿由 Fragment 持有，见 [TipConfigDialog] 的 editorDraft。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TipInlineEditor(
    state: TipEditorState,
    text: String,
    onTextChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    ScrollArea(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(
            horizontal = AppSpacing.lg,
            vertical = AppSpacing.sm,
        ),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = MaterialTheme.shapes.medium,
        ) {
            Column {
                Text(
                    text = state.title,
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = AppSpacing.lg,
                            top = AppSpacing.sm,
                            end = AppSpacing.lg,
                            bottom = AppSpacing.xxs,
                        ),
                )
                Box(
                    modifier = Modifier.padding(
                        horizontal = AppSpacing.lg,
                        vertical = AppSpacing.sm,
                    ),
                ) {
                    if (state.placeholders.isEmpty() && !state.multiline) {
                        M3Input(value = text, onValueChange = onTextChange, modifier = Modifier.fillMaxWidth(), singleLine = true, placeholder = state.hint.orEmpty())
                    } else {
                        OutlinedTextField(value = text, onValueChange = onTextChange, modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = state.maxLines, placeholder = { Text(text = state.hint.orEmpty()) })
                    }
                }
                if (state.placeholders.isNotEmpty()) {
                    FlowRow(
                        modifier = Modifier.padding(
                            horizontal = AppSpacing.lg,
                            vertical = AppSpacing.sm,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    ) {
                        state.placeholders.forEach { placeholder ->
                            FilterChip(
                                selected = false,
                                onClick = { onTextChange(text + placeholder) },
                                border = null,
                                label = { Text(text = placeholder, style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(AppSpacing.sm))
            }
        }
    }
}
