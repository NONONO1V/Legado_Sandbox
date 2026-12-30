@file:OptIn(ExperimentalMaterial3Api::class)

package io.legado.app.ui.debug
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.legado.app.R
import io.legado.app.ui.theme.AppSpacing
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import io.legado.app.ui.theme.AppIcons
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.material3.ripple
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import io.legado.app.ui.theme.appRadius

data class DebugTool(
    val titleRes: Int,
    val descRes: Int,
    val icon: ImageVector,
    val activityClass: Class<*>,
)

/**
 * 调试工具列表（Sh* 版）：顶栏 + 一块设置面板，逐行进入各个调试子页。
 *
 * 图标统一改用 Lucide，与「我的」及其它页面保持一致；行本身复用设置行，
 * 分隔线、图标着色、点击热区都由组件统一处理。
 */
@Composable
fun DebugToolsScreen(
    onBackClick: () -> Unit,
) {
    val context = LocalContext.current
    val tools = listOf(
        DebugTool(
            titleRes = R.string.debug_encode_tools,
            descRes = R.string.debug_encode_tools_desc,
            icon = Icons.Outlined.Code,
            activityClass = EncodeToolsActivity::class.java,
        ),
        DebugTool(
            titleRes = R.string.debug_http_request,
            descRes = R.string.debug_http_request_desc,
            icon = Icons.Outlined.Public,
            activityClass = HttpDebugActivity::class.java,
        ),
        DebugTool(
            titleRes = R.string.debug_curl_test,
            descRes = R.string.debug_curl_test_desc,
            icon = Icons.Outlined.Terminal,
            activityClass = CurlTestActivity::class.java,
        ),
        DebugTool(
            titleRes = R.string.debug_ping_test,
            descRes = R.string.debug_ping_test_desc,
            icon = Icons.Outlined.Wifi,
            activityClass = PingTestActivity::class.java,
        ),
        DebugTool(
            titleRes = R.string.debug_regex_test,
            descRes = R.string.debug_regex_test_desc,
            icon = Icons.Outlined.TextFields,
            activityClass = RegexTestActivity::class.java,
        ),
        DebugTool(
            titleRes = R.string.debug_timestamp,
            descRes = R.string.debug_timestamp_desc,
            icon = Icons.Outlined.Schedule,
            activityClass = TimestampConvertActivity::class.java,
        ),
    )

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
            title = {
                Column {
                    Text(text = stringResource(R.string.debug_tools), style = MaterialTheme.typography.titleLarge, maxLines = 1)
                    Text(text = stringResource(R.string.debug_tools_desc), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            },
            navigationIcon = {
                IconButton(onClick = onBackClick) {
                    Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                }
            },
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                horizontal = AppSpacing.md,
                vertical = AppSpacing.sm,
            ),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Column {
                        tools.forEachIndexed { index, tool ->
                            ListItem(
                                headlineContent = {
                                    Text(
                                        text = stringResource(tool.titleRes),
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                supportingContent = (stringResource(tool.descRes))?.takeIf { it.isNotBlank() }?.let { sub ->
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
                                        imageVector = tool.icon,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(AppIcons.md),
                                    )
                                },
                                trailingContent = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Outlined.ChevronRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(AppIcons.sm),
                                        )
                                    }
                                },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(
                                    interactionSource = null,
                                    indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                                    enabled = true,
                                    onClick = {
                                        context.startActivity(Intent(context, tool.activityClass))
                                    },
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}
