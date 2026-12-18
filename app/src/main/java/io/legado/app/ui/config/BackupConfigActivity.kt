package io.legado.app.ui.config

import androidx.compose.runtime.Composable
import io.legado.app.base.BaseComposeActivity

/**
 * 备份与恢复页（入口：我的 → WebDAV 备份）
 *
 * 配置各子页里第六个也是最后一个搬出 `ConfigActivity` 的（前五个是精准管理、
 * 启动界面样式、封面设置、主题设置、其它设置）。本页要读写 WebDAV 偏好、
 * 选备份目录 / 恢复文件、弹四个平台对话框、跑备份与恢复长任务，宿主因此
 * **只保留返回动作**——平台操作全部内聚在 [BackupConfigScreen] 里。
 *
 * 本页迁出后 `ConfigActivity` 不再承载任何子页（六个全部独立），连同 `ConfigTag`
 * 一起删除——留着空分支只会让人以为还能这样跳。
 *
 * 宿主换成 [BaseComposeActivity] 后，系统栏 / 背景图 / 重建合并全部与「我的」页同口径
 * （`setLegadoContent` 无条件 edge-to-edge）。顶栏与内容仍走共享的
 * `ConfigPageScaffold` + `ConfigSettingsScreen`，与五个已迁出的同级页面观感一致。
 */
class BackupConfigActivity : BaseComposeActivity() {

    @Composable
    override fun ComposeContent() {
        BackupConfigScreen(onBack = { finish() })
    }
}
