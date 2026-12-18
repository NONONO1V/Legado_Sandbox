@file:Suppress("unused")

package io.legado.app.lib.theme

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import androidx.annotation.ColorInt
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import io.legado.app.R
import io.legado.app.ui.theme.appThemeColors
import io.legado.app.utils.ColorUtils
import io.legado.app.utils.dpToPx

/**
 * @author Karim Abou Zeid (kabouzeid)
 */
@ColorInt
fun Context.getPrimaryTextColor(dark: Boolean): Int = if (dark) {
    ContextCompat.getColor(this, R.color.md_light_primary_text)
} else {
    ContextCompat.getColor(this, R.color.md_dark_primary_text)
}

@ColorInt
fun Context.getSecondaryTextColor(dark: Boolean): Int = if (dark) {
    ContextCompat.getColor(this, R.color.md_light_secondary)
} else {
    ContextCompat.getColor(this, R.color.md_dark_primary_text)
}

@ColorInt
fun Context.getPrimaryDisabledTextColor(dark: Boolean): Int = if (dark) {
    ContextCompat.getColor(this, R.color.md_light_disabled)
} else {
    ContextCompat.getColor(this, R.color.md_dark_disabled)
}

@ColorInt
fun Context.getSecondaryDisabledTextColor(dark: Boolean): Int = if (dark) {
    ContextCompat.getColor(
        this,
        androidx.appcompat.R.color.secondary_text_disabled_material_light,
    )
} else {
    ContextCompat.getColor(
        this,
        androidx.appcompat.R.color.secondary_text_disabled_material_dark,
    )
}

val Context.primaryColor: Int
    get() = ThemeStore.primaryColor(this)

val Context.primaryColorDark: Int
    get() = ThemeStore.primaryColorDark(this)

val Context.accentColor: Int
    get() = ThemeStore.accentColor(this)

val Context.backgroundColor: Int
    get() = ThemeStore.backgroundColor(this)

val Context.bottomBackground: Int
    get() = ThemeStore.bottomBackground(this)

val Context.primaryTextColor: Int
    get() = getPrimaryTextColor(isDarkTheme)

val Context.transparentNavBar: Boolean
    get() = ThemeStore.transparentNavBar(this)

val Context.secondaryTextColor: Int
    get() = getSecondaryTextColor(isDarkTheme)

val Context.primaryDisabledTextColor: Int
    get() = getPrimaryDisabledTextColor(isDarkTheme)

val Context.secondaryDisabledTextColor: Int
    get() = getSecondaryDisabledTextColor(isDarkTheme)

val Fragment.primaryColor: Int
    get() = ThemeStore.primaryColor(requireContext())

val Fragment.primaryColorDark: Int
    get() = ThemeStore.primaryColorDark(requireContext())

val Fragment.accentColor: Int
    get() = ThemeStore.accentColor(requireContext())

val Fragment.backgroundColor: Int
    get() = ThemeStore.backgroundColor(requireContext())

val Fragment.bottomBackground: Int
    get() = ThemeStore.bottomBackground(requireContext())

val Fragment.primaryTextColor: Int
    get() = requireContext().getPrimaryTextColor(isDarkTheme)

val Fragment.secondaryTextColor: Int
    get() = requireContext().getSecondaryTextColor(isDarkTheme)

val Fragment.primaryDisabledTextColor: Int
    get() = requireContext().getPrimaryDisabledTextColor(isDarkTheme)

val Fragment.secondaryDisabledTextColor: Int
    get() = requireContext().getSecondaryDisabledTextColor(isDarkTheme)

val Context.buttonDisabledColor: Int
    get() = if (isDarkTheme) {
        ContextCompat.getColor(this, R.color.md_dark_disabled)
    } else {
        ContextCompat.getColor(this, R.color.md_light_disabled)
    }

/**
 * 背景是浅色（**文字该用深色**）。
 *
 * 名字是历史遗留，含义其实是 `isLightBackground`：所有用到它的地方都是
 * `getPrimaryTextColor(isDarkTheme)` —— true 取深色文字、false 取白色文字。
 * 所以判定依据必须是**背景**的明暗。
 *
 * 此前按主题主色的明暗判断（`isColorLight(primaryColor)`）：主色是强调色，与页面底色
 * 不是一回事，深色主色配浅色页面时会把正文判成白字压白底。改成取色桥的背景判定。
 */
val Context.isDarkTheme: Boolean
    get() = appThemeColors().isLightBackground

val Fragment.isDarkTheme: Boolean
    get() = requireContext().isDarkTheme

val Context.filletBackground: GradientDrawable
    get() {
        val background = GradientDrawable()
        background.cornerRadius = 3f.dpToPx()
        background.setColor(backgroundColor)
        return background
    }

/**
 * 书架"显示外边框"卡片背景：填充色取主题背景色（保留半透明以透出背景图），
 * 描边色由背景色与其明暗反色混合推导，使边框随主题背景颜色自适应。
 */
val Context.bookBorderBackground: GradientDrawable
    get() {
        val bgColor = backgroundColor
        val contrastColor = if (ColorUtils.isColorLight(bgColor)) Color.BLACK else Color.WHITE
        val strokeColor = ColorUtils.blendColors(bgColor, contrastColor, 0.22f)
        return GradientDrawable().apply {
            cornerRadius = 12f.dpToPx()
            setColor(ColorUtils.adjustAlpha(bgColor, 0.41f))
            setStroke(0.8f.dpToPx().toInt().coerceAtLeast(1), strokeColor)
        }
    }
