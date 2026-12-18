@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.book.toc.compose
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.foundation.layout.Column

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import io.legado.app.R
import io.legado.app.ui.theme.pageAccentColor
import io.legado.app.ui.widget.components.AppSearchBar
import kotlinx.coroutines.launch
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TopAppBarDefaults

/** 分页器页码：目录（另一页即书签，见 [TocScreen] 的 `when(page)` 分支） */
internal const val TocPageIndex = 0

/** 分页器总页数：目录 + 书签 */
internal const val TocPageCount = 2

/**
 * 目录页 Compose 入口。
 *
 * **顶栏形态（§0.1）**：下划线标签栏（目录 / 书签）通过原生顶栏新增的
 * `contentLayout` 槽放回顶栏行内——照旧版 `TitleBar` 的
 * `app:contentLayout="@layout/view_tab_layout"`，视觉上仍是「返回键 | 目录 书签 | 更多」一行，
 * 不额外占一行高度。指示条走 `pageAccentColor()`（旧版
 * `tabLayout.setSelectedTabIndicatorColor(accentColor)`）。
 *
 * 2026-10-26 曾随其余消费方统一换成标签栏分段型，当天改回 line：顶栏行内是
 * 窄区场景（两侧要留返回键与溢出菜单），灰槽分段的轨道内边距会挤占图标空间，
 * 线型更贴旧版 `TabLayout` 嵌 `TitleBar` 的形态。书架分组栏同为线型豁免。
 *
 * **搜索（§0.2）**：`AppSearchBar` 常驻顶栏下方。搜索词全局一份
 * （[TocController.searchKey]），输入即写回 ViewModel；两个 pane 各自
 * `LaunchedEffect` 监听它并重新查询，因此**切 tab 后看到的是过滤后的结果**
 * （旧版切 tab 不重查，是这里唯一的有意改动）。
 *
 * **横屏（§0.4）**：不做专门布局，两页仍是全宽分页器。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TocScreen(
    controller: TocController,
    actions: TocActions,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { TocPageCount })
    // 卷折叠状态不在这里：由 TocController 持有并持久化到 TocVolumeStateStore，
    // 旋转 / 退出重进都按上次结果还原（见 TocController.restoreCollapsedVolumes）

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = modifier,
        topBar = {
            Column {
                TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        ),
                        title = {
                            // 「目录 / 书签」标签栏：M3 TopAppBar 无 contentLayout 槽，放 title 槽
                            // 占满 navigationIcon 与 actions 之间的中间区。指示条走主题强调色，
                            // matchContentSize 贴合文字宽（旧 ShLineTabs 的 indicatorFitText）。
                            PrimaryTabRow(
                                selectedTabIndex = pagerState.currentPage,
                                containerColor = Color.Transparent,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                indicator = {
                                    TabRowDefaults.PrimaryIndicator(
                                        modifier = Modifier.tabIndicatorOffset(
                                            pagerState.currentPage,
                                            matchContentSize = true,
                                        ),
                                        color = pageAccentColor(),
                                    )
                                },
                            ) {
                                Tab(
                                    selected = pagerState.currentPage == TocPageIndex,
                                    onClick = { scope.launch { pagerState.animateScrollToPage(TocPageIndex) } },
                                    text = { Text(text = stringResource(R.string.chapter_list)) },
                                )
                                Tab(
                                    selected = pagerState.currentPage == TocPageIndex + 1,
                                    onClick = { scope.launch { pagerState.animateScrollToPage(TocPageIndex + 1) } },
                                    text = { Text(text = stringResource(R.string.bookmark)) },
                                )
                            }
                        },
                        navigationIcon = {
                            IconButton(onClick = actions.onBackClick) {
                                Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                            }
                        },
                        actions = {
                                        TocTopBarActions(
                                            controller = controller,
                                            actions = actions,
                                            pageIndex = pagerState.currentPage,
                                        )
                                    },
                    )
                // 常驻搜索行。AppSearchBar 自带左右 16dp / 上下 8dp 外边距，
                // 调用方不再补 padding
                AppSearchBar(
                    query = controller.searchKey,
                    onQueryChange = actions.onSearchKeyChange,
                    hint = stringResource(R.string.search),
                )
            }
        },
    ) { paddingValues ->
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            // 两个 pane 都留在组合里（旧 FragmentPagerAdapter 两页常驻），
            // 切 tab 时列表滚动位置与折叠状态不丢
            beyondViewportPageCount = 1,
        ) { page ->
            when (page) {
                TocPageIndex -> ChapterListPane(
                    controller = controller,
                    actions = actions,
                )

                else -> BookmarkPane(controller = controller, actions = actions)
            }
        }
    }
}
