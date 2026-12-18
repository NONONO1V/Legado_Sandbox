package io.legado.app.ui.book.source.edit

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Scaffold
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import io.legado.app.ui.theme.appRadius
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.widget.components.M3Input
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import io.legado.app.ui.widget.components.M3Select
import androidx.compose.material3.ripple
import io.legado.app.ui.shwidget.legadoJsSyntaxPatterns
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.theme.pageTopBarColors
import io.legado.app.ui.widget.components.FieldNavBar
import io.legado.app.ui.widget.components.navigationBarBottomInset
import io.legado.app.ui.widget.keyboard.ComposeEditTarget
import io.legado.app.utils.hideSoftInput
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.RadioButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Save

/**
 * 超长字段在列表里只渲染有界预览，全文靠全屏编辑查看。
 *
 * 超过阈值的字段**不进输入框**：`BasicTextField` 要给整段文本构建一个
 * `MultiParagraph`，文本一长，每次按键都要重排全文，是编辑页卡顿的主因。
 * `maxHeightInLines` 只限高，不减参与排版的文本量。
 * 曾经有个「源编辑长代码截断」开关，默认关闭且没有设置页入口，等于没生效，已随本次改造删除。
 */
private const val PREVIEW_MAX_CHARS = 1000
private const val PREVIEW_MAX_LINES = 10

/**
 * 书源编辑页的动作集合。
 *
 * 页面动作有 28 个，逐个平铺会让 [BookSourceEditScreen] 的形参表长到没法读
 * （`migration-review` §14.1 要求 Screen 形参 ≤ 5），收成一个数据类。
 */
data class BookEditActions(
    val onBack: () -> Unit,
    val onSave: () -> Unit,
    val onDebug: () -> Unit,
    val onLogin: () -> Unit,
    val onSearch: () -> Unit,
    val onUsedApi: () -> Unit,
    val onFullEdit: () -> Unit,
    val onEditJson: () -> Unit,
    val onAutoCompleteChange: (Boolean) -> Unit,
    val onCopySource: () -> Unit,
    val onPasteSource: () -> Unit,
    val onSetSourceVariable: () -> Unit,
    val onClearCookie: () -> Unit,
    val onQrImport: () -> Unit,
    val onShareStr: () -> Unit,
    val onShareQr: () -> Unit,
    val onLog: () -> Unit,
    val onSourceInfo: () -> Unit,
    val onHelp: () -> Unit,
    val onFieldChange: (BookEditField, String) -> Unit,
    val onFlagChange: (BookEditFlag, Boolean) -> Unit,
    val onTypeIndexChange: (Int) -> Unit,
    val onTabSelected: (Int) -> Unit,
    val onOpenFullEdit: (BookEditField) -> Unit,
    val onExitConfirm: () -> Unit,
    val onDismissDialog: () -> Unit,
    val onOverwriteConfirm: () -> Unit,
    val onLocateConsumed: () -> Unit,
)

