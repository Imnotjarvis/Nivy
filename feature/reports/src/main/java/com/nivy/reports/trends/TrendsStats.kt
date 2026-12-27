package com.nivy.reports.trends

import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.repository.ConsumerPrices
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.pure.forecast.line
import com.nivy.wallet.domain.pure.spending.BiggestPurchase
import com.nivy.wallet.domain.pure.spending.CategoryShift
import com.nivy.wallet.domain.pure.spending.DayAmount
import com.nivy.wallet.domain.pure.spending.DayParts
import com.nivy.wallet.domain.pure.spending.EveningPart
import com.nivy.wallet.domain.pure.spending.Flow
import com.nivy.wallet.domain.pure.spending.Weekend
import com.nivy.wallet.domain.pure.spending.categoryShifts
import com.nivy.wallet.domain.pure.spending.chosen
import com.nivy.wallet.domain.pure.spending.fixed
import com.nivy.wallet.domain.pure.spending.median
import com.nivy.wallet.domain.pure.spending.noSpendDays
import com.nivy.wallet.domain.pure.spending.percentile
import com.nivy.wallet.domain.pure.spending.totalKind
import com.nivy.wallet.domain.pure.spending.trackedSince
import com.nivy.wallet.utils.AmountKind
import kotlinx.collections.immutable.toImmutableList
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToLong

/** A month of the trends: its period, its days, and whether it's over. */
internal data class MonthSpan(val period: TimePeriod, val days: List<LocalDate>, val complete: Boolean)

/** The net worth months ahead of the current one that the outlook forecasts. */
internal const val ForecastMonths = 3

// At most this many accounts and categories are drawn on their own, the others together.
private const val ListedAccounts = 3
private const val ListedCategories = 4

// The weeks of the spending calendar, at most.
private const val CalendarWeeks = 26

// The quartiles the spending calendar's darker days start from.
private val CalendarLevels = listOf(0.25, 0.5, 0.75)

/**
 * The [netWorth] in each of the [months] as what it buys with consumer [prices] as in [pricesOf].
 * Null without an index for each month.
 */
internal fun adjustedForInflation(
    netWorth: List<Double>,
    months: List<YearMonth>,
    pricesOf: YearMonth,
    prices: ConsumerPrices,
): AdjustedNetWorth? {
    val base = prices.toLatest(pricesOf) ?: return null
    val factors = months.map { prices.toLatest(it) ?: return null }
    return AdjustedNetWorth(
        pricesOf = pricesOf,
        values = netWorth.mapIndexed { index, worth -> worth * (factors[index] / base) }.toImmutableList(),
    )
}

/**
 * The trends of [range], its [months], from the [flows] in them. [netWorth] and [balances] are
 * every account's at each month's end. Days before [trackedSince], before the app was used, aren't
 * days without spending. [changeMonths] are the complete months the categories' change compares.
 */
internal fun trends(
    range: TrendsRange,
    months: List<MonthSpan>,
    changeMonths: List<MonthSpan>,
    flows: List<Flow>,
    netWorth: List<Double>,
    balances: List<Pair<Account, List<Double>>>,
    today: LocalDate,
    trackedSince: LocalDate,
    smallEdge: Double,
): TrendsDetail {
    val rangeDays = months.flatMap { it.days }.toSet()
    val inRange = flows.filter { it.day in rangeDays }
    val tracked = months.flatMap { it.days }.filter { !it.isBefore(trackedSince) && !it.isAfter(today) }
    val trend = months.mapIndexed { index, month ->
        monthTrend(month, inRange, netWorth[index], smallEdge, today, trackedSince)
    }
    val punchCard = punchCard(tracked, inRange)
    return TrendsDetail(
        range = range,
        months = trend.toImmutableList(),
        accounts = accountSeries(balances).toImmutableList(),
        owed = owedSeries(balances).toImmutableList(),
        categories = categorySeries(months, inRange).toImmutableList(),
        changes = categoryShifts(changeMonths, flows, trackedSince).toImmutableList(),
        habits = rangeHabits(inRange, tracked, smallEdge),
        punchCard = punchCard?.map { it.toImmutableList() }?.toImmutableList(),
        punchCardKind = punchCard?.let { busiestKind(it, inRange) } ?: AmountKind.Spending,
        calendar = spendingCalendar(tracked, inRange, today),
        records = records(trend, tracked, inRange),
    )
}

