package io.legado.app.ui.file

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.webkit.MimeTypeMap
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import androidx.lifecycle.lifecycleScope
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.constant.AppLog
import io.legado.app.help.IntentData
import io.legado.app.lib.dialogs.SelectItem
import io.legado.app.lib.permission.Permissions
import io.legado.app.lib.permission.PermissionsCompat
import io.legado.app.utils.SelectMultipleImagesContract
import io.legado.app.utils.checkWrite
import io.legado.app.utils.externalFiles
import io.legado.app.utils.getJsonArray
import io.legado.app.utils.isContentScheme
import io.legado.app.utils.launch
import io.legado.app.utils.toastOnUi
import io.legado.app.ui.shwidget.TextInputDialog
import splitties.init.appCtx
import java.io.File

/**
 * 文件/目录选择器宿主。
 *
 * 整页 Compose 化：原为半透明 XML 壳（`ActivityTranslucenceBinding`，仅一个隐藏的
 * RotateLoading，本类从未使用）+ View `alert { items(...) }` 选择列表。
 * 现在选择列表走 [HandleFileScreen]（对话框），两个手动输入弹窗走
 * [io.legado.app.ui.shwidget.TextInputDialog]，本类不再 inflate 该壳
 * （布局文件仍被 `ui/association` 下几个 Activity 复用，不删）。
 *
 * 分工：本类持数据、发起系统选择器、校验输入、回传结果；渲染全部交给 Compose。
 * 系统选择器取消时旧逻辑是直接 `finish()`（调用方按无结果处理），这里保持一致。
 */
