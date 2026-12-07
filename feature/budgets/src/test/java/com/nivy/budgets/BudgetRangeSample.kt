package com.nivy.budgets

import com.nivy.budgets.range.BudgetRange
import com.nivy.budgets.range.BudgetSpent
import com.nivy.budgets.range.RangeMonth
import com.nivy.budgets.range.RangePart
import com.nivy.budgets.range.byYear
import com.nivy.data.model.Budget
import com.nivy.data.model.BudgetId
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.design.system.colors.Palette
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.domain.pure.split.CategorySpend
import kotlinx.collections.immutable.toPersistentList
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.UUID

// The Budget tab over a period that isn't a month, for its screenshots: the sample month's salary,
// 2,000 with 400 set aside, over a cycle of five months, seen on November 15th, 2026.

private const val SampleSalary = 2_000.0
private const val SampleSetAside = 400.0
private const val Cycle = 5
private const val November = 5

// As the use case does: a year at a time past three years of months.
private const val MonthsUpTo = 36

// June to October, the months the cycle repeats, then November so far.
private val SampleBills = listOf(505.0, 498.0, 472.0, 560.0, 512.0, 560.0)
private val SampleInvested = listOf(300.0, 300.0, 400.0, 300.0, 200.0, 300.0)
private val SampleSpent = listOf(742.10, 861.40, 516.20, 836.00, 701.50, 219.20)

// Three budgets and what each of those months spent of them: groceries over once, eating out three
// times, leisure never.
private val RangeBudgets = listOf(
    rangeBudget("Groceries", 300.0),
    rangeBudget("Eating out", 120.0),
    rangeBudget("Leisure", 150.0),
)
private val SampleBudgetSpent = listOf(
    listOf(262.40, 281.10, 198.30, 312.60, 240.00, 118.20),
    listOf(118.00, 162.40, 84.20, 171.30, 144.10, 62.30),
    listOf(96.00, 140.20, 52.40, 133.60, 52.20, 24.00),
)

private val SampleWent = listOf(
    sampleSpend("Groceries", 1_412.60, Palette.Green2),
    sampleSpend("Eating out", 742.30, Palette.Orange),
    sampleSpend("Shopping", 612.80, Palette.Purple1),
    sampleSpend("Leisure", 498.40, Palette.Yellow),
    sampleSpend("Transport", 356.20, Palette.Blue),
    sampleSpend("Health", 142.70, Palette.Red),
    CategorySpend(null, 111.40),
)

/**
 * June to November 2026 seen on November 15th, as [SampleSplit]'s month: five months over, two of
 * them past their spending money, and November half gone.
 */
internal val SampleRange = BudgetRange(
    step = ChartStep.Month,
    parts = (
        (6..10).map { sampleMonth(YearMonth.of(2026, it), months = 1.0, elapsed = 1.0, cycle = it - 6) } +
            sampleMonth(YearMonth.of(2026, 11), months = 1.0, elapsed = 0.5, cycle = November)
        ).toPersistentList(),
    whereItWent = SampleWent.toPersistentList(),
    budgets = RangeBudgets.mapIndexed { index, budget ->
        BudgetSpent(budget, SampleBudgetSpent[index].toPersistentList())
    }.toPersistentList(),
)

// What a summer away spent on top of the sample's months, June to November: July and August.
private val HolidaySpent = listOf(0.0, 400.0, 600.0, 0.0, 0.0, 0.0)

/**
 * [SampleRange] with a summer away, 400 more spent in July and 600 more in August, as holidays: what
 * isn't spent goes below zero from July on, and November's half doesn't make up for it yet.
 */
private val SummerAwayMonths = SampleRange.parts
    .mapIndexed { index, part -> part.copy(spent = part.spent + HolidaySpent[index]) }
    .toPersistentList()

internal val SummerAwayRange = SampleRange.copy(
    parts = SummerAwayMonths,
    months = SummerAwayMonths,
    whereItWent = (
        listOf(SampleWent.first(), sampleSpend("Holidays", HolidaySpent.sum(), Palette.Blue2)) + SampleWent.drop(1)
        ).toPersistentList(),
)

