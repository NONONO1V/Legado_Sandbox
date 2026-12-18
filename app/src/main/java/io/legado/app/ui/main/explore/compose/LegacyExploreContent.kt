@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.main.explore.compose
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.foundation.layout.Column

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import io.legado.app.R
import io.legado.app.ui.book.source.manage.BookSourceSort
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

/** 旧版发现顶栏菜单：同一时刻只展开一个，三级结构用状态机而不是嵌套 Popup */
private enum class LegacyExploreMenu { None, More, Sort, Group }

/**
 * 旧版发现：书源列表整页。
 *
 * 结构与书架 / 我的 / 首页一致——顶栏走原生顶栏（调用方传入 `pageTopBarColors`，
 * 壁纸/沉浸下透明；状态栏 inset 由组件内部补），顶栏只放标题与三点菜单，搜索框单独占下面一行
 * （[AppSearchBar]，与订阅源管理页同一口径）。
 *
 * 原 View 顶栏（`TitleBar` + 搜索框 + `menu/main_explore.xml`）里的一级入口
 * 「排序 / 分组」收进三点菜单的二级页，功能与排序方式口径不变。
 *
 * 逻辑层（DAO / 分组计算 / 排序 / 数据流）全部留在宿主 Fragment，这里只做呈现。
 *
 * @param searchKey 搜索框内容。分组筛选复用同一字段（`group:分组名`），与旧版
 *   `SearchView.setQuery("group:…")` 的行为一致
 * @param selectedGroup 当前生效的分组名（`searchKey` 为 `group:` 前缀时），供菜单打勾
 */
@Composable
internal fun LegacyExploreContent(
    sourceItems: List<ExploreSourceItem>,
    searchKey: String,
    onSearchChange: (String) -> Unit,
    sort: BookSourceSort,
    sortAscending: Boolean,
    groupNames: List<String>,
    selectedGroup: String?,
    onSortChange: (BookSourceSort) -> Unit,
    onToggleSortAscending: () -> Unit,
    onGroupSelect: (String) -> Unit,
    onSwitchModern: () -> Unit,
    expandedSourceUrl: String?,
    bottomBarPadding: Dp = LocalBottomBarPadding.current,
    scrollToTopTick: Int,
    controller: ExploreKindsController,
    actions: ExploreSourceActions,
    modifier: Modifier = Modifier,
) {
    var menu by remember { mutableStateOf(LegacyExploreMenu.None) }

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
                        title = { Text(text = stringResource(R.string.discovery), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), maxLines = 1) },
                        navigationIcon = mainTopBarNavIcon(),
                        actions = {
                                        // 一级：三点菜单。二级（排序 / 分组）错开状态后锚在同一个 Box 上，
                                        // 收起一级、展开二级，菜单原地替换——与首页的布局子菜单同一做法
                                        Box {
                                            IconButton(onClick = { menu = LegacyExploreMenu.More }) {
                                                Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more), modifier = Modifier.size(AppIcons.lg))
                                            }
                                            DropdownMenu(expanded = menu == LegacyExploreMenu.More, onDismissRequest = { menu = LegacyExploreMenu.None }) {
                                                DropdownMenuItem(onClick = { menu = LegacyExploreMenu.Sort }, text = { Text(text = stringResource(R.string.sort)) })
                                                if (groupNames.isNotEmpty()) {
                                                    DropdownMenuItem(onClick = { menu = LegacyExploreMenu.Group }, text = { Text(text = stringResource(R.string.group)) })
                                                }
                                                HorizontalDivider()
                                                DropdownMenuItem(onClick = {
                                                        menu = LegacyExploreMenu.None
                                                        onSwitchModern()
                                                    }, text = { Text(text = stringResource(R.string.switch_to_new_explore)) })
                                            }
                                            DropdownMenu(expanded = menu == LegacyExploreMenu.Sort, onDismissRequest = { menu = LegacyExploreMenu.None }) {
                                                DropdownMenuItem(text = { Text(stringResource(R.string.sort_desc)) }, leadingIcon = { RadioButton(selected = !sortAscending, onClick = {}) }, onClick = onToggleSortAscending)
                                                HorizontalDivider()
                                                DropdownMenuItem(text = { Text(stringResource(R.string.sort_manual)) }, leadingIcon = { RadioButton(selected = sort == BookSourceSort.Default, onClick = {}) }, onClick = { onSortChange(BookSourceSort.Default) })
                                                DropdownMenuItem(text = { Text(stringResource(R.string.sort_by_name)) }, leadingIcon = { RadioButton(selected = sort == BookSourceSort.Name, onClick = {}) }, onClick = { onSortChange(BookSourceSort.Name) })
                                                DropdownMenuItem(text = { Text(stringResource(R.string.sort_by_url)) }, leadingIcon = { RadioButton(selected = sort == BookSourceSort.Url, onClick = {}) }, onClick = { onSortChange(BookSourceSort.Url) })
                                                DropdownMenuItem(text = { Text(stringResource(R.string.sort_by_lastUpdateTime)) }, leadingIcon = { RadioButton(selected = sort == BookSourceSort.Update, onClick = {}) }, onClick = { onSortChange(BookSourceSort.Update) })
                                                DropdownMenuItem(text = { Text(stringResource(R.string.sort_by_respondTime)) }, leadingIcon = { RadioButton(selected = sort == BookSourceSort.Respond, onClick = {}) }, onClick = { onSortChange(BookSourceSort.Respond) })
                                            }
                                            DropdownMenu(expanded = menu == LegacyExploreMenu.Group, onDismissRequest = { menu = LegacyExploreMenu.None }) {
                                                groupNames.forEach { name ->
                                                    DropdownMenuItem(text = { Text(name) }, leadingIcon = { RadioButton(selected = name == selectedGroup, onClick = {}) }, onClick = { onGroupSelect(name) })
                                                }
                                            }
                                        }
                                    },
                    )
                // 外面一律不补内边距：AppSearchBar 自带「左右 16dp、上下 8dp」，
                // 再套一层会让搜索框比下面的书源条目（左右各 16dp）窄一圈，看着别扭
                AppSearchBar(
                    query = searchKey,
                    onQueryChange = onSearchChange,
                    hint = stringResource(R.string.screen_find),
                )
            }
        },
    ) { paddingValues ->
        if (sourceItems.isEmpty() && searchKey.isEmpty()) {
            // 空态：列表空且搜索框为空才出现——
            // 搜索中不显示空态（搜索框里的字还没清掉，列表空着是正常的）；
            // 新版模式整个分支不渲染，无需再判断 modernExplore
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.explore_empty),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
            }
        } else {
            ExploreSourceList(
                modifier = Modifier.padding(paddingValues),
                sourceItems = sourceItems,
                expandedSourceUrl = expandedSourceUrl,
                bottomBarPadding = bottomBarPadding,
                scrollToTopTick = scrollToTopTick,
                controller = controller,
                actions = actions,
            )
        }
    }
}
