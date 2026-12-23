package com.nivy.insights.answer

import com.nivy.insights.answer.Measure.Amount
import com.nivy.insights.answer.Measure.Count
import com.nivy.insights.answer.Measure.Factor
import com.nivy.insights.answer.Measure.Share
import com.nivy.insights.answer.Measure.Typed
import com.nivy.insights.answer.Measure.Whole
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.utils.HiddenAmount
import kotlin.math.abs

/**
 * The numbers the person typed in the [question], each as it may be meant: "5,000", "5.000", "5000"
 * and "5k" are one number, and "two" and "half" are numbers too. They're the only ones an answer may
 * repeat in its words, and, but for the calendar's, the only plain numbers a formula may hold: any
 * other is one the model came up with.
 */
internal class TypedNumbers(question: String?) {
    private val typed = numbersIn(question.orEmpty(), InDigitsOrWords)

    /** Whether the person typed every number in [words]. */
    fun holdAllOf(words: String): Boolean = numbersIn(words, InDigits).all { number ->
        typed.any { it.text == number.text || it.values.any(number.values::contains) }
    }

    /**
     * What a plain [number] may measure in a formula; nothing when it's one the model came up with. One
     * the person typed scales a value, or stands for one itself: an amount or a count, or, as a percent,
     * a share, 0.4 for "40%"; and that much more or less scales by 1.4 and 0.6. The calendar's only
     * scale, and 1 is the whole of a share.
     */
    fun measuresOf(number: Double): Set<Measure> = (typed.flatMap { it.inFormulas } + Anyones)
        .filter { abs(it.value - number) <= Closeness * maxOf(1.0, abs(it.value)) }
        .flatMapTo(mutableSetOf()) { it.measures }

    private companion object {
        // The months, weeks and days in a year, and the days in a week; and the whole of a share.
        val Anyones = listOf(12.0, 52.0, 365.0, 7.0).map { Quantity(it, Factor) } + Quantity(1.0, Whole)

        // How close a number has to be to a typed one to be it, for a percent's fraction and its rounding.
        const val Closeness = 1e-9
    }
}

/**
 * The amounts among the numbers the person typed in the [question], to hide while the app hides its own:
 * each worth 100 or more, but for a year's, and any with a currency beside it, a symbol or a code,
 * [currency]'s in small letters too. A percent is none, nor is a smaller number, as of months.
 */
internal class TypedAmounts(question: String, private val currency: String) {
    // The larger of the two "5.000" may be: the other, 5, isn't what was typed.
    private val values = InDigitsOrWords.findAll(question).mapNotNull { match ->
        val number = match.toNumber()
        number.values.maxOrNull()?.takeIf { value ->
            val large = value >= Large && !(match.value.trim().matches(Year))
            !number.percent && (large || hasCurrency(question, match.range))
        }
    }.toSet()

    /** [words], the question's or its answer's, with [HiddenAmount] in the place of each of them. */
    fun hiddenIn(words: String): String = if (values.isEmpty()) {
        words
    } else {
        InDigitsOrWords.replace(words) { match ->
            val number = match.toNumber()
            if (number.percent || number.values.none(values::contains)) {
                match.value
            } else {
                HiddenAmount + match.value.takeLastWhile(Char::isWhitespace)
            }
        }
    }

    private fun hasCurrency(question: String, number: IntRange): Boolean {
        val before = question.take(number.first).trimEnd()
        val after = question.drop(number.last + 1).trimStart()
        return before.lastOrNull().isSymbol() || after.firstOrNull().isSymbol() ||
            before.takeLastWhile(Char::isLetterOrDigit).isCode() || after.takeWhile(Char::isLetterOrDigit).isCode()
    }

    private fun Char?.isSymbol() = this?.category == CharCategory.CURRENCY_SYMBOL

    private fun String.isCode() = isNotEmpty() && (equals(currency, ignoreCase = true) || this in Codes)

    private companion object {
        const val Large = 100.0
        val Year = Regex("""20[1-9]\d""")
        val Codes by lazy { NivyCurrency.getAvailable().mapTo(mutableSetOf()) { it.code } }
    }
}

// A number typed as [text], what it may stand for, its [values], and whether it's typed as a [percent].
private data class TypedNumber(val text: String, val values: List<Double>, val percent: Boolean) {
    // What a formula may hold of it.
    val inFormulas: List<Quantity>
        get() = values.flatMap { value ->
            val share = value / PercentWhole
            if (percent) {
                listOf(value, 1 + share, 1 - share).map { Quantity(it, Typed) } + Quantity(share, setOf(Typed, Share))
            } else {
                listOf(Quantity(value, setOf(Typed, Amount, Count)), Quantity(share, Typed))
            }
        }
}

private fun numbersIn(text: String, pattern: Regex): List<TypedNumber> =
    pattern.findAll(text).map { it.toNumber() }.toList()

private fun MatchResult.toNumber(): TypedNumber {
    val (number, scale, percent) = destructured
    val times = Scales[scale.lowercase()] ?: 1.0
    return TypedNumber(number, valuesOf(number).map { it * times }, percent = percent.isNotEmpty())
}

// A number in words, or in digits as English writes it, 1,234.56, or as much of Europe does, 1.234,56.
// None for a date.
private fun valuesOf(number: String): List<Double> = Words[number.lowercase()] ?: listOfNotNull(
    number.takeIf(EnglishNumber::matches)?.replace(",", ""),
    number.takeIf(EuropeanNumber::matches)?.replace(".", "")?.replace(',', '.'),
).map { it.toDouble() }.distinct()

private const val PercentWhole = 100.0

// What a number in words stands for; half and a quarter as what they multiply and divide by.
private val Words: Map<String, List<Double>> = mapOf(
    "half" to listOf(0.5, 2.0),
    "third" to listOf(3.0),
    "quarter" to listOf(0.25, 4.0),
    "double" to listOf(2.0),
    "twice" to listOf(2.0),
    "two" to listOf(2.0),
    "three" to listOf(3.0),
    "four" to listOf(4.0),
    "five" to listOf(5.0),
    "six" to listOf(6.0),
    "seven" to listOf(7.0),
    "eight" to listOf(8.0),
    "nine" to listOf(9.0),
    "ten" to listOf(10.0),
    "eleven" to listOf(11.0),
    "twelve" to listOf(12.0),
    "hundred" to listOf(100.0),
    "thousand" to listOf(1_000.0),
)

private val Scales = mapOf("k" to 1_000.0, "hundred" to 100.0, "thousand" to 1_000.0)

private const val Digits = """\d+(?:[.,]\d+)*"""

// What may come after a number: "k", "hundred" or "thousand", then "%" or "percent".
private const val After = """\s?(k\b|hundred\b|thousand\b)?\s*(%|per\s?cent)?"""

private val InDigits = Regex("($Digits)$After", RegexOption.IGNORE_CASE)

private val InDigitsOrWords =
    Regex("($Digits|\\b(?:${Words.keys.joinToString("|")})\\b)$After", RegexOption.IGNORE_CASE)

private val EnglishNumber = Regex("""\d+(?:,\d{3})*(?:\.\d+)?""")

private val EuropeanNumber = Regex("""\d+(?:\.\d{3})*(?:,\d+)?""")
