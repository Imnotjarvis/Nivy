package com.nivy.design.system.colors

import android.content.Context
import android.os.Build
import androidx.annotation.ColorRes
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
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
 * The accent and its shades: buttons, the +, what's chosen, the selected tab, the charts' main line.
 * Each palette's fills carry content at 4.5:1 and stand 3:1 on the light cards and the dark page
 * (see AppColorsTest). What keeps its color whatever the accent is in MeaningColors.kt and
 * IncomeExpenseColors.kt.
 */
@Immutable
data class AppColors(
    val accent: ThemeTones,
    // Its containers' shades, light and dark.
    val accentLight: Color,
    val accentDark: Color,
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
 * This palette as drawn: Nivy's in place of the wallpaper's until Android gives its colors, which
 * before Android 12 it never does, as where a backup brought the choice from a newer phone.
 */
val ColorPalette.drawn: ColorPalette
    get() = if (this == ColorPalette.WALLPAPER && ColorMode.wallpaper == null) ColorPalette.NIVY else this

/**
 * This palette's colors, as [drawn]. Only the wallpaper's palette reads [ColorMode.wallpaper], so its
 * colors arriving redraw nothing else.
 */
fun ColorPalette.colors(): AppColors = when (this) {
    ColorPalette.NIVY -> NivyColors
    ColorPalette.WALLPAPER -> ColorMode.wallpaper ?: NivyColors
    ColorPalette.OCEAN -> OceanColors
    ColorPalette.SKY -> SkyColors
    ColorPalette.AMBER -> AmberColors
    ColorPalette.PINK -> PinkColors
    ColorPalette.VIOLET -> VioletColors
    ColorPalette.GRAPHITE -> GraphiteColors
}

/**
 * The wallpaper's accent, from the tones of it that Android keeps: the ones its Material schemes on
 * Android 12 and 13 have as their primary and its container. Not from the schemes themselves
 * (`dynamicLightColorScheme`): from Android 14 they read colors that Samsung's phones are reported to
 * leave at Android's own blue, whatever the wallpaper.
 */
@RequiresApi(Build.VERSION_CODES.S)
fun wallpaperColors(context: Context): AppColors {
    fun tone(@ColorRes id: Int) = Color(context.getColor(id))
    return AppColors(
        accent = ThemeTones(
            light = tone(android.R.color.system_accent1_600),
            dark = tone(android.R.color.system_accent1_200),
        ),
        accentLight = tone(android.R.color.system_accent1_100),
        accentDark = tone(android.R.color.system_accent1_700),
    )
}

// Nivy's own, an ink indigo: on light themes it stands 4:1 and more on the cards; on dark ones it's
// as light as white text on it allows.
internal val NivyColors = AppColors(
    accent = ThemeTones(Color(0xFF3F3D9B), Color(0xFF6866D4)),
    accentLight = Color(0xFFDDDCF3),
    accentDark = Color(0xFF2B2A63),
)

/** An [accent] that's one color on both themes, with its [light] and [dark] tints. */
private fun oneTone(accent: Long, light: Long, dark: Long) =
    AppColors(ThemeTones(Color(accent), Color(accent)), Color(light), Color(dark))

internal val OceanColors = oneTone(0xFF1B73D5, light = 0xFFD2EAFF, dark = 0xFF0C325F)
internal val SkyColors = oneTone(0xFF007DA4, light = 0xFFC6EFFF, dark = 0xFF003A55)
internal val AmberColors = oneTone(0xFFA86300, light = 0xFFFFE2C6, dark = 0xFF512600)
internal val PinkColors = oneTone(0xFFB84999, light = 0xFFFFDCF2, dark = 0xFF4F1D41)
internal val VioletColors = oneTone(0xFF9356CD, light = 0xFFEFE0FF, dark = 0xFF3E2457)
internal val GraphiteColors = oneTone(0xFF617689, light = 0xFFD4EBFF, dark = 0xFF223545)
