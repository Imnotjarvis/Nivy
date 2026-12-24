package com.nivy.insights.scene

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

/**
 * What there is of a model's reply, A2UI messages, as far as it's written: its [parts], and the [data] they're
 * bound to, each once it's whole, in the order they came. A surface is what one answer is drawn on:
 * [made] are those the reply makes, and [named] all it names, both in the order it first does. [cut] is
 * whether it ends within an object, as one still being written does.
 */
internal data class Reply(
    val made: List<String>,
    val named: List<String>,
    val parts: List<Part>,
    val data: List<Data>,
    val cut: Boolean,
) {
    /** A [part] and the surface it's for, the last one named before it, or null with none named yet. */
    data class Part(val surface: String?, val part: JsonObject)

    /** A number at a [path] of a [surface]'s data: 200 at "set/shopping". */
    data class Data(val surface: String?, val path: String, val value: Double)

    /**
     * The surface of the answer itself, where a request had the surfaces [asked]: the first one made; or, where
     * none is, the first named that the request didn't have, or the first with an answer's root. Null when
     * there's none of them.
     */
    fun own(asked: Set<String>): String? = made.firstOrNull()
        ?: named.firstOrNull { it !in asked }
        ?: parts.firstOrNull { it.part.component == Root }?.surface

    /** The parts for a [surface], by their ids, the last of each; for the answer's [own], those that name none too. */
    fun partsOf(surface: String?, own: String?): Map<String, JsonObject> =
        parts.filter { it.surface == surface || (surface == own && it.surface == null) }
            .associate { it.part.id to it.part }

    /** The data for a [surface], as [partsOf] has its parts, by its path, the last at each. */
    fun dataOf(surface: String?, own: String?): Map<String, Double> =
        data.filter { it.surface == surface || (surface == own && it.surface == null) }
            .associate { it.path to it.value }
}

/**
 * What there is to read of [text], the messages a model writes, a line each, as far as they're written. Models
 * get a bracket wrong now and then, so it's read by its parts, never as whole messages: each object that's
 * closed is looked at by what it holds, wherever it is. A closing bracket too many is passed over, one
 * missing loses only the object it's of, a string ends with its line, as JSON has none over two, and
 * whatever is around the JSON, as a Markdown fence, is passed over too. As more is written, what's read
 * only gains.
 */
internal fun replyIn(text: String): Reply = ReplyScan(text).read()

// Goes through the [text] once, a bracket, a string or a colon at a time.
private class ReplyScan(private val text: String) {
    // A bracket still open: where it is, and the property its value is of.
    private class Open(val bracket: Char, val at: Int, val of: String) {
        var hasId = false
        var hasComponent = false
    }

    private val made = LinkedHashSet<String>()
    private val named = LinkedHashSet<String>()
    private val parts = mutableListOf<Reply.Part>()
    private val data = mutableListOf<Reply.Data>()

    private val open = ArrayDeque<Open>()
    private var at = 0
    private var inString = false

    // The last string read, and the property whose value comes next.
    private var last = ""
    private var property = ""

    // The last surface named, which what comes next is for.
    private var surface: String? = null

    fun read(): Reply {
        while (at < text.length) {
            when (val char = text[at]) {
                '"' -> string()
                ':' -> valueNext()
                ',' -> property = ""
                '{', '[' -> {
                    open.addLast(Open(char, at, property))
                    property = ""
                }
                '}' -> if (open.lastOrNull()?.bracket == '{') closed(open.removeLast())
                ']' -> listClosed()
            }
            at++
        }
        return Reply(made.toList(), named.toList(), parts, data, cut = open.isNotEmpty() || inString)
    }

    // The last string names the property whose value follows.
    private fun valueNext() {
        property = last
        when (last) {
            Id -> open.lastOrNull()?.hasId = true
            Component -> open.lastOrNull()?.hasComponent = true
        }
    }

    // Closes a list, and with it the objects in it never closed; passed over with none open.
    private fun listClosed() {
        if (open.none { it.bracket == '[' }) return
        do {
            val closed = open.removeLast()
        } while (closed.bracket != '[')
    }

    // Reads the string that starts here, up to the quote that ends it, its line's end, or the text's: whatever a
    // backslash escapes is passed over with it. An object starting within one says that a quote is missing
    // before it, as a quote can't stand in a string: the string ends there.
    private fun string() {
        val start = at + 1
        inString = true
        at = start
        while (at < text.length && inString) {
            when (text[at]) {
                '\\' -> at += 2
                '"' -> {
                    ended(text.substring(start, at))
                    inString = false
                }
                '\n', '\r' -> broken()
                '{' -> if (ObjectStart.matchesAt(text, at)) broken() else at++
                else -> at++
            }
        }
        // Just past a string that never ended, the text is at its end.
        at = minOf(at, text.length)
    }

    // The string ends before what's here, which is read next.
    private fun broken() {
        inString = false
        last = ""
        at--
    }

    // A string is read whole: the name of a property, or a value, as a surface's id.
    private fun ended(string: String) {
        last = string
        if (property == SurfaceId && string.isNotBlank()) {
            named += string
            surface = string
            if (open.lastOrNull()?.of == CreateSurface) made += string
        }
        property = ""
    }

    // An object is closed here: a part when it has an id and a component, or a change of the data.
    private fun closed(opened: Open) {
        property = ""
        if (opened.hasId && opened.hasComponent) {
            val part = objectFrom(opened)?.takeIf { it.id.isNotBlank() && it.component.isNotBlank() }
            if (part != null) parts += Reply.Part(surface, part)
        } else if (opened.of == UpdateDataModel) {
            objectFrom(opened)?.let { model ->
                numbersIn(dataPath(model.string(Path).orEmpty()), model[Value])
            }
        }
    }

    // The numbers in the data [value] at a [path], each by its own: {"cap": 200} at "set" is 200 at "set/cap".
    private fun numbersIn(path: String, value: JsonElement?) {
        when (value) {
            is JsonObject -> value.forEach { (name, held) -> numbersIn(dataPath("$path/$name"), held) }
            is JsonPrimitive -> value.doubleOrNull?.takeIf { it.isFinite() && path.isNotEmpty() }
                ?.let { data += Reply.Data(surface, path, it) }
            else -> Unit
        }
    }

    private fun objectFrom(opened: Open): JsonObject? = try {
        Json.parseToJsonElement(text.substring(opened.at, at + 1)) as? JsonObject
    } catch (_: SerializationException) {
        null
    }
}

/** A path in a scene's data as the phone keeps it, "set/shopping", however the model writes it: "/set/shopping". */
internal fun dataPath(written: String): String = written.trim().trim('/')

private const val SurfaceId = "surfaceId"
private const val CreateSurface = "createSurface"
private const val UpdateDataModel = "updateDataModel"
private const val Path = "path"
private const val Value = "value"

// How an object starts, by the name of its first property: never within a string that's JSON.
private val ObjectStart = Regex("""\{\s*"\w+"\s*:""")
