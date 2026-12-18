@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.code
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.rosemoe.sora.widget.CodeEditor
import io.legado.app.R
import io.legado.app.ui.widget.components.M3ChoiceDialog
import io.legado.app.ui.widget.components.M3Input
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.widget.keyboard.ComposeEditTarget
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Checkbox
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import io.legado.app.ui.theme.AppIcons

/**
 * 代码编辑页的 Compose 壳。
 *
 * 正文不是 Compose 控件：[editor] 是 Activity 持有的 Sora `CodeEditor` 实例，这里只通过
 * `AndroidView(factory = { editor })` 把它挂进组合（factory 返回稳定实例，重组不会丢正文/光标）。
 * 其余部分——顶栏、13 项菜单、搜索替换面板、四组弹窗——全是 Compose。
 *
 * 搜索面板放在原生 `Scaffold` 的 `bottomBar`：键盘工具栏会给宿主根补底部 padding，
 * 面板跟着一起上移，正好压在输入法与工具栏上方，与旧 LinearLayout 的观感一致。
 */
@Composable
fun CodeEditScreen(
    state: CodeEditUiState,
    actions: CodeEditActions,
    editor: CodeEditor,
    editTarget: ComposeEditTarget<CodeEditInputField>,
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
                    title = { Text(text = state.title ?: stringResource(R.string.edit_code), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                    navigationIcon = {
                                IconButton(onClick = actions.onBack) {
                                    Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                                }
                            },
                    actions = {
                                IconButton(onClick = actions.onOpenSearch) {
                                    Icon(imageVector = Icons.Outlined.Search, contentDescription = stringResource(R.string.search))
                                }
                                if (state.isJsSource) {
                                    IconButton(onClick = actions.onDebug) {
                                        Icon(imageVector = Icons.Outlined.BugReport, contentDescription = stringResource(R.string.debug))
                                    }
                                }
                                if (state.writable) {
                                    IconButton(onClick = actions.onSave) {
                                        Icon(imageVector = Icons.Outlined.Save, contentDescription = stringResource(R.string.action_save))
                                    }
                                }
                                Box {
                                    IconButton(onClick = { menuExpanded = true }) {
                                        Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more))
                                    }
                                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                        // 普通菜单项不会自己关菜单，统一手动关
                                        DropdownMenuItem(onClick = {
                                                menuExpanded = false
                                                actions.onChangeTheme()
                                            }, text = { Text(text = stringResource(R.string.change_theme)) })
                                        DropdownMenuItem(onClick = {
                                                menuExpanded = false
                                                actions.onGrammar()
                                            }, text = { Text(text = stringResource(R.string.grammar_select)) })
                                        DropdownMenuItem(onClick = {
                                                menuExpanded = false
                                                actions.onFormatCode()
                                            }, text = { Text(text = stringResource(R.string.format_code)) })
                                        DropdownMenuItem(onClick = {
                                                menuExpanded = false
                                                actions.onSettings()
                                            }, text = { Text(text = stringResource(R.string.config_settings)) })
                                        DropdownMenuItem(text = { Text(stringResource(R.string.auto_wrap)) }, leadingIcon = { Checkbox(checked = state.autoWrap, onCheckedChange = null) }, onClick = { actions.onAutoWrapChange(!state.autoWrap) })
                                        HorizontalDivider()
                                        DropdownMenuItem(onClick = {
                                                menuExpanded = false
                                                actions.onSwitchRule()
                                            }, enabled = state.hasSourceJson, text = { Text(text = stringResource(R.string.switch_rule)) })
                                        DropdownMenuItem(onClick = {
                                                menuExpanded = false
                                                actions.onSearchRule()
                                            }, enabled = state.hasSourceJson, text = { Text(text = stringResource(R.string.query_rule)) })
                                        DropdownMenuItem(onClick = {
                                                menuExpanded = false
                                                actions.onSourceContentQuery()
                                            }, text = { Text(text = stringResource(R.string.source_content_query)) })
                                        HorizontalDivider()
                                        DropdownMenuItem(onClick = {
                                                menuExpanded = false
                                                actions.onHelp()
                                            }, text = { Text(text = stringResource(R.string.help)) })
                                        DropdownMenuItem(onClick = {
                                                menuExpanded = false
                                                actions.onLog()
                                            }, text = { Text(text = stringResource(R.string.log)) })
                                    }
                                }
                            },
                )
        },
        bottomBar = {
            if (state.searchVisible) {
                CodeSearchPanel(state = state, actions = actions, editTarget = editTarget)
            }
        },
    ) { paddingValues ->
        if (!state.loaded) {
            Box(modifier = Modifier.fillMaxSize().padding(paddingValues), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(modifier = Modifier.size(36.dp))
            }
        } else {
            AndroidView(
                factory = { editor },
                modifier = Modifier.fillMaxSize().padding(paddingValues),
            )
            // 数据加载完才装配正文；LaunchedEffect 跑在组合落地之后，编辑器已 attach
            LaunchedEffect(state.loaded) {
                actions.onEditorReady()
            }
        }
    }

    when (state.dialog) {
        is CodeEditDialog.ExitConfirm -> AlertDialog(
    onDismissRequest = actions.onDismissDialog,
    title = {
        Text(text = stringResource(R.string.exit), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {

                    Text(
                        text = stringResource(R.string.exit_no_save),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontFamily = LocalAppFonts.current.body,
                        ),
                    )
    },
    dismissButton = {
        TextButton(onClick = actions.onDismissDialog) {
                Text(text = stringResource(R.string.cancel))
            }
    },
    confirmButton = {
        Button(
                onClick = actions.onExitConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) {
                Text(text = stringResource(R.string.yes))
            }
    },
)

        is CodeEditDialog.Grammar -> {
            val context = LocalContext.current
            val options = CodeFieldCatalog.grammars
            val selected = options.indexOfFirst { it.value == state.languageName }
            M3ChoiceDialog(
                title = stringResource(R.string.grammar_select),
                options = options.map { it.label(context) },
                selectedIndex = if (selected >= 0) selected else 0,
                onSelect = actions.onGrammarSelected,
                onDismissRequest = actions.onDismissDialog,
            )
        }

        is CodeEditDialog.Help -> {
            val context = LocalContext.current
            M3ChoiceDialog(
                title = stringResource(R.string.help),
                options = CodeFieldCatalog.helps.map { it.label(context) },
                selectedIndex = -1,
                onSelect = actions.onHelpSelected,
                onDismissRequest = actions.onDismissDialog,
            )
        }

        is CodeEditDialog.SwitchRule -> SwitchRuleDialog(state = state, actions = actions)

        null -> Unit
    }
}

