package io.legado.app.ui.book.cache

import androidx.compose.runtime.Immutable

/**
 * 缓存页列表行。
 *
 * 旧 Adapter 直接把 Room 实体 `Book` 当列表元素，行状态散在 `CacheActivity` 的
 * `allBooks` / `searchKey` / `upAdapterLiveData` 与 ViewModel 的两个 HashMap 里。
 * 这里只装画得出来的字段 + 稳定 [bookUrl]，实体留在 ViewModel 的 `allBooks`
 * 按 key 回查（与第 44 批导入页同一口径）。
 */
@Immutable
data class CacheBookRow(
    val bookUrl: String,
    val name: String,
    val author: String,
    val coverPath: String?,
    val sourceOrigin: String,
    val isLocal: Boolean,
    val isVideo: Boolean,
    val totalChapterNum: Int,
    val cachedCount: Int,
    val cacheLoaded: Boolean,
    val cacheSizeText: String,
    val downloading: Boolean,
    val exportMsg: String?,
    val exportProgress: Float?,
)

@Immutable
data class CacheGroupRow(val id: Long, val name: String)

/** 溢出菜单里跟着 AppConfig 变的开关与摘要。 */
@Immutable
data class CacheMenuState(
    val exportUseReplace: Boolean = true,
    val enableCustomExport: Boolean = false,
    val exportNoChapterName: Boolean = false,
    val exportToWebDav: Boolean = false,
    val exportPictureFile: Boolean = false,
    val parallelExportBook: Boolean = false,
    val exportTypeIndex: Int = 0,
    val exportCharset: String = "UTF-8",
    val cacheRate: String? = null,
)

@Immutable
data class CacheUiState(
    val subtitle: String = "",
    val query: String = "",
    val rows: List<CacheBookRow> = emptyList(),
    val groups: List<CacheGroupRow> = emptyList(),
    val groupId: Long = -1,
    val downloadRunning: Boolean = false,
    val menu: CacheMenuState = CacheMenuState(),
    val dialog: CacheDialog? = null,
)

/** 溢出菜单的静态动作；开关项也走这里，宿主写完 AppConfig 再刷新状态。 */
enum class CacheMenuAction {
    ExportAll,
    ClearAllCache,
    ToggleReplace,
    ToggleCustomExport,
    ToggleWebDav,
    ToggleNoChapterName,
    TogglePicsFile,
    ToggleParallelExport,
    ExportFolder,
    ExportFileName,
    ExportType,
    Charset,
    CacheRate,
    Log,
}

/** 声明式弹窗：旧版 `lib.dialogs.alert/selector` + 三份 `DialogEditTextBinding` 全部退场。 */
sealed interface CacheDialog {

    data class ClearCache(val bookUrl: String, val name: String) : CacheDialog

    data object ClearAllCache : CacheDialog

    /** 批量下载确认；[all] = true 时从第 0 章开始，false 时从当前章节开始。 */
    data class DownloadConfirm(val all: Boolean) : CacheDialog

    data class ExportFileName(val value: String) : CacheDialog

    data object ExportType : CacheDialog

    data class Charset(val value: String) : CacheDialog

    data class CacheRate(val value: String) : CacheDialog

    /** 自定义导出：path 是已选目录，bookUrl 用来回查实体做文件名预览。 */
    data class SectionExport(
        val bookUrl: String,
        val path: String,
        val fileName: String,
    ) : CacheDialog
}

/** 自定义导出表单的解析结果；输入原文留在 Screen 本地，不走 uiState。 */
@Immutable
data class CacheSectionForm(
    val allExport: Boolean,
    val fileName: String,
    val size: String,
    val scope: String,
)

/**
 * 页面动作集合。平台动作（目录授权、导出服务、文件清理、Fragment 弹窗、事件总线）
 * 全留在宿主，ViewModel 只改状态与取数。
 */
data class CacheActions(
    val onBack: () -> Unit,
    val onQueryChange: (String) -> Unit,
    val onMenuAction: (CacheMenuAction) -> Unit,
    val onToggleAllDownload: () -> Unit,
    val onDownloadRange: (Boolean) -> Unit,
    val onGroupSelect: (Long) -> Unit,
    val onToggleDownload: (String) -> Unit,
    val onClearCache: (String) -> Unit,
    val onExport: (String) -> Unit,
    val onDismissDialog: () -> Unit,
    val onClearCacheConfirm: (String) -> Unit,
    val onClearAllCacheConfirm: () -> Unit,
    val onDownloadConfirm: (Boolean) -> Unit,
    val onExportTypeConfirm: (Int) -> Unit,
    val onExportFileNameConfirm: (String) -> Unit,
    val onCharsetConfirm: (String) -> Unit,
    val onCacheRateConfirm: (String) -> Unit,
    val onSectionExportConfirm: (CacheDialog.SectionExport, CacheSectionForm) -> Unit,
    val onPreviewFileName: (String, String) -> String,
)
