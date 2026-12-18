package io.legado.app.ui.main.my

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import io.legado.app.R
import io.legado.app.constant.PreferKey
import io.legado.app.help.config.AppConfig
import io.legado.app.service.WebService
import io.legado.app.ui.main.MainActivity
import io.legado.app.ui.main.LocalMainHost
import io.legado.app.ui.main.compose.mainTopBarNavIcon
import io.legado.app.ui.main.MainHost
import io.legado.app.ui.main.MainNavState
import io.legado.app.ui.theme.pageTopBarColors
import io.legado.app.utils.getPrefString
import io.legado.app.utils.putPrefBoolean
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Help

/**
 * 「我的」页面状态（由 [MainActivity] 持久持有）。
 *
 * 整页 Compose 化：不再有 View 版 `TitleBar` 外壳（`fragment_my_config.xml` 已删除）。
 * 本页顶栏与其它 tab 统一为原生 M3 小顶栏 [TopAppBar]（汉堡 + 标题 + 溢出菜单），
 * 容器色与前景色仍走 `pageTopBarColors()`，主题配置（主色 / 壁纸透明）生效。
 *
 * 顶栏的帮助动作原本是 `R.menu.main_my` 塞进 View `TitleBar` 的 menu；去掉工具栏后
 * 作为 [TopAppBar] `actions` 槽位里的单个图标按钮保留（仅一个动作，不套溢出菜单）。
 *
 * 本类沿用「宿主只做平台操作」的分工：持有状态、把动作翻译成跳转/服务启停，
 * 展示全部交给 [MySettingsScreen]（state-events.md §4.1）。
 * 跳转目标与主题模式、服务启停的落点已在宿主侧，见 MyMainActions——这页挂在
 * `MainScreen` 的 `HorizontalPager` 上，状态由 [MyPageState] 持有、渲染由 [MyPage] 完成。
 */
@Stable
class MyPageState(private val host: MainActivity) {

    /** 页面状态；Compose 侧直接读这个快照状态，写入即触发重组 */
    internal var uiState by mutableStateOf(MySettingsUiState())

    /** 本页的宿主操作（跳转 / 服务启停 / 剪贴板 / 退出） */
    private val actions get() = host.mainActions.my

    init {
        // 开关的初始值以服务真实运行状态为准：进程被回收后偏好里可能残留着上次的 true，
        // 但服务并没有起来，直接用偏好值会显示成"已开启但地址为空"的假状态
        host.putPrefBoolean(PreferKey.webService, WebService.isRun)
        syncUiState()
    }

    /**
     * 宿主 `onResume` 时调用：从「其他设置」返回时调试模式可能已被改动，
     * 事件丢失时靠这里兜底对齐。
     */
    fun onHostResume() {
        syncUiState()
    }

    /**
     * Web 服务状态事件（由宿主订阅 `EventBus.WEB_SERVICE` 后转调）。
     *
     * 地址直接取事件带来的值；开关以服务真实运行状态为准，避免偏好与服务不一致。
     */
    fun onWebServiceEvent(hostAddress: String?) {
        uiState = uiState.copy(
            webServiceEnabled = WebService.isRun,
            webServiceAddress = hostAddress?.takeIf { it.isNotBlank() },
        )
    }

    /** 把外部可变来源（偏好、服务状态）对齐进 Compose 状态 */
    fun syncUiState() {
        uiState = uiState.copy(
            themeModeIndex = currentThemeModeIndex(),
            webServiceEnabled = WebService.isRun,
            webServiceAddress = WebService.hostAddress.takeIf { WebService.isRun },
            debugToolsVisible = AppConfig.debugMode,
        )
    }

    private fun currentThemeModeIndex(): Int {
        val values = host.resources.getStringArray(R.array.theme_mode_v)
        val current = host.getPrefString(PreferKey.themeMode, "0")
        return values.indexOf(current).takeIf { it >= 0 } ?: 0
    }

