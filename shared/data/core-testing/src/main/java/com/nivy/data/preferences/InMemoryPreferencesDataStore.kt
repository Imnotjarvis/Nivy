package com.nivy.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.IOException

/** A DataStore that keeps preferences in memory, for tests that need what they save read back. */
class InMemoryPreferencesDataStore : DataStore<Preferences> {
    private val state = MutableStateFlow(emptyPreferences())

    /** Whether it refuses what's written, as the settings' file does once the phone's storage is full. */
    var full = false

    override val data: Flow<Preferences> = state

    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
        if (full) throw IOException("No space left on device")
        return transform(state.value).also { state.value = it }
    }
}
