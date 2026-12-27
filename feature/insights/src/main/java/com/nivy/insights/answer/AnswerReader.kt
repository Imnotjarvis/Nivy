package com.nivy.insights.answer

import com.nivy.data.insights.AnswerRole

/** Most sentences an answer shows. */
internal const val MaxLines = 5

/** Most notes under a panel's finding. */
internal const val MaxNotes = 2

/** The longest a sentence, a note or a label may be, as the page shows it. */
internal const val MaxChars = 200

/** The longest a text or a value may be as the model typed it, formulas and all: no longer one is read. */
internal const val MaxTyped = 600

/** A sentence as the model wrote it, its [text]'s placeholders not written yet, and what it's for, its [role]. */
internal data class Sentence(val text: String, val role: AnswerRole)

/**
 * What a sentence is for, by its role's [key]; one with a role the model wasn't given counts as a reason,
 * held to the same rules.
 */
internal fun roleOf(key: String?): AnswerRole = AnswerRole.entries.firstOrNull { it.key == key } ?: AnswerRole.Reason

/** These sentences as the page shows them: the answer itself first, or without one what's missing, then the rest. */
internal fun List<Sentence>.leadFirst(): List<Sentence> {
    val lead = firstOrNull { it.role == AnswerRole.Answer } ?: firstOrNull { it.role == AnswerRole.Missing }
    return listOfNotNull(lead) + filter { it !== lead }
}

/**
 * This sentence as the page shows it, when it passes: a [line] of the page's, its numbers written by the
 * [writer], that rests on the totals, one of [advice] only where that was asked for. Null when it's left out.
 */
internal fun Sentence.shown(writer: PlaceholderWriter, advice: Boolean): String? =
    line(text, writer, advice)?.takeIf { restsOnTotals(writer) }

/**
 * One line of the answer, a sentence of it or a panel's words, as the page shows it: its placeholders
 * written by the phone, a number in its words with the phone's separators, its emoji and exclamation
 * marks taken out, and no period at its end. Null when it's left out: for a placeholder the phone can't
 * write, a number typed outside a placeholder that the [writer] doesn't allow, a word of [advice] where
 * none was asked for, nothing left to show, or more than [MaxChars] of it, or [MaxTyped] as the model
 * typed it.
 */
internal fun line(text: String, writer: PlaceholderWriter, advice: Boolean = false): String? =
    text.takeIf { it.length <= MaxTyped }
        ?.let(::pieces)
        ?.map { it.withoutEmoji() }
        ?.takeIf { pieces -> pieces.passes(writer, advice) }
        ?.withoutFinalPeriod()
        ?.let { write(it, writer) }
        ?.tidy()
        ?.takeIf { it.length in 1..MaxChars }

// Whether the sentence rests on what was sent or asked: it holds something of it as a placeholder, a
// figure, a name, a date, or a formula of the numbers the person typed in the chat, unless it says what's
// missing; and none of its formulas comes out below zero, as then the model worked it out the wrong way
// round, and the words around it go with that.
private fun Sentence.restsOnTotals(writer: PlaceholderWriter): Boolean {
    val restsOnOne = pieces(text).orEmpty().any { it is Piece.Placeholder }
    return (role == AnswerRole.Missing || restsOnOne) && true !in belowZero(text, writer)
}

/**
 * Whether each formula of a [text], in order, comes out below zero: the words around it say which way it goes, so
 * they're untrue where that changes.
 */
internal fun belowZero(text: String, writer: PlaceholderWriter): List<Boolean> = pieces(text).orEmpty()
    .filterIsInstance<Piece.Placeholder>().map { it.inside }
    .filter(writer::isFormula).mapNotNull(writer::valueOf).map { it.value < 0 }

// The words hold no number but those the [writer] allows, and no [advice] where none was asked for.
private fun List<Piece>.passes(writer: PlaceholderWriter, advice: Boolean): Boolean {
    val words = filterIsInstance<Piece.Words>().joinToString(" ") { it.text }
    return writer.allows(words) && (advice || !Advice.containsMatchIn(words))
}

// The pieces with their placeholders written, and their words' numbers in the phone's separators; null when
// a placeholder can't be written.
private fun write(pieces: List<Piece>, writer: PlaceholderWriter): String? {
    val written = pieces.map { piece ->
        when (piece) {
            is Piece.Words -> writer.respelledIn(piece.text)
            is Piece.Placeholder -> writer.write(piece.inside) ?: return null
        }
    }
    return written.joinToString("")
}

// Words without emoji or exclamation marks; a placeholder as it is.
private fun Piece.withoutEmoji(): Piece = when (this) {
    is Piece.Words -> Piece.Words(
        buildString {
            text.codePoints().forEach { code -> if (!code.isEmoji() && code != '!'.code) appendCodePoint(code) }
        },
    )
    is Piece.Placeholder -> this
}

// No period at the line's end, where the model wrote one: a value the phone writes stays whole.
private fun List<Piece>.withoutFinalPeriod(): List<Piece> = when (val last = lastOrNull()) {
    is Piece.Words -> dropLast(1) + Piece.Words(last.text.trimEnd().trimEnd('.'))
    else -> this
}

// The spaces left where something was taken out, closed up.
private fun String.tidy(): String = replace(Spaces, " ").replace(SpaceBeforeMark, "$1").trim()

private fun Int.isEmoji(): Boolean = EmojiRanges.any { this in it }

// Words of advice, whole, in any case: an overview and a panel state facts, and never tell what to do.
private val Advice = Regex(
    """\b(should|consider|recommend|suggest|advise|realistic|try\s+to|you\s+could|you\s+might|worth\s+it|ideally)\b""",
    RegexOption.IGNORE_CASE,
)

private val Spaces = Regex(" {2,}")

private val SpaceBeforeMark = Regex(""" ([,.;:])""")

// Pictographs, symbols, dingbats, flags, keycaps and what joins or varies them.
private val EmojiRanges = listOf(
    0x1F000..0x1FAFF,
    0x2300..0x23FF,
    0x2600..0x27BF,
    0x2B00..0x2BFF,
    0xFE0E..0xFE0F,
    0x200D..0x200D,
    0x20E3..0x20E3,
    0xE0020..0xE007F,
)
