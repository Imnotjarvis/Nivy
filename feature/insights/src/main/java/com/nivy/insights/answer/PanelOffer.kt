package com.nivy.insights.answer

import com.nivy.data.insights.PanelKind
import com.nivy.domain.usecase.insights.InsightsGrouping
import com.nivy.domain.usecase.insights.InsightsPayload

/**
 * The panel kinds a request about the [payload] offers of those the model fills, in the catalog's
 * order: only those the payload has the data for, so the model is never offered a chart it can't
 * fill. A finding, tiles and rows always; bars over 2 to 37 buckets, or over 2 categories or more;
 * shares of the period's spending, when there was some, into 2 categories or more, or into fixed and
 * chosen; the split, and progress to a goal, only with the salary split, whose amounts the goals
 * are; budgets only with a budget. Income beside spending and what was saved, over 2 to 37 months or
 * years with some of either, and the share of it saved where 3 whole ones have one; spending in
 * parts over 2 to 37 buckets, with fixed or chosen spending or 2 categories or more; a budget month
 * by month over 2 months or more, with a budget; income and spending added up over 2 buckets or
 * more, with some of either.
 */
internal fun offeredKinds(payload: InsightsPayload): Set<PanelKind> =
    PanelKind.entries.filterTo(LinkedHashSet()) { payload.hasDataFor(it) }

/** Whether the payload has the data for a panel of [kind], one the model fills; never for one Nivy does. */
internal fun InsightsPayload.hasDataFor(kind: PanelKind): Boolean = when (kind) {
    PanelKind.Finding, PanelKind.Tiles, PanelKind.Rows -> true
    PanelKind.Bars -> fitsAChart || categories.size >= MinBars
    // Fixed and chosen are parts of spending too.
    PanelKind.Shares -> totalOf(spending) > 0 && (categories.size >= MinShares || habits != null)
    PanelKind.Budgets -> hasBudget
    // A goal is an amount of the split: a share of the salary, the spending money, what's set aside.
    // A number typed alone can't be an amount, so without the split there's no goal.
    PanelKind.Split, PanelKind.Progress -> split != null
    PanelKind.PairedBars, PanelKind.SavedBars -> hasMonthsOrYears && hasMoney
    PanelKind.RateLine -> hasMonthsOrYears && wholeRates >= MinRates
    PanelKind.StackedBars -> fitsAChart && (hasFixedOrChosen || categories.size >= MinParts)
    PanelKind.BudgetTrack -> grouping == InsightsGrouping.Month && fitsAChart && hasBudget
    PanelKind.AddedUp -> buckets.size >= MinBuckets && hasMoney
    // The screens that lend Nivy's own say which of them have something to show.
    else -> false
}

// A slot a bucket, each wide enough to read.
private val InsightsPayload.fitsAChart: Boolean get() = buckets.size in MinBuckets..MaxBuckets

// What came in and what was saved are set against each other over a month at least: most days have
// no income.
private val InsightsPayload.hasMonthsOrYears: Boolean get() = grouping != InsightsGrouping.Day && fitsAChart

private val InsightsPayload.hasMoney: Boolean get() = (income + spending).any { it > 0 }

private val InsightsPayload.hasFixedOrChosen: Boolean
    get() = habits != null && (bucketHabits.fixed + bucketHabits.chosen).any { it > 0 }

private val InsightsPayload.hasBudget: Boolean get() = budgets?.items.orEmpty().isNotEmpty()

// How many of the buckets the averages count have a share of income saved: those with income.
private val InsightsPayload.wholeRates: Int
    get() = series[SavedShareSeries]?.values.orEmpty()
        .filterIndexed { index, share -> share != null && buckets[index].counted }
        .size

/** The fewest buckets a chart over them draws: one alone has nothing beside it to compare with. */
internal const val MinBuckets = 2

/**
 * The most buckets a chart with a slot for each draws: the most months a period totaled by month
 * touches, as one longer than three years goes by year.
 */
internal const val MaxBuckets = 37

/** The fewest parts a bucket's spending is stacked in. */
internal const val MinParts = 2

// The fewest points the share of income saved is drawn with: fewer don't make a line.
private const val MinRates = 3
