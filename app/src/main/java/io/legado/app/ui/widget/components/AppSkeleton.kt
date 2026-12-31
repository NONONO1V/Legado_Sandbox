package io.legado.app.ui.widget.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.legado.app.ui.theme.LegadoTheme

/**
 * 骨架屏（加载占位）基础件，观感对齐 TiebaLite 的占位呼吸动效：
 * - 占位色：`onSurface` 10% 叠在 `surface` 上，随动态配色自适应明暗
 * - 动效：600ms 一次、延迟 200ms、Reverse 往复的透明度呼吸（不是整块扫光 shimmer）
 * - 形状：默认取 `MaterialTheme.shapes.small`，与卡片/搜索框同一套形状标度
 *
 * ## 用法
 * 整个骨架屏包在一个 [AppSkeleton] 里共用同一条动画（避免每块占位各起一个动画），
 * 内部用 [SkeletonBox] 按真实条目的尺寸摆位：
 * ```kotlin
 * AppSkeleton {
 *     Column {
 *         SkeletonBox(Modifier.fillMaxWidth(0.7f).height(16.dp))
 *         Spacer(Modifier.height(8.dp))
 *         Row { SkeletonBox(Modifier.size(40.dp), CircleShape); ... }
 *     }
 * }
 * ```
 *
 * 注意：骨架只在「内容尚未到达」时替代空列表/转圈，不要叠在已有内容上；
 * 真实内容出现后直接用条件分支切换即可，加载指示器仍用 [AppLoadingIndicator]。
 */

/** 当前骨架屏的呼吸透明度；未包在 [AppSkeleton] 内时恒为 1f（静态占位） */
private val LocalAppSkeletonAlpha = compositionLocalOf { 1f }

/**
 * 骨架屏动效宿主：提供一个共享的呼吸透明度并注入给内部所有 [SkeletonBox]。
 * 同一屏只放一个即可。
 */
@Composable
fun AppSkeleton(content: @Composable () -> Unit) {
    val transition = rememberInfiniteTransition(label = "AppSkeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = 600,
                delayMillis = 200,
                easing = FastOutSlowInEasing,
            ),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "AppSkeletonAlpha",
    )
    CompositionLocalProvider(
        LocalAppSkeletonAlpha provides alpha,
        content = content,
    )
}

/**
 * 单块骨架占位。尺寸完全由 [modifier] 决定（高度/宽度/圆角形状）。
 *
 * @param modifier 尺寸与布局
 * @param shape 形状，默认 `MaterialTheme.shapes.small`（M3 默认 8dp）
 */
@Composable
fun SkeletonBox(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.small,
) {
    val pulseAlpha = LocalAppSkeletonAlpha.current
    val color = MaterialTheme.colorScheme.onSurface
        .copy(alpha = 0.10f)
        .compositeOver(MaterialTheme.colorScheme.surface)
    Box(
        modifier = modifier
            .graphicsLayer { alpha = pulseAlpha }
            .background(color = color, shape = shape),
    )
}

/**
 * 通用「封面 + 文字行」列表条目骨架（书源结果、发现列表、搜索结果的通用形）。
 * 贴合 [ExploreShowListItem] 的量级：80×110dp 封面、右侧名称/作者/标签/简介四行。
 */
@Composable
fun BookListItemSkeleton(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        SkeletonBox(
            modifier = Modifier.size(width = 80.dp, height = 110.dp),
            shape = RoundedCornerShape(12.dp),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 16.dp),
        ) {
            SkeletonBox(
                modifier = Modifier
                    .fillMaxWidth(0.62f)
                    .height(18.dp),
            )
            Spacer(Modifier.height(10.dp))
            SkeletonBox(
                modifier = Modifier
                    .fillMaxWidth(0.36f)
                    .height(12.dp),
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(3) {
                    SkeletonBox(modifier = Modifier.size(width = 40.dp, height = 16.dp))
                }
            }
            Spacer(Modifier.height(10.dp))
            SkeletonBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp),
            )
            Spacer(Modifier.height(6.dp))
            SkeletonBox(
                modifier = Modifier
                    .fillMaxWidth(0.84f)
                    .height(12.dp),
            )
        }
    }
}

// ── 预览（§10.1 强制）────────────────────────────────────────

@Preview(showBackground = true)
@Composable
private fun AppSkeletonPreview() {
    LegadoTheme {
        AppSkeleton {
            Column {
                repeat(3) {
                    BookListItemSkeleton()
                }
            }
        }
    }
}
