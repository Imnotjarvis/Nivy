package com.nivy.insights.answer

import com.nivy.data.insights.PanelSlot
import com.nivy.data.insights.SavedMeasure
import com.nivy.data.insights.SavedSeries
import com.nivy.data.insights.SavedValue
import com.nivy.domain.usecase.insights.InsightsPayload
import com.nivy.domain.usecase.insights.SeriesKind
import com.nivy.wallet.domain.pure.data.monthOf
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import java.time.YearMonth

/** Most panels an answer shows. */
internal const val MaxPanels = 10

/**
 * A panel as the model wrote it, its placeholders not written yet. Each of its [fields] is read as
 * it's asked for: a string, a list of strings, the items' objects of strings, and a number or null
 * for the rate; one that's missing reads as empty, and one this doesn't know is ignored. [leftOut]
 * for a field of another type, when it's asked for: so what's written where nothing is asked for, as
 * words on a panel Nivy fills, never leaves the panel out.
 */
internal class RawPanel(private val fields: JsonObject) {
    val kind: String get() = fields.text("kind")
    val title: String get() = fields.text("title")
    val finding: String get() = fields.text("finding")
    val notes: List<String> get() = fields.list("notes").map { it.text() }
    val series: List<String> get() = fields.list("series").map { it.text() }
    val items: List<RawItem> get() = fields.list("items").map { it.rawItem() }
    val highlight: String get() = fields.text("highlight")
    val against: String get() = fields.text("against")
    val month: String get() = fields.text("month")
    val rate: Double? get() = fields.number("rate")
    val change: String get() = fields.text("change")

    /** Whether it fills [slot]: a list with something in it, a string with more than spaces, a rate. */
    fun fills(slot: PanelSlot): Boolean = when (slot) {
        PanelSlot.Series -> series.isNotEmpty()
        PanelSlot.Items -> items.isNotEmpty()
        PanelSlot.Highlight -> highlight.isNotBlank()
        PanelSlot.Against -> against.isNotBlank()
        PanelSlot.Month -> month.isNotBlank()
        PanelSlot.Rate -> rate != null
        PanelSlot.Change -> change.isNotBlank()
    }
}

/** A figure of a panel as the model wrote it: its [label], its [value], a placeholder, and its [note]. */
internal data class RawItem(val label: String, val value: String, val note: String)

/**
 * The panels of [content], the model's answer, as it wrote them: the first [MaxPanels] of its list
 * of panels, whatever they hold; the rest are left out. None when it isn't JSON with a list of
 * panels.
 */
internal fun panelsIn(content: String): List<JsonElement> {
    val json = try {
        Json.parseToJsonElement(content.withoutFence())
    } catch (_: SerializationException) {
        return emptyList()
    }
    val panels = (json as? JsonObject)?.get("panels") as? JsonArray
    return panels.orEmpty().take(MaxPanels)
}

/** The panel this is, as the model wrote it; [leftOut] when it isn't an object. */
internal fun JsonElement.rawPanel(): RawPanel = RawPanel(this as? JsonObject ?: leftOut())

/** [read] of the string, trimmed, when there's more than spaces in it; null when there isn't. */
internal inline fun <T : Any> String.ifFilled(read: (String) -> T): T? =
    trim().takeIf { it.isNotEmpty() }?.let(read)

/**
 * A panel's slots, read against the [payload] that was sent with the [question], never another:
 * words held to the facts' rules, values worked out and written as a fact's are, and series,
 * buckets, months, rates and amounts typed as the payload and the question hold them. Each is null
 * when it doesn't pass.
 */
internal class PanelSlots(private val payload: InsightsPayload, question: String?) {
    private val typed = numbersIn(question.orEmpty())
    private val typedAmounts = amountsIn(question.orEmpty())
    private val writer = PlaceholderWriter(payload, typed)
    private val numbers = FormulaNumbers(typed)

    /**
     * [text], a title, a finding, a note or a label, as the page shows it, by [line]'s rules, when
     * it's [MaxChars] long at most as written; null when it isn't, doesn't pass, or nothing's left.
     */
    fun words(text: String): String? = text.takeIf { it.length <= MaxChars }?.let { line(it, writer, typed) }

    /**
     * The value [text] stands for, when it's [MaxChars] long at most as written, as a fact is, and
     * one placeholder with nothing but spaces around it that works out to an amount, a share or a
     * count, as [PlaceholderWriter] works it out; null otherwise, as for words, a bucket's name or two
     * placeholders.
     */
    fun value(text: String): SavedValue? = placeholderIn(text)?.let(writer::valueOf)

