package com.nivy.data.insights

import com.nivy.base.kotlinxserilzation.KSerializerYearMonth
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import java.time.YearMonth

// A panel of an answer as the phone keeps it: what it shows, worked out and written when the answer
// was read, never an id. Ids are the payload's own, for one request (categories go by rank), so a
// panel kept by them would read differently once the ranks change. Every field but a panel's words
// has a default, so a panel kept before a field was added still reads.

/**
 * A panel of an answer, as it was shown: its [kind], its [title], its [finding] and its grey
 * [notes], and the data its kind draws; what its kind doesn't use is empty.
 *
 * @property kind its kind's key ([PanelKind.key]); a string, so a kind this version doesn't know
 * still reads.
 * @property title its title; empty only for a finding, and where the words are all Nivy's: a split
 * with a [rate], and a kind Nivy fills.
 * @property buckets the buckets it's drawn over, oldest first, for its [series] or what's picked
 * out.
 * @property series the series it draws, a value a bucket.
 * @property items its figures, in order.
 * @property highlight what's picked out: a bucket's index in [buckets], or an item's in [items].
 * @property against the value it's set against: the whole of shares, a goal, the average of what was
 * saved, or the floor a purchase keeps to.
 * @property split the salary split, now and as asked.
 * @property budgets the budgets, each what it spent against its limit.
 * @property rate the share set aside the question asked about, 0.4 for 40%.
 * @property month a month, YYYY-MM.
 * @property change what a What if tries: what it adds to a month's spending, below zero for less, or a
 * purchase's price.
 * @property data what a kind Nivy fills shows, all of it, as the screen that lends the panel keeps it
 * (`ScreenPanel`); null for any other kind.
 */
@Serializable
data class SavedPanel(
    val kind: String,
    val title: String,
    val finding: String,
    val notes: List<String>,
    val buckets: List<SavedBucket> = emptyList(),
    val series: List<SavedSeries> = emptyList(),
    val items: List<SavedItem> = emptyList(),
    val highlight: Int? = null,
    val against: SavedValue? = null,
    val split: SavedSplit? = null,
    val budgets: List<SavedBudget> = emptyList(),
    val rate: Double? = null,
    val month: String? = null,
    val change: SavedValue? = null,
    val data: JsonElement? = null,
)

/**
 * A bucket a panel is drawn over: its [key] ("2026-11") and its [name] as the page wrote it, empty
 * for one still to come, [finished] once its last day is gone, and [whole] when the period has all its
 * days. Without them, a bucket reads as finished and whole.
 */
@Serializable
data class SavedBucket(val key: String, val name: String, val finished: Boolean = true, val whole: Boolean = true)

/**
 * A series a panel draws: its [name], a category's or a budget's, or the series' own id for the
 * others ("spending"), what its values [measure], its [values], one a bucket, null where it had none,
 * and its [color], a category's as it was, null for the others.
 */
@Serializable
data class SavedSeries(
    val name: String,
    val measure: SavedMeasure,
    val values: List<Double?>,
    val color: Int? = null,
)

/**
 * A figure of a panel: its [label], its [value], its [note], empty without one, and, for a tile, the
 * [trend] of the series it's of, a value a bucket.
 */
@Serializable
data class SavedItem(val label: String, val value: SavedValue, val note: String, val trend: List<Double?>? = null)

/**
 * A value as it was worked out: the number, an amount to the cent or a share as a fraction, what it
 * [measure]s, and as it was [written] ("2,042.66 EUR", "41.2%", "301").
 */
@Serializable
data class SavedValue(val value: Double, val measure: SavedMeasure, val written: String)

/** What a value is: an amount in the payload's currency, a share of a whole, or a count. */
@Serializable
enum class SavedMeasure {
    Amount,
    Share,
    Count,
}

/** The salary split, [now], and [asked], with the share the question asked about set aside. */
@Serializable
data class SavedSplit(val now: SavedSplitParts, val asked: SavedSplitParts? = null)

/**
 * A salary split's amounts: the [salary], the [bills], what's moved to [investments] and [setAside],
 * the [spendingMoney] that leaves, and what's [left] of it after what was spent and what earlier
 * months went [over], where they did, below zero when they come to more.
 */
@Serializable
data class SavedSplitParts(
    val salary: SavedValue,
    val bills: SavedValue,
    val investments: SavedValue,
    val setAside: SavedValue,
    val spendingMoney: SavedValue,
    val left: SavedValue,
    val over: SavedOver? = null,
)

/** How far the months from [first] to [last] went over their spending money in all: the [amount]. */
@Serializable
data class SavedOver(
    val amount: SavedValue,
    @Serializable(with = KSerializerYearMonth::class) val first: YearMonth,
    @Serializable(with = KSerializerYearMonth::class) val last: YearMonth,
)

/**
 * A budget, by its [name] as the payload had it, its categories' names or All spending: what it
 * [spent] against its [limit], over the period, or in the month picked out against its amount a
 * month.
 */
@Serializable
data class SavedBudget(val name: String, val spent: SavedValue, val limit: SavedValue)
