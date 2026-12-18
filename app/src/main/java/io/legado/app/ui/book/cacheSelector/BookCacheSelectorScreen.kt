@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.book.cacheSelector
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.legado.app.R
import io.legado.app.ui.book.cacheSelector.components.BookCacheItemCard
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.theme.pageAccentColor
import io.legado.app.ui.widget.components.AppSearchBar
import io.legado.app.utils.ConvertUtils
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Help
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Surface

@Composable
fun BookCacheSelectorScreen(
    viewModel: BookCacheSelectorViewModel = viewModel(),
    onBackClick: () -> Unit,
    onSaveClick: () -> Unit,
    onExportClick: () -> Unit,
    onHelpClick: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val bookItems by viewModel.bookItems.collectAsStateWithLifecycle()
    val selectedCount by viewModel.selectedCount.collectAsStateWithLifecycle()
    val totalSelectedSize by viewModel.totalSelectedSize.collectAsStateWithLifecycle()
    var searchKey by rememberSaveable { mutableStateOf("") }
    var searchVisible by rememberSaveable { mutableStateOf(false) }

    val accentColor = pageAccentColor()
    val visibleBookItems = remember(bookItems, searchKey) {
        bookItems.filter { item ->
            searchKey.isBlank() ||
                item.book.name.contains(searchKey, ignoreCase = true) ||
                item.book.getRealAuthor().contains(searchKey, ignoreCase = true)
        }
    }
    val visibleAllSelected = viewModel.isAllSelected(visibleBookItems)

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                    title = { Text(text = stringResource(R.string.bcs_title), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                    navigationIcon = {
                        IconButton(onClick = onBackClick) {
                            Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                        }
                    },
                    actions = {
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
                                IconButton(onClick = onHelpClick) {
                                    Icon(imageVector = Icons.Outlined.Help, contentDescription = stringResource(R.string.help))
                                }
                                // 全选/取消全选：Ghost 底 + accent 文字色（accent 即 primary 槽位）
                                TextButton(
                                    onClick = {
                                        if (visibleAllSelected) {
                                            viewModel.deselectBooks(visibleBookItems.map { it.book })
                                        } else {
                                            viewModel.selectBooks(visibleBookItems.map { it.book })
                                        }
                                    },
                                    colors = ButtonDefaults.textButtonColors(
                                        contentColor = accentColor,
                                    ),
                                ) {
                                    Text(
                                        text = if (visibleAllSelected) {
                                            stringResource(R.string.bcs_deselect_all)
                                        } else {
                                            stringResource(R.string.select_all)
                                        },
                                    )
                                }
                            },
                )
        },
        bottomBar = {
            // 底栏不另糊 Surface：与缓存管理页同一口径，按钮直接落在页面底色上；
            // 背景延伸到导航条后面保持铺满，栏内按钮避开导航条以免被压住
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(onClick = onSaveClick, modifier = Modifier.weight(1f), enabled = selectedCount > 0,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentColor,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                    )) { Text(text = stringResource(R.string.bcs_save_selection)) }
                OutlinedButton(onClick = onExportClick, modifier = Modifier.weight(1f), enabled = selectedCount > 0,
                    border = BorderStroke(
                        1.dp,
                        if (selectedCount > 0) accentColor else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = accentColor,
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                    )) { Text(text = stringResource(R.string.bcs_export_selected)) }
            }
        },
    ) { paddingValues ->
        when (uiState) {
            is BookCacheSelectorUiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(40.dp), color = accentColor)
                }
            }
            is BookCacheSelectorUiState.Idle -> {
                LazyColumn(
                    modifier = Modifier.padding(paddingValues),
                    // 底栏高度与导航条 inset 已由 Scaffold 通过 paddingValues 计入，
                    // 这里再叠 navigationBarBottomInset 会多出一段空白。
                    contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // 汇总条
                    item {
                        if (searchVisible || searchKey.isNotEmpty()) {
                            BookCacheSearchField(
                                query = searchKey,
                                onQueryChange = { searchKey = it },
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                        SummaryBar(
                            selectedCount = selectedCount,
                            totalSize = totalSelectedSize,
                        )
                        Spacer(Modifier.height(4.dp))
                    }

                    if (visibleBookItems.isEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.no_book),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 32.dp),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontFamily = LocalAppFonts.current.body,
                                ),
                            )
                        }
                    } else {
                        items(
                            items = visibleBookItems,
                            key = { it.book.bookUrl },
                        ) { item ->
                            BookCacheItemCard(
                                item = item,
                                onToggleSelect = { viewModel.toggleSelect(item.book) },
                                accentColor = accentColor,
                            )
                        }
                    }

                    item {
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }
            is BookCacheSelectorUiState.Exporting -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(modifier = Modifier.size(40.dp), color = accentColor)
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = (uiState as BookCacheSelectorUiState.Exporting).message,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontFamily = LocalAppFonts.current.body,
                            ),
                        )
                    }
                }
            }
            is BookCacheSelectorUiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = (uiState as BookCacheSelectorUiState.Error).message,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.error,
                            fontFamily = LocalAppFonts.current.body,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun BookCacheSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
) {
    // 搜索框统一走 AppSearchBar：底色/描边跟随主题的搜索框槽位
    AppSearchBar(
        query = query,
        onQueryChange = onQueryChange,
        hint = stringResource(R.string.action_search),
    )
}

@Composable
private fun SummaryBar(
    selectedCount: Int,
    totalSize: Long,
) {
    val accentColor = pageAccentColor()
    Surface(
        // 与搜索框（自带 16dp）、书籍卡片保持同一水平边距，避免汇总条贴屏
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        color = cacheSelectorTintContainerColor(accentColor),
        shape = RoundedCornerShape(10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.bcs_selected_count, selectedCount),
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontFamily = LocalAppFonts.current.body,
                    fontWeight = FontWeight.Medium,
                ),
            )
            Text(
                text = stringResource(R.string.bcs_total_size, ConvertUtils.formatFileSize(totalSize)),
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = accentColor,
                    fontFamily = LocalAppFonts.current.body,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
        }
    }
}

@Composable
internal fun cacheSelectorTintContainerColor(accentColor: Color): Color {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.18f
    return if (isDark) {
        accentColor.copy(alpha = 0.16f)
    } else {
        accentColor.copy(alpha = 0.10f)
    }
}
