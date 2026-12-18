package io.legado.app.ui.book.info.edit

import android.net.Uri
import android.os.Bundle
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.legado.app.base.BaseComposeActivity
import io.legado.app.ui.book.changecover.ChangeCoverDialog
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.utils.FileUtils
import io.legado.app.utils.MD5Utils
import io.legado.app.utils.externalFiles
import io.legado.app.utils.inputStream
import io.legado.app.utils.readUri
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.toastOnUi
import splitties.init.appCtx
import java.io.FileOutputStream

/**
 * 编辑书名 / 作者 / 类型 / 封面 / 简介。
 *
 * 已迁到 Compose：表单在 [BookInfoEditScreen]，输入框原文与实体解析在
 * [BookInfoEditViewModel] 的 `StateFlow<BookInfoEditUiState>` 分层。这里只剩三件
 * 必须 Activity 出面的事：选本地封面图（含把 Uri 复制进 `covers/`）、开
 * [ChangeCoverDialog]、保存成功后 `setResult` 并关闭。
 *
 * 顺带清掉的旧件：`ActivityBookInfoEditBinding`、`R.menu.book_info_edit`、
 * `NoChildScrollNestedScrollView` 与五个 `TextInputLayout`、`AppCompatSpinner`、
 * 三个 `StrokeTextView`、以及手写的 `setOnApplyWindowInsetsListenerCompat`。
 *
 * 与旧版的一处差别：顶栏那个「保存」菜单项改成常驻图标按钮（菜单里本来只有这一项）；
 * 三个封面操作按钮从描边文字换成按钮小号变体并放进 `FlowRow`，窄屏不再挤出边界。
 */
class BookInfoEditActivity :
    BaseComposeActivity(),
    ChangeCoverDialog.CallBack {

    private val viewModel by viewModels<BookInfoEditViewModel>()

    private val selectCover = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            coverChangeTo(uri)
        }
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        viewModel.loadBook(intent.getStringExtra("bookUrl"))
    }

    @Composable
    override fun ComposeContent() {
        val state by viewModel.uiState.collectAsStateWithLifecycle()

        BookInfoEditScreen(
            state = state,
            onNameChange = viewModel::onNameChange,
            onAuthorChange = viewModel::onAuthorChange,
            onTypeChange = viewModel::onTypeChange,
            onCoverUrlChange = viewModel::onCoverUrlChange,
            onIntroChange = viewModel::onIntroChange,
            onSelectCoverClick = {
                selectCover.launch {
                    mode = HandleFileContract.IMAGE
                }
            },
            onChangeCoverSourceClick = {
                showDialogFragment(ChangeCoverDialog(state.name, state.author))
            },
            onRefreshCoverClick = viewModel::refreshCover,
            onSaveClick = {
                viewModel.save {
                    setResult(RESULT_OK)
                    finish()
                }
            },
            onBackClick = { finish() },
        )
    }

    override fun coverChangeTo(coverUrl: String) {
        viewModel.applyCoverUrl(coverUrl)
    }

    /** 本地图片：先把 Uri 内容复制进 `covers/`，再按绝对路径交给 ViewModel。 */
    private fun coverChangeTo(uri: Uri) {
        if (uri.scheme?.lowercase() in listOf("http", "https")) {
            coverChangeTo(uri.toString())
            return
        }
        readUri(uri) { fileDoc, inputStream ->
            runCatching {
                inputStream.use {
                    var file = this.externalFiles
                    val suffix = if (fileDoc.name.contains(".9.png", true)) {
                        ".9.png"
                    } else {
                        "." + fileDoc.name.substringAfterLast(".")
                    }
                    val fileName = uri.inputStream(this).getOrThrow().use {
                        MD5Utils.md5Encode(it) + suffix
                    }
                    file = FileUtils.createFileIfNotExist(file, "covers", fileName)
                    FileOutputStream(file).use { outputStream ->
                        inputStream.copyTo(outputStream)
                    }
                    coverChangeTo(file.absolutePath)
                }
            }.onFailure {
                appCtx.toastOnUi(it.localizedMessage)
            }
        }
    }
}
