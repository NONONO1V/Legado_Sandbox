package io.legado.app.ui.config.theme.legacy

import androidx.compose.runtime.Composable
import io.legado.app.base.BaseComposeActivity

/**
 * 主题设置页（入口：我的 → 主题设置）
 *
 * 配置各子页里第四个搬出 `ConfigActivity` 的（前三个是精准管理、启动界面样式、封面设置）。
 * 本页要读写偏好、选背景图 / 字体文件、弹对话框、跳转子页面、重建界面，宿主因此
 * **只保留返回动作**——这些平台操作全部内聚在 [ThemeConfigScreen] 里（组合内的
 * `rememberLauncherForActivityResult` + 声明式弹窗），不再需要 `ThemeConfigFragment`
 * 替它执行，那套「Screen 抛 Action → Fragment 执行」的管道也随之去掉。
 *
 * 宿主换成 [BaseComposeActivity] 后，系统栏 / 背景图 / 重建合并全部与「我的」页同口径
 * （`setLegadoContent` 无条件 edge-to-edge），不再依赖 `ConfigActivity` 那层 Fragment 容器。
 *
 * 顶栏与内容仍走共享的 `ConfigPageScaffold` + `ConfigSettingsScreen`，所以本页与仍在
 * `ConfigActivity` 下的两个同级页面（其它设置 / 备份与恢复）观感一致。
 */
class ThemeConfigActivity : BaseComposeActivity() {

    @Composable
    override fun ComposeContent() {
        ThemeConfigScreen(onBack = { finish() })
    }
}
