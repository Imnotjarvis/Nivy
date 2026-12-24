package com.nivy.base.model

import androidx.annotation.Keep

/**
 * Where the app's accent comes from, chosen in the settings: Nivy's own, the phone's wallpaper's
 * (Android 12 and later), or one of several. Stored by name, so the names must not change.
 *
 * [AMBER] is no longer offered, as it's the orange of a payment to come: whoever chose it keeps it.
 * Sunset, a palette of four colors, was one of them until each came down to its accent, as good as
 * [PINK]'s: where it's stored, in the settings, by the widget or in a backup, it's read as [PINK].
 */
@Keep
enum class ColorPalette {
    NIVY,
    WALLPAPER,
    OCEAN,
    SKY,
    AMBER,
    PINK,
    VIOLET,
    GRAPHITE,
    ;

    companion object {
        /** The palette stored under [name], or null when none is. */
        fun stored(name: String?): ColorPalette? =
            if (name == StoredSunset) PINK else entries.find { it.name == name }
    }
}

private const val StoredSunset = "SUNSET"
