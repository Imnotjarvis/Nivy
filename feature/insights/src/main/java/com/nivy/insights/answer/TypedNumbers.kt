package com.nivy.insights.answer

import com.nivy.base.model.NumberDisplayFormat
import com.nivy.insights.answer.Measure.Amount
import com.nivy.insights.answer.Measure.Count
import com.nivy.insights.answer.Measure.Factor
import com.nivy.insights.answer.Measure.Share
import com.nivy.insights.answer.Measure.Typed
import com.nivy.insights.answer.Measure.Whole
import com.nivy.wallet.utils.AppNumberFormat
import com.nivy.wallet.utils.symbols
import kotlin.math.abs

/**
 * The numbers the person typed in their [questions], the oldest first, each as it may be meant: "5,000", "5.000",
 * "5 000", "5000" and "5k" are one number, in the digits of any script, and "two" and "half" are numbers too. As a
 * gap may also part two numbers, "3 500" is a 3 and a 500 as well. With them go the amounts [set] another way, as
 * with a slider. They're the only ones an answer may repeat in its words, and, but for the calendar's, the only
 * plain numbers a formula may hold: any other is one the model came up with.
 *
 * An answer may repeat a number as a percent, or count with it as a share, only when it may be one. A number typed
 * with "%" or "percent" is one. One typed bare may be one, as well as an amount or a count, when
 * - a percent follows it in the same breath, as the 10 of "10 or 20%", or
 * - it's 100 or less, and the number typed just before it, in the same question or an earlier one, is a percent or
 *   may be one: "And 30?" after "What if I set aside 20%?", and then "And 40?".
 *
 * An amount of money never is one: a number with a currency beside it, as "50 EUR" or "50€", the [currency]'s code
 * in small letters too, or with "a day", "a week", "a month" or "a year" right after it, or "per month" or "/month".
 * A bare number after it isn't one either. Nor are the amounts [set], which come between no two typed numbers.
 */
internal class TypedNumbers(questions: List<String>, currency: String = "", set: List<Double> = emptyList()) {
    private val typed = typedIn(questions, currency) + set.map { TypedNumber(text = null, values = listOf(it)) }

    /** Whether the person typed every number in [words]. */
    fun holdAllOf(words: String): Boolean = InDigits.findAll(words.inAscii()).all { match ->
        holds(numberOf(match)) || partedIn(match).let { it.isNotEmpty() && it.all(::holds) }
    }

    private fun holds(number: TypedNumber): Boolean = typed.filter { it.percent || it.mayBePercent || !number.percent }
        .any { it.text == number.text || it.values.any(number.values::contains) }

