package com.nivy.domain.usecase.planned

import com.nivy.base.model.TransactionType
import com.nivy.base.model.incrementDate
import com.nivy.base.time.TimeProvider
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.model.PlannedPaymentInterval
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.TagAssociation
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.Transfer
import com.nivy.data.model.copy
import com.nivy.data.model.getFromAccount
import com.nivy.data.model.getFromValue
import com.nivy.data.model.getToAccount
import com.nivy.data.model.getTransactionType
import com.nivy.data.model.primitive.AssociationId
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.PlannedPaymentRuleRepository
import com.nivy.data.repository.TagRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.transaction.newTransaction
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

/**
 * Creates the planned (unpaid) transactions of a planned payment rule, and removes a rule that has
 * ended: one with an end date, or a one-time one, with nothing left to pay.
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
     * new rule, those up to the day of the last paid one count as handled, until the first unpaid one's. A
     * one-time rule's is on its day, unless that day's is paid.
     *
     * An unpaid occurrence due at the same time as before is the same one, with its id: an automatic
     * payment taken back isn't added again. It keeps its tags and, left out of the statistics, stays
     * left out, and what was changed on it by hand stays too, whatever changes in the rule; so does a
     * one-time rule's, whatever its new date.
     * @return the rule with the last date it has planned, as the database keeps it unless it has ended
     */
    suspend fun generate(rule: PlannedPaymentRule, previous: PlannedPaymentRule?): PlannedPaymentRule {
        val values = values(rule)
        val existing = transactionRepository.findAllByRecurringRuleId(recurringRuleId = rule.id.value)
        val replaced = existing.filterNot { it.settled }
        val sameDates = previous?.takeIf { it.startDate == rule.startDate && it.interval == rule.interval }
        val moved = sameDates?.let { moved(replaced, rule, previous = it) }.orEmpty()
        val onDates = replaced - moved.toSet()
        val planned = values?.let { unpaidOccurrences(rule, previous, sameDates, existing, onDates, it) }
            ?: Occurrences()
        val stillOneTime = rule.interval == null && previous?.interval == null
        val asPlanned = planned.payments.replacing(onDates, oneTime = stillOneTime) +
            values?.let { moved.map { payment -> plannedTransaction(rule, it, payment.time) to payment } }.orEmpty()
        val unpaid = asPlanned.map { (payment, before) -> payment.inPlaceOf(before, rule, previous) to before }
        val takenAway = sameDates?.let { firstTakenAway(existing, rule, previous = it) }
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
        val endsEarlier = rule.endsEarlierThan(previous)
        return unpaid
            .filterNot { dates.remove(it.time) }
            .filterNot { endsEarlier && it.time.isAfterEndOf(rule) }
    }

    // The first of [rule]'s dates whose payment, one of the [existing], an end brought forward since the
    // [previous] rule takes away. One moved to another day doesn't say which date it was for: the soonest
    // first, each is taken for the nearest with no payment, but leaves one after it to each of the rest. A
    // date up to the end stays planned.
    private fun firstTakenAway(
        existing: List<Transaction>,
        rule: PlannedPaymentRule,
        previous: PlannedPaymentRule,
    ): Instant? {
        val interval = rule.interval
        val last = previous.plannedUntil
        if (interval == null || last == null || !rule.endsEarlierThan(previous)) return null

        val (paid, unpaid) = existing.sortedBy { it.time }.partition { it.settled }
        val paidDays = paid.mapTo(HashSet()) { it.dueDate().localDate() }
        val free = dates(rule, interval).takeWhile { !it.isPlannedAfter(last) }
            .filterNot { it.localDate() in paidDays }.toMutableList()
        val (onDates, moved) = unpaid.partition { free.remove(it.time) }
        val dates = onDates.map { it to it.time } + moved.mapIndexedNotNull { i, payment ->
            free.dropLast(moved.lastIndex - i).minByOrNull { Duration.between(it, payment.time).abs() }
                ?.also { taken -> free.removeAll { it <= taken } }
                ?.let { payment to it }
        }
        return dates
            .filter { (payment, date) -> payment.time.isAfterEndOf(rule) && date.isAfterEndOf(rule) }
            .minOfOrNull { (_, date) -> date }
    }

    private fun PlannedPaymentRule.endsEarlierThan(previous: PlannedPaymentRule): Boolean =
        previous.endDate?.isAfterEndOf(this) ?: (endDate != null)

    // The last date planned that stays so, of those [until] the last one: an end brought forward forgets
    // them from the first one [takenAway] on.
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
    // ones among them [onDates], and the rule as it was, [previous], when it had the [sameDates] too.
    private fun unpaidOccurrences(
        rule: PlannedPaymentRule,
        previous: PlannedPaymentRule?,
        sameDates: PlannedPaymentRule?,
        existing: List<Transaction>,
        onDates: List<Transaction>,
        values: Values,
    ): Occurrences {
        val interval = rule.interval
        // By day: a start picked again is at noon, whatever its time was.
        val paidDays = existing.filter { it.settled }.mapTo(HashSet()) { it.dueDate().localDate() }
        val unpaidDates = onDates.mapTo(HashSet()) { it.time }
        return if (interval == null) {
            // Moved to another day, it stays there until the rule's own changes.
            val date = unpaidDates.firstOrNull().takeIf { sameDates != null }
                ?: rule.startDate.takeUnless { rule.isPaid(previous, paidDays, unpaidDates) }
            // With nothing left to pay it ends, and remembers its day for the next save in its editor, still open.
            Occurrences(
                payments = listOfNotNull(date?.let { plannedTransaction(rule, values, it) }),
                until = rule.startDate.takeIf { date == null },
            )
        } else if (sameDates != null) {
            val last = sameDates.plannedUntil ?: existing.maxOfOrNull { it.dueDate() }
            // Those moved count to the limits, and neither drops any there is.
            val moved = existing.count { !it.settled } - onDates.size
            val limit = maxOf(GeneratedInstancesLimit - moved, onDates.size)
            val atLeast = maxOf(1 - moved, onDates.size)
            occurrences(rule, interval, values, limit, atLeast) { date ->
                date in unpaidDates || (last == null || date.isPlannedAfter(last)) && date.localDate() !in paidDays
            }
        } else {
            val lastPaid = paidDays.maxOrNull()
            val firstUnpaid = unpaidDates.minOrNull()?.localDate()
            occurrences(rule, interval, values, limit = GeneratedInstancesLimit, atLeast = 1) { date ->
                val day = date.localDate()
                val afterHandled = lastPaid == null || day > lastPaid
                val stillUnpaid = firstUnpaid != null && day >= firstUnpaid
                day !in paidDays && (afterHandled || stillUnpaid)
            }
        }
    }

    // Whether the one payment of this one-time rule is made: its day's is, or, on the first day of the
    // [previous] rule, which had planned that one, it's gone, and others are paid.
    private fun PlannedPaymentRule.isPaid(
        previous: PlannedPaymentRule?,
        paidDays: Set<LocalDate>,
        unpaidDates: Set<Instant>,
    ): Boolean {
        val hadPlanned = previous?.interval != null || previous?.plannedUntil != null
        val firstGone = hadPlanned && previous.startDate == startDate && startDate !in unpaidDates
        return startDate.localDate() in paidDays || firstGone && paidDays.isNotEmpty()
    }

    // The planned occurrences, each with the one of [unpaid] it replaces: the one due at the same time,
    // or the only one of a rule that was a [oneTime] one already.
    private fun List<Transaction>.replacing(
        unpaid: List<Transaction>,
        oneTime: Boolean,
    ): List<Pair<Transaction, Transaction?>> {
        val byTime = unpaid.associateBy { it.time }
        return map { planned -> planned to (byTime[planned.time] ?: unpaid.firstOrNull().takeIf { oneTime }) }
    }

    // This payment, as [rule] plans it, in place of the one [before] it: with its id when it's due at the
    // same time, left out of the statistics as it was, and with what was changed on it by hand.
    private suspend fun Transaction.inPlaceOf(
        before: Transaction?,
        rule: PlannedPaymentRule,
        previous: PlannedPaymentRule?,
    ): Transaction {
        val changed = if (before == null || previous == null) rule else rule.asChangedOn(before, previous)
        val planned = changed.takeIf { it != rule }
            ?.let { own -> values(own)?.let { plannedTransaction(own, it, dueDate = time) } }
            ?: this
        return planned.bringing(before).copy(
            id = before?.takeIf { it.time == time }?.id ?: id,
            metadata = planned.metadata.copy(leftOut = before?.metadata?.leftOut == true),
        )
    }

    // This rule as its unpaid [payment] has it: what was changed on that one by hand, so that it isn't what
    // the [previous] rule gave it, stays, and the rest is this rule's. An account and its card are one
    // choice. A transfer that would go to the account it leaves has this rule's type and accounts.
    private suspend fun PlannedPaymentRule.asChangedOn(
        payment: Transaction,
        previous: PlannedPaymentRule,
    ): PlannedPaymentRule {
        fun <T> kept(own: T, given: T, now: T): T = if (own == given) now else own

        val changed = copy(
            // On an account in another currency, the same number is another amount.
            amount = if (payment.getFromValue() == leaving(previous)) amount else payment.getFromValue().amount,
            category = kept(payment.category, previous.category, now = category),
            title = kept(payment.title, previous.title, now = title),
            description = kept(payment.description, previous.description, now = description),
        )
        val keptType = kept(payment.getTransactionType(), previous.type, now = type)
        val (from, card) = kept(
            payment.getFromAccount() to payment.metadata.creditCard,
            previous.account to previous.creditCard,
            now = account to creditCard,
        )
        val to = kept(payment.getToAccount(), previous.toAccount, now = toAccount)
            .takeIf { keptType == TransactionType.TRANSFER }
        return if (from == to) {
            changed
        } else {
            changed.copy(
                type = keptType,
                account = from,
                toAccount = to,
                creditCard = card.takeUnless { keptType == TransactionType.INCOME },
            )
        }
    }

    // A transfer in place of the one [before] brings what that did, at the rate of the day it was planned or
    // one typed since, until what leaves or where it goes changes.
    private fun Transaction.bringing(before: Transaction?): Transaction {
        val same = before is Transfer && before.fromValue == getFromValue() && before.toAccount == getToAccount()
        return if (this is Transfer && same) copy(toValue = before.toValue) else this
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

    // A rule with an end date, or a one-time one, with nothing [left] to pay has ended, and goes, as its next
    // payment is planned however far away; one that repeats without an end date never does.
    private suspend fun saveOrEnd(rule: PlannedPaymentRule, left: Int) {
        if (left == 0 && (rule.endDate != null || rule.interval == null)) {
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
        val from = leaving(rule)
        val toAccount = rule.toAccount
        return when {
            from == null -> null
            toAccount == null -> Values(from, to = null)
            else -> accountRepository.findById(toAccount)?.asset?.let { toAsset ->
                // Without a rate between them, the same amount: it's paid only once there's one.
                val to = exchangeUseCase.convert(from, to = toAsset).getOrNull() ?: PositiveValue(rule.amount, toAsset)
                Values(from, to)
            }
        }
    }

    // The [rule]'s amount in its account's currency; null without the account.
    private suspend fun leaving(rule: PlannedPaymentRule): PositiveValue? =
        accountRepository.findById(rule.account)?.asset?.let { PositiveValue(rule.amount, it) }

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
        val lastDay = rule.endDate?.localDate() ?: return false
        return localDate().isAfter(lastDay)
    }

    private fun Instant.localDate(): LocalDate = atZone(timeProvider.getZoneId()).toLocalDate()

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
