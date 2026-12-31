@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package io.legado.app.ui.replace.edit
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.widget.components.M3Input
import io.legado.app.ui.widget.components.ScrollArea
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.widget.components.navigationBarBottomInset
import io.legado.app.ui.widget.keyboard.ComposeEditTarget
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Help
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults

/**
 * 替换规则编辑页的动作集合。
 *
 * 收成一个数据类而不是十几个 lambda：页面动作有 12 个，逐个平铺会让
 * [ReplaceEditScreen] 的形参表长到没法读（`migration-review` §14.1 要求 Screen 形参 ≤ 5）。
 */
data class ReplaceEditActions(
    val onBack: () -> Unit,
    val onSave: () -> Unit,
    val onFullEdit: () -> Unit,
    val onCopyRule: () -> Unit,
    val onPasteRule: () -> Unit,
    val onRegexTest: () -> Unit,
    val onHighlightRuleHelp: () -> Unit,
    val onRegexHelp: () -> Unit,
    val onFieldChange: (ReplaceEditField, String) -> Unit,
    val onIsRegexChange: (Boolean) -> Unit,
    val onScopeTitleChange: (Boolean) -> Unit,
    val onScopeContentChange: (Boolean) -> Unit,
    val onReadAloudOnlyChange: (Boolean) -> Unit,
)

/**
 * 替换规则编辑页的表单。
 *
 * 旧布局 `activity_replace_edit.xml` 是「九个 TextInputLayout 竖排 + 三个复选框 + 一个帮助图标」，
 * 套在 `NoChildScrollNestedScrollView` 里。Compose 侧换成 [ScrollArea] + 输入字段 +
 * 输入框，字段标题从 TextInputLayout 的浮动 hint 换成输入字段的固定标签——浮动标签
 * 项目里没有对应组件，而九个框一旦都有内容，只靠 placeholder 就分不清谁是谁了。
 *
 * 与旧版的有意差别：
 * - 顶栏六个菜单项拆成三个常驻图标（全屏编辑 / 保存 / 更多）+ 溢出菜单三项，
 *   旧版是全屏编辑与保存常驻、其余四项进溢出；「正则帮助」从复选框右侧的图标保留成图标。
 * - 键盘避让不再自己 `setOnApplyWindowInsetsListenerCompat` 改根视图内边距：
 *   键盘工具栏（`KeyboardToolPop`）本来就要给宿主补内边距，两处都改会叠加，
 *   统一由它负责（见 [ReplaceEditActivity]）。
 * - 全屏编辑的目标框由焦点决定，不再靠 `decorView.findFocus()` 猜，
 *   见 [editTarget] 与 [EditField] 的 `onFocusChanged`。
 *
 * @param editTarget 键盘工具栏/全屏编辑的落点登记处，由 Activity 持有并跨重组复用
 */
