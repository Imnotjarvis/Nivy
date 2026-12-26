package com.nivy.paymentnotifications

import androidx.compose.runtime.Immutable
import com.nivy.domain.notification.NotAddedFromNotification
import kotlinx.collections.immutable.ImmutableList
import java.time.Instant
import java.util.UUID

/** @property page the payments of the last 30 days, null until they're read. */
@Immutable
data class PaymentsCaughtState(val page: CaughtPage?)

/** The last 30 days, the latest first. */
@Immutable
data class CaughtPage(
    val notAdded: ImmutableList<NotAddedFromNotification>,
    val added: ImmutableList<AddedPayment>,
)

/**
 * @property otherApp the second app that told of the same payment, as a wallet and its bank do.
 * @property amount what it changed the account by, in [currency]: below zero for an expense.
 */
@Immutable
data class AddedPayment(
    val id: UUID,
    val transactionId: UUID,
    val shop: String?,
    val app: String,
    val otherApp: String?,
    val time: Instant,
    val amount: Double,
    val currency: String,
)

sealed interface PaymentsCaughtEvent {
    /** Adds a payment that wasn't, or asks for what it lacks first. */
    data class Add(val id: UUID) : PaymentsCaughtEvent
}
