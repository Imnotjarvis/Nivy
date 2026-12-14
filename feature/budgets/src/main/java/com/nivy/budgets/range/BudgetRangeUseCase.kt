package com.nivy.budgets.range

import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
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
import com.nivy.domain.usecase.split.MonthSplitUseCase
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.data.model.toCloseTimeRange
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.domain.pure.data.LeftOut
import com.nivy.wallet.domain.pure.split.CategorySpend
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
        val to = range.to.takeIf { period.lastNRange == null } ?: runningMonthEnd(startDayOfMonth)
        FromToTimeRange(from = from, to = maxOf(to, from))
    }

    suspend fun range(
        period: TimePeriod,
        startDayOfMonth: Int,
        accounts: List<Account>,
        categories: List<Category>,
        budgets: List<Budget>,
        baseCurrency: String,
    ): BudgetRange = withContext(dispatchers.io) {
        val range = bounded(period, startDayOfMonth)
        val rates = BaseCurrencyRates(exchangeUseCase, AssetCode.unsafe(baseCurrency))
        // Read once, then shared out among the months.
        val transactions = transactionRepository.findAllBetween(range.from(), range.to())
        val whereItWent = mutableListOf<List<CategorySpend>>()
        var leftOut = LeftOut()
        val months = monthsOf(range, startDayOfMonth).map { month ->
            val from = maxOf(month.from(), range.from())
            val to = minOf(month.to(), range.to())
            val paid = transactions.filter { it.time in from..to }
            val part = part(month, first = from.localDate(), last = to.localDate())
            val split = monthSplitUseCase.split(
                range = ClosedTimeRange(from, to),
                paid = paid,
                accounts = accounts,
                categories = categories,
                baseCurrency = baseCurrency,
                months = part.months,
            )
            whereItWent += split.whereItWent
            leftOut += split.leftOut
            RangeMonth(
                firstDay = month.from().localDate(),
                part = part.copy(
                    salary = split.salary,
                    bills = split.bills.total,
                    investments = split.investments.total,
                    setAside = split.setAside,
                    spent = split.spent,
                ),
                budgets = budgets.map { rates.spentOf(it, paid) },
            )
        }
        val step = if (months.size > MonthsUpTo) ChartStep.Year else ChartStep.Month
        val parts = if (step == ChartStep.Year) byYear(months) else months
        BudgetRange(
            step = step,
            parts = parts.map { it.part }.toImmutableList(),
            months = months.map { it.part }.toImmutableList(),
            whereItWent = addedUp(whereItWent).toImmutableList(),
            budgets = budgets.mapIndexed { index, budget ->
                BudgetSpent(budget, parts.map { it.budgets[index] }.toImmutableList())
            }.toImmutableList(),
            leftOut = leftOut,
        )
    }

    /**
     * What the months from [since] up to [until], [until] left out, didn't spend of their spending
     * money, each split as [range] splits a month: their left added up, below zero once they went
     * over by more than the others kept. Never from before the first recorded month: with what was
     * carried, the month it was really counted from. Null without a transaction, or without a month
     * before [until] to count.
     */
    suspend fun carried(
        since: YearMonth,
        until: YearMonth,
        startDayOfMonth: Int,
        accounts: List<Account>,
        categories: List<Category>,
        baseCurrency: String,
    ): Carried? {
        val from = firstMonth(startDayOfMonth)?.let { maxOf(since, it) }?.takeIf { it < until } ?: return null
        val first = monthPeriod(from).toRange(startDayOfMonth, timeConverter, timeProvider)
        val last = monthPeriod(until.minusMonths(1)).toRange(startDayOfMonth, timeConverter, timeProvider)
        val months = TimePeriod(fromToRange = FromToTimeRange(from = first.from, to = last.to))
        val range = range(months, startDayOfMonth, accounts, categories, budgets = emptyList(), baseCurrency)
        return Carried(amount = range.months.sumOf { it.left }, first = from)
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
            val range = monthPeriod(earlier).toRange(startDayOfMonth, timeConverter, timeProvider).toCloseTimeRange()
            val salary = monthSplitUseCase.split(
                range = range,
                paid = transactionRepository.findAllBetween(range.from, range.to),
                accounts = accounts,
                categories = categories,
                baseCurrency = baseCurrency,
            ).salary
            if (salary > 0) return@withContext EarlierSalary(earlier, salary)
            earlier = earlier.minusMonths(1)
        }
        null
    }

    /** The first recorded month: the one the first paid transaction's day is in; none without one. */
    suspend fun firstMonth(startDayOfMonth: Int): YearMonth? = withContext(dispatchers.io) {
        transactionRepository.findFirstPaidTime()?.localDate()?.let { monthOf(it, startDayOfMonth) }
    }

    // The end of the month running today, as the Budget tab counts its months.
    private fun runningMonthEnd(startDayOfMonth: Int): Instant = TimePeriod.currentMonth(startDayOfMonth, timeProvider)
        .toRange(startDayOfMonth, timeConverter, timeProvider)
        .to()

    // [month] as the Budget tab has its months, from the day they start on.
    private fun monthPeriod(month: YearMonth) = TimePeriod(Month.fromMonthValue(month.monthValue), month.year)

    // The month [day] is in, by the day months start on, as TimePeriod.currentMonth picks a day's month.
    private fun monthOf(day: LocalDate, startDayOfMonth: Int): YearMonth {
        val started = day.dayOfMonth >= minOf(startDayOfMonth, day.lengthOfMonth())
        return YearMonth.from(if (started) day else day.minusMonths(1))
    }

    // The months [range] touches, by the day they start on: from the one its first day is in to the
    // last that starts in it.
    private fun monthsOf(range: FromToTimeRange, startDayOfMonth: Int): List<FromToTimeRange> {
        val firstMonth = monthOf(range.from().localDate(), startDayOfMonth).atDay(1)
        return generateSequence(firstMonth) { it.plusMonths(1) }
            .map { TimePeriod(Month.fromMonthValue(it.monthValue), it.year) }
            .map { it.toRange(startDayOfMonth, timeConverter, timeProvider) }
            .takeWhile { !it.from().isAfter(range.to()) }
            .toList()
    }

    // The part of [month] from [first] to [last], before its amounts: how many months it is, how
    // many of them are gone by today, whether today is in it, whether the range cuts it, and whether
    // it's whole.
    private fun part(month: FromToTimeRange, first: LocalDate, last: LocalDate): RangePart {
        val monthFirst = month.from().localDate()
        val monthLast = month.to().localDate()
        val days = daysFrom(monthFirst, monthLast).toDouble()
        val today = timeProvider.localDateNow()
        val elapsed = when {
            today.isBefore(first) -> 0L
            today.isAfter(last) -> daysFrom(first, last)
            else -> daysFrom(first, today)
        }
        return RangePart(
            first = first,
            last = last,
            months = daysFrom(first, last) / days,
            elapsed = elapsed / days,
            whole = first == monthFirst && last == monthLast && monthLast.isBefore(today),
            salary = 0.0,
            bills = 0.0,
            investments = 0.0,
            setAside = 0.0,
            spent = 0.0,
            running = !today.isBefore(first) && !today.isAfter(last),
            cut = first != monthFirst || last != monthLast,
        )
    }

    // The days from [first] to [last], both counted.
    private fun daysFrom(first: LocalDate, last: LocalDate): Long = ChronoUnit.DAYS.between(first, last) + 1

    private fun startOf(day: LocalDate): Instant = with(timeConverter) { day.atStartOfDay().toUTC() }

    private fun Instant.localDate(): LocalDate = with(timeConverter) { toLocalDate() }
}

/** What the months carried over didn't spend, [amount], counted from the month [first]. */
data class Carried(val amount: Double, val first: YearMonth)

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
