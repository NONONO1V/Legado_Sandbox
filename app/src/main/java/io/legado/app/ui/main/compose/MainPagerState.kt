package io.legado.app.ui.main.compose

import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import io.legado.app.ui.main.MainNavState

/**
 * 主界面 pager 的页位与双向同步。
 *
 * 拆成独立文件是因为两条方向容易互相打架：
 *
 * - **宿主 → pager**：宿主拿不到 [PagerState]，只能写 [MainNavState.requestPage]，
 *   这里按 `pageRequestTick` 消费并用 `scrollToPage`（无动画，与旧 `setCurrentItem(x, false)`
 *   一致）。带序号的 tick 让「连续两次请求同一页」也能各触发一次。
 * - **pager → 宿主**：用 `settledPage` 而不是 `currentPage`，页面稳定后才回写选中项，
 *   避免手指横滑过程中底栏图标跟着一帧一跳。回写落到宿主的 `syncNavState`，
 *   由它统一更新 `currentPage` / `selectedMenuId` / 进程级 `lastPage`。
 *
 * [initialPage] 由宿主在 `onActivityCreated` 算好传入（`lastPage` 或 `defaultHomePage`），
 * 不用 `rememberSaveable`：主界面重建走 `restartFresh`，新实例根本没有 savedInstanceState。
 *
 * `pageCount` 用 lambda 而不是固定 Int：底栏顺序 / 显隐变化时 `pages` 重排，
 * pager 的页数要跟着变；`coerceAtLeast(1)` 是防御——书架与「我的」不可隐藏，
 * 正常不会为空，但空列表下 `pageCount = 0` 会让 `rememberPagerState` 抛异常。
 */
@Composable
fun rememberMainPagerState(
    navState: MainNavState,
    initialPage: Int,
    onPageSettled: (Int) -> Unit,
): PagerState {
    val pagerState = rememberPagerState(
        initialPage = initialPage.coerceIn(0, (navState.pages.size - 1).coerceAtLeast(0)),
        pageCount = { navState.pages.size.coerceAtLeast(1) },
    )

    // key 只能是 settledPage：pages 变化时旧下标还没重新映射，若拿它去查新列表
    // 会把 currentPage 写成别的页（例如关掉「发现」后下标 2 从订阅变成「我的」）。
    // 对齐由下面那条 effect 负责，滚动完成后 settledPage 变化再回写，顺序才对。
    LaunchedEffect(pagerState.settledPage) {
        if (navState.pages.isNotEmpty()) {
            onPageSettled(pagerState.settledPage)
        }
    }

    // 两条来源合成一条：有明确请求（点底栏 / 返回键 / 默认主页）就按请求切；
    // 只有 pages 重排（底栏顺序、显隐变化）时按 currentPage 的页面身份重新查下标。
    // 不能拆成两个 LaunchedEffect：它们会在同一次 pages 变化里竞争，
    // 陈旧的 pageRequest 会把刚按身份对齐好的页位又拉回去。
    LaunchedEffect(navState.pageRequestTick, navState.pages) {
        val requested = navState.pageRequest?.let { navState.indexOf(it) }
        val target = requested?.takeIf { it >= 0 }
            ?: navState.indexOf(navState.currentPage)
        if (target in 0 until navState.pages.size && pagerState.currentPage != target) {
            pagerState.scrollToPage(target)
        }
        navState.clearPageRequest()
    }

    return pagerState
}
