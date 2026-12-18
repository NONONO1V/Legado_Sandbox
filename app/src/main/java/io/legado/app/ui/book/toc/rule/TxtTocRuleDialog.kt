package io.legado.app.ui.book.toc.rule

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import io.legado.app.ui.theme.appRadius
import android.os.Bundle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.fragment.app.viewModels
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import androidx.compose.material3.ripple
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.TxtTocRule
import io.legado.app.lib.dialogs.alert
import io.legado.app.model.localBook.TextFile
import io.legado.app.ui.association.ImportTxtTocRuleDialog
import io.legado.app.ui.association.ImportUrlDialogHelper
import io.legado.app.ui.browser.WebViewActivity
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.qrcode.QrCodeResult
import io.legado.app.ui.shwidget.ConfirmDialog
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.utils.ACache
import io.legado.app.utils.isAbsUrl
import io.legado.app.utils.launch
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.showHelp
import io.legado.app.utils.splitNotBlank
import io.legado.app.utils.startActivity
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.foundation.background
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton

/** 弹窗尺寸，与旧版 `setLayout(0.9f, 0.8f)` 一致 */
private const val DialogWidthRatio = 0.9f
private const val DialogHeightRatio = 0.8f

/** 面板宽度上限 */
private val DialogMaxWidth = 560.dp

/**
 * 列表行模型：**所有字段都参与 equals**（普通 data class）。
 *
 * 不能直接拿 [TxtTocRule] 当行参数——它覆写了 `equals` **只比 id**，
 * 于是数据库重发的新列表跟当前列表逐元素"相等"，Compose 认为值没变 → 不重组
 * → 开关点了看不出变化。与同包 [TxtTocRuleRow] 同一条规矩，只是这里还需要
 * `rule` / `replacement`（确定时要拼出结果回传给调用方）和 `serialNumber`（拖拽重排要写回）。
 */
internal data class TxtTocRulePickRow(
    val id: Long,
    val name: String,
    val rule: String,
    val replacement: String?,
    val example: String?,
    val serialNumber: Int,
    val enable: Boolean,
)

private fun TxtTocRule.toPickRow() = TxtTocRulePickRow(
    id = id,
    name = name,
    rule = rule,
    replacement = replacement,
    example = example,
    serialNumber = serialNumber,
    enable = enable,
)

private fun TxtTocRulePickRow.toEntity() = TxtTocRule(
    id = id,
    name = name,
    rule = rule,
    replacement = replacement ?: "",
    example = example,
    serialNumber = serialNumber,
    enable = enable,
)

/**
 * txt 目录规则选择弹窗。
 *
 * UI 从零用 Compose 写（原来是一个 `BaseDialogFragment` + `dialog_toc_regex.xml` +
 * RecyclerView + ItemTouchHelper），**逻辑层完全复用**：数据仍是
 * `appDb.txtTocRuleDao.observeAll()`，增删改仍走 `TxtTocRuleViewModel`，
 * 编辑仍是 `TxtTocRuleEditDialog`，三种导入（本地 / 在线 / 扫码 / 默认）与帮助
 * 仍是原来的那一套，确定时仍按 `rule + TextFile.spaceChars + replacement` 拼串回调。
 *
 * 与 `TxtTocRuleScreen`（管理页）的差别：这里是**单选**（选一条规则回传给调用方），
 * 且底部是「取消 / 确定」而不是多选操作栏。
 */
