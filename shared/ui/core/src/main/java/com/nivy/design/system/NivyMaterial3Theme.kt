package com.nivy.design.system

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.nivy.design.system.colors.BackgroundLight
import com.nivy.design.system.colors.Black
import com.nivy.design.system.colors.CardDark
import com.nivy.design.system.colors.ColorMode
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Green
import com.nivy.design.system.colors.GreenDark
import com.nivy.design.system.colors.GreenLight
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.NivyDark
import com.nivy.design.system.colors.NivyLight
import com.nivy.design.system.colors.MediumBlack
import com.nivy.design.system.colors.MediumWhite
import com.nivy.design.system.colors.Orange
import com.nivy.design.system.colors.OrangeDark
import com.nivy.design.system.colors.OrangeLight
import com.nivy.design.system.colors.Palette
import com.nivy.design.system.colors.TrueBlack
import com.nivy.design.system.colors.White
import com.nivy.design.system.colors.readableOn
import com.nivy.design.system.colors.wallpaperColors
import com.nivy.design.system.glass.AppGlass
import com.nivy.design.system.glass.GlassTheme
import com.nivy.design.system.glass.glassBlock
import com.nivy.design.system.glass.glassInset
import com.nivy.design.system.glass.glassPage
import com.nivy.design.system.shapes.AppCornerRadius
import com.nivy.design.system.shapes.nivyShapes
import com.nivy.design.system.typography.NivyTypography

// How the Nivy design maps onto Material3 color roles:
//   background            the screen background, behind everything
//   surface               modal, sheet and component backgrounds, and what sits on a card
//                         ("pure")
//   onSurface             text and icons on it ("pureInverse")
//   surfaceVariant        cards, chips and input backgrounds: a step darker than the page on
//                         the light theme, a step lighter on the dark one ("medium")
//   onSurfaceVariant      secondary text and icons (gray)
//   inverseSurface        the opposite theme's surfaceVariant ("mediumInverse")
//   primary               the accent (Nivy's purple); secondary green, tertiary orange, error red
//   secondaryContainer    the theme's soft green ("green1")
@Composable
fun NivyMaterial3Theme(
    dark: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    // Before anything below draws: minimal colors draw with the theme's text color, and glass in the
    // theme's tones.
    ColorMode.dark = dark
    val glassTheme = if (dark) GlassTheme.DARK else GlassTheme.LIGHT
    AppGlass.theme = glassTheme
    // The wallpaper's accent, for its palette and its choice in the Colors dialog, where Android has
    // it. A new wallpaper restarts the activity, and with it this.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val context = LocalContext.current
        ColorMode.wallpaper = remember(context) { wallpaperColors(context) }
    }
    val colorScheme = (if (dark) nivyDarkColorScheme() else nivyLightColorScheme())
        .underGlass(glassTheme, AppGlass.level)
    MaterialTheme(
        colorScheme = if (ColorMode.minimal) colorScheme.monochrome() else colorScheme,
        typography = NivyTypography,
        shapes = nivyShapes(AppCornerRadius.value),
        content = content,
    )
}

// Built with lightColorScheme/darkColorScheme so no role is left Color.Unspecified:
// Material3 1.3+ blends surfaceContainer into TopAppBar/Switch colors, and an unspecified
// role there yields an invalid color space ("Invalid ID") and crashes drawing.
private fun nivyLightColorScheme(): ColorScheme = lightColorScheme(
    primary = Nivy,
    // White, or black on a light accent: the wallpaper's on dark themes.
    onPrimary = readableOn(Nivy),
    primaryContainer = NivyLight,
    onPrimaryContainer = NivyDark,
    inversePrimary = NivyLight,
    secondary = Green,
    onSecondary = White,
    secondaryContainer = GreenLight,
    onSecondaryContainer = GreenDark,
    tertiary = Orange,
    onTertiary = White,
    tertiaryContainer = OrangeLight,
    onTertiaryContainer = OrangeDark,

    // Errors are warnings: red also in minimal colors.
    error = Palette.Red,
    onError = White,
    errorContainer = Palette.RedLight,
    onErrorContainer = Palette.RedDark,

    background = BackgroundLight,
    onBackground = Black,
    surface = White,
    onSurface = Black,
    surfaceVariant = MediumWhite,
    onSurfaceVariant = Gray,
    surfaceTint = Black,
    inverseSurface = CardDark,
    inverseOnSurface = White,

    outline = Gray,
    outlineVariant = MediumWhite,
    scrim = MediumBlack.copy(alpha = 0.8f),

    surfaceBright = White,
    surfaceDim = White,
    surfaceContainer = White,
    surfaceContainerHigh = White,
    surfaceContainerHighest = White,
    surfaceContainerLow = White,
    surfaceContainerLowest = White,
)

