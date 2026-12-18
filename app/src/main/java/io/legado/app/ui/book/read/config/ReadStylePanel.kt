@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package io.legado.app.ui.book.read.config

import io.legado.app.ui.theme.appRadius
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.ui.widget.components.M3Sheet
import io.legado.app.ui.shwidget.DetailSlider
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import androidx.compose.material3.ripple
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.widget.components.AppDrawablePainter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check

/** 字号滑条：进度 0..45，显示值 = 进度 + 5（旧 XML `app:max="45"`）；配置里存的是显示值 */
internal const val TextSizeOffset = 5

/** 四条滑条的进度区间，全部照抄旧 XML 的 `app:max` */
private val TextSizeRange = 0..45
private val LetterSpacingRange = 0..100
private val LineSpacingRange = 0..20
private val ParagraphSpacingRange = 0..20

/**
 * 顶行六个按钮的最小高度：与面板内 [DetailSlider] 的行高（32dp）同档。
 * 抬到 40dp 时会比紧邻的四条滑条高一截、整排显得突兀，故回落到 32dp；
 * 旧 XML 的 6dp/4dp 残留则已收进 4dp 栅格。
 */
private val ToolButtonMinHeight = 32.dp

/**
 * 工具按钮与浮层控件的底色混合系数：与阅读菜单 `MenuFab` 同口径，
 * `lerp(background, foreground, 0.1f)` 派生**实底**。不能用 `MaterialTheme.colorScheme.surfaceVariant`——
 * 阅读色板里的弱容器色带透明度，自定义阅读背景下会跳色；也不能用带 alpha
 * 的颜色，面板浮在正文上会显得没填色。
 */
private const val FloatingSurfaceMix = 0.1f

/** 样式缩略图：旧版 `item_read_style.xml` 的 48dp 圆 + `civ_border_width=1dp` */
private val StyleThumbSize = 48.dp

/**
 * 缩略图文字字号。旧版 `CircleImageView` 写死 15sp，四位数的样式名在 48dp 圆里会被裁掉；
 * 这里降到 12sp 并保留尾部省略号，两字名（含默认的「文字」）视觉上无差别。
 */
private val StyleThumbTextSize = 12.sp

/** 缩略图解码尺寸，与旧版 `item.curBgDrawable(100, 150)` 一致 */
private const val ThumbDecodeWidth = 100
private const val ThumbDecodeHeight = 150

/**
 * 缩略图解码必须是单线程。
 *
 * `Config.curBgDrawable()` 会写全局可变字段 `Config.isNineBgImg`（九宫格判断），
 * 并发解码会互相覆盖 → 同一批缩略图里 .9.png 的非九宫格会被当成九宫格去拉伸。
 * `limitedParallelism(1)` 是**全文件共享**的一个队列，不能在 produceState 里各建一个，
 * 那样等于各排各的队，照样并发。
 */
private val ThumbDecodeDispatcher = Dispatchers.IO.limitedParallelism(1)

/**
 * 面板要展示的所有配置值，一次性从 [ReadBookConfig] / [AppConfig] 读出。
 *
 * 刻意做成不可变快照而不是「组件里现读单例」：这份值由调用方在 `version` 变化时重建，
 * 组件本身不持任何配置副本。这样面板打开期间别处（`BgTextConfigDialog` 改样式、
 * `PaddingConfigDialog` 改边距、切了共享布局）改了同一批配置，`version++` 就能同步过来。
 */
@Immutable
internal data class ReadStyleValues(
    /** 字号配置值，滑条显示时减 [TextSizeOffset] */
    val textSize: Int,
    val letterSpacing: Float,
    val lineSpacingExtra: Int,
    val paragraphSpacing: Int,
    /** 当前生效的翻页动画；[ReadBook.pageAnim] 与共享布局/墨水屏槽位都已算进去 */
    val pageAnim: Int,
    val shareLayout: Boolean,
    val styleSelect: Int,
    /** 粗略模式是 0/1/2，精细模式是 100~900 */
    val textBold: Int,
    /** 简繁转换：0 关、1 繁→简、2 简→繁 */
    val chineseType: Int,
    /** 精细字重模式（`AppConfig.textBoldMode == 1`）；此时「中/粗/细」不高亮任何一个 */
    val boldFineMode: Boolean,
)

