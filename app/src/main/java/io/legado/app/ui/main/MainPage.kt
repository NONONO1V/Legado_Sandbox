package io.legado.app.ui.main

import androidx.annotation.IdRes
import io.legado.app.R

/**
 * 主界面的一页。
 *
 * 取代原先散在 [MainActivity] 里的 5 个 `idXxx` 常量与 `realPositions` 数组：
 * 页面身份由枚举承载，与底栏顺序 / 显隐解耦——顺序变了只是 `List<MainPage>` 重排，
 * 不再需要 `idBookshelf` / `idBookshelf1` 这对双 id 去骗 `getItemPosition`。
 *
 * 两套 key 并存的由来（不要合并成一个）：
 * - [orderKey] 用于 `AppConfig.navItemOrder` 与 `AppConfig.defaultHomePage`，值是 `explore`；
 * - [barKey] 用于 `NavigationBarConfig.NavItem.key`，值是 `discovery`。
 * 两者只有「发现」页不同，历史原因各自沿用，改任何一侧都会让老用户的偏好读不出来。
 *
 * [menuId] 对应底栏导航项的 `R.id.menu_*`，`NavigationBarConfig` 与 `MainBottomBar` 共用。
 *
 * 「书架」不可隐藏（见 `MainActivity.upBottomMenu`），所以它是默认首页配置失效时的兜底页，
 * 与旧版 `else -> idBookshelf` 同口径。
 */
enum class MainPage(
    @IdRes val menuId: Int,
    /** `AppConfig.navItemOrder` / `defaultHomePage` 里的页面 key */
    val orderKey: String,
    /** `NavigationBarConfig.NavItem.key`，仅「发现」与 [orderKey] 不同 */
    val barKey: String = orderKey,
) {
    Homepage(R.id.menu_homepage, "homepage"),
    Bookshelf(R.id.menu_bookshelf, "bookshelf"),
    Explore(R.id.menu_discovery, "explore", "discovery"),
    Rss(R.id.menu_rss, "rss"),
    My(R.id.menu_my_config, "my"),
    ;

    companion object {

        fun fromMenuId(@IdRes menuId: Int): MainPage? = MainPage.entries.firstOrNull { it.menuId == menuId }

        fun fromOrderKey(key: String?): MainPage? = key?.let { k -> MainPage.entries.firstOrNull { it.orderKey == k } }
    }
}