/**
 * 书源编辑页。
 *
 * 旧布局是「TitleBar + 两行横向滚动的复选框/下拉 + TabLayout + RecyclerView」，
 * 1250 行 Activity 里约 400 行是 Adapter 的机械代码（按长度差发三种 notify、
 * 双层 post 定位、itemAnimator 置 null、预览态禁用）。Compose 版这些整体消失：
 * Tab 只换 [LazyColumn] 的数据，`key` 用枚举名保证复用正确。
 *
 * 三个必须一起处理的点：
 * 1. **66 个输入框的 `TextFieldState` 跨 Tab 存活**：在 Screen 顶层按 `state.loaded`
 *    建一份全量 map（不是每个 item 里 `remember`），否则切 Tab 时组合销毁会重建 state，
 *    撤销历史与光标全丢。文本真源仍是 [BookSourceEditUiState.values]。
 * 2. **超长字段不进输入框**：>1000 字符一律只渲染截断预览，点整行开全屏编辑。
 *    这条是硬约束不是可选项：Compose 的 `BasicTextField` 对全文（不是可视部分）做
 *    `TextLayoutResult` 排版，且语法高亮走 `OutputTransformation` 每次按键全量跑正则，
 *    jsLib 这类十万字符级的字段直接进输入框会让主线程掉帧。全文始终留在 `values`
 *    与 `TextFieldState` 里，预览只取前 1000 字符。
 * 3. **声明式弹窗**：退出确认与覆盖警告走 `uiState.dialog`，Activity 不再弹 View 对话框。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookSourceEditScreen(
    state: BookSourceEditUiState,
    actions: BookEditActions,
    editTarget: ComposeEditTarget<BookEditField>,
    modifier: Modifier = Modifier,
) {
    // 顶栏前景跟随主题「主要文字」色（pageTopBarColors 口径），原生 TopAppBar
    // 比原生顶栏高（64dp）、无常驻分隔线、标题走 titleLarge——观感对齐 M3 Small。
    val topBarColors = pageTopBarColors()
    var menuExpanded by remember { mutableStateOf(false) }
    var typeExpanded by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val bookTypes = stringArrayResource(R.array.book_type)
    // stringResource 是 @Composable，不能放进 List.map 那种非 composable 的 inline lambda
    val tabLabels = listOf(
        stringResource(R.string.source_tab_base),
        stringResource(R.string.source_tab_search),
        stringResource(R.string.source_tab_find),
        stringResource(R.string.source_tab_info),
        stringResource(R.string.source_tab_toc),
        stringResource(R.string.source_tab_content),
    )

    // 全量 state：Tab 切换不重建，撤销历史连续；loaded 翻转时按加载结果重建初值
    val fieldStates = remember(state.loaded) {
        BookEditField.entries.associateWith { field ->
            TextFieldState(state.values[field].orEmpty())
        }
    }
    LaunchedEffect(editTarget, fieldStates, state.loaded) {
        // 加载前不挂历史：否则空串会成为基线，加载后第一次撤销会把字段清空
        if (!state.loaded) return@LaunchedEffect
        coroutineScope {
            fieldStates.forEach { (field, textState) ->
                launch { editTarget.watch(field, textState) }
            }
        }
    }

    val currentFields = remember(state.tabIndex) {
        BookEditField.entries.filter { it.tab.ordinal == state.tabIndex }
    }
    // 定位条的胶囊文案：labelRes 为 0 的字段（jsLib）取字面量
    val navLabels = ArrayList<String>(currentFields.size)
    for (field in currentFields) {
        navLabels += if (field.labelRes != 0) stringResource(field.labelRes) else field.literalLabel
    }
    // 高亮取首个可见项的下标：滚列表时导航条跟着走，点胶囊滚动时也自然同步
    val navIndex by remember(currentFields) {
        derivedStateOf {
            listState.firstVisibleItemIndex.coerceIn(0, (currentFields.size - 1).coerceAtLeast(0))
        }
    }
    val navScope = rememberCoroutineScope()
    val rootView = LocalView.current
    // 焦点框被滚出视口后即被回收，Compose 不保证派发失焦回调：活动项仍指向已离场的框，
    // 键盘浮在上面，工具栏插字全写进看不见的 state。判据取「活动项下标是否落在可见区间」，
    // 不猜屏幕坐标；清焦后键盘收起，用户再点哪个框就是编辑哪个框。
    LaunchedEffect(listState, currentFields, editTarget) {
        // 显式声明 Boolean?：null 表示「没有活动项 / 布局还没出来」，不该当成滚出视口处理
        snapshotFlow<Boolean?> {
            val field = editTarget.activeKey
            val index = if (field == null) -1 else currentFields.indexOf(field)
            if (index < 0) {
                null
            } else {
                val visible = listState.layoutInfo.visibleItemsInfo
                if (visible.isEmpty()) null
                else index in visible.first().index..visible.last().index
            }
        }.collect { visible ->
            if (visible == false) {
                editTarget.clearFocus()
                rootView.hideSoftInput()
            }
        }
    }
    val locate = state.locate
    // 切页签回到顶部：LazyListState 是六个页签共用的，不重置会继承上一个页签的滚动位置，
    // 定位条也会莫名其妙地高亮到第 N 个字段。有定位请求时交给下面那个 effect 处理，别抢。
    LaunchedEffect(state.tabIndex, state.loaded) {
        if (state.loaded && state.locate == null) listState.scrollToItem(0)
    }
    LaunchedEffect(locate?.tick) {
        if (locate != null) {
            val index = currentFields.indexOf(locate.field)
            if (index >= 0) listState.animateScrollToItem(index)
            // 切 Tab 与滚动都在同一帧之后生效；消费掉请求，避免同一 tick 反复定位
            actions.onLocateConsumed()
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.edit_book_source),
                        maxLines = 1,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    IconButton(onClick = actions.onFullEdit) {
                        Icon(imageVector = Icons.Outlined.Code, contentDescription = stringResource(R.string.edit_content))
                    }
                    IconButton(onClick = actions.onDebug) {
                        Icon(imageVector = Icons.Outlined.BugReport, contentDescription = stringResource(R.string.debug_source))
                    }
                    IconButton(onClick = actions.onSave) {
                        Icon(imageVector = Icons.Outlined.Save, contentDescription = stringResource(R.string.action_save))
                    }
                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more))
                        }
                        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                            // 普通菜单项不会自己关菜单（只有 Checkbox/Radio 项会），统一手动关
                            if (state.hasLoginUrl) {
                                DropdownMenuItem(onClick = {
                                        menuExpanded = false
                                        actions.onLogin()
                                    }, text = { Text(text = stringResource(R.string.login)) })
                            }
                            DropdownMenuItem(onClick = {
                                    menuExpanded = false
                                    actions.onSearch()
                                }, text = { Text(text = stringResource(R.string.search)) })
                            DropdownMenuItem(onClick = {
                                    menuExpanded = false
                                    actions.onUsedApi()
                                }, text = { Text(text = stringResource(R.string.source_used_api)) })
                            DropdownMenuItem(onClick = {
                                    menuExpanded = false
                                    actions.onEditJson()
                                }, text = { Text(text = stringResource(R.string.edit_json)) })
                            DropdownMenuItem(text = { Text(stringResource(R.string.auto_complete)) }, leadingIcon = { Checkbox(checked = state.autoComplete, onCheckedChange = null) }, onClick = { actions.onAutoCompleteChange(!state.autoComplete) })
                            HorizontalDivider()
                            DropdownMenuItem(onClick = {
                                    menuExpanded = false
                                    actions.onCopySource()
                                }, text = { Text(text = stringResource(R.string.copy_source)) })
                            DropdownMenuItem(onClick = {
                                    menuExpanded = false
                                    actions.onPasteSource()
                                }, text = { Text(text = stringResource(R.string.paste_source)) })
                            DropdownMenuItem(onClick = {
                                    menuExpanded = false
                                    actions.onSetSourceVariable()
                                }, text = { Text(text = stringResource(R.string.set_source_variable)) })
                            HorizontalDivider()
                            DropdownMenuItem(onClick = {
                                    menuExpanded = false
                                    actions.onQrImport()
                                }, text = { Text(text = stringResource(R.string.import_by_qr_code)) })
                            DropdownMenuItem(onClick = {
                                    menuExpanded = false
                                    actions.onShareQr()
                                }, text = { Text(text = stringResource(R.string.qr_share)) })
                            DropdownMenuItem(onClick = {
                                    menuExpanded = false
                                    actions.onShareStr()
                                }, text = { Text(text = stringResource(R.string.str_share)) })
                            DropdownMenuItem(onClick = {
                                    menuExpanded = false
                                    actions.onClearCookie()
                                }, text = { Text(text = stringResource(R.string.cookie)) })
                            HorizontalDivider()
                            DropdownMenuItem(onClick = {
                                    menuExpanded = false
                                    actions.onLog()
                                }, text = { Text(text = stringResource(R.string.log)) })
                            DropdownMenuItem(onClick = {
                                    menuExpanded = false
                                    actions.onSourceInfo()
                                }, text = { Text(text = stringResource(R.string.source_info)) })
                            DropdownMenuItem(onClick = {
                                    menuExpanded = false
                                    actions.onHelp()
                                }, text = { Text(text = stringResource(R.string.help)) })
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = topBarColors.containerColor,
                    titleContentColor = topBarColors.contentColor,
                    navigationIconContentColor = topBarColors.contentColor,
                    actionIconContentColor = topBarColors.contentColor,
                ),
            )
        },
    ) { paddingValues ->
        if (!state.loaded) {
            Box(modifier = Modifier.fillMaxSize().padding(paddingValues), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(modifier = Modifier.size(36.dp))
            }
        } else {
            Column(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
                // 书源属性卡：开关 + 类型收进同一张卡，左右边距与下方 Tabs 对齐。
                // 旧版是三行各自横滚、开关硬编码两行，窄屏换行错位、类型下拉孤悬留白。
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
                    // M3 Filled Card：surfaceContainer 填充、无描边，靠色阶与页面分层
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    // M3 1.4 Card 无 contentPadding，内边距由本 Column 自控
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    ) {
                        // 6 个开关 + 类型同处一个 FlowRow：宽屏时一行放下，窄屏按宽度自然换行
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.lg),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        ) {
                            CheckRow(
                                text = stringResource(R.string.is_enable),
                                checked = state.enabled,
                                onCheckedChange = {
                                    actions.onFlagChange(BookEditFlag.Enabled, it)
                                },
                            )
                            CheckRow(
                                text = stringResource(R.string.discovery),
                                checked = state.enabledExplore,
                                onCheckedChange = {
                                    actions.onFlagChange(BookEditFlag.EnabledExplore, it)
                                },
                            )
                            CheckRow(
                                text = stringResource(R.string.auto_save_cookie),
                                checked = state.enabledCookieJar,
                                onCheckedChange = {
                                    actions.onFlagChange(BookEditFlag.EnabledCookieJar, it)
                                },
                            )
                            CheckRow(
                                text = stringResource(R.string.is_event_listener),
                                checked = state.eventListener,
                                onCheckedChange = {
                                    actions.onFlagChange(BookEditFlag.EventListener, it)
                                },
                            )
                            CheckRow(
                                text = stringResource(R.string.custom_button),
                                checked = state.customButton,
                                onCheckedChange = {
                                    actions.onFlagChange(BookEditFlag.CustomButton, it)
                                },
                            )
                            CheckRow(
                                text = stringResource(R.string.next_page_lazy_load),
                                checked = state.nextPageLazyLoad,
                                onCheckedChange = {
                                    actions.onFlagChange(BookEditFlag.NextPageLazyLoad, it)
                                },
                            )
                            // 类型：紧跟下一页懒加载，标签与下拉同处一行。
                            // FlowRow 主轴测量无上限、M3Select 内部 TextField 又用 fillMaxWidth，
                            // 故给固定宽度保证可测量；窄屏放不下时由 FlowRow 自然换行。
                            Row(
                                modifier = Modifier.width(200.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                            ) {
                                Text(
                                    text = stringResource(R.string.book_type),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                // 沿用旧布局的 @array/book_type，0..4 直接对应下标
                                M3Select(
                                    value = bookTypes.getOrElse(state.typeIndex) { bookTypes[0] },
                                    expanded = typeExpanded,
                                    onExpandedChange = { typeExpanded = it },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    // 用普通 for 而不是 forEachIndexed：后者的 inline lambda 不是
                                    // composable，里面调 @Composable 组件会编译不过
                                    for (index in bookTypes.indices) {
                                        DropdownMenuItem(text = { Text(bookTypes[index]) }, leadingIcon = { RadioButton(selected = index == state.typeIndex, onClick = {}) }, onClick = { actions.onTypeIndexChange(index) })
                                    }
                                }
                            }
                        }
                    }
                }

                PrimaryScrollableTabRow(selectedTabIndex = state.tabIndex) {
                    tabLabels.forEachIndexed { index, label ->
                        Tab(
                            selected = index == state.tabIndex,
                            onClick = {
                                // 输入框从组合里移除时不保证派发失焦，显式清一次，
                                // 否则工具栏会把插字写进已经离场的 state
                                editTarget.clearFocus()
                                actions.onTabSelected(index)
                            },
                            text = { Text(label) },
                        )
                    }
                }

                // 规则字段快速定位条：一页十几个多行规则框，逐格翻找成本高
                FieldNavBar(
                    labels = navLabels,
                    selectedIndex = navIndex,
                    onSelect = { index ->
                        // 近处平滑、远处瞬时落位：跨越多屏时平滑滚动要逐字段刷过，
                        // 锚点导航应当立刻到位
                        val near = abs(index - listState.firstVisibleItemIndex) <= 3
                        navScope.launch {
                            if (near) {
                                listState.animateScrollToItem(index)
                            } else {
                                listState.scrollToItem(index)
                            }
                        }
                    },
                )

                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = AppSpacing.lg,
                        top = AppSpacing.md,
                        end = AppSpacing.lg,
                        bottom = AppSpacing.lg + navigationBarBottomInset,
                    ),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
                ) {
                    items(currentFields, key = { it.name }) { field ->
                        val value = state.values[field].orEmpty()
                        val label = if (field.labelRes != 0) {
                            stringResource(field.labelRes)
                        } else {
                            field.literalLabel
                        }
                        if (value.length > PREVIEW_MAX_CHARS) {
                            PreviewField(
                                label = label,
                                value = value,
                                onClick = { actions.onOpenFullEdit(field) },
                            )
                        } else {
                            EditField(
                                editTarget = editTarget,
                                field = field,
                                value = value,
                                textState = fieldStates.getValue(field),
                                onValueChange = actions.onFieldChange,
                                maxLines = editMaxLines(),
                            )
                        }
                    }
                }
            }
        }
    }

    when (val dialog = state.dialog) {
        is BookEditDialog.ExitConfirm -> AlertDialog(
    onDismissRequest = actions.onDismissDialog,
    title = {
        Text(text = stringResource(R.string.exit), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {

                    Text(
                        text = stringResource(R.string.exit_no_save),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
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

        is BookEditDialog.OverwriteConfirm -> {
            val base = stringResource(
                R.string.source_url_duplicate_cover_msg,
                dialog.name,
            )
            val hint = if (dialog.irrecoverable) {
                "\n\n" + stringResource(R.string.overwrite_irrecoverable_hint)
            } else {
                ""
            }
            AlertDialog(
    onDismissRequest = actions.onDismissDialog,
    title = {
        Text(text = stringResource(R.string.source_url_duplicate_title), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {

                        Text(
                            text = base + hint,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
    },
    dismissButton = {
        TextButton(onClick = actions.onDismissDialog) {
                Text(text = stringResource(R.string.cancel))
            }
    },
    confirmButton = {
        Button(
                onClick = actions.onOverwriteConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) {
                Text(text = stringResource(R.string.overwrite))
            }
    },
)
        }

        null -> Unit
    }
}

/**
 * 多行输入框的行数上限。
 *
 * 设为最大值（>=999，即「不限行数」）时按设置原样展开、由列表整页滚动：曾在此把
 * 「不限行数」夹取成 30 行，结果是设置看起来没生效、超 30 行的字段还在框内自己滑动，
 * 与整页滚动打架。超大文本的排版成本由 [PREVIEW_MAX_CHARS] 的只读预览兜底，
 * 那才是这类字段的正解。
 */
