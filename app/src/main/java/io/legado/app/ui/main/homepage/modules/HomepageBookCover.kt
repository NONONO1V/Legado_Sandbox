package io.legado.app.ui.main.homepage.modules

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.legado.app.ui.widget.components.AppBookCover

/**
 * 首页书籍封面。
 *
 * 早期这里自己拼了一份 GlideImage + 竖排描边书名，和 [AppBookCover] 的取图优先级、
 * 兜底行为各走一套；现在统一委托给 [AppBookCover]，封面图集、HTML 模板封面、
 * 「总是使用默认封面」以及无封面的排版占位都由它一处决定。
 */
@Composable
fun HomepageBookCover(
    name: String,
    author: String,
    coverUrl: String?,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 8.dp,
    identity: String? = null,
) {
    AppBookCover(
        modifier = modifier,
        name = name,
        author = author,
        coverPath = coverUrl,
        galleryIdentity = identity,
        contentDescription = name,
        cornerRadius = cornerRadius,
    )
}
