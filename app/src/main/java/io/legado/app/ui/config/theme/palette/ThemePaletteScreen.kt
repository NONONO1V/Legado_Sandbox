@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.legado.app.ui.config.theme.palette

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import io.legado.app.ui.widget.components.M3Input
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.M3ThemeRoles
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search

/**
 * 列表里的一套主题。
 *
 * 预览与生效配色统一取 M3 角色色；作者来自主题包 theme.json，
 * 没填时留空，卡片只显示主题名。
 */
data class ThemePaletteItem(
    val id: String,
    val name: String,
    val author: String,
    val summary: String,
    val isCurrent: Boolean,
    val isBuiltin: Boolean,
    val dayRoles: M3ThemeRoles?,
    val nightRoles: M3ThemeRoles?,
)

/** 页面状态 */
data class ThemePaletteUiState(
    val items: List<ThemePaletteItem> = emptyList(),
    val query: String = "",
    val loading: Boolean = true,
    val error: String? = null,
    val dialog: ThemePaletteDialog? = null,
) {
    /** 搜索过滤后的可见项；按名字匹配，空查询即全部 */
    val visible: List<ThemePaletteItem>
        get() = if (query.isBlank()) {
            items
        } else {
            items.filter { it.name.contains(query.trim(), ignoreCase = true) }
        }
}

/** 页面内由 Compose 渲染的弹窗；显隐全在 [ThemePaletteUiState.dialog] 上 */
sealed interface ThemePaletteDialog {

    /** 新建（[id] 为 null）或重命名主题 */
    data class NameInput(val id: String?, val initialName: String) : ThemePaletteDialog

    /** 删除确认 */
    data class ConfirmDelete(val id: String, val name: String) : ThemePaletteDialog

    /** 粘贴 Material Palette 导出的 Kotlin 文本导入配色 */
    data object PasteImport : ThemePaletteDialog
}

/** Screen 向上抛的动作；平台操作一律由宿主 Activity 执行 */
sealed interface ThemePaletteAction {

    data class SetQuery(val query: String) : ThemePaletteAction

    data class Apply(val id: String) : ThemePaletteAction

    data class Edit(val id: String) : ThemePaletteAction

    data class UpdateCurrent(val id: String) : ThemePaletteAction

    data class Rename(val id: String, val name: String) : ThemePaletteAction

    data class Delete(val id: String, val name: String) : ThemePaletteAction

    data class Export(val id: String) : ThemePaletteAction

    data object Create : ThemePaletteAction

    data object Import : ThemePaletteAction

    /** 打开「粘贴 Material Palette 文本」弹窗 */
    data object PasteImport : ThemePaletteAction

    /** 确认解析粘贴的文本并新建主题 */
    data class ConfirmPasteImport(val text: String) : ThemePaletteAction

    data object ExportCurrent : ThemePaletteAction

    data object DismissDialog : ThemePaletteAction

    data class ConfirmName(val id: String?, val name: String) : ThemePaletteAction

    data class ConfirmDelete(val id: String) : ThemePaletteAction

    data object Back : ThemePaletteAction
}

/**
 * 主题配色列表页（M3）。
 *
 * 顶栏、搜索框、卡片、菜单和弹窗全部走 Material 3 组件；预览卡用当前主题的
 * M3 角色色生成官方 ColorScheme 后绘制，不再读旧语义槽位。
 */
