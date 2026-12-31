package io.legado.app.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.material3.Shapes
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Material 3 设计令牌的**数值口径**（不依赖具体组件）。
 *
 * ## 为什么单独有这一层
 *
 * Compose 业务界面已切到 M3（见 `docs/project-rules/compose/material3.md`）：颜色读
 * `MaterialTheme.colorScheme`、排版读 `MaterialTheme.typography`、形状读 `MaterialTheme.shapes`、
 * 组件动效方案读 `MaterialTheme.motionScheme`（M3 1.5.0 起由 `MaterialTheme` 注入，
 * 全局默认 standard，底栏与分段列表经 [ExpressiveMotionTheme] 局部启用 expressive）。
 * 但**自绘动画**取不到组件内部使用的 spec，项目里此前用 [AppMotion]（统一口径的
 * 100/150/200/250ms + FastOutSlowIn）已经不符合 M3 的 Expressive 动效规范。
 *
 * 本文件把 M3 的动效与形状标度集中成一套令牌，供自绘动画与需要形状的场合统一取用；
 * 数值全部取自 M3 `MotionTokens` / `ShapeDefaults` 的公开规范，不在页面里散落魔法数字。
 *
 * ## 与存量令牌的关系
 *
 * - [AppMotion] 保留为**兼容别名**，字段指向本文件，避免一次性改断 5 处存量调用；
 *   新代码直接用 [M3Motion]。
 * - 颜色没有令牌常量：一律 `MaterialTheme.colorScheme.*`（动态色），见 material3.md §3。
 * - 排版常量见 [M3TypeScale]，经 `rememberAppTypography` 织入 `MaterialTheme.typography`。
 */
object M3Tokens {

    /** M3 形状标度：与 `MaterialTheme.shapes` 默认值同源（extraSmall 4 / small 8 / medium 16 / large 28 / extraLarge 48）。 */
    val Shapes: Shapes = androidx.compose.material3.Shapes()

    /**
     * M3 的 type scale 数值（sp）。
     *
     * 取自 Material 3 官方类型标度：`display` 57/64/36…、`headline` 32/40、`title` 22/28、
     * `body` 16/24、`label` 14/20。项目原来是 12/14/16/18/20/24/30/36，
     * 与 M3 档位对不上（尤其顶栏 titleLarge 18sp vs M3 22sp）。
     *
     * 这里只给**数值基准**，字体族仍由 `rememberAppTypography` 从 `LocalAppFonts` 注入，
     * 自定义字体的用户设置不受影响。
     */
    object TypeScale {
        val displayLarge = TextStyle(fontSize = 57.sp, lineHeight = 64.sp, fontWeight = FontWeight.Normal)
        val displayMedium = TextStyle(fontSize = 45.sp, lineHeight = 52.sp, fontWeight = FontWeight.Normal)
        val displaySmall = TextStyle(fontSize = 36.sp, lineHeight = 44.sp, fontWeight = FontWeight.Normal)
        val headlineLarge = TextStyle(fontSize = 32.sp, lineHeight = 40.sp, fontWeight = FontWeight.Normal)
        val headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.Normal)
        val headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Normal)
        val titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Normal)
        val titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
        val titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
        val bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Normal)
        val bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal)
        val bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal)
        val labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
        val labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
        val labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
    }
}

/**
 * Material 3 动效令牌。
 *
 * 时长与曲线取 M3 `MotionTokens` 的公开规范值：
 * - 时长：Short1=50 / Short2=100 / Short3=150 / Short4=200；Medium1=250 / Medium2=300 / Medium3=350 / Medium4=400；Long1=450…
 * - 曲线：standard（emphasized 的对称版，起步快收尾慢）、emphasized（更有张力的 expressive 曲线）、
 *   standardDecelerate（进入）、standardAccelerate（退出）。
 *
 * 组件自带动画（底栏、分段列表、Snackbar / BottomSheet 等）读 `MaterialTheme.motionScheme`，
 * 在这里另配不会生效；本对象只服务自绘动画，页面里从 `M3Motion` 取时长与曲线。
 */
object M3Motion {

    // ── 时长（毫秒）──
    const val DurationShort1 = 50
    const val DurationShort2 = 100
    const val DurationShort3 = 150
    const val DurationShort4 = 200
    const val DurationMedium1 = 250
    const val DurationMedium2 = 300
    const val DurationMedium3 = 350
    const val DurationMedium4 = 400
    const val DurationLong1 = 450
    const val DurationLong2 = 500
    const val DurationLong3 = 550
    const val DurationLong4 = 600

    // ── 曲线 ──
    /** 标准缓动：起步快、收尾稳，绝大多数状态变化 */
    val standard: Easing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)

    /** 标准减速：元素进入屏幕 */
    val standardDecelerate: Easing = CubicBezierEasing(0.0f, 0.0f, 0.0f, 1.0f)

    /** 标准加速：元素退出屏幕 */
    val standardAccelerate: Easing = CubicBezierEasing(0.3f, 0.0f, 1.0f, 1.0f)

    /** Emphasized：M3 Expressive 的主曲线，张力更强（进出都带过冲感） */
    val emphasized: Easing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)

    /** Emphasized 减速（进入） */
    val emphasizedDecelerate: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)

    /** Emphasized 加速（退出） */
    val emphasizedAccelerate: Easing = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)
}

/**
 * M3 间距标度（4dp 栅格）。
 *
 * Material 3 的 spacing token 就是 4dp 的整数倍；命名对齐 M3 的 scale 概念，
 * 数值与项目 [AppSpacing] 完全一致，保留同名常量供新代码使用。
 */
object M3Spacing {
    val xxs = 2.dp
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val xxxl = 32.dp
}
