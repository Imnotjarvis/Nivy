package com.nivy.reports.insights

import androidx.compose.runtime.Immutable
import com.nivy.base.kotlinxserilzation.KSerializerLocalDate
import com.nivy.base.kotlinxserilzation.KSerializerYearMonth
import com.nivy.reports.trends.AccountSides
import com.nivy.reports.trends.DaysInWeek
import com.nivy.reports.trends.ForecastMonths
import com.nivy.reports.trends.ShiftRow
import com.nivy.reports.trends.SpendingCalendar
import com.nivy.reports.trends.TrendsDetail
import com.nivy.reports.trends.TrendsRange
import com.nivy.reports.trends.accountSides
import com.nivy.reports.trends.changeSince
import com.nivy.reports.trends.defaultTarget
import com.nivy.reports.trends.row
import com.nivy.reports.trends.yearMonth
import com.nivy.wallet.domain.pure.forecast.AmountLine
import com.nivy.wallet.domain.pure.forecast.Band
import com.nivy.wallet.domain.pure.forecast.Curve
import com.nivy.wallet.domain.pure.forecast.SpreadPoints
import com.nivy.wallet.domain.pure.spending.DayAmount
import com.nivy.wallet.domain.pure.spending.DayParts
import kotlinx.collections.immutable.toImmutableList
import kotlinx.serialization.Serializable
import java.math.BigDecimal
import java.math.MathContext
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

// What each panel Trends lends an answer shows: all it draws, as the answer keeps it, taken from the
// page's own detail of a range of months.

/**
 * The net worth at each month's end, [worth], from the month [from] on: over one of Trends' [range]s, and
 * at the end of the month before it where the range is measured from there. [ahead] are the months ahead as
 * likely, none with too few months past to forecast from. [adjusted] is the net worth adjusted for
 * inflation, null where Trends has none. Its change is counted from the end of the month [since], when
 * it's a later one than the first.
 */
@Serializable
@Immutable
internal data class NetWorthShown(
    val currency: String,
    val range: TrendsRange,
    @Serializable(with = KSerializerYearMonth::class) val from: YearMonth,
    val worth: List<Double>,
    val ahead: List<Band> = emptyList(),
    val adjusted: List<Double>? = null,
    @Serializable(with = KSerializerYearMonth::class) val since: YearMonth? = null,
) {
    init {
        require(worth.size >= MinMonths) { "A line runs between $MinMonths months or more" }
        require(startAt in worth.indices) { "Its change is counted from one of its months" }
    }

    /** The months it has before its [range]'s: the one the range is measured from the end of, if any. */
    val lead: Int get() = (worth.size - (range.months ?: worth.size)).coerceAtLeast(0)

    /** The net worth its change is counted from. */
    val start: Double get() = worth[startAt]

    // The month its change is counted from, by its place among them.
    private val startAt: Int get() = from.until(since ?: from, ChronoUnit.MONTHS).toInt()
}

/** What the accounts held and owed at each month's end, their [sides], from the month [from] on. */
@Serializable
@Immutable
internal data class AccountsShown(
    val currency: String,
    @Serializable(with = KSerializerYearMonth::class) val from: YearMonth,
    val sides: AccountSides,
) {
    init {
        require((sides.owned + sides.owed).distinctBy { it.values.size }.size == 1) { "Each side has every month" }
    }

    /**
     * The account that held the most at the end of the last month, by its name, and how much: the first
     * of two that held as much, never the others together; null when none held anything.
     */
    val most: Pair<String, Double>?
        get() = sides.owned
            .mapNotNull { held -> held.account?.let { it.name to held.values.last() } }
            .maxByOrNull { (_, amount) -> amount }
            ?.takeIf { (_, amount) -> amount > 0 }
}

/** The categories whose spending shifted, the biggest [shifts] first. */
@Serializable
@Immutable
internal data class ShiftsShown(val currency: String, val shifts: List<ShiftRow>)

/** What's spent on average on each weekday, Monday first, in each part of the day: a row of [cells] a weekday. */
@Serializable
@Immutable
internal data class PunchCardShown(val currency: String, val cells: List<List<Double>>) {
    init {
        require(cells.size == DaysInWeek && cells.all { it.size == DayParts.size }) { "Each weekday has every part" }
    }
}

/**
 * What was spent on each day of the last weeks, from the Monday [start] on: null for a day before the
 * range, or still to come. The [levels] are the amounts from which a day is darker, and [topDay] is the
 * one that cost the most, the [topAmount].
 */
