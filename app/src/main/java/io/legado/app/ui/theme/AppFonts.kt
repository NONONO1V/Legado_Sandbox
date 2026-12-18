package io.legado.app.ui.theme

import androidx.compose.material3.MaterialTheme

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.text.font.FontFamily

/**
 * 界面字体族。
 *
 * ## 不再随包分发字体
 *
 * 早先内置 Geist（拉丁，6 个文件约 410KB）与 Noto Sans SC（汉字，单个 10.3MB）；
 * 后者是仓库里体积最大的文件，且需要 `scripts/patch_cjk_punct_cmap.py` 从 Geist 的
 * cmap 里摘掉全角标点码位、让它们回落到 Noto 才有正确的 1em 宽度——一套只为这两个
 * 文件服务的维护成本。现在两者都已移除，界面字体直接取系统族。
 *
 * 取舍是明确的：字形、字重、全角标点宽度改由设备决定，不同机型之间会有细微差异；
 * 换来的是安装包少约 10.7MB，且不再需要补丁脚本。需要指定字体时走「界面字体」
 * 导入（[customFontFamily]），**不要**再往 `res/font` 里加文件。
 *
 * ## 两个族的分工
 *
 * - [AppFontFamily]：`FontFamily.SansSerif`，正文与标题。汉字由系统的 CJK 字体承担。
 * - [AppMonoFontFamily]：`FontFamily.Monospace`，数字、时间、代码、需要竖向对齐的数值。
 */
val AppFontFamily: FontFamily = FontFamily.SansSerif

/** 等宽字体族：系统 monospace。数字、代码、统计数值用它。 */
val AppMonoFontFamily: FontFamily = FontFamily.Monospace

/**
 * 界面字体在某一时刻的完整取值：正文 / 标题 / 等宽三个角色各自一个族。
 *
 * 三者可以是系统族（[AppFontFamily] / [AppMonoFontFamily]），也可以是用户导入的
 * 字体文件（[customFontFamily]）。默认值即"全部用系统族"。
 *
 * @param body 正文族
 * @param heading 标题族；未配自定义字体时与 [body] 同为 [AppFontFamily]，
 *   这是历史行为——标题原本就没有独立族
 * @param mono 等宽族
 */
data class AppFonts(
    val body: FontFamily,
    val heading: FontFamily,
    val mono: FontFamily,
)

/**
 * 界面三族字体的注入点，由 [LegadoTheme] 提供。
 *
 * 用 `compositionLocalOf`（而非 static）：字体变了要精确重组读过它的地方，
 * 不是整棵树重建。
 *
 * ## 组件该读哪一族
 *
 * 组件里**不要**再写 [AppFontFamily] —— 那是默认族常量。写死它就等于这一处永远
 * 不受自定义字体影响（自定义字体只作用在读了 [LocalAppFonts] 的地方）。按语义读：
 *
 * - `LocalAppFonts.current.heading`：标题。页标题、卡片/分组/弹窗标题、章节名、
 *   以及 `MaterialTheme.typography.titleLarge` 以上的大字号文本。
 * - `LocalAppFonts.current.body`：正文。正文、副标题、说明、按钮、标签、输入框。
 *   拿不准就选它——它是绝大多数界面的默认归属。
 * - `LocalAppFonts.current.mono`：等宽。数字、时间、文件大小/时长、路径、代码、
 *   需要竖向对齐的统计数值。
 *
 * 判据**不是字号**：一个 12sp 的时间戳仍是 mono，一个 20sp 的按钮文字仍是 body。
 * 看的是这段文本在界面里扮演什么角色，不是它有多大。
 *
 * ## 优先级
 *
 * 自定义字体 > 「界面字体」设置（[io.legado.app.help.config.AppConfig.systemTypefaces]，
 * 0 无衬线 / 1 衬线 / 2 等宽）> 系统默认族。回落口径集中在 [rememberAppFonts] 一处，
 * 不要再在别处重复算。
 */
val LocalAppFonts = compositionLocalOf {
    AppFonts(
        body = AppFontFamily,
        heading = AppFontFamily,
        mono = AppMonoFontFamily,
    )
}
