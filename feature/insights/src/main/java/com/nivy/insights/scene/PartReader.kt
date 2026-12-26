package com.nivy.insights.scene

import com.nivy.data.insights.SavedScene
import com.nivy.data.insights.SavedValue
import com.nivy.insights.answer.leftOut
import com.nivy.insights.scene.ScenePart.Bridge
import com.nivy.insights.scene.ScenePart.Choice
import com.nivy.insights.scene.ScenePart.Compare
import com.nivy.insights.scene.ScenePart.Course
import com.nivy.insights.scene.ScenePart.Figures
import com.nivy.insights.scene.ScenePart.Flow
import com.nivy.insights.scene.ScenePart.Hundred
import com.nivy.insights.scene.ScenePart.Slider
import kotlinx.serialization.json.JsonObject
import kotlin.math.abs

/**
 * Reads what a panel of a [scene] shows, a part at a time, its words and numbers by [words]: each part
 * whole, or [leftOut], for a value that can't be worked out or isn't one the part takes, a name that
 * doesn't pass, more or fewer of them than it takes, or parts that don't come to their whole. Never with
 * something missing, or taken for zero.
 */
internal class PartReader(
    private val scene: SavedScene,
    private val parts: SceneParts,
    private val words: SceneWords.Written,
) {
    /** What the [part] with a place in a panel shows; null for a slider that has nowhere to go, which leaves no gap. */
    fun read(part: JsonObject): ScenePart? = when (part.component) {
        SliderPart -> slider(part)
        ChoicePart -> choice(part)
        else -> chart(part)
    }

    // The parts a choice can show too: figures, or a chart.
    private fun chart(part: JsonObject): ScenePart = when (part.component) {
        FiguresPart -> figures(part)
        "Flow" -> flow(part)
        "Bridge" -> bridge(part)
        "Course" -> course(part)
        "Hundred" -> hundred(part)
        "Compare" -> compare(part)
        else -> leftOut()
    }

    private fun figures(part: JsonObject) = Figures(
        part.objects("items", 1..MaxFigures).map { item ->
            Figures.Item(name(item), value(item, "value"), note = words.words(item.string("note")))
        },
    )

    // The whole, and the parts of it, each in the one it comes out of, by its name, which has to be that
    // one's alone; one that comes out of none of them is the whole's own. What a part splits into comes to it.
    // Drawn two deep: what the parts of a part split into in turn isn't, and what they come to is.
    private fun flow(part: JsonObject): Flow {
        val whole = part.objectOrNone("whole") ?: leftOut()
        val value = amount(whole, "value", above = 0.0)
        val streams = part.objects("parts", 2..MaxStreams)
        val branches = streams.map { stream ->
            Branch(name(stream), oneOf(streams.size, stream), words.words(stream.string("from")), tone(stream))
        }
        val named = branches.groupBy { it.label }
        if (branches.any { (named[it.from]?.size ?: 1) > 1 }) leftOut()
        val from = branches.groupBy { branch -> branch.from?.takeIf { it in named } }
        val own = from[null].orEmpty()
        val splits = from.all { (label, held) -> label == null || comeTo(named.getValue(label).single().value, held) }
        if (!splits || !comeTo(value, own) || own.sumOf { it.count(from) } != branches.size) leftOut()
        return Flow(
            Flow.Stream(
                label = name(whole),
                value = value,
                parts = own.map { branch -> branch.stream(from[branch.label].orEmpty().map { it.stream() }) },
                income = words.isIncome(whole.string("value")),
            ),
        )
    }

    private class Branch(val label: String, val value: SavedValue, val from: String?, val tone: Tone) {
        fun stream(parts: List<Flow.Stream> = emptyList()) = Flow.Stream(label, value, tone, parts)

        // How many there are of it, with those that come [from] it, down to the last. One that comes out of
        // itself is never met on the way down from the whole.
        fun count(from: Map<String?, List<Branch>>): Int = 1 + from[label].orEmpty().sumOf { it.count(from) }
    }

    private fun comeTo(whole: SavedValue, parts: List<Branch>) = addsUp(whole.value, parts.map { it.value.value })

    // What didn't change isn't drawn as a change.
    private fun bridge(part: JsonObject): Bridge {
        fun of(end: JsonObject) = Bridge.Amount(name(end), amount(end, "value"), picked = tone(end) == Tone.Picked)
        val from = of(part.objectOrNone("from") ?: leftOut())
        val to = of(part.objectOrNone("to") ?: leftOut())
        val changes = part.objects("changes", 2..MaxChanges).map(::of)
        if (!addsUp(to.value.value - from.value.value, changes.map { it.value.value })) leftOut()
        return Bridge(from, changes.filter { it.value.value != 0.0 }.ifEmpty { leftOut() }, to)
    }

    private fun course(part: JsonObject): Course {
        val months = (part.number("months")?.toInt() ?: MonthsInYear).coerceIn(MonthsAhead)
        // The month that's running is now, where the lines start.
        val now = words.month
        fun line(name: String) = part.objectOrNone(name)?.let { Course.Line(name(it), amount(it, "eachMonth").value) }
        val asNow = line("now")
        val tried = line("tried")
        if (asNow == null && tried == null) leftOut()
        val once = part.objectOrNone("once")?.let { once ->
            val month = once.string("month")?.trim()
            val index = (0..months).firstOrNull { now.plusMonths(it.toLong()).toString() == month } ?: leftOut()
            // The way it goes is said in a word, never by a sign, which models write now and then.
            val amount = abs(amount(once, "amount").value)
            Course.Once(name(once), index, if (once.string("way") == "gain") amount else 0.0 - amount)
        }
        val adds = words.words(part.string("adds")) ?: leftOut()
        return Course(adds, first = now.plusMonths(1), months, asNow, tried, once)
    }

    private fun hundred(part: JsonObject): Hundred {
        val whole = amount(part, "whole", above = 0.0)
        val parts = part.objects("parts", 2..MaxOfHundred)
        val items = parts.map { Hundred.Item(name(it), oneOf(parts.size, it), tone(it)) }
        if (items.sumOf { it.value.value } > whole.value + roundingOf(items.size)) leftOut()
        return Hundred(whole, items)
    }

    private fun compare(part: JsonObject): Compare {
        val rows = part.objects("rows", 2..MaxCompared).map { row ->
            fun of(time: String) = amount(row, time, least = 0.0).value
            Compare.Row(name(row), was = of("was"), now = of("now"), picked = tone(row) == Tone.Picked)
        }
        if (rows.none { it.was > 0 || it.now > 0 }) leftOut()
        return Compare(
            before = time(part.string("before")),
            after = time(part.string("after")),
            rows = rows,
        )
    }

    // What a time is called, never an amount, which models put there now and then.
    private fun time(text: String?): String = words.words(text)?.takeIf { words.value(text) == null } ?: leftOut()

    // Where it may stop was worked out when the answer was read; without that there's no slider.
    private fun slider(part: JsonObject): Slider? {
        val path = part.path ?: return null
        val stops = scene.stops[path] ?: return null
        val amount = scene.data[path] ?: return null
        return words.words(part.string("label"))?.let { Slider(path, it, words.amountOf(amount), stops) }
    }

    // Every view of it is whole, those not shown too, so that a tap never opens on nothing.
    private fun choice(part: JsonObject): Choice {
        val options = part.objects("options", 2..MaxViews).map { option ->
            val view = option.string("child")?.let { parts[it] } ?: leftOut()
            Choice.Option(name(option), chart(view))
        }
        val path = part.path ?: leftOut()
        val shown = scene.data[path] ?: part.number("value") ?: 0.0
        return Choice(path, options, shown.toInt().coerceIn(options.indices))
    }

    private fun name(of: JsonObject): String = words.words(of.string("label")) ?: leftOut()

    private fun value(of: JsonObject, property: String): SavedValue = words.value(of.string(property)) ?: leftOut()

    // An amount, [least] or more, and more than [above].
    private fun amount(of: JsonObject, property: String, least: Double? = null, above: Double? = null): SavedValue =
        words.amount(of.string(property))
            ?.takeIf { (least == null || it.value >= least) && (above == null || it.value > above) }
            ?: leftOut()

    // One of the [count] parts of an amount, 0 or more: what's left over may come out a cent or so below nothing, where
    // the others were rounded up, and is nothing then.
    private fun oneOf(count: Int, part: JsonObject): SavedValue = amount(part, "value").let { value ->
        when {
            value.value >= 0 -> value
            value.value > -roundingOf(count) -> words.amountOf(0.0)
            else -> leftOut()
        }
    }

    private fun tone(of: JsonObject): Tone = when (of.string("tone")) {
        "picked" -> Tone.Picked
        "kept" -> Tone.Kept
        else -> Tone.Plain
    }
}

// Whether the [parts] of an amount come to the [whole] of it, but for how they were rounded.
private fun addsUp(whole: Double, parts: List<Double>): Boolean = abs(whole - parts.sum()) < roundingOf(parts.size)

// How far from an amount so many [parts] of it may come to, each of them and the amount rounded to the cent on its own,
// as averages are.
private fun roundingOf(parts: Int): Double = HalfACent * (parts + 1)

private const val MaxFigures = 3
private const val MaxStreams = 9
private const val MaxChanges = 4
private const val MaxOfHundred = 5
private const val MaxCompared = 6
private const val MaxViews = 3

private const val MonthsInYear = 12
private val MonthsAhead = 3..24

// The most an amount moves as it's rounded.
private const val HalfACent = 0.005
