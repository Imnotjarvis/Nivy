package com.nivy.widget.balance

import android.content.Context
import android.os.Build
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.glance.unit.ColorProvider
import com.nivy.base.model.ColorPalette
import com.nivy.base.model.Theme
import com.nivy.design.system.colors.AppColors
import com.nivy.design.system.colors.Black
import com.nivy.design.system.colors.CardDark
import com.nivy.design.system.colors.MediumWhite
import com.nivy.design.system.colors.TrueBlack
import com.nivy.design.system.colors.White
import com.nivy.design.system.colors.colors
import com.nivy.design.system.colors.gray
import com.nivy.design.system.colors.incomeGreen
import com.nivy.design.system.colors.wallpaperColors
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

/** The widget's colors by day and by night, as the phone is set: the same both ways but in the AUTO theme. */
internal data class WidgetColors(val day: WidgetTones, val night: WidgetTones)

/**
 * The widget's colors in the app's [theme], from its [palette]'s accent, as the app's screens draw
 * them: AUTO follows the phone's light or dark, as the app does; AMOLED dark is the dark theme on
 * true black. In [minimal] colors the accent is the text's color, while income's green keeps its
 * own, as on Home; expenses are in the text's color everywhere.
 */
internal fun widgetColors(theme: Theme, palette: AppColors, minimal: Boolean): WidgetColors {
    fun tones(dark: Boolean, trueBlack: Boolean = false): WidgetTones {
        val surface = when {
            !dark -> White
            trueBlack -> TrueBlack
            else -> Black
        }
        val text = if (dark) White else Black
        return WidgetTones(
            surface = surface,
            text = text,
            gray = gray(dark = dark, minimal = minimal),
            // The cards' grey, on true black too.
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
        Theme.AMOLED_DARK -> tones(dark = true, trueBlack = true).let { WidgetColors(day = it, night = it) }
        Theme.AUTO -> WidgetColors(day = tones(dark = false), night = tones(dark = true))
    }
}

/** One of the widget's colors, by day and by night, for Glance to draw. */
internal fun WidgetColors.provider(tone: (WidgetTones) -> Color): ColorProvider =
    dayNight(day = tone(day), night = tone(night))

/**
 * The palette's colors, the wallpaper's read from the phone: the app's screens read them as they
 * draw, and a process started for the widget alone has drawn none. Before Android 12, Nivy's.
 */
internal fun ColorPalette.colorsFor(context: Context): AppColors =
    if (this == ColorPalette.WALLPAPER && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        wallpaperColors(dynamicLightColorScheme(context), dynamicDarkColorScheme(context))
    } else {
        colors()
    }
