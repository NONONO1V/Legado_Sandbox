package io.legado.app.ui.widget.recycler

import android.content.Context
import android.util.AttributeSet
import android.view.View
import androidx.viewbinding.ViewBinding
import android.widget.FrameLayout
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import io.legado.app.R
import io.legado.app.ui.shwidget.LoadMoreFooter
import io.legado.app.ui.theme.LegadoTheme

/**
 * 漫画页 RecyclerView footer 的兼容壳。
 *
 * 公开方法与宿主挂载方式保持不变（`ReadMangaActivity` 仍然 `addFooterView`），
 * 可见界面交给 [LoadMoreFooter] 这一份口径。组合外状态由本类持有，
 * `setContent` 只读状态、回调写回，因此不依赖组合生命周期。
 */
@Suppress("unused")
class LoadMoreView(context: Context, attrs: AttributeSet? = null) : FrameLayout(context, attrs) {
    private var loadingState by mutableStateOf(false)
    private var moreState by mutableStateOf(true)
    private var messageState by mutableStateOf<String?>(null)
    private var errorTextState by mutableStateOf<String?>(null)
    private var errorState by mutableStateOf(false)
    private var errorMsg = ""

    private var onClickListener: OnClickListener? = null

    val isLoading get() = loadingState
    val hasMore get() = moreState

    /**
     * `RecyclerAdapter.addFooterView` 收的是 `(parent) -> ViewBinding`，
     * 只取 `binding.root` 当 footer 用。这里保留这个契约，省掉专属布局文件。
     */
    val footerBinding: ViewBinding = object : ViewBinding {
        override fun getRoot(): View = this@LoadMoreView
    }

    init {
        super.setOnClickListener { onClickListener?.onClick(it) }
        addView(
            ComposeView(context).apply {
                setContent {
                    LegadoTheme {
                        LoadMoreFooter(
                            isLoading = loadingState,
                            hasMore = moreState,
                            message = messageState,
                            isError = errorState,
                            errorText = errorTextState,
                            onClick = { onClickListener?.onClick(this@LoadMoreView) },
                        )
                    }
                }
            },
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT),
        )
    }

    override fun setOnClickListener(l: OnClickListener?) {
        this.onClickListener = l
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        layoutParams.width = LayoutParams.MATCH_PARENT
    }

    fun startLoad() {
        errorState = false
        errorTextState = null
        loadingState = true
    }

    fun stopLoad() {
        loadingState = false
    }

    fun hasMore() {
        errorMsg = ""
        moreState = true
        startLoad()
    }

    fun noMore(msg: String? = null) {
        stopLoad()
        errorMsg = ""
        errorState = false
        errorTextState = null
        moreState = false
        messageState = msg ?: context.getString(R.string.bottom_line)
    }

    fun error(msg: String?, text: String = "") {
        stopLoad()
        moreState = false
        errorMsg = msg ?: ""
        val fallback = context.getString(
            R.string.error_load_msg,
            context.getString(R.string.error_view_detail),
        )
        val shown = text.ifEmpty { fallback }
        errorTextState = shown
        messageState = errorMsg.ifBlank { shown }
        errorState = true
    }
}
