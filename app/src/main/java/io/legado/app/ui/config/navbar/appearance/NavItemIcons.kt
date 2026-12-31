package io.legado.app.ui.config.navbar.appearance

import androidx.annotation.DrawableRes
import androidx.compose.animation.graphics.res.animatedVectorResource
import androidx.compose.animation.graphics.res.rememberAnimatedVectorPainter
import androidx.compose.animation.graphics.vector.AnimatedImageVector
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import io.legado.app.R

/**
 * 底栏语义图标（Material Symbols Rounded）。
 *
 * 底栏、侧栏、外观预览、图标设置页与图标库共用这里的映射，保证同一按键（首页 / 书架 /
 * 发现 / RSS / 我的）在所有入口取到的是同一枚图标；不再各自散落 `MsIcons.*`。
 *
 * 资源由 Google Material Symbols Rounded（wght 400、GRAD 0、opsz 24、Apache-2.0）的
 * 描边（FILL 0）与填充（FILL 1）矢量合成：未选中显示描边，选中切到填充，
 * 两态之间用 200ms `fillAlpha` 交叉淡化 + 填充轻微放大（0.9→1.0）过渡。
 * 其余页面图标从 `MsIcons` 取 Material Symbols 静态矢量；只有底栏这一组额外带选中态动画。
 */
@DrawableRes
internal fun navItemAnimatedRes(key: String): Int = when (key) {
    "homepage" -> R.drawable.ic_nav_home
    "bookshelf" -> R.drawable.ic_nav_menu_book
    "discovery", "explore" -> R.drawable.ic_nav_explore
    "rss" -> R.drawable.ic_nav_rss_feed
    "my" -> R.drawable.ic_nav_person
    else -> R.drawable.ic_nav_space_dashboard
}

/** 读取并缓存该按键对应的动画矢量（同一 key 重复组合不会重复解析 XML）。 */
@Composable
internal fun rememberNavItemVector(key: String): AnimatedImageVector =
    AnimatedImageVector.animatedVectorResource(navItemAnimatedRes(key))

/**
 * 底栏图标的静态形态（未选中的描边态），供不展示选中切换的列表项、设置页预览使用。
 * 返回值类型仍是 `ImageVector`，调用方直接传 `Icon(imageVector = ...)` 即可。
 */
@Composable
internal fun navItemIcon(key: String): ImageVector = rememberNavItemVector(key).imageVector

/**
 * 带动画的底栏图标：`selected` 变化时在描边态与填充态之间过渡。
 *
 * 首帧直接落在 `atEnd = selected` 对应状态，不做入场播放；只有选中态切换才触发动画，
 * 所以外观预览这类静态展示不会自己动起来。
 */
@Composable
internal fun NavItemAnimatedIcon(
    key: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    tint: Color = LocalContentColor.current,
) {
    Icon(
        painter = rememberAnimatedVectorPainter(rememberNavItemVector(key), atEnd = selected),
        contentDescription = contentDescription,
        modifier = modifier,
        tint = tint,
    )
}
