package io.legado.app.ui.rss.article

import io.legado.app.data.entities.RssArticle

/**
 * 分类页的弹窗状态。
 *
 * Fragment 级弹窗（屏蔽规则 / 阅读记录 / 源变量）不进这里，走各自宿主拉起；
 * 这里只放页面自己画的那些。
 */
sealed interface RssSortDialog {
    data object None : RssSortDialog

    /** 顶栏搜索：输入关键词后带 `key` 重开本页（对齐旧版菜单里的 SearchView） */
    data object Search : RssSortDialog
}

/**
 * 分类页动作集合。
 *
 * 屏只读 [io.legado.app.ui.rss.article.compose.RssArticleController]，写操作全部经这里回到宿主，
 * 免得 Compose 层直接改 ViewModel / 弹命令式弹窗。
 */
class RssSortActions(
    val onBack: () -> Unit,
    val onExitSearch: () -> Unit,
    val onSearch: () -> Unit,
    val onSubmitSearch: (String) -> Unit,
    val onDismissDialog: () -> Unit,
    val onPagePicker: () -> Unit,
    val onLogin: () -> Unit,
    val onRefreshSort: () -> Unit,
    val onSourceVariable: () -> Unit,
    val onEditSource: () -> Unit,
    val onClearArticles: () -> Unit,
    val onSwitchLayout: () -> Unit,
    val onBlockRule: () -> Unit,
    val onReadRecord: () -> Unit,
    val onSelectSort: (Int) -> Unit,
    val onRefresh: () -> Unit,
    val onReadArticle: (RssArticle) -> Unit,
)
