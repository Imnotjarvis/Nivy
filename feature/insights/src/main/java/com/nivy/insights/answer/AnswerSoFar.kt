package com.nivy.insights.answer

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/** The part of an answer there is to read: its [json], and whether that's the [whole] of it. */
internal data class AnswerSoFar(val json: JsonObject, val whole: Boolean)

/**
 * What there is to read of [text], the model's JSON as far as it's written: its sentences and its
 * panels up to the last one that's closed, never one half written. As more is written this only gains
 * sentences and panels. What's around the JSON is passed over, as the Markdown fence some providers
 * wrap it in despite the schema. Null with nothing closed yet, or when it isn't JSON.
 */
internal fun answerSoFar(text: String): AnswerSoFar? {
    val json = text.substring(text.indexOf('{').coerceAtLeast(0))
    // What closes each bracket still open, the innermost last.
    val open = ArrayDeque<Char>()
    var end = 0
    var closing = ""
    for ((at, bracket) in bracketsIn(json)) {
        when (bracket) {
            '{' -> open.addLast('}')
            '[' -> open.addLast(']')
            else -> open.removeLastOrNull()
        }
        // A sentence or a panel is closed, or one of the lists they're in, or the answer.
        if (bracket in Closing && open.size <= ListDepth) {
            end = at + 1
            closing = open.reversed().joinToString("")
            if (open.isEmpty()) break
        }
    }
    val read = try {
        Json.parseToJsonElement(json.take(end) + closing) as? JsonObject
    } catch (_: SerializationException) {
        null
    }
    return read?.let { AnswerSoFar(json = it, whole = closing.isEmpty()) }
}

// The brackets of [json], each with where it is; those within a string are part of its words.
private fun bracketsIn(json: String): Sequence<IndexedValue<Char>> = sequence {
    var quoted = false
    var at = 0
    while (at < json.length) {
        val char = json[at]
        when {
            // Whatever a backslash escapes is passed over with it, a quote too.
            quoted && char == '\\' -> at++
            char == '"' -> quoted = !quoted
            !quoted && (char in Opening || char in Closing) -> yield(IndexedValue(at, char))
        }
        at++
    }
}

private const val Opening = "{["
private const val Closing = "}]"

// How many brackets are open between two sentences, or two panels: the answer's and the list's.
private const val ListDepth = 2
