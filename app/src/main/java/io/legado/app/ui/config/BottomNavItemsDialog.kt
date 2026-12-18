package io.legado.app.ui.config

import io.legado.app.ui.theme.appRadius
import android.os.Bundle
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.RadioButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import io.legado.app.ui.config.navbar.appearance.navItemIcon
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.constant.EventBus
import io.legado.app.constant.PreferKey
import io.legado.app.help.config.AppConfig
import androidx.compose.material3.ripple
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.utils.postEvent
import io.legado.app.utils.putPrefBoolean
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.foundation.background
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton

/** 面板宽度：占屏宽 90%，内容固定 5 行 */
private const val DialogWidthRatio = 0.9f

/** 面板宽度上限 */
private val DialogMaxWidth = 520.dp


/**
 * 底栏一个导航项的可编辑状态。
 *
 * 全部字段参与 equals（普通 data class），改 `visible` 后列表能正常重组。
 *
 * @property toggleable 是否给「显示」开关。书架与「我的」是常驻页，**不允许隐藏**
 *   （旧的排序弹窗里这两项传的就是固定 true），所以不给开关。
 */
internal data class BottomNavItemRow(
    val key: String,
    @StringRes val titleRes: Int,
    val visible: Boolean,
    val toggleable: Boolean,
)

/**
 * 【底栏项目】配置弹窗。
 *
 * 把原来散在「其他设置」里的四个开关（显示首页 / 显示发现 / 显示订阅）与
 * 「导航栏排序」合并到这里，一个弹窗里同时处理三件事：
 * 1. 首页 / 发现 / 订阅 的显示开关
 * 2. 五个导航项的拖拽排序
 * 3. 单选一个作为默认主页
 *
 * UI 从零用 Compose 写（原来是一个 `DialogFragment` + `dialog_nav_item_sort.xml`
 * + RecyclerView + ItemTouchHelper），**逻辑层完全复用**：顺序仍是
 * `AppConfig.navItemOrder`、默认主页仍是 `AppConfig.defaultHomePage`、
 * 显隐仍写 `PreferKey.showHomepage/showDiscovery/showRss` 三个开关，
 * 确定后仍 `postEvent(EventBus.NOTIFY_MAIN, true)` 让主界面立刻重建底栏。
 *
 * 与旧版的一处**行为差异（是修 bug 不是改动）**：旧版弹窗里那三个开关只是
 * 把当前显隐读出来显示，**确定时并没有写回**（只保存了顺序与默认主页），
 * 所以在那个弹窗里改开关是无效的。这里确定时会真正写回。
 *
 * 默认主页只能落在**显示中**的项上：关掉的页面不会出现在底栏，设为默认主页只会让冷启动
 * 落到一个不存在的页，所以不可见行的「设为默认主页」是禁用的；关掉的又正好是当前默认主页时，
 * 标记自动迁到仍显示的最前一项（见 [onVisibleChange]）。
 */
class BottomNavItemsDialog : BaseComposeDialogFragment() {

