package com.nivy.insights

import com.nivy.base.model.DateDisplayFormat
import com.nivy.data.insights.SavedPanel
import com.nivy.domain.usecase.insights.BucketHabits
import com.nivy.domain.usecase.insights.BudgetFigures
import com.nivy.domain.usecase.insights.Budgets
import com.nivy.domain.usecase.insights.InsightsGrouping
import com.nivy.domain.usecase.insights.InsightsPayload
import com.nivy.domain.usecase.insights.InsightsPeriod
import com.nivy.domain.usecase.insights.insightsBuckets
import com.nivy.insights.answer.answerWith
import com.nivy.insights.answer.offeredKinds
import com.nivy.insights.answer.panel
import com.nivy.insights.answer.readPanels
import kotlinx.serialization.json.JsonObject
import java.time.LocalDate

/**
 * [InsightsSample]'s figures over the page's own period, the last 12 months on Dec 17, 2026, tracked
 * all through it: 13 months, as it starts on Dec 17, 2025, that December only partly in it, this one
 * running, and the 11 between whole. March spent more than came in, on a trip. From August on, the
 * months are the sample's; July is whole here. And December alone, day by day.
 */
object YearSample {
    val Payload: InsightsPayload = InsightsSample.Payload.let { sample ->
        val period = InsightsPeriod(first = LocalDate.of(2025, 12, 17), last = InsightsSample.Today)
        sample.copy(
            period = period,
            buckets = buckets(period, InsightsGrouping.Month),
            income = listOf(
                1_000.0, 2_400.0, 2_400.0, 2_400.0, 2_400.0, 2_400.0, 2_900.0,
                2_400.0, 2_400.0, 2_650.0, 2_400.0, 2_400.0, 2_400.0,
            ),
            spending = listOf(
                390.25, 1_692.4, 1_545.6, 2_756.98, 1_718.35, 1_812.8, 2_014.1,
                1_680.45, 1_882.32, 1_652.57, 1_729.56, 2_042.66, 1_493.16,
            ),
            bucketHabits = BucketHabits(
                purchases = listOf(22, 55, 48, 71, 57, 60, 66, 52, 68, 58, 59, 62, 24),
                typical = listOf(
                    12.4, 13.9, 13.2, 17.8, 14.1, 14.6, 15.2, 13.8, 14.9, 13.75, 14.2, 16.5, 14.1,
                ),
                fixed = listOf(
                    60.0, 800.0, 800.0, 800.0, 800.0, 800.0, 810.0, 810.0, 810.0, 810.0, 810.0, 810.0, 810.0,
                ),
                chosen = listOf(
                    330.25, 892.4, 745.6, 1_956.98, 918.35, 1_012.8, 1_204.1,
                    870.45, 1_072.32, 842.57, 919.56, 1_232.66, 573.16,
                ),
            ),
            // Groceries' alone: no panel drawn over the year is of the others.
            categories = sample.categories.filter { it.name == "Groceries" }.map { it.copy(values = Groceries) },
            // Its amount a month for 11 months, 15 days of last December's 31 and 17 of this one's:
            // 3,609.68. It went over in February, March, May, June, August, October and November.
            budgets = Budgets(
                months = 11,
                items = listOf(
                    BudgetFigures(
                        id = "budget.1",
                        name = "Groceries",
                        amount = 300.0,
                        limit = 3_609.68,
                        spent = 3_725.8,
                        overMonths = 7,
                        byBucket = Groceries,
                    ),
                ),
            ),
        )
    }

