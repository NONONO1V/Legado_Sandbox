package io.legado.app.ui.config.navbar.appearance

import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.help.config.NavBarIconSetStore
import io.legado.app.help.config.NavigationBarConfig
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.utils.externalFiles
import io.legado.app.utils.getFile
import io.legado.app.utils.toastOnUi
import java.io.FileOutputStream

/**
 * 「底栏图标」页宿主。
 *
 * 读当前生效（日/夜各一份）底栏配置 → 抛给 [NavBarIconScreen]；选图 / 删除后写回那份配置并应用。
 * 渲染逻辑一行没动，依旧由 [NavigationBarConfig] 与 `MainActivity` 的底栏 Shell 负责。
 *
 * 这套配置原先在旧底栏管理页（已删）的「更多设置」里，现独立为本页。
 */
class NavBarIconActivity : BaseComposeActivity() {

    /**
     * 初始为空态、不读配置：属性初始化早于 Context attach，
     * 在构造期调 `activeConfig(this)` 会因 `getPackageName()` 为 null 直接崩（实测）。
     * 真正读配置在 [onActivityCreated] 的 [load]。
     */
    private var state by mutableStateOf(NavBarIconState())
    private var pendingIconRequest: IconRequest? = null

    private val selectIcon = registerForActivityResult(HandleFileContract()) { result ->
        val request = pendingIconRequest?.takeIf { it.requestCode == result.requestCode } ?: return@registerForActivityResult
        val uri = result.uri ?: return@registerForActivityResult
        runCatching {
            val config = activeConfig()
            // 图标按「global 目录 + 条目 key + 状态」分目录存（底栏只有一份全局配置）
            val file = externalFiles
                .getFile("navigationBarIcons", "global")
                .getFile("${request.item.key}_${request.state}.${uri.lastPathSegment?.substringAfterLast('.', "png") ?: "png"}")
            contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(file).use { output -> input.copyTo(output) }
            } ?: error(getString(R.string.file_not_exist))
            updateActiveConfig {
                icons = icons.toMutableMap().apply {
                    put(NavigationBarConfig.iconKey(request.item.key, request.state), file.absolutePath)
                }
            }
        }.onFailure {
            toastOnUi(it.localizedMessage)
        }
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        load()
    }

    @Composable
    override fun ComposeContent() {
        NavBarIconScreen(
            state = state,
            onAction = ::handleAction,
            onBack = { finish() },
        )
    }

    private fun handleAction(action: NavBarIconAction) {
        when (action) {
            is NavBarIconAction.ShowActions -> {
                val iconState = action.iconState
                val selected = iconState == NavigationBarConfig.STATE_SELECTED
                state = state.copy(
                    dialog = NavBarIconDialog(
                        title = getString(
                            if (selected) {
                                R.string.navigation_icon_selected
                            } else {
                                R.string.navigation_icon_normal
                            },
                        ),
                        item = action.item,
                        iconState = iconState,
                    ),
                )
            }

            is NavBarIconAction.SelectMenuItem -> {
                val dialog = state.dialog ?: return
                state = state.copy(dialog = null)
                if (action.index == 0) {
                    selectIcon(dialog)
                } else {
                    removeIcon(dialog)
                }
            }

            NavBarIconAction.DismissDialog -> state = state.copy(dialog = null)
        }
    }

    /** 拉起文件选择器选图 */
    private fun selectIcon(dialog: NavBarIconDialog) {
        val selected = dialog.iconState == NavigationBarConfig.STATE_SELECTED
        val code = NavigationBarConfig.items.indexOf(dialog.item) * 2 + if (selected) 1 else 0
        pendingIconRequest = IconRequest(code, dialog.item, dialog.iconState)
        selectIcon.launch {
            mode = HandleFileContract.FILE
            requestCode = code
            title = dialog.title
            allowExtensions = arrayOf("png", "jpg", "jpeg", "svg")
        }
    }

    /** 从当前生效的底栏配置里删掉这个图标位 */
    private fun removeIcon(dialog: NavBarIconDialog) {
        updateActiveConfig {
            icons = icons.toMutableMap().apply {
                remove(NavigationBarConfig.iconKey(dialog.item.key, dialog.iconState))
            }
        }
    }

    private fun load() {
        // 用 copy 而不是整份重建：updateActiveConfig 会在弹窗打开期间回读配置，
        // 直接 new NavBarIconState(config) 会把正在显示的菜单抹掉，表现为「点删除后菜单闪一下又没了」
        state = state.copy(config = activeConfig())
    }

    private fun activeConfig(): NavigationBarConfig = NavigationBarConfig.activeConfig(this)

    /**
     * 修改当前生效的那份底栏配置（只有一份、不分日夜）：存盘 + 应用 + 回读。
     */
    private fun updateActiveConfig(block: NavigationBarConfig.() -> Unit) {
        val updated = NavigationBarConfig.activeConfig(this).copySelf().apply {
            block()
            updatedAt = System.currentTimeMillis()
        }
        NavigationBarConfig.applyConfig(this, updated)
        load()
        // 把改动同步回「当前启用」的图标集，避免画廊预览与全局配置脱节
        NavBarIconSetStore.active()?.let { activeSet ->
            NavBarIconSetStore.upsert(activeSet.copy(icons = updated.icons))
        }
    }

    private data class IconRequest(
        val requestCode: Int,
        val item: NavigationBarConfig.NavItem,
        val state: String,
    )
}
