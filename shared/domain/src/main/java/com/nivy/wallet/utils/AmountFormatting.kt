package com.nivy.wallet.utils

import com.nivy.base.model.NumberDisplayFormat
import com.nivy.wallet.domain.data.NivyCurrency
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.round
import kotlin.math.truncate

/**
 * Half a cent: an amount under it shows as 0.00, two closer than it count as the same, and one
 * rounded to the cent moves by it at most.
 */
const val HalfCent = 0.005

// Under it an amount of crypto shows as zero: half of the last decimal shown, the 9th.
private const val CryptoZero = 0.0000000005

private const val MILLION = 1000000

// From here on thousands would round to 1000.00k.
private const val MILLION_ROUNDED = 999995
private const val N_100K = 100000
private const val THOUSAND = 1000
private const val TWO_DECIMALS = 100

// The decimals an amount of crypto shows, at most.
private const val CryptoDecimals = 9

/** The number this text, written by the formatters here or typed on the number keys, stands for. */
fun String.amountToDoubleOrNull(): Double? {
    return this.normalizeExpression().toDoubleOrNull()
}

/** This text with its numbers as code reads them: no separator between thousands, a dot, 0-9 and -. */
fun String.normalizeExpression(): String {
    val symbols = AppNumberFormat.chosen.symbols()
    return replace(symbols.groupingSeparator.toString(), "")
        .replace(symbols.decimalSeparator.toString(), ".")
        .toAscii()
}

// Some locales format numbers with their own digits, as Arabic does (١٢٣), or their own minus, as Swedish
// does (−), and put marks around them for the reading direction; parsing takes 0-9 and -.
private fun String.toAscii(): String = filterNot { it.category == CharCategory.FORMAT }
    .map { if (it.isDigit()) '0' + it.digitToInt() else it }
    .joinToString("")
    .replace('\u2212', '-')

/** What sets the decimals apart in the format chosen ([AppNumberFormat]): the number keys' own key. */
fun localDecimalSeparator(): String {
    return AppNumberFormat.chosen.symbols().decimalSeparator.toString()
}

// Display Formatting
/**
 * The number with [digits] decimals and no grouping, in [format]: for a share or a rate, not an amount.
 */
fun Double.formatDecimals(digits: Int, format: NumberDisplayFormat = AppNumberFormat.chosen): String =
    rounded(digits, whole = "0", format)

/** The number with [decimals] decimals and its thousands apart: 1,234.5 with one. */
fun Double.formatGrouped(decimals: Int): String = rounded(decimals, whole = "#,##0", AppNumberFormat.chosen)

// With exactly [decimals] decimals, after its whole part in the pattern [whole].
private fun Double.rounded(decimals: Int, whole: String, format: NumberDisplayFormat): String {
    val pattern = if (decimals > 0) "$whole.${"0".repeat(decimals)}" else whole
    return numberFormat(pattern, format).format(roundedHalfUp(decimals))
}

// Half up from the digits the number reads as, so that 1.005 is 1.01: DecimalFormat alone goes by what
// the number holds, a little less, and rounds halves to even. A BigDecimal has no -0, and can't be made
// of NaN nor of the infinities, which are written as they are.
private fun Double.roundedHalfUp(decimals: Int): Number =
    if (isFinite()) toBigDecimal().setScale(decimals, RoundingMode.HALF_UP) else this

/** [gain] as a share of [invested], signed, to one decimal: +6.2%; null when nothing is invested. */
fun formatGainPercent(gain: Double, invested: Double): String? =
    if (invested > 0) formatReturn(gain / invested) else null

/** What was [returned] on the money invested, 0.062 of it, as a percentage, signed, to one decimal: +6.2%. */
fun formatReturn(returned: Double): String =
    (returned * Percent).let { (if (it > 0) "+" else "") + it.formatDecimals(1) + "%" }

private const val Percent = 100

/** What shows in an amount's place while amounts are hidden ([AmountPrivacy]). */
const val HiddenAmount = "****"

/**
 * What stands for this amount of [currency] while amounts are hidden: [HiddenAmount], with a minus
 * before it where the amount shows one, as its sign and its code stay.
 */
fun Double.masked(currency: NivyCurrency? = null): String =
    if (this < 0 && !showsAsZero(currency)) "-$HiddenAmount" else HiddenAmount

/** What stands for this amount of [kind] while those are hidden: [masked], or without its sign where that hides too. */
fun Double.masked(kind: AmountKind, currency: NivyCurrency? = null): String =
    if (AmountPrivacy.hidesSign(kind)) HiddenAmount else masked(currency)

/** The plus before an [amount] of this [kind] where it's more than nothing: none where its sign hides. */
fun plusSign(amount: Double, kind: AmountKind): String =
    if (amount > 0 && !AmountPrivacy.hidesSign(kind)) "+" else ""

/** [amount], of this [kind], after its plus or its minus, or neither where its sign hides; without its code. */
fun signedAmount(amount: Double, currency: String, kind: AmountKind = AmountKind.Mixed): String {
    val sign = if (amount >= 0) "+" else "-"
    return (if (AmountPrivacy.hidesSign(kind)) "" else sign) + abs(amount).format(currency, kind)
}

