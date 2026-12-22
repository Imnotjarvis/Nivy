package com.nivy.base.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

/**
 * The theme the user picked in settings, which list them in this order: [AUTO], the phone's, last,
 * as it's one of the others in turn. Stored by name, so the names must not change. Black, a second
 * dark theme, was one of them until [DARK] became as black: where it's stored, in the settings, by
 * the widget or in a backup, it's read as [DARK].
 */
@Immutable
@Serializable
enum class Theme {
    LIGHT,

    @OptIn(ExperimentalSerializationApi::class)
    @JsonNames(StoredBlack)
    DARK,

    AUTO,
    ;

    companion object {
        /** The theme stored under [name], or null when none is. */
        fun stored(name: String?): Theme? = if (name == StoredBlack) DARK else entries.find { it.name == name }
    }
}

private const val StoredBlack = "AMOLED_DARK"
