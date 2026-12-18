package io.legado.app.ui.file

import androidx.compose.ui.res.stringResource
import io.legado.app.R

import io.legado.app.ui.theme.appRadius
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import io.legado.app.lib.dialogs.SelectItem
import androidx.compose.material3.ripple
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import androidx.compose.material3.MaterialTheme

/**
 * 文件/目录选择弹窗（Compose 版）。
 *
 * 原为 View 体系的 `alert { items(...) }` 单选列表，迁到 Compose 后由宿主
 * [HandleFileActivity] 持数据与本回调，本页只负责渲染：
 * 标题 + 可点击选项行，点哪行把哪个 [SelectItem] 交回宿主。
 *
 * 选项数量常规是 2~4 项，但 `otherActions` 允许调用方塞自定义动作，条数不定，
 * 因此用 [LazyColumn] 铺、超长时在弹窗限高内滚动；
 * 不套 [io.legado.app.ui.shwidget.SearchableChoiceDialog] 那套搜索 + 单选勾选。
 *
 * @param options 逐行渲染的动作项，按宿主拼装顺序
 */
@Composable
fun HandleFileScreen(
    title: String,
    options: List<SelectItem<Int>>,
    onItemClick: (SelectItem<Int>) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
    onDismissRequest = onDismiss,
    title = {
        Text(text = title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {

                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    // 用下标做 key：value 由 `otherActions` 传入，不保证唯一，撞 key 会直接崩
                    itemsIndexed(options, key = { index, _ -> index }) { _, item ->
                        HandleFileOptionRow(
                            label = item.title,
                            onClick = { onItemClick(item) },
                        )
                    }
                }
    },
    confirmButton = {
        TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.confirm)) }
    },
)
}

/**
 * 单个选项行。样式对齐 [io.legado.app.ui.shwidget.SearchableChoiceDialog] 的选项行：
 * 整行可点、四边同距，不带选中态（本弹窗是动作列表，不是单选集）。
 */
@Composable
private fun HandleFileOptionRow(
    label: String,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(appRadius()))
            .clickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = onClick,
            )
            .padding(AppSpacing.sm),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = LocalAppFonts.current.body,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
