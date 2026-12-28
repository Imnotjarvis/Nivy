package com.nivy.widget.look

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
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.colors.gray
import com.nivy.design.system.colors.incomeGreen
import com.nivy.design.system.colors.isDarkColor
import com.nivy.design.system.colors.readableOn
import androidx.glance.color.ColorProvider as dayNight

/**
 * A widget's colors, by day and by night as the phone is set, each for Glance to draw. From Android 12 the
 * launcher picks the one for the time, without the app; before, a widget keeps the one for the time it was
 * drawn at until it's drawn again. [WidgetLook.colors] gives them.
 */
@ConsistentCopyVisibility
data class WidgetColors internal constructor(
    internal val day: WidgetTones,
    internal val night: WidgetTones,
    // The wallpaper's accent, where it's the one chosen: it takes the place of the tones' own.
    private val wallpaper: ColorProvider? = null,
) {
    /** The widget's page. */
    val surface: ColorProvider get() = provider(WidgetTones::surface)

    /** The tiles on the page, the buttons that aren't the main one, and the outlines around those. */
    val panel: ColorProvider get() = provider(WidgetTones::panel)

    /** Text, and the glyphs with no color of their own. Money out is in it too, as in the app. */
    val text: ColorProvider get() = provider(WidgetTones::text)

    /** What gives context: a label, a month's name, the glyph beside a label. */
    val gray: ColorProvider get() = provider(WidgetTones::gray)

    /** An amount of money in, or a gain: green, in minimal colors too. */
    val income: ColorProvider get() = provider(WidgetTones::income)

    /** The glyph of the button that adds an income: green, but in minimal colors the text's color. */
    val incomeButton: ColorProvider get() = provider(WidgetTones::incomeButton)

    /** An amount below zero, or a loss: red, in minimal colors too. */
    val loss: ColorProvider get() = provider(WidgetTones::loss)

    /** The main button's fill. */
    val accent: ColorProvider get() = wallpaper ?: provider(WidgetTones::accent)

    /** What's on the main button. */
    val onAccent: ColorProvider get() = provider(WidgetTones::onAccent)

    /**
     * These colors with the wallpaper's [accent] in place of theirs. What's on it can't be worked out
     * from the color itself, which the launcher looks up and a new wallpaper changes, but by day it's
     * always a dark tone and by night a light one.
     */
    internal fun onWallpaper(accent: ColorProvider): WidgetColors =
        WidgetColors(day.onWallpaper(), night.onWallpaper(), accent)

    private fun WidgetTones.onWallpaper() = copy(onAccent = if (isDarkColor(surface)) Black else White)

    private fun provider(tone: (WidgetTones) -> Color): ColorProvider = dayNight(day = tone(day), night = tone(night))
}

/** The colors of a widget in one of the app's themes, each as [WidgetColors] says what it's for. */
internal data class WidgetTones(
    val surface: Color,
    val panel: Color,
    val text: Color,
    val gray: Color,
    val income: Color,
    val incomeButton: Color,
    val loss: Color,
    val accent: Color,
    val onAccent: Color,
)

/**
 * A widget's colors in the app's [theme], from its [palette]'s accent, as the app's screens draw
 * them, on true black in the dark one: AUTO follows the phone's light or dark, as the app does. In
 * [minimal] colors the accent is the text's color, while amounts keep income's green and the red of
 * what's below zero, as on Home.
 */
internal fun widgetColors(theme: Theme, palette: AppColors, minimal: Boolean): WidgetColors {
    fun tones(dark: Boolean): WidgetTones {
        val surface = if (dark) TrueBlack else White
        val text = if (dark) White else Black
        val income = incomeGreen(surface)
        val accent = when {
            minimal -> text
            dark -> palette.accent.dark
            else -> palette.accent.light
        }
        return WidgetTones(
            surface = surface,
            // The cards' grey.
            panel = if (dark) CardDark else MediumWhite,
            text = text,
            gray = gray(dark = dark, minimal = minimal),
            income = income,
            incomeButton = if (minimal) text else income,
            loss = expenseRed(surface),
            accent = accent,
            onAccent = readableOn(accent),
        )
    }
    return when (theme) {
        Theme.LIGHT -> tones(dark = false).let { WidgetColors(day = it, night = it) }
        Theme.DARK -> tones(dark = true).let { WidgetColors(day = it, night = it) }
        Theme.AUTO -> WidgetColors(day = tones(dark = false), night = tones(dark = true))
    }
}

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
