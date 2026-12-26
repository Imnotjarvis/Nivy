package com.nivy.insights.answer

import com.nivy.wallet.domain.data.NivyCurrency

// How a number is found in a text, the same for what reads one to count with it ([TypedNumbers]) and for what hides it
// ([TypedAmounts]).

/**
 * This text with any script's digits as 0-9, and Arabic's marks between them, its comma too, as English's, each in
 * its place.
 */
internal fun String.inAscii(): String = map { char ->
    when {
        char.isDigit() -> '0' + char.digitToInt()
        char == '\u066B' -> '.'
        char == '\u066C' || char == '\u060C' -> ','
        else -> char
    }
}.joinToString("")

// What sets thousands apart where neither a point nor a comma does: a space, one that doesn't break,
// narrow or not, an apostrophe, or Fula's own mark.
private const val Gaps = " \u00A0\u202F'\u2019\u2E41"

/** A number in 0-9 whose thousands are set apart by a gap: "5 000", "1 234,56" or "1'234.56". */
internal const val DigitsWithGaps = """[0-9]{1,3}(?:[$Gaps][0-9]{3})+(?![0-9])(?:[.,][0-9]+)?"""

/** This number without the gaps between its thousands. */
internal fun String.withoutGaps(): String = filterNot { it in Gaps }

/**
 * Whether the number over this [range] of a text has a currency beside it: a symbol, a code, [currency]'s in small
 * letters too, or its name, as "euros".
 */
internal fun String.hasCurrencyBeside(range: IntRange, currency: String): Boolean {
    val before = take(range.first).trimEnd()
    val after = drop(range.last + 1).trimStart()
    val unitBefore = before.lastOrNull()?.takeIf { it.isSymbol() }?.toString()
        ?: before.takeLastWhile(Char::isLetterOrDigit).takeIf { it.isCurrency(currency) }
    return after.firstOrNull()?.isSymbol() == true || after.takeWhile(Char::isLetterOrDigit).isCurrency(currency) ||
        // In "5 EUR 3 times" it's the 5's, not the 3's.
        unitBefore != null && before.dropLast(unitBefore.length).trimEnd().lastOrNull()?.isDigit() != true
}

private fun Char.isSymbol() = category == CharCategory.CURRENCY_SYMBOL

private fun String.isCurrency(currency: String) = isNotEmpty() &&
    (equals(currency, ignoreCase = true) || this in Codes || lowercase().removeSuffix("s") in Names)

private val Codes by lazy { NivyCurrency.getAvailable().mapTo(mutableSetOf()) { it.code } }

// The names currencies commonly go by in a sentence, without the "s" of more than one.
private val Names = setOf(
    "euro", "dollar", "buck", "cent", "pound", "quid", "franc", "yen", "yuan", "rupee", "peso", "lira",
    "dirham", "krona", "krone", "kronor", "kroner", "kr", "zloty", "zł",
)
