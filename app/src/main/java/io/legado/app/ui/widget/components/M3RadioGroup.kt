package io.legado.app.ui.widget.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import io.legado.app.ui.theme.AppSpacing

/**
 * 单选组：单选按钮的容器，负责互斥与整行可点；每行 = 单选圈 + 标签。
 *
 * 单选组是「容器 + Item」一对，本项目此前只做了 Item、
 * 由调用方自己写 `forEachIndexed` + `Row`，结构上和官方对不齐。本组件把那段
 * 收回来：容器管选中态互斥，Item 只负责画自己。
 *
 * 与原生 RadioButton 的分工——本组件**只承载「文字列表」这一种形态**
 * （竖排若干行，每行 = 单选圈 + 标签，整行可点）。需要图标、副标题、尾缀等
 * 更复杂的行内容时，仍由调用方自己组织 Item，不走这里。
 *
 * 点击已选中的那一项会再次触发 [onSelect]（与手写版行为一致，调用方自行决定
 * 是否忽略），不会出现「点了没反应」。
 *
 * @param options 选项文案，顺序即展示顺序
 * @param selectedIndex 当前选中项下标；传 -1 表示全部未选中
 * @param onSelect 选中项变更回调，参数为被点项的下标
 * @param enabled 为 false 时整组不可交互（外观不变，压暗由调用方决定）
 * @param contentPadding 每一行的内边距
 * @param labelStyle 标签文字样式。默认 M3 `bodyMedium` + `onSurface`，
 *   与单选对话框的常规样式一致；需要随选中态变色就不要用本组件
 */
@Composable
fun M3RadioGroup(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(
        horizontal = AppSpacing.xs,
        vertical = AppSpacing.sm,
    ),
    labelStyle: TextStyle = MaterialTheme.typography.bodyMedium.copy(
        color = MaterialTheme.colorScheme.onSurface,
    ),
) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.small
    Column(modifier = modifier.fillMaxWidth()) {
        options.forEachIndexed { index, label ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .clickable(
                        interactionSource = null,
                        indication = m3PressIndication(colors.onSurface),
                        enabled = enabled,
                        onClick = { onSelect(index) },
                    )
                    .padding(contentPadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(
                    selected = index == selectedIndex,
                    onClick = { onSelect(index) },
                    enabled = enabled,
                )
                Spacer(modifier = Modifier.width(AppSpacing.sm))
                Text(text = label, style = labelStyle)
            }
        }
    }
}
