package com.nivy.budgets.range

import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.budgets.buckets.awaitsIncome
import com.nivy.budgets.buckets.noIncome
import com.nivy.data.model.Account
import com.nivy.data.model.Budget
import com.nivy.data.model.Category
import com.nivy.data.model.Transaction
import com.nivy.data.model.countedInStats
import com.nivy.data.model.expensesIn
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.exchange.BaseCurrencyRates
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.split.MonthPart
import com.nivy.domain.usecase.split.MonthSplitUseCase
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.data.model.toCloseTimeRange
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.domain.pure.data.LeftOut
import com.nivy.wallet.domain.pure.data.PeriodMonth
import com.nivy.wallet.domain.pure.data.monthOf
import com.nivy.wallet.domain.pure.data.periodMonths
import com.nivy.wallet.domain.pure.split.CategorySpend
import com.nivy.wallet.domain.pure.split.MonthSplit
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import javax.inject.Inject

/**
 * The [BudgetRange] of a period that isn't a month: each month it touches split into its buckets,
 * as the Budget tab splits a month, for the share of it in the period; a year at a time past
 * [MonthsUpTo] months.
 */
class BudgetRangeUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val monthSplitUseCase: MonthSplitUseCase,
    private val exchangeUseCase: ExchangeUseCase,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
    private val dispatchers: DispatchersProvider,
) {
    /**
     * The [period]'s dates with both ends: without a first, from the first paid transaction's day, or
     * today with none; without a last of its own, as all time and the last N have, to the running
     * month's end, so that month is whole in it, and still running.
     */
    suspend fun bounded(period: TimePeriod, startDayOfMonth: Int): FromToTimeRange = withContext(dispatchers.io) {
        val range = period.toRange(startDayOfMonth, timeConverter, timeProvider)
        val today = timeProvider.localDateNow()
        val from = range.from ?: startOf(transactionRepository.findFirstPaidTime()?.localDate() ?: today)
        val hasLastDay = period.lastNRange == null && !period.isAllTime
        val to = range.to.takeIf { hasLastDay } ?: runningMonthEnd(startDayOfMonth)
        FromToTimeRange(from = from, to = maxOf(to, from))
    }

    /**
     * [range] from the first recorded month on: one that starts before it starts on that month's first day,
     * as nothing is known of the months before. One that ends before it stays as it is, and so does any while
     * nothing is recorded.
     */
    internal suspend fun fromFirstMonth(range: ClosedTimeRange, startDayOfMonth: Int): ClosedTimeRange {
        val first = firstMonth(startDayOfMonth) ?: return range
        val start = monthPeriod(first).toRange(startDayOfMonth, timeConverter, timeProvider).from()
        return if (start in range.from..range.to) range.copy(from = start) else range
    }

    /** The [period]'s months, none of them before the first recorded one ([fromFirstMonth]). */
    suspend fun range(
        period: TimePeriod,
        startDayOfMonth: Int,
        accounts: List<Account>,
        categories: List<Category>,
        budgets: List<Budget>,
        baseCurrency: String,
    ): BudgetRange = withContext(dispatchers.io) {
        val range = fromFirstMonth(bounded(period, startDayOfMonth).toCloseTimeRange(), startDayOfMonth)
        val rates = BaseCurrencyRates(exchangeUseCase, AssetCode.unsafe(baseCurrency))
        // Read once, then shared out among the months.
        val transactions = transactionRepository.findAllBetween(range.from, range.to)
        val monthsOfRange = monthsOf(range, startDayOfMonth)
        val monthParts = monthsOfRange.map { (month, dates) -> MonthPart(dates, share = month.months) }
        val splits = monthSplitUseCase.splits(monthParts, transactions, accounts, categories, baseCurrency)
        val months = monthsOfRange.mapIndexed { index, (month, dates) ->
            val split = splits[index]
            val paid = transactions.filter { it.time in dates.from..dates.to }
            // A month the range cuts may have had its income on a day the range leaves out.
            val waits = noIncome(split) && awaitsIncome(
                if (month.cut) splitOf(month.range(timeConverter), accounts, categories, baseCurrency) else split
            )
            RangeMonth(
                firstDay = month.monthFirst,
                part = part(month).copy(
                    salary = split.salary,
                    bills = split.bills.total,
                    investments = split.investments.total,
                    setAside = split.setAside,
                    spent = split.spent,
                    freeBeforeIncome = split.spent.takeIf { waits },
                ),
                budgets = budgets.map { rates.spentOf(it, paid) },
            )
        }
        ofMonths(months, budgets).copy(
            whereItWent = addedUp(splits.map { it.whereItWent }).toImmutableList(),
            leftOut = splits.fold(LeftOut()) { sum, split -> sum + split.leftOut },
        )
    }

    /**
     * What [budget] alone spent over [dates], a part at a time as [range] splits a period, of the
     * [transactions] read for all of them: a range without the salary's buckets.
     */
    internal suspend fun ofBudget(
        budget: Budget,
        dates: ClosedTimeRange,
        transactions: List<Transaction>,
        rates: BaseCurrencyRates,
        startDayOfMonth: Int,
    ): BudgetRange = ofMonths(
        months = monthsOf(dates, startDayOfMonth).map { (month, ofMonth) ->
            val paid = transactions.filter { it.time in ofMonth.from..ofMonth.to }
            RangeMonth(month.monthFirst, part(month), budgets = listOf(rates.spentOf(budget, paid)))
        },
        budgets = listOf(budget),
    )

    /**
     * The [range] of the whole months from [first] to [last], without the budgets: from the day the
     * first one starts to the last one's end, so that it cuts neither.
     */
    suspend fun wholeMonths(
        first: YearMonth,
        last: YearMonth,
        startDayOfMonth: Int,
        accounts: List<Account>,
        categories: List<Category>,
        baseCurrency: String,
    ): BudgetRange {
        val start = monthPeriod(first).toRange(startDayOfMonth, timeConverter, timeProvider)
        val end = monthPeriod(last).toRange(startDayOfMonth, timeConverter, timeProvider)
        val months = TimePeriod(fromToRange = FromToTimeRange(from = start.from, to = end.to))
        return range(months, startDayOfMonth, accounts, categories, budgets = emptyList(), baseCurrency)
    }

    /**
     * The salary of the most recent month before [month] whose income came in: each month split as the
     * Budget tab splits it, from its own dates and transactions, so with the salary taken from each
     * month's income, what came in for it, received or planned. Read a month at a time, from the one
     * before back to the same month a year earlier at most, that one left out, so that a month's name
     * alone says which it is; never before the first recorded month. Null without one, as before the
     * first income comes in.
     */
    suspend fun earlierSalary(
        month: YearMonth,
        startDayOfMonth: Int,
        accounts: List<Account>,
        categories: List<Category>,
        baseCurrency: String,
    ): EarlierSalary? = withContext(dispatchers.io) {
        val first = firstMonth(startDayOfMonth) ?: return@withContext null
        val oldest = maxOf(first, month.minusMonths(SalaryMonthsBack))
        var earlier = month.minusMonths(1)
        while (earlier >= oldest) {
            val dates = monthPeriod(earlier).toRange(startDayOfMonth, timeConverter, timeProvider).toCloseTimeRange()
            val salary = splitOf(dates, accounts, categories, baseCurrency).salary
            if (salary > 0) return@withContext EarlierSalary(earlier, salary)
            earlier = earlier.minusMonths(1)
        }
        null
    }

    /** The first recorded month: the one the first paid transaction's day is in; none without one. */
    suspend fun firstMonth(startDayOfMonth: Int): YearMonth? = withContext(dispatchers.io) {
        transactionRepository.findFirstPaidTime()?.localDate()?.let { monthOf(it, startDayOfMonth) }
    }

    // The month of these [dates] split as the Budget tab splits it, from its own transactions.
    private suspend fun splitOf(
        dates: ClosedTimeRange,
        accounts: List<Account>,
        categories: List<Category>,
        baseCurrency: String,
    ): MonthSplit = monthSplitUseCase.split(
        range = dates,
        paid = transactionRepository.findAllBetween(dates.from, dates.to),
        accounts = accounts,
        categories = categories,
        baseCurrency = baseCurrency,
    )

    // The end of the month running today, as the Budget tab counts its months.
    private fun runningMonthEnd(startDayOfMonth: Int): Instant = TimePeriod.currentMonth(startDayOfMonth, timeProvider)
        .toRange(startDayOfMonth, timeConverter, timeProvider)
        .to()

    // The months [range] touches, each with its dates in it: a month the range cuts, only some of them.
    private fun monthsOf(range: ClosedTimeRange, startDayOfMonth: Int): List<Pair<PeriodMonth, ClosedTimeRange>> =
        periodMonths(range.from.localDate(), range.to.localDate(), startDayOfMonth).map { month ->
            val whole = month.range(timeConverter)
            month to ClosedTimeRange(maxOf(whole.from, range.from), minOf(whole.to, range.to))
        }

    // The part of the range in [month], before its amounts: how many months it is, as Budgets counts
    // a period's months (periodMonths), how many of them are gone by today, whether today is in it,
    // whether the range cuts it, and whether it's whole.
    private fun part(month: PeriodMonth): RangePart {
        val first = month.first
        val last = month.last
        val days = daysFrom(month.monthFirst, month.monthLast).toDouble()
        val today = timeProvider.localDateNow()
        val elapsed = when {
            today.isBefore(first) -> 0L
            today.isAfter(last) -> daysFrom(first, last)
            else -> daysFrom(first, today)
        }
        return RangePart(
            first = first,
            last = last,
            months = month.months,
            elapsed = elapsed / days,
            whole = !month.cut && month.monthLast.isBefore(today),
            salary = 0.0,
            bills = 0.0,
            investments = 0.0,
            setAside = 0.0,
            spent = 0.0,
            running = !today.isBefore(first) && !today.isAfter(last),
            cut = month.cut,
        )
    }

    // The days from [first] to [last], both counted.
    private fun daysFrom(first: LocalDate, last: LocalDate): Long = ChronoUnit.DAYS.between(first, last) + 1

    private fun startOf(day: LocalDate): Instant = with(timeConverter) { day.atStartOfDay().toUTC() }

    private fun Instant.localDate(): LocalDate = with(timeConverter) { toLocalDate() }
}

