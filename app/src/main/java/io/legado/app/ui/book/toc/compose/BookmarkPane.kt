package io.legado.app.ui.book.toc.compose

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import io.legado.app.R
import io.legado.app.ui.book.bookmark.BookmarkItem
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.widget.components.VerticalScrollbar
import io.legado.app.ui.widget.components.navigationBarBottomInset
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.layout.padding

/**
 * 目录页第 2 页：书签列表。
 *
 * 照旧 `fragment_bookmark.xml` + `BookmarkAdapter`：条目直接复用所有书签页的
 * [BookmarkItem]（同一份 `item_bookmark` 形态）；点击跳章**不写** `chapterChanged`
 * （旧 `onClick` 只有 `index` + `chapterPos`），长按弹 `BookmarkDialog` 编辑。
 *
 * 本页**没有**底栏——旧版底栏属于 ChapterListFragment，书签页没有（故不挂
 * 页面 `Scaffold` 的 `bottomBar`，只在内容底部留导航条 inset）。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BookmarkPane(
    controller: TocController,
    actions: TocActions,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val bookmarks = controller.bookmarks

    // 数据查询：书 / 搜索词 / 三个搜索范围开关变化时重查（flow 常驻收集）
    LaunchedEffect(controller.book, controller.searchKey, controller.bookmarksVersion) {
        controller.loadBookmarks(controller.searchKey)
    }

    // 数据到位后滚到当前章（旧 `upBookmark` 里 collect 到就 `scrollToPositionWithOffset`）
    LaunchedEffect(bookmarks) {
        if (bookmarks.isNotEmpty()) {
            listState.scrollToItem(controller.currentBookmarkPosition(bookmarks))
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (bookmarks.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                run {
                    val emptyModifier: Modifier = Modifier
                    val emptyIcon: (@Composable () -> Unit)? = null
                    val emptyTitle: String? = stringResource(R.string.empty)
                    val emptyDescription: String? = null
                    val emptyTitleColor: Color? = null
                    val emptyActions: (@Composable () -> Unit)? = null
                    Column(
                        modifier = emptyModifier.padding(horizontal = AppSpacing.xxl, vertical = AppSpacing.xxl),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        if (emptyIcon != null) {
                            Box(modifier = Modifier.padding(bottom = AppSpacing.lg)) {
                                emptyIcon()
                            }
                        }
                        if (emptyTitle != null) {
                            Text(
                                text = emptyTitle,
                                style = MaterialTheme.typography.titleMedium.copy(textAlign = TextAlign.Center),
                                color = emptyTitleColor ?: MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        if (emptyTitle != null && emptyDescription != null) {
                            Spacer(modifier = Modifier.height(AppSpacing.sm))
                        }
                        if (emptyDescription != null) {
                            Text(
                                text = emptyDescription,
                                style = MaterialTheme.typography.bodyMedium.copy(textAlign = TextAlign.Center),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (emptyActions != null) {
                            Spacer(modifier = Modifier.height(AppSpacing.lg))
                            emptyActions()
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = listState,
                contentPadding = PaddingValues(bottom = navigationBarBottomInset),
            ) {
                itemsIndexed(bookmarks, key = { _, bookmark -> bookmark.time }) { index, bookmark ->
                    BookmarkItem(
                        bookmark = bookmark,
                        onClick = { controller.onBookmarkClick(bookmark) },
                        onLongClick = { actions.onBookmarkLongClick(bookmark) },
                    )
                    if (index < bookmarks.lastIndex) {
                        // 复用的 BookmarkItem 自身 padding 是 sm(8dp)，分隔线跟着同值起步才与
                        // 文字左缘对齐；lg(16dp) 会让线凭空缩进去 8dp。
                        HorizontalDivider(modifier = Modifier.padding(start = AppSpacing.sm))
                    }
                }
            }
            VerticalScrollbar(
                state = listState,
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
    }
}
