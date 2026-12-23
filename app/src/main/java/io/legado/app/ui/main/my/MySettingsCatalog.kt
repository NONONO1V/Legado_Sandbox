package io.legado.app.ui.main.my

import io.legado.app.R
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Brightness4
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Headset
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.RssFeed
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.FindReplace
import androidx.compose.material.icons.outlined.Tune

/**
 * 「我的」页的静态结构定义。
 *
 * 行顺序、分组、图标与文案资源集中在此。`key` 是稳定的动作标识，沿用旧版偏好页的偏好键，
 * 保证"哪一行点什么"不随文案改动而漂移。分组的可见性随 `debugMode` 变化，
 * 因此入口是 [visibleSections] 而不是一个常量列表。
 *
 * ## 分组口径：按「做什么」切，不按「它在旧版哪一屏」切
 *
 * 旧结构是「无标题首组（7 行）+ 设置（3）+ 其它（3）+ 无标题尾组（2）」，问题是：
 * 主题模式与主题设置被拆到两组（用户形不成"外观设置在哪"的预期）、
 * 「设置」组里只有 3 行而首组里躺着两个真正的设置项、「其它」是无信息量的兜底名。
 *
 * 现按用途切成 4 + 1 组，每组 2–4 行、标题都有明确语义：
 *
 * | 组 | 行 |
 * |----|----|
 * | 内容与规则 | 书源、目录规则、替换净化、字典规则 |
 * | 外观与主题 | 主题模式、主题设置 |
 * | 数据 | 书签、阅读记录、备份与恢复、精准管理 |
 * | 服务与系统 | 语音配置、Web 服务、AI 助手、其它设置、调试工具（仅调试模式） |
 * | （无标题） | 关于、退出 |
 *
 * 末组不加标题：只有「关于 / 退出」两行，且组标题会与「关于」行重名出现两次。
 *
 * 图标一律用 Lucide 矢量图，不再走 `R.drawable.ic_*` 那批旧资源：旧图标在风格与线宽上和
 * 其它页面（书架、各设置页）对不上，而同一批入口在别处早已是 Lucide。
 */
internal object MySettingsCatalog {

    private val sections: List<MySettingsSection> = listOf(
        MySettingsSection(
            titleRes = R.string.my_section_content,
            rows = listOf(
                MySettingsRow(
                    key = "bookSourceManage",
                    icon = Icons.Outlined.MenuBook,
                    titleRes = R.string.book_source_manage,
                    summaryRes = R.string.book_source_manage_desc,
                ),
                MySettingsRow(
                    key = "rssSourceManage",
                    icon = Icons.Outlined.RssFeed,
                    titleRes = R.string.rss_source_manage,
                    summaryRes = R.string.rss_source_manage_desc,
                ),
                MySettingsRow(
                    key = "txtTocRuleManage",
                    icon = Icons.Outlined.LibraryBooks,
                    titleRes = R.string.txt_toc_rule,
                    summaryRes = R.string.config_txt_toc_rule,
                ),
                MySettingsRow(
                    key = "replaceManage",
                    icon = Icons.Outlined.FindReplace,
                    titleRes = R.string.replace_purify,
                    summaryRes = R.string.replace_purify_desc,
                ),
                MySettingsRow(
                    key = "dictRuleManage",
                    icon = Icons.Outlined.Translate,
                    titleRes = R.string.dict_rule,
                    summaryRes = R.string.config_dict_rule,
                ),
            ),
        ),
        MySettingsSection(
            titleRes = R.string.my_section_appearance,
            rows = listOf(
                // 主题模式与主题设置必须同组：前者切日夜、后者配外观，
                // 拆到两组的话用户没法形成"外观相关的都在这"的预期
                MySettingsRow(
                    key = "themeMode",
                    icon = Icons.Outlined.Brightness4,
                    titleRes = R.string.theme_mode,
                    summaryRes = R.string.theme_mode_desc,
                    kind = MySettingsRowKind.ThemeMode,
                ),
                MySettingsRow(
                    key = "theme_setting",
                    icon = Icons.Outlined.Palette,
                    titleRes = R.string.theme_setting,
                    summaryRes = R.string.theme_setting_s,
                ),
            ),
        ),
        MySettingsSection(
            titleRes = R.string.my_section_data,
            rows = listOf(
                MySettingsRow(
                    key = "bookmark",
                    icon = Icons.Outlined.Bookmark,
                    titleRes = R.string.bookmark,
                    summaryRes = R.string.all_bookmark,
                ),
                MySettingsRow(
                    key = "readRecord",
                    icon = Icons.Outlined.History,
                    titleRes = R.string.read_record,
                    summaryRes = R.string.read_record_summary,
                ),
                MySettingsRow(
                    key = "web_dav_setting",
                    icon = Icons.Outlined.Storage,
                    titleRes = R.string.backup_restore,
                    summaryRes = R.string.web_dav_set_import_old,
                ),
                MySettingsRow(
                    key = "preciseManage",
                    icon = Icons.Outlined.Tune,
                    titleRes = R.string.precise_manage,
                    summaryRes = R.string.precise_manage_summary,
                ),
            ),
        ),
        MySettingsSection(
            titleRes = R.string.my_section_service,
            rows = listOf(
                MySettingsRow(
                    key = "voiceConfig",
                    icon = Icons.Outlined.Headset,
                    titleRes = R.string.voice_config,
                    summaryRes = R.string.voice_config_summary,
                ),
                MySettingsRow(
                    key = "webService",
                    icon = Icons.Outlined.Public,
                    titleRes = R.string.web_service,
                    summaryRes = R.string.web_service_desc,
                    kind = MySettingsRowKind.WebService,
                    // 整行就是开关，右箭头无意义
                    showChevron = false,
                ),
                MySettingsRow(
                    key = "aiSourceAssistant",
                    icon = Icons.Outlined.AutoAwesome,
                    titleRes = R.string.ai_source_assistant,
                    summaryRes = R.string.ai_source_assistant_desc,
                ),
                MySettingsRow(
                    key = "setting",
                    icon = Icons.Outlined.Settings,
                    titleRes = R.string.other_setting,
                    summaryRes = R.string.other_setting_s,
                ),
                MySettingsRow(
                    key = "debugTools",
                    icon = Icons.Outlined.BugReport,
                    titleRes = R.string.debug_tools,
                    summaryRes = R.string.debug_tools_desc,
                    debugOnly = true,
                ),
            ),
        ),
        MySettingsSection(
            titleRes = null,
            rows = listOf(
                MySettingsRow(
                    key = "about",
                    icon = Icons.Outlined.Info,
                    titleRes = R.string.about,
                ),
                MySettingsRow(
                    key = "exit",
                    icon = Icons.Outlined.Logout,
                    titleRes = R.string.exit,
                    kind = MySettingsRowKind.Exit,
                    danger = true,
                    showChevron = false,
                ),
            ),
        ),
    )

    /**
     * 当前应展示的分组。
     *
     * 组内只按可见性过滤，整组不可见时连标题一起去掉——否则会出现只有标题没有内容的空面板。
     */
    fun visibleSections(showDebugTools: Boolean): List<MySettingsSection> = sections.mapNotNull { section ->
        val rows = section.rows.filter { !it.debugOnly || showDebugTools }
        rows.takeIf { it.isNotEmpty() }?.let { MySettingsSection(section.titleRes, it) }
    }
}
