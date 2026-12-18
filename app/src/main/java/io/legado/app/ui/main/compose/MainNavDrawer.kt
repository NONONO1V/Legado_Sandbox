package io.legado.app.ui.main.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DrawerState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.main.LocalMainHost
import kotlinx.coroutines.launch
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.FindReplace
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.RssFeed
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Translate

/**
 * 抽屉状态，由 `MainRoot` 在 composition 根创建并 provide。
 *
 * 用 `compositionLocalOf` 而不是参数层层透传：五个 tab 的顶栏汉堡、以及宽屏 Rail 的
 * 汉堡都要触发同一个抽屉，逐页传 `drawerState` 会让每个 Screen 签名多一个与业务无关的参数。
 */
val LocalDrawerState = compositionLocalOf<DrawerState> {
    error("LocalDrawerState 未提供：主界面顶栏必须挂在 MainRoot 子树里")
}

/**
 * 当前是否显示左侧 [MainNavRail]：由 MainRoot 按窗口宽度类提供。
 * 宽屏档 Rail header 已有同一个抽屉入口，顶栏不再重复放汉堡；窄屏档保留顶栏汉堡。
 */
val LocalUseNavigationRail = compositionLocalOf { false }

/**
 * 顶栏 navigationIcon 槽位统一取用：窄屏返回全局抽屉按钮，宽屏返回空组合。
 * M3 `TopAppBar.navigationIcon` 类型为非空 `@Composable () -> Unit`，因此宽屏用空组合
 * （与项目里其它无导航图标页口径一致），不会额外预留导航图标位置。
 */
@Composable
fun mainTopBarNavIcon(): @Composable () -> Unit {
    if (LocalUseNavigationRail.current) return {}
    val button: @Composable () -> Unit = { MainMenuButton() }
    return button
}

/** 汉堡菜单按钮：各页顶栏 `navigationIcon` 槽统一放它，打开同一个全局抽屉。 */
@Composable
fun MainMenuButton() {
    val drawerState = LocalDrawerState.current
    val scope = rememberCoroutineScope()
    IconButton(onClick = { scope.launch { drawerState.open() } }) {
        Icon(
            imageVector = Icons.Outlined.Menu,
            contentDescription = stringResource(R.string.menu),
        )
    }
}

/** 抽屉入口的数据：图标 + 文案 + `onOpenRow` 的稳定 key。 */
private data class DrawerEntry(
    val icon: ImageVector,
    val labelRes: Int,
    val key: String,
)

// 全部复用 MyMainActions.onOpenRow 已实现的 key，与「我的」页同一套宿主动作。
private val drawerEntries = listOf(
    DrawerEntry(Icons.Outlined.MenuBook, R.string.book_source_manage, "bookSourceManage"),
    DrawerEntry(Icons.Outlined.RssFeed, R.string.rss_source_manage, "rssSourceManage"),
    DrawerEntry(Icons.Outlined.FindReplace, R.string.replace_purify, "replaceManage"),
    DrawerEntry(Icons.Outlined.LibraryBooks, R.string.txt_toc_rule, "txtTocRuleManage"),
    DrawerEntry(Icons.Outlined.Translate, R.string.dict_rule, "dictRuleManage"),
    DrawerEntry(Icons.Outlined.Bookmark, R.string.bookmark, "bookmark"),
    DrawerEntry(Icons.Outlined.History, R.string.read_record, "readRecord"),
    DrawerEntry(Icons.Outlined.Storage, R.string.backup_restore, "web_dav_setting"),
    DrawerEntry(Icons.Outlined.Tune, R.string.precise_manage, "preciseManage"),
    DrawerEntry(Icons.Outlined.Settings, R.string.other_setting, "setting"),
    DrawerEntry(Icons.Outlined.Info, R.string.about, "about"),
)

/**
 * 抽屉内容：一组常用功能入口，点击后跳目标页并关闭抽屉。
 *
 * 跳转复用 [io.legado.app.ui.main.my.MyMainActions.onOpenRow] 的 key ——
 * 与「我的」页同一套宿主动作，不新开第三条跳转路径；不重复造 Activity 跳转逻辑，
 * 也不把「我的」页整棵搬进来。
 */
@Composable
fun MainDrawerContent() {
    val host = LocalMainHost.current
    val drawerState = LocalDrawerState.current
    val scope = rememberCoroutineScope()
    val onOpen: (String) -> Unit = { key ->
        scope.launch { drawerState.close() }
        host.mainActions.my.onOpenRow(key)
    }

    ModalDrawerSheet {
        // ModalDrawerSheet 的 content 是 ColumnScope，本身不滚动；11 个入口加标题
        // 在矮屏 / 字体放大时会超出屏幕。包一层 verticalScroll 让整列可滚，
        // 标题与分隔线跟着一起滚（保持一致的一列），M3 NavigationDrawerItem 原样不动。
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp),
            )
            HorizontalDivider()
            drawerEntries.forEach { entry ->
                NavigationDrawerItem(
                    icon = { Icon(entry.icon, contentDescription = null) },
                    label = { Text(stringResource(entry.labelRes)) },
                    selected = false,
                    onClick = { onOpen(entry.key) },
                )
            }
        }
    }
}
