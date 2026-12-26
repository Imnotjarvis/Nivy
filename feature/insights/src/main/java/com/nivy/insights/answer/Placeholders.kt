package com.nivy.insights.answer

import com.nivy.base.model.NumberDisplayFormat
import com.nivy.data.insights.SavedMeasure
import com.nivy.data.insights.SavedValue
import com.nivy.domain.usecase.insights.FigureValue
import com.nivy.domain.usecase.insights.cents
import com.nivy.wallet.ui.component.percentTenths
import com.nivy.wallet.utils.AppNumberFormat
import com.nivy.wallet.utils.formatAlways
import com.nivy.wallet.utils.formatDecimals
import com.nivy.wallet.utils.unbroken
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * A line of the answer cut into what the model wrote and its placeholders, "{spending.avg}",
 * "{calc:spending.avg*12}", "{calcPct:c.1.total/spending.total}" or "{calcCount:loans.owe/saved.avg}",
 * which the phone writes.
 */
internal sealed interface Piece {
    /** Words, as the model wrote them. */
    data class Words(val text: String) : Piece

    /** A placeholder, what's between its braces. */
    data class Placeholder(val inside: String) : Piece
}

/** [line] in its [Piece]s, in order; null when a brace is left open or closed without opening. */
internal fun pieces(line: String): List<Piece>? {
    val pieces = mutableListOf<Piece>()
    var at = 0
    PlaceholderPattern.findAll(line).forEach { match ->
        if (match.range.first > at) pieces += Piece.Words(line.substring(at, match.range.first))
        pieces += Piece.Placeholder(match.groupValues[1])
        at = match.range.last + 1
    }
    if (at < line.length) pieces += Piece.Words(line.substring(at))
    val stray = pieces.any { it is Piece.Words && it.text.any { char -> char == '{' || char == '}' } }
    return pieces.takeUnless { stray }
}

/**
 * What's between the braces of [text]'s one placeholder, when nothing but spaces is around it and [text] is
 * [MaxTyped] long at most, as a sentence is; null otherwise.
 */
internal fun placeholderIn(text: String): String? = text.takeIf { it.length <= MaxTyped }
    ?.let(::pieces)
    ?.filterNot { it is Piece.Words && it.text.isBlank() }
    ?.let { it.singleOrNull() as? Piece.Placeholder }
    ?.inside

/**
 * Writes the placeholders of an answer from the [totals]: an id's value as the app writes it, an
 * amount with its currency's code after it, a share as a percent to its tenth, a count whole, words
 * as they are; a calc as an amount, a calcPct as a share and a calcCount as a count, to its tenth where
 * it isn't whole, each only when its formula works out to one. The plain numbers it may hold are those
 * the person [typed]. Every number is written in the [format].
 */
