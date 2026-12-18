@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.help
import androidx.compose.material3.ExperimentalMaterial3Api

import android.content.Context
import android.os.Bundle
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.help.CacheManager
import io.legado.app.help.CustomHelpDocManager
import io.legado.app.help.HelpDocGroup
import io.legado.app.help.HelpDocManager
import io.legado.app.ui.code.CodeEditActivity
import io.legado.app.ui.widget.components.M3Select
import io.legado.app.ui.shwidget.Markdown
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.widget.dialog.CustomHelpDocManageDialog
import io.legado.app.ui.widget.dialog.HelpSearchDialog
import io.legado.app.utils.setLayout
import io.legado.app.utils.startActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.RadioButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.TopAppBar

/**
 * 帮助文档弹窗（Compose 版）。
 *
 * 标题栏、菜单与文档选择器全部是 Compose 组件，正文交给 [Markdown]
 * （Compose 原生渲染，表格 / 图片 / 代码块保真）。
 *
 * 文档分两档：在选择器目录里的可以切换分组 / 文档并搜索（[HelpSearchDialog] 回传结果）；
 * 目录外的（隐私政策 / LICENSE / webDavBookHelp / 主菜单 appHelp 等）只显示正文，
 * 标题取文档显示名；helpDoc 为 null 的纯文本用调用方传的标题。
 * ⋯ 菜单的「编辑」交给 [CodeEditActivity]，自定义分组与文件走 View 版
 * [CustomHelpDocManageDialog]。调试页看源码 / 长文本走 `TextDialog`，不在这条链上。
 */
class HelpDocDialog : BaseComposeDialogFragment() {

    /** 帮助搜索结果（由子 Fragment 回传），Compose 侧监听后换正文 */
    private val searchTarget: MutableState<SearchTarget?> = mutableStateOf(null)

    /** 自定义帮助管理弹窗改完后的刷新信号：+1 让 Compose 侧重读文档目录 */
    private val customManageVersion = mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 搜索结果按 Fragment Result 回传，监听挂在 childFragmentManager 上
        childFragmentManager.setFragmentResultListener(
            HelpSearchDialog.REQUEST_KEY,
            this,
        ) { _, bundle ->
            val docId = bundle.getString(HelpSearchDialog.RESULT_FILE_NAME)
                ?: return@setFragmentResultListener
            val content = bundle.getString(HelpSearchDialog.RESULT_CONTENT)
                ?: return@setFragmentResultListener
            searchTarget.value = SearchTarget(
                title = bundle.getString(HelpSearchDialog.RESULT_DOC_NAME).orEmpty(),
                docId = docId,
                content = content,
                lineNumber = bundle.getInt(HelpSearchDialog.RESULT_LINE_NUMBER, 0),
            )
        }
    }

    override fun onStart() {
        super.onStart()
        setLayout(ViewGroup.LayoutParams.MATCH_PARENT, 0.9f)
    }

    @Composable
    override fun ComposeDialogContent() {
        HelpDocContent(
            initialTitle = arguments?.getString(ARG_TITLE).orEmpty(),
            initialContent = arguments?.getString(ARG_CONTENT).orEmpty(),
            initialDocId = arguments?.getString(ARG_DOC),
            searchTarget = searchTarget.value,
            customManageVersion = customManageVersion.value,
            onDismiss = { dismissAllowingStateLoss() },
            onFullscreenEdit = { title, content ->
                val cacheKey = "code_text_${System.currentTimeMillis()}"
                CacheManager.putMemory(cacheKey, content)
                startActivity<CodeEditActivity> {
                    putExtra("cacheKey", cacheKey)
                    putExtra("title", title)
                    putExtra("languageName", "text.html.markdown")
                }
            },
            onOpenSearch = {
                HelpSearchDialog().show(childFragmentManager, "HelpSearchDialog")
            },
            onOpenCustomManage = {
                // 自定义管理是独立弹窗，借本弹窗的 childFragmentManager 起
                CustomHelpDocManageDialog().apply {
                    onChanged = { customManageVersion.value++ }
                }.show(childFragmentManager, "CustomHelpDocManageDialog")
            },
        )
    }

    companion object {
        private const val ARG_TITLE = "title"
        private const val ARG_CONTENT = "content"
        private const val ARG_DOC = "helpDoc"

        /**
         * @param title 弹窗标题；仅 [helpDoc] 为 null 时直接使用（隐私政策 / LICENSE /
         *   免责声明等纯文本）。helpDoc 非空时标题由弹窗自行解析：有选择栏显示
         *   「帮助」，没有选择栏则显示文档显示名（见 `HelpDocContent` 里 title 的初值）
         * @param content 初始正文；为空且 [helpDoc] 非空时按文档 id 异步加载
         * @param helpDoc 帮助文档 id（内置文档是 fileName，自定义文档是 filePath）；
         *   非 null 时开启「切换文档 / 搜索」这套帮助专属入口
         */
        fun newInstance(title: String, content: String?, helpDoc: String?): HelpDocDialog = HelpDocDialog().apply {
            arguments = Bundle().apply {
                putString(ARG_TITLE, title)
                putString(ARG_CONTENT, content)
                putString(ARG_DOC, helpDoc)
            }
        }
    }
}