class HandleFileActivity :
    BaseComposeActivity(),
    FilePickerDialog.CallBack {

    private val viewModel by viewModels<HandleFileViewModel>()
    private var mode = 0

    /** 系统选择器的 MIME 过滤：intent extra，[onActivityCreated] 读一次，分支里复用 */
    private var allowExtensions: Array<String>? = null

    /** 选项列表与标题：由 intent  extras 在 [onActivityCreated] 拼装，空则不渲染直接结束 */
    private var selectList: List<SelectItem<Int>> = emptyList()

    /** 弹窗标题。不能叫 `title`——会与 `Activity.getTitle()/setTitle()` 撞属性名 */
    private var dialogTitle: String = ""

    /**
     * 选项列表是否还显示。点任一项即收起——与旧 View `alert { items() }` 点击后自动
     * dismiss 一致；不收起会出现列表弹窗叠在系统选择器 / 二级弹窗下面。
     */
    private var listVisible by mutableStateOf(true)

    /** 手动输入弹窗类型；null 表示不显示。校验不过不关窗（与旧版 okButton 里 return 一致） */
    private var inputDialog by mutableStateOf<InputDialogKind?>(null)

    private enum class InputDialogKind { Directory, ImgSrc }

    private val selectDocTree =
        registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            uri?.let {
                if (uri.isContentScheme()) {
                    val modeFlags =
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    contentResolver.takePersistableUriPermission(uri, modeFlags)
                }
                onResult(Intent().setData(uri))
            } ?: finish()
        }

    /**
     * 系统文件选择器（单选）
     *
     * 用于 FILE 模式或 IMAGE 模式下多选不可用时的降级方案。
     */
    private val selectDoc = registerForActivityResult(ActivityResultContracts.OpenDocument()) {
        it?.let {
            if (it.isContentScheme()) {
                val modeFlags =
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                try {
                    contentResolver.takePersistableUriPermission(it, modeFlags)
                } catch (_: SecurityException) { }
            }
            onResult(Intent().setData(it))
        } ?: finish()
    }

    /**
     * 系统图片选择器（多选）
     *
     * 在 IMAGE 模式下使用，支持一次选择多张图片。
     * 结果通过 [onMultiResult] 以 ClipData 形式返回。
     */
    private val selectImage = registerForActivityResult(SelectMultipleImagesContract()) { uris ->
        if (uris.isEmpty()) {
            finish()
        } else {
            onMultiResult(uris)
        }
    }

    /**
     * 系统文件选择器（多选，仅 IMAGE 模式）
     *
     * 在 IMAGE 模式下作为「系统文件选择器」使用，支持多选。
     * 其他模式仍使用 [selectDoc]（单选）。
     */
    private val selectMultipleDocs =
        registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            if (uris.isNullOrEmpty()) {
                finish()
            } else {
                uris.forEach { uri ->
                    if (uri.isContentScheme()) {
                        val modeFlags =
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        try {
                            contentResolver.takePersistableUriPermission(uri, modeFlags)
                        } catch (_: SecurityException) {
                        }
                    }
                }
                onMultiResult(uris)
            }
        }

    /**
     * 弹窗型半透明页：保留 manifest 的 `AppTheme.Transparent`（否则被
     * [io.legado.app.ui.theme.initLegadoComposeTheme] 的日/夜主题覆盖成不透明全屏），
     * Compose 根不画纯色底，压暗由 [HandleFileScreen] 的对话框遮罩提供。
     */
    override fun transparentWindow(): Boolean = true

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        mode = intent.getIntExtra("mode", 0)
        allowExtensions = intent.getStringArrayExtra("allowExtensions")
        viewModel.errorLiveData.observe(this) {
            toastOnUi(it)
            finish()
        }
        val customActions = intent.getJsonArray<SelectItem<Int>>("otherActions")
        val selectList: ArrayList<SelectItem<Int>> =
            if (intent.getBooleanExtra("onlyOtherActions", false)) {
                arrayListOf<SelectItem<Int>>().apply {
                    customActions?.let { addAll(it) }
                }
            } else {
                when (mode) {
                    HandleFileContract.DIR_SYS -> getDirActions(true)
                    HandleFileContract.DIR -> getDirActions()
                    HandleFileContract.FILE -> getFileActions()
                    HandleFileContract.EXPORT -> arrayListOf(
                        SelectItem(getString(R.string.upload_url), 111),
                    ).apply {
                        addAll(getDirActions())
                        add(SelectItem(getString(R.string.export_to_clipboard), 114))
                    }

                    HandleFileContract.IMAGE -> getImageActions()
                    else -> arrayListOf()
                }
            }
        if (!intent.getBooleanExtra("onlyOtherActions", false)) {
            customActions?.let {
                selectList.addAll(it)
            }
        }
        if (selectList.isEmpty()) {
            finish()
            return
        }
        this.selectList = selectList
        dialogTitle = intent.getStringExtra("title") ?: let {
            when (mode) {
                HandleFileContract.EXPORT -> return@let getString(R.string.export)
                HandleFileContract.DIR -> return@let getString(R.string.select_folder)
                HandleFileContract.IMAGE -> return@let getString(R.string.select_image)
                else -> return@let getString(R.string.select_file)
            }
        }
    }

    @Composable
    override fun ComposeContent() {
        // 选项为空时 onActivityCreated 已 finish()，这里不再渲染，避免闪一帧空弹窗
        if (selectList.isEmpty()) return
        if (listVisible) {
            HandleFileScreen(
                title = dialogTitle,
                options = selectList,
                onItemClick = ::handleSelectItem,
                onDismiss = { finish() },
            )
        }
        inputDialog?.let { kind ->
            when (kind) {
                InputDialogKind.Directory -> TextInputDialog(
                    title = stringResource(R.string.manual_input),
                    initialValue = "",
                    placeholder = stringResource(R.string.enter_directory_path),
                    onConfirm = ::confirmDirectoryInput,
                    onDismissRequest = {
                        inputDialog = null
                        finish()
                    },
                )

                InputDialogKind.ImgSrc -> TextInputDialog(
                    title = stringResource(R.string.manual_input),
                    initialValue = "",
                    placeholder = stringResource(R.string.enter_img_src_path),
                    onConfirm = ::confirmImgSrcInput,
                    onDismissRequest = {
                        inputDialog = null
                        finish()
                    },
                )
            }
        }
    }

    /**
     * 选项点击。逻辑与原 View `alert { items(...) }` 回调逐分支等价：
     * 列表先收起（旧 alert 点击即 dismiss），再由各分支拉起选择器 / 二级弹窗 / 直接回传结束。
     */
    private fun handleSelectItem(item: SelectItem<Int>) {
        // 旧 alert 点击即收起，后续分支要么拉起选择器、要么弹二级弹窗，都不能留着列表
        listVisible = false
        when (item.value) {
            HandleFileContract.DIR -> kotlin.runCatching {
                selectDocTree.launch()
            }.onFailure {
                AppLog.put(getString(R.string.open_sys_dir_picker_error), it, true)
                checkPermissions {
                    FilePickerDialog.show(
                        supportFragmentManager,
                        mode = HandleFileContract.DIR,
                    )
                }
            }

            // IMAGE 模式：系统文件选择器使用多选，失败时降级为单选再降级为自带选择器
            HandleFileContract.FILE -> {
                if (mode == HandleFileContract.IMAGE) {
                    kotlin.runCatching {
                        selectMultipleDocs.launch(arrayOf("image/*"))
                    }.onFailure {
                        AppLog.put(getString(R.string.open_sys_dir_picker_error), it, true)
                        kotlin.runCatching {
                            selectDoc.launch(typesOfExtensions(allowExtensions))
                        }.onFailure {
                            checkPermissions {
                                FilePickerDialog.show(
                                    supportFragmentManager,
                                    mode = HandleFileContract.FILE,
                                    allowExtensions = allowExtensions,
                                )
                            }
                        }
                    }
                } else {
                    kotlin.runCatching {
                        selectDoc.launch(typesOfExtensions(allowExtensions))
                    }.onFailure {
                        AppLog.put(getString(R.string.open_sys_dir_picker_error), it, true)
                        checkPermissions {
                            FilePickerDialog.show(
                                supportFragmentManager,
                                mode = HandleFileContract.FILE,
                                allowExtensions = allowExtensions,
                            )
                        }
                    }
                }
            }

            // 系统图片选择器（多选）
            HandleFileContract.IMAGE -> {
                selectImage.launch()
            }

            10 -> checkPermissions {
                @Suppress("DEPRECATION")
                lifecycleScope.launchWhenResumed {
                    FilePickerDialog.show(
                        supportFragmentManager,
                        mode = HandleFileContract.DIR,
                    )
                }
            }

            11 -> checkPermissions {
                @Suppress("DEPRECATION")
                lifecycleScope.launchWhenResumed {
                    FilePickerDialog.show(
                        supportFragmentManager,
                        mode = HandleFileContract.FILE,
                        allowExtensions = allowExtensions,
                    )
                }
            }

            111 -> getFileData()?.let {
                viewModel.upload(it.first, it.second, it.third) { url ->
                    val uri = url.toUri()
                    setResult(RESULT_OK, Intent().setData(uri))
                    finish()
                }
            }

            112 -> checkPermissions {
                // 手动输入目录路径
                inputDialog = InputDialogKind.Directory
            }

            113 -> checkPermissions {
                // 手动输入图片链接
                inputDialog = InputDialogKind.ImgSrc
            }

            114 -> getFileData()?.let { fileData ->
                // 导出JSON到剪贴板(书单/书源/订阅)
                val file = fileData.second
                if (file is java.io.File && file.exists()) {
                    val json = file.readText()
                    setResult(RESULT_OK, Intent().putExtra("clipboard_json", json))
                    finish()
                }
            }

            else -> {
                val path = item.title
                val uri = if (path.isContentScheme()) {
                    path.toUri()
                } else {
                    Uri.fromFile(File(path))
                }
                onResult(Intent().setData(uri))
            }
        }
    }

    /**
     * 目录路径输入确认。校验不过只 toast、不关弹窗（与旧版 okButton 内 return 一致），
     * 通过则走 [onResult] 回传并结束。
     */
    private fun confirmDirectoryInput(inputPath: String) {
        if (inputPath.isBlank()) {
            toastOnUi(getString(R.string.empty_directory_input))
            return
        }
        val file = File(inputPath)
        if (file.exists() &&
            file.isDirectory &&
            isExternalStorage(file) &&
            file.checkWrite()
        ) {
            onResult(Intent().setData(Uri.fromFile(file)))
        } else {
            toastOnUi(getString(R.string.invalid_directory))
        }
    }

    /**
     * 图片链接/路径输入确认。http(s) 开头按链接回传，其余按本地文件校验。
     * 校验不过只 toast、不关弹窗（与旧版一致）。
     */
    private fun confirmImgSrcInput(inputPath: String) {
        if (inputPath.isBlank()) {
            toastOnUi(getString(R.string.empty_img_src_input))
            return
        }
        if (inputPath.startsWith("http", true)) {
            onResult(Intent().setData(inputPath.toUri()))
            return
        }
        val file = File(inputPath)
        if (file.exists() &&
            file.isFile &&
            isExternalStorage(file) &&
            file.canRead()
        ) {
            onResult(Intent().setData(Uri.fromFile(file)))
        } else {
            toastOnUi(getString(R.string.invalid_file_path))
        }
    }

    private fun isExternalStorage(path: File): Boolean {
        if (path.canonicalPath.startsWith(appCtx.externalFiles.parent!!)) {
            return false
        }
        try {
            if (Environment.isExternalStorageEmulated(path)) {
                return true
            }
        } catch (_: IllegalArgumentException) {
        }
        try {
            if (Environment.isExternalStorageRemovable(path)) {
                return true
            }
        } catch (_: IllegalArgumentException) {
        }
        return false
    }

    private fun getFileData(): Triple<String, Any, String>? {
        val fileName = intent.getStringExtra("fileName")
        val file = intent.getStringExtra("fileKey")?.let {
            IntentData.get<Any>(it)
        }
        val contentType = intent.getStringExtra("contentType")
        if (fileName != null && file != null && contentType != null) {
            return Triple(fileName, file, contentType)
        }
        return null
    }

    private fun getDirActions(onlySys: Boolean = false): ArrayList<SelectItem<Int>> = if (onlySys) {
        arrayListOf(
            SelectItem(getString(R.string.sys_folder_picker), HandleFileContract.DIR),
            SelectItem(getString(R.string.manual_input), 112), // 添加手动输入选项
        )
    } else {
        arrayListOf(
            SelectItem(getString(R.string.sys_folder_picker), HandleFileContract.DIR),
            SelectItem(getString(R.string.app_folder_picker), 10),
            SelectItem(getString(R.string.manual_input), 112), // 添加手动输入选项
        )
    }

    private fun getFileActions(): ArrayList<SelectItem<Int>> = arrayListOf(
        SelectItem(getString(R.string.sys_file_picker), HandleFileContract.FILE),
        SelectItem(getString(R.string.app_file_picker), 11),
    )

    private fun getImageActions(): ArrayList<SelectItem<Int>> = arrayListOf(
        SelectItem(getString(R.string.sys_image_picker), HandleFileContract.IMAGE),
    ).apply {
        addAll(getFileActions())
        add(SelectItem(getString(R.string.manual_input_img_src), 113)) // 手动输入图片链接
    }

    private fun checkPermissions(success: (() -> Unit)? = null) {
        PermissionsCompat.Builder()
            .addPermissions(*Permissions.Group.STORAGE)
            .rationale(R.string.tip_perm_request_storage)
            .onGranted {
                success?.invoke()
            }
            .onDenied {
                finish()
            }
            .onError {
                finish()
            }
            .request()
    }

    private fun typesOfExtensions(allowExtensions: Array<String>?): Array<String> {
        val types = hashSetOf<String>()
        if (allowExtensions.isNullOrEmpty()) {
            types.add("*/*")
        } else {
            allowExtensions.forEach {
                when (it) {
                    "*" -> types.add("*/*")
                    "txt", "xml" -> types.add("text/*")
                    else -> {
                        val mime = MimeTypeMap.getSingleton()
                            .getMimeTypeFromExtension(it)
                            ?: "application/octet-stream"
                        types.add(mime)
                    }
                }
            }
        }
        return types.toTypedArray()
    }

    /**
     * 处理多选结果：将 URI 列表通过 ClipData 返回给调用方。
     *
     * [HandleFileContract.parseResult] 会从 ClipData 中提取 URI 列表
     * 并填充到 [HandleFileContract.Result.uris] 字段。
     *
     * 必须添加 [Intent.FLAG_GRANT_READ_URI_PERMISSION]，否则接收方（如 CoverGalleryActivity）
     * 无权读取 Photo Picker / SAF 返回的 URI，会抛出 SecurityException。
     */
    private fun onMultiResult(uris: List<Uri>) {
        if (uris.isEmpty()) {
            finish()
            return
        }
        val intent = Intent()
        val clipData = ClipData.newUri(contentResolver, "images", uris.first())
        uris.drop(1).forEach { clipData.addItem(ClipData.Item(it)) }
        intent.clipData = clipData
        // 将 URI 的临时读权限转移给接收方，避免 SecurityException
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        intent.putExtra("value", this.intent.getStringExtra("value"))
        setResult(RESULT_OK, intent)
        finish()
    }

    override fun onResult(data: Intent) {
        val uri = data.data
        uri ?: let {
            finish()
            return
        }
        if (mode == HandleFileContract.EXPORT) {
            getFileData()?.let { fileData ->
                viewModel.saveToLocal(uri, fileData.first, fileData.second) { savedUri ->
                    setResult(RESULT_OK, Intent().setData(savedUri))
                    finish()
                }
            }
        } else {
            data.putExtra("value", intent.getStringExtra("value"))
            setResult(RESULT_OK, data)
            finish()
        }
    }
}
