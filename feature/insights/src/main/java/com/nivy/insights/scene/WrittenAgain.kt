package com.nivy.insights.scene

import com.nivy.data.insights.AskedChat.Companion.MostBefore
import com.nivy.data.insights.SavedScene
import com.nivy.data.insights.SavedTurn
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

// The answers of a chat as they go with its next question: which do, and each written again as a model writes
// one, so that the model sees its own answers, and can change a panel of one.

/** The turns of this chat, the oldest first, that go with its next question: the last [MostBefore]. */
internal fun List<SavedTurn>.goingAlong(): List<SavedTurn> = takeLast(MostBefore)

/**
 * The turns of [before], a chat's, the oldest first, whose answers go with a question over the [totals], by their
 * [SavedTurn.totals]' id, and so are the ones its answer can change: of those that go ([goingAlong]) the ones over
 * the same, by the surface each has in that request: "a1", "a2" and on. The question's own answer is the next. The
 * reader and the sender both go by this.
 */
internal fun surfacesOf(before: List<SavedTurn>, totals: String): Map<String, SavedTurn> =
    before.goingAlong()
        .filter { it.totals?.id == totals && it.scenes.isNotEmpty() }
        .mapIndexed { index, turn -> "a${index + 1}" to turn }
        .toMap()

/**
 * The answer asked at [answers] as it is now in these turns of a chat, the oldest first: the last copy of it a later
 * turn made, or its own. Null when none has it.
 */
internal fun List<SavedTurn>.sceneNow(answers: Long): SavedScene? =
    asReversed().firstNotNullOfOrNull { turn -> turn.scenes.firstOrNull { it.answers == answers } }

/**
 * The answer of the turn that has a [surface] among the [surfaces] of a request ([surfacesOf]) as the model would
 * write it for that: A2UI messages, a line each, its own parts first, then what it changed of earlier answers that go
 * too. Its sliders are where it had them; where the person has them now goes with the question.
 */
internal fun writtenAgain(surface: String, surfaces: Map<String, SavedTurn>): String {
    val turn = surfaces.getValue(surface)
    val before = surfaces.values.takeWhile { it.askedAt != turn.askedAt }
    val own = turn.scenes.first()
    val changed = turn.scenes.drop(1).mapNotNull { scene ->
        surfaces.entries.firstOrNull { it.value.askedAt == scene.answers }?.let { it.key to scene }
    }
    val lines = listOf(message("createSurface", surface) { put("catalogId", Catalog) }) +
        dataMessages(surface, own.start) +
        partsMessage(surface, own.parts) +
        changed.flatMap { (its, scene) ->
            val start = before.sceneNow(scene.answers)?.start.orEmpty()
            dataMessages(its, scene.start.filter { (path, value) -> start[path] != value }) +
                partsMessage(its, scene.parts.filter { it.id in scene.changed })
        }
    return lines.joinToString("\n")
}

private fun partsMessage(surface: String, parts: List<JsonObject>): JsonObject =
    message("updateComponents", surface) { put("components", JsonArray(parts)) }

// A message for the sliders' amounts, and one for which views show, when there are any.
private fun dataMessages(surface: String, data: Map<String, Double>): List<JsonObject> =
    listOf(SetPath, ViewPath).mapNotNull { root ->
        data.filterKeys { it.startsWith(root) }.takeIf { it.isNotEmpty() }?.let { held ->
            message("updateDataModel", surface) {
                put("path", "/${root.trimEnd('/')}")
                putJsonObject("value") {
                    held.forEach { (path, value) -> put(path.removePrefix(root), JsonPrimitive(plainNumber(value))) }
                }
            }
        }
    }

private fun message(name: String, surface: String, held: JsonObjectBuilder.() -> Unit): JsonObject = buildJsonObject {
    put("version", Version)
    putJsonObject(name) {
        put("surfaceId", surface)
        held()
    }
}

private const val Version = "v0.9"
private const val Catalog = "nivy/insights/1"
