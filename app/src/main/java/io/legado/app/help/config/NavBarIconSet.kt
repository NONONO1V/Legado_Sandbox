package io.legado.app.help.config

/**
 * 一份「底栏图标集」，保存一组可切换的底栏条目图标。
 *
 * 与 [NavigationBarConfig.icons] 同一套 key（"{条目key}_{状态}" → 图标文件绝对路径），
 * 区别在于这里存的是「可切换的多份」，而 [NavigationBarConfig] 只有一份全局生效。
 * 启用某集即把它的 [icons] 套进全局配置（见 [NavBarIconSetStore.activate]）。
 */
data class NavBarIconSet(
    val id: String,
    val name: String,
    val isActive: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    /** 来源标识：主题导入为 "theme:<themeId>"，手动编辑当前图标为 "current" */
    val source: String = "",
    val icons: Map<String, String> = emptyMap(),
)
