@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package io.legado.app.ui.rss.favorites

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Scaffold
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import io.legado.app.ui.theme.appRadius
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.RssStar
import io.legado.app.ui.rss.read.ReadRss
import androidx.compose.material3.ripple
import io.legado.app.ui.shwidget.ConfirmDialog
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.widget.components.AppImage
import io.legado.app.ui.widget.components.navigationBarBottomInset
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults

/**
 * 收藏夹。
 *
 * 旧实现是 `ViewPager + TabLayout + FragmentStatePagerAdapter`：Activity 管分组 tab，
 * 每个分组一个 [RssFavoritesFragment] 管自己的列表与 RecyclerView。Compose 侧这三层都不需要了：
 *
 * - 分组就是一份 `List<String>`，切换只是改下标，不再有 Fragment 生命周期与 `POSITION_NONE`；
 * - 列表按「当前分组」订阅 `rssStarDao.flowByGroup`，切 tab 时 `LaunchedEffect` 换 key 自动换流，
 *   增删改由 Room 重发，不需要手动 `notifyDataSetChanged`；
 * - 长按删除与两个「清空」都收口到 [ConfirmDialog]，不再各自 `alert {}`。
 *
 * 旧版那个「从阅读页返回后重新定位 tab」的 `onResume` 逻辑也随 ViewPager 一起消失了：
 * 选中态是 `rememberSaveable` 的 Activity 级状态，返回时本来就还在。
 */
class RssFavoritesActivity : BaseComposeActivity() {

    @Composable
    override fun ComposeContent() {
        RssFavoritesScreen(
            onItemClick = { star -> ReadRss.readRss(this, star.toRssArticle(), null) },
            onBackClick = { finish() },
        )
    }
}

/**
 * 待确认的删除操作。
 *
 * 单条删除带数据，另外两种是整组/全量的确认，文案在 [RssFavoritesScreen] 里按类型拼。
 */
private sealed interface PendingDelete {
    data class Star(val star: RssStar) : PendingDelete
    data object Group : PendingDelete
    data object All : PendingDelete
}

