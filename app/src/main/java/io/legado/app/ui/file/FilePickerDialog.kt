package io.legado.app.ui.file

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.text.style.TextAlign
import io.legado.app.ui.theme.appRadius
import android.content.DialogInterface
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.viewModels
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.ui.file.HandleFileContract.Companion.FILE
import androidx.compose.material3.ripple
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.TextInputDialog
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.utils.FileUtils
import io.legado.app.utils.toastOnUi
import java.io.File
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton

private const val DirParent = ".."

/**
 * 文件 / 目录选择弹窗（Compose）。
 *
 * 旧版是 `BaseDialogFragment(dialog_file_chooser.xml)` + Toolbar 菜单 +
 * 两个 `RecyclerAdapter`（路径面包屑 / 文件列表），手工 `getPrimaryTextColor` 取色、
 * 用 `FilePickerIcon` 生成三种 drawable。本版收口到
 * [BaseComposeDialogFragment] + [FragmentDialogSurface]（0.9 宽 / 0.8 高）：
 * 面包屑换 [LazyRow]，文件列表换 [LazyColumn]，新建文件夹菜单换标题栏图标 +
 * [TextInputDialog]，图标换 Lucide、取色全走 M3 主题角色色。
 *
 * 数据层不动：[FilePickerViewModel] 的 `filesLiveData` / `subDocs` / `lastDir` /
 * `allowExtensions` 仍是真源，这里按 `SearchSourceStatusDialog` 的口径用
 * [DisposableEffect] + [Observer] 订阅 LiveData（项目没有 runtime-livedata）。
 * 导航状态在 Compose 侧镜像 `subDocs`，每次进出目录都同步回 ViewModel，
 * 保证 `lastDir` / `createFolder()` 取到的仍是当前目录。
 *
 * 对外契约零改动：[show] 的重载参数、`CallBack.onResult(Intent)` 同时回传
 * parentFragment 与 Activity、关闭时 `activity?.finish()` 都保留。
 */
class FilePickerDialog() : BaseComposeDialogFragment() {

    companion object {
        const val tag = "FileChooserDialog"

        fun show(
            manager: FragmentManager,
            mode: Int = FILE,
            title: String? = null,
            initPath: String? = null,
            isShowHideDir: Boolean = false,
            allowExtensions: Array<String>? = null,
        ) {
            FilePickerDialog().apply {
                val bundle = Bundle()
                bundle.putInt("mode", mode)
                bundle.putString("title", title)
                bundle.putBoolean("isShowHideDir", isShowHideDir)
                bundle.putString("initPath", initPath)
                bundle.putStringArray("allowExtensions", allowExtensions)
                arguments = bundle
            }.show(manager, tag)
        }
    }

    private val viewModel by viewModels<FilePickerViewModel>()

    override fun onStart() {
        super.onStart()
        // 全屏透明窗口；面板尺寸交给 FragmentDialogSurface 的 0.9 / 0.8
        setupFragmentDialogWindow()
    }

