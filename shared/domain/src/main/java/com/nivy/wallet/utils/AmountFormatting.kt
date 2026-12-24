package com.nivy.wallet.utils

import com.nivy.wallet.domain.data.NivyCurrency
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import kotlin.math.abs
import kotlin.math.round
import kotlin.math.truncate

// Under these an amount shows as zero: half of the last decimal shown, the 2nd or, of crypto, the 9th.
private const val FiatZero = 0.005
private const val CryptoZero = 0.0000000005

private const val MILLION = 1000000

// From here on thousands would round to 1000.00k.
private const val MILLION_ROUNDED = 999995
private const val N_100K = 100000
private const val THOUSAND = 1000
private const val TWO_DECIMALS = 100

fun String.amountToDoubleOrNull(): Double? {
    return this.normalizeExpression().toDoubleOrNull()
}

fun String.normalizeExpression(): String {
    return this.removeGroupingSeparator()
        .normalizeDecimalSeparator()
        .toAscii()
}

// Some locales format numbers with their own digits, as Arabic does (١٢٣), or their own minus, as Swedish
// does (−), and put marks around them for the reading direction; parsing takes 0-9 and -.
private fun String.toAscii(): String = filterNot { it.category == CharCategory.FORMAT }
    .map { if (it.isDigit()) '0' + it.digitToInt() else it }
    .joinToString("")
    .replace('\u2212', '-')

private fun String.removeGroupingSeparator(): String {
    return replace(localGroupingSeparator(), "")
}

private fun String.normalizeDecimalSeparator(): String {
    return replace(localDecimalSeparator(), ".")
}

fun localDecimalSeparator(): String {
    return DecimalFormatSymbols.getInstance().decimalSeparator.toString()
}

private fun localGroupingSeparator(): String {
    return DecimalFormatSymbols.getInstance().groupingSeparator.toString()
}

// Display Formatting
/** The number with [digits] decimals and no grouping: for a share or a rate, not an amount. */
fun Double.formatDecimals(digits: Int) = "%.${digits}f".format(this)

/** [gain] as a share of [invested], signed, to one decimal: +6.2%; null when nothing is invested. */
fun formatGainPercent(gain: Double, invested: Double): String? =
    if (invested > 0) {
        (gain / invested * Percent).let { (if (it > 0) "+" else "") + it.formatDecimals(1) + "%" }
    } else {
        null
    }

private const val Percent = 100

/** What shows in an amount's place while amounts are hidden ([AmountPrivacy]). */
const val HiddenAmount = "****"

/**
 * What stands for this amount of [currency] while amounts are hidden: [HiddenAmount], with a minus
 * before it where the amount shows one, as its sign and its code stay.
 */
fun Double.masked(currency: NivyCurrency? = null): String =
    if (this < 0 && !showsAsZero(currency)) "-$HiddenAmount" else HiddenAmount

/**
 * [amount] as the app writes one: in [currency]'s format, or, with [shorten], shortened from 100k
 * on (1.25m); while amounts are hidden, [masked]. Without its code; [amountAndCode] adds it.
 */
fun formatAmount(amount: Double, currency: String, shorten: Boolean = false): String =
    if (shorten && shouldShortAmount(amount)) shortenAmount(amount) else amount.format(currency)

/** [amount] as the app writes one, then [currency]'s code: the code always after the number. */
fun amountAndCode(amount: Double, currency: String, shorten: Boolean = false): String =
    "${formatAmount(amount, currency, shorten)} $currency"

/** [amount] and its code as [amountAndCode] writes them, never on two lines where a text wraps. */
fun keptAmount(amount: Double, currency: String): String = amountAndCode(amount, currency).unbroken()

/**
 * What was charged for a model's answers, in US [dollars], most often a part of a cent: with 2 decimals
 * from 0.10 USD on, with 3 below, "under 0.001 USD" for less than that, and "0.00 USD" for nothing. With
 * its code, never on two lines, and hidden as any amount is.
 */
