@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.legado.app.ui.config.theme.tokens

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.ExpressiveMotionTheme
import io.legado.app.ui.theme.M3ThemeRoles
import io.legado.app.ui.theme.MsIcons
import kotlinx.coroutines.launch
import androidx.compose.material3.TopAppBarDefaults

/** 字段的编辑形态。只有控件形态真的不同才单列。 */
enum class ThemeTokenKind {
    /** 颜色：行尾「色块 + #AARRGGBB」，点击弹颜色选择器 */
    Color,

    /** 整数档位：行尾「− 值 ＋」 */
    Number,

    /** 布尔开关 */
    Switch,

    /** 图片路径：行尾显示文件名，点击选图 */
    Image,

    /** 选项：行尾显示当前选项，点击弹单选 */
    Choice,
}

/**
 * 一个可编辑的 M3 角色槽位。
 *
 * 用取/存闭包而不是反射，把字段类型钉死在定义处。
 *
 * @param key 稳定标识，与 [M3ThemeRoles] 的 `@SerializedName` 同名
 * @param get 从槽位取当前值
 * @param set 把新值写回槽位；传 null 表示「主题没给这个字段」
 */
data class ThemeTokenField(
    val key: String,
    @StringRes val titleRes: Int,
    @StringRes val summaryRes: Int,
    val kind: ThemeTokenKind,
    val range: IntRange = IntRange.EMPTY,
    val defaultValue: Int = 0,
    val options: List<Pair<Int, String>> = emptyList(),
    val get: (M3ThemeRoles) -> Any?,
    val set: (M3ThemeRoles, Any?) -> M3ThemeRoles,
    val visible: (M3ThemeRoles) -> Boolean = { true },
)

/** 一个分组。分组顺序即页面顺序，也是底部胶囊导航的顺序。 */
data class ThemeTokenGroup(
    @StringRes val titleRes: Int,
    val fields: List<ThemeTokenField>,
)

/** 页面状态。日/夜两份草稿分开存，切 Tab 不丢改动。 */
data class ThemeTokensEditUiState(
    val day: M3ThemeRoles = M3ThemeRoles(),
    val night: M3ThemeRoles = M3ThemeRoles(),
    val isNight: Boolean = false,
    val dialog: ThemeTokensDialog? = null,
) {
    val current: M3ThemeRoles get() = if (isNight) night else day
}

sealed interface ThemeTokensDialog {
    data class NumberInput(val key: String) : ThemeTokensDialog
    data object ConfirmReset : ThemeTokensDialog
}

sealed interface ThemeTokensEditAction {
    data class SelectTab(val isNight: Boolean) : ThemeTokensEditAction
    data class PickColor(val key: String) : ThemeTokensEditAction
    data class SetColor(val key: String, val hex: String) : ThemeTokensEditAction
    /** 选「主题色」：选一个 seed 颜色，由 M3 自动衍生日 / 夜整套角色色 */
    data object PickSeed : ThemeTokensEditAction
    data class StepNumber(val key: String, val delta: Int) : ThemeTokensEditAction
    data class PickNumber(val key: String) : ThemeTokensEditAction
    data class SetNumber(val key: String, val value: Int) : ThemeTokensEditAction
    data class SetSwitch(val key: String, val on: Boolean) : ThemeTokensEditAction
    data class SetChoice(val key: String, val value: String?) : ThemeTokensEditAction
    data class PickImage(val key: String) : ThemeTokensEditAction
    data class ClearImage(val key: String) : ThemeTokensEditAction
    data object Reset : ThemeTokensEditAction
    data object Save : ThemeTokensEditAction
    data object Back : ThemeTokensEditAction
    data object DismissDialog : ThemeTokensEditAction
}

private const val GROUP_ITEM_OFFSET = 1
private val SwatchSize = 22.dp
private val StepButtonSize = 28.dp
private val TrailingArrowSize = 16.dp
private val TrailingValueMaxWidth = 132.dp

/**
 * M3 主题编辑页。
 *
 * 按 M3 的方式只需选一个「主题色」（seed），即可自动衍生日 / 夜整套角色色；
 * 下方角色色分组仍可逐项微调（显式值优先于 seed 衍生值）。
 * 本页只做展示与事件上抛，颜色选择器 / 选图 / 保存由宿主 Activity 执行。
 */