internal class PlaceholderWriter(
    private val totals: Totals,
    private val typed: TypedNumbers,
    private val format: NumberDisplayFormat = AppNumberFormat.chosen,
) {
    /**
     * Whether every number in [words], what the model wrote around its placeholders, is one it was
     * given: typed by the person, or part of a name or a date in the totals ("Car 2", "Nov 28").
     */
    fun allows(words: String): Boolean =
        typed.holdAllOf(totals.numberedNames.fold(words) { left, name -> left.replace(name, " ") })

    /**
     * [words], what the model wrote around its placeholders, with the numbers in them in the separators of
     * the format ([TypedNumbers.respelledIn]), but for those in a name or a date of the payload.
     */
    fun respelledIn(words: String): String = respelledIn(words, totals.numberedNames.filter { it in words })

    // The [words] around each of the [names], which stay as they are.
    private fun respelledIn(words: String, names: List<String>): String = when (val name = names.firstOrNull()) {
        null -> typed.respelledIn(words, format)
        else -> words.split(name).joinToString(name) { respelledIn(it, names.drop(1)) }
    }

    /** What [inside] stands for, written; null when it can't be. */
    fun write(inside: String): String? = valueOf(inside)?.written ?: wordsOf(inside)

    /**
     * The value [inside] stands for, as it's written: a figure's or a series point's, by its id, a
     * calc's amount, a calcPct's share or a calcCount's count, an amount to the cent. Null for words, as
     * a bucket's name is, and for what can't be worked out.
     */
    fun valueOf(inside: String): SavedValue? {
        val (prefix, measure) = Formulas.entries.firstOrNull { inside.startsWith(it.key) }
            ?: return quantity(inside.trim())?.let { savedValue(it.value, it.measures.single(), ::writtenCount) }
        return calc(inside.removePrefix(prefix), ::quantity, typed::measuresOf)
            ?.takeIf { measure in it.measures }
            ?.let { savedValue(it.value, measure) { times -> writtenTimes(times, format) } }
    }

    /** Whether [inside] is a formula, a calc, a calcPct or a calcCount, rather than an id. */
    fun isFormula(inside: String): Boolean = Formulas.keys.any { inside.startsWith(it) }

    // The words an id stands for, as a bucket's name or a weekday, or the months the balance lasts, which
    // are sent as text; null for a formula or a value.
    private fun wordsOf(inside: String): String? =
        if (isFormula(inside)) {
            null
        } else {
            when (val value = totals.lookup(inside.trim())) {
                is FigureValue.Text -> value.value
                is FigureValue.Tenths -> value.value.formatDecimals(1, format)
                else -> null
            }
        }

    // A figure's value and what it measures, for a formula to work with; words are none.
    private fun quantity(id: String): Quantity? = when (val value = totals.lookup(id)) {
        is FigureValue.Amount -> Quantity(value.value, Measure.Amount)
        is FigureValue.Share -> Quantity(value.value, Measure.Share)
        is FigureValue.Count -> Quantity(value.value, Measure.Count)
        is FigureValue.Tenths, is FigureValue.Text, null -> null
    }

    // A [value] and how it's written, a count as [count] writes it. A plain number is none.
    private fun savedValue(value: Double, measure: Measure, count: (Double) -> String): SavedValue? = when (measure) {
        Measure.Amount -> savedAmount(value, totals.currency, format)
        Measure.Share -> SavedValue(value, SavedMeasure.Share, writtenShare(value, format))
        Measure.Count -> SavedValue(value, SavedMeasure.Count, count(value))
        Measure.Typed, Measure.Factor, Measure.Whole -> null
    }

    private companion object {
        // What each kind of formula has to come out as.
        val Formulas = mapOf("calc:" to Measure.Amount, "calcPct:" to Measure.Share, "calcCount:" to Measure.Count)
    }
}

/**
 * An amount as Insights keeps it: to the cent, and written, never "-0.00", with its [currency]'s code
 * after it, the two kept on one line, in the [format]. Written in full also while the app hides amounts,
 * as an answer is kept with it: the page hides it as it's drawn.
 */
internal fun savedAmount(
    value: Double,
    currency: String,
    format: NumberDisplayFormat = AppNumberFormat.chosen,
): SavedValue = cents(value).let { amount ->
    SavedValue(amount, SavedMeasure.Amount, "${(amount + 0.0).formatAlways(currency, format)} $currency".unbroken())
}

/** A share, 0.267, as a percent to its tenth, in the [format]: "26.7%". */
internal fun writtenShare(value: Double, format: NumberDisplayFormat = AppNumberFormat.chosen): String =
    percentTenths((value * TenthsInWhole).roundToInt(), format)

/** A count, whole. */
internal fun writtenCount(value: Double): String = value.roundToLong().toString()

/** A count that was worked out, to its tenth where it isn't whole, in the [format]: "3" purchases, "7.9" months. */
internal fun writtenTimes(value: Double, format: NumberDisplayFormat = AppNumberFormat.chosen): String {
    val tenths = (value * TenthsInOne).roundToLong()
    val whole = tenths % TenthsInOne == 0L
    return if (whole) writtenCount(value) else (tenths.toDouble() / TenthsInOne).formatDecimals(1, format)
}

private const val TenthsInWhole = 1000

private const val TenthsInOne = 10

private val PlaceholderPattern = Regex("""\{([^{}]*)\}""")
