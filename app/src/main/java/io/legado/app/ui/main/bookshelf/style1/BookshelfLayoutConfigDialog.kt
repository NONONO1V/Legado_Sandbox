package io.legado.app.ui.main.bookshelf.style1

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.main.bookshelf.compose.M3LargePanelDialog
import io.legado.app.ui.theme.AppSpacing

/**
 * 书架布局配置的一整份可编辑状态。
 *
 * 与旧版 `dialog_bookshelf_config.xml` 里的控件一一对应；字段含义和取值范围照搬
 * `AppConfig` 的口径（见 [BookshelfLayoutConfig] 各字段注释），逻辑层不变。
 */
data class BookshelfLayoutConfig(
    /** 书籍视图：0 列表 / 1 紧凑列表 / 2..6 网格2..6（下标即 `R.array.book_view`） */
    val bookLayout: Int,
    /** 书名显示：0 显示 / 1 隐藏 / 2 叠加 */
    val showBookname: Int,
    /** 排序：0..5（[sortNameRes] 的下标） */
    val bookshelfSort: Int,
    /** 条目间距 0..60 */
    val bookshelfMargin: Int,
    /** 顶栏标题处下拉选分组（关 = 顶栏下方分组 Tab 行） */
    val dropdownSelectGroup: Boolean,
    /** 书籍外边框，仅列表/紧凑列表（[bookLayout] <= 1）有效 */
    val showBookBorder: Boolean,
    /** 显示更多信息，仅标准列表（[bookLayout] == 0）有效 */
    val showMoreInfoInList: Boolean,
    val showCategoryInfoInList: Boolean,
    val showIntroInList: Boolean,
    /** 简介行数 1..10 */
    val introLinesInList: Int,
    val showBookshelfReadProgress: Boolean,
    val showUnread: Boolean,
    val showLastUpdateTime: Boolean,
    val showWaitUpCount: Boolean,
    val showBookshelfFastScroller: Boolean,
    val showBookshelfTagBar: Boolean,
)

/** 排序项文案：与旧 XML 里 6 个 RadioButton 的顺序一致 */
private val sortNameRes: List<Int> = listOf(
    R.string.bookshelf_px_0,
    R.string.bookshelf_px_1,
    R.string.bookshelf_px_2,
    R.string.bookshelf_px_3,
    R.string.bookshelf_px_4,
    R.string.bookshelf_px_5,
)

/** 书名显示项文案：0 显示 / 1 隐藏 / 2 叠加 */
private val bookNameRes: List<Int> = listOf(
    R.string.show,
    R.string.hide,
    R.string.overlay,
)

/**
 * 书架布局配置弹窗。
 *
 * UI 从零用 Compose 写（原来是一个 View 布局 `dialog_bookshelf_config.xml`），
 * 逻辑层完全复用：配置的读写仍走 `AppConfig`，数值选择器仍是平台的
 * `NumberPickerDialog`（通过 [onPickNumber] 交给宿主拉起）。
 *
 * 只管呈现与编辑，[onConfirm] 时把最终值交给宿主落库——保存时逐项 diff 的口径
 * （哪些改动要整页重建、哪些只要刷新书架）属于逻辑，留在宿主里。
 *
 * @param config 当前编辑中的值
 * @param onChange 任一项变化
 * @param onPickNumber 拉起数值选择器：`(标题, 最小, 最大, 当前值, 结果回调)`
 * @param onDismiss 取消 / 关闭
 * @param onConfirm 确定
 */
