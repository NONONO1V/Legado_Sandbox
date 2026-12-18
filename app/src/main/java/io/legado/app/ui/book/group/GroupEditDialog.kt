package io.legado.app.ui.book.group

import androidx.compose.material3.Button
import android.os.Bundle
import android.view.ViewGroup
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.viewModels
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.data.entities.BookGroup
import io.legado.app.lib.theme.eInkGrayscale
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.widget.components.M3Select
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.widget.components.AppImage
import io.legado.app.ui.widget.components.BookCoverPlaceholder
import io.legado.app.utils.FileUtils
import io.legado.app.utils.MD5Utils
import io.legado.app.utils.externalFiles
import io.legado.app.utils.inputStream
import io.legado.app.utils.readUri
import io.legado.app.utils.setLayout
import io.legado.app.utils.toastOnUi
import splitties.init.appCtx
import java.io.FileOutputStream
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import io.legado.app.ui.theme.AppIcons
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.padding

/**
 * 书籍分组的新增 / 编辑弹窗（Compose）。
 *
 * 原来是 `BaseDialogFragment(dialog_book_group_edit.xml)` + `CoverImageView` + Spinner +
 * 两个 CheckBox + `alert` 删除确认。UI 全部换成 Compose，逻辑层原样复用：
 * [GroupViewModel] 的 `addGroup` / `upGroup` / `delGroup`、[HandleFileContract] 选图与
 * 把图片复制进 `externalFiles/covers`（MD5 命名、`.9.png` 后缀）的一段都没动。
 *
 * 三个调用点（分组管理弹窗、分组选择弹窗、主界面分组操作）都用
 * `GroupEditDialog()` / `GroupEditDialog(group)` 起 Fragment，本类构造形式保持不变。
 *
 * 与旧版的几处口径差别：
 * - 面板直接在 Fragment 窗口里画（面板），不再叠一层 Compose `Dialog`；
 *   窗口与根 view 都置透明，圆角外露正文而不是主题底色方块。
 * - 封面无图时用 [BookCoverPlaceholder] 排版占位，而不是旧 View 版的灰蓝插画；
 *   已选封面走 [AppImage]，加载失败时露出占位，不会显示空白。
 * - 封面上的「选择图片 / 删除」用下拉菜单声明式菜单替代 `context.selector`；
 *   删除分组用 确认弹窗 替代 `alert`，都是本弹窗内的状态驱动。
 * - 空白分组名不再弹硬编码中文 toast：确认按钮直接禁用，与分组管理面板的内联改名行一致。
 */
class GroupEditDialog() : BaseComposeDialogFragment() {

    constructor(bookGroup: BookGroup? = null) : this() {
        arguments = Bundle().apply {
            putParcelable(KEY_GROUP, bookGroup?.copy())
        }
    }

    private val viewModel: GroupViewModel by viewModels()

    private var editingGroup: BookGroup? = null
    private var groupName by mutableStateOf("")
    private var coverPath by mutableStateOf<String?>(null)
    private var sortIndex by mutableIntStateOf(0)
    private var enableRefresh by mutableStateOf(false)
    private var onlyUpdateRead by mutableStateOf(false)
    private var sortExpanded by mutableStateOf(false)
    private var coverMenuExpanded by mutableStateOf(false)
    private var confirmDelete by mutableStateOf(false)

