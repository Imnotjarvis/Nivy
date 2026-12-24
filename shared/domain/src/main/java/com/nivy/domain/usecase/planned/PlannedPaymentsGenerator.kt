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
import java.time.Duration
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
     * up to [GeneratedInstancesLimit] within three years, or the next one alone when it's further
     * away, and up to its end date. The occurrences already handled stay as they are: the paid ones,
     * and the skipped ones (a skip deletes its transaction).
     *
     * On the dates of [previous], the rule as it was, an occurrence gone from up to the last one
     * planned was handled, and an unpaid one moved to another day stays there. On new dates, or for a
     * new rule, those up to the last paid one count as handled, until the first unpaid one. An unpaid
     * occurrence due at the same time as before is the same one, with its id: an automatic payment
     * taken back isn't added again. It keeps its tags and, left out of the statistics, stays left out;
     * so does a one-time rule's, whatever its new date.
     * @return the rule with the last date it has planned, as the database keeps it unless it has ended
     */
    suspend fun generate(rule: PlannedPaymentRule, previous: PlannedPaymentRule?): PlannedPaymentRule {
        val values = values(rule)
        val existing = transactionRepository.findAllByRecurringRuleId(recurringRuleId = rule.id.value)
        val replaced = existing.filterNot { it.settled }
        val sameDates = previous?.takeIf { it.startDate == rule.startDate && it.interval == rule.interval }
        val moved = sameDates?.let { moved(replaced, rule, previous = it) }.orEmpty()
        val onDates = replaced - moved.toSet()
        val planned = values?.let { unpaidOccurrences(rule, sameDates, existing, onDates, it) } ?: Occurrences()
        val unpaid = planned.payments.replacing(onDates, oneTime = rule.interval == null) +
            values?.let { moved.map { payment -> plannedTransaction(rule, it, payment.time).inPlaceOf(payment) } }
                .orEmpty()
        val takenAway = onDates.map { it.time }.filter { it.isAfterEndOf(rule) }.minOrNull()
        val plannedBefore = sameDates?.plannedUntil?.let { rule.plannedBefore(takenAway, until = it) }
        val kept = rule.copy(plannedUntil = listOfNotNull(plannedBefore, planned.until).maxOrNull())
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
            if (values != null) saveOrEnd(kept, left = unpaid.size)
        }
        return kept
    }

    // The [unpaid] payments of [rule] moved off the dates it has planned, or onto another one's. An end
    // brought forward since the [previous] rule takes those after it away, as it does the others.
    private fun moved(
        unpaid: List<Transaction>,
        rule: PlannedPaymentRule,
        previous: PlannedPaymentRule,
    ): List<Transaction> {
        val interval = rule.interval ?: return emptyList()
        val last = previous.plannedUntil ?: unpaid.maxOfOrNull { it.time } ?: return emptyList()
        val dates = dates(rule, interval)
            .takeWhile { !it.isPlannedAfter(last) && !it.isAfterEndOf(previous) }.toHashSet()
        val endsEarlier = previous.endDate?.isAfterEndOf(rule) ?: (rule.endDate != null)
        return unpaid
            .filterNot { dates.remove(it.time) }
            .filterNot { endsEarlier && it.time.isAfterEndOf(rule) }
    }

    // The last date planned that stays so, of those [until] the last one: an end brought forward forgets
    // them from the first payment [takenAway] on.
    private fun PlannedPaymentRule.plannedBefore(takenAway: Instant?, until: Instant): Instant? {
        val repeats = interval
        return if (takenAway == null || repeats == null) {
            until
        } else {
            dates(this, repeats)
                .takeWhile { takenAway.isPlannedAfter(it) && !it.isPlannedAfter(until) }.lastOrNull()
        }
    }

    // The unpaid occurrences [generate] plans for [rule], given its [existing] transactions, the unpaid
    // ones among them [onDates], and the rule as it was when it had the [sameDates].
    private fun unpaidOccurrences(
        rule: PlannedPaymentRule,
        sameDates: PlannedPaymentRule?,
        existing: List<Transaction>,
        onDates: List<Transaction>,
        values: Values,
    ): Occurrences {
        val interval = rule.interval
        val paidDates = existing.filter { it.settled }.mapTo(HashSet()) { it.dueDate() }
        val unpaidDates = onDates.mapTo(HashSet()) { it.time }
        return if (interval == null) {
            // Moved to another day, it stays there until the rule's own changes.
            val date = unpaidDates.firstOrNull().takeIf { sameDates != null } ?: rule.startDate
            Occurrences(listOfNotNull(plannedTransaction(rule, values, date).takeIf { paidDates.isEmpty() }))
        } else if (sameDates != null) {
            val last = sameDates.plannedUntil ?: existing.maxOfOrNull { it.dueDate() }
            // Those moved count to the limits, and neither drops any there is.
            val moved = existing.count { !it.settled } - onDates.size
            val limit = maxOf(GeneratedInstancesLimit - moved, onDates.size)
            val atLeast = maxOf(1 - moved, onDates.size)
            occurrences(rule, interval, values, limit, atLeast) { date ->
                date in unpaidDates || (last == null || date.isPlannedAfter(last)) && date !in paidDates
            }
        } else {
            val lastPaid = paidDates.maxOrNull()
            val firstUnpaid = unpaidDates.minOrNull()
            occurrences(rule, interval, values, limit = GeneratedInstancesLimit, atLeast = 1) { date ->
                val afterHandled = lastPaid == null || date > lastPaid
                val stillUnpaid = firstUnpaid != null && date >= firstUnpaid
                date !in paidDates && (afterHandled || stillUnpaid)
            }
        }
    }

    // The planned occurrences, each with the one of [unpaid] it replaces: the one due at the same time,
    // or the only one of a [oneTime] rule.
    private fun List<Transaction>.replacing(
        unpaid: List<Transaction>,
        oneTime: Boolean,
    ): List<Pair<Transaction, Transaction?>> {
        val byTime = unpaid.associateBy { it.time }
        return map { planned -> planned.inPlaceOf(byTime[planned.time] ?: unpaid.firstOrNull().takeIf { oneTime }) }
    }

    // This planned payment, with the one [before] it, whose id it takes when it's due at the same time.
    // Left out of the statistics as that one was.
    private fun Transaction.inPlaceOf(before: Transaction?): Pair<Transaction, Transaction?> {
        val id = before?.takeIf { it.time == time }?.id ?: id
        return copy(id = id, metadata = metadata.copy(leftOut = before?.metadata?.leftOut == true)) to before
    }

    /**
     * Adds occurrences after the last one planned, so that up to [GeneratedInstancesLimit] stay
     * unpaid, up to its end date. Nothing is deleted or re-created, so it is safe after paying,
     * skipping or deleting: an occurrence planned once doesn't come back, though one skipped, deleted
     * or moved to another day leaves no trace of itself. The rule remembers the last one
     * ([PlannedPaymentRule.plannedUntil]); one from before it did takes the latest of its payments, and
     * those [handledUpTo]. A rule left with nothing to pay, all of it paid, skipped or deleted up to its
     * end, has ended.
     * @return the occurrences it added
     */
    suspend fun topUp(rule: PlannedPaymentRule, handledUpTo: Instant): List<Transaction> {
        val interval = rule.interval ?: return emptyList()
        val existing = transactionRepository.findAllByRecurringRuleId(recurringRuleId = rule.id.value)
        val values = values(rule) ?: return emptyList()
        val unpaid = existing.count { !it.settled }
        val last = rule.plannedUntil
            ?: maxOf(handledUpTo, existing.maxOfOrNull { it.dueDate() } ?: handledUpTo)
        val limit = GeneratedInstancesLimit - unpaid
        val added = occurrences(rule, interval, values, limit, atLeast = 1 - unpaid) { it.isPlannedAfter(last) }
        // One database transaction: a top-up cut short adds none and removes nothing.
        databaseTransaction.run {
            transactionRepository.saveMany(added.payments)
            val kept = rule.copy(plannedUntil = maxOf(last, added.until ?: last))
            saveOrEnd(kept, left = unpaid + added.payments.size)
        }
        return added.payments
    }

    // A rule with an end date and nothing [left] to pay has ended, and goes, as its next payment is
    // planned however far away; one without an end date never does.
    private suspend fun saveOrEnd(rule: PlannedPaymentRule, left: Int) {
        if (left == 0 && rule.endDate != null) {
            plannedPaymentRuleRepository.deleteById(rule.id)
        } else {
            plannedPaymentRuleRepository.save(rule)
        }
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

    /** The [payments] planned, and the last of the rule's dates they were planned [until]. */
    private data class Occurrences(val payments: List<Transaction> = emptyList(), val until: Instant? = null)

    /**
     * The rule's occurrences that [include] accepts, up to [limit] of them, three years from now
     * (or from its start, if that is later), and the day of its end date. It goes on past those three
     * years until there are [atLeast] as many: a passport every ten years has its next one planned.
     */
    private fun occurrences(
        rule: PlannedPaymentRule,
        interval: PlannedPaymentInterval,
        values: Values,
        limit: Int,
        atLeast: Int,
        include: (Instant) -> Boolean,
    ): Occurrences {
        val end = maxOf(rule.startDate, timeProvider.utcNow()).plusSeconds(GenerationPeriodSeconds)
        val planned = mutableListOf<Transaction>()
        var until: Instant? = null
        for (date in dates(rule, interval)) {
            val enough = if (date.isBefore(end)) limit else minOf(limit, atLeast)
            if (planned.size >= enough || date.isAfterEndOf(rule)) break
            until = date
            if (include(date)) planned += plannedTransaction(rule, values, dueDate = date)
        }
        return Occurrences(planned, until)
    }

    // Each date counts from the start date, so a monthly rule from 31 January falls on 28 February and
    // then 31 March.
    private fun dates(rule: PlannedPaymentRule, interval: PlannedPaymentInterval): Sequence<Instant> {
        val zone = timeProvider.getZoneId()
        return generateSequence(0L) { it + interval.n.value }
            .map { interval.type.incrementDate(rule.startDate, intervalN = it, zone = zone) }
    }

    private fun Instant.isAfterEndOf(rule: PlannedPaymentRule): Boolean {
        val zone = timeProvider.getZoneId()
        val lastDay = rule.endDate?.atZone(zone)?.toLocalDate() ?: return false
        return atZone(zone).toLocalDate().isAfter(lastDay)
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

/**
 * Whether this date of a plan comes after the [last] one it has planned. Counted in a time zone that
 * changes its clocks on other days, the same date is an hour or two away; two dates are a day apart.
 */
fun Instant.isPlannedAfter(last: Instant): Boolean = isAfter(last.plus(HalfADay))

private val HalfADay = Duration.ofHours(12)
