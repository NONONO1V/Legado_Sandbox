package io.legado.app.ui.book.info.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.data.entities.SearchBook
import io.legado.app.domain.model.BookShelfState
import io.legado.app.help.book.BookshelfMatcher
import io.legado.app.ui.book.explore.compose.ExploreShowListItem
import io.legado.app.ui.book.info.BookInfoViewModel
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.shwidget.BookBottomSheet
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.theme.iconTintMuted
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Refresh

/**
 * 作者其他作品区（旧 `ll_author_other_works`：信息面板与简介区之后、底部弹性占位之前）。
 *
 * 结构逐值复刻旧 XML：
 * - 标题行 48dp（`marginTop 16dp` + `paddingStart/End 8dp`）：「作者其他作品」15sp 加粗 +
 *   32dp 刷新键（旧 `iv_author_other_works_refresh`，Loading 时禁用）；
 * - 四态渲染（旧 `showAuthorOtherWorks`）：Idle / Loading 走 13sp 状态行（旧
 *   `tv_author_other_works_state`）；Empty / Error 用内联空态布局（刷新/重试按钮接
 *   [onRefresh]）；Success 显条目列表。
 *
 * **列表为何不是 LazyColumn**：本区嵌在 [BookInfoScreen] 内容列的 `verticalScroll` 里，
 * LazyColumn 会被以无穷高测量直接抛异常（「Vertically scrollable component was measured
 * with an infinity maximum height constraints」）。旧 RV 本就
 * `nestedScrollingEnabled = false` 全展开，plain Column + forEach 行为等价，作者作品量级
 * （通常个位数~数十条）无性能问题。计划文档该条已按此更正。
 *
 * **条目复用**：[ExploreShowListItem]（发现页列表条目，同款 `item_search` 布局：封面 +
 * 书名/作者/分类/最新章节/简介，含书架角标与绿点）。
 *
 * **长按弹窗声明式化**（旧宿主 `updateBookSheetView()` 手工 add/removeView ComposeView 的
 * 替代）：区块内局部 state 持 `sheetBook` + `sheetShelfState`，直接组合共享组件
 * [BookBottomSheet]（底部面板自绘 Dialog，挂载位置无关）；onDestroy 里的 ComposeView
 * 泄漏清理随之不再需要（阶段 0 重写宿主时已移除）。
 *
 * @param visible 区块整体可见性（Controller 按配置开关 + 本地书 + 作者为空算好）
 * @param state 四态状态（宿主 observe `authorOtherWorksData` 后经 Controller 桥接）
 * @param onRefresh 刷新（宿主转 `viewModel.searchAuthorOtherWorks()`）
 * @param onShowBookInfo 点条目 / 弹窗「查看详情」：宿主走 `jumpToBookInfo`（MAX_STACK_DEPTH 淘汰）
 * @param onAddToShelf 弹窗「加入书架」：宿主转 `viewModel.addAuthorOtherWorkToBookshelf`
 * @param getShelfState 条目书架态查询（Controller 转发 ViewModel），点条目/组合时读取
 */
