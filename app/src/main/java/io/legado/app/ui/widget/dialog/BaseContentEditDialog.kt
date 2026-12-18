@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.widget.dialog
import androidx.compose.material3.ExperimentalMaterial3Api

import android.app.Activity
import android.content.Intent
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.ui.code.CodeEditActivity
import io.legado.app.ui.code.CodeEditLauncher
import io.legado.app.ui.widget.components.M3CodeInput
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.utils.sendToClip
import io.legado.app.utils.setLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.regex.Pattern
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.TopAppBar
import androidx.compose.foundation.clickable
import io.legado.app.ui.theme.AppIcons
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.Column

/**
 * 内容编辑对话框基类（Compose）。
 *
 * 提供以下公共能力，子类只管「内容从哪来、存到哪去」：
 * - 代码高亮编辑区（代码编辑框，高亮规则由子类给）
 * - 顶栏：搜索、全屏编辑、保存、重置、拷贝全部
 * - 搜索面板（命中计数 + 上一个/下一个导航 + 关掉）
 * - 全屏代码编辑器跳转（[CodeEditActivity]）
 *
 * 与旧 View 版的差别只在形态：原来是 `BaseDialogFragment(R.layout.dialog_content_edit)` +
 * `Toolbar` 菜单 + `CodeView` + `EditTextFastScroller` + `RotateLoading`，靠 `viewBinding`
 * 到处摸控件；现在整屏是 Compose，文本/搜索/加载都是本类持有的状态，子类通过
 * [setContentText] / [contentText] / [setLoading] / [scrollToOffset] 与 UI 打交道，
 * 不再接触任何控件引用。
 *
 * 菜单口径：旧版把五个动作塞进 `Toolbar` 溢出菜单；这里搜索 / 全屏编辑留在顶栏图标位，
 * 保存升为主按钮（高频动作用一次点击换掉两层菜单），重置与拷贝全部收进「更多」。
 *
 * 子类需实现：
 * - [getTitle]：对话框标题
 *
 * 子类可覆写：
 * - [syntaxPatterns]：编辑区高亮规则，默认无高亮
 * - [onContentReady]：内容加载入口，UI 就绪后调用一次
 * - [onSave]：保存逻辑，返回 true 则关闭对话框（只读模式下无需覆写）
 * - [onReset]：重置逻辑（只读模式下无需覆写）
 * - [onTitleClick]：点标题的回调（如编辑章节名），返回 null 表示标题不可点
 * - [showFullscreenEdit]：是否显示全屏编辑按钮
 * - [isReadOnly]：是否只读模式，隐藏保存/重置按钮并禁用编辑
 * - [getSourceType] / [getSourceKey]：全屏编辑器参数
 * - [ContentOverlay]：追加在本弹窗内、编辑区之上的二级弹层（如章节名输入框）
 */
abstract class BaseContentEditDialog : BaseComposeDialogFragment() {

    // region 界面状态

    /** 编辑区文本。子类不直接改，走 [setContentText] / [contentText] */
    private var editorText by mutableStateOf("")

    /** 标题覆盖值；null 表示用 [getTitle] 现算 */
    private var titleOverride by mutableStateOf<String?>(null)

    /** 加载中蒙层状态。名字不能叫 loading：那样生成的 setLoading(Z)V 会与 [setLoading] 撞签名 */
    private var loadingState by mutableStateOf(false)

    private var searchVisible by mutableStateOf(false)
    private var searchInput by mutableStateOf("")
    private var matches by mutableStateOf<List<IntRange>>(emptyList())
    private var activeMatch by mutableStateOf(-1)

    /** 请求把某个字符偏移滚到可见区；每次赋值都触发一次滚动 */
    private var revealRequest by mutableStateOf<Int?>(null)

    private var errorMessage by mutableStateOf<String?>(null)

    private var moreExpanded by mutableStateOf(false)

    /** 编辑区滚动状态由本类持有：搜索导航要按字符偏移滚过去 */
    private val editorScroll: ScrollState = ScrollState(0)

    // endregion

    // region 子类钩子

    /** 对话框标题 */
    abstract fun getTitle(): CharSequence

    /** 编辑区高亮规则：正则 → 前景色。默认无高亮 */
    open val syntaxPatterns: Map<Pattern, Int> get() = emptyMap()

    /** 内容加载入口，界面就绪后调用一次 */
    open fun onContentReady() {}

    /**
     * 保存逻辑
     * @return true 表示保存成功，关闭对话框；false 表示不关闭（如校验失败）
     * 只读模式下无需覆写。
     */
    open fun onSave(content: String): Boolean = true

    /** 重置逻辑，只读模式下无需覆写 */
    open fun onReset() {}

    /** 点标题的回调，null 表示标题不可点 */
    open val onTitleClick: (() -> Unit)? get() = null

