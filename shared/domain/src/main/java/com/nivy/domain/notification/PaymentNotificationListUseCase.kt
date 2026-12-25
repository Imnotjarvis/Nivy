package com.nivy.domain.notification

import com.nivy.base.time.TimeProvider
import com.nivy.data.model.Transaction
import com.nivy.paymentreader.MoneyWay
import com.nivy.paymentreader.fromCents
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

/**
 * A payment that was added: the [app] that told of it at [time] and the [otherApp] that did too, as a
 * wallet and its bank do, by name, the [shop] as they called it, and its [transaction] as it is now.
 */
data class AddedFromNotification(
    val id: UUID,
    val app: String,
    val otherApp: String?,
    val time: Instant,
    val shop: String?,
    val transaction: Transaction,
)

/**
 * One that isn't added, with [why], or null when it was and a person took it back. The [amount] is in
 * [currency], a code or a sign that several share, where the notification had one.
 */
data class NotAddedFromNotification(
    val id: UUID,
    val why: Why?,
    val app: String,
    val time: Instant,
    val amount: Double?,
    val currency: String?,
    val shop: String?,
    /** Which way the money went, where it's clear: the [shop] can be who sent it, or who it went to. */
    val way: MoneyWay? = null,
)

/** What came of the last 30 days' notifications, the newest first. */
data class PaymentsFromNotifications(
    val added: List<AddedFromNotification>,
    val notAdded: List<NotAddedFromNotification>,
)

/** Lists the payments read from notifications, added or not, each payment once whichever apps told of it. */
class PaymentNotificationListUseCase @Inject constructor(
    private val keptNotifications: KeptNotifications,
    private val timeProvider: TimeProvider,
) {
    suspend fun load(): PaymentsFromNotifications {
        val kept = keptNotifications.findSince(timeProvider.utcNow() - PaymentsKeptFor)
        val listed = kept.filter { it.outcome != Outcome.SamePayment }
        return PaymentsFromNotifications(
            added = listed.mapNotNull { it.asAdded(kept) },
            notAdded = listed.filter { it.transaction == null }.map { it.asNotAdded() },
        )
    }

    private fun KeptNotification.asAdded(kept: List<KeptNotification>): AddedFromNotification? {
        val other = kept.find {
            it.outcome == Outcome.SamePayment && it.row.about == row.id && it.row.packageName != row.packageName
        }
        return transaction?.let {
            AddedFromNotification(row.id, row.app, other?.row?.app, row.postTime, row.merchant, it)
        }
    }

    private fun KeptNotification.asNotAdded() = NotAddedFromNotification(
        id = row.id,
        why = why.takeIf { outcome == Outcome.NotAdded },
        app = row.app,
        time = row.postTime,
        amount = row.cents?.fromCents(),
        currency = row.currency,
        shop = row.merchant,
        way = row.money()?.way,
    )
}
