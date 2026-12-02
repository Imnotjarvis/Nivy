package com.nivy.simulator.usecase

import androidx.compose.runtime.Immutable
import com.nivy.base.model.TransactionType
import com.nivy.base.model.incrementDate
import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Income
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.data.model.Transfer
import com.nivy.data.model.getFromAccount
import com.nivy.data.model.getFromValue
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.PlannedPaymentRuleRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.exchange.BaseCurrencyRates
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.spending.paidBetween
import com.nivy.domain.usecase.spending.toFlow
import com.nivy.domain.usecase.wallet.WalletBalanceUseCase
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.pure.simulator.PastMonth
import com.nivy.wallet.domain.pure.simulator.PlannedMonth
import com.nivy.wallet.domain.pure.simulator.UsualMonth
import com.nivy.wallet.domain.pure.simulator.pastMonths
import com.nivy.wallet.domain.pure.simulator.restOfMonth
import com.nivy.wallet.domain.pure.simulator.usualMonths
import com.nivy.wallet.domain.pure.spending.chosen
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject

/**
 * What a simulation is laid on, in the base currency, of the accounts in the balance: the
 * [months] ahead from the [first] one, with the planned payments due in each and the [past]
 * months' median spending, five years of them; the savings [now], and the [start] they set off
 * from at the current month's end, with what the rest of the month likely brings. With an income
 * repeating among the planned payments, [incomeRepeats], the money in is only what's planned; else
 * the past's median month's too. [months] is null with fewer than three months of the past, the
 * month's rest then left out.
 */
@Immutable
data class MonthsAhead(
    val first: YearMonth,
    val months: List<UsualMonth>?,
    val past: List<PastMonth>,
    val now: Double,
    val start: Double,
    val incomeRepeats: Boolean,
)