/** 帮助搜索结果：只取回显需要的最小集合 */
private data class SearchTarget(
    val title: String,
    val docId: String,
    val content: String,
    /** 命中行号（1-based），用于正文定位 */
    val lineNumber: Int,
)

@Composable
private fun HelpDocContent(
    initialTitle: String,
    initialContent: String,
    initialDocId: String?,
    searchTarget: SearchTarget?,
    customManageVersion: Int,
    onDismiss: () -> Unit,
    onFullscreenEdit: (title: String, content: String) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenCustomManage: () -> Unit,
) {
    val context = LocalContext.current
    var content by remember { mutableStateOf(initialContent) }
    var currentDocId by remember { mutableStateOf(initialDocId) }
    var showMenu by remember { mutableStateOf(false) }

    /** 分组 / 文档两个选择框各自的展开态 */
    var groupExpanded by remember { mutableStateOf(false) }
    var docExpanded by remember { mutableStateOf(false) }
    var pendingDocId by remember { mutableStateOf<String?>(null) }

    /** 正文定位行号（1-based，原始 markdown 行号）；0 = 不滚 */
    var scrollToLine by remember { mutableStateOf(0) }

    val helpMode = initialDocId != null
    // 文档目录：选择框的选项与「按 id 反查显示名」共用一份，别各读一遍 assets；
    // 自定义管理弹窗改完后 version +1，这里整体重读
    val groups = remember(context, customManageVersion) { loadDocGroups(context) }

    // 标题初值：帮助模式一律解析成文档显示名——没有选择栏的目录外文档
    // （updateLog / webDavHelp / appHelp 等）标题是「当前在读哪篇」的唯一线索，
    // 不能停在调用方传的泛泛「帮助」；非帮助模式（隐私政策 / LICENSE / 免责声明）
    // 没有文档 id，保留调用方传的标题。切换文档 / 搜索回传时下面的 effect 会续更
    var title by remember {
        mutableStateOf(
            if (initialDocId != null) findDocName(groups, initialDocId) else initialTitle,
        )
    }

    // 选择栏只在当前文档属于选择器目录时显示：关于页的隐私政策 / LICENSE /
    // 免责声明（helpDoc 为 null）、远程书籍的 webDavBookHelp、主菜单的 appHelp 等
    // 目录外文档只显示正文，标题就是文档名本身
    val showDocSelector = helpMode &&
        groups.any { group ->
            group.docs.any { it.id == initialDocId }
        }

    // 当前分组：按 currentDocId 反查；反查不到（文档被管理弹窗删掉等）退回第一组，
    // 别让两个选择框出现一个空值
    val currentGroupIndex = groups
        .indexOfFirst { group -> group.docs.any { it.id == currentDocId } }
        .coerceAtLeast(0)
    val currentGroup = groups.getOrNull(currentGroupIndex)
    val currentDocName = remember(currentDocId, groups) {
        currentDocId?.let { findDocName(groups, it) }.orEmpty()
    }

    // 首帧：调用方只给了文档 id、没给正文时补加载
    LaunchedEffect(Unit) {
        val id = currentDocId
        if (content.isEmpty() && id != null) {
            content = withContext(Dispatchers.IO) { loadDocContent(context, id) }
            title = findDocName(groups, id)
        }
    }

    // 切换文档
    LaunchedEffect(pendingDocId) {
        val id = pendingDocId ?: return@LaunchedEffect
        content = withContext(Dispatchers.IO) { loadDocContent(context, id) }
        title = findDocName(groups, id)
        currentDocId = id
        // 换了文档就不该再停在上一篇的定位行
        scrollToLine = 0
    }

    // 搜索结果回传：换文档与正文，并按行号定位
    LaunchedEffect(searchTarget) {
        val target = searchTarget ?: return@LaunchedEffect
        title = target.title.ifEmpty { findDocName(groups, target.docId) }
        content = target.content
        currentDocId = target.docId
        scrollToLine = target.lineNumber
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        TopAppBar(
                title = { Text(text = if (showDocSelector) stringResource(R.string.help) else title, style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.close))
                        }
                    },
                actions = {
                        IconButton(onClick = onOpenSearch) {
                            Icon(imageVector = Icons.Outlined.Search, contentDescription = stringResource(R.string.search_help))
                        }
                        Box {
                            IconButton(onClick = { showMenu = true }) {
                                Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more))
                            }
                            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                // 「帮助」菜单项去掉了：切文档现在走标题下方同一行的两个下拉选择框
                                DropdownMenuItem(text = { Text(text = stringResource(R.string.edit)) }, onClick = {
                                    showMenu = false
                                    onFullscreenEdit(title, content)
                                })
                            }
                        }
                    },
            )
        // 文档选择器：取代旧版「分组 Spinner + 文档 Spinner」，两个选择框同一行
        // （与旧版布局一致）。显示条件同旧版：当前文档在选择器目录里才给切换；
        // 目录外文档（隐私政策 / webDavBookHelp 等）不显示，正文照常
        if (showDocSelector) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                // 左：分组选择。菜单末项「自定义分组和文件」对应旧版分组 Spinner 的
                // 最后一项，点它打开自定义管理，而不是真的选中一个分组
                M3Select(
                    value = currentGroup?.displayName.orEmpty(),
                    expanded = groupExpanded,
                    onExpandedChange = { groupExpanded = it },
                    modifier = Modifier.weight(1f),
                ) {
                    groups.forEachIndexed { index, group ->
                        DropdownMenuItem(
                            text = { Text(group.displayName) },
                            leadingIcon = { RadioButton(selected = index == currentGroupIndex, onClick = {}) },
                            // 切分组 = 打开该分组第一篇，沿用下面的 pendingDocId 加载链
                            onClick = {
                                group.docs.firstOrNull()?.let { pendingDocId = it.id }
                            },
                        )
                    }
                    DropdownMenuItem(onClick = onOpenCustomManage, text = { Text(text = stringResource(R.string.custom_help_manage)) })
                }
                // 右：文档选择。只列当前分组的文档；分组一切换，这里就换成新分组的第一篇
                M3Select(
                    value = currentDocName,
                    expanded = docExpanded,
                    onExpandedChange = { docExpanded = it },
                    modifier = Modifier.weight(1f),
                ) {
                    currentGroup?.docs?.forEach { doc ->
                        DropdownMenuItem(text = { Text(doc.displayName) }, leadingIcon = { RadioButton(selected = doc.id == currentDocId, onClick = {}) }, onClick = { pendingDocId = doc.id })
                    }
                }
            }
        }
        Markdown(
            markdown = content,
            scrollToLine = scrollToLine,
            // 正文吃顶栏剩下的高度；fillMaxSize 会和顶栏叠加超出窗口。
            // 顶部不给 16dp：顶栏已有投影，再叠上 markdown H1 自带的上留白，
            // 会连成一条「顶栏下缘很宽」的空白（2026-11-05 反馈）。
            // 左右与底部仍留 AppSpacing.lg，正文不贴边、底部不被手势条压住。
            modifier = Modifier
                .weight(1f)
                .padding(
                    start = AppSpacing.lg,
                    end = AppSpacing.lg,
                    bottom = AppSpacing.lg,
                ),
        )
    }
}

