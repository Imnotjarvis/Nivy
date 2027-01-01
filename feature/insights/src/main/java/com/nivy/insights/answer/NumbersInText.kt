package com.nivy.insights.answer

import com.nivy.wallet.domain.data.NivyCurrency

// How a number is found in a text and read, the same for what reads one to count with it ([TypedNumbers]) and for what
// hides it ([TypedAmounts]).

/**
 * A number as it's [written] in a text, over [range]: in [digits], none for one in words. What it may stand for are its
 * [values], of them those it has as [english] writes it: 5 for "5.000", which is 5,000 in much of Europe. A date has
 * none. A [percent] is one with "%", "percent" or "percentage" after it.
 */
internal class WrittenNumber(
    val range: IntRange,
    val written: String,
    val digits: String,
    val english: List<Double>,
    val values: List<Double>,
    val percent: Boolean,
) {
    /**
     * The numbers in this one when each gap or "and" in it parts two: 3 and 500 for "3 500", or 500 and 2,000 for
     * "five hundred and two thousand". None without one.
     */
    val parted: List<WrittenNumber>
        get() = if (Parting in written) numbersIn(written.replace(Parting, "\n")).toList() else emptyList()
}

/**
 * The numbers in a [text], in order, in the digits of any script: as English writes them, 1,234.56, or as much of
 * Europe does, 1.234,56, their thousands also set apart by a gap, or as India does, 12,34,567; with "k", "million" or
 * the like after them; or in words, "two hundred and fifty thousand".
 */
internal fun numbersIn(text: String): Sequence<WrittenNumber> = NumberPattern.findAll(text.inAscii()).map { match ->
    val (digits, scale, words) = match.destructured
    val asInEurope = digits.map { char -> if (char == ',') '.' else if (char == '.') ',' else char }.joinToString("")
    val english = if (digits.isEmpty()) listOf(valueOf(words)) else valuesOf(digits, scale)
    val values = (english + valuesOf(asInEurope, scale)).distinct()
    WrittenNumber(match.range, match.value, digits, english, values, percent = match.groupValues.last().isNotEmpty())
}

/** This text with each number in it as [write] has it, by what it is and how it's written here. */
internal fun String.withNumbers(write: (WrittenNumber, String) -> String): String = buildString {
    val text = this@withNumbers
    var from = 0
    numbersIn(text).forEach { number ->
        append(text, from, number.range.first).append(write(number, text.substring(number.range)))
        from = number.range.last + 1
    }
    append(text, from, text.length)
}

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

// What a number in [digits] as English writes them may stand for, with the [scale] after it, to the last digit, as 8.2
// million is 8,200,000. An "m" may also be for meters, minutes or months.
private fun valuesOf(digits: String, scale: String): List<Double> {
    val number = digits.filterNot { it in Gaps }.takeIf(EnglishNumber::matches)?.replace(",", "") ?: return emptyList()
    val scaled = number.toBigDecimal() * (Scales[scale.lowercase()] ?: 1.0).toBigDecimal()
    return listOfNotNull(scaled.toDouble(), number.toDouble().takeIf { scale.equals("m", ignoreCase = true) })
}

// A number in words, "two hundred and fifty thousand": what comes before a thousand, or a larger one, is how many of
// them there are.
private fun valueOf(words: String): Double {
    var sum = 0.0
    var part = 0.0
    words.lowercase().split(' ', '-').forEach { word ->
        val times = Scales[word]
        when {
            times == null -> part += Units[word] ?: 0.0
            word == "hundred" -> part = maxOf(part, 1.0) * times
            else -> {
                sum += maxOf(part, 1.0) * times
                part = 0.0
            }
        }
    }
    return sum + part
}

private val Units: Map<String, Double> =
    listOf(
        "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve",
        "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen",
    ).withIndex().associate { (index, word) -> word to index + 1.0 } +
        listOf("twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety")
            .withIndex().associate { (index, word) -> word to (index + 2) * 10.0 }

private val ScalesInWords = mapOf(
    "hundred" to 100.0,
    "thousand" to 1_000.0,
    "lakh" to 100_000.0,
    "million" to 1_000_000.0,
    "crore" to 10_000_000.0,
    "billion" to 1_000_000_000.0,
)

private val Scales = ScalesInWords +
    mapOf("k" to 1_000.0, "grand" to 1_000.0, "m" to 1_000_000.0, "mln" to 1_000_000.0, "bn" to 1_000_000_000.0)

// What sets thousands apart where neither a point nor a comma does: a space, one that doesn't break,
// narrow or not, an apostrophe, or Fula's own mark.
private const val Gaps = " \u00A0\u202F'\u2019\u2E41"

private val Parting = Regex("(?<=[0-9])[$Gaps](?=[0-9])| and ", RegexOption.IGNORE_CASE)

// 0-9, as the text is read with its digits in ASCII: the thousands set apart by a gap, or none in it.
private const val Digits = """[0-9]{1,3}(?:[$Gaps][0-9]{3})+(?![0-9])(?:[.,][0-9]+)?|[0-9]+(?:[.,][0-9]+)*"""

private val Scale = ScalesInWords.keys.joinToString("|", prefix = "(?:", postfix = ")\\b")

private val Word = (Units.keys + ScalesInWords.keys).joinToString("|", prefix = "(?:", postfix = ")\\b")

// What's between two words of one number: "hundred and five", "twenty-five", "five hundred". "Two and five" are two.
private val Within = "(?:(?<=$Scale)(?: and |[ -])|(?<=ty)[ -]|[ -](?=$Scale))"

// Digits and then "k", "million" or the like, or words; then, for a percent, "%", "percent" or "percentage".
private val NumberPattern = Regex(
    """(?:($Digits)(?:\s?(${Scales.keys.joinToString("|")})s?\b)?|\b($Word(?:$Within$Word)*))""" +
        """(\s*(?:%|per\s?cent(?:age)?))?""",
    RegexOption.IGNORE_CASE,
)

// Its thousands apart, or as India has them, 12,34,567. None after a 0 alone: "0,125" is an eighth as Europe writes
// it, and never 125.
private val EnglishNumber =
    Regex("""(?:(?!0,)[0-9]+(?:,[0-9]{3})*|[0-9]{1,2}(?:,[0-9]{2})+,[0-9]{3})(?:\.[0-9]+)?""")
