package io.legado.app.ui.widget.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.constant.PreferKey
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.theme.appRadius
import io.legado.app.utils.getPrefBoolean
import splitties.init.appCtx
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search

/**
 * 通用搜索栏（theme-styles.md §14.2 脚手架项）
 *
 * 收敛各页面重复的搜索框实现。M3 Filled TextField 形态：
 * - 56dp 高、全圆角、`surfaceContainerHigh` 容器、无底部指示线
 * - 左侧搜索图标 + 占位文字，右侧可选清除按钮
 * - 对外 API 稳定，供各 Feature 复用（structure.md §6：跨 Feature 组件提升至 ui/widget/components/）
 *
 * ## 外边距由本组件自己负责，调用方不要再补
 *
 * 左右 16dp、上下 8dp 已经写在本组件内部。调用点**只传 query / hint 即可**，
 * 再套 `Modifier.padding(horizontal = ...)` 会叠加成左右 32dp，搜索框就比下面的列表行窄一圈。
 * 顶栏场景直接写 `Column { TopAppBar(...); AppSearchBar(...) }`，不要给 AppSearchBar 传 modifier 调间距。
 *
 * ## 主题兼容说明
 *
 * 旧的 `searchFieldBackground` / `searchFieldBorder` 槽位仍保留在主题数据层（导入/导出兼容用），
 * 但本组件不再读取——统一走 M3 `surfaceContainerHigh`，让搜索框跟随动态配色，
 * 而不是主题里那份独立的色槽。
 *
 * 圆角由 `searchFieldFollowRadius` 决定：开启时跟随全局 [appRadius]（方形 / 12dp / 全圆），
 * 关闭时固定 20dp 胶囊形。该开关切换会重建 Activity，故这里一次性读取即可。
 *
 * @param query 当前输入
 * @param onQueryChange 输入变化回调
 * @param hint 占位提示（必须已资源化）
 * @param showClearButton 是否显示右侧清除按钮
 * @param onClear 点击清除按钮回调（null 时不渲染；默认为清空 query）
 * @param onSearch 键盘「搜索」动作回调；null 时按键无副作用（绝大多数页面是边输边筛）
 * @param focusRequester 需要代码主动聚焦时传入（如全文搜索页打开即聚焦输入框），内部只挂不请求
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
) {
    val colors = MaterialTheme.colorScheme
    // 关闭时固定 20dp 胶囊；开启时跟随全局圆角档（0 / 12 / 20dp）
    val followRadius = appCtx.getPrefBoolean(PreferKey.searchFieldFollowRadius, false)
    val shape = RoundedCornerShape(if (followRadius) appRadius() else 20.dp)
    TextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .then(
                if (focusRequester != null) {
                    Modifier.focusRequester(focusRequester)
                } else {
                    Modifier
                },
            ),
        shape = shape,
        singleLine = true,
        placeholder = {
            Text(text = hint, style = MaterialTheme.typography.bodyLarge)
        },
        leadingIcon = {
            Icon(imageVector = Icons.Outlined.Search, contentDescription = null)
        },
        trailingIcon = {
            if (showClearButton && query.isNotEmpty() && onClear != null) {
                IconButton(onClick = onClear) {
                    Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.clear))
                }
            }
        },
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = colors.surfaceContainerHigh,
            unfocusedContainerColor = colors.surfaceContainerHigh,
            disabledContainerColor = colors.surfaceContainerHigh,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            errorIndicatorColor = Color.Transparent,
        ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch?.invoke() }),
    )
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