class TxtTocRuleDialog() :
    BaseComposeDialogFragment(),
    TxtTocRuleEditDialog.Callback {

    constructor(tocRegex: String?) : this() {
        arguments = Bundle().apply {
            putString("tocRegex", tocRegex)
        }
    }

    private val importTocRuleKey = "tocRuleUrl"
    private val viewModel: TxtTocRuleViewModel by viewModels()

    private var rules by mutableStateOf(listOf<TxtTocRulePickRow>())
    private var selectedName by mutableStateOf<String?>(null)
    private var pendingDelete by mutableStateOf<TxtTocRulePickRow?>(null)
    private var durRegex: String? = null

    private val qrCodeResult = registerForActivityResult(QrCodeResult()) {
        it ?: return@registerForActivityResult
        showDialogFragment(ImportTxtTocRuleDialog(it))
    }
    private val importDoc = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            showDialogFragment(ImportTxtTocRuleDialog(uri.toString()))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        durRegex = arguments?.getString("tocRegex")
    }

    override fun onStart() {
        super.onStart()
        setupFragmentDialogWindow()
    }

    @Composable
    override fun ComposeDialogContent() {
        LaunchedEffect(Unit) {
            appDb.txtTocRuleDao.observeAll().catch {
                AppLog.put("TXT目录规则对话框获取数据失败\n${it.localizedMessage}", it)
            }.flowOn(IO).conflate().collect { list ->
                rules = list.map { it.toPickRow() }
                initSelectedName(list)
            }
        }

        TxtTocRuleDialogContent(
            rules = rules,
            selectedName = selectedName,
            onSelect = { selectedName = it.name },
            onEnabledChange = ::onEnabledChange,
            onEdit = { showDialogFragment(TxtTocRuleEditDialog(it.id)) },
            onDelete = { pendingDelete = it },
            onReorder = ::onReorder,
            onAdd = { showDialogFragment(TxtTocRuleEditDialog()) },
            onImportLocal = {
                importDoc.launch {
                    mode = HandleFileContract.FILE
                    allowExtensions = arrayOf("txt", "json")
                }
            },
            onImportOnline = ::showImportDialog,
            onImportQr = { qrCodeResult.launch() },
            onImportDefault = { viewModel.importDefault() },
            onHelp = { showHelp("txtTocRuleHelp") },
            onCancel = { dismissAllowingStateLoss() },
            onConfirm = ::confirm,
        )

        pendingDelete?.let { row ->
            ConfirmDialog(
                title = stringResource(R.string.draw),
                text = getString(R.string.sure_del) + "\n" + row.name,
                confirmText = stringResource(R.string.delete),
                onConfirm = {
                    viewModel.del(row.toEntity())
                    pendingDelete = null
                },
                onDismissRequest = { pendingDelete = null },
                destructive = true,
            )
        }
    }

    // ---------- 逻辑层：全部沿用旧版实现 ----------

    /**
     * 初次进入时按传入的 `tocRegex` 反查选中项。
     * 旧版是拿 `rule + TextFile.spaceChars + replacement` 逐条比对，找不到就把
     * selectedName 置成空串（表示"明确没选中"，避免每帧再查一遍）。
     */
    private fun initSelectedName(list: List<TxtTocRule>) {
        if (selectedName == null && durRegex != null) {
            list.forEach {
                if (durRegex == it.rule + TextFile.spaceChars + it.replacement) {
                    selectedName = it.name
                    return@forEach
                }
            }
            if (selectedName == null) {
                selectedName = ""
            }
        }
    }

    private fun onEnabledChange(row: TxtTocRulePickRow, enabled: Boolean) {
        // UI 侧实体一律 copy 再 update：直接改字段的话 Room 重发 equals 相等的对象 → 不重组
        viewModel.update(row.copy(enable = enabled).toEntity())
    }

    private fun onReorder(ordered: List<TxtTocRulePickRow>) {
        val entities = ordered.mapIndexed { index, row ->
            row.copy(serialNumber = index + 1).toEntity()
        }.toTypedArray()
        viewModel.update(*entities)
    }

    private fun confirm() {
        val name = selectedName ?: return
        rules.find { it.name == name }?.let { row ->
            val callBack = activity as? CallBack
            callBack?.onTocRegexDialogResult(row.rule + TextFile.spaceChars + row.replacement)
        }
        dismissAllowingStateLoss()
    }

    override fun saveTxtTocRule(txtTocRule: TxtTocRule) {
        viewModel.save(txtTocRule)
    }

    /**
     * 在线导入输入框。
     *
     * 这里是**故意保留**的 View 对话框：`ImportUrlDialogHelper` 是通用组件（多处复用），
     * 它的 binding 与历史输入缓存逻辑都绑在 View 上；本弹窗自己的 UI 已经是 Compose，
     * 这个子对话框沿用旧实现即可，改动面更小、行为更稳。
     */
    private fun showImportDialog() {
        val aCache = ACache.get(cacheDir = false)
        val defaultUrl = "https://gitee.com/fisher52/YueDuJson/raw/master/myTxtChapterRule.json"
        val cacheUrls: MutableList<String> = aCache
            .getAsString(importTocRuleKey)
            ?.splitNotBlank(",")
            ?.toMutableList()
            ?: mutableListOf()
        if (!cacheUrls.contains(defaultUrl)) {
            cacheUrls.add(0, defaultUrl)
        }
        requireContext().alert(titleResource = R.string.import_on_line) {
            val alertBinding = ImportUrlDialogHelper.createBinding(
                layoutInflater = layoutInflater,
                context = requireContext(),
                lifecycleOwner = viewLifecycleOwner,
                cacheUrls = cacheUrls,
                onUrlsChanged = {
                    aCache.put(importTocRuleKey, it.joinToString(","))
                },
                openBrowser = { url ->
                    startActivity<WebViewActivity> {
                        putExtra("url", url)
                    }
                },
            )
            customView { alertBinding.root }
            okButton {
                val text = alertBinding.editView.text?.toString()?.trim()
                text?.let {
                    if (it.isAbsUrl() && !cacheUrls.contains(it)) {
                        cacheUrls.add(0, it)
                        aCache.put(importTocRuleKey, cacheUrls.joinToString(","))
                    }
                    showDialogFragment(ImportTxtTocRuleDialog(it))
                }
            }
            cancelButton()
        }
    }

    interface CallBack {
        fun onTocRegexDialogResult(tocRegex: String) {}
    }
}

