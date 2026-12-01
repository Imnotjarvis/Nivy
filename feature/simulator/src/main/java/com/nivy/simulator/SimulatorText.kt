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
import com.nivy.wallet.utils.format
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

/** An amount as the app writes it, without its currency: "1,480.00". */
internal fun amount(value: Double, currency: String): String = value.format(currency)

@Composable
@ReadOnlyComposable
internal fun pressureName(pressure: Pressure): String = stringResource(
    when (pressure) {
        Pressure.Low -> R.string.simulator_pressure_low
        Pressure.Moderate -> R.string.simulator_pressure_moderate
        Pressure.High -> R.string.simulator_pressure_high
    }
)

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
 * What an item does, under its title: "420.00 in November 2027", "60.00 every month, from March
 * 2027", "4,900.00 down in March 2027, then 218.47 a month to March 2032". Money in has a plus.
 * [monthly] is a financing's payment with its cost, in the simulation's currency.
 */
@Composable
@ReadOnlyComposable
internal fun itemNote(kind: SimulationItemKind, currency: String, monthly: Double?): String = when (kind) {
    is SimulationItemKind.Once -> stringResource(
        R.string.simulator_once_note,
        signedIf(kind.income, amount(kind.amount.value, currency)),
        monthYear(kind.month),
    )
    is SimulationItemKind.Repeating -> {
        val value = signedIf(kind.income, amount(kind.amount.value, currency))
        val until = kind.until
        if (until == null) {
            stringResource(
                R.string.simulator_repeating_from,
                value,
                everyPhrase(kind.months.value),
                monthYear(kind.from),
            )
        } else {
            stringResource(
                R.string.simulator_repeating_from_to,
                value,
                everyPhrase(kind.months.value),
                monthYear(kind.from),
                monthYear(until),
            )
        }
    }
    is SimulationItemKind.Financing -> {
        val each = amount(monthly ?: 0.0, currency)
        val last = monthYear(kind.start.plusMonths(kind.payments.value.toLong()))
        if (kind.downPayment.value > 0) {
            stringResource(
                R.string.simulator_financing_down,
                amount(kind.downPayment.value, currency),
                monthYear(kind.start),
                each,
                last,
            )
        } else {
            stringResource(R.string.simulator_financing_no_down, each, monthYear(kind.start.plusMonths(1)), last)
        }
    }
}

private fun signedIf(income: Boolean, amount: String): String = if (income) "+$amount" else amount

private const val ShortNamesUpTo = 12
private const val InitialsUpTo = 24
private const val ShortName = 3
private const val Half = 0.5f
private const val Hundred = 100
private const val MonthsPerYear = 12
