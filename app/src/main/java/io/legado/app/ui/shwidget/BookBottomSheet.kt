package io.legado.app.ui.shwidget
import androidx.compose.material3.Icon
import io.legado.app.ui.theme.AppIcons
import androidx.compose.foundation.layout.size

import androidx.compose.material3.MaterialTheme

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.data.entities.SearchBook
import io.legado.app.domain.model.BookShelfState
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.theme.MsIcons
import io.legado.app.ui.widget.components.M3Sheet
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.widget.components.AppBookCover
import io.legado.app.utils.splitNotBlank
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.TextButton

/**
 * 书籍底部弹窗
 *
 * 长按书籍时从底部弹出，显示书籍信息和操作按钮。
 * 可用于首页、发现界面、搜索界面等。
 *
 * 用 M3 原生组件实现：面板是底部面板（无标题栏，`title = null`；状态栏/手势条避让、
 * 灰阶，内容区由本组件自行加 `verticalScroll`），按钮是带前置图标的原生 Button，
 * 文字一律 [BasicText] + 语义令牌，不再依赖 Material。
 *
 * @param show 是否显示弹窗
 * @param book 书籍信息
 * @param shelfState 书籍在书架中的状态
 * @param onDismiss 关闭弹窗的回调
 * @param onAddToShelf 加入书架的回调
 * @param onShowInfo 查看书籍详情的回调
 * @param isRssArticle 是否为 RSS 订阅源文章（true 时显示"加入收藏"/"查看内容"）
 * @param onAddToFavorites 加入 RSS 收藏的回调
 * @param onViewContent 查看 RSS 内容的回调
 */
