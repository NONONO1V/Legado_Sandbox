package io.legado.app.ui.book.toc.compose

import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import io.legado.app.ui.theme.appRadius
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.data.entities.BookChapter
import io.legado.app.help.book.isLocal
import androidx.compose.material3.ripple
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.theme.pageAccentColor
import io.legado.app.ui.widget.components.VerticalScrollbar
import io.legado.app.ui.widget.components.navigationBarBottomInset
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Upload

/**
 * 渐进加载「首查为空」时的延迟重试时长。
 *
 * 旧 `ChapterListFragment.initBook`：数据库还没落库时（渐进加载刚发起）首次查询会得到空列表，
 * 于是等 2 秒再查一次。这里与它同值。
 */
private const val ChapterRetryDelayMs = 2_000L

/**
 * 目录页第 1 页：章节列表。
 *
 * 形态照旧 `fragment_chapter_list.xml` + `ChapterListAdapter`：
 * - `LazyColumn` 替 RecyclerView，滚动条用自绘 `VerticalScrollbar`（旧版是
 *   `FastScrollRecyclerView` + `VerticalDivider` itemDecoration，这里把分隔线直接画在条目之间）；
 * - 卷折叠状态由 `TocController.collapsedVolumes` 持有并**按书持久化**（旧版散在
 *   Adapter 的 `fullItems` / `collapsedVolumes` / `applyFilter()` 里，且不保存）；
 *   过滤仍是 Controller 的纯函数，本页只负责点击转发与绘制；
 * - 底部「当前章节 / 跳顶 / 跳底」栏**只在本页**（旧版它属于 ChapterListFragment，
 *   书签页没有）——故不挂页面 `Scaffold` 的 `bottomBar`。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChapterListPane(
    controller: TocController,
    actions: TocActions,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var autoScrolled by rememberSaveable { mutableStateOf(false) }

    val collapsedVolumes = controller.collapsedVolumes
    val visible = remember(controller.chapters, controller.searchKey, collapsedVolumes) {
        controller.visibleChapters(collapsedVolumes)
    }
    // 卷 → 该卷下是否有章节：用 Controller 的同口径计算（结果一致，避免两处各写一遍）
    val volumesWithChapters = remember(controller.fullChapters) {
        controller.currentVolumeIndexes().toSet()
    }

    // 数据查询：书 / 搜索词 / 刷新请求变化时重查；渐进加载首查为空时延迟重试一次
    LaunchedEffect(controller.book, controller.searchKey, controller.chaptersReloadToken) {
        controller.loadChapters(controller.searchKey)
        if (controller.chapters.isEmpty() && controller.book?.isLocal != true) {
            delay(ChapterRetryDelayMs)
            if (controller.chapters.isEmpty()) {
                controller.loadChapters(controller.searchKey)
            }
        }
    }

    // 全量刷新后：仅首次滚到当前章（旧 `onListChanged` 的自动滚动）。
    // 折叠集合在 `TocController.loadChapters` 的全量分支里已经还原好了（比这里早一步），
    // 本页不再重算——否则每次刷新都会把用户手动展开/折叠的卷冲回默认值。
    LaunchedEffect(controller.fullChapters) {
        if (controller.fullChapters.isEmpty()) return@LaunchedEffect
        if (!autoScrolled) {
            // 按**本次还原后的**折叠集合取落点，别用外层 visible（那还是上一轮的值）
            val nextVisible = controller.visibleChapters(controller.collapsedVolumes)
            listState.scrollToItem(controller.currentChapterPosition(nextVisible))
            // 渐进加载时首批目录可能还没把当前章落库，这一滚只是停在已加载末尾。
            // 若就此置位「已滚过」，后续批次把当前章补进来后就再也不会滚过去了 ——
            // 正是「第一次进目录看不到当前章节」的成因。只有当前章真的到货才算滚到位。
            //
            // 判定看**全量列表**而不是过滤后的 visible：折叠状态现在是持久化的，
            // 用户可能就停在「当前章所在卷被折叠」的状态，此时当前章本就不在 visible 里，
            // 若按 visible 判定会永远 false，每次目录刷新都重新滚一次、打断用户滚动。
            autoScrolled = nextVisible.any { it.index == controller.durChapterIndex } ||
                controller.fullChapters.any { it.index == controller.durChapterIndex }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Box(modifier = Modifier.weight(1f)) {
            if (visible.isEmpty()) {
                // 空态列自身不带 fillMaxSize，靠外层 Box 摆到内容区正中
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
                ) {
                    itemsIndexed(visible, key = { _, chapter -> chapter.index }) { index, chapter ->
                        val isCurrentVolume = controller.isCurrentVolume(chapter.index)
                        ChapterItem(
                            chapter = chapter,
                            title = controller.getDisplayTitle(chapter),
                            isDur = controller.durChapterIndex == chapter.index,
                            cached = controller.isChapterCached(chapter),
                            // 只有「是卷且卷下有章节」才画折叠箭头（旧 `volumeHasChapters` 判定）
                            showVolumeIndicator = chapter.isVolume && chapter.index in volumesWithChapters,
                            isCurrentVolume = isCurrentVolume,
                            volumeCollapsed = chapter.index in collapsedVolumes,
                            showFullChapterName = controller.menuState.showFullChapterNameChecked,
                            showWordCount = controller.menuState.countWordsChecked,
                            onClick = {
                                if (chapter.isVolume) {
                                    // 切换即写回存储（TocController.toggleVolume 内部完成持久化）
                                    controller.toggleVolume(chapter.index)
                                } else {
                                    controller.openChapter(chapter)
                                }
                            },
                            onLongClick = {
                                actions.onChapterLongClick(controller.getDisplayTitle(chapter))
                            },
                        )
                        if (index < visible.lastIndex) {
                            // 缩进与 ChapterItem 的行内边距同值（12dp），线才从内容区左缘起笔。
                            // 写 lg(16dp) 会落进卷折叠箭头的 20dp 图形里，看着像「线从图标中间冒出来」；
                            // 行首图标是条件显示（gone 不占位），文字起点逐行可变，故不做 inset separator
                            // 那套「缩进到文字列」的算法，统一与行容器左缘对齐。
                            HorizontalDivider(modifier = Modifier.padding(start = AppSpacing.md))
                        }
                    }
                }
                VerticalScrollbar(
                    state = listState,
                    modifier = Modifier.align(Alignment.CenterEnd),
                )
            }
        }
        // 渐进加载提示（旧 `tv_toc_loading`，位于列表与底栏之间）
        if (controller.tocLoadingVisible) {
            ChapterLoadingHint()
        }
        ChapterBaseInfoBar(
            text = controller.currentChapterInfo,
            onJumpCurrent = {
                scope.launch {
                    listState.scrollToItem(controller.currentChapterPosition(visible))
                }
            },
            onJumpTop = { scope.launch { listState.scrollToItem(0) } },
            onJumpBottom = {
                scope.launch { listState.scrollToItem(visible.lastIndex.coerceAtLeast(0)) }
            },
        )
    }
}

/**
 * 渐进加载提示行：13sp、次要色、上下 6dp（旧 `tv_toc_loading` 规格）。
 *
 * 13sp 不在字号标度档位内（xs=12 / sm=14），按项目既有做法就地覆写 fontSize。
 */
