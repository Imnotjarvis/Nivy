package com.nivy.insights.answer

import com.nivy.data.insights.PanelKind
import com.nivy.data.insights.PanelSlot
import com.nivy.data.insights.SavedBucket
import com.nivy.data.insights.SavedBudget
import com.nivy.data.insights.SavedItem
import com.nivy.data.insights.SavedMeasure
import com.nivy.data.insights.SavedPanel
import com.nivy.data.insights.SavedSplit
import com.nivy.data.insights.SavedSplitParts
import com.nivy.data.insights.SavedValue
import com.nivy.domain.usecase.insights.BudgetFigures
import com.nivy.domain.usecase.insights.InsightsGrouping
import com.nivy.domain.usecase.insights.InsightsPayload
import com.nivy.domain.usecase.insights.SalarySplit
import kotlinx.serialization.json.JsonElement

/**
 * The panels of the model's answer, [content], the text [readAnswer] reads, that pass, in order:
 * each of a kind [offered] that this reader reads, its words held to the facts' rules and its data
 * checked against the [payload] that was sent with the [question], never another, and kept as it
 * shows, worked out and written, without an id. A split with a rate keeps none of the model's
 * words, as Nivy writes them. A panel that doesn't pass is left out, and the rest are read on; of
 * the findings, only the first that passes is kept. None when the answer has no panels to read. It
 * never throws.
 */
internal fun readPanels(
    content: String,
    payload: InsightsPayload,
    question: String?,
    offered: Set<PanelKind>,
): List<SavedPanel> {
    val reader = PanelReader(payload, PanelSlots(payload, question), offered)
    val panels = panelsIn(content).mapNotNull(reader::read)
    val finding = panels.indexOfFirst { it.kind == PanelKind.Finding.key }
    return panels.filterIndexed { index, panel -> index == finding || panel.kind != PanelKind.Finding.key }
}

/** What leaves a panel out: its reading stops there, and the answer's next panel is read. */
internal class LeftOut : Exception("A panel the phone leaves out")

/** Leaves out the panel being read. */
internal fun leftOut(): Nothing = throw LeftOut()

