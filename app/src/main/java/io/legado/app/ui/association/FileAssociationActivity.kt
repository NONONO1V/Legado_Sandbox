package io.legado.app.ui.association

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.core.os.postDelayed
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.lifecycleScope
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.constant.AppLog
import io.legado.app.exception.InvalidBooksDirException
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ApplicationThemeManager
import io.legado.app.lib.permission.Permissions
import io.legado.app.lib.permission.PermissionsCompat
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.utils.FileUtils
import io.legado.app.utils.buildMainHandler
import io.legado.app.utils.canRead
import io.legado.app.utils.checkWrite
import io.legado.app.utils.externalFiles
import io.legado.app.utils.getFile
import io.legado.app.utils.isContentScheme
import io.legado.app.utils.readUri
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity
import io.legado.app.utils.startActivityForBook
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.layout.size

/**
 * 文件关联（「用其他应用打开」）宿主。
 *
 * 旧实现是 `VMBaseActivity<ActivityTranslucenceBinding, …>`：`activity_translucence.xml`
 * 只有一个 `RotateLoading`，页面全程只做「转圈 → 分发 → 关掉」，唯一的交互是文件名
 * 不被支持时弹一个 View 的 `alert`。
 *
 * 现在换成 [BaseComposeActivity] + [transparentWindow]：
 * - 窗口仍走 manifest 的 `AppTheme.Transparent`（跳过 `initLegadoComposeTheme`，
 *   否则会被日/夜主题覆盖成不透明全屏），Compose 根不画纯色底；
 * - 压暗沿用旧布局的 `@color/transparent50`（`#50000000`，夜间是 `#50ffffff`），
 *   用 `colorResource` 取，跟着 night 资源走；
 * - 转圈从 `RotateLoading` 换成加载圈，可见性由 [loading] 驱动；
 * - 「不支持的文件」确认框从 View `alert` 换成原生 `AlertDialog`，[unsupported] 非空即渲染。
 *
 * 交付给 Compose 的只有「转圈显不显示」「有没有待确认的文件」两个状态；导入分发、
 * 权限申请、写入书籍目录全部留在这里。布局文件 `activity_translucence.xml` 不删
 * ——`OnLineImportActivity` / `OpenUrlConfirmActivity` / `VerificationCodeActivity`
 * 仍在用它。
 */
class FileAssociationActivity : BaseComposeActivity() {

    private val viewModel by viewModels<FileAssociationViewModel>()

    /** 转圈：旧版是直接切 `binding.rotateLoading` 的可见性 */
    private var loading by mutableStateOf(true)

    /** 待确认的「不支持的文件」，非空即弹确认框（旧版是 View 的 `alert`） */
    private var unsupported by mutableStateOf<Pair<Uri, String>?>(null)

    private val localBookTreeSelect = registerForActivityResult(HandleFileContract()) {
        intent.data?.let { uri ->
            it.uri?.let { treeUri ->
                AppConfig.defaultBookTreeUri = treeUri.toString()
                importBook(treeUri, uri)
            } ?: let {
                val storageHelp = String(assets.open("storageHelp.md").readBytes())
                toastOnUi(storageHelp)
                importBook(null, uri)
            }
        }
    }

    private val handler by lazy {
        buildMainHandler()
    }

