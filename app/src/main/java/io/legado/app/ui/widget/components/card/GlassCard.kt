package io.legado.app.ui.widget.components.card
import io.legado.app.ui.theme.appRadius
import androidx.compose.material3.ripple

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme

/**
 * 磨砂玻璃卡片：半透明底色的内容容器，取代原 M3 `Card` 版。
 *
 * 与实色内容卡片的分工：实色卡片走 `MaterialTheme.colorScheme.surfaceContainerLow` +
 * 主题卡片背景图，是「内容面板」；本组件默认 70% 透明的 `muted` 底，叠在
 * 壁纸/封面上才有玻璃感，是「悬浮层」。两者底色语义不同，所以没有合并。
 *
 * 自绘而不用 M3 `Card` 的原因：`Card` 的取色只能给 `containerColor`，
 * 阴影、圆角、可点击都要另外绕；这里四个维度都是调用方的显式参数，
 * 直接拼 modifier 链更直观，也不必为了一个容器引入 material3。
 *
 * 圆角默认取 `appRadius()`（主题没单独给卡片圆角时跟随全局 `appRadius()`）；
 * 2026-11-15 已移除首页瀑布项、按钮组、发现分类弹窗的
 * `8.dp` / `8.dp` / `12.dp` 硬编码覆盖，调用方不要再写死圆角。
 *
 * @param onClick null = 纯展示；非 null = 可点击。注意与旧 M3 版的差异：
 *   旧版签名是 `(() -> Unit)?` 但内部写 `onClick ?: {}`，null 时依然挂
 *   clickable，点击有水波纹却无动作。现统一为「null 即不挂」，
 *   与卡片的 `onClick: (() -> Unit)? = null` 一致。
 * @param contentColor 仅作语义标注，不注入 `LocalContentColor`——
 *   调用方的文本一律用 `BasicText` + 显式 `copy(color = …)`（项目规范），
 *   与实色卡片做法相同。13 个调用方文件均已显式取色。
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    cornerRadius: Dp = appRadius(),
    elevation: Dp = 0.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .then(
                if (elevation > 0.dp) {
                    Modifier.shadow(elevation, shape)
                } else {
                    Modifier
                },
            )
            .clip(shape)
            .background(containerColor)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = null,
                        indication = ripple(color = contentColor),
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            ),
    ) {
        content()
    }
}
