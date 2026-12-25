package com.nivy.domain.notification

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One payment from a notification is added, moved or taken back at a time: two apps' notifications of one
 * payment, read together, can't both add it, nor can two taps. What changed is posted once it's over: a
 * page that hears of it may be waiting for its own turn.
 */
@Singleton
class OneAtATime @Inject constructor() {
    private val mutex = Mutex()

    suspend fun <T> run(block: suspend () -> T): T = mutex.withLock { block() }
}
