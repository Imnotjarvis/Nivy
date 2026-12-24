package com.nivy.domain.usecase.planned

import com.nivy.base.model.incrementDate
import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.TimeProvider
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.data.model.PlannedPaymentRuleId
import com.nivy.data.repository.TransactionRepository
import com.nivy.wallet.domain.pure.transaction.startOfToday
import com.nivy.wallet.utils.nivyMaxTime
import com.nivy.wallet.utils.nivyMinTime
import kotlinx.coroutines.withContext
import java.time.Instant
import javax.inject.Inject

/**
 * When a planned payment is due, of its payments neither paid nor skipped yet: the [next] one, due
 * today or later, and the first one whose day has passed, [overdueSince]. Null without one.
 */
data class PlanDates(val next: Instant? = null, val overdueSince: Instant? = null) {
    /** The first payment still to pay: the one overdue, or else the next. */
    val first: Instant? get() = overdueSince ?: next
}

/** Reads when planned payments are due next from the payments planned for them. */
class PlannedPaymentDatesUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val timeProvider: TimeProvider,
    private val dispatchers: DispatchersProvider,
) {
    /** The dates of each of [plans]. */
    suspend fun dates(plans: List<PlannedPaymentRule>): Map<PlannedPaymentRuleId, PlanDates> =
        withContext(dispatchers.io) {
            val today = startOfToday(timeProvider)
            val due = transactionRepository.findAllDueToBetween(nivyMinTime(), nivyMaxTime())
                .filterNot { it.settled }
                .groupBy({ it.metadata.recurringRuleId }, { it.time })
            plans.associate { plan ->
                val (overdue, ahead) = due[plan.id.value].orEmpty().partition { it.isBefore(today) }
                plan.id to PlanDates(
                    next = ahead.minOrNull() ?: nextBySchedule(plan, from = today),
                    overdueSince = overdue.minOrNull(),
                )
            }
        }

    /**
     * The next date of a plan with no payment planned ahead. PlannedPaymentsGenerator plans up to 72
     * of them, within three years: a daily plan left unpaid for longer has only overdue ones, and one
     * whose only payment went with the account it was moved to, or was deleted from its page in an older
     * version, has none. That's its first date [from] a day on, after the last one planned, or its last
     * payment, paid or not; null once it has ended, or without one to follow.
     */
    private suspend fun nextBySchedule(plan: PlannedPaymentRule, from: Instant): Instant? {
        val interval = plan.interval ?: return null
        // Skipped ahead of time, the last one planned left no payment. A paid one keeps the date it
        // was planned for in its metadata.
        val last = plan.plannedUntil ?: transactionRepository.findAllByRecurringRuleId(plan.id.value)
            .maxOfOrNull { it.metadata.paidForDateTime ?: it.time }
            ?: return null
        val zone = timeProvider.getZoneId()
        val lastDay = plan.endDate?.atZone(zone)?.toLocalDate()
        return generateSequence(0L) { it + interval.n.value }
            .map { interval.type.incrementDate(plan.startDate, intervalN = it, zone = zone) }
            .first { it.isPlannedAfter(last) && !it.isBefore(from) }
            .takeUnless { lastDay != null && it.atZone(zone).toLocalDate().isAfter(lastDay) }
    }
}
