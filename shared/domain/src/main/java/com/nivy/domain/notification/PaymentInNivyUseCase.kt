package com.nivy.domain.notification

import com.nivy.base.time.INSTANT_MAX_SAFE
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.data.model.AccountId
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.Transaction
import com.nivy.data.model.Transfer
import com.nivy.data.repository.TransactionRepository
import com.nivy.paymentreader.inCents
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID
import javax.inject.Inject
import kotlin.math.abs

/** Finds a notification's payment among the transactions that didn't come from one. */
class PaymentInNivyUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
) {
    /**
     * What took [cents] out of one of the [accounts], besides the transactions already [matched], if it's
     * the payment made at [at]:
     * - entered by hand and made from an hour before then to now, as a notification can be read long after
     *   it was posted;
     * - else planned, paid or still due, for a day within 3 of that day, or paid on one.
     */
    suspend fun find(accounts: List<AccountId>, cents: Long, at: Instant, matched: Set<UUID>): InNivy? {
        val (planned, others) = accounts
            .flatMap { account -> around(at, account).filter { it.takenOutOf(account) == cents } }
            .filter { it.id.value !in matched }
            .partition { it.metadata.recurringRuleId != null }

        val sinceThen = (at - NotificationDecisions.Window)..maxOf(at, timeProvider.utcNow())
        return others.filter { it.settled && it.madeAt() in sinceThen }.closestTo(at, Why.AddedByHand)
            ?: planned.filter { it.isPlannedAround(at) }.closestTo(at, Why.Planned)
    }

    // A purchase with a credit card is dated when the card charges it, after it's made.
    private suspend fun around(at: Instant, account: AccountId): List<Transaction> =
        transactionRepository.findAllByAccountAndBetween(account, at - PaidAhead, INSTANT_MAX_SAFE) +
            transactionRepository.findAllDueToBetweenByAccount(at - DueAround, at + DueAround, account)

    private fun List<Transaction>.closestTo(at: Instant, why: Why): InNivy? =
        minByOrNull { Duration.between(it.madeAt(), at).abs() }?.let { InNivy(it.id, why) }

    private fun Transaction.isPlannedAround(at: Instant): Boolean = with(timeConverter) {
        val day = at.toLocalDate()
        listOfNotNull(madeAt(), metadata.paidForDateTime).any { it.toLocalDate().daysFrom(day) <= PlannedWithinDays }
    }

    private fun LocalDate.daysFrom(day: LocalDate): Long = abs(ChronoUnit.DAYS.between(this, day))

    // A transfer takes it out too, as one that tops up another account.
    private fun Transaction.takenOutOf(account: AccountId): Long? = when (this) {
        is Expense -> value
        is Transfer -> fromValue.takeIf { fromAccount == account }
        is Income -> null
    }?.amount?.value?.inCents()

    private companion object {
        const val PlannedWithinDays = 3L

        // Past the last day it can be due, whatever the time.
        val DueAround: Duration = Duration.ofDays(PlannedWithinDays + 1)

        // How long before its day a planned payment may have been paid by a tap, to still be found.
        val PaidAhead: Duration = Duration.ofDays(60)
    }
}

/** When it was made: one paid with a credit card is dated when the card charges it. */
internal fun Transaction.madeAt(): Instant = metadata.purchaseDateTime ?: time
