package io.legado.app.ui.rss.source.debug

import android.os.Bundle
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.ui.sourcedebug.SourceDebugAction
import io.legado.app.ui.sourcedebug.SourceDebugHelpChip
import io.legado.app.ui.sourcedebug.SourceDebugHelpSection
import io.legado.app.ui.sourcedebug.SourceDebugScreen
import io.legado.app.ui.widget.dialog.BottomWebViewDialog
import io.legado.app.ui.widget.dialog.TextDialog
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.toastOnUi

/**
 * 订阅源调试。
 *
 * 与书源调试共用 [SourceDebugScreen] / [io.legado.app.ui.sourcedebug.SourceDebugModel]，
 * 这里只剩源码弹窗、四个 `BottomWebViewDialog` 预览入口与订阅源特有的帮助面板。
 *
 * `BottomWebViewDialog` 保持原样：它是 `BottomSheetDialogFragment`，书源 JS 经 `upConfig`
 * 调 `BottomSheetBehavior` 的对外契约，不在这次 Compose 收口范围内。
 */
class RssSourceDebugActivity : BaseComposeActivity() {

    private val viewModel by viewModels<RssSourceDebugModel>()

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
            SourceDebugAction(stringResource(R.string.list_src)) {
                showSource(10, R.string.list_src)
            },
            SourceDebugAction(stringResource(R.string.content_src)) {
                showSource(20, R.string.content_src)
            },
            SourceDebugAction(stringResource(R.string.preview_source_url)) {
                showPreview(R.string.preview_title_source_url, null)
            },
            SourceDebugAction(stringResource(R.string.preview_start_page)) {
                showPreview(R.string.preview_title_start_page, viewModel.srcCode(10))
            },
            SourceDebugAction(stringResource(R.string.preview_description)) {
                showPreview(R.string.preview_title_description, viewModel.srcCode(10))
            },
            SourceDebugAction(stringResource(R.string.preview_content)) {
                showPreview(R.string.preview_title_content, viewModel.srcCode(20))
            },
        )

        SourceDebugScreen(
            model = viewModel,
            title = stringResource(R.string.debug_source),
            searchHint = stringResource(R.string.search_book_key),
            actions = actions,
            onBackClick = { finish() },
            onSubmit = { key -> submit(key) },
            kindSelectorTitle = stringResource(R.string.source_debug_select_sort),
            helpContent = { scope ->
                SourceDebugHelpSection(
                    label = stringResource(R.string.source_debug_tip_search),
                    chips = listOf(
                        SourceDebugHelpChip(text = "我的", onClick = { scope.submit("我的") }),
                        SourceDebugHelpChip(text = "系统", onClick = { scope.submit("系统") }),
                    ),
                )
                val kindText = scope.state.kindText.ifEmpty { "系统::http://xxx" }
                SourceDebugHelpSection(
                    label = stringResource(R.string.source_debug_tip_sort),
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
                    label = stringResource(R.string.source_debug_tip_rss_content),
                    chips = listOf(
                        SourceDebugHelpChip(
                            text = "https://m.qidian.com/book/1015609210",
                            onClick = { scope.submit("https://m.qidian.com/book/1015609210") },
                        ),
                    ),
                )
            },
        )
    }

    private fun showSource(state: Int, titleRes: Int) {
        val code = viewModel.srcCode(state)
        if (code.isEmpty()) {
            toastOnUi(R.string.source_debug_no_src_code)
            return
        }
        showDialogFragment(TextDialog(getString(titleRes), code))
    }

    /** 预览源 URL / 启动页 / 描述规则 / 内容页，四个入口只差标题与 HTML。 */
    private fun showPreview(titleRes: Int, html: String?) {
        val sourceUrl = viewModel.sourceUrl() ?: return
        showDialogFragment(
            BottomWebViewDialog(
                sourceKey = sourceUrl,
                bookType = 0,
                url = sourceUrl,
                html = html,
                title = getString(R.string.preview_title_format, getString(titleRes)),
            ),
        )
    }
}