/** Reads what the simulator lays a simulation on. */
class SimulatorUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository,
    private val plannedPaymentRuleRepository: PlannedPaymentRuleRepository,
    private val walletBalanceUseCase: WalletBalanceUseCase,
    private val exchangeUseCase: ExchangeUseCase,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
    private val dispatchers: DispatchersProvider,
) {
    /**
     * The months after the current one, as the last 12 complete months went, those that began
     * once the app was in use, the first paid transaction's month left out as it began before.
     */
    suspend fun monthsAhead(startDayOfMonth: Int, baseCurrency: AssetCode): MonthsAhead =
        withContext(dispatchers.io) {
            val rates = BaseCurrencyRates(exchangeUseCase, baseCurrency)
            val now = timeProvider.utcNow()
            val current = TimePeriod.currentMonth(startDayOfMonth, timeProvider)
            val year = current.year ?: timeProvider.localDateNow().year
            fun month(offset: Int): Pair<YearMonth, FromToTimeRange> {
                val period = requireNotNull(current.month).incrementMonthPeriod(offset.toLong(), year)
                val month = YearMonth.of(period.year ?: year, requireNotNull(period.month).monthValue)
                return month to period.toRange(startDayOfMonth, timeConverter, timeProvider)
            }

            val first = transactionRepository.findFirstPaidTime()?.localDate()
            val pastRanges = (PastMonthsCounted downTo 1).map { month(-it) }
                .filter { (_, range) -> first != null && !range.from().localDate().isBefore(first) }
            val (thisMonth, thisRange) = month(0)
            val ahead = (1..MonthsAheadCounted).map(::month)

            val accounts = accountRepository.findAll().filter { it.includeInBalance }.associateBy { it.id }
            // A loan's money is neither money in nor spending.
            val flows = transactionRepository
                .paidBetween(pastRanges.firstOrNull()?.second?.from() ?: thisRange.from(), now, accounts.keys)
                .filter { it.metadata.loanId == null && it.metadata.loanRecordId == null }
                .mapNotNull { it.toFlow(rates, timeConverter, categories = emptyMap()) }
            val past = pastMonths(flows, pastRanges.map { (month, range) -> month to range.days(timeConverter) })
            val planned = planned(listOf(thisMonth to thisRange) + ahead, accounts, rates)

            val savings = walletBalanceUseCase.balance(baseCurrency.code).toDouble()
            val repeats = planned.incomeRepeats
            val rest = usualMonths(past, listOf(thisMonth), planned.months, repeats)?.single()?.let { expected ->
                val days = thisRange.days(timeConverter).toSet()
                val soFar = flows.filter { it.day in days }
                restOfMonth(
                    expected = expected,
                    incomeSoFar = soFar.filter { it.income }.sumOf { it.amount },
                    everydaySoFar = soFar.chosen().sumOf { it.amount },
                )
            }
            MonthsAhead(
                first = ahead.first().first,
                months = usualMonths(past, ahead.map { it.first }, planned.months, repeats),
                past = past,
                now = savings,
                start = savings + (rest ?: 0.0),
                incomeRepeats = repeats,
            )
        }

    /**
     * What planned payments have due in each of the [months], the current one first: the unpaid
     * ones planned so far, overdue ones of the current month too, and past the last one each
     * recurring rule has planned, the ones it would plan next; and whether an income repeats among
     * them, one a recurring rule plans. Transfers stay within the wallet.
     */
    private suspend fun planned(
        months: List<Pair<YearMonth, FromToTimeRange>>,
        accounts: Map<AccountId, Account>,
        rates: BaseCurrencyRates,
    ): Planned {
        val end = months.last().second.to()
        val rules = plannedPaymentRuleRepository.findAllByOneTime(oneTime = false)
            .filter { it.type != TransactionType.TRANSFER }
        val recurring = rules.map { it.id.value }.toSet()
        val due = transactionRepository.findAllDueToBetween(months.first().second.from(), end)
            .filter { !it.settled && it !is Transfer && it.getFromAccount() in accounts }
            .map {
                Due(
                    time = it.time,
                    income = it is Income,
                    amount = rates.inBase(it.getFromValue()),
                    repeats = it.metadata.recurringRuleId in recurring,
                )
            }
        val zone = timeProvider.getZoneId()
        val next = rules.flatMap { rule ->
            val account = accounts[rule.account] ?: return@flatMap emptyList()
            // None planned at all: every one so far was skipped, and there's nothing to follow.
            val latest = transactionRepository.findAllByRecurringRuleId(rule.id.value)
                .maxOfOrNull { it.metadata.paidForDateTime ?: it.time } ?: return@flatMap emptyList()
            val amount = rates.inBase(rule.amount.value, account.asset)
            occurrences(rule, after = latest, until = end, zone = zone)
                .map { Due(it, income = rule.type == TransactionType.INCOME, amount = amount, repeats = true) }
        }
        val inMonths = (due + next)
            .mapNotNull { payment -> months.firstOrNull { it.second.includes(payment.time) }?.first?.to(payment) }
        return Planned(
            months = inMonths.groupBy({ it.first }, { it.second }).mapValues { (_, inMonth) ->
                PlannedMonth(
                    income = inMonth.filter { it.income }.sumOf { it.amount },
                    expenses = inMonth.filterNot { it.income }.sumOf { it.amount },
                )
            },
            incomeRepeats = inMonths.any { (_, payment) -> payment.income && payment.repeats },
        )
    }

    private fun Instant.localDate(): LocalDate = with(timeConverter) { toLocalDate() }

    // A planned payment: when it's due, what it brings in or pays, and whether a recurring rule plans it.
    private class Due(val time: Instant, val income: Boolean, val amount: Double, val repeats: Boolean)

    // What planned payments have due in each month, and whether an income repeats among them.
    private class Planned(val months: Map<YearMonth, PlannedMonth>, val incomeRepeats: Boolean)

    private companion object {
        const val PastMonthsCounted = 12

        // Five years: the longest the simulator looks ahead.
        const val MonthsAheadCounted = 60
    }
}

/**
 * The days a recurring [rule] falls on after [after], up to [until] and its own end, as the
 * planned payments generator counts them: each from the start date, so a monthly rule from 31
 * January falls on 28 February and then 31 March.
 */
internal fun occurrences(rule: PlannedPaymentRule, after: Instant, until: Instant, zone: ZoneId): List<Instant> {
    val interval = rule.interval ?: return emptyList()
    val lastDay = rule.endDate?.atZone(zone)?.toLocalDate()
    return generateSequence(0L) { it + 1 }
        .map { step -> interval.type.incrementDate(rule.startDate, intervalN = step * interval.n.value, zone = zone) }
        .takeWhile { !it.isAfter(until) && (lastDay == null || !it.atZone(zone).toLocalDate().isAfter(lastDay)) }
        .filter { it.isAfter(after) }
        .toList()
}