/**
 * 搜索 / 替换面板。
 *
 * 两个输入框把 [TextFieldState] 登记进 [ComposeEditTarget]：键盘工具栏的自定义按键、
 * 撤销、重做要落在「当前持焦的框」上，否则会插进底下的代码编辑器。焦点请求单独走
 * `FocusRequester`（输入框的 modifier 落在外层 Box，够不到内部 BasicTextField）。
 */
@Composable
private fun CodeSearchPanel(
    state: CodeEditUiState,
    actions: CodeEditActions,
    editTarget: ComposeEditTarget<CodeEditInputField>,
) {

    val findFocus = remember { FocusRequester() }
    val replaceFocus = remember { FocusRequester() }
    val findState = remember { TextFieldState(state.findText) }
    val replaceState = remember { TextFieldState(state.replaceText) }

    LaunchedEffect(editTarget, findState) {
        editTarget.watch(CodeEditInputField.Find, findState)
    }
    LaunchedEffect(editTarget, replaceState) {
        editTarget.watch(CodeEditInputField.Replace, replaceState)
    }
    LaunchedEffect(state.searchVisible, state.replaceExpanded) {
        if (!state.searchVisible) return@LaunchedEffect
        if (state.replaceExpanded) {
            replaceFocus.requestFocus()
        } else {
            findFocus.requestFocus()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.search_result),
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = LocalAppFonts.current.body,
                ),
            )
            Spacer(modifier = Modifier.width(AppSpacing.sm))
            Text(
                text = state.searchResult,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontFamily = LocalAppFonts.current.mono,
                ),
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = stringResource(R.string.regex),
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = LocalAppFonts.current.body,
                ),
            )
            Spacer(modifier = Modifier.width(AppSpacing.xs))
            Switch(checked = state.isRegex, onCheckedChange = actions.onRegexChange)
        }
        Spacer(modifier = Modifier.height(AppSpacing.sm))

        // 两个框必须等宽：关闭键统一放在各自行末（与旧版 find / replace 两行一致），
        // 否则查找行没有尾部按钮，右边缘会比替换行多出 36dp
        SearchFieldRow(
            label = stringResource(R.string.find),
            placeholder = stringResource(R.string.find_hint),
            value = state.findText,
            onValueChange = actions.onFindChange,
            fieldState = findState,
            focusRequester = findFocus,
            onSearch = actions.onNext,
            onFocusChange = {
                editTarget.onFocusChanged(CodeEditInputField.Find, findState, it)
            },
            trailing = {
                IconButton(onClick = actions.onCloseSearch) {
                    Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.close))
                }
            },
        )

        if (state.replaceExpanded) {
            Spacer(modifier = Modifier.height(AppSpacing.sm))
            SearchFieldRow(
                label = stringResource(R.string.replace),
                placeholder = stringResource(R.string.replace_hint),
                value = state.replaceText,
                onValueChange = actions.onReplaceChange,
                fieldState = replaceState,
                focusRequester = replaceFocus,
                onFocusChange = {
                    editTarget.onFocusChanged(CodeEditInputField.Replace, replaceState, it)
                },
                trailing = {
                    IconButton(onClick = actions.onCloseReplace) {
                        Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.close))
                    }
                },
            )
        }

        Spacer(modifier = Modifier.height(AppSpacing.sm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        ) {
            SearchButton(
                text = stringResource(R.string.btn_previous),
                onClick = actions.onPrevious,
                modifier = Modifier.weight(1f),
            )
            SearchButton(
                text = stringResource(R.string.btn_next),
                onClick = actions.onNext,
                modifier = Modifier.weight(1f),
            )
            SearchButton(
                text = stringResource(R.string.replace),
                onClick = actions.onReplaceCurrent,
                modifier = Modifier.weight(1f),
            )
            SearchButton(
                text = stringResource(R.string.replace_all),
                enabled = state.replaceExpanded,
                onClick = actions.onReplaceAll,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * 搜索面板里的一行：标签 + 输入框 + 行末按钮。
 *
 * 两行共用同一结构，宽度自然对齐——[trailing] 尺寸一致（都是 36dp 的图标按钮），
 * 输入框就不会一行宽一行窄。[onSearch] 非空时把软键盘回车映射成「下一个」，
 * 正则写到一半按回车也只是跳到下一个命中项，不会误触发替换。
 */
@Composable
private fun SearchFieldRow(
    label: String,
    placeholder: String,
    value: String,
    onValueChange: (String) -> Unit,
    fieldState: TextFieldState,
    focusRequester: FocusRequester,
    onFocusChange: (Boolean) -> Unit,
    trailing: @Composable () -> Unit,
    onSearch: (() -> Unit)? = null,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = LocalAppFonts.current.body,
            ),
        )
        Spacer(modifier = Modifier.width(AppSpacing.sm))
        M3Input(
            value = value,
            onValueChange = onValueChange,
            state = fieldState,
            focusRequester = focusRequester,
            modifier = Modifier
                .weight(1f)
                .onFocusChanged { onFocusChange(it.hasFocus) },
            placeholder = placeholder,
            keyboardOptions = if (onSearch == null) {
                KeyboardOptions.Default
            } else {
                KeyboardOptions(imeAction = ImeAction.Search)
            },
            keyboardActions = if (onSearch == null) {
                KeyboardActions.Default
            } else {
                KeyboardActions(onSearch = { onSearch() })
            },
        )
        trailing()
    }
}

