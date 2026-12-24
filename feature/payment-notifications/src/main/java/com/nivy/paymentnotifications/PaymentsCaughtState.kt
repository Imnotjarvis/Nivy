package com.nivy.paymentnotifications

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.nivy.ui.R
import kotlinx.collections.immutable.ImmutableList
import java.time.Instant
import java.util.UUID

/** @property page the payments of the last 30 days, null until they're read. */
@Immutable
data class PaymentsCaughtState(val page: CaughtPage?)

/** The last 30 days, the latest first. */
@Immutable
data class CaughtPage(
    val notAdded: ImmutableList<NotAddedPayment>,
    val added: ImmutableList<AddedPayment>,
)

/**
 * @property amount what it was, in [currency], where the notification said so: a code, or a sign that
 * several share.
 * @property shop who it was with, as [party] says.
 */
@Immutable
data class NotAddedPayment(
    val id: UUID,
    val why: WhyNotAdded,
    val app: String,
    val time: Instant,
    val amount: Double? = null,
    val currency: String? = null,
    val shop: String? = null,
    val party: Party = Party.Shop,
)

/** Who a payment was with, and how that's said after its [amount]. */
enum class Party(@param:StringRes val amount: Int) {
    Shop(R.string.payments_amount_at),
    Sender(R.string.payments_amount_from),
    Receiver(R.string.payments_amount_to),
}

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

/** Why a payment wasn't added, and whether it [canBeAdded]: one that was refused or is on hold isn't one yet. */
enum class WhyNotAdded(@param:StringRes val text: Int, val canBeAdded: Boolean = true) {
    Hold(R.string.payments_why_hold, canBeAdded = false),
    Declined(R.string.payments_why_declined, canBeAdded = false),
    NoAmount(R.string.payments_why_no_amount),
    Hidden(R.string.payments_why_hidden),
    MoneyIn(R.string.payments_why_money_in),
    SentToPerson(R.string.payments_why_sent),
    Cash(R.string.payments_why_cash),
    OtherCurrency(R.string.payments_why_currency),
    Unread(R.string.payments_why_unread),
    LikelyRepeat(R.string.payments_why_repeat),
    AddedByHand(R.string.payments_why_by_hand),
    Planned(R.string.payments_why_planned),
    NoAccount(R.string.payments_why_no_account),
    TakenBack(R.string.payments_why_taken_back),
}

sealed interface PaymentsCaughtEvent {
    /** Adds a payment that wasn't, or asks for what it lacks first. */
    data class Add(val id: UUID) : PaymentsCaughtEvent
}
