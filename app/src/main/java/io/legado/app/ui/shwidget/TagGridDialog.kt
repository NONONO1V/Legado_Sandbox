package io.legado.app.ui.shwidget

import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.legado.app.R
import io.legado.app.ui.widget.components.ScrollArea
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.widget.components.FlexWrapItemSpec
import io.legado.app.ui.widget.components.FlexWrapLayout
import io.legado.app.ui.widget.components.VerticalScrollbar
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton

/**
 * 分类选择弹窗：胶囊项网格、选中态高亮、内容可滚动带拖拽滚动块。
 *
 * 用于新版发现/订阅的分类与分组展开选择（替代单列 radio 弹窗）：
 * - 面板与配色走 M3 `AlertDialog` 原生容器；
 * - 胶囊统一走标签片：选中 secondary 底、未选中描边；
 * - 选项多时限高滚动，右侧 [VerticalScrollbar] 提供拖拽滚动块；
 * - 排布由 [itemSpecs] 决定：给了宽度声明就吃声明（发现页的分组/分类弹窗，
 *   与分类区、发现页管理表单同一套 flex 口径），没给就退回固定列数网格（订阅等无声明场景）。
 *
 * @param title 弹窗标题
 * @param options 选项文案，顺序与业务枚举一致
 * @param selectedIndex 当前选中项下标；越界时视作无选中项
 * @param onSelect 选中项回调，参数为下标（选中即回调，由调用点关闭弹窗）
 * @param onDismissRequest 取消或点击弹窗外部时的回调
 * @param itemSpecs 选项宽度声明（书源 style 的 flex 声明），与 [options] 等长时按声明流式排布，
 *   为空或长度不符时退回固定 [AppDimens.TAG_DIALOG_COLUMNS] 列网格
 */
@Composable
fun TagGridDialog(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    itemSpecs: List<FlexWrapItemSpec>? = null,
) {
    AlertDialog(
    onDismissRequest = onDismissRequest,
    modifier = modifier,
    title = {
        Text(text = title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {

                if (options.isNotEmpty()) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = AppDimens.dialogOptionsMaxHeight),
                    ) {
                        // 带宽度声明时（新版发现的分组/分类弹窗）按书源 style 换行排布：
                        // 声明整行的分组标题独占一行、声明 0.4 的分类一行 2-3 个，
                        // 口径与发现分类区、「发现页管理」表单完全一致
                        if (itemSpecs != null && itemSpecs.size == options.size) {
                            ScrollArea(
                                modifier = Modifier.fillMaxWidth(),
                                scrollbarOutset = AppSpacing.lg,
                            ) {
                                FlexWrapLayout(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = AppSpacing.sm),
                                    items = itemSpecs,
                                    horizontalSpacing = AppDimens.exploreShowTabSpacing,
                                    verticalSpacing = AppDimens.exploreShowTabSpacing,
                                ) { index ->
                                    TagGridOptionChip(
                                        label = options[index],
                                        selected = index == selectedIndex,
                                        onClick = { onSelect(index) },
                                    )
                                }
                            }
                        } else {
                            val gridState = rememberLazyGridState()
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(AppDimens.TAG_DIALOG_COLUMNS),
                                state = gridState,
                                // 有滚动块时给右侧留出轨道位置，胶囊不被拖柄压住
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(end = AppDimens.scrollbarRailWidth / 2),
                                horizontalArrangement = Arrangement.spacedBy(AppDimens.exploreShowTabSpacing),
                                verticalArrangement = Arrangement.spacedBy(AppDimens.exploreShowTabSpacing),
                                contentPadding = PaddingValues(bottom = AppSpacing.sm),
                            ) {
                                itemsIndexed(options) { index, label ->
                                    TagGridOptionChip(
                                        label = label,
                                        selected = index == selectedIndex,
                                        onClick = { onSelect(index) },
                                    )
                                }
                            }
                            VerticalScrollbar(
                                state = gridState,
                                modifier = Modifier.align(Alignment.CenterEnd),
                            )
                        }
                    }
                }
    },
    confirmButton = {
        TextButton(
                        onClick = onDismissRequest,
                    ) {
                        Text(text = stringResource(R.string.cancel))
                    }
    },
)
}

/** 网格里的单个分类胶囊：选中高亮，未选中描边（样式见标签片） */
@Composable
private fun TagGridOptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        border = null,
        label = { Text(text = label, style = MaterialTheme.typography.labelMedium, maxLines = 1) },
    )
}