    /**
     * 弹窗型半透明页：保留 manifest 的 `AppTheme.Transparent`，Compose 根不画纯色底，
     * 压暗由本页自己的 `transparent50` 底与原生弹窗遮罩提供。
     */
    override fun transparentWindow(): Boolean = true

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        viewModel.importBookLiveData.observe(this) { uri ->
            importBook(uri)
        }
        viewModel.importThemeLiveData.observe(this) { uri ->
            importTheme(uri)
        }
        viewModel.onLineImportLive.observe(this) {
            startActivity<OnLineImportActivity> {
                data = it
            }
            finish()
        }
        viewModel.successLive.observe(this) {
            when (it.first) {
                "bookSource" -> showDialogFragment(ImportBookSourceDialog(it.second, true))
                "rssSource" -> showDialogFragment(ImportRssSourceDialog(it.second, true))
                "replaceRule" -> showDialogFragment(ImportReplaceRuleDialog(it.second, true))
                "txtRule" -> showDialogFragment(ImportTxtTocRuleDialog(it.second, true))
                "dictRule" -> showDialogFragment(ImportDictRuleDialog(it.second, true))
            }
        }
        viewModel.errorLive.observe(this) {
            loading = false
            toastOnUi(it)
            handler.postDelayed(2000) {
                finish()
            }
        }
        viewModel.openBookLiveData.observe(this) {
            loading = false
            startActivityForBook(it)
            finish()
        }
        viewModel.notSupportedLiveData.observe(this) { data ->
            loading = false
            unsupported = data
        }
        dispatchIntent()
    }

    private fun dispatchIntent() {
        when (intent.action) {
            Intent.ACTION_SEND -> {
                if (isSupportedSharedImportMimeType(intent.type)) {
                    dispatchSharedIntent()
                } else {
                    viewModel.reportInvalidSharedContent()
                }
            }
            else -> intent.data?.let { data ->
                if (data.isContentScheme() && data.canRead()) {
                    viewModel.dispatchIntent(data)
                } else {
                    PermissionsCompat.Builder()
                        .addPermissions(*Permissions.Group.STORAGE)
                        .rationale(R.string.tip_perm_request_storage)
                        .onGranted {
                            viewModel.dispatchIntent(data)
                        }.onDenied {
                            toastOnUi("请求存储权限失败。")
                            handler.postDelayed(2000) {
                                finish()
                            }
                        }.request()
                }
            } ?: finish()
        }
    }

    private fun dispatchSharedIntent() {
        val uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
        val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
        when {
            uri != null -> viewModel.dispatchSharedUri(uri)
            !text.isNullOrBlank() -> viewModel.dispatchSharedText(text)
            else -> viewModel.reportInvalidSharedContent()
        }
    }

    @Composable
    override fun ComposeContent() {
        FileAssociationContent(
            loading = loading,
            unsupported = unsupported,
            onOpenAnyway = { uri ->
                unsupported = null
                importBook(uri)
            },
            onDismiss = {
                unsupported = null
                finish()
            },
        )
    }

    private fun importBook(uri: Uri) {
        if (uri.isContentScheme()) {
            val treeUriStr = AppConfig.defaultBookTreeUri
            if (treeUriStr.isNullOrEmpty()) {
                localBookTreeSelect.launch {
                    title = getString(R.string.select_book_folder)
                    mode = HandleFileContract.DIR_SYS
                }
            } else {
                importBook(Uri.parse(treeUriStr), uri)
            }
        } else {
            importBook(null, uri)
        }
    }

    /**
     * 导入本 App 的原生主题包。
     *
     * 将 URI 对应的文件复制到临时目录，再交给 [ApplicationThemeManager.importFile] 解析。
     */
    private fun importTheme(uri: Uri) {
        lifecycleScope.launch {
            runCatching {
                withContext(IO) {
                    val file = externalFiles.getFile(
                        "themePackageImports",
                        "import_${System.currentTimeMillis()}.zip",
                    )
                    file.parentFile?.mkdirs()
                    contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(file).use { output -> input.copyTo(output) }
                    } ?: error(getString(R.string.file_not_exist))
                    try {
                        ApplicationThemeManager.importFile(file)
                    } finally {
                        file.delete()
                    }
                }
            }.onSuccess {
                loading = false
                toastOnUi(R.string.import_success)
                handler.postDelayed(1000) {
                    finish()
                }
            }.onFailure {
                loading = false
                val msg = "导入主题失败\n${it.localizedMessage}"
                AppLog.put(msg, it, dialogName = "文件关联")
                toastOnUi(msg)
                handler.postDelayed(2000) {
                    finish()
                }
            }
        }
    }

    private fun importBook(treeUri: Uri?, uri: Uri) {
        lifecycleScope.launch {
            runCatching {
                withContext(IO) {
                    if (treeUri == null) {
                        viewModel.importBook(uri)
                    } else if (treeUri.isContentScheme()) {
                        val treeDoc =
                            DocumentFile.fromTreeUri(this@FileAssociationActivity, treeUri)
                        if (!treeDoc!!.checkWrite()) {
                            throw InvalidBooksDirException(
                                "请重新设置书籍保存位置\nPermission Denial",
                            )
                        }
                        readUri(uri) { fileDoc, inputStream ->
                            val name = fileDoc.name
                            var doc = treeDoc.findFile(name)
                            if (doc == null || fileDoc.lastModified > doc.lastModified()) {
                                if (doc == null) {
                                    doc = treeDoc.createFile(FileUtils.getMimeType(name), name)
                                        ?: throw InvalidBooksDirException(
                                            "请重新设置书籍保存位置\nPermission Denial",
                                        )
                                }
                                contentResolver.openOutputStream(doc.uri)!!.use { oStream ->
                                    inputStream.copyTo(oStream)
                                    oStream.flush()
                                }
                            }
                            viewModel.importBook(doc.uri)
                        }
                    } else {
                        val treeFile = File(treeUri.path ?: treeUri.toString())
                        if (!treeFile.checkWrite()) {
                            throw InvalidBooksDirException(
                                "请重新设置书籍保存位置\nPermission Denial",
                            )
                        }
                        readUri(uri) { fileDoc, inputStream ->
                            val name = fileDoc.name
                            val file = treeFile.getFile(name)
                            if (!file.exists() || fileDoc.lastModified > file.lastModified()) {
                                FileOutputStream(file).use { oStream ->
                                    inputStream.copyTo(oStream)
                                    oStream.flush()
                                }
                            }
                            viewModel.importBook(Uri.fromFile(file))
                        }
                    }
                }
            }.onFailure {
                when (it) {
                    is InvalidBooksDirException -> localBookTreeSelect.launch {
                        title = getString(R.string.select_book_folder)
                        mode = HandleFileContract.DIR_SYS
                    }

                    else -> {
                        loading = false
                        val msg = "导入书籍失败\n${it.localizedMessage}"
                        AppLog.put(msg, it, dialogName = "文件关联")
                        toastOnUi(msg)
                        handler.postDelayed(2000) {
                            finish()
                        }
                    }
                }
            }
        }
    }
}