    private val selectImage = registerForActivityResult(HandleFileContract()) { result ->
        val uri = result.uri ?: return@registerForActivityResult
        if (uri.scheme?.lowercase() in listOf("http", "https")) {
            coverPath = uri.toString()
            return@registerForActivityResult
        }
        readUri(uri) { fileDoc, source ->
            try {
                var file = requireContext().externalFiles
                val suffix = if (fileDoc.name.contains(".9.png", true)) {
                    ".9.png"
                } else {
                    "." + fileDoc.name.substringAfterLast(".")
                }
                val fileName = uri.inputStream(requireContext()).getOrThrow().use { tmp ->
                    MD5Utils.md5Encode(tmp) + suffix
                }
                file = FileUtils.createFileIfNotExist(file, "covers", fileName)
                FileOutputStream(file).use { outputStream ->
                    source.copyTo(outputStream)
                }
                coverPath = file.absolutePath
            } catch (e: Exception) {
                appCtx.toastOnUi(e.localizedMessage)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        val group = arguments?.getParcelable(KEY_GROUP) as? BookGroup
        editingGroup = group
        if (group != null) {
            val sortCount = resources.getStringArray(R.array.book_sort).size
            groupName = group.groupName
            coverPath = group.cover
            // 旧版 Spinner 下标是 bookSort + 1，越界就退回「默认」(-1)；这里只夹显示，
            // 不脏传入的实体（Room flow 重发时 equals 才不会误判为没变化）
            sortIndex = (group.bookSort + 1).coerceIn(0, sortCount - 1)
            enableRefresh = group.enableRefresh
            onlyUpdateRead = group.onlyUpdateRead
        }
    }

    override fun onStart() {
        super.onStart()
        // 面板自己画圆角：窗口与根 ComposeView 都得透明，否则圆角外会露出一层主题底色
        clearWindowBackdrop()
        setLayout(0.9f, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    @Composable
    override fun ComposeDialogContent() {
        val sortOptions = stringArrayResource(R.array.book_sort)
        val canDelete = editingGroup?.let {
            it.groupId > 0 || it.groupId == Long.MIN_VALUE
        } ?: false

                Surface(
            modifier = Modifier
                .fillMaxWidth()
                .eInkGrayscale(),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = MaterialTheme.shapes.small,
            border = if (1.dp > 0.dp) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
        ) {
            Column(modifier = Modifier.padding(PaddingValues(AppSpacing.lg))) {

                                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(
                                    if (editingGroup != null) R.string.group_edit else R.string.add_group,
                                ),
                                        style = MaterialTheme.typography.titleLarge.copy(color = MaterialTheme.colorScheme.primary),
                                        maxLines = 2,
                                    )
                                }
                                                    if (canDelete) {
                                                        TextButton(
                                                            onClick = { confirmDelete = true },
                                                            colors = ButtonDefaults.textButtonColors(
                                                                contentColor = MaterialTheme.colorScheme.error,
                                                            ),
                                                        ) {
                                                            Text(text = stringResource(R.string.delete))
                                                        }
                                                    }

                            }
                            Spacer(modifier = Modifier.height(AppSpacing.md))
                            Row(modifier = Modifier.fillMaxWidth()) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 90.dp, height = 126.dp)
                                        .clip(RoundedCornerShape(AppDimens.bookCoverCornerRadius))
                                        .clickable {
                                            if (coverPath.isNullOrBlank()) {
                                                launchSelectImage()
                                            } else {
                                                coverMenuExpanded = true
                                            }
                                        },
                                ) {
                                    BookCoverPlaceholder(
                                        name = groupName.ifBlank { stringResource(R.string.group_name) },
                                        author = null,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    if (!coverPath.isNullOrBlank()) {
                                        AppImage(
                                            model = coverPath,
                                            contentDescription = stringResource(R.string.img_cover),
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                    DropdownMenu(expanded = coverMenuExpanded, onDismissRequest = { coverMenuExpanded = false }) {
                                        DropdownMenuItem(onClick = {
                                                coverMenuExpanded = false
                                                launchSelectImage()
                                            }, text = { Text(text = stringResource(R.string.select_image)) })
                                        DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, onClick = {
                                                coverMenuExpanded = false
                                                coverPath = null
                                            }, colors = MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.error, leadingIconColor = MaterialTheme.colorScheme.error, trailingIconColor = MaterialTheme.colorScheme.error))
                                    }
                                }
                                Spacer(modifier = Modifier.width(AppSpacing.md))
                                Column(modifier = Modifier.weight(1f)) {
                                    OutlinedTextField(value = groupName, onValueChange = { groupName = it }, placeholder = { Text(text = stringResource(R.string.group_name)) })
                                    Spacer(modifier = Modifier.height(AppSpacing.sm))
                                    M3Select(
                                        value = sortOptions.getOrElse(sortIndex) { sortOptions[0] },
                                        expanded = sortExpanded,
                                        onExpandedChange = { sortExpanded = it },
                                        modifier = Modifier.fillMaxWidth(),
                                        label = {
                                            Text(
                                                text = stringResource(R.string.sort),
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    fontFamily = LocalAppFonts.current.body,
                                                ),
                                            )
                                        },
                                    ) {
                                        sortOptions.forEachIndexed { index, label ->
                                            DropdownMenuItem(text = { Text(label) }, leadingIcon = { RadioButton(selected = index == sortIndex, onClick = {}) }, onClick = {
                                                    sortIndex = index
                                                    sortExpanded = false
                                                })
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(AppSpacing.sm))
                            ListItem(
                                headlineContent = {
                                    Text(
                                        text = stringResource(R.string.allow_drop_down_refresh),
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
                                    Switch(checked = enableRefresh, onCheckedChange = { enableRefresh = it })

                                    }
                                },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                modifier = Modifier,
                            )
                            ListItem(
                                headlineContent = {
                                    Text(
                                        text = stringResource(R.string.only_update_read),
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
                                    Switch(checked = onlyUpdateRead, onCheckedChange = { onlyUpdateRead = it })

                                    }
                                },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                modifier = Modifier,
                            )
                            Spacer(modifier = Modifier.height(AppSpacing.md))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                                TextButton(onClick = { dismiss() }) {
                                    Text(text = stringResource(R.string.cancel))
                                }
                                Spacer(modifier = Modifier.width(AppSpacing.sm))
                                Button(onClick = ::save, enabled = groupName.isNotBlank()) {
                                    Text(text = stringResource(R.string.confirm))
                                }
                            }

            }
        }

        if (confirmDelete) {
                        AlertDialog(
                onDismissRequest = { confirmDelete = false },
                title = { Text(text = stringResource(R.string.delete)) },
                text = { Text(text = stringResource(R.string.sure_del)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                                confirmDelete = false
                                editingGroup?.let {
                                viewModel.delGroup(it) { dismiss() }
                                }
                                },
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                    ) {
                        Text(text = stringResource(R.string.delete))
                    }
                },
            )
        }
    }

    private fun launchSelectImage() {
        selectImage.launch {
            mode = HandleFileContract.IMAGE
        }
    }

    private fun save() {
        val name = groupName.trim()
        if (name.isEmpty()) return
        val bookSort = sortIndex - 1
        val group = editingGroup
        if (group != null) {
            group.groupName = name
            group.cover = coverPath
            group.bookSort = bookSort
            group.enableRefresh = enableRefresh
            group.onlyUpdateRead = onlyUpdateRead
            viewModel.upGroup(group) { dismiss() }
        } else {
            viewModel.addGroup(
                name,
                bookSort,
                enableRefresh,
                onlyUpdateRead,
                coverPath,
            ) { dismiss() }
        }
    }

    companion object {
        private const val KEY_GROUP = "group"
    }
}