/** A month's sums and habits; its days so far from [trackedSince]. */
internal fun monthTrend(
    month: MonthSpan,
    flows: List<Flow>,
    netWorth: Double,
    smallEdge: Double,
    today: LocalDate,
    trackedSince: LocalDate,
): MonthTrend {
    val days = month.days.toSet()
    val inMonth = flows.filter { it.day in days }
    val (incomes, expenses) = inMonth.partition { it.income }
    val purchases = expenses.chosen()
    val timed = purchases.filter { it.timed }
    val tracked = month.days.trackedSince(trackedSince).filter { !it.isAfter(today) }
    return MonthTrend(
        period = month.period,
        complete = month.complete,
        income = incomes.sumOf { it.amount },
        expense = expenses.sumOf { it.amount },
        netWorth = netWorth,
        fixed = expenses.fixed().sumOf { it.amount },
        habits = MonthHabits(
            purchases = purchases.size,
            spent = purchases.sumOf { it.amount },
            typical = median(purchases.map { it.amount }),
            noSpendDays = noSpendDays(tracked, purchases),
            days = tracked.size,
            weekend = purchases.filter { it.made.dayOfWeek in Weekend }.sumOf { it.amount },
            small = purchases.filter { it.amount < smallEdge }.sumOf { it.amount },
            evening = timed.filter { it.made.hour in DayParts[EveningPart] }.sumOf { it.amount },
            timed = timed.sumOf { it.amount },
        ),
        full = month.complete && !month.days.first().isBefore(trackedSince),
        incomeKind = incomes.totalKind(AmountKind.Income),
        expenseKind = expenses.totalKind(AmountKind.Spending),
    )
}

/**
 * How much [values], none below nothing, changed from the first to the last, along the line that best
 * fits them, of where that line starts: all of it at most when they fell. Null for fewer than two
 * values, or a line that starts at nothing.
 */
internal fun trendChange(values: List<Double>): Double? {
    if (values.size < 2) return null
    val (slope, start) = line(values)
    if (start <= 0) return null
    return (slope * (values.size - 1) / start).coerceAtLeast(-1.0)
}

/**
 * The month a change over [months] is counted from, and said since, when the app wasn't used all of the
 * first of them: the first full one or, with none yet, the first finished one it was used in. Null when
 * it's the first, whose change is the whole range's, or when no finished month has anything.
 */
internal fun changeSince(months: List<MonthTrend>): TimePeriod? {
    val since = months.firstOrNull { it.full } ?: months.firstOrNull { it.complete && it.habits.days > 0 }
    return since?.period?.takeIf { it != months.first().period }
}

/** Each account's balance at each month's end, debts as nothing: the largest now, then the rest. */
internal fun accountSeries(balances: List<Pair<Account, List<Double>>>): List<AccountSeries> =
    listedAccounts(balances) { it.coerceAtLeast(0.0) }

/** What each account owed at each month's end, as an amount: the largest debt now, then the rest. */
internal fun owedSeries(balances: List<Pair<Account, List<Double>>>): List<AccountSeries> =
    listedAccounts(balances) { -it.coerceAtMost(0.0) }

// Each account's [side] of its balances, those never above nothing left out: the largest now first,
// then the rest together.
private fun listedAccounts(
    balances: List<Pair<Account, List<Double>>>,
    side: (Double) -> Double,
): List<AccountSeries> {
    val held = balances.map { (account, values) -> account to values.map(side) }
        .filter { (_, values) -> values.any { it > 0 } }
        .sortedByDescending { (_, values) -> values.last() }
    val listed = held.take(ListedAccounts).map { (account, values) -> AccountSeries(account, values.toImmutableList()) }
    val others = held.drop(ListedAccounts)
    if (others.isEmpty()) return listed
    val months = others.first().second.indices
    return listed + AccountSeries(null, months.map { month -> others.sumOf { it.second[month] } }.toImmutableList())
}

/** The chosen month's sides as whole amounts: the owned less the owed is the net. */
internal data class SidesReading(val owned: Long, val owed: Long, val net: Long)

/**
 * What's [owned] and [owed] as whole amounts that add up: the net and the owed rounded, the owned
 * their sum. Each rounded alone, the three could be one apart.
 */
