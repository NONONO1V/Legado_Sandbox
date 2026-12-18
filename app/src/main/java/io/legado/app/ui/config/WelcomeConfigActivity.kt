package io.legado.app.ui.config

import androidx.compose.runtime.Composable
import io.legado.app.base.BaseComposeActivity

/**
 * 启动界面样式页（入口：主题设置 - 启动界面样式）
 *
 * 配置各子页里第二个搬出 `ConfigActivity` 的。与「精准管理」那种纯跳转页不同，本页
 * 要读写偏好、选图、下载网络图片、弹对话框，宿主因此**只保留返回动作**——这些平台
 * 操作全部内聚在 [WelcomeConfigScreen] 里（用组合内的 `rememberLauncherForActivityResult`
 * 与声明式弹窗），不再需要一个 Fragment 替它执行。
 *
 * 宿主换成 [BaseComposeActivity] 后，系统栏 / 背景图 / 重建合并全部与「我的」页同口径
 * （`setLegadoContent` 无条件 edge-to-edge），不再依赖 `ConfigActivity` 那层 Fragment 容器。
 *
 * 顶栏与内容仍走共享的 `ConfigPageScaffold` + `ConfigSettingsScreen`，所以本页与仍在
 * `ConfigActivity` 下的四个同级页面观感一致。
 */
class WelcomeConfigActivity : BaseComposeActivity() {

    @Composable
    override fun ComposeContent() {
        WelcomeConfigScreen(onBack = { finish() })
    }
}