@Composable
private fun SearchButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    TextButton(onClick = onClick, modifier = modifier.height(32.dp), enabled = enabled) { Text(text = text) }
}

/**
 * 切换规则：板块 chip + 字段列表放在同一个弹窗里。
 *
 * 旧版是两级 `selector`（板块 → 字段），且「取消字段选择」会递归弹回板块列表；
 * Compose 版一个面板就能来回切，也不需要在 Activity 里维护 120 行硬编码中文字段表
 * （复用 [CodeFieldCatalog]，与编辑页表单的枚举同源）。
 */
@Composable
private fun SwitchRuleDialog(state: CodeEditUiState, actions: CodeEditActions) {
    val context = LocalContext.current

    val tabs = CodeFieldCatalog.tabs(state.sourceType)
    val fields = CodeFieldCatalog.fields(state.sourceType, state.switchTabKey)

    AlertDialog(
    onDismissRequest = actions.onDismissDialog,
    title = {
        Text(text = stringResource(R.string.switch_rule), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                ) {
                    for (tab in tabs) {
                        FilterChip(
                            selected = tab.key == state.switchTabKey,
                            onClick = { actions.onSwitchTab(tab.key) },
                            border = null,
                            label = { Text(text = tab.label(context), style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(AppSpacing.md))
                Text(
                    text = stringResource(R.string.select_field),
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = LocalAppFonts.current.body,
                    ),
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    // 普通 for 而不是 forEach：后者的 inline lambda 不是 composable，里面调
                    // @Composable 组件会编译不过
                    for (field in fields) {
                        ListItem(
                            headlineContent = {
                                Text(
                                    text = field.label(context),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            trailingContent = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Outlined.ChevronRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(AppIcons.sm),
                                    )
                                }
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable(
                                enabled = true,
                                onClick = { actions.onSwitchField(state.switchTabKey, field.key) },
                            ),
                        )
                    }
                }
    },
    confirmButton = {
        TextButton(onClick = actions.onDismissDialog) { Text(text = stringResource(R.string.cancel)) }
    },
)
}

@Preview(showBackground = true)
@Composable
private fun CodeEditScreenPreview() {
    LegadoTheme {
        val context = LocalContext.current
        val editor = remember { CodeEditor(context) }
        CodeEditScreen(
            state = CodeEditUiState(
                loaded = true,
                searchVisible = true,
                findText = "book",
                replaceExpanded = true,
                searchResult = "2/12",
                hasSourceJson = true,
                sourceType = CodeFieldCatalog.BOOK_SOURCE,
            ),
            actions = previewActions(),
            editor = editor,
            editTarget = remember { ComposeEditTarget<CodeEditInputField>() },
        )
    }
}

private fun previewActions() = CodeEditActions(
    onBack = {},
    onEditorReady = {},
    onSave = {},
    onDebug = {},
    onOpenSearch = {},
    onCloseSearch = {},
    onFindChange = {},
    onReplaceChange = {},
    onRegexChange = {},
    onPrevious = {},
    onNext = {},
    onReplaceCurrent = {},
    onReplaceAll = {},
    onToggleReplace = {},
    onCloseReplace = {},
    onChangeTheme = {},
    onGrammar = {},
    onGrammarSelected = {},
    onFormatCode = {},
    onSettings = {},
    onAutoWrapChange = {},
    onSwitchRule = {},
    onSwitchTab = {},
    onSwitchField = { _, _ -> },
    onSearchRule = {},
    onSourceContentQuery = {},
    onHelp = {},
    onHelpSelected = {},
    onLog = {},
    onExitConfirm = {},
    onDismissDialog = {},
)
