package io.legado.app.ui.widget.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.unit.dp
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.MsIcons

/**
 * 外露选择框：M3 原生 [ExposedDropdownMenuBox] + 只读 [TextField] anchor + 作用域内 `ExposedDropdownMenu` 浮层。
 *
 * trigger 从旧的自绘 `Box + Row + clickable` 换成原生只读 [TextField]（`readOnly=true` +
 * `menuAnchor(PrimaryNotEditable)`），文字/容器/焦点态走 M3 [TextFieldDefaults]、随主题联动，
 * 高度 40dp→56dp（M3 `TextFieldDefaults.MinHeight`）。trailing 图标用 M3 原生
 * [MsIcons.ExpandMore]（全项目已统一用 Material Symbols，即 `MsIcons.*`）。
 * 浮层用 `ExposedDropdownMenuBoxScope.ExposedDropdownMenu`（Material3 1.5 起为顶层扩展函数，需显式
 * `import androidx.compose.material3.ExposedDropdownMenu`；传 `matchAnchorWidth = false`，菜单宽度脱离
 * trigger、按最宽项内容自适应，仅保留 M3 菜单最小宽度 112dp 兜底；形状/elevation 走 M3 默认）。
 *
 * 公开签名保持旧版不变——[content] 仍是 `ColumnScope.(dismiss) -> Unit`，
 * `dismiss` 由内部注入（`onExpandedChange(false)`），调用点零改动。
 * [label] 直接透传给 TextField 的 label 槽（浮动标签）；调用方原样传 `Text(..)` 即可。
 *
 * 若某选项点击后要打开底部弹窗（而非菜单项），把 [showMenu] 传 false：
 * 只回调 [onExpandedChange]、不渲染菜单，anchor 仍显示当前值。
 *
 * @param value 当前选中值的展示文本
 * @param expanded 是否展开
 * @param onExpandedChange 展开状态变更回调（点击 anchor 由 M3 menuAnchor 处理；菜单外点击/返回会收到 `false`）
 * @param label 字段标签（可选），透传给 TextField 的浮动 label 槽
 * @param textAlign 选中值的水平对齐（可选）；null 时不改主题默认对齐，非 null 时只覆盖对齐、沿用主题字号
 * @param showMenu true（默认）时点击 anchor 展开菜单；false 时只回调 [onExpandedChange]、不渲染菜单
 * @param content 菜单内容，典型是若干原生 [DropdownMenuItem]；参数 `dismiss` 供手动收起
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun M3Select(
    value: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    label: (@Composable () -> Unit)? = null,
    textAlign: TextAlign? = null,
    showMenu: Boolean = true,
    content: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit,
) {
    // 在 composable 上下文先取出主题默认 TextStyle，再按 textAlign 决定是否只覆盖对齐。
    // 不把 LocalTextStyle.current 放进 let 的 lambda，避免 composable getter 的类型推断歧义。
    val resolvedTextStyle = LocalTextStyle.current.let { base ->
        if (textAlign != null) base.copy(textAlign = textAlign) else base
    }
    ExposedDropdownMenuBox(
        expanded = expanded && showMenu,
        onExpandedChange = onExpandedChange,
        modifier = modifier,
    ) {
        TextField(
            value = value,
            onValueChange = {},
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = enabled)
                .fillMaxWidth(),
            readOnly = true,
            enabled = enabled,
            singleLine = true,
            textStyle = resolvedTextStyle,
            label = label,
            trailingIcon = {
                Icon(
                    imageVector = MsIcons.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(AppIcons.sm),
                )
            },
            colors = TextFieldDefaults.colors(),
        )
        if (showMenu) {
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { onExpandedChange(false) },
                // 菜单宽度脱离 trigger 限制、按最宽项内容自适应，避免长选项折行；
                // 112dp 只作 M3 菜单最小宽度兜底，短选项不再被撑到 200dp
                matchAnchorWidth = false,
                modifier = Modifier.widthIn(min = 112.dp),
            ) {
                content { onExpandedChange(false) }
            }
        }
    }
}
