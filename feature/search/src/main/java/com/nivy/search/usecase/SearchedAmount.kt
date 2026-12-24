package com.nivy.search.usecase

import com.nivy.data.model.PositiveValue
import com.nivy.wallet.utils.formatAlways
import com.nivy.wallet.utils.normalizeExpression
import kotlin.math.abs

/**
 * An amount typed in Search, found by the digits typed: "24" in the amounts from 24.00 to 24.99,
 * "24.5" in those from 24.50 to 24.59 and "24.50" in that one alone. It's read as a row writes it,
 * "-1,800.00 EUR", in any country's way, or with less of it: its sign, which finds money in and out
 * alike, its thousands' separators and its currency can be left out.
 */
internal class SearchedAmount private constructor(
    private val readings: List<Reading>,
    // Its code, as far as it was typed.
    private val currency: String,
) {
    /**
     * Whether [value], as the app writes it, has the whole number typed, and starts with the decimals
     * typed. It's found by them also while the app hides its amounts.
     */
    fun isIn(value: PositiveValue): Boolean {
        val code = value.asset.code
        return code.startsWith(currency, ignoreCase = true) && readings.any { it.isIn(value.amount.value, code) }
    }

    // What the digits typed may stand for: a [whole] number, and its [decimals] as far as they go.
    private class Reading(private val whole: String, private val decimals: String) {
        private val number = "$whole.${decimals}0".toDouble()

        // Only an amount this near can start with it: writing each one there is would be slow.
        fun isIn(amount: Double, currency: String): Boolean = abs(amount - number) <= 1 && run {
            val written = amount.formatAlways(currency).normalizeExpression()
            written.substringBefore('.') == whole && written.substringAfter('.', "").startsWith(decimals)
        }
    }

    companion object {
        /** The amount [typed], or null when it's anything else, as a name or a date is. */
        fun from(typed: String): SearchedAmount? {
            val (number, currency) = Typed.matchEntire(typed.plain())?.destructured ?: return null
            return readingsOf(number).takeIf { it.isNotEmpty() }?.let { SearchedAmount(it, currency) }
        }

        // "1,800" is 1800, or, of a crypto, may be 1.800: both are looked for.
        private fun readingsOf(number: String): List<Reading> = listOfNotNull(
            number.takeIf(Whole::matches)?.let { Reading(it.digits(), decimals = "") },
            WithDecimals.matchEntire(number)?.destructured?.let { (whole, separator, decimals) ->
                Reading(whole.digits(), decimals).takeIf { Whole.matches(whole) && separator !in whole }
            },
        )

        // Without a currency's symbol, and in 0-9, a point and a comma where a phone writes others, as
        // one in Arabic does.
        private fun String.plain() = filterNot { it.category == CharCategory.CURRENCY_SYMBOL }
            .map { if (it.isDigit()) '0' + it.digitToInt() else OtherSeparators[it] ?: it }
            .joinToString("")
            .trim()

        private fun String.digits() = filter(Char::isDigit)
    }
}

// Arabic's decimal and thousands separators and its comma, and the Adlam script's comma.
private val OtherSeparators = mapOf('\u066B' to '.', '\u066C' to ',', '\u060C' to ',', '\u2E41' to ',')

// What may set thousands apart, in one country or another: a point, a comma, an apostrophe or a
// space, as typed or as a phone writes it.
private const val Separators = """.,'’ \u00A0\u202F"""

// An amount as it's typed: a sign, a number, and its currency's code or the start of it. The digits
// are 0-9, not \d, which takes more of them on a phone, some that don't make a number.
private val Typed = Regex("""[-+−]?\s*([0-9][0-9$Separators]*?)\s*([A-Za-z]*)""")

// With its thousands set apart, or not; by two digits before the last three, as in India, too.
private val Whole = Regex("""0|[1-9][0-9]*|[1-9][0-9]{0,2}([$Separators])(?:[0-9]{2,3}\1)*[0-9]{3}""")

private val WithDecimals = Regex("""(.+)([.,])([0-9]*)""")
