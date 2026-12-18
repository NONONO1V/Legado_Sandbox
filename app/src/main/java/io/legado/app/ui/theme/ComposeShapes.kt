package io.legado.app.ui.theme

import android.content.Context
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.legado.app.constant.PreferKey
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ApplicationThemeManager
import io.legado.app.lib.theme.ThemeStateStore
import io.legado.app.lib.theme.UiCorner
import io.legado.app.utils.getPrefInt
import splitties.init.appCtx

/**
 * Compose 侧圆角令牌（theme-styles.md §7.2）。
 *
 * 圆角值统一取自 [UiCorner]，与 XML 侧的 `UiCorner.panelRounded` / `actionRadius` 同源，
 * 保证同一主题配置下 Compose 页面与 View 页面的圆角观感一致——这是"Compose 化后界面不像同一个 App"
 * 的主要来源，所以圆角不在 Compose 侧另设一套常量。
 *
 * 注意圆角随用户配置变化（`ui_panel_radius` / `ui_action_radius` 是主题资源），
 * 因此每次进入 composition 都重新换算，不做进程级缓存。
 */
@Composable
fun composePanelRadius(): Dp = rememberUiCornerDp { UiCorner.panelRadius(this) }

/** 按钮、标签、小控件的圆角，语义同 [UiCorner.actionRadius] */
@Composable
fun composeActionRadius(): Dp = rememberUiCornerDp { UiCorner.actionRadius(this) }

/** 分组面板 / 卡片容器形状 */
@Composable
fun composePanelShape(): RoundedCornerShape = RoundedCornerShape(composePanelRadius())

/** 按钮 / 标签形状 */
@Composable
fun composeActionShape(): RoundedCornerShape = RoundedCornerShape(composeActionRadius())

/**
 * 把 XML 侧的像素圆角换算成 Compose 的 [Dp]。
 *
 * @param radiusPx 以 Context 为接收者的取圆角函数，内部直接读主题资源
 */
@Composable
private fun rememberUiCornerDp(radiusPx: Context.() -> Float): Dp {
    val context = LocalContext.current
    val density = LocalDensity.current
    return remember(context, density) {
        with(density) { radiusPx(context).toDp() }
    }
}

// ── 主题圆角：方形 / 圆角 / 全圆三档 ──────────────────────────────
// 唯一真源是 M3ThemeRoles.themeRadiusRatio（存 0f / 0.5f / 1f），
// 「主题设置 → 全局圆角」的应用级偏好可覆盖它。UI 层统一读 [appRadius]，
// 后者已随本轮迁移删除。

/** 三档圆角对应的 Dp：方形 0、圆角 12（M3 medium 同阶）、全圆 20（等于胶囊半高） */
private val RadiusSquare = 0.dp
private val RadiusRounded = 12.dp
private val RadiusFull = 20.dp

/** 把任意历史比例吸附到三档之一：≤0.25 方、<0.75 圆角、否则全圆 */
private fun snapCorner(ratio: Float?): Dp = when {
    ratio == null -> RadiusRounded
    ratio <= 0.25f -> RadiusSquare
    ratio < 0.75f -> RadiusRounded
    else -> RadiusFull
}

/**
 * 当前生效的主题圆角（Dp），供 `RoundedCornerShape(appRadius())` 等用法取用。
 *
 * 覆盖优先级：应用级偏好 `PreferKey.themeRadius`（0/1/2 三档，-1 跟随主题）> 主题自身档位。
 * 版本键含 [ThemeStateStore.version] 与日夜状态，切主题后立即重算。
 */
@Composable
fun appRadius(): Dp {
    val isNight = AppConfig.isNightTheme
    val version = ThemeStateStore.version
    val themeId = ApplicationThemeManager.currentId(appCtx)
    val override = appCtx.getPrefInt(PreferKey.themeRadius, -1)
    return remember(version, isNight, themeId, override) {
        val themeRatio = ApplicationThemeManager.appM3Roles(isNight).themeRadiusRatio
        val effective = if (override in 0..2) override.toFloat() / 2f else themeRatio
        snapCorner(effective)
    }
}

/**
 * M3 `MaterialTheme.shapes` 的取值：三档圆角统一驱动 small / medium / large。
 *
 * 这样 `MaterialTheme.shapes.medium` 等原生读法自动跟随用户选的圆角档位，
 * 业务层直接用 M3 原生 shapes，不再另设一套形状令牌。
 */
@Composable
fun rememberAppShapes(): Shapes {
    val radius = appRadius()
    return remember(radius) {
        Shapes(
            small = RoundedCornerShape(radius),
            medium = RoundedCornerShape(radius),
            large = RoundedCornerShape(radius),
        )
    }
}
