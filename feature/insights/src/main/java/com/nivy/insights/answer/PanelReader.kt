package com.nivy.insights.answer

import com.nivy.data.insights.PanelFiller
import com.nivy.data.insights.PanelKind
import com.nivy.data.insights.PanelSlot
import com.nivy.data.insights.SavedBudget
import com.nivy.data.insights.SavedItem
import com.nivy.data.insights.SavedMeasure
import com.nivy.data.insights.SavedOver
import com.nivy.data.insights.SavedPanel
import com.nivy.data.insights.SavedSplit
import com.nivy.data.insights.SavedSplitParts
import com.nivy.data.insights.SavedValue
import com.nivy.domain.usecase.insights.BudgetFigures
import com.nivy.domain.usecase.insights.InsightsGrouping
import com.nivy.domain.usecase.insights.InsightsPayload
import com.nivy.domain.usecase.insights.SalarySplit
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * The panels of the model's answer, [json], the one [readAnswer] reads, that pass, in order: each of
 * a kind [offered], its words held to a [line]'s rules, without advice, and its data checked against the
 * [payload] that was sent with the [question], never another, and kept as it shows, worked out and
 * written, without an id. A split with a rate keeps none of the model's words, as Nivy writes them.
 * Of a kind Nivy fills only the month and the amounts the model gives for it are read, and kept:
 * its words and what it shows are those of the screen that lends it. A panel that doesn't pass is
 * left out, and the rest are read on; of the findings, only the first that passes is kept. None when
 * the answer has no panels to read. It never throws.
 */
internal fun readPanels(
    json: JsonObject,
    payload: InsightsPayload,
    question: String?,
    offered: Set<PanelKind>,
): List<SavedPanel> {
    val reader = PanelReader(payload, PanelSlots(payload, question), offered)
    val panels = panelsIn(json).mapNotNull(reader::read)
    val finding = panels.indexOfFirst { it.kind == PanelKind.Finding.key }
    return panels.filterIndexed { index, panel -> index == finding || panel.kind != PanelKind.Finding.key }
}

/**
 * The one [panel] an answer writes on its own, read as [readPanels] reads each of its panels, its words and
 * values by the [slots]; null when it doesn't pass. It never throws.
 */
internal fun readPanel(
    panel: JsonObject,
    payload: InsightsPayload,
    slots: PanelSlots,
    offered: Set<PanelKind>,
): SavedPanel? = PanelReader(payload, slots, offered).read(panel)

/** What leaves a panel out: its reading stops there, and the answer's next panel is read. */
internal class LeftOut : Exception("A panel the phone leaves out")

/** Leaves out the panel being read. */
internal fun leftOut(): Nothing = throw LeftOut()

// Reads a panel of the kinds [offered], one the model fills or one Nivy does.
private class PanelReader(
    private val payload: InsightsPayload,
    private val slots: PanelSlots,
    private val offered: Set<PanelKind>,
) {
    private val overBuckets = BucketPanelReader(payload, slots)

    fun read(element: JsonElement): SavedPanel? = try {
        val raw = element.rawPanel()
        val kind = PanelKind.of(raw.kind)?.takeIf { it in offered } ?: leftOut()
        when (kind.filledBy) {
            PanelFiller.Model -> filledByModel(kind, raw)
            PanelFiller.Nivy -> filledByNivy(kind, raw)
        }
    } catch (_: LeftOut) {
        null
    }

    // A kind Nivy fills: the month and the amounts the model gives where the kind takes them, null
    // where it left them empty. Whatever else it wrote, words or a slot the kind doesn't use, isn't
    // read: there's nothing for it to say there.
    private fun filledByNivy(kind: PanelKind, raw: RawPanel): SavedPanel {
        fun <T : Any> given(slot: PanelSlot, text: () -> String, read: (String) -> T?): T? =
            if (slot in kind.slots) text().ifFilled { read(it) ?: leftOut() } else null
        return SavedPanel(
            kind = kind.key,
            title = "",
            finding = "",
            notes = emptyList(),
            against = given(PanelSlot.Against, raw::against, slots::amount),
            month = given(PanelSlot.Month, raw::month, slots::month),
            change = given(PanelSlot.Change, raw::change, slots::amount),
        )
    }

    // A kind the model fills: its words and every slot it fills, against the [payload], then held to its
    // own kind's rules: how many figures or series, of what measure, and what's picked out.
    private fun filledByModel(kind: PanelKind, raw: RawPanel): SavedPanel {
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
            else -> overBuckets.read(kind, raw, panel)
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
        val ofSeries = panel.items.isEmpty() && bars >= MinBars && payload.buckets.size <= MaxBuckets
        val ofItems = panel.series.isEmpty() && panel.items.size in MinBars..MaxBars &&
            panel.items.map { it.value.measure }.distinct().size == 1
        return when {
            values.any { it < 0 } -> leftOut()
            ofSeries -> panel.copy(buckets = overBuckets.buckets(), highlight = overBuckets.picked(raw))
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
        val month = overBuckets.picked(raw)
        if (budgets.size !in 1..MaxBudgets || (month != null && payload.grouping != InsightsGrouping.Month)) leftOut()
        return panel.copy(
            series = emptyList(),
            buckets = if (month == null) emptyList() else overBuckets.buckets(),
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

    // The item picked out, by its index: the one whose value is written as the highlight is; none
    // for an empty highlight.
    private fun pickedItem(raw: RawPanel): Int? = raw.highlight.ifFilled { picked ->
        raw.items.indexOfFirst { it.value.trim() == picked }.takeIf { it >= 0 } ?: leftOut()
    }

    private fun parts(split: SalarySplit) = SavedSplitParts(
        salary = amount(split.salary),
        bills = amount(split.bills),
        investments = amount(split.investments),
        setAside = amount(split.setAside),
        spendingMoney = amount(split.spendingMoney),
        left = amount(split.left),
        over = split.over?.let { SavedOver(amount(it.amount), it.first, it.last) },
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

/** The fewest bars a bars panel draws: buckets with a value, or figures. */
internal const val MinBars = 2

// The most figures a bars panel draws, each with its label and its value under its bar.
private const val MaxBars = 12

/** The fewest parts a shares panel splits its whole into. */
internal const val MinShares = 2

private const val MaxTiles = 4
private const val MaxShares = 8
private const val MaxRows = 8
private const val MaxBudgets = 8

// A cent of rounding for each part of a whole.
private const val Cent = 0.01
