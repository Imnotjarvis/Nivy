package com.nivy.design.system.colors

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.nivy.base.model.ColorPalette

/** A color on light themes and on dark ones. */
@Immutable
data class ThemeTones(val light: Color, val dark: Color) {
    /** As the theme drawing it has it. */
    val tone: Color get() = if (ColorMode.dark) dark else light

    /** For text on [background]: the dark theme's tone on dark backgrounds. */
    fun on(background: Color): Color = if (isDarkColor(background)) dark else light
}

/**
 * The app's own colors: what isn't a background, text, a saved account or category color, or what
 * keeps its meaning (income, expenses, warnings). Each palette's: fills carry content at 4.5:1 and
 * stand 3:1 on the light cards and the dark page; lines and marks stand 3:1 on the cards; text
 * reads at 4.5:1 (see AppColorsTest). They keep Nivy's names in code (Nivy, Green, Orange, Blue).
 */
@Immutable
data class AppColors(
    // Buttons, the +, what's chosen, the selected tab, the charts' main line: Nivy's purple.
    val accent: ThemeTones,
    // Its containers' shades, light and dark.
    val accentLight: Color,
    val accentDark: Color,
    // The theme's secondary color: Nivy's green.
    val second: ThemeTones,
    val secondLight: Color,
    val secondDark: Color,
    // Payments to come, a chart's partner line: Nivy's orange.
    val third: ThemeTones,
    val thirdLight: Color,
    val thirdDark: Color,
    val thirdText: ThemeTones,
    // Tags, a chart's other series: Nivy's light blue.
    val fourth: ThemeTones,
    val fourthText: ThemeTones,
) {
    // Budgets' buckets' shades of the accent (see BucketShade), worked out once for each theme, the
    // first time they're drawn. Out of the constructor, so that colors equal as they did before.
    private val bucketShadesLight by lazy { bucketShadesOf(accent.light, dark = false) }
    private val bucketShadesDark by lazy { bucketShadesOf(accent.dark, dark = true) }

    /** Budgets' buckets' shades of the accent, on the [dark] theme or the light one. */
    internal fun bucketShades(dark: Boolean): Map<BucketShade, Color> =
        if (dark) bucketShadesDark else bucketShadesLight
}

/**
 * This palette's colors: the wallpaper's as Android gives them, or Nivy's until it does. Only the
 * wallpaper's palette reads [ColorMode.wallpaper], so its colors arriving redraw nothing else.
 */
fun ColorPalette.colors(): AppColors = when (this) {
    ColorPalette.NIVY -> NivyColors
    ColorPalette.WALLPAPER -> ColorMode.wallpaper ?: NivyColors
    ColorPalette.OCEAN -> OceanColors
    ColorPalette.SUNSET -> SunsetColors
    ColorPalette.SKY -> SkyColors
    ColorPalette.AMBER -> AmberColors
    ColorPalette.PINK -> PinkColors
    ColorPalette.VIOLET -> VioletColors
    ColorPalette.GRAPHITE -> GraphiteColors
}

/**
 * The wallpaper's colors, from Android's [light] and [dark] schemes for it (Android 12 and later):
 * its primary for the accent and the second color, its tertiary and secondary for the rest.
 */
fun wallpaperColors(light: ColorScheme, dark: ColorScheme): AppColors = AppColors(
    accent = ThemeTones(light.primary, dark.primary),
    accentLight = light.primaryContainer,
    accentDark = dark.primaryContainer,
    second = ThemeTones(light.primary, dark.primary),
    secondLight = light.primaryContainer,
    secondDark = dark.primaryContainer,
    // On dark themes the scheme's tertiary is as light as its primary: a chart's partner line, a
    // tone between it and its container, stands apart from the main one.
    third = ThemeTones(light.tertiary, lerp(dark.tertiary, dark.tertiaryContainer, WallpaperPartnerShade)),
    thirdLight = light.tertiaryContainer,
    thirdDark = dark.tertiaryContainer,
    thirdText = ThemeTones(light.tertiary, dark.tertiary),
    fourth = ThemeTones(light.secondary, dark.secondary),
    fourthText = ThemeTones(light.secondary, dark.secondary),
)

private const val WallpaperPartnerShade = 0.5f

