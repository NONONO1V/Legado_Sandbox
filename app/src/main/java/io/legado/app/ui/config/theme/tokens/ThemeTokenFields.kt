package io.legado.app.ui.config.theme.tokens

import androidx.annotation.StringRes
import io.legado.app.R
import io.legado.app.ui.theme.M3ThemeRoles

/** 字段 key：与 [M3ThemeRoles] 的 `@SerializedName` 同名，回调里靠它区分 */
const val KEY_THEME_RADIUS = "themeRadius"

/**
 * 可编辑字段的全集，顺序即页面顺序，按 M3 角色色分组。
 *
 * 只暴露 [M3ThemeRoles] 真正存储的字段：24 个角色色 + 壁纸 / 卡片图 / 圆角。
 * 细粒度槽位（inputBorder / tabBorder …）在 M3 里由
 * ColorScheme 角色派生，不再单独暴露。
 *
 * 未设置（null）的角色由 [M3ThemeRoles.resolveColorScheme] 回落到 M3 官方基线，
 * 因此一份只填了主色的主题也完整可用。
 */
val themeTokenGroups: List<ThemeTokenGroup> = listOf(
    ThemeTokenGroup(
        R.string.m3_group_primary,
        listOf(
            roleColor("primary", R.string.m3_role_primary, R.string.m3_role_primary_s, { it.primary }, { t, v -> t.copy(primary = v) }),
            roleColor("onPrimary", R.string.m3_role_on_primary, R.string.m3_role_on_primary_s, { it.onPrimary }, { t, v -> t.copy(onPrimary = v) }),
            roleColor("primaryContainer", R.string.m3_role_primary_container, R.string.m3_role_primary_container_s, { it.primaryContainer }, { t, v -> t.copy(primaryContainer = v) }),
            roleColor("onPrimaryContainer", R.string.m3_role_on_primary_container, R.string.m3_role_on_primary_container_s, { it.onPrimaryContainer }, { t, v -> t.copy(onPrimaryContainer = v) }),
        ),
    ),
    ThemeTokenGroup(
        R.string.m3_group_secondary,
        listOf(
            roleColor("secondary", R.string.m3_role_secondary, R.string.m3_role_secondary_s, { it.secondary }, { t, v -> t.copy(secondary = v) }),
            roleColor("onSecondary", R.string.m3_role_on_secondary, R.string.m3_role_on_secondary_s, { it.onSecondary }, { t, v -> t.copy(onSecondary = v) }),
            roleColor("secondaryContainer", R.string.m3_role_secondary_container, R.string.m3_role_secondary_container_s, { it.secondaryContainer }, { t, v -> t.copy(secondaryContainer = v) }),
            roleColor("onSecondaryContainer", R.string.m3_role_on_secondary_container, R.string.m3_role_on_secondary_container_s, { it.onSecondaryContainer }, { t, v -> t.copy(onSecondaryContainer = v) }),
        ),
    ),
    ThemeTokenGroup(
        R.string.m3_group_tertiary,
        listOf(
            roleColor("tertiary", R.string.m3_role_tertiary, R.string.m3_role_tertiary_s, { it.tertiary }, { t, v -> t.copy(tertiary = v) }),
            roleColor("onTertiary", R.string.m3_role_on_tertiary, R.string.m3_role_on_tertiary_s, { it.onTertiary }, { t, v -> t.copy(onTertiary = v) }),
            roleColor("tertiaryContainer", R.string.m3_role_tertiary_container, R.string.m3_role_tertiary_container_s, { it.tertiaryContainer }, { t, v -> t.copy(tertiaryContainer = v) }),
            roleColor("onTertiaryContainer", R.string.m3_role_on_tertiary_container, R.string.m3_role_on_tertiary_container_s, { it.onTertiaryContainer }, { t, v -> t.copy(onTertiaryContainer = v) }),
        ),
    ),
    ThemeTokenGroup(
        R.string.m3_group_surface,
        listOf(
            roleColor("background", R.string.m3_role_background, R.string.m3_role_background_s, { it.background }, { t, v -> t.copy(background = v) }),
            roleColor("onBackground", R.string.m3_role_on_background, R.string.m3_role_on_background_s, { it.onBackground }, { t, v -> t.copy(onBackground = v) }),
            roleColor("surface", R.string.m3_role_surface, R.string.m3_role_surface_s, { it.surface }, { t, v -> t.copy(surface = v) }),
            roleColor("onSurface", R.string.m3_role_on_surface, R.string.m3_role_on_surface_s, { it.onSurface }, { t, v -> t.copy(onSurface = v) }),
            roleColor("surfaceVariant", R.string.m3_role_surface_variant, R.string.m3_role_surface_variant_s, { it.surfaceVariant }, { t, v -> t.copy(surfaceVariant = v) }),
            roleColor("onSurfaceVariant", R.string.m3_role_on_surface_variant, R.string.m3_role_on_surface_variant_s, { it.onSurfaceVariant }, { t, v -> t.copy(onSurfaceVariant = v) }),
        ),
    ),
    ThemeTokenGroup(
        R.string.m3_group_error,
        listOf(
            roleColor("error", R.string.m3_role_error, R.string.m3_role_error_s, { it.error }, { t, v -> t.copy(error = v) }),
            roleColor("onError", R.string.m3_role_on_error, R.string.m3_role_on_error_s, { it.onError }, { t, v -> t.copy(onError = v) }),
            roleColor("errorContainer", R.string.m3_role_error_container, R.string.m3_role_error_container_s, { it.errorContainer }, { t, v -> t.copy(errorContainer = v) }),
            roleColor("onErrorContainer", R.string.m3_role_on_error_container, R.string.m3_role_on_error_container_s, { it.onErrorContainer }, { t, v -> t.copy(onErrorContainer = v) }),
        ),
    ),
    ThemeTokenGroup(
        R.string.m3_group_outline,
        listOf(
            roleColor("outline", R.string.m3_role_outline, R.string.m3_role_outline_s, { it.outline }, { t, v -> t.copy(outline = v) }),
            roleColor("outlineVariant", R.string.m3_role_outline_variant, R.string.m3_role_outline_variant_s, { it.outlineVariant }, { t, v -> t.copy(outlineVariant = v) }),
        ),
    ),
    ThemeTokenGroup(
        R.string.theme_editor_group_wallpaper,
        listOf(
            imageField(
                "backgroundImagePath",
                R.string.theme_editor_wallpaper,
                R.string.theme_editor_wallpaper_s,
                { it.backgroundImagePath },
                { t, v -> t.copy(backgroundImagePath = v) },
            ),
            numberField(
                "backgroundImageOpacity",
                R.string.theme_editor_wallpaper_opacity,
                R.string.theme_editor_wallpaper_opacity_s,
                10..100,
                100,
                { it.backgroundImageOpacity?.let { o -> (o * 100).toInt() } },
                { t, v -> t.copy(backgroundImageOpacity = v?.let { it / 100f }) },
                visible = { it.backgroundImagePath?.isNotBlank() == true },
            ),
            numberField(
                "backgroundImageBlur",
                R.string.theme_editor_wallpaper_blur,
                R.string.theme_editor_wallpaper_blur_s,
                0..M3ThemeRoles.BLUR_MAX,
                0,
                { it.backgroundImageBlur },
                { t, v -> t.copy(backgroundImageBlur = v) },
                visible = { it.backgroundImagePath?.isNotBlank() == true },
            ),
            choiceField(
                "backgroundImageFit",
                R.string.theme_editor_wallpaper_fit,
                R.string.theme_editor_wallpaper_fit_s,
                listOf(
                    R.string.theme_editor_fit_fill to "fill",
                    R.string.theme_editor_fit_cover to "cover",
                    R.string.theme_editor_fit_9slice to "9-slice",
                ),
                { it.backgroundImageFit ?: "cover" },
                { t, v -> t.copy(backgroundImageFit = v) },
                visible = { it.backgroundImagePath?.isNotBlank() == true },
            ),
        ),
    ),
    ThemeTokenGroup(
        R.string.m3_group_radius,
        listOf(
            radiusField(
                KEY_THEME_RADIUS,
                R.string.m3_role_theme_radius,
                R.string.m3_role_theme_radius_s,
                { it.themeRadiusRatio },
                { t, v -> t.copy(themeRadiusRatio = v) },
            ),
        ),
    ),
)