    /**
     * December to its end, a total a day up to today, the 17th: the rent and a subscription on the 1st,
     * and the salary on the 4th.
     */
    val December: InsightsPayload = InsightsSample.Payload.let { sample ->
        val period = InsightsPeriod(first = LocalDate.of(2026, 12, 1), last = LocalDate.of(2026, 12, 31))
        val none = List(17) { 0.0 }
        sample.copy(
            period = period,
            grouping = InsightsGrouping.Day,
            buckets = buckets(period, InsightsGrouping.Day),
            income = none.mapIndexed { index, nothing -> if (index == 3) 2_400.0 else nothing },
            spending = listOf(
                810.0, 12.5, 43.2, 0.0, 61.35, 28.9, 0.0, 15.75, 96.4,
                33.1, 0.0, 47.8, 110.0, 22.4, 89.9, 31.26, 90.6,
            ),
            // Not told apart by day: only income and spending are drawn over December's days.
            bucketHabits = BucketHabits(List(17) { 0 }, List(17) { null }, fixed = none, chosen = none),
            categories = emptyList(),
            habits = null,
            budgets = null,
        )
    }

    /**
     * Panels over the 13 months as a model writes them, read as the page reads an answer: spending,
     * income beside it, what was saved and its share of income, with March below zero picked out, fixed
     * and flexible spending, and groceries against their budget; then spending by category over
     * [InsightsSample]'s months, and December added up day by day.
     */
    val Panels: List<SavedPanel>
        get() = read(Payload, OverTheYear) + read(InsightsSample.Payload, ByCategory) + read(December, InDecember)

    private fun read(payload: InsightsPayload, panels: List<JsonObject>): List<SavedPanel> =
        readPanels(answerWith(*panels.toTypedArray()), payload, question = null, offered = offeredKinds(payload))

    private val OverTheYear: List<JsonObject>
        get() = listOf(
            panel(
                kind = "bars",
                title = "Spending by month",
                finding = "Spending was highest in {2026-03}, {spending.2026-03}",
                notes = listOf("{spending.avg} a month on average over the {buckets.finished} finished months"),
                series = listOf("spending"),
                highlight = "2026-03",
            ),
            panel(
                kind = "pairedBars",
                title = "Income and expenses by month",
                finding = "{2026-09} left the most, {saved.2026-09}",
                notes = listOf("{income.2026-09} in, {spending.2026-09} out"),
                highlight = "2026-09",
            ),
            panel(
                kind = "savedBars",
                title = "Saved each month",
                finding = "{2026-03} is the only month that spent more than came in",
                notes = listOf("{calc:spending.2026-03-income.2026-03} more"),
                highlight = "2026-03",
            ),
            panel(
                kind = "rateLine",
                title = "Share of income saved",
                finding = "Only {2026-03} is below zero, at {savedShare.2026-03} of its income",
                highlight = "2026-03",
            ),
            panel(
                kind = "stackedBars",
                title = "Fixed and flexible",
                finding = "Flexible spending was highest in {2026-03}, {chosen.2026-03}",
                series = listOf("fixed", "chosen"),
                highlight = "2026-03",
            ),
            panel(
                kind = "budgetTrack",
                title = "Groceries against their budget",
                finding = "Over {budget.1.amount} in {budget.1.overMonths} of the {budgets.months} finished months",
                notes = listOf("{budget.1.2026-10} in {2026-10}, the most"),
                series = listOf("budget.1"),
            ),
        )

    private val ByCategory: List<JsonObject>
        get() = listOf(
            panel(
                kind = "stackedBars",
                title = "Spending by category",
                finding = "Shopping was highest in {2026-11}, {c.3.2026-11}",
                series = listOf("c.1", "c.2", "c.3"),
                highlight = "2026-11",
            ),
        )

    private val InDecember: List<JsonObject>
        get() = listOf(
            panel(
                kind = "addedUp",
                title = "Added up in December",
                finding = "{saved.total} more in than out so far",
            ),
        )

    // Groceries each month, as the budget counts them.
    private val Groceries: List<Double>
        get() = listOf(
            128.4, 298.6, 305.2, 312.75, 289.9, 301.3, 318.45, 295.0, 321.4, 298.1, 334.2, 332.5, 190.0,
        )

    private fun buckets(period: InsightsPeriod, grouping: InsightsGrouping) = insightsBuckets(
        first = period.first,
        last = InsightsSample.Today,
        grouping = grouping,
        startDayOfMonth = 1,
        today = InsightsSample.Today,
        dateFormat = DateDisplayFormat.Default,
    )
}