@Composable
fun ThemeTokensEditScreen(
    state: ThemeTokensEditUiState,
    onAction: (ThemeTokensEditAction) -> Unit,
) {
    val groups = themeTokenGroups
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                title = { Text(stringResource(R.string.theme_editor_title)) },
                navigationIcon = {
                    IconButton(onClick = { onAction(ThemeTokensEditAction.Back) }) {
                        Icon(MsIcons.ArrowBack, stringResource(R.string.back))
                    }
                },
                actions = {
                    TextButton(onClick = { onAction(ThemeTokensEditAction.Reset) }) {
                        Text(stringResource(R.string.theme_editor_reset))
                    }
                    TextButton(onClick = { onAction(ThemeTokensEditAction.Save) }) {
                        Text(stringResource(R.string.theme_editor_save))
                    }
                },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            PrimaryScrollableTabRow(
                selectedTabIndex = if (state.isNight) 1 else 0,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Tab(
                    selected = !state.isNight,
                    onClick = { onAction(ThemeTokensEditAction.SelectTab(false)) },
                    text = { Text(stringResource(R.string.theme_editor_light)) },
                )
                Tab(
                    selected = state.isNight,
                    onClick = { onAction(ThemeTokensEditAction.SelectTab(true)) },
                    text = { Text(stringResource(R.string.theme_editor_dark)) },
                )
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    top = AppSpacing.md,
                    bottom = AppSpacing.xl,
                ),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
            ) {
                item(key = "seed_color") {
                    SeedColorItem(
                        seedHex = state.current.seedColor,
                        onPick = { onAction(ThemeTokensEditAction.PickSeed) },
                    )
                }
                itemsIndexed(groups, key = { _, g -> g.titleRes }) { _, group ->
                    ThemeTokenGroupSection(group, state.current, onAction)
                }
            }
            GroupJumpBar(groups) { index ->
                scope.launch { listState.animateScrollToItem(index + GROUP_ITEM_OFFSET) }
            }
        }
    }

    when (val dialog = state.dialog) {
        is ThemeTokensDialog.NumberInput -> {
            val field = groups.asSequence().flatMap { it.fields.asSequence() }
                .firstOrNull { it.key == dialog.key }
            if (field != null) {
                NumberInputDialog(
                    field = field,
                    currentValue = field.get(state.current) as? Int,
                    onConfirm = { onAction(ThemeTokensEditAction.SetNumber(dialog.key, it)) },
                    onDismiss = { onAction(ThemeTokensEditAction.DismissDialog) },
                )
            }
        }
        ThemeTokensDialog.ConfirmReset -> AlertDialog(
            onDismissRequest = { onAction(ThemeTokensEditAction.DismissDialog) },
            title = { Text(stringResource(R.string.theme_editor_reset)) },
            text = { Text(stringResource(R.string.theme_editor_reset_message)) },
            confirmButton = {
                TextButton(onClick = { onAction(ThemeTokensEditAction.Reset) }) {
                    Text(stringResource(R.string.confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { onAction(ThemeTokensEditAction.DismissDialog) }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
        null -> Unit
    }
}

/**
 * 主题色（seed）单行：与「我的」页同为 M3 Expressive 分段列表的连体卡片形态，
 * 组内只有这一项，圆角取整圈胶囊；点击整行或右侧色值都能唤起选色。
 */
@Composable
private fun SeedColorItem(seedHex: String?, onPick: () -> Unit) {
    Column(modifier = Modifier.padding(horizontal = AppDimens.panelHorizontalPadding)) {
        // 仅条目区局部切到 Expressive 动效，颜色 / 形状 / 排版继承外层主题
        ExpressiveMotionTheme {
            SegmentedListItem(
                onClick = onPick,
                shapes = ListItemDefaults.segmentedShapes(index = 0, count = 1),
                colors = ListItemDefaults.segmentedColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
                ),
                contentPadding = PaddingValues(
                    horizontal = AppSpacing.lg,
                    vertical = AppSpacing.md,
                ),
                supportingContent = {
                    Text(
                        text = stringResource(R.string.theme_editor_seed_color_s),
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                trailingContent = {
                    ColorTrailing(seedHex, onPick)
                },
            ) {
                Text(
                    text = stringResource(R.string.theme_editor_seed_color),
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

/** 一个分组：组标题在卡片之外（主题主色加粗）+ M3 Expressive 分段列表条目 */
@Composable
private fun ThemeTokenGroupSection(
    group: ThemeTokenGroup,
    tokens: M3ThemeRoles,
    onAction: (ThemeTokensEditAction) -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = AppDimens.panelHorizontalPadding)) {
        Text(
            text = stringResource(group.titleRes),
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
        val visibleFields = group.fields.filter { it.visible(tokens) }
        // 仅条目区局部切到 Expressive 动效，颜色 / 形状 / 排版继承外层主题
        ExpressiveMotionTheme {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs)) {
                visibleFields.forEachIndexed { index, field ->
                    ThemeTokenRow(
                        field = field,
                        tokens = tokens,
                        index = index,
                        count = visibleFields.size,
                        onAction = onAction,
                    )
                }
            }
        }
    }
}

/**
 * 一个字段行，使用 M3 Expressive 原生 [SegmentedListItem]：
 * 圆角由 [ListItemDefaults.segmentedShapes] 按组内位置计算，按压形状过渡、水波纹
 * 由组件原生完成；整行点击与右侧控件等价（选色、改数字、选图、展开选项、切开关）。
 */
@Composable
private fun ThemeTokenRow(
    field: ThemeTokenField,
    tokens: M3ThemeRoles,
    index: Int,
    count: Int,
    onAction: (ThemeTokensEditAction) -> Unit,
) {
    var choiceExpanded by remember(field.key) { mutableStateOf(false) }
    val onRowClick: () -> Unit = when (field.kind) {
        ThemeTokenKind.Color -> ({ onAction(ThemeTokensEditAction.PickColor(field.key)) })
        ThemeTokenKind.Number -> ({ onAction(ThemeTokensEditAction.PickNumber(field.key)) })
        ThemeTokenKind.Image -> ({ onAction(ThemeTokensEditAction.PickImage(field.key)) })
        ThemeTokenKind.Choice -> ({ choiceExpanded = true })
        ThemeTokenKind.Switch -> ({
            val checked = field.get(tokens) as? Boolean ?: false
            onAction(ThemeTokensEditAction.SetSwitch(field.key, !checked))
        })
    }
    SegmentedListItem(
        onClick = onRowClick,
        shapes = ListItemDefaults.segmentedShapes(index = index, count = count),
        colors = ListItemDefaults.segmentedColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
        ),
        contentPadding = PaddingValues(
            horizontal = AppSpacing.lg,
            vertical = AppSpacing.md,
        ),
        supportingContent = {
            Text(
                text = stringResource(field.summaryRes),
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailingContent = {
            when (field.kind) {
                ThemeTokenKind.Color -> ColorTrailing(field.get(tokens) as? String) {
                    onAction(ThemeTokensEditAction.PickColor(field.key))
                }
                ThemeTokenKind.Number -> NumberTrailing(
                    value = field.get(tokens) as? Int,
                    onStep = { onAction(ThemeTokensEditAction.StepNumber(field.key, it)) },
                    onClickValue = { onAction(ThemeTokensEditAction.PickNumber(field.key)) },
                )
                ThemeTokenKind.Switch -> Switch(
                    checked = field.get(tokens) as? Boolean ?: false,
                    onCheckedChange = { onAction(ThemeTokensEditAction.SetSwitch(field.key, it)) },
                )
                ThemeTokenKind.Image -> {
                    val imagePath = field.get(tokens) as? String
                    ImageTrailing(
                        text = imageLabel(imagePath),
                        hasImage = !imagePath.isNullOrBlank(),
                        onPick = { onAction(ThemeTokensEditAction.PickImage(field.key)) },
                        onClear = { onAction(ThemeTokensEditAction.ClearImage(field.key)) },
                    )
                }
                ThemeTokenKind.Choice -> ChoiceDropdown(
                    label = choiceLabel(field, field.get(tokens) as? String),
                    options = field.options,
                    currentValue = field.get(tokens) as? String,
                    expanded = choiceExpanded,
                    onExpandedChange = { choiceExpanded = it },
                    onSelect = { onAction(ThemeTokensEditAction.SetChoice(field.key, it)) },
                )
            }
        },
    ) {
        Text(
            text = stringResource(field.titleRes),
            style = MaterialTheme.typography.titleMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ColorTrailing(hex: String?, onClick: () -> Unit) {
    val shape = MaterialTheme.shapes.small
    Row(
        modifier = Modifier
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
        Text(
            text = hex ?: stringResource(R.string.theme_editor_unset),
            style = MaterialTheme.typography.bodySmall,
            color = if (hex == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        )
        Box(
            Modifier.size(SwatchSize).clip(RoundedCornerShape(4.dp))
                .background(M3ThemeRoles.parseColor(hex) ?: Color.Transparent)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(4.dp)),
        )
    }
}

@Composable
private fun NumberTrailing(value: Int?, onStep: (Int) -> Unit, onClickValue: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
        IconButton(onClick = { onStep(-1) }, modifier = Modifier.size(StepButtonSize)) {
            Icon(MsIcons.Remove, "minus", modifier = Modifier.size(16.dp))
        }
        Box(
            Modifier.width(44.dp).clip(MaterialTheme.shapes.small).clickable(onClick = onClickValue)
                .padding(vertical = AppSpacing.xxs),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = value?.toString() ?: stringResource(R.string.btn_default_s),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        IconButton(onClick = { onStep(1) }, modifier = Modifier.size(StepButtonSize)) {
            Icon(MsIcons.Add, "plus", modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun ValueTrailing(text: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.clip(MaterialTheme.shapes.small).clickable(onClick = onClick)
            .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = TrailingValueMaxWidth),
        )
        Icon(MsIcons.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(TrailingArrowSize))
    }
}

/** 壁纸字段的尾部件：点选图入口；已设置时多一个清除按钮，点了清除壁纸设置 */
@Composable
private fun ImageTrailing(
    text: String,
    hasImage: Boolean,
    onPick: () -> Unit,
    onClear: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        ValueTrailing(text, onPick)
        if (hasImage) {
            IconButton(onClick = onClear, modifier = Modifier.size(StepButtonSize)) {
                Icon(
                    MsIcons.Close,
                    stringResource(R.string.clear),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(TrailingArrowSize),
                )
            }
        }
    }
}

@Composable
private fun ChoiceDropdown(
    label: String,
    options: List<Pair<Int, String>>,
    currentValue: String?,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSelect: (String?) -> Unit,
) {
    Box {
        ValueTrailing(label) { onExpandedChange(true) }
        DropdownMenu(expanded = expanded, onDismissRequest = { onExpandedChange(false) }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(stringResource(option.first)) },
                    onClick = {
                        onExpandedChange(false)
                        onSelect(option.second)
                    },
                )
            }
        }
    }
}

@Composable
private fun GroupJumpBar(groups: List<ThemeTokenGroup>, onJump: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().navigationBarsPadding()
            .horizontalScroll(rememberScrollState()).padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
        groups.forEachIndexed { i, group ->
            FilterChip(
                selected = false,
                onClick = { onJump(i) },
                label = { Text(stringResource(group.titleRes)) },
            )
        }
    }
}

@Composable
private fun NumberInputDialog(
    field: ThemeTokenField,
    currentValue: Int?,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember(field.key) { mutableStateOf((currentValue ?: field.defaultValue).toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(field.titleRes)) },
        text = {
            Column {
                Text(stringResource(R.string.theme_editor_number_hint, field.range.first, field.range.last))
                Spacer(Modifier.height(AppSpacing.sm))
                OutlinedTextField(
                    value = text,
                    onValueChange = { input -> text = input.filter { it.isDigit() } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                text.trim().toIntOrNull()?.let(onConfirm)
            }) { Text(stringResource(R.string.confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

private fun imageLabel(path: String?): String = if (path.isNullOrBlank()) "—" else path.substringAfterLast('/')

@Composable
private fun choiceLabel(field: ThemeTokenField, value: String?): String {
    val matched = value?.let { v -> field.options.firstOrNull { it.second == v } }
    return if (matched != null) stringResource(matched.first) else stringResource(R.string.theme_editor_unset)
}
