package io.legado.app.ui.video

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.legado.app.data.entities.BookChapter

/**
 * 视频播放页顶栏与溢出菜单的动作。
 *
 * 旧版是 `menu/video_play.xml` 里的十个 `itemId`，在 `onCompatOptionsItemSelected` 里按
 * `item.itemId` 分发；换 Compose 后菜单项在组合里声明，宿主按本枚举分发，不再经过
 * options menu 那条通道（也就没有 `onPrepareOptionsMenu` 里那套「打开前现算可见性」）。
 */
enum class VideoMenuAction {
    /** 书源自定义按钮（`BookSource.customButton` 为真时可见，旧版 `showAsAction=ifRoom`） */
    CustomButton,

    /** 收藏 / 取消收藏（订阅源视频才有，旧版 `menu_rss_star`） */
    Favorite,

    /** 移入悬浮窗继续播放（旧版 `menu_float_window`，常驻） */
    FloatWindow,

    /** 离线缓存范围选择（旧版 `menu_video_cache`，常驻） */
    VideoCache,

    /** 播放器设置（旧版 `menu_config_settings`） */
    Settings,

    /** 源登录（源的 `loginUrl` 非空时可见，旧版在 `onMenuOpened` 里现算） */
    Login,

    /** 复制播放地址（旧版 `menu_copy_video_url`） */
    CopyUrl,

    /** 用其他播放器打开（旧版 `menu_open_other_video_player`） */
    OpenOtherPlayer,

    /** 编辑源（旧版 `menu_edit_source`） */
    EditSource,

    /** 运行日志（旧版 `menu_log`） */
    Log,
}

/**
 * 视频播放页的可画状态。
 *
 * `VideoPlay` 是进程级单例，字段全是普通可变属性，改了不会触发重组。宿主每次改完调
 * [VideoPlayerActivity.refreshState] 把需要画的字段整体快照进这里，组合只读本状态；
 * 这与旧版「改完字段再手动 `binding.tvName.text = ...`」等价，只是把散落的赋值收成一份快照。
 *
 * @param title 顶栏标题（片名 / 章节名，由 `EventBus.VIDEO_SUB_TITLE` 与 `videoTitle` 写入）
 * @param hasBook 是否有书。单 URL 直链与订阅源视频为 false——旧版把 `data` 与
 *   `chaptersContainer` 整块 INVISIBLE，这里是整块不画
 * @param playerHeight 播放器高度。旧版直接写 `playerView.layoutParams.height`；
 *   进了 Compose 之后 View 的 `layoutParams` 会被上一级约束覆盖，高度必须由状态驱动
 * @param fullScreen 是否横屏全屏。全屏画面由 gsy 在自己的窗口层挂克隆实例绘制，
 *   Compose 只负责收起顶栏 / 信息区 / 章节条（旧版是 `supportActionBar?.hide()` 加三个 `gone()`）
 * @param quickJumpVisible 快进快退按钮条。可见性只有「配置开 且 非全屏」两条——订阅源视频与
 *   直链播放没有书籍详情，同样要显示，所以不能把 `book != null` 算进条件
 * @param favoriteVisible 收藏项。订阅源视频的 `rssStar` / `rssRecord` 二者之一非空才出现
 * @param customButtonVisible 书源自定义按钮
 * @param cacheVisible 缓存入口。只有书籍视频才有章节可缓存，订阅源与直链视频隐藏
 * @param loginVisible 登录入口，随源的 `loginUrl` 变
 */
data class VideoPlayerUiState(
    val title: String = "",
    val hasBook: Boolean = false,
    val bookName: String = "",
    val bookAuthor: String = "",
    val bookCover: String? = null,
    val bookOrigin: String? = null,
    val bookUrl: String? = null,
    val episodes: List<BookChapter> = emptyList(),
    val episodeIndex: Int = -1,
    val volumes: List<BookChapter> = emptyList(),
    val volumeIndex: Int = -1,
    val playerHeight: Dp = 0.dp,
    val fullScreen: Boolean = false,
    val quickJumpVisible: Boolean = false,
    val quickJumpMinutesA: Int = 0,
    val quickJumpMinutesB: Int = 0,
    val favoriteVisible: Boolean = false,
    val isFavorite: Boolean = false,
    val customButtonVisible: Boolean = false,
    val cacheVisible: Boolean = false,
    val loginVisible: Boolean = false,
)

/**
 * 视频播放页的写操作，一律回宿主。
 *
 * [onBack] 与 [onSystemBack] 必须分开：顶栏 ← 是「关页」，系统返回要先退全屏再关页
 * （旧版 `onBackPressedDispatcher.addCallback` 的既有顺序）。合成一个回调会让顶栏返回
 * 在全屏时只退出全屏、不关页。
 */
class VideoPlayerActions(
    val onBack: () -> Unit,
    val onSystemBack: () -> Unit,
    val onMenuAction: (VideoMenuAction) -> Unit,
    val onSelectEpisode: (Int) -> Unit,
    val onSelectVolume: (Int) -> Unit,
    val onOpenToc: () -> Unit,
    val onQuickJump: (Int) -> Unit,
)
