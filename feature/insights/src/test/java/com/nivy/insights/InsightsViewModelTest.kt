package com.nivy.insights

import com.nivy.base.model.IntervalType
import com.nivy.data.insights.PanelKind
import com.nivy.domain.usecase.insights.InsightsGrouping
import com.nivy.domain.usecase.insights.InsightsPeriod
import com.nivy.insights.answer.ModelsKinds
import com.nivy.insights.scene.totalsId
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.LastNTimeRange
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.insights.PanelsAsked
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import kotlinx.coroutines.CompletableDeferred
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/** Insights' page around its chat: the period and its totals, the kinds of panels offered, and its sheets. */
class InsightsViewModelTest : InsightsPageTest() {
    private val now: Instant = InsightsSample.Now.toInstant(ZoneOffset.UTC)

    @Test
    fun `at first the last 12 months, by month, nothing asked, and nothing spent`() = test {
        period shouldBe TimePeriod(lastNRange = LastNTimeRange(12, IntervalType.MONTH))
        payload shouldBe InsightsSample.Payload
        totals shouldBe InsightsSample.Payload.totalsId()
        before.shouldBeEmpty()
        shows shouldBe InsightsShows.NothingAsked
        cost shouldBe null
        model shouldBe Model
        coVerify { payloadUseCase.period(from = now.minus(Duration.ofDays(365)), to = now) }
        coVerify { payloadUseCase.payload(InsightsSample.Period, InsightsGrouping.Month, 1, "EUR") }
    }

    @Test
    fun `the question is kept to 500 characters`() = test(InsightsEvent.ChangeQuestion("a".repeat(600))) {
        question shouldBe "a".repeat(500)
    }

    @Test
    fun `no split or progress is offered without a split, and no budgets without a budget`() {
        coEvery { payloadUseCase.payload(any(), any(), any(), any()) } returns
            InsightsSample.Payload.copy(split = null, budgets = null)
        test(InsightsEvent.GetInsights("Last 12 months")) {
            asked.single().kinds shouldBe
                ModelsKinds - PanelKind.Split - PanelKind.Progress - PanelKind.Budgets - PanelKind.BudgetTrack
        }
    }

    @Test
    fun `the screens' panels are worked out for the payload's days gone by, its months and its currency`() {
        // given: December to its end, with months from the 25th, in francs; then a month still to come
        val december = InsightsSample.Payload.copy(
            period = InsightsPeriod(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)),
            monthStartDay = 25,
            currency = "CHF",
        )
        val january = december.copy(period = InsightsPeriod(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 31)))

        // then: never past today, Dec 17
        mapOf(
            december to LocalDate.of(2026, 12, 1)..LocalDate.of(2026, 12, 17),
            january to LocalDate.of(2026, 12, 17)..LocalDate.of(2026, 12, 17),
        ).forEach { (payload, days) ->
            val screen = FakeScreenPanels(PanelKind.Line)
            coEvery { payloadUseCase.payload(any(), any(), any(), any()) } returns payload
            test(InsightsEvent.GetInsights("December"), on = viewModelWith(lentBy(screen))) {
                screen.asked shouldBe listOf(PanelsAsked(days, startDayOfMonth = 25, currency = "CHF"))
            }
        }
    }

    @Test
    fun `the kinds the screens have ready are offered after the model's, and none of what they show is sent`() {
        // given
        val screens = lentBy(FakeScreenPanels(PanelKind.Pace), FakeScreenPanels(PanelKind.Line, PanelKind.Calendar))

        // then
        test(InsightsEvent.GetInsights("Last 12 months"), on = viewModelWith(screens)) {
            asked.single().kinds.toList() shouldBe
                ModelsKinds.toList() + listOf(PanelKind.Line, PanelKind.Calendar, PanelKind.Pace)
            asked.single().payload shouldBe InsightsSample.Payload.toJson()
        }
    }

    @Test
    fun `the page waits while the screens work theirs out, and only then asks`() {
        // given
        val worked = CompletableDeferred<Unit>()
        val page = viewModelWith(lentBy(FakeScreenPanels(PanelKind.Line, working = { worked.await() })))

        // then
        test(InsightsEvent.GetInsights("Last 12 months"), on = page) {
            shows shouldBe InsightsShows.Answer(Asked.copy(question = null), AnswerProgress.Waiting)
            asked.shouldBeEmpty()
        }
        test(on = page, then = { worked.complete(Unit) }) {
            last.progress shouldBe AnswerProgress.Whole
            asked.size shouldBe 1
        }
    }

    @Test
    fun `a month chosen is sent by its first day and its last`() = test(
        InsightsEvent.SetPeriod(TimePeriod(month = Month.fromMonthValue(10), year = 2026)),
    ) {
        period shouldBe TimePeriod(month = Month.fromMonthValue(10), year = 2026)
        coVerify {
            payloadUseCase.period(
                from = LocalDate.of(2026, 10, 1).atStartOfDay().toInstant(ZoneOffset.UTC),
                to = LocalDate.of(2026, 10, 31).atTime(23, 59, 59, 999_999_999).toInstant(ZoneOffset.UTC),
            )
        }
    }

    @Test
    fun `all time is sent from where tracking starts to now`() {
        val allTime = TimePeriod(fromToRange = FromToTimeRange(from = null, to = now.plus(Duration.ofDays(1))))
        test(InsightsEvent.SetPeriod(allTime)) {
            period shouldBe allTime
            coVerify { payloadUseCase.period(from = null, to = now) }
        }
    }

    @Test
    fun `a range with only a last day, one still to come too, is sent up to it`() {
        val lastDay = LocalDate.of(2026, 12, 31).atTime(LocalTime.MAX).toInstant(ZoneOffset.UTC)
        test(InsightsEvent.SetPeriod(TimePeriod(fromToRange = FromToTimeRange(from = null, to = lastDay)))) {
            coVerify { payloadUseCase.period(from = null, to = lastDay) }
        }
    }

    @Test
    fun `a range of days is grouped by its length`() {
        coEvery { payloadUseCase.period(any(), any()) } returns
            InsightsPeriod(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 12, 17))
        test {
            coVerify { payloadUseCase.payload(any(), InsightsGrouping.Day, 1, "EUR") }
        }
    }

    @Test
    fun `the period's sheet opens on the period shown, and closes`() {
        test(InsightsEvent.ChoosePeriod) { choosePeriod?.period shouldBe period }
        test(InsightsEvent.ChoosePeriod, InsightsEvent.Dismiss) { choosePeriod shouldBe null }
    }

    @Test
    fun `what's sent opens, and closes`() {
        test(InsightsEvent.ShowSent) { showingSent shouldBe true }
        test(InsightsEvent.ShowSent, InsightsEvent.Dismiss) { showingSent shouldBe false }
    }
}
