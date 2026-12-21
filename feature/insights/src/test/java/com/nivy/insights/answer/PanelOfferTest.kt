package com.nivy.insights.answer

import com.nivy.data.insights.PanelKind
import com.nivy.domain.usecase.insights.BucketHabits
import com.nivy.domain.usecase.insights.Budgets
import com.nivy.domain.usecase.insights.CategorySpending
import com.nivy.domain.usecase.insights.InsightsBucket
import com.nivy.domain.usecase.insights.InsightsGrouping
import com.nivy.domain.usecase.insights.InsightsPayload
import com.nivy.domain.usecase.insights.InsightsPeriod
import com.nivy.insights.InsightsSample
import io.kotest.matchers.shouldBe
import org.junit.Test

/**
 * The panel kinds a request offers, one rule a test, over [InsightsSample]'s payload and copies of
 * it without what a kind needs: a kind is offered only with the data to fill it, so partial and
 * absent data never draw a chart that misleads.
 */
class PanelOfferTest {
    private val payload = InsightsSample.Payload

    @Test
    fun `the sample has the data for every kind Insights draws, offered in the catalog's order`() {
        offeredKinds(payload).toList() shouldBe listOf(
            PanelKind.Finding,
            PanelKind.Tiles,
            PanelKind.Bars,
            PanelKind.Shares,
            PanelKind.Rows,
            PanelKind.Split,
            PanelKind.Budgets,
            PanelKind.Progress,
        )
    }

    @Test
    fun `a finding, tiles and rows are offered whatever the payload holds`() {
        // given: a day of nothing, with no category, habits, budget or split
        val bare = byDay(days = 1, categories = 0).copy(
            spending = listOf(0.0),
            habits = null,
            budgets = null,
            split = null,
        )

        // then
        offeredKinds(bare) shouldBe setOf(PanelKind.Finding, PanelKind.Tiles, PanelKind.Rows)
    }

    @Test
    fun `no split or progress is offered without a split, as a goal is one of its amounts`() {
        offeredKinds(payload.copy(split = null)) shouldBe All - PanelKind.Split - PanelKind.Progress
    }

    @Test
    fun `no budgets are offered without a budget`() {
        offeredKinds(payload.copy(budgets = null)) shouldBe All - PanelKind.Budgets
        offeredKinds(payload.copy(budgets = Budgets(months = 4, items = emptyList()))) shouldBe All - PanelKind.Budgets
    }

    @Test
    fun `with one category, bars are offered over the months and shares of fixed and chosen spending`() {
        offeredKinds(payload.copy(categories = payload.categories.take(1))) shouldBe All
    }

    @Test
    fun `no shares are offered with one category and no habits, as there are no parts to show`() {
        offeredKinds(payload.copy(categories = payload.categories.take(1), habits = null)) shouldBe
            All - PanelKind.Shares
        // and with the categories, shares of them are
        offeredKinds(payload.copy(habits = null)) shouldBe All
    }

    @Test
    fun `no shares are offered of a period without spending`() {
        offeredKinds(payload.copy(spending = List(6) { 0.0 })) shouldBe All - PanelKind.Shares
    }

    @Test
    fun `no bars are offered over one bucket, but of 2 categories or more`() {
        offeredKinds(byDay(days = 1, categories = 1)) shouldBe All - PanelKind.Bars
        offeredKinds(byDay(days = 1, categories = 2)) shouldBe All
    }

    @Test
    fun `no bars are offered over 13 buckets, but of 2 categories or more, and over 12 they are`() {
        offeredKinds(byDay(days = 13, categories = 1)) shouldBe All - PanelKind.Bars
        offeredKinds(byDay(days = 13, categories = 2)) shouldBe All
        offeredKinds(byDay(days = 12, categories = 1)) shouldBe All
    }

    // The sample's last [days] days, a total a day: 40.00 spent each day, all of it on the first of
    // [categories], with its habits, its Groceries budget and its split.
    private fun byDay(days: Int, categories: Int): InsightsPayload {
        val first = InsightsSample.Today.minusDays(days - 1L)
        val each = { value: Double -> List(days) { value } }
        val buckets = List(days) { index ->
            val day = first.plusDays(index.toLong())
            InsightsBucket(day.toString(), "Dec ${day.dayOfMonth}", day, day, day < InsightsSample.Today, whole = true)
        }
        return payload.copy(
            period = InsightsPeriod(first, InsightsSample.Today),
            grouping = InsightsGrouping.Day,
            buckets = buckets,
            income = each(0.0),
            spending = each(40.0),
            bucketHabits = BucketHabits(List(days) { 1 }, each(40.0), each(0.0), each(40.0)),
            categories = List(categories) { index ->
                CategorySpending("c.${index + 1}", "Category ${index + 1}", each(if (index == 0) 40.0 else 0.0))
            },
            budgets = payload.budgets?.let { budgets ->
                budgets.copy(items = budgets.items.take(1).map { it.copy(byBucket = each(40.0)) })
            },
        )
    }

    private companion object {
        // Every kind Insights draws.
        val All = setOf(
            PanelKind.Finding,
            PanelKind.Tiles,
            PanelKind.Bars,
            PanelKind.Shares,
            PanelKind.Rows,
            PanelKind.Split,
            PanelKind.Budgets,
            PanelKind.Progress,
        )
    }
}
