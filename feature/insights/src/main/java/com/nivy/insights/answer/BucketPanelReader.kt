package com.nivy.insights.answer

import com.nivy.data.insights.PanelKind
import com.nivy.data.insights.SavedBucket
import com.nivy.data.insights.SavedMeasure
import com.nivy.data.insights.SavedPanel
import com.nivy.data.insights.SavedSeries
import com.nivy.domain.usecase.insights.InsightsPayload
import com.nivy.domain.usecase.insights.bucketKey
import com.nivy.domain.usecase.insights.cents
import com.nivy.wallet.domain.pure.data.periodMonths

/**
 * Reads the kinds drawn over the [payload]'s buckets, a slot each, from series of its own: income
 * beside spending, what was saved, the share of it, spending in parts, a budget month by month, and
 * income and spending added up. Beside its words, the model says at most which parts or which budget,
 * and which bucket is picked out, read by the [slots]; every figure is the payload's, to the cent.
 */
internal class BucketPanelReader(private val payload: InsightsPayload, private val slots: PanelSlots) {
    /**
     * The panel of [kind] that [raw] is, its words read into [panel], with the series and the buckets
     * it draws. [leftOut] where the payload doesn't have the data its kind is offered with
     * ([hasDataFor]), or what the model gives for it isn't one of those the kind takes.
     */
    fun read(kind: PanelKind, raw: RawPanel, panel: SavedPanel): SavedPanel {
        if (!payload.hasDataFor(kind)) leftOut()
        return when (kind) {
            PanelKind.PairedBars -> panel.copy(
                buckets = buckets(),
                series = listOf(series(IncomeSeries), series(SpendingSeries)),
                highlight = picked(raw),
            )
            PanelKind.SavedBars -> panel.copy(
                buckets = buckets(),
                series = listOf(series(MoneySavedSeries)),
                highlight = picked(raw),
                against = slots.value("{$MoneySavedSeries.avg}"),
            )
            PanelKind.RateLine -> rates(raw, panel)
            PanelKind.StackedBars -> panel.copy(
                buckets = buckets(),
                series = parts(raw.series.map { it.trim() }),
                highlight = picked(raw),
            )
            PanelKind.BudgetTrack -> budgetTrack(raw, panel)
            PanelKind.AddedUp -> addedUp(panel)
            else -> leftOut()
        }
    }

    /** The payload's buckets, as a panel over them keeps them. */
    fun buckets(): List<SavedBucket> =
        payload.buckets.map { SavedBucket(it.key, it.name, finished = it.finished, whole = it.whole) }

    /** The bucket picked out, by its index in [buckets]; null for an empty highlight. */
    fun picked(raw: RawPanel): Int? = raw.highlight.ifFilled { slots.bucket(it) ?: leftOut() }

    // The share of income saved in the buckets its average counts, and only those: a month still
    // running, or cut short, may not have its salary yet. The one picked out is one of them, with a share.
    private fun rates(raw: RawPanel, panel: SavedPanel): SavedPanel {
        val shares = series(SavedShareSeries)
        val counted = payload.buckets.indices.filter { payload.buckets[it].counted }
        val picked = picked(raw)?.let { bucket ->
            counted.indexOf(bucket).takeIf { it >= 0 && shares.values[bucket] != null } ?: leftOut()
        }
        return panel.copy(
            buckets = buckets().slice(counted),
            series = listOf(shares.copy(values = shares.values.slice(counted))),
            highlight = picked,
            against = slots.value("{$SavedShareSeries.avg}"),
        )
    }

    // The parts a bucket's spending is stacked in, by their [ids]: fixed and chosen, in that order
    // whichever way they come, or 2 to 6 categories, each once, in the order they come and in its own
    // color. Some spending in one of them at least: without it there's no bar to draw.
    private fun parts(ids: List<String>): List<SavedSeries> {
        val parts = if (ids.size == 2 && ids.toSet() == setOf(FixedSeries, ChosenSeries)) {
            listOf(series(FixedSeries), series(ChosenSeries))
        } else {
            if (ids.size !in MinParts..MaxParts || ids.distinct().size != ids.size) leftOut()
            ids.map { id ->
                val category = payload.categories.firstOrNull { it.id == id } ?: leftOut()
                SavedSeries(category.name, SavedMeasure.Amount, category.values, color = category.color?.value)
            }
        }
        if (parts.none { part -> part.values.any { it != null && it > 0 } }) leftOut()
        return parts
    }

    // What one budget spent in each month, then what it allows in each: its amount a month, or, in a
    // month the period cuts short, the share of it for the days the period has, as its limit over the
    // period counts them. This month, still running, is allowed all of it, as on Budgets.
    private fun budgetTrack(raw: RawPanel, panel: SavedPanel): SavedPanel {
        val id = raw.series.singleOrNull()?.trim() ?: leftOut()
        val budget = payload.budgets?.items?.firstOrNull { it.id == id } ?: leftOut()
        val months = periodMonths(payload.period.first, payload.period.last, payload.monthStartDay)
            .associateBy { it.month.toString() }
        val allowed = payload.buckets.map { bucket ->
            val share = if (bucket.finished) months[bucket.key]?.months ?: leftOut() else 1.0
            cents(budget.amount * share)
        }
        return panel.copy(
            buckets = buckets(),
            series = listOf(budget.byBucket, allowed).map { SavedSeries(budget.name, SavedMeasure.Amount, it) },
        )
    }

    // Income and spending as they add up, bucket by bucket, over the whole period: its buckets still to
    // come go on after the payload's, which end today, without a name or a value.
    private fun addedUp(panel: SavedPanel): SavedPanel {
        val toCome = keysToCome()
        return panel.copy(
            buckets = buckets() + toCome.map { SavedBucket(it, name = "", finished = false) },
            series = listOf(IncomeSeries to payload.income, SpendingSeries to payload.spending).map { (id, values) ->
                val addedUp = values.runningReduce { sum, value -> cents(sum + value) }
                SavedSeries(id, SavedMeasure.Amount, addedUp + toCome.map { null })
            },
        )
    }

    // The keys of the period's buckets that start after today, in order.
    private fun keysToCome(): List<String> {
        val here = payload.buckets.mapTo(HashSet()) { it.key }
        return generateSequence(payload.today.plusDays(1)) { it.plusDays(1) }
            .takeWhile { !it.isAfter(payload.period.last) }
            .map { bucketKey(it, payload.grouping, payload.monthStartDay) }
            .distinct()
            .filter { it !in here }
            .toList()
    }

    private fun series(id: String): SavedSeries = slots.series(id) ?: leftOut()
}

/** The payload's series of the share of income saved. */
internal const val SavedShareSeries = "savedShare"

/** The payload's series of fixed spending, which a panel keeps by this name. */
internal const val FixedSeries = "fixed"

/** The payload's series of spending by choice, which a panel keeps by this name. */
internal const val ChosenSeries = "chosen"

private const val IncomeSeries = "income"
private const val SpendingSeries = "spending"
private const val MoneySavedSeries = "saved"

// The most categories a bucket's spending is stacked in: more are too thin to tell apart.
private const val MaxParts = 6
