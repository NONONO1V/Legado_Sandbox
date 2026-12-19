package io.legado.app.ui.book.read.config

import android.content.DialogInterface
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.ui.widget.components.M3Dialog
import io.legado.app.ui.widget.components.setupSheetWindow
import io.legado.app.constant.EventBus
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.shwidget.DetailSlider
import io.legado.app.utils.postEvent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch

/** 对话框宽高占屏比：居中但收紧，四周留出正文供拖滑块时实时对照 */
private const val WidthRatio = 0.72f
private const val MaxHeightRatio = 0.68f

/**
 * 边距配置弹窗。
 *
 * UI 从零用 Compose 写（原来是一个 `BaseDialogFragment` + `dialog_read_padding.xml`），
 * 逻辑层完全复用：值仍读写 [ReadBookConfig]，改动仍 `postEvent(UP_CONFIG)`，
 * 关闭时仍 [ReadBookConfig.save]。
 *
 * 每个滑块的值由 [PaddingRow.read] 现读、不持副本——同一次会话里这些值只可能被本弹窗
 * 改动，但「页眉/页脚」与「正文」共用同一批 `ReadBookConfig` 字段，现读能避免将来
 * 别处改动后 UI 停在旧值。
 */
class PaddingConfigDialog : BaseComposeDialogFragment() {

    /** 值变化后 +1，让面板重读配置 */
    private var version by mutableIntStateOf(0)

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        ReadBookConfig.save()
    }

    override fun onStart() {
        super.onStart()
        // M3 原生对话框：窗口退成全屏透明壳，自身不画遮罩，正文透出可见
        setupSheetWindow()
    }

    @Composable
    override fun ComposeDialogContent() {
        PaddingConfigDialogContent(
            onDismiss = { dismiss() },
            paddingValue = { row -> version.let { row.read() } },
            onPaddingChange = ::writePadding,
            headerLineChecked = { version.let { ReadBookConfig.showHeaderLine } },
            onHeaderLineChange = ::writeHeaderLine,
            footerLineChecked = { version.let { ReadBookConfig.showFooterLine } },
            onFooterLineChange = ::writeFooterLine,
        )
    }

    private fun writePadding(row: PaddingRow, value: Int) {
        row.write(value)
        // 触发重组：值由 paddingValue 现读，不刷新的话 UI 会停在旧值
        version++
        postEvent(EventBus.UP_CONFIG, ArrayList(row.upConfigTypes))
    }

    private fun writeHeaderLine(checked: Boolean) {
        ReadBookConfig.showHeaderLine = checked
        version++
        postEvent(EventBus.UP_CONFIG, arrayListOf(2))
    }

    private fun writeFooterLine(checked: Boolean) {
        ReadBookConfig.showFooterLine = checked
        version++
        postEvent(EventBus.UP_CONFIG, arrayListOf(2))
    }
}

/**
 * 一个边距滑块：标题、上限、读写口、以及改动后要通知的 `UP_CONFIG` 类型。
 *
 * `upConfigTypes` 沿用旧版分组：正文边距走 `10, 5`（重排正文 + 重画），
 * 页眉页脚边距走 `2`（只重画页眉页脚）。
 */
internal class PaddingRow(
    val titleRes: Int,
    val max: Int,
    val read: () -> Int,
    val write: (Int) -> Unit,
    val upConfigTypes: List<Int>,
)

private val headerRows = listOf(
    PaddingRow(R.string.padding_top, 200, { ReadBookConfig.headerPaddingTop }, { ReadBookConfig.headerPaddingTop = it }, listOf(2)),
    PaddingRow(R.string.padding_bottom, 200, { ReadBookConfig.headerPaddingBottom }, { ReadBookConfig.headerPaddingBottom = it }, listOf(2)),
    PaddingRow(R.string.padding_left, 100, { ReadBookConfig.headerPaddingLeft }, { ReadBookConfig.headerPaddingLeft = it }, listOf(2)),
    PaddingRow(R.string.padding_right, 100, { ReadBookConfig.headerPaddingRight }, { ReadBookConfig.headerPaddingRight = it }, listOf(2)),
)

private val bodyRows = listOf(
    PaddingRow(R.string.padding_top, 200, { ReadBookConfig.paddingTop }, { ReadBookConfig.paddingTop = it }, listOf(10, 5)),
    PaddingRow(R.string.padding_bottom, 200, { ReadBookConfig.paddingBottom }, { ReadBookConfig.paddingBottom = it }, listOf(10, 5)),
    PaddingRow(R.string.padding_left, 100, { ReadBookConfig.paddingLeft }, { ReadBookConfig.paddingLeft = it }, listOf(10, 5)),
    PaddingRow(R.string.padding_right, 100, { ReadBookConfig.paddingRight }, { ReadBookConfig.paddingRight = it }, listOf(10, 5)),
)

