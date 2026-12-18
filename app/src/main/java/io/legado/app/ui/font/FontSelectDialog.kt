package io.legado.app.ui.font

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import io.legado.app.ui.theme.appRadius
import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.lifecycleScope
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.constant.AppLog
import io.legado.app.constant.PreferKey
import io.legado.app.help.config.AppConfig
import io.legado.app.lib.dialogs.SelectItem
import io.legado.app.lib.permission.Permissions
import io.legado.app.lib.permission.PermissionsCompat
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.widget.components.M3ChoiceDialog
import androidx.compose.material3.ripple
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.utils.FileDoc
import io.legado.app.utils.FileUtils
import io.legado.app.utils.RealPathUtil
import io.legado.app.utils.cnCompare
import io.legado.app.utils.externalFiles
import io.legado.app.utils.getPrefString
import io.legado.app.utils.isContentScheme
import io.legado.app.utils.list
import io.legado.app.utils.listFileDocs
import io.legado.app.utils.putPrefString
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URLDecoder
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.TextFields

/**
 * 字体选择弹窗（Compose）。
 *
 * 旧版是 View 弹窗 + Toolbar 菜单 + `RecyclerView` + `FontAdapter`（已删）。本版
 * 收口到 [BaseComposeDialogFragment] + [FragmentDialogSurface]（0.9 宽 / 0.9 高），
 * 菜单换成标题栏两个图标按钮：「默认字体」用选择对话框选系统字体样式，
 * 「其它目录」走原来的 `HandleFileContract` 目录选择；列表换 [LazyColumn]，
 * 每行的字体预览用 Compose 的 [Font] 从文件构造 [FontFamily]。
 *
 * 文件/权限链路保持原来的 Fragment 侧写法：`registerForActivityResult` 必须在字段
 * 初始化处注册，`PermissionsCompat` 是静态请求、不依赖 Activity/Fragment；扫描结果
 * 写进 Compose 状态而不是 `adapter.setItems()`。选中回调仍在主线程触发，否则实现方
 * （高亮规则编辑页）的预览不会实时刷新。[CallBack] 接口与两个宿主零改动。
 */
class FontSelectDialog : BaseComposeDialogFragment() {

    companion object {
        /** 规则字体选择场景：菜单「系统字体」只清空回调字体，不改全局 AppConfig.systemTypefaces */
        const val ARG_FOR_RULE = "forRule"
    }

    private val fontRegex = Regex("(?i).*\\.[ot]tf")
    private val forRule get() = arguments?.getBoolean(ARG_FOR_RULE) == true
    private var fontFiles by mutableStateOf(emptyList<FileDoc>())
    private var fontsLoaded by mutableStateOf(false)
    private var showSystemFontPicker by mutableStateOf(false)