/**
 * [amount] as the app writes one: in [currency]'s format, or, with [shorten], shortened from 100k
 * on (1.25m); while amounts of its [kind] are hidden, [masked]. Without its code; [amountAndCode] adds it.
 */
fun formatAmount(
    amount: Double,
    currency: String,
    shorten: Boolean = false,
    kind: AmountKind = AmountKind.Mixed,
): String = if (shorten && shouldShortAmount(amount)) shortenAmount(amount, kind) else amount.format(currency, kind)

/** [amount], of this [kind], as the app writes one, then [currency]'s code: the code always after the number. */
fun amountAndCode(amount: Double, currency: String, kind: AmountKind = AmountKind.Mixed): String =
    "${formatAmount(amount, currency, kind = kind)} $currency"

/** [amount] and its code as [amountAndCode] writes them, never on two lines where a text wraps. */
fun keptAmount(amount: Double, currency: String, kind: AmountKind = AmountKind.Mixed): String =
    amountAndCode(amount, currency, kind).unbroken()

/**
 * What was charged for a model's answers, in US [dollars], most often a part of a cent: with 2 decimals
 * from 0.10 USD on, with 3 below, "under 0.001 USD" for less than that, and "0.00 USD" for nothing. With
 * its code, never on two lines, and hidden as an amount of its [kind] is.
 */
fun costInDollars(dollars: Double, kind: AmountKind = AmountKind.Mixed): String = when {
    AmountPrivacy.hides(kind) || dollars <= 0 || dollars >= WholeCents -> amountAndCode(dollars, Dollar, kind)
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

/** This amount as it shows: in [currencyCode]'s format, or, while amounts of its [kind] are hidden, [masked]. */
fun Double.format(currencyCode: String, kind: AmountKind = AmountKind.Mixed): String =
    format(NivyCurrency.fromCode(currencyCode), kind)

fun Double.format(currency: NivyCurrency?, kind: AmountKind = AmountKind.Mixed): String =
    if (AmountPrivacy.hides(kind)) masked(kind, currency) else formatAlways(currency)

/**
 * This amount in [currencyCode]'s format, also while amounts are hidden: for what's being typed,
 * and for a text that's saved or read back as a number, which a mask would lose. What's only shown
 * goes by [Double.format]. Its separators are [format]'s: the one chosen, which it's read back with
 * too, or, for the balance widget, the setting as it read it.
 */
fun Double.formatAlways(currencyCode: String, format: NumberDisplayFormat = AppNumberFormat.chosen): String =
    formatAlways(NivyCurrency.fromCode(currencyCode), format)

fun Double.formatAlways(currency: NivyCurrency?, format: NumberDisplayFormat = AppNumberFormat.chosen): String =
    numberFormat(if (currency?.isCrypto == true) "#,##0.#########" else "#,##0.00", format)
        // Never -0.00.
        .format(if (showsAsZero(currency)) 0.0 else this)

/** Whether this amount of [currency] is too small to show: it rounds to 0.00. */
fun Double.showsAsZero(currency: NivyCurrency?): Boolean =
    abs(this) < if (currency?.isCrypto == true) CryptoZero else HalfCent

/** [amount] shortened to thousands or millions (123.46k, 1.25m); while amounts of its [kind] are hidden, [masked]. */
fun shortenAmount(amount: Double, kind: AmountKind = AmountKind.Mixed): String =
    if (AmountPrivacy.hides(kind)) amount.masked(kind) else shortenAlways(amount)

/**
 * [shortenAmount], also while amounts are hidden, in [format]: for the balance widget, which reads both
 * settings itself. An amount under a thousand has nothing to shorten, and keeps the decimals it has.
 */
fun shortenAlways(amount: Double, format: NumberDisplayFormat = AppNumberFormat.chosen): String {
    return when {
        abs(amount) >= MILLION_ROUNDED -> {
            formatShortenedNumber(amount / MILLION, "m", format)
        }

        abs(amount) >= THOUSAND -> {
            formatShortenedNumber(amount / THOUSAND, "k", format)
        }

        else -> numberFormat("0.#########", format).format(amount.roundedHalfUp(CryptoDecimals))
    }
}

private fun formatShortenedNumber(
    number: Double,
    extension: String,
    format: NumberDisplayFormat,
): String {
    val rounded = round(number * TWO_DECIMALS) / TWO_DECIMALS
    return rounded.rounded(if (rounded == truncate(rounded)) 0 else 2, whole = "0", format) + extension
}

fun shouldShortAmount(amount: Double): Boolean {
    return abs(amount) >= N_100K
}

fun formatInt(number: Long): String {
    return numberFormat("#,###,###,###").format(number)
}

/**
 * [amount], a text the number keys wrote, with [newSymbol] typed after it and its thousands apart
 * again; null when that isn't an amount of [currency], or has too many decimals for one.
 */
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
        val whole = numberFormat("#,##0").apply { roundingMode = RoundingMode.DOWN }.format(amountDouble)
        return whole + decimalPartString?.let { localDecimalSeparator() + it }.orEmpty()
    }

    return null
}
