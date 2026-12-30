@file:OptIn(ExperimentalMaterial3Api::class)

package io.legado.app.ui.widget.dialog
import androidx.compose.material3.ExperimentalMaterial3Api

import io.legado.app.lib.theme.eInkGrayscale

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.help.CustomHelpDoc
import io.legado.app.help.CustomHelpDocGroup
import io.legado.app.help.CustomHelpDocManager
import io.legado.app.help.HelpDocManager
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.shwidget.ConfirmDialog
import io.legado.app.utils.setLayout
import io.legado.app.utils.toastOnUi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import io.legado.app.ui.widget.components.M3Input
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.TopAppBar
import androidx.compose.foundation.clickable
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.ripple
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import io.legado.app.ui.theme.appRadius

/**
 * 自定义帮助文档管理：分组列表与文件列表两级，支持新建/重命名/删除与导入。
 *
 * 内容层整块 Compose，挂在 [BaseComposeDialogFragment] 上；面板自带圆角与描边
 * （面板），窗口与根视图保持透明，否则圆角外会露出一层主题底色。
 * 导入走 Activity Result，回调在组合之外，所以先记下目标分组路径再发起选择。
 */
class CustomHelpDocManageDialog : BaseComposeDialogFragment() {

    var onChanged: (() -> Unit)? = null
    private var pendingImportGroupPath: String? = null
    private var refreshContent: (() -> Unit)? = null
    private lateinit var importFileLauncher: ActivityResultLauncher<Intent>
    private lateinit var importFolderLauncher: ActivityResultLauncher<Uri?>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        importFileLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val data = result.data
            val uris = data?.clipData?.toUriList()
                ?: data?.data?.let { listOf(it) }
                ?: emptyList()
            if (uris.isNotEmpty()) {
                importSelectedDocs(uris)
            } else {
                pendingImportGroupPath = null
            }
        }
        importFolderLauncher = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            uri?.let {
                val modeFlags =
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                runCatching { requireContext().contentResolver.takePersistableUriPermission(it, modeFlags) }
                importSelectedDocs(listOf(it))
            } ?: run { pendingImportGroupPath = null }
        }
    }

    override fun onStart() {
        super.onStart()
        // 面板自己画底色与圆角：窗口与根 ComposeView 都得透明，否则圆角外会露出主题底色
        dialog?.window?.setBackgroundDrawableResource(R.color.transparent)
        view?.setBackgroundColor(android.graphics.Color.TRANSPARENT)
        setLayout(0.92f, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    private fun importSelectedDocs(uris: List<Uri>) {
        val groupPath = pendingImportGroupPath ?: return
        val result = uris.map { uri ->
            CustomHelpDocManager.importSelectedResult(requireContext(), groupPath, uri)
        }.mergeImportResults()
        if (result.importedCount > 0) {
            HelpDocManager.refreshCustomGroups(requireContext())
            onChanged?.invoke()
            refreshContent?.invoke()
        }
        requireContext().toastOnUi(result.message())
        pendingImportGroupPath = null
    }

    @Composable
    override fun ComposeDialogContent() {
        CustomHelpDocManageContent(
            onDismiss = { dismissAllowingStateLoss() },
            onRefreshContentChanged = { refreshContent = it },
            onImportDoc = { group ->
                pendingImportGroupPath = group.folderPath
            },
            onCancelImport = {
                pendingImportGroupPath = null
            },
            onSelectFile = {
                importFileLauncher.launch(
                    Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "*/*"
                        putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    },
                )
            },
            onSelectFolder = {
                importFolderLauncher.launch(null)
            },
            onChanged = {
                HelpDocManager.refreshCustomGroups(requireContext())
                onChanged?.invoke()
            },
        )
    }
}

