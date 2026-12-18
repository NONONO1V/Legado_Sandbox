package io.legado.app.ui.book.source.debug

import android.os.Bundle
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.ui.qrcode.QrCodeResult
import io.legado.app.ui.sourcedebug.SourceDebugAction
import io.legado.app.ui.sourcedebug.SourceDebugHelpChip
import io.legado.app.ui.sourcedebug.SourceDebugHelpSection
import io.legado.app.ui.sourcedebug.SourceDebugScreen
import io.legado.app.ui.widget.dialog.TextDialog
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.showHelp
import io.legado.app.utils.toastOnUi

/**
 * 书源调试。
 *
 * 已迁到 Compose：界面与 [io.legado.app.ui.rss.source.debug.RssSourceDebugActivity]
 * 共用 [SourceDebugScreen] / [io.legado.app.ui.sourcedebug.SourceDebugModel]，
 * 这里只剩三件必须 Activity 出面的事：扫码结果、源码弹窗、帮助文档。
 *
 * 顺带清掉的旧件：`ActivitySourceDebugBinding`、`R.menu.book_source_debug`、
 * `SearchView`、`RotateLoading`、`BookSourceDebugAdapter`、`LogFindBar`、`item_log.xml`。
 * 两个调试页是这套 View 日志组件仅有的消费者，所以可以整组删除。
 *
 * 与旧版的一处差别：扫码入口从顶栏常驻图标挪进溢出菜单（项目没有 FAB / 扫码图标的
 * `Sh*` 原语，不为此新造自绘浮层）；其余菜单顺序保持不变。
 */
class BookSourceDebugActivity : BaseComposeActivity() {

    private val viewModel by viewModels<BookSourceDebugModel>()

    private val qrCodeResult = registerForActivityResult(QrCodeResult()) { result ->
        if (result != null) {
            viewModel.setQuery(result)
            if (!viewModel.startDebug(result)) {
                toastOnUi(R.string.source_debug_no_source)
            }
        }
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        viewModel.init(intent.getStringExtra("key"))
    }

    @Composable
    override fun ComposeContent() {
        val focusManager = LocalFocusManager.current

        fun submit(key: String) {
            focusManager.clearFocus()
            if (!viewModel.startDebug(key)) {
                toastOnUi(R.string.source_debug_no_source)
            }
        }

        val actions = listOf(
            SourceDebugAction(stringResource(R.string.scan_qr_code)) {
                qrCodeResult.launch(null)
            },
            SourceDebugAction(stringResource(R.string.search_src)) {
                showSource(10, R.string.search_src)
            },
            SourceDebugAction(stringResource(R.string.boo_src)) {
                showSource(20, R.string.boo_src)
            },
            SourceDebugAction(stringResource(R.string.toc_src)) {
                showSource(30, R.string.toc_src)
            },
            SourceDebugAction(stringResource(R.string.content_src)) {
                showSource(40, R.string.content_src)
            },
            SourceDebugAction(stringResource(R.string.refresh_explore)) {
                viewModel.clearLogs()
                viewModel.refreshKinds()
                viewModel.openHelp()
            },
        )

        SourceDebugScreen(
            model = viewModel,
            title = stringResource(R.string.debug_source),
            searchHint = stringResource(R.string.search_book_key),
            actions = actions,
            onBackClick = { finish() },
            onSubmit = { key -> submit(key) },
            onHelpClick = { showHelp("debugHelp") },
            kindSelectorTitle = stringResource(R.string.source_debug_select_explore),
            helpContent = { scope ->
                val myWord = viewModel.bookSource?.ruleSearch?.checkKeyWord
                    ?.takeIf { it.isNotBlank() }
                    ?: "我的"
                SourceDebugHelpSection(
                    label = stringResource(R.string.source_debug_tip_search),
                    chips = listOf(
                        SourceDebugHelpChip(text = myWord, onClick = { scope.submit(myWord) }),
                        SourceDebugHelpChip(text = "系统", onClick = { scope.submit("系统") }),
                    ),
                )
                val kindText = scope.state.kindText.ifEmpty { "系统::http://xxx" }
                SourceDebugHelpSection(
                    label = stringResource(R.string.source_debug_tip_explore),
                    chips = listOf(
                        SourceDebugHelpChip(
                            text = kindText,
                            onClick = { scope.submit(kindText) },
                            onLongClick = if (scope.state.kinds.isNotEmpty()) {
                                scope.openKindSelector
                            } else {
                                null
                            },
                        ),
                    ),
                )
                SourceDebugHelpSection(
                    label = stringResource(R.string.source_debug_tip_info),
                    chips = listOf(
                        SourceDebugHelpChip(
                            text = "https://m.qidian.com/book/1015609210",
                            onClick = { scope.submit("https://m.qidian.com/book/1015609210") },
                        ),
                    ),
                )
                SourceDebugHelpSection(
                    label = stringResource(R.string.source_debug_tip_toc),
                    chips = listOf(
                        SourceDebugHelpChip(
                            text = "++https://www.zhaishuyuan.com/read/30394",
                            onClick = { scope.prefix("++") },
                        ),
                    ),
                )
                SourceDebugHelpSection(
                    label = stringResource(R.string.source_debug_tip_content),
                    chips = listOf(
                        SourceDebugHelpChip(
                            text = "--https://www.zhaishuyuan.com/chapter/30394/20940996",
                            onClick = { scope.prefix("--") },
                        ),
                    ),
                )
            },
        )
    }

    /** 四份源码共用一条「还没搜过就别开空弹窗」的规则。 */
    private fun showSource(state: Int, titleRes: Int) {
        val code = viewModel.srcCode(state)
        if (code.isEmpty()) {
            toastOnUi(R.string.source_debug_no_src_code)
            return
        }
        // 旧版把字面量 "html" 当弹窗标题，这里改成对应的菜单文案
        showDialogFragment(TextDialog(getString(titleRes), code))
    }
}
