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
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.Transfer
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.PlannedPaymentRuleRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.exchange.BaseCurrencyRates
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.planned.CountedDueUseCase
import com.nivy.domain.usecase.planned.DueMove
import com.nivy.domain.usecase.planned.isPlannedAfter
import com.nivy.domain.usecase.planned.monthlyAmount
import com.nivy.domain.usecase.spending.balanceMoves
import com.nivy.domain.usecase.spending.paidBetween
import com.nivy.domain.usecase.spending.toFlow
import com.nivy.domain.usecase.transaction.newTransaction
import com.nivy.domain.usecase.wallet.WalletBalanceUseCase
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.pure.simulator.KnownMonth
import com.nivy.wallet.domain.pure.simulator.PastMonth
import com.nivy.wallet.domain.pure.simulator.PlannedMonth
import com.nivy.wallet.domain.pure.simulator.RepeatingIncome
import com.nivy.wallet.domain.pure.simulator.UsualMonth
import com.nivy.wallet.domain.pure.simulator.knownMonths
import com.nivy.wallet.domain.pure.simulator.pastMonths
import com.nivy.wallet.domain.pure.simulator.pastRests
import com.nivy.wallet.domain.pure.simulator.restOfMonth
import com.nivy.wallet.domain.pure.simulator.restsAfter
import com.nivy.wallet.domain.pure.simulator.usualMonths
import com.nivy.wallet.domain.pure.spending.Flow
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.UUID
import javax.inject.Inject

/**
 * What a simulation is laid on, in the base currency, of the accounts in the balance: the
 * [months] ahead from the [first] one, with the planned payments of each and the [past]
 * months' median spending, five years of them; the savings [now], and the [start] they set off
 * from at the current month's end, with what the rest of the month likely brings. What's paid but
 * dated after now, as a card's purchases are until it charges them, counts once, in the month it's
 * dated in; [datedAhead] when there's any the months count. With an income repeating among the
 * planned payments, [incomeRepeats], the money in is only what's planned or paid already once it comes
 * close to the usual pay, the past's median month's, which counts too until then ([usualMonths]).
 * [months] is null with fewer than three months of the past, the month's rest then left out.
 */
@Immutable
data class MonthsAhead(
    val first: YearMonth,
    val months: List<UsualMonth>?,
    val past: List<PastMonth>,
    val now: Double,
    val start: Double,
    val incomeRepeats: Boolean,
    val datedAhead: Boolean = false,
) {
    /** Whether the usual pay comes in too, in some of the months, beside what's planned. */
    val usualPay: Boolean get() = months.orEmpty().any { it.usualIncome > 0 }
}