@Composable
private fun CustomHelpDocManageContent(
    onDismiss: () -> Unit,
    onRefreshContentChanged: ((() -> Unit)?) -> Unit,
    onImportDoc: (CustomHelpDocGroup) -> Unit,
    onCancelImport: () -> Unit,
    onSelectFile: () -> Unit,
    onSelectFolder: () -> Unit,
    onChanged: () -> Unit,
) {
    val context = LocalContext.current

    var groups by remember { mutableStateOf(CustomHelpDocManager.scanCustomDocs(context, true)) }
    var selectedGroupPath by remember { mutableStateOf<String?>(null) }
    var inputDialog by remember { mutableStateOf<CustomHelpDocInput?>(null) }
    var deleteDialog by remember { mutableStateOf<CustomHelpDocDelete?>(null) }
    var showAddDocDialog by remember { mutableStateOf(false) }
    val selectedGroup = selectedGroupPath?.let { path ->
        groups.firstOrNull { it.folderPath == path }
    }

    fun refresh() {
        groups = CustomHelpDocManager.scanCustomDocs(context, true)
        if (selectedGroupPath != null && groups.none { it.folderPath == selectedGroupPath }) {
            selectedGroupPath = null
        }
        onChanged()
    }

    DisposableEffect(Unit) {
        onRefreshContentChanged { refresh() }
        onDispose { onRefreshContentChanged(null) }
    }

    inputDialog?.let { dialog ->
        NameInputDialog(
            title = dialog.title,
            initialName = dialog.initialName,
            onDismiss = { inputDialog = null },
            onConfirm = { name ->
                val success = dialog.onConfirm(name)
                if (success) {
                    context.toastOnUi(context.getString(R.string.custom_help_saved))
                    inputDialog = null
                    refresh()
                } else {
                    context.toastOnUi(context.getString(R.string.custom_help_save_failed))
                }
            },
        )
    }

    deleteDialog?.let { dialog ->
        DeleteConfirmDialog(
            title = dialog.title,
            message = dialog.message,
            onDismiss = { deleteDialog = null },
            onConfirm = {
                val success = dialog.onConfirm()
                if (success) {
                    context.toastOnUi(context.getString(R.string.delete_success))
                    deleteDialog = null
                    refresh()
                } else {
                    context.toastOnUi(context.getString(R.string.custom_help_delete_failed))
                }
            },
        )
    }

    if (showAddDocDialog) {
        AddDocDialog(
            onDismiss = {
                showAddDocDialog = false
                onCancelImport()
            },
            onSelectFile = {
                showAddDocDialog = false
                onSelectFile()
            },
            onSelectFolder = {
                showAddDocDialog = false
                onSelectFolder()
            },
        )
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 620.dp)
            .eInkGrayscale(),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.small,
        border = if (1.dp > 0.dp) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
    ) {
        Column(modifier = Modifier.padding(PaddingValues(0.dp))) {
            TopAppBar(
                title = { Text(text = selectedGroup?.displayName ?: stringResource(R.string.custom_help_groups), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = {
                        if (selectedGroupPath == null) {
                            onDismiss()
                        } else {
                            selectedGroupPath = null
                        }
                    }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(
                                if (selectedGroupPath == null) R.string.close else R.string.back,
                            ),
                        )
                    }
                },
                actions = {
                    IconButton(onClick = {
                        selectedGroup?.let { group ->
                            onImportDoc(group)
                            showAddDocDialog = true
                        } ?: run {
                            inputDialog = CustomHelpDocInput(
                                context.getString(R.string.custom_help_add_group),
                            ) { name ->
                                CustomHelpDocManager.createGroup(context, name)
                            }
                        }
                    }) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = stringResource(
                                if (selectedGroup == null) {
                                    R.string.custom_help_add_group
                                } else {
                                    R.string.custom_help_add_doc
                                },
                            ),
                        )
                    }
                },
            )
            if (selectedGroup == null) {
                GroupList(
                    groups = groups,
                    onOpen = { selectedGroupPath = it.folderPath },
                    onRename = { group ->
                        inputDialog = CustomHelpDocInput(
                            context.getString(R.string.custom_help_rename_group),
                            group.displayName,
                        ) { name ->
                            CustomHelpDocManager.renameGroup(group.folderPath, name)
                        }
                    },
                    onDelete = { group ->
                        deleteDialog = CustomHelpDocDelete(
                            title = context.getString(R.string.custom_help_delete_group_title),
                            message = context.getString(
                                R.string.custom_help_delete_group_message,
                                group.displayName,
                            ),
                        ) {
                            CustomHelpDocManager.deleteGroup(group.folderPath)
                        }
                    },
                )
            } else {
                DocList(
                    group = selectedGroup,
                    onRename = { doc ->
                        inputDialog = CustomHelpDocInput(
                            context.getString(R.string.custom_help_rename_doc),
                            doc.displayName,
                        ) { name ->
                            CustomHelpDocManager.renameDoc(doc.filePath, name)
                        }
                    },
                    onDelete = { doc ->
                        deleteDialog = CustomHelpDocDelete(
                            title = context.getString(R.string.custom_help_delete_doc_title),
                            message = context.getString(
                                R.string.custom_help_delete_doc_message,
                                doc.getFullFileName(),
                            ),
                        ) {
                            CustomHelpDocManager.deleteDoc(doc.filePath)
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun GroupList(
    groups: List<CustomHelpDocGroup>,
    onOpen: (CustomHelpDocGroup) -> Unit,
    onRename: (CustomHelpDocGroup) -> Unit,
    onDelete: (CustomHelpDocGroup) -> Unit,
) {
    LazyColumn(modifier = Modifier.heightIn(min = 320.dp, max = 560.dp)) {
        items(groups, key = { it.folderPath }) { group ->
            ListItem(
                headlineContent = {
                    Text(
                        text = group.displayName,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Medium,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                supportingContent = (stringResource(R.string.custom_help_doc_count, group.docs.size))?.takeIf { it.isNotBlank() }?.let { sub ->
                    {
                        Text(
                            text = sub,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                leadingContent = { Icon(imageVector = Icons.Outlined.Folder, contentDescription = null) },
                trailingContent = {
                    Row {
                        IconButton(onClick = { onRename(group) }) {
                            Icon(imageVector = Icons.Outlined.Edit, contentDescription = stringResource(R.string.custom_help_rename_group))
                        }
                        IconButton(onClick = { onDelete(group) }) {
                            Icon(imageVector = Icons.Outlined.Delete, contentDescription = stringResource(R.string.delete))
                        }
                        IconButton(onClick = { onOpen(group) }) {
                            Icon(imageVector = Icons.Outlined.ChevronRight, contentDescription = stringResource(R.string.custom_help_open_group))
                        }
                    }
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(interactionSource = null, indication = ripple(color = MaterialTheme.colorScheme.onSurface), onClick = { onOpen(group) }),
            )
            HorizontalDivider()
        }
        if (groups.isEmpty()) {
            item { EmptyHint(stringResource(R.string.custom_help_empty_groups)) }
        }
    }
}

@Composable
private fun DocList(
    group: CustomHelpDocGroup,
    onRename: (CustomHelpDoc) -> Unit,
    onDelete: (CustomHelpDoc) -> Unit,
) {
    LazyColumn(modifier = Modifier.heightIn(min = 320.dp, max = 560.dp)) {
        items(group.docs, key = { it.filePath }) { doc ->
            ListItem(
                headlineContent = {
                    Text(
                        text = doc.displayName,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Medium,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                supportingContent = (doc.getFullFileName())?.takeIf { it.isNotBlank() }?.let { sub ->
                    {
                        Text(
                            text = sub,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                leadingContent = { Icon(imageVector = Icons.Outlined.Description, contentDescription = null) },
                trailingContent = {
                    Row {
                        IconButton(onClick = { onRename(doc) }) {
                            Icon(imageVector = Icons.Outlined.Edit, contentDescription = stringResource(R.string.custom_help_rename_doc))
                        }
                        IconButton(onClick = { onDelete(doc) }) {
                            Icon(imageVector = Icons.Outlined.Delete, contentDescription = stringResource(R.string.delete))
                        }
                    }
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier,
            )
            HorizontalDivider()
        }
        if (group.docs.isEmpty()) {
            item { EmptyHint(stringResource(R.string.custom_help_empty_docs)) }
        }
    }
}

@Composable
private fun EmptyHint(text: String) {
    Text(
        text = text,
        modifier = Modifier.padding(AppSpacing.lg),
        style = MaterialTheme.typography.bodyMedium.copy(
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontFamily = LocalAppFonts.current.body,
        ),
    )
}

@Composable
private fun AddDocDialog(
    onDismiss: () -> Unit,
    onSelectFile: () -> Unit,
    onSelectFolder: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = stringResource(R.string.custom_help_add_doc), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
        },
        text = {
            Column {
                ListItem(
                    headlineContent = {
                        Text(
                            text = stringResource(R.string.select_file),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Medium,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    supportingContent = (stringResource(R.string.custom_help_pick_files_hint))?.takeIf { it.isNotBlank() }?.let { sub ->
                        {
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(interactionSource = null, indication = ripple(color = MaterialTheme.colorScheme.onSurface), onClick = onSelectFile),
                )
                HorizontalDivider()
                ListItem(
                    headlineContent = {
                        Text(
                            text = stringResource(R.string.select_folder),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Medium,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    supportingContent = (stringResource(R.string.custom_help_pick_folder_hint))?.takeIf { it.isNotBlank() }?.let { sub ->
                        {
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(interactionSource = null, indication = ripple(color = MaterialTheme.colorScheme.onSurface), onClick = onSelectFolder),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.cancel)) }
        },
    )
}

@Composable
private fun NameInputDialog(
    title: String,
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
        },
        text = {
            M3Input(value = name, onValueChange = { name = it }, modifier = Modifier.fillMaxWidth())
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.cancel))
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name.trim()) },
                enabled = name.isNotBlank(),
            ) {
                Text(text = stringResource(R.string.confirm))
            }
        },
    )
}

@Composable
private fun DeleteConfirmDialog(
    title: String,
    message: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    ConfirmDialog(
        title = title,
        text = message,
        confirmText = stringResource(R.string.delete),
        destructive = true,
        onConfirm = onConfirm,
        onDismissRequest = onDismiss,
    )
}

private fun ClipData.toUriList(): List<Uri> = buildList {
    for (index in 0 until itemCount) {
        getItemAt(index)?.uri?.let { add(it) }
    }
}

private fun List<CustomHelpDocManager.CustomHelpDocImportResult>.mergeImportResults(): CustomHelpDocManager.CustomHelpDocImportResult = CustomHelpDocManager.CustomHelpDocImportResult(
    importedCount = sumOf { it.importedCount },
    skippedReasons = flatMap { it.skippedReasons },
    failedReasons = flatMap { it.failedReasons },
)

private data class CustomHelpDocInput(
    val title: String,
    val initialName: String = "",
    val onConfirm: (String) -> Boolean,
)

private data class CustomHelpDocDelete(
    val title: String,
    val message: String,
    val onConfirm: () -> Boolean,
)
