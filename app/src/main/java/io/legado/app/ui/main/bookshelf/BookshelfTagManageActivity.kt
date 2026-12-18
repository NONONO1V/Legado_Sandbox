package io.legado.app.ui.main.bookshelf

import android.os.Bundle
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.legado.app.base.BaseComposeActivity

/**
 * 书架标签管理宿主 Activity。
 *
 * 传入 `groupId`（LongExtra）指定要聚焦的分组。
 *
 * Sandbox 迁移试点：原先这里只是为了托管一个 ComposeView 而保留了 XML 布局
 * （activity_bookshelf_tag_manage.xml）与 viewBinding，是混合期的过渡写法。
 * 现在改为继承 [BaseComposeActivity]，由基类统一完成主题初始化、系统栏、
 * 背景图与 edge-to-edge，本类只负责 ViewModel 与 [ComposeContent]，
 * 页面上不再残留任何 View 层产物。
 */
class BookshelfTagManageActivity : BaseComposeActivity() {

    private val viewModel: BookshelfTagManageViewModel by viewModels()

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        val focusGroupId = intent.getLongExtra("groupId", -1L)
        viewModel.setFocusGroupId(focusGroupId)
    }

    @Composable
    override fun ComposeContent() {
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()
        BookshelfTagManageScreen(
            state = uiState,
            callbacks = BookshelfTagManageCallbacks(
                onBack = ::finish,
                onShowAddTagDialog = viewModel::showAddTagDialog,
                onAddTags = viewModel::addTags,
                onTagVisibilityChange = viewModel::setTagVisible,
                onManageBooks = viewModel::startManageBooks,
                onRequestDelete = viewModel::confirmDeleteTag,
                onConfirmDelete = viewModel::executeDeleteTag,
                onDismissDialog = viewModel::dismissDialog,
                onSaveAssignment = viewModel::saveAssignment,
                onRequestRename = viewModel::confirmRenameTag,
                onRenameTag = viewModel::executeRenameTag,
                onReorderTags = viewModel::reorderTags,
                onShowSmartTagDialog = viewModel::showSmartTagDialog,
                onSmartTagsEnabledChange = viewModel::setSmartTagsEnabled,
                onSmartTagEnabledChange = viewModel::setSmartTagEnabled,
            ),
        )
    }
}
