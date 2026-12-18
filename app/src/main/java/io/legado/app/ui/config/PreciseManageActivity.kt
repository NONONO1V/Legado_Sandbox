package io.legado.app.ui.config

import androidx.compose.runtime.Composable
import io.legado.app.base.BaseComposeActivity

/**
 * 精准管理页（入口：我的 - 精准管理；调试日志页菜单也有直达项）
 *
 * 配置各子页里第一个搬出 `ConfigActivity` 的：本页七项**全部是跳转**，不读写偏好、
 * 没有 ActivityResult / 子 Fragment 弹窗，是六页里风险最低的一页，拿它当
 * 「子页去 Fragment、直连 Screen」的样板，其余五页照此推进。
 *
 * 宿主换成 [BaseComposeActivity] 后，系统栏 / 背景图 / 重建合并全部与「我的」页同口径
 * （`setLegadoContent` 无条件 edge-to-edge），不再依赖 `ConfigActivity` 那层
 * Fragment 容器与它补的 `enableEdgeToEdge()`。
 *
 * 顶栏与内容仍走共享的 `ConfigPageScaffold` + `ConfigSettingsScreen`，所以本页与
 * 仍在 `ConfigActivity` 下的五个同级页面观感一致。
 */
class PreciseManageActivity : BaseComposeActivity() {

    @Composable
    override fun ComposeContent() {
        PreciseManageScreen(onBack = { finish() })
    }
}
