package io.legado.app.ui.book.read.config

import android.content.DialogInterface
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.github.liuyueyi.quick.transfer.constants.TransType
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.constant.EventBus
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.lib.theme.bottomBackground
import io.legado.app.lib.theme.getPrimaryTextColor
import io.legado.app.model.ReadBook
import io.legado.app.ui.book.read.ReadBookActivity
import io.legado.app.ui.book.read.menu.readMenuColorScheme
import io.legado.app.ui.font.FontSelectDialog
import io.legado.app.ui.widget.components.M3ChoiceDialog
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.utils.ChineseUtils
import io.legado.app.utils.ColorUtils
import io.legado.app.utils.postEvent
import io.legado.app.utils.showDialogFragment
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton

/** 顶行的两个取值弹窗：缩进档位、简繁转换 */
private enum class StylePicker { Indent, Chinese }

/** 字重面板的一次性提示：机型不支持精细模式 / 首次开启精细模式的说明 */
private enum class WeightTip { NotSupported, FirstTime }

/**
 * 阅读菜单底栏「界面」面板。
 *
 * 形态与读写分离口径：
 * - **画**在 `ReadStylePanel`（六块）与 `FontWeightSheet`（字重弹窗），本类只做状态与副作用；
 * - **不建 controller**：面板只读写 [ReadBookConfig] / [AppConfig] 两个单例再 `postEvent`，
 *   没有异步取数、没有进程态可跟。用 [version] 计数器触发重读即可——与
 *   `MoreConfigDialog` / `PaddingConfigDialog` 同一写法。（朗读面板要跟 `ALOUD_STATE`
 *   实时变、且会被确认类弹窗顶掉，才必须独立 controller，别照抄那边。）
 * - 组件不持配置副本：`version++` 后由 [readValues] 重新读一遍。这样面板开着时别处改了
 *   同一批配置（共享布局、背景样式、边距）不会与真实值脱节。
 *
 * 与旧 View 版的差异只在形态：`BaseDialogFragment(R.layout…)` + 一堆窗口魔改成
 * `BaseComposeDialogFragment` + 底部面板，圆角/把手/下拉收起/墨水屏灰阶由面板统一给。
 * 生命周期副作用原样保留：`bottomDialog++/--` 与退出时的 `ReadBookConfig.save()`。
 */
