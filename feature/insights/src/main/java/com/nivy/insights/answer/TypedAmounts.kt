package com.nivy.insights.answer

import com.nivy.wallet.utils.HiddenAmount
import kotlin.math.abs

/**
 * The amounts the person typed in the [question], to hide while the app hides its own: each number worth
 * 100 or more, but for a year's, and any with a currency beside it: a symbol, a code, [currency]'s in
 * small letters too, or its name, as "euros". A percent is none, nor is a smaller number, as of months.
 * They're read however they're typed: "5,000", "5 000", "5k", "1.2 million" or "five thousand". The amounts
 * [set] another way, as with a slider, are hidden however small they are, as those are amounts for sure. The
 * [months] are how long the balance lasts, which an answer may say: with a month's spending, they'd tell it.
 */
internal class TypedAmounts(
    question: String,
    private val currency: String,
    set: List<Double> = emptyList(),
    private val months: List<Double> = emptyList(),
) {
    // Of the two "5.000" may be, the larger: the other, 5, isn't what was typed.
    private val given = set + numbersIn(question).filter { !it.percent && !it.written.matches(Year) }
        .mapNotNull { number -> number.values.maxOrNull() }
        .filter { it >= Large }

    /**
     * [words], the question's or its answer's, with [HiddenAmount] in the place of each of them, and, with [hints],
     * of each percent, whole, and of the months the balance lasts.
     */
    fun hiddenIn(words: String, hints: Boolean = false): String = words.withNumbers { number, written ->
        if (number.isAmountIn(words) || hints && number.isHint) HiddenAmount else written
    }

    private fun WrittenNumber.isAmountIn(words: String): Boolean = !percent &&
        (values.any { value -> given.any { abs(it - value) < Closeness } } || words.hasCurrencyBeside(range, currency))

    private val WrittenNumber.isHint: Boolean
        get() = percent ||
            digits.matches(ToTenth) && values.any { value -> months.any { abs(it - value) <= HalfTenth } }

    private companion object {
        const val Large = 100.0

        // Less than a cent: an amount a slider starts at may have more decimals than it's written with.
        const val Closeness = 0.005

        // The months are written to their tenth.
        const val HalfTenth = 0.05
    }
}

private val Year = Regex("""20[1-9][0-9]""")

// As the months the balance lasts are always written, "3.0" too, and a day or a count isn't.
private val ToTenth = Regex("""[0-9]+[.,][0-9]""")
