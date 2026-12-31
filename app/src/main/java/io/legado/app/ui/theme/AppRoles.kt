package io.legado.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.M3ThemeStore
import io.legado.app.lib.theme.ThemeStateStore

/**
 * 当前生效的 M3 角色色（Composable 版）。
 *
 * 与 View 侧 [M3ThemeStore.appM3Roles] 走同一个函数、同一份真源，
 * 只是这里借 [remember] 绑定 [ThemeStateStore.version]，改配色 / 恢复备份后自动重算。
 * 配色不来自系统动态色，也不读旧槽位——主题配色编辑页改的 M3 角色色是全应用唯一来源。
 */
@Composable
fun rememberAppRoles(): M3ThemeRoles {
    // appM3Roles 内部已按 isNight / 配色原始值 / 版本缓存；这里再 remember 一层，
    // 让同一版本内的多次重组直接复用，不重复解析。
    val isNight = AppConfig.isNightTheme
    return remember(ThemeStateStore.version, isNight) {
        M3ThemeStore.appM3Roles(isNight)
    }
}
