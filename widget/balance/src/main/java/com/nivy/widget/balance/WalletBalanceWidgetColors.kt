package com.nivy.widget.balance

import android.annotation.SuppressLint
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.glance.GlanceTheme
import androidx.glance.unit.ColorProvider
import com.nivy.base.model.ColorPalette
import com.nivy.base.model.Theme
import com.nivy.design.system.colors.AppColors
import com.nivy.design.system.colors.Black
import com.nivy.design.system.colors.CardDark
import com.nivy.design.system.colors.MediumWhite
import com.nivy.design.system.colors.TrueBlack
import com.nivy.design.system.colors.White
import com.nivy.design.system.colors.gray
import com.nivy.design.system.colors.incomeGreen
import androidx.glance.color.ColorProvider as dayNight

/**
 * The widget's colors in one of the app's themes: its [surface], the [text] on it, the [gray] of
 * the period and the buttons' rings, the buttons' [button] fill, and the colors of what the
 * buttons add.
 */
internal data class WidgetTones(
    val surface: Color,
    val text: Color,
    val gray: Color,
    val button: Color,
    val income: Color,
    val expense: Color,
    val accent: Color,
)

/**
 * The widget's colors by day and by night, as the phone is set: the same both ways but in the AUTO
 * theme. The [wallpaper]'s accent, where it's the one chosen, takes the place of theirs.
 */
internal data class WidgetColors(
    val day: WidgetTones,
    val night: WidgetTones,
    val wallpaper: ColorProvider? = null,
) {
    /** The accent, for Glance to draw. */
    val accent: ColorProvider get() = wallpaper ?: provider(WidgetTones::accent)
}

/**
 * The widget's colors in the app's [theme], from its [palette]'s accent, as the app's screens draw
 * them, on true black in the dark one: AUTO follows the phone's light or dark, as the app does. In
 * [minimal] colors the accent is the text's color, while income's green keeps its own, as on Home;
 * expenses are in the text's color everywhere.
 */
internal fun widgetColors(theme: Theme, palette: AppColors, minimal: Boolean): WidgetColors {
    fun tones(dark: Boolean): WidgetTones {
        val surface = if (dark) TrueBlack else White
        val text = if (dark) White else Black
        return WidgetTones(
            surface = surface,
            text = text,
            gray = gray(dark = dark, minimal = minimal),
            // The cards' grey.
            button = if (dark) CardDark else MediumWhite,
            income = incomeGreen(surface),
            // Money out, in the text's color, as the app's amounts and expense icons are.
            expense = text,
            accent = when {
                minimal -> text
                dark -> palette.accent.dark
                else -> palette.accent.light
            },
        )
    }
    return when (theme) {
        Theme.LIGHT -> tones(dark = false).let { WidgetColors(day = it, night = it) }
        Theme.DARK -> tones(dark = true).let { WidgetColors(day = it, night = it) }
        Theme.AUTO -> WidgetColors(day = tones(dark = false), night = tones(dark = true))
    }
}

/** One of the widget's colors, by day and by night, for Glance to draw. */
internal fun WidgetColors.provider(tone: (WidgetTones) -> Color): ColorProvider =
    dayNight(day = tone(day), night = tone(night))

/**
 * The wallpaper's accent in the app's [theme], from Android 12; null in other palettes and in
 * [minimal] colors. The tones wallpaperColors reads, but by name: the launcher looks them up each
 * time it draws the widget, so that a new wallpaper changes them without the app.
 */
@Composable
@ReadOnlyComposable
@SuppressLint("RestrictedApi") // Glance has no other way to name one of Android's colors.
internal fun ColorPalette.wallpaperAccent(theme: Theme, minimal: Boolean): ColorProvider? = when {
    this != ColorPalette.WALLPAPER || minimal || Build.VERSION.SDK_INT < Build.VERSION_CODES.S -> null
    theme == Theme.LIGHT -> ColorProvider(android.R.color.system_accent1_600)
    theme == Theme.DARK -> ColorProvider(android.R.color.system_accent1_200)
    // Glance's own: the first by day, the second by night.
    else -> GlanceTheme.colors.primary
}