@Serializable
@Immutable
internal data class CalendarShown(
    val currency: String,
    @Serializable(with = KSerializerLocalDate::class) val start: LocalDate,
    val amounts: List<Double?>,
    val levels: List<Double>,
    @Serializable(with = KSerializerLocalDate::class) val topDay: LocalDate,
    val topAmount: Double,
) {
    /** The calendar, for its panel to draw: its top day's amount hides with any, as an answer's all do. */
    fun calendar(): SpendingCalendar = SpendingCalendar(
        start = start,
        amounts = amounts.toImmutableList(),
        levels = levels.toImmutableList(),
        top = DayAmount(topDay, topAmount),
    )
}

/**
 * Where the net worth may end in each month ahead, the first of them [from]: a ridge a month, how
 * thickly the simulated [runs] end along the amounts from [lo] to [hi], set against the [target]; and
 * the [nearest] month as likely. The runs themselves aren't kept.
 */
@Serializable
@Immutable
internal data class OutlookShown(
    val currency: String,
    @Serializable(with = KSerializerYearMonth::class) val from: YearMonth,
    val runs: Int,
    val lo: Double,
    val hi: Double,
    val ridges: List<List<Double>>,
    val nearest: Band,
    val target: Double,
) {
    init {
        require(ridges.all { it.size == SpreadPoints }) { "A ridge has $SpreadPoints points" }
    }

    /** The ridges' curves, for their chart to draw. */
    fun curves(): List<Curve> {
        val line = AmountLine(lo, hi)
        return ridges.map { Curve(line, it.toDoubleArray()) }
    }
}

/**
 * The net worth over [detail]'s months, from the end of the one before them where the range is measured
 * from it; null for a month alone, or with nothing in any of them.
 */
internal fun netWorthShown(detail: TrendsDetail, currency: String): NetWorthShown? {
    val start = detail.start
    val worth = listOfNotNull(start?.netWorth) + detail.months.map { it.netWorth }
    if (worth.size < MinMonths || worth.all { it == 0.0 }) return null
    return NetWorthShown(
        currency = currency,
        range = detail.range,
        from = start?.period?.yearMonth() ?: detail.from,
        worth = worth,
        ahead = detail.outlook?.months.orEmpty(),
        adjusted = detail.adjustedNetWorth?.let { listOfNotNull(start?.netWorth) + it.values },
        since = changeSince(detail.months)?.yearMonth(),
    )
}

/** The accounts over [detail]'s months; null for a month alone, or with none that held or owed anything. */
internal fun accountsShown(detail: TrendsDetail, currency: String): AccountsShown? {
    if (detail.months.size < MinMonths || (detail.accounts.isEmpty() && detail.owed.isEmpty())) return null
    return AccountsShown(currency, detail.from, accountSides(detail.accounts, detail.owed))
}

/** The categories that shifted over [detail]'s full months; null when none did. */
internal fun shiftsShown(detail: TrendsDetail, currency: String): ShiftsShown? {
    if (detail.shifts.isEmpty()) return null
    return ShiftsShown(currency, detail.shifts.map { it.row() })
}

/** When in the week money went over [detail]'s months; null with nothing spent at a known time. */
internal fun punchCardShown(detail: TrendsDetail, currency: String): PunchCardShown? {
    val cells = detail.punchCard ?: return null
    if (cells.all { row -> row.all { it <= 0 } }) return null
    return PunchCardShown(currency, cells)
}

/** The last weeks of [detail]'s days; null with nothing spent on any, a calendar of blank days on the page. */
internal fun calendarShown(detail: TrendsDetail, currency: String): CalendarShown? {
    val calendar = detail.calendar ?: return null
    val top = calendar.top ?: return null
    return CalendarShown(
        currency = currency,
        start = calendar.start,
        amounts = calendar.amounts,
        levels = calendar.levels,
        topDay = top.day,
        topAmount = top.amount,
    )
}

/**
 * Where the months after [detail]'s may end, the target where the page has it at first; null with too
 * few months past to simulate them from, or when the runs all end alike.
 */
internal fun outlookShown(detail: TrendsDetail, currency: String): OutlookShown? {
    val outlook = detail.outlook ?: return null
    val nearest = outlook.months.firstOrNull() ?: return null
    if (outlook.spread.size < ForecastMonths) return null
    val line = outlook.spread.first().together.line
    return OutlookShown(
        currency = currency,
        from = detail.months.last().period.yearMonth().plusMonths(1),
        runs = outlook.spread.first().ends.size,
        lo = line.lo,
        hi = line.hi,
        ridges = outlook.spread.map { month -> month.together.heights.map(::toKeep) },
        nearest = nearest,
        target = defaultTarget(nearest.likely),
    )
}

// The first of the detail's months.
private val TrendsDetail.from: YearMonth get() = months.first().period.yearMonth()

// A ridge's [height] in few digits, all a chart's pixels can show of it.
private fun toKeep(height: Double): Double = BigDecimal(height).round(MathContext(HeightDigits)).toDouble()

// A line needs two months to run between.
private const val MinMonths = 2
private const val HeightDigits = 4