/** 选择器里的一份文档（内置与自定义统一成同一形态） */
private data class PickerDoc(val id: String, val displayName: String)

/** 选择器里的一组文档 */
private data class PickerGroup(val displayName: String, val docs: List<PickerDoc>)

/**
 * 内置分组 + 自定义分组。
 *
 * 自定义文档的 id 用 `filePath`（与 `HelpDocManager` 的既有口径一致），
 * 读取时据此判断走 [CustomHelpDocManager] 还是 assets。
 */
private fun loadDocGroups(context: Context): List<PickerGroup> {
    val groups = HelpDocManager.helpDocGroups.map { group: HelpDocGroup ->
        PickerGroup(
            displayName = group.displayName,
            docs = group.docs.map { PickerDoc(it.fileName, it.displayName) },
        )
    }.toMutableList()
    groups += HelpDocManager.getCustomGroups(context).map { group ->
        PickerGroup(
            displayName = group.displayName,
            docs = group.docs.map { PickerDoc(it.filePath, it.displayName) },
        )
    }
    return groups
}

/**
 * 按 id 找文档显示名：先查选择器目录（内置可见 + 自定义分组），再查
 * [HelpDocManager] 登记表里的隐藏文档（updateLog / webDavHelp / appHelp 等
 * 目录外文档，旧版也不给切换器）；都找不到退回 id 本身，避免标题变空。
 */
private fun findDocName(groups: List<PickerGroup>, id: String): String = groups.asSequence()
    .flatMap { it.docs.asSequence() }
    .firstOrNull { it.id == id }
    ?.displayName
    ?: HelpDocManager.getDocByFileName(id)?.displayName
    ?: id

/** 读正文：自定义文档走 [CustomHelpDocManager]，内置文档走 assets */
private fun loadDocContent(context: Context, id: String): String {
    val isCustom = HelpDocManager.getCustomGroups(context)
        .flatMap { it.docs }
        .any { it.filePath == id }
    return if (isCustom) {
        CustomHelpDocManager.loadDoc(id)
    } else {
        HelpDocManager.loadDoc(context.assets, id)
    }
}
