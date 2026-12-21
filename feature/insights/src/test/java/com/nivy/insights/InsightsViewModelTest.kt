package com.nivy.insights

import com.nivy.base.model.IntervalType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.insights.InsightsSettings
import com.nivy.data.insights.OpenRouterAnswer
import com.nivy.data.insights.OpenRouterDataSource
import com.nivy.data.insights.PanelKind
import com.nivy.data.insights.SavedAnswer
import com.nivy.data.insights.SavedFact
import com.nivy.data.insights.SavedItem
import com.nivy.data.insights.SavedPanel
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.CurrencyRepository
import com.nivy.domain.usecase.insights.InsightsGrouping
import com.nivy.domain.usecase.insights.InsightsPayloadUseCase
import com.nivy.domain.usecase.insights.InsightsPeriod
import com.nivy.insights.answer.ModelsKinds
import com.nivy.insights.answer.answerWith
import com.nivy.insights.answer.eur
import com.nivy.insights.answer.item
import com.nivy.insights.answer.panel
import com.nivy.ui.testing.runComposeTest
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.LastNTimeRange
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.insights.PanelsAsked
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
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Before
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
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
        coEvery { ask(any(), any(), any(), any(), any()) } returns OpenRouterAnswer.Answered(Answer)
    }

    private val viewModel = viewModelWith(lentBy())

    private fun viewModelWith(lent: LentPanels) = InsightsViewModel(
        payloadUseCase = payloadUseCase,
        settings = settings,
        openRouter = openRouter,
        currencyRepository = mockk<CurrencyRepository> { coEvery { getBaseCurrency() } returns AssetCode.EUR },
        appPreferences = mockk<AppPreferences> { coEvery { startDayOfMonth() } returns 1 },
        timeProvider = time,
        timeConverter = TestTimeConverter(),
        lent = lent,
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
            coVerify { openRouter.ask(Key, Model, InsightsSample.Payload.toJson(), "Where did it go?", ModelsKinds) }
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
                currency = "EUR",
            )
            shows shouldBe InsightsShows.Answer(answer)
            saved.captured shouldBe answer
        }

    @Test
    fun `no split or progress is offered without a split, and no budgets without a budget`() {
        coEvery { payloadUseCase.payload(any(), any(), any(), any()) } returns
            InsightsSample.Payload.copy(split = null, budgets = null)
        test(InsightsEvent.GetInsights("Last 12 months")) {
            coVerify {
                openRouter.ask(
                    Key,
                    Model,
                    any(),
                    null,
                    ModelsKinds - PanelKind.Split - PanelKind.Progress - PanelKind.Budgets - PanelKind.BudgetTrack,
                )
            }
        }
    }

    @Test
    fun `an answer with panels keeps them, with the currency every amount is in`() {
        coEvery { openRouter.ask(any(), any(), any(), any(), any()) } returns
            OpenRouterAnswer.Answered(answerWith(RentRows))
        test(InsightsEvent.GetInsights("Last 12 months")) {
            val answer = (shows as InsightsShows.Answer).answer
            answer.facts shouldBe listOf(SavedFact("Rent was 750.00\u00A0EUR a month", emptyList()))
            answer.panels shouldBe listOf(Rent)
            answer.currency shouldBe "EUR"
            saved.captured shouldBe answer
        }
    }

    @Test
    fun `panels without a fact that passes still show, and are kept`() {
        coEvery { openRouter.ask(any(), any(), any(), any(), any()) } returns OpenRouterAnswer.Answered(
            """{"facts":[{"text":"You should spend less","notes":[]}],"panels":[$RentRows]}""",
        )
        test(InsightsEvent.GetInsights("Last 12 months")) {
            val answer = (shows as InsightsShows.Answer).answer
            answer.facts shouldBe emptyList()
            answer.panels shouldBe listOf(Rent)
            saved.captured shouldBe answer
        }
    }

    @Test
    fun `an answer with neither a fact nor a panel that passes can't be read, and nothing is kept`() {
        // A fact of advice, and a kind that isn't offered
        val pace = panel("pace", title = "Pace", finding = "Spending ran ahead", month = "2026-11")
        coEvery { openRouter.ask(any(), any(), any(), any(), any()) } returns OpenRouterAnswer.Answered(
            """{"facts":[{"text":"You should spend less","notes":[]}],"panels":[$pace]}""",
        )
        test(InsightsEvent.GetInsights("Last 12 months")) {
            shows shouldBe InsightsShows.Failed(InsightsFailure.Unreadable)
        }
        coVerify(exactly = 0) { settings.saveAnswer(any()) }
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
        val offered = slot<Set<PanelKind>>()
        coEvery { openRouter.ask(any(), any(), any(), any(), capture(offered)) } returns
            OpenRouterAnswer.Answered(Answer)
        val screens = lentBy(FakeScreenPanels(PanelKind.Pace), FakeScreenPanels(PanelKind.Line, PanelKind.Calendar))

        // then
        test(InsightsEvent.GetInsights("Last 12 months"), on = viewModelWith(screens)) {
            offered.captured.toList() shouldBe
                ModelsKinds.toList() + listOf(PanelKind.Line, PanelKind.Calendar, PanelKind.Pace)
            coVerify { openRouter.ask(Key, Model, InsightsSample.Payload.toJson(), null, any()) }
        }
    }

    @Test
    fun `the page waits while the screens work theirs out, and only then asks`() {
        val worked = CompletableDeferred<Unit>()
        val screen = FakeScreenPanels(PanelKind.Line, working = { worked.await() })
        test(InsightsEvent.GetInsights("Last 12 months"), on = viewModelWith(lentBy(screen))) {
            shows shouldBe InsightsShows.Waiting("fast-model")
            coVerify(exactly = 0) { openRouter.ask(any(), any(), any(), any(), any()) }
        }
    }

    @Test
    fun `a panel a screen lends is kept with what it shows, even in an answer of such panels alone`() {
        // given
        val screen = FakeScreenPanels(PanelKind.Pace) { _, input -> "Spending in ${input.month}" }
        answers("""{"facts":[],"panels":[${panel("pace", title = "Pace", month = "2026-11")}]}""")

        // then
        test(InsightsEvent.GetInsights("Last 12 months"), on = viewModelWith(lentBy(screen))) {
            val answer = (shows as InsightsShows.Answer).answer
            answer.facts shouldBe emptyList()
            answer.panels shouldBe listOf(lent("pace", "Spending in 2026-11").copy(month = "2026-11"))
            saved.captured shouldBe answer
        }
    }

    @Test
    fun `a panel a screen lends is kept once, but one for each of two months`() {
        // given
        val screen = FakeScreenPanels(PanelKind.MonthBalance, PanelKind.Line) { kind, input ->
            "${kind.key} ${input.month ?: "now"}"
        }
        answers(
            answerWith(
                panel("monthBalance", month = "2026-10"),
                panel("line"),
                RentRows,
                panel("monthBalance", month = "2026-11"),
                panel("line"),
                panel("monthBalance", month = "2026-10"),
                RentRows,
            ),
        )

        // then: and the model's own panels are its to repeat
        test(InsightsEvent.GetInsights("Last 12 months"), on = viewModelWith(lentBy(screen))) {
            (shows as InsightsShows.Answer).answer.panels shouldBe listOf(
                lent("monthBalance", "monthBalance 2026-10").copy(month = "2026-10"),
                lent("line", "line now"),
                Rent,
                lent("monthBalance", "monthBalance 2026-11").copy(month = "2026-11"),
                Rent,
            )
        }
    }

    @Test
    fun `a panel a screen lends that comes to nothing is dropped, and an answer of it alone can't be read`() {
        // given: a screen with something to show in November alone
        val screen = FakeScreenPanels(PanelKind.DailyBars) { _, input ->
            "Spending each day".takeIf { input.month == YearMonth.of(2026, 11) }
        }
        val october = panel("dailyBars", month = "2026-10")
        val november = panel("dailyBars", month = "2026-11")

        // then
        answers("""{"facts":[],"panels":[$october,$november]}""")
        test(InsightsEvent.GetInsights("Last 12 months"), on = viewModelWith(lentBy(screen))) {
            (shows as InsightsShows.Answer).answer.panels shouldBe
                listOf(lent("dailyBars", "Spending each day").copy(month = "2026-11"))
        }
        answers("""{"facts":[],"panels":[$october]}""")
        test(InsightsEvent.GetInsights("Last 12 months"), on = viewModelWith(lentBy(screen))) {
            shows shouldBe InsightsShows.Failed(InsightsFailure.Unreadable)
        }
    }

    @Test
    fun `without a question an overview is asked for`() = test(InsightsEvent.GetInsights("Last 12 months")) {
        coVerify { openRouter.ask(Key, Model, any(), null, any()) }
        (shows as InsightsShows.Answer).answer.question shouldBe null
    }

    @Test
    fun `while the answer is on its way the page waits, and asks only once`() {
        val answer = CompletableDeferred<OpenRouterAnswer>()
        coEvery { openRouter.ask(any(), any(), any(), any(), any()) } coAnswers { answer.await() }
        test(InsightsEvent.GetInsights("Last 12 months"), InsightsEvent.GetInsights("Last 12 months")) {
            shows shouldBe InsightsShows.Waiting("fast-model")
            coVerify(exactly = 1) { openRouter.ask(any(), any(), any(), any(), any()) }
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
            coEvery { openRouter.ask(any(), any(), any(), any(), any()) } returns answer
            test(InsightsEvent.GetInsights("Last 12 months")) {
                shows shouldBe InsightsShows.Failed(failure)
            }
        }
        coVerify(exactly = 0) { settings.saveAnswer(any()) }
    }

    @Test
    fun `try again asks once more`() {
        coEvery { openRouter.ask(any(), any(), any(), any(), any()) } returns OpenRouterAnswer.TimedOut andThen
            OpenRouterAnswer.Answered(Answer)
        test(InsightsEvent.GetInsights("Last 12 months"), InsightsEvent.GetInsights("Last 12 months")) {
            (shows as InsightsShows.Answer).answer.facts.size shouldBe 1
        }
    }

    @Test
    fun `without a key that opens nothing is sent, nor worked out by the screens`() {
        coEvery { settings.key() } returns null
        val screen = FakeScreenPanels(PanelKind.Line)
        test(InsightsEvent.GetInsights("Last 12 months"), on = viewModelWith(lentBy(screen))) {
            shows shouldBe InsightsShows.Failed(InsightsFailure.NoKey)
        }
        screen.asked shouldBe emptyList()
        coVerify(exactly = 0) { openRouter.ask(any(), any(), any(), any(), any()) }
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

    private fun test(
        vararg events: InsightsEvent,
        on: InsightsViewModel = viewModel,
        verify: InsightsState.() -> Unit,
    ) = runComposeTest(
        present = { on.uiState() },
        actions = {
            on.start()
            events.forEach(on::onEvent)
        },
        verify = verify,
    )

    // OpenRouter answers with [content], whatever it's asked.
    private fun answers(content: String) {
        coEvery { openRouter.ask(any(), any(), any(), any(), any()) } returns OpenRouterAnswer.Answered(content)
    }

    // A panel a screen lends, as an answer keeps it: none of the model's words, and what it [shows].
    private fun lent(kind: String, shows: String) = SavedPanel(
        kind = kind,
        title = "",
        finding = "",
        notes = emptyList(),
        data = JsonPrimitive(shows),
    )

    private companion object {
        const val Key = "sk-or-test"
        const val Model = "acme/fast-model"

        // Rows of November's rent, as a model writes them and as they're kept.
        val RentRows = panel(
            "rows",
            title = "Rent",
            finding = "Rent was {c.1.2026-11} in {2026-11}",
            items = listOf(item("November", "{c.1.2026-11}", "As in {2026-10}")),
        )
        val Rent = SavedPanel(
            kind = "rows",
            title = "Rent",
            finding = "Rent was 750.00\u00A0EUR in November",
            notes = emptyList(),
            items = listOf(SavedItem("November", eur(750.0, "750.00"), "As in October")),
        )

        val Answer = """
            {"facts":[{"text":"Spending was highest in {2026-11}, at {spending.2026-11}.","notes":["Rent was {c.1.avg}"]}]}
        """.trimIndent()
    }
}