// On true black: the page, and what opens over it, are off on an OLED screen. What opens over a
// page has an edge, as its color doesn't set it apart.
private fun nivyDarkColorScheme(): ColorScheme = darkColorScheme(
    primary = Nivy,
    // White, or black on a light accent: the wallpaper's on dark themes.
    onPrimary = readableOn(Nivy),
    primaryContainer = NivyDark,
    onPrimaryContainer = NivyLight,
    inversePrimary = NivyDark,
    secondary = Green,
    onSecondary = White,
    secondaryContainer = GreenDark,
    onSecondaryContainer = GreenLight,
    tertiary = Orange,
    onTertiary = White,
    tertiaryContainer = OrangeDark,
    onTertiaryContainer = OrangeLight,

    // Errors are warnings: red also in minimal colors.
    error = Palette.Red,
    onError = White,
    errorContainer = Palette.RedDark,
    onErrorContainer = Palette.RedLight,

    background = TrueBlack,
    onBackground = White,
    surface = TrueBlack,
    onSurface = White,
    surfaceVariant = CardDark,
    onSurfaceVariant = Gray,
    surfaceTint = White,
    inverseSurface = MediumWhite,
    inverseOnSurface = TrueBlack,

    outline = Gray,
    outlineVariant = CardDark,
    scrim = MediumWhite.copy(alpha = 0.8f),

    surfaceBright = TrueBlack,
    surfaceDim = TrueBlack,
    surfaceContainer = TrueBlack,
    surfaceContainerHigh = TrueBlack,
    surfaceContainerHighest = TrueBlack,
    surfaceContainerLow = TrueBlack,
    surfaceContainerLowest = TrueBlack,
)

// With glass on, the three neutral roles are glass's tones, as they show: what's drawn in them
// without being glass (a line, a track, an outline) matches the glass beside it, and the colors
// worked out from them are worked out from what's on screen.
private fun ColorScheme.underGlass(theme: GlassTheme, level: Float): ColorScheme {
    if (level <= 0f) return this
    val block = glassBlock(theme, level)
    val inset = glassInset(theme, level)
    return copy(
        background = glassPage(theme),
        surface = inset,
        surfaceVariant = block,
        outlineVariant = block,
        surfaceBright = inset,
        surfaceDim = inset,
        surfaceContainer = inset,
        surfaceContainerHigh = inset,
        surfaceContainerHighest = inset,
        surfaceContainerLow = inset,
        surfaceContainerLowest = inset,
    )
}

// Minimal colors, as Material's monochrome scheme: the primary roles are the text color (the hues
// turn into it), with the background's color on them; the containers are the cards' grey, with
// the text color on them. Errors stay red.
private fun ColorScheme.monochrome(): ColorScheme = copy(
    onPrimary = surface,
    onSecondary = surface,
    onTertiary = surface,
    primaryContainer = surfaceVariant,
    onPrimaryContainer = onSurface,
    secondaryContainer = surfaceVariant,
    onSecondaryContainer = onSurface,
    tertiaryContainer = surfaceVariant,
    onTertiaryContainer = onSurface,
    inversePrimary = inverseOnSurface,
)
