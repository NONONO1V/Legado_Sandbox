package io.legado.app.ui.main.compose

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import io.legado.app.ui.main.LocalMainHost
import io.legado.app.ui.main.LocalMainNavState
import io.legado.app.ui.main.MainPage
import io.legado.app.ui.main.bookshelf.style1.BookshelfPage
import io.legado.app.ui.main.explore.ExplorePage
import io.legado.app.ui.main.homepage.HomepagePage
import io.legado.app.ui.main.my.MyPage
import io.legado.app.ui.main.rss.RssPage
import io.legado.app.ui.theme.LegadoTheme

/**
 * 主界面内容层：5 个平级 Tab 的 [HorizontalPager]。
 *
 * **不套页面级 `Scaffold`**：该骨架只适用于 `BaseComposeActivity` / `setLegadoContent`
 * 的全屏页（自带背景兜底），而这里是 `MainRoot` 单一 composition 里的一层——
 * 背景（壁纸或纯色）由 `MainRoot` 画在挂了 `hazeSource` 的层里，与 5 个 Tab 一起被
 * 底栏的 `hazeBlur` 采样；套不画背景的 Scaffold 除了多一层 Column 没有任何作用。
 * 顶栏在每个 Page 内部，底栏是同一棵 composition 里后绘制的同级节点。
 *
 * 这里统一 provide [LocalMainNavState] 与 [LegadoTheme]，各 Page 只管渲染与页内交互；
 * 页内状态与业务逻辑在宿主持有的 `XxxPageState` 里，因此页面滑出视口被销毁时
 * 不会丢数据、也不会重拉首屏——这正是旧版 `offscreenPageLimit = 4` + 分步放开
 * 那套管道能整体删掉的前提。
 *
 * `key` 传页面身份而不是下标：底栏顺序 / 显隐变化导致 `pages` 重排时，
 * Compose 按 key 保留对应页面的组合，不会把 A 页的状态错放到新下标上。
 *
 * `beyondViewportPageCount = 1` 保留当前页与相邻页（与 `TocScreen` 同口径）。
 * 更远的页面切过去时重组，但状态在宿主侧，重建只是重画 UI；相比旧版首屏就把
 * 5 页全部创建并首次布局，冷启动不再有一段固定长帧。
 *
 * [onPageSettled] 由宿主实现：把稳定后的下标写回导航状态与重建记忆。
 */
@Composable
fun MainScreen(
    initialPage: Int,
    onPageSettled: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val host = LocalMainHost.current
    val navState = host.navState
    val pagerState = rememberMainPagerState(
        navState = navState,
        initialPage = initialPage,
        onPageSettled = onPageSettled,
    )

    CompositionLocalProvider(LocalMainNavState provides navState) {
        LegadoTheme {
            HorizontalPager(
                state = pagerState,
                modifier = modifier.fillMaxSize(),
                key = { index -> navState.pages.getOrNull(index) ?: index },
                beyondViewportPageCount = 1,
            ) { index ->
                when (navState.pages.getOrNull(index)) {
                    MainPage.Bookshelf -> BookshelfPage(
                        state = host.bookshelfPageState,
                        navState = navState,
                    )

                    MainPage.Homepage -> HomepagePage()

                    MainPage.Explore -> ExplorePage(
                        state = host.explorePageState,
                        navState = navState,
                    )

                    MainPage.Rss -> RssPage(
                        state = host.rssPageState,
                        navState = navState,
                    )

                    MainPage.My -> MyPage(
                        state = host.myPageState,
                        navState = navState,
                    )

                    null -> Unit
                }
            }
        }
    }
}
