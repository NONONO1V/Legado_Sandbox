package io.legado.app.ui.rss.read

/**
 * 阅读页的可画状态。
 *
 * WebView 自身的东西（历史、缓存模式、JS 桥）不进这里——它们只在宿主里被读写；
 * 这里只放顶栏、进度线、页内查找栏需要重画的那几项。
 *
 * @param title 顶栏标题：`upTitleData` 与网页 `onPageFinished` 都会改写
 * @param topBarVisible 网页全屏视频播放时收起顶栏（对齐旧版把 `ll_view` 置 INVISIBLE）
 * @param isFavorite 当前文章是否已收藏，决定收藏按钮的取色与菜单文案
 * @param ttsPlaying 朗读中，决定朗读菜单项的文案
 * @param canLogin 源配了 `loginUrl` 才显示「登录」，旧版在 `onMenuOpened` 里现算
 * @param progress 网页加载进度 0-100（只在 [progressVisible] 时画）
 * @param findBarVisible 页内查找栏展开
 * @param findQuery 查找输入框内容；输入即写回宿主，提交/上下条都要读它
 * @param findCountText 「当前 / 总数」或「无结果」，由 JS 回调写入
 */
data class ReadRssUiState(
    val title: String = "",
    val topBarVisible: Boolean = true,
    val isFavorite: Boolean = false,
    val ttsPlaying: Boolean = false,
    val canLogin: Boolean = false,
    val progress: Int = 0,
    val progressVisible: Boolean = true,
    val findBarVisible: Boolean = false,
    val findQuery: String = "",
    val findCountText: String = "",
)

/**
 * 阅读页动作集合。
 *
 * 与其它 Compose 页一致：屏只读 [ReadRssUiState]，写操作全部经这里回宿主。
 * 返回键分成两个入口——顶栏返回是「关页」（旧版 TitleBar 的 Up 走
 * `supportFinishAfterTransition()`），系统返回要先退查找栏、再退全屏、再退网页历史。
 */
class ReadRssActions(
    val onBack: () -> Unit,
    val onSystemBack: () -> Unit,
    val onRefresh: () -> Unit,
    val onOpenFind: () -> Unit,
    val onFindQueryChange: (String) -> Unit,
    val onFindSubmit: () -> Unit,
    val onFindPrev: () -> Unit,
    val onFindNext: () -> Unit,
    val onCloseFind: () -> Unit,
    val onFavorite: () -> Unit,
    val onShare: () -> Unit,
    val onReadAloud: () -> Unit,
    val onLogin: () -> Unit,
    val onOpenInBrowser: () -> Unit,
    val onEditSource: () -> Unit,
    val onViewCookie: () -> Unit,
    val onShowLog: () -> Unit,
    val onToggleWebDebug: () -> Unit,
    val onReadRecord: () -> Unit,
)
