package com.nivy.design.system.glass

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * The glass look, as chosen in the settings. Off, the app is drawn solid, as it is without it. On,
 * the page takes glass's tone, blocks are frosted glass with a lit rim, colored controls tinted
 * glass, and what floats over the page (the bottom bar, its menu, dialogs) blurs what's behind it.
 * The theme and the glass's own drawing read it, so changing it redraws the app.
 */
object AppGlass {
    /** How clear the glass is: 0 is off; above it, from frosted up to 1, the clearest. */
    var level: Float by mutableFloatStateOf(0f)

    /** The theme being drawn. The theme sets it: glass takes its tones from it. */
    var theme: GlassTheme by mutableStateOf(GlassTheme.LIGHT)

    val on: Boolean get() = level > 0f
}

/** The theme glass is drawn in: light, dark, or dark on a true black page. */
enum class GlassTheme { LIGHT, DARK, BLACK }