@Composable
fun ThemePaletteScreen(
    state: ThemePaletteUiState,
    onAction: (ThemePaletteAction) -> Unit,
) {
    var topMenuExpanded by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.theme_palette_title)) },
                navigationIcon = {
                    IconButton(onClick = { onAction(ThemePaletteAction.Back) }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { onAction(ThemePaletteAction.Create) }) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = stringResource(R.string.theme_palette_create),
                        )
                    }
                    Box {
                        IconButton(onClick = { topMenuExpanded = true }) {
                            Icon(
                                imageVector = Icons.Outlined.MoreVert,
                                contentDescription = stringResource(R.string.more),
                            )
                        }
                        DropdownMenu(
                            expanded = topMenuExpanded,
                            onDismissRequest = { topMenuExpanded = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.application_theme_import)) },
                                onClick = {
                                    topMenuExpanded = false
                                    onAction(ThemePaletteAction.Import)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.theme_palette_paste_import)) },
                                onClick = {
                                    topMenuExpanded = false
                                    onAction(ThemePaletteAction.PasteImport)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.export)) },
                                onClick = {
                                    topMenuExpanded = false
                                    onAction(ThemePaletteAction.ExportCurrent)
                                },
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                    navigationIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .navigationBarsPadding(),
        ) {
            OutlinedTextField(
                value = state.query,
                onValueChange = { onAction(ThemePaletteAction.SetQuery(it)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
                singleLine = true,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                    )
                },
                placeholder = {
                    Text(
                        stringResource(R.string.theme_palette_search_hint, state.items.size),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
            )
            when {
                state.error != null -> CenterMessage(state.error)
                state.visible.isEmpty() -> CenterMessage(stringResource(R.string.application_theme_empty))

                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = AppSpacing.lg,
                        end = AppSpacing.lg,
                        top = AppSpacing.xs,
                        bottom = AppSpacing.xl,
                    ),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
                ) {
                    items(state.visible, key = { it.id }) { item ->
                        PaletteCard(
                            item = item,
                            onApply = { onAction(ThemePaletteAction.Apply(item.id)) },
                            onEdit = { onAction(ThemePaletteAction.Edit(item.id)) },
                            onUpdateCurrent = { onAction(ThemePaletteAction.UpdateCurrent(item.id)) },
                            onRename = { onAction(ThemePaletteAction.Rename(item.id, item.name)) },
                            onExport = { onAction(ThemePaletteAction.Export(item.id)) },
                            onDelete = { onAction(ThemePaletteAction.Delete(item.id, item.name)) },
                        )
                    }
                }
            }
        }
    }

    when (val dialog = state.dialog) {
        is ThemePaletteDialog.NameInput -> NameInputDialog(
            title = stringResource(
                if (dialog.id == null) {
                    R.string.application_theme_create
                } else {
                    R.string.application_theme_rename
                },
            ),
            initialName = dialog.initialName,
            onConfirm = { onAction(ThemePaletteAction.ConfirmName(dialog.id, it)) },
            onDismissRequest = { onAction(ThemePaletteAction.DismissDialog) },
        )

        is ThemePaletteDialog.PasteImport -> PasteImportDialog(
            onConfirm = { onAction(ThemePaletteAction.ConfirmPasteImport(it)) },
            onDismissRequest = { onAction(ThemePaletteAction.DismissDialog) },
        )

        is ThemePaletteDialog.ConfirmDelete -> AlertDialog(
            onDismissRequest = { onAction(ThemePaletteAction.DismissDialog) },
            title = { Text(stringResource(R.string.delete)) },
            text = {
                Text(stringResource(R.string.application_theme_delete_options_hint, dialog.name))
            },
            confirmButton = {
                TextButton(onClick = { onAction(ThemePaletteAction.ConfirmDelete(dialog.id)) }) {
                    Text(
                        stringResource(R.string.delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { onAction(ThemePaletteAction.DismissDialog) }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )

        null -> Unit
    }
}

/** 新建 / 重命名弹窗；M3Input 内部用 TextFieldState 维护光标，外部持有 String 即可 */
@Composable
private fun NameInputDialog(
    title: String,
    initialName: String,
    onConfirm: (String) -> Unit,
    onDismissRequest: () -> Unit,
) {
    var fieldValue by remember(initialName) { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(title) },
        text = {
            M3Input(
                value = fieldValue,
                onValueChange = { fieldValue = it },
                singleLine = true,
                label = { Text(stringResource(R.string.application_theme_name)) },
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(fieldValue) }) {
                Text(stringResource(R.string.confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

/** 粘贴 Material Palette Kotlin 文本的弹窗；多行输入，内部持有 TextFieldValue 保住光标 */
@Composable
private fun PasteImportDialog(
    onConfirm: (String) -> Unit,
    onDismissRequest: () -> Unit,
) {
    var fieldValue by remember { mutableStateOf(TextFieldValue()) }
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(R.string.theme_palette_paste_title)) },
        text = {
            OutlinedTextField(
                value = fieldValue,
                onValueChange = { fieldValue = it },
                minLines = 5,
                maxLines = 12,
                label = { Text(stringResource(R.string.theme_palette_paste_import)) },
                placeholder = { Text(stringResource(R.string.theme_palette_paste_hint)) },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(fieldValue.text) }) {
                Text(stringResource(R.string.confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

/**
 * 一张主题卡：整张卡就是 M3 角色色预览。
 *
 * 点击应用；长按弹出 M3 DropdownMenu（内置默认主题只留导出）。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PaletteCard(
    item: ThemePaletteItem,
    onApply: () -> Unit,
    onEdit: () -> Unit,
    onUpdateCurrent: () -> Unit,
    onRename: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val dayRoles = item.dayRoles ?: M3ThemeRoles()
    val nightRoles = item.nightRoles ?: M3ThemeRoles()
    val dayScheme = remember(dayRoles) { dayRoles.resolveColorScheme(isDark = false) }
    val nightScheme = remember(nightRoles) { nightRoles.resolveColorScheme(isDark = true) }

    val accent = dayScheme.primary
    val label = if (item.author.isBlank()) item.name else "${item.name} - ${item.author}"
    val shape = RoundedCornerShape(CardCornerRadius)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(PreviewAspect)
            .clip(shape)
            .then(
                if (item.isCurrent) {
                    Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape)
                } else {
                    Modifier
                },
            )
            .combinedClickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = ripple(color = accent),
                onClick = onApply,
                onLongClick = { menuExpanded = true },
            ),
    ) {
        PalettePreview(
            day = dayScheme,
            night = nightScheme,
            modifier = Modifier.matchParentSize(),
        )
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(AppSpacing.sm)
                .clip(RoundedCornerShape(999.dp))
                .background(dayScheme.background.copy(alpha = PillBackgroundAlpha))
                .padding(
                    start = AppSpacing.sm,
                    end = AppSpacing.xxs,
                    top = AppSpacing.xxs,
                    bottom = AppSpacing.xxs,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(accent),
            )
            Spacer(modifier = Modifier.width(AppSpacing.xs))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(color = dayScheme.onBackground),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            IconButton(
                onClick = onEdit,
                modifier = Modifier.size(28.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = stringResource(R.string.theme_palette_edit),
                    modifier = Modifier.size(16.dp),
                    tint = dayScheme.onBackground,
                )
            }
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
        ) {
            if (!item.isBuiltin) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.edit)) },
                    onClick = {
                        menuExpanded = false
                        onEdit()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.application_theme_update_current)) },
                    onClick = {
                        menuExpanded = false
                        onUpdateCurrent()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.application_theme_rename)) },
                    onClick = {
                        menuExpanded = false
                        onRename()
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.export)) },
                onClick = {
                    menuExpanded = false
                    onExport()
                },
            )
            if (!item.isBuiltin) {
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(R.string.delete),
                            color = MaterialTheme.colorScheme.error,
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onDelete()
                    },
                )
            }
        }
    }
}

/**
 * 主题预览 = 纯 M3 角色色板。
 *
 * 不做任何界面缩略图、斜切、文字或图标；只把该主题的 M3 角色色排成色卡：
 * 上排日间、下排夜间，各按语义分五组色块，一眼对比同一角色在两套配色下的取值。
 * 这正是主题配色页该展示的东西——配色本身。
 */
@Composable
private fun PalettePreview(
    day: ColorScheme,
    night: ColorScheme,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val rowH = h / 2f
        drawRoleRow(day, rowH = rowH, top = 0f, w = w)
        drawRoleRow(night, rowH = rowH, top = rowH, w = w)
    }
}

/**
 * 画一排 M3 角色色卡。每块是纯角色色，块内不放任何文字/图标。
 *
 * 按语义分五组，组间留白大于组内间距，让「主色 → 辅色 → 强调 → 中性 → 语义」
 * 的层级一眼可读（见 [SwatchGroupSizes]）；浅色角色补一圈 outlineVariant
 * 描边保证色卡边界清晰。
 */
private fun DrawScope.drawRoleRow(
    scheme: ColorScheme,
    rowH: Float,
    top: Float,
    w: Float,
) {
    val roles = roleColors(scheme)
    val inset = w * SwatchEdgeInsetRatio
    val innerGap = w * SwatchInnerGapRatio
    val groupGap = w * SwatchGroupGapRatio
    // 组内间隙数 = 色卡数 - 组数（每组内 n 块有 n-1 个间隙）
    val innerGapCount = roles.size - SwatchGroupSizes.size
    val swatchW = (w - inset * 2f - innerGap * innerGapCount - groupGap * (SwatchGroupSizes.size - 1)) / roles.size
    val swatchH = rowH * SwatchHeightRatio
    val swatchTop = top + (rowH - swatchH) / 2f
    val radius = CornerRadius(swatchH * SwatchCornerRatio, swatchH * SwatchCornerRatio)
    val outline = scheme.outlineVariant.copy(alpha = SwatchOutlineAlpha)

    // 先按分组算好每块左边界：组内用 innerGap，组末用 groupGap
    val lefts = FloatArray(roles.size)
    var cursor = inset
    var index = 0
    SwatchGroupSizes.forEachIndexed { g, count ->
        repeat(count) { j ->
            lefts[index++] = cursor
            cursor += swatchW + if (j < count - 1) innerGap else groupGap
        }
    }

    roles.forEachIndexed { i, color ->
        val left = lefts[i]
        drawRoundRect(
            color,
            Offset(left, swatchTop),
            Size(swatchW, swatchH),
            radius,
        )
        if (color.luminance() > SwatchOutlineLuminance) {
            drawRoundRect(
                outline,
                Offset(left, swatchTop),
                Size(swatchW, swatchH),
                radius,
                style = Stroke(width = SwatchOutlineWidth),
            )
        }
    }
}

/**
 * 一屏色板展示的角色色，顺序对应 [SwatchGroupSizes] 的语义分组：
 * 主色(primary / onPrimary / primaryContainer) · 辅色(secondary / secondaryContainer)
 * · 强调(tertiary / tertiaryContainer) · 中性(surface / surfaceVariant) · 语义(error)。
 * 日/夜两排用同一顺序，便于逐列对照。
 */
private fun roleColors(scheme: ColorScheme) = listOf(
    scheme.primary,
    scheme.onPrimary,
    scheme.primaryContainer,
    scheme.secondary,
    scheme.secondaryContainer,
    scheme.tertiary,
    scheme.tertiaryContainer,
    scheme.surface,
    scheme.surfaceVariant,
    scheme.error,
)

/** 空态 / 错误态的居中提示 */
@Composable
private fun CenterMessage(text: String) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
        )
    }
}

private const val PreviewAspect = 2.9f
private val CardCornerRadius = 12.dp
private const val PillBackgroundAlpha = 0.55f

// 角色色板参数：横向比例均以卡片宽为基准，对应设计稿 660px 宽的编排
private const val SwatchEdgeInsetRatio = 0.01515f // 左右内边距 10/660
private const val SwatchInnerGapRatio = 0.00758f // 组内间距 5/660
private const val SwatchGroupGapRatio = 0.02121f // 组间留白 14/660
private val SwatchGroupSizes = intArrayOf(3, 2, 2, 2, 1) // 主色3/辅色2/强调2/中性2/语义1
private const val SwatchHeightRatio = 0.72f // 色卡高 / 单排高
private const val SwatchCornerRatio = 0.18f // 色卡圆角 / 色卡高
private const val SwatchOutlineAlpha = 0.5f // 浅色卡描边透明度
private const val SwatchOutlineWidth = 1f // 浅色卡描边宽度(px)
private const val SwatchOutlineLuminance = 0.3f // 亮度阈值：高于此值补描边
