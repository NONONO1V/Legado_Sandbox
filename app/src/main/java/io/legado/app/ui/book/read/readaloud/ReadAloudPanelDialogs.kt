package io.legado.app.ui.book.read.readaloud

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.legado.app.R
import io.legado.app.ui.widget.components.M3ChoiceDialog
import io.legado.app.ui.shwidget.TextInputDialog

/** 朗读面板里可能叠着的子弹窗。同一时刻只开一个 */
internal enum class ReadAloudTimerDialog { None, Mode, Time, Chapter }

/** 时间定时的候选分钟数，旧版 `intArrayOf(0, 5, 10, 15, 30, 60, 90, 180)` */
private val TimerMinutesOptions = intArrayOf(0, 5, 10, 15, 30, 60, 90, 180)

/**
 * 面板内定时相关子弹窗：模式单选 → 时间列表 / 章节数输入。
 *
 * 旧版前两个是 `selector()`、章节数是裸 `AlertDialog.Builder + EditText`，文案硬编码在
 * Kotlin 里；这里统一走选择对话框 / [TextInputDialog]，文案进 `strings.xml`（只做等价搬运）。
 *
 * [ReadAloudTimerDialog.Chapter] 的校验（空、非数字、超剩余章数）**不在这里做**——
 * 那要弹 toast，属于宿主能力，见 `ReadBookActivity.setReadAloudTimerByChapter`。
 */
@Composable
internal fun ReadAloudTimerDialogs(
    state: ReadAloudPanelState,
    dialog: ReadAloudTimerDialog,
    onDialogChange: (ReadAloudTimerDialog) -> Unit,
    onAction: (ReadAloudPanelAction) -> Unit,
) {
    when (dialog) {
        ReadAloudTimerDialog.None -> Unit

        ReadAloudTimerDialog.Mode -> M3ChoiceDialog(
            title = stringResource(R.string.set_timer),
            options = listOf(
                stringResource(R.string.set_timer_by_time),
                stringResource(R.string.set_timer_by_chapter),
            ),
            // 模式选择没有「当前值」，-1 表示都不勾
            selectedIndex = -1,
            onSelect = {
                onDialogChange(
                    if (it == 0) ReadAloudTimerDialog.Time else ReadAloudTimerDialog.Chapter,
                )
            },
            onDismissRequest = { onDialogChange(ReadAloudTimerDialog.None) },
        )

        ReadAloudTimerDialog.Time -> {
            // 标签在 map 里算，不能用 stringResource（那是 @Composable，非组合 lambda 里调不了）
            val context = LocalContext.current
            val labels = TimerMinutesOptions.map {
                if (it == 0) context.getString(R.string.cancel) else context.getString(R.string.timer_m, it)
            }
            M3ChoiceDialog(
                title = stringResource(R.string.set_timer_by_time),
                options = labels,
                selectedIndex = TimerMinutesOptions.indexOf(state.timerSliderValue),
                onSelect = {
                    onAction(ReadAloudPanelAction.SetTimerByMinutes(TimerMinutesOptions[it]))
                    onDialogChange(ReadAloudTimerDialog.None)
                },
                onDismissRequest = { onDialogChange(ReadAloudTimerDialog.None) },
            )
        }

        ReadAloudTimerDialog.Chapter -> TextInputDialog(
            title = stringResource(R.string.set_timer_by_chapter),
            initialValue = "",
            placeholder = stringResource(
                R.string.read_aloud_chapter_timer_hint,
                state.chapterIndex + 1,
                state.chapterTotal,
                state.remainingChapters,
            ),
            onConfirm = {
                onAction(ReadAloudPanelAction.SetTimerByChapter(it))
                onDialogChange(ReadAloudTimerDialog.None)
            },
            onDismissRequest = { onDialogChange(ReadAloudTimerDialog.None) },
        )
    }
}