/** The sample's state over a [range] from [from] to [to], as the tab shows a period that isn't a month. */
internal fun sampleRangeState(range: BudgetRange, from: LocalDate, to: LocalDate): BudgetScreenState {
    val period = TimePeriod(
        fromToRange = FromToTimeRange(
            from = from.atStartOfDay().toInstant(ZoneOffset.UTC),
            to = to.plusDays(1).atStartOfDay().minusSeconds(1).toInstant(ZoneOffset.UTC),
        )
    )
    return SampleBudgetState.copy(
        split = null,
        range = range,
        timeRange = period.fromToRange,
        period = period,
        contentPeriod = period,
    )
}

/** [SampleRange] as the tab shows it, from June 1st to November 30th. */
internal val SampleRangeState = sampleRangeState(SampleRange, LocalDate.of(2026, 6, 1), LocalDate.of(2026, 11, 30))

/**
 * The sample's months from [from] to [to], seen on November 15th, 2026, months starting on the 1st:
 * each with what the cycle's month of the same place has, as much of it as lies in the range, and
 * spent as much of it as is gone. A year at a time past three years, merged as the use case merges.
 */
internal fun sampleRange(from: LocalDate, to: LocalDate): BudgetRange {
    val today = SampleToday.localDateNow()
    val months = generateSequence(YearMonth.from(from)) { it.plusMonths(1) }
        .takeWhile { it <= YearMonth.from(to) }
        .toList()
        .mapIndexed { index, month ->
            val first = maxOf(month.atDay(1), from)
            val last = minOf(month.atEndOfMonth(), to)
            val gone = (ChronoUnit.DAYS.between(first, minOf(last, today)) + 1).coerceAtLeast(0)
            val elapsed = gone.toDouble() / month.lengthOfMonth()
            val share = (ChronoUnit.DAYS.between(first, last) + 1).toDouble() / month.lengthOfMonth()
            RangeMonth(
                firstDay = month.atDay(1),
                part = sampleMonth(month, share, elapsed, index % Cycle).copy(
                    first = first,
                    last = last,
                    whole = first == month.atDay(1) && last == month.atEndOfMonth() && last < today,
                    running = today in first..last,
                    cut = first != month.atDay(1) || last != month.atEndOfMonth(),
                ),
                budgets = SampleBudgetSpent.map { it[index % Cycle] * elapsed },
            )
        }
    val years = months.size > MonthsUpTo
    val shown = if (years) byYear(months) else months
    val spent = shown.sumOf { it.part.spent }
    return BudgetRange(
        step = if (years) ChartStep.Year else ChartStep.Month,
        parts = shown.map { it.part }.toPersistentList(),
        months = months.map { it.part }.toPersistentList(),
        // In the sample's proportions, adding up to what the parts spent.
        whereItWent = SampleWent.map { it.copy(amount = it.amount * spent / SampleWent.sumOf(CategorySpend::amount)) }
            .toPersistentList(),
        budgets = RangeBudgets.mapIndexed { index, budget ->
            BudgetSpent(budget, shown.map { it.budgets[index] }.toPersistentList())
        }.toPersistentList(),
    )
}

// A month of the sample's cycle, [months] of it in the range and [elapsed] of it gone.
private fun sampleMonth(month: YearMonth, months: Double, elapsed: Double, cycle: Int) = RangePart(
    first = month.atDay(1),
    last = month.atEndOfMonth(),
    months = months,
    elapsed = elapsed,
    whole = months == 1.0 && elapsed == 1.0,
    running = elapsed > 0 && elapsed < months,
    salary = SampleSalary * months,
    bills = SampleBills[cycle] * months,
    investments = SampleInvested[cycle] * months,
    setAside = SampleSetAside * months,
    spent = SampleSpent[cycle] * if (cycle == November) 1.0 else elapsed,
)

private fun rangeBudget(name: String, amount: Double) = Budget(
    id = BudgetId(UUID.nameUUIDFromBytes(name.toByteArray())),
    name = NotBlankTrimmedString.unsafe(name),
    amount = PositiveDouble.unsafe(amount),
    categories = emptyList(),
    accounts = emptyList(),
    orderNum = 0.0,
)
