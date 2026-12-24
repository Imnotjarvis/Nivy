package com.nivy.insights.a2ui

import androidx.a2ui.compose.runtime.A2uiMessageParser
import androidx.a2ui.compose.runtime.A2uiMessageProcessor
import androidx.a2ui.engine.model.A2uiCoreSurfaceModel
import androidx.a2ui.model.processor.processInput
import androidx.a2ui.model.protocol.A2uiClientErrorMessage
import androidx.a2ui.model.protocol.A2uiDataPath
import com.nivy.data.insights.InsightsSettings
import com.nivy.domain.usecase.insights.InsightsPayload
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.concurrent.CopyOnWriteArrayList

/**
 * A turn of the chat: what was [asked], with the sliders where the person had [set] them, by what each sets, and the [scene] that
 * answers it, over [also], the copies of earlier scenes it changed.
 */
internal class Turn(val asked: String, val set: Map<String, Double>, val scene: String, val also: List<String>)

/**
 * A chat of several turns over one [payload]: each of the model's replies is A2UI messages, a line each, and
 * goes through the A2UI library as it is. Two things are the app's own, before a line reaches it:
 *
 * - A reply that changes a panel of an earlier answer changes a copy of it, drawn under the new question
 *   with its slider where the person left it. An answer already given stays as it was given.
 * - What a slider is set to goes back with the next question, as [setNow] has it.
 */
internal class ChatSession(val payload: InsightsPayload, val model: String = InsightsSettings.DefaultModel) {
    /** What didn't pass the catalog, as the library reports it, which could go back to the model. */
    val errors = CopyOnWriteArrayList<String>()

    val turns = mutableListOf<Turn>()

    private val scope = CoroutineScope(Dispatchers.Default)
    private val parser = A2uiMessageParser()
    private val processor = A2uiMessageProcessor(listOf(NivyCatalog))

    // The lines each scene was made of, so that a copy starts from the same.
    private val linesOf = mutableMapOf<String, MutableList<JsonObject>>()

    // The last copy of each scene a later reply changed: the next change starts from it.
    private val lastOf = mutableMapOf<String, String>()

    init {
        scope.launch {
            processor.outboundEvents.collect { if (it is A2uiClientErrorMessage) errors += "${it.surfaceId}: ${it.message}" }
        }
        scope.launch { processor.collectMessages() }
    }

    fun surface(id: String): A2uiCoreSurfaceModel? =
        processor.activeSurfaces.value.filterIsInstance<A2uiCoreSurfaceModel>().firstOrNull { it.id == id }

    /** Sets a slider of a [scene], as a finger on it does. */
    fun set(scene: String, name: String, value: Double) {
        surface(scene)?.dataModel?.update(A2uiDataPath("/set/$name"), value)
    }

    /** What the sliders of the last answer are set to, which goes with the next question. */
    fun setNow(): Map<String, Double> {
        val turn = turns.lastOrNull() ?: return emptyMap()
        val sets = (listOf(turn.scene) + turn.also).map { surface(it)?.dataModel?.get(A2uiDataPath("/set")) }
        val names = sliders((listOf(turn.scene) + turn.also).flatMap { linesOf[it].orEmpty() })
        return sets.filterIsInstance<Map<*, *>>().flatMap { it.entries }
            .mapNotNull { (name, value) -> (value as? Number)?.let { (names["$name"] ?: "$name") to it.toDouble() } }
            .toMap()
    }

    /** Takes the model's [reply] to what was [asked], its messages one a line. */
    fun reply(asked: String, reply: String) {
        val set = setNow()
        val lines = reply.lines().filter { it.isNotBlank() }.map { Json.parseToJsonElement(it).jsonObject }
        val made = lines.mapNotNull { (it["createSurface"] as? JsonObject)?.surfaceId }
        val turn = turns.size + 1
        // The scenes of earlier answers this one changes, each by its copy's id.
        val copies = lines.mapNotNull { it.message?.surfaceId }.distinct().filter { it !in made }
            .associateWith { "$it.$turn" }
        copies.forEach { (id, copy) ->
            val from = lastOf[id] ?: id
            lastOf[id] = copy
            linesOf[from].orEmpty().forEach { send(it.on(copy)) }
            settle(copy)
            val data = surface(from)?.dataModel?.get(A2uiDataPath("/set"))
            if (data != null) surface(copy)?.dataModel?.update(A2uiDataPath("/set"), data)
        }
        lines.forEach { line -> send(line.on(copies[line.message?.surfaceId] ?: line.message?.surfaceId ?: return@forEach)) }
        (made + copies.values).forEach(::settle)
        turns += Turn(asked, set, scene = made.first(), also = copies.values.toList())
    }

    private fun send(line: JsonObject) {
        line.message?.surfaceId?.let { linesOf.getOrPut(it) { mutableListOf() } += line }
        processor.processInput(parser, line.toString())
    }

    // Until the library has taken all that was sent to [scene]: it reads each scene's messages in order.
    private fun settle(scene: String) {
        val mark = "${System.nanoTime()}"
        processor.processInput(
            parser,
            """{"version":"v0.9","updateDataModel":{"surfaceId":"$scene","path":"/settled","value":"$mark"}}""",
        )
        repeat(SettleTries) {
            if (surface(scene)?.dataModel?.get(A2uiDataPath("/settled")) == mark) return
            Thread.sleep(SettleWait)
        }
        error("The scene $scene never came: $errors")
    }

    private companion object {
        const val SettleTries = 500
        const val SettleWait = 10L
    }
}

// What each slider in [lines] sets, in the model's words, by the name it's bound to.
private fun sliders(lines: List<JsonObject>): Map<String, String> = lines
    .flatMap { ((it["updateComponents"] as? JsonObject)?.get("components") as? JsonArray).orEmpty() }
    .filterIsInstance<JsonObject>()
    .filter { it["component"]?.jsonPrimitive?.content == "Slider" }
    .mapNotNull { slider ->
        val path = (slider["value"] as? JsonObject)?.get("path")?.jsonPrimitive?.content ?: return@mapNotNull null
        path.substringAfterLast('/') to slider["label"]?.jsonPrimitive?.content.orEmpty()
    }
    .toMap()

// The one message in a line, whichever it is.
private val JsonObject.message: JsonObject? get() = values.firstNotNullOfOrNull { it as? JsonObject }

private val JsonObject.surfaceId: String? get() = get("surfaceId")?.jsonPrimitive?.content

// The same line for another scene.
private fun JsonObject.on(scene: String): JsonObject = JsonObject(
    mapValues { (_, value) -> if (value is JsonObject) JsonObject(value + ("surfaceId" to JsonPrimitive(scene))) else value },
)

/** What a component's properties hold, as JSON again, for what reads a panel of today's from it. */
internal fun Any?.asJson(): kotlinx.serialization.json.JsonElement = when (this) {
    is Map<*, *> -> JsonObject(entries.associate { (key, value) -> "$key" to value.asJson() })
    is List<*> -> JsonArray(map { it.asJson() })
    is Number -> JsonPrimitive(this)
    is Boolean -> JsonPrimitive(this)
    null -> kotlinx.serialization.json.JsonNull
    else -> JsonPrimitive("$this")
}