/** [month] as the Budget tab has its months, from the day they start on. */
internal fun monthPeriod(month: YearMonth) = TimePeriod(Month.fromMonthValue(month.monthValue), month.year)

/** The salary of an earlier [month], [amount]: what a month's split is planned from until its own income comes in. */
data class EarlierSalary(val month: YearMonth, val amount: Double)

/**
 * What [budget] counts as spent among [transactions], in the base currency: as Budgets shows it, its
 * expenses left out of the statistics not counted.
 */
internal suspend fun BaseCurrencyRates.spentOf(budget: Budget, transactions: List<Transaction>): Double =
    budget.expensesIn(transactions).countedInStats().sumOf { inBase(it.value) }

/** A month of a range, starting [firstDay], and what it spent of each of the [budgets], in order. */
internal data class RangeMonth(val firstDay: LocalDate, val part: RangePart, val budgets: List<Double>)

/** The range of [months], each with what it spent of the [budgets]: a year at a time past [MonthsUpTo] of them. */
private fun ofMonths(months: List<RangeMonth>, budgets: List<Budget>): BudgetRange {
    val step = if (months.size > MonthsUpTo) ChartStep.Year else ChartStep.Month
    val parts = if (step == ChartStep.Year) byYear(months) else months
    return BudgetRange(
        step = step,
        parts = parts.map { it.part }.toImmutableList(),
        months = months.map { it.part }.toImmutableList(),
        whereItWent = persistentListOf(),
        budgets = budgets.mapIndexed { index, budget ->
            BudgetSpent(budget, parts.map { it.budgets[index] }.toImmutableList())
        }.toImmutableList(),
    )
}

