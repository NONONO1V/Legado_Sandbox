package io.legado.app.ui.config

import androidx.compose.runtime.Composable
import io.legado.app.base.BaseComposeActivity

/**
 * 其它设置页（入口：我的 → 其它设置 / 设置 → 日志）
 *
 * 配置各子页里第五个搬出 `ConfigActivity` 的（前四个是精准管理、启动界面样式、封面设置、
 * 主题设置）。本页要读写偏好、选目录、弹对话框、跳转子页面、重启应用，宿主因此
 * **只保留返回动作**——这些平台操作全部内聚在 [OtherConfigScreen] 里（组合内的
 * `rememberLauncherForActivityResult` + 声明式弹窗 + `viewModel()`），
 * 不再需要 `OtherConfigFragment` 替它执行，那套「Screen 抛 Action → Fragment 执行」
 * 的管道也随之去掉。
 *
 * 宿主换成 [BaseComposeActivity] 后，系统栏 / 背景图 / 重建合并全部与「我的」页同口径
 * （`setLegadoContent` 无条件 edge-to-edge），不再依赖 `ConfigActivity` 那层 Fragment 容器。
 *
 * 顶栏与内容仍走共享的 `ConfigPageScaffold` + `ConfigSettingsScreen`，所以本页与仍在
 * `ConfigActivity` 下的同级页面（备份与恢复）观感一致。
 */
class OtherConfigActivity : BaseComposeActivity() {

    @Composable
    override fun ComposeContent() {
        OtherConfigScreen(onBack = { finish() })
    }
}
