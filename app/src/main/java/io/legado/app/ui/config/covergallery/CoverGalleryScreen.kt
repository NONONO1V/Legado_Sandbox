@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.config.covergallery
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.legado.app.R
import io.legado.app.data.entities.CoverGalleryGroup
import io.legado.app.data.entities.CoverGalleryGroupWithImages
import io.legado.app.data.entities.CoverGalleryImage
import io.legado.app.lib.dialogs.SelectItem
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.shwidget.ConfirmDialog
import io.legado.app.ui.shwidget.TextInputDialog
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.theme.pageAccentColor
import io.legado.app.ui.theme.pageCardContainerColor
import io.legado.app.ui.theme.pageCardElevatedContainerColor
import io.legado.app.ui.theme.pageMutedIconTint
import io.legado.app.ui.theme.pageSecondaryTextColor
import io.legado.app.ui.theme.pageSurfaceVariantColor
import io.legado.app.ui.widget.components.AppImage
import io.legado.app.ui.widget.components.AppSearchBar
import io.legado.app.ui.widget.components.navigationBarBottomInset
import io.legado.app.ui.help.HelpDocDialog
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.toastOnUi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MenuDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Help
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults

@Composable
fun CoverGalleryScreen(
    viewModel: CoverGalleryViewModel = viewModel(),
    onBackClick: () -> Unit,
) {
    val groups by viewModel.groups.collectAsStateWithLifecycle()
    val messageDialog by viewModel.messageDialog.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val elevatedContainerColor = pageCardElevatedContainerColor()
    val secondaryTextColor = pageSecondaryTextColor()

    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var editGroup by remember { mutableStateOf<CoverGalleryGroupWithImages?>(null) }
    var deleteGroup by remember { mutableStateOf<CoverGalleryGroupWithImages?>(null) }
    var deleteImage by remember { mutableStateOf<CoverGalleryImage?>(null) }
    var pendingExportZipName by remember { mutableStateOf("") }
    var pendingImageGroupId by remember { mutableLongStateOf(0L) }

    /**
     * 图片选择回调
     *
     * 使用 HandleFileContract IMAGE 模式，弹出 4 选项对话框：
     * 1. 系统图片选择器（多选）
     * 2. 系统文件选择器（多选）
     * 3. 自带文件选择器（单选）
     * 4. 手动输入图片链接（单选）
     *
     * 多选结果在 [HandleFileContract.Result.uris] 中，单选结果在 [HandleFileContract.Result.uri] 中。
     */
    val selectImage = rememberLauncherForActivityResult(HandleFileContract()) {
        val groupId = pendingImageGroupId
        if (groupId != 0L) {
            // 优先处理多选结果，为空时回退到单选
            if (it.uris.isNotEmpty()) {
                viewModel.addImages(context, groupId, it.uris)
            } else {
                it.uri?.let { uri ->
                    viewModel.addImage(context, groupId, uri)
                }
            }
            pendingImageGroupId = 0L
        }
    }
    val selectImportZip = rememberLauncherForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            viewModel.importZip(
                context,
                uri,
                onNoImage = { message -> context.toastOnUi(message) },
            )
        }
    }
    val exportZip = rememberLauncherForActivityResult(HandleFileContract()) {
        if (it.uri != null) {
            val zipName = pendingExportZipName.ifBlank { "zip" }
            context.toastOnUi(context.getString(R.string.cover_gallery_export_success, zipName))
        } else {
            context.toastOnUi(R.string.cover_gallery_export_failure)
        }
        pendingExportZipName = ""
    }

    // 消息提示弹窗：用原生 AlertDialog 单确定按钮保持同一形态
    // （ConfirmDialog 会多画一个取消按钮）
    messageDialog?.let { dialog ->
        AlertDialog(
    onDismissRequest = { viewModel.dismissMessageDialog() },
    title = {
        Text(text = dialog.title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {

                    Text(
                        text = dialog.message,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = secondaryTextColor,
                            fontFamily = LocalAppFonts.current.body,
                        ),
                    )
    },
    confirmButton = {
        TextButton(onClick = { viewModel.dismissMessageDialog() }, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.confirm)) }
    },
    containerColor = elevatedContainerColor,
)
    }

    editGroup?.let { groupWithImages ->
        GroupNameDialog(
            initialName = groupWithImages.group.name,
            title = stringResource(
                if (groupWithImages.group.id == 0L) R.string.cover_gallery_add_group
                else R.string.cover_gallery_rename_group,
            ),
            onDismiss = { editGroup = null },
            onConfirm = { name ->
                if (groupWithImages.group.id == 0L) {
                    viewModel.addGroup(name)
                } else {
                    viewModel.renameGroup(groupWithImages.group.id, name)
                }
                editGroup = null
            },
        )
    }

    deleteGroup?.let { groupWithImages ->
        ConfirmDialog(
            title = stringResource(R.string.cover_gallery_delete_group),
            text = stringResource(
                R.string.cover_gallery_delete_group_message,
                groupWithImages.group.name,
                groupWithImages.images.size,
            ),
            confirmText = stringResource(R.string.delete),
            destructive = true,
            containerColor = elevatedContainerColor,
            onConfirm = {
                viewModel.deleteGroup(groupWithImages.group.id)
                deleteGroup = null
            },
            onDismissRequest = { deleteGroup = null },
        )
    }

    deleteImage?.let { image ->
        ConfirmDialog(
            title = stringResource(R.string.cover_gallery_delete_image),
            text = stringResource(R.string.cover_gallery_delete_image_message),
            confirmText = stringResource(R.string.delete),
            destructive = true,
            containerColor = elevatedContainerColor,
            onConfirm = {
                viewModel.deleteImage(image.id)
                deleteImage = null
            },
            onDismissRequest = { deleteImage = null },
        )
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    title = { Text(text = stringResource(R.string.cover_gallery), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                    navigationIcon = {
                        IconButton(onClick = onBackClick) {
                            Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                        }
                    },
                    actions = {
                                IconButton(onClick = {
                                        selectImportZip.launch {
                                            requestCode = 3002
                                            mode = HandleFileContract.FILE
                                            title = context.getString(R.string.import_zip)
                                            allowExtensions = arrayOf("zip")
                                        }
                                    }) {
                                    Icon(imageVector = Icons.Outlined.Download, contentDescription = stringResource(R.string.import_zip))
                                }
                                IconButton(onClick = { showSearch = !showSearch }) {
                                    Icon(imageVector = Icons.Outlined.Search, contentDescription = stringResource(R.string.search))
                                }
                                IconButton(onClick = {
                                        editGroup = CoverGalleryGroupWithImages(
                                            group = CoverGalleryGroup(),
                                            images = emptyList(),
                                        )
                                    }) {
                                    Icon(imageVector = Icons.Outlined.Add, contentDescription = stringResource(R.string.add_group))
                                }
                                IconButton(onClick = {
                                        (context as? AppCompatActivity)?.showDialogFragment(
                                            HelpDocDialog.newInstance(
                                                // 没有选择栏，标题直接写文档主题，不泛泛写「帮助」
                                                context.getString(R.string.cover_gallery),
                                                context.getString(R.string.cover_gallery_help_body),
                                                null,
                                            ),
                                        )
                                    }) {
                                    Icon(imageVector = Icons.Outlined.Help, contentDescription = stringResource(R.string.help))
                                }
                            },
                )
        },
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
        ) {
            AnimatedVisibility(visible = showSearch) {
                // 搜索框统一走 AppSearchBar：底色/描边跟随主题的搜索框槽位；
                // 清除按钮由组件内置，onQueryChange 一并回写 ViewModel
                AppSearchBar(
                    query = searchQuery,
                    onQueryChange = {
                        searchQuery = it
                        viewModel.setSearchQuery(it)
                    },
                    hint = stringResource(R.string.cover_gallery_search_group),
                )
            }

            if (groups.isEmpty()) {
                EmptyGallery(
                    modifier = Modifier.fillMaxSize(),
                    onAddGroup = {
                        editGroup = CoverGalleryGroupWithImages(
                            group = CoverGalleryGroup(),
                            images = emptyList(),
                        )
                    },
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 12.dp, bottom = 12.dp + navigationBarBottomInset),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(groups, key = { it.group.id }) { groupWithImages ->
                        CoverGalleryGroupCard(
                            groupWithImages = groupWithImages,
                            onAddImage = {
                                pendingImageGroupId = groupWithImages.group.id
                                selectImage.launch {
                                    requestCode = 3001
                                    mode = HandleFileContract.IMAGE
                                }
                            },
                            onSetDefault = { viewModel.setDefaultGroup(groupWithImages.group.id) },
                            onUnsetDefault = { viewModel.unsetDefaultGroup(groupWithImages.group.id) },
                            onRerandomize = { viewModel.rerandomizeGroup(groupWithImages.group.id) },
                            onExportZip = {
                                if (groupWithImages.images.isEmpty()) {
                                    context.toastOnUi(R.string.cover_gallery_empty_export)
                                    return@CoverGalleryGroupCard
                                }
                                viewModel.exportGroupZip(
                                    context,
                                    groupWithImages,
                                    onZipReady = { zipFile ->
                                        pendingExportZipName = zipFile.name
                                        exportZip.launch {
                                            requestCode = 3003
                                            mode = HandleFileContract.EXPORT
                                            title = context.getString(R.string.cover_gallery_export_zip)
                                            onlyOtherActions = true
                                            otherActions = arrayListOf(
                                                SelectItem(
                                                    context.getString(R.string.cover_gallery_system_file_picker),
                                                    HandleFileContract.DIR,
                                                ),
                                                SelectItem(
                                                    context.getString(R.string.cover_gallery_builtin_file_picker),
                                                    10,
                                                ),
                                            )
                                            fileData = HandleFileContract.FileData(
                                                zipFile.name,
                                                zipFile,
                                                "application/zip",
                                            )
                                        }
                                    },
                                    onFailure = { message ->
                                        context.toastOnUi(
                                            context.getString(R.string.cover_gallery_export_failure_detail, message),
                                        )
                                    },
                                )
                            },
                            onUploadZip = {
                                if (groupWithImages.images.isEmpty()) {
                                    context.toastOnUi(R.string.cover_gallery_empty_upload)
                                    return@CoverGalleryGroupCard
                                }
                                viewModel.uploadGroupZip(
                                    context,
                                    groupWithImages,
                                    onSuccess = {
                                        context.toastOnUi(R.string.cover_gallery_upload_success)
                                    },
                                    onFailure = { message ->
                                        context.toastOnUi(
                                            context.getString(R.string.cover_gallery_upload_failure, message),
                                        )
                                    },
                                )
                            },
                            onRename = { editGroup = groupWithImages },
                            onDeleteGroup = { deleteGroup = groupWithImages },
                            onDeleteImage = { deleteImage = it },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyGallery(
    modifier: Modifier = Modifier,
    onAddGroup: () -> Unit,
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(imageVector = Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(56.dp), tint = pageMutedIconTint())
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.cover_gallery_empty),
                style = MaterialTheme.typography.bodyLarge.copy(
                    color = pageSecondaryTextColor(),
                    fontFamily = LocalAppFonts.current.body,
                ),
            )
            Spacer(modifier = Modifier.height(12.dp))
            FilledTonalButton(
                onClick = onAddGroup,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = null,
                    tint = LocalContentColor.current,
                )
                Spacer(modifier = Modifier.width(AppSpacing.xs))
                Text(stringResource(R.string.cover_gallery_add_group), maxLines = 1)
            }
        }
    }
}