@Composable
internal fun BookshelfLayoutConfigDialog(
    config: BookshelfLayoutConfig,
    onChange: (BookshelfLayoutConfig) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    onPickNumber: (String, Int, Int, Int, (Int) -> Unit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val bookViews = stringArrayResource(R.array.book_view).toList()
    val sortNames = sortNameRes.map { stringResource(it) }
    val bookNames = bookNameRes.map { stringResource(it) }
    // 数值选择器的标题要传给平台对话框，而点击回调是普通 lambda（不是 @Composable），
    // 所以这两个文案必须在这里先取好，不能在 onClick 里现调 stringResource
    val introLinesTitle = stringResource(R.string.intro_lines)
    val marginTitle = stringResource(R.string.margin)

    M3LargePanelDialog(
        onDismiss = onDismiss,
        widthRatio = 0.94f,
        heightRatio = 0.86f,
        maxWidth = 560.dp,
        modifier = modifier,
        title = stringResource(R.string.bookshelf_layout),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            SwitchRow(
                title = stringResource(R.string.dropdown_select_group),
                checked = config.dropdownSelectGroup,
                onCheckedChange = { onChange(config.copy(dropdownSelectGroup = it)) },
            )

            ChipSection(
                title = stringResource(R.string.book_view),
                options = bookViews,
                selectedIndex = config.bookLayout,
                onSelect = { onChange(config.copy(bookLayout = it)) },
            )

            // 外边框只在列表/紧凑列表下有意义；网格没有边框概念
            if (config.bookLayout <= 1) {
                SwitchRow(
                    title = stringResource(R.string.show_book_border),
                    checked = config.showBookBorder,
                    onCheckedChange = { onChange(config.copy(showBookBorder = it)) },
                )
            }

            // 「显示更多信息」及其子项只在标准列表下出现
            if (config.bookLayout == 0) {
                SwitchRow(
                    title = stringResource(R.string.show_more_info),
                    checked = config.showMoreInfoInList,
                    onCheckedChange = { onChange(config.copy(showMoreInfoInList = it)) },
                )
                if (config.showMoreInfoInList) {
                    SwitchRow(
                        title = stringResource(R.string.show_category_info),
                        checked = config.showCategoryInfoInList,
                        onCheckedChange = { onChange(config.copy(showCategoryInfoInList = it)) },
                        indentDp = 16,
                    )
                    SwitchRow(
                        title = stringResource(R.string.show_intro),
                        checked = config.showIntroInList,
                        onCheckedChange = { onChange(config.copy(showIntroInList = it)) },
                        indentDp = 16,
                    )
                    if (config.showIntroInList) {
                        ValueRow(
                            title = stringResource(R.string.intro_lines),
                            value = config.introLinesInList.toString(),
                            onClick = {
                                onPickNumber(
                                    introLinesTitle,
                                    1,
                                    10,
                                    config.introLinesInList,
                                ) { onChange(config.copy(introLinesInList = it)) }
                            },
                            indentDp = 32,
                        )
                    }
                    SwitchRow(
                        title = stringResource(R.string.show_bookshelf_read_progress),
                        checked = config.showBookshelfReadProgress,
                        onCheckedChange = { onChange(config.copy(showBookshelfReadProgress = it)) },
                        indentDp = 16,
                    )
                }
            }

            SwitchRow(
                title = stringResource(R.string.show_unread),
                checked = config.showUnread,
                onCheckedChange = { onChange(config.copy(showUnread = it)) },
            )
            SwitchRow(
                title = stringResource(R.string.show_last_update_time),
                checked = config.showLastUpdateTime,
                onCheckedChange = { onChange(config.copy(showLastUpdateTime = it)) },
            )
            SwitchRow(
                title = stringResource(R.string.show_wait_up_count),
                checked = config.showWaitUpCount,
                onCheckedChange = { onChange(config.copy(showWaitUpCount = it)) },
            )
            SwitchRow(
                title = stringResource(R.string.show_bookshelf_fast_scroller),
                checked = config.showBookshelfFastScroller,
                onCheckedChange = { onChange(config.copy(showBookshelfFastScroller = it)) },
            )
            SwitchRow(
                title = stringResource(R.string.show_bookshelf_tag_bar),
                checked = config.showBookshelfTagBar,
                onCheckedChange = { onChange(config.copy(showBookshelfTagBar = it)) },
            )

            ChipSection(
                title = stringResource(R.string.sort),
                options = sortNames,
                selectedIndex = config.bookshelfSort,
                onSelect = { onChange(config.copy(bookshelfSort = it)) },
            )

            // 书名显示只在网格视图下可选（列表本身就有书名）
            if (config.bookLayout > 1) {
                ChipSection(
                    title = stringResource(R.string.book_name),
                    options = bookNames,
                    selectedIndex = config.showBookname,
                    onSelect = { onChange(config.copy(showBookname = it)) },
                )
            }

            ValueRow(
                title = stringResource(R.string.margin),
                value = config.bookshelfMargin.toString(),
                onClick = {
                    onPickNumber(
                        marginTitle,
                        0,
                        60,
                        config.bookshelfMargin,
                    ) { onChange(config.copy(bookshelfMargin = it)) }
                },
            )
        }

        Spacer(modifier = Modifier.height(AppSpacing.md))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(modifier = Modifier.weight(1f))
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.confirm))
            }
        }
    }
}

/** 开关行：整行可点，与开关等价 */
@Composable
private fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    indentDp: Int = 0,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = indentDp.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = AppSpacing.xs, vertical = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/** 数值行：右侧显示当前值，点击弹选择器 */
@Composable
private fun ValueRow(
    title: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    indentDp: Int = 0,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = indentDp.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .padding(horizontal = AppSpacing.xs, vertical = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 一组单选 chip：书籍视图 / 排序 / 书名显示 */
@Composable
private fun ChipSection(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().padding(vertical = AppSpacing.xs)) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(AppSpacing.xs))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        ) {
            options.forEachIndexed { index, option ->
                FilterChip(
                    selected = index == selectedIndex,
                    onClick = { onSelect(index) },
                    label = { Text(option) },
                )
            }
        }
    }
}
