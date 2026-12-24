package com.nivy.design.system.colors

import androidx.compose.ui.graphics.Color

// The colors that mean the same whatever the accent, calm and deep: a sage green, an ochre and a
// slate blue. On light themes they stand 4:1 and more on the cards; on dark ones they're soft
// tints of their hues. The text's tones read at 5.4:1 and more. In minimal colors each is the text
// color. Money's own green and red, which stay in minimal colors, are in IncomeExpenseColors.kt.

internal val GreenTones = ThemeTones(Color(0xFF2E7A62), Color(0xFF6CC0A2))
internal val GreenTint = Color(0xFFD2EAE0)
internal val GreenShade = Color(0xFF1E4C3E)

internal val OrangeTones = ThemeTones(Color(0xFF9C6A2A), Color(0xFFD4A66A))
internal val OrangeTint = Color(0xFFF0E2CF)
internal val OrangeShade = Color(0xFF5A4220)
internal val OrangeText = ThemeTones(Color(0xFF85561A), Color(0xFFD4A66A))

internal val BlueText = ThemeTones(Color(0xFF2C5C80), Color(0xFFBAD5E8))

/** The color of a payment still to come, for its text and marks on [background]. */
fun upcomingOrange(background: Color): Color = OrangeText.on(background).shown()

/** Tags' color, for their names on [background]. */
fun tagBlue(background: Color): Color = BlueText.on(background).shown()
