package io.legado.app.ui.shwidget
import io.legado.app.ui.theme.appRadius
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.theme.AppSpacing
import androidx.compose.material3.Checkbox

/**
 * 多选列表弹窗：原生 `AlertDialog` 外壳 + 复选框行，取代旧版 `AlertBuilder.multiChoiceItems`。
 *
 * 与单选的选择对话框的区别：勾选态可多选、且**勾选与确认分离**
 * ——本组件先把勾选收在内部状态，点「确定」才通过 [onConfirm] 一次性交回。
 * 旧版 `multiChoiceItems` 是「勾一下就立刻写业务配置、关窗时才落盘」，中途取消也生效；
 * Compose 版改成确认语义，更符合设置项的直觉，也避免了半途取消留下脏数据。
 *
 * 列表项限高滚动（`heightIn` 上限 + `verticalScroll`），项数多时不会把弹窗顶出屏幕。
 *
 * @param title 标题
 * @param options 选项文案，顺序与业务枚举一致
 * @param checkedIndices 初始选中下标集合，越界项忽略
 * @param onConfirm 确认回调，回传最终选中的下标集合（顺序按 options 升序）
 * @param onDismissRequest 取消 / 点外部 / 返回键
 */
@Composable
fun MultiChoiceDialog(
    title: String,
    options: List<String>,
    checkedIndices: Set<Int>,
    onConfirm: (Set<Int>) -> Unit,
    onDismissRequest: () -> Unit,
) {
    // 内部持有勾选态；只有「确定」才交回，取消即丢弃
    val checked = remember(options, checkedIndices) {
        mutableStateListOf<Int>().apply { addAll(checkedIndices.filter { it in options.indices }) }
    }

    AlertDialog(
    onDismissRequest = onDismissRequest,
    title = {
        Text(text = title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    options.forEachIndexed { index, label ->
                        val isChecked = index in checked
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(appRadius()))
                                .clickable {
                                    if (isChecked) checked.remove(index) else checked.add(index)
                                }
                                .padding(horizontal = AppSpacing.xs, vertical = AppSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = { newChecked ->
                                    if (newChecked) checked.add(index) else checked.remove(index)
                                },
                            )
                            Spacer(modifier = Modifier.width(AppSpacing.sm))
                            Text(text = label, style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface))
                        }
                    }
                }
    },
    dismissButton = {
        TextButton(onClick = onDismissRequest) {
                Text(text = stringResource(R.string.cancel))
            }
    },
    confirmButton = {
        Button(
                onClick = { onConfirm(checked.toSet()) },
            ) {
                Text(text = stringResource(R.string.confirm))
            }
    },
)
}
