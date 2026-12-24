package com.nivy.paymentnotifications

import android.os.Bundle
import com.nivy.domain.notification.CapturePaymentNotificationUseCase
import com.nivy.domain.notification.PaymentReader
import com.nivy.paymentreader.Handed
import com.nivy.paymentreader.Handover
import com.nivy.paymentreader.handed
import com.nivy.paymentreader.isTest
import com.nivy.paymentreader.putApps
import com.nivy.paymentreader.time
import kotlinx.coroutines.CancellationException
import timber.log.Timber
import javax.inject.Inject

/**
 * What this process does with each of the reader's calls ([Handover]), and answers. What has to be kept is
 * kept before the answer: Android can end this process right after it.
 */
class HandoverAnswers @Inject constructor(
    private val paymentReader: PaymentReader,
    private val capture: CapturePaymentNotificationUseCase,
    private val paymentAdded: PaymentAddedNotification,
    private val tryItOut: TryItOut,
    private val phone: PaymentsOnPhone,
) {
    /**
     * A Bundle for a call that's dealt with. One that can't be read is too, with nothing done, as it never
     * can be. Null for one that failed: the reader makes it again.
     */
    suspend fun answer(method: String, extras: Bundle?): Bundle? = orLogged("The reader's call $method") {
        Bundle().apply {
            when (method) {
                Handover.Apps -> putApps(paymentReader.chosenApps())
                Handover.Listening -> paymentReader.saysListening()
                Handover.Heard -> extras?.time()?.let { paymentReader.heard(it) }
                Handover.Hand -> extras?.handed()?.let { take(it, test = extras.isTest()) }
            }
        }
    }

    private suspend fun take(handed: Handed, test: Boolean) {
        if (test) {
            // Only a notification of Nivy's own is one.
            if (handed.app == phone.ownApp) tryItOut.handedOver(handed)
            return
        }
        val payment = capture.capture(handed)
        // Also when there's nothing to tell, as a payment can be added without a word.
        if (handed is Handed.Payment) phone.redrawBalanceWidget()
        // It's added by now, whatever becomes of telling it.
        if (payment != null) orLogged("Telling of a payment") { paymentAdded.tell(payment) }
    }
}

/**
 * What [work] comes to, or null when it fails, whatever the reason. The log says what was being done, the
 * kind of failure and where it was, never the failure's own message, which can hold a part of the payment.
 * Left to go on, Android would write that message to the phone's log itself.
 */
@Suppress("TooGenericExceptionCaught")
internal suspend fun <T : Any> orLogged(doing: String, work: suspend () -> T): T? = try {
    work()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Timber.e("$doing failed: ${e.javaClass.name} at ${e.stackTrace.firstOrNull()}")
    null
}
