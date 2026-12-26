@file:OptIn(ExperimentalMaterial3Api::class)

package io.legado.app.ui.book.read

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.unit.dp
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.zIndex
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.ui.shwidget.StepButton
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.utils.toastOnUi
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import io.legado.app.ui.widget.components.M3Input
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.Surface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.background
import androidx.compose.material3.LocalContentColor
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import io.legado.app.lib.theme.eInkGrayscale
import io.legado.app.ui.theme.pageCardContainerColor
import io.legado.app.ui.theme.pageTopBarColors
import androidx.compose.material3.TopAppBar

/**
 * 文本菜单项配置对话框 - Compose实现
 *
 * 功能说明：
 * 提供一个界面让用户选择要显示/隐藏的文本菜单项
 */
class TextMenuConfigDialog : BaseComposeDialogFragment() {

    @Composable
    override fun ComposeDialogContent() {
        TextMenuConfigDialogContent(
            onDismiss = { dismiss() },
        )
    }
}

/**
 * 文本菜单配置对话框内容
 */
@Composable
fun TextMenuConfigDialogContent(
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var menuItems by remember { mutableStateOf(TextMenuConfig.getAllMenuItems(context)) }
    var hiddenIds by remember {
        mutableStateOf(TextMenuConfig.getHiddenMenuItemIds(context))
    }
    var customTitles by remember {
        mutableStateOf(TextMenuConfig.getCustomMenuTitles(context))
    }
    var visibleCount by remember {
        mutableIntStateOf(TextMenuConfig.getTextMenuVisibleCount(context))
    }
    var editingItem by remember { mutableStateOf<TextMenuConfig.MenuItemInfo?>(null) }
    var showProcessTextConfig by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val hapticFeedback = LocalHapticFeedback.current
    // onClick 不是 @Composable 作用域，toast 文案先取出来
    val resetTip = stringResource(R.string.reset_to_default_tip)

    // 拖拽排序状态
    val reorderableState = rememberReorderableLazyListState(listState) { from, to ->
        menuItems = menuItems.toMutableList().apply {
            if (isEmpty()) return@apply
            val fromIndex = from.index.coerceIn(0, lastIndex)
            val toIndex = to.index.coerceIn(0, lastIndex)
            if (fromIndex in indices && toIndex in indices) {
                add(toIndex, removeAt(fromIndex))
            }
        }
    }

    // 拖拽结束后持久化排序
    LaunchedEffect(reorderableState.isAnyItemDragging) {
        if (!reorderableState.isAnyItemDragging) {
            val orderedIds = menuItems.map { it.id }
            TextMenuConfig.setMenuItemOrder(context, orderedIds)
        }
    }

    if (showProcessTextConfig) {
        ProcessTextConfigContent(
            onDismiss = { showProcessTextConfig = false },
        )
    } else {
        editingItem?.let { item ->
            EditMenuTitleDialog(
                title = customTitles[item.id] ?: TextMenuConfig.getDefaultMenuTitle(context, item),
                defaultTitle = TextMenuConfig.getDefaultMenuTitle(context, item),
                onDismiss = { editingItem = null },
                onConfirm = { newTitle ->
                    TextMenuConfig.setCustomMenuTitle(context, item.id, newTitle)
                    customTitles = TextMenuConfig.getCustomMenuTitles(context)
                    editingItem = null
                },
            )
        }

        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = true),
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth().wrapContentHeight().eInkGrayscale(),
                color = pageCardContainerColor(),
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(modifier = Modifier.padding(PaddingValues(0.dp))) {
                    Column(modifier = Modifier.fillMaxWidth().background(pageTopBarColors().containerColor)) {
                        TopAppBar(
                            title = { Text(text = stringResource(R.string.text_menu_config), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                            navigationIcon = {
                                IconButton(onClick = onDismiss) {
                                    Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.close), tint = LocalContentColor.current, modifier = Modifier.size(AppIcons.md))
                                }
                            },
                            actions = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                    IconButton(onClick = { showProcessTextConfig = true }) {
                                        Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more_menu))
                                    }
                                }
                            },
                        )
                    }

                    Text(
                        text = stringResource(R.string.text_menu_config_desc),
                        style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                        modifier = Modifier.padding(
                            horizontal = AppSpacing.lg,
                            vertical = AppSpacing.sm,
                        ),
                    )

                    TextMenuVisibleCountRow(
                        count = visibleCount,
                        onCountChange = { count ->
                            TextMenuConfig.setTextMenuVisibleCount(context, count)
                            visibleCount = TextMenuConfig.getTextMenuVisibleCount(context)
                        },
                    )

                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                    ) {
                        items(menuItems, key = { it.id }) { item ->
                            ReorderableItem(reorderableState, key = item.id) { isDragging ->
                                MenuItemRow(
                                    item = item,
                                    title = customTitles[item.id]
                                        ?: TextMenuConfig.getDefaultMenuTitle(context, item),
                                    isChecked = item.id !in hiddenIds,
                                    onEditClick = { editingItem = item },
                                    onCheckedChange = { checked ->
                                        val newHiddenIds = hiddenIds.toMutableSet()
                                        if (checked) {
                                            newHiddenIds.remove(item.id)
                                        } else {
                                            newHiddenIds.add(item.id)
                                        }
                                        TextMenuConfig.setHiddenMenuItemIds(context, newHiddenIds)
                                        hiddenIds = newHiddenIds
                                    },
                                    dragModifier = Modifier
                                        .zIndex(if (isDragging) 1f else 0f)
                                        .longPressDraggableHandle(
                                            onDragStarted = {
                                                hapticFeedback.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                                            },
                                            onDragStopped = {
                                                hapticFeedback.performHapticFeedback(HapticFeedbackType.GestureEnd)
                                            },
                                        ),
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppSpacing.lg),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        TextButton(onClick = {
                            TextMenuConfig.resetToDefault(context)
                            hiddenIds = emptySet()
                            customTitles = emptyMap()
                            visibleCount = TextMenuConfig.DEFAULT_VISIBLE_COUNT
                            menuItems = TextMenuConfig.getAllMenuItems(context)
                            context.toastOnUi(resetTip)
                        }) { Text(text = stringResource(R.string.reset_to_default)) }
                        TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.close)) }
                    }
                }
            }
        }
    }
}

