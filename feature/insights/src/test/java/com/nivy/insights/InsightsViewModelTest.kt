package com.nivy.insights

import com.nivy.base.model.IntervalType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.insights.InsightsSettings
import com.nivy.data.insights.OpenRouterAnswer
import com.nivy.data.insights.OpenRouterDataSource
import com.nivy.data.insights.SavedAnswer
import com.nivy.data.insights.SavedFact
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.CurrencyRepository
import com.nivy.domain.usecase.insights.InsightsGrouping
import com.nivy.domain.usecase.insights.InsightsPayloadUseCase
import com.nivy.domain.usecase.insights.InsightsPeriod
import com.nivy.ui.testing.runComposeTest
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.LastNTimeRange
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import io.kotest.matchers.shouldBe
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Before
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

class InsightsViewModelTest {
    private val time = FixedTimeProvider(InsightsSample.Now)
    private val now: Instant = InsightsSample.Now.toInstant(ZoneOffset.UTC)
    private val kept = MutableStateFlow<SavedAnswer?>(null)
    private val saved = slot<SavedAnswer>()

    private val payloadUseCase = mockk<InsightsPayloadUseCase> {
        coEvery { period(any(), any()) } returns InsightsSample.Period
        coEvery { payload(any(), any(), any(), any()) } returns InsightsSample.Payload
    }
    private val settings = mockk<InsightsSettings> {
        every { model } returns flowOf(Model)
        every { lastAnswer } returns kept
        coEvery { key() } returns Key
        coEvery { saveAnswer(capture(saved)) } just Runs
    }
    private val openRouter = mockk<OpenRouterDataSource> {
        coEvery { ask(any(), any(), any(), any()) } returns OpenRouterAnswer.Answered(Answer)
    }

    private val viewModel = InsightsViewModel(
        payloadUseCase = payloadUseCase,
        settings = settings,
        openRouter = openRouter,
        currencyRepository = mockk<CurrencyRepository> { coEvery { getBaseCurrency() } returns AssetCode.EUR },
        appPreferences = mockk<AppPreferences> { coEvery { startDayOfMonth() } returns 1 },
        timeProvider = time,
        timeConverter = TestTimeConverter(),
    )

