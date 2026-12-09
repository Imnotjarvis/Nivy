package com.nivy.simulator

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.nivy.data.model.SimulationItemKind
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.colors.incomeGreen
import com.nivy.design.system.colors.upcomingOrange
import com.nivy.ui.R
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.domain.pure.simulator.Pressure
import com.nivy.wallet.ui.component.evenly
import com.nivy.wallet.utils.formatAmount
import java.time.YearMonth
import kotlin.math.roundToInt

/** [month]'s name: "March". */
@Composable
@ReadOnlyComposable
internal fun monthName(month: YearMonth): String = Month.fromMonthValue(month.monthValue).displayName()

/** [month]'s name and year: "March 2027". */
@Composable
@ReadOnlyComposable
internal fun monthYear(month: YearMonth): String =
    stringResource(R.string.trends_month_year, monthName(month), month.year)

/**
 * The labels under a chart of [months], a slot each: short names for a year, initials for two,
 * and for five each January's year.
 */
@Composable
@ReadOnlyComposable
internal fun monthAxis(months: List<YearMonth>): List<Pair<Float, String>> = when {
    months.size <= ShortNamesUpTo -> evenly(months.map { monthName(it).take(ShortName) })
    months.size <= InitialsUpTo -> evenly(months.map { monthName(it).take(1) })
    else -> months.indices.filter { months[it].monthValue == 1 }
        .map { index -> (index + Half) / months.size to months[index].year.toString() }
}

/** [share] of the money in, as a percent: "89%"; more than all of it when nothing comes in. */
internal fun sharePercent(share: Double): String =
    if (share.isFinite()) "${(share * Hundred).roundToInt()}%" else "∞"

/** A yearly rate as a percent, to two decimals: "6.45%". */
internal fun ratePercent(rate: Double): String = "%.2f%%".format(rate * Hundred)

/** A pressure's color: green when low, orange when moderate, red when high, readable on [background]. */
@Composable
@ReadOnlyComposable
internal fun pressureColor(pressure: Pressure, background: Color = MaterialTheme.colorScheme.background): Color =
    when (pressure) {
        Pressure.Low -> incomeGreen(background)
        Pressure.Moderate -> upcomingOrange(background)
        Pressure.High -> expenseRed(background)
    }

/** How often a repeating amount falls, in a sentence: "every month", "every year", "every 3 months". */
@Composable
@ReadOnlyComposable
internal fun everyPhrase(months: Int): String = when (months) {
    1 -> stringResource(R.string.simulator_every_month)
    MonthsPerYear -> stringResource(R.string.simulator_every_year)
    else -> stringResource(R.string.simulator_every_months, months)
}

/**
 * What an item does, under its title, an amount a line with when it falls: "420.00 in November
 * 2027"; "60.00 every month", then "From March 2027"; "218.47 a month to March 2032", then
 * "4,900.00 down in March 2027", or without a down payment "From April 2027". Money in has a plus.
 * [monthly] is a financing's payment with its cost, in the simulation's currency. A month after
 * "to" or "in" stays on a line with that word and its year.
 */
@Composable
@ReadOnlyComposable
internal fun itemNote(kind: SimulationItemKind, currency: String, monthly: Double?): String = when (kind) {
    is SimulationItemKind.Once -> stringResource(
        R.string.simulator_once_note,
        signedIf(kind.income, formatAmount(kind.amount.value, currency)),
        monthYear(kind.month),
    )
    is SimulationItemKind.Repeating -> {
        val value = signedIf(kind.income, formatAmount(kind.amount.value, currency))
        val every = everyPhrase(kind.months.value)
        val until = kind.until
        val amount = if (until == null) {
            stringResource(R.string.simulator_amount_every, value, every)
        } else {
            stringResource(R.string.simulator_amount_every_to, value, every, boundMonthYear(until))
        }
        "$amount\n${stringResource(R.string.simulator_note_from, monthYear(kind.from))}"
    }
    is SimulationItemKind.Financing -> {
        val each = stringResource(
            R.string.simulator_a_month_to,
            formatAmount(monthly ?: 0.0, currency),
            boundMonthYear(kind.start.plusMonths(kind.payments.value.toLong())),
        )
        val start = if (kind.downPayment.value > 0) {
            stringResource(
                R.string.simulator_down_in,
                formatAmount(kind.downPayment.value, currency),
                boundMonthYear(kind.start),
            )
        } else {
            stringResource(R.string.simulator_note_from, monthYear(kind.start.plusMonths(1)))
        }
        "$each\n$start"
    }
}

// [month]'s name and year, kept on one line: "March 2027".
@Composable
@ReadOnlyComposable
private fun boundMonthYear(month: YearMonth): String = monthYear(month).replace(' ', NoBreak)

private fun signedIf(income: Boolean, amount: String): String = if (income) "+$amount" else amount

private const val ShortNamesUpTo = 12
private const val InitialsUpTo = 24
private const val ShortName = 3
private const val Half = 0.5f
private const val Hundred = 100
private const val NoBreak = '\u00A0'
internal const val MonthsPerYear = 12
