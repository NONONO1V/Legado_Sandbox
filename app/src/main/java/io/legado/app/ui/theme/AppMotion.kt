package io.legado.app.ui.theme

import androidx.compose.animation.core.Easing

/**
 * 动效标度——**兼容别名**，数值已切到 Material 3 口径。
 *
 * 项目现行规范是 Material 3（见 `docs/project-rules/compose/material3.md`），
 * 动效时长与曲线取 M3 `MotionTokens`，不再是 100/150/200/250ms + FastOutSlowIn。
 * 本对象保留旧字段名，让存量调用（抽屉 / 按压反馈 /
 * `MainThemeFade` / `WelcomeScreen`）无需一次性改动即可跟到 M3 数值；
 * **新代码直接用 [M3Motion]，不要用这里的旧名**。
 *
 * 字段映射（旧名 → M3 值）：
 * - FAST(100) → [M3Motion.DurationShort2]
 * - SHORT(150) → [M3Motion.DurationShort3]
 * - NORMAL(200) → [M3Motion.DurationShort4]
 * - SLOW(250) → [M3Motion.DurationMedium1]
 * - enterEasing → [M3Motion.standardDecelerate]（进入：减速）
 * - standardEasing → [M3Motion.standard]（通用：标准缓动）
 */
object AppMotion {

    /** 极短反馈 → M3 Short2（100ms） */
    const val FAST = M3Motion.DurationShort2

    /** 出现 / 消失、按下态 → M3 Short3（150ms） */
    const val SHORT = M3Motion.DurationShort3

    /** 尺寸、位置、展开收起 → M3 Short4（200ms） */
    const val NORMAL = M3Motion.DurationShort4

    /** 弹窗、页面级转场 → M3 Medium1（250ms） */
    const val SLOW = M3Motion.DurationMedium1

    /** 进入曲线：M3 standardDecelerate */
    val enterEasing: Easing = M3Motion.standardDecelerate

    /** 通用曲线：M3 standard */
    val standardEasing: Easing = M3Motion.standard
}