class ReadStyleDialog :
    BaseComposeDialogFragment(),
    FontSelectDialog.CallBack {

    private val callBack get() = activity as? ReadBookActivity

    /** 值变化后 +1，让面板重读配置（不持副本，见类注释） */
    private var version by mutableIntStateOf(0)

    /** 缩进 / 简繁取值弹窗；null = 没开 */
    private var picker by mutableStateOf<StylePicker?>(null)

    /** 字重面板展开态 */
    private var showFontWeight by mutableStateOf(false)

    /** 字重面板的一次性提示；null = 没开 */
    private var weightTip by mutableStateOf<WeightTip?>(null)

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        // 0 → 1 会让宿主 onMenuShow()：暂停自动翻页 + 隐藏朗读迷你条
        (activity as? ReadBookActivity)?.let { it.bottomDialog++ }
        return super.onCreateView(inflater, container, savedInstanceState)
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        // 字号、行距这些存在 Config 对象里（内存），不 save 的话退出即丢
        ReadBookConfig.save()
        // 1 → 0 触发 onMenuHide()：恢复自动翻页 + 迷你条回来
        (activity as? ReadBookActivity)?.let { it.bottomDialog-- }
    }

    @Composable
    override fun ComposeDialogContent() {
        val context = LocalContext.current
        // 底色取阅读页底部菜单色，不是主题色——与阅读菜单 / 朗读面板共用 readMenuColorScheme
        val bg = remember(context) { context.bottomBackground }
        val textColor = remember(context, bg) {
            context.getPrimaryTextColor(ColorUtils.isColorLight(bg))
        }
        val menuScheme = readMenuColorScheme(bgColor = bg, textColor = textColor)
        // 基类外层固定 LegadoTheme{} 用主题色，这里再包一层把色板换成阅读页配色，
        // 面板、子弹层、缩略图文字都跟着变
        LegadoTheme(colorScheme = menuScheme) {
            ReadStylePanel(
                values = remember(version) { readValues() },
                // 版本变化时取一份快照：configList 是可变 ArrayList，直接传引用时
                // 「+」新增的项不会触发 LazyRow 重排
                configs = remember(version) { ReadBookConfig.configList.toList() },
                onDismiss = { dismiss() },
                onFontWeightClick = { showFontWeight = true },
                onFontClick = { showDialogFragment<FontSelectDialog>() },
                onIndentClick = { picker = StylePicker.Indent },
                onChineseClick = { picker = StylePicker.Chinese },
                onPaddingClick = ::openPaddingConfig,
                onTipClick = ::openTipConfig,
                onTextSizeCommit = ::applyTextSize,
                onLetterSpacingCommit = ::applyLetterSpacing,
                onLineSpacingCommit = ::applyLineSpacing,
                onParagraphSpacingCommit = ::applyParagraphSpacing,
                onPageAnimSelect = ::applyPageAnim,
                onShareLayoutChange = ::applyShareLayout,
                onStyleClick = ::selectStyle,
                onStyleLongClick = ::openStyleEditor,
                onAddStyle = ::addStyle,
            )
            StylePickers(
                current = picker,
                onPick = ::onPickerPicked,
                onDismiss = { picker = null },
            )
            if (showFontWeight) {
                FontWeightSheet(
                    fineMode = AppConfig.textBoldMode == 1,
                    // 粗略模式存 0/1/2，精细模式存 100~900，同一个字段两种量纲
                    coarseValue = ReadBookConfig.textBold.coerceIn(0, 2),
                    textWeight = ReadBookConfig.textBold.coerceIn(100, 900),
                    titleWeight = ReadBookConfig.titleBold.takeIf { it in 100..900 } ?: 700,
                    onToggleMode = ::toggleFontWeightMode,
                    onCoarseChange = ::applyCoarseWeight,
                    onFineChange = ::applyFineWeight,
                    onDismiss = { showFontWeight = false },
                )
            }
            weightTip?.let { tip ->
                WeightTipDialog(
                    tip = tip,
                    onDismiss = { weightTip = null },
                    onConfirm = {
                        weightTip = null
                        // 首次开启：记住已提示过，再切模式。不支持机型只提示、不切
                        if (tip == WeightTip.FirstTime) {
                            AppConfig.textBoldFineTipShown = true
                            switchToFineWeight()
                        }
                    },
                )
            }
        }
    }

    /** 面板要展示的配置快照；只在 [version] 变化时重建 */
    private fun readValues(): ReadStyleValues = ReadStyleValues(
        textSize = ReadBookConfig.textSize,
        letterSpacing = ReadBookConfig.letterSpacing,
        lineSpacingExtra = ReadBookConfig.lineSpacingExtra,
        paragraphSpacing = ReadBookConfig.paragraphSpacing,
        // 书籍单独设置过翻页动画时以书籍为准，墨水屏还有独立槽位，一律走访问器
        pageAnim = ReadBook.pageAnim(),
        shareLayout = ReadBookConfig.shareLayout,
        styleSelect = ReadBookConfig.styleSelect,
        textBold = ReadBookConfig.textBold,
        chineseType = AppConfig.chineseConverterType,
        boldFineMode = AppConfig.textBoldMode == 1,
    )

    // ---------- 排版：四条滑条 ----------

    private fun applyTextSize(progress: Int) {
        ReadBookConfig.textSize = progress + TextSizeOffset
        postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
        version++
    }

    private fun applyLetterSpacing(progress: Int) {
        ReadBookConfig.letterSpacing = (progress - 50) / 100f
        postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
        version++
    }

    private fun applyLineSpacing(progress: Int) {
        ReadBookConfig.lineSpacingExtra = progress
        postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
        version++
    }

    private fun applyParagraphSpacing(progress: Int) {
        ReadBookConfig.paragraphSpacing = progress
        postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
        version++
    }

    // ---------- 翻页动画 / 共享布局 ----------

    private fun applyPageAnim(index: Int) {
        // 书籍级单独设置过翻页动画时优先，先清掉再写全局值（旧版同款）
        ReadBook.book?.setPageAnim(-1)
        ReadBookConfig.pageAnim = index
        callBack?.upPageAnim()
        ReadBook.loadContent(false)
        version++
    }

    private fun applyShareLayout(checked: Boolean) {
        // 共享布局会切换所有配置读写落到哪一份 Config 上，改完必须整面板重读
        ReadBookConfig.shareLayout = checked
        postEvent(EventBus.UP_CONFIG, arrayListOf(1, 2, 5))
        version++
    }

    // ---------- 顶行：字体 / 缩进 / 简繁 / 边距 / 信息 ----------

    override val curFontPath: String
        get() = ReadBookConfig.textFont

    override fun selectFont(path: String) {
        if (path != ReadBookConfig.textFont || path.isEmpty()) {
            ReadBookConfig.textFont = path
            postEvent(EventBus.UP_CONFIG, arrayListOf(2, 5))
            version++
        }
    }

    private fun onPickerPicked(target: StylePicker, index: Int) {
        when (target) {
            StylePicker.Indent -> {
                ReadBookConfig.paragraphIndent = "　".repeat(index)
                postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
                version++
            }

            StylePicker.Chinese -> {
                AppConfig.chineseConverterType = index
                // 换转换方向要先清缓存，否则已转换过的章节不会重新转
                ChineseUtils.unLoad(*TransType.entries.toTypedArray())
                postEvent(EventBus.UP_CONFIG, arrayListOf(5))
                version++
            }
        }
        picker = null
    }

    private fun openPaddingConfig() {
        // 边距面板是整页式设置，主面板必须先关掉（旧版同款顺序）
        dismissAllowingStateLoss()
        callBack?.showPaddingConfig()
    }

    private fun openTipConfig() {
        // 与边距面板同款顺序：界面页先关，信息页单独占一个居中窗口，两个窗口不叠。
        // 信息页关闭时由宿主把界面页弹回来（见 TipConfigDialog.onDismiss）
        dismissAllowingStateLoss()
        callBack?.showTipConfig()
    }

    // ---------- 字号字重 ----------

    private fun applyCoarseWeight(index: Int) {
        ReadBookConfig.textBold = index
        applyFontWeightChanged()
    }

    private fun applyFineWeight(text: Int, title: Int) {
        ReadBookConfig.textBold = text.coerceIn(100, 900)
        ReadBookConfig.titleBold = title.coerceIn(100, 900)
        applyFontWeightChanged()
    }

    private fun applyFontWeightChanged() {
        // 8 正文 / 9 标题 / 6 章节名：三处都有字重
        postEvent(EventBus.UP_CONFIG, arrayListOf(8, 9, 6))
        version++
    }

    private fun toggleFontWeightMode() {
        if (AppConfig.textBoldMode == 0) {
            when {
                // 精细模式要 Typeface.create(family, weight, italic)，API 28 起才有
                Build.VERSION.SDK_INT < Build.VERSION_CODES.P ->
                    weightTip = WeightTip.NotSupported

                !AppConfig.textBoldFineTipShown -> weightTip = WeightTip.FirstTime
                else -> switchToFineWeight()
            }
        } else {
            switchToCoarseWeight()
        }
    }

    private fun switchToFineWeight() {
        AppConfig.textBoldMode = 1
        ReadBookConfig.textBold = coarseToFineWeight(ReadBookConfig.textBold)
        if (ReadBookConfig.titleBold !in 100..900) {
            ReadBookConfig.titleBold = 700
        }
        applyFontWeightChanged()
    }

    private fun switchToCoarseWeight() {
        AppConfig.textBoldMode = 0
        ReadBookConfig.textBold = fineToCoarseWeight(ReadBookConfig.textBold)
        applyFontWeightChanged()
    }

    // ---------- 背景样式 ----------

    private fun selectStyle(index: Int) {
        val oldIndex = ReadBookConfig.styleSelect
        // 同一样式再点一次不产生任何事件（旧版即如此，避免无谓重排）
        if (index == oldIndex) return
        ReadBookConfig.styleSelect = index
        postEvent(EventBus.UP_CONFIG, arrayListOf(1, 2, 5))
        if (AppConfig.readBarStyleFollowPage) {
            postEvent(EventBus.UPDATE_READ_ACTION_BAR, true)
        }
        version++
    }

    /** 长按缩略图：切到该样式 → 关主面板 → 打开背景文字编辑。顺序不能反，否则两个弹层叠着 */
    private fun openStyleEditor(index: Int) {
        dismissAllowingStateLoss()
        selectStyle(index)
        callBack?.showBgTextConfig()
    }

    /** 尾部「+」：复制当前样式、名字清空，建完立刻进入编辑（旧版同款） */
    private fun addStyle() {
        ReadBookConfig.configList.add(ReadBookConfig.durConfig.copy(name = ""))
        openStyleEditor(ReadBookConfig.configList.lastIndex)
    }
}