    internal fun handleAction(action: MySettingsAction) {
        when (action) {
            is MySettingsAction.OpenRow -> actions.onOpenRow(action.key)

            MySettingsAction.OpenThemeModeDialog ->
                uiState = uiState.copy(dialog = MySettingsDialog.ThemeMode)

            is MySettingsAction.SetThemeMode -> {
                uiState = uiState.copy(dialog = null, themeModeIndex = action.index)
                actions.onThemeModeChanged(action.index)
            }

            MySettingsAction.ToggleWebService -> setWebServiceEnabled(!uiState.webServiceEnabled)

            is MySettingsAction.SetWebServiceEnabled -> setWebServiceEnabled(action.enabled)

            MySettingsAction.OpenWebServiceActions -> {
                // 服务没起来就没有地址可复制/打开，此时不弹菜单，避免给出一个空操作
                if (uiState.webServiceAddress.isNullOrBlank()) {
                    uiState = uiState.copy(dialog = null)
                } else {
                    uiState = uiState.copy(dialog = MySettingsDialog.WebServiceActions)
                }
            }

            MySettingsAction.CopyWebServiceAddress -> {
                uiState = uiState.copy(dialog = null)
                uiState.webServiceAddress?.let(actions.onCopy)
            }

            MySettingsAction.OpenWebServiceAddressInBrowser -> {
                uiState = uiState.copy(dialog = null)
                uiState.webServiceAddress?.let(actions.onOpenUrl)
            }

            MySettingsAction.RequestExit -> uiState = uiState.copy(dialog = MySettingsDialog.ConfirmExit)

            MySettingsAction.ConfirmExit -> {
                uiState = uiState.copy(dialog = null)
                actions.onExit()
            }

            MySettingsAction.DismissDialog -> uiState = uiState.copy(dialog = null)
        }
    }

    /**
     * 开关只负责「写偏好 + 启停服务」，具体做法在宿主；回来后按服务真实状态回读，
     * 避免出现「偏好 true 但服务没起来」的假开启。
     */
    private fun setWebServiceEnabled(enabled: Boolean) {
        actions.onWebServiceToggle(enabled)
        uiState = uiState.copy(
            webServiceEnabled = WebService.isRun,
            webServiceAddress = WebService.hostAddress.takeIf { WebService.isRun },
        )
    }
}

/**
 * 「我的」页面渲染。
 *
 * 挂在 `MainScreen` 的 `HorizontalPager` 上；主题与导航状态已由 `MainScreen`
 * 统一提供，这里只取参数 [navState] 读底栏内边距。
 * 状态与动作都在 [state]（[MyPageState]）里。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyPage(
    state: MyPageState,
    navState: MainNavState,
) {
    val host: MainHost = LocalMainHost.current
    val myActions = host.mainActions.my
    val topBarColors = pageTopBarColors(transparentWhenWallpaper = true, elevated = true)

    // 不铺背景：壁纸 / 纯色底由 MainRoot 统一承载，与底栏 haze 同源；
    // contentWindowInsets 归零避免与顶栏 statusBars inset 二次叠加（同书架页）。
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                navigationIcon = mainTopBarNavIcon(),
                title = {
                    Text(
                        text = stringResource(R.string.my),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                    )
                },
                // 只有帮助一个动作，直接放图标按钮，不套溢出菜单（M3：单个动作无需三点菜单）
                actions = {
                    IconButton(onClick = myActions.onHelpClick) {
                        Icon(
                            imageVector = Icons.Outlined.Help,
                            contentDescription = stringResource(R.string.help),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = topBarColors.containerColor,
                    scrolledContainerColor = topBarColors.containerColor,
                    navigationIconContentColor = topBarColors.contentColor,
                    titleContentColor = topBarColors.contentColor,
                    actionIconContentColor = topBarColors.contentColor,
                ),
            )
        },
    ) { innerPadding ->
        MySettingsScreen(
            state = state.uiState,
            onAction = state::handleAction,
            contentPadding = innerPadding,
        )
    }
}
