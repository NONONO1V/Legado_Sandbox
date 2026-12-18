package io.legado.app.ui.book.bookmark

import androidx.compose.material3.Button
import android.os.Bundle
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.data.appDb
import io.legado.app.data.entities.Bookmark
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.ui.theme.AppSpacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.width

private val DialogWidthRatio = 0.9f
private val DialogMaxWidth = 560.dp
private val DialogMaxHeightRatio = 0.85f

/**
 * 书签编辑（Compose）。
 *
 * 旧版 `dialog_bookmark.xml` 是整屏 FrameLayout + 居中卡片：Toolbar 标题、章节名、
 * 两个输入框，底部 Flexbox 把「删除」放左、「取消 / 确定」放右。Compose 版统一走
 * [FragmentDialogSurface]：章节名作副标题，删除按按钮 Ghost + `destructiveText`
 * 放进 `titleActions`（与 `GroupEditDialog` 的删除同一口径），底部按钮行收口到
 * 标准操作按钮。两个输入框换多行输入框，书签原文与备注都可能是多行长文本。
 *
 * 数据层不变：从 arguments 取 Parcelable 副本，确定时写回字段再 `bookmarkDao.insert`，
 * 删除时 `bookmarkDao.delete`，都放 IO 线程；`editPos >= 0` 才允许删除。删除补了一次
 * 确认弹窗 确认，避免误触直接丢书签。
 */
class BookmarkDialog() : BaseComposeDialogFragment() {

    constructor(bookmark: Bookmark, editPos: Int = -1) : this() {
        arguments = Bundle().apply {
            putInt("editPos", editPos)
            putParcelable("bookmark", bookmark)
        }
    }

    override fun onStart() {
        super.onStart()
        setupFragmentDialogWindow()
    }

    @Composable
    override fun ComposeDialogContent() {
        val args = arguments
        if (args == null) {
            LaunchedEffect(Unit) {
                this@BookmarkDialog.dismissAllowingStateLoss()
            }
            return
        }
        @Suppress("DEPRECATION")
        val bookmark = args.getParcelable<Bookmark>("bookmark")
        if (bookmark == null) {
            LaunchedEffect(Unit) {
                this@BookmarkDialog.dismissAllowingStateLoss()
            }
            return
        }

        val editPos = args.getInt("editPos", -1)
        var bookText by rememberSaveable { mutableStateOf(bookmark.bookText) }
        var content by rememberSaveable { mutableStateOf(bookmark.content) }
        var confirmDelete by rememberSaveable { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        val dismiss = { this@BookmarkDialog.dismissAllowingStateLoss() }

        FragmentDialogSurface(
            onDismiss = dismiss,
            widthFraction = DialogWidthRatio,
            maxWidth = DialogMaxWidth,
            maxHeightFraction = DialogMaxHeightRatio,
            title = stringResource(R.string.bookmark),
            subtitle = bookmark.chapterName,
            titleActions = {
                if (editPos >= 0) {
                    TextButton(
                        onClick = { confirmDelete = true },
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                    ) {
                        Text(text = stringResource(R.string.delete))
                    }
                }
            },
            buttons = {
                                TextButton(onClick = dismiss) {
                    Text(text = stringResource(R.string.cancel))
                }
                Spacer(modifier = Modifier.width(AppSpacing.sm))
                Button(onClick = {
                        bookmark.bookText = bookText
                        bookmark.content = content
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                appDb.bookmarkDao.insert(bookmark)
                            }
                            dismiss()
                        }
                    }) {
                    Text(text = stringResource(R.string.confirm))
                }
            },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                OutlinedTextField(value = bookText, onValueChange = { bookText = it }, modifier = Modifier.fillMaxWidth(), placeholder = { Text(text = stringResource(R.string.content)) })
                Spacer(modifier = Modifier.height(AppSpacing.md))
                OutlinedTextField(value = content, onValueChange = { content = it }, modifier = Modifier.fillMaxWidth(), placeholder = { Text(text = stringResource(R.string.note_content)) })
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
                                scope.launch {
                                withContext(Dispatchers.IO) {
                                appDb.bookmarkDao.delete(bookmark)
                                }
                                dismiss()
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
}
