package io.legado.app.ui.widget.components

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.material3.ripple
import androidx.compose.ui.graphics.Color

/**
 * 点击反馈入口——**已改为委托 Material 3 原生 ripple / state layer**（M3 令牌口径）。
 *
 * ## 为什么这样改
 *
 * 项目现行规范是 M3（见 `docs/project-rules/compose/material3.md` §6）：点击反馈一律走 M3
 * 默认 state layer / ripple，不再自绘。此前这里用 foundation 的 [IndicationNodeFactory] 自绘
 * 一层按下态色块（靠 [AppMotion] 淡入淡出）；自绘的原因当时是「material3 1.4
 * 的 ripple 取 LocalContentColor、默认黑色，近黑主色下看不见」——那是**项目禁止引 M3 导入**
 * 的旧约束下的产物，M3 反转后该约束已不存在。
 *
 * 现在直接委派 M3 的 [ripple]（公开 API、`@Stable`、非 Composable，返回
 * [IndicationNodeFactory]），于是：
 * - 所有存量调用点（`m3PressIndication(color)` 共 100+ 处）**零改动**即获得 M3 原生
 *   ripple：按压波纹 + hover/focus/dragged state layer，alpha 走 M3 `RippleDefaults.RippleAlpha`；
 * - 颜色仍取调用方传入的 `color`（各组件的前景 / 内容色），符合 M3「ripple 颜色取组件内容色」；
 * - 新代码应直接用 M3 组件默认反馈或 `ripple()`，不要再走这个兼容入口。
 *
 * ## 参数兼容
 *
 * [pressedAlpha] 保留仅为兼容旧调用签名（旧自绘实现的按下态不透明度），**不再生效**：
 * M3 state layer 的 alpha 由 [ripple] 按 `RippleDefaults.RippleAlpha` 统一决定，不再由调用方指定。
 */
internal fun m3PressIndication(
    color: Color,
    @Suppress("UNUSED_PARAMETER") pressedAlpha: Float = 0.18f,
): IndicationNodeFactory = ripple(color = color)