// Nivy's own colors, calm and deep: an ink indigo, a sage green, an ochre and a slate blue. On
// light themes they stand 4:1 and more on the cards; on dark ones the indigo is as light as white
// text on it allows, the others soft tints of their hues. The text tones read at 5.4:1 and more.
internal val NivyColors = AppColors(
    accent = ThemeTones(Color(0xFF3F3D9B), Color(0xFF6866D4)),
    accentLight = Color(0xFFDDDCF3),
    accentDark = Color(0xFF2B2A63),
    second = ThemeTones(Color(0xFF2E7A62), Color(0xFF6CC0A2)),
    secondLight = Color(0xFFD2EAE0),
    secondDark = Color(0xFF1E4C3E),
    third = ThemeTones(Color(0xFF9C6A2A), Color(0xFFD4A66A)),
    thirdLight = Color(0xFFF0E2CF),
    thirdDark = Color(0xFF5A4220),
    thirdText = ThemeTones(Color(0xFF85561A), Color(0xFFD4A66A)),
    fourth = ThemeTones(Color(0xFF34698F), Color(0xFF93BEDB)),
    fourthText = ThemeTones(Color(0xFF2C5C80), Color(0xFFBAD5E8)),
)

// Blue, cerulean, sand and reef pink.
internal val OceanColors = AppColors(
    accent = ThemeTones(Color(0xFF1B73D5), Color(0xFF1B73D5)),
    accentLight = Color(0xFFD2EAFF),
    accentDark = Color(0xFF0C325F),
    second = ThemeTones(Color(0xFF2786BD), Color(0xFF2786BD)),
    secondLight = Color(0xFFCBEDFF),
    secondDark = Color(0xFF00375B),
    third = ThemeTones(Color(0xFFA57610), Color(0xFFA57610)),
    thirdLight = Color(0xFFFAE5C3),
    thirdDark = Color(0xFF492C00),
    thirdText = ThemeTones(Color(0xFF7D5100), Color(0xFFD8B16F)),
    fourth = ThemeTones(Color(0xFFAB67A6), Color(0xFFAB67A6)),
    fourthText = ThemeTones(Color(0xFF7F3E7B), Color(0xFFDBA1D5)),
)

// Magenta, dusk indigo, gold and apricot.
internal val SunsetColors = AppColors(
    accent = ThemeTones(Color(0xFFAF4DA9), Color(0xFFAF4DA9)),
    accentLight = Color(0xFFFCDCF8),
    accentDark = Color(0xFF4B1F48),
    second = ThemeTones(Color(0xFF6A77D3), Color(0xFF6A77D3)),
    secondLight = Color(0xFFDEE6FF),
    secondDark = Color(0xFF272D60),
    third = ThemeTones(Color(0xFF9B7B07), Color(0xFF9B7B07)),
    thirdLight = Color(0xFFF5E7C3),
    thirdDark = Color(0xFF433000),
    thirdText = ThemeTones(Color(0xFF745600), Color(0xFFCFB56D)),
    fourth = ThemeTones(Color(0xFFB56E2B), Color(0xFFB56E2B)),
    fourthText = ThemeTones(Color(0xFF8A4700), Color(0xFFE5A977)),
)

/**
 * A palette of one accent: the [accent], with its [light] and [dark] tints, stands in for the
 * second color too, and the third and fourth are a [deep] shade of it on light themes and a [soft]
 * one on dark themes.
 */
private fun oneAccent(accent: Long, light: Long, dark: Long, deep: Long, soft: Long): AppColors {
    val shade = ThemeTones(Color(deep), Color(soft))
    return AppColors(
        accent = ThemeTones(Color(accent), Color(accent)),
        accentLight = Color(light),
        accentDark = Color(dark),
        second = ThemeTones(Color(accent), Color(accent)),
        secondLight = Color(light),
        secondDark = Color(dark),
        third = shade,
        thirdLight = Color(light),
        thirdDark = Color(dark),
        thirdText = shade,
        fourth = shade,
        fourthText = shade,
    )
}

// Each one accent: the accent, its light and dark tints, its deep and soft shades.
internal val SkyColors = oneAccent(0xFF007DA4, 0xFFC6EFFF, 0xFF003A55, 0xFF00526F, 0xFF5BB2D2)
internal val AmberColors = oneAccent(0xFFA86300, 0xFFFFE2C6, 0xFF512600, 0xFF703E00, 0xFFD69C55)
internal val PinkColors = oneAccent(0xFFB84999, 0xFFFFDCF2, 0xFF4F1D41, 0xFF822169, 0xFFE68AC9)
internal val VioletColors = oneAccent(0xFF9356CD, 0xFFEFE0FF, 0xFF3E2457, 0xFF642D94, 0xFFC294F6)
internal val GraphiteColors = oneAccent(0xFF617689, 0xFFD4EBFF, 0xFF223545, 0xFF3A4C5B, 0xFF97A9B9)