/** Reads what the simulator lays a simulation on. */
class SimulatorUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository,
    private val plannedPaymentRuleRepository: PlannedPaymentRuleRepository,
    private val countedDueUseCase: CountedDueUseCase,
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

            val everyAccount = accountRepository.findAll()
            val accounts = everyAccount.filter { it.includeInBalance }.associateBy { it.id }
            val months = listOf(thisMonth to thisRange) + ahead
            val planned = planned(months, everyAccount, rates)
            val since = pastRanges.firstOrNull()?.second?.from() ?: thisRange.from()
            val paid = transactionRepository.paidBetween(since, now, accounts.keys)
            val incomeRules = incomeRules(planned.incomeRules, paid)
            val known = paidAhead(months, now, accounts, rates, incomeRules)
            val (flows, charged, repeating) = asFlows(paid, rates, incomeRules)
            val pastDays = pastRanges.map { (month, range) -> month to range.days(timeConverter) }
            val past = pastMonths(flows, pastDays, charged, repeating)

            val savings = walletBalanceUseCase.balance(baseCurrency.code).toDouble()
            val incomes = planned.repeating
            val rest = usualMonths(past, listOf(thisMonth), planned.months, incomes)?.single()?.let { expected ->
                val days = thisRange.days(timeConverter)
                val soFar = pastMonths(flows, listOf(thisMonth to days), charged, repeating).single()
                restOfMonth(
                    expected = expected,
                    incomeSoFar = soFar.income - soFar.repeating,
                    everydaySoFar = soFar.everyday,
                    cardSoFar = soFar.card,
                    known = known[thisMonth] ?: KnownMonth.None,
                    // Today's own spending counts as made.
                    rests = restsAfter(pastRests(flows, pastDays, charged), days.indexOf(now.localDate())),
                )
            }
            MonthsAhead(
                first = ahead.first().first,
                months = usualMonths(past, ahead.map { it.first }, planned.months, incomes, known),
                past = past,
                now = savings,
                // What's paid but dated later this month isn't in the balance yet.
                start = savings + (known[thisMonth]?.cash ?: 0.0) + (rest ?: 0.0),
                incomeRepeats = incomes.isNotEmpty(),
                // Anything paid but dated ahead that the months count.
                datedAhead = known.values.any { it.cash != 0.0 || it.income > 0 || it.everyday > 0 },
            )
        }

    // The recurring rules whose income isn't the usual pay: those [planned] to bring more and, with any of
    // these, those that brought some more than once in what's [paid] and have ended, as a pay before another.
    private fun incomeRules(planned: Set<UUID>, paid: List<Transaction>): Set<UUID> {
        if (planned.isEmpty()) return planned
        val times = paid.filterIsInstance<Income>().groupingBy { it.metadata.recurringRuleId }.eachCount()
        return planned + times.filterValues { it > 1 }.keys.filterNotNull()
    }

    /**
     * The [transactions] as flows in the base currency; those of them a card charged, on the day it
     * charged them; and those the recurring [incomeRules] brought in. A loan's money is neither money in
     * nor spending.
     */
    private suspend fun asFlows(
        transactions: List<Transaction>,
        rates: BaseCurrencyRates,
        incomeRules: Set<UUID>,
    ): Triple<List<Flow>, List<Flow>, List<Flow>> {
        val counted = transactions.filter { it.metadata.loanId == null && it.metadata.loanRecordId == null }
        suspend fun List<Transaction>.flows() = mapNotNull { it.toFlow(rates, timeConverter, categories = emptyMap()) }
        return Triple(
            counted.flows(),
            counted.filter { it.metadata.creditCard != null }.flows(),
            counted.filter { it is Income && it.metadata.recurringRuleId in incomeRules }.flows(),
        )
    }

    /**
     * What's known already of each of the [months], the current one first: what's paid but dated
     * after [now], as a card's purchases are until the day it charges them. Its cash is what the
     * balance will move by, as the balance counts it; what it is, the same transactions read as the
     * past's flows are, those of the recurring [incomeRules] apart.
     */
    private suspend fun paidAhead(
        months: List<Pair<YearMonth, FromToTimeRange>>,
        now: Instant,
        accounts: Map<AccountId, Account>,
        rates: BaseCurrencyRates,
        incomeRules: Set<UUID>,
    ): Map<YearMonth, KnownMonth> {
        val after = now.plusMillis(1)
        val end = months.last().second.to()
        val moves = transactionRepository.balanceMoves(after, end, accounts.values, rates)
        val moving = months.filter { (_, range) -> moves.any { (time, _) -> range.includes(time) } }
        val cash = moving.associate { (month, range) ->
            month to moves.filter { (time, _) -> range.includes(time) }.sumOf { (_, amount) -> amount }
        }
        val paid = transactionRepository.paidBetween(after, end, accounts.keys)
        val (flows, charged, repeating) = asFlows(paid, rates, incomeRules)
        val days = moving.map { (month, range) -> month to range.days(timeConverter) }
        return knownMonths(cash, flows, days, charged, repeating)
    }

    /**
     * What planned payments bring and pay in each of the [months], the current one first: the unpaid
     * ones planned so far that count in it, overdue ones of the current month too, and past the last
     * one each recurring rule has planned, the ones it would plan next, all as they move the balance,
     * [accounts] being every one; and the recurring rules that bring money in in any of the months, each
     * from the one it starts in, the current one if it started before.
     */
    private suspend fun planned(
        months: List<Pair<YearMonth, FromToTimeRange>>,
        accounts: List<Account>,
        rates: BaseCurrencyRates,
    ): Planned {
        val end = months.last().second.to()
        val byId = accounts.associateBy { it.id }
        val inBalance = accounts.filter { it.includeInBalance }.map { it.id }.toSet()
        val rules = plannedPaymentRuleRepository.findAllByOneTime(oneTime = false)
        val due = countedDueUseCase.balanceMoves(months.first().second.from(), end, inBalance, rates)
        val zone = timeProvider.getZoneId()
        val next = rules.flatMap { rule ->
            // Nothing more is planned to or from an account that's gone.
            val account = byId[rule.account].takeIf { rule.toAccount == null || rule.toAccount in byId }
                ?: return@flatMap emptyList()
            // Neither remembered nor left in a payment: every one so far was skipped, and there's
            // nothing to follow.
            val latest = rule.plannedUntil
                ?: transactionRepository.findAllByRecurringRuleId(rule.id.value)
                    .maxOfOrNull { it.metadata.paidForDateTime ?: it.time }
                ?: return@flatMap emptyList()
            occurrences(rule, after = latest, until = end, zone = zone)
                .map { rule.payment(due = it, value = PositiveValue(rule.amount, account.asset)) }
        }
        val inMonths = (due + countedDueUseCase.balanceMoves(next, inBalance, rates))
            .mapNotNull { move -> months.firstOrNull { it.second.includes(move.time) }?.first?.to(move) }
        val paying = inMonths.mapNotNull { (_, move) -> move.payment.metadata.recurringRuleId }.toSet()
        val incomes = rules.filter { it.type == TransactionType.INCOME && it.id.value in paying }
        return Planned(
            months = inMonths.groupBy({ it.first }, { it.second }).mapValues { (_, moves) -> plannedMonth(moves) },
            repeating = incomes.mapNotNull { rule ->
                val from = months.firstOrNull { (_, range) -> !range.to().isBefore(rule.startDate) }?.first
                val account = byId[rule.account]
                if (from == null || account == null) return@mapNotNull null
                RepeatingIncome(from, ordinaryMonth(rule, rates.inBase(rule.amount.value, account.asset)))
            },
            incomeRules = incomes.map { it.id.value }.toSet(),
        )
    }

    // What a recurring [rule] of [amount] brings in an ordinary month: nothing when it comes less often than
    // every other month, as a year's interest does.
    private fun ordinaryMonth(rule: PlannedPaymentRule, amount: Double): Double {
        val timesAMonth = rule.monthlyAmount(amount = 1.0)
        return if (timesAMonth < EveryOtherMonth) 0.0 else timesAMonth * amount
    }

    // The payment this rule plans for [due], of [value], which is also what a transfer brings.
    private fun PlannedPaymentRule.payment(due: Instant, value: PositiveValue): Transaction = newTransaction(
        type = type,
        account = account,
        value = value,
        title = title,
        category = category,
        time = due,
        settled = false,
        metadata = TransactionMetadata(
            recurringRuleId = id.value,
            paidForDateTime = null,
            loanRecordId = null,
            purchaseDateTime = null,
            creditCard = creditCard,
        ),
        toAccount = toAccount,
        toValue = value,
    )

    // What a month's planned payments bring and pay. Its transfers, which only move money into the balance or
    // out of it, are what they come to: money in, or out.
    private fun plannedMonth(moves: List<DueMove>): PlannedMonth {
        val (transfers, others) = moves.partition { it.payment is Transfer }
        val (incomes, expenses) = others.partition { it.payment is Income }
        val moved = transfers.sumOf { it.amount }
        return PlannedMonth(
            income = incomes.sumOf { it.amount } + maxOf(0.0, moved),
            expenses = maxOf(0.0, -moved) - expenses.sumOf { it.amount },
        )
    }

    private fun Instant.localDate(): LocalDate = with(timeConverter) { toLocalDate() }

    // What planned payments bring and pay in each month, the incomes that repeat among them, and the rules
    // that plan those.
    private class Planned(
        val months: Map<YearMonth, PlannedMonth>,
        val repeating: List<RepeatingIncome>,
        val incomeRules: Set<UUID>,
    )

    private companion object {
        const val PastMonthsCounted = 12

        // How many times a month a payment every other month comes.
        const val EveryOtherMonth = 0.5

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
        .filter { it.isPlannedAfter(after) }
        .toList()
}
