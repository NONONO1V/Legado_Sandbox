package io.legado.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.legado.app.help.config.AppConfig

/**
 * 这是旧字号标度的兼容别名，不再作为 M3 数值来源。
 *
 * 数值维持 `text-xs`~`text-4xl`（12/14/16/18/20/24/30/36）——200+ 处未迁完的
 * Sh* 存量页直接读这些常量，改值会让它们的字号突变、破坏既有布局，因此**刻意不动**。
 *
 * M3 的 type scale（label 11/12/14、body 12/14/16、title 14/16/22、headline 24/28/32、
 * display 36/45/57）由 [M3Tokens.TypeScale] 定义，经 [rememberAppTypography] 注入
 * `MaterialTheme.typography`，**只作用于 M3 页面**。两套标度并存是迁移期的既定状态：
 * 存量页保持旧观感，新页走 M3，各按各自的口径，互不串味。
 *
 * 新代码一律用 `MaterialTheme.typography.*`，不要读这些常量。
 */
object ReedenTypeScale {

    /** 12/16——辅助说明、角标、时间戳 */
    val xs = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal)

    /** 14/20——正文次要、列表副标题、按钮文字 */
    val sm = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal)

    /** 16/24——正文 */
    val base = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Normal)

    /** 18/28——小标题 */
    val lg = TextStyle(fontSize = 18.sp, lineHeight = 28.sp, fontWeight = FontWeight.Medium)

    /** 20/28——卡片标题、分组标题 */
    val xl = TextStyle(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold)

    /** 24/32——页标题 */
    val x2l = TextStyle(fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold)

    /** 30/36——大数字、统计值 */
    val x3l = TextStyle(fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold)

    /** 36/40——封面数字、年度目标一类的大字 */
    val x4l = TextStyle(fontSize = 36.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold)
}

/**
 * 应用排版档位，经 [LegadoTheme] 注入 `MaterialTheme.typography`。
 *
 * 字号 / 行高 / 字重一律取 **M3 官方 type scale**（[M3Tokens.TypeScale]），
 * 字体取 [LocalAppFonts]（自定义字体优先，未配置时回落系统无衬线族，不再随包分发字体）。
 * 15 个档位逐一映射到 M3 同名档，业务页面按 `docs/project-rules/compose/material3.md` 消费。
 * 旧字号标度仅是未迁移 Sh* 存量组件的兼容别名，不再是这里的数值来源。
 *
 * 用户「界面字体」设置（[AppConfig.systemTypefaces]，0 无衬线 / 1 衬线 / 2 等宽）仍然生效，
 * 但只在**没导入自定义 Body 字体**时作为回落——口径见 [rememberAppFonts]。
 */
@Composable
fun rememberAppTypography(): Typography {
    // 正文族统一从 [LocalAppFonts] 取：自定义字体优先，没配才回落「界面字体」设置。
    // 不要在这里再算一遍 systemTypefaces —— 回落口径已在 rememberAppFonts() 里定死，
    // 两处各写一份必然漂移。
    val bodyFontFamily = LocalAppFonts.current.body
    // 标题族：没配自定义字体时 [LocalAppFonts] 给的就是系统无衬线族（与正文同族，
    // 历史行为），配了之后才与正文分开
    val headingFontFamily = LocalAppFonts.current.heading
    val s = M3Tokens.TypeScale
    return remember(bodyFontFamily, headingFontFamily) {
        Typography(
            // 标题档统一带 fontSynthesis：自定义字体通常只有一个字重（见
            // [customFontFamily]），不显式打开合成的话 SemiBold/Bold 会渲染成常规字重
            displayLarge = s.displayLarge.copy(
                fontFamily = headingFontFamily,
                fontSynthesis = FontSynthesis.All,
            ),
            displayMedium = s.displayMedium.copy(
                fontFamily = headingFontFamily,
                fontSynthesis = FontSynthesis.All,
            ),
            displaySmall = s.displaySmall.copy(
                fontFamily = headingFontFamily,
                fontSynthesis = FontSynthesis.All,
            ),
            headlineLarge = s.headlineLarge.copy(
                fontFamily = headingFontFamily,
                fontSynthesis = FontSynthesis.All,
            ),
            headlineMedium = s.headlineMedium.copy(
                fontFamily = headingFontFamily,
                fontSynthesis = FontSynthesis.All,
            ),
            headlineSmall = s.headlineSmall.copy(
                fontFamily = headingFontFamily,
                fontSynthesis = FontSynthesis.All,
            ),
            titleLarge = s.titleLarge.copy(
                fontFamily = headingFontFamily,
                fontSynthesis = FontSynthesis.All,
            ),
            titleMedium = s.titleMedium.copy(
                fontFamily = headingFontFamily,
                fontSynthesis = FontSynthesis.All,
            ),
            titleSmall = s.titleSmall.copy(
                fontFamily = headingFontFamily,
                fontSynthesis = FontSynthesis.All,
            ),
            bodyLarge = s.bodyLarge.copy(
                fontFamily = bodyFontFamily,
                fontSynthesis = FontSynthesis.All,
            ),
            bodyMedium = s.bodyMedium.copy(
                fontFamily = bodyFontFamily,
                fontSynthesis = FontSynthesis.All,
            ),
            bodySmall = s.bodySmall.copy(
                fontFamily = bodyFontFamily,
                fontSynthesis = FontSynthesis.All,
            ),
            labelLarge = s.labelLarge.copy(
                fontFamily = bodyFontFamily,
                fontSynthesis = FontSynthesis.All,
            ),
            labelMedium = s.labelMedium.copy(
                fontFamily = bodyFontFamily,
                fontSynthesis = FontSynthesis.All,
            ),
            labelSmall = s.labelSmall.copy(
                fontFamily = bodyFontFamily,
                fontSynthesis = FontSynthesis.All,
            ),
        )
    }
}
