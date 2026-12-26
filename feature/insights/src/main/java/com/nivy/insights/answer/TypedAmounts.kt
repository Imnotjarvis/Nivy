package com.nivy.insights.answer

import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.utils.HiddenAmount
import kotlin.math.abs

/**
 * The amounts the person typed in the [question], to hide while the app hides its own: each number worth
 * 100 or more, but for a year's, and any with a currency beside it: a symbol, a code, [currency]'s in
 * small letters too, or its name, as "euros". A percent is none, nor is a smaller number, as of months.
 * They're read however they're typed: "5,000", "5 000", "5k", "1.2 million" or "five thousand". The amounts
 * [set] another way, as with a slider, are hidden however small they are, as those are amounts for sure.
 */
internal class TypedAmounts(question: String, private val currency: String, set: List<Double> = emptyList()) {
    // Of the two "5.000" may be, the larger: the other, 5, isn't what was typed.
    private val given = set + numbersIn(question).filter { !it.percent && !it.isYear }
        .mapNotNull { number -> number.values.maxOrNull() }
        .filter { it >= Large }

    /** [words], the question's or its answer's, with [HiddenAmount] in the place of each of them. */
    fun hiddenIn(words: String): String = buildString {
        var from = 0
        numbersIn(words).filter { it.isAmountIn(words) }.forEach { number ->
            append(words, from, number.range.first).append(HiddenAmount)
            from = number.range.last + 1
        }
        append(words, from, words.length)
    }

    private fun WrittenNumber.isAmountIn(words: String): Boolean = !percent &&
        (values.any { value -> given.any { abs(it - value) < Closeness } } || hasCurrencyIn(words))

    private fun WrittenNumber.hasCurrencyIn(words: String): Boolean {
        val before = words.take(range.first).trimEnd()
        val after = words.drop(range.last + 1).trimStart()
        val unitBefore = before.lastOrNull()?.takeIf { it.isSymbol() }?.toString()
            ?: before.takeLastWhile(Char::isLetterOrDigit).takeIf { it.isCurrency() }
        return after.firstOrNull()?.isSymbol() == true || after.takeWhile(Char::isLetterOrDigit).isCurrency() ||
            // In "5 EUR 3 times" it's the 5's, not the 3's.
            unitBefore != null && before.dropLast(unitBefore.length).trimEnd().lastOrNull()?.isDigit() != true
    }

    private fun Char.isSymbol() = category == CharCategory.CURRENCY_SYMBOL

    private fun String.isCurrency() = isNotEmpty() &&
        (equals(currency, ignoreCase = true) || this in Codes || lowercase().removeSuffix("s") in Names)

    private companion object {
        const val Large = 100.0

        // Less than a cent: 8.2 million, worked out, isn't 8,200,000 to the last digit.
        const val Closeness = 0.005
        val Codes by lazy { NivyCurrency.getAvailable().mapTo(mutableSetOf()) { it.code } }

        // The names currencies commonly go by in a sentence, without the "s" of more than one.
        val Names = setOf(
            "euro", "dollar", "buck", "cent", "pound", "quid", "franc", "yen", "yuan", "rupee", "peso", "lira",
            "dirham", "krona", "krone", "kronor", "kroner", "kr", "zloty", "zł",
        )
    }
}

// A number as it's written in a text, over [range]: what it may stand for, its [values], none for a date,
// and whether it's a [percent] or [isYear].
private class WrittenNumber(
    val range: IntRange,
    val values: List<Double>,
    val percent: Boolean,
    val isYear: Boolean,
)

private fun numbersIn(text: String): Sequence<WrittenNumber> = NumberPattern.findAll(text.inAscii()).map { match ->
    val (digits, scale, words) = match.destructured
    WrittenNumber(
        range = match.range,
        values = if (digits.isEmpty()) listOf(valueOf(words)) else valuesOf(digits).map { it * timesOf(scale) },
        percent = match.groupValues.last().isNotEmpty(),
        isYear = match.value.matches(Year),
    )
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

// A number in digits as English writes it, 1,234.56, or as much of Europe does, 1.234,56, its thousands
// also set apart by a space or an apostrophe, or as India does, 12,34,567.
private fun valuesOf(digits: String): List<Double> = digits.filterNot { it in Gaps }.let { number ->
    listOfNotNull(
        number.takeIf { it.matches(EnglishNumber) || it.matches(IndianNumber) }?.replace(",", ""),
        number.takeIf { it.matches(EuropeanNumber) }?.replace(".", "")?.replace(',', '.'),
    ).map { it.toDouble() }.distinct()
}

// A number in words, "two hundred and fifty thousand": what comes before a thousand, or a larger one,
// is how many of them there are.
private fun valueOf(words: String): Double {
    var sum = 0.0
    var part = 0.0
    words.lowercase().split(' ', '-').forEach { word ->
        val times = Scales[word]
        when {
            word == "hundred" -> part = maxOf(part, 1.0) * timesOf(word)
            times != null -> {
                sum += maxOf(part, 1.0) * times
                part = 0.0
            }
            else -> part += Units[word] ?: 0.0
        }
    }
    return sum + part
}

private fun timesOf(scale: String): Double = scale.lowercase().let { Scales[it] ?: Scales[it.removeSuffix("s")] } ?: 1.0

private val Units: Map<String, Double> = (
    listOf(
        "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve",
        "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen",
    ).mapIndexed { index, word -> word to index + 1.0 } +
        listOf("twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety")
            .mapIndexed { index, word -> word to (index + 2) * 10.0 }
    ).toMap()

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

// 0-9, as the text is read with its digits in ASCII.
private const val Digits = """[0-9]{1,3}(?:[$Gaps][0-9]{3})+(?![0-9])(?:[.,][0-9]+)?|[0-9]+(?:[.,][0-9]+)*"""

private val Word = (Units.keys + ScalesInWords.keys).joinToString("|", prefix = "(?:", postfix = ")")

// Digits and then "k", "million" or the like, or words; then, for a percent, "%" or "percent".
private val NumberPattern = Regex(
    """(?:($Digits)(?:\s?(${Scales.keys.joinToString("|")})s?\b)?|\b($Word(?:(?: and |[ -])$Word)*)\b)""" +
        """(\s*(?:%|per\s?cent))?""",
    RegexOption.IGNORE_CASE,
)

private val Year = Regex("""20[1-9][0-9]""")

private val EnglishNumber = Regex("""[0-9]+(?:,[0-9]{3})*(?:\.[0-9]+)?""")

private val IndianNumber = Regex("""[0-9]{1,2}(?:,[0-9]{2})+,[0-9]{3}(?:\.[0-9]+)?""")

private val EuropeanNumber = Regex("""[0-9]+(?:\.[0-9]{3})*(?:,[0-9]+)?""")
