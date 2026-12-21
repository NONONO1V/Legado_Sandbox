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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.M3ThemeRoles
import kotlinx.coroutines.launch
import kotlin.math.abs
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.TopAppBarDefaults

/** 字段的编辑形态。只有控件形态真的不同才单列。 */
enum class ThemeTokenKind {
    /** 颜色：行尾「色块 + #AARRGGBB」，点击弹颜色选择器 */
    Color,

    /** 整数档位：行尾「− 值 ＋」 */
    Number,

    /** 布尔开关 */
    Switch,

    /** 圆角比例：行尾显示档位，点击弹档位单选 */
    Radius,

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
    val name: String = "",
    val author: String = "",
    val day: M3ThemeRoles = M3ThemeRoles(),
    val night: M3ThemeRoles = M3ThemeRoles(),
    val isNight: Boolean = false,
    val canDelete: Boolean = false,
    val dialog: ThemeTokensDialog? = null,
) {
    val current: M3ThemeRoles get() = if (isNight) night else day
}

sealed interface ThemeTokensDialog {
    data class NumberInput(val key: String) : ThemeTokensDialog
    data object ConfirmReset : ThemeTokensDialog
    data object ConfirmDelete : ThemeTokensDialog
}

sealed interface ThemeTokensEditAction {
    data class SelectTab(val isNight: Boolean) : ThemeTokensEditAction
    data class SetName(val name: String) : ThemeTokensEditAction
    data class SetAuthor(val author: String) : ThemeTokensEditAction
    data class PickColor(val key: String) : ThemeTokensEditAction
    data class SetColor(val key: String, val hex: String) : ThemeTokensEditAction
    data class StepNumber(val key: String, val delta: Int) : ThemeTokensEditAction
    data class PickNumber(val key: String) : ThemeTokensEditAction
    data class SetNumber(val key: String, val value: Int) : ThemeTokensEditAction
    data class SetSwitch(val key: String, val on: Boolean) : ThemeTokensEditAction
    data class SetRadius(val key: String, val ratio: Float?) : ThemeTokensEditAction
    data class SetChoice(val key: String, val value: String?) : ThemeTokensEditAction
    data class PickImage(val key: String) : ThemeTokensEditAction
    data class ClearImage(val key: String) : ThemeTokensEditAction
    data object Reset : ThemeTokensEditAction
    data object Delete : ThemeTokensEditAction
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
 * M3 主题角色色编辑页。
 *
 * 逐项编辑 [M3ThemeRoles] 的 M3 角色色；未设置的角色由色板回落到 M3 官方基线。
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
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back))
                    }
                },
                actions = {
                    if (state.canDelete) {
                        IconButton(onClick = { onAction(ThemeTokensEditAction.Delete) }) {
                            Icon(Icons.Outlined.Delete, stringResource(R.string.delete))
                        }
                    }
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
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = AppSpacing.xl),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
            ) {
                item(key = "theme_name") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    ) {
                        OutlinedTextField(
                            value = state.name,
                            onValueChange = { onAction(ThemeTokensEditAction.SetName(it)) },
                            label = { Text(stringResource(R.string.application_theme_name)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = state.author,
                            onValueChange = { onAction(ThemeTokensEditAction.SetAuthor(it)) },
                            label = { Text(stringResource(R.string.author)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                itemsIndexed(groups, key = { _, g -> g.titleRes }) { _, group ->
                    ThemeTokenGroupCard(group, state.current, onAction)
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
        ThemeTokensDialog.ConfirmDelete -> AlertDialog(
            onDismissRequest = { onAction(ThemeTokensEditAction.DismissDialog) },
            title = { Text(stringResource(R.string.delete)) },
            text = { Text(stringResource(R.string.sure_del)) },
            confirmButton = {
                TextButton(onClick = { onAction(ThemeTokensEditAction.Delete) }) {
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

/** 一个分组：M3 Card + 标题 + 若干字段行 */
@Composable
private fun ThemeTokenGroupCard(
    group: ThemeTokenGroup,
    tokens: M3ThemeRoles,
    onAction: (ThemeTokensEditAction) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.md),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(vertical = AppSpacing.sm)) {
            Text(
                text = stringResource(group.titleRes),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
            )
            val visibleFields = group.fields.filter { it.visible(tokens) }
            visibleFields.forEachIndexed { index, field ->
                ThemeTokenRow(field, tokens, onAction)
                if (index != visibleFields.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = AppSpacing.md),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                }
            }
        }
    }
}

/** 一个字段行：左侧「字段名 + 说明」，右侧按 kind 给控件 */
@Composable
private fun ThemeTokenRow(
    field: ThemeTokenField,
    tokens: M3ThemeRoles,
    onAction: (ThemeTokensEditAction) -> Unit,
) {
    // 圆角字段的选择器是三张铺满宽度的卡片，与「左标题右控件」同行会把标题挤成竖排，
    // 因此独占整行：标题说明在上、三张卡片在下，与设计稿一致。
    if (field.kind == ThemeTokenKind.Radius) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
        ) {
            Text(
                text = stringResource(field.titleRes),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(AppSpacing.xxs))
            Text(
                text = stringResource(field.summaryRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(AppSpacing.sm))
            RadiusDropdown(
                currentRatio = field.get(tokens) as? Float ?: 0.5f,
                onSelect = { onAction(ThemeTokensEditAction.SetRadius(field.key, it)) },
            )
        }
        return
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(field.titleRes),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(AppSpacing.xxs))
            Text(
                text = stringResource(field.summaryRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(AppSpacing.sm))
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
            // Radius 已在函数开头提前 return 独占整行渲染，此处不会走到
            ThemeTokenKind.Radius -> Unit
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
                onSelect = { onAction(ThemeTokensEditAction.SetChoice(field.key, it)) },
            )
        }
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
            Icon(Icons.Outlined.Remove, "minus", modifier = Modifier.size(16.dp))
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
            Icon(Icons.Outlined.Add, "plus", modifier = Modifier.size(16.dp))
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
        Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(TrailingArrowSize))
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
                    Icons.Outlined.Close,
                    stringResource(R.string.clear),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(TrailingArrowSize),
                )
            }
        }
    }
}

