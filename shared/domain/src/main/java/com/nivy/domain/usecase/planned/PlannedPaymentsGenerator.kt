package com.nivy.domain.usecase.planned

import com.nivy.base.model.incrementDate
import com.nivy.base.time.TimeProvider
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.model.PlannedPaymentInterval
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.TagAssociation
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.copy
import com.nivy.data.model.primitive.AssociationId
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.PlannedPaymentRuleRepository
import com.nivy.data.repository.TagRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.transaction.newTransaction
import java.time.Instant
import javax.inject.Inject

/**
 * Creates the planned (unpaid) transactions of a planned payment rule, and removes a rule that has
 * ended: one with an end date and nothing left to pay, as a one-time rule goes once it's paid.
 */
class PlannedPaymentsGenerator @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository,
    private val plannedPaymentRuleRepository: PlannedPaymentRuleRepository,
    private val exchangeUseCase: ExchangeUseCase,
    private val timeProvider: TimeProvider,
    private val databaseTransaction: DatabaseTransaction,
    private val tagRepository: TagRepository,
) {
    /**
     * Replaces the rule's unpaid transactions: one for a one-time rule, and for a recurring one,
     * up to [GeneratedInstancesLimit] within three years and up to its end date. The occurrences
     * already handled stay as they are: the paid ones, and the skipped ones (a skip deletes its
     * transaction).
     *
     * On the dates of [previous], the rule as it was, an occurrence gone from before the latest
     * one was skipped. On new dates, or for a new rule, those up to the last paid one count as
     * handled, until the first unpaid one. An unpaid occurrence due at the same time as before is the
     * same one, with its id: an automatic payment taken back isn't added again. It keeps its tags and,
     * left out of the statistics, stays left out; so does a one-time rule's, whatever its new date.
     */
    suspend fun generate(rule: PlannedPaymentRule, previous: PlannedPaymentRule?) {
        val existing = transactionRepository.findAllByRecurringRuleId(recurringRuleId = rule.id.value)
        val replaced = existing.filterNot { it.settled }
        val values = values(rule)
        val unpaid = values?.let { unpaidOccurrences(rule, previous, existing, it) }.orEmpty()
            .replacing(replaced, oneTime = rule.interval == null)
        val tags = tagRepository.findByAssociatedId(replaced.map { AssociationId(it.id.value) })
        // One database transaction: cut short, the rule keeps the payments it had.
        databaseTransaction.run {
            transactionRepository.deletedByRecurringRuleIdAndNoDateTime(recurringRuleId = rule.id.value)
            transactionRepository.saveMany(unpaid.map { (payment, _) -> payment })
            // The payments deleted took their tags with them.
            tagRepository.associateMany(
                unpaid.flatMap { (payment, before) ->
                    before?.let { tags[AssociationId(it.id.value)] }.orEmpty()
                        .map { tag -> TagAssociation(tag.id, AssociationId(payment.id.value)) }
                }
            )
            if (values != null && unpaid.isEmpty()) removeIfEnded(rule)
        }
    }

    // The unpaid occurrences [generate] plans for [rule], given its [existing] transactions.
    private fun unpaidOccurrences(
        rule: PlannedPaymentRule,
        previous: PlannedPaymentRule?,
        existing: List<Transaction>,
        values: Values,
    ): List<Transaction> {
        val paidDates = existing.filter { it.settled }.mapTo(HashSet()) { it.dueDate() }
        val interval = rule.interval
        if (interval == null) {
            return if (paidDates.isEmpty()) listOf(plannedTransaction(rule, values, rule.startDate)) else emptyList()
        }

        val lastPaid = paidDates.maxOrNull()
        val unpaidDates = existing.filterNot { it.settled }.mapTo(HashSet()) { it.time }
        val firstUnpaid = unpaidDates.minOrNull()
        val latest = existing.maxOfOrNull { it.dueDate() }
        val sameDates = previous != null && previous.startDate == rule.startDate && previous.interval == interval
        return occurrences(rule, interval, values, limit = GeneratedInstancesLimit) { date ->
            date !in paidDates && if (sameDates) {
                date in unpaidDates || latest == null || date > latest
            } else {
                val afterHandled = lastPaid == null || date > lastPaid
                val stillUnpaid = firstUnpaid != null && date >= firstUnpaid
                afterHandled || stillUnpaid
            }
        }
    }

    // The planned occurrences, each with the one of [unpaid] it replaces: the one due at the same time,
    // whose id it takes, or the only one of a [oneTime] rule. Left out of the statistics as that one was.
    private fun List<Transaction>.replacing(
        unpaid: List<Transaction>,
        oneTime: Boolean,
    ): List<Pair<Transaction, Transaction?>> {
        val byTime = unpaid.associateBy { it.time }
        return map { planned ->
            val same = byTime[planned.time]
            val replaced = same ?: unpaid.firstOrNull().takeIf { oneTime }
            val leftOut = replaced?.metadata?.leftOut == true
            planned.copy(id = same?.id ?: planned.id, metadata = planned.metadata.copy(leftOut = leftOut)) to replaced
        }
    }

    /**
     * Adds occurrences after the rule's latest one, so that up to [GeneratedInstancesLimit] stay
     * unpaid, up to its end date. Nothing is deleted or re-created, so it is safe after paying or
     * skipping: skipped up to [handledUpTo], the occurrences until then don't come back, though a
     * skip leaves no trace of them. A rule left with nothing to pay, all of it paid or skipped up to
     * its end, has ended.
     * @return the occurrences it added
     */
    suspend fun topUp(rule: PlannedPaymentRule, handledUpTo: Instant): List<Transaction> {
        val interval = rule.interval ?: return emptyList()
        val existing = transactionRepository.findAllByRecurringRuleId(recurringRuleId = rule.id.value)
        val values = values(rule) ?: return emptyList()
        val unpaid = existing.count { !it.settled }
        val latest = maxOf(handledUpTo, existing.maxOfOrNull { it.dueDate() } ?: handledUpTo)
        val added = occurrences(rule, interval, values, limit = GeneratedInstancesLimit - unpaid) { it > latest }
        // One database transaction: a top-up cut short adds none and removes nothing.
        databaseTransaction.run {
            transactionRepository.saveMany(added)
            if (unpaid + added.size == 0) removeIfEnded(rule)
        }
        return added
    }

    // A rule with an end date and nothing left to pay has ended; one without one never does.
    private suspend fun removeIfEnded(rule: PlannedPaymentRule) {
        if (rule.endDate != null) plannedPaymentRuleRepository.deleteById(rule.id)
    }

    /**
     * What each of the rule's payments moves: its amount, in its account's currency, and for a
     * transfer what arrives, in the other account's at today's rate. Null without its accounts.
     */
    private suspend fun values(rule: PlannedPaymentRule): Values? {
        val from = accountRepository.findById(rule.account)?.asset?.let { PositiveValue(rule.amount, it) }
        val toAccount = rule.toAccount
        return when {
            from == null -> null
            toAccount == null -> Values(from, to = null)
            else -> accountRepository.findById(toAccount)?.asset?.let { toAsset ->
                // Without a rate between them, the same amount: paying converts at the day's rate.
                val to = exchangeUseCase.convert(from, to = toAsset).getOrNull() ?: PositiveValue(rule.amount, toAsset)
                Values(from, to)
            }
        }
    }

    /** A planned payment's amount, and for a transfer what arrives. */
    private data class Values(val from: PositiveValue, val to: PositiveValue?)

    /**
     * The rule's occurrences that [include] accepts, up to [limit] of them, three years from now
     * (or from its start, if that is later), and the day of its end date. Each date counts from
     * the start date, so a monthly rule from 31 January falls on 28 February and then 31 March.
     */
    private fun occurrences(
        rule: PlannedPaymentRule,
        interval: PlannedPaymentInterval,
        values: Values,
        limit: Int,
        include: (Instant) -> Boolean,
    ): List<Transaction> {
        val end = maxOf(rule.startDate, timeProvider.utcNow()).plusSeconds(GenerationPeriodSeconds)
        val zone = timeProvider.getZoneId()
        val lastDay = rule.endDate?.atZone(zone)?.toLocalDate()
        val planned = mutableListOf<Transaction>()
        var step = 0L
        while (planned.size < limit) {
            val date = interval.type.incrementDate(rule.startDate, intervalN = step++ * interval.n.value, zone = zone)
            if (!date.isBefore(end) || lastDay != null && date.atZone(zone).toLocalDate().isAfter(lastDay)) break
            if (include(date)) planned += plannedTransaction(rule, values, dueDate = date)
        }
        return planned
    }

    /** The date a transaction was planned for: a paid one keeps it in its metadata. */
    private fun Transaction.dueDate(): Instant = metadata.paidForDateTime ?: time

    /** The unpaid transaction [rule] plans for [dueDate]. */
    private fun plannedTransaction(rule: PlannedPaymentRule, values: Values, dueDate: Instant): Transaction =
        newTransaction(
            type = rule.type,
            account = rule.account,
            value = values.from,
            title = rule.title,
            category = rule.category,
            time = dueDate,
            settled = false,
            metadata = TransactionMetadata(
                recurringRuleId = rule.id.value,
                paidForDateTime = null,
                loanId = null,
                loanRecordId = null,
                purchaseDateTime = null,
                // Paid with the rule's card, it counts when the card charges it.
                creditCard = rule.creditCard,
            ),
            description = rule.description,
            toAccount = rule.toAccount,
            toValue = values.to,
        )

    private companion object {
        const val GeneratedInstancesLimit = 72
        const val GenerationPeriodSeconds = 94_608_000L // three years
    }
}
