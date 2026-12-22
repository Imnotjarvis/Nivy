package com.nivy.insights.answer

import com.nivy.data.insights.AnswerRole
import com.nivy.domain.usecase.insights.InsightsPayload
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Most sentences an answer shows. */
internal const val MaxLines = 5

/** Most notes under a panel's finding. */
internal const val MaxNotes = 2

/** The longest a sentence, a note, a label or a value may be, as the model wrote it. */
internal const val MaxChars = 200

/**
 * An answer in words, as the page shows it: its [lines], a sentence each, the answer itself first, and
 * whether that one is [leftOut], as it didn't pass, and the lines are only what came with it.
 */
internal data class AnswerWords(val lines: List<String>, val leftOut: Boolean)

/**
 * The sentences of the model's answer, [json], as the page shows them, [MaxLines] at most: the answer
 * itself first, wherever the model wrote it, or, without one, what it says is missing, then the rest as
 * they come. Each number is written by the phone from the [payload], and a sentence that doesn't pass
 * is left out: one longer than [MaxChars], one that isn't a [line] of the page's, one that doesn't rest
 * on the payload's figures, or advice where the person asked no [question].
 */
internal fun readAnswer(json: JsonObject, payload: InsightsPayload, question: String?): AnswerWords {
    val typed = numbersIn(question.orEmpty())
    val writer = PlaceholderWriter(payload, typed)
    fun Sentence.written(): String? = text.takeIf { it.length <= MaxChars && restsOnFigures(writer) }
        ?.let { line(it, writer, typed, advice = question != null) }

    val sentences = sentencesIn(json)
    val lead = sentences.firstOrNull { it.role == AnswerRole.Answer }
        ?: sentences.firstOrNull { it.role == AnswerRole.Missing }
    val led = lead?.written()
    val others = sentences.filter { it !== lead }.mapNotNull { it.written() }
    return AnswerWords(
        lines = (listOfNotNull(led) + others).take(MaxLines),
        leftOut = lead != null && led == null,
    )
}

/**
 * One line of the answer, a sentence of it or a panel's words, as the page shows it: its placeholders
 * written by the phone, its emoji and exclamation marks taken out, and no period at its end. Null when
 * it's left out: for a placeholder the phone can't write, a number typed outside a placeholder that
 * isn't one of the numbers the person [typed] in the question, a word of [advice] where none was asked
 * for, or nothing left to show.
 */
internal fun line(text: String, writer: PlaceholderWriter, typed: Set<String>, advice: Boolean = false): String? =
    pieces(text)
        ?.map { it.withoutEmoji() }
        ?.takeIf { pieces -> pieces.passes(typed, advice) }
        ?.withoutFinalPeriod()
        ?.let { write(it, writer) }
        ?.tidy()
        ?.takeIf { it.isNotEmpty() }

/** The numbers typed in [text], without their thousands' commas: "1,000.50" is "1000.50". */
internal fun numbersIn(text: String): Set<String> = numbersOf(NumberPattern, text)

/** Of the [numbersIn] the [text], those that may be amounts, not percents: never the 40 of "40%" or "40 percent". */
internal fun amountsIn(text: String): Set<Double> =
    numbersOf(NotPercentPattern, text).mapNotNullTo(HashSet()) { it.toDoubleOrNull() }

private fun numbersOf(pattern: Regex, text: String): Set<String> =
    pattern.findAll(text).map { it.value.replace(",", "") }.toSet()

// A sentence as the model wrote it, its placeholders not written yet, and what it's for.
private data class Sentence(val text: String, val role: AnswerRole)

// The sentences in [json], in its order; one with a role the schema doesn't list counts as a reason,
// held to the same rules. Whatever else the JSON holds is ignored.
private fun sentencesIn(json: JsonObject): List<Sentence> =
    (json["answer"] as? JsonArray).orEmpty().mapNotNull { element ->
        val sentence = element as? JsonObject
        val role = AnswerRole.entries.firstOrNull { it.key == sentence?.get("role")?.string() } ?: AnswerRole.Reason
        sentence?.get("text")?.string()?.let { Sentence(it, role) }
    }

// Whether the sentence rests on what was sent: it holds a figure of it, as a placeholder, unless it
// says what's missing; and none of its formulas comes out below zero, as then the model worked it out
// the wrong way round, and the words around it go with that.
private fun Sentence.restsOnFigures(writer: PlaceholderWriter): Boolean {
    val inside = pieces(text).orEmpty().filterIsInstance<Piece.Placeholder>().map { it.inside }
    val formulas = inside.filter(writer::isFormula).mapNotNull(writer::valueOf)
    return (role == AnswerRole.Missing || inside.any { writer.valueOf(it) != null }) && formulas.none { it.value < 0 }
}

// The words hold no number the person didn't type, and no [advice] where none was asked for.
private fun List<Piece>.passes(typed: Set<String>, advice: Boolean): Boolean {
    val words = filterIsInstance<Piece.Words>().joinToString(" ") { it.text }
    return numbersIn(words).all { it in typed } && (advice || !Advice.containsMatchIn(words))
}

// The pieces with their placeholders written; null when one can't be.
private fun write(pieces: List<Piece>, writer: PlaceholderWriter): String? {
    val written = pieces.map { piece ->
        when (piece) {
            is Piece.Words -> piece.text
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

private fun JsonElement.string(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content

private val NumberPattern = Regex("""\d+(?:[.,]\d+)*""")

// A number to its last digit that no percent follows: possessive, so "40%" isn't read as a 4.
private val NotPercentPattern = Regex("""\d++(?:[.,]\d++)*+(?!\s*(?:%|per\s?cent))""", RegexOption.IGNORE_CASE)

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