@Composable
private fun CoverGalleryGroupCard(
    groupWithImages: CoverGalleryGroupWithImages,
    onAddImage: () -> Unit,
    onSetDefault: () -> Unit,
    onUnsetDefault: () -> Unit,
    onRerandomize: () -> Unit,
    onExportZip: () -> Unit,
    onUploadZip: () -> Unit,
    onRename: () -> Unit,
    onDeleteGroup: () -> Unit,
    onDeleteImage: (CoverGalleryImage) -> Unit,
) {
    val group = groupWithImages.group
    val images = groupWithImages.images.sortedWith(compareBy({ it.order }, { it.id }))
    var showMenu by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = pageCardContainerColor()),
    ) {
        Column(modifier = Modifier.padding(AppSpacing.lg)) {

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(imageVector = Icons.Outlined.Star, contentDescription = null, tint = if (group.isDefault) pageAccentColor() else pageMutedIconTint())
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = group.name,
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontFamily = LocalAppFonts.current.body,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (group.isDefault) {
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = stringResource(R.string.cover_gallery_default_random),
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                color = pageAccentColor(),
                                                fontFamily = LocalAppFonts.current.body,
                                            ),
                                        )
                                    }
                                }
                                Text(
                                    text = stringResource(R.string.cover_gallery_image_count, images.size),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = pageSecondaryTextColor(),
                                        fontFamily = LocalAppFonts.current.body,
                                    ),
                                )
                            }
                            IconButton(onClick = onAddImage) {
                            Icon(imageVector = Icons.Outlined.AddPhotoAlternate, contentDescription = stringResource(R.string.cover_gallery_add_image), tint = pageAccentColor())
                            }
                            Box {
                                IconButton(onClick = { showMenu = true }) {
                                    Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more), tint = pageMutedIconTint())
                                }
                                // 下拉菜单内部自贴 eInkGrayscale，调用方不要再传 modifier
                                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                    DropdownMenuItem(text = { Text(stringResource(
                                            if (group.isDefault) R.string.cover_gallery_unset_default
                                            else R.string.cover_gallery_set_default,
                                        )) }, leadingIcon = {
                                            Icon(imageVector = if (group.isDefault) Icons.Outlined.Close else Icons.Outlined.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
                                        }, onClick = {
                                            if (group.isDefault) onUnsetDefault() else onSetDefault()
                                        })
                                    if (group.isDefault) {
                                        DropdownMenuItem(text = { Text(stringResource(R.string.cover_gallery_rerandomize)) }, leadingIcon = {
                                                Icon(imageVector = Icons.Outlined.Casino, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
                                            }, onClick = onRerandomize)
                                    }
                                    DropdownMenuItem(text = { Text(stringResource(R.string.cover_gallery_export_as_zip)) }, leadingIcon = {
                                            Icon(imageVector = Icons.Outlined.Upload, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
                                        }, onClick = onExportZip)
                                    DropdownMenuItem(text = { Text(stringResource(R.string.cover_gallery_upload_webdav)) }, leadingIcon = {
                                            Icon(imageVector = Icons.Outlined.Upload, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
                                        }, onClick = onUploadZip)
                                    DropdownMenuItem(text = { Text(stringResource(R.string.cover_gallery_rename)) }, leadingIcon = {
                                            Icon(imageVector = Icons.Outlined.Edit, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
                                        }, onClick = onRename)
                                    DropdownMenuItem(text = { Text(stringResource(R.string.cover_gallery_delete_group)) }, leadingIcon = {
                                            Icon(imageVector = Icons.Outlined.DeleteSweep, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                        }, onClick = onDeleteGroup, colors = MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.error, leadingIconColor = MaterialTheme.colorScheme.error, trailingIconColor = MaterialTheme.colorScheme.error))
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        if (images.isEmpty()) {
                            FilledTonalButton(
                                onClick = onAddImage,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AddPhotoAlternate,
                                    contentDescription = null,
                                    tint = LocalContentColor.current,
                                )
                                Spacer(modifier = Modifier.width(AppSpacing.xs))
                                Text(stringResource(R.string.cover_gallery_add_image), maxLines = 1)
                            }
                        } else {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(images, key = { it.id }) { image ->
                                    CoverImageThumb(
                                        image = image,
                                        onDelete = { onDeleteImage(image) },
                                    )
                                }
                            }
                        }
                    }

        }
    }
}

