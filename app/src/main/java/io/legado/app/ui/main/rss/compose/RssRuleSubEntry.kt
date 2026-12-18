package io.legado.app.ui.main.rss.compose

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.legado.app.R
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.widget.components.AppImage

/**
 * 订阅页网格首格的"规则订阅"入口。
 *
 * 对应 View 版挂在适配器上的头部条目（固定在首位，不参与搜索过滤与排序），
 * 图标是本地资源，因此不需要图片地址。
 *
 * 图标取应用默认启动图标 `@mipmap/ic_launcher`（「更换图标」设置里的默认档，
 * 不跟随用户当前选中的档位）：旧版的 `image_legado` 是 3.0 时期的应用 logo，
 * 与现在的默认图标已经不是同一套视觉。
 *
 * 这里走 [AppImage] 的占位图槽位：mipmap 在 Android 8.0 以上是自适应图标 XML
 * （不是 vector），`painterResource` 解不了；[AppImage] 与设置页的图标预览同口径，
 * 用 `ContextCompat.getDrawable` 取 Drawable 再交给 `AppDrawablePainter` 绘制，
 * 自适应图标与低版本回退的 PNG 都能画。
 */
@Composable
internal fun RssRuleSubEntry(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    RssGridCell(
        modifier = modifier,
        name = stringResource(R.string.rule_subscription),
        onClick = onClick,
        icon = {
            AppImage(
                modifier = Modifier.size(AppDimens.rssGridIconSize),
                model = null,
                contentDescription = null,
                placeholderRes = R.mipmap.ic_launcher,
                cornerRadius = AppDimens.rssGridIconCornerRadius,
            )
        },
    )
}