/**
 * 选择弹窗的内容：标题行（含添加与溢出菜单）+ 可拖拽的规则列表 + 取消/确定。
 *
 * 拖拽照 `TxtTocRuleScreen` 的口径：本地持一份顺序副本，松手后若顺序真变了就整体重排
 * 一次 `serialNumber` 交给宿主写库（`onReorder`），而不是每帧都写。
 */
@Composable
internal fun TxtTocRuleDialogContent(
    rules: List<TxtTocRulePickRow>,
    selectedName: String?,
    onSelect: (TxtTocRulePickRow) -> Unit,
    onEnabledChange: (TxtTocRulePickRow, Boolean) -> Unit,
    onEdit: (TxtTocRulePickRow) -> Unit,
    onDelete: (TxtTocRulePickRow) -> Unit,
    onReorder: (List<TxtTocRulePickRow>) -> Unit,
    onAdd: () -> Unit,
    onImportLocal: () -> Unit,
    onImportOnline: () -> Unit,
    onImportQr: () -> Unit,
    onImportDefault: () -> Unit,
    onHelp: () -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    FragmentDialogSurface(
        onDismiss = onCancel,
        widthFraction = DialogWidthRatio,
        heightFraction = DialogHeightRatio,
        maxWidth = DialogMaxWidth,
        title = stringResource(R.string.txt_toc_rule),
        titleActions = {
            TitleActions(
                onAdd = onAdd,
                onImportLocal = onImportLocal,
                onImportOnline = onImportOnline,
                onImportQr = onImportQr,
                onImportDefault = onImportDefault,
                onHelp = onHelp,
            )
        },
    ) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (rules.isEmpty()) {
                run {
                    val emptyModifier: Modifier = Modifier.fillMaxSize()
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
                RuleList(
                    rules = rules,
                    selectedName = selectedName,
                    onSelect = onSelect,
                    onEnabledChange = onEnabledChange,
                    onEdit = onEdit,
                    onDelete = onDelete,
                    onReorder = onReorder,
                )
            }
        }
        Spacer(modifier = Modifier.height(AppSpacing.md))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
                        TextButton(onClick = onCancel) {
                Text(text = stringResource(R.string.cancel))
            }
            Spacer(modifier = Modifier.width(AppSpacing.sm))
            Button(onClick = onConfirm) {
                Text(text = stringResource(R.string.confirm))
            }
        }
    }
}

/** 标题行右侧操作：添加 + 溢出菜单（导入本地 / 在线 / 扫码 / 默认 / 帮助） */
@Composable
private fun RowScope.TitleActions(
    onAdd: () -> Unit,
    onImportLocal: () -> Unit,
    onImportOnline: () -> Unit,
    onImportQr: () -> Unit,
    onImportDefault: () -> Unit,
    onHelp: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    IconButton(onClick = onAdd) {
        Icon(imageVector = Icons.Outlined.Add, contentDescription = stringResource(R.string.add))
    }
    Box {
        IconButton(onClick = { menuExpanded = true }) {
            Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more))
        }
        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
            // 先 dismiss 再回调，否则二级子菜单弹不出来（项目既有规矩）
            DropdownMenuItem(text = { Text(text = stringResource(R.string.import_local)) }, onClick = {
                menuExpanded = false
                onImportLocal()
            })
            DropdownMenuItem(text = { Text(text = stringResource(R.string.import_on_line)) }, onClick = {
                menuExpanded = false
                onImportOnline()
            })
            DropdownMenuItem(text = { Text(text = stringResource(R.string.import_by_qr_code)) }, onClick = {
                menuExpanded = false
                onImportQr()
            })
            DropdownMenuItem(text = { Text(text = stringResource(R.string.import_default_rule)) }, onClick = {
                menuExpanded = false
                onImportDefault()
            })
            DropdownMenuItem(text = { Text(text = stringResource(R.string.help)) }, onClick = {
                menuExpanded = false
                onHelp()
            })
        }
    }
}

