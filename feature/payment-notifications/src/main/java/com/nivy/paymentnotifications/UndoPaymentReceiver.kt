package com.nivy.paymentnotifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.nivy.base.di.AppCoroutineScope
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

/** A tap on Undo in the notification of a payment that was added. */
@AndroidEntryPoint
class UndoPaymentReceiver : BroadcastReceiver() {
    @Inject
    lateinit var paymentAdded: PaymentAddedNotification

    @Inject
    @AppCoroutineScope
    lateinit var appScope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.data?.schemeSpecificPart?.let(UUID::fromString) ?: return
        // Android leaves the process running until it's finished.
        val pending = goAsync()
        appScope.launch {
            try {
                orLogged("Undoing a payment") { paymentAdded.undo(id) }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        // The payment is in its address, not an extra: that tells one payment's Undo from another's.
        fun intent(context: Context, payment: UUID): Intent = Intent(context, UndoPaymentReceiver::class.java)
            .setData(Uri.fromParts("payment", payment.toString(), null))
    }
}