/**
 * 阅读菜单「界面」底部面板（原 `ReadStyleDialog` + `dialog_read_book_style.xml`）。
 *
 * 三组，自上而下（重设计后按**语义分组**，不再七块平铺）：
 * ```
 * ┌ 把手（底部面板自带，可下拉收起）
 * │ ① 文字：分组头 + 工具行（中/粗/细 · 字体 · 缩进 · 简/繁 · 边距 · 信息）+ 四条排版滑条
 * │ ② 翻页动画：分组头 + 五等分分段控件
 * │ ③ 背景：分组头（右侧共用布局开关）+ 横向缩略图 + 尾部「+」
 * └
 * ```
 *
 * 视觉口径：分组头用强调色短竖条 + 加粗小标题建立层级；工具按钮改成
 * `lerp(background, foreground, 0.1f)` 实底胶囊并与滑条同高（32dp）；样式缩略图选中态
 * 从 1dp 描边换成 2dp 强调色环 + 勾选徽标。水平边距统一 16dp（[AppSpacing.lg]），
 * 组间只留两条 1dp 分隔线。面板不压暗正文，所以重排尽量不增加总高度——
 * 分组头取代原来的小节标题，共享布局开关并入分组头，省下的高度抵消新增的触控尺寸。
 *
 * 面板无遮罩（底部面板的 `scrimColor = null`）：旧版 `dimAmount = 0`，改字号要能当场
 * 看到正文重排。遮罩不画但点击层保留，点正文 / 返回键 / 下拉过阈值都能收起。
 *
 * 这一层只做「画」与转发；写配置、弹子弹窗、`postEvent` 全在 `ReadStyleDialog`。
 */