@Composable
fun BookInfoAuthorOtherWorksSection(
    visible: Boolean,
    state: BookInfoViewModel.AuthorOtherWorksState,
    onRefresh: () -> Unit,
    onShowBookInfo: (SearchBook) -> Unit,
    onAddToShelf: (SearchBook) -> Unit,
    getShelfState: (SearchBook) -> BookShelfState,
    modifier: Modifier = Modifier,
) {
    if (!visible) return

    // 长按弹窗局部状态（旧宿主 showBookSheet + selectedBook / selectedBookShelfState）。
    // remember 在 visible 提前返回之后：区块隐藏时不可能触发长按，无需保留
    var sheetBook by remember { mutableStateOf<SearchBook?>(null) }
    var sheetShelfState by remember { mutableStateOf(BookShelfState.NOT_IN_SHELF) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            // 旧 ll_author_other_works：左右 8dp + 底部 8dp（背景色由内容列统一铺，见
            // BookInfoContent 的 MaterialTheme.colorScheme.background，故这里不带 background）
            .padding(horizontal = 8.dp)
            .padding(bottom = 8.dp),
    ) {
        // ── 标题行（旧 48dp LinearLayout：15sp 加粗标题 + 32dp 刷新键）──
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp)
                .height(48.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.book_author_other_works),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge.copy(
                    // 旧 tv 标题 15sp（字号标度无 15sp 档，就地覆写，同探索页
                    // 13sp/11sp 两档非标称值的处理）
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontFamily = LocalAppFonts.current.heading,
                ),
                maxLines = 1,
            )
            // 旧 ivAuthorOtherWorksRefresh.isEnabled = state !is Loading；旧 ImageButton 32×32dp
            IconButton(
                onClick = onRefresh,
                enabled = state !is BookInfoViewModel.AuthorOtherWorksState.Loading,
                modifier = Modifier.size(32.dp),
            ) {
                // 旧 app:tint="@color/tv_text_summary"；旧图标 24dp（ImageButton padding 5dp 内 fitCenter）
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = stringResource(R.string.refresh),
                    tint = iconTintMuted(),
                    modifier = Modifier.size(AppIcons.lg),
                )
            }
        }
        // ── 四态渲染（旧 showAuthorOtherWorks）──
        when (state) {
            BookInfoViewModel.AuthorOtherWorksState.Idle ->
                AuthorOtherWorksStateLine(stringResource(R.string.book_author_other_works_idle))

            BookInfoViewModel.AuthorOtherWorksState.Loading ->
                AuthorOtherWorksStateLine(stringResource(R.string.book_author_other_works_loading))

            BookInfoViewModel.AuthorOtherWorksState.Empty -> run {
                val emptyModifier: Modifier = Modifier.fillMaxWidth()
                val emptyIcon: (@Composable () -> Unit)? = null
                val emptyTitle: String? = stringResource(R.string.book_author_other_works_empty)
                val emptyDescription: String? = null
                val emptyTitleColor: Color? = null
                val emptyActions: (@Composable () -> Unit)? = {
                    TextButton(onClick = onRefresh, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.refresh)) }
                }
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

            is BookInfoViewModel.AuthorOtherWorksState.Error -> run {
                val emptyModifier: Modifier = Modifier.fillMaxWidth()
                val emptyIcon: (@Composable () -> Unit)? = {
                    Icon(imageVector = Icons.Outlined.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                }
                val emptyTitle: String? = stringResource(R.string.book_author_other_works_error, state.message)
                val emptyDescription: String? = null
                val emptyTitleColor: Color? = MaterialTheme.colorScheme.error
                val emptyActions: (@Composable () -> Unit)? = {
                    TextButton(onClick = onRefresh, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.retry)) }
                }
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

            is BookInfoViewModel.AuthorOtherWorksState.Success ->
                AuthorOtherWorksList(
                    books = state.books,
                    getShelfState = getShelfState,
                    onBookClick = onShowBookInfo,
                    onBookLongClick = { book ->
                        // 旧 onBookLongClick：记下选中书与书架态后拉起底部弹窗。
                        // 书架态在点击时即时查（旧 adapter  bind 时同款读取）
                        sheetBook = book
                        sheetShelfState = getShelfState(book)
                    },
                )
        }
    }

    BookBottomSheet(
        show = sheetBook != null,
        book = sheetBook,
        shelfState = sheetShelfState,
        onDismiss = { sheetBook = null },
        onAddToShelf = onAddToShelf,
        onShowInfo = onShowBookInfo,
    )
}

/**
 * Idle / Loading 状态行（旧 `tv_author_other_works_state`：13sp + `tv_text_summary`，
 * `marginTop 8dp` + 上下 6dp 内边距）。
 */
@Composable
private fun AuthorOtherWorksStateLine(
    text: String,
    modifier: Modifier = Modifier,
) {

    Text(
        text = text,
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .padding(vertical = 6.dp),
        style = MaterialTheme.typography.bodySmall.copy(
            // 旧状态行 13sp（字号标度无 13sp 档，就地覆写）
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontFamily = LocalAppFonts.current.body,
        ),
    )
}

/**
 * 作品条目列表（旧 `rv_author_other_works` + `SearchAdapter`）。
 *
 * 书架态一次性按 [books] 算好：[BookshelfMatcher.version] 是 Compose 侧指定的重组触发源
 * （该对象文档口径「Compose 体系通过 version 触发重组」），加入书架后 version 自增 →
 * 本段重组合 → 全部条目重查书架态（角标/绿点即时刷新，比旧 adapter 不主动刷新更进一步）。
 */
@Composable
private fun AuthorOtherWorksList(
    books: List<SearchBook>,
    getShelfState: (SearchBook) -> BookShelfState,
    onBookClick: (SearchBook) -> Unit,
    onBookLongClick: (SearchBook) -> Unit,
    modifier: Modifier = Modifier,
) {
    val matcherVersion by BookshelfMatcher.version.collectAsStateWithLifecycle()
    val shelfStates = remember(books, matcherVersion) {
        books.associateWith { getShelfState(it) }
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            // 旧 rv marginTop 8dp
            .padding(top = 8.dp),
    ) {
        books.forEach { book ->
            ExploreShowListItem(
                book = book,
                shelfState = shelfStates[book] ?: BookShelfState.NOT_IN_SHELF,
                onBookClick = { onBookClick(book) },
                onBookLongClick = { onBookLongClick(book) },
            )
        }
    }
}
