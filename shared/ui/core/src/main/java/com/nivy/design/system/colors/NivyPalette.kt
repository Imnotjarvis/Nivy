package com.nivy.design.system.colors

import androidx.compose.ui.graphics.Color

// The Nivy palette. Each hue has a Light and a Dark variant.

// Neutrals
val White = Color(0xFFFAFAFA)
val MediumWhite = Color(0xFFEFEEF0)

// Secondary text and icons. On the light theme a darker grey, 5:1 on White where the dark theme's
// is 3:1, short of the 4.5:1 text needs; darker still in minimal colors, where greys carry what
// hues told apart.
val Gray: Color get() = gray(dark = ColorMode.dark, minimal = ColorMode.minimal)

/** [Gray] in a theme that's [dark] or not, in [minimal] colors or not: for what draws without the app's theme. */
fun gray(dark: Boolean, minimal: Boolean): Color = when {
    dark -> GrayOnDark
    minimal -> GrayMinimal
    else -> GrayOnLight
}

private val GrayOnLight = Color(0xFF6B6A70)
private val GrayOnDark = Color(0xFF939199)
private val GrayMinimal = Color(0xFF666666)

val MediumBlack = Color(0xFF2B2C2D)
val Black = Color(0xFF111114)

// The dark theme's screens, and what opens over them.
val TrueBlack = Color(0xFF000000)

// The light theme's screen background behind everything, a shade apart from White so cards and
// modals drawn in it stand out.
val BackgroundLight = Color(0xFFFAFAFC)
val Transparent = Color(0x00000000)

// The dark theme's cards, a step lighter than its page; the light theme's are MediumWhite, a step
// darker than its page. Tone, not color, sets them apart.
val CardDark = Color(0xFF1D1D20)

/**
 * The hues as they are. Account and category colors are stored as ARGB ints picked from these
 * values, so a value must never change. For what's saved, the color pickers and what keeps its
 * color whatever the palette (Home's income and expenses, warnings); the app's own colors draw
 * with the hues below, which come from the palette chosen and turn grey in minimal colors (see
 * [AppColors] and [ColorMode]).
 */
object Palette {
    // Hues (Nivy is the brand color)
    val Nivy = Color(0xFF6B4DFF)
    val Purple1 = Color(0xFFC34CFF)
    val Purple2 = Color(0xFFFF4CFF)
    val Blue = Color(0xFF4CC3FF)
    val Blue2 = Color(0xFF45E6E6)
    val Blue3 = Color(0xFF457BE6)
    val Green = Color(0xFF14CC9E)
    val Green2 = Color(0xFF45E67B)
    val Green3 = Color(0xFF96E645)
    val Green4 = Color(0xFFC7E62E)
    val Yellow = Color(0xFFFFEE33)
    val Orange = Color(0xFFF29F30)
    val Orange2 = Color(0xFFE67B45)
    val Orange3 = Color(0xFFFFC34C)
    val Red = Color(0xFFFF4060)
    val Red2 = Color(0xFFE62E2E)
    val Red3 = Color(0xFFFF4CA6)

    // Light variants
    val NivyLight = Color(0xFFD5CCFF)
    val BlueLight = Color(0xFFB3E6FF)
    val Blue2Light = Color(0xFFB3FFFF)
    val GreenLight = Color(0xFFAAF2E0)
    val Green2Light = Color(0xFF99FFBB)
    val YellowLight = Color(0xFFFFF799)
    val OrangeLight = Color(0xFFFFDEB3)
    val Orange3Light = Color(0xFFFFDC99)
    val RedLight = Color(0xFFFFCCD5)
    val Red3Light = Color(0xFFFFCCE6)

    // Dark variants
    val NivyDark = Color(0xFF352680)
    val Purple1Dark = Color(0xFF622680)
    val BlueDark = Color(0xFF266280)
    val Blue2Dark = Color(0xFF227373)
    val GreenDark = Color(0xFF0A664F)
    val OrangeDark = Color(0xFF734B17)
    val RedDark = Color(0xFF801919)
}

// The hues as drawn: the palette's, named after Nivy's own.
val Nivy: Color get() = appColors.accent.tone.shown()
val Blue: Color get() = appColors.fourth.tone.shown()
val Green: Color get() = appColors.second.tone.shown()
val Orange: Color get() = appColors.third.tone.shown()
val Orange3: Color get() = Palette.Orange3.shown()
val Red: Color get() = Palette.Red.shown()
val NivyLight: Color get() = appColors.accentLight.shown()
val GreenLight: Color get() = appColors.secondLight.shown()
val OrangeLight: Color get() = appColors.thirdLight.shown()
val RedLight: Color get() = Palette.RedLight.shown()
val Red3Light: Color get() = Palette.Red3Light.shown()
val NivyDark: Color get() = appColors.accentDark.shown()
val Purple1Dark: Color get() = Palette.Purple1Dark.shown()
val Blue2Dark: Color get() = Palette.Blue2Dark.shown()
val GreenDark: Color get() = appColors.secondDark.shown()
val OrangeDark: Color get() = appColors.thirdDark.shown()
