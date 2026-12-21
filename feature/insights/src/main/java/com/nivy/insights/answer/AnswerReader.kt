package com.nivy.insights.answer

import com.nivy.data.insights.SavedFact
import com.nivy.domain.usecase.insights.InsightsPayload
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Most facts an answer shows. */
internal const val MaxFacts = 10

/** Most notes under a fact. */
internal const val MaxNotes = 2

/** The longest a fact or a note may be, as the model wrote it. */
internal const val MaxChars = 200

/** A fact as the model wrote it, its placeholders not written yet. */
internal data class RawFact(val text: String, val notes: List<String>)

/**
 * The facts of the model's answer, [content], as the page shows them: each number written by the
 * phone from the [payload], and only what passes the rules [line] holds each line to. A fact that
 * doesn't pass is left out with its notes; a note that doesn't pass, on its own. Null when no fact
 * is left, or the answer isn't one.
 */
internal fun readAnswer(content: String, payload: InsightsPayload, question: String?): List<SavedFact>? {
    val typed = numbersIn(question.orEmpty())
    val writer = PlaceholderWriter(payload, typed)
    return rawFacts(content)
        ?.mapNotNull { fact ->
            line(fact.text, writer, typed)?.let { text ->
                SavedFact(text = text, notes = fact.notes.mapNotNull { line(it, writer, typed) })
            }
        }
        ?.takeIf { it.isNotEmpty() }
}

/**
 * The facts in [content] within the answer's limits: the first [MaxFacts], each with its first
 * [MaxNotes] notes, and a fact or a note longer than [MaxChars] left out, a fact with its notes.
 * Whatever else the JSON holds is ignored. Null when it isn't JSON with a list of facts.
 */
internal fun rawFacts(content: String): List<RawFact>? {
    val json = try {
        Json.parseToJsonElement(content.withoutFence())
    } catch (_: SerializationException) {
        return null
    }
    val facts = (json as? JsonObject)?.get("facts") as? JsonArray
    return facts?.take(MaxFacts)?.mapNotNull { element ->
        val fact = element as? JsonObject
        fact?.get("text")?.string()?.takeIf { it.length <= MaxChars }?.let { text ->
            val notes = (fact["notes"] as? JsonArray).orEmpty().mapNotNull { it.string() }
            RawFact(text = text, notes = notes.take(MaxNotes).filter { it.length <= MaxChars })
        }
    }
}

/**
 * One line of the answer, a fact or a note, as the page shows it: its placeholders written by the
 * phone, its emoji and exclamation marks taken out, and no period at its end. Null when it's left
 * out: for a placeholder the phone can't write, a number typed outside a placeholder that isn't
 * one of the numbers the person [typed] in the question, a word of advice, or nothing left to show.
 */
internal fun line(text: String, writer: PlaceholderWriter, typed: Set<String>): String? =
    pieces(text)
        ?.map { it.withoutEmoji() }
        ?.takeIf { pieces -> pieces.saysOnlyFacts(typed) }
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

// The words hold no number the person didn't type, and no advice: the model states facts only.
private fun List<Piece>.saysOnlyFacts(typed: Set<String>): Boolean {
    val words = filterIsInstance<Piece.Words>().joinToString(" ") { it.text }
    return numbersIn(words).all { it in typed } && !Advice.containsMatchIn(words)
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

/** The answer without the Markdown code fence some providers wrap it in, despite the schema. */
internal fun String.withoutFence(): String = trim().removePrefix("```json").removePrefix("```").removeSuffix("```")

private val NumberPattern = Regex("""\d+(?:[.,]\d+)*""")

// A number to its last digit that no percent follows: possessive, so "40%" isn't read as a 4.
private val NotPercentPattern = Regex("""\d++(?:[.,]\d++)*+(?!\s*(?:%|per\s?cent))""", RegexOption.IGNORE_CASE)

// Words of advice, whole, in any case: Insights states facts, and never tells what to do.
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
