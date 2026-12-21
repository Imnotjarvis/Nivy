package com.nivy.insights.answer

import com.nivy.data.insights.PanelFiller
import com.nivy.data.insights.PanelKind
import com.nivy.domain.usecase.insights.BucketHabits
import com.nivy.domain.usecase.insights.Budgets
import com.nivy.domain.usecase.insights.InsightsGrouping
import com.nivy.insights.InsightsSample
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.LocalDate

/**
 * The panel kinds a request offers of those the model fills, one rule a test, over [InsightsSample]'s
 * payload and copies of it without what a kind needs: a kind is offered only with the data to fill
 * it, so partial and absent data never draw a chart that misleads.
 */
class PanelOfferTest {
    private val payload = InsightsSample.Payload

    @Test
    fun `the sample has the data for every kind the model fills, offered in the catalog's order`() {
        offeredKinds(payload).toList() shouldBe listOf(
            PanelKind.Finding,
            PanelKind.Tiles,
            PanelKind.Bars,
            PanelKind.Shares,
            PanelKind.Rows,
            PanelKind.Split,
            PanelKind.Budgets,
            PanelKind.Progress,
            PanelKind.PairedBars,
            PanelKind.SavedBars,
            PanelKind.RateLine,
            PanelKind.StackedBars,
            PanelKind.BudgetTrack,
            PanelKind.AddedUp,
        )
    }