    private val selectFontDir = registerForActivityResult(HandleFileContract()) { result ->
        val uri = result.uri ?: return@registerForActivityResult
        if (uri.isContentScheme()) {
            putPrefString(PreferKey.fontFolder, uri.toString())
            val doc = DocumentFile.fromTreeUri(requireContext(), uri)
            if (doc != null) {
                loadFontFiles(FileDoc.fromDocumentFile(doc))
            } else {
                RealPathUtil.getPath(requireContext(), uri)?.let { loadFontFilesByPermission(it) }
            }
        } else {
            uri.path?.let { path ->
                putPrefString(PreferKey.fontFolder, path)
                loadFontFilesByPermission(path)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        setupFragmentDialogWindow()
    }

    @Composable
    override fun ComposeDialogContent() {
        val host = this@FontSelectDialog
        val context = LocalContext.current

        LaunchedEffect(Unit) {
            host.initFontFolder(context)
        }

        if (showSystemFontPicker) {
            M3ChoiceDialog(
                title = stringResource(R.string.system_typeface),
                options = stringArrayResource(R.array.system_typefaces).toList(),
                selectedIndex = AppConfig.systemTypefaces,
                onSelect = { index ->
                    AppConfig.systemTypefaces = index
                    host.onDefaultFontChange()
                    showSystemFontPicker = false
                    host.dismissAllowingStateLoss()
                },
                onDismissRequest = { showSystemFontPicker = false },
            )
        }

        val curName = remember { host.currentFontName() }
        FragmentDialogSurface(
            onDismiss = { host.dismiss() },
            widthFraction = 0.9f,
            heightFraction = 0.9f,
            maxWidth = 560.dp,
            title = stringResource(R.string.select_font),
            titleActions = {
                IconButton(onClick = {
                        if (host.forRule) {
                            // 规则字体场景下「系统字体」意为恢复默认（清空），不能误改全局设置
                            host.onDefaultFontChange()
                            host.dismissAllowingStateLoss()
                        } else {
                            showSystemFontPicker = true
                        }
                    }) {
                    Icon(imageVector = Icons.Outlined.TextFields, contentDescription = stringResource(R.string.default_font), tint = MaterialTheme.colorScheme.onSurface)
                }
                IconButton(onClick = { host.openFolder() }) {
                    Icon(imageVector = Icons.Outlined.FolderOpen, contentDescription = stringResource(R.string.other_folder), tint = MaterialTheme.colorScheme.onSurface)
                }
            },
        ) {
            if (!fontsLoaded) {
                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            } else if (fontFiles.isEmpty()) {
                run {
                    val emptyModifier: Modifier = Modifier.fillMaxWidth().weight(1f)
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
                LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    items(fontFiles, key = { it.uri.toString() }) { item ->
                        FontRow(
                            item = item,
                            selected = item.name == curName,
                            onClick = { host.onFontSelect(item) },
                        )
                    }
                }
            }
        }
    }

    private fun initFontFolder(context: Context) {
        val fontPath = getPrefString(PreferKey.fontFolder)
        if (fontPath.isNullOrEmpty()) {
            openFolder()
        } else if (fontPath.isContentScheme()) {
            val doc = DocumentFile.fromTreeUri(context, Uri.parse(fontPath))
            if (doc?.canRead() == true) {
                loadFontFiles(FileDoc.fromDocumentFile(doc))
            } else {
                openFolder()
            }
        } else {
            loadFontFilesByPermission(fontPath)
        }
    }

    private fun openFolder() {
        lifecycleScope.launch {
            val defaultPath = "SD${File.separator}Fonts"
            selectFontDir.launch {
                otherActions = arrayListOf(SelectItem(defaultPath, -1))
            }
        }
    }

    private fun getLocalFonts(): ArrayList<FileDoc> {
        val path = FileUtils.getPath(requireContext().externalFiles, "font")
        return File(path).listFileDocs {
            it.name.matches(fontRegex)
        }
    }

    private fun loadFontFilesByPermission(path: String) {
        PermissionsCompat.Builder()
            .addPermissions(*Permissions.Group.STORAGE)
            .rationale(R.string.tip_perm_request_storage)
            .onGranted {
                loadFontFiles(FileDoc.fromFile(File(path)))
            }
            .request()
    }

    private fun loadFontFiles(fileDoc: FileDoc) {
        lifecycleScope.launch {
            val result = runCatching {
                withContext(IO) {
                    val fontItems = fileDoc.list {
                        it.name.matches(fontRegex)
                    } ?: ArrayList()
                    mergeFontItems(fontItems, getLocalFonts())
                }
            }
            result.fold(
                onSuccess = {
                    fontFiles = it
                    fontsLoaded = true
                },
                onFailure = {
                    AppLog.put("加载字体文件失败\n${it.localizedMessage}", it)
                    toastOnUi(
                        requireContext().getString(
                            R.string.font_load_failed,
                            it.localizedMessage.orEmpty(),
                        ),
                    )
                    fontsLoaded = true
                },
            )
        }
    }

    private fun mergeFontItems(
        items1: ArrayList<FileDoc>,
        items2: ArrayList<FileDoc>,
    ): List<FileDoc> {
        val items = ArrayList(items1)
        items2.forEach { item2 ->
            var isInFirst = false
            items1.forEach for1@{ item1 ->
                if (item2.name == item1.name) {
                    isInFirst = true
                    return@for1
                }
            }
            if (!isInFirst) {
                items.add(item2)
            }
        }
        return items.sortedWith { o1, o2 ->
            o1.name.cnCompare(o2.name)
        }
    }

    private fun onFontSelect(docItem: FileDoc) {
        // FileDoc 转路径可能涉及 IO 放后台做；CallBack 必须在主线程触发，
        // 否则实现方（如高亮规则编辑页）的视图更新会因子线程操作 UI 被协程吞掉，
        // 表现为选完字体预览不实时刷新，要保存后才生效
        lifecycleScope.launch {
            val path = withContext(IO) { docItem.toString() }
            callBack?.selectFont(path)
            dismissAllowingStateLoss()
        }
    }

    private fun onDefaultFontChange() {
        callBack?.selectFont("")
    }

    private fun currentFontName(): String? = runCatching {
        URLDecoder.decode(callBack?.curFontPath ?: "", "utf-8")
    }.getOrNull()?.substringAfterLast(File.separator)

    private val callBack: CallBack?
        get() = (parentFragment as? CallBack) ?: (activity as? CallBack)

    interface CallBack {
        fun selectFont(path: String)
        val curFontPath: String
    }
}

@Composable
private fun FontRow(
    item: FileDoc,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val context = LocalContext.current

    val previewFamily by produceState<FontFamily?>(null, item) {
        value = withContext(IO) { buildPreviewFamily(context, item) }
    }
    val baseStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = AppSpacing.listItemMinHeight)
            .clip(RoundedCornerShape(appRadius()))
            .clickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = onClick,
            )
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = item.name,
            style = previewFamily?.let { baseStyle.copy(fontFamily = it) } ?: baseStyle,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(imageVector = Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        }
    }
}

/**
 * 用文件名对应的字体显示自己，延续旧 `FontAdapter` 的预览。
 *
 * content scheme 的 SAF Uri 先尝试还原真实路径；拿不到路径时退回界面正文字体，
 * 不让坏文件把异常推迟到排版阶段才冒出来。
 */
private fun buildPreviewFamily(context: Context, item: FileDoc): FontFamily? {
    val path = if (item.isContentScheme) {
        RealPathUtil.getPath(context, item.uri)
    } else {
        item.uri.path
    } ?: return null
    return runCatching {
        Typeface.createFromFile(path) ?: return@runCatching null
        FontFamily(Font(File(path), FontWeight.Normal))
    }.getOrNull()
}
