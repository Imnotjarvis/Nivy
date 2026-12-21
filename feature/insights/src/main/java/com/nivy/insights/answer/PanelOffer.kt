package com.nivy.insights.answer

import com.nivy.data.insights.PanelKind
import com.nivy.domain.usecase.insights.InsightsPayload

/**
 * The panel kinds a request about the [payload] offers, in the catalog's order: of the kinds Insights
 * draws, only those the payload has the data for, so the model is never offered a chart it can't
 * fill. A finding, tiles and rows always; bars over 2 to 12 buckets, or over 2 categories or more;
 * shares of the period's spending, when there was some, into 2 categories or more, or into fixed and
 * chosen; the split, and progress to a goal, only with the salary split, whose amounts the goals
 * are; budgets only with a budget.
 */
internal fun offeredKinds(payload: InsightsPayload): Set<PanelKind> =
    PanelKind.InSharedComponents.filterTo(LinkedHashSet()) { payload.hasDataFor(it) }

private fun InsightsPayload.hasDataFor(kind: PanelKind): Boolean = when (kind) {
    PanelKind.Finding, PanelKind.Tiles, PanelKind.Rows -> true
    PanelKind.Bars -> buckets.size in MinBars..MaxBars || categories.size >= MinBars
    // Fixed and chosen are parts of spending too.
    PanelKind.Shares -> totalOf(spending) > 0 && (categories.size >= MinShares || habits != null)
    PanelKind.Budgets -> budgets?.items.orEmpty().isNotEmpty()
    // A goal is an amount of the split: a share of the salary, the spending money, what's set aside.
    // A number typed alone can't be an amount, so without the split there's no goal.
    PanelKind.Split, PanelKind.Progress -> split != null
    else -> false
}