/** 圆角三档：方形 0f / 圆角 0.5f / 全圆 1f，与 ComposeShapes.appRadius 的映射一致 */
private data class CornerOption(val ratio: Float, val labelRes: Int, val cornerPercent: Int)

private val cornerOptions = listOf(
    CornerOption(0f, R.string.theme_corner_square, 0),
    CornerOption(0.5f, R.string.theme_corner_rounded, 25),
    CornerOption(1f, R.string.theme_corner_full, 50),
)

/**
 * 圆角档位选择：与设计稿一致——三张铺满宽度的卡片纵向排列（方形 / 圆角 / 全圆），
 * 每张卡左侧是档位标题，下方是一组示意色块（主按钮 + 次级块），色块圆角随档位变化。
 * 选中项用 M3 的 primaryContainer 容器色 + 右上 Check 标示，未选中用 surfaceContainerLow + 描边。
 */
@Composable
private fun RadiusDropdown(currentRatio: Float?, onSelect: (Float?) -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
        cornerOptions.forEach { option ->
            val selected = currentRatio != null &&
                kotlin.math.abs(currentRatio - option.ratio) < 0.01f
            val container = if (selected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
            val borderColor = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
            val titleColor = if (selected) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(AppSpacing.md))
                    .background(container)
                    .border(1.dp, borderColor, RoundedCornerShape(AppSpacing.md))
                    .clickable { onSelect(option.ratio) },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(AppSpacing.md),
                ) {
                    Text(
                        text = stringResource(option.labelRes),
                        style = MaterialTheme.typography.titleSmall,
                        color = titleColor,
                    )
                    Spacer(Modifier.height(AppSpacing.sm))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    ) {
                        // 主按钮示意：深紫实色，圆角随档位从直角到胶囊变化
                        Box(
                            modifier = Modifier
                                .size(width = 72.dp, height = 28.dp)
                                .clip(RoundedCornerShape(option.cornerPercent))
                                .background(MaterialTheme.colorScheme.primary),
                        )
                        // 次级块示意：淡紫实色，圆角同步档位
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(option.cornerPercent))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                        )
                        // 末位块示意：灰色描边，圆角同步档位
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(option.cornerPercent))
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(option.cornerPercent))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        )
                    }
                }
                if (selected) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(AppSpacing.md)
                            .size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ChoiceDropdown(
    label: String,
    options: List<Pair<Int, String>>,
    currentValue: String?,
    onSelect: (String?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        ValueTrailing(label) { expanded = true }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(stringResource(option.first)) },
                    onClick = {
                        expanded = false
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