@Composable
private fun CoverImageThumb(
    image: CoverGalleryImage,
    onDelete: () -> Unit,
) {
    Box(
        modifier = Modifier
            .width(72.dp)
            .height(104.dp)
            .clip(RoundedCornerShape(6.dp)),
    ) {
        // 原 M3 Surface 占位底：换成裸 Box + background
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(pageSurfaceVariantColor()),
        )
        AppImage(
            model = image.path,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
        )
        // 删除小按钮保留原来的圆形卡片色底板（图标按钮只有变体底色，衬个 Box）
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
                .size(24.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.82f)),
            contentAlignment = Alignment.Center,
        ) {
            IconButton(onClick = onDelete, modifier = Modifier.size(24.dp)) {
                Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.cover_gallery_delete_image), modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
private fun GroupNameDialog(
    initialName: String,
    title: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    // 原 M3 AlertDialog + OutlinedTextField：换成 shwidget 的 TextInputDialog。
    // 原来「名称为空时禁用确定」的校验移进 onConfirm——TextInputDialog 的 onConfirm
    // 不自动关窗，校验不通过就不回写关闭，弹窗保持展开
    TextInputDialog(
        title = title,
        initialValue = initialName,
        placeholder = stringResource(R.string.group_name),
        onConfirm = { name ->
            if (name.isNotBlank()) {
                onConfirm(name)
            }
        },
        onDismissRequest = onDismiss,
    )
}