// ── 构造辅助：把「取值 / 存值」的类型转换收在一处 ──────────────

private fun roleColor(
    key: String,
    @StringRes titleRes: Int,
    @StringRes summaryRes: Int,
    get: (M3ThemeRoles) -> String?,
    set: (M3ThemeRoles, String?) -> M3ThemeRoles,
) = ThemeTokenField(
    key = key,
    titleRes = titleRes,
    summaryRes = summaryRes,
    kind = ThemeTokenKind.Color,
    get = { get(it) },
    set = { t, v -> set(t, v as? String) },
)

private fun numberField(
    key: String,
    @StringRes titleRes: Int,
    @StringRes summaryRes: Int,
    range: IntRange,
    defaultValue: Int,
    get: (M3ThemeRoles) -> Int?,
    set: (M3ThemeRoles, Int?) -> M3ThemeRoles,
    visible: (M3ThemeRoles) -> Boolean = { true },
) = ThemeTokenField(
    key = key,
    titleRes = titleRes,
    summaryRes = summaryRes,
    kind = ThemeTokenKind.Number,
    range = range,
    defaultValue = defaultValue,
    get = { get(it) },
    set = { t, v -> set(t, v as? Int) },
    visible = visible,
)

private fun radiusField(
    key: String,
    @StringRes titleRes: Int,
    @StringRes summaryRes: Int,
    get: (M3ThemeRoles) -> Float?,
    set: (M3ThemeRoles, Float?) -> M3ThemeRoles,
) = ThemeTokenField(
    key = key,
    titleRes = titleRes,
    summaryRes = summaryRes,
    kind = ThemeTokenKind.Radius,
    get = { get(it) },
    set = { t, v -> set(t, v as? Float) },
)

private fun imageField(
    key: String,
    @StringRes titleRes: Int,
    @StringRes summaryRes: Int,
    get: (M3ThemeRoles) -> String?,
    set: (M3ThemeRoles, String?) -> M3ThemeRoles,
) = ThemeTokenField(
    key = key,
    titleRes = titleRes,
    summaryRes = summaryRes,
    kind = ThemeTokenKind.Image,
    get = { get(it) },
    set = { t, v -> set(t, v as? String) },
)

private fun choiceField(
    key: String,
    @StringRes titleRes: Int,
    @StringRes summaryRes: Int,
    options: List<Pair<Int, String>>,
    get: (M3ThemeRoles) -> String?,
    set: (M3ThemeRoles, String?) -> M3ThemeRoles,
    visible: (M3ThemeRoles) -> Boolean = { true },
) = ThemeTokenField(
    key = key,
    titleRes = titleRes,
    summaryRes = summaryRes,
    kind = ThemeTokenKind.Choice,
    options = options,
    get = { get(it) },
    set = { t, v -> set(t, v as? String) },
    visible = visible,
)
