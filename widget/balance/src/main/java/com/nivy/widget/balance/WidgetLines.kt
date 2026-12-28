package com.nivy.widget.balance

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.nivy.widget.look.WidgetRuler
import com.nivy.widget.look.WidgetTextSize
import com.nivy.widget.look.WidgetWeight

/** What a text's color says, as in the app: [WidgetColors][com.nivy.widget.look.WidgetColors] has the color. */
internal enum class Tone { Text, Gray, Income, Loss }

/** A part of a line of text, in a color and a weight of its own. */
internal data class Piece(
    val text: String,
    val tone: Tone = Tone.Text,
    val weight: WidgetWeight = WidgetWeight.Regular,
)

/** A text as the widget draws it: all of it [size] large, on the [lines] it takes, each in pieces. */
internal data class WidgetLines(val size: WidgetTextSize, val lines: List<List<Piece>>) {
    /** The whole text, for TalkBack to read at once however many lines it's on. */
    val whole: String = lines.joinToString(" ") { line -> line.joinToString("") { it.text } }
}

/** How large each line of [text] is. */
internal fun WidgetRuler.lines(text: WidgetLines): List<DpSize> = text.lines.map { line ->
    val width = line.fold(0.dp) { width, piece -> width + width(piece.text, text.size, piece.weight) }
    DpSize(width, lineHeight(text.size))
}

/** How wide [text] is: as wide as its longest line. */
internal fun WidgetRuler.width(text: WidgetLines): Dp = lines(text).maxOf { it.width }

/** How tall [text] is, all of its lines. */
internal fun WidgetRuler.height(text: WidgetLines): Dp = lineHeight(text.size) * text.lines.size

/** An amount in its two parts: its [number], with its sign, and its currency's [code]. */
internal data class WidgetMoney(val number: String, val code: String) {
    /** The two on one line, as a sentence has them. */
    val whole: String = "$number $code"
}

/**
 * The ways to draw this amount, the first that fits being the one to take: from the first of [sizes] to
 * the last, at each its code beside the number, then under it. So it's never cut, nor the number broken,
 * and where a second line may be taken, it gets smaller only once that isn't enough.
 */
internal fun WidgetMoney.ways(
    sizes: List<WidgetTextSize>,
    tone: Tone = Tone.Text,
    weight: WidgetWeight = WidgetWeight.Semibold,
    codeWeight: WidgetWeight = WidgetWeight.Regular,
): List<WidgetLines> = sizes.flatMap { size ->
    val figure = Piece(number, tone, weight)
    listOf(
        WidgetLines(size, listOf(listOf(figure, Piece(" $code", tone, codeWeight)))),
        WidgetLines(size, listOf(listOf(figure), listOf(Piece(code, tone, codeWeight)))),
    )
}

/**
 * The ways to draw these words, all in one [tone]: at each of [sizes], on one line, then on two, broken at
 * the space that makes the longer one shortest. What a no-break space joins, as a date or an amount and its
 * code, stays on one line.
 */
internal fun String.ways(
    sizes: List<WidgetTextSize>,
    tone: Tone = Tone.Text,
    weight: WidgetWeight = WidgetWeight.Regular,
): List<WidgetLines> = sizes.flatMap { size ->
    listOfNotNull(listOf(this), onTwoLines()).map { lines ->
        WidgetLines(size, lines.map { line -> listOf(Piece(line.replace(NoBreakSpace, ' '), tone, weight)) })
    }
}

// Null for a single word. Each character is as wide as another in the app's font.
private fun String.onTwoLines(): List<String>? = indices.filter { this[it] == ' ' }
    .map { space -> listOf(take(space), drop(space + 1)) }
    .minByOrNull { lines -> lines.maxOf { it.length } }

internal const val NoBreakSpace = '\u00A0'