/**
 * The [months] a calendar year at a time, by the year each starts in: each year the sum of its
 * months, whole only with all twelve of them there and whole, running while one of them is, cut
 * when the range cuts one of them.
 */
internal fun byYear(months: List<RangeMonth>): List<RangeMonth> =
    months.groupBy { it.firstDay.year }.values.map { year ->
        val parts = year.map { it.part }
        RangeMonth(
            firstDay = year.first().firstDay,
            part = RangePart(
                first = parts.first().first,
                last = parts.last().last,
                months = parts.sumOf { it.months },
                elapsed = parts.sumOf { it.elapsed },
                whole = parts.size == MonthsAYear && parts.all { it.whole },
                salary = parts.sumOf { it.salary },
                bills = parts.sumOf { it.bills },
                investments = parts.sumOf { it.investments },
                setAside = parts.sumOf { it.setAside },
                spent = parts.sumOf { it.spent },
                running = parts.any { it.running },
                cut = parts.any { it.cut },
                freeBeforeIncome = parts.takeIf { months -> months.any { it.awaitsIncome } }?.sumOf { it.free },
            ),
            budgets = year.map { it.budgets }.reduce { sum, month -> sum.zip(month, Double::plus) },
        )
    }

/** What was spent by category in each of the [parts], added up by name, most first, with a color kept. */
internal fun addedUp(parts: List<List<CategorySpend>>): List<CategorySpend> =
    parts.flatten().groupBy { it.name }
        .map { (name, spends) ->
            CategorySpend(name, spends.sumOf { it.amount }, spends.firstNotNullOfOrNull { it.color })
        }
        .sortedByDescending { it.amount }

// Up to three years, a range is shown a month at a time; past them, a year at a time.
private const val MonthsUpTo = 36
private const val MonthsAYear = 12

// An earlier salary is looked for back to the same month a year earlier, which isn't looked at.
private const val SalaryMonthsBack = 11L