fun costInDollars(dollars: Double): String = when {
    AmountPrivacy.hidden || dollars <= 0 || dollars >= WholeCents -> amountAndCode(dollars, Dollar)
    dollars < LeastCost -> "under ${LeastCost.formatDecimals(CostDecimals)} $Dollar"
    else -> "${dollars.formatDecimals(CostDecimals)} $Dollar"
}.unbroken()

private const val Dollar = "USD"

// From here on 3 decimals would round to 0.100; and the least they show.
private const val WholeCents = 0.0995
private const val LeastCost = 0.001
private const val CostDecimals = 3

/** This text kept on one line inside a longer one that wraps: its spaces don't break. */
fun String.unbroken(): String = replace(' ', NoBreakSpace)

/** This text with each amount in it kept on one line with [currency]'s code after it. */
fun String.amountsUnbroken(currency: String): String = replace(" $currency", "$NoBreakSpace$currency")

private const val NoBreakSpace = '\u00A0'

/** This amount as it shows: in [currencyCode]'s format, or, while amounts are hidden, [masked]. */
fun Double.format(currencyCode: String): String {
    return this.format(NivyCurrency.fromCode(currencyCode))
}

fun Double.format(currency: NivyCurrency?): String =
    if (AmountPrivacy.hidden) masked(currency) else formatAlways(currency)

/**
 * This amount in [currencyCode]'s format, also while amounts are hidden: for what's being typed,
 * and for a text that's saved or read back as a number, which a mask would lose. What's only shown
 * goes by [format].
 */
fun Double.formatAlways(currencyCode: String): String = formatAlways(NivyCurrency.fromCode(currencyCode))

fun Double.formatAlways(currency: NivyCurrency?): String =
    DecimalFormat(if (currency?.isCrypto == true) "#,##0.#########" else "#,##0.00")
        // Never -0.00.
        .format(if (showsAsZero(currency)) 0.0 else this)

/** Whether this amount of [currency] is too small to show: it rounds to 0.00. */
fun Double.showsAsZero(currency: NivyCurrency?): Boolean =
    abs(this) < if (currency?.isCrypto == true) CryptoZero else FiatZero

/** [amount] shortened to thousands or millions (123.46k, 1.25m); while amounts are hidden, [masked]. */
fun shortenAmount(amount: Double): String =
    if (AmountPrivacy.hidden) amount.masked() else shortenAlways(amount)

/** [shortenAmount], also while amounts are hidden: for the balance widget, which reads the setting itself. */
fun shortenAlways(amount: Double): String {
    return when {
        abs(amount) >= MILLION_ROUNDED -> {
            formatShortenedNumber(amount / MILLION, "m")
        }

        abs(amount) >= THOUSAND -> {
            formatShortenedNumber(amount / THOUSAND, "k")
        }

        else -> amount.toString()
    }
}

private fun formatShortenedNumber(
    number: Double,
    extension: String,
): String {
    val rounded = round(number * TWO_DECIMALS) / TWO_DECIMALS
    return if (rounded == truncate(rounded)) {
        "${rounded.toLong()}$extension"
    } else {
        "${rounded.formatDecimals(2)}$extension"
    }
}

fun shouldShortAmount(amount: Double): Boolean {
    return abs(amount) >= N_100K
}

fun formatInt(number: Long): String {
    return DecimalFormat("#,###,###,###").format(number)
}

fun formatInputAmount(
    currency: String,
    amount: String,
    newSymbol: String,
    decimalCountMax: Int = 2,
): String? {
    val newlyEnteredNumberString = amount + newSymbol

    val decimalPartString = newlyEnteredNumberString
        .split(localDecimalSeparator())
        .getOrNull(1)
    val decimalCount = decimalPartString?.length ?: 0

    val amountDouble = newlyEnteredNumberString.amountToDoubleOrNull()

    val decimalCountOkay = NivyCurrency.fromCode(currency)?.isCrypto == true ||
            decimalCount <= decimalCountMax
    if (amountDouble != null && decimalCountOkay) {
        // As a number with decimals, cut: the whole part of -0.55 keeps its minus, -0.
        val whole = DecimalFormat("#,##0").apply { roundingMode = RoundingMode.DOWN }.format(amountDouble)
        return whole + decimalPartString?.let { localDecimalSeparator() + it }.orEmpty()
    }

    return null
}