@Composable
fun BookBottomSheet(
    show: Boolean,
    book: SearchBook?,
    shelfState: BookShelfState,
    onDismiss: () -> Unit,
    onAddToShelf: (SearchBook) -> Unit,
    onShowInfo: (SearchBook) -> Unit,
    isRssArticle: Boolean = false,
    onAddToFavorites: ((SearchBook) -> Unit)? = null,
    onViewContent: ((SearchBook) -> Unit)? = null,
) {
    // 预先获取字符串资源，避免在 onClick 中调用 stringResource
    val addedToBookshelfMsg = stringResource(R.string.added_to_bookshelf, book?.name ?: "")
    val alreadyInBookshelfText = stringResource(R.string.already_in_bookshelf)
    val addToBookshelfText = stringResource(R.string.add_to_bookshelf)
    val addToFavoritesText = stringResource(R.string.add_to_favorites)
    val viewDetailsText = stringResource(R.string.view_details)
    val viewContentText = stringResource(R.string.view_content)

    M3Sheet(
        show = show && book != null,
        onDismissRequest = onDismiss,
        title = null,
    ) {
        // 底部面板仅在 show=true（即 book 非空）时才渲染内容，此处断言安全
        val book = book!!
        val context = LocalContext.current

        // M3Sheet 的内容区只是普通 Column，不自带滚动：简介较长时会超出屏高被裁剪且无法滑动，
        // 因此这里由内容自己加 verticalScroll（与 NavBarAppearanceSheet 同一口径）。
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.lg),
        ) {
            // 书籍信息区域
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = AppSpacing.sm),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
            ) {
                // 封面：Compose 版 [AppBookCover]，取图优先级与旧 View 版 `CoverImageView` 一致
                // （图集 → HTML 模板 → 默认封面 → 真实图片 → 兜底叠书名）。
                // SearchBook 的图集身份口径照抄旧 View 版 `load(SearchBook)`：
                // bookUrl|origin|name|author 拼串，别只传 bookUrl（书籍是 bookUrl，两套不一样）
                AppBookCover(
                    modifier = Modifier
                        .width(90.dp)
                        .height(120.dp),
                    name = book.name,
                    author = book.author,
                    coverPath = book.coverUrl,
                    galleryIdentity = listOf(
                        book.bookUrl,
                        book.origin,
                        book.name,
                        book.author,
                    ).joinToString("|"),
                    contentDescription = book.name,
                    sourceOrigin = book.origin,
                    cornerRadius = 8.dp,
                    loadOnlyWifi = AppConfig.loadCoverOnlyWifi,
                )

                // 书籍基本信息
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .align(Alignment.Top),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    // 书名
                    Text(
                        text = book.name,
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontFamily = LocalAppFonts.current.body,
                            fontWeight = FontWeight.Bold,
                        ),
                    )

                    // 作者
                    if (book.author.isNotBlank()) {
                        Text(
                            text = stringResource(R.string.author_show, book.author),
                            style = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontFamily = LocalAppFonts.current.body,
                            ),
                        )
                    }

                    // 书架状态提示
                    if (shelfState == BookShelfState.IN_SHELF) {
                        Text(
                            text = "✓ ${stringResource(R.string.already_in_bookshelf)}",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.primary,
                                fontFamily = LocalAppFonts.current.body,
                                fontWeight = FontWeight.Medium,
                            ),
                        )
                    } else if (shelfState == BookShelfState.SAME_NAME_AUTHOR) {
                        Text(
                            text = "! ${stringResource(R.string.same_name_book_in_shelf)}",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.primary,
                                fontFamily = LocalAppFonts.current.body,
                                fontWeight = FontWeight.Medium,
                            ),
                        )
                    }
                }
            }

            // 分隔线
            HorizontalDivider(modifier = Modifier.padding(vertical = AppSpacing.md))

            // 详细信息区域
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                // 分类（带外框）
                val kindText = book.kind
                if (!kindText.isNullOrEmpty()) {
                    CategoryRow(label = stringResource(R.string.category), value = kindText)
                }

                // 字数
                val wordCountText = book.wordCount
                if (!wordCountText.isNullOrEmpty()) {
                    InfoRow(label = stringResource(R.string.words), value = wordCountText)
                }

                // 最新章节
                val latestChapterText = book.latestChapterTitle
                if (!latestChapterText.isNullOrEmpty()) {
                    InfoRow(label = stringResource(R.string.latest_chapter), value = latestChapterText)
                }

                // 来源
                if (book.originName.isNotBlank()) {
                    InfoRow(
                        label = if (isRssArticle) stringResource(R.string.rss_source) else stringResource(R.string.book_source),
                        value = book.originName,
                    )
                }
            }

            // 简介
            val introText = book.intro
            if (!introText.isNullOrEmpty()) {
                val trimmedIntro = introText.trim()
                if (trimmedIntro.isNotBlank()) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = AppSpacing.md))

                    Text(
                        text = stringResource(R.string.intro),
                        style = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontFamily = LocalAppFonts.current.body,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = trimmedIntro,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = LocalAppFonts.current.body,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.lg))

            // 操作按钮区域
            if (isRssArticle) {
                // RSS 文章专用按钮
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = AppSpacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
                ) {
                    // 加入收藏按钮
                    TextButton(
                        onClick = {
                            onAddToFavorites?.invoke(book)
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(imageVector = MsIcons.Add, contentDescription = addToFavoritesText, modifier = Modifier.size(AppIcons.md))
                        Spacer(modifier = Modifier.width(AppSpacing.xs))
                        Text(text = addToFavoritesText, maxLines = 1)
                    }

                    // 查看内容按钮
                    TextButton(
                        onClick = {
                            onViewContent?.invoke(book)
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(imageVector = MsIcons.Info, contentDescription = viewContentText, modifier = Modifier.size(AppIcons.md))
                        Spacer(modifier = Modifier.width(AppSpacing.xs))
                        Text(text = viewContentText, maxLines = 1)
                    }
                }
            } else {
                // 书籍操作按钮
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = AppSpacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
                ) {
                    // 加入书架按钮
                    TextButton(
                        onClick = {
                            onAddToShelf(book)
                            Toast.makeText(context, addedToBookshelfMsg, Toast.LENGTH_SHORT).show()
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(imageVector = MsIcons.Add, contentDescription = addToBookshelfText, modifier = Modifier.size(AppIcons.md))
                        Spacer(modifier = Modifier.width(AppSpacing.xs))
                        Text(
                            text = if (shelfState == BookShelfState.IN_SHELF) {
                                alreadyInBookshelfText
                            } else {
                                addToBookshelfText
                            },
                            maxLines = 1,
                        )
                    }

                    // 查看详情按钮
                    TextButton(
                        onClick = {
                            onShowInfo(book)
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(imageVector = MsIcons.Info, contentDescription = viewDetailsText, modifier = Modifier.size(AppIcons.md))
                        Spacer(modifier = Modifier.width(AppSpacing.xs))
                        Text(text = viewDetailsText, maxLines = 1)
                    }
                }
            }
        }
    }
}

/**
 * 信息行组件
 * 显示标签和值，适配主题颜色
 */
@Composable
private fun InfoRow(
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
        Text(
            text = "$label:",
            style = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = LocalAppFonts.current.body,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
            softWrap = false,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = LocalAppFonts.current.body,
            ),
            modifier = Modifier.weight(1f),
            maxLines = Int.MAX_VALUE,
            softWrap = true,
        )
    }
}

/**
 * 分类行组件（带外框）
 * 显示分类标签和值，每个分类值单独有外框样式
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryRow(
    label: String,
    value: String,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
        // 标签
        Text(
            text = "$label:",
            style = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = LocalAppFonts.current.body,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
            softWrap = false,
        )
        // 分类值（每个单独有外框）
        // 使用 splitNotBlank 方法分隔分类值（与书架标签一致，使用逗号和换行符）
        val categories = value.splitNotBlank(",", "\n")
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
        ) {
            for (category in categories) {
                Text(
                    text = category,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = LocalAppFonts.current.body,
                    ),
                    modifier = Modifier
                        .background(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp),
                        )
                        .border(
                            width = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(8.dp),
                        )
                        .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                    maxLines = Int.MAX_VALUE,
                    softWrap = true,
                )
            }
        }
    }
}
