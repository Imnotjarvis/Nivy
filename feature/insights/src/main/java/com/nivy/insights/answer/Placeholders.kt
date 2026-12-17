package com.nivy.insights.answer

import com.nivy.domain.usecase.insights.FigureValue
import com.nivy.domain.usecase.insights.InsightsPayload
import com.nivy.domain.usecase.insights.cents
import com.nivy.wallet.ui.component.percentTenths
import com.nivy.wallet.utils.amountAndCode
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
 * as they are; a calc as an amount, a calcPct as a share.
 */
internal class PlaceholderWriter(private val payload: InsightsPayload) {
    /** What [inside] stands for, written; null when it can't be. */
    fun write(inside: String): String? = when {
        inside.startsWith(CalcPrefix) -> calc(inside.removePrefix(CalcPrefix), ::number)?.let(::amount)
        inside.startsWith(CalcPctPrefix) -> calc(inside.removePrefix(CalcPctPrefix), ::number)?.let(::writtenShare)
        else -> when (val value = payload.lookup(inside.trim())) {
            is FigureValue.Amount -> amount(value.value)
            is FigureValue.Share -> writtenShare(value.value)
            is FigureValue.Count -> writtenCount(value.value)
            is FigureValue.Text -> value.value
            null -> null
        }
    }

    // A figure's number, for an expression to work with; words are none.
    private fun number(id: String): Double? = when (val value = payload.lookup(id)) {
        is FigureValue.Amount -> value.value
        is FigureValue.Share -> value.value
        is FigureValue.Count -> value.value
        is FigureValue.Text, null -> null
    }

    private fun amount(value: Double): String = writtenAmount(value, payload.currency)

    private companion object {
        const val CalcPrefix = "calc:"
        const val CalcPctPrefix = "calcPct:"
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
