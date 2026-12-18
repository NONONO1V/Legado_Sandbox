package io.legado.app.ui.book.read

import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import androidx.compose.material3.ripple
import io.legado.app.ui.theme.LocalAppFonts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Surface

/**
 * 一个菜单项。**不持有 [androidx.appcompat.view.menu.MenuItemImpl]** ——
 * 那是被 `@RestrictTo` 标注的内部类，Compose 侧直接持有它就等于「纯 Compose 弹层里
 * 仍嵌着 View 体系的菜单对象」（ADR-0006 §3.2）。
 *
 * ## 为什么 `id` 不够用
 *
 * 原实现里系统文本处理项全部以 `Menu.NONE`（itemId = 0）加入菜单，
 * 且隐藏集合 `hiddenMenuItemIds` 是按 itemId 存的。Compose 侧若沿用 itemId 当标识，
 * 这些项会互相覆盖、且无法与用户配置正确对应。
 * 故 [id] 分两段：自定义项取 `R.id.menu_*`；系统项取 [intentKey]
 * （由 `packageName/className` 派生），保证唯一且稳定。
 *
 * @param id 稳定标识，见上文
 * @param title 显示文案
 * @param intentKey 系统文本处理项的稳定键（`packageName/className`）；自定义项传 null
 * @param intent 系统文本处理项的 [Intent]；自定义项传 null
 */
data class TextActionItem(
    val id: Int,
    val title: String,
    val intentKey: String? = null,
    val intent: Intent? = null,
)

/**
 * 文本操作菜单（Compose 版）。替代原 `PopupWindow` + `RecyclerView` 实现。
 *
 * ## 定位模型（ADR-0006 §3.1）
 *
 * 原实现用 `showAtLocation` + `Gravity` 做像素级定位，Compose `Popup` 是另一套模型
 * （偏移量相对锚点 + 边界自动避让），**不是 API 替换而是模型替换**。
 * 已定口径：**保留显式两分支 + 显式夹取**，经验阈值原样搬过来，
 * 不交给 `Popup` 自动避让——自动避让只保证不出屏，不保证「不遮挡选中文字」。
 *
 * 两分支与原实现逐字对应：
 * - 上方空间充裕（`startTopY > [MENU_TOP_GROW_THRESHOLD]`）→ 菜单底部对齐选中文字顶部，向上生长；
 * - 接近页眉 → 菜单紧贴选中文字底部，向下生长。
 *
 * ## 两种形态（对应原实现的两套布局）
 *
 * - **折叠**：主菜单项横排（可换行）+「更多」按钮，同一行内
 * - **展开**：全部菜单项竖排，无「更多」按钮
 *
 * 二者是**互斥**的（不是同时显示），与原实现的
 * `recyclerView` / `recyclerViewMore` 二选一一致。
 *
 * @param items 全部菜单项，已完成排序、隐藏过滤、可见/更多分组
 * @param visibleCount 主菜单展示的条数（其余归「更多」）
 * @param expanded 是否处于展开态（来自 `PreferKey.expandTextMenu`，由宿主持有）
 * @param onExpandedChange 展开态切换（ADR-0006 §3.3：这是「一次状态写入」而非命令式刷新）
 * @param onItemClick 点击菜单项；返回 true 表示已处理，false 表示交回菜单自身逻辑
 * @param onItemLongClick 长按菜单项；返回 true 表示已消费。只有「朗读」项会切换朗读模式，
 *   其余项一律消费但不响应 —— 返回 false 会让抬手时补一次 onClick（长按「复制」变成真复制）
 * @param onDismissRequest 菜单消隐
 * @param startX 选中文字左端 X
 * @param startTopY 选中文字顶部 Y —— 决定向上还是向下生长
 * @param startBottomY 选中文字底部 Y —— 向下生长时的贴靠位置
 * @param windowHeight 窗口高度
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TextActionMenuPopup(
    items: List<TextActionItem>,
    visibleCount: Int,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onItemClick: (TextActionItem) -> Boolean,
    onItemLongClick: (TextActionItem) -> Boolean,
    onDismissRequest: () -> Unit,
    startX: Int,
    startTopY: Int,
    startBottomY: Int,
    windowHeight: Int,
    hostOffsetX: Int = 0,
    hostOffsetY: Int = 0,
) {
    // 阈值判定用**内容区坐标**的 startTopY——300 这个经验值是「上方还剩多少内容空间」，
    // 与状态栏无关，故不在此处加 hostOffsetY。
    val growUp = startTopY > MENU_TOP_GROW_THRESHOLD
    // 折叠态的分组在这里切，避免调用方传两组列表后两边分组口径漂移。
    val visibleItems = if (expanded) items else items.take(visibleCount)
    Popup(
        popupPositionProvider = remember(
            startX,
            startTopY,
            startBottomY,
            windowHeight,
            growUp,
            hostOffsetX,
            hostOffsetY,
        ) {
            TextActionMenuPositionProvider(
                startX,
                startTopY,
                startBottomY,
                windowHeight,
                growUp,
                hostOffsetX,
                hostOffsetY,
            )
        },
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(
            // 原实现 isOutsideTouchable = false / isFocusable = false：
            // 点菜单外**不**关闭、也不夺焦点（夺焦点会打断阅读页的选区手柄）。
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            focusable = false,
        ),
    ) {
                Surface(
            modifier = Modifier,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(12.dp),
            border = if (1.dp > 0.dp) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
        ) {
            Column(modifier = Modifier.padding(PaddingValues(5.dp))) {

                            if (expanded) {
                                // 展开态：全部竖排，无「更多」按钮
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    items.forEach { item -> MenuRow(item, onItemClick, onItemLongClick) }
                                }
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        visibleItems.forEach { item ->
                                            MenuRow(item, onItemClick, onItemLongClick)
                                        }
                                    }
                                    if (items.size > visibleCount) {
                                        MoreButton(expanded = false, onClick = { onExpandedChange(true) })
                                    }
                                }
                            }

            }
        }
    }
}

/**
 * 单个菜单项。
 *
 * 点击与长按合并在一个 [combinedClickable] 里 —— 拆成 `.clickable{}.combinedClickable{}`
 * 会让两层各自消费一次事件，第二次不再触发。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MenuRow(
    item: TextActionItem,
    onItemClick: (TextActionItem) -> Boolean,
    onItemLongClick: (TextActionItem) -> Boolean,
) {
    Text(
        text = item.title,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .combinedClickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = { onItemClick(item) },
                onLongClick = { onItemLongClick(item) },
            )
            .padding(horizontal = AppSpacing.md, vertical = 5.dp),
        style = MaterialTheme.typography.bodyMedium.copy(
            color = MaterialTheme.colorScheme.onSurface,
            fontFamily = LocalAppFonts.current.body,
            textAlign = TextAlign.Center,
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * 「更多」按钮。折叠态是竖排三点、展开态是返回箭头——与原实现
 * `ic_more_vert` / `ic_arrow_back` 的切换一一对应（Compose 侧换 Lucide：
 * [Icons.Outlined.MoreVert] / [Icons.AutoMirrored.Outlined.ArrowBack]）。
 *
 * [expanded] 为 true 时表示当前处于展开态（点击应返回折叠）。
 * 展开态下本组件不被渲染（全部项已铺开），保留该参数只为图标方向与原实现一一对应。
 */
