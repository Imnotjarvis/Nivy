package com.nivy.insights.answer

import com.nivy.data.insights.AnswerRole
import com.nivy.data.insights.PanelFiller
import com.nivy.data.insights.PanelKind
import com.nivy.data.insights.SavedBucket
import com.nivy.data.insights.SavedMeasure
import com.nivy.data.insights.SavedSeries
import com.nivy.data.insights.SavedValue
import com.nivy.insights.InsightsSample
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

// Answers as a model writes them, for the readers' tests, and the values their panels are kept as.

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

/** An answer as a model writes it: its [sentences], then its [panels]. */
internal fun answerOf(sentences: List<JsonObject>, panels: List<JsonObject> = emptyList()): JsonObject =
    buildJsonObject {
        put("answer", JsonArray(sentences))
        put("panels", JsonArray(panels))
    }

/** An answer of one sentence, "Rent was 750.00 EUR a month", and its [panels]. */
internal fun answerWith(vararg panels: JsonObject): JsonObject =
    answerOf(listOf(sentence("Rent was {c.1.avg} a month", AnswerRole.Answer)), panels.toList())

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