/** 缩进 / 简繁两个取值弹窗；选择对话框一次只画一个，`null` 时什么都不画 */
@Composable
private fun StylePickers(
    current: StylePicker?,
    onPick: (StylePicker, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    when (current) {
        StylePicker.Indent -> M3ChoiceDialog(
            title = stringResource(R.string.text_indent),
            options = context.resources.getStringArray(R.array.indent).toList(),
            // 当前缩进就是「全角空格个数」，直接当选中项（旧版是一个都不勾）
            selectedIndex = ReadBookConfig.paragraphIndent.length,
            onSelect = { onPick(StylePicker.Indent, it) },
            onDismissRequest = onDismiss,
        )

        StylePicker.Chinese -> M3ChoiceDialog(
            title = stringResource(R.string.chinese_converter),
            options = context.resources.getStringArray(R.array.chinese_mode).toList(),
            selectedIndex = AppConfig.chineseConverterType,
            onSelect = { onPick(StylePicker.Chinese, it) },
            onDismissRequest = onDismiss,
        )

        null -> Unit
    }
}

/** 字重面板的两种一次性提示；`dismissText` 传 null 只留一个确认按钮（旧版 `okButton()`） */
@Composable
private fun WeightTipDialog(
    tip: WeightTip,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val titleRes = when (tip) {
        WeightTip.NotSupported -> R.string.text_bold_not_supported_title
        WeightTip.FirstTime -> R.string.text_bold_fine_tip_title
    }
    val messageRes = when (tip) {
        WeightTip.NotSupported -> R.string.text_bold_not_supported_message
        WeightTip.FirstTime -> R.string.text_bold_fine_tip_message
    }
        AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(titleRes)) },
        text = { Text(text = stringResource(messageRes)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(text = stringResource(R.string.confirm))
            }
        },
    )
}