private val footerRows = listOf(
    PaddingRow(R.string.padding_top, 200, { ReadBookConfig.footerPaddingTop }, { ReadBookConfig.footerPaddingTop = it }, listOf(2)),
    PaddingRow(R.string.padding_bottom, 200, { ReadBookConfig.footerPaddingBottom }, { ReadBookConfig.footerPaddingBottom = it }, listOf(2)),
    PaddingRow(R.string.padding_left, 100, { ReadBookConfig.footerPaddingLeft }, { ReadBookConfig.footerPaddingLeft = it }, listOf(2)),
    PaddingRow(R.string.padding_right, 100, { ReadBookConfig.footerPaddingRight }, { ReadBookConfig.footerPaddingRight = it }, listOf(2)),
)

/**
 * 边距配置的内容：居中对话框 + 三组滑块。
 *
 * 用 [M3Dialog] 但把宽高收紧到 [WidthRatio] / [MaxHeightRatio]，四周留出正文——
 * 拖滑块时要能当场看到阅读页重排。对话框自身不画遮罩，正文不会被压暗。
 * 内容超出封顶高度时由内容区的 `verticalScroll` 自己滚（旧版 `NestedScrollView` 的行为）。
 */
@Composable
internal fun PaddingConfigDialogContent(
    onDismiss: () -> Unit,
    paddingValue: (PaddingRow) -> Int,
    onPaddingChange: (PaddingRow, Int) -> Unit,
    headerLineChecked: () -> Boolean,
    onHeaderLineChange: (Boolean) -> Unit,
    footerLineChecked: () -> Boolean,
    onFooterLineChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    M3Dialog(
        show = true,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.padding),
        // 收紧尺寸、四周留正文：拖滑块时能当场看到阅读页重排
        widthFraction = WidthRatio,
        maxHeightFraction = MaxHeightRatio,
    ) {
        Column(
            // 内容区自己滚：对话框已按 maxHeightFraction 封顶，这里给无限高度 + verticalScroll
            // 不会崩（无限高度 + LazyColumn 才会崩在测量阶段）
            modifier = modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
        ) {
            PaddingGroup(
                title = stringResource(R.string.header),
                lineChecked = headerLineChecked,
                onLineChange = onHeaderLineChange,
                rows = headerRows,
                paddingValue = paddingValue,
                onPaddingChange = onPaddingChange,
            )
            PaddingGroup(
                title = stringResource(R.string.main_body),
                lineChecked = null,
                onLineChange = null,
                rows = bodyRows,
                paddingValue = paddingValue,
                onPaddingChange = onPaddingChange,
            )
            PaddingGroup(
                title = stringResource(R.string.footer),
                lineChecked = footerLineChecked,
                onLineChange = onFooterLineChange,
                rows = footerRows,
                paddingValue = paddingValue,
                onPaddingChange = onPaddingChange,
            )
        }
    }
}

/**
 * 一组边距：组标题（+ 可选的「显示分割线」开关）+ 四个滑块。
 *
 * [lineChecked] 为 null 表示该组没有分割线开关（正文组）。
 */
@Composable
private fun PaddingGroup(
    title: String,
    lineChecked: (() -> Boolean)?,
    onLineChange: ((Boolean) -> Unit)?,
    rows: List<PaddingRow>,
    paddingValue: (PaddingRow) -> Int,
    onPaddingChange: (PaddingRow, Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
        Text(
            text = title,
            // 组标题是普通正文标题，取「主要文字」（foreground）；
            // 之前误用了 accent（列表 hover/选中底色），浅色主题下几乎看不见
            style = MaterialTheme.typography.titleMedium.copy(color = MaterialTheme.colorScheme.onSurface, fontFamily = LocalAppFonts.current.body),
            modifier = Modifier.weight(1f),
        )
        if (lineChecked != null && onLineChange != null) {
            Text(
                text = stringResource(R.string.showLine),
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = LocalAppFonts.current.body,
                ),
            )
            Switch(checked = lineChecked(), onCheckedChange = onLineChange)
        }
    }
    rows.forEach { row ->
        DetailSlider(
            title = stringResource(row.titleRes),
            value = paddingValue(row),
            valueRange = 0..row.max,
            valueFormat = { it.toString() },
            onValueChange = { onPaddingChange(row, it) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
    Spacer(modifier = Modifier.height(AppSpacing.xs))
}
