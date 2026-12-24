package com.nivy.insights.answer

import com.nivy.data.insights.AnswerRole
import com.nivy.data.insights.PanelFiller
import com.nivy.data.insights.PanelKind
import com.nivy.data.insights.SavedBucket
import com.nivy.data.insights.SavedMeasure
import com.nivy.data.insights.SavedPanel
import com.nivy.data.insights.SavedSeries
import com.nivy.data.insights.SavedTurn
import com.nivy.data.insights.SavedValue
import com.nivy.domain.usecase.insights.InsightsPayload
import com.nivy.insights.InsightsSample
import com.nivy.insights.LentPanels
import com.nivy.insights.lentBy
import com.nivy.insights.scene.asked
import com.nivy.insights.scene.made
import com.nivy.insights.scene.readingOf
import com.nivy.insights.scene.root
import com.nivy.insights.scene.sceneOf
import com.nivy.insights.scene.written
import com.nivy.wallet.ui.insights.ReadyPanel
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

// Answers as a model writes them, for the readers' tests, what reads them, and the values their panels are kept as.

/** The kinds the model fills, all of them. */
internal val ModelsKinds: Set<PanelKind> =
    PanelKind.entries.filterTo(LinkedHashSet()) { it.filledBy == PanelFiller.Model }

/** A panel as a model writes it: every field there, whatever its kind, those not given empty. */
internal fun panel(
    kind: String,
    title: String = "",
    finding: String = "",
    notes: List<String> = emptyList(),
    series: List<String> = emptyList(),
    items: List<JsonObject> = emptyList(),
    highlight: String = "",
    against: String = "",
    month: String = "",
    rate: Double? = null,
    change: String = "",
): JsonObject = buildJsonObject {
    put("kind", kind)
    put("title", title)
    put("finding", finding)
    putJsonArray("notes") { notes.forEach { add(it) } }
    putJsonArray("series") { series.forEach { add(it) } }
    put("items", JsonArray(items))
    put("highlight", highlight)
    put("against", against)
    put("month", month)
    put("rate", rate)
    put("change", change)
}

/** A panel's figure as a model writes it. */
internal fun item(label: String, value: String, note: String = ""): JsonObject = buildJsonObject {
    put("label", label)
    put("note", note)
    put("value", value)
}

/** A sentence of an answer as a model writes it. */
internal fun sentence(text: String, role: AnswerRole = AnswerRole.Reason): JsonObject = buildJsonObject {
    put("text", text)
    put("role", role.key)
}

/**
 * A reply as a model writes it: its [sentences], then its [panels], each one of Nivy's own that it asks for, all
 * under its root.
 */
internal fun replyOf(sentences: List<JsonObject>, panels: List<JsonObject> = emptyList()): String {
    val parts = sentences.mapIndexed { i, sentence -> sentence.asPart("s${i + 1}", "Sentence") } +
        panels.mapIndexed { i, panel -> JsonObject(mapOf("panel" to panel)).asPart("p${i + 1}", "NivyPanel") }
    val ids = parts.map { it.getValue("id").jsonPrimitive.content }
    val written = listOf(root(*ids.toTypedArray())) + parts.map { it.toString() }
    return made("a1") + "\n" + written("a1", *written.toTypedArray())
}

private fun JsonObject.asPart(id: String, component: String) =
    JsonObject(mapOf("id" to JsonPrimitive(id), "component" to JsonPrimitive(component)) + this)

/** A reply of one sentence, "Rent was 750.00 EUR a month", and its [panels]. */
internal fun replyWith(vararg panels: JsonObject): String =
    replyOf(listOf(sentence("Rent was {c.1.avg} a month", AnswerRole.Answer)), panels.toList())

/** What each of the [panels] of an answer to a [question] is kept as, by itself: nothing for one left out. */
internal fun readPanels(
    panels: List<JsonObject>,
    payload: InsightsPayload,
    question: String?,
    offered: Set<PanelKind>,
): List<SavedPanel> {
    val slots = PanelSlots(payload, TypedNumbers(listOfNotNull(question)))
    return panels.mapNotNull { readPanel(it, payload, slots, offered) }
}

/**
 * The turn that asks the [question] of the [payload], answered with a whole [reply]; null when it comes to no
 * answer. Its panels are the ones the page would keep, a screen's too, of those [lent] and [ready].
 */
internal fun turnOf(
    reply: String,
    question: String?,
    payload: InsightsPayload = InsightsSample.Payload,
    lent: LentPanels = lentBy(),
    ready: Map<PanelKind, ReadyPanel> = emptyMap(),
): SavedTurn? = runBlocking {
    readingOf(asked(question), emptyList(), payload, lent, ready).read(reply, over = true).turn
}

/** The sentences of the answer to a [question] in a [reply], as the page shows them; none when it's no answer. */
internal fun readSentences(reply: String, payload: InsightsPayload, question: String?): List<String> =
    turnOf(reply, question, payload)?.sentences.orEmpty()

/** The sentences of this turn's answer, asked first, as the page shows them. */
internal val SavedTurn.sentences: List<String> get() = sceneOf(this, listOf(this)).sentences

/** Nivy's own panels in this turn's answer. */
internal val SavedTurn.nivys: List<SavedPanel> get() = scenes.first().panels.values.toList()

/**
 * [InsightsSample]'s months, as charts keep them: July cut short, as the period starts on Jul 10, and
 * December still running.
 */
internal val SampleMonths: List<SavedBucket> = listOf(
    SavedBucket("2026-07", "July", finished = true, whole = false),
    SavedBucket("2026-08", "August", finished = true, whole = true),
    SavedBucket("2026-09", "September", finished = true, whole = true),
    SavedBucket("2026-10", "October", finished = true, whole = true),
    SavedBucket("2026-11", "November", finished = true, whole = true),
    SavedBucket("2026-12", "December", finished = false, whole = false),
)

/** A series of amounts, a value a bucket, without one for those still to come. */
internal fun amounts(name: String, vararg values: Double?) =
    SavedSeries(name, SavedMeasure.Amount, values.toList())

/** An amount in euros, [written] with its code after it. */
internal fun eur(value: Double, written: String) = SavedValue(value, SavedMeasure.Amount, "$written\u00A0EUR")

/** A share, as a fraction, and as it's [written]. */
internal fun share(value: Double, written: String) = SavedValue(value, SavedMeasure.Share, written)

/** A count, and as it's [written]. */
internal fun count(value: Double, written: String) = SavedValue(value, SavedMeasure.Count, written)
