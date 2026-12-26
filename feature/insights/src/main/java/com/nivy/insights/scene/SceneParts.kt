package com.nivy.insights.scene

import com.nivy.insights.answer.Sentence
import com.nivy.insights.answer.leftOut
import com.nivy.insights.answer.roleOf
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

// The parts of an answer as the model writes them, by what they're called in its instructions.

/** The part that holds an answer: its sentences, then its panels. */
internal const val Root = "Answer"
internal const val SentencePart = "Sentence"
internal const val PanelPart = "Panel"
internal const val NivyPanelPart = "NivyPanel"
internal const val FiguresPart = "Figures"
internal const val SliderPart = "Slider"
internal const val ChoicePart = "Choice"
internal const val LinkPart = "Link"

internal const val Id = "id"
internal const val Component = "component"

/** Where in a scene's data a slider's amount is, by its name: "set/shopping" for {set.shopping}. */
internal const val SetPath = "set/"

/** Where in a scene's data which of a choice's views shows is. */
internal const val ViewPath = "view/"

/** The parts of a scene, by their ids, and how they hold each other. */
internal class SceneParts(parts: List<JsonObject>) {
    private val byId = parts.associateBy { it.id }

    /** The scene's root; null when it has none. */
    private val root: JsonObject? =
        byId["root"]?.takeIf { it.component == Root } ?: parts.firstOrNull { it.component == Root }

    /** Its sentences, in order, as the model wrote them. */
    val sentences: List<Sentence>
        get() = root?.held.orEmpty().mapNotNull { get(it) }.filter { it.component == SentencePart }
            .mapNotNull { part -> part.string("text")?.let { Sentence(it, roleOf(part.string("role"))) } }

    /** What its root holds that's no sentence and has come, in order. */
    val panels: List<JsonObject>
        get() = root?.held.orEmpty().mapNotNull { get(it) }.filter { it.component != SentencePart }

    /** Whether all of it has come: its root, and every part one of its parts holds, down from it. */
    val whole: Boolean get() = root != null && within(root).all { it in byId }

    /** The part with an [id]; null when none has it, or it hasn't come. */
    operator fun get(id: String): JsonObject? = byId[id]

    /** The ids of [part] and of all it holds, down to the last, each once, also where parts hold each other. */
    fun within(part: JsonObject): Set<String> {
        val ids = linkedSetOf(part.id)
        val next = ArrayDeque(part.held)
        while (next.isNotEmpty()) {
            val id = next.removeFirst()
            if (ids.add(id)) next += get(id)?.held.orEmpty()
        }
        return ids
    }
}

internal val JsonObject.id: String get() = string(Id).orEmpty()

internal val JsonObject.component: String get() = string(Component).orEmpty()

/** The ids of the parts this one holds, each once: its children, or a choice's views. */
internal val JsonObject.held: List<String>
    get() = if (component == ChoicePart) {
        (get("options") as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.string("child") }.distinct()
    } else {
        (get("children") as? JsonArray).orEmpty().mapNotNull { it.asString() }.distinct()
    }

/**
 * Where in the scene's data the value of this part is, a slider's or a choice's: the path it's bound to, or, for
 * a choice bound to none, one of its own. Null for a slider bound to none.
 */
internal val JsonObject.path: String?
    get() = (get("value") as? JsonObject)?.string("path")?.let(::dataPath)?.ifEmpty { null }
        ?: "$ViewPath$id".takeIf { component == ChoicePart }

/** The name a slider sets, "shopping" in {set.shopping}; null when it isn't bound to one. */
internal val JsonObject.sets: String?
    get() = path?.takeIf { component == SliderPart && it.startsWith(SetPath) }?.removePrefix(SetPath)?.ifEmpty { null }

/** The text of a property; null when there's none. */
internal fun JsonObject.string(name: String): String? = get(name)?.asString()

/** The number of a property, also one written as a text; null when there's none. */
internal fun JsonObject.number(name: String): Double? = (get(name) as? JsonPrimitive)?.doubleOrNull

/** The object of a property, null when the model left it out; [leftOut] for anything else there. */
internal fun JsonObject.objectOrNone(name: String): JsonObject? = when (val held = get(name)) {
    null, JsonNull -> null
    else -> held as? JsonObject ?: leftOut()
}

/** The list of objects of a property, as many as [count] allows; [leftOut] for any other. */
internal fun JsonObject.objects(name: String, count: IntRange): List<JsonObject> =
    (get(name) as? JsonArray)?.takeIf { it.size in count }?.map { it as? JsonObject ?: leftOut() } ?: leftOut()

private fun JsonElement.asString(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content
