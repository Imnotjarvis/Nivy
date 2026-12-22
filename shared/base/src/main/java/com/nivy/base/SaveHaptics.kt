package com.nivy.base

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tells the phone how a save the person asked for ended, to click for it. The app's activity plays
 * the click, not the screen that saved: a save closes its page or its dialog, which would take the
 * click with it. One that ends with no one listening isn't played later.
 */
@Singleton
class SaveHaptics @Inject constructor() {
    private val _ends = MutableSharedFlow<Boolean>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    /** For each save as it ends, whether it went through. */
    val ends: Flow<Boolean> = _ends

    /** A save ended: [saved], or refused, with a message that says why. */
    fun ended(saved: Boolean) {
        _ends.tryEmit(saved)
    }
}
