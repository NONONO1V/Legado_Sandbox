package io.legado.app.ui.widget.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.theme.MsIcons

/**
 * 通用搜索栏（theme-styles.md §14.2 脚手架项）
 *
 * 收敛各页面重复的搜索框实现。轻量入口形态（参考 TiebaLite）：
 * - 外层 [Surface]：固定 20dp 圆角（不再跟随全局/主题圆角）+ `tonalElevation = 6.dp` 色调浮起
 * - 内层 [BasicTextField]：`bodyMedium` 字号、20dp 搜索图标、水平 16dp 内边距，最小高度 48dp
 * - 清除 / 提交按钮由 [AnimatedVisibility] 按输入状态渐显，不再固定占位
 * - 对外 API 稳定，供各 Feature 复用（structure.md §6：跨 Feature 组件提升至 ui/widget/components/）
 *
 * ## 外边距由本组件自己负责，调用方不要再补
 *
 * 左右 16dp、上下 8dp 默认写在本组件内部（[contentPadding]）。调用点**只传 query / hint 即可**，
 * 再套 `Modifier.padding(horizontal = ...)` 会叠加成左右 32dp，搜索框就比下面的列表行窄一圈。
 * 顶栏场景直接写 `Column { TopAppBar(...); AppSearchBar(...) }`，不要给 AppSearchBar 传 modifier 调间距。
 *
 * 容器（对话框内容区、底部弹层面板）本身已带水平内边距时，把 [contentPadding] 改为
 * `PaddingValues(vertical = AppSpacing.sm)`，水平留白交给容器，搜索条与列表项同宽。
 *
 * ## 主题兼容说明
 *
 * 旧的 `searchFieldBackground` / `searchFieldBorder` 槽位仍保留在主题数据层（导入/导出兼容用），
 * 但本组件不再读取——统一走 M3 `Surface`，让搜索框跟随动态配色，
 * 而不是主题里那份独立的色槽。
 *
 * @param query 当前输入
 * @param onQueryChange 输入变化回调
 * @param hint 占位提示（必须已资源化）
 * @param showClearButton 是否显示右侧清除按钮
 * @param onClear 点击清除按钮回调（null 时不渲染；默认为清空 query）
 * @param onSearch 键盘「搜索」动作与右侧提交按钮回调；null 时不显示提交按钮，按键无副作用（多数页面边输边筛）
 * @param focusRequester 需要代码主动聚焦时传入（如全文搜索页打开即聚焦输入框），内部只挂不请求
 * @param contentPadding 组件自身外边距，默认左右 16dp / 上下 8dp；容器已有水平内边距时只传垂直值
 * @param modifier Modifier
 */
@Composable
fun AppSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
    showClearButton: Boolean = true,
    onClear: (() -> Unit)? = { onQueryChange("") },
    onSearch: (() -> Unit)? = null,
    focusRequester: FocusRequester? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val showClear = showClearButton && query.isNotEmpty() && onClear != null
    val showSubmit = onSearch != null && query.isNotEmpty()

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(contentPadding),
        shape = RoundedCornerShape(20.dp),
        tonalElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = MsIcons.Search,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = colors.onSurfaceVariant,
            )
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 16.dp)
                    .then(
                        if (focusRequester != null) {
                            Modifier.focusRequester(focusRequester)
                        } else {
                            Modifier
                        },
                    ),
                singleLine = true,
                textStyle = typography.bodyMedium.copy(color = colors.onSurface),
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch?.invoke() }),
                decorationBox = { innerTextField ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                text = hint,
                                style = typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                            )
                        }
                        innerTextField()
                    }
                },
            )
            AnimatedVisibility(visible = showClear) {
                SearchBarActionButton(
                    onClick = { onClear?.invoke() },
                    modifier = Modifier.padding(start = 16.dp),
                ) {
                    Icon(
                        imageVector = MsIcons.Close,
                        contentDescription = stringResource(R.string.clear),
                        modifier = Modifier.size(20.dp),
                        tint = colors.onSurfaceVariant,
                    )
                }
            }
            AnimatedVisibility(visible = showSubmit) {
                SearchBarActionButton(
                    onClick = { onSearch?.invoke() },
                    modifier = Modifier.padding(start = 16.dp),
                ) {
                    Icon(
                        imageVector = MsIcons.Search,
                        contentDescription = stringResource(R.string.search),
                        modifier = Modifier.size(20.dp),
                        tint = colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** 搜索栏内的条件图标按钮：32dp 点击区、圆形水波纹，保持整体紧凑 */
@Composable
private fun SearchBarActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .size(32.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

// ── 预览（§10.1 强制）────────────────────────────────────────

@Preview(showBackground = true)
@Composable
private fun AppSearchBarPreview() {
    LegadoTheme {
        AppSearchBar(
            query = "",
            onQueryChange = {},
            hint = "搜索",
        )
    }
}