// Reads a panel as any kind's, its words and every slot it fills against the [payload], then holds
// it to its own kind's rules: how many figures or series, of what measure, and what's picked out.
private class PanelReader(
    private val payload: InsightsPayload,
    private val slots: PanelSlots,
    private val offered: Set<PanelKind>,
) {
    fun read(element: JsonElement): SavedPanel? = try {
        panel(element.rawPanel())
    } catch (_: LeftOut) {
        null
    }

    private fun panel(raw: RawPanel): SavedPanel {
        val kind = PanelKind.of(raw.kind)?.takeIf { it in offered && it in Readable } ?: leftOut()
        if (PanelSlot.entries.any { it !in kind.slots && raw.fills(it) }) leftOut()
        // A split with a rate holds none of the model's words, whatever it wrote, even words that
        // wouldn't pass: Nivy writes them all, for each share the person tries on it.
        val nivysWords = kind == PanelKind.Split && raw.rate != null
        val panel = SavedPanel(
            kind = kind.key,
            // Of the others, only a finding may go without a title.
            title = if (nivysWords || (kind == PanelKind.Finding && raw.title.isBlank())) "" else words(raw.title),
            finding = if (nivysWords) "" else words(raw.finding),
            notes = if (nivysWords) emptyList() else raw.notes.take(MaxNotes).mapNotNull(slots::words),
            series = raw.series.map { slots.series(it.trim()) ?: leftOut() },
            items = raw.items.map(::item),
            against = raw.against.ifFilled(::value),
            rate = raw.rate?.let { slots.rate(it) ?: leftOut() },
            month = raw.month.ifFilled { slots.month(it) ?: leftOut() },
            change = raw.change.ifFilled { slots.change(it) ?: leftOut() },
        )
        return when (kind) {
            PanelKind.Finding -> panel
            PanelKind.Tiles -> tiles(raw, panel)
            PanelKind.Bars -> bars(raw, panel)
            PanelKind.Shares -> shares(raw, panel)
            PanelKind.Rows -> panel.takeIf { it.items.size in 1..MaxRows } ?: leftOut()
            PanelKind.Split -> split(panel)
            PanelKind.Budgets -> budgets(raw, panel)
            PanelKind.Progress -> progress(panel)
            else -> leftOut()
        }
    }

    // Up to 4 figures, each with the trend of the series a plain {id} is of.
    private fun tiles(raw: RawPanel, panel: SavedPanel): SavedPanel {
        if (panel.items.size !in 1..MaxTiles) leftOut()
        val items = panel.items.zip(raw.items) { item, written -> item.copy(trend = slots.trend(written.value)) }
        return panel.copy(items = items)
    }

    // One series over the payload's buckets, with values in 2 of them or more, a bucket picked out or
    // none; or figures of one measure, one picked out or none. Never a value below 0: a bar can't go
    // below nothing, and a bucket without a value has no bar, never one that reads as a low bucket.
    private fun bars(raw: RawPanel, panel: SavedPanel): SavedPanel {
        val values = panel.series.flatMap { it.values }.filterNotNull() + panel.items.map { it.value.value }
        val bars = panel.series.singleOrNull()?.values?.count { it != null } ?: 0
        val overBuckets = panel.items.isEmpty() && bars >= MinBars && payload.buckets.size <= MaxBars
        val ofItems = panel.series.isEmpty() && panel.items.size in MinBars..MaxBars &&
            panel.items.map { it.value.measure }.distinct().size == 1
        return when {
            values.any { it < 0 } -> leftOut()
            overBuckets -> panel.copy(buckets = buckets(), highlight = pickedBucket(raw))
            ofItems -> panel.copy(highlight = pickedItem(raw))
            else -> leftOut()
        }
    }

    // Parts of a whole, one picked out or none: amounts, none below 0, of a whole above 0 that they
    // add up to no more than, but for a cent of rounding each. What's left of it is the drawer's.
    private fun shares(raw: RawPanel, panel: SavedPanel): SavedPanel {
        val whole = panel.against?.takeIf { it.measure == SavedMeasure.Amount && it.value > 0 } ?: leftOut()
        val parts = panel.items.map { it.value }
        val amounts = parts.all { it.measure == SavedMeasure.Amount && it.value >= 0 }
        val fits = parts.sumOf { it.value } <= whole.value + Cent * parts.size
        if (parts.size !in MinShares..MaxShares || !amounts || !fits) leftOut()
        return panel.copy(highlight = pickedItem(raw))
    }

    // The salary split now, and with the share the question asked about set aside, where it asked.
    private fun split(panel: SavedPanel): SavedPanel {
        val split = payload.split ?: leftOut()
        val asked = panel.rate?.let { split.atSetAsideShare(it) }
        return panel.copy(split = SavedSplit(now = parts(split), asked = asked?.let(::parts)))
    }

    // Each budget's spending against its limit over the period or, in a month picked out where the
    // buckets are months, that month's against its amount a month: by name, never by id.
    private fun budgets(raw: RawPanel, panel: SavedPanel): SavedPanel {
        val budgets = raw.series.map { id -> payload.budgets?.items?.firstOrNull { it.id == id.trim() } ?: leftOut() }
        val month = pickedBucket(raw)
        if (budgets.size !in 1..MaxBudgets || (month != null && payload.grouping != InsightsGrouping.Month)) leftOut()
        return panel.copy(
            series = emptyList(),
            buckets = if (month == null) emptyList() else buckets(),
            highlight = month,
            budgets = budgets.map { budget -> if (month == null) overPeriod(budget) else inMonth(budget, month) },
        )
    }

    // How far one figure is to a goal of its measure: the figure 0 or more, the goal above 0.
    private fun progress(panel: SavedPanel): SavedPanel {
        val figure = panel.items.singleOrNull()?.value ?: leftOut()
        val goal = panel.against ?: leftOut()
        if (figure.measure != goal.measure || figure.value < 0 || goal.value <= 0) leftOut()
        return panel
    }

    // A figure: its label, which every figure has, its value, and its note, none where it doesn't pass.
    private fun item(raw: RawItem): SavedItem =
        SavedItem(label = words(raw.label), value = value(raw.value), note = slots.words(raw.note).orEmpty())

    // The bucket picked out, by its index in the payload's; none for an empty highlight.
    private fun pickedBucket(raw: RawPanel): Int? = raw.highlight.ifFilled { slots.bucket(it) ?: leftOut() }

    // The item picked out, by its index: the one whose value is written as the highlight is; none
    // for an empty highlight.
    private fun pickedItem(raw: RawPanel): Int? = raw.highlight.ifFilled { picked ->
        raw.items.indexOfFirst { it.value.trim() == picked }.takeIf { it >= 0 } ?: leftOut()
    }

    private fun buckets(): List<SavedBucket> =
        payload.buckets.map { SavedBucket(it.key, it.name, finished = it.finished, whole = it.whole) }

    private fun parts(split: SalarySplit) = SavedSplitParts(
        salary = amount(split.salary),
        bills = amount(split.bills),
        investments = amount(split.investments),
        setAside = amount(split.setAside),
        spendingMoney = amount(split.spendingMoney),
        left = amount(split.left),
    )

    private fun overPeriod(budget: BudgetFigures) =
        SavedBudget(budget.name, spent = amount(budget.spent), limit = amount(budget.limit))

    private fun inMonth(budget: BudgetFigures, month: Int) = SavedBudget(
        budget.name,
        spent = amount(budget.byBucket.getOrNull(month) ?: leftOut()),
        limit = amount(budget.amount),
    )

    private fun amount(value: Double): SavedValue = savedAmount(value, payload.currency)

    private fun words(text: String): String = slots.words(text) ?: leftOut()

    private fun value(text: String): SavedValue = slots.value(text) ?: leftOut()
}

// [read] of the string, trimmed, when there's more than spaces in it; null when there isn't.
private inline fun <T : Any> String.ifFilled(read: (String) -> T): T? = trim().takeIf { it.isNotEmpty() }?.let(read)

/** The kinds this reader reads: any other is left out, offered or not. */
internal val Readable: Set<PanelKind> = PanelKind.entries.take(ReadableKinds).toSet()

// The catalog's first kinds, which this reader reads.
private const val ReadableKinds = 8

/** The fewest bars a bars panel draws: buckets with a value, or figures. */
internal const val MinBars = 2

/** The most bars a bars panel draws: buckets, or figures. */
internal const val MaxBars = 12

/** The fewest parts a shares panel splits its whole into. */
internal const val MinShares = 2

private const val MaxTiles = 4
private const val MaxShares = 8
private const val MaxRows = 8
private const val MaxBudgets = 8

// A cent of rounding for each part of a whole.
private const val Cent = 0.01