@Composable
internal fun ReadStylePanel(
    values: ReadStyleValues,
    configs: List<ReadBookConfig.Config>,
    onDismiss: () -> Unit,
    onFontWeightClick: () -> Unit,
    onFontClick: () -> Unit,
    onIndentClick: () -> Unit,
    onChineseClick: () -> Unit,
    onPaddingClick: () -> Unit,
    onTipClick: () -> Unit,
    onTextSizeCommit: (Int) -> Unit,
    onLetterSpacingCommit: (Int) -> Unit,
    onLineSpacingCommit: (Int) -> Unit,
    onParagraphSpacingCommit: (Int) -> Unit,
    onPageAnimSelect: (Int) -> Unit,
    onShareLayoutChange: (Boolean) -> Unit,
    onStyleClick: (Int) -> Unit,
    onStyleLongClick: (Int) -> Unit,
    onAddStyle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 不传 maxHeightFraction：三组内容在改前的整屏上限内可以完整显示，不需要翻页。
    // 只有内容确实超出一屏的面板才声明 60% 上限，别让统一档位把这个页压成滚动列表。
    M3Sheet(
        show = true,
        onDismissRequest = onDismiss,
        // 旧版没有标题栏；重设计也不加：独立标题行会多占一整行，压住要实时看的正文。
        // 分组头已经承担「这是什么面板」的锚点作用。
        title = null,
        modifier = modifier,
        scrimColor = null,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // ① 文字：常用操作与四条排版滑条归到同一组
            StyleGroupHeader(label = stringResource(R.string.text))
            ToolRow(
                values = values,
                onFontWeightClick = onFontWeightClick,
                onFontClick = onFontClick,
                onIndentClick = onIndentClick,
                onChineseClick = onChineseClick,
                onPaddingClick = onPaddingClick,
                onTipClick = onTipClick,
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            ) {
                DetailSlider(
                    title = stringResource(R.string.text_size),
                    value = (values.textSize - TextSizeOffset).coerceIn(TextSizeRange),
                    valueRange = TextSizeRange,
                    valueFormat = { (it + TextSizeOffset).toString() },
                    onValueChange = onTextSizeCommit,
                    modifier = Modifier.fillMaxWidth(),
                )
                DetailSlider(
                    title = stringResource(R.string.text_letter_spacing),
                    value = ((values.letterSpacing * 100).roundToInt() + 50)
                        .coerceIn(LetterSpacingRange),
                    valueRange = LetterSpacingRange,
                    valueFormat = { ((it - 50) / 100f).toString() },
                    onValueChange = onLetterSpacingCommit,
                    modifier = Modifier.fillMaxWidth(),
                )
                DetailSlider(
                    title = stringResource(R.string.line_size),
                    value = values.lineSpacingExtra.coerceIn(LineSpacingRange),
                    valueRange = LineSpacingRange,
                    // 显示 (p - 10) / 10 但存的是 p 本身，量纲不一致是上游遗留，照抄不要「统一」
                    valueFormat = { ((it - 10) / 10f).toString() },
                    onValueChange = onLineSpacingCommit,
                    modifier = Modifier.fillMaxWidth(),
                )
                DetailSlider(
                    title = stringResource(R.string.paragraph_size),
                    value = values.paragraphSpacing.coerceIn(ParagraphSpacingRange),
                    valueRange = ParagraphSpacingRange,
                    valueFormat = { (it / 10f).toString() },
                    onValueChange = onParagraphSpacingCommit,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            HorizontalDivider(modifier = SeparatorModifier)

            // ② 翻页动画：M3 滚动标签行，与其他页面口径一致
            StyleGroupHeader(label = stringResource(R.string.page_anim))
            PrimaryScrollableTabRow(
                selectedTabIndex = values.pageAnim,
                modifier = Modifier.padding(
                    horizontal = AppSpacing.lg,
                    vertical = AppSpacing.xs,
                ),
                edgePadding = 0.dp,
            ) {
                listOf(
                    stringResource(R.string.page_anim_cover),
                    stringResource(R.string.page_anim_slide),
                    stringResource(R.string.page_anim_simulation),
                    stringResource(R.string.page_anim_scroll),
                    stringResource(R.string.page_anim_none),
                ).forEachIndexed { index, label ->
                    Tab(
                        selected = index == values.pageAnim,
                        onClick = { onPageAnimSelect(index) },
                        text = { Text(text = label, maxLines = 1) },
                    )
                }
            }

            HorizontalDivider(modifier = SeparatorModifier)

            // ③ 背景：共用布局开关并入分组头，省掉原来独占的一行
            StyleGroupHeader(
                label = stringResource(R.string.text_bg_style),
                trailing = {
                    ShareLayoutControl(
                        checked = values.shareLayout,
                        onCheckedChange = onShareLayoutChange,
                    )
                },
            )
            StyleBar(
                configs = configs,
                selectedIndex = values.styleSelect,
                onStyleClick = onStyleClick,
                onStyleLongClick = onStyleLongClick,
                onAddStyle = onAddStyle,
            )
        }
    }
}

/** 工具行：旧版用 5 个等宽 `Space` 撑开，等价于 [Arrangement.SpaceBetween] */
@Composable
private fun ToolRow(
    values: ReadStyleValues,
    onFontWeightClick: () -> Unit,
    onFontClick: () -> Unit,
    onIndentClick: () -> Unit,
    onChineseClick: () -> Unit,
    onPaddingClick: () -> Unit,
    onTipClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs),
        // 六项仍按内容宽分布：等权等宽会把「中/粗/细」「简/繁」这类四字标签裁掉
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StyleToolButton(
            text = fontWeightLabel(values.textBold, values.boldFineMode),
            onClick = onFontWeightClick,
        )
        StyleToolButton(
            text = AnnotatedString(stringResource(R.string.text_font)),
            onClick = onFontClick,
        )
        StyleToolButton(
            text = AnnotatedString(stringResource(R.string.text_indent)),
            onClick = onIndentClick,
        )
        StyleToolButton(
            text = chineseLabel(values.chineseType),
            onClick = onChineseClick,
        )
        StyleToolButton(
            text = AnnotatedString(stringResource(R.string.padding)),
            onClick = onPaddingClick,
        )
        StyleToolButton(
            text = AnnotatedString(stringResource(R.string.information)),
            onClick = onTipClick,
        )
    }
}