    @Composable
    override fun ComposeDialogContent() {
        val host = this@FilePickerDialog
        val dismiss = { host.dismissAllowingStateLoss() }
        val context = LocalContext.current
        val vm = host.viewModel
        val lifecycleOwner = LocalLifecycleOwner.current
        var files by remember { mutableStateOf<List<File>>(emptyList()) }
        var crumbs by remember { mutableStateOf<List<File>>(emptyList()) }
        var selectedFile by remember { mutableStateOf<File?>(null) }
        var showCreateFolder by remember { mutableStateOf(false) }

        // 旧版在 filesLiveData 的 observer 里同时清空选中项，切目录后选中态必须失效
        DisposableEffect(vm, lifecycleOwner) {
            val observer = Observer<List<File>> { list ->
                files = list
                selectedFile = null
            }
            vm.filesLiveData.observe(lifecycleOwner, observer)
            onDispose { vm.filesLiveData.removeObserver(observer) }
        }
        LaunchedEffect(Unit) {
            vm.initData(host.arguments)
        }

        /** 同步 ViewModel 的 subDocs 与 Compose 面包屑，再按目标目录重新列举。 */
        fun open(nextCrumbs: List<File>, target: File?) {
            vm.subDocs = nextCrumbs.toMutableList()
            crumbs = nextCrumbs
            vm.upFiles(target)
        }

        val defaultTitle = if (vm.isSelectDir) {
            stringResource(R.string.folder_chooser)
        } else {
            stringResource(R.string.file_chooser)
        }
        val title = host.arguments?.getString("title") ?: defaultTitle

        FragmentDialogSurface(
            onDismiss = dismiss,
            widthFraction = 0.9f,
            heightFraction = 0.8f,
            title = title,
            titleActions = {
                IconButton(onClick = { showCreateFolder = true }) {
                    Icon(imageVector = Icons.Outlined.Add, contentDescription = stringResource(R.string.create_folder))
                }
            },
            buttons = {
                                TextButton(onClick = dismiss) {
                    Text(text = stringResource(R.string.cancel))
                }
                Spacer(modifier = Modifier.width(AppSpacing.sm))
                Button(onClick = {
                        if (vm.isSelectDir) {
                            val dir = vm.lastDir
                            if (dir != null) {
                                host.setResultData(dir.path)
                                dismiss()
                            }
                        } else {
                            val file = selectedFile
                            if (file == null) {
                                context.toastOnUi(R.string.file_select_file)
                            } else {
                                host.setResultData(file.path)
                                dismiss()
                            }
                        }
                    }) {
                    Text(text = stringResource(R.string.confirm))
                }
            },
        ) {
            PathRow(
                crumbs = crumbs,
                onRootClick = { open(emptyList(), vm.rootDoc) },
                onCrumbClick = { index, file ->
                    open(crumbs.take(index + 1), file)
                },
            )
            Spacer(modifier = Modifier.height(AppSpacing.sm))
            if (files.isEmpty()) {
                run {
                    val emptyModifier: Modifier = Modifier.weight(1f)
                    val emptyIcon: (@Composable () -> Unit)? = null
                    val emptyTitle: String? = stringResource(R.string.empty)
                    val emptyDescription: String? = null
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
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                ) {
                    items(files, key = { it.absolutePath }) { file ->
                        FileRow(
                            file = file,
                            isParent = file == vm.lastDir,
                            isSelectDir = vm.isSelectDir,
                            allowed = isExtensionAllowed(vm, file),
                            selected = file == selectedFile,
                            onClick = {
                                when {
                                    file == vm.lastDir -> {
                                        val next = crumbs.dropLast(1)
                                        open(next, next.lastOrNull() ?: vm.rootDoc)
                                    }
                                    file.isDirectory -> open(crumbs + file, file)
                                    vm.isSelectFile && isExtensionAllowed(vm, file) -> {
                                        selectedFile = file
                                    }
                                    else -> Unit
                                }
                            },
                        )
                    }
                }
            }
        }

        if (showCreateFolder) {
            TextInputDialog(
                title = stringResource(R.string.create_folder),
                initialValue = "",
                placeholder = stringResource(R.string.file_folder_name),
                onConfirm = { input ->
                    val name = input.trim()
                    if (name.isBlank()) {
                        context.toastOnUi(R.string.file_folder_name_empty)
                    } else {
                        vm.createFolder(name)
                        showCreateFolder = false
                    }
                },
                onDismissRequest = { showCreateFolder = false },
            )
        }
    }

    private fun setResultData(path: String) {
        val data = Intent().setData(Uri.fromFile(File(path)))
        (parentFragment as? CallBack)?.onResult(data)
        (activity as? CallBack)?.onResult(data)
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        activity?.finish()
    }

    interface CallBack {
        fun onResult(data: Intent)
    }
}

/** 面包屑：固定的 root + 每级目录，点击任一级回到该目录。 */
@Composable
private fun PathRow(
    crumbs: List<File>,
    onRootClick: () -> Unit,
    onCrumbClick: (Int, File) -> Unit,
) {

    val fonts = LocalAppFonts.current
    val labelStyle = MaterialTheme.typography.bodyMedium.copy(
        color = MaterialTheme.colorScheme.onSurface,
        fontFamily = fonts.body,
    )
    LazyRow(
        modifier = Modifier.fillMaxWidth().height(AppSpacing.listItemMinHeight),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        contentPadding = PaddingValues(horizontal = AppSpacing.sm),
    ) {
        item {
            Text(
                text = "root",
                style = labelStyle,
                modifier = Modifier
                    .clip(RoundedCornerShape(appRadius()))
                    .clickable(
                        interactionSource = null,
                        indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                        onClick = onRootClick,
                    ),
            )
        }
        itemsIndexed(crumbs, key = { _, file -> file.absolutePath }) { index, file ->
            Icon(imageVector = Icons.Outlined.ChevronRight, contentDescription = null, modifier = Modifier.size(AppIcons.sm), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = file.name,
                style = labelStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable { onCrumbClick(index, file) },
            )
        }
    }
}

@Composable
private fun FileRow(
    file: File,
    isParent: Boolean,
    isSelectDir: Boolean,
    allowed: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
) {

    val fonts = LocalAppFonts.current
    val enabled = isParent || file.isDirectory || (!isSelectDir && allowed)
    val textColor = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    val icon = when {
        isParent -> Icons.AutoMirrored.Outlined.Undo
        file.isDirectory -> Icons.Outlined.Folder
        else -> Icons.Outlined.Description
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(appRadius()))
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .clickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = onClick,
            )
            .height(AppSpacing.listItemMinHeight)
            .padding(horizontal = AppSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = textColor)
        Spacer(modifier = Modifier.width(AppSpacing.md))
        Text(
            text = if (isParent) DirParent else file.name,
            style = MaterialTheme.typography.bodyMedium.copy(color = textColor, fontFamily = fonts.body),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

private fun isExtensionAllowed(vm: FilePickerViewModel, file: File): Boolean {
    val allowed = vm.allowExtensions
    return allowed.isNullOrEmpty() || allowed.contains(FileUtils.getExtension(file.path))
}
