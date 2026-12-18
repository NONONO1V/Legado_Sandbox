package io.legado.app.ui.browser

import android.net.Uri

/**
 * 内置浏览器页的可画状态。
 *
 * WebView 本体、前进后退历史、全屏视频 View 都留在宿主的稳定 View 容器里，
 * 这里只放顶栏、进度条与弹窗需要的状态；[WebViewActivity.sessionShowWebLog]
 * 是进程内静态开关，切完同步写回这里。
 */
data class WebUiState(
    val title: String = "",
    val subtitle: String? = null,
    /** 0..100，100 时进度条离场。 */
    val progress: Int = 0,
    val progressVisible: Boolean = true,
    /** 按钮全屏与网页全屏视频都隐藏顶栏。 */
    val topBarVisible: Boolean = true,
    val showWebLog: Boolean = false,
    val hasSource: Boolean = false,
    val sourceName: String = "",
    val dialog: WebDialog? = null,
)

/** 声明式弹窗：旧版 `selector` / `alert` / 系统 AlertDialog / longSnackbar 全收口到这里。 */
sealed interface WebDialog {
    /** 页内查找输入框。 */
    data object QueryContent : WebDialog

    /** 删除书源前的确认。 */
    data object DeleteSource : WebDialog

    /** 非 http(s) 链接跳转外部应用前的确认。 */
    data class OpenExternal(val url: Uri) : WebDialog

    /** 网页触发下载前的确认，标题显示文件名。 */
    data class DownloadFile(val url: String, val fileName: String) : WebDialog

    /** 长按网页图片：保存到已选目录 / 另选目录。 */
    data class SaveImage(val webPic: String) : WebDialog
}

/**
 * 平台动作回调表。Compose 侧不碰 WebView / ActivityResult / Fragment 弹窗，
 * 一律回到宿主执行；[onDismissDialog] 由宿主在确认动作里显式调用（不自动关窗）。
 */
data class WebActions(
    val onBack: () -> Unit,
    val onRefresh: () -> Unit,
    val onConfirm: () -> Unit,
    val onOpenInBrowser: () -> Unit,
    val onCopyUrl: () -> Unit,
    val onViewCookie: () -> Unit,
    val onToggleFullScreen: () -> Unit,
    val onShowWebLogChange: (Boolean) -> Unit,
    val onQueryContent: () -> Unit,
    val onDisableSource: () -> Unit,
    /** 打开「删除源」确认弹窗。 */
    val onDeleteSource: () -> Unit,
    /** 确认弹窗里的确认按钮：真正删源。 */
    val onDeleteSourceConfirm: () -> Unit,
    val onSearchInPage: (String) -> Unit,
    val onOpenExternal: (Uri) -> Unit,
    val onDownloadFile: (String, String) -> Unit,
    val onSaveImage: (String) -> Unit,
    val onSelectSaveFolder: () -> Unit,
    val onDismissDialog: () -> Unit,
)
