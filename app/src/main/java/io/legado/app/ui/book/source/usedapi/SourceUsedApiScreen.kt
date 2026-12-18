@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package io.legado.app.ui.book.source.usedapi

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.Scaffold
import io.legado.app.ui.theme.appRadius
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.book.source.edit.BookSourceEditActivity
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ripple
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.theme.pageAccentColor
import io.legado.app.ui.theme.pageSecondaryTextColor
import io.legado.app.ui.widget.components.AppSearchBar
import io.legado.app.ui.widget.components.navigationBarBottomInset
import io.legado.app.utils.sendToClip
import io.legado.app.utils.toastOnUi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.TopAppBarDefaults

/**
 * 「源所用API」主界面。
 *
 * 展示一个书源用到的内置 API：
 * - 顶部 Tab 切换「已使用 / 未使用」，Tab 标签带数量统计
 * - 列表按分类分组，保留分类标题；命中的条目带对勾与强调色
 * - 顶栏开启复制模式后，点击条目复制 API 名称
 *
 * @param uiState 界面状态
 * @param onBackClick 返回按钮回调
 */
@Composable
fun SourceUsedApiScreen(
    uiState: SourceUsedApiUiState,
    sourceUrl: String,
    onBackClick: () -> Unit,
) {
    val context = LocalContext.current
    val accentColor = pageAccentColor()
    val secondaryTextColor = pageSecondaryTextColor()
    var searchKey by rememberSaveable { mutableStateOf("") }
    var searchVisible by rememberSaveable { mutableStateOf(false) }
    // 复制模式：开启后点击列表条目才复制名称，图标高亮提示
    var copyMode by rememberSaveable { mutableStateOf(false) }
    val onCopyName: (String) -> Unit = { name ->
        context.sendToClip(name)
        context.toastOnUi(context.getString(R.string.api_copied, name))
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    title = { Column {
                                Text(text = stringResource(R.string.source_used_api), style = MaterialTheme.typography.titleLarge, maxLines = 1)
                                Text(text = (uiState as? SourceUsedApiUiState.Ready)?.sourceName.orEmpty(), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            } },
                    navigationIcon = {
                        IconButton(onClick = onBackClick) {
                            Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                        }
                    },
                    actions = {
                                IconButton(onClick = {
                                    copyMode = !copyMode
                                    context.toastOnUi(
                                        if (copyMode) {
                                            R.string.api_copy_mode_enabled
                                        } else {
                                            R.string.api_copy_mode_disabled
                                        },
                                    )
                                }) {
                                    Icon(
                                        imageVector = Icons.Outlined.ContentCopy,
                                        contentDescription = stringResource(R.string.copy),
                                        // 复制模式开启才上强调色；未开启跟随默认图标色
                                        tint = if (copyMode) {
                                            accentColor
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                                IconButton(onClick = {
                                    if (searchVisible || searchKey.isNotEmpty()) {
                                        searchKey = ""
                                        searchVisible = false
                                    } else {
                                        searchVisible = true
                                    }
                                }) {
                                    Icon(imageVector = Icons.Outlined.Search, contentDescription = stringResource(R.string.action_search))
                                }
                            },
                )
        },
    ) { paddingValues ->
        when (val state = uiState) {
            is SourceUsedApiUiState.Loading -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(paddingValues),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(40.dp), color = accentColor)
                }
            }

            is SourceUsedApiUiState.NotFound -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(paddingValues),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.api_source_not_found),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = secondaryTextColor,
                            fontFamily = LocalAppFonts.current.body,
                        ),
                    )
                }
            }

            is SourceUsedApiUiState.Ready -> {
                ApiCatalogContent(
                    categories = state.categories,
                    sourceUrl = sourceUrl,
                    accentColor = accentColor,
                    secondaryTextColor = secondaryTextColor,
                    onCopyName = onCopyName,
                    searchKey = searchKey,
                    onSearchKeyChange = { searchKey = it },
                    showSearchField = searchVisible || searchKey.isNotEmpty(),
                    copyModeEnabled = copyMode,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                )
            }
        }
    }
}

