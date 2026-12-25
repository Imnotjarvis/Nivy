package com.nivy.domain.notification

import com.nivy.base.time.TimeProvider
import com.nivy.data.DataObserver
import com.nivy.data.DataWriteEvent
import com.nivy.data.db.entity.PaymentSourceEntity
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.PaymentNotificationRepository
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds

/**
 * The part of Nivy that reads notifications, in a process of its own, as the main one sees it. It asks
 * the main process everything, through its content provider: here it's only told when to ask again.
 */
@Singleton
class PaymentReader @Inject constructor(
    private val phone: ReaderOnPhone,
    private val repository: PaymentNotificationRepository,
    private val appPreferences: AppPreferences,
    private val dataObserver: DataObserver,
    private val timeProvider: TimeProvider,
) {
    // Its answers, for whoever asks if it's listening at that moment.
    private val answers =
        MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val hearing = Mutex()

    // The apps the reader was told of last, and null until it asks. Compared before it's told again: a write that
    // fails says all data changed too, and a payment that can't be saved would be handed over for ever.
    @Volatile
    private var told: Map<String, String?>? = null

    /** Whether the phone can have it: from Android 11, which can keep a process offline. */
    val available: Boolean get() = phone.available

    /** Whether Android lets it read notifications, which a person can stop at any time. */
    fun allowed(): Boolean = available && phone.allowed()

    /** Tells it to ask for the chosen apps again: without any, it stops by itself. */
    fun appsChanged() {
        if (available) phone.tellAppsChanged()
    }

    /**
     * Asks Android to start it again, after it stopped by itself. Without the access Android only forgets
     * that it stopped: it's what starts it once the access is given back.
     */
    fun listenAgain() {
        if (available) phone.startAgain()
    }

    /** Whether it answers. It takes 3 seconds to say no, then as long again after asking it to start. */
    suspend fun isListening(): Boolean =
        allowed() && (answersOnce(phone::ping) || answersOnce(phone::startAgain))

    private suspend fun answersOnce(ask: () -> Unit): Boolean =
        withTimeoutOrNull(AnswersWithin) { answers.onSubscription { ask() }.first() } != null

    /**
     * The chosen apps by package name, each with its name: none while it's off. It's what the reader is
     * told, so only its own question asks for it: see [tellOfChanges].
     */
    suspend fun chosenApps(): Map<String, String?> = readApps().also { told = it }

    /** It says that it's listening. */
    fun saysListening() {
        answers.tryEmit(Unit)
    }

    /** A chosen app posted a notification at [time]: noted at most once a minute, the latest one. */
    suspend fun heard(time: Instant) = hearing.withLock {
        if (!appPreferences.paymentsFromNotifications.first()) return@withLock
        val now = timeProvider.utcNow()
        val at = minOf(time, now)
        // One ahead of the clock was noted before the phone's date was set right.
        val last = appPreferences.paymentsHeardAt()?.takeIf { it <= now }
        if (last == null || at >= last + HeardEvery) appPreferences.setPaymentsHeardAt(at)
    }

    /**
     * Tells it when a backup restored, or all data deleted, changes the chosen apps, for as long as it's
     * collected: while Nivy is open, the only time either can happen.
     */
    suspend fun tellOfChanges() {
        val asOpened = readApps()
        dataObserver.writeEvents.filterIsInstance<DataWriteEvent.AllDataChange>().collect {
            val apps = readApps()
            if (apps != (told ?: asOpened)) {
                if (apps.isNotEmpty()) listenAgain()
                appsChanged()
            }
        }
    }

    private suspend fun readApps(): Map<String, String?> =
        if (available && appPreferences.paymentsFromNotifications.first()) {
            repository.findSources().filter { it.kind == PaymentSourceEntity.App }.associate { it.id to it.name }
        } else {
            emptyMap()
        }

    private companion object {
        val AnswersWithin = 3.seconds
        val HeardEvery: Duration = Duration.ofMinutes(1)
    }
}
