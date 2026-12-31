package io.legado.app.ui.widget.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Checkbox
import androidx.compose.material3.RadioButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.legado.app.ui.theme.LegadoTheme

/**
 * 菜单项 `leadingIcon` 槽内的单选 / 复选控件，保证两种形态占位一致。
 *
 * 点击由整行 `DropdownMenuItem` 负责，控件自身传 `null` 回调关掉交互与语义：
 * - `RadioButton(onClick = {})`（非 null 回调）会叠 `minimumInteractiveComponentSize()`（48dp）；
 * - `Checkbox(onCheckedChange = null)` 不叠，只有 18dp。
 *
 * 空 lambda 既不可点，又会让单选行比复选行 / 普通图标项多出约 28dp 左内边距，文字错位、
 * 行高被撑大。这里把两种控件统一放进 20dp 槽位（对齐 M3 `ItemLeadingIconSize`）并居中，
 * 调用方只写 `leadingIcon = { M3MenuChoiceIcon(checked = …) }`。
 *
 * @param checked 选中态；单选为是否选中该项，复选为是否勾选
 * @param single true 画 `RadioButton`（互斥选择），false 画 `Checkbox`（可切换开关）
 * @param modifier 修饰符，默认 20dp 槽位
 */
@Composable
fun M3MenuChoiceIcon(
    checked: Boolean,
    single: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.size(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (single) {
            RadioButton(selected = checked, onClick = null)
        } else {
            Checkbox(checked = checked, onCheckedChange = null)
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun M3MenuChoiceIconPreview() {
    LegadoTheme {
        Box {
            M3MenuChoiceIcon(checked = true)
            M3MenuChoiceIcon(checked = false, single = false)
        }
    }
}
