package io.legado.app.ui.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 间距标度：一律 4dp 栅格。
 *
 * 间距只有一套 4 的倍数，组件内外都用同一把尺子，
 * 所以界面看起来"整齐"是刻度统一的结果，不是逐个调出来的。
 * Legado 存量代码里 6dp / 9dp / 10dp / 20dp 混用，改成这里的值即可对齐。
 *
 * 用法：`padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md)`
 * 不要再写裸数字。
 */
object AppSpacing {

    /** 2dp——图标与文字之间 */
    val xxs = 2.dp

    /** 4dp——同一行内元素的极窄间隔 */
    val xs = 4.dp

    /** 8dp——标签内边距、相邻小控件 */
    val sm = 8.dp

    /** 12dp——卡片内紧凑行距 */
    val md = 12.dp

    /** 16dp——卡片内边距、页面左右留白（最常用） */
    val lg = 16.dp

    /** 20dp——分组之间的间隔 */
    val xl = 20.dp

    /** 24dp——大分组之间、弹窗内边距 */
    val xxl = 24.dp

    /** 32dp——页面级分隔 */
    val xxxl = 32.dp

    /** 页面左右安全边距 */
    val screenHorizontal: Dp = lg

    /** 列表项最小高度 */
    val listItemMinHeight: Dp = 48.dp

    /** 顶栏高度（M3 Small/Medium TopAppBar 规范 64dp） */
    val topBarHeight: Dp = 64.dp

    /** 底栏高度 */
    val bottomBarHeight: Dp = 56.dp
}