/**
 * Tab 内容区：已使用/未使用切换，下方按分类展示（分类头可折叠）。
 */
@Composable
private fun ApiCatalogContent(
    categories: List<ApiCategory>,
    sourceUrl: String,
    accentColor: Color,
    secondaryTextColor: Color,
    onCopyName: (String) -> Unit,
    searchKey: String,
    onSearchKeyChange: (String) -> Unit,
    showSearchField: Boolean,
    copyModeEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var showingUsed by rememberSaveable { mutableStateOf(true) }
    // 正在查看使用位置的条目（非复制模式点击后弹出）
    var usageItem by remember { mutableStateOf<ApiItem?>(null) }
    // 折叠的分类（两个 Tab 共用，切换 Tab 不会重置）
    var collapsedTypes by remember { mutableStateOf(emptySet<ApiType>()) }
    val totalCount = categories.sumOf { it.items.size }
    val usedCount = categories.sumOf { it.usedCount }
    val searchKeyTrim = searchKey.trim()

    // 当前 Tab 与搜索词下的分类（保留分类头，空分类跳过）
    val visibleCategories = categories.mapNotNull { category ->
        category.items.filter {
            it.used == showingUsed &&
                (searchKeyTrim.isEmpty() || it.name.contains(searchKeyTrim, ignoreCase = true))
        }
            .takeIf { it.isNotEmpty() }
            ?.let { category.copy(items = it) }
    }

    Column(modifier = modifier) {
        PrimaryScrollableTabRow(
            selectedTabIndex = if (showingUsed) 0 else 1,
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = AppDimens.screenPadding,
                    vertical = AppSpacing.sm,
                ),
            edgePadding = 0.dp,
        ) {
            listOf(
                "${stringResource(R.string.api_used)} ($usedCount)",
                "${stringResource(R.string.api_not_used)} (${totalCount - usedCount})",
            ).forEachIndexed { index, label ->
                Tab(
                    selected = index == (if (showingUsed) 0 else 1),
                    onClick = { showingUsed = index == 0 },
                    text = { Text(text = label, maxLines = 1) },
                )
            }
        }

        // 搜索框固定在 Tab 下方，不随列表滚动，点击搜索图标即可见。
        // 用与书源检测页/缓存选择页同一只 AppSearchBar（自带左右 16dp 边距，不要再补）
        if (showSearchField) {
            AppSearchBar(
                query = searchKey,
                onQueryChange = onSearchKeyChange,
                hint = stringResource(R.string.action_search),
            )
        }

        val listState = rememberLazyListState()
        // Tab 切换后回到列表顶部，避免在残留在旧列表深处的滚动位置
        LaunchedEffect(showingUsed) {
            listState.scrollToItem(0)
        }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .weight(1f),
            contentPadding = PaddingValues(bottom = navigationBarBottomInset),
        ) {
            if (visibleCategories.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 64.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.api_empty_list),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = secondaryTextColor,
                                fontFamily = LocalAppFonts.current.body,
                            ),
                        )
                    }
                }
            } else {
                items(visibleCategories, key = { it.type.name }) { category ->
                    val collapsed = category.type in collapsedTypes
                    CategoryHeader(
                        category = category,
                        collapsed = collapsed,
                        accentColor = accentColor,
                        secondaryTextColor = secondaryTextColor,
                        onToggle = {
                            collapsedTypes = if (collapsed) {
                                collapsedTypes - category.type
                            } else {
                                collapsedTypes + category.type
                            }
                        },
                    )
                    if (!collapsed) {
                        category.items.forEach { item ->
                            ApiItemRow(
                                item = item,
                                accentColor = accentColor,
                                secondaryTextColor = secondaryTextColor,
                                onClick = {
                                    if (copyModeEnabled) {
                                        onCopyName(item.name)
                                    } else if (item.locations.isNotEmpty()) {
                                        usageItem = item
                                    } else {
                                        context.toastOnUi(R.string.api_no_usage)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
        // 非复制模式：展示使用位置弹窗，点击位置跳编辑器对应字段
        usageItem?.let { item ->
            ApiUsageLocationsDialog(
                item = item,
                accentColor = accentColor,
                secondaryTextColor = secondaryTextColor,
                onDismiss = { usageItem = null },
                onLocate = { location ->
                    usageItem = null
                    context.startActivity(
                        Intent(context, BookSourceEditActivity::class.java).apply {
                            putExtra("sourceUrl", sourceUrl)
                            putExtra("tabKey", location.tabKey)
                            putExtra("fieldKey", location.fieldKey)
                        },
                    )
                },
            )
        }
    }
}

/**
 * 「使用位置」弹窗：列出该 API 在书源中命中的全部字段及其代码片段。
 * 点击某一行跳转到书源编辑器对应字段。
 */
@Composable
private fun ApiUsageLocationsDialog(
    item: ApiItem,
    accentColor: Color,
    secondaryTextColor: Color,
    onDismiss: () -> Unit,
    onLocate: (ApiUsageLocation) -> Unit,
) {
    AlertDialog(
    onDismissRequest = onDismiss,
    title = {
        Text(text = stringResource(R.string.api_usage_locations, item.name), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 400.dp),
                ) {
                    items(item.locations, key = { it.tabKey + it.fieldKey + it.snippet.hashCode() }) { location ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(appRadius()))
                                .clickable(
                                    interactionSource = null,
                                    indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                                    onClick = { onLocate(location) },
                                )
                                // 面板自带 16dp 内边距，行内不再补横向 padding
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(imageVector = Icons.Outlined.ChevronRight, contentDescription = null, modifier = Modifier.padding(top = 2.dp), tint = accentColor)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "${location.tabKey}.${location.fieldKey}",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontFamily = LocalAppFonts.current.body,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = location.snippet,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = secondaryTextColor,
                                        fontFamily = LocalAppFonts.current.body,
                                    ),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
    },
    confirmButton = {
        TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.confirm)) }
    },
)
}

/**
 * 分类标题行（可点击折叠 / 展开）：左侧分类名、右侧条目数与展开箭头。
 */
@Composable
private fun CategoryHeader(
    category: ApiCategory,
    collapsed: Boolean,
    accentColor: Color,
    secondaryTextColor: Color,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(appRadius()))
            .clickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = onToggle,
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(
                when (category.type) {
                    ApiType.VARIABLE -> R.string.api_category_variable
                    ApiType.FUNCTION -> R.string.api_category_function
                    ApiType.SOURCE_METHOD -> R.string.api_category_source_method
                },
            ),
            style = MaterialTheme.typography.bodyMedium.copy(
                color = accentColor,
                fontFamily = LocalAppFonts.current.body,
                fontWeight = FontWeight.Medium,
            ),
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = "${category.items.size}",
            style = MaterialTheme.typography.bodySmall.copy(
                color = secondaryTextColor,
                fontFamily = LocalAppFonts.current.body,
            ),
        )
        Spacer(Modifier.width(8.dp))
        Icon(imageVector = if (collapsed) {
                Icons.Outlined.ExpandMore
            } else {
                Icons.Outlined.ExpandLess
            }, contentDescription = null, modifier = Modifier.size(18.dp), tint = secondaryTextColor)
    }
}

/**
 * 单个 API 条目：命中项对勾 + 高亮，未命中置灰，点击复制名称。
 */
@Composable
private fun ApiItemRow(
    item: ApiItem,
    accentColor: Color,
    secondaryTextColor: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(appRadius()))
            .clickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (item.used) {
            Icon(imageVector = Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp), tint = accentColor)
        } else {
            Spacer(Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = item.name,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = if (item.used) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    secondaryTextColor
                },
                fontFamily = LocalAppFonts.current.body,
            ),
        )
        Spacer(Modifier.weight(1f))
        if (item.used) {
            Text(
                text = stringResource(R.string.api_used),
                style = MaterialTheme.typography.bodySmall.copy(
                    color = accentColor,
                    fontFamily = LocalAppFonts.current.body,
                ),
            )
        }
    }
}
