package com.nivy.insights.answer

import com.nivy.base.model.DateDisplayFormat
import com.nivy.domain.usecase.insights.BucketHabits
import com.nivy.domain.usecase.insights.BudgetFigures
import com.nivy.domain.usecase.insights.Budgets
import com.nivy.domain.usecase.insights.CategorySpending
import com.nivy.domain.usecase.insights.InsightsGrouping
import com.nivy.domain.usecase.insights.InsightsPayload
import com.nivy.domain.usecase.insights.InsightsPeriod
import com.nivy.domain.usecase.insights.insightsBuckets
import com.nivy.insights.InsightsSample
import java.time.LocalDate

// The sample's payload over other periods, for what depends on how many buckets one has, of what and
// which of them are whole.

/**
 * [InsightsSample]'s payload over the days from [first] to [last], its totals a total a [grouping]
 * up to today, months starting on [startDay]: in each bucket [income] came in and 40.00 was spent by
 * choice, all of it on the first of the [categories], groceries, which a budget of 300.00 a month
 * counts. The rest is the sample's.
 */
internal fun payloadOver(
    first: LocalDate,
    last: LocalDate = InsightsSample.Today,
    grouping: InsightsGrouping = InsightsGrouping.Month,
    startDay: Int = 1,
    income: Double = 100.0,
    categories: Int = 1,
): InsightsPayload {
    val today = InsightsSample.Today
    val buckets = insightsBuckets(first, minOf(last, today), grouping, startDay, today, DateDisplayFormat.Default)
    val each = { value: Double -> List(buckets.size) { value } }
    val groceries = BudgetFigures(
        id = "budget.1",
        name = "Groceries",
        amount = 300.0,
        limit = 300.0,
        spent = 40.0 * buckets.size,
        overMonths = 0,
        byBucket = each(40.0),
    )
    return InsightsSample.Payload.copy(
        monthStartDay = startDay,
        period = InsightsPeriod(first, last),
        grouping = grouping,
        buckets = buckets,
        income = each(income),
        spending = each(40.0),
        bucketHabits = BucketHabits(List(buckets.size) { 1 }, each(40.0), fixed = each(0.0), chosen = each(40.0)),
        categories = List(categories) { index ->
            val name = if (index == 0) "Groceries" else "Category ${index + 1}"
            CategorySpending("c.${index + 1}", name, each(if (index == 0) 40.0 else 0.0))
        },
        budgets = Budgets(months = 0, items = listOf(groceries)),
    )
}

/** [payloadOver] the last [days] days, a total a day, without income. */
internal fun byDay(days: Int, categories: Int = 1): InsightsPayload = payloadOver(
    first = InsightsSample.Today.minusDays(days - 1L),
    grouping = InsightsGrouping.Day,
    income = 0.0,
    categories = categories,
)

/** [payloadOver] the last [months] months, all whole but December, which is running. */
internal fun byMonth(months: Int, categories: Int = 1): InsightsPayload = payloadOver(
    first = InsightsSample.Today.withDayOfMonth(1).minusMonths(months - 1L),
    categories = categories,
)

/** [payloadOver] the last [years] years, a total a year, all whole but this one, which is running. */
internal fun byYear(years: Int): InsightsPayload = payloadOver(
    first = LocalDate.of(InsightsSample.Today.year - years + 1, 1, 1),
    grouping = InsightsGrouping.Year,
)
