package io.legado.app.help.config

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import io.legado.app.R
import io.legado.app.utils.externalFiles
import io.legado.app.utils.getFile
import splitties.init.appCtx

/**
 * 多份底栏图标集的本地存储（JSON 文件 + 图标文件按集分目录）。
 *
 * 图标文件沿用 [NavigationBarConfig] 的目录约定 `externalFiles/navigationBarIcons/<id>/`，
 * 这里只记「集元数据 + 图标路径 Map」。用 JSON 文件而非 Room，是为避免给数据库加表与迁移。
 *
 * 「启用」标记（`isActive`）互斥：同一时刻只有一份生效，按封面图集 `isDefault` 的思路实现。
 */
object NavBarIconSetStore {

    private val gson = Gson()
    private val file = appCtx.externalFiles.getFile("navBarIconSets.json")
    private var cache: MutableList<NavBarIconSet>? = null

    private fun load(): MutableList<NavBarIconSet> {
        cache?.let { return it }
        val list: List<NavBarIconSet> = runCatching {
            if (file.exists()) {
                @Suppress("UNCHECKED_CAST")
                gson.fromJson(
                    file.readText(),
                    object : TypeToken<List<NavBarIconSet>>() {}.type,
                ) as List<NavBarIconSet>
            } else {
                emptyList()
            }
        }.getOrElse { emptyList() }
        val mutable = list.toMutableList()
        // 自愈：历史数据可能有多份都标了 isActive；「当前使用」应互斥，只保留第一份
        if (mutable.count { it.isActive } > 1) {
            val keepId = mutable.first { it.isActive }.id
            mutable.replaceAll { it.copy(isActive = it.id == keepId) }
            runCatching { file.writeText(gson.toJson(mutable)) }
        }
        cache = mutable
        return mutable
    }

    private fun persist() {
        runCatching { file.writeText(gson.toJson(cache)) }
    }

    fun getAll(): List<NavBarIconSet> = load().toList()
    fun get(id: String): NavBarIconSet? = load().firstOrNull { it.id == id }
    fun active(): NavBarIconSet? = load().firstOrNull { it.isActive }

    /** 新增或更新；[NavBarIconSet.isActive] 为 true 时互斥地清掉其它集的激活态 */
    fun upsert(set: NavBarIconSet) {
        val list = load()
        if (set.isActive) {
            list.replaceAll { it.copy(isActive = it.id == set.id) }
        }
        val idx = list.indexOfFirst { it.id == set.id }
        if (idx >= 0) list[idx] = set else list.add(set)
        persist()
    }

    /** 删除集记录，并清掉它占用的图标文件目录 */
    fun delete(id: String) {
        val list = load()
        list.removeAll { it.id == id }
        appCtx.externalFiles.getFile("navigationBarIcons", id).deleteRecursively()
        persist()
    }

    /** 把某集标记为当前启用（互斥） */
    fun setActive(id: String) {
        val list = load()
        list.replaceAll { it.copy(isActive = it.id == id) }
        persist()
    }

    /** 清掉所有集的启用标记（全局图标被重置时调用） */
    fun clearActive() {
        val list = load()
        if (list.none { it.isActive }) return
        list.replaceAll { it.copy(isActive = false) }
        persist()
    }

    /**
     * 启用某集：把它的图标套进全局 [NavigationBarConfig] 并通知底栏刷新。
     */
    fun activate(context: Context, set: NavBarIconSet) {
        val cfg = NavigationBarConfig.activeConfig(context).copySelf().apply {
            icons = set.icons
            updatedAt = System.currentTimeMillis()
        }
        NavigationBarConfig.applyConfig(context, cfg)
        setActive(set.id)
    }

    /**
     * 以**全局实际生效的图标**为准重算「当前使用」的那一集。
     *
     * 兼容手动启用集、重置全局图标等场景：对不上任何集则全部置否。
     */
    fun syncActiveWithGlobal() {
        val list = load()
        val globalIcons = NavigationBarConfig.activeConfig(appCtx).icons
        val activeId = list
            .firstOrNull { it.icons.isNotEmpty() && it.icons == globalIcons }
            ?.id
        if (list.any { it.isActive != (it.id == activeId) }) {
            list.replaceAll { it.copy(isActive = it.id == activeId) }
            persist()
        }
    }

    /**
     * 首次打开画廊时若为空，但全局已有一套自定义图标，则把当前图标收成一份「当前图标」集，
     * 避免升级后画廊空空如也。
     */
    fun seedFromActiveIfEmpty() {
        if (load().isNotEmpty()) return
        val icons = NavigationBarConfig.activeConfig(appCtx).icons
        if (icons.isEmpty()) return
        upsert(
            NavBarIconSet(
                id = "global",
                name = appCtx.getString(R.string.nav_bar_icon_current),
                isActive = true,
                source = "current",
                icons = icons,
            ),
        )
    }
}
