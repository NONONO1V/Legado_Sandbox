package io.legado.app.ui.theme

import android.annotation.SuppressLint
import androidx.annotation.Keep
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.google.android.material.color.utilities.DynamicColor
import com.google.android.material.color.utilities.Hct
import com.google.android.material.color.utilities.MaterialDynamicColors
import com.google.android.material.color.utilities.SchemeTonalSpot
import com.google.gson.annotations.SerializedName

/**
 * M3 原生主题的**角色色**集合（日 / 夜各一份）。
 *
 * 这是主题配色的唯一真源：配色编辑页逐项编辑这里的 M3 角色，[resolveColorScheme]
 * 把用户显式设置的角色覆盖到官方色板上，未设置的角色保留 M3 基线——因此一份只配了
 * 主色的主题也完整可用，不会配出 M3 规范里不存在的组合。
 *
 * ## 为什么可空
 *
 * 数据以 JSON 存进主题配色偏好（`M3ThemeStore.PREF_KEY`）再由 GSON 反射读回，JSON 里没有的字段是 `null`
 * 而非 Kotlin 默认值。`null` 的语义是「没给这个角色」，保留该槽位的 M3 基线值。
 *
 * ## 与 View 侧的关系
 *
 * View 页（TitleBar / 底栏 / lib/theme 取色扩展）经 `M3ThemeStore.appColorScheme`
 * 拿到同一份 M3 色板，与 Compose 侧同源、不再各取各的。
 *
 * @see resolveColorScheme
 */
