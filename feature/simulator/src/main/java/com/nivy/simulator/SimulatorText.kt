package com.nivy.simulator

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.stringResource
import com.nivy.data.model.SimulationItemKind
import com.nivy.ui.R
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.ui.component.evenly
import com.nivy.wallet.ui.component.monthName
import com.nivy.wallet.ui.component.monthYear
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.HiddenAmount
import com.nivy.wallet.utils.formatAmount
import com.nivy.wallet.utils.formatDecimals
import com.nivy.wallet.utils.unbroken
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.YearMonth
import kotlin.math.roundToInt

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

/**
 * Whether what only hints at an amount is hidden here too, as the share of the income going out: while the app
 * hides some of its amounts and shows others, which, with a share, would tell a hidden one. The simulator
 * mixes balances, income and spending, so all of its amounts are hidden once any of the app's are.
 */
internal val hidesHints: Boolean get() = AmountPrivacy.hidesHint(AmountKind.Mixed)

/** A share as it's shown: as [sharePercent] writes it, or [HiddenAmount] while the simulator [hidesHints]. */
internal fun shownShare(share: Double): String = if (hidesHints) HiddenAmount else sharePercent(share)

/** A yearly rate as a percent, to two decimals: "6.45%". */
internal fun ratePercent(rate: Double): String = "${(rate * Hundred).formatDecimals(2)}%"

/**
 * Whether this amount and [other], both of [currency], are written the same: compared as numbers, each to
 * the last decimal its currency shows, as their texts are the same whichever they are while the app hides
 * its amounts. They're rounded as a phone's number format does, from the digits they read as, a half to
 * the even one.
 */
internal fun Double.readsAs(other: Double, currency: String): Boolean {
    if (!isFinite() || !other.isFinite()) return compareTo(other) == 0
    val decimals = if (NivyCurrency.fromCode(currency)?.isCrypto == true) CryptoDecimals else Decimals
    fun Double.shown(): BigDecimal = toBigDecimal().setScale(decimals, RoundingMode.HALF_EVEN)
    return shown() == other.shown()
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
            stringResource(R.string.simulator_amount_every_to, value, every, monthYear(until).unbroken())
        }
        "$amount\n${stringResource(R.string.simulator_note_from, monthYear(kind.from))}"
    }
    is SimulationItemKind.Financing -> {
        val each = stringResource(
            R.string.simulator_a_month_to,
            formatAmount(monthly ?: 0.0, currency),
            monthYear(kind.start.plusMonths(kind.payments.value.toLong())).unbroken(),
        )
        val start = if (kind.downPayment.value > 0) {
            stringResource(
                R.string.simulator_down_in,
                formatAmount(kind.downPayment.value, currency),
                monthYear(kind.start).unbroken(),
            )
        } else {
            stringResource(R.string.simulator_note_from, monthYear(kind.start.plusMonths(1)))
        }
        "$each\n$start"
    }
}

private fun signedIf(income: Boolean, amount: String): String = if (income) "+$amount" else amount

// The most decimals an amount shows, and one of crypto.
private const val Decimals = 2
private const val CryptoDecimals = 9
private const val ShortNamesUpTo = 12
private const val InitialsUpTo = 24
private const val ShortName = 3
private const val Half = 0.5f
private const val Hundred = 100
internal const val MonthsPerYear = 12