internal fun sidesReading(owned: Double, owed: Double): SidesReading {
    val net = (owned - owed).roundToLong()
    val debt = owed.roundToLong()
    return SidesReading(owned = net + debt, owed = debt, net = net)
}

/** What each category took each month: the largest over the range first, then the others together. */
internal fun categorySeries(months: List<MonthSpan>, flows: List<Flow>): List<CategorySeries> {
    val purchases = flows.filter { it.purchase }
    val byMonth = months.map { month -> month.days.toSet().let { days -> purchases.filter { it.day in days } } }
    val ranked = purchases.groupBy { it.category }
        .mapValues { (_, inCategory) -> inCategory.sumOf { it.amount } }
        .entries.sortedByDescending { it.value }
        .map { it.key }
    fun series(category: Category?, other: Boolean, counted: Set<Category?>): CategorySeries {
        val taken = byMonth.map { inMonth -> inMonth.filter { it.category in counted } }
        return CategorySeries(
            category = category,
            other = other,
            values = taken.map { inMonth -> inMonth.sumOf { it.amount } }.toImmutableList(),
            kinds = taken.map { it.totalKind(AmountKind.Spending) }.toImmutableList(),
        )
    }
    val listed = ranked.take(ListedCategories).map { series(it, other = false, setOf(it)) }
    val others = ranked.drop(ListedCategories).toSet()
    return if (others.isEmpty()) listed else listed + series(null, other = true, others)
}

/**
 * The categories that changed the most over the [months], as Insights counts them too: the shared
 * [categoryShifts] of their days, a month that began before [trackedSince] left out.
 */
internal fun categoryShifts(
    months: List<MonthSpan>,
    flows: List<Flow>,
    trackedSince: LocalDate? = null,
): List<CategoryShift> = categoryShifts(months.map { it.days }, flows, trackedSince)

/** The habits of the range's [flows] over its [days] so far: the purchases made by choice. */
internal fun rangeHabits(flows: List<Flow>, days: List<LocalDate>, smallEdge: Double): RangeHabits {
    val purchases = flows.filter { it.habit }
    val spent = purchases.sumOf { it.amount }
    val timed = purchases.filter { it.timed }
    val timedSpent = timed.sumOf { it.amount }
    fun share(amount: Double, of: Double) = if (of > 0) amount / of else null
    return RangeHabits(
        typical = median(purchases.map { it.amount }),
        weekendShare = share(purchases.filter { it.made.dayOfWeek in Weekend }.sumOf { it.amount }, spent),
        smallShare = share(purchases.filter { it.amount < smallEdge }.sumOf { it.amount }, spent),
        eveningShare = share(timed.filter { it.made.hour in DayParts[EveningPart] }.sumOf { it.amount }, timedSpent),
        weekendDays = if (days.isEmpty()) 0.0 else days.count { it.dayOfWeek in Weekend }.toDouble() / days.size,
        smallUnder = smallEdge,
        typicalKind = purchases.totalKind(AmountKind.Spending),
    )
}

/**
 * What's spent on average on each weekday of [days], Monday first, in each part of the day: the
 * purchases with a time of their own; null without any.
 */
internal fun punchCard(days: List<LocalDate>, flows: List<Flow>): List<List<Double>>? {
    val timed = flows.filter { it.habit && it.timed }
    if (timed.isEmpty()) return null
    return DayOfWeek.entries.map { weekday ->
        val times = days.count { it.dayOfWeek == weekday }
        DayParts.map { hours ->
            val spent = timed.filter { it.made.dayOfWeek == weekday && it.made.hour in hours }.sumOf { it.amount }
            if (times > 0) spent / times else 0.0
        }
    }
}

/** The row and the column of the most of [cells], as a [punchCard] has them. */
internal fun busiestCell(cells: List<List<Double>>): Pair<Int, Int> =
    cells.indices.flatMap { row -> cells[row].indices.map { column -> row to column } }
        .maxBy { (row, column) -> cells[row][column] }

// What the most of a [punchCard]'s [cells] is, by the purchases it's of.
private fun busiestKind(cells: List<List<Double>>, flows: List<Flow>): AmountKind {
    val (row, column) = busiestCell(cells)
    return flows
        .filter { it.habit && it.timed && it.made.dayOfWeek.ordinal == row && it.made.hour in DayParts[column] }
        .totalKind(AmountKind.Spending)
}