private fun editMaxLines(): Int = AppConfig.sourceEditMaxLine.coerceAtLeast(1)

/** 一个带标签的多行输入框；[textState] 由 Screen 顶层统一持有，跨 Tab 不丢。 */
@Composable
private fun EditField(
    editTarget: ComposeEditTarget<BookEditField>,
    field: BookEditField,
    value: String,
    textState: TextFieldState,
    onValueChange: (BookEditField, String) -> Unit,
    maxLines: Int,
) {
    val label = if (field.labelRes != 0) stringResource(field.labelRes) else field.literalLabel
    // 旧版每个规则框都挂了 addLegadoPattern + addJsonPattern + addJsPattern，
    // 迁移时换成普通输入框把颜色丢了；沿用同一份规则表补回高亮
    val syntaxPatterns = remember { legadoJsSyntaxPatterns() }
    M3Input(
        value = value,
        onValueChange = { onValueChange(field, it) },
        state = textState,
        singleLine = false,
        maxLines = maxLines,
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { editTarget.onFocusChanged(field, textState, it.hasFocus) },
        syntaxPatterns = syntaxPatterns,
        label = { Text(text = label) },
    )
}

/**
 * 超长字段的只读预览。
 *
 * 不渲染输入框是刻意的：全文一旦进输入框就要整篇排版，旧版正是靠禁用 +
 * `safeTake(1000)` 把成本压成常量。全文仍留在 `values` 与 `TextFieldState` 里，
 * 点整行进全屏编辑，保存后回写走 `ComposeEditTarget.setText`。
 */
