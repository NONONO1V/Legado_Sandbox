package io.legado.app.ui.main.homepage

import androidx.compose.runtime.Composable
import io.legado.app.ui.main.LocalMainHost
import io.legado.app.ui.main.MainHost

/**
 * 首页页面。
 *
 * 挂在 `MainScreen` 的 `HorizontalPager` 首页分支；主题与底栏避让量都已由
 * `MainScreen` / `MainRoot` 通过 CompositionLocal 提供，页面不再需要导航状态。
 *
 * [HomepageViewModel] 由宿主 [MainHost.homepageViewModel] 持有，页面滑出销毁时
 * ViewModel 不会随 composable 一起被清除，切回首页时模块数据不会重新加载。
 *
 * 两种点击（书籍卡片 / 模块标题）的落点由宿主决定，见
 * [io.legado.app.ui.main.compose.HomepageMainActions]——那里要先查 `rss_source`
 * 判断这是订阅源还是书源，页面拿不到这个判断。
 */
@Composable
fun HomepagePage() {
    val host: MainHost = LocalMainHost.current
    HomepageScreen(
        viewModel = host.homepageViewModel,
        onBookClick = host.mainActions.homepage.onBookClick,
        onModuleHeaderClick = host.mainActions.homepage.onModuleHeaderClick,
    )
}
