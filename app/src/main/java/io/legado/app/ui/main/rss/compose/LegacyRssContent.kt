@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.main.rss.compose
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.foundation.layout.Column

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import io.legado.app.R
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.widget.components.AppSearchBar
import io.legado.app.ui.main.LocalBottomBarPadding
import io.legado.app.ui.main.compose.mainTopBarNavIcon
import androidx.compose.ui.unit.Dp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import io.legado.app.ui.theme.pageTopBarColors

/** 旧版订阅顶栏菜单：同一时刻只展开一个，分组是二级页 */
private enum class LegacyRssMenu { None, More, Group }

/**
 * 旧版订阅：订阅源网格整页。
 *
 * 与书架 / 我的 / 首页 / 旧版发现同一套结构——顶栏走原生顶栏（调用方传入 `pageTopBarColors`，
 * 壁纸/沉浸下透明；状态栏 inset 由组件内部补），顶栏只放标题与三点菜单，搜索框单独占下面一行
 * （[AppSearchBar]）。
 *
 * 原 View 顶栏（`TitleBar` + 搜索框 + `menu/main_rss.xml`）里的入口全部收进三点菜单：
 * 阅读记录 / 收藏 / 分组，另加新旧版切换。订阅源管理已迁到「我的 → 订阅源管理」，
 * 本页不再提供入口。排序也不在这里——它由订阅源管理页决定，本页只按 `RssSourceSort`
 * 读偏好（见 `RssFragment.sort`）。
 *
 * 逻辑层（DAO / 排序 / 分组 / 数据流）全部留在宿主 Fragment，这里只做呈现。
 *
 * @param searchKey 搜索框内容。分组筛选复用同一字段（`group:分组名`），与旧版
 *   `SearchView.setQuery("group:…")` 的行为一致
 * @param selectedGroup 当前生效的分组名（`searchKey` 为 `group:` 前缀时），供菜单打勾
 */
@Composable
internal fun LegacyRssContent(
    sourceItems: List<RssSourceItem>,
    searchKey: String,
    onSearchChange: (String) -> Unit,
    groupNames: List<String>,
    selectedGroup: String?,
    onGroupSelect: (String) -> Unit,
    onReadRecord: () -> Unit,
    onFavorites: () -> Unit,
    onSwitchModern: () -> Unit,
    bottomBarPadding: Dp = LocalBottomBarPadding.current,
    actions: RssSourceActions,
    modifier: Modifier = Modifier,
) {
    var menu by remember { mutableStateOf(LegacyRssMenu.None) }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = modifier,
        topBar = {
            Column {
                val topBarColors = pageTopBarColors(transparentWhenWallpaper = true, elevated = true)
                TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = topBarColors.containerColor,
                            scrolledContainerColor = topBarColors.containerColor,
                            navigationIconContentColor = topBarColors.contentColor,
                            titleContentColor = topBarColors.contentColor,
                            actionIconContentColor = topBarColors.contentColor,
                        ),
                        title = { Text(text = stringResource(R.string.rss), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), maxLines = 1) },
                        navigationIcon = mainTopBarNavIcon(),
                        actions = {
                                        // 一级：三点菜单。分组错开状态后锚在同一个 Box 上，原地替换展开
                                        Box {
                                            IconButton(onClick = { menu = LegacyRssMenu.More }) {
                                                Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more), modifier = Modifier.size(AppIcons.lg))
                                            }
                                            DropdownMenu(expanded = menu == LegacyRssMenu.More, onDismissRequest = { menu = LegacyRssMenu.None }) {
                                                DropdownMenuItem(onClick = {
                                                        menu = LegacyRssMenu.None
                                                        onReadRecord()
                                                    }, text = { Text(text = stringResource(R.string.history)) })
                                                DropdownMenuItem(onClick = {
                                                        menu = LegacyRssMenu.None
                                                        onFavorites()
                                                    }, text = { Text(text = stringResource(R.string.favorite)) })
                                                if (groupNames.isNotEmpty()) {
                                                    DropdownMenuItem(onClick = { menu = LegacyRssMenu.Group }, text = { Text(text = stringResource(R.string.group)) })
                                                }
                                                HorizontalDivider()
                                                DropdownMenuItem(onClick = {
                                                        menu = LegacyRssMenu.None
                                                        onSwitchModern()
                                                    }, text = { Text(text = stringResource(R.string.switch_to_new_rss)) })
                                            }
                                            DropdownMenu(expanded = menu == LegacyRssMenu.Group, onDismissRequest = { menu = LegacyRssMenu.None }) {
                                                groupNames.forEach { name ->
                                                    DropdownMenuItem(text = { Text(name) }, leadingIcon = { RadioButton(selected = name == selectedGroup, onClick = {}) }, onClick = { onGroupSelect(name) })
                                                }
                                            }
                                        }
                                    },
                    )
                // 外面一律不补内边距：AppSearchBar 自带「左右 16dp、上下 8dp」，
                // 再套一层会让搜索框比下面的订阅源格子窄一圈，看着别扭
                AppSearchBar(
                    query = searchKey,
                    onQueryChange = onSearchChange,
                    hint = stringResource(R.string.rss),
                )
            }
        },
    ) { paddingValues ->
        RssSourceGrid(
            modifier = Modifier.padding(paddingValues),
            sourceItems = sourceItems,
            bottomBarPadding = bottomBarPadding,
            actions = actions,
        )
    }
}