    private var items by mutableStateOf(listOf<BottomNavItemRow>())
    private var defaultHome by mutableStateOf(AppConfig.defaultHomePage)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (items.isEmpty()) {
            items = loadItems()
            // 配置可能指向已被关掉的页面（历史数据、旧版只存默认主页不校验显隐、备份恢复），
            // 打开弹窗就先归一化，否则标记会挂在一个点不动的行上
            defaultHome = resolveDefaultHome(items, AppConfig.defaultHomePage)
        }
    }

    override fun onStart() {
        super.onStart()
        setupFragmentDialogWindow()
    }

    @Composable
    override fun ComposeDialogContent() {
        BottomNavItemsDialogContent(
            items = items,
            defaultHome = defaultHome,
            onReorder = { items = it },
            onVisibleChange = ::onVisibleChange,
            onDefaultHomeChange = { defaultHome = it },
            onCancel = { dismissAllowingStateLoss() },
            onConfirm = ::confirm,
        )
    }

    // ---------- 逻辑层：全部沿用旧版口径 ----------

    /**
     * 按 `AppConfig.navItemOrder` 的顺序还原列表，并把 `defaultNavItemOrder` 里
     * 缺失的项补在末尾（兼容旧数据）—— 与旧的「导航栏排序」弹窗逐行一致。
     */
    private fun loadItems(): List<BottomNavItemRow> {
        val result = LinkedHashMap<String, BottomNavItemRow>()
        for (key in AppConfig.navItemOrder + AppConfig.defaultNavItemOrder) {
            if (result.containsKey(key)) continue
            when (key) {
                "homepage" -> BottomNavItemRow(
                    key,
                    R.string.homepage,
                    AppConfig.showHomepage,
                    true,
                )

                "bookshelf" -> BottomNavItemRow(
                    key,
                    R.string.bookshelf,
                    true,
                    false,
                )

                "explore" -> BottomNavItemRow(
                    key,
                    R.string.discovery,
                    AppConfig.showDiscovery,
                    true,
                )

                "rss" -> BottomNavItemRow(
                    key,
                    R.string.rss,
                    AppConfig.showRSS,
                    true,
                )

                "my" -> BottomNavItemRow(
                    key,
                    R.string.my,
                    true,
                    false,
                )

                else -> null
            }?.let { result[key] = it }
        }
        return result.values.toList()
    }

    /**
     * 改某一项的显示开关。
     *
     * 关掉的页面不能当默认主页（它不会出现在底栏，冷启动时无处可落），所以
     * 若被关的正是当前默认主页，把标记迁到仍显示的最前一项——
     * 与 `MainActivity.upHomePage` 的兜底口径一致（配置失效时落底栏第一项）。
     * 书架与「我的」不可关，因此列表里永远有可见项，迁移不会落空。
     */
    private fun onVisibleChange(key: String, visible: Boolean) {
        items = items.map { if (it.key == key) it.copy(visible = visible) else it }
        if (!visible && defaultHome == key) {
            defaultHome = firstVisibleKey(items) ?: defaultHome
        }
    }

    private fun firstVisibleKey(rows: List<BottomNavItemRow>): String? = rows.firstOrNull { it.visible }?.key

    /**
     * 归一化默认主页：当前值仍指向显示中的项就保留，否则取显示中最前的一项，
     * 全不可见时退回书架（它恒可见，只是防御性兜底）。
     */
    private fun resolveDefaultHome(rows: List<BottomNavItemRow>, current: String): String = rows.firstOrNull { it.key == current && it.visible }?.key
        ?: firstVisibleKey(rows)
        ?: "bookshelf"

    private fun confirm() {
        AppConfig.setNavItemOrder(items.map { it.key })
        // 再归一化一次：开关与单选是两次独立事件，这里收口成「写进去的默认主页一定可见」
        AppConfig.setDefaultHomePage(resolveDefaultHome(items, defaultHome))
        // 旧版漏了这一步：弹窗里改的显隐确定时没写回，开关形同虚设
        items.forEach { row ->
            when (row.key) {
                "homepage" -> putPrefBoolean(PreferKey.showHomepage, row.visible)
                "explore" -> putPrefBoolean(PreferKey.showDiscovery, row.visible)
                "rss" -> putPrefBoolean(PreferKey.showRss, row.visible)
            }
        }
        postEvent(EventBus.NOTIFY_MAIN, true)
        dismissAllowingStateLoss()
    }
}

/**
 * 【底栏项目】面板：标题行 + 可拖拽的导航项列表 + 取消/确定。
 *
 * 拖拽口径与 `TxtTocRuleDialog` / `TxtTocRuleScreen` 一致：本地持一份顺序副本，
 * 松手后交给宿主（[onReorder]），不在拖拽过程中逐帧写配置。
 */
@Composable
internal fun BottomNavItemsDialogContent(
    items: List<BottomNavItemRow>,
    defaultHome: String,
    onReorder: (List<BottomNavItemRow>) -> Unit,
    onVisibleChange: (String, Boolean) -> Unit,
    onDefaultHomeChange: (String) -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    FragmentDialogSurface(
        onDismiss = onCancel,
        widthFraction = DialogWidthRatio,
        maxWidth = DialogMaxWidth,
        title = stringResource(R.string.bottom_nav_items),
        subtitle = stringResource(R.string.bottom_nav_items_summary),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            ItemList(
                items = items,
                defaultHome = defaultHome,
                onReorder = onReorder,
                onVisibleChange = onVisibleChange,
                onDefaultHomeChange = onDefaultHomeChange,
            )
        }
        Spacer(modifier = Modifier.height(AppSpacing.md))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
                        TextButton(onClick = onCancel) {
                Text(text = stringResource(R.string.cancel))
            }
            Spacer(modifier = Modifier.width(AppSpacing.sm))
            Button(onClick = onConfirm) {
                Text(text = stringResource(R.string.confirm))
            }
        }
    }
}

