package com.nivy.insights.answer

import com.nivy.domain.usecase.insights.FigureValue
import com.nivy.domain.usecase.insights.InsightsPayload
import com.nivy.domain.usecase.insights.cents
import com.nivy.wallet.ui.component.percentTenths
import com.nivy.wallet.utils.amountAndCode
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * A line of the answer cut into what the model wrote and its placeholders, "{spending.avg}",
 * "{calc:spending.avg*12}" or "{calcPct:c.1.total/spending.total}", which the phone writes.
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
 * Writes the placeholders of an answer from the [payload]: an id's value as the app writes it, an
 * amount with its currency's code after it, a share as a percent to its tenth, a count whole, words
 * as they are; a calc as an amount and a calcPct as a share, each only when its formula works out
 * to one. A formula's plain numbers are those [FormulaNumbers] allows for the numbers the person
 * [typed] in the question.
 */
internal class PlaceholderWriter(private val payload: InsightsPayload, typed: Set<String>) {
    private val numbers = FormulaNumbers(typed)

    /** What [inside] stands for, written; null when it can't be. */
    fun write(inside: String): String? = when {
        inside.startsWith(CalcPrefix) -> worked(inside.removePrefix(CalcPrefix), Measure.Amount)?.let(::amount)
        inside.startsWith(CalcPctPrefix) ->
            worked(inside.removePrefix(CalcPctPrefix), Measure.Share)?.let(::writtenShare)
        else -> when (val value = payload.lookup(inside.trim())) {
            is FigureValue.Amount -> amount(value.value)
            is FigureValue.Share -> writtenShare(value.value)
            is FigureValue.Count -> writtenCount(value.value)
            is FigureValue.Text -> value.value
            null -> null
        }
    }

    // A formula's value, when it works out to the [measure] its placeholder writes.
    private fun worked(formula: String, measure: Measure): Double? =
        calc(formula, ::quantity, numbers::measureOf)?.takeIf { it.measure == measure }?.value

    // A figure's value and what it measures, for a formula to work with; words are none.
    private fun quantity(id: String): Quantity? = when (val value = payload.lookup(id)) {
        is FigureValue.Amount -> Quantity(value.value, Measure.Amount)
        is FigureValue.Share -> Quantity(value.value, Measure.Share)
        is FigureValue.Count -> Quantity(value.value, Measure.Count)
        is FigureValue.Text, null -> null
    }

    private fun amount(value: Double): String = writtenAmount(value, payload.currency)

    private companion object {
        const val CalcPrefix = "calc:"
        const val CalcPctPrefix = "calcPct:"
    }
}

/**
 * The plain numbers a formula may hold: those the person [typed] in the question, as typed or as a
 * percent's fraction, 0.4 for "40%", and 12, the months in a year, as a factor. Any other number
 * is one the model came up with, and the formula can't be worked out.
 */
internal class FormulaNumbers(typed: Set<String>) {
    private val typed = typed.mapNotNull { it.toDoubleOrNull() }.flatMap { listOf(it, it / PercentWhole) }

    /** What [number] counts as in a formula; null when it can't be in one. */
    fun measureOf(number: Double): Measure? = when {
        typed.any { abs(it - number) <= Closeness * maxOf(1.0, abs(it)) } -> Measure.Typed
        number == MonthsInYear -> Measure.Factor
        else -> null
    }

    private companion object {
        const val PercentWhole = 100.0
        const val MonthsInYear = 12.0

        // How close a number has to be to a typed one to be it, for the fraction's rounding.
        const val Closeness = 1e-9
    }
}

/**
 * An amount as Insights writes it: to the cent, never "-0.00", its [currency]'s code after it, the
 * two kept on one line.
 */
internal fun writtenAmount(value: Double, currency: String): String =
    amountAndCode(cents(value) + 0.0, currency).replace(' ', NoBreakSpace)

/** A share, 0.267, as a percent to its tenth: "26.7%". */
internal fun writtenShare(value: Double): String = percentTenths((value * TenthsInWhole).roundToInt())

/** A count, whole. */
internal fun writtenCount(value: Double): String = value.roundToLong().toString()

internal const val NoBreakSpace = '\u00A0'

private const val TenthsInWhole = 1000

private val PlaceholderPattern = Regex("""\{([^{}]*)\}""")