    @Test
    fun `a kind Nivy fills is never offered for what the payload holds, as only its screen can say`() {
        PanelKind.entries.filter { it.filledBy == PanelFiller.Nivy }.none { payload.hasDataFor(it) } shouldBe true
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
    fun `no budgets are offered without a budget, over the period or month by month`() {
        val without = All - PanelKind.Budgets - PanelKind.BudgetTrack
        offeredKinds(payload.copy(budgets = null)) shouldBe without
        offeredKinds(payload.copy(budgets = Budgets(months = 4, items = emptyList()))) shouldBe without
    }

    @Test
    fun `with one category, bars are offered over the months, and fixed and chosen spending in parts`() {
        offeredKinds(payload.copy(categories = payload.categories.take(1))) shouldBe All
    }

    @Test
    fun `no shares or stacked bars are offered with one category and no habits, as there are no parts to show`() {
        offeredKinds(payload.copy(categories = payload.categories.take(1), habits = null)) shouldBe
            All - PanelKind.Shares - PanelKind.StackedBars
        // and with the categories, both are of them
        offeredKinds(payload.copy(habits = null)) shouldBe All
    }

    @Test
    fun `stacked bars are of fixed or chosen spending, whichever there was, or of 2 categories or more`() {
        // given: months with neither, as with only a loan's money spent
        val nothing = List(6) { 0.0 }
        val neither = payload.copy(
            bucketHabits = BucketHabits(List(6) { 0 }, List(6) { null }, fixed = nothing, chosen = nothing),
        )
        val onlyFixed = neither.copy(bucketHabits = neither.bucketHabits.copy(fixed = List(6) { 810.0 }))
        val oneCategory = payload.categories.take(1)

        // then
        offeredKinds(neither.copy(categories = oneCategory)) shouldBe All - PanelKind.StackedBars
        offeredKinds(neither.copy(categories = payload.categories.take(2))) shouldBe All
        offeredKinds(onlyFixed.copy(categories = oneCategory)) shouldBe All
    }

    @Test
    fun `no shares are offered of a period without spending`() {
        offeredKinds(payload.copy(spending = List(6) { 0.0 })) shouldBe All - PanelKind.Shares
    }

    @Test
    fun `income and spending are offered only where there was some of either`() {
        // given
        val nothing = List(6) { 0.0 }
        val overMoney = setOf(PanelKind.PairedBars, PanelKind.SavedBars, PanelKind.AddedUp)

        // then: with only spending, no share of income saved; with neither, no spending to part either
        offeredKinds(payload.copy(income = nothing)) shouldBe All - PanelKind.RateLine
        offeredKinds(payload.copy(income = nothing, spending = nothing)) shouldBe
            All - overMoney - PanelKind.RateLine - PanelKind.Shares
    }

    @Test
    fun `the share of income saved is offered over 3 whole months with income, not 2`() {
        // given: income in July, cut short, and December, running, beside 2 of the whole months, then 3
        val two = payload.copy(income = listOf(1_600.0, 2_400.0, 2_650.0, 0.0, 0.0, 2_400.0))
        val three = payload.copy(income = listOf(0.0, 2_400.0, 2_650.0, 0.0, 2_400.0, 0.0))

        // then
        offeredKinds(two) shouldBe All - PanelKind.RateLine
        offeredKinds(three) shouldBe All
    }

    @Test
    fun `over one bucket no chart of buckets is offered, but bars of 2 categories or more are`() {
        val aDay = OverDays - PanelKind.StackedBars - PanelKind.AddedUp
        offeredKinds(byDay(days = 1, categories = 1)) shouldBe aDay - PanelKind.Bars
        offeredKinds(byDay(days = 1, categories = 2)) shouldBe aDay
    }

    @Test
    fun `over days, only bars, stacked bars and income and spending added up are offered of the charts of buckets`() {
        offeredKinds(byDay(days = 2)) shouldBe OverDays
        offeredKinds(byDay(days = 12)) shouldBe OverDays
        offeredKinds(byDay(days = 13)) shouldBe OverDays
        offeredKinds(byDay(days = 37)) shouldBe OverDays
    }

    @Test
    fun `over more than 37 days, no bars or stacked bars of buckets are offered, but the lines added up are`() {
        offeredKinds(byDay(days = 38, categories = 1)) shouldBe OverDays - PanelKind.Bars - PanelKind.StackedBars
        // and bars of the categories themselves still are
        offeredKinds(byDay(days = 38, categories = 2)) shouldBe OverDays - PanelKind.StackedBars
        offeredKinds(byDay(days = 92, categories = 2)) shouldBe OverDays - PanelKind.StackedBars
    }

    @Test
    fun `over 2 to 37 months, each chart of buckets is offered`() {
        // given: with this month running, 3 whole ones from 4 months on
        offeredKinds(byMonth(2)) shouldBe All - PanelKind.RateLine
        offeredKinds(byMonth(3)) shouldBe All - PanelKind.RateLine
        offeredKinds(byMonth(4)) shouldBe All
        offeredKinds(byMonth(12)) shouldBe All
        offeredKinds(byMonth(13)) shouldBe All
        offeredKinds(byMonth(37)) shouldBe All
        offeredKinds(byMonth(38)) shouldBe All - PanelKind.Bars - PanelKind.PairedBars - PanelKind.SavedBars -
            PanelKind.RateLine - PanelKind.StackedBars - PanelKind.BudgetTrack
    }

    @Test
    fun `37 months are the most a period totaled by month touches`() {
        // given: the longest such period, 1,096 days, from Dec 18, 2023
        val longest = payloadOver(first = LocalDate.of(2023, 12, 18))

        // then
        InsightsGrouping.of(longest.period.days) shouldBe InsightsGrouping.Month
        InsightsGrouping.of(longest.period.days + 1) shouldBe InsightsGrouping.Year
        longest.buckets.size shouldBe 37
        offeredKinds(longest) shouldBe All
    }

    @Test
    fun `over years, all but a budget month by month is offered`() {
        // given: with this year running, 3 whole ones from 4 years on
        val years = All - PanelKind.BudgetTrack
        offeredKinds(byYear(2)) shouldBe years - PanelKind.RateLine
        offeredKinds(byYear(3)) shouldBe years - PanelKind.RateLine
        offeredKinds(byYear(4)) shouldBe years
    }

    private companion object {
        // Every kind the model fills.
        val All = setOf(
            PanelKind.Finding,
            PanelKind.Tiles,
            PanelKind.Bars,
            PanelKind.Shares,
            PanelKind.Rows,
            PanelKind.Split,
            PanelKind.Budgets,
            PanelKind.Progress,
            PanelKind.PairedBars,
            PanelKind.SavedBars,
            PanelKind.RateLine,
            PanelKind.StackedBars,
            PanelKind.BudgetTrack,
            PanelKind.AddedUp,
        )

        // Those a period totaled by day has the data for: what's saved is set against income, and a
        // budget against its amount a month, over a month at least.
        val OverDays = All - PanelKind.PairedBars - PanelKind.SavedBars - PanelKind.RateLine - PanelKind.BudgetTrack
    }
}
