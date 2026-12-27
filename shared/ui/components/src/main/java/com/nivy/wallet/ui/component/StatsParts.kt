package com.nivy.wallet.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.asMark
import com.nivy.design.system.colors.toComposeColor
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.LocalTimeProvider
import com.nivy.ui.time.TimeFormatter
import com.nivy.wallet.LocalPeriodState
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.domain.pure.simulator.Pressure
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.formatGrouped
import com.nivy.wallet.utils.masked
import com.nivy.wallet.utils.numberFormat
import com.nivy.wallet.utils.unbroken
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

// What the stats screens, the month in detail and Trends, and Budgets write and draw alike.

/** [day]'s date, without its weekday. */
@Composable
@ReadOnlyComposable
fun dayLabel(day: LocalDate): String = with(LocalTimeFormatter.current) {
    day.atStartOfDay().format(TimeFormatter.Style.DateOnly(includeWeekDay = false))
}

/** [day] by its name while it's near: "Yesterday", "Today" or "Tomorrow"; null for any other. */
@Composable
@ReadOnlyComposable
fun nearDayName(day: LocalDate): String? {
    val today = LocalTimeProvider.current.localDateNow()
    return when (day) {
        today.minusDays(1) -> stringResource(R.string.yesterday)
        today -> stringResource(R.string.today)
        today.plusDays(1) -> stringResource(R.string.tomorrow)
        else -> null
    }
}

/** [day] by its name while it's near ([nearDayName]), or its date ([dayLabel]). */
@Composable
@ReadOnlyComposable
fun dayName(day: LocalDate): String = nearDayName(day) ?: dayLabel(day)

/** The [day] an answer's figures are of: "Today" on it, and its date from the next on, as an answer is kept. */
@Composable
@ReadOnlyComposable
fun todayLabel(day: LocalDate): String =
    if (day == LocalTimeProvider.current.localDateNow()) stringResource(R.string.today) else dayLabel(day)

/** [month]'s name in the app's language: "March". */
@Composable
@ReadOnlyComposable
fun monthName(month: YearMonth): String = Month.fromMonthValue(month.monthValue).displayName()

/** [month]'s name and year: "March 2027". */
@Composable
@ReadOnlyComposable
fun monthYear(month: YearMonth): String = stringResource(R.string.trends_month_year, monthName(month), month.year)

/** [month]'s name, with its year when it isn't this year's: "October", "October 2025". */
@Composable
@ReadOnlyComposable
fun monthLabel(month: YearMonth): String =
    if (month.year == LocalTimeProvider.current.localDateNow().year) monthName(month) else monthYear(month)

/**
 * [period]'s name on its own, away from the month bar that names it on its page: a month with its
 * year, "March 2026", or by its first and last days where months start on another day than the 1st;
 * any other period as the bar has it.
 */
@Composable
@ReadOnlyComposable
fun periodName(period: TimePeriod): String {
    val month = period.month
    val startDay = LocalPeriodState.current.startDayOfMonth
    return if (month != null && startDay == 1) {
        monthYear(YearMonth.of(period.year ?: LocalTimeProvider.current.localDateNow().year, month.monthValue))
    } else {
        period.toDisplayShort(
            startDateOfMonth = startDay,
            timeConverter = LocalTimeConverter.current,
            timeProvider = LocalTimeProvider.current,
            timeFormatter = LocalTimeFormatter.current,
        )
    }
}

/**
 * A chart's point by its [step]: a day's date; a month's short name, with its year when the chart
 * [spansYears]; a year.
 */
@Composable
@ReadOnlyComposable
fun pointLabel(point: LocalDate, step: ChartStep, spansYears: Boolean): String = when (step) {
    ChartStep.Day -> dayLabel(point)
    ChartStep.Month -> {
        val name = Month.fromMonthValue(point.monthValue).displayName().take(ShortMonth)
        if (spansYears) stringResource(R.string.trends_month_year, name, point.year) else name
    }
    ChartStep.Year -> "${point.year}"
}

/**
 * The months from [first] to [last] by their short names, "Jun - Oct", as a chart names them; one
 * alone, its name; with the years at both ends when they're two. Kept on one line: on a narrow
 * phone the line breaks before them, not between them.
 */
@Composable
@ReadOnlyComposable
fun monthsSpan(first: YearMonth, last: YearMonth): String {
    val years = first.year != last.year
    val from = pointLabel(first.atDay(1), ChartStep.Month, spansYears = years).unbroken()
    val to = pointLabel(last.atDay(1), ChartStep.Month, spansYears = years).unbroken()
    return if (first == last) from else stringResource(R.string.buckets_months_span, from, to)
}

/**
 * The [hours] of a part of the day, from the first to the end of the last, as the phone's clock
 * writes times: "06:00–12:00", or "6:00 AM–12:00 PM" in 12-hour time.
 */
@Composable
@ReadOnlyComposable
fun dayPartHours(hours: IntRange): String = with(LocalTimeFormatter.current) {
    stringResource(R.string.month_hours, formatHour(hours.first), formatHour(hours.last + 1))
}

/** A weekday's name in the app's language, read from the composition so a change of language redraws it. */
@Composable
@ReadOnlyComposable
fun weekdayName(day: DayOfWeek, style: TextStyle): String =
    day.getDisplayName(style, LocalConfiguration.current.locales[0])

/** A category's own color, in minimal colors its grey as a mark ([asMark]), and grey for none. */
fun categoryColor(category: Category?): Color = category?.color?.value?.toComposeColor()?.asMark() ?: Gray

/** An account's own color, in minimal colors its grey as a mark ([asMark]). */
fun accountColor(account: Account): Color = account.color.value.toComposeColor().asMark()

/**
 * An amount without its decimals when it's whole, as a size band's edge. The sizes are fixed,
 * whoever's purchases they count, so they show also while amounts are hidden.
 */
fun wholeOrCents(amount: Double): String = amount.formatGrouped(decimals = if (amount == floor(amount)) 0 else 2)

/** An amount whole, with its thousands apart: 8,450; while amounts of its [kind] are hidden, [masked]. */
fun wholeAmount(amount: Double, kind: AmountKind = AmountKind.Mixed): String =
    if (AmountPrivacy.hides(kind)) amount.masked(kind) else amount.formatGrouped(0)

/**
 * A forecast's amount, as round as it deserves: to 10 from 100 on, whole below; while amounts of its
 * [kind] are hidden, [masked].
 */
fun approxAmount(amount: Double, kind: AmountKind = AmountKind.Mixed): String {
    if (AmountPrivacy.hides(kind)) return amount.masked(kind)
    val step = if (abs(amount) >= ApproxFrom) ApproxStep else 1.0
    return numberFormat("#,##0").format((amount / step).roundToInt() * step)
}

/** A month's money pressure, by name: "Low", "Moderate" or "High". */
@Composable
@ReadOnlyComposable
fun pressureName(pressure: Pressure): String = stringResource(
    when (pressure) {
        Pressure.Low -> R.string.simulator_pressure_low
        Pressure.Moderate -> R.string.simulator_pressure_moderate
        Pressure.High -> R.string.simulator_pressure_high
    }
)

private const val ApproxFrom = 100.0
private const val ApproxStep = 10.0
private const val ShortMonth = 3