/**
 * 半透明宿主的两块内容：转圈与「不支持的文件」确认框。
 *
 * 取色与字号走 token 与 [LocalAppFonts]，不写死：底是旧布局的 `@color/transparent50`，
 * 正文用 `MaterialTheme.typography.bodyLarge`。
 *
 * @param loading 是否在导入/解析中（决定转圈显不显示）
 * @param unsupported 待确认的文件（uri 与文件名），非空即弹框
 * @param onOpenAnyway 用户确认「照旧打开」
 * @param onDismiss 取消/关闭：旧版三个出口（否、返回键、取消）都是 `finish()`
 */
@Composable
private fun FileAssociationContent(
    loading: Boolean,
    unsupported: Pair<Uri, String>?,
    onOpenAnyway: (Uri) -> Unit,
    onDismiss: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colorResource(R.color.transparent50)),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            CircularProgressIndicator(modifier = Modifier.size(36.dp))
        }
    }
    // 智能转换在嵌套 lambda 里容易被打断，先落到局部 val
    val pending = unsupported
    if (pending != null) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = {
                Text(text = stringResource(R.string.draw), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
            },
            text = {
                Text(
                    text = stringResource(R.string.file_not_supported, pending.second),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontFamily = LocalAppFonts.current.body,
                    ),
                )
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(text = stringResource(R.string.no))
                }
            },
            confirmButton = {
                Button(
                    onClick = { onOpenAnyway(pending.first) },
                ) {
                    Text(text = stringResource(R.string.yes))
                }
            },
        )
    }
}

internal fun isSupportedSharedImportMimeType(mimeType: String?): Boolean =
    mimeType.equals("text/plain", ignoreCase = true) ||
        mimeType.equals("text/*", ignoreCase = true) ||
        mimeType.equals("application/json", ignoreCase = true) ||
        mimeType.equals("application/epub+zip", ignoreCase = true) ||
        mimeType.equals("application/pdf", ignoreCase = true) ||
        mimeType.equals("application/zip", ignoreCase = true) ||
        mimeType.equals("application/x-zip-compressed", ignoreCase = true) ||
        mimeType.equals("application/x-rar-compressed", ignoreCase = true) ||
        mimeType.equals("application/vnd.rar", ignoreCase = true) ||
        mimeType.equals("application/x-7z-compressed", ignoreCase = true) ||
        mimeType.equals("application/mobi", ignoreCase = true) ||
        mimeType.equals("application/x-mobipocket-ebook", ignoreCase = true) ||
        mimeType.equals("application/azw", ignoreCase = true) ||
        mimeType.equals("application/azw3", ignoreCase = true) ||
        mimeType.equals("application/x-mobi8-ebook", ignoreCase = true) ||
        mimeType.equals("application/octet-stream", ignoreCase = true)