/**
 * 工具行按钮：实底胶囊 + 14sp 文字，可承载双色 span。
 *
 * 没有用原生 `OutlinedButton` 封装按钮——旧封装只收 `String`，而「中/粗/细」
 * 与「简/繁」要**只**给选中的那个字染色。两个按钮走自绘、其余四个走原生按钮会出现
 * 两套圆角与内边距，所以六个统一用这一个。
 *
 * 重设计把「透明 + 描边」换成 `lerp(background, foreground, 0.1f)` 的实底，与阅读菜单
 * 的 `MenuFab` 同源；`heightIn(min = ToolButtonMinHeight)` 让按钮与面板内滑条行高同档。
 * 内边距只留水平 4dp，垂直高度交给 minHeight，避免再出现 6dp 这种不在栅格上的旧 XML 残留值。
 */
@Composable
private fun StyleToolButton(
    text: AnnotatedString,
    onClick: () -> Unit,
) {

    val shape = RoundedCornerShape(appRadius())
    Box(
        modifier = Modifier
            .heightIn(min = ToolButtonMinHeight)
            .clip(shape)
            .background(lerp(MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.onSurface, FloatingSurfaceMix))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = onClick,
            )
            .padding(horizontal = AppSpacing.xs),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = LocalAppFonts.current.body,
            ),
            maxLines = 1,
        )
    }
}

/**
 * 「中/粗/细」双色标签：粗略模式下给当前档位染色，精细模式下**一个都不染**（旧版即如此，
 * 因为 100~900 无法映射回三档）。
 */
@Composable
private fun fontWeightLabel(textBold: Int, fineMode: Boolean): AnnotatedString {
    val accent = MaterialTheme.colorScheme.primary
    val label = stringResource(R.string.font_weight_text)
    val start = when (textBold) {
        0 -> 0
        1 -> 2
        2 -> 4
        else -> -1
    }
    return buildAnnotatedString {
        append(label)
        if (!fineMode && start in label.indices) {
            addStyle(SpanStyle(color = accent), start, start + 1)
        }
    }
}

/** 「简/繁」双色标签：0 关（都不染）、1 繁→简（染「简」）、2 简→繁（染「繁」） */
@Composable
private fun chineseLabel(type: Int): AnnotatedString {
    val accent = MaterialTheme.colorScheme.primary
    val label = stringResource(R.string.chinese_converter_label)
    val start = when (type) {
        1 -> 0
        2 -> 2
        else -> -1
    }
    return buildAnnotatedString {
        append(label)
        if (start in label.indices) {
            addStyle(SpanStyle(color = accent), start, start + 1)
        }
    }
}

/**
 * 分组头：强调色短竖条 + 加粗小标题，右侧可挂该组的主操作。
 *
 * 取代旧版「12sp 弱化色」小节标题——弱化色与滑条标签几乎同级，七块内容平铺时
 * 看不出层级。标题走 `foreground` + SemiBold，竖条取 `primary`，权重最高；
 * 标签 `weight(1f)` + 单行省略，背景组那条长文案不会把右侧控件挤出屏幕。
 */
@Composable
private fun StyleGroupHeader(
    label: String,
    trailing: (@Composable () -> Unit)? = null,
) {

    val fonts = LocalAppFonts.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(width = 3.dp, height = 12.dp)
                .clip(RoundedCornerShape(AppSpacing.xxs))
                .background(MaterialTheme.colorScheme.primary),
        )
        Spacer(modifier = Modifier.width(AppSpacing.sm))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = fonts.body,
                fontWeight = FontWeight.SemiBold,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) {
            Spacer(modifier = Modifier.width(AppSpacing.sm))
            trailing()
        }
    }
}

/**
 * 「共用布局」开关组：并入背景分组头，省掉原来独占的一行高度。
 *
 * 文案 + 开关整体可点（旧版整条设置行可点，这里把可点范围收到右侧控件组）；
 * 开关自己吞点击，不会与外层叠加触发两次。
 */
