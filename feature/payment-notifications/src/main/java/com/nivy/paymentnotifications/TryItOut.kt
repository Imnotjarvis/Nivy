package com.nivy.paymentnotifications

import com.nivy.base.resource.ResourceProvider
import com.nivy.data.preferences.AppPreferences
import com.nivy.domain.notification.PaymentReader
import com.nivy.paymentreader.Handed
import com.nivy.paymentreader.MoneyWay
import com.nivy.paymentreader.Reading
import com.nivy.paymentreader.inCents
import com.nivy.ui.R
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds

/**
 * Tries out whether notifications are read, with a made-up payment: Nivy posts it as a notification of its
 * own, and the reader has to hand over that payment. It's never added.
 */
@Singleton
class TryItOut @Inject constructor(
    private val paymentReader: PaymentReader,
    private val phone: PaymentsOnPhone,
    private val appPreferences: AppPreferences,
    private val resourceProvider: ResourceProvider,
) {
    private val tried = MutableStateFlow<TryIt?>(null)

    // The made-up payment as it comes back, for the try that waits for it.
    private val read = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** How it's going; null until it's tried. */
    val state: StateFlow<TryIt?> = tried.asStateFlow()

    /** Posts the made-up payment, and waits for the reader to hand it over. */
    suspend fun run() {
        // A second tap changes nothing while the first one's is on its way.
        if (tried.getAndUpdate { TryIt.Waiting } == TryIt.Waiting) return
        try {
            tried.value = outcome()
        } finally {
            // Left before it was known.
            tried.compareAndSet(TryIt.Waiting, null)
        }
    }

    private suspend fun outcome(): TryIt {
        if (!phone.showsNotifications()) return TryIt.NeedsPermission
        // The reader reads it only as it's posted, never among those already there.
        if (!paymentReader.isListening()) return TryIt.NotHeard
        val title = resourceProvider.getString(R.string.payments_try_title)
        val text = text()
        val answer = try {
            withTimeoutOrNull(ReadWithin) { read.onSubscription { phone.showMadeUp(title, text) }.first() }
        } finally {
            phone.takeAwayMadeUp()
        }
        return if (answer == null) TryIt.NotHeard else TryIt.Read
    }

    /** "You paid 1.00 EUR at Test Shop", which the reader reads as it does a bank's. */
    private suspend fun text(): String = resourceProvider.getString(
        R.string.payments_try_text,
        appPreferences.written(MadeUpPayment.Amount, MadeUpPayment.Currency),
        resourceProvider.getString(R.string.payments_try_shop),
    )

    /** What the reader [handed] over of Nivy's own notification: it's read once it's the payment made up. */
    internal fun handedOver(handed: Handed) {
        val madeUp = Reading.Money(
            way = MoneyWay.Spent,
            cents = MadeUpPayment.Amount.inCents(),
            currency = MadeUpPayment.Currency,
            merchant = resourceProvider.getString(R.string.payments_try_shop),
            card = null,
        )
        if (handed is Handed.Payment && handed.money == madeUp) read.tryEmit(Unit)
    }

    private companion object {
        val ReadWithin = 10.seconds
    }
}
