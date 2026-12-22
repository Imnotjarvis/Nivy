package com.nivy.budgets.insights

import androidx.compose.runtime.Immutable
import com.nivy.base.kotlinxserilzation.KSerializerYearMonth
import com.nivy.budgets.buckets.CarryLines
import com.nivy.budgets.buckets.HalfCent
import com.nivy.budgets.buckets.LeftByDay
import com.nivy.budgets.buckets.PaceNote
import com.nivy.budgets.buckets.chargedLaterOnChart
import com.nivy.budgets.buckets.leftByDay
import com.nivy.budgets.buckets.paceNote
import com.nivy.budgets.buckets.showsChart
import com.nivy.budgets.range.BudgetRange
import com.nivy.budgets.range.RangeTimes
import com.nivy.budgets.range.SalaryWent
import com.nivy.budgets.range.SoFar
import com.nivy.budgets.range.partPoint
import com.nivy.budgets.range.rangeTimes
import com.nivy.budgets.range.salaryWent
import com.nivy.budgets.range.soFar
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.domain.pure.split.MonthSplit
import kotlinx.serialization.Serializable
import java.time.YearMonth
import kotlin.math.abs

// What each panel the Budgets tab lends an answer shows: all it draws, as the answer keeps it, taken
// from the tab's own figures. Amounts in the base currency, named with them.

/**
 * What the buckets built up from the month [since] to the running one, as Buckets so far has it: the
 * bars of the parts of [times], and each bucket's total, all in [soFar].
 */
@Serializable
@Immutable
internal data class BucketsHeldShown(
    val currency: String,
    @Serializable(with = KSerializerYearMonth::class) val since: YearMonth,
    val times: RangeTimes,
    val soFar: SoFar,
) {
    init {
        require(soFar.bars.size == times.parts.size) { "Each part has a bar's place" }
    }
}

/** Where each month's salary went, as Where the salary went has it: [went], over the parts of [times]. */
@Serializable
@Immutable
internal data class SalaryBarsShown(val currency: String, val times: RangeTimes, val went: SalaryWent) {
    init {
        require(went.bars.size == times.parts.size) { "Each part has a bar" }
    }
}

/**
 * The running month's spending money, as Spending money left has it: what's [left] of all that was
 * [free], day by day on its chart, [byDay], the [pace] it keeps, and what's spent but [chargedLater],
 * when something is, all its own; and, while what earlier months didn't spend carries over, what
 * they [carry] into it.
 */
@Serializable
@Immutable
internal data class SpendingLeftShown(
    val currency: String,
    val left: Double,
    val free: Double,
    val byDay: LeftByDay,
    val pace: PaceNote,
    val chargedLater: Double? = null,
    val carry: CarryLines? = null,
)

/**
 * What the buckets built up over [range], with months from [startDayOfMonth] on: null without a salary
 * in it to fill them, or while they hold nothing, to the cent.
 */
internal fun bucketsHeldShown(range: BudgetRange, currency: String, startDayOfMonth: Int): BucketsHeldShown? {
    val soFar = soFar(range)?.takeIf { hasSalary(range) && holdsSomething(it) } ?: return null
    return BucketsHeldShown(
        currency = currency,
        since = YearMonth.from(partPoint(range.months.first(), ChartStep.Month, startDayOfMonth)),
        times = rangeTimes(range, startDayOfMonth),
        soFar = soFar,
    )
}

/**
 * Where the salary of [range] went, a fixed amount a month or, [salaryFromIncome], each month's income,
 * with months from [startDayOfMonth] on: null without a salary in it.
 */
internal fun salaryBarsShown(
    range: BudgetRange,
    currency: String,
    startDayOfMonth: Int,
    salaryFromIncome: Boolean,
): SalaryBarsShown? {
    if (!hasSalary(range)) return null
    return SalaryBarsShown(currency, rangeTimes(range, startDayOfMonth), salaryWent(range, salaryFromIncome))
}

/**
 * What's left of the spending money of the running month, which [split] splits, with what earlier
 * months [carry] into it: null until its salary is known, and when the other buckets take all of it,
 * as the tab then has no chart either.
 */
internal fun spendingLeftShown(split: MonthSplit, currency: String, carry: CarryLines? = null): SpendingLeftShown? {
    if (split.salary <= 0 || !showsChart(split)) return null
    return SpendingLeftShown(
        currency = currency,
        left = split.left,
        free = split.free,
        byDay = leftByDay(split),
        pace = paceNote(split),
        chargedLater = chargedLaterOnChart(split),
        carry = carry,
    )
}

// Whether a month of the range has a salary, set or from its income.
private fun hasSalary(range: BudgetRange): Boolean = range.parts.any { it.salary > 0 }

// Whether a bucket holds something, above zero or below it: the three may still add up to nothing.
private fun holdsSomething(soFar: SoFar): Boolean =
    listOf(soFar.invested, soFar.setAside, soFar.notSpent).any { abs(it) >= HalfCent }