@Keep
data class M3ThemeRoles(
    @SerializedName("primary") val primary: String? = null,
    @SerializedName("onPrimary") val onPrimary: String? = null,
    @SerializedName("primaryContainer") val primaryContainer: String? = null,
    @SerializedName("onPrimaryContainer") val onPrimaryContainer: String? = null,
    @SerializedName("secondary") val secondary: String? = null,
    @SerializedName("onSecondary") val onSecondary: String? = null,
    @SerializedName("secondaryContainer") val secondaryContainer: String? = null,
    @SerializedName("onSecondaryContainer") val onSecondaryContainer: String? = null,
    @SerializedName("tertiary") val tertiary: String? = null,
    @SerializedName("onTertiary") val onTertiary: String? = null,
    @SerializedName("tertiaryContainer") val tertiaryContainer: String? = null,
    @SerializedName("onTertiaryContainer") val onTertiaryContainer: String? = null,
    @SerializedName("background") val background: String? = null,
    @SerializedName("onBackground") val onBackground: String? = null,
    @SerializedName("surface") val surface: String? = null,
    @SerializedName("onSurface") val onSurface: String? = null,
    @SerializedName("surfaceVariant") val surfaceVariant: String? = null,
    @SerializedName("onSurfaceVariant") val onSurfaceVariant: String? = null,
    @SerializedName("error") val error: String? = null,
    @SerializedName("onError") val onError: String? = null,
    @SerializedName("errorContainer") val errorContainer: String? = null,
    @SerializedName("onErrorContainer") val onErrorContainer: String? = null,
    @SerializedName("outline") val outline: String? = null,
    @SerializedName("outlineVariant") val outlineVariant: String? = null,
    // ── 2025 color spec 扩展角色：容器分级 / 反转 / Fixed 组 ──
    // 官方 lightColorScheme() 只按主色派生这些；中性或暖色主题若只填 24 核心色，
    // 容器色仍会泛官方紫。显式存储并覆盖，内置主题才能完整呈现生成色板的观感。
    // 编辑器暂不暴露，导入导出与既有主题自动兼容（新字段缺省为 null = 回落官方基线）。
    @SerializedName("inversePrimary") val inversePrimary: String? = null,
    @SerializedName("inverseSurface") val inverseSurface: String? = null,
    @SerializedName("inverseOnSurface") val inverseOnSurface: String? = null,
    @SerializedName("scrim") val scrim: String? = null,
    @SerializedName("surfaceBright") val surfaceBright: String? = null,
    @SerializedName("surfaceDim") val surfaceDim: String? = null,
    @SerializedName("surfaceContainerLowest") val surfaceContainerLowest: String? = null,
    @SerializedName("surfaceContainerLow") val surfaceContainerLow: String? = null,
    @SerializedName("surfaceContainer") val surfaceContainer: String? = null,
    @SerializedName("surfaceContainerHigh") val surfaceContainerHigh: String? = null,
    @SerializedName("surfaceContainerHighest") val surfaceContainerHighest: String? = null,
    @SerializedName("primaryFixed") val primaryFixed: String? = null,
    @SerializedName("primaryFixedDim") val primaryFixedDim: String? = null,
    @SerializedName("onPrimaryFixed") val onPrimaryFixed: String? = null,
    @SerializedName("onPrimaryFixedVariant") val onPrimaryFixedVariant: String? = null,
    @SerializedName("secondaryFixed") val secondaryFixed: String? = null,
    @SerializedName("secondaryFixedDim") val secondaryFixedDim: String? = null,
    @SerializedName("onSecondaryFixed") val onSecondaryFixed: String? = null,
    @SerializedName("onSecondaryFixedVariant") val onSecondaryFixedVariant: String? = null,
    @SerializedName("tertiaryFixed") val tertiaryFixed: String? = null,
    @SerializedName("tertiaryFixedDim") val tertiaryFixedDim: String? = null,
    @SerializedName("onTertiaryFixed") val onTertiaryFixed: String? = null,
    @SerializedName("onTertiaryFixedVariant") val onTertiaryFixedVariant: String? = null,
    // ── 主题色（seed）：M3 的主题由选一个颜色自动衍生整套角色色 ──
    // 设置后，未显式覆盖的角色在 resolveColorScheme 中由它按 Material Color Utilities
    // 的 TonalSpot 方案生成（日 / 夜各自生成），角色明细仍可逐项微调覆盖。
    @SerializedName("seedColor") val seedColor: String? = null,
    // ── 非颜色主题属性（壁纸、模糊）——不属于颜色体系，但随主题走 ──
    @SerializedName("backgroundImagePath") val backgroundImagePath: String? = null,
    @SerializedName("backgroundImageFit") val backgroundImageFit: String? = null,
    @SerializedName("backgroundImageOpacity") val backgroundImageOpacity: Float? = null,
    @SerializedName("backgroundImageBlur") val backgroundImageBlur: Int? = null,
) {
    /** 一份没有任何颜色、也没有壁纸的空角色集（主题配色未设置该模式时会出现） */
    val isEmpty: Boolean
        get() = colorFields.all { it.isNullOrBlank() } && backgroundImagePath.isNullOrBlank()

    private val colorFields: List<String?>
        get() = listOf(
            primary, onPrimary, primaryContainer, onPrimaryContainer,
            secondary, onSecondary, secondaryContainer, onSecondaryContainer,
            tertiary, onTertiary, tertiaryContainer, onTertiaryContainer,
            background, onBackground, surface, onSurface, surfaceVariant, onSurfaceVariant,
            error, onError, errorContainer, onErrorContainer, outline, outlineVariant,
            inversePrimary, inverseSurface, inverseOnSurface, scrim, surfaceBright, surfaceDim,
            surfaceContainerLowest, surfaceContainerLow, surfaceContainer, surfaceContainerHigh,
            surfaceContainerHighest, primaryFixed, primaryFixedDim, onPrimaryFixed, onPrimaryFixedVariant,
            secondaryFixed, secondaryFixedDim, onSecondaryFixed, onSecondaryFixedVariant,
            tertiaryFixed, tertiaryFixedDim, onTertiaryFixed, onTertiaryFixedVariant,
            seedColor,
        )

    /**
     * 生成 M3 色板：以官方基线为底，只覆盖用户显式设置的角色。
     *
     * 关键：Kotlin 具名参数的默认值**只有不传时才生效**，所以这里不能把
     * `Color.Unspecified` 传进去（那会让槽位变透明）。做法是先把官方基线色板取出，
     * 每个角色用 `显式值 ?: 基线值` 计算后再整体传入，未设置的角色严格保留基线。
     *
     * `surfaceTint` 恒等于 primary（M3 规范）。容器分级 / 反转 / Fixed 组等 2025 规范
     * 扩展角色同样支持显式覆盖——中性、暖色主题只有连容器色一起换掉才不会泛紫；
     * 编辑器暂不暴露这些字段（缺省 null 时回落官方基线），内置主题则整份落色。
     */
    fun resolveColorScheme(isDark: Boolean): ColorScheme {
        // 未显式设置的角色优先取「主题色」自动衍生的同套色板，其次回落到内置基线；
        // 不再回落官方浅/深色基线（紫色系），否则自定义主题的 surfaceContainer 等
        // 扩展角色会泛紫，与主题其余颜色不搭。
        val fallback = if (isDark) baselineDark else baselineLight
        val seedPalette = seedColor?.let(::parseColor)?.let { fromSeedColor(it, isDark) }
        val base = (seedPalette ?: fallback).toColorScheme(isDark)
        val p = pick(primary, base.primary)
        return base.copy(
            primary = p,
            onPrimary = pick(onPrimary, base.onPrimary),
            primaryContainer = pick(primaryContainer, base.primaryContainer),
            onPrimaryContainer = pick(onPrimaryContainer, base.onPrimaryContainer),
            secondary = pick(secondary, base.secondary),
            onSecondary = pick(onSecondary, base.onSecondary),
            secondaryContainer = pick(secondaryContainer, base.secondaryContainer),
            onSecondaryContainer = pick(onSecondaryContainer, base.onSecondaryContainer),
            tertiary = pick(tertiary, base.tertiary),
            onTertiary = pick(onTertiary, base.onTertiary),
            tertiaryContainer = pick(tertiaryContainer, base.tertiaryContainer),
            onTertiaryContainer = pick(onTertiaryContainer, base.onTertiaryContainer),
            background = pick(background, base.background),
            onBackground = pick(onBackground, base.onBackground),
            surface = pick(surface, base.surface),
            onSurface = pick(onSurface, base.onSurface),
            surfaceVariant = pick(surfaceVariant, base.surfaceVariant),
            onSurfaceVariant = pick(onSurfaceVariant, base.onSurfaceVariant),
            error = pick(error, base.error),
            onError = pick(onError, base.onError),
            errorContainer = pick(errorContainer, base.errorContainer),
            onErrorContainer = pick(onErrorContainer, base.onErrorContainer),
            outline = pick(outline, base.outline),
            outlineVariant = pick(outlineVariant, base.outlineVariant),
            surfaceTint = p,
            inversePrimary = pick(inversePrimary, base.inversePrimary),
            inverseSurface = pick(inverseSurface, base.inverseSurface),
            inverseOnSurface = pick(inverseOnSurface, base.inverseOnSurface),
            scrim = pick(scrim, base.scrim),
            surfaceBright = pick(surfaceBright, base.surfaceBright),
            surfaceDim = pick(surfaceDim, base.surfaceDim),
            surfaceContainerLowest = pick(surfaceContainerLowest, base.surfaceContainerLowest),
            surfaceContainerLow = pick(surfaceContainerLow, base.surfaceContainerLow),
            surfaceContainer = pick(surfaceContainer, base.surfaceContainer),
            surfaceContainerHigh = pick(surfaceContainerHigh, base.surfaceContainerHigh),
            surfaceContainerHighest = pick(surfaceContainerHighest, base.surfaceContainerHighest),
            primaryFixed = pick(primaryFixed, base.primaryFixed),
            primaryFixedDim = pick(primaryFixedDim, base.primaryFixedDim),
            onPrimaryFixed = pick(onPrimaryFixed, base.onPrimaryFixed),
            onPrimaryFixedVariant = pick(onPrimaryFixedVariant, base.onPrimaryFixedVariant),
            secondaryFixed = pick(secondaryFixed, base.secondaryFixed),
            secondaryFixedDim = pick(secondaryFixedDim, base.secondaryFixedDim),
            onSecondaryFixed = pick(onSecondaryFixed, base.onSecondaryFixed),
            onSecondaryFixedVariant = pick(onSecondaryFixedVariant, base.onSecondaryFixedVariant),
            tertiaryFixed = pick(tertiaryFixed, base.tertiaryFixed),
            tertiaryFixedDim = pick(tertiaryFixedDim, base.tertiaryFixedDim),
            onTertiaryFixed = pick(onTertiaryFixed, base.onTertiaryFixed),
            onTertiaryFixedVariant = pick(onTertiaryFixedVariant, base.onTertiaryFixedVariant),
        )
    }

    /**
     * 把已写全的角色集（内置基线 / seed 衍生结果）转成 M3 色板。
     *
     * 与 [resolveColorScheme] 的区别：不做「未设置回落官方基线」，只逐槽解析自身字段；
     * 个别槽位异常解析失败时回落官方浅/深色基线，保证不产生透明色。
     */
    private fun toColorScheme(isDark: Boolean): ColorScheme {
        val base = if (isDark) darkColorScheme() else lightColorScheme()
        return base.copy(
            primary = parseColor(primary) ?: base.primary,
            onPrimary = parseColor(onPrimary) ?: base.onPrimary,
            primaryContainer = parseColor(primaryContainer) ?: base.primaryContainer,
            onPrimaryContainer = parseColor(onPrimaryContainer) ?: base.onPrimaryContainer,
            secondary = parseColor(secondary) ?: base.secondary,
            onSecondary = parseColor(onSecondary) ?: base.onSecondary,
            secondaryContainer = parseColor(secondaryContainer) ?: base.secondaryContainer,
            onSecondaryContainer = parseColor(onSecondaryContainer) ?: base.onSecondaryContainer,
            tertiary = parseColor(tertiary) ?: base.tertiary,
            onTertiary = parseColor(onTertiary) ?: base.onTertiary,
            tertiaryContainer = parseColor(tertiaryContainer) ?: base.tertiaryContainer,
            onTertiaryContainer = parseColor(onTertiaryContainer) ?: base.onTertiaryContainer,
            background = parseColor(background) ?: base.background,
            onBackground = parseColor(onBackground) ?: base.onBackground,
            surface = parseColor(surface) ?: base.surface,
            onSurface = parseColor(onSurface) ?: base.onSurface,
            surfaceVariant = parseColor(surfaceVariant) ?: base.surfaceVariant,
            onSurfaceVariant = parseColor(onSurfaceVariant) ?: base.onSurfaceVariant,
            error = parseColor(error) ?: base.error,
            onError = parseColor(onError) ?: base.onError,
            errorContainer = parseColor(errorContainer) ?: base.errorContainer,
            onErrorContainer = parseColor(onErrorContainer) ?: base.onErrorContainer,
            outline = parseColor(outline) ?: base.outline,
            outlineVariant = parseColor(outlineVariant) ?: base.outlineVariant,
            surfaceTint = parseColor(primary) ?: base.surfaceTint,
            inversePrimary = parseColor(inversePrimary) ?: base.inversePrimary,
            inverseSurface = parseColor(inverseSurface) ?: base.inverseSurface,
            inverseOnSurface = parseColor(inverseOnSurface) ?: base.inverseOnSurface,
            scrim = parseColor(scrim) ?: base.scrim,
            surfaceBright = parseColor(surfaceBright) ?: base.surfaceBright,
            surfaceDim = parseColor(surfaceDim) ?: base.surfaceDim,
            surfaceContainerLowest = parseColor(surfaceContainerLowest) ?: base.surfaceContainerLowest,
            surfaceContainerLow = parseColor(surfaceContainerLow) ?: base.surfaceContainerLow,
            surfaceContainer = parseColor(surfaceContainer) ?: base.surfaceContainer,
            surfaceContainerHigh = parseColor(surfaceContainerHigh) ?: base.surfaceContainerHigh,
            surfaceContainerHighest = parseColor(surfaceContainerHighest) ?: base.surfaceContainerHighest,
            primaryFixed = parseColor(primaryFixed) ?: base.primaryFixed,
            primaryFixedDim = parseColor(primaryFixedDim) ?: base.primaryFixedDim,
            onPrimaryFixed = parseColor(onPrimaryFixed) ?: base.onPrimaryFixed,
            onPrimaryFixedVariant = parseColor(onPrimaryFixedVariant) ?: base.onPrimaryFixedVariant,
            secondaryFixed = parseColor(secondaryFixed) ?: base.secondaryFixed,
            secondaryFixedDim = parseColor(secondaryFixedDim) ?: base.secondaryFixedDim,
            onSecondaryFixed = parseColor(onSecondaryFixed) ?: base.onSecondaryFixed,
            onSecondaryFixedVariant = parseColor(onSecondaryFixedVariant) ?: base.onSecondaryFixedVariant,
            tertiaryFixed = parseColor(tertiaryFixed) ?: base.tertiaryFixed,
            tertiaryFixedDim = parseColor(tertiaryFixedDim) ?: base.tertiaryFixedDim,
            onTertiaryFixed = parseColor(onTertiaryFixed) ?: base.onTertiaryFixed,
            onTertiaryFixedVariant = parseColor(onTertiaryFixedVariant) ?: base.onTertiaryFixedVariant,
        )
    }

    /** 显式角色色优先，未设置回落到 [fallback]（M3 基线对应槽位） */
    private fun pick(raw: String?, fallback: Color): Color = parseColor(raw) ?: fallback

    companion object {
        /** 编辑 `#AARRGGBB` / `#RRGGBB`；无法解析（含空串）返回 null = 未设置 */
        fun parseColor(raw: String?): Color? {
            val hex = raw?.trim()?.removePrefix("#")?.takeIf { it.isNotEmpty() } ?: return null
            val value = hex.toLongOrNull(16) ?: return null
            return when (hex.length) {
                6 -> Color(0xFF000000L or value)
                8 -> Color(value)
                else -> null
            }
        }

        /** Compose [Color] → `#AARRGGBB`（大写，保住 alpha） */
        fun colorToHex(color: Color): String = "#%08X".format(color.toArgb())

        /**
         * 由单个主题色（seed）按 M3 TonalSpot 方案衍生整套角色色。
         *
         * 使用 Material Components 内置的 Material Color Utilities（`@RestrictTo` 内部 API，
         * 调用处抑制 RestrictedApi）：日 / 夜各生成一份完整 24 核心色 + 扩展角色色，
         * 与系统 Material You 的取色路径一致。解析失败返回 null。
         */
        @SuppressLint("RestrictedApi")
        fun fromSeed(seedHex: String, isDark: Boolean): M3ThemeRoles? {
            val seed = parseColor(seedHex) ?: return null
            return fromSeedColor(seed, isDark)
        }

        @SuppressLint("RestrictedApi")
        private fun fromSeedColor(seed: Color, isDark: Boolean): M3ThemeRoles {
            val scheme = SchemeTonalSpot(Hct.fromInt(seed.toArgb()), isDark, 0.0)
            val colors = MaterialDynamicColors()
            fun color(dynamicColor: DynamicColor): String = "#%08X".format(dynamicColor.getArgb(scheme))
            return M3ThemeRoles(
                primary = color(colors.primary()),
                onPrimary = color(colors.onPrimary()),
                primaryContainer = color(colors.primaryContainer()),
                onPrimaryContainer = color(colors.onPrimaryContainer()),
                secondary = color(colors.secondary()),
                onSecondary = color(colors.onSecondary()),
                secondaryContainer = color(colors.secondaryContainer()),
                onSecondaryContainer = color(colors.onSecondaryContainer()),
                tertiary = color(colors.tertiary()),
                onTertiary = color(colors.onTertiary()),
                tertiaryContainer = color(colors.tertiaryContainer()),
                onTertiaryContainer = color(colors.onTertiaryContainer()),
                background = color(colors.background()),
                onBackground = color(colors.onBackground()),
                surface = color(colors.surface()),
                onSurface = color(colors.onSurface()),
                surfaceVariant = color(colors.surfaceVariant()),
                onSurfaceVariant = color(colors.onSurfaceVariant()),
                error = color(colors.error()),
                onError = color(colors.onError()),
                errorContainer = color(colors.errorContainer()),
                onErrorContainer = color(colors.onErrorContainer()),
                outline = color(colors.outline()),
                outlineVariant = color(colors.outlineVariant()),
                inversePrimary = color(colors.inversePrimary()),
                inverseSurface = color(colors.inverseSurface()),
                inverseOnSurface = color(colors.inverseOnSurface()),
                scrim = color(colors.scrim()),
                surfaceBright = color(colors.surfaceBright()),
                surfaceDim = color(colors.surfaceDim()),
                surfaceContainerLowest = color(colors.surfaceContainerLowest()),
                surfaceContainerLow = color(colors.surfaceContainerLow()),
                surfaceContainer = color(colors.surfaceContainer()),
                surfaceContainerHigh = color(colors.surfaceContainerHigh()),
                surfaceContainerHighest = color(colors.surfaceContainerHighest()),
                primaryFixed = color(colors.primaryFixed()),
                primaryFixedDim = color(colors.primaryFixedDim()),
                onPrimaryFixed = color(colors.onPrimaryFixed()),
                onPrimaryFixedVariant = color(colors.onPrimaryFixedVariant()),
                secondaryFixed = color(colors.secondaryFixed()),
                secondaryFixedDim = color(colors.secondaryFixedDim()),
                onSecondaryFixed = color(colors.onSecondaryFixed()),
                onSecondaryFixedVariant = color(colors.onSecondaryFixedVariant()),
                tertiaryFixed = color(colors.tertiaryFixed()),
                tertiaryFixedDim = color(colors.tertiaryFixedDim()),
                onTertiaryFixed = color(colors.onTertiaryFixed()),
                onTertiaryFixedVariant = color(colors.onTertiaryFixedVariant()),
                seedColor = colorToHex(seed),
            )
        }

        /**
         * 深浅模式：由 surface 亮度判定，没配时看 background，再退回调用方给出的日夜状态。
         *
         * 角色色允许只配一部分，所以「没填 surface/background」不能等同于「浅色」——
         * 夜间主题只填了 primary 时也必须走官方深色基线补齐其余角色。
         */
        fun isDark(roles: M3ThemeRoles, fallback: Boolean = false): Boolean {
            val c = parseColor(roles.surface)
                ?: parseColor(roles.background)
                ?: return fallback
            return c.luminance() <= 0.5f
        }

        const val BLUR_MAX = 50

        /**
         * 内置默认配色的主题色（seed）。
         *
         * 首次安装、未保存过配色时编辑器显示这个颜色；日 / 夜两套内置基线都标注它，
         * 保证「主题色」一栏永远有具体色值而不是空白或异常浅色。
         */
        const val DEFAULT_SEED_COLOR = "#FF009688"

        /**
         * 内置默认配色的浅色角色色。
         *
         * 配套主题色 [DEFAULT_SEED_COLOR]（`#009688`）：① 首次安装编辑器显示该主题色，
         * 不会出现空白或近白色；② 角色色显式落一套低彩度中性墨绿灰，长时间阅读不刺眼、
         * 无官方基线的紫味，`resolveColorScheme` 里显式角色优先于 seed 衍生值，因此
         * 默认观感不变；③ 深色/浅色判定仍由 surface 亮度决定，不受影响。
         */
        val baselineLight: M3ThemeRoles = M3ThemeRoles(
            primary = "#1C2624",
            onPrimary = "#D2DCD9",
            primaryContainer = "#4A5452",
            onPrimaryContainer = "#FFFFFF",
            inversePrimary = "#F4FFFB",
            secondary = "#212524",
            onSecondary = "#D8DBD9",
            secondaryContainer = "#4F5352",
            onSecondaryContainer = "#FFFFFF",
            tertiary = "#152814",
            onTertiary = "#C8E1C2",
            tertiaryContainer = "#42583F",
            onTertiaryContainer = "#FFFFFF",
            background = "#FBF9F8",
            onBackground = "#000000",
            surface = "#FBF9F8",
            onSurface = "#000000",
            surfaceVariant = "#E2E3E1",
            onSurfaceVariant = "#222424",
            inverseSurface = "#0E0E0E",
            inverseOnSurface = "#FFFFFF",
            error = "#4F0409",
            onError = "#FFCFCB",
            errorContainer = "#8E3432",
            onErrorContainer = "#FFFFFF",
            outline = "#414342",
            outlineVariant = "#505352",
            scrim = "#000000",
            surfaceBright = "#FBF9F8",
            surfaceDim = "#D9DAD9",
            surfaceContainerLowest = "#FFFFFF",
            surfaceContainerLow = "#F5F3F2",
            surfaceContainer = "#EEEEEC",
            surfaceContainerHigh = "#E8E8E7",
            surfaceContainerHighest = "#E2E3E1",
            primaryFixed = "#4A5452",
            primaryFixedDim = "#3F4846",
            onPrimaryFixed = "#FFFFFF",
            onPrimaryFixedVariant = "#FFFFFF",
            secondaryFixed = "#4F5352",
            secondaryFixedDim = "#444746",
            onSecondaryFixed = "#FFFFFF",
            onSecondaryFixedVariant = "#FFFFFF",
            tertiaryFixed = "#42583F",
            tertiaryFixedDim = "#374C34",
            onTertiaryFixed = "#FFFFFF",
            onTertiaryFixedVariant = "#FFFFFF",
            seedColor = DEFAULT_SEED_COLOR,
        )

        /** 内置默认配色的深色角色色，语义同 [baselineLight] */
        val baselineDark: M3ThemeRoles = M3ThemeRoles(
            primary = "#DDE8E4",
            onPrimary = "#242E2C",
            primaryContainer = "#9CA6A3",
            onPrimaryContainer = "#000000",
            inversePrimary = "#303A38",
            secondary = "#E3E6E4",
            onSecondary = "#292D2C",
            secondaryContainer = "#A1A4A3",
            onSecondaryContainer = "#000000",
            tertiary = "#ECFFE5",
            onTertiary = "#293D27",
            tertiaryContainer = "#D9F2D2",
            onTertiaryContainer = "#20341F",
            background = "#0E0E0E",
            onBackground = "#FFFFFF",
            surface = "#0E0E0E",
            onSurface = "#FFFFFF",
            surfaceVariant = "#242625",
            onSurfaceVariant = "#E5E6E4",
            inverseSurface = "#FBF9F8",
            inverseOnSurface = "#000000",
            error = "#FFDEDB",
            onError = "#5A0D10",
            errorContainer = "#F5827C",
            onErrorContainer = "#000000",
            outline = "#B8B9B8",
            outlineVariant = "#A2A4A3",
            scrim = "#000000",
            surfaceBright = "#2A2D2C",
            surfaceDim = "#0E0E0E",
            surfaceContainerLowest = "#000000",
            surfaceContainerLow = "#121413",
            surfaceContainer = "#181A19",
            surfaceContainerHigh = "#1E201F",
            surfaceContainerHighest = "#242625",
            primaryFixed = "#DAE5E1",
            primaryFixedDim = "#CCD7D3",
            onPrimaryFixed = "#000000",
            onPrimaryFixedVariant = "#18211F",
            secondaryFixed = "#E0E3E1",
            secondaryFixedDim = "#D2D5D3",
            onSecondaryFixed = "#000000",
            onSecondaryFixedVariant = "#1C201F",
            tertiaryFixed = "#E1FBDA",
            tertiaryFixedDim = "#D3ECCD",
            onTertiaryFixed = "#000000",
            onTertiaryFixedVariant = "#1D311C",
            seedColor = DEFAULT_SEED_COLOR,
        )
    }
}
