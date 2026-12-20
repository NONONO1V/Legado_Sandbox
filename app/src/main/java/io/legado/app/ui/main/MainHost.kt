package io.legado.app.ui.main

import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import io.legado.app.ui.main.bookshelf.style1.BookshelfPageState
import io.legado.app.ui.main.compose.MainActions
import io.legado.app.ui.main.compose.MainBottomBarAppearance
import io.legado.app.ui.main.compose.MainHostDialog
import io.legado.app.ui.main.compose.MainWallpaper
import io.legado.app.ui.main.explore.ExplorePageState
import io.legado.app.ui.main.homepage.HomepageViewModel
import io.legado.app.ui.main.my.MyPageState
import io.legado.app.ui.main.rss.RssPageState

/**
 * 主界面 composition 能向宿主读取的全部能力。
 *
 * 只列 Compose 树实际消费的状态与动作，不把 Activity 的跳转、弹窗、资源、生命周期等
 * 平台能力透进来：那些由 [MainActions] 与各 `XxxPageState` 在宿主侧封装好，本接口只把
 * 封装结果下传。Composable 签名里因此不再出现具体 Activity，预览与测试可以塞一份
 * 假实现，也不必为了拿一个 ViewModel 把整个宿主传进每一层。
 *
 * 状态属性由宿主用 `mutableStateOf` 实现；组合中读取会进快照系统，值变化时照常重组，
 * 接口本身不参与稳定性推断也无妨。
 */
@Stable
interface MainHost {
    val navState: MainNavState
    val mainActions: MainActions

    /** 宿主启动流程弹窗的声明式状态；null 表示当前无弹窗，渲染见 `MainHostDialogs`。 */
    val hostDialog: MainHostDialog?
    val mainViewModel: MainViewModel
    val homepageViewModel: HomepageViewModel
    val bookshelfPageState: BookshelfPageState
    val explorePageState: ExplorePageState
    val rssPageState: RssPageState
    val myPageState: MyPageState
    val bottomBarState: BottomBarState
    val bottomBarAppearance: MainBottomBarAppearance
    val mainWallpaper: MainWallpaper?
    val mainSolidBackground: Color

    fun onNavItemSelected(menuId: Int)
    fun onNavItemReselected(menuId: Int)
}

/** `MainRoot` 在 composition 根 provide 一次，子树按需读取。 */
val LocalMainHost = compositionLocalOf<MainHost> {
    error("LocalMainHost 未提供：主界面页面必须挂在 MainRoot 的子树里")
}
