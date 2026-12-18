package io.legado.app.ui.main

import androidx.annotation.IdRes
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.legado.app.R

/**
 * 主界面的导航状态，由 [MainActivity] 独占写入，各 Tab 只读。
 *
 * 收口前这些值是散在宿主里的散装字段（`realPositions` / `bottomMenuCount` / `pagePosition` /
 * 各 Fragment 自己的底部内边距），靠 `MainFragmentInterface.updateMainBottomPadding`
 * 反向推送到每个 Fragment。现在改成宿主写一份、页面读同一份，**推送管线消失**；
 * 底部避让量则另由 [LocalBottomBarPadding] 声明式下发，不经过本状态。
 *
 * 写入面故意收成 `internal set`：同 module 内只有宿主该写，页面误写会静默覆盖宿主的计算结果，
 * 这类 bug 在 Compose 里表现为「换序后某一页内边距突然为 0」，极难反查。
 *
 * 值的可观察性靠 Compose 快照状态本身，[LocalMainNavState] 只负责把**实例**下发下去，
 * 实例在宿主生命周期内恒定，因此用 `compositionLocalOf` 的静态语义等价物（默认参数即可），
 * 不必为它触发整棵子树重组。
 */
@Stable
class MainNavState {

    /** 当前启用的页面，顺序与底栏一致。由 [MainActivity.upBottomMenu] 重算 */
    var pages: List<MainPage> by mutableStateOf(emptyList())
        internal set

    /** 当前页。用页面身份而非下标：底栏顺序变了不会有「下标还指着旧页」的错位 */
    var currentPage: MainPage by mutableStateOf(MainPage.Bookshelf)
        internal set

    /** 底栏导航项的选中 id（`R.id.menu_*`），`MainBottomBar` 的唯一真源 */
    var selectedMenuId: Int by mutableIntStateOf(R.id.menu_bookshelf)
        internal set

    /**
     * 宿主 → pager 的切页请求。
     *
     * 点底栏、返回键回书架、`upHomePage`、底栏顺序重排后的对齐都走这里：
     * 宿主拿不到 Compose 里的 `PagerState`，只能发一个「请切到这一页」的信号，
     * 由 `MainScreen` 消费后 `scrollToPage`。带自增序号而不是单个可空值，
     * 是为了连续两次请求同一页（例如配置变更 + 点底栏）也能各触发一次。
     */
    var pageRequest: MainPage? by mutableStateOf(null)
        internal set

    var pageRequestTick: Int by mutableIntStateOf(0)
        private set

    fun requestPage(page: MainPage) {
        pageRequest = page
        pageRequestTick++
    }

    /** 由 `MainScreen` 消费完请求后清空，避免底栏顺序变化时旧请求又被拿去对齐一次 */
    fun clearPageRequest() {
        pageRequest = null
    }

    /** 重复点击底栏「书架」的信号：自增即请求回到列表顶部 */
    var bookshelfGotoTopTick: Int by mutableIntStateOf(0)
        private set

    /** 重复点击底栏「发现」的信号：自增即请求收起展开项（无展开项时回顶） */
    var exploreCompressTick: Int by mutableIntStateOf(0)
        private set

    fun pageAt(index: Int): MainPage? = pages.getOrNull(index)

    fun indexOf(page: MainPage): Int = pages.indexOf(page)

    fun indexOfMenu(@IdRes menuId: Int): Int = MainPage.fromMenuId(menuId)?.let(::indexOf) ?: -1

    fun requestBookshelfGotoTop() {
        bookshelfGotoTopTick++
    }

    fun requestExploreCompress() {
        exploreCompressTick++
    }
}

/**
 * 把 [MainNavState] 下发给主界面各页。
 *
 * 阶段 0 里各 Fragment 在自己的 `setContent` 里 provide，读者仍是「参数传入 Screen」；
 * 换成 `HorizontalPager` 之后由 `MainScreen` 统一 provide、Screen 直接读，
 * 页面调用点不需要再改。
 */
val LocalMainNavState = compositionLocalOf<MainNavState> {
    error("LocalMainNavState 未提供：主界面的页面必须挂在 MainNavState 的子树里")
}

/**
 * 内容需要给底栏让出的高度，由 `MainRoot` 按底栏几何一次算出后 provide。
 *
 * 独立使用的页面（不在主界面子树里）拿到 0.dp，无需调用方显式传 0；
 * 各列表直接把它接进 `contentPadding`，不再经过「测量 → 写回 px 状态 → 再读」。
 */
val LocalBottomBarPadding = compositionLocalOf<Dp> { 0.dp }