@Composable
private fun PreviewField(label: String, value: String, onClick: () -> Unit) {

    Column(modifier = Modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium,
            ),
        )
        Spacer(modifier = Modifier.height(AppSpacing.xs))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(appRadius()))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable(
                    interactionSource = null,
                    indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                    onClick = onClick,
                )
                .padding(AppSpacing.md),
        ) {
            Text(
                text = value.take(PREVIEW_MAX_CHARS),
                maxLines = PREVIEW_MAX_LINES,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Spacer(modifier = Modifier.height(AppSpacing.xs))
        Text(
            text = stringResource(R.string.source_edit_preview_truncated, value.length),
            style = MaterialTheme.typography.bodySmall.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
        )
    }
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
        modifier = modifier.clickable { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Spacer(modifier = Modifier.width(AppSpacing.sm))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun BookSourceEditScreenPreview() {
    LegadoTheme {
        BookSourceEditScreen(
            state = BookSourceEditUiState(
                loaded = true,
                values = mapOf(
                    BookEditField.BaseSourceName to "示例书源",
                    BookEditField.BaseSourceUrl to "https://example.com",
                ),
            ),
            actions = previewActions(),
            editTarget = remember { ComposeEditTarget<BookEditField>() },
        )
    }
}

private fun previewActions() = BookEditActions(
    onBack = {},
    onSave = {},
    onDebug = {},
    onLogin = {},
    onSearch = {},
    onUsedApi = {},
    onFullEdit = {},
    onEditJson = {},
    onAutoCompleteChange = {},
    onCopySource = {},
    onPasteSource = {},
    onSetSourceVariable = {},
    onClearCookie = {},
    onQrImport = {},
    onShareStr = {},
    onShareQr = {},
    onLog = {},
    onSourceInfo = {},
    onHelp = {},
    onFieldChange = { _, _ -> },
    onFlagChange = { _, _ -> },
    onTypeIndexChange = {},
    onTabSelected = {},
    onOpenFullEdit = {},
    onExitConfirm = {},
    onDismissDialog = {},
    onOverwriteConfirm = {},
    onLocateConsumed = {},
)
