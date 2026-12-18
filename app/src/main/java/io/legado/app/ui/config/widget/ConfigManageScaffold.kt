@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.config.widget
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import io.legado.app.R
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.TopAppBarDefaults

/**
 * 配置管理通用 Scaffold。
 *
 * 封装了统一的 TopAppBar（含返回按钮、标题、多选/普通模式 actions）和可选的底部栏。
 * 底层复用原生 `Scaffold`，与页面级界面共用同一套 Scaffold 配置，避免两处配置漂移。
 * `Scaffold`/顶栏已是原生 M3 组件，本层不再需要额外收口。
 *
 * 多选模式沿用旧版管理页的行为：标题变成「已选择 N 项」，批量操作以文字形式排在顶栏右侧
 * （由调用方经 [multiSelectActions] 传入），底栏让位给列表，不再压一条图标操作栏。
 *
 * @param title 标题文本
 * @param isMultiSelectMode 是否处于多选模式
 * @param onBackClick 返回按钮回调
 * @param onExitMultiSelect 退出多选模式回调
 * @param modifier Modifier
 * @param selectedCount 多选模式下的已选数量，用于标题
 * @param actions 普通模式下的 TopAppBar actions 插槽
 * @param multiSelectActions 多选模式下的 TopAppBar actions 插槽
 * @param bottomBar 底部栏插槽（多选模式下不显示）
 * @param content 主内容区域
 */
@Composable
fun ConfigManageScaffold(
    title: String,
    isMultiSelectMode: Boolean,
    onBackClick: () -> Unit,
    onExitMultiSelect: () -> Unit,
    modifier: Modifier = Modifier,
    selectedCount: Int = 0,
    actions: @Composable RowScope.() -> Unit = {},
    multiSelectActions: @Composable RowScope.() -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    // 多选模式下系统返回键先退出多选，而不是直接退出页面（与旧版气泡页行为一致）
    BackHandler(enabled = isMultiSelectMode) {
        onExitMultiSelect()
    }
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = modifier,
        topBar = {
            TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    title = {
                        Text(
                            text = if (isMultiSelectMode) {
                                stringResource(R.string.selected, selectedCount)
                            } else {
                                title
                            },
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = {
                                if (isMultiSelectMode) {
                                    onExitMultiSelect()
                                } else {
                                    onBackClick()
                                }
                            }) {
                            Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                        }
                    },
                    actions = if (isMultiSelectMode) multiSelectActions else actions,
                )
        },
        bottomBar = {
            if (!isMultiSelectMode) {
                bottomBar()
            }
        },
        content = content,
    )
}
