package io.legado.app.ui.config.navbar.appearance

import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.help.config.NavBarIconSet
import io.legado.app.help.config.NavBarIconSetStore
import io.legado.app.help.config.NavigationBarConfig
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi

/**
 * 「底栏图标集」画廊宿主：列出所有导入过的底栏图标包，可预览、切换启用、删除。
 *
 * 编辑当前生效集的逐项图标仍走 [NavBarIconActivity]（从「已启用」集的「编辑」进入）。
 */
class NavBarIconGalleryActivity : BaseComposeActivity() {

    private var sets by mutableStateOf(emptyList<NavBarIconSet>())

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        // 先按已有主题回填（兼容旧版「导入未应用就没入集」），再兜底播种，最后读列表
        NavBarIconSetStore.backfillFromThemes()
        NavBarIconSetStore.seedFromActiveIfEmpty()
        load()
    }

    @Composable
    override fun ComposeContent() {
        NavBarIconGalleryScreen(
            sets = sets,
            onActivate = { activate(it) },
            onDelete = { delete(it) },
            onEdit = { startActivity<NavBarIconActivity>() },
            onBack = { finish() },
        )
    }

    private fun load() {
        sets = NavBarIconSetStore.getAll()
    }

    private fun activate(set: NavBarIconSet) {
        NavBarIconSetStore.activate(this, set)
        load()
        toastOnUi(getString(R.string.nav_bar_icon_set_activated, set.name))
    }

    private fun delete(set: NavBarIconSet) {
        val wasActive = set.isActive
        NavBarIconSetStore.delete(set.id)
        // 删掉的是当前启用集：把全局图标复位为默认（`MsIcons.*` 矢量图标）
        if (wasActive) {
            val cfg = NavigationBarConfig.activeConfig(this).copySelf().apply {
                icons = emptyMap()
                updatedAt = System.currentTimeMillis()
            }
            NavigationBarConfig.applyConfig(this, cfg)
        }
        load()
    }
}
