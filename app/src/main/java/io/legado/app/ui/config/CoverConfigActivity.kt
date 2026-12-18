package io.legado.app.ui.config

import androidx.compose.runtime.Composable
import io.legado.app.base.BaseComposeActivity

/**
 * 封面设置页（入口：主题设置 - 封面设置）
 *
 * 配置各子页里第三个搬出 `ConfigActivity` 的（前两个是精准管理、启动界面样式）。
 * 本页要读写偏好、选图、查图集、弹对话框、跳转子页面，宿主因此**只保留返回动作**——
 * 这些平台操作全部内聚在 [CoverConfigScreen] 里（组合内的
 * `rememberLauncherForActivityResult` + 声明式弹窗），不再需要 `CoverConfigFragment`
 * 替它执行，那套「Screen 抛 Action → Fragment 执行」的管道也随之去掉。
 *
 * 宿主换成 [BaseComposeActivity] 后，系统栏 / 背景图 / 重建合并全部与「我的」页同口径
 * （`setLegadoContent` 无条件 edge-to-edge），不再依赖 `ConfigActivity` 那层 Fragment 容器。
 *
 * 顶栏与内容仍走共享的 `ConfigPageScaffold` + `ConfigSettingsScreen`，所以本页与仍在
 * `ConfigActivity` 下的三个同级页面（其它设置 / 主题设置 / 备份与恢复）观感一致。
 */
class CoverConfigActivity : BaseComposeActivity() {

    @Composable
    override fun ComposeContent() {
        CoverConfigScreen(onBack = { finish() })
    }
}
