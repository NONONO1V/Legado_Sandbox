package io.legado.app.ui.main.homepage

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.legado.app.domain.model.BookShelfState
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.pageSuccessColor
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Shuffle

/**
 * 书架状态角标图标（新版样式 `bookshelfIconStyle == 0`）。
 *
 * 在架 / 同名异作者 时，于书卡右上角展示 Check / Shuffle 角标。
 *
 * 取色不跟随页面主题，固定为「半透明黑 scrim + 白图标」：角标是叠在**封面图**上
 * 的图片叠加层，要的是与封面反差，不是与页面一致（与书架条目的未读角标不同，
 * 那个叠在卡片上，走 primary/onPrimary 语义对）。原来是按 `isNightTheme` 二选一
 * 纯白/纯黑底——深色封面遇上暗色主题时黑底黑图标整块看不见。
 *
 * 调用方通过 [modifier] 传入定位与外间距，例如 `Modifier.align(Alignment.TopEnd).padding(2.dp)`。
 * 原 6 个首页模块里这段逻辑完全一致，仅外层 padding 不同，故提取为共享 composable。
 */
@Composable
fun HomepageShelfStateIcon(
    shelfState: BookShelfState,
    modifier: Modifier = Modifier,
) {
    if (AppConfig.bookshelfIconStyle != 0) return
    val shelfIcon = when (shelfState) {
        BookShelfState.IN_SHELF -> Icons.Outlined.Check
        BookShelfState.SAME_NAME_AUTHOR -> Icons.Outlined.Shuffle
        else -> null
    }
    if (shelfIcon == null) return
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(ScrimColor)
            .padding(AppSpacing.xxs),
    ) {
        Icon(imageVector = shelfIcon, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color.White)
    }
}

/** 图片叠加层 scrim：55% 黑压在任何封面上都能衬住白图标 */
private val ScrimColor: Color = Color.Black.copy(alpha = 0.55f)

/**
 * 书架状态小绿点（经典样式 `bookshelfIconStyle == 1`）。
 *
 * 与 [HomepageShelfStateIcon]（新版角标）是同一语义的两种样式，按用户开关二选一。
 * 原为 5 个首页模块各写一遍 `Color(0xFF4CAF50)` + 6dp 圆点，提取到此并改走
 * [pageSuccessColor]（theme 层早已收口的成功色出口，见 CommonPageColors）。
 *
 * 调用方传入定位与外间距：`Modifier.padding(end = 3.dp)` 即旧版「圆点 + 3dp 间距」。
 */
@Composable
fun HomepageShelfStateDot(
    shelfState: BookShelfState,
    modifier: Modifier = Modifier,
) {
    if (AppConfig.bookshelfIconStyle != 1) return
    if (shelfState != BookShelfState.IN_SHELF &&
        shelfState != BookShelfState.SAME_NAME_AUTHOR
    ) {
        return
    }
    Box(
        modifier = modifier
            .size(6.dp)
            .clip(CircleShape)
            .background(pageSuccessColor()),
    )
}
