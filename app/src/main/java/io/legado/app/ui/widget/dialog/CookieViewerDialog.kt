package io.legado.app.ui.widget.dialog

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.viewModels
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.utils.toastOnUi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Refresh

private const val DialogWidthRatio = 0.9f
private const val DialogMaxHeightRatio = 0.8f
private val DialogMaxWidth = 560.dp
private const val KEY_URL = "url"

/**
 * Cookie 查看弹窗（Compose）。
 *
 * 用于查看指定 URL 的 Cookie，可在书源编辑、RSS 阅读、内置浏览器等处复用。
 * 原来是 `BaseDialogFragment(dialog_recycler_view.xml)` + AppCompat Toolbar 菜单 +
 * `RecyclerAdapter<ItemCookieBinding>`，现在外壳换成 [FragmentDialogSurface]，
 * 列表改成可滚动、可长按选中的文本列；两处菜单项改为标题栏操作图标。
 *
 * 取数逻辑仍在 [CookieViewerViewModel]：HTTP 层 `CookieStore` 与 WebView 层
 * `CookieManager` 各自按 `;` 拆分，两层之间插一个空行，结果写进同一个 LiveData。
 * 项目没引 `runtime-livedata`，沿用 `CrashLogsDialog` 的 `DisposableEffect` + `Observer`
 * 口径；刷新时递增 `refreshKey` 重新触发 `loadCookies`。
 *
 * 与旧版的两处收敛：`url` 改走 arguments，进程重建后不会退化成空串；无 Cookie 时
 * 不再往列表里塞硬编码中文，改由 UI 显示现成的 `empty` 文案。
 */
class CookieViewerDialog() : BaseComposeDialogFragment() {

    constructor(url: String) : this() {
        arguments = Bundle().apply {
            putString(KEY_URL, url)
        }
    }

    private val viewModel by viewModels<CookieViewerViewModel>()

    private val url: String get() = arguments?.getString(KEY_URL).orEmpty()

    override fun onStart() {
        super.onStart()
        setupFragmentDialogWindow()
    }

    @Composable
    override fun ComposeDialogContent() {
        val context = LocalContext.current
        val lifecycleOwner = LocalLifecycleOwner.current
        var cookies by remember { mutableStateOf(emptyList<String>()) }
        var refreshKey by remember { mutableIntStateOf(0) }
        val targetUrl = this@CookieViewerDialog.url

        DisposableEffect(viewModel, lifecycleOwner, targetUrl, refreshKey) {
            val liveData = viewModel.loadCookies(targetUrl)
            val observer = Observer<List<String>> { cookies = it }
            liveData.observe(lifecycleOwner, observer)
            onDispose { liveData.removeObserver(observer) }
        }

        FragmentDialogSurface(
            onDismiss = { this@CookieViewerDialog.dismissAllowingStateLoss() },
            widthFraction = DialogWidthRatio,
            maxWidth = DialogMaxWidth,
            maxHeightFraction = DialogMaxHeightRatio,
            title = stringResource(R.string.view_cookie),
            titleActions = {
                IconButton(onClick = { refreshKey++ }) {
                    Icon(imageVector = Icons.Outlined.Refresh, contentDescription = stringResource(R.string.refresh))
                }
                IconButton(onClick = {
                        val clipboard = context.getSystemService(
                            Context.CLIPBOARD_SERVICE,
                        ) as ClipboardManager
                        val allCookies = cookies.joinToString("\n")
                        clipboard.setPrimaryClip(ClipData.newPlainText("Cookies", allCookies))
                        context.toastOnUi(R.string.copy_complete)
                    }) {
                    Icon(imageVector = Icons.Outlined.ContentCopy, contentDescription = stringResource(R.string.copy_all))
                }
            },
        ) {
            SelectionContainer {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                ) {
                    if (cookies.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 96.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.empty),
                                style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                            )
                        }
                    } else {
                        cookies.forEach { cookie ->
                            if (cookie.isEmpty()) {
                                // 两层 Cookie 之间的分隔空行，保留旧版的间隔
                                Spacer(modifier = Modifier.height(AppSpacing.md))
                            } else {
                                Text(
                                    text = cookie,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontFamily = LocalAppFonts.current.mono,
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = AppSpacing.xs),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
