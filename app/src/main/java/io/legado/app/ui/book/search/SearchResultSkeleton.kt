package io.legado.app.ui.book.search

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.legado.app.ui.widget.components.AppSkeleton
import io.legado.app.ui.widget.components.BookListItemSkeleton

/**
 * 搜索首屏骨架：与 [ExploreShowListItem] 同量级的「封面 + 名称 / 作者 / 标签 / 简介」条目，
 * 配合 [AppSkeleton] 的 600ms 呼吸淡入淡出。
 *
 * 仅在正在搜索且还没有任何结果时替代空白结果区；一旦有书到达就切回真实结果列表，
 * 后续翻页续搜仍由底部状态与 FAB 体现，不重复铺骨架。
 */
@Composable
fun SearchResultSkeleton(modifier: Modifier = Modifier) {
    AppSkeleton {
        LazyColumn(
            modifier = modifier,
            contentPadding = PaddingValues(bottom = 96.dp),
            userScrollEnabled = false,
        ) {
            items(6) {
                BookListItemSkeleton()
                HorizontalDivider()
            }
        }
    }
}
