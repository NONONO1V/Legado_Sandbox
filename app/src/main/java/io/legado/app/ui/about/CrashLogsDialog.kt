@file:OptIn(ExperimentalMaterial3Api::class)

package io.legado.app.ui.about
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api

import android.app.Application
import android.net.Uri
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.viewModels
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.base.BaseViewModel
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.shwidget.PlainTextDialog
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.utils.FileDoc
import io.legado.app.utils.FileUtils
import io.legado.app.utils.delete
import io.legado.app.utils.find
import io.legado.app.utils.getFile
import io.legado.app.utils.list
import io.legado.app.utils.setLayout
import io.legado.app.utils.toastOnUi
import java.io.FileFilter
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import io.legado.app.ui.widget.components.M3Input
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FormatClear
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.TopAppBar
import androidx.compose.foundation.clickable
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.ripple
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import io.legado.app.ui.theme.appRadius

/**
 * 崩溃日志弹窗。
 *
 * 整页 Compose 化：原为 `BaseDialogFragment(R.layout.dialog_recycler_view)` +
 * AppCompat Toolbar + `RecyclerAdapter`，View 体系接不住 M3 主题。现在外壳是
 * 原生顶栏 + 输入框 + `LazyColumn`，点开日志文件用 [PlainTextDialog] 显示。
 *
 * [CrashViewModel] 的加载 / 读取 / 清除逻辑逐行保留，只是观察方式从
 * `viewLifecycleOwner` 换成 Compose 的 `LocalLifecycleOwner`（项目没引
 * `runtime-livedata`，用不了 `observeAsState`）。
 */
class CrashLogsDialog : BaseComposeDialogFragment() {

    private val viewModel by viewModels<CrashViewModel>()

    override fun onStart() {
        super.onStart()
        setLayout(ViewGroup.LayoutParams.MATCH_PARENT, 0.9f)
    }

    @Composable
    override fun ComposeDialogContent() {
        CrashLogsContent(
            viewModel = viewModel,
            onDismiss = { dismissAllowingStateLoss() },
        )
    }

    /**
     * 崩溃日志对话框的 ViewModel。
     *
     * 负责加载、读取和清除崩溃日志文件；逻辑与旧实现逐行一致。
     */
    class CrashViewModel(application: Application) : BaseViewModel(application) {

        val logLiveData = MutableLiveData<List<FileDoc>>()

        /**
         * 从「应用外部缓存目录的 crash 子目录」与「用户备份路径下的 crash 目录」两处加载，
         * 按文件名降序排列并去重。
         */
        fun initData() {
            execute {
                val list = arrayListOf<FileDoc>()
                context.externalCacheDir
                    ?.getFile("crash")
                    ?.listFiles(FileFilter { it.isFile })
                    ?.forEach {
                        list.add(FileDoc.fromFile(it))
                    }
                val backupPath = AppConfig.backupPath
                if (!backupPath.isNullOrEmpty()) {
                    val uri = Uri.parse(backupPath)
                    FileDoc.fromUri(uri, true)
                        .find("crash")
                        ?.list {
                            !it.isDir
                        }?.let {
                            list.addAll(it)
                        }
                }
                return@execute list.sortedByDescending { it.name }.distinctBy { it.name }
            }.onSuccess {
                logLiveData.postValue(it)
            }
        }

        /** 读取指定日志文件的内容 */
        fun readFile(fileDoc: FileDoc, success: (String) -> Unit) {
            execute {
                String(fileDoc.readBytes())
            }.onSuccess {
                success.invoke(it)
            }.onError {
                context.toastOnUi(it.localizedMessage)
            }
        }

        /** 清除两处 crash 目录下的全部日志，完成后重新加载 */
        fun clearCrashLog() {
            execute {
                context.externalCacheDir
                    ?.getFile("crash")
                    ?.let {
                        FileUtils.delete(it, false)
                    }
                val backupPath = AppConfig.backupPath
                if (!backupPath.isNullOrEmpty()) {
                    val uri = Uri.parse(backupPath)
                    FileDoc.fromUri(uri, true)
                        .find("crash")
                        ?.delete()
                }
            }.onError {
                context.toastOnUi(it.localizedMessage)
            }.onFinally {
                initData()
            }
        }
    }
}

@Composable
private fun CrashLogsContent(
    viewModel: CrashLogsDialog.CrashViewModel,
    onDismiss: () -> Unit,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var allLogs by remember { mutableStateOf<List<FileDoc>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var detail by remember { mutableStateOf<Pair<String, String>?>(null) }

    DisposableEffect(viewModel, lifecycleOwner) {
        val observer = Observer<List<FileDoc>> { allLogs = it }
        viewModel.logLiveData.observe(lifecycleOwner, observer)
        onDispose { viewModel.logLiveData.removeObserver(observer) }
    }

    LaunchedEffect(viewModel) { viewModel.initData() }

    val key = query.trim()
    val visible = remember(allLogs, key) {
        if (key.isEmpty()) allLogs else allLogs.filter { it.name.contains(key, ignoreCase = true) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        TopAppBar(
            title = { Text(text = stringResource(R.string.crash_log), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
            navigationIcon = {
                IconButton(onClick = onDismiss) {
                    Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.close))
                }
            },
            actions = {
                IconButton(onClick = {
                    searching = !searching
                    if (!searching) query = ""
                }) {
                    Icon(imageVector = Icons.Outlined.Search, contentDescription = stringResource(R.string.search))
                }
                IconButton(onClick = { viewModel.clearCrashLog() }) {
                    Icon(imageVector = Icons.Outlined.FormatClear, contentDescription = stringResource(R.string.clear))
                }
            },
        )
        if (searching) {
            M3Input(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = AppSpacing.md,
                        end = AppSpacing.md,
                        top = AppSpacing.xs,
                        bottom = AppSpacing.xs,
                    ),
                placeholder = stringResource(R.string.search),
            )
        }
        // 过滤后一条都不剩：走统一空态，别留一片空白
        if (visible.isEmpty()) {
            run {
                val emptyModifier: Modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                val emptyIcon: (@Composable () -> Unit)? = {
                    Icon(imageVector = Icons.Outlined.SearchOff, contentDescription = null, modifier = Modifier.size(32.dp))
                }
                val emptyTitle: String? = stringResource(R.string.search_empty_title)
                val emptyDescription: String? = stringResource(R.string.search_empty_desc)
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
            // 顶栏与搜索框已占一部分高度，列表吃剩下的（fillMaxSize 会让 Column 总高超限）
            LazyColumn(modifier = Modifier.weight(1f)) {
                itemsIndexed(visible, key = { _, doc -> doc.name }) { index, doc ->
                    if (index > 0) {
                        HorizontalDivider(modifier = Modifier.padding(start = AppSpacing.lg))
                    }
                    // 文件名是单行短文案，用标准列表行；搜索仍按文件名过滤
                    ListItem(
                        headlineContent = {
                            Text(
                                text = doc.name,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Medium,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        leadingContent = {
                            Icon(imageVector = Icons.Outlined.Description, contentDescription = null)
                        },
                        trailingContent = {
                            Icon(imageVector = Icons.Outlined.ChevronRight, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(
                            interactionSource = null,
                            indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                            onClick = {
                                viewModel.readFile(doc) { content ->
                                    detail = doc.name to content
                                }
                            }
                        ),
                    )
                }
            }
        }
    }

    detail?.let { (title, content) ->
        PlainTextDialog(
            title = title,
            content = content,
            onDismiss = { detail = null },
            monospace = true,
        )
    }
}