    /** 是否显示全屏编辑按钮，默认 true */
    open val showFullscreenEdit: Boolean get() = true

    /** 是否只读模式，只读时隐藏保存/重置按钮并禁用编辑 */
    open val isReadOnly: Boolean get() = false

    /** 全屏编辑器的 sourceType 参数 */
    open fun getSourceType(): String = "content"

    /** 全屏编辑器的 sourceKey 参数 */
    open fun getSourceKey(): String = ""

    /** 追加在本弹窗内、编辑区之上的二级弹层 */
    @Composable
    open fun ContentOverlay() {}

    // endregion

    // region 给子类用的界面入口

    /** 整体替换编辑区文本（不改滚动位置） */
    protected fun setContentText(text: CharSequence) {
        editorText = text.toString()
    }

    /** 当前编辑区文本 */
    protected fun contentText(): String = editorText

    /** 加载中蒙层 */
    protected fun setLoading(value: Boolean) {
        loadingState = value
    }

    /** 覆盖标题显示（如改了章节名之后） */
    protected fun setContentTitle(title: CharSequence) {
        titleOverride = title.toString()
    }

    /** 把编辑区滚到某个字符偏移所在行 */
    protected fun scrollToOffset(offset: Int) {
        revealRequest = offset
    }

    /** 弹一条错误提示（保存校验失败之类） */
    protected fun showError(message: String) {
        errorMessage = message
    }

    // endregion

    // region 全屏编辑器

