@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.module
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.legado.app.R
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.widget.components.navigationBarBottomInset
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.draw.clip

/**
 * 模块状态主界面
 * @param viewModel ViewModel实例
 * @param onBackClick 返回回调
 */
@Composable
fun ModuleStatusScreen(
    viewModel: ModuleStatusViewModel = viewModel(),
    onBackClick: () -> Unit,
) {
    // 收集状态流，自动更新UI
    val modules by viewModel.modules.collectAsStateWithLifecycle()
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    title = { Text(text = stringResource(R.string.module_status), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                    navigationIcon = {
                        IconButton(onClick = onBackClick) {
                            Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                        }
                    },
                    actions = {
                                // 刷新按钮
                                IconButton(onClick = viewModel::refresh) {
                                    Icon(imageVector = Icons.Outlined.Refresh, contentDescription = stringResource(R.string.refresh), modifier = Modifier.size(AppIcons.lg))
                                }
                            },
                )
        },
    ) { paddingValues ->
        // 模块列表
        LazyColumn(
            modifier = Modifier.padding(paddingValues),
            // 纯文本行列表（theme-styles.md §7.12.1）：行级卡自带左右边距与行间距，
            // 列表只补底部导航栏 inset，不再叠 top / verticalArrangement
            contentPadding = PaddingValues(bottom = navigationBarBottomInset),
        ) {
            items(modules, key = { it.name }) { module ->
                ModuleStatusCard(module)
            }
        }
    }
}

/**
 * 模块状态卡片
 *
 * 一行一个模块：状态点 + 名称 + 状态文本，**纯文本行**——走行级卡 [shListCard]
 * （与书源 / 替换规则 / RSS 源等管理页同一容器），不再自搓卡片 + 写死 16/14dp 内边距。
 *
 * @param module 模块状态项
 */
@Composable
private fun ModuleStatusCard(module: ModuleStatusItem) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs)
        .clip(MaterialTheme.shapes.small)
        .background(MaterialTheme.colorScheme.surfaceContainerLow)
        .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 状态指示点
        StatusDot(module.status)
        Spacer(modifier = Modifier.width(AppSpacing.md))
        // 模块名称
        Text(
            text = module.name,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = LocalAppFonts.current.body,
                fontWeight = FontWeight.Medium,
            ),
        )
        // 状态文本
        Text(
            text = module.status.label(),
            style = MaterialTheme.typography.bodyMedium.copy(
                color = module.status.color(),
                fontFamily = LocalAppFonts.current.body,
            ),
        )
    }
}

/**
 * 状态指示点（圆形色块）
 * @param status 运行状态
 */
@Composable
private fun StatusDot(status: ModuleRunStatus) {
    Box(
        modifier = Modifier
            .size(AppDimens.statusDotSize)
            .background(status.color(), CircleShape),
    )
}

/**
 * 获取状态对应的展示文案
 *
 * 文案已资源化（`module_status_running/idle/error/disabled` × 中英两份），
 * 不再硬编码中文——原 4 条是 archive 计划 C3 指出的漏网点。
 */
@Composable
private fun ModuleRunStatus.label(): String = when (this) {
    ModuleRunStatus.RUNNING -> stringResource(R.string.module_status_running)
    ModuleRunStatus.IDLE -> stringResource(R.string.module_status_idle)
    ModuleRunStatus.ERROR -> stringResource(R.string.module_status_error)
    ModuleRunStatus.DISABLED -> stringResource(R.string.module_status_disabled)
}

/**
 * 获取状态对应的颜色
 *
 * 「运行中」原来写死 `Color(0xFF2E7D32)` 深绿，是本页唯一不跟随主题的一块；
 * 语义色里没有 success 档，取强调色 MaterialTheme.colorScheme.primary（与选中态同源），
 * 换主题时这页整体跟着变。
 */
@Composable
private fun ModuleRunStatus.color(): Color = when (this) {
    ModuleRunStatus.RUNNING -> MaterialTheme.colorScheme.primary
    ModuleRunStatus.IDLE -> MaterialTheme.colorScheme.onSurfaceVariant // 灰色
    ModuleRunStatus.ERROR -> MaterialTheme.colorScheme.error // 红色
    ModuleRunStatus.DISABLED -> MaterialTheme.colorScheme.outlineVariant // 轮廓色
}
