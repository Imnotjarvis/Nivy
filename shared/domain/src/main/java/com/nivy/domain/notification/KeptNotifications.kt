package com.nivy.domain.notification

import android.database.sqlite.SQLiteException
import com.nivy.base.time.TimeProvider
import com.nivy.data.db.entity.PaymentNotificationEntity
import com.nivy.data.db.entity.PaymentSourceEntity
import com.nivy.data.model.AccountId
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

/** One kept, with what became of it by now, and the [transaction] it added while that's still there. */
data class KeptNotification(
    val row: PaymentNotificationEntity,
    val outcome: Outcome,
    val why: Why?,
    val transaction: Transaction?,
) {
    /** Whether its transaction is still on the account that was guessed for it. */
    val isOnItsGuess: Boolean
        get() = row.guessedAccount != null && transaction?.getFromAccount()?.value == row.guessedAccount

    /**
     * Whether its transaction is still where it was put, and no person has moved it: on the account guessed for
     * it, or on what it's paid from as those that told of it said until now, [before].
     */
    fun isWhereItWasPut(before: PaysFrom?): Boolean {
        val put = row.guessedAccount ?: before?.account?.id?.value
        val now = transaction?.takeIf { it.getFromAccount().value == put } ?: return false
        return now.getFromAccount() != before?.account?.id || now.metadata.creditCard == before.creditCard?.id
    }

    /** Whether its transaction is on [from]'s account, and on its credit card. */
    fun isPaidFrom(from: PaysFrom): Boolean =
        transaction?.getFromAccount() == from.account.id && transaction.metadata.creditCard == from.creditCard?.id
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
        val added = filter { it.outcome == Outcome.Added.name }.mapNotNull { row ->
            row.transactionId?.let { row.id to TransactionId(it) }
        }.toMap()
        val transactions = transactionRepository.findByIds(added.values.toList()).associateBy { it.id }
        return map { row ->
            val transaction = added[row.id]?.let(transactions::get)
            val outcome = Outcome.entries.find { it.name == row.outcome } ?: Outcome.NotAdded
            KeptNotification(
                row = row,
                outcome = if (outcome == Outcome.Added && transaction == null) Outcome.Undone else outcome,
                why = Why.entries.find { it.name == row.why },
                transaction = transaction,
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

internal val PaymentNotificationEntity.toldBy: ToldBy get() = ToldBy(packageName, card)

/** What the rules for payments told of twice look at, paid from what the [sources] say now. */
internal fun KeptNotification.asEarlier(sources: List<PaymentSourceEntity>) = Earlier(
    id = row.id,
    app = row.packageName,
    time = row.postTime,
    keyMark = row.keyMark,
    textMark = row.textMark,
    money = row.money(),
    account = sources.certainSourceOf(row.toldBy)?.let { AccountId(it.accountId) },
    outcome = outcome,
    why = why,
    about = row.about,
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
    )
}

private fun counted(cents: Long?, currency: String?): Counted? =
    if (cents == null || currency == null) null else Counted(cents, currency)

/** The app's name, or its package name when the phone gave none. */
internal val PaymentNotificationEntity.app: String get() = appName ?: packageName
