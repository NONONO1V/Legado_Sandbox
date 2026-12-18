package io.legado.app.lib.theme

import android.content.Context
import android.graphics.Typeface
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.ContextCompat
import io.legado.app.R
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.theme.UiFontConfig
import io.legado.app.ui.theme.UiFontLoader
import io.legado.app.ui.theme.UiFontRole
import io.legado.app.ui.widget.TitleBar
import io.legado.app.utils.dpToPx

/** 根据系统字体设置返回对应的 Typeface */
fun Context.uiTypeface(): Typeface = when (AppConfig.systemTypefaces) {
    1 -> Typeface.SERIF
    2 -> Typeface.MONOSPACE
    else -> Typeface.SANS_SERIF
}

/**
 * 界面字体角色在 View 侧的 [Typeface]。
 *
 * Compose 侧的同源口径是 `io.legado.app.ui.theme.rememberAppFonts`：用户导入的字体
 * 文件优先，没配才回落系统族。这里是那份设置在 View 侧的出口，给只能吃 `Typeface`
 * 的渲染器用（Markwon 的代码块 / 标题 span、Canvas 画字）。
 *
 * 三个角色的回落与 `rememberAppFonts` 逐条对齐，**不要在这里另写一套优先级**：
 * - Body / Heading：回落「界面字体」设置（[uiTypeface]）。标题的字重由使用方的
 *   span 决定，这里不额外加粗——加粗会让标题与 Compose 侧的取值不一致
 * - Mono：回落系统等宽
 */
fun Context.uiTypefaceForRole(role: UiFontRole): Typeface {
    val weights = UiFontConfig.weightsOf(role)
    preferredFontPath(weights, role)?.let { path ->
        UiFontLoader.typeface(path)?.let { return it }
    }
    return when (role) {
        UiFontRole.Mono -> Typeface.MONOSPACE
        else -> uiTypeface()
    }
}

/** 取哪个字重档：标题优先粗体，其余角色优先 Normal */
private fun preferredFontPath(
    weights: Map<FontWeight, String>,
    role: UiFontRole,
): String? {
    if (role == UiFontRole.Heading) {
        for (weight in listOf(FontWeight.Bold, FontWeight.SemiBold, FontWeight.Medium)) {
            weights[weight]?.let { return it }
        }
    }
    return weights[FontWeight.Normal] ?: weights.values.firstOrNull()
}

/**
 * 递归设置 View 树的字体。
 * 跳过 TitleBar 和标记了 ui_title_typeface_role 的 View（如标题标签）。
 */
fun View.applyUiBodyTypefaceDeep(typeface: Typeface) {
    when (this) {
        is TitleBar -> return
        is TextView -> {
            if (getTag(R.id.ui_title_typeface_role) == true) return
            if (this.typeface != typeface) {
                this.typeface = typeface
            }
        }
        is ViewGroup -> {
            for (index in 0 until childCount) {
                getChildAt(index).applyUiBodyTypefaceDeep(typeface)
            }
        }
    }
}

/** 应用标签样式：小字号、次要色 */
fun TextView.applyUiLabelStyle(context: Context) {
    setTag(R.id.ui_title_typeface_role, false)
    typeface = context.uiTypeface()
    textSize = 14f
    setTextColor(ContextCompat.getColor(context, R.color.secondaryText))
}

/** 应用区块标题样式：中字号、主色 */
fun TextView.applyUiSectionTitleStyle(context: Context) {
    setTag(R.id.ui_title_typeface_role, true)
    typeface = context.uiTypeface()
    textSize = 15f
    setTextColor(ContextCompat.getColor(context, R.color.primaryText))
}

/** 应用输入框样式：自动设置字号、行数限制、内边距 */
fun EditText.applyUiInputStyle(context: Context, minLines: Int = 1) {
    setTag(R.id.ui_title_typeface_role, false)
    typeface = context.uiTypeface()
    textSize = 15f
    this.minLines = minLines
    maxLines = if (minLines > 1) 8 else 2
    setSingleLine(minLines == 1)
    minHeight = if (minLines > 1) 92.dpToPx() else 44.dpToPx()
    setTextColor(ContextCompat.getColor(context, R.color.primaryText))
    setHintTextColor(ContextCompat.getColor(context, R.color.secondaryText))
    val horizontal = 12.dpToPx()
    val vertical = if (minLines > 1) 10.dpToPx() else 8.dpToPx()
    setPadding(horizontal, vertical, horizontal, vertical)
}