/** The last [weeks] weeks to today's of [days], what was spent on each; null without days. */
internal fun spendingCalendar(
    days: List<LocalDate>,
    flows: List<Flow>,
    today: LocalDate,
    weeks: Int = CalendarWeeks,
): SpendingCalendar? {
    if (days.isEmpty()) return null
    val counted = days.toSet()
    val thisWeek = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val start = maxOf(
        thisWeek.minusWeeks(weeks - 1L),
        days.first().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)),
    )
    val byDay = flows.filter { it.habit }.groupBy { it.day }
    val spentOn = byDay.mapValues { (_, onDay) -> onDay.sumOf { it.amount } }
    val end = thisWeek.plusDays(DaysInWeek - 1L)
    val calendar = generateSequence(start) { it.plusDays(1) }.takeWhile { !it.isAfter(end) }.toList()
    val amounts = calendar.map { day -> if (day in counted) spentOn[day] ?: 0.0 else null }
    val spending = amounts.filterNotNull().filter { it > 0 }.sorted()
    val top = calendar.zip(amounts).filter { (_, amount) -> amount != null && amount > 0 }
        .maxByOrNull { (_, amount) -> amount ?: 0.0 }
        ?.let { (day, amount) ->
            DayAmount(day, amount ?: 0.0, byDay[day].orEmpty().totalKind(AmountKind.Spending))
        }
    val levels = if (spending.isEmpty()) emptyList() else CalendarLevels.map { percentile(spending, it) }
    return SpendingCalendar(
        start = start,
        amounts = amounts.toImmutableList(),
        levels = levels.toImmutableList(),
        top = top,
    )
}

/** A calendar day's shade, from 0 without spending to 4 at the top quarter of the days. */
internal fun calendarLevel(amount: Double, levels: List<Double>): Int =
    if (amount <= 0) 0 else 1 + levels.count { amount >= it }

/** The records of the full [months], and of the purchases made by choice over the [days] counted. */
internal fun records(months: List<MonthTrend>, days: List<LocalDate>, flows: List<Flow>): Records {
    val full = months.filter { it.full }
    val purchases = flows.filter { it.habit }
    val byDay = purchases.groupBy { it.day }
    val mostSaved = full.maxByOrNull { it.saved }?.takeIf { it.saved > 0 }
    val mostSpent = full.maxByOrNull { it.expense }?.takeIf { it.expense > 0 }
    val biggest = purchases.maxByOrNull { it.amount }
    return Records(
        mostSaved = mostSaved?.let { MonthAmount(it.period, it.saved, it.savedKind) },
        mostSpent = mostSpent?.let { MonthAmount(it.period, it.expense, it.expenseKind) },
        biggest = biggest?.let { BiggestPurchase(it.amount, it.title, it.category, it.day) },
        noSpendStreak = longestWithout(days, byDay.keys),
        cheapestWeek = cheapestWeek(days, byDay),
        busiestDay = byDay.entries
            .maxWithOrNull(compareBy({ it.value.size }, { it.value.sumOf { flow -> flow.amount } }))
            ?.let { DayCount(it.key, it.value.size) },
    )
}

// The longest run of [days] none of [spendDays] falls on; null when every day had spending.
private fun longestWithout(days: List<LocalDate>, spendDays: Set<LocalDate>): DaySpan? {
    var longest: DaySpan? = null
    var from: LocalDate? = null
    for (day in days) {
        if (day in spendDays) {
            from = null
        } else {
            val start = from ?: day
            from = start
            val run = DaySpan(start, day)
            if (longest == null || run.days > longest.days) longest = run
        }
    }
    return longest
}

// Of the weeks, Monday to Sunday, whose days are all among [days], the one that cost the least.
private fun cheapestWeek(days: List<LocalDate>, byDay: Map<LocalDate, List<Flow>>): WeekAmount? {
    val counted = days.toSet()
    return days.filter { it.dayOfWeek == DayOfWeek.MONDAY && it.plusDays(DaysInWeek - 1L) in counted }
        .map { monday ->
            val inWeek = (0L until DaysInWeek).flatMap { byDay[monday.plusDays(it)].orEmpty() }
            WeekAmount(monday, inWeek.sumOf { it.amount }, inWeek.totalKind(AmountKind.Spending))
        }
        .minByOrNull { it.amount }
}
