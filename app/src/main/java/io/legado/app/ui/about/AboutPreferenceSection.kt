package io.legado.app.ui.about

import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.lifecycleScope
import io.legado.app.R
import io.legado.app.constant.AppConst.appInfo
import io.legado.app.constant.AppLog
import io.legado.app.help.CrashHandler
import io.legado.app.help.config.AppConfig
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.help.update.AppUpdate
import io.legado.app.ui.help.HelpDocDialog
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.ExpressiveMotionTheme
import io.legado.app.ui.widget.dialog.WaitDialog
import io.legado.app.utils.FileDoc
import io.legado.app.utils.compress.ZipUtils
import io.legado.app.utils.createFileIfNotExist
import io.legado.app.utils.createFolderIfNotExist
import io.legado.app.utils.delete
import io.legado.app.utils.externalCache
import io.legado.app.utils.find
import io.legado.app.utils.list
import io.legado.app.utils.openInputStream
import io.legado.app.utils.openOutputStream
import io.legado.app.utils.openUrl
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.delay
import splitties.init.appCtx
import java.io.File

/**
 * 关于页的设置项区（Compose 版）。
 *
 * 历史：本组件原先是 `AboutFragment`（`PreferenceFragmentCompat`），由 `AboutActivity`
 * 用 `AndroidView` + `FragmentContainerView` 嵌进来 —— 页面已是 Compose，内容区却是
 * View 体系，两套滚动与主题互不通气。现改为纯 Compose。
 *
 * 迁移口径（沿用本项目约定）：
 * - **UI 从零写**：沿用「我的」页的 M3 Expressive 分段列表（组标题在卡片之外、
 *   同组条目为连体卡片），与 `ConfigSettingsScreen` 保持同一观感，不套用 preference 的 layout。
 * - **逻辑层原样搬运**：检查更新、导出日志、创建堆转储、读 md 文件的协程与 IO 逻辑逐行照搬，
 *   只把 `Fragment` 换成宿主 `Activity`（Compose 侧拿不到 Fragment 引用）。
 */
@Composable
fun AboutPreferenceSection(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val activity = context.findActivity()

    // 检查更新要弹等待框；WaitDialog 是 View 体系的 Dialog，随宿主销毁即可
    val waitDialog = remember(context) { WaitDialog(context) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = AppDimens.panelTopPadding,
            bottom = AppDimens.panelSpacing,
        ),
        verticalArrangement = Arrangement.spacedBy(AppDimens.panelSpacing),
    ) {
        item(key = "basic") {
            AboutSection(
                titleRes = null,
                rows = listOf(
                    AboutRowData(
                        title = stringResource(R.string.contributors),
                        summary = stringResource(R.string.contributors_summary_sigma),
                        onClick = { context.openUrl(context.getString(R.string.contributors_url)) },
                    ),
                    AboutRowData(
                        title = stringResource(R.string.update_log),
                        summary = "${context.getString(R.string.version)} ${appInfo.versionName}",
                        onClick = {
                            activity?.showMdDialog(
                                title = context.getString(R.string.update_log),
                                content = context.readAsset("web/help/md/updateLog.md"),
                                helpDocName = "updateLog",
                            )
                        },
                    ),
                    AboutRowData(
                        title = stringResource(R.string.check_update),
                        onClick = { activity?.checkAppUpdate(waitDialog) },
                    ),
                ),
            )
        }

        item(key = "other") {
            AboutSection(
                titleRes = R.string.other,
                rows = listOf(
                    AboutRowData(
                        title = stringResource(R.string.crash_log),
                        onClick = { activity?.showDialogFragment<CrashLogsDialog>() },
                    ),
                    AboutRowData(
                        title = stringResource(R.string.save_log),
                        onClick = { activity?.saveLogToBackup() },
                    ),
                    AboutRowData(
                        title = stringResource(R.string.create_heap_dump),
                        onClick = { activity?.createHeapDumpToBackup() },
                    ),
                    AboutRowData(
                        title = stringResource(R.string.privacy_policy),
                        onClick = { activity?.showMdFile(R.string.privacy_policy, "privacyPolicy.md") },
                    ),
                    AboutRowData(
                        title = stringResource(R.string.license),
                        onClick = { activity?.showMdFile(R.string.license, "LICENSE.md") },
                    ),
                    AboutRowData(
                        title = stringResource(R.string.disclaimer),
                        onClick = { activity?.showMdFile(R.string.disclaimer, "disclaimer.md") },
                    ),
                ),
            )
        }
    }
}

