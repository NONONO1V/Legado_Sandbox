@file:OptIn(ExperimentalMaterial3Api::class)

package io.legado.app.ui.permission
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import io.legado.app.R
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.widget.components.navigationBarBottomInset
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.Text
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.text.font.FontWeight
import io.legado.app.ui.theme.AppSpacing
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import io.legado.app.ui.theme.AppIcons
import androidx.compose.foundation.layout.size

/**
 * 权限管理主界面。
 *
 * 本页是「分组 + 行」的设置组形态（theme-styles.md §7.12.1 第三行），与「我的」页
 * 同一套原生设置容器：设置面板 + 分组标题 + 设置行。
 * 原来是自搓分组（裸文本标题 + `Card(containerColor = elevated)` + 40dp 主色浅底图标块
 * + 写死 72dp 的分隔线缩进），与其余配置子页不是一套口径，本次并入。
 */
@Composable
fun PermissionManageScreen(
    onBackClick: () -> Unit,
) {
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                title = { Text(text = stringResource(R.string.permission_manage), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            // 设置组列表：组间距走 panelSpacing，底部只加导航栏 inset，
            // 不再叠 top = 8.dp / bottom = 8.dp + inset 的双份留白
            contentPadding = PaddingValues(
                top = AppDimens.panelTopPadding,
                bottom = navigationBarBottomInset,
            ),
            verticalArrangement = Arrangement.spacedBy(AppDimens.panelSpacing),
        ) {
            items(
                count = permissionSections.size,
                key = { permissionSections[it].titleRes },
            ) { index ->
                PermissionSectionCard(section = permissionSections[index])
            }
        }
    }
}

/**
 * 一个权限分组：组级卡 + 组标题 + 若干设置行。
 *
 * 行底分隔线由原生设置行按「图标 + 间距」统一缩进，调用方不再写死 72dp；
 * 内边距沿用 M3 的 `AppSpacing.lg`，不再从主题 token 读取。
 */
@Composable
private fun PermissionSectionCard(
    section: PermissionSection,
) {
    Surface(
        modifier = Modifier.padding(horizontal = AppDimens.panelHorizontalPadding),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.medium,
    ) {
        Column {
            Text(
                text = stringResource(section.titleRes),
                style = MaterialTheme.typography.labelMedium.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = AppSpacing.lg,
                        top = AppSpacing.sm,
                        end = AppSpacing.lg,
                        bottom = AppSpacing.xxs,
                    ),
            )
            for ((index, permissionItem) in section.items.withIndex()) {
                ListItem(
                    headlineContent = {
                        Text(
                            text = stringResource(permissionItem.titleRes),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Medium,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    supportingContent = (stringResource(permissionItem.descRes))?.takeIf { it.isNotBlank() }?.let { sub ->
                        {
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    leadingContent = {
                        Icon(
                            imageVector = permissionItem.icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(AppIcons.md),
                        )
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier,
                )
            }
        }
    }
}

@Preview
@Composable
private fun PermissionSectionCardPreview() {
    PermissionSectionCard(
        section = permissionSections.first(),
    )
}