    @Before
    fun setUp() {
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `at first the last 12 months, by month, nothing asked`() = test {
        period shouldBe TimePeriod(lastNRange = LastNTimeRange(12, IntervalType.MONTH))
        payload shouldBe InsightsSample.Payload
        shows shouldBe InsightsShows.NothingAsked
        model shouldBe Model
        coVerify { payloadUseCase.period(from = now.minus(Duration.ofDays(365)), to = now) }
        coVerify { payloadUseCase.payload(InsightsSample.Period, InsightsGrouping.Month, 1, "EUR") }
    }

    @Test
    fun `the answer kept from before shows as the page opens`() {
        kept.value = InsightsSample.Answer
        test {
            shows shouldBe InsightsShows.Answer(InsightsSample.Answer)
        }
    }

    @Test
    fun `the question is kept to 500 characters`() = test(InsightsEvent.ChangeQuestion("a".repeat(600))) {
        question shouldBe "a".repeat(500)
    }

    @Test
    fun `get insights sends the payload and the question, then shows the facts the phone wrote and keeps them`() =
        test(
            InsightsEvent.ChangeQuestion("  Where did it go?  "),
            InsightsEvent.GetInsights(periodWords = "Last 12 months"),
        ) {
            coVerify { openRouter.ask(Key, Model, InsightsSample.Payload.toJson(), "Where did it go?") }
            val answer = SavedAnswer(
                facts = listOf(
                    SavedFact(
                        text = "Spending was highest in November, at 2,042.66\u00A0EUR",
                        notes = listOf("Rent was 750.00\u00A0EUR"),
                    ),
                ),
                question = "Where did it go?",
                period = "Last 12 months",
                grouping = "month",
                askedAt = now.toEpochMilli(),
                model = Model,
            )
            shows shouldBe InsightsShows.Answer(answer)
            saved.captured shouldBe answer
        }

    @Test
    fun `without a question an overview is asked for`() = test(InsightsEvent.GetInsights("Last 12 months")) {
        coVerify { openRouter.ask(Key, Model, any(), null) }
        (shows as InsightsShows.Answer).answer.question shouldBe null
    }

    @Test
    fun `while the answer is on its way the page waits, and asks only once`() {
        val answer = CompletableDeferred<OpenRouterAnswer>()
        coEvery { openRouter.ask(any(), any(), any(), any()) } coAnswers { answer.await() }
        test(InsightsEvent.GetInsights("Last 12 months"), InsightsEvent.GetInsights("Last 12 months")) {
            shows shouldBe InsightsShows.Waiting("fast-model")
            coVerify(exactly = 1) { openRouter.ask(any(), any(), any(), any()) }
        }
    }

    @Test
    fun `each way asking fails has its own words on the page, and nothing is kept`() {
        mapOf(
            OpenRouterAnswer.Unreachable to InsightsFailure.Unreachable,
            OpenRouterAnswer.TimedOut to InsightsFailure.TimedOut,
            OpenRouterAnswer.KeyRefused to InsightsFailure.KeyRefused,
            OpenRouterAnswer.OutOfCredit to InsightsFailure.OutOfCredit,
            OpenRouterAnswer.TooManyRequests to InsightsFailure.TooManyRequests,
            OpenRouterAnswer.Failed to InsightsFailure.Failed,
            OpenRouterAnswer.Unreadable to InsightsFailure.Unreadable,
            OpenRouterAnswer.Answered("""{"facts":[{"text":"You should save 500 more","notes":[]}]}""") to
                InsightsFailure.Unreadable,
        ).forEach { (answer, failure) ->
            coEvery { openRouter.ask(any(), any(), any(), any()) } returns answer
            test(InsightsEvent.GetInsights("Last 12 months")) {
                shows shouldBe InsightsShows.Failed(failure)
            }
        }
        coVerify(exactly = 0) { settings.saveAnswer(any()) }
    }

    @Test
    fun `try again asks once more`() {
        coEvery { openRouter.ask(any(), any(), any(), any()) } returns OpenRouterAnswer.TimedOut andThen
            OpenRouterAnswer.Answered(Answer)
        test(InsightsEvent.GetInsights("Last 12 months"), InsightsEvent.GetInsights("Last 12 months")) {
            (shows as InsightsShows.Answer).answer.facts.size shouldBe 1
        }
    }

    @Test
    fun `without a key that opens nothing is sent`() {
        coEvery { settings.key() } returns null
        test(InsightsEvent.GetInsights("Last 12 months")) {
            shows shouldBe InsightsShows.Failed(InsightsFailure.NoKey)
        }
        coVerify(exactly = 0) { openRouter.ask(any(), any(), any(), any()) }
    }

    @Test
    fun `a month steps back and forth, its range sent`() = test(
        InsightsEvent.SetPeriod(TimePeriod(month = Month.fromMonthValue(11), year = 2026)),
        InsightsEvent.PreviousMonth,
        InsightsEvent.PreviousMonth,
        InsightsEvent.NextMonth,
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

    private fun test(vararg events: InsightsEvent, verify: InsightsState.() -> Unit) = runComposeTest(
        present = { viewModel.uiState() },
        actions = {
            viewModel.start()
            events.forEach(viewModel::onEvent)
        },
        verify = verify,
    )

    private companion object {
        const val Key = "sk-or-test"
        const val Model = "acme/fast-model"

        val Answer = """
            {"facts":[{"text":"Spending was highest in {2026-11}, at {spending.2026-11}.","notes":["Rent was {c.1.avg}"]}]}
        """.trimIndent()
    }
}