/**
 * 关于页的一组设置，采用与「我的」页相同的 M3 Expressive 分段列表：
 * 组标题在卡片之外、主色加粗；同组条目由 [SegmentedListItem] 连成一片，项间 2dp。
 * 条目区包在 [ExpressiveMotionTheme] 内，按压形变等组件动效走 Expressive 方案。
 */
@Composable
private fun AboutSection(
    titleRes: Int?,
    rows: List<AboutRowData>,
) {
    Column(
        modifier = Modifier.padding(horizontal = AppDimens.panelHorizontalPadding),
    ) {
        titleRes?.let {
            Text(
                text = stringResource(it),
                style = MaterialTheme.typography.titleSmall.copy(
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                ),
                modifier = Modifier.padding(
                    start = AppSpacing.sm,
                    top = AppSpacing.xs,
                    end = AppSpacing.sm,
                    bottom = AppSpacing.sm,
                ),
            )
        }
        // 仅条目区局部切到 Expressive 动效，颜色 / 形状 / 排版继承外层主题
        ExpressiveMotionTheme {
            Column(
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
            ) {
                rows.forEachIndexed { index, row ->
                    val summaryText = row.summary?.takeIf { it.isNotBlank() }
                    SegmentedListItem(
                        onClick = row.onClick,
                        shapes = ListItemDefaults.segmentedShapes(index = index, count = rows.size),
                        colors = ListItemDefaults.segmentedColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
                        ),
                        contentPadding = if (summaryText == null) {
                            PaddingValues(AppSpacing.lg)
                        } else {
                            PaddingValues(horizontal = AppSpacing.lg, vertical = AppSpacing.md)
                        },
                        supportingContent = summaryText?.let { sub ->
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
                    ) {
                        Text(
                            text = row.title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Medium,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/** 关于页的一条设置项：标题、可选副标题与点击动作 */
private class AboutRowData(
    val title: String,
    val summary: String? = null,
    val onClick: () -> Unit,
)

/**
 * 取宿主 Activity。
 *
 * About 页的行点击都要弹 `DialogFragment`，而 `showDialogFragment` 是 `AppCompatActivity`
 * 的扩展；Compose 侧没有 Fragment 引用，只能从 Context 沿 `ContextWrapper` 链往上找。
 * 找不到时（理论上不会，本组件只在 AboutActivity 内使用）行点击退化为无操作。
 */
private tailrec fun Context.findActivity(): AboutActivity? = when (this) {
    is AboutActivity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** 从 assets 读文本。单个 md 缺失时返回空串而不是抛异常，避免整页崩。 */
private fun Context.readAsset(path: String): String = runCatching { assets.open(path).use { String(it.readBytes()) } }.getOrDefault("")

/**
 * 弹帮助文档类 md 对话框。
 *
 * `helpDocName` 非空时开启帮助模式：顶栏能切换文档 / 搜索，正文按需重载
 * （自定义帮助文档只在这条链上读得到）。
 */
private fun AboutActivity.showMdDialog(title: String, content: String, helpDocName: String) {
    showDialogFragment(HelpDocDialog.newInstance(title, content, helpDocName))
}

/** 弹只读 md 文件对话框（免责声明 / 许可 / 隐私政策）。 */
private fun AboutActivity.showMdFile(@StringRes titleRes: Int, fileName: String) {
    showDialogFragment(
        HelpDocDialog.newInstance(
            title = getString(titleRes),
            content = readAsset(fileName),
            helpDoc = null,
        ),
    )
}

private fun AboutActivity.readAsset(path: String): String = runCatching { assets.open(path).use { String(it.readBytes()) } }.getOrDefault("")

/**
 * 检查更新。逻辑层从 `AboutFragment.checkUpdate()` 原样搬运：
 * `AppUpdate.giteeUpdate.check()` 是挂起调用，仍需宿主的 lifecycleScope。
 */
private fun AboutActivity.checkAppUpdate(waitDialog: WaitDialog) {
    waitDialog.show()
    AppUpdate.giteeUpdate.run {
        check(lifecycleScope)
            .onSuccess {
                showDialogFragment(UpdateDialog(it))
            }.onError {
                appCtx.toastOnUi("${getString(R.string.check_update)}\n${it.localizedMessage}")
            }.onFinally {
                waitDialog.dismiss()
            }
    }
}

/** 保存日志到备份目录。逻辑层从 `AboutFragment.saveLog()` 原样搬运。 */
private fun AboutActivity.saveLogToBackup() {
    Coroutine.async {
        val backupPath = AppConfig.backupPath ?: let {
            appCtx.toastOnUi(R.string.backup_dir_not_set)
            return@async
        }
        if (!AppConfig.recordLog) {
            appCtx.toastOnUi(R.string.backup_log_not_enabled)
            delay(3000)
        }
        val doc = FileDoc.fromUri(Uri.parse(backupPath), true)
        copyLogs(doc)
        copyHeapDump(doc)
        appCtx.toastOnUi(R.string.backup_saved_to_dir)
    }.onError {
        AppLog.put("保存日志出错\n${it.localizedMessage}", it, true)
    }
}

/** 创建堆转储并复制到备份目录。逻辑层从 `AboutFragment.createHeapDump()` 原样搬运。 */
private fun AboutActivity.createHeapDumpToBackup() {
    Coroutine.async {
        val backupPath = AppConfig.backupPath ?: let {
            appCtx.toastOnUi(R.string.backup_dir_not_set)
            return@async
        }
        if (!AppConfig.recordHeapDump) {
            appCtx.toastOnUi(R.string.backup_heap_dump_not_enabled)
            delay(3000)
        }
        appCtx.toastOnUi(R.string.backup_heap_dump_start)
        System.gc()
        CrashHandler.doHeapDump(true)
        val doc = FileDoc.fromUri(Uri.parse(backupPath), true)
        if (!copyHeapDump(doc)) {
            appCtx.toastOnUi(R.string.backup_heap_dump_not_found)
        } else {
            appCtx.toastOnUi(R.string.backup_saved_to_dir)
        }
    }.onError {
        AppLog.put("保存堆转储失败\n${it.localizedMessage}", it)
    }
}

private fun AboutActivity.copyLogs(doc: FileDoc) {
    val cacheDir = appCtx.externalCache
    val logFiles = File(cacheDir, "logs")
    val crashFiles = File(cacheDir, "crash")
    val logcatFile = File(cacheDir, "logcat.txt")

    dumpLogcat(logcatFile)

    val zipFile = File(cacheDir, "logs.zip")
    ZipUtils.zipFiles(arrayListOf(logFiles, crashFiles, logcatFile), zipFile)

    doc.find("logs.zip")?.delete()

    zipFile.inputStream().use { input ->
        doc.createFileIfNotExist("logs.zip").openOutputStream().getOrNull()
            ?.use {
                input.copyTo(it)
            }
    }
    zipFile.delete()
}

private fun AboutActivity.copyHeapDump(doc: FileDoc): Boolean {
    val heapFile = FileDoc.fromFile(File(appCtx.externalCache, "heapDump")).list()
        ?.firstOrNull() ?: return false
    doc.find("heapDump")?.delete()
    val heapDumpDoc = doc.createFolderIfNotExist("heapDump")
    heapFile.openInputStream().getOrNull()?.use { input ->
        heapDumpDoc.createFileIfNotExist(heapFile.name).openOutputStream().getOrNull()
            ?.use {
                input.copyTo(it)
            }
    }
    return true
}

private fun AboutActivity.dumpLogcat(file: File) {
    try {
        val process = Runtime.getRuntime().exec("logcat -d")
        file.outputStream().use {
            process.inputStream.copyTo(it)
        }
    } catch (e: Exception) {
        AppLog.put("保存Logcat失败\n$e", e)
    }
}