    private val editCodeLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            CodeEditLauncher.readText(result.data)?.let { setContentText(it) }
        }
    }

    private fun openCodeEditor() {
        val intent = Intent(requireContext(), CodeEditActivity::class.java).apply {
            CodeEditLauncher.putText(this, contentText())
            putExtra("title", currentTitle())
            putExtra("sourceType", getSourceType())
            putExtra("sourceKey", getSourceKey())
        }
        editCodeLauncher.launch(intent)
    }

    // endregion

    override fun onStart() {
        super.onStart()
        setLayout(1f, ViewGroup.LayoutParams.MATCH_PARENT)
        // 编辑区吃满整屏，键盘弹起时窗口要跟着缩，否则光标会被顶到屏幕外
        dialog?.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    }

    private fun currentTitle(): String = titleOverride ?: getTitle().toString()

    private fun saveFromUi() {
        if (onSave(contentText())) dismissAllowingStateLoss()
    }

    /**
     * 关闭弹窗。
     *
     * 走 `Dialog.cancel()` 而不是 `dismiss()`：旧版关窗走的是取消路径，
     * `ContentEditDialog` 在那条路上自动保存章节正文；改成直接 dismiss 会让
     * 「编辑完随手关掉」丢掉修改。
     */
    private fun closeDialog() {
        val currentDialog = dialog
        if (currentDialog != null) {
            currentDialog.cancel()
        } else {
            dismissAllowingStateLoss()
        }
    }

    private fun copyAll() {
        val title = currentTitle()
        val content = contentText()
        requireContext().sendToClip(if (title.isNotEmpty()) "$title\n$content" else content)
    }

    // region 搜索

    private fun findMatches(text: String, keyword: String): List<IntRange> {
        if (keyword.isEmpty()) return emptyList()
        val result = mutableListOf<IntRange>()
        var start = 0
        while (start <= text.length - keyword.length) {
            val index = text.indexOf(keyword, start, ignoreCase = true)
            if (index < 0) break
            result.add(index until index + keyword.length)
            start = index + keyword.length
        }
        return result
    }

    private fun navigateMatch(direction: Int) {
        if (matches.isEmpty()) return
        activeMatch = (activeMatch + direction + matches.size) % matches.size
    }

    // endregion

    @Composable
    override fun ComposeDialogContent() {

        // 内容加载必须先跑：子类在 onContentReady 里写文本、挂加载态
        LaunchedEffect(Unit) { onContentReady() }

        // 搜索：随关键词与正文变化重算（正文改了，命中位置会失效）
        LaunchedEffect(searchVisible, searchInput, editorText) {
            if (!searchVisible || searchInput.isEmpty()) {
                matches = emptyList()
                activeMatch = -1
                return@LaunchedEffect
            }
            delay(SearchDebounceMillis)
            val keyword = searchInput
            matches = withContext(Dispatchers.Default) { findMatches(editorText, keyword) }
            activeMatch = if (matches.isEmpty()) -1 else 0
        }
        // 当前命中变了就滚过去；首个命中同样需要定位
        LaunchedEffect(activeMatch, matches) {
            matches.getOrNull(activeMatch)?.let { revealRequest = it.first }
        }

                Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
            shape = RectangleShape,
            border = if (1.dp > 0.dp) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
        ) {
            Column(modifier = Modifier.padding(PaddingValues(0.dp))) {

                            TopAppBar(
                                    title = { Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable(enabled = onTitleClick != null) { onTitleClick?.invoke() }) {
                                                Text(text = currentTitle(), style = MaterialTheme.typography.titleLarge, maxLines = 1)
                                                Icon(imageVector = Icons.Outlined.ExpandMore, contentDescription = null, modifier = Modifier.size(AppIcons.md))
                                            } },
                                    navigationIcon = {
                                                IconButton(onClick = { closeDialog() }) {
                                                    Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.close))
                                                }
                                            },
                                    actions = {
                                                IconButton(onClick = { searchVisible = !searchVisible }) {
                                                    Icon(imageVector = Icons.Outlined.Search, contentDescription = stringResource(R.string.search))
                                                }
                                                if (showFullscreenEdit) {
                                                    IconButton(onClick = { openCodeEditor() }) {
                                                        Icon(imageVector = Icons.Outlined.Code, contentDescription = stringResource(R.string.edit_content))
                                                    }
                                                }
                                                if (!isReadOnly) {
                                                    Button(onClick = { saveFromUi() }, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.action_save)) }
                                                }
                                                IconButton(onClick = { moreExpanded = true }) {
                                                    Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more))
                                                }
                                                DropdownMenu(expanded = moreExpanded, onDismissRequest = { moreExpanded = false }) {
                                                    if (!isReadOnly) {
                                                        DropdownMenuItem(onClick = {
                                                                moreExpanded = false
                                                                onReset()
                                                            }, text = { Text(text = stringResource(R.string.reset)) })
                                                    }
                                                    DropdownMenuItem(onClick = {
                                                            moreExpanded = false
                                                            copyAll()
                                                        }, text = { Text(text = stringResource(R.string.copy_all)) })
                                                }
                                            },
                                )

                            if (searchVisible) {
                                SearchBar(
                                    query = searchInput,
                                    onQueryChange = { searchInput = it },
                                    activeIndex = activeMatch,
                                    total = matches.size,
                                    onPrev = { navigateMatch(-1) },
                                    onNext = { navigateMatch(1) },
                                    onClose = {
                                        searchVisible = false
                                        searchInput = ""
                                    },
                                )
                            }

                            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                                M3CodeInput(
                                    value = editorText,
                                    onValueChange = { editorText = it },
                                    patterns = syntaxPatterns,
                                    modifier = Modifier.fillMaxSize(),
                                    minHeight = 0,
                                    enabled = !isReadOnly,
                                    scrollState = editorScroll,
                                    matchSpans = matches,
                                    activeMatchSpan = matches.getOrNull(activeMatch),
                                    revealOffset = revealRequest,
                                    // 正文紧贴顶栏：顶部不留白，与帮助弹窗「正文从顶栏下缘开始」一致；
                                    // 左右与底部仍留一档，正文不贴边、末行不被圆角压住
                                    contentPadding = PaddingValues(
                                        start = AppSpacing.sm,
                                        end = AppSpacing.sm,
                                        bottom = AppSpacing.sm,
                                    ),
                                )
                                if (loadingState) {
                                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                                }
                            }

                            ContentOverlay()

                            errorMessage?.let { message ->
                                                AlertDialog(
                                    onDismissRequest = { errorMessage = null },
                                    title = { Text(text = stringResource(R.string.error)) },
                                    text = { Text(text = message) },
                                    confirmButton = {
                                        TextButton(onClick = { errorMessage = null }) {
                                            Text(text = stringResource(R.string.confirm))
                                        }
                                    },
                                )
                            }

            }
        }
    }
}

/** 搜索防抖：整章正文上跑匹配，按键即搜会卡顿 */
private const val SearchDebounceMillis = 200L

/** 搜索条：输入框 + 命中计数 + 上一个/下一个 + 关闭 */
@Composable
private fun SearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    activeIndex: Int,
    total: Int,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(value = query, onValueChange = onQueryChange, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), leadingIcon = {
                Icon(imageVector = Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(16.dp))
            }, placeholder = { Text(text = stringResource(R.string.search)) })
        // 与旧版口径一致：没有命中且有关键词时显示 0，关键词为空时留白
        Text(
            text = if (total == 0 && query.isNotEmpty()) "0" else if (total > 0) {
                "${activeIndex + 1}/$total"
            } else {
                ""
            },
            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
            modifier = Modifier.padding(horizontal = AppSpacing.sm),
        )
        IconButton(onClick = onPrev, enabled = total > 0) {
            Icon(imageVector = Icons.Outlined.ExpandLess, contentDescription = stringResource(R.string.btn_previous))
        }
        IconButton(onClick = onNext, enabled = total > 0) {
            Icon(imageVector = Icons.Outlined.ExpandMore, contentDescription = stringResource(R.string.btn_next))
        }
        IconButton(onClick = onClose) {
            Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.close))
        }
    }
}
