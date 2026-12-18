package io.legado.app.ui.book.read.dialog

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.legado.app.R
import io.legado.app.ui.widget.components.M3ChoiceDialog
import io.legado.app.ui.shwidget.ConfirmDialog

/**
 * 阅读页的弹层状态与宿主渲染。
 *
 * 状态与业务逻辑分离：**状态**是纯数据（本文件），**业务**（协程、数据库、跳转）仍留在
 * `ReadBookActivity`，通过 [ReadBookDialogState] 的回调字段挂回去。这样弹层可以整体搬进
 * Compose，而不必把 Activity 的协程作用域、ViewModel 一起搬进来。
 *
 * 为什么不用 `AlertDialog` 句柄那套命令式写法：`alert{}` 返回的实例只用于 [syncDialogDismiss]
 * 这一个用途，状态化之后「关掉弹窗」就是一次状态写入，不需要跨线程持有对话框引用。
 */
sealed interface ReadBookDialogState {

    /** 恢复跳转前进度确认（原 `restoreLastBookProcess` 的 alert） */
    data class RestoreLastProcess(
        val title: String,
        val message: String,
        val onConfirm: () -> Unit,
        val onCancel: () -> Unit,
    ) : ReadBookDialogState

    /** 章节付费确认（原 `payAction` 的 alert）。[message] 是章节名 */
    data class ChapterPay(
        val title: String,
        val message: String,
        val onConfirm: () -> Unit,
    ) : ReadBookDialogState

    /** 云端进度确认（原 `sureSyncProgress` / `sureNewProgress` 的 alert）。[confirmText] 两处不同文案 */
    data class SyncProgress(
        val title: String,
        val message: String,
        val confirmText: String,
        val onConfirm: () -> Unit,
    ) : ReadBookDialogState

    /** 跳章确认（原 `confirmSkipChapter` 的 alert） */
    data class SkipChapter(
        val title: String,
        val message: String,
        val onConfirm: () -> Unit,
        val onCancel: () -> Unit,
    ) : ReadBookDialogState

    /** 章节链接长按：是否用浏览器打开 */
    data class OpenChapterLinkInBrowser(
        val title: String,
        val message: String,
        val onConfirm: () -> Unit,
        val onCancel: () -> Unit,
    ) : ReadBookDialogState

    /** 加书架确认（在 `finish()` 里，退出阅读页前） */
    data class AddToBookshelf(
        val title: String,
        val message: String,
        val onConfirm: () -> Unit,
        val onCancel: () -> Unit,
    ) : ReadBookDialogState

    /** 图片样式单选（原 `selector`） */
    data class ImageStyle(
        val title: String,
        val options: List<String>,
        val selectedIndex: Int,
        val onSelect: (Int) -> Unit,
    ) : ReadBookDialogState
}

/**
 * 弹层渲染宿主。[state] 为 null 时不渲染任何东西。
 *
 * 取消 / 点外部 / 返回键三态统一走各state 的 `onCancel`——原先 `noButton{}` 与
 * `onCancelled{}` 在这两处本来就是同一个效果（都清理同一份状态），Compose 的 [ConfirmDialog]
 * 不区分「取消按钮」与「点外部」，故合并。这是行为归一，不是纯搬迁。
 */
@Composable
fun ReadBookDialogHost(
    state: ReadBookDialogState?,
    onDismiss: () -> Unit,
) {
    when (state) {
        null -> Unit

        is ReadBookDialogState.RestoreLastProcess -> ConfirmDialog(
            title = state.title,
            text = state.message,
            confirmText = yesText(),
            onConfirm = state.onConfirm,
            onDismissRequest = {
                state.onCancel()
                onDismiss()
            },
        )

        is ReadBookDialogState.ChapterPay -> ConfirmDialog(
            title = state.title,
            text = state.message,
            confirmText = yesText(),
            onConfirm = state.onConfirm,
            onDismissRequest = onDismiss,
        )

        is ReadBookDialogState.SyncProgress -> ConfirmDialog(
            title = state.title,
            text = state.message,
            confirmText = state.confirmText,
            onConfirm = state.onConfirm,
            onDismissRequest = onDismiss,
        )

        is ReadBookDialogState.SkipChapter -> ConfirmDialog(
            title = state.title,
            text = state.message,
            confirmText = yesText(),
            onConfirm = state.onConfirm,
            onDismissRequest = {
                state.onCancel()
                onDismiss()
            },
        )

        is ReadBookDialogState.OpenChapterLinkInBrowser -> ConfirmDialog(
            title = state.title,
            text = state.message,
            confirmText = confirmLabel(),
            onConfirm = state.onConfirm,
            onDismissRequest = {
                state.onCancel()
                onDismiss()
            },
        )

        is ReadBookDialogState.AddToBookshelf -> ConfirmDialog(
            title = state.title,
            text = state.message,
            confirmText = yesText(),
            onConfirm = state.onConfirm,
            onDismissRequest = {
                state.onCancel()
                onDismiss()
            },
        )

        is ReadBookDialogState.ImageStyle -> M3ChoiceDialog(
            title = state.title,
            options = state.options,
            selectedIndex = state.selectedIndex,
            onSelect = {
                state.onSelect(it)
                onDismiss()
            },
            onDismissRequest = onDismiss,
        )
    }
}

/**
 * `alert{ yesButton{} }` 的按钮文案是 `@string/yes`，`okButton{}` 是 `@android:string/ok`。
 * 这里复刻这个差异——同一个阅读页里两种按钮并存，不能一律改成「确定」。
 */
@Composable
private fun yesText(): String = stringResource(R.string.yes)

@Composable
private fun confirmLabel(): String = stringResource(R.string.confirm)