@Composable
private fun ShareLayoutControl(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {

    val fonts = LocalAppFonts.current
    Row(
        modifier = Modifier.clickable { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.share_layout),
            style = MaterialTheme.typography.bodySmall.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = fonts.body,
            ),
            maxLines = 1,
        )
        Spacer(modifier = Modifier.width(AppSpacing.xs))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/** 横向缩略图条，尾部是「+」新建；左右内边距与其余内容统一 16dp */
@Composable
private fun StyleBar(
    configs: List<ReadBookConfig.Config>,
    selectedIndex: Int,
    onStyleClick: (Int) -> Unit,
    onStyleLongClick: (Int) -> Unit,
    onAddStyle: () -> Unit,
) {
    // curBgDrawable 内部按 AppConfig.isNightTheme 选日/夜背景，切了主题要重新解码
    val nightTheme = AppConfig.isNightTheme
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = AppSpacing.sm, bottom = AppSpacing.lg),
        contentPadding = PaddingValues(horizontal = AppSpacing.lg),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
        itemsIndexed(items = configs) { index, config ->
            StyleThumb(
                config = config,
                nightTheme = nightTheme,
                selected = index == selectedIndex,
                onClick = { onStyleClick(index) },
                onLongClick = { onStyleLongClick(index) },
            )
        }
        item(key = "add") { AddStyleThumb(onClick = onAddStyle) }
    }
}

/**
 * 样式缩略图：48dp 圆内叠「背景图 + 样式名」。
 *
 * 背景解码走 `produceState` + 串行 IO（见 [ThumbDecodeDispatcher]）：`curBgDrawable` 是
 * 同步解码，直接在组合期调会在样式多时掉帧。key 带上 [nightTheme]，昼夜切换后重新取图。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StyleThumb(
    config: ReadBookConfig.Config,
    nightTheme: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {

    val emptyName = stringResource(R.string.text)
    val painter by produceState<Painter?>(null, config, nightTheme) {
        value = withContext(ThumbDecodeDispatcher) {
            runCatching {
                AppDrawablePainter(config.curBgDrawable(ThumbDecodeWidth, ThumbDecodeHeight))
            }.getOrNull()
        }
    }
    val textColor = Color(config.curTextColor())
    Box(
        modifier = Modifier
            .size(StyleThumbSize)
            .clip(CircleShape)
            .border(
                if (selected) 2.dp else 1.dp,
                if (selected) MaterialTheme.colorScheme.primary else textColor,
                CircleShape,
            )
            .combinedClickable(
                interactionSource = null,
                indication = ripple(color = if (selected) MaterialTheme.colorScheme.primary else textColor),
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        painter?.let {
            Image(
                painter = it,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
        Text(
            text = config.name.ifBlank { emptyName },
            style = TextStyle(
                color = textColor,
                fontSize = StyleThumbTextSize,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = AppSpacing.xs),
        )
        if (selected) {
            // 选中态不能只靠 1dp 描边：自定义背景下描边与背景图颜色接近时几乎看不见。
            // 2dp 环 + 实心勾选徽标，徽标取 primary / 图标取 onPrimary 保证对比度。
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(AppIcons.md)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(imageVector = Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(AppIcons.sm), tint = MaterialTheme.colorScheme.onPrimary)
            }
        }
    }
}

/** 尾部「+」：与缩略图同尺寸的圆，描边取文字色（旧版 `borderColor = textColor` 且图标内缩 6dp） */
@Composable
private fun AddStyleThumb(onClick: () -> Unit) {

    val addDesc = stringResource(R.string.add)
    Box(
        modifier = Modifier
            .size(StyleThumbSize)
            .clip(CircleShape)
            .border(1.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
            .clickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = Icons.Outlined.Add, contentDescription = addDesc, modifier = Modifier.size(AppIcons.md), tint = MaterialTheme.colorScheme.onSurface)
    }
}

/** 组间分隔线：水平留白跟随页面 16dp，上下各 8dp 让相邻两组不贴在一起 */
private val SeparatorModifier = Modifier.padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm)