@Composable
private fun ChapterLoadingHint(modifier: Modifier = Modifier) {

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = AppSpacing.xs)
            .height(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.loading),
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = LocalAppFonts.current.body,
            ),
            maxLines = 1,
        )
    }
}

/**
 * 章节条目（旧 `item_chapter_list.xml` 规格）。
 *
 * 布局：卷折叠箭头（仅卷且有子章节）→ VIP 锁（仅未购 VIP）→ 标题（下方 tag / 字数）→ 缓存标记。
 * 图标一律 gone 不占位（照旧版 `visibility=gone`），故卷头有箭头时整行内容右移。
 *
 * 标题色：当前章 或「当前章所在卷」的卷头 → 强调色；否则常规前景色。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChapterItem(
    chapter: BookChapter,
    title: String,
    isDur: Boolean,
    cached: Boolean,
    showVolumeIndicator: Boolean,
    isCurrentVolume: Boolean,
    volumeCollapsed: Boolean,
    showFullChapterName: Boolean,
    showWordCount: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {

    val highlighted = isDur || (chapter.isVolume && isCurrentVolume)
    val textColor = if (highlighted) pageAccentColor() else MaterialTheme.colorScheme.onSurface
    val showWordCountRow = showWordCount && !chapter.wordCount.isNullOrEmpty() && !chapter.isVolume
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(appRadius()))
            .combinedClickable(
                interactionSource = null,
                indication = ripple(color = textColor),
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(AppSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showVolumeIndicator) {
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = textColor,
                // 折叠 → 朝右（可以展开）；展开 → 朝下（可以收起），照旧 `rotation` 约定
                modifier = Modifier
                    .size(AppIcons.md)
                    .padding(end = AppSpacing.xs)
                    .rotate(if (volumeCollapsed) 0f else 90f),
            )
        }
        if (chapter.isVip && !chapter.isPay) {
            Icon(imageVector = Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.padding(end = AppSpacing.sm).size(AppIcons.md), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = textColor,
                    fontFamily = LocalAppFonts.current.body,
                ),
                maxLines = if (showFullChapterName) Int.MAX_VALUE else 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!chapter.tag.isNullOrEmpty() || showWordCountRow) {
                Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                    if (!chapter.tag.isNullOrEmpty()) {
                        ChapterSecondaryText(chapter.tag ?: "")
                    }
                    if (showWordCountRow) {
                        ChapterSecondaryText(chapter.wordCount ?: "")
                    }
                }
            }
        }
        // 缓存标记：当前章→对勾；未缓存→云；已缓存→空位（保持行高一致）
        Box(modifier = Modifier.size(AppIcons.lg), contentAlignment = Alignment.Center) {
            when {
                isDur -> Icon(imageVector = Icons.Outlined.Check, contentDescription = stringResource(R.string.success), modifier = Modifier.size(AppIcons.md), tint = textColor)

                !cached -> Icon(imageVector = Icons.Outlined.Cloud, contentDescription = null, modifier = Modifier.size(AppIcons.md), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ChapterSecondaryText(text: String) {

    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall.copy(
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontFamily = LocalAppFonts.current.body,
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * 章节列表底栏（旧 `ll_chapter_base_info`）：当前章节信息 + 跳顶 + 跳底。
 *
 * 底色旧版是 legacy `bottomBackground` + `elevation=5dp`；迁移后底色走 `MaterialTheme.colorScheme.surfaceContainerLow`
 * （与书籍信息页底栏同款既定偏差：legacy 色不受「编辑配色」控制），
 * 阴影改由顶部一条分隔线承担分界。
 */
@Composable
private fun ChapterBaseInfoBar(
    text: String,
    onJumpCurrent: () -> Unit,
    onJumpTop: () -> Unit,
    onJumpBottom: () -> Unit,
    modifier: Modifier = Modifier,
) {

    Column(modifier = modifier.fillMaxWidth()) {
        HorizontalDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(horizontal = AppSpacing.sm)
                .padding(bottom = navigationBarBottomInset),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(TocBaseInfoHeight)
                    .clip(RoundedCornerShape(appRadius()))
                    .clickable(
                        interactionSource = null,
                        indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                        onClick = onJumpCurrent,
                    )
                    .padding(horizontal = AppSpacing.sm),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontFamily = LocalAppFonts.current.body,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onJumpTop) {
                Icon(imageVector = Icons.Outlined.Upload, contentDescription = stringResource(R.string.go_to_top))
            }
            IconButton(onClick = onJumpBottom) {
                Icon(imageVector = Icons.Outlined.Download, contentDescription = stringResource(R.string.go_to_bottom))
            }
        }
    }
}

/** 旧 `tv_current_chapter_info` 行高 36dp */
private val TocBaseInfoHeight = 36.dp