    /**
     * [words], the model's, with the numbers in them in the separators of the [format]: the model spells
     * them as English does, and 5,000 reads as five where a comma sets the decimals apart. One spelled just as
     * the person typed it stays so, and so does one spelled as Europe does, 5.000 for "5k": with a 5 of theirs
     * too, as in "5k in 5 months", it's still the larger of the two it may be.
     */
    fun respelledIn(words: String, format: NumberDisplayFormat = AppNumberFormat.chosen): String {
        val symbols = format.symbols()
        return InDigits.replace(words) { match ->
            val (number, scale) = match.destructured
            val theirs = valuesOf(number).filter { value -> typed.any { value * timesOf(scale) in it.values } }
            if (typed.any { it.text == number } || theirs.isEmpty() || theirs.max() != englishValueOf(number)) {
                match.value
            } else {
                match.value.map { char ->
                    when (char) {
                        ',' -> symbols.groupingSeparator
                        '.' -> symbols.decimalSeparator
                        else -> char
                    }
                }.joinToString("")
            }
        }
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

// A number typed as [text], null for one set another way, what it may stand for, its [values], whether it's typed as a
// [percent], and whether, typed bare, it [mayBePercent] too.
private data class TypedNumber(
    val text: String?,
    val values: List<Double>,
    val percent: Boolean = false,
    val mayBePercent: Boolean = false,
) {
    // What a formula may hold of it.
    val inFormulas: List<Quantity>
        get() = values.flatMap { value ->
            val share = value / PercentWhole
            val itself = Quantity(value, if (percent) setOf(Typed) else setOf(Typed, Amount, Count))
            if (percent || mayBePercent) {
                listOf(1 + share, 1 - share).map { Quantity(it, Typed) } + itself + Quantity(share, setOf(Typed, Share))
            } else {
                listOf(itself, Quantity(share, Typed))
            }
        }
}

// The numbers in the [questions], in order, each followed by those a gap in it may part.
private fun typedIn(questions: List<String>, currency: String): List<TypedNumber> {
    var afterPercent = false
    return questions.map { it.inAscii() }.flatMap { question ->
        InDigitsOrWords.findAll(question).toList().flatMap { match ->
            val number = numberOf(match)
            val end = match.range.last + 1
            val isMoney = question.hasCurrencyBeside(match.range, currency) || EachPeriod.matchesAt(question, end)
            val upToWhole = number.values.isNotEmpty() && number.values.all { it <= PercentWhole }
            val mayBePercent = !number.percent && !isMoney &&
                (OnToPercent.matchesAt(question, end) || afterPercent && upToWhole)
            afterPercent = number.percent || mayBePercent
            listOf(number.copy(mayBePercent = mayBePercent)) + partedIn(match)
        }
    }
}

private fun numberOf(match: MatchResult): TypedNumber {
    val (number, scale, percent) = match.destructured
    return TypedNumber(number, valuesOf(number).map { it * timesOf(scale) }, percent.isNotEmpty())
}

// The numbers of the one in this [match] when each gap in it parts two: 3 and 500 for "3 500". None without a gap.
private fun partedIn(match: MatchResult): List<TypedNumber> =
    if (GapsIn.matches(match.groupValues[1])) Parted.findAll(match.value).map(::numberOf).toList() else emptyList()

// A number in words, or in digits as English writes it, 1,234.56, or as much of Europe does, 1.234,56, its thousands
// also set apart by a gap. None for a date.
private fun valuesOf(number: String): List<Double> = Words[number.lowercase()] ?: listOfNotNull(
    englishValueOf(number),
    number.withoutGaps().takeIf(EuropeanNumber::matches)?.replace(".", "")?.replace(',', '.')?.toDouble(),
).distinct()

private fun englishValueOf(number: String): Double? =
    number.withoutGaps().takeIf(EnglishNumber::matches)?.replace(",", "")?.toDouble()

private fun timesOf(scale: String): Double = Scales[scale.lowercase()] ?: 1.0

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

// 0-9, as the text is read with its digits in ASCII: with no gap in them, or with one between their thousands.
private const val DigitsAlone = """[0-9]+(?:[.,][0-9]+)*"""
private const val Digits = """(?:$DigitsWithGaps|$DigitsAlone)"""

private const val Percent = """(?:%|per\s?cent)"""

// What may come after a number: "k", "hundred" or "thousand", then "%" or "percent".
private const val After = """\s?(k\b|hundred\b|thousand\b)?\s*($Percent)?"""

// What comes after a number typed in one breath with a percent: " or 20%", ", 15 or 20 percent", "-20%", " vs 20%".
// Each number is taken whole, by (?>), as there are too many ways to part a long "1,2,3" to try them all.
private val OnToPercent = Regex(
    "(?:\\s*(?:,|-|\u2013|/|or\\b|and\\b|to\\b|vs\\b\\.?)\\s*(?>$Digits))+\\s*$Percent",
    RegexOption.IGNORE_CASE,
)

// What comes after an amount that's for each of so many days: " a month", "/month", " per week".
private val EachPeriod =
    Regex("""\s*(?:(?:a|per|each|every)\s+|/\s*)(?:day|week|month|year)\b""", RegexOption.IGNORE_CASE)

private val InDigits = Regex("($Digits)$After", RegexOption.IGNORE_CASE)

private val GapsIn = Regex(DigitsWithGaps)

private val Parted = Regex("($DigitsAlone)$After", RegexOption.IGNORE_CASE)

private val InDigitsOrWords =
    Regex("($Digits|\\b(?:${Words.keys.joinToString("|")})\\b)$After", RegexOption.IGNORE_CASE)

// No thousands after a 0 alone: "0,125" is an eighth as Europe writes it, and never 125.
private val EnglishNumber = Regex("""(?!0,)[0-9]+(?:,[0-9]{3})*(?:\.[0-9]+)?""")

private val EuropeanNumber = Regex("""(?!0\.)[0-9]+(?:\.[0-9]{3})*(?:,[0-9]+)?""")