/**
 * 其他应用菜单配置界面
 */
@Composable
fun TextMenuVisibleCountRow(
    count: Int,
    onCountChange: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = AppSpacing.lg),
        ) {
            Text(
                text = stringResource(R.string.text_menu_visible_count),
                style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
            )
            Text(
                text = stringResource(R.string.text_menu_visible_count_desc, count),
                style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StepButton(
                icon = Icons.Outlined.Remove,
                bordered = false,
                enabled = count > TextMenuConfig.MIN_VISIBLE_COUNT,
                contentDescription = stringResource(R.string.reduce),
                onClick = { onCountChange(count - 1) },
            )

            Box(
                modifier = Modifier.widthIn(min = AppSpacing.xxxl),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface).copy(fontWeight = FontWeight.Medium),
                )
            }

            StepButton(
                icon = Icons.Outlined.Add,
                bordered = false,
                enabled = count < TextMenuConfig.MAX_VISIBLE_COUNT,
                contentDescription = stringResource(R.string.plus),
                onClick = { onCountChange(count + 1) },
            )
        }
    }
}

/**
 * 修改菜单名称弹窗。
 *
 * 输入框没有浮动标签，原 `OutlinedTextField` 的 label 降级为输入框上方的一行常驻标题
 * （视觉上仍是「字段名在上、内容在下」的层级，不丢信息）。
 */
@Composable
fun EditMenuTitleDialog(
    title: String,
    defaultTitle: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var value by remember(title) { mutableStateOf(title) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = stringResource(R.string.text_menu_edit_title), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
        },
        text = {
            Column {
                Text(
                    text = stringResource(R.string.text_menu_edit_name),
                    style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                )
                M3Input(
                    value = value,
                    onValueChange = { value = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = AppSpacing.xs),
                    singleLine = true,
                    placeholder = defaultTitle,
                )
                Text(
                    text = stringResource(R.string.text_menu_edit_name_desc),
                    style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                    modifier = Modifier.padding(top = AppSpacing.sm),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.cancel))
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(value) },
            ) {
                Text(text = stringResource(R.string.confirm))
            }
        },
    )
}

