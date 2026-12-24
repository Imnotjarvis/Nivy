package com.nivy.paymentnotifications

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Tries out whether notifications are read, with a made-up payment. Not written yet: it's never read. */
@Singleton
class TryItOut @Inject constructor() {
    private val tried = MutableStateFlow<TryIt?>(null)

    /** How it's going; null until it's tried. */
    val state: StateFlow<TryIt?> = tried.asStateFlow()

    /** Posts the made-up payment, and waits for the reader to hand it over. */
    suspend fun run() {
        tried.value = TryIt.NotHeard
    }
}
