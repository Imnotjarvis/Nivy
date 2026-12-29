package com.nivy.domain.notification

import android.database.sqlite.SQLiteException
import com.nivy.base.time.TimeProvider
import com.nivy.data.db.entity.PaymentNotificationEntity
import com.nivy.data.model.AccountId
import com.nivy.data.model.Income
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.model.getFromAccount
import com.nivy.data.repository.PaymentNotificationRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.paymentreader.Counted
import com.nivy.paymentreader.MoneyWay
import com.nivy.paymentreader.Reading
import timber.log.Timber
import java.time.Duration
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

/**
 * One kept, with what became of it by now, and the [transaction] it added while that's still there. [matchedOn]
 * is the account of the one that was entered by hand or planned, when it's the same as that.
 */
data class KeptNotification(
    val row: PaymentNotificationEntity,
    val outcome: Outcome,
    val why: Why?,
    val transaction: Transaction?,
    val matchedOn: AccountId?,
) {
    /**
     * Whether its transaction is still where Nivy put it, which no person has changed since. For one from before
     * that was kept, only the account is known, while it was a guess: on a credit card, a person can have put it.
     */
    val isWhereItWasPut: Boolean
        get() = (row.accountId ?: row.guessedAccount)?.let { isOn(it, row.creditCardId) } == true

    /** Whether its transaction is on what's paid [from]. */
    fun isPaidFrom(from: PaysFrom): Boolean = isOn(from.account.id.value, from.creditCard?.id?.value)

    // Money received is never on a credit card.
    private fun isOn(account: UUID, creditCard: UUID?): Boolean = transaction?.getFromAccount()?.value == account &&
        (transaction is Income || transaction.metadata.creditCard?.value == creditCard)
}

/** The notifications kept, each as it is now: one whose transaction was deleted since is undone. */
class KeptNotifications @Inject constructor(
    private val repository: PaymentNotificationRepository,
    private val transactionRepository: TransactionRepository,
    private val timeProvider: TimeProvider,
) {
    /** The time from which what was read is kept, and listed: 30 days ago. */
    val oldest: Instant get() = timeProvider.utcNow() - KeptFor

    /** All of them from the [oldest] on, the newest first. */
    suspend fun findAll(): List<KeptNotification> = repository.findSince(oldest).asTheyAreNow()

    suspend fun findById(id: UUID): KeptNotification? =
        listOfNotNull(repository.findById(id)).asTheyAreNow().firstOrNull()

    /**
     * Deletes those kept for long enough, as a payment is read and as Nivy opens. What can't be deleted now,
     * with the phone's storage full, goes the next time.
     */
    suspend fun deleteOld() {
        try {
            repository.deleteOlderThan(oldest)
        } catch (e: SQLiteException) {
            Timber.e("Old payments read from notifications not deleted: ${e.javaClass.name}")
        }
    }

    private suspend fun List<PaymentNotificationEntity>.asTheyAreNow(): List<KeptNotification> {
        val transactions = transactionRepository.findByIds(mapNotNull { it.transactionId }.map(::TransactionId))
            .associateBy { it.id.value }
        return map { row ->
            val outcome = Outcome.entries.find { it.name == row.outcome } ?: Outcome.NotAdded
            val its = row.transactionId?.let(transactions::get)
            val transaction = its.takeIf { outcome == Outcome.Added }
            KeptNotification(
                row = row,
                outcome = if (outcome == Outcome.Added && transaction == null) Outcome.Undone else outcome,
                why = Why.entries.find { it.name == row.why },
                transaction = transaction,
                matchedOn = its?.getFromAccount().takeIf { outcome == Outcome.NotAdded },
            )
        }
    }

    private companion object {
        val KeptFor: Duration = Duration.ofDays(30)
    }
}

/** Those that told of the payment that [id] is listed for: it first, then the other apps' of the same one. */
internal fun List<PaymentNotificationEntity>.toldOf(id: UUID): List<PaymentNotificationEntity> =
    filter { it.id == id } + filter { it.outcome == Outcome.SamePayment.name && it.about == id }

/** This with its transaction put on what it's paid [from]: null when a person chose that. */
internal fun PaymentNotificationEntity.putOn(from: PaysFrom?): PaymentNotificationEntity = copy(
    accountId = from?.account?.id?.value,
    creditCardId = from?.creditCard?.id?.value,
    guessedAccount = from?.guess,
)

/** The transaction entered by hand that it was taken for: wrongly, once it's added after all. */
internal fun PaymentNotificationEntity.wrongMatch(): UUID? = transactionId.takeIf { why == Why.AddedByHand.name }

/** What the rules for payments told of twice look at, paid from what the [sources] say now. */
internal fun KeptNotification.asEarlier(sources: Sources) = Earlier(
    id = row.id,
    app = row.packageName,
    time = row.postTime,
    keyMark = row.keyMark,
    textMark = row.textMark,
    money = row.money(),
    account = sources.asGiven.surestOf(listOf(row.toldBy))?.takeIf { it.by >= Says.Bank }
        ?.let { AccountId(it.source.accountId) },
    outcome = outcome,
    why = why,
    about = row.about,
    matchedOn = matchedOn,
)

/** The money it told of, or null without an amount. */
internal fun PaymentNotificationEntity.money(): Reading.Money? = counted(cents, currency)?.let { amount ->
    Reading.Money(
        way = MoneyWay.entries.find { it.name == way },
        cents = amount.cents,
        currency = amount.currency,
        merchant = merchant,
        card = card,
        counterpart = counted(counterpartCents, counterpartCurrency),
        isCredit = isCredit,
    )
}

private fun counted(cents: Long?, currency: String?): Counted? =
    if (cents == null || currency == null) null else Counted(cents, currency)

/** The app's name, or its package name when the phone gave none. */
internal val PaymentNotificationEntity.app: String get() = appName ?: packageName