@Composable
fun ProcessTextConfigContent(
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var hiddenItems by remember {
        mutableStateOf(TextMenuConfig.getHiddenProcessTextItems(context))
    }
    var customTitles by remember {
        mutableStateOf(TextMenuConfig.getCustomProcessTextTitles(context))
    }
    var editingAppInfo by remember { mutableStateOf<ProcessTextAppInfo?>(null) }

    val processTextApps = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            getProcessTextApps(context)
        } else {
            emptyList()
        }
    }
    // onClick 不是 @Composable 作用域，toast 文案先取出来
    val resetTip = stringResource(R.string.reset_to_default_tip)

    editingAppInfo?.let { appInfo ->
        EditMenuTitleDialog(
            title = customTitles[appInfo.key] ?: appInfo.label,
            defaultTitle = appInfo.label,
            onDismiss = { editingAppInfo = null },
            onConfirm = { newTitle ->
                TextMenuConfig.setCustomProcessTextTitle(context, appInfo.key, newTitle)
                customTitles = TextMenuConfig.getCustomProcessTextTitles(context)
                editingAppInfo = null
            },
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = true),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().wrapContentHeight().eInkGrayscale(),
            color = pageCardContainerColor(),
            shape = MaterialTheme.shapes.small,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(modifier = Modifier.padding(PaddingValues(0.dp))) {
                Column(modifier = Modifier.fillMaxWidth().background(pageTopBarColors().containerColor)) {
                    TopAppBar(
                        title = { Text(text = stringResource(R.string.process_text_menu_config), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                        navigationIcon = {
                            IconButton(onClick = onDismiss) {
                                Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back), tint = LocalContentColor.current, modifier = Modifier.size(AppIcons.md))
                            }
                        },
                        actions = {},
                    )
                }

                Text(
                    text = stringResource(R.string.process_text_menu_config_desc),
                    style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                    modifier = Modifier.padding(
                        horizontal = AppSpacing.lg,
                        vertical = AppSpacing.sm,
                    ),
                )

                if (processTextApps.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppSpacing.xxxl),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.no_process_text_apps),
                            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                    ) {
                        items(processTextApps, key = { it.key }) { appInfo ->
                            ProcessTextAppRow(
                                appInfo = appInfo,
                                title = customTitles[appInfo.key] ?: appInfo.label,
                                isChecked = appInfo.key !in hiddenItems,
                                onEditClick = { editingAppInfo = appInfo },
                                onCheckedChange = { checked ->
                                    val newHiddenItems = hiddenItems.toMutableSet()
                                    if (checked) {
                                        newHiddenItems.remove(appInfo.key)
                                    } else {
                                        newHiddenItems.add(appInfo.key)
                                    }
                                    TextMenuConfig.setHiddenProcessTextItems(context, newHiddenItems)
                                    hiddenItems = newHiddenItems
                                },
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(AppSpacing.lg),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    TextButton(onClick = {
                        TextMenuConfig.resetProcessTextConfig(context)
                        hiddenItems = emptySet()
                        customTitles = emptyMap()
                        context.toastOnUi(resetTip)
                    }) { Text(text = stringResource(R.string.reset_to_default)) }
                    TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.close)) }
                }
            }
        }
    }
}

/**
 * 其他应用信息
 */
data class ProcessTextAppInfo(
    val key: String,
    val label: String,
    val packageName: String,
    val className: String,
)

/**
 * 获取能处理 ACTION_PROCESS_TEXT 的应用列表
 */
@Suppress("DEPRECATION")
private fun getProcessTextApps(context: Context): List<ProcessTextAppInfo> {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
        return emptyList()
    }

    val intent = Intent()
        .setAction(Intent.ACTION_PROCESS_TEXT)
        .setType("text/plain")

    return try {
        val resolveInfoList = context.packageManager.queryIntentActivities(intent, 0)
        resolveInfoList.map { resolveInfo ->
            val packageName = resolveInfo.activityInfo.packageName
            val className = resolveInfo.activityInfo.name
            ProcessTextAppInfo(
                key = TextMenuConfig.getProcessTextItemKey(packageName, className),
                label = resolveInfo.loadLabel(context.packageManager).toString(),
                packageName = packageName,
                className = className,
            )
        }.sortedBy { it.label }
    } catch (e: Exception) {
        emptyList()
    }
}

/**
 * 菜单项行
 */
@Composable
fun MenuItemRow(
    item: TextMenuConfig.MenuItemInfo,
    title: String,
    isChecked: Boolean,
    onEditClick: () -> Unit,
    onCheckedChange: (Boolean) -> Unit,
    dragModifier: Modifier = Modifier,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(dragModifier)
            .clickable { onCheckedChange(!isChecked) }
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 拖拽手柄图标
        Icon(imageVector = Icons.Outlined.DragIndicator, contentDescription = stringResource(R.string.text_menu_drag_sort), modifier = Modifier.size(AppIcons.lg), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.width(AppSpacing.lg))
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = AppSpacing.lg),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
            )
            Text(
                text = "ID: ${item.name}",
                style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
            )
        }
        IconButton(onClick = onEditClick) {
            Icon(imageVector = Icons.Outlined.Edit, contentDescription = stringResource(R.string.text_menu_edit_title))
        }
        Checkbox(checked = isChecked, onCheckedChange = onCheckedChange)
    }
}

/**
 * 其他应用菜单项行
 */
@Composable
fun ProcessTextAppRow(
    appInfo: ProcessTextAppInfo,
    title: String,
    isChecked: Boolean,
    onEditClick: () -> Unit,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!isChecked) }
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = AppSpacing.lg),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
            )
            Text(
                text = appInfo.packageName,
                style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
            )
        }
        IconButton(onClick = onEditClick) {
            Icon(imageVector = Icons.Outlined.Edit, contentDescription = stringResource(R.string.text_menu_edit_title))
        }
        Checkbox(checked = isChecked, onCheckedChange = onCheckedChange)
    }
}
