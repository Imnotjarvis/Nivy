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
 * The numbers the person typed in their [questions], the oldest first, each as it may be meant ([numbersIn]): "5,000",
 * "5.000", "5 000", "5000", "5k" and "five thousand" are one number, and "half" is one too. As a gap may also part two
 * numbers, "3 500" is a 3 and a 500 as well. With them go the amounts [set] another way, as with a slider. They're the
 * only ones an answer may repeat in its words, and, but for the calendar's, the only plain numbers a formula may hold:
 * any other is one the model came up with.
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
    private val typed = typedIn(questions, currency) + set.map { TypedNumber(listOf(it)) } +
        questions.flatMap { it.lowercase().split(NotInWord) }.mapNotNull { Fractions[it]?.let(::TypedNumber) }

    /**
     * Whether the person typed every number in [words]. Of those in words only an amount is looked at, one from a
     * hundred up: less is mostly a count, and "one hundred percent" and "every hundred" are the whole a share is of.
     */
    fun holdAllOf(words: String): Boolean = numbersIn(words.replace(EveryHundred, "")).all { number ->
        val isNoAmount = number.digits.isEmpty() && (number.percent || number.values.all { it < PercentWhole })
        isNoAmount || holds(number) || number.parted.let { it.isNotEmpty() && it.all(::holds) }
    }

    private fun holds(number: WrittenNumber): Boolean =
        typed.filter { it.percent || it.mayBePercent || !number.percent }
            .any { it.isSpelledAs(number) || it.values.any(number.values::contains) }

    /**
     * [words], the model's, with the numbers in them in the separators of the [format]: the model spells
     * them as English does, and 5,000 reads as five where a comma sets the decimals apart. One spelled just as
     * the person typed it stays so, and so does one spelled as Europe does, 5.000 for "5k": with a 5 of theirs
     * too, as in "5k in 5 months", it's still the larger of the two it may be.
     */
    fun respelledIn(words: String, format: NumberDisplayFormat = AppNumberFormat.chosen): String {
        val symbols = format.symbols()
        return words.withNumbers { number, written ->
            val theirs = number.values.filter { value -> typed.any { value in it.values } }
            if (typed.any { it.isSpelledAs(number) } || theirs.isEmpty() || theirs.max() !in number.english) {
                written
            } else {
                written.map { char ->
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

// A number typed, or set another way: what it may stand for, its [values], the [digits] it's typed in, none for one in
// words, whether it's typed as a [percent], and whether, typed bare, it [mayBePercent] too.
private data class TypedNumber(
    val values: List<Double>,
    val digits: String = "",
    val percent: Boolean = false,
    val mayBePercent: Boolean = false,
) {
    constructor(number: WrittenNumber, mayBePercent: Boolean = false) :
        this(number.values, number.digits, number.percent, mayBePercent)

    // A date too, which has no values.
    fun isSpelledAs(number: WrittenNumber): Boolean = digits.isNotEmpty() && digits == number.digits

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

// The numbers in the [questions], in order, each followed by those a gap or an "and" in it may part.
private fun typedIn(questions: List<String>, currency: String): List<TypedNumber> {
    var afterPercent = false
    return questions.map { it.inAscii() }.flatMap { question ->
        val numbers = numbersIn(question).toList()

        // Whether a percent follows the number at [index] in one breath.
        fun isOnToPercent(index: Int): Boolean {
            val next = numbers.getOrNull(index + 1) ?: return false
            val between = question.substring(numbers[index].range.last + 1, next.range.first)
            return OnTo.matches(between) && (next.percent || isOnToPercent(index + 1))
        }
        numbers.flatMapIndexed { index, number ->
            val isMoney = question.hasCurrencyBeside(number.range, currency) ||
                EachPeriod.matchesAt(question, number.range.last + 1)
            val upToWhole = number.values.isNotEmpty() && number.values.all { it <= PercentWhole }
            val mayBePercent = !number.percent && !isMoney && (isOnToPercent(index) || afterPercent && upToWhole)
            afterPercent = number.percent || mayBePercent
            listOf(TypedNumber(number, mayBePercent)) + number.parted.map { TypedNumber(it) }
        }
    }
}

private const val PercentWhole = 100.0

// Half and a quarter as what they multiply and divide by.
private val Fractions = mapOf("half" to listOf(0.5, 2.0), "quarter" to listOf(0.25, 4.0), "third" to listOf(3.0)) +
    listOf("double", "twice").associateWith { listOf(2.0) }

private val EveryHundred = Regex("""\b(?:every|each|per|out of a) hundred\b""", RegexOption.IGNORE_CASE)

private val NotInWord = Regex("""\W+""")

// What's between two numbers typed in one breath: "10 or 20%", "10, 15 or 20 percent", "10-20%", "10 vs 20%".
private val OnTo = Regex("\\s*(?:,|-|\u2013|/|or\\b|and\\b|to\\b|vs\\b\\.?)\\s*", RegexOption.IGNORE_CASE)

// What comes after an amount that's for each of so many days: " a month", "/month", " per week".
private val EachPeriod =
    Regex("""\s*(?:(?:a|per|each|every)\s+|/\s*)(?:day|week|month|year)\b""", RegexOption.IGNORE_CASE)