/** 可拖拽的导航项列表 */
@Composable
private fun ItemList(
    items: List<BottomNavItemRow>,
    defaultHome: String,
    onReorder: (List<BottomNavItemRow>) -> Unit,
    onVisibleChange: (String, Boolean) -> Unit,
    onDefaultHomeChange: (String) -> Unit,
) {
    var localItems by remember(items) { mutableStateOf(items) }
    val lazyListState = rememberLazyListState()
    val reorderableState = rememberReorderableLazyListState(lazyListState) { from, to ->
        localItems = localItems.toMutableList().apply {
            if (isEmpty()) return@apply
            val fromIndex = from.index.coerceIn(0, lastIndex)
            val toIndex = to.index.coerceIn(0, lastIndex)
            if (fromIndex in indices && toIndex in indices) {
                add(toIndex, removeAt(fromIndex))
            }
        }
    }
    LaunchedEffect(reorderableState.isAnyItemDragging) {
        if (!reorderableState.isAnyItemDragging &&
            localItems.map { it.key } != items.map { it.key }
        ) {
            onReorder(localItems)
        }
    }

    LazyColumn(
        state = lazyListState,
        modifier = Modifier.fillMaxWidth(),
    ) {
        items(localItems, key = { it.key }) { row ->
            ReorderableItem(reorderableState, key = row.key) { isDragging ->
                NavItemRow(
                    row = row,
                    isDefaultHome = row.key == defaultHome,
                    onSelectDefault = { onDefaultHomeChange(row.key) },
                    onVisibleChange = { onVisibleChange(row.key, it) },
                    dragModifier = Modifier
                        .zIndex(if (isDragging) 1f else 0f)
                        .longPressDraggableHandle(),
                )
            }
        }
    }
}

/**
 * 一行导航项：拖拽手柄 + 图标 + 标题（点击设为默认主页）+ 显示开关 + 默认标记（单选）。
 *
 * 未显示的行整体压暗，与底栏里"这一项不会出现"的预期一致；这类行**不能**被设为默认主页，
 * 行与单选标记的点击都随之禁用（默认标记迁走的逻辑在宿主 [BottomNavItemsDialog.onVisibleChange]）。
 */
@Composable
private fun NavItemRow(
    row: BottomNavItemRow,
    isDefaultHome: Boolean,
    onSelectDefault: () -> Unit,
    onVisibleChange: (Boolean) -> Unit,
    dragModifier: Modifier,
) {

    val contentColor = if (row.visible) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    // 关掉的页面进不了底栏，也就不该成为默认主页：整行与单选标记都不响应这一操作
    val selectable = row.visible
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs)
        .clip(MaterialTheme.shapes.small)
        .background(MaterialTheme.colorScheme.surfaceContainerLow)
        .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = Icons.Outlined.DragIndicator, contentDescription = null, modifier = dragModifier.size(AppIcons.sm), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.width(AppSpacing.sm))
        Icon(imageVector = navItemIcon(row.key), contentDescription = null, modifier = Modifier.size(AppIcons.md), tint = contentColor)
        Spacer(modifier = Modifier.width(AppSpacing.sm))
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(appRadius()))
                .clickable(
                    interactionSource = null,
                    indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                    enabled = selectable,
                    onClick = onSelectDefault,
                )
                .padding(vertical = AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(row.titleRes),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = contentColor,
                        fontFamily = LocalAppFonts.current.body,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (isDefaultHome) {
                    Spacer(modifier = Modifier.height(AppSpacing.xxs))
                    Text(
                        text = stringResource(R.string.nav_item_sort_default_home),
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.primary,
                            fontFamily = LocalAppFonts.current.body,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
        if (row.toggleable) {
            // 图标按钮那套 36dp 盒子不适用于开关，这里用固定间距即可
            Spacer(modifier = Modifier.width(AppSpacing.sm))
            Switch(checked = row.visible, onCheckedChange = onVisibleChange)
        }
        Spacer(modifier = Modifier.width(AppSpacing.sm))
        // 单选标记（默认主页）：M3 RadioButton，放在显示开关之后；点击设为默认主页。
        // enabled 继承可见性——已关闭的行禁用单选，M3 原生处理禁用态配色，
        // 与标题行点击（同样受 selectable 控制）口径一致。
        RadioButton(
            selected = isDefaultHome,
            onClick = onSelectDefault,
            enabled = selectable,
        )
    }
}
