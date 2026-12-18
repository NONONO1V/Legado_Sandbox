package io.legado.app.ui.config

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.legado.app.R
import io.legado.app.ui.autoTask.AutoTaskActivity
import io.legado.app.ui.book.storage.StorageManageActivity
import io.legado.app.ui.config.compose.ConfigRow
import io.legado.app.ui.config.compose.ConfigSection
import io.legado.app.ui.config.compose.ConfigSettingsScreen
import io.legado.app.ui.download.DownloadManageActivity
import io.legado.app.ui.file.FileManageActivity
import io.legado.app.ui.mcp.McpManageActivity
import io.legado.app.ui.module.ModuleStatusActivity
import io.legado.app.ui.permission.PermissionManageActivity
import io.legado.app.ui.source.recycle.SourceRecycleBinActivity
import io.legado.app.ui.urlRecord.UrlRecordActivity
import io.legado.app.utils.startActivity
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Verified

/**
 * 精准管理页的 Compose 实现（从 `PreciseManageFragment` 抽出）。
 *
 * 本页七项**全部是跳转**，不读写任何偏好值，所以这里只做「把 key 翻译成跳转」这一件事；
 * 骨架用原生 M3 `Scaffold` + `TopAppBar`，与「我的」页同口径。
 *
 * @param onBack 返回键：finish 宿主 Activity
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PreciseManageScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.precise_manage)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                    navigationIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .navigationBarsPadding(),
        ) {
            ConfigSettingsScreen(
                sections = preciseManageSections,
                onRowClick = { openPreciseManageRow(context, it) },
            )
        }
    }
}

/**
 * 行定义：key / 图标 / 文案与旧版 `pref_precise_manage.xml` 逐项对应，
 * key 沿用原来的偏好键，保证"哪一行点什么"不随文案改动而漂移。
 * 图标用 Lucide 矢量图，与「我的」页保持同一套视觉语言。
 */
private val preciseManageSections = listOf(
    ConfigSection(
        titleRes = null,
        rows = listOf(
            ConfigRow(
                key = "urlRecord",
                titleRes = R.string.url_record,
                icon = Icons.Outlined.Link,
                summaryRes = R.string.record_url_switch,
            ),
            ConfigRow(
                key = "storageManage",
                titleRes = R.string.cache_manage_title,
                icon = Icons.Outlined.Storage,
                summaryRes = R.string.cache_manage_summary,
            ),
            ConfigRow(
                key = "downloadManage",
                titleRes = R.string.download_manage,
                icon = Icons.Outlined.Download,
                summaryRes = R.string.download_manage_summary,
            ),
            ConfigRow(
                key = "autoTaskManage",
                titleRes = R.string.auto_task_manage,
                icon = Icons.Outlined.Alarm,
                summaryRes = R.string.auto_task_manage_desc,
            ),
            ConfigRow(
                key = "moduleStatus",
                titleRes = R.string.module_status,
                icon = Icons.Outlined.Extension,
                summaryRes = R.string.module_status_summary,
            ),
            ConfigRow(
                key = "sourceRecycleBin",
                titleRes = R.string.source_recycle_bin,
                icon = Icons.Outlined.Delete,
                summaryRes = R.string.source_recycle_bin_summary,
            ),
            ConfigRow(
                key = "fileManage",
                titleRes = R.string.file_manage,
                icon = Icons.Outlined.FolderOpen,
                summaryRes = R.string.file_manage_summary,
            ),
            ConfigRow(
                key = "permissionManage",
                titleRes = R.string.permission_manage,
                icon = Icons.Outlined.Verified,
                summaryRes = R.string.permission_manage_summary,
            ),
            ConfigRow(
                key = "mcpManage",
                titleRes = R.string.mcp_manage,
                icon = Icons.Outlined.Code,
                summaryRes = R.string.mcp_manage_desc,
            ),
        ),
    ),
)

private fun openPreciseManageRow(context: Context, key: String) {
    with(context) {
        when (key) {
            "urlRecord" -> startActivity<UrlRecordActivity>()
            "storageManage" -> startActivity<StorageManageActivity>()
            "downloadManage" -> startActivity<DownloadManageActivity>()
            "moduleStatus" -> startActivity<ModuleStatusActivity>()
            "autoTaskManage" -> startActivity<AutoTaskActivity>()
            "fileManage" -> startActivity<FileManageActivity>()
            "sourceRecycleBin" -> startActivity<SourceRecycleBinActivity>()
            "permissionManage" -> startActivity<PermissionManageActivity>()
            "mcpManage" -> startActivity<McpManageActivity>()
        }
    }
}