/** 规则列表：可长按拖拽排序，单选当前规则 */
@Composable
private fun RuleList(
    rules: List<TxtTocRulePickRow>,
    selectedName: String?,
    onSelect: (TxtTocRulePickRow) -> Unit,
    onEnabledChange: (TxtTocRulePickRow, Boolean) -> Unit,
    onEdit: (TxtTocRulePickRow) -> Unit,
    onDelete: (TxtTocRulePickRow) -> Unit,
    onReorder: (List<TxtTocRulePickRow>) -> Unit,
) {
    var localRules by remember(rules) { mutableStateOf(rules) }
    val lazyListState = rememberLazyListState()
    val reorderableState = rememberReorderableLazyListState(lazyListState) { from, to ->
        localRules = localRules.toMutableList().apply {
            if (isEmpty()) return@apply
            val fromIndex = from.index.coerceIn(0, lastIndex)
            val toIndex = to.index.coerceIn(0, lastIndex)
            if (fromIndex in indices && toIndex in indices) {
                add(toIndex, removeAt(fromIndex))
            }
        }
    }
    LaunchedEffect(reorderableState.isAnyItemDragging) {
        if (!reorderableState.isAnyItemDragging &&
            localRules.map { it.id } != rules.map { it.id }
        ) {
            onReorder(localRules)
        }
    }

    LazyColumn(
        state = lazyListState,
        modifier = Modifier.fillMaxSize(),
    ) {
        items(localRules, key = { it.id }) { rule ->
            ReorderableItem(reorderableState, key = rule.id) { isDragging ->
                TxtTocRulePickItem(
                    rule = rule,
                    selected = rule.name == selectedName,
                    onSelect = { onSelect(rule) },
                    onEnabledChange = { onEnabledChange(rule, it) },
                    onEdit = { onEdit(rule) },
                    onDelete = { onDelete(rule) },
                    dragModifier = Modifier
                        .zIndex(if (isDragging) 1f else 0f)
                        .longPressDraggableHandle(),
                )
            }
        }
    }
}

/**
 * 一条规则：拖拽手柄 + 单选标记 + 名称/示例 + 启用开关 + 编辑 + 删除。
 *
 * 单选标记：选中是实心对勾圆，未选中是空心圆（lucide 的 CircleCheck / Circle）。
 */
@Composable
private fun TxtTocRulePickItem(
    rule: TxtTocRulePickRow,
    selected: Boolean,
    onSelect: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    dragModifier: Modifier,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs)
        .clip(MaterialTheme.shapes.small)
        .background(MaterialTheme.colorScheme.surfaceContainerLow)
        .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = Icons.Outlined.DragIndicator, contentDescription = null, modifier = dragModifier.size(AppIcons.sm), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.width(AppSpacing.sm))
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(appRadius()))
                .clickable(
                    interactionSource = null,
                    indication = ripple(color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface),
                    onClick = onSelect,
                )
                .padding(vertical = AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(imageVector = if (selected) Icons.Outlined.CheckCircle else Icons.Outlined.Circle, contentDescription = null, modifier = Modifier.size(AppIcons.sm), tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.width(AppSpacing.sm))
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = rule.name,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontFamily = LocalAppFonts.current.body,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!rule.example.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(AppSpacing.xs))
                    Text(
                        text = rule.example,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = LocalAppFonts.current.body,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Switch(checked = rule.enable, onCheckedChange = onEnabledChange)
        // 图标按钮是 36dp 盒子自带 6dp 内边距，紧挨开关会显得比两个按钮之间更挤
        Spacer(modifier = Modifier.width(AppSpacing.sm))
        IconButton(onClick = onEdit) {
            Icon(imageVector = Icons.Outlined.Edit, contentDescription = stringResource(R.string.edit))
        }
        IconButton(onClick = onDelete) {
            Icon(imageVector = Icons.Outlined.Delete, contentDescription = stringResource(R.string.delete))
        }
    }
}
