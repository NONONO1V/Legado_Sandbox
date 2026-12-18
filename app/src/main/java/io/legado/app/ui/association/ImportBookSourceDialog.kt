package io.legado.app.ui.association

import android.os.Bundle
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.fragment.app.viewModels
import io.legado.app.R
import io.legado.app.constant.AppLog
import io.legado.app.constant.PreferKey
import io.legado.app.data.appDb
import io.legado.app.data.entities.BookSource
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.book.source.manage.BookSourceActivity
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.startActivity
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert

/**
 * 导入书源弹窗（最常见的一个：日志、剪贴板、文件关联、在线导入都会走到）。
 *
 * 骨架与状态机在 [BaseImportSourceDialog]。差异最多，都集中在「菜单 + 定位」：
 * 取名 `bookSourceName`、备注 `bookSourceComment`（受「显示书源备注」开关）、
 * 按 `lastUpdateTime` 判徽标；菜单比订阅源多「选择新增源 / 选择更新源」两项。
 *
 * 菜单里的「保持原名 / 保持分组 / 保持启用」只是**写偏好**，真正生效在
 * [ImportBookSourceViewModel.importSelect] 里读 `AppConfig` 时。
 */
class ImportBookSourceDialog() : BaseImportSourceDialog<BookSource>() {

    constructor(source: String, finishOnDismiss: Boolean = false) : this() {
        arguments = Bundle().apply {
            putString("source", source)
            putBoolean("finishOnDismiss", finishOnDismiss)
        }
    }

    private val viewModel by viewModels<ImportBookSourceViewModel>()

    private var menuExpanded by mutableStateOf(false)
    private var showGroupDialog by mutableStateOf(false)

    /** 导入时统一改用的分组名；null 表示不改分组 */
    private var groupName by mutableStateOf<String?>(null)
    private var appendGroup by mutableStateOf(false)

    // 菜单开关各留一份可观察镜像：既给勾选态用，也让「备注 / 定位图标」这类的
    // 展示差异能触发 refresh()
    private var keepName by mutableStateOf(AppConfig.importKeepName)
    private var keepGroup by mutableStateOf(AppConfig.importKeepGroup)
    private var keepEnable by mutableStateOf(AppConfig.importKeepEnable)
    private var showComment by mutableStateOf(AppConfig.importShowComment)
    private var enableLocate by mutableStateOf(false)

    override val titleRes: Int
        get() = R.string.import_book_source

    override val items: List<BookSource>
        get() = viewModel.allSources

    override val selectStatus: MutableList<Boolean>
        get() = viewModel.selectStatus

    /** 从文件关联 / 在线导入进来时关窗即退出页面，定位过去没有意义（旧版同义） */
    override val canLocate: Boolean
        get() = !finishOnDismiss

    override fun observeImport() {
        viewModel.errorLiveData.observe(viewLifecycleOwner) { handleError(it) }
        viewModel.successLiveData.observe(viewLifecycleOwner) { handleSuccess(it) }
    }

    override fun startImport(source: String) {
        viewModel.importSource(source)
    }

    override fun importSelected(onFinally: () -> Unit) {
        viewModel.groupName = groupName
        viewModel.isAddGroup = appendGroup
        viewModel.importSelect(onFinally)
    }

    override fun rowOf(index: Int, item: BookSource): ImportSourceRow {
        val local = viewModel.checkSources.getOrNull(index)
        val showLocate = canLocate && enableLocate && local != null
        return ImportSourceRow(
            name = item.bookSourceName,
            comment = if (showComment) {
                item.bookSourceComment?.takeIf { it.isNotBlank() }
            } else {
                null
            },
            badge = when {
                local == null -> ImportSourceBadge.New
                item.lastUpdateTime > local.lastUpdateTime -> ImportSourceBadge.Update
                else -> ImportSourceBadge.Existing
            },
            checked = viewModel.selectStatus.getOrNull(index) == true,
            canLocate = showLocate,
        )
    }

    override fun parseItem(code: String): BookSource? = GSON.fromJsonObject<BookSource>(code).getOrNull()

    override fun onItemEdited(index: Int, item: BookSource) {
        viewModel.allSources[index] = item
        refresh()
    }

