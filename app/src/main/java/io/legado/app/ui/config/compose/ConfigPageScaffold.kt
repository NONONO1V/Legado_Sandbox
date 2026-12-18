@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.legado.app.ui.config.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.legado.app.R
import io.legado.app.ui.theme.AppSpacing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Search

/**
 * 设置子页的 M3 页面骨架：TopAppBar（返回 + 标题 + 动作槽）+ 可选搜索框 + 内容区。
 *
 * 宿主统一是 `BaseComposeActivity` + edge-to-edge。TopAppBar 自己消费状态栏 inset，
 * 内容区统一补导航栏 inset；各子页的列表不要再重复补，否则底部会叠双份留白。
 *
 * 根容器保持透明：壁纸由宿主的 decorView 层承载，这里铺实底会把壁纸盖掉，
 * 与「我的」等主界面的观感不一致。顶栏仍用 surfaceContainer 分层色，只占顶部一条。
 *
 * @param title 顶栏标题（调用方用 `stringResource` 解析后传入）
 * @param onBack 返回键：finish 宿主 Activity
 * @param actions 顶栏右侧动作槽（日夜切换 / 帮助 / 日志等）
 * @param searchQuery 与 [onSearchQueryChange] 同时非空时，顶栏下多一行搜索框
 * @param onSearchQueryChange 搜索关键词变化回调
 * @param content 内容区，填满顶栏以下剩余空间
 */
@Composable
fun ConfigPageScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    searchQuery: String? = null,
    onSearchQueryChange: ((String) -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
                actions = actions,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                    navigationIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .navigationBarsPadding(),
        ) {
            if (searchQuery != null && onSearchQueryChange != null) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
                    singleLine = true,
                    leadingIcon = {
                        Icon(imageVector = Icons.Outlined.Search, contentDescription = null)
                    },
                    placeholder = { Text(stringResource(R.string.search)) },
                )
            }
            Box(Modifier.weight(1f)) {
                content()
            }
        }
    }
}
