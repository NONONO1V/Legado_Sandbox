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
import io.legado.app.data.entities.RssSource
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.rss.source.manage.RssSourceActivity
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.startActivity
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert

/**
 * 导入订阅源弹窗。
 *
 * 骨架与状态机在 [BaseImportSourceDialog]。取名 `sourceName`、备注 `sourceComment`
 * （受「显示书源备注」开关）、按 `lastUpdateTime` 判徽标，并可定位到已有的同名源。
 *
 * 顶栏菜单与书源基本一致，只少了「选择新增源 / 选择更新源」——旧版 `initMenu()` 里把这两项
 * 设成 `isVisible = false` 并注释「暂不支持」，这里直接不生成。
 */
class ImportRssSourceDialog() : BaseImportSourceDialog<RssSource>() {

    constructor(source: String, finishOnDismiss: Boolean = false) : this() {
        arguments = Bundle().apply {
            putString("source", source)
            putBoolean("finishOnDismiss", finishOnDismiss)
        }
    }

    private val viewModel by viewModels<ImportRssSourceViewModel>()

    private var menuExpanded by mutableStateOf(false)
    private var showGroupDialog by mutableStateOf(false)

    /** 导入时统一改用的分组名；null 表示不改分组 */
    private var groupName by mutableStateOf<String?>(null)
    private var appendGroup by mutableStateOf(false)

    // 菜单开关的可观察镜像，理由同书源
    private var keepName by mutableStateOf(AppConfig.importKeepName)
    private var keepGroup by mutableStateOf(AppConfig.importKeepGroup)
    private var keepEnable by mutableStateOf(AppConfig.importKeepEnable)
    private var showComment by mutableStateOf(AppConfig.importShowComment)
    private var enableLocate by mutableStateOf(false)

    override val titleRes: Int
        get() = R.string.import_rss_source

    override val items: List<RssSource>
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

    override fun rowOf(index: Int, item: RssSource): ImportSourceRow {
        val local = viewModel.checkSources.getOrNull(index)
        val showLocate = canLocate && enableLocate && local != null
        return ImportSourceRow(
            name = item.sourceName,
            comment = if (showComment) {
                item.sourceComment?.takeIf { it.isNotBlank() }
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

    override fun parseItem(code: String): RssSource? = GSON.fromJsonObject<RssSource>(code).getOrNull()

    override fun onItemEdited(index: Int, item: RssSource) {
        viewModel.allSources[index] = item
        refresh()
    }

    override fun onLocate(index: Int) {
        val source = viewModel.checkSources.getOrNull(index) ?: return
        AppLog.put("点击定位订阅源图标: url=${source.sourceUrl}, name=${source.sourceName}")
        startActivity<RssSourceActivity> {
            putExtra("locateSourceUrl", source.sourceUrl)
            putExtra("locateSourceName", source.sourceName)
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
            // 同书源：分组查询按弹窗一次生命周期缓存，避免每次重组查一遍数据库
            val groups = remember { appDb.rssSourceDao.allGroups() }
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