@Composable
private fun RssFavoritesScreen(
    onItemClick: (RssStar) -> Unit,
    onBackClick: () -> Unit,
) {
    val scope = rememberCoroutineScope()

    var groups by remember { mutableStateOf(emptyList<String>()) }
    var selectedIndex by rememberSaveable { mutableIntStateOf(0) }
    var stars by remember { mutableStateOf(emptyList<RssStar>()) }
    var menuExpanded by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<PendingDelete?>(null) }

    LaunchedEffect(Unit) {
        appDb.rssStarDao.flowGroups().catch {
            AppLog.put("订阅收藏分组获取失败\n${it.localizedMessage}", it)
        }.flowOn(IO).collect { list ->
            groups = list
            // 删掉当前分组后下标会越界，退回最后一个
            if (selectedIndex > list.lastIndex) {
                selectedIndex = list.lastIndex.coerceAtLeast(0)
            }
        }
    }

    val currentGroup = groups.getOrNull(selectedIndex).orEmpty()

    LaunchedEffect(currentGroup) {
        if (currentGroup.isEmpty()) {
            stars = emptyList()
            return@LaunchedEffect
        }
        appDb.rssStarDao.flowByGroup(currentGroup).catch {
            AppLog.put("订阅收藏列表获取失败\n${it.localizedMessage}", it)
        }.flowOn(IO).collect {
            stars = it
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column {
                TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        ),
                        title = { Text(text = stringResource(R.string.favorites), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                        navigationIcon = {
                                        IconButton(onClick = onBackClick) {
                                            Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                                        }
                                    },
                        actions = {
                                        Box {
                                            IconButton(onClick = { menuExpanded = true }, enabled = groups.isNotEmpty()) {
                                                Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more))
                                            }
                                            FavoritesOverflowMenu(
                                                expanded = menuExpanded,
                                                onDismissRequest = { menuExpanded = false },
                                                groups = groups,
                                                selectedIndex = selectedIndex,
                                                onSelectGroup = { selectedIndex = it },
                                                onDeleteGroup = { pendingDelete = PendingDelete.Group },
                                                onDeleteAll = { pendingDelete = PendingDelete.All },
                                            )
                                        }
                                    },
                    )
                // 只有一个分组时没有可切的，旧版同样是 gone
                if (groups.size > 1) {
                    PrimaryScrollableTabRow(
                        selectedTabIndex = selectedIndex,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = AppDimens.screenPadding,
                                vertical = AppSpacing.sm,
                            ),
                        edgePadding = 0.dp,
                    ) {
                        groups.forEachIndexed { index, label ->
                            Tab(
                                selected = index == selectedIndex,
                                onClick = { selectedIndex = index },
                                text = { Text(text = label, maxLines = 1) },
                            )
                        }
                    }
                }
            }
        },
    ) { paddingValues ->
        Box(
            modifier = Modifier.fillMaxSize().padding(paddingValues),
            // 空态列自身不带 fillMaxSize，靠外层 Box 摆到内容区正中
            contentAlignment = Alignment.Center,
        ) {
            if (stars.isEmpty()) {
                run {
                    val emptyModifier: Modifier = Modifier
                    val emptyIcon: (@Composable () -> Unit)? = null
                    val emptyTitle: String? = stringResource(R.string.rss_star_empty)
                    val emptyDescription: String? = null
                    val emptyTitleColor: Color? = null
                    val emptyActions: (@Composable () -> Unit)? = null
                    Column(
                        modifier = emptyModifier.padding(horizontal = AppSpacing.xxl, vertical = AppSpacing.xxl),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        if (emptyIcon != null) {
                            Box(modifier = Modifier.padding(bottom = AppSpacing.lg)) {
                                emptyIcon()
                            }
                        }
                        if (emptyTitle != null) {
                            Text(
                                text = emptyTitle,
                                style = MaterialTheme.typography.titleMedium.copy(textAlign = TextAlign.Center),
                                color = emptyTitleColor ?: MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        if (emptyTitle != null && emptyDescription != null) {
                            Spacer(modifier = Modifier.height(AppSpacing.sm))
                        }
                        if (emptyDescription != null) {
                            Text(
                                text = emptyDescription,
                                style = MaterialTheme.typography.bodyMedium.copy(textAlign = TextAlign.Center),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (emptyActions != null) {
                            Spacer(modifier = Modifier.height(AppSpacing.lg))
                            emptyActions()
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = navigationBarBottomInset),
                ) {
                    // 同一条收藏的 origin+link 是主键，天然唯一
                    items(stars, key = { "${it.origin}\u0000${it.link}" }) { star ->
                        RssStarItem(
                            star = star,
                            onClick = { onItemClick(star) },
                            onLongClick = { pendingDelete = PendingDelete.Star(star) },
                        )
                    }
                }
            }
        }
    }

    // ConfirmDialog 是 Compose 弹窗，挂在页面组合里即可，不需要再借 FragmentManager
    val delete = pendingDelete
    if (delete != null) {
        // 文案先在外面取：stringResource 是 @Composable，不能进 buildString 的 lambda
        val sureDel = stringResource(R.string.sure_del)
        val groupLabel = stringResource(R.string.group)
        val allLabel = stringResource(R.string.all)
        val favoriteLabel = stringResource(R.string.favorite)
        val text = when (delete) {
            is PendingDelete.Star -> "$sureDel\n<${delete.star.title}>"
            PendingDelete.Group -> "$sureDel\n<$currentGroup>$groupLabel"
            PendingDelete.All -> "$sureDel\n<$allLabel>$favoriteLabel"
        }
        ConfirmDialog(
            title = stringResource(R.string.draw),
            text = text,
            confirmText = stringResource(R.string.delete),
            destructive = true,
            onConfirm = {
                pendingDelete = null
                // 删除后列表由 Room 重发，不需要手动刷新
                scope.launch(IO) {
                    when (delete) {
                        is PendingDelete.Star -> appDb.rssStarDao.delete(
                            delete.star.origin,
                            delete.star.link,
                        )

                        PendingDelete.Group -> appDb.rssStarDao.deleteByGroup(currentGroup)
                        PendingDelete.All -> appDb.rssStarDao.deleteAll()
                    }
                }
            },
            onDismissRequest = { pendingDelete = null },
        )
    }
}

/**
 * 溢出菜单：分组跳转 + 两个清空入口。
 *
 * 旧版是 AppCompat 的 `SubMenu`（标题还要逐个走 `eInkGrayscale()` 才不至于在墨水屏上
 * 露出彩色 emoji）。下拉菜单内部已整层罩灰阶，这里不用再单独处理。
 */
@Composable
private fun FavoritesOverflowMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    groups: List<String>,
    selectedIndex: Int,
    onSelectGroup: (Int) -> Unit,
    onDeleteGroup: () -> Unit,
    onDeleteAll: () -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismissRequest) {
        // 用 for 而不是 forEachIndexed：后者的 lambda 不是 @Composable 上下文，
        // 里面调 DropdownMenuItem 这类 @Composable 会直接编译失败
        for (index in groups.indices) {
            val group = groups[index]
            val checkIcon: (@Composable () -> Unit)? = if (index == selectedIndex) {
                {
                    Icon(imageVector = Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(AppIcons.sm))
                }
            } else {
                null
            }
            DropdownMenuItem(text = { Text(group) }, trailingIcon = checkIcon, onClick = {
                onDismissRequest()
                onSelectGroup(index)
            })
        }
        if (groups.isNotEmpty()) {
            HorizontalDivider()
        }
        DropdownMenuItem(text = { Text(text = stringResource(R.string.delete_select_group)) }, onClick = {
            onDismissRequest()
            onDeleteGroup()
        })
        DropdownMenuItem(text = { Text(text = stringResource(R.string.delete_all)) }, onClick = {
            onDismissRequest()
            onDeleteAll()
        })
    }
}

/**
 * 收藏条目：标题（最多两行）+ 发布日期，右侧可选封面。
 *
 * 尺寸对齐旧 `item_rss_article.xml`：整行最小 100dp、左右 16dp、标题 16sp 粗体、
 * 日期 12sp 斜体、封面 110×68dp 且无图时不占位。
 *
 * 与旧 `RssFavoritesAdapter` 的唯一差别：旧版加载失败会 `gone()` 掉 ImageView 让文字回流，
 * [AppImage] 没有失败回调，只能留住这块 110×68dp 的空位（不画占位图，视觉上仍是空白）。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RssStarItem(
    star: RssStar,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(appRadius()))
            .combinedClickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .heightIn(min = 100.dp)
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
        verticalAlignment = Alignment.Top,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = star.title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontFamily = LocalAppFonts.current.body,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val pubDate = star.pubDate
            if (!pubDate.isNullOrEmpty()) {
                Text(
                    text = pubDate,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = LocalAppFonts.current.body,
                        fontStyle = FontStyle.Italic,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = AppSpacing.sm),
                )
            }
        }
        val image = star.image
        if (!image.isNullOrEmpty()) {
            Spacer(modifier = Modifier.width(AppSpacing.lg))
            // 走统一的 AppImage（theme-styles.md §7.3），不用 glide-compose 的 GlideImage：
            // 后者是实验 API，且没有按控件尺寸 override，列表滑过去会全尺寸解码
            AppImage(
                modifier = Modifier.size(width = 110.dp, height = 68.dp),
                model = image,
                contentDescription = null,
                // 图片是订阅源返回的站内相对地址时，要靠 origin 补全
                sourceOrigin = star.origin,
                cornerRadius = 4.dp,
                contentScale = ContentScale.Crop,
            )
        }
    }
}