    override fun onLocate(index: Int) {
        val source = viewModel.checkSources.getOrNull(index) ?: return
        AppLog.put("点击定位图标: url=${source.bookSourceUrl}, name=${source.bookSourceName}")
        startActivity<BookSourceActivity> {
            putExtra("locateSourceUrl", source.bookSourceUrl)
            putExtra("locateSourceName", source.bookSourceName)
        }
        dismissAllowingStateLoss()
    }

    @Composable
    override fun ImportTitleActions() {
        val groupTitle = groupName?.takeIf { it.isNotBlank() }?.let { name ->
            val label = stringResource(R.string.diy_edit_source_group_title, name)
            if (appendGroup) "+$label" else label
        } ?: stringResource(R.string.diy_source_group)

        val menuActions = listOfNotNull(
            ImportMenuAction(text = groupTitle, onClick = { showGroupDialog = true }),
            ImportMenuAction(
                text = stringResource(R.string.select_new_source),
                onClick = ::selectNewSources,
            ),
            ImportMenuAction(
                text = stringResource(R.string.select_update_source),
                onClick = ::selectUpdateSources,
            ),
            ImportMenuAction(
                text = stringResource(R.string.keep_original_name),
                checked = keepName,
                onClick = ::toggleKeepName,
            ),
            ImportMenuAction(
                text = stringResource(R.string.keep_group),
                checked = keepGroup,
                onClick = ::toggleKeepGroup,
            ),
            ImportMenuAction(
                text = stringResource(R.string.keep_enable),
                checked = keepEnable,
                onClick = ::toggleKeepEnable,
            ),
            ImportMenuAction(
                text = stringResource(R.string.show_source_comment),
                checked = showComment,
                onClick = ::toggleShowComment,
            ),
            if (canLocate) {
                ImportMenuAction(
                    text = stringResource(R.string.enable_locate),
                    checked = enableLocate,
                    onClick = ::toggleEnableLocate,
                )
            } else {
                null
            },
        )

        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more))
            }
            ImportSourceOverflowMenu(
                expanded = menuExpanded,
                onExpandedChange = { menuExpanded = it },
                actions = menuActions,
            )
        }
    }

    @Composable
    override fun ImportOverlays() {
        if (showGroupDialog) {
            // 分组名要读一次数据库（AppDatabase 开了允许主线程查询）。上层重组时都会重进
            // 这里，所以按「弹窗开一次」的生命周期缓存住，别每帧查一遍
            val groups = remember { appDb.bookSourceDao.allGroups() }
            ImportGroupDialog(
                groups = groups,
                onConfirm = { name, append ->
                    groupName = name
                    appendGroup = append
                    showGroupDialog = false
                },
                onDismissRequest = { showGroupDialog = false },
            )
        }
    }

    /** 只勾「本地没有」的那些行（旧版「选择新增源」的语义） */
    private fun selectNewSources() {
        val target = !viewModel.isSelectAllNew
        viewModel.newSourceStatus.forEachIndexed { index, isNew ->
            if (isNew) viewModel.selectStatus[index] = target
        }
        refresh()
    }

    /** 只勾「本地有但更新」的那些行 */
    private fun selectUpdateSources() {
        val target = !viewModel.isSelectAllUpdate
        viewModel.updateSourceStatus.forEachIndexed { index, isUpdate ->
            if (isUpdate) viewModel.selectStatus[index] = target
        }
        refresh()
    }

    private fun toggleKeepName() {
        keepName = !keepName
        putPrefBoolean(PreferKey.importKeepName, keepName)
    }

    private fun toggleKeepGroup() {
        keepGroup = !keepGroup
        putPrefBoolean(PreferKey.importKeepGroup, keepGroup)
    }

    private fun toggleKeepEnable() {
        keepEnable = !keepEnable
        AppConfig.importKeepEnable = keepEnable
    }

    private fun toggleShowComment() {
        showComment = !showComment
        AppConfig.importShowComment = showComment
        refresh()
    }

    private fun toggleEnableLocate() {
        enableLocate = !enableLocate
        refresh()
    }
}