@Composable
private fun MoreButton(
    expanded: Boolean,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, modifier = Modifier.size(AppIcons.lg)) {
        Icon(imageVector = if (expanded) Icons.AutoMirrored.Outlined.ArrowBack else Icons.Outlined.MoreVert, contentDescription = null, modifier = Modifier.size(AppIcons.md), tint = MaterialTheme.colorScheme.primary)
    }
}

/**
 * 菜单定位策略：把原 `showAtLocation` + `Gravity` 的两个分支搬过来（ADR-0006 §3.1）。
 *
 * 与下拉菜单的 provider 不同——那个是「锚点旁自动翻边」，
 * 这里必须**显式两分支**，因为「菜单绝不遮挡选中文字」这条保证不由边界避让负责：
 * 自动避让只保证不出屏，菜单向上还是向下生长仍需按经验阈值判定。
 *
 * - [growUp] 为 true（`startTopY > 300`）：菜单**底部**对齐选中文字顶部，向上生长；
 * - 否则：菜单**顶部**对齐选中文字底部，向下生长。
 *
 * x 方向按 [startX] 左对齐，与原 `Gravity.START` 一致；再夹进窗口内防出屏。
 *
 * ⚠️ **坐标系换算（踩过一次，勿删）**：前 4 个入参是**内容区坐标**（相对 `binding.root`），
 * 而 `Popup` 的 `IntOffset` 是**窗口坐标**。两者差的 [hostOffsetY] 通常就是状态栏高度。
 * 原实现不用换算，是因为 `PopupWindow.showAtLocation` 的 `Gravity.TOP` 基准是
 * `getWindowVisibleDisplayFrame()`（状态栏**下方**），本就与内容区坐标一致；
 * Copy 到 Compose `Popup` 时若不补这层换算，菜单会整体上移一个状态栏高度，
 * 表现为「页眉附近选词时菜单盖住选中文字」——即 ADR §6.3 第①条的失败现象。
 *
 * [anchorBounds] **不可用于**换算：本 `Popup` 未传 `anchor`，该值为 `IntRect.Zero`。
 */
private class TextActionMenuPositionProvider(
    private val startX: Int,
    private val startTopY: Int,
    private val startBottomY: Int,
    private val windowHeight: Int,
    private val growUp: Boolean,
    private val hostOffsetX: Int = 0,
    private val hostOffsetY: Int = 0,
) : PopupPositionProvider {

    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val maxX = (windowSize.width - popupContentSize.width).coerceAtLeast(0)
        val x = (hostOffsetX + startX).coerceIn(0, maxX)
        // 向上生长时，原实现是 `showAtLocation(Gravity.BOTTOM, yOffset = windowHeight - startTopY)`，
        // 即菜单底边落在 startTopY 上；换算成左上角 y 就是 startTopY - menuHeight。
        val y = if (growUp) {
            (hostOffsetY + startTopY - popupContentSize.height).coerceAtLeast(0)
        } else {
            (hostOffsetY + startBottomY).coerceIn(
                0,
                (windowSize.height - popupContentSize.height).coerceAtLeast(0),
            )
        }
        return IntOffset(x, y)
    }
}

/**
 * 向上生长的阈值（px）。与原 `TextActionMenu.show()` 的字面量 `300` 同源，
 * **不可随意调整** —— 它是「菜单绝不遮挡选中文字」这条保证的经验值（ADR-0006 §3.1）。
 */
private const val MENU_TOP_GROW_THRESHOLD = 300
