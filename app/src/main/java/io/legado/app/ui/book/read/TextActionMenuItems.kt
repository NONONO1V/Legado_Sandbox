package io.legado.app.ui.book.read

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.appcompat.view.SupportMenuInflater
import androidx.appcompat.view.menu.MenuBuilder
import io.legado.app.R
import io.legado.app.constant.AppLog
import io.legado.app.help.config.AppConfig
import io.legado.app.utils.isAbsUrl
import io.legado.app.utils.printOnDebug
import io.legado.app.utils.sendToClip
import io.legado.app.utils.share
import io.legado.app.utils.toastOnUi

/**
 * 文本操作菜单的**菜单项构建与点击分发**。菜单的显示形态见 [TextActionMenuPopup]。
 *
 * 从原`TextActionMenu`（`PopupWindow`）里抽出来的纯逻辑部分，不持有任何 View。
 * 目的是把「`MenuItemImpl` → `TextActionItem`」的转换收在一处——
 * 原实现里系统项全部 `itemId = 0`（`Menu.NONE`），Compose 侧必须靠 [TextActionItem.intentKey]
 * 区分才能与按 itemId 存的隐藏集合正确对应（ADR-0006 §3.2）。
 */
object TextActionMenuItems {

    /**
     * 构建菜单项列表。流程与原 `reloadMenuItems()` 一致：
     * 自定义菜单（`R.menu.content_select_action`）+ 系统文本处理菜单
     * → 套用自定义标题 → 按用户排序重排 → 过滤隐藏项。
     *
     * 唯一的改动是**末端的数据载体**：`MenuItemImpl` 在此转成 [TextActionItem]。
     * 中间两步仍借 `MenuBuilder` 反解 XML —— 那是唯一能拿到 `content_select_action`
     * 里 item 定义的方式，改造它属于另一件事，不在本轮范围。
     */
    fun build(context: Context): List<TextActionItem> {
        val myMenu = MenuBuilder(context)
        val otherMenu = MenuBuilder(context)
        SupportMenuInflater(context).inflate(R.menu.content_select_action, myMenu)
        myMenu.visibleItems.forEach { menuItem ->
            TextMenuConfig.getCustomMenuTitle(context, menuItem.itemId)?.let { customTitle ->
                menuItem.title = customTitle
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            initProcessTextMenu(context, otherMenu)
        }

        val hidden = TextMenuConfig.getHiddenMenuItemIds(context)
        val ordered = orderItems(
            myMenu.visibleItems.map { it.toTextActionItem(null) } +
                otherMenu.visibleItems.map { it.toTextActionItem() },
            context,
        )
        return ordered.filter { item ->
            // 系统项按 intentKey 过滤隐藏，自定义项按 itemId —— 与原实现的两种隐藏来源对应。
            when (val key = item.intentKey) {
                null -> item.id !in hidden
                else -> key !in TextMenuConfig.getHiddenProcessTextItems(context)
            }
        }
    }

    /** 按用户配置的顺序重排；配置为空时保持 XML/系统的原始顺序。 */
    private fun orderItems(
        items: List<TextActionItem>,
        context: Context,
    ): List<TextActionItem> {
        val order = TextMenuConfig.getMenuItemOrder(context)
        if (order.isEmpty()) return items
        val byCustomId = items.filter { it.intentKey == null }.associateBy { it.id }
        val ordered = order.mapNotNull { byCustomId[it] }
        // 系统项没有 itemId 排序依据，恒排在自定义项之后，保持原实现的追加语义。
        return ordered + items.filter { it.intentKey == null && it.id !in order } +
            items.filter { it.intentKey != null }
    }

    /**
     * 把 `MenuItemImpl` 转成 [TextActionItem]。
     *
     * @param intentKey 系统项的稳定键；自定义项传 null（由 `R.id.menu_*` 作 `id`）
     */
    private fun androidx.appcompat.view.menu.MenuItemImpl.toTextActionItem(
        intentKey: String? = null,
    ): TextActionItem {
        val resolvedKey = intentKey ?: intent?.let {
            "${it.component?.packageName}/${it.component?.className}"
        }
        return TextActionItem(
            // 系统项原为 itemId=0，这里给一个不会与 R.id.* 冲突的占位 id，
            // 真实标识由 resolvedKey 承担。
            id = intent?.let { 0 } ?: itemId,
            title = title?.toString().orEmpty(),
            intentKey = resolvedKey,
            intent = intent,
        )
    }

    /**
     * 初始化系统文本处理菜单（Android 6.0+）。
     *
     * 与原`onInitializeMenu` 的差别：原实现把 `title` 与 `packageName/className`
     * 一起挂在 `MenuItemImpl` 上（title 进 `title` 字段、类名进 `intent`），
     * 这里拆成 [TextActionItem.title] + [TextActionItem.intentKey] 两个字段，
     * 语义相同但不再依赖 `MenuItemImpl` 同时承载展示与标识两件事。
     */
    private fun initProcessTextMenu(context: Context, menu: MenuBuilder) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        runCatching {
            val hidden = TextMenuConfig.getHiddenProcessTextItems(context)
            var order = 100
            for (info in context.packageManager.queryIntentActivities(
                Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain"),
                0,
            )) {
                val pkg = info.activityInfo.packageName
                val cls = info.activityInfo.name
                val itemKey = TextMenuConfig.getProcessTextItemKey(pkg, cls)
                if (itemKey in hidden) continue
                val title = TextMenuConfig.getCustomProcessTextTitle(context, itemKey)
                    ?: info.loadLabel(context.packageManager)
                menu.add(android.view.Menu.NONE, android.view.Menu.NONE, order++, title)
                    .intent = Intent()
                    .setAction(Intent.ACTION_PROCESS_TEXT)
                    .setType("text/plain")
                    .putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, false)
                    .setClassName(pkg, cls)
            }
        }.onFailure {
            context.toastOnUi(
                context.getString(
                    R.string.text_menu_load_process_text_failed,
                    it.localizedMessage,
                ),
            )
        }
    }

    /**
     * 分发菜单项点击。
     *
     * @return true 表示已处理（宿主不再重复处理）；false 表示交回宿主
     *   （对应原实现「先试 `callBack.onMenuItemSelected`，返回 false 自己处理」的顺序）
     */
    fun onItemClick(context: Context, item: TextActionItem, selectedText: String): Boolean = when {
        item.id == R.id.menu_copy -> {
            context.sendToClip(selectedText)
            true
        }

        item.id == R.id.menu_share_str -> {
            context.share(selectedText)
            true
        }

        item.id == R.id.menu_browser -> {
            runCatching {
                val intent = if (selectedText.isAbsUrl()) {
                    Intent(Intent.ACTION_VIEW).apply { data = Uri.parse(selectedText) }
                } else {
                    Intent(Intent.ACTION_WEB_SEARCH).apply {
                        putExtra(SearchManager.QUERY, selectedText)
                    }
                }
                context.startActivity(intent)
            }.onFailure {
                it.printOnDebug()
                context.toastOnUi(it.localizedMessage ?: "ERROR")
            }
            true
        }

        // 其余均为系统文本处理项：把选中文本交给目标应用
        else -> item.intent?.let { intent ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                runCatching {
                    context.startActivity(
                        intent.putExtra(Intent.EXTRA_PROCESS_TEXT, selectedText),
                    )
                }.onFailure { e ->
                    AppLog.put("执行文本菜单操作出错\n$e", e, true)
                }
            }
            true
        } ?: false
    }

    /**
     * 长按「朗读」菜单项：切换「朗读选中内容」↔「从选择处开始一直朗读」。
     *
     * 这个开关是**全局配置**，只有 [io.legado.app.R.id.menu_aloud] 消费它
     * （见 `ReadBookActivity.onMenuItemSelected`）——所以长按入口也只挂在「朗读」项上。
     * 原实现给**每个**菜单项都注册了同一切换（`TextActionMenu` 的 `registerListener`），
     * 于是长按「复制」也会弹出「切换为从选择的地方开始一直朗读」，收窄为仅朗读项。
     *
     * 两句提示原先硬编码在 `TextActionMenu` 内，按项目硬规则收进 `strings.xml`
     * （ADR-0006 §4 末项）。**文案逐字保留未改**——迁移只改承载位置，
     * 不改用户可见文字，避免把一次 UI 外壳改造变成一次文案变更。
     */
    fun toggleSpeakMode(context: Context): Boolean {
        val resId = if (AppConfig.contentSelectSpeakMod == 0) {
            AppConfig.contentSelectSpeakMod = 1
            R.string.speak_from_select_mode
        } else {
            AppConfig.contentSelectSpeakMod = 0
            R.string.speak_select_content_mode
        }
        context.toastOnUi(context.getString(resId))
        return true
    }
}