@Composable
fun ReplaceEditScreen(
    state: ReplaceEditUiState,
    actions: ReplaceEditActions,
    editTarget: ComposeEditTarget<ReplaceEditField>,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = modifier,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                title = { Text(text = stringResource(R.string.replace_rule_edit), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    IconButton(onClick = actions.onFullEdit) {
                        Icon(imageVector = Icons.Outlined.Code, contentDescription = stringResource(R.string.edit_content))
                    }
                    IconButton(onClick = actions.onSave) {
                        Icon(imageVector = Icons.Outlined.Save, contentDescription = stringResource(R.string.action_save))
                    }
                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more))
                        }
                        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                            // 这几个菜单项不会自己关菜单（只有 Checkbox/Radio 项会），统一手动关
                            DropdownMenuItem(onClick = {
                                menuExpanded = false
                                actions.onCopyRule()
                            }, text = { Text(text = stringResource(R.string.copy_rule)) })
                            DropdownMenuItem(onClick = {
                                menuExpanded = false
                                actions.onPasteRule()
                            }, text = { Text(text = stringResource(R.string.paste_rule)) })
                            HorizontalDivider()
                            DropdownMenuItem(onClick = {
                                menuExpanded = false
                                actions.onRegexTest()
                            }, text = { Text(text = stringResource(R.string.debug_regex_test)) })
                            DropdownMenuItem(onClick = {
                                menuExpanded = false
                                actions.onHighlightRuleHelp()
                            }, text = { Text(text = stringResource(R.string.highlight_rule_help)) })
                        }
                    }
                },
            )
        },
    ) { paddingValues ->
        if (!state.loaded) {
            Box(modifier = Modifier.fillMaxSize().padding(paddingValues), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(modifier = Modifier.size(36.dp))
            }
        } else {
            ScrollArea(
                modifier = Modifier.fillMaxSize().padding(paddingValues),
                contentPadding = PaddingValues(
                    start = AppSpacing.lg,
                    top = AppSpacing.md,
                    end = AppSpacing.lg,
                    bottom = AppSpacing.lg + navigationBarBottomInset,
                ),
            ) {
                EditField(
                    editTarget = editTarget,
                    field = ReplaceEditField.Name,
                    value = state.name,
                    onValueChange = actions.onFieldChange,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(AppSpacing.md))
                EditField(
                    editTarget = editTarget,
                    field = ReplaceEditField.Group,
                    value = state.group,
                    onValueChange = actions.onFieldChange,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(AppSpacing.md))
                EditField(
                    editTarget = editTarget,
                    field = ReplaceEditField.Pattern,
                    value = state.pattern,
                    onValueChange = actions.onFieldChange,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(modifier = Modifier.height(AppSpacing.sm))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CheckRow(
                        text = stringResource(R.string.use_regex),
                        checked = state.isRegex,
                        onCheckedChange = actions.onIsRegexChange,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = actions.onRegexHelp) {
                        Icon(imageVector = Icons.Outlined.Help, contentDescription = stringResource(R.string.help))
                    }
                }

                Spacer(modifier = Modifier.height(AppSpacing.md))
                EditField(
                    editTarget = editTarget,
                    field = ReplaceEditField.Replacement,
                    value = state.replacement,
                    onValueChange = actions.onFieldChange,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(modifier = Modifier.height(AppSpacing.md))
                // 三个作用域选项横向排列，一行放不下时由 FlowRow 自动换行。
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                ) {
                    CheckRow(
                        text = stringResource(R.string.scope_title),
                        checked = state.scopeTitle,
                        onCheckedChange = actions.onScopeTitleChange,
                    )
                    CheckRow(
                        text = stringResource(R.string.scope_content),
                        checked = state.scopeContent,
                        onCheckedChange = actions.onScopeContentChange,
                    )
                    CheckRow(
                        text = stringResource(R.string.replace_read_aloud_only),
                        checked = state.readAloudOnly,
                        onCheckedChange = actions.onReadAloudOnlyChange,
                    )
                }

                Spacer(modifier = Modifier.height(AppSpacing.md))
                EditField(
                    editTarget = editTarget,
                    field = ReplaceEditField.Scope,
                    value = state.scope,
                    onValueChange = actions.onFieldChange,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(AppSpacing.md))
                EditField(
                    editTarget = editTarget,
                    field = ReplaceEditField.ExcludeScope,
                    value = state.excludeScope,
                    onValueChange = actions.onFieldChange,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(AppSpacing.md))
                EditField(
                    editTarget = editTarget,
                    field = ReplaceEditField.Timeout,
                    value = state.timeout,
                    onValueChange = actions.onFieldChange,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
        }
    }
}

/**
 * 一个带标签的输入框。
 *
 * 三件事必须捆在一起，所以不拆开用：输入字段出标签、输入框出控件、
 * 外部 `TextFieldState` 让工具栏与全屏编辑能定位到这个框——[rememberEditState] 建 state，
 * `onFocusChanged` 把「当前在编辑谁」报给 [editTarget]。
 */
@Composable
private fun EditField(
    editTarget: ComposeEditTarget<ReplaceEditField>,
    field: ReplaceEditField,
    value: String,
    onValueChange: (ReplaceEditField, String) -> Unit,
    modifier: Modifier = Modifier,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    val textState = rememberEditState(editTarget, field, value)
    Column(modifier = modifier) {
        Text(
            text = stringResource(field.labelRes),
            style = MaterialTheme.typography.labelLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium,
            ),
        )
        Spacer(modifier = Modifier.height(AppSpacing.xs))
        M3Input(
            value = value,
            onValueChange = { onValueChange(field, it) },
            state = textState,
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { editTarget.onFocusChanged(field, textState, it.hasFocus) },
            keyboardOptions = keyboardOptions,
        )
    }
}

/**
 * 建一个与本框绑定的 [TextFieldState]，并把它的文本变化记进 [editTarget] 的撤销历史。
 *
 * 初始值只在首次组合时取一次：之后文本真源是 [ReplaceEditUiState]，
 * 外部改动由输入框内部那段 `LaunchedEffect` 回写进 state。
 */
@Composable
private fun rememberEditState(
    editTarget: ComposeEditTarget<ReplaceEditField>,
    field: ReplaceEditField,
    initial: String,
): TextFieldState {
    val state = rememberTextFieldState(initial)
    LaunchedEffect(state) { editTarget.watch(field, state) }
    return state
}

/** 带文案的复选框行：整行可点，不是只有方块能点。 */
@Composable
private fun CheckRow(
    text: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = AppSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // M3 Checkbox 默认占 48dp 触摸盒（视觉方块 20dp，上下各留 14dp），
        // 多行纵向堆叠时视觉间距会被拉到 30dp 以上；收成 24dp 布局盒（视觉尺寸不变），
        // 触摸高度由整行 clickable 承担（约 32dp）。
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.size(24.dp),
        )
        Spacer(modifier = Modifier.width(AppSpacing.sm))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = LocalAppFonts.current.body,
            ),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ReplaceEditScreenPreview() {
    LegadoTheme {
        ReplaceEditScreen(
            state = ReplaceEditUiState(loaded = true, pattern = "第(\\d+)章", replacement = "第$1节"),
            actions = ReplaceEditActions(
                onBack = {},
                onSave = {},
                onFullEdit = {},
                onCopyRule = {},
                onPasteRule = {},
                onRegexTest = {},
                onHighlightRuleHelp = {},
                onRegexHelp = {},
                onFieldChange = { _, _ -> },
                onIsRegexChange = {},
                onScopeTitleChange = {},
                onScopeContentChange = {},
                onReadAloudOnlyChange = {},
            ),
            editTarget = remember { ComposeEditTarget<ReplaceEditField>() },
        )
    }
}
