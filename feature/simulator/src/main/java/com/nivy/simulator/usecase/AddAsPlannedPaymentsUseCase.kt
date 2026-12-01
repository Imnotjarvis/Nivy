package com.nivy.simulator.usecase

import com.nivy.base.model.IntervalType
import com.nivy.base.model.TransactionType
import com.nivy.base.resource.ResourceProvider
import com.nivy.base.time.TimeConverter
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.model.AccountId
import com.nivy.data.model.PlannedPaymentInterval
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.data.model.PlannedPaymentRuleId
import com.nivy.data.model.SimulationItem
import com.nivy.data.model.SimulationItemKind
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.model.primitive.PositiveInt
import com.nivy.data.repository.PlannedPaymentRuleRepository
import com.nivy.data.repository.SimulationRepository
import com.nivy.domain.usecase.planned.PlannedPaymentsGenerator
import com.nivy.simulator.financing
import com.nivy.ui.R
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.util.UUID
import javax.inject.Inject
import kotlin.math.roundToLong

/**
 * A simulation going ahead: its items switched on become planned payments, and switch off, so the
 * months don't count them twice. One database transaction: cut short, none of it stays.
 */
class AddAsPlannedPaymentsUseCase @Inject constructor(
    private val plannedPaymentRuleRepository: PlannedPaymentRuleRepository,
    private val plannedPaymentsGenerator: PlannedPaymentsGenerator,
    private val simulationRepository: SimulationRepository,
    private val databaseTransaction: DatabaseTransaction,
    private val resourceProvider: ResourceProvider,
    private val timeConverter: TimeConverter,
) {
    /**
     * The planned payments [items] become in [account], whose currency one of the simulation's is
     * [factor] of, as [plannedPayments] has them.
     */
    fun plan(
        items: List<SimulationItem>,
        account: AccountId,
        factor: Double,
        startDayOfMonth: Int,
    ): List<PlannedPaymentRule> = plannedPayments(
            items = items.filter { it.on },
            account = account,
            factor = factor,
            startDayOfMonth = startDayOfMonth,
            titles = PlanTitles(
                downPayment = { resourceProvider.getString(R.string.simulator_plan_down_payment, it) },
                startCosts = { resourceProvider.getString(R.string.simulator_plan_start_costs, it) },
                finalPayment = { resourceProvider.getString(R.string.simulator_plan_final_payment, it) },
            ),
            at = { day -> with(timeConverter) { day.atTime(Noon).toUTC() } },
        )

    /** Saves [rules], plans their payments, and switches off the [items] they came from. */
    suspend fun add(rules: List<PlannedPaymentRule>, items: List<SimulationItem>) {
        databaseTransaction.run {
            rules.forEach { rule ->
                plannedPaymentRuleRepository.save(rule)
                plannedPaymentsGenerator.generate(rule, previous = null)
            }
            items.filter { it.on }.forEach { simulationRepository.saveItem(it.copy(on = false)) }
        }
    }

    private companion object {
        // Midday: the day stays the same in any time zone the phone moves to.
        val Noon: LocalTime = LocalTime.NOON
    }
}

/** The titles of a financing's payments apart from its monthly ones, from the item's title. */
class PlanTitles(
    val downPayment: (String) -> String,
    val startCosts: (String) -> String,
    val finalPayment: (String) -> String,
)

/**
 * The planned payment rules [items] become in [account], amounts multiplied by [factor] into its
 * currency and rounded to the cent: a one-off once, a repeating amount every so many months up to
 * its end, and a financing as its down payment with the costs at the start, then its monthly
 * payments with their cost, then its final payment. Each falls on its month's first day as the
 * months' start day has them, [at] the time of day it's given.
 */
internal fun plannedPayments(
    items: List<SimulationItem>,
    account: AccountId,
    factor: Double,
    startDayOfMonth: Int,
    titles: PlanTitles,
    at: (LocalDate) -> Instant,
): List<PlannedPaymentRule> {
    fun day(month: YearMonth): Instant = at(month.atDay(minOf(startDayOfMonth, month.lengthOfMonth())))
    fun rule(
        title: String,
        income: Boolean,
        amount: Double,
        start: YearMonth,
        interval: PlannedPaymentInterval? = null,
        end: YearMonth? = null,
    ): PlannedPaymentRule? = PositiveDouble.from(cents(amount)).getOrNull()?.let { positive ->
        PlannedPaymentRule(
            id = PlannedPaymentRuleId(UUID.randomUUID()),
            type = if (income) TransactionType.INCOME else TransactionType.EXPENSE,
            account = account,
            toAccount = null,
            amount = positive,
            category = null,
            title = NotBlankTrimmedString.from(title).getOrNull(),
            description = null,
            startDate = day(start),
            interval = interval,
            endDate = end?.let(::day),
            creditCard = null,
        )
    }

    return items.flatMap { item ->
        val title = item.title.value
        when (val kind = item.kind) {
            is SimulationItemKind.Once ->
                listOfNotNull(rule(title, kind.income, kind.amount.value * factor, kind.month))
            is SimulationItemKind.Repeating -> listOfNotNull(
                rule(
                    title = title,
                    income = kind.income,
                    amount = kind.amount.value * factor,
                    start = kind.from,
                    interval = interval(kind.months.value),
                    end = kind.until,
                )
            )
            is SimulationItemKind.Financing -> {
                val loan = financing(kind, factor)
                val payments = kind.payments.value.toLong()
                listOfNotNull(
                    (loan.downPayment + loan.startCosts).takeIf { it > 0 }?.let { atStart ->
                        rule(
                            title = if (loan.downPayment > 0) titles.downPayment(title) else titles.startCosts(title),
                            income = false,
                            amount = atStart,
                            start = kind.start,
                        )
                    },
                    rule(
                        title = title,
                        income = false,
                        amount = loan.monthly,
                        start = kind.start.plusMonths(1),
                        interval = interval(1),
                        end = kind.start.plusMonths(payments),
                    ),
                    loan.finalPayment.takeIf { it > 0 }?.let { last ->
                        rule(
                            title = titles.finalPayment(title),
                            income = false,
                            amount = last,
                            start = kind.start.plusMonths(payments + 1),
                        )
                    },
                )
            }
        }
    }
}

// Every [months] months: a year as one.
private fun interval(months: Int): PlannedPaymentInterval = if (months == MonthsPerYear) {
    PlannedPaymentInterval(PositiveInt.unsafe(1), IntervalType.YEAR)
} else {
    PlannedPaymentInterval(PositiveInt.unsafe(months), IntervalType.MONTH)
}

private fun cents(amount: Double): Double = (amount * Hundred).roundToLong() / Hundred

private const val MonthsPerYear = 12
private const val Hundred = 100.0