    /**
     * The amount [text] gives a panel Nivy fills, what a What if tries or the floor it keeps to: one
     * [value] that's an amount; or a calc of nothing but plain numbers, one of them typed in the
     * question as an amount may be, which counts as one in the payload's currency: {calc:250},
     * {calc:-250}, {calc:3000*2}, or {calc:1200/12} with the 12 months in a year. Only these panels
     * take such a number for an amount: anywhere else it's no value of the payload's, and what holds it
     * is left out. Null for anything else, as for 12 alone, or for 10 or 0.1 where the question has
     * only "10%", a share.
     */
    fun amount(text: String): SavedValue? = value(text)?.takeIf { it.measure == SavedMeasure.Amount }
        ?: placeholderIn(text)
            ?.takeIf { inside -> numbersIn(inside).any { it.toDoubleOrNull() in typedAmounts } }
            ?.let(writer::plainNumber)
            ?.let { savedAmount(it, payload.currency) }

    /**
     * The trend of a tile whose [value] is a plain {id}: the values of the series it's of, the one
     * named by the id less its last part ("spending" for {spending.avg} and {spending.2026-11}, "c.2"
     * for {c.2.total}), in the buckets the averages count, finished and whole, only: a bucket still
     * running or cut short is never a point of the line. Null for a formula, an id under no series,
     * fewer than 3 such buckets, or one of them without a value.
     */
    fun trend(value: String): List<Double?>? = placeholderIn(value)?.trim()
        ?.takeUnless { writer.isFormula(it) }
        ?.let { id -> payload.series[id.substringBeforeLast('.', missingDelimiterValue = "")]?.values }
        ?.filterIndexed { index, _ -> payload.buckets.getOrNull(index)?.counted == true }
        ?.takeIf { values -> values.size >= MinTrend && values.none { it == null } }

    /**
     * The series [id] names, as the payload has it: its values, what they measure, and its name, a
     * category's or a budget's, or its own id for the others ("spending"). Null when the payload has
     * no such series.
     */
    fun series(id: String): SavedSeries? = payload.series[id]?.let { series ->
        SavedSeries(name = nameOf(id), measure = series.kind.measure, values = series.values)
    }

    /** The index of the bucket [key] is the key of; null when the payload has no such bucket. */
    fun bucket(key: String): Int? = payload.buckets.indexOfFirst { it.key == key }.takeIf { it >= 0 }

    /**
     * [text] as a month, YYYY-MM, when it's a real one and not after today's, as months start on the
     * payload's day; null otherwise.
     */
    fun month(text: String): String? = text.takeIf { MonthPattern.matches(it) }
        ?.takeUnless { YearMonth.parse(it).isAfter(monthOf(payload.today, payload.monthStartDay)) }

    /**
     * [rate], a share as a fraction, when it's above 0 and 1 at most, and one the question holds, as
     * typed or as a percent's fraction: 0.4 for "40%" or "40". Null otherwise.
     */
    fun rate(rate: Double): Double? = rate.takeIf { it > 0 && it <= 1 && numbers.measureOf(it) == Measure.Typed }

    // What's between the braces of [text]'s one placeholder, when nothing but spaces is around it and
    // [text] is [MaxChars] long at most, as a fact is.
    private fun placeholderIn(text: String): String? = text.takeIf { it.length <= MaxChars }
        ?.let(::pieces)
        ?.filterNot { it is Piece.Words && it.text.isBlank() }
        ?.let { it.singleOrNull() as? Piece.Placeholder }
        ?.inside

    // A series' name: its category's or its budget's, as the payload has them, or its own id.
    private fun nameOf(id: String): String = payload.categories.firstOrNull { it.id == id }?.name
        ?: payload.budgets?.items?.firstOrNull { it.id == id }?.name
        ?: id
}

private val SeriesKind.measure: SavedMeasure
    get() = when (this) {
        SeriesKind.Amount -> SavedMeasure.Amount
        SeriesKind.Share -> SavedMeasure.Share
        SeriesKind.Count -> SavedMeasure.Count
    }

private fun JsonObject.text(name: String): String = get(name)?.text().orEmpty()

private fun JsonObject.list(name: String): List<JsonElement> = when (val field = get(name)) {
    null -> emptyList()
    is JsonArray -> field
    else -> leftOut()
}

private fun JsonObject.number(name: String): Double? = when (val field = get(name)) {
    null, JsonNull -> null
    is JsonPrimitive -> field.takeUnless { it.isString }?.doubleOrNull ?: leftOut()
    else -> leftOut()
}

private fun JsonElement.text(): String = (this as? JsonPrimitive)?.takeIf { it.isString }?.content ?: leftOut()

private fun JsonElement.rawItem(): RawItem {
    val fields = this as? JsonObject ?: leftOut()
    return RawItem(label = fields.text("label"), value = fields.text("value"), note = fields.text("note"))
}

// The fewest points a tile's line is drawn with: fewer don't make a trend.
private const val MinTrend = 3

private val MonthPattern = Regex("""\d{4}-(0[1-9]|1[0-2])""")
